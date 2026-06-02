package com.example.notiontasks.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notiontasks.ui.theme.SurfaceDarkStandard
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateInput(
    value: String,
    onChanged: (String) -> Unit,
    isNotion: Boolean,
    isError: Boolean = false
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var tempDate by remember { mutableStateOf("") }
    
    val badgeShape = if (isNotion) RoundedCornerShape(3.dp) else CircleShape

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, badgeShape)
                .then(
                    if (isNotion) Modifier.border(
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                        badgeShape
                    ) else Modifier
                )
                .clickable { showDatePicker = true }
                .padding(horizontal = 12.dp)
        ) {
            Text(
                text = value.ifBlank { "AAAA-MM-JJ HH:mm" },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                ),
                color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                Icons.Default.CalendarToday, 
                contentDescription = "Choisir une date", 
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        if (isError) {
            Text(
                text = "Format de date invalide (attendu: YYYY-MM-DD)",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = try {
                val datePart = if (value.contains(" ")) value.split(" ")[0] else value
                val localDate = LocalDate.parse(datePart, DateTimeFormatter.ISO_LOCAL_DATE)
                localDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } catch (e: Exception) {
                System.currentTimeMillis()
            }
        )
        
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let {
                            val localDate = Instant.ofEpochMilli(it)
                                .atZone(ZoneId.of("UTC")) // DatePicker uses UTC millis
                                .toLocalDate()
                            tempDate = localDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                            showDatePicker = false
                            showTimePicker = true
                        }
                    },
                    shape = if (isNotion) RoundedCornerShape(4.dp) else RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) { Text("Continuer") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    shape = if (isNotion) RoundedCornerShape(4.dp) else RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                ) { Text("Annuler") }
            },
            shape = if (isNotion) RoundedCornerShape(8.dp) else DatePickerDefaults.shape
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    selectedDayContainerColor = MaterialTheme.colorScheme.primary,
                    todayContentColor = MaterialTheme.colorScheme.primary,
                    todayDateBorderColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState()
        
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val roundedMinute = (timePickerState.minute / 5) * 5
                        val timeStr = String.format(Locale.getDefault(), "%02d:%02d", timePickerState.hour, roundedMinute)
                        onChanged("$tempDate $timeStr")
                        showTimePicker = false
                    },
                    shape = if (isNotion) RoundedCornerShape(4.dp) else RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) { Text("Enregistrer avec l'heure") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onChanged(tempDate)
                        showTimePicker = false
                    },
                    shape = if (isNotion) RoundedCornerShape(4.dp) else RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                ) { Text("Enregistrer sans l'heure") }
            },
            title = { Text("Choisir l'heure") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(
                        state = timePickerState,
                        colors = TimePickerDefaults.colors(
                            selectorColor = MaterialTheme.colorScheme.primary,
                            periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            periodSelectorSelectedContentColor = MaterialTheme.colorScheme.primary,
                            timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            timeSelectorSelectedContentColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            },
            shape = if (isNotion) RoundedCornerShape(8.dp) else MaterialTheme.shapes.extraLarge
        )
    }
}
