package com.example.notiontasks.ui

import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.data.Task
import java.time.LocalDate
import java.time.LocalTime

sealed class TimelineItem {
    abstract val startTime: LocalTime?
    abstract val endTime: LocalTime?
    abstract val date: LocalDate?
    abstract val endDate: LocalDate?

    data class Event(val event: CalendarEvent) : TimelineItem() {
        override val startTime: LocalTime? = event.localStartTime
        override val endTime: LocalTime? = event.localEndTime
        override val date: LocalDate? = event.localDate
        override val endDate: LocalDate? = event.localEndDate
    }

    data class NotionTask(
        val task: Task,
        override val startTime: LocalTime?,
        override val endTime: LocalTime?,
        override val date: LocalDate?,
        override val endDate: LocalDate? = null
    ) : TimelineItem()
}

fun List<TimelineItem>.findTaskById(taskId: String): com.example.notiontasks.data.Task? {
    return filterIsInstance<TimelineItem.NotionTask>().find { it.task.id == taskId }?.task
}

fun List<TimelineItem>.findEventById(eventId: String): com.example.notiontasks.data.CalendarEvent? {
    return filterIsInstance<TimelineItem.Event>().find { it.event.id == eventId }?.event
}
