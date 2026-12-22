package io.github.kebasaa.littlewardrobes.domain.prediction

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.kebasaa.littlewardrobes.data.db.Gender
import io.github.kebasaa.littlewardrobes.data.db.ReferenceSex
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthIndicator.HEIGHT_FOR_AGE
import io.github.kebasaa.littlewardrobes.domain.growth.GrowthSex.BOY
import io.github.kebasaa.littlewardrobes.reference.growth.GrowthReferenceLoader
import io.github.kebasaa.littlewardrobes.reference.sizes.SizeSlots
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Predictions with the WHO tables and the sizes that the app ships (work_plan.md B7). The expected days
 * were calculated outside the app from the same tables; [followsThePercentiles] with two separate scripts.
 */
@RunWith(RobolectricTestRunner::class)
class SizePredictorTest {
    private val assets = ApplicationProvider.getApplicationContext<Context>().assets
    private val growth = GrowthReferenceLoader.load(assets)
    private val predictor = SizePredictor(SizeSlots.load(assets), growth)

    private val birth = LocalDate.of(2025, 1, 10)

    /** 10 months old. */
    private val november = LocalDate.of(2025, 11, 10)

    /** The median height of a boy on that day. */
    private val medianBoy = DatedHeight(november, 73.3)

    private val boy = SizeHistory(birth, Gender.BOY, ReferenceSex.BOTH)
    private val girl = boy.copy(gender = Gender.GIRL)
    private val neutral = boy.copy(gender = Gender.NEUTRAL)

    private fun day(age: Int): LocalDate = birth.plusDays(age.toLong())

    private fun upcoming(sizeKey: String, from: String) = UpcomingSize(sizeKey, LocalDate.parse(from))

    private fun predict(history: SizeHistory, today: LocalDate): SizePrediction =
        checkNotNull(predictor.predict(history, today)) { "No prediction" }

