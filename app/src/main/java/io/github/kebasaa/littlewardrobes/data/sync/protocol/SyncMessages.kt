package io.github.kebasaa.littlewardrobes.data.sync.protocol

import io.github.kebasaa.littlewardrobes.data.merge.ChangeBatch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * What two phones of the household say to each other in a sync (work_plan.md B8 "Protocol"), one message per frame
 * of a `FrameConnection`. The phone that connects is the caller, the other one the answerer:
 *
 * 1. [Hello] both ways. The answerer may say [Refused] or [Busy] instead.
 * 2. The caller takes: [Pull] → [Changes] until the last part, then [MediaRequest] → [MediaChunk]s or
 *    [MediaMissing] for each file it lacks, then [YourTurn].
 * 3. The answerer takes in the same way and ends with [Done]; the caller answers [Done].
 */
@Serializable
sealed class SyncMessage {
    /**
     * @property protocol [SyncSession.PROTOCOL]; both phones need the same.
     * @property schema the version of the database; both phones need the same, since rows of another one are refused.
     * @property readUpTo how far this phone has read the other one's `ChangeLog` (its `seq`), 0 at first.
     */
    @Serializable
    @SerialName("hello")
    data class Hello(val protocol: Int, val schema: Int, val householdId: String, val readUpTo: Long) : SyncMessage()

    /** The answerer does not sync with the caller; the connection ends. */
    @Serializable
    @SerialName("refused")
    data class Refused(val reason: Refusal) : SyncMessage()

    /** The answerer is syncing with the caller already, over another connection. */
    @Serializable
    @SerialName("busy")
    data object Busy : SyncMessage()

    /** The next part of the changes after [after] (`ChangeBatch.lastSeq`), of at most [limit] entries of the log. */
    @Serializable
    @SerialName("pull")
    data class Pull(val after: Long, val limit: Int) : SyncMessage()

    /**
     * A part of the changes. [entriesBefore] and [entriesAfter]: how many entries of the sender's log were left before
     * and after this part, for a progress bar with a total.
     */
    @Serializable
    @SerialName("changes")
    data class Changes(val batch: ChangeBatch, val entriesBefore: Int = 0, val entriesAfter: Int = 0) : SyncMessage()

    /** The file with this hash, as [MediaChunk]s. */
    @Serializable
    @SerialName("media")
    data class MediaRequest(val sha256: String) : SyncMessage()

    /**
     * A part of a file, in order, Base64. [total] is the size of the whole file in bytes; [isLast] ends it.
     */
    @Serializable
    @SerialName("chunk")
    data class MediaChunk(val sha256: String, val total: Long, val data: String, val isLast: Boolean) : SyncMessage()

    /** This phone does not have the file either. */
    @Serializable
    @SerialName("missing")
    data class MediaMissing(val sha256: String) : SyncMessage()

    /** The caller has taken everything; now the answerer takes. */
    @Serializable
    @SerialName("your_turn")
    data object YourTurn : SyncMessage()

    @Serializable
    @SerialName("done")
    data object Done : SyncMessage()
}

/** Why a phone does not sync with another one. */
@Serializable
enum class Refusal {
    /** Another version of the protocol or of the database: the app needs to be updated on one of them. */
    VERSION,

    /** The phones are in different households. */
    HOUSEHOLD,

    /** The caller is not (or no longer) paired with the answerer. */
    NOT_PAIRED,
}
