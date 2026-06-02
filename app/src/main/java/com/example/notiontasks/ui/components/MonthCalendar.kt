package com.example.notiontasks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.data.Task
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.*

@Composable
fun MonthCalendar(
    currentMonth: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    selectedDate: LocalDate?,
    onDateSelected: (LocalDate) -> Unit,
    tasksWithDates: List<Task>,
    icalEvents: List<CalendarEvent>,
    isNotion: Boolean,
    onTitleClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val daysInMonth = remember(currentMonth) {
        val firstDayOfMonth = currentMonth.atDay(1)
        val lastDayOfMonth = currentMonth.atEndOfMonth()
        val days = mutableListOf<LocalDate?>()
        
        // Add empty slots for days before the first day of the month
        val firstDayOfWeek = firstDayOfMonth.dayOfWeek.value % 7 // Sunday = 0, Monday = 1...
        repeat(if (firstDayOfWeek == 0) 6 else firstDayOfWeek - 1) { // Adjusted for Monday start
             days.add(null)
        }
        
        for (day in 1..currentMonth.lengthOfMonth()) {
            days.add(currentMonth.atDay(day))
        }
        days
    }

    Column(modifier = modifier.padding(16.dp)) {
        // Month Header with Glassy Effect - Using surfaceContainer for better blending in light mode
        GlassySurface(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            alpha = 0.5f,
            blurRadius = 20f,
            shape = MaterialTheme.shapes.medium,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onMonthChange(currentMonth.minusMonths(1)) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBackIos, contentDescription = "Mois précédent", modifier = Modifier.size(18.dp))
                }
                
                Text(
                    text = currentMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                        .replaceFirstChar { it.uppercase() } + " " + currentMonth.year,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onTitleClick() }
                        .semantics { role = Role.Button }
                )
                
                IconButton(onClick = { onMonthChange(currentMonth.plusMonths(1)) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = "Mois suivant", modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Weekdays Header
        Row(modifier = Modifier.fillMaxWidth()) {
            val weekdays = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")
            weekdays.forEach { day ->
                Text(
                    text = day,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Days Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier.fillMaxWidth().height(300.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(daysInMonth) { date ->
                if (date != null) {
                    val isSelected = date == selectedDate
                    val isToday = date == LocalDate.now()
                    
                    val hasTask = remember(date, tasksWithDates) {
                        tasksWithDates.any { task ->
                            task.allProperties.values.any { prop ->
                                prop.date?.start?.startsWith(date.toString()) == true
                            }
                        }
                    }
                    val hasEvent = remember(date, icalEvents) {
                        icalEvents.any { event ->
                            val start = event.localDate
                            val end = event.localEndDate ?: start
                            start != null && !date.isBefore(start) && !date.isAfter(end)
                        }
                    }

                    val dayShape = MaterialTheme.shapes.medium
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(dayShape)
                            .background(
                                when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> Color.Transparent
                                }
                            )
                            .clickable { onDateSelected(date) }
                            .semantics {
                                role = Role.Button
                                val dayName = date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
                                val activity = when {
                                    hasTask && hasEvent -> "Tâches et événements prévus"
                                    hasTask -> "Tâches prévues"
                                    hasEvent -> "Événements prévus"
                                    else -> "Aucune activité"
                                }
                                val status = when {
                                    isSelected -> "Sélectionné"
                                    isToday -> "Aujourd'hui"
                                    else -> ""
                                }
                                contentDescription = "$dayName, $status, $activity"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                            
                            if (hasTask || hasEvent) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (hasTask) {
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                    if (hasEvent) {
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.aspectRatio(1f))
                }
            }
        }
    }
}
