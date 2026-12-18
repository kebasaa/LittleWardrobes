package io.github.kebasaa.littlewardrobes.data.repo

import io.github.kebasaa.littlewardrobes.domain.prediction.LineCount
import io.github.kebasaa.littlewardrobes.domain.prediction.SizePrediction
import io.github.kebasaa.littlewardrobes.domain.prediction.shortfallsIn
import io.github.kebasaa.littlewardrobes.reference.inventory.InventoryKind
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Something to tell about a child.
 *
 * @property sizeKey the size it is about, which the wardrobe then shows.
 * @property missing how many pieces are still needed in that size.
 */
data class SizeReminder(val childId: String, val sizeKey: String, val missing: Int)

/** What [checkSizes] found: the [reminder] to show, if any, and what is [reported] after that. */
internal data class SizeCheck(val reminder: SizeReminder?, val reported: ReportedSizes)

/**
 * A reported size is forgotten once it is expected later than in so many months. This is longer than the
 * longest warning window, so that neither the next measurement nor another window repeats a reminder.
 */
private const val FORGOTTEN_AFTER_MONTHS = 4L

/**
 * Whether there is anything new to tell about the sizes of a child on [today] (PRED-05). Plain function of
 * its parameters.
 *
 * - A size is reported once, when it enters the warning window. Pieces that are still needed in it are
 *   part of the same reminder. If some are needed only later, that is reported once as well.
 * - What was reported is remembered by size: a new measurement moves the days, but the size stays the same.
 *   Only if a size is expected more than four months later is it forgotten, and then reported again when
 *   its time comes.
 * - It reminds whatever the estimate comes from, also if only the age is known: parents who measure
 *   rarely need it most, and nothing changes by it. After a size "set by you", the next one is not reported if
 *   the estimate says it is needed already: the parents have just decided otherwise.
 * - At most one reminder a day. Of several new sizes it is about the first one with something to buy; the
 *   others count as reported too, since the wardrobe shows them all.
 */
internal fun checkSizes(
    childId: String,
    prediction: SizePrediction,
    lines: List<LineCount>,
    reported: ReportedSizes,
    today: LocalDate,
): SizeCheck {
    val farAway = prediction.upcoming
        .filter { it.from.isAfter(today.plusMonths(FORGOTTEN_AFTER_MONTHS)) }
        .map { it.sizeKey }
        .toSet()
    val known = reported.copy(
        sizes = reported.sizes - farAway,
        withMissing = reported.withMissing - farAway,
    )
    if (known.lastShown == today) return SizeCheck(reminder = null, known)

    // In order; with the number of pieces that are still needed, 0 for none.
    val soon: Map<String, Int> = prediction.neededSoon
        .filter { it.from.isAfter(today) }
        .associate { size -> size.sizeKey to shortfallsIn(size.sizeKey, lines).sumOf { it.missing } }
    val news = soon.filter { (size, missing) ->
        size !in known.sizes || (missing > 0 && size !in known.withMissing)
    }
    if (news.isEmpty()) return SizeCheck(reminder = null, known)

    val (size, missing) = news.entries.firstOrNull { it.value > 0 } ?: news.entries.first()
    return SizeCheck(
        reminder = SizeReminder(childId, size, missing),
        reported = ReportedSizes(
            sizes = known.sizes + soon.keys,
            withMissing = known.withMissing + soon.filterValues { it > 0 }.keys,
            lastShown = today,
        ),
    )
}

/**
 * The reminders that a child will soon need the next clothing size (PRED-05), on this phone only. Off until
 * the parents turn them on for a child.
 *
 * This only knows the days. `SizeReminderWorker` asks for the due ones and shows the notifications.
 */
class SizeReminderRepository(
    private val store: SizeReminderStore,
    private val children: ChildRepository,
    private val sizes: SizeRepository,
    private val inventory: InventoryRepository,
) {
    val settings: Flow<SizeReminderSettings> = store.settings

    /**
     * The children to remind of: the reminder is on, and the child is listed, which an archived one, an
     * expected baby or a child whose birth was undone is not. The database is read only if any reminder is on.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val active: Flow<Set<String>> = store.settings
        .map { it.childIds }
        .distinctUntilChanged()
        .flatMapLatest { on ->
            if (on.isEmpty()) {
                flowOf(emptySet<String>())
            } else {
                children.children.map { listed -> listed.map { it.id }.filter { it in on }.toSet() }
            }
        }
        .distinctUntilChanged()

    suspend fun setOn(childId: String, isOn: Boolean) = store.setOn(childId, isOn)

    suspend fun changeWarningWeeks(by: Int) = store.changeWarningWeeks(by)

    /** What to tell on [today], at most one thing for each child. It counts as told then. */
    suspend fun takeDue(today: LocalDate): List<SizeReminder> {
        val warningWeeks = store.settings.first().warningWeeks
        return active.first().mapNotNull { childId ->
            val prediction = sizes.status(childId, today, warningWeeks).first()?.prediction
                ?: return@mapNotNull null
            val lines = inventory.lines(childId, InventoryKind.CLOTHING).first().map { it.count }
            val check = checkSizes(childId, prediction, lines, store.reported(childId), today)
            store.setReported(childId, check.reported)
            check.reminder
        }
    }
}
