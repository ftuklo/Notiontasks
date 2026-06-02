package com.example.notiontasks.ui.dialogs

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notiontasks.ui.NotionViewModel
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun AddUniversalOverlay(
    initialDate: LocalDate? = null,
    initialTime: LocalTime? = null,
    initialTitle: String? = null,
    isQuickAdd: Boolean = false,
    viewModel: NotionViewModel,
    onDismiss: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedContentScope: AnimatedContentScope? = null
) {
    var selectedType by remember { mutableIntStateOf(if (isQuickAdd) 0 else 0) } 
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    
    // Auto-focus on Quick Add
    val focusRequester = remember { FocusRequester() }
    
    LaunchedEffect(isQuickAdd) {
        if (isQuickAdd) {
            // Give some time for the sheet to expand
            delay(300)
            focusRequester.requestFocus()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Close Button at the top left - aligned with TaskFormOverlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 16.dp), // Add extra top padding to align with edit screen
                contentAlignment = Alignment.TopStart
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.padding(start = 4.dp) // Align horizontally with navigationIcon
                ) {
                    Icon(
                        Icons.Default.Close, 
                        contentDescription = "Fermer",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Task/Event Selector below the close button
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .fillMaxWidth()
            ) {
                SegmentedButton(
                    selected = selectedType == 0,
                    onClick = { selectedType = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.AutoMirrored.Filled.List, null) }
                ) {
                    Text("Tâche Notion")
                }
                SegmentedButton(
                    selected = selectedType == 1,
                    onClick = { selectedType = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Default.Event, null) }
                ) {
                    Text("Événement Google")
                }
            }
        }

        if (selectedType == 0) {
            TaskFormContent(
                title = "Nouvelle Tâche",
                initialTitle = initialTitle,
                initialDate = initialDate,
                focusRequesterOverride = focusRequester,
                viewModel = viewModel,
                onDismiss = onDismiss,
                onSave = { props ->
                    viewModel.addNewTaskWithProps(props)
                    onDismiss()
                },
                sharedTransitionScope = sharedTransitionScope,
                animatedContentScope = animatedContentScope
            )
        } else {
            GoogleEventFormContent(
                viewModel = viewModel,
                initialDate = initialDate,
                initialTime = initialTime,
                initialTitle = initialTitle,
                onDismiss = onDismiss
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleEventFormContent(
    viewModel: NotionViewModel,
    initialDate: LocalDate?,
    initialTime: LocalTime?,
    initialTitle: String?,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initialTitle ?: "") }
    var startDate by remember { mutableStateOf(initialDate ?: LocalDate.now()) }
    var endDate by remember { mutableStateOf(startDate) }
    var startTime by remember { mutableStateOf(initialTime) }
    var endTime by remember { mutableStateOf(initialTime?.plusHours(1)) }
    var location by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    var hasEndDate by remember { mutableStateOf(false) }
    var hasEndTime by remember { mutableStateOf(startTime != null) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = startDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        startDate = LocalDate.ofEpochDay(it / (24 * 60 * 60 * 1000))
                        if (!hasEndDate || endDate.isBefore(startDate)) {
                            endDate = startDate
                        }
                    }
                    showStartDatePicker = false
                }) { Text("OK") }
            }
        ) { DatePicker(state = datePickerState) }
    }

    if (showEndDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = endDate.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        endDate = LocalDate.ofEpochDay(it / (24 * 60 * 60 * 1000))
                    }
                    showEndDatePicker = false
                }) { Text("OK") }
            }
        ) { DatePicker(state = datePickerState) }
    }

    if (showStartTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = startTime?.hour ?: 12,
            initialMinute = startTime?.minute ?: 0
        )
        AlertDialog(
            onDismissRequest = { showStartTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    startTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                    hasEndTime = true
                    if (endTime == null) endTime = startTime?.plusHours(1)
                    showStartTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showStartTimePicker = false }) { Text("Annuler") }
            },
            text = { TimePicker(state = timePickerState) }
        )
    }

    if (showEndTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = endTime?.hour ?: 13,
            initialMinute = endTime?.minute ?: 0
        )
        AlertDialog(
            onDismissRequest = { showEndTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    endTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                    showEndTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showEndTimePicker = false }) { Text("Annuler") }
            },
            text = { TimePicker(state = timePickerState) }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Nouvel événement Google", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Titre de l'événement") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        )

        // START DATE/TIME
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DÉBUT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedCard(onClick = { showStartDatePicker = true }, modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Today, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(startDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy")), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (hasEndTime) {
                    OutlinedCard(onClick = { showStartTimePicker = true }, modifier = Modifier.weight(0.7f)) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccessTime, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(startTime?.toString() ?: "--:--", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // TOGGLES
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { hasEndTime = !hasEndTime }) {
                Checkbox(checked = hasEndTime, onCheckedChange = { hasEndTime = it })
                Text("Heure précise", style = MaterialTheme.typography.bodySmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { hasEndDate = !hasEndDate }) {
                Checkbox(checked = hasEndDate, onCheckedChange = { hasEndDate = it })
                Text("Date de fin", style = MaterialTheme.typography.bodySmall)
            }
        }

        // END DATE/TIME
        if (hasEndDate || hasEndTime) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("FIN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasEndDate) {
                        OutlinedCard(onClick = { showEndDatePicker = true }, modifier = Modifier.weight(1f)) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Today, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(endDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy")), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (hasEndTime) {
                        OutlinedCard(onClick = { showEndTimePicker = true }, modifier = Modifier.weight(0.7f)) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AccessTime, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(endTime?.toString() ?: "--:--", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = location,
            onValueChange = { location = it },
            label = { Text("Lieu") },
            leadingIcon = { Icon(Icons.Default.LocationOn, null) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Notes, null) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            minLines = 3
        )

        Button(
            onClick = {
                viewModel.createGoogleEvent(
                    title = title,
                    startDate = startDate,
                    endDate = if (hasEndDate) endDate else null,
                    startTime = if (hasEndTime) startTime else null,
                    endTime = if (hasEndTime) endTime else null,
                    location = location,
                    description = description
                )
                onDismiss()
            },
            enabled = title.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = CircleShape
        ) {
            Text("Créer l'événement", fontWeight = FontWeight.Bold)
        }
        
        Spacer(Modifier.height(16.dp))
    }
}
