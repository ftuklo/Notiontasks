package com.example.notiontasks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.ui.theme.SurfaceDarkStandard
import java.time.format.DateTimeFormatter
import java.util.*

@Composable
fun EventDetailDialog(
    event: CalendarEvent,
    onDismiss: () -> Unit,
    onDelete: () -> Unit = {},
    onImportAsTask: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    event.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Fermer",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Date and Time
                EventDetailRow(
                    icon = Icons.Default.Event,
                    text = buildString {
                        val dateFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault())
                        append(event.localDate?.format(dateFormatter) ?: event.startDate)
                        if (event.startTime != null) {
                            append("\n")
                            append(event.startTime)
                            if (event.endTime != null) {
                                append(" - ")
                                append(event.endTime)
                            }
                        }
                    }
                )

                // Location
                if (!event.location.isNullOrBlank()) {
                    EventDetailRow(
                        icon = Icons.Default.LocationOn,
                        text = event.location
                    )
                }

                // Description
                if (!event.description.isNullOrBlank()) {
                    EventDetailRow(
                        icon = Icons.AutoMirrored.Filled.Notes,
                        text = event.description
                    )
                }

                // Source
                EventDetailRow(
                    icon = Icons.Default.Info,
                    text = "Source : ${event.sourceName}",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(
                    onClick = onDelete, 
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Supprimer")
                }
                Button(onClick = onImportAsTask) {
                    Text("Importer en tâche")
                }
            }
        },
        shape = MaterialTheme.shapes.extraLarge
    )
}

@Composable
private fun EventDetailRow(
    icon: ImageVector,
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            lineHeight = 20.sp
        )
    }
}
