package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.data.db.AppDatabaseRule
import io.github.kebasaa.littlewardrobes.data.db.ChildEntity
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.MediaAssetEntity
import io.github.kebasaa.littlewardrobes.data.db.MediaLinkEntity
import io.github.kebasaa.littlewardrobes.data.db.PregnancyEntity
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.data.db.SizeSystem
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChildRepositoryTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private lateinit var children: ChildRepository

    private val details = ChildDetails(birthDate = LocalDate.of(2025, 10, 18), gender = Gender.GIRL)

    @Before
    fun createRepository() {
        children = ChildRepository(phone.db, phone.tables, phone.writer)
    }

    private suspend fun ids(): List<String> = children.children.first().map { it.id }

    @Test
    fun theBirthDateAndTheGenderAreEnough() = runTest {
        val child = children.create(details)

        assertEquals(listOf(child), children.children.first())
        assertNull(child.name)
        assertNull(child.photoAssetId)
        assertNull(child.birthWeightG)
        assertNull(child.birthLengthCm)
        assertEquals(SizeSystem.EU, child.sizeSystem)
        assertEquals(false, child.fourSeasons)
    }

    @Test
    fun everyFieldIsStored() = runTest {
        val child = children.create(
            ChildDetails(
                birthDate = LocalDate.of(2025, 10, 18),
                gender = Gender.NEUTRAL,
                name = "Robin",
                birthWeightG = 3400,
                birthLengthCm = 50.5,
                referenceSex = ReferenceSex.GIRL,
                sizeSystem = SizeSystem.AGE,
                fourSeasons = true,
            ),
        )

        val stored = children.child(child.id).first()!!
        assertEquals("Robin", stored.name)
        assertEquals(3400, stored.birthWeightG)
        assertEquals(50.5, stored.birthLengthCm)
        assertEquals(ReferenceSex.GIRL, stored.referenceSex)
        assertEquals(SizeSystem.AGE, stored.sizeSystem)
        assertEquals(true, stored.fourSeasons)
    }

    @Test
    fun newChildrenComeLastAndCanBeReordered() = runTest {
        val a = children.create(details).id
        val b = children.create(details).id
        val c = children.create(details).id
        assertEquals(listOf(a, b, c), ids())

        children.reorder(listOf(c, a, b))
        assertEquals(listOf(c, a, b), ids())

        val d = children.create(details).id
        assertEquals(listOf(c, a, b, d), ids())
    }

    @Test
    fun archivingHidesAChildAndDeletesNothing() = runTest {
        val child = children.create(details)
        children.archive(child.id)

        assertEquals(emptyList<ChildEntity>(), children.children.first())
        val archived = children.archivedChildren.first().single()
        assertEquals(child.id, archived.id)
        assertNotNull(archived.archivedAt)
        assertNull(archived.sync.deletedAt)

        children.unarchive(child.id)
        assertEquals(listOf(child.id), ids())
        assertEquals(emptyList<ChildEntity>(), children.archivedChildren.first())
    }

    /** The other parent's change arrives while the form is open here. */
    @Test
    fun savingKeepsWhatAnotherPhoneChangedInTheMeantime() = runTest {
        val child = children.create(details)
        phone.writer.update(phone.tables.children, child.id) { it.copy(name = "Anna") }

        val after = details.copy(birthWeightG = 3400, birthLengthCm = 50.5)
        children.update(child.id, before = details, after = after)

        val stored = children.child(child.id).first()!!
        assertEquals("Anna", stored.name)
        assertEquals(3400, stored.birthWeightG)
        assertEquals(50.5, stored.birthLengthCm)
    }

    @Test
    fun savingCanClearAField() = runTest {
        val before = details.copy(name = "Anna", birthWeightG = 3400, birthLengthCm = 50.5)
        val child = children.create(before)

        children.update(child.id, before, details)

        val stored = children.child(child.id).first()!!
        assertNull(stored.name)
        assertNull(stored.birthWeightG)
        assertNull(stored.birthLengthCm)
    }

    /** CHD-08: the fixed photo, and back to the newest picture. */
    @Test
    fun aFixedPhotoCanBeUndone() = runTest {
        val child = children.create(details)
        assertNull(children.picture(child.id).first())

        val newest = addAsset("aa")
        val event = phone.writer.add(
            phone.tables.timelineEvents,
            TimelineEventEntity("event", childId = child.id, date = LocalDate.of(2026, 1, 1), type = TimelineEventType.CHILD_PHOTO),
        )
        phone.writer.add(phone.tables.mediaLinks, MediaLinkEntity("link", newest.id, Tables.TIMELINE_EVENT, event.id))
        assertEquals(newest.id, children.picture(child.id).first()?.id)

        val fixed = addAsset("bb")
        val withPhoto = details.copy(photoAssetId = fixed.id)
        children.update(child.id, before = details, after = withPhoto)
        assertEquals(fixed.id, children.picture(child.id).first()?.id)

        children.update(child.id, before = withPhoto, after = details)
        assertEquals(newest.id, children.picture(child.id).first()?.id)
    }

    @Test
    fun anExpectedBabyIsNotListed() = runTest {
        phone.writer.add(phone.tables.pregnancies, PregnancyEntity("p"))
        phone.writer.add(
            phone.tables.children,
            ChildEntity(FixedIds.expectedBaby("p", 1), pregnancyId = "p", babyIndex = 1),
        )

        assertEquals(emptyList<String>(), ids())
        assertEquals(emptyList<ChildEntity>(), children.archivedChildren.first())
    }

    private suspend fun addAsset(sha256: String): MediaAssetEntity = phone.writer.add(
        phone.tables.mediaAssets,
        MediaAssetEntity(FixedIds.mediaAsset(sha256), sha256 = sha256, mimeType = "image/jpeg", byteSize = 1),
    )
}
