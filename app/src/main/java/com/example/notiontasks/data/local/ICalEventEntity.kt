package com.example.notiontasks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.notiontasks.data.CalendarEvent

@Entity(tableName = "ical_events")
data class ICalEventEntity(
    @PrimaryKey val id: String,
    val title: String,
    val startDate: String,
    val endDate: String? = null,
    val startTime: String?,
    val endTime: String?,
    val location: String?,
    val description: String?,
    val color: Int,
    val sourceName: String,
    val sourceUrl: String,
    val lastFetched: Long = System.currentTimeMillis()
)

fun ICalEventEntity.toDomain(): CalendarEvent = CalendarEvent(
    id = id,
    title = title,
    startDate = startDate,
    endDate = endDate,
    startTime = startTime,
    endTime = endTime,
    location = location,
    description = description,
    color = color,
    sourceName = sourceName
)

fun CalendarEvent.toEntity(sourceUrl: String): ICalEventEntity = ICalEventEntity(
    id = id,
    title = title,
    startDate = startDate,
    endDate = endDate,
    startTime = startTime,
    endTime = endTime,
    location = location,
    description = description,
    color = color,
    sourceName = sourceName,
    sourceUrl = sourceUrl
)
