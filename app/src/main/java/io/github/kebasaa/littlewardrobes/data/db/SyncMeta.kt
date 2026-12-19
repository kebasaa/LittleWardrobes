package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Delete
import androidx.room.Insert
import androidx.room.TypeConverter
import androidx.room.Update
import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The columns every synced table has besides its `id` (work_plan.md B3), embedded in the entity:
 *
 * ```
 * @Serializable
 * @Entity(tableName = "ClothingSizeRecord")
 * data class ClothingSizeRecordEntity(
 *     @PrimaryKey override val id: String,
 *     val childId: String,
 *     val sizeKey: String,
 *     @Embedded override val sync: SyncMeta = SyncMeta.Unsaved,
 * ) : SyncedRow<ClothingSizeRecordEntity> {
 *     override fun withSync(sync: SyncMeta) = copy(sync = sync)
 * }
 * ```
 *
 * Only `SyncedWriter` (changes made on this device) and the merge engine (changes from other
 * devices) fill these in. The database needs [SyncConverters].
 */
@Serializable
data class SyncMeta(
    val householdId: String,
    /** When the row was created. */
    val createdAt: Hlc,
    /** The last change; never older than any of [fieldClocks]. */
    val updatedAt: Hlc,
    /** The device of the last change. */
    val updatedBy: String,
    /** When the row was removed, null if it is live. Queries for the user filter on null. */
    val deletedAt: Hlc?,
    /**
     * The last change of each field, by its name, with [DELETED_AT] for removing and reviving.
     * Contains every field of the row. A field missing here (a column added by a later app
     * version, or an empty one after a merge) counts as older than any change.
     *
     * A key `seen:<device>` is no field: it notes the last change of a device whose values have all been
     * replaced since. So the row says itself which changes it includes (`domain/merge/SeenClocks.kt`).
     */
    val fieldClocks: Map<String, Hlc>,
) {
    companion object {
        /** The key of [deletedAt] in [fieldClocks]. */
        const val DELETED_AT = "deletedAt"

        /** For rows that are not in the database yet: `SyncedWriter.add` replaces it. */
        val Unsaved: SyncMeta = Hlc(wallMillis = 0, counter = 0, deviceId = "unsaved").let { never ->
            SyncMeta(
                householdId = "",
                createdAt = never,
                updatedAt = never,
                updatedBy = never.deviceId,
                deletedAt = null,
                fieldClocks = emptyMap(),
            )
        }
    }
}

/**
 * A row of a synced table (see [SyncMeta] for an example). The entity must be `@Serializable`:
 * its JSON form tells `SyncedWriter` which fields changed, so no field can be forgotten. For
 * that, each column is a property of the entity with the same name (no nested objects besides
 * [sync], no `@SerialName` or `@Transient`).
 */
interface SyncedRow<T : SyncedRow<T>> {
    /** The primary key: `uuidV7()`, or one of `FixedIds`. */
    val id: String
    val sync: SyncMeta

    /** `copy(sync = sync)` */
    fun withSync(sync: SyncMeta): T
}

/**
 * What the DAO of a synced table offers to `SyncedWriter` and the merge engine. The table's
 * `@Dao` interface extends it and overrides [findById] with its own query:
 *
 * ```
 * @Query("SELECT * FROM ClothingSizeRecord WHERE id = :id")
 * override suspend fun findById(id: String): ClothingSizeRecordEntity?
 * ```
 *
 * Repositories never call [insert], [update] and [delete] themselves: the change would not sync.
 */
interface SyncedDao<T : SyncedRow<T>> {
    /** The row with this ID, **also if it is removed**. */
    suspend fun findById(id: String): T?

    @Insert
    suspend fun insert(row: T)

    @Update
    suspend fun update(row: T)

    /** Only for `SyncedWriter.erase`. */
    @Delete
    suspend fun delete(row: T)
}

/** Room converters for the [SyncMeta] columns; registered on the database class. */
class SyncConverters {
    @TypeConverter
    fun hlcToText(hlc: Hlc): String = hlc.toString()

    @TypeConverter
    fun textToHlc(text: String): Hlc = Hlc.parse(text)

    @TypeConverter
    fun fieldClocksToJson(fieldClocks: Map<String, Hlc>): String =
        Json.encodeToString<Map<String, Hlc>>(fieldClocks)

    @TypeConverter
    fun jsonToFieldClocks(json: String): Map<String, Hlc> =
        Json.decodeFromString<Map<String, Hlc>>(json)
}