    /** A boy's height at a z-score, to the millimetre as the parents enter it. */
    private fun boyAt(age: Int, zScore: Double): DatedHeight {
        val height = growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, age, zScore)!!
        return DatedHeight(day(age), Math.round(height * 10) / 10.0)
    }

    // Constant z-score

    @Test
    fun followsThePercentiles() {
        fun check(
            child: SizeHistory,
            today: LocalDate,
            heightCm: Double,
            current: String,
            vararg next: UpcomingSize,
        ) {
            val prediction = predict(child.copy(heights = listOf(DatedHeight(today, heightCm))), today)
            val name = "${child.gender}, $heightCm cm"
            assertEquals(name, current, prediction.currentSize)
            assertEquals(name, next.toList(), prediction.upcoming.take(next.size))
            assertEquals(name, next.first().from, prediction.outgrownFrom)
            assertEquals(name, SizeBasis.Heights(today, isBirthLength = false), prediction.basis)
        }
        // 10 months, at P3, P50 and P97.
        check(boy, november, 69.0, "eu74", upcoming("eu80", "2026-03-30"), upcoming("eu86", "2026-10-20"))
        check(boy, november, 73.3, "eu74", upcoming("eu80", "2025-11-27"), upcoming("eu86", "2026-05-05"))
        check(boy, november, 77.6, "eu80", upcoming("eu86", "2026-01-05"), upcoming("eu92", "2026-06-05"))
        check(girl, november, 66.8, "eu68", upcoming("eu74", "2025-12-11"), upcoming("eu80", "2026-06-03"))
        check(girl, november, 71.5, "eu74", upcoming("eu80", "2026-01-09"), upcoming("eu86", "2026-06-20"))
        check(girl, november, 76.1, "eu80", upcoming("eu86", "2026-02-06"), upcoming("eu92", "2026-07-08"))
        check(neutral, november, 67.9, "eu68", upcoming("eu74", "2025-11-13"), upcoming("eu80", "2026-05-01"))
        check(neutral, november, 72.4, "eu74", upcoming("eu80", "2025-12-19"), upcoming("eu86", "2026-05-28"))
        check(neutral, november, 76.8, "eu80", upcoming("eu86", "2026-01-22"), upcoming("eu92", "2026-06-23"))
        // 6 years, at P3, P50 and P97.
        val sixYears = LocalDate.of(2031, 1, 11)
        check(boy, sixYears, 106.7, "eu110", upcoming("eu116", "2031-09-03"), upcoming("eu122", "2032-11-21"))
        // At the upper limit of a size, it still fits.
        check(boy, sixYears, 116.0, "eu116", upcoming("eu122", "2031-01-12"), upcoming("eu128", "2032-01-26"))
        check(boy, sixYears, 125.2, "eu128", upcoming("eu134", "2031-06-17"), upcoming("eu140", "2032-05-27"))
        check(girl, sixYears, 105.5, "eu110", upcoming("eu116", "2031-12-04"), upcoming("eu122", "2033-02-04"))
        check(girl, sixYears, 115.1, "eu116", upcoming("eu122", "2031-03-10"), upcoming("eu128", "2032-03-30"))
        check(girl, sixYears, 124.8, "eu128", upcoming("eu134", "2031-07-14"), upcoming("eu140", "2032-06-24"))
        check(neutral, sixYears, 106.1, "eu110", upcoming("eu116", "2031-10-19"), upcoming("eu122", "2032-12-31"))
        check(neutral, sixYears, 115.5, "eu116", upcoming("eu122", "2031-02-12"), upcoming("eu128", "2032-03-01"))
        check(neutral, sixYears, 125.0, "eu128", upcoming("eu134", "2031-07-01"), upcoming("eu140", "2032-06-10"))
    }

    @Test
    fun aChosenReferenceSexIsUsedAlone() {
        val heights = listOf(medianBoy)
        assertEquals(
            predict(girl.copy(heights = heights), november),
            predict(neutral.copy(referenceSex = ReferenceSex.GIRL, heights = heights), november),
        )
    }

    @Test
    fun theSizeAdvancesWithoutANewMeasurement() {
        val child = boy.copy(heights = listOf(medianBoy))
        val from = LocalDate.of(2025, 11, 27)
        assertEquals("eu74", predict(child, from.minusDays(1)).currentSize)
        assertEquals("eu80", predict(child, from).currentSize)
        assertEquals(upcoming("eu86", "2026-05-05"), predict(child, from).next)
    }

    @Test
    fun aVeryOldMeasurementStillCounts() {
        val child = boy.copy(heights = listOf(DatedHeight(LocalDate.of(2025, 7, 10), 67.0)))
        val prediction = predict(child, LocalDate.of(2031, 7, 10))
        assertEquals("eu122", prediction.currentSize)
        assertEquals(upcoming("eu128", "2032-04-25"), prediction.next)
        // The basis says how old it is.
        assertEquals(SizeBasis.Heights(LocalDate.of(2025, 7, 10), isBirthLength = false), prediction.basis)
    }

    /** The WHO's curves drop by about 0.7 cm at day 731. */
    @Test
    fun neverStepsBackAtTwoYears() {
        val child = boy.copy(heights = listOf(DatedHeight(day(720), 85.9)))
        // On day 735 the projected height is 85.6 cm again, within size 86.
        val zScore = growth.zScore(HEIGHT_FOR_AGE, BOY, 720, 85.9)!!
        assertTrue(growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, 729, zScore)!! > 86)
        assertTrue(growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, 735, zScore)!! < 86)

        assertEquals(UpcomingSize("eu92", day(724)), predict(child, day(723)).next)
        for (age in 724..760) assertEquals("Day $age", "eu92", predict(child, day(age)).currentSize)
        assertEquals(upcoming("eu98", "2027-10-04"), predict(child, day(735)).next)
    }

    /** They drop again, by less, at day 1827. */
    @Test
    fun neverStepsBackAtFiveYears() {
        val child = boy.copy(heights = listOf(DatedHeight(day(1815), 109.9)))
        val zScore = growth.zScore(HEIGHT_FOR_AGE, BOY, 1815, 109.9)!!
        assertTrue(growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, 1826, zScore)!! > 110)
        assertTrue(growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, 1830, zScore)!! < 110)

        assertEquals(UpcomingSize("eu116", day(1821)), predict(child, day(1815)).next)
        for (age in 1821..1850) assertEquals("Day $age", "eu116", predict(child, day(age)).currentSize)
    }

    // Warning window

    @Test
    fun theWarningWindowIsSixWeeksUnlessChosen() {
        // Size 80 is needed from 27 November, 17 days later, and size 86 from 5 May.
        val child = boy.copy(heights = listOf(medianBoy))
        val six = predict(child, november)
        assertEquals(LocalDate.of(2025, 12, 22), six.soonUntil)
        assertTrue(six.isOutgrownSoon)
        assertEquals(listOf(upcoming("eu80", "2025-11-27")), six.neededSoon)

        val two = predictor.predict(child, november, warningWeeks = 2)!!
        assertFalse(two.isOutgrownSoon)
        assertEquals(emptyList<UpcomingSize>(), two.neededSoon)
        assertEquals(six.next, two.next)

        // The last day of the window belongs to it.
        val thirteenthOfNovember = LocalDate.of(2025, 11, 13)
        assertTrue(predictor.predict(child, thirteenthOfNovember, warningWeeks = 2)!!.isOutgrownSoon)
        assertFalse(predictor.predict(child, thirteenthOfNovember.minusDays(1), warningWeeks = 2)!!.isOutgrownSoon)
    }

    @Test
    fun aNewbornCanNeedTwoSizesSoon() {
        val prediction = predict(boy.copy(birthLengthCm = 50.0), birth)
        assertEquals(SizeBasis.Heights(birth, isBirthLength = true), prediction.basis)
        assertEquals("eu50", prediction.currentSize)
        assertEquals(
            listOf(upcoming("eu56", "2025-01-11"), upcoming("eu62", "2025-02-19")),
            prediction.neededSoon,
        )
    }

    // Trend

    @Test
    fun aTrendBringsTheNextSizesForwardOrPutsThemOff() {
        val up = listOf(boyAt(270, 0.6), boyAt(180, 0.3), boyAt(90, 0.0))
        assertEquals(listOf(73.1, 68.1, 61.3), up.map { it.heightCm })
        assertEquals(
            listOf(upcoming("eu80", "2025-10-28"), upcoming("eu86", "2026-03-26"), upcoming("eu92", "2026-09-16")),
            predict(boy.copy(heights = up.take(1)), day(270)).upcoming.take(3),
        )
        assertEquals(
            listOf(upcoming("eu80", "2025-10-26"), upcoming("eu86", "2026-03-10"), upcoming("eu92", "2026-08-06")),
            predict(boy.copy(heights = up), day(270)).upcoming.take(3),
        )

        val down = listOf(boyAt(270, 0.0), boyAt(180, 0.3), boyAt(90, 0.6))
        assertEquals(upcoming("eu80", "2025-11-28"), predict(boy.copy(heights = down.take(1)), day(270)).next)
        assertEquals(upcoming("eu80", "2025-12-03"), predict(boy.copy(heights = down), day(270)).next)
    }

    @Test
    fun aTrendNeedsThreeHeightsOverThreeMonths() {
        fun checkNoTrend(heights: List<DatedHeight>) = assertEquals(
            predict(boy.copy(heights = heights.take(1)), day(270)),
            predict(boy.copy(heights = heights), day(270)),
        )
        checkNoTrend(listOf(boyAt(270, 0.6), boyAt(180, 0.3)))
        checkNoTrend(listOf(boyAt(270, 0.6), boyAt(230, 0.3), boyAt(200, 0.0)))
        // Entries without a height and a second one on the same day do not count.
        checkNoTrend(
            listOf(
                boyAt(270, 0.6),
                boyAt(180, 0.3),
                DatedHeight(day(180), 60.0),
                DatedHeight(day(90), null),
            ),
        )
    }

    @Test
    fun theBirthLengthCountsForTheTrend() {
        val child = boy.copy(heights = listOf(boyAt(270, 0.6), boyAt(180, 0.3)))
        val withBirth = predict(child.copy(birthLengthCm = 49.9), day(270))
        assertTrue(withBirth.next!!.from.isBefore(predict(child, day(270)).next!!.from))
    }

    @Test
    fun anOddHeightCannotSwingTheTrend() {
        // The newest one: the next sizes move no further than half a standard deviation allows.
        val odd = listOf(DatedHeight(day(270), 74.5), boyAt(180, 0.0), boyAt(90, 0.0))
        val zScore = growth.zScore(HEIGHT_FOR_AGE, BOY, 270, 74.5)!!
        val limit = DatedHeight(day(270), growth.valueAtZScore(HEIGHT_FOR_AGE, BOY, 270, zScore + 0.5))
        val without = predict(boy.copy(heights = odd.take(1)), day(270)).upcoming
        val with = predict(boy.copy(heights = odd), day(270)).upcoming
        val earliest = predict(boy.copy(heights = listOf(limit)), day(270)).upcoming
        for (index in 0..5) {
            assertEquals(without[index].sizeKey, with[index].sizeKey)
            assertEquals(without[index].sizeKey, earliest[index].sizeKey)
            assertTrue(with[index].from.isBefore(without[index].from))
            assertFalse(with[index].from.isBefore(earliest[index].from))
        }

        // One in between hardly changes anything.
        val middle = listOf(boyAt(270, 0.0), boyAt(180, 1.5), boyAt(90, 0.0))
        assertEquals(
            predict(boy.copy(heights = middle.take(1)), day(270)).upcoming.take(2),
            predict(boy.copy(heights = middle), day(270)).upcoming.take(2),
        )
    }

    // Recorded sizes

    @Test
    fun withoutHeightsARecordedSizeIsUsed() {
        fun predictFrom(sizeKey: String) =
            predict(boy.copy(recordedSizes = listOf(DatedSize(november, sizeKey))), november)

        // The median is 73.3 cm: taken as 71.5 cm in size 74, 75 in size 80 and 65.5 in size 68.
        assertEquals(upcoming("eu80", "2026-01-13"), predictFrom("eu74").next)
        assertEquals(upcoming("eu86", "2026-03-14"), predictFrom("eu80").next)
        assertEquals(upcoming("eu74", "2026-01-21"), predictFrom("eu68").next)
        for (sizeKey in listOf("eu68", "eu74", "eu80")) {
            assertEquals(sizeKey, predictFrom(sizeKey).currentSize)
            assertEquals(SizeBasis.RecordedSize(november, sizeKey), predictFrom(sizeKey).basis)
        }
    }

    @Test
    fun anOldRecordedSizeIsCarriedForward() {
        val child = boy.copy(recordedSizes = listOf(DatedSize(november, "eu80")))
        assertEquals("eu86", predict(child, LocalDate.of(2026, 8, 10)).currentSize)
    }

    @Test
    fun aNewerMeasurementReplacesARecordedSize() {
        val child = boy.copy(
            heights = listOf(medianBoy),
            recordedSizes = listOf(DatedSize(november.minusDays(1), "eu86")),
        )
        assertEquals(predict(child.copy(recordedSizes = emptyList()), november), predict(child, november))
    }

    @Test
    fun aLargerSizeRecordedAfterTheMeasurementCounts() {
        for (later in listOf(0L, 10L)) {
            val date = november.plusDays(later)
            val child = boy.copy(heights = listOf(medianBoy), recordedSizes = listOf(DatedSize(date, "eu80")))
            assertEquals("eu80", predict(child, date).currentSize)
            assertEquals(SizeBasis.RecordedSize(date, "eu80"), predict(child, date).basis)
        }
    }

    @Test
    fun aRecordedSizeThatAgreesLeavesTheMeasurement() {
        val april = LocalDate.of(2026, 4, 10)
        val child = boy.copy(heights = listOf(medianBoy))
        assertEquals(
            predict(child, april),
            predict(child.copy(recordedSizes = listOf(DatedSize(april, "eu80"))), april),
        )
    }

    /** The user's decision of 2026-12-18: what the parents recorded last wins. */
    @Test
    fun aSmallerSizeRecordedAfterTheMeasurementCounts() {
        fun check(date: LocalDate, sizeKey: String, next: UpcomingSize) {
            val child = boy.copy(heights = listOf(medianBoy), recordedSizes = listOf(DatedSize(date, sizeKey)))
            val prediction = predict(child, date)
            assertEquals(sizeKey, prediction.currentSize)
            assertEquals(SizeBasis.RecordedSize(date, sizeKey), prediction.basis)
            assertEquals(next, prediction.next)
        }
        // By the measurement it would be size 74 on the same day, and 80 three months later.
        check(november, "eu68", upcoming("eu74", "2026-01-21"))
        check(LocalDate.of(2026, 2, 9), "eu74", upcoming("eu80", "2026-04-27"))
    }

    @Test
    fun aRecordedSizeSaysMoreThanTheBirthLength() {
        val date = LocalDate.of(2025, 2, 24)
        val child = boy.copy(birthLengthCm = 54.0)
        assertEquals("eu62", predict(child, date).currentSize)
        assertEquals(
            "eu56",
            predict(child.copy(recordedSizes = listOf(DatedSize(date, "eu56"))), date).currentSize,
        )
    }

    @Test
    fun theNewestKnownSizeCounts() {
        val sizes = listOf(
            DatedSize(november.plusDays(1), "eu92"),
            // From a newer version of the app on another phone.
            DatedSize(november, "eu77"),
            DatedSize(november.minusDays(5), "eu74"),
            DatedSize(november.minusDays(5), "eu86"),
            DatedSize(birth.minusDays(1), "eu50"),
        )
        assertEquals(
            SizeBasis.RecordedSize(november.minusDays(5), "eu74"),
            predict(boy.copy(recordedSizes = sizes), november).basis,
        )
    }

    // Overrides

    @Test
    fun anOverrideCountsFromItsDateOn() {
        val child = boy.copy(heights = listOf(medianBoy), overrides = listOf(DatedSize(november, "eu80")))
        assertEquals("eu74", predict(child.copy(heights = listOf(DatedHeight(day(300), 73.0))), day(300)).currentSize)

        val prediction = predict(child, november)
        assertEquals("eu80", prediction.currentSize)
        assertEquals(SizeBasis.SetByParents(november), prediction.basis)
        // The same day as without it: when the child is taller than 80 cm.
        assertEquals(LocalDate.of(2026, 5, 5), prediction.outgrownFrom)
        assertEquals(upcoming("eu86", "2026-05-05"), prediction.next)
    }

    @Test
    fun anOverrideStaysUntilItIsRemoved() {
        val child = boy.copy(heights = listOf(medianBoy), overrides = listOf(DatedSize(november, "eu68")))
        // The estimate is size 74 already, so the sizes after it are counted from the override.
        assertEquals(upcoming("eu74", "2026-01-21"), predict(child, november).next)

        val april = predict(child, LocalDate.of(2026, 4, 10))
        assertEquals("eu68", april.currentSize)
        assertEquals(LocalDate.of(2026, 1, 21), april.outgrownFrom)
        assertEquals(upcoming("eu74", "2026-01-21"), april.next)
        assertTrue(april.isOutgrownSoon)

        // Size 74 would be outgrown by now, so it is not the next one to prepare.
        val october = predict(child, LocalDate.of(2026, 10, 10))
        assertEquals("eu68", october.currentSize)
        assertEquals(upcoming("eu80", "2026-08-17"), october.next)
    }

    @Test
    fun aMeasurementAfterAnOverrideMovesTheNextSizes() {
        val may = LocalDate.of(2026, 5, 10)
        val child = boy.copy(
            heights = listOf(DatedHeight(may, 81.0), medianBoy),
            overrides = listOf(DatedSize(november, "eu74")),
        )
        val prediction = predict(child, may)
        assertEquals("eu74", prediction.currentSize)
        assertEquals(
            listOf(UpcomingSize("eu86", may), upcoming("eu92", "2026-10-09")),
            prediction.upcoming.take(2),
        )
    }

    @Test
    fun anOverrideNeedsNoHeight() {
        val prediction = predict(boy.copy(overrides = listOf(DatedSize(november, "eu86"))), november)
        assertEquals("eu86", prediction.currentSize)
        assertEquals(upcoming("eu92", "2026-03-02"), prediction.next)
        // One set before the birth counts from the birth.
        val prepared = predict(boy.copy(overrides = listOf(DatedSize(birth.minusDays(31), "eu62"))), birth)
        assertEquals("eu62", prepared.currentSize)
        assertEquals(upcoming("eu68", "2025-02-10"), prepared.next)
    }

    // Little or nothing known

    @Test
    fun withoutAnythingElseTheAgeIsUsed() {
        val prediction = predict(boy, november)
        assertEquals(SizeBasis.Age, prediction.basis)
        assertEquals("eu80", prediction.currentSize)
        assertEquals(
            listOf(upcoming("eu86", "2026-01-10"), upcoming("eu92", "2026-07-10")),
            prediction.upcoming.take(2),
        )
        assertEquals("eu56", predict(boy, birth).currentSize)

        val sixteen = LocalDate.of(2041, 1, 10)
        val last = predict(boy, sixteen.minusDays(1))
        assertEquals("eu176", last.currentSize)
        assertEquals(sixteen, last.outgrownFrom)
        assertNull(last.next)
        assertNull(predictor.predict(boy, sixteen))
    }

    @Test
    fun noPredictionWithoutADateOfBirthOrBeforeIt() {
        val expected = boy.copy(
            birthDate = null,
            heights = listOf(medianBoy),
            recordedSizes = listOf(DatedSize(november, "eu80")),
            overrides = listOf(DatedSize(november, "eu80")),
        )
        assertNull(predictor.predict(expected, november))
        assertNull(predictor.predict(expected.copy(birthDate = november.plusDays(1)), november))
        assertNotNull(predictor.predict(expected.copy(birthDate = november), november))
    }

    @Test
    fun impossibleHeightsAreLeftOut() {
        val heights = listOf(
            DatedHeight(november.plusDays(1), 90.0),
            DatedHeight(november, null),
            DatedHeight(november, 0.73),
            DatedHeight(november, 733.0),
            DatedHeight(november, Double.NaN),
            DatedHeight(birth.minusDays(1), 50.0),
        )
        assertEquals(predict(boy, november), predict(boy.copy(heights = heights), november))
        assertEquals(
            predict(boy.copy(heights = listOf(medianBoy)), november),
            predict(boy.copy(heights = heights + medianBoy), november),
        )
    }

    @Test
    fun ofTwoMeasurementsOnOneDayTheFirstCounts() {
        val child = boy.copy(heights = listOf(medianBoy, DatedHeight(november, 79.0)))
        assertEquals(predict(boy.copy(heights = listOf(medianBoy)), november), predict(child, november))
        // A measurement on the day of the birth comes before the birth length.
        val newborn = boy.copy(birthLengthCm = 54.0, heights = listOf(DatedHeight(birth, 50.0)))
        assertEquals("eu50", predict(newborn, birth).currentSize)
    }

    // The ends of the tables

    @Test
    fun belowTheSmallestSizeTheSmallestIsUsed() {
        val prediction = predict(boy.copy(birthLengthCm = 33.0), birth)
        assertEquals("eu50", prediction.currentSize)
        assertEquals(upcoming("eu56", "2025-08-17"), prediction.next)
    }

    @Test
    fun aboveTheLargestSizeThereIsNoPrediction() {
        val fourteen = LocalDate.of(2039, 1, 10)
        val last = predict(boy.copy(heights = listOf(DatedHeight(fourteen, 175.5))), fourteen)
        assertEquals("eu176", last.currentSize)
        assertEquals(LocalDate.of(2039, 2, 6), last.outgrownFrom)
        assertNull(last.next)
        // By age it would be size 164: the height must not be ignored.
        val tall = boy.copy(heights = listOf(DatedHeight(fourteen, 180.0)))
        assertNull(predictor.predict(tall, fourteen))
        // Unless the parents say that it still fits.
        val set = predict(tall.copy(overrides = listOf(DatedSize(fourteen, "eu176"))), fourteen)
        assertEquals("eu176", set.currentSize)
    }

    /** The age of a child born ten weeks early counts from the due date, here called the birth (GRO-07). */
    @Test
    fun beforeTheDueDateASizeNeverGetsSmaller() {
        val bornOn = birth.minusWeeks(10)
        val early = girl.copy(bornOn = bornOn)
        val children = listOf(
            early,
            early.copy(birthLengthCm = 38.0),
            early.copy(birthLengthCm = 38.0, heights = listOf(DatedHeight(birth.minusWeeks(3), 47.5))),
            early.copy(recordedSizes = listOf(DatedSize(birth.minusWeeks(4), "eu56"))),
            early.copy(birthLengthCm = 38.0, recordedSizes = listOf(DatedSize(birth.minusWeeks(4), "eu50"))),
        )
        val sizes = SizeSlots.load(assets)
        for (child in children) {
            val shown = generateSequence(bornOn) { it.plusDays(1) }.takeWhile { it.isBefore(birth.plusWeeks(8)) }
                // Only what is known on that day.
                .map { today -> sizes.indexOf(predict(child, today).currentSize) }
                .toList()
            for ((before, after) in shown.zipWithNext()) assertTrue("$child: $shown", after >= before)
        }
        assertNull(predictor.predict(early, bornOn.minusDays(1)))
    }

    /** One centimetre a week until the due date, from the day of the measurement. */
    @Test
    fun aLengthFromBeforeTheDueDateGoesOn() {
        val child = girl.copy(bornOn = birth.minusWeeks(10), birthLengthCm = 44.5)
        val prediction = predict(child, birth.minusWeeks(10))
        assertEquals("eu50", prediction.currentSize)
        // Above 50 cm on the first day after 5.5 weeks.
        assertEquals(UpcomingSize("eu56", birth.minusWeeks(10).plusDays(39)), prediction.next)
        assertEquals(SizeBasis.Heights(birth.minusWeeks(10), isBirthLength = true), prediction.basis)
    }

    @Test
    fun noDatesAfterTheEndOfGrowth() {
        // A girl of 17 who will not reach the next size.
        val seventeen = LocalDate.of(2042, 1, 10)
        val grown = predict(girl.copy(heights = listOf(DatedHeight(seventeen, 160.0))), seventeen)
        assertEquals("eu164", grown.currentSize)
        assertNull(grown.outgrownFrom)
        assertEquals(emptyList<UpcomingSize>(), grown.upcoming)
        assertFalse(grown.isOutgrownSoon)
    }

    @Test
    fun beyondTheWhoTablesTheLastKnownSizeStays() {
        val twenty = LocalDate.of(2045, 1, 10)
        val children = listOf(
            boy.copy(heights = listOf(DatedHeight(twenty, 163.0))),
            boy.copy(recordedSizes = listOf(DatedSize(twenty, "eu164"))),
            boy.copy(overrides = listOf(DatedSize(twenty, "eu164"))),
        )
        for (child in children) {
            val prediction = predict(child, twenty.plusDays(1))
            assertEquals("eu164", prediction.currentSize)
            assertNull(prediction.outgrownFrom)
            assertNull(prediction.next)
        }
        // Measured at 15 and carried forward to the end of the tables.
        val measured = boy.copy(heights = listOf(DatedHeight(LocalDate.of(2040, 1, 10), 165.0)))
        assertEquals("eu176", predict(measured, twenty).currentSize)
    }
}
