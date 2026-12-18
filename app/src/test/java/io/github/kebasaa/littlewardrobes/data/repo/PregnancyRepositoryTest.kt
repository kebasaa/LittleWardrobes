package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.DueDateBasis
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.InventoryLineEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaRole
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntryKind
import io.github.kebasaa.littlewardrobes.data.db.PregnancyStatus
import io.github.kebasaa.littlewardrobes.data.db.SyncMeta
import io.github.kebasaa.littlewardrobes.data.db.SyncedRow
import io.github.kebasaa.littlewardrobes.data.media.MediaFiles
import io.github.kebasaa.littlewardrobes.data.media.MediaStore
import io.github.kebasaa.littlewardrobes.data.repo.base.SyncedTable
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class PregnancyRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    /** The other parent's phone. */
    @get:Rule
    val otherPhone = AppDatabaseRule("other")

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var pregnancies: PregnancyRepository
    private lateinit var otherPregnancies: PregnancyRepository

    private val day = LocalDate.of(2026, 9, 25)
    private val dueDate = LocalDate.of(2027, 4, 7)
    private val checkup = PregnancyEntryDetails(day, PregnancyEntryKind.CHECKUP)

    @Before
    fun createRepositories() {
        pregnancies = repositoryOn(phone)
        otherPregnancies = repositoryOn(otherPhone)
    }

    private fun repositoryOn(phone: AppDatabaseRule): PregnancyRepository {
        val files = MediaFiles(folder.newFolder(), phone.wall)
        val mediaStore = MediaStore(
            RuntimeEnvironment.getApplication(),
            files,
            phone.db.mediaAssetDao(),
            phone.tables,
            phone.writer,
            phone.wall,
        )
        return PregnancyRepository(phone.db, phone.tables, phone.writer, mediaStore)
    }

    private suspend fun babies(id: String, on: AppDatabaseRule = phone): List<ChildEntity> =
        on.db.childDao().observeByPregnancy(id).first()

    /** The numbers of the babies that are counted: not archived. */
    private suspend fun counted(id: String, on: AppDatabaseRule = phone): List<Int?> =
        babies(id, on).filter { it.archivedAt == null }.map { it.babyIndex }

    private suspend fun profile(id: String): PregnancyProfile = checkNotNull(pregnancies.pregnancy(id).first())

    private suspend fun onlyEntry(id: String): PregnancyEntry = pregnancies.entries(id).first().single()

    private suspend fun addAsset(sha256: String): String = phone.writer.add(
        phone.tables.mediaAssets,
        MediaAssetEntity(FixedIds.mediaAsset(sha256), sha256 = sha256, mimeType = "image/jpeg", byteSize = 1),
    ).id

    // The pregnancy and its babies

    @Test
    fun nothingHasToBeFilledIn() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id

        assertEquals(PregnancyDetails(names = listOf(null)), profile(id).details)
        assertEquals(listOf(FixedIds.expectedBaby(id, 1)), babies(id).map { it.id })
        assertNull(babies(id).single().birthDate)
        assertEquals(listOf(id), pregnancies.ongoing.first().map { it.pregnancy.id })
    }

    @Test
    fun twinsHaveAProfileEach() = runTest {
        val details = PregnancyDetails(dueDate, DueDateBasis.ULTRASOUND, 2, names = listOf(null, "Mia"), note = "a")
        val id = pregnancies.create(details).id

        assertEquals(details, profile(id).details)
        assertEquals(listOf(1, 2), counted(id))
        assertEquals(listOf(null, "Mia"), babies(id).map { it.name })
    }

    /** For the child form, where a date in the future is the due date (CHD-09). */
    @Test
    fun theGenderCanBeKnownFromTheStart() = runTest {
        val one = pregnancies.create(PregnancyDetails(dueDate, names = listOf("Mia")), listOf(Gender.GIRL)).id
        assertEquals(listOf("Mia" to Gender.GIRL), babies(one).map { it.name to it.gender })

        val twins = pregnancies.create(PregnancyDetails(babyCount = 2), listOf(Gender.BOY)).id
        assertEquals(listOf(Gender.BOY, Gender.NEUTRAL), babies(twins).map { it.gender })
    }

    @Test
    fun anImpossibleNumberOfBabiesIsRefused() = runTest {
        listOf(0, PregnancyRepository.MAX_BABIES + 1).forEach { count ->
            try {
                pregnancies.create(PregnancyDetails(babyCount = count))
                fail("Accepted")
            } catch (_: IllegalArgumentException) {
                // As it should be.
            }
        }
        assertEquals(emptyList<PregnancyProfile>(), pregnancies.ongoing.first())
    }

    /** B11: the profile of a baby that is no longer counted is kept with its wardrobe. */
    @Test
    fun loweringAndRaisingTheNumberKeepsNameAndWardrobe() = runTest {
        val two = PregnancyDetails(babyCount = 2, names = listOf("Ben", "Mia"))
        val one = PregnancyDetails(babyCount = 1, names = listOf("Ben"))
        val id = pregnancies.create(two).id
        val mia = FixedIds.expectedBaby(id, 2)
        val line = phone.writer.add(phone.tables.inventoryLines, InventoryLineEntity("line", mia, "item", "eu56"))

        pregnancies.update(id, two, one)
        assertEquals(one, profile(id).details)
        assertEquals(listOf(1), counted(id))
        assertEquals(2, babies(id).size)

        // The form knows nothing of the name it once had.
        pregnancies.update(id, one, PregnancyDetails(babyCount = 3, names = listOf("Ben", null, null)))
        assertEquals(listOf("Ben", "Mia", null), profile(id).names)
        assertEquals(listOf(1, 2, 3), counted(id))
        assertEquals(line, phone.db.inventoryLineDao().findById("line"))
    }

    /** B11: the parents choose, and everything stays with the baby it belongs to. */
    @Test
    fun theFirstOfTwoBabiesCanBeSetAsideAndBroughtBack() = runTest {
        val two = PregnancyDetails(babyCount = 2, names = listOf("Ben", "Mia"))
        val onlyMia = PregnancyDetails(babyCount = 1, names = listOf("Mia"), setAside = setOf(1))
        val id = pregnancies.create(two).id
        val ben = FixedIds.expectedBaby(id, 1)
        val line = phone.writer.add(phone.tables.inventoryLines, InventoryLineEntity("line", ben, "item", "eu56"))
        val mia = babies(id)[1]

        pregnancies.update(id, two, onlyMia)
        assertEquals(onlyMia, profile(id).details)
        assertEquals(listOf(2), profile(id).babyNumbers)
        assertEquals("Ben", profile(id).nameOf(1))
        assertEquals(listOf(2), counted(id))
        assertEquals(mia, babies(id)[1])
        assertEquals(listOf(mia), phone.db.childDao().observeExpectedBabies().first())
        // Nothing left to do after a merge either.
        pregnancies.alignBabies(id)
        assertEquals(listOf(2), counted(id))

        // The form shows an empty name for the baby that comes back.
        pregnancies.update(id, onlyMia, PregnancyDetails(babyCount = 2, names = listOf(null, "Mia")))
        assertEquals(two, profile(id).details)
        assertEquals(line, phone.db.inventoryLineDao().findById("line"))
    }

    @Test
    fun theMiddleOfThreeBabiesCanBeSetAside() = runTest {
        val three = PregnancyDetails(babyCount = 3, names = listOf(null, "Mia", null))
        val id = pregnancies.create(three).id
        val two = PregnancyDetails(babyCount = 2, names = listOf(null, "Ben"), setAside = setOf(2))
        pregnancies.update(id, three, two)
        assertEquals(two, profile(id).details)
        assertEquals(listOf(null, "Mia", "Ben"), babies(id).map { it.name })
        assertEquals(listOf(1, 3), counted(id))
    }

    /** The number stays the same, so the stored one says nothing about the change. */
    @Test
    fun theOtherBabyCanBeChosenInstead() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        val second = PregnancyDetails(setAside = setOf(1))
        pregnancies.update(id, PregnancyDetails(babyCount = 2), second)
        pregnancies.update(id, second, PregnancyDetails())
        assertEquals(listOf(1), profile(id).babyNumbers)
        assertEquals(listOf(1), counted(id))
    }

    @Test
    fun onlyWhatWasChangedIsSaved() = runTest {
        val before = PregnancyDetails(dueDate, DueDateBasis.LAST_PERIOD, names = listOf(null), note = "a")
        val id = pregnancies.create(before).id
        // Meanwhile, from the other phone.
        phone.writer.update(phone.tables.pregnancies, id) { it.copy(note = "b") }
        phone.writer.update(phone.tables.children, FixedIds.expectedBaby(id, 1)) { it.copy(name = "Mia") }

        val corrected = before.copy(dueDate = dueDate.minusDays(4), dueDateBasis = DueDateBasis.ULTRASOUND)
        pregnancies.update(id, before, corrected)

        assertEquals(corrected.copy(note = "b", names = listOf("Mia")), profile(id).details)
    }

    @Test
    fun aNameCanBeGivenAndTakenBack() = runTest {
        val unnamed = PregnancyDetails(names = listOf(null))
        val named = PregnancyDetails(names = listOf("Mia"))
        val id = pregnancies.create(unnamed).id
        pregnancies.update(id, unnamed, named)
        assertEquals(listOf("Mia"), profile(id).names)
        pregnancies.update(id, named, unnamed)
        assertEquals(listOf(null), profile(id).names)
    }

    @Test
    fun afterABirthTheBabiesAreLeftAlone() = runTest {
        val before = PregnancyDetails(names = listOf(null))
        val id = pregnancies.create(before).id
        phone.writer.update(phone.tables.pregnancies, id) { it.copy(status = PregnancyStatus.BORN) }
        phone.writer.update(phone.tables.children, FixedIds.expectedBaby(id, 1)) { it.copy(birthDate = dueDate) }

        pregnancies.update(id, before, PregnancyDetails(babyCount = 2, names = listOf("Mia", null), note = "n"))

        assertEquals(PregnancyDetails(names = listOf(null), note = "n"), profile(id).details)
        assertEquals(1, babies(id).size)
    }

    // Two phones

    /**
     * Brings the row [id] from [from] to [to] the way the merge engine will (work_plan.md B8): for each
     * field, the later change counts.
     */
    private suspend fun <T : SyncedRow<T>> mergeRow(from: SyncedTable<T>, to: SyncedTable<T>, id: String) {
        val theirs = from.dao.findById(id) ?: return
        val mine = to.dao.findById(id)
        if (mine == null) {
            to.dao.insert(theirs)
            return
        }
        val theirFields = from.fieldsOf(theirs)
        val fields = to.fieldsOf(mine).mapValues { (field, value) ->
            val isTheirsLater = theirs.sync.fieldClocks.getValue(field) > mine.sync.fieldClocks.getValue(field)
            if (isTheirsLater) theirFields.getValue(field) else value
        }
        val clocks = mine.sync.fieldClocks.mapValues { (field, clock) ->
            maxOf(clock, theirs.sync.fieldClocks.getValue(field))
        }
        val sync = mine.sync.copy(updatedAt = clocks.values.max(), fieldClocks = clocks)
        val json = JsonObject(
            fields + ("id" to JsonPrimitive(id)) + ("sync" to Json.encodeToJsonElement(SyncMeta.serializer(), sync)),
        )
        to.dao.update(Json.decodeFromJsonElement(to.serializer, json))
    }

    /** Both phones know everything afterwards. */
    private suspend fun sync(id: String) {
        val babyIds = (1..PregnancyRepository.MAX_BABIES).map { FixedIds.expectedBaby(id, it) }
        listOf(phone to otherPhone, otherPhone to phone).forEach { (from, to) ->
            mergeRow(from.tables.pregnancies, to.tables.pregnancies, id)
            babyIds.forEach { mergeRow(from.tables.children, to.tables.children, it) }
        }
    }

    /** @param setAside the babies set aside afterwards. */
    private suspend fun change(
        phone: AppDatabaseRule,
        id: String,
        from: Int,
        to: Int,
        name: String? = null,
        setAside: Set<Int> = emptySet(),
    ) {
        val repository = if (phone === otherPhone) otherPregnancies else pregnancies
        val before = PregnancyDetails(babyCount = from, names = List(from) { null })
        val names = List(to) { index -> name.takeIf { index == to - 1 } }
        val after = PregnancyDetails(babyCount = to, names = names, setAside = setAside)
        // Later than everything before on either phone.
        phone.wall.now = maxOf(this.phone.wall.now, otherPhone.wall.now) + 1_000
        repository.update(id, before, after)
    }

    /** "Done when" of WP-5.3: one profile per baby. */
    @Test
    fun twoPhonesThatRaiseTheNumberMeanTheSameBaby() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        sync(id)

        change(phone, id, from = 1, to = 2, name = "Mia")
        change(otherPhone, id, from = 1, to = 3)
        sync(id)
        pregnancies.alignBabies(id)
        otherPregnancies.alignBabies(id)

        listOf(phone, otherPhone).forEach { on ->
            assertEquals(listOf(1, 2, 3).map { FixedIds.expectedBaby(id, it) }, babies(id, on).map { it.id })
            assertEquals(listOf(1, 2, 3), counted(id, on))
        }
    }

    @Test
    fun theLaterNumberCountsIfOnePhoneLowersAndTheOtherRaisesIt() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2, names = listOf(null, null))).id
        sync(id)

        change(phone, id, from = 2, to = 1)
        change(otherPhone, id, from = 2, to = 3)
        sync(id)
        // The first phone has archived baby 2, and the other one has not touched it.
        assertEquals(listOf(1, 3), counted(id))
        assertEquals(listOf(1, 2, 3), profile(id).babyNumbers)
        pregnancies.alignBabies(id)
        assertEquals(listOf(1, 2, 3), counted(id))

        sync(id)
        change(phone, id, from = 3, to = 4)
        change(otherPhone, id, from = 3, to = 1)
        sync(id)
        otherPregnancies.alignBabies(id)
        assertEquals(listOf(1), counted(id, otherPhone))
        assertEquals(4, babies(id, otherPhone).size)
    }

    /** Each phone has set aside the baby that the other one kept. The later choice counts on both. */
    @Test
    fun theLaterChoiceCountsIfTwoPhonesSetAsideDifferentBabies() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        sync(id)

        change(phone, id, from = 2, to = 1, setAside = setOf(2))
        change(otherPhone, id, from = 2, to = 1, setAside = setOf(1))
        sync(id)
        assertEquals(emptyList<Int?>(), counted(id))
        // The right baby is shown even before anything is aligned.
        assertEquals(listOf(2), profile(id).babyNumbers)

        pregnancies.alignBabies(id)
        otherPregnancies.alignBabies(id)
        listOf(phone, otherPhone).forEach { assertEquals(listOf(2), counted(id, it)) }
        sync(id)
        listOf(phone, otherPhone).forEach { assertEquals(listOf(2), counted(id, it)) }
    }

    @Test
    fun theChosenBabyStaysIfTheOtherPhoneAddedOne() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        sync(id)

        change(otherPhone, id, from = 2, to = 3)
        change(phone, id, from = 2, to = 1, setAside = setOf(1))
        sync(id)
        pregnancies.alignBabies(id)
        otherPregnancies.alignBabies(id)
        listOf(phone, otherPhone).forEach { assertEquals(listOf(2), counted(id, it)) }
    }

    @Test
    fun babiesWhoseProfilesHaveNotArrivedYetAreCounted() {
        assertEquals(listOf(1, 2), countedBabies(emptyList(), babyCount = 2))
        assertEquals(listOf(1), countedBabies(emptyList(), babyCount = 0))
        val second = ChildEntity(FixedIds.expectedBaby("p", 2), pregnancyId = "p", babyIndex = 2)
        assertEquals(listOf(2), countedBabies(listOf(second), babyCount = 1))
        assertEquals(listOf(1, 2, 3), countedBabies(listOf(second), babyCount = 3))
    }

    /** A child can be archived after its birth, which is no statement about the pregnancy. */
    @Test
    fun aBornBabyIsCountedEvenIfItsProfileIsArchived() {
        val first = ChildEntity(FixedIds.expectedBaby("p", 1), pregnancyId = "p", babyIndex = 1)
        val born = ChildEntity(
            FixedIds.expectedBaby("p", 2),
            birthDate = dueDate,
            pregnancyId = "p",
            babyIndex = 2,
            archivedAt = Instant.EPOCH,
        )
        val setAside = first.copy(archivedAt = Instant.EPOCH)
        assertEquals(listOf(2), countedBabies(listOf(setAside, born), babyCount = 1))
    }

    @Test
    fun aligningChangesNothingIfEverythingFits() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        val before = babies(id)
        pregnancies.alignBabies(id)
        assertEquals(before, babies(id))
    }

    // Closing

    @Test
    fun aClosedRecordLeavesTheProfilesAndCanBeReopened() = runTest {
        val id = pregnancies.create(PregnancyDetails(dueDate, babyCount = 2, note = "a")).id
        val entry = pregnancies.addEntry(id, checkup)
        val babies = babies(id)

        pregnancies.close(id, day, "b")
        assertEquals(emptyList<PregnancyProfile>(), pregnancies.ongoing.first())
        val closed = pregnancies.notOngoing.first().single().pregnancy
        assertEquals(PregnancyStatus.CLOSED, closed.status)
        assertEquals(day, closed.endDate)
        assertEquals("a\nb", closed.note)
        assertEquals(babies, babies(id))
        assertEquals(entry.id, onlyEntry(id).id)
        assertEquals(emptyList<ChildEntity>(), phone.db.childDao().observeExpectedBabies().first())

        pregnancies.reopen(id)
        val open = pregnancies.ongoing.first().single().pregnancy
        assertNull(open.endDate)
        assertEquals(emptyList<PregnancyProfile>(), pregnancies.notOngoing.first())
        assertEquals(babies, phone.db.childDao().observeExpectedBabies().first())
    }

    @Test
    fun closingNeedsNeitherDateNorNote() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        pregnancies.close(id)
        val closed = pregnancies.notOngoing.first().single().pregnancy
        assertNull(closed.endDate)
        assertNull(closed.note)
    }

    @Test
    fun onlyAClosedRecordCanBeReopened() = runTest {
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity("p", status = PregnancyStatus.BORN, endDate = day))
        pregnancies.reopen("p")
        pregnancies.close("p")
        assertEquals(PregnancyStatus.BORN, profile("p").pregnancy.status)
        assertEquals(day, profile("p").pregnancy.endDate)
    }

    // Entries

    @Test
    fun anEntryKeepsEveryValueAsEntered() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        val details = PregnancyEntryDetails(
            date = day,
            kind = PregnancyEntryKind.CHECKUP,
            title = "Week 12",
            provider = "Dr Weber",
            notes = "All questions answered",
            motherWeightKg = 64.2,
            bloodPressureSystolic = 118,
            bloodPressureDiastolic = 76,
            fundalHeightCm = 12.5,
            babies = mapOf(
                1 to BabyValues(152, 14, 54.1, 18.3, 68.0, 55.5, 7.1, "head down"),
                2 to BabyValues(heartRateBpm = 148),
            ),
        )
        pregnancies.addEntry(id, details)
        assertEquals(details, onlyEntry(id).details)
    }

    @Test
    fun onlyChangedValuesOfAnEntryAreSaved() = runTest {
        val id = pregnancies.create(PregnancyDetails(babyCount = 2)).id
        val before = checkup.copy(motherWeightKg = 64.0, babies = mapOf(1 to BabyValues(heartRateBpm = 150)))
        val entry = pregnancies.addEntry(id, before).id
        phone.writer.update(phone.tables.pregnancyEntries, entry) { it.copy(notes = "from the other phone") }

        val after = before.copy(
            motherWeightKg = null,
            babies = mapOf(1 to BabyValues(heartRateBpm = 152), 2 to BabyValues(position = "head up")),
        )
        pregnancies.updateEntry(entry, before, after)
        assertEquals(after.copy(notes = "from the other phone"), onlyEntry(id).details)

        // Everything taken out again: the babies have no values.
        pregnancies.updateEntry(entry, after, checkup)
        assertEquals(checkup.copy(notes = "from the other phone"), onlyEntry(id).details)
    }

    @Test
    fun aValueMustBeAboveZero() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        listOf(
            checkup.copy(motherWeightKg = 0.0),
            checkup.copy(babies = mapOf(1 to BabyValues(heartRateBpm = -1))),
        ).forEach { details ->
            try {
                pregnancies.addEntry(id, details)
                fail("Accepted")
            } catch (_: IllegalArgumentException) {
                // As it should be.
            }
        }
        assertEquals(emptyList<PregnancyEntry>(), pregnancies.entries(id).first())
    }

    /** CHD-08, PREG-14: the icon until the parents choose, and their choice stays. */
    @Test
    fun aPictureIsTheProfilePhotoOnlyOnceItIsChosen() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val scan = addAsset("aa")
        val entry = pregnancies.addEntry(id, checkup, listOf(NewMedia(scan, MediaRole.PICTURE, "Waving"))).id
        assertNull(profile(id).picture)

        pregnancies.choosePhoto(id, 1, scan)
        assertEquals(scan, profile(id).picture?.id)
        pregnancies.addEntry(
            id,
            checkup.copy(date = day.plusDays(1)),
            listOf(NewMedia(addAsset("bb"), MediaRole.PICTURE)),
        )
        pregnancies.removeEntry(entry)
        assertEquals(scan, profile(id).picture?.id)

        pregnancies.choosePhoto(id, 1, null)
        assertNull(profile(id).picture)
    }

    /** Where only one picture fits: the first baby that is counted and has a photo. */
    @Test
    fun twinsHaveTheirOwnPhotoAndGender() = runTest {
        val two = PregnancyDetails(babyCount = 2, names = listOf(null, null))
        val id = pregnancies.create(two, listOf(Gender.GIRL, Gender.BOY)).id
        val (a, b) = listOf(addAsset("aa"), addAsset("bb"))
        assertEquals(Gender.NEUTRAL, profile(id).gender)

        pregnancies.choosePhoto(id, 2, b)
        assertEquals(listOf(null, b), profile(id).babies.map { it.photo?.id })
        assertEquals(b, profile(id).picture?.id)
        pregnancies.choosePhoto(id, 1, a)
        assertEquals(a, profile(id).picture?.id)

        pregnancies.update(id, two, PregnancyDetails(names = listOf(null), setAside = setOf(1)))
        assertEquals(b, profile(id).picture?.id)
        assertEquals(Gender.BOY, profile(id).gender)
    }

    @Test
    fun theChosenPhotoStaysAfterTheBirth() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val child = FixedIds.expectedBaby(id, 1)
        val scan = addAsset("aa")
        pregnancies.choosePhoto(id, 1, scan)
        phone.writer.update(phone.tables.pregnancies, id) { it.copy(status = PregnancyStatus.BORN) }
        phone.writer.update(phone.tables.children, child) { it.copy(birthDate = dueDate) }
        assertEquals(scan, phone.db.pictureDao().observeByChild(child).first()?.id)

        // Now it belongs to the child's own profile.
        pregnancies.choosePhoto(id, 1, null)
        assertEquals(scan, phone.db.pictureDao().observeByChild(child).first()?.id)
    }

    @Test
    fun picturesAreAddedTakenOutAndGivenCaptions() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val entry = pregnancies.addEntry(
            id,
            checkup,
            listOf(NewMedia(addAsset("aa"), MediaRole.PICTURE), NewMedia(addAsset("bb"), MediaRole.PICTURE, "b")),
        ).id
        val (a, b) = onlyEntry(id).media

        pregnancies.updateEntry(
            entry,
            checkup,
            checkup,
            EntryMediaChanges(
                attach = listOf(NewMedia(addAsset("cc"), MediaRole.REPORT, "c")),
                detach = listOf(a.linkId),
                captions = mapOf(b.linkId to null),
            ),
        )
        val media = onlyEntry(id).media
        assertEquals(listOf("bb" to null, "cc" to "c"), media.map { it.asset.sha256 to it.caption })
        assertEquals(listOf(MediaRole.PICTURE, MediaRole.REPORT), media.map { it.role })
    }

    @Test
    fun entriesAreInOrderOfTheirDatesAndCanBeBroughtBack() = runTest {
        val id = pregnancies.create(PregnancyDetails()).id
        val later = pregnancies.addEntry(id, checkup.copy(date = day.plusDays(9))).id
        val earlier = pregnancies.addEntry(id, checkup.copy(babies = mapOf(1 to BabyValues(150)))).id
        assertEquals(listOf(earlier, later), pregnancies.entries(id).first().map { it.id })

        assertTrue(pregnancies.removeEntry(earlier))
        assertFalse(pregnancies.removeEntry(earlier))
        assertEquals(later, onlyEntry(id).id)

        pregnancies.restoreEntry(earlier)
        assertEquals(BabyValues(150), pregnancies.entries(id).first().first().details.babies[1])
    }
}
