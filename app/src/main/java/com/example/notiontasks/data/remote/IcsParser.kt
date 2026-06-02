package com.example.notiontasks.data.remote

import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.data.ICalSource
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IcsParser @Inject constructor() {

    fun parse(content: String, source: ICalSource): List<CalendarEvent> {
        val unfoldedContent = content.replace(Regex("\r?\n[ \t]"), "")
        val events = mutableListOf<CalendarEvent>()
        
        unfoldedContent.split("BEGIN:VEVENT").drop(1).forEach { veventText ->
            val lines = veventText.lines()
            fun getFullLine(name: String): String? = lines.find { it.startsWith("$name:") || it.startsWith("$name;") }?.trim()
            fun getPropValue(name: String): String? = getFullLine(name)?.substringAfter(":")?.trim()

            val summary = getPropValue("SUMMARY") ?: "Sans titre"
            val dtstartLine = getFullLine("DTSTART") ?: return@forEach
            val dtendLine = getFullLine("DTEND") ?: ""
            
            val startRawValue = dtstartLine.substringAfterLast(":").trim()
            
            val startDt = parseDateTime(dtstartLine) ?: return@forEach
            val endDt = if (dtendLine.isNotEmpty()) parseDateTime(dtendLine) else null
            
            val isAllDay = !startRawValue.contains("T")
            val formattedDate = startDt.toLocalDate().toString()
            val formattedEndDate = endDt?.toLocalDate()?.let {
                if (isAllDay && it.isAfter(startDt.toLocalDate())) it.minusDays(1).toString()
                else it.toString()
            }
            val startTime = if (!isAllDay) startDt.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")) else null
            val endTime = if (endDt != null && !isAllDay) {
                endDt.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
            } else null
            
            val location = getPropValue("LOCATION")
            val description = getPropValue("DESCRIPTION")
            val uid = getPropValue("UID") ?: "${source.url}_${summary}_${startRawValue}"
            
            events.add(CalendarEvent(uid, summary, formattedDate, formattedEndDate, startTime, endTime, location, description, source.color, source.name))
        }
        return events
    }

    private fun parseDateTime(line: String): LocalDateTime? {
        val value = line.substringAfterLast(":").trim()
        if (value.length < 8) return null
        return try {
            if (value.contains("T")) {
                val cleanValue = value.substringBefore("Z")
                val format = when {
                    cleanValue.length >= 15 -> "yyyyMMdd'T'HHmmss"
                    cleanValue.length >= 13 -> "yyyyMMdd'T'HHmm"
                    else -> "yyyyMMdd'T'HHmmss"
                }
                val formatter = DateTimeFormatter.ofPattern(format)
                val localDateTime = LocalDateTime.parse(cleanValue, formatter)
                
                if (value.endsWith("Z")) {
                    localDateTime.atZone(ZoneOffset.UTC).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
                } else if (line.contains("TZID=")) {
                    val tzid = line.substringAfter("TZID=").substringBefore(":")
                    localDateTime.atZone(ZoneId.of(tzid)).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
                } else {
                    localDateTime
                }
            } else {
                LocalDate.parse(value.take(8), DateTimeFormatter.ofPattern("yyyyMMdd")).atStartOfDay()
            }
        } catch (_: Exception) { null }
    }
}
