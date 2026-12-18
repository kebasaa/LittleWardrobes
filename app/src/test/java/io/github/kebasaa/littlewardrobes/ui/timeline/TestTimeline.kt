package io.github.kebasaa.littlewardrobes.ui.timeline

import io.github.kebasaa.littlewardrobes.LittleWardrobesApp
import io.github.kebasaa.littlewardrobes.data.db.Tables
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventEntity
import io.github.kebasaa.littlewardrobes.data.db.TimelineEventType
import io.github.kebasaa.littlewardrobes.domain.ids.uuidV7
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/** A child photo or another event, also one that the forms would not make, e.g. without a title. */
fun LittleWardrobesApp.addTimelineEvent(
    childId: String,
    date: LocalDate,
    type: TimelineEventType,
    title: String? = null,
    description: String? = null,
    media: List<String> = emptyList(),
): TimelineEventEntity = runBlocking {
    val event = container.writer.add(
        container.tables.timelineEvents,
        TimelineEventEntity(uuidV7(), childId, date, type, title, description),
    )
    media.forEach { container.mediaStore.attach(it, Tables.TIMELINE_EVENT, event.id) }
    event
}
