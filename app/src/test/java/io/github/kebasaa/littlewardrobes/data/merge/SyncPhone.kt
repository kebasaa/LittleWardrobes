package io.github.kebasaa.littlewardrobes.data.merge

import androidx.room.Room
import io.github.kebasaa.littlewardrobes.data.db.AppDatabase
import io.github.kebasaa.littlewardrobes.data.db.ChangeLogEntity
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.DatabaseSyncStore
import io.github.kebasaa.littlewardrobes.data.db.MeasurementEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncConflictEntity
import io.github.kebasaa.littlewardrobes.data.db.SyncedTables
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.repo.ErasureRepository
import io.github.kebasaa.littlewardrobes.data.repo.PregnancyRepository
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedWriter
import io.github.kebasaa.littlewardrobes.domain.hlc.FakeHlcStore
import io.github.kebasaa.littlewardrobes.domain.hlc.FakeWallClock
import io.github.kebasaa.littlewardrobes.domain.hlc.HlcClock
import java.io.ByteArrayInputStream
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/** A phone that can sync. [id] is also its device ID. */
class SyncPhone(val id: String, val db: AppDatabase, val mediaFolder: File) {
    val wall = FakeWallClock(1_000)
    val clock = HlcClock({ id }, wall, FakeHlcStore())
    val tables = SyncedTables(db)
    val writer = SyncedWriter(DatabaseSyncStore(db, clock), clock)
    val mediaFiles = MediaFiles(mediaFolder, wall)
    val mediaStore = MediaStore(
        RuntimeEnvironment.getApplication(),
        mediaFiles,
        db.mediaAssetDao(),
        tables,
        writer,
        wall,
    )
    val pregnancies = PregnancyRepository(db, tables, writer, mediaStore)
    val erasure = ErasureRepository(db, tables, writer, mediaStore)
    val merge = MergeRepository(db, tables, writer, clock, pregnancies)
    val changes = ChangeSource(db, tables)
    val questions = DeletionQuestionRepository(db, erasure)

    /** How far this phone has read the changes of each other one. */
    val cursors = mutableMapOf<String, Long>()

    suspend fun addChild(id: String, name: String? = null, photoAssetId: String? = null): ChildEntity =
        writer.add(tables.children, ChildEntity(id, name, birthDate = day, photoAssetId = photoAssetId))

    suspend fun rename(childId: String, name: String?) {
        writer.update(tables.children, childId) { it.copy(name = name) }
    }

    suspend fun measure(id: String, childId: String, heightCm: Double = 60.0): MeasurementEntity =
        writer.add(tables.measurements, MeasurementEntity(id, childId, day, heightCm = heightCm))

    suspend fun addPhoto(content: String): MediaAssetEntity =
        mediaStore.importFrom("image/jpeg", "photo.jpg") { ByteArrayInputStream(content.toByteArray()) }

    /** Null if there is no such row, or if it was removed. */
    suspend fun child(id: String): ChildEntity? = db.childDao().findById(id)?.takeIf { it.sync.deletedAt == null }

    suspend fun isStored(table: String, id: String): Boolean =
        tables.all.single { it.name == table }.findVersion(id) != null

    suspend fun rows(): Set<TableRow> = MergeRepository.rowsOf(db).toSet()

    suspend fun log(): List<ChangeLogEntity> = db.changeLogDao().findAfterSeq(0, limit = 100_000)

    suspend fun conflicts(): List<SyncConflictEntity> = db.syncConflictDao().observeOpen().first()

    /** Takes everything that [other] has and this phone does not know, in small parts. */
    suspend fun receiveFrom(other: SyncPhone): List<MergeReport> {
        val reports = mutableListOf<MergeReport>()
        do {
            val read = other.changes.read(cursors[other.id] ?: 0L, forDevice = id, limit = 3)
            // As it comes through the network.
            val batch = Json.decodeFromString<ChangeBatch>(Json.encodeToString(ChangeBatch.serializer(), read))
            reports += merge.apply(batch)
            cursors[other.id] = batch.lastSeq
        } while (!batch.isLast)
        merge.finish()
        return reports
    }

    companion object {
        val day: LocalDate = LocalDate.of(2026, 9, 25)
    }
}

/** Phones for one test: `@get:Rule val phones = SyncPhones()` in a Robolectric test. */
class SyncPhones : ExternalResource() {
    private val all = mutableListOf<SyncPhone>()

    /** @param file to keep the database after it was closed, for a restart. Otherwise it is in memory. */
    fun add(id: String, file: String? = null): SyncPhone {
        val context = RuntimeEnvironment.getApplication()
        val database = if (file == null) {
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        } else {
            AppDatabase.create(context, file)
        }
        val mediaFolder = File(context.cacheDir, "media-$id").apply { mkdirs() }
        return SyncPhone(id, database, mediaFolder).also { all += it }
    }

    /** [phone] at a time after everything that has happened on the others. */
    fun later(phone: SyncPhone): SyncPhone = phone.apply { wall.now = all.maxOf { it.wall.now } + 1_000 }

    override fun after() = all.forEach { it.db.close() }
}

/** A sync between two phones, in both directions. */
suspend fun sync(one: SyncPhone, other: SyncPhone): List<MergeReport> = other.receiveFrom(one) + one.receiveFrom(other)

/** Until nobody has anything new. What `finish` corrects on one phone has to reach the others too. */
suspend fun syncAll(vararg phones: SyncPhone) {
    repeat(3) {
        for (one in phones) for (other in phones) if (one.id < other.id) sync(one, other)
    }
}
