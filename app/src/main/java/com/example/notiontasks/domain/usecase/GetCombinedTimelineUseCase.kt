package com.example.notiontasks.domain.usecase

import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.data.Task
import com.example.notiontasks.ui.TimelineItem
import com.example.notiontasks.ui.tryParseDate
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import javax.inject.Inject

class GetCombinedTimelineUseCase @Inject constructor() {

    operator fun invoke(
        tasks: List<Task>,
        icalEvents: List<CalendarEvent>,
        searchQuery: String,
        filterCompleted: Boolean?,
        morningTime: Int,
        noonTime: Int,
        eveningTime: Int
    ): List<TimelineItem> {
        val items = mutableListOf<TimelineItem>()
        
        val searchLower = searchQuery.lowercase().trim()
        val parsedDate = tryParseDate(searchQuery, morningTime, noonTime, eveningTime)
        
        val dateFilter = parsedDate.mainDate?.toLocalDate()?.toString()

        // 1. Filter iCal Events
        val filteredEvents = icalEvents.filter { event ->
            val eventStart = event.localDate
            val eventEnd = event.localEndDate ?: eventStart
            
            val matchesDate = if (dateFilter != null) {
                val filterLocalDate = LocalDate.parse(dateFilter)
                eventStart != null && !filterLocalDate.isBefore(eventStart) && !filterLocalDate.isAfter(eventEnd)
            } else true

            val matchesText = if (searchLower.isEmpty()) true else {
                event.title.contains(searchLower, ignoreCase = true) || 
                event.sourceName.contains(searchLower, ignoreCase = true)
            }
            matchesDate && matchesText
        }

        // 2. Filter Notion Tasks
        val filteredTasks = tasks.filter { task ->
            val matchesFilter = when (filterCompleted) {
                true -> task.isCompleted
                false -> !task.isCompleted
                null -> true
            }
            if (!matchesFilter) return@filter false

            val matchesDate = if (dateFilter != null) {
                task.allProperties.values.any { 
                    val d = (it.date?.start ?: if (it.type == "date") it.displayValue else null)
                    d?.startsWith(dateFilter) == true || it.displayValue.contains(dateFilter)
                }
            } else true

            val matchesText = if (searchLower.isEmpty()) true else {
                task.title.contains(searchLower, ignoreCase = true) || 
                task.allProperties.values.any { it.displayValue.contains(searchLower, ignoreCase = true) }
            }

            matchesDate && matchesText
        }

        // 3. Assemble
        filteredEvents.forEach { items.add(TimelineItem.Event(it)) }
        filteredTasks.forEach { task ->
            var taskTime: LocalTime? = null
            var taskEndTime: LocalTime? = null
            var taskDate: LocalDate? = null
            var taskEndDate: LocalDate? = null
            
            val currentOffset = OffsetDateTime.now().offset
            
            task.allProperties.values.forEach { prop ->
                val dateStart = prop.date?.start ?: (if (prop.type == "date") prop.displayValue else null)
                if (!dateStart.isNullOrBlank()) {
                    try {
                        if (dateStart.contains("T")) {
                            val dateTime = OffsetDateTime.parse(dateStart).withOffsetSameInstant(currentOffset)
                            taskDate = dateTime.toLocalDate()
                            taskTime = dateTime.toLocalTime()
                        } else {
                            taskDate = LocalDate.parse(dateStart.take(10))
                        }
                    } catch (_: Exception) {}
                }
                val dateEnd = prop.date?.end
                if (!dateEnd.isNullOrBlank()) {
                    try {
                        if (dateEnd.contains("T")) {
                            val dateTime = OffsetDateTime.parse(dateEnd).withOffsetSameInstant(currentOffset)
                            taskEndDate = dateTime.toLocalDate()
                            taskEndTime = dateTime.toLocalTime()
                        } else {
                            taskEndDate = LocalDate.parse(dateEnd.take(10))
                        }
                    } catch (_: Exception) {}
                }
            }
            items.add(TimelineItem.NotionTask(task, taskTime, taskEndTime, taskDate, taskEndDate ?: taskDate))
        }

        // 4. Sort
        return items.sortedWith(compareBy<TimelineItem> { it.date ?: LocalDate.MAX }.thenBy { it.startTime ?: LocalTime.MIN })
    }
}
