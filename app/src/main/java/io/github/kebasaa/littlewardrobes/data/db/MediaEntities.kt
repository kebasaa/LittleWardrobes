@file:UseSerializers(LocalDateTimeSerializer::class)

package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * A photo or video file (work_plan.md B4). The [id] is `FixedIds.mediaAsset(sha256)`, so the same
 * file added twice, or on two phones, is one row.
 */
@Serializable
@Entity(tableName = Tables.MEDIA_ASSET)
data class MediaAssetEntity(
    @PrimaryKey override val id: String,
    /** Lower-case hex. */
    val sha256: String,
    /** E.g. `image/jpeg` or `video/mp4`. */
    val mimeType: String,
    val originalFileName: String? = null,
    val byteSize: Long,
    /** As the camera noted it, without a time zone. */
    val takenAt: LocalDateTime? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<MediaAssetEntity> {
    override fun withSync(sync: SyncMeta): MediaAssetEntity = copy(sync = sync)
}

/** Attaches an asset to a record. */
@Serializable
@Entity(
    tableName = Tables.MEDIA_LINK,
    indices = [Index("ownerTable", "ownerId", "deletedAt"), Index("assetId")],
)
data class MediaLinkEntity(
    @PrimaryKey override val id: String,
    val assetId: String,
    /** One of [Tables]. */
    val ownerTable: String,
    val ownerId: String,
    val role: MediaRole = MediaRole.PICTURE,
    val caption: String? = null,
    val sortOrder: Int = 0,
    @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
) : SyncedRow<MediaLinkEntity> {
    override fun withSync(sync: SyncMeta): MediaLinkEntity = copy(sync = sync)
}
