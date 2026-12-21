package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.merge.ChangeBatch
import io.github.kebasaa.littlewardrobes.data.sync.transport.FrameConnection
import io.github.kebasaa.littlewardrobes.data.sync.transport.TlsTransport
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The other phone broke the rules of [SyncMessage]: an unexpected message, or a file that is not what it should be. */
class SyncProtocolException(message: String) : IOException(message)

/** One phone did not sync with the other one, see [reason]. */
class SyncRefusedException(val reason: Refusal) : IOException("Sync refused: $reason")

/** What a sync is doing (SYNC-13). */
enum class SyncStep {
    /** Receiving the changes of the other phone. */
    CHANGES,

    /** Receiving the photos and videos that are missing here. */
    MEDIA,

    /** Sending this phone's changes and files. */
    SENDING,
}

/**
 * How far a sync is: [done] of [total] in [step]. The changes are counted in entries of the sending phone's log,
 * whose number comes with each part; [total] is null until it is known, or if there is nothing.
 */
data class SyncProgress(val step: SyncStep, val done: Int, val total: Int? = null)

/**
 * One sync over a [connection] with another phone of the household, both ways (work_plan.md B8 "Protocol"; the
 * messages: [SyncMessage]). Either phone may connect: [call] on the one that did, [awaitHello] and then [answer] or
 * [busy] on the other one.
 *
 * Each part of the changes is merged and its `lastSeq` stored before the next is asked for, so a sync that breaks
 * off goes on from there the next time; reading something twice does no harm. A file that breaks off is asked for
 * again from its start. `MergeRepository.finish` runs once all changes of the other phone are here, before this
 * phone sends its own, so what it corrects reaches the other phone in the same sync.
 *
 * Blocking on the connection: run it on `Dispatchers.IO`, and close the connection to stop it. Any [IOException]
 * means the sync did not finish.
 *
 * @param batchSize how many entries of the log one part may have at most.
 * @param onProgress after each step forward.
 */
