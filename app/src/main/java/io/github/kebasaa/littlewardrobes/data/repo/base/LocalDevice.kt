package io.github.kebasaa.littlewardrobes.data.repo.base

import android.content.Context
import android.util.AtomicFile
import io.github.kebasaa.littlewardrobes.data.sync.identity.DeviceIdentity
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcClock
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcStore
import io.github.kebasaa.littlewardrobes.domain.hlc.WallClock
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * This installation's identity in the household and its [clock].
 *
 * Both are kept in one file in `noBackupFilesDir`, which Android never includes in a Google backup
 * or a transfer to a new phone (work_plan.md B8 "Identity"). A restored app therefore starts as a
 * new device; with a copied ID, two phones would pass as one and miss each other's changes.
 *
 * Nothing is read from disk before the first use. Thread-safe. One per app
 * (AppContainer.localDevice).
 *
 * [identity] gives the ID in the app: the fingerprint of the device certificate (WP-9.1). Without
 * it (tests), the random ID in the file is used.
 */
class LocalDevice(
    directory: File,
    wallClock: WallClock = WallClock.System,
    private val identity: (() -> String)? = null,
) {
    private val file = AtomicFile(File(directory, FILE))
    private var cached: State? = null

    /** The only source of timestamps for changes made on this device. */
    val clock: HlcClock = HlcClock(
        deviceId = { id() },
        wallClock = wallClock,
        store = object : HlcStore {
            override fun readLimit(): Long? = state().clockLimit
            override fun writeLimit(wallMillis: Long) = save { it.copy(clockLimit = wallMillis) }
        },
    )

    /**
     * This device's ID, the same until the app is reinstalled: the fingerprint of the device
     * certificate in lower-case hex (`DeviceIdentity`), or the random one without [identity].
     */
    fun id(): String = identity?.invoke() ?: state().deviceId

    @Synchronized
    private fun state(): State = cached ?: (read() ?: create()).also { cached = it }

    @Synchronized
    private fun save(change: (State) -> State) {
        val new = change(state())
        write(new)
        cached = new
    }

    private fun create(): State = State(deviceId = UUID.randomUUID().toString()).also { write(it) }

    /** Null on a fresh install. An unreadable file counts as one: a new device ID is always safe. */
    private fun read(): State? = try {
        Json.decodeFromString<State>(file.readFully().decodeToString())
    } catch (e: FileNotFoundException) {
        null
    } catch (e: SerializationException) {
        null
    }

    private fun write(state: State) {
        val stream = file.startWrite()
        try {
            stream.write(Json.encodeToString(state).encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            throw e
        }
    }

    @Serializable
    private data class State(
        val deviceId: String,
        /** See [HlcStore]. */
        val clockLimit: Long? = null,
    )

    companion object {
        private const val FILE = "local_device.json"

        fun create(context: Context, identity: DeviceIdentity = DeviceIdentity.create(context)): LocalDevice =
            LocalDevice(context.noBackupFilesDir, identity = identity::deviceId)
    }
}
