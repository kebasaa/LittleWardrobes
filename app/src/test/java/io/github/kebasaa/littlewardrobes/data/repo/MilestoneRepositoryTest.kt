package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MilestoneDomain
import io.github.kebasaa.littlewardrobes.data.db.MilestoneRecordEntity
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MilestoneRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var milestones: MilestoneRepository

    private val day = LocalDate.of(2026, 11, 3)
    private val wave = MilestoneRecordEntity.builtInKey("social.wave")
    private val onDate = MilestoneDetails(Achieved.OnDate(day), "to grandma")
    private val joke = OwnMilestoneDetails("First joke", MilestoneDomain.SOCIAL, "Laughed at it too")

    @Before
    fun createRepository() {
        val mediaStore = MediaStore(
            RuntimeEnvironment.getApplication(),
            MediaFiles(folder.root, phone.wall),
            phone.db.mediaAssetDao(),
            phone.tables,
            phone.writer,
            phone.wall,
        )
        milestones = MilestoneRepository(phone.db, phone.tables, phone.writer, mediaStore)
    }

    private suspend fun only(): MilestoneRecordEntity = milestones.records("anna").first().single()

    private suspend fun record(
        definitionKey: String,
        details: MilestoneDetails,
        attach: List<String> = emptyList(),
    ): MilestoneRecordEntity = checkNotNull(milestones.record("anna", definitionKey, details, attach))

    private suspend fun addAsset(sha256: String, mimeType: String = "image/jpeg"): String = phone.writer.add(
        phone.tables.mediaAssets,
        MediaAssetEntity(FixedIds.mediaAsset(sha256), sha256 = sha256, mimeType = mimeType, byteSize = 1),
    ).id

    private suspend fun assertRefused(attempt: suspend () -> Unit) {
        try {
            attempt()
        } catch (_: IllegalArgumentException) {
            return
        }
        fail("Accepted")
    }

    /** B3: a date or an age, never both. */
    @Test
    fun aDateAnAgeOrARangeIsStored() = runTest {
        val dated = record(wave, onDate)
        assertEquals(listOf(day, null, null), listOf(dated.date, dated.approxAgeMonths, dated.approxAgeMonthsTo))

        val about = record("builtin:gross.crawl", MilestoneDetails(Achieved.AtAge(9)))
        assertEquals(listOf(null, 9, null), listOf(about.date, about.approxAgeMonths, about.approxAgeMonthsTo))

        val between = record("custom:joke", MilestoneDetails(Achieved.AtAge(9, 11)))
        assertEquals(listOf(null, 9, 11), listOf(between.date, between.approxAgeMonths, between.approxAgeMonthsTo))

        assertEquals(
            listOf(onDate.achieved, Achieved.AtAge(9), Achieved.AtAge(9, 11)),
            milestones.records("anna").first().map { it.achieved },
        )
        assertEquals(0, milestones.records("ben").first().size)
    }

    @Test
    fun withoutATimeOrWithAWrongRangeItIsRefused() = runTest {
        val created = record(wave, onDate)
        listOf(
            MilestoneDetails(achieved = null, notes = "some time ago"),
            MilestoneDetails(Achieved.AtAge(-1)),
            MilestoneDetails(Achieved.AtAge(11, 9)),
        ).forEach { details ->
            assertRefused { milestones.record("anna", wave, details) }
            assertRefused { milestones.update(created.id, onDate, details) }
        }
        assertEquals(onDate, only().details)
    }

    @Test
    fun changingTheDateToAnAgeLeavesNothingOfTheDate() = runTest {
        val created = record(wave, onDate)

        val aged = milestones.update(created.id, onDate, onDate.copy(achieved = Achieved.AtAge(9, 11)))!!
        assertEquals(listOf(null, 9, 11), listOf(aged.date, aged.approxAgeMonths, aged.approxAgeMonthsTo))

        val dated = milestones.update(created.id, aged.details, onDate)!!
        assertEquals(listOf(day, null, null), listOf(dated.date, dated.approxAgeMonths, dated.approxAgeMonthsTo))
    }

    @Test
    fun onlyTheChangedFieldGetsANewClock() = runTest {
        val created = record(wave, onDate)
        assertEquals(created, milestones.update(created.id, onDate, onDate))

        val changed = milestones.update(created.id, onDate, onDate.copy(notes = "to the neighbour"))!!
        val later = changed.sync.fieldClocks.filter { (field, clock) -> clock != created.sync.fieldClocks[field] }
        assertEquals(mapOf("notes" to changed.sync.updatedAt), later)
    }

    /** The other parent's change arrives while the form is open here. */
    @Test
    fun savingKeepsWhatAnotherPhoneChangedInTheMeantime() = runTest {
        val created = record(wave, onDate)
        phone.writer.update(phone.tables.milestoneRecords, created.id) { it.copy(notes = "to the cat") }

        milestones.update(created.id, onDate, onDate.copy(achieved = Achieved.OnDate(day.minusDays(1))))

        assertEquals(MilestoneDetails(Achieved.OnDate(day.minusDays(1)), "to the cat"), only().details)
    }

    /** Merging field by field can leave a record with both or neither; saving it puts it right. */
    @Test
    fun aRecordWithBothOrNeitherIsReadAndRepaired() = runTest {
        val id = record(wave, onDate).id
        phone.writer.update(phone.tables.milestoneRecords, id) { it.copy(approxAgeMonths = 9) }
        assertEquals(Achieved.OnDate(day), only().achieved)
        val repaired = milestones.update(id, only().details, MilestoneDetails(Achieved.OnDate(day.minusDays(1))))!!
        assertNull(repaired.approxAgeMonths)

        phone.writer.update(phone.tables.milestoneRecords, id) { it.copy(date = null) }
        assertNull(only().achieved)
        milestones.update(id, onDate, onDate)
        assertEquals(Achieved.OnDate(day), only().achieved)

        // An end that is not after the start says nothing more than the start.
        phone.writer.update(phone.tables.milestoneRecords, id) {
            it.copy(date = null, approxAgeMonths = 9, approxAgeMonthsTo = 7)
        }
        assertEquals(Achieved.AtAge(9), only().achieved)
    }

    /** Two parents before a sync: both phones make the same row, so that the merge sees one. */
    @Test
    fun aMilestoneHasOneRecordPerChild() = runTest {
        val first = record(wave, onDate)
        assertEquals(FixedIds.milestoneRecord("anna", wave), first.id)

        assertNull(milestones.record("anna", wave, MilestoneDetails(Achieved.AtAge(9)), listOf(addAsset("aa"))))
        assertEquals(first, only())
        assertEquals(0, milestones.media(first.id).first().size)

        assertNotNull(milestones.record("ben", wave, onDate))
        assertEquals(first, only())
    }

    @Test
    fun aRemovedOneStartsAnewWhenItIsRecordedAgain() = runTest {
        val first = record(wave, onDate, attach = listOf(addAsset("aa")))
        milestones.remove(first.id)

        val again = record(wave, MilestoneDetails(Achieved.AtAge(9)), attach = listOf(addAsset("bb")))

        assertEquals(first.id, again.id)
        assertEquals(MilestoneDetails(Achieved.AtAge(9)), only().details)
        assertEquals(listOf("bb"), milestones.media(first.id).first().map { it.asset.sha256 })
    }

    @Test
    fun aRemovedRecordComesBackWithItsPhotosAndVideos() = runTest {
        val video = addAsset("bb", "video/mp4")
        val created = record(wave, onDate, attach = listOf(addAsset("aa"), video))

        assertTrue(milestones.remove(created.id))
        assertEquals(0, milestones.records("anna").first().size)
        assertNotNull(phone.db.milestoneRecordDao().findById(created.id)!!.sync.deletedAt)
        assertNull(milestones.update(created.id, onDate, onDate.copy(notes = null)))

        milestones.restore(created.id)
        assertEquals(onDate, only().details)
        assertEquals(listOf("aa", "bb"), milestones.media(created.id).first().map { it.asset.sha256 })
    }

    @Test
    fun photosAreAttachedAndDetachedWhenItIsSaved() = runTest {
        val created = record(wave, onDate, attach = listOf(addAsset("aa"), addAsset("bb")))
        val first = milestones.media(created.id).first().first()

        milestones.update(
            created.id,
            onDate,
            onDate,
            attach = listOf(addAsset("cc")),
            detach = listOf(first.linkId),
        )

        assertEquals(listOf("bb", "cc"), milestones.media(created.id).first().map { it.asset.sha256 })
    }

    @Test
    fun theFilesOfAFormAreFoundInTheirOrder() = runTest {
        val b = addAsset("bb")
        val a = addAsset("aa")
        assertEquals(listOf("aa", "bb"), milestones.addedMedia(listOf(a, "unknown", b)).first().map { it.sha256 })
        assertEquals(emptyList<MediaAssetEntity>(), milestones.addedMedia(emptyList()).first())
    }

    @Test
    fun anOwnMilestoneIsAddedAndChanged() = runTest {
        assertRefused { milestones.addOwn(joke.copy(name = " ")) }
        val added = milestones.addOwn(joke)
        assertEquals(joke, added.details)

        // Another phone changes the name, this one the domain.
        phone.writer.update(phone.tables.milestoneDefinitions, added.id) { it.copy(name = "First real joke") }
        milestones.updateOwn(added.id, joke, joke.copy(domain = MilestoneDomain.LANGUAGE))

        assertEquals(
            joke.copy(name = "First real joke", domain = MilestoneDomain.LANGUAGE),
            milestones.ownMilestones.first().single().details,
        )
        assertRefused { milestones.updateOwn(added.id, joke, joke.copy(name = "")) }
    }

    @Test
    fun archivingAnOwnMilestoneKeepsItsRecords() = runTest {
        val id = milestones.addOwn(joke).id
        val record = record(MilestoneRecordEntity.customKey(id), onDate)

        milestones.archiveOwn(id)
        val archivedAt = milestones.ownMilestones.first().single().archivedAt
        assertNotNull(archivedAt)
        assertEquals(record, only())

        // A second time changes nothing.
        milestones.archiveOwn(id)
        assertEquals(archivedAt, milestones.ownMilestones.first().single().archivedAt)

        milestones.unarchiveOwn(id)
        assertNull(milestones.ownMilestones.first().single().archivedAt)
    }
}