class SyncSession(
    private val connection: FrameConnection,
    private val data: SyncData,
    private val batchSize: Int = DEFAULT_BATCH,
    private val maxFrameBytes: Int = TlsTransport.DEFAULT_MAX_FRAME_BYTES,
    private val onProgress: (SyncProgress) -> Unit = {},
) {
    /** The device ID of the other phone, as its certificate says. */
    val peer: String = connection.peerFingerprint

    /** What this session has brought here: rows of the other phone, and files. */
    var received: Int = 0
        private set

    /**
     * The sync, from the phone that connected. Returns false if the other phone is syncing with this one already;
     * throws [SyncRefusedException] if it refuses.
     */
    suspend fun call(): Boolean {
        send(hello())
        when (val answer = receive()) {
            is SyncMessage.Hello -> refusalOf(answer)?.let { throw SyncRefusedException(it) }
            is SyncMessage.Refused -> throw SyncRefusedException(answer.reason)
            SyncMessage.Busy -> return false
            else -> throw unexpected(answer)
        }
        take(endWith = SyncMessage.YourTurn)
        give(until = SyncMessage.Done)
        send(SyncMessage.Done)
        data.synced(peer)
        return true
    }

    /**
     * The first part on the phone that was called: reads the other one's [SyncMessage.Hello]. If the phones cannot
     * sync, says so to the other one and throws [SyncRefusedException]. Then [answer], or [busy].
     */
    suspend fun awaitHello() {
        val hello = receive() as? SyncMessage.Hello ?: throw SyncProtocolException("Expected a hello")
        val refusal = refusalOf(hello) ?: return
        send(SyncMessage.Refused(refusal))
        throw SyncRefusedException(refusal)
    }

    /** After [awaitHello]: this phone syncs with the other one over another connection already. */
    fun busy() = send(SyncMessage.Busy)

    /** After [awaitHello]: the rest of the sync. */
    suspend fun answer() {
        send(hello())
        give(until = SyncMessage.YourTurn)
        take(endWith = SyncMessage.Done)
        val last = receive()
        if (last != SyncMessage.Done) throw unexpected(last)
        data.synced(peer)
    }

    private suspend fun hello(): SyncMessage.Hello = SyncMessage.Hello(
        protocol = PROTOCOL,
        schema = data.schemaVersion(),
        householdId = data.householdId().orEmpty(),
        readUpTo = data.readUpTo(peer),
    )

    private suspend fun refusalOf(hello: SyncMessage.Hello): Refusal? {
        val household = data.householdId()
        return when {
            hello.protocol != PROTOCOL || hello.schema != data.schemaVersion() -> Refusal.VERSION
            household == null || hello.householdId != household -> Refusal.HOUSEHOLD
            !data.isPaired(peer) -> Refusal.NOT_PAIRED
            else -> null
        }
    }

    /** Takes all changes and missing files of the other phone, then says [endWith]. */
    private suspend fun take(endWith: SyncMessage) {
        var after = data.readUpTo(peer)
        var total: Int? = null
        onProgress(SyncProgress(SyncStep.CHANGES, 0))
        do {
            send(SyncMessage.Pull(after, batchSize))
            val message = receive()
            val answer = message as? SyncMessage.Changes ?: throw unexpected(message)
            val batch = answer.batch
            data.take(peer, batch)
            received += batch.rows.size
            after = batch.lastSeq
            // Counted in entries of the other phone's log, as the parts are.
            val all = total ?: answer.entriesBefore.also { total = it }
            val done = (all - answer.entriesAfter).coerceIn(0, all)
            onProgress(SyncProgress(SyncStep.CHANGES, done, all.takeIf { it > 0 }))
        } while (!batch.isLast)
        data.finish()
        val missing = data.missingMedia()
        if (missing.isNotEmpty()) onProgress(SyncProgress(SyncStep.MEDIA, 0, missing.size))
        missing.forEachIndexed { index, asset ->
            if (receiveFile(asset)) received++
            onProgress(SyncProgress(SyncStep.MEDIA, index + 1, missing.size))
        }
        send(endWith)
    }

    /** Gives the other phone what it asks for, until it says [until]. */
    private suspend fun give(until: SyncMessage) {
        var total: Int? = null
        var sent = 0
        onProgress(SyncProgress(SyncStep.SENDING, sent))
        while (true) {
            currentCoroutineContext().ensureActive()
            when (val asked = receive()) {
                is SyncMessage.Pull -> {
                    val batch = changesFitting(asked.after, asked.limit)
                    val before = data.entriesAfter(asked.after)
                    val left = if (batch.isLast) 0 else data.entriesAfter(batch.lastSeq)
                    send(SyncMessage.Changes(batch, entriesBefore = before, entriesAfter = left))
                    val all = total ?: before.also { total = it }
                    sent = (all - left).coerceIn(0, all)
                }
                is SyncMessage.MediaRequest -> sendFile(asked.sha256, data.fileToSend(asked.sha256))
                until -> return
                else -> throw unexpected(asked)
            }
            onProgress(SyncProgress(SyncStep.SENDING, sent, total?.takeIf { it > 0 }))
        }
    }

    /** At most [limit] entries, and fewer if the part would not fit into a frame. */
    private suspend fun changesFitting(after: Long, limit: Int): ChangeBatch {
        var entries = limit.coerceIn(1, MAX_BATCH)
        while (true) {
            val batch = data.changesFor(peer, after, entries)
            val size = encode(SyncMessage.Changes(batch)).length * MAX_BYTES_PER_CHAR
            if (size <= maxFrameBytes || entries == 1) return batch
            entries /= 2
        }
    }

    private fun sendFile(sha256: String, file: File?) {
        val input = file?.let { openOrNull(it) }
        if (file == null || input == null) {
            send(SyncMessage.MediaMissing(sha256))
            return
        }
        val total = file.length()
        input.use {
            val buffer = ByteArray(CHUNK_BYTES)
            var sent = 0L
            do {
                val count = fill(input, buffer)
                sent += count
                val isLast = count < buffer.size || sent >= total
                val chunk = Base64.getEncoder().encodeToString(buffer.copyOf(count))
                send(SyncMessage.MediaChunk(sha256, total, chunk, isLast))
            } while (!isLast)
        }
    }

    /**
     * Asks for the file of [asset] and stores it if its hash is right. Returns whether it is here now. A file larger
     * than the asset says is not taken.
     */
    private suspend fun receiveFile(asset: MediaAssetEntity): Boolean {
        send(SyncMessage.MediaRequest(asset.sha256))
        val temporary = data.newTemporary()
        var isStored = false
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            var isTooLarge = false
            FileOutputStream(temporary).use { output ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    when (val message = receive()) {
                        is SyncMessage.MediaMissing -> return false
                        is SyncMessage.MediaChunk -> {
                            if (message.sha256 != asset.sha256) throw unexpected(message)
                            val bytes = decode(message.data)
                            size += bytes.size
                            isTooLarge = isTooLarge || size > asset.byteSize
                            if (!isTooLarge) {
                                digest.update(bytes)
                                output.write(bytes)
                            }
                            if (message.isLast) break
                        }
                        else -> throw unexpected(message)
                    }
                }
            }
            if (isTooLarge || digest.digest().toHexString() != asset.sha256) return false
            data.store(temporary, asset)
            isStored = true
            return true
        } finally {
            if (!isStored) temporary.delete()
        }
    }

    private fun send(message: SyncMessage) = connection.sendText(encode(message))

    private fun receive(): SyncMessage = connection.receive(SyncMessage.serializer())

    private fun encode(message: SyncMessage): String =
        TlsTransport.DEFAULT_JSON.encodeToString(SyncMessage.serializer(), message)

    private fun decode(base64: String): ByteArray = try {
        Base64.getDecoder().decode(base64)
    } catch (e: IllegalArgumentException) {
        throw SyncProtocolException("A part of a file is not Base64")
    }

    private fun unexpected(message: SyncMessage) =
        SyncProtocolException("Unexpected message: ${message::class.simpleName}")

    companion object {
        /** The version of [SyncMessage]: both phones need the same. */
        const val PROTOCOL = 1

        /** Entries of the log in one part, if the caller does not say otherwise. */
        const val DEFAULT_BATCH = 100

        /** More is never sent at once, whatever the other phone asks for. */
        const val MAX_BATCH = 500

        /** A part of a file: 512 KiB, about 700 KB as Base64 in a frame. */
        const val CHUNK_BYTES = 512 * 1024

        /** UTF-8 needs up to three bytes for a character of Kotlin's strings (a surrogate pair takes two of them). */
        private const val MAX_BYTES_PER_CHAR = 3

        private fun openOrNull(file: File): InputStream? = try {
            FileInputStream(file)
        } catch (e: IOException) {
            null
        }

        /** Reads until [buffer] is full or the stream ends, and returns how much it read. */
        private fun fill(input: InputStream, buffer: ByteArray): Int {
            var count = 0
            while (count < buffer.size) {
                val read = input.read(buffer, count, buffer.size - count)
                if (read < 0) break
                count += read
            }
            return count
        }
    }
}
