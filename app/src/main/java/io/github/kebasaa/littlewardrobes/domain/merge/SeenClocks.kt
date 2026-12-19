package io.github.kebasaa.littlewardrobes.domain.merge

import io.github.kebasaa.littlewardrobes.domain.hlc.Hlc

// Which changes a version of a row includes (work_plan.md B8 "Merge"). It is read from the row alone, so the
// merge can tell an edit made at the same time on two phones from one that followed the other, also for a file
// without a phone behind it.
//
// Changes of one phone to a row follow each other, so its last one stands for all. Most of these are still the
// clock of some field. One whose fields were all changed later by another phone is not: it is noted under a
// key that starts with SEEN, in the same map.

private const val SEEN = "seen:"

/** The last change of each device that is in these clocks (`SyncMeta.fieldClocks`), by the device. */
fun Map<String, Hlc>.lastByDevice(): Map<String, Hlc> = latestByDevice(values)

internal fun latestByDevice(clocks: Iterable<Hlc>): Map<String, Hlc> {
    val latest = mutableMapOf<String, Hlc>()
    for (clock in clocks) {
        val known = latest[clock.deviceId]
        if (known == null || clock > known) latest[clock.deviceId] = clock
    }
    return latest
}

/** Whether a version with these last changes by device includes the change made at [clock]. */
internal fun Map<String, Hlc>.includes(clock: Hlc): Boolean = get(clock.deviceId).let { it != null && it >= clock }

/** Whether it includes everything that [other] does. */
internal fun Map<String, Hlc>.includesAll(other: Map<String, Hlc>): Boolean = other.values.all { includes(it) }

/** The clocks of the fields only. */
internal fun Map<String, Hlc>.ofFields(): Map<String, Hlc> = filterKeys { !it.startsWith(SEEN) }

/**
 * The clocks to store for a row whose fields have the clocks [fields] and that includes the changes [seen]. The
 * same arguments always give the same result.
 */
internal fun clocksOf(fields: Map<String, Hlc>, seen: Map<String, Hlc>): Map<String, Hlc> {
    val inFields = fields.lastByDevice()
    return fields + seen.filterValues { !inFields.includes(it) }.mapKeys { (device, _) -> SEEN + device }
}

/** These clocks after a change of [fields] at [now]. Nothing they included is forgotten. */
fun Map<String, Hlc>.changedAt(now: Hlc, fields: Set<String>): Map<String, Hlc> =
    clocksOf(ofFields() + fields.associateWith { now }, lastByDevice())
