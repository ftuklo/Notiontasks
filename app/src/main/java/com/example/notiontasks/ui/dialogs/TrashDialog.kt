package com.example.notiontasks.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.notiontasks.ui.NotionViewModel
import com.example.notiontasks.ui.components.EmptyState
import com.example.notiontasks.ui.components.GlassySurface
import com.example.notiontasks.ui.components.vibrateDevice
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashDialog(
    viewModel: NotionViewModel,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val deletedTasks by viewModel.deletedTasks.collectAsState(initial = emptyList())
    val uiState by viewModel.uiState.collectAsState()
    
    // Observer tous les événements pour identifier ceux qui sont masqués
    val allEventsIncludingDeleted by viewModel.repository.getICalEventsFlow().collectAsState(initial = emptyList())
    val actualDeletedEvents = remember(allEventsIncludingDeleted, uiState.icalEvents) {
        allEventsIncludingDeleted.filter { event -> 
            uiState.icalEvents.none { it.id == event.id } 
        }
    }

    val isNotion = false

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Header standardisé (similaire à SettingsOverlay)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 24.dp) // Guard margin
                        .height(64.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { 
                        context.vibrateDevice()
                        onDismiss() 
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retour",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        "Corbeille",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        letterSpacing = 1.sp
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    if (deletedTasks.isEmpty() && actualDeletedEvents.isEmpty()) {
                        EmptyState(
                            icon = Icons.Default.DeleteForever,
                            message = "La corbeille est vide",
                            subMessage = "Tout est propre ! Vos éléments supprimés apparaîtront ici."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
                        ) {
                            if (deletedTasks.isNotEmpty()) {
                                item {
                                    Text(
                                        "TÂCHES SUPPRIMÉES",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 2.sp
                                    )
                                }
                                items(deletedTasks) { task ->
                                    TrashItemRow(
                                        title = task.title,
                                        onRestore = { viewModel.restoreTask(task.id) },
                                        onDelete = { viewModel.deleteTaskPermanently(task.id) },
                                        isNotion = isNotion
                                    )
                                }
                            }
                            
                            if (actualDeletedEvents.isNotEmpty()) {
                                item {
                                    if (deletedTasks.isNotEmpty()) Spacer(modifier = Modifier.height(24.dp))
                                    Text(
                                        "ÉVÉNEMENTS MASQUÉS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 2.sp
                                    )
                                }
                                items(actualDeletedEvents) { event ->
                                    val formattedDate = try {
                                        val localDate = LocalDate.parse(event.startDate, DateTimeFormatter.ISO_LOCAL_DATE)
                                        localDate.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault()))
                                    } catch(e: Exception) {
                                        event.startDate
                                    }
                                    
                                    val info = buildString {
                                        append(event.sourceName)
                                        append(" • ")
                                        append(formattedDate)
                                        if (event.startTime != null) {
                                            append(" à ${event.startTime}")
                                            if (event.endTime != null) append(" - ${event.endTime}")
                                        }
                                        if (!event.location.isNullOrBlank()) {
                                            append("\n📍 ")
                                            append(event.location)
                                        }
                                    }
                                    
                                    TrashItemRow(
                                        title = event.title,
                                        subtitle = info,
                                        onRestore = { viewModel.restoreICalEvent(event.id) },
                                        onDelete = null,
                                        isNotion = isNotion
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrashItemRow(
    title: String,
    subtitle: String? = null,
    onRestore: () -> Unit,
    onDelete: (() -> Unit)?,
    isNotion: Boolean
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 100.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .padding(vertical = 4.dp, horizontal = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
            
            Spacer(Modifier.width(8.dp))
            
            // "Rétablir" button standardized to 48dp height
                Surface(
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onRestore()
                },
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Restore,
                        contentDescription = "Rétablir",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Rétablir",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                }
            }
            
            if (onDelete != null) {
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onDelete()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Default.DeleteForever,
                        contentDescription = "Supprimer définitivement",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

