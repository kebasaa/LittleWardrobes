package io.github.kebasaa.littlewardrobes.data.db

import io.github.kebasaa.littlewardrobes.domain.ids.FixedIds
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TimelineDaoTest {
    @get:Rule
    val phone = AppDatabaseRule()

    private val tables get() = phone.tables
    private val birth = LocalDate.of(2026, 1, 10)

    private suspend fun timeline(childId: String) = phone.db.timelineDao().observeByChild(childId).first()

    private suspend fun addPregnancy(id: String, status: PregnancyStatus) =
        phone.writer.add(tables.pregnancies, PregnancyEntity(id, status = status))

    private suspend fun addCheckUp(id: String, pregnancyId: String, date: LocalDate) = phone.writer.add(
        tables.pregnancyEntries,
        PregnancyEntryEntity(id, pregnancyId, date, PregnancyEntryKind.CHECKUP, title = "Week 20", notes = "fine"),
    )

    private suspend fun attach(assetId: String, ownerTable: String, ownerId: String, role: MediaRole, sortOrder: Int) {
        phone.writer.add(tables.mediaAssets, MediaAssetEntity(assetId, assetId, "image/jpeg", byteSize = 1))
        phone.writer.add(
            tables.mediaLinks,
            MediaLinkEntity("link $assetId", assetId, ownerTable, ownerId, role, sortOrder = sortOrder),
        )
    }

    @Test
    fun everythingOfAChildInOneList() = runTest {
        addPregnancy("p", PregnancyStatus.BORN)
        phone.writer.add(tables.children, ChildEntity("child", birthDate = birth, pregnancyId = "p", babyIndex = 1))
        phone.writer.add(tables.children, ChildEntity("sibling", birthDate = birth))

        addCheckUp("check-up", "p", birth.minusDays(140))
        phone.writer.add(
            tables.measurements,
            MeasurementEntity("measured", "child", birth.plusDays(1), note = "at home"),
        )
        phone.writer.add(
            tables.timelineEvents,
            TimelineEventEntity(
                id = "photo",
                childId = "child",
                date = birth.plusDays(2),
                type = TimelineEventType.CHILD_PHOTO,
                description = "Hello",
            ),
        )
        phone.writer.add(
            tables.clothingSizeRecords,
            ClothingSizeRecordEntity("size", "child", birth.plusDays(3), "eu56"),
        )
        phone.writer.add(
            tables.milestoneDefinitions,
            MilestoneDefinitionEntity("joke", MilestoneDomain.SOCIAL, "First joke"),
        )
        phone.writer.add(
            tables.milestoneRecords,
            MilestoneRecordEntity("custom", "child", MilestoneRecordEntity.customKey("joke"), date = birth.plusDays(4)),
        )
        phone.writer.add(
            tables.milestoneRecords,
            MilestoneRecordEntity("about", "child", "builtin:social.smile", approxAgeMonths = 2, notes = "big"),
        )
        phone.writer.add(
            tables.timelineEvents,
            TimelineEventEntity("event", "child", LocalDate.of(2026, 9, 1), TimelineEventType.OTHER, title = "Nursery"),
        )
        attach("paper", Tables.PREGNANCY_ENTRY, "check-up", MediaRole.REPORT, sortOrder = 0)
        attach("second", Tables.TIMELINE_EVENT, "photo", MediaRole.PICTURE, sortOrder = 2)
        attach("first", Tables.TIMELINE_EVENT, "photo", MediaRole.PICTURE, sortOrder = 1)

        fun row(
            kind: TimelineKind,
            id: String,
            date: LocalDate,
            isDateApproximate: Boolean = false,
            title: String? = null,
            subject: String? = null,
            note: String? = null,
            thumbnailAssetId: String? = null,
        ) = TimelineRow(kind, id, "child", date, isDateApproximate, title, subject, note, thumbnailAssetId)

        assertEquals(
            listOf(
                row(TimelineKind.OTHER_EVENT, "event", LocalDate.of(2026, 9, 1), title = "Nursery"),
                row(
                    TimelineKind.MILESTONE,
                    "about",
                    LocalDate.of(2026, 3, 10),
                    isDateApproximate = true,
                    subject = "builtin:social.smile",
                    note = "big",
                ),
                row(TimelineKind.MILESTONE, "custom", birth.plusDays(4), title = "First joke", subject = "custom:joke"),
                row(TimelineKind.CLOTHING_SIZE, "size", birth.plusDays(3), subject = "eu56"),
                row(TimelineKind.CHILD_PHOTO, "photo", birth.plusDays(2), note = "Hello", thumbnailAssetId = "first"),
                row(TimelineKind.MEASUREMENT, "measured", birth.plusDays(1), note = "at home"),
                row(
                    TimelineKind.PREGNANCY_ENTRY,
                    "check-up",
                    birth.minusDays(140),
                    title = "Week 20",
                    subject = "CHECKUP",
                    note = "fine",
                ),
            ),
            timeline("child"),
        )
        assertEquals(emptyList<TimelineRow>(), timeline("sibling"))
    }

    @Test
    fun theSameDayIsSortedByWhenItWasAdded() = runTest {
        phone.writer.add(tables.children, ChildEntity("child", birthDate = birth))
        phone.writer.add(tables.measurements, MeasurementEntity("1", "child", birth))
        phone.writer.add(tables.clothingSizeRecords, ClothingSizeRecordEntity("2", "child", birth, "eu56"))
        phone.writer.add(tables.measurements, MeasurementEntity("3", "child", birth))

        assertEquals(listOf("3", "2", "1"), timeline("child").map { it.id })
    }

    @Test
    fun twinsShareTheEntriesOfTheirPregnancyOnly() = runTest {
        addPregnancy("p", PregnancyStatus.BORN)
        listOf(1, 2).forEach { index ->
            phone.writer.add(
                tables.children,
                ChildEntity("twin $index", birthDate = birth, pregnancyId = "p", babyIndex = index),
            )
        }
        addCheckUp("ours", "p", birth.minusDays(100))

        // Another pregnancy with an expected baby, and one that was closed.
        addPregnancy("ongoing", PregnancyStatus.ONGOING)
        val expected = FixedIds.expectedBaby("ongoing", 1)
        phone.writer.add(tables.children, ChildEntity(expected, pregnancyId = "ongoing", babyIndex = 1))
        addCheckUp("theirs", "ongoing", birth)
        addPregnancy("closed", PregnancyStatus.CLOSED)
        addCheckUp("kept", "closed", birth)

        listOf("twin 1", "twin 2").forEach { twin ->
            assertEquals(listOf("ours" to twin), timeline(twin).map { it.id to it.childId })
        }
        assertEquals(emptyList<TimelineRow>(), timeline(expected))
    }

    @Test
    fun closedPregnanciesAndRemovedRowsAreLeftOut() = runTest {
        addPregnancy("p", PregnancyStatus.BORN)
        phone.writer.add(tables.children, ChildEntity("child", birthDate = birth, pregnancyId = "p", babyIndex = 1))
        addCheckUp("stays", "p", birth.minusDays(100))
        addCheckUp("removed", "p", birth.minusDays(90))
        phone.writer.remove(tables.pregnancyEntries, "removed")
        phone.writer.add(tables.measurements, MeasurementEntity("measured", "child", birth))
        phone.writer.remove(tables.measurements, "measured")
        assertEquals(listOf("stays"), timeline("child").map { it.id })

        phone.writer.update(tables.pregnancies, "p") { it.copy(status = PregnancyStatus.CLOSED) }
        assertEquals(emptyList<TimelineRow>(), timeline("child"))

        phone.writer.update(tables.pregnancies, "p") { it.copy(status = PregnancyStatus.BORN) }
        phone.writer.remove(tables.pregnancies, "p")
        assertEquals(emptyList<TimelineRow>(), timeline("child"))
    }

    @Test
    fun remindersAreDueForListedChildrenOnly() = runTest {
        suspend fun addReminder(child: ChildEntity, nextDue: LocalDate = birth, enabled: Boolean = true) {
            phone.writer.add(tables.children, child)
            phone.writer.add(
                tables.photoReminders,
                PhotoReminderEntity("reminder ${child.id}", child.id, 30, nextDue, enabled),
            )
        }
        addReminder(ChildEntity("due", birthDate = birth))
        addReminder(ChildEntity("later", birthDate = birth), nextDue = birth.plusDays(1))
        addReminder(ChildEntity("off", birthDate = birth), enabled = false)
        addReminder(ChildEntity("archived", birthDate = birth, archivedAt = Instant.ofEpochMilli(5)))
        addReminder(ChildEntity("expected"))

        val reminders = phone.db.photoReminderDao()
        assertEquals(listOf("reminder due"), reminders.findDue(today = birth).map { it.id })
        assertEquals("reminder off", reminders.observeByChild("off").first()?.id)
    }

    @Test
    fun theLatestHeightAndWeightCanBeFromDifferentDays() = runTest {
        val measurements = phone.db.measurementDao()
        suspend fun add(row: MeasurementEntity) = phone.writer.add(tables.measurements, row)
        phone.writer.add(tables.children, ChildEntity("child", birthDate = birth))
        add(MeasurementEntity("both", "child", birth, heightCm = 51.0, weightKg = 3.4))
        assertEquals("both", measurements.observeLatestHeight("child").first()?.id)

        add(MeasurementEntity("weight", "child", birth.plusDays(10), weightKg = 3.9))
        add(MeasurementEntity("head", "child", birth.plusDays(20), headCm = 36.5))
        add(MeasurementEntity("sibling", "sibling", birth.plusDays(30), heightCm = 90.0, weightKg = 12.0))
        add(MeasurementEntity("removed", "child", birth.plusDays(30), heightCm = 60.0, weightKg = 5.0))
        phone.writer.remove(tables.measurements, "removed")

        assertEquals("both", measurements.observeLatestHeight("child").first()?.id)
        assertEquals("weight", measurements.observeLatestWeight("child").first()?.id)
        assertEquals(null, measurements.observeLatestHeight("unknown").first())
        // The timeline shows each of them, whatever was measured.
        assertEquals(listOf("head", "weight", "both"), timeline("child").map { it.id })
    }

    @Test
    fun recordsOfOneChildNewestFirst() = runTest {
        phone.writer.add(tables.measurements, MeasurementEntity("new", "child", birth.plusDays(9), weightKg = 4.1))
        phone.writer.add(tables.measurements, MeasurementEntity("old", "child", birth, heightCm = 51.0))
        phone.writer.add(tables.measurements, MeasurementEntity("other", "sibling", birth))
        phone.writer.add(tables.sizeOverrides, SizeOverrideEntity("from now", "child", "eu62", birth.plusDays(9)))
        phone.writer.add(tables.sizeOverrides, SizeOverrideEntity("before", "child", "eu56", birth))

        assertEquals(listOf("new", "old"), phone.db.measurementDao().observeByChild("child").first().map { it.id })
        assertEquals(
            listOf("from now", "before"),
            phone.db.sizeOverrideDao().observeByChild("child").first().map { it.id },
        )
    }
}
