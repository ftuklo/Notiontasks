package com.example.notiontasks.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notiontasks.data.AppTheme
import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.data.Task
import com.example.notiontasks.ui.components.*
import com.example.notiontasks.ui.dialogs.EventDetailDialog
import com.example.notiontasks.ui.dialogs.TrashDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun CalendarScreen(
    viewModel: NotionViewModel,
    onOpenSettings: () -> Unit,
    onOpenAddTask: (LocalDate?, LocalTime?) -> Unit,
    onEditTask: (Task) -> Unit,
    onOpenEvent: (CalendarEvent) -> Unit,
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope,
    animatedContentScope: androidx.compose.animation.AnimatedContentScope,
    externalDate: LocalDate? = null,
    onDateChange: (LocalDate?) -> Unit = {},
    isTablet: Boolean = false
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val tasks = uiState.tasks
    val icalEvents = uiState.icalEvents
    val searchQuery = uiState.searchQuery
    val filterCompleted = uiState.filterCompleted
    val filterAssignee = uiState.filterAssignee
    val filterStatus = uiState.filterStatus
    val filterTag = uiState.filterTag
    val currentDatabaseId = viewModel.currentDatabaseId
    val databases = viewModel.databases
    
    val selectedDate = externalDate
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var isSearchActive by remember { mutableStateOf(false) }
    var showFilterChips by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    
    val searchFocusRequester = remember { FocusRequester() }
    val currentTheme = viewModel.appTheme

    // Cleanup when search closes
    LaunchedEffect(isSearchActive) {
        if (!isSearchActive) {
            viewModel.updateSearchQuery("")
            showFilterChips = false
        }
    }

    // Modal states
    var taskToDelete by remember { mutableStateOf<Task?>(null) }
    var eventToDelete by remember { mutableStateOf<CalendarEvent?>(null) }
    var eventToImport by remember { mutableStateOf<CalendarEvent?>(null) }
    var showTrashDialog by remember { mutableStateOf(false) }

    // Navigation back press handling
    BackHandler(isSearchActive || selectedDate != null) {
        if (isSearchActive) {
            isSearchActive = false
        } else if (selectedDate != null) {
            onDateChange(null)
        }
    }

    val combinedTimeline = uiState.combinedTimeline

    if (taskToDelete != null) {
        AlertDialog(
            onDismissRequest = { taskToDelete = null },
            title = { Text("Supprimer la tâche", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("Voulez-vous déplacer cette tâche dans la corbeille ?") },
            confirmButton = {
                Button(
                    onClick = { 
                        viewModel.deleteTask(taskToDelete!!.id)
                        taskToDelete = null 
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { taskToDelete = null }) { Text("Annuler") }
            },
            shape = MaterialTheme.shapes.extraLarge
        )
    }

    if (eventToDelete != null) {
        AlertDialog(
            onDismissRequest = { eventToDelete = null },
            title = { Text("Supprimer l'événement", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("Voulez-vous supprimer cet événement ?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteICalEvent(eventToDelete!!.id)
                        eventToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { eventToDelete = null }) { Text("Annuler") }
            },
            shape = MaterialTheme.shapes.extraLarge
        )
    }

    if (eventToImport != null) {
        AlertDialog(
            onDismissRequest = { eventToImport = null },
            title = { Text("Importer l'événement", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("Voulez-vous créer une tâche Notion à partir de cet événement ?") },
            confirmButton = {
                Button(onClick = {
                    val ev = eventToImport!!
                    val props = mutableMapOf<String, com.example.notiontasks.data.TaskProperty>()
                    props["Name"] = com.example.notiontasks.data.TaskProperty("Name", "title", valueJson = kotlinx.serialization.json.JsonPrimitive(ev.title), isTitle = true)
                    
                    ev.startTime?.let { start ->
                        props["Date"] = com.example.notiontasks.data.TaskProperty("Date", "date", extraDataJson = Json.encodeToJsonElement(com.example.notiontasks.data.NotionDate(start = start)))
                    }
                    
                    viewModel.addNewTaskWithProps(props)
                    eventToImport = null
                }) { Text("Importer") }
            },
            dismissButton = {
                TextButton(onClick = { eventToImport = null }) { Text("Annuler") }
            },
            shape = MaterialTheme.shapes.extraLarge
        )
    }

    if (showTrashDialog) {
        TrashDialog(viewModel = viewModel, onDismiss = { showTrashDialog = false })
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        onDateChange(LocalDate.ofEpochDay(it / (24 * 60 * 60 * 1000)))
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Annuler") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            val dayScrollState = rememberScrollState()

            Column(modifier = Modifier.fillMaxSize()) {
                if (isSearchActive) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        SearchBar(
                            inputField = {
                                SearchBarDefaults.InputField(
                                    query = searchQuery,
                                    onQueryChange = { viewModel.updateSearchQuery(it) },
                                    onSearch = { },
                                    expanded = false,
                                    onExpandedChange = { },
                                    placeholder = { Text("Rechercher...", style = MaterialTheme.typography.bodyLarge) },
                                    leadingIcon = {
                                        IconButton(onClick = {
                                            isSearchActive = false
                                            viewModel.updateSearchQuery("")
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                                        }
                                    },
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (searchQuery.isNotEmpty()) {
                                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                                    Icon(Icons.Default.Close, contentDescription = "Effacer")
                                                }
                                            }
                                            IconButton(onClick = { showFilterChips = !showFilterChips }) {
                                                Icon(
                                                    imageVector = if (showFilterChips) Icons.Default.FilterListOff else Icons.Default.FilterList,
                                                    contentDescription = "Filtres"
                                                )
                                            }
                                        }
                                    }
                                )
                            },
                            expanded = false,
                            onExpandedChange = { },
                            modifier = Modifier.fillMaxWidth(),
                            colors = SearchBarDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) { }
                        
                        LaunchedEffect(Unit) {
                            searchFocusRequester.requestFocus()
                        }
                    }

                    if (showFilterChips) {
                        Column {
                            Text(
                                "FILTRES",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 2.sp
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp)
                            )
                            FilterChips(
                                filterCompleted = filterCompleted,
                                onFilterChange = { viewModel.updateFilter(it) },
                                theme = currentTheme,
                                filterDate = null, // Simplified
                                onDateFilterChange = { },
                                filterAssignee = filterAssignee,
                                onAssigneeFilterChange = { viewModel.updateAssigneeFilter(it) },
                                availableUsers = viewModel.availableUsers,
                                filterStatus = filterStatus,
                                onStatusFilterChange = { viewModel.updateStatusFilter(it) },
                                filterTag = filterTag,
                                onTagFilterChange = { viewModel.updateTagFilter(it) },
                                metadata = uiState.databaseMetadata
                            )
                        }
                    }
                } else if (selectedDate == null) {
                    // Header mois
                    if (viewModel.isCalendarEnabled) {
                        if (isTablet) {
                            Row(modifier = Modifier.fillMaxWidth().height(400.dp)) {
                                Box(modifier = Modifier.weight(1.2f)) {
                                    Column {
                                        MonthCalendar(
                                            currentMonth = currentMonth,
                                            onMonthChange = { currentMonth = it },
                                            selectedDate = selectedDate,
                                            onDateSelected = onDateChange,
                                            tasksWithDates = tasks.filter { task ->
                                                task.allProperties.values.any { prop ->
                                                    val dateStart = prop.date?.start
                                                    !dateStart.isNullOrBlank() && dateStart.any { it.isDigit() }
                                                }
                                            },
                                            icalEvents = icalEvents,
                                            isNotion = false,
                                            onTitleClick = { showDatePicker = true }
                                        )
                                        DatabaseSelector(
                                            databases = databases,
                                            currentDatabaseId = currentDatabaseId,
                                            onSelectDatabase = { viewModel.selectDatabase(it) },
                                            theme = currentTheme,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Box(modifier = Modifier.weight(1f)) {
                                    AllTasksView(
                                        displayTimeline = combinedTimeline.filter { it is TimelineItem.NotionTask },
                                        globalResults = emptyList(),
                                        isSearchActive = false,
                                        parsedDate = null,
                                        currentDatabaseId = currentDatabaseId,
                                        databases = databases,
                                        currentTheme = currentTheme,
                                        viewModel = viewModel,
                                        onDateChange = onDateChange,
                                        onEditTask = onEditTask,
                                        onDeleteTask = { taskToDelete = it },
                                        taskToImport = { /* Handle task import if needed */ },
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedContentScope = animatedContentScope
                                    )
                                }
                            }
                        } else {
                            MonthCalendar(
                                currentMonth = currentMonth,
                                onMonthChange = { currentMonth = it },
                                selectedDate = selectedDate,
                                onDateSelected = onDateChange,
                                tasksWithDates = tasks.filter { task ->
                                    task.allProperties.values.any { prop ->
                                        val dateStart = prop.date?.start
                                        !dateStart.isNullOrBlank() && dateStart.any { it.isDigit() }
                                    }
                                },
                                icalEvents = icalEvents,
                                isNotion = false,
                                onTitleClick = { showDatePicker = true },
                                modifier = Modifier.fillMaxWidth().height(400.dp)
                            )
                            
                            DatabaseSelector(
                                databases = databases,
                                currentDatabaseId = currentDatabaseId,
                                onSelectDatabase = { viewModel.selectDatabase(it) },
                                theme = currentTheme,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    } else {
                        // Si calendrier désactivé, on affiche juste le sélecteur de base
                        Spacer(Modifier.height(16.dp))
                        DatabaseSelector(
                            databases = databases,
                            currentDatabaseId = currentDatabaseId,
                            onSelectDatabase = { viewModel.selectDatabase(it) },
                            theme = currentTheme,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    // Header jour
                    val dateStr = selectedDate.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault()))
                    
                    val titleAlpha = (1f - (dayScrollState.value / 300f)).coerceIn(0.6f, 1f)
                    val titleScale = (1f - (dayScrollState.value / 1500f)).coerceIn(0.92f, 1f)

                    CalendarHeader(
                        title = dateStr.replaceFirstChar { it.uppercase() },
                        onPreviousClick = {
                            onDateChange(selectedDate.minusDays(1))
                        },
                        onNextClick = {
                            onDateChange(selectedDate.plusDays(1))
                        },
                        onTitleClick = { showDatePicker = true },
                        titleAlpha = titleAlpha,
                        titleScale = titleScale
                    )
                }

                // CONTENU
                Box(
                    modifier = Modifier.weight(1f)
                ) {
                    if (selectedDate != null && !isSearchActive) {
                        DayScheduleView(
                            selectedDate = selectedDate,
                            combinedTimeline = combinedTimeline,
                            onEditTask = onEditTask,
                            onToggleTask = { viewModel.toggleTaskCompletion(it) },
                            onDeleteTask = { taskToDelete = it },
                            onAddTaskAtTime = { time -> onOpenAddTask(selectedDate, time) },
                            onDeleteEvent = { eventToDelete = it },
                            onClickEvent = onOpenEvent,
                            viewModel = viewModel,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedContentScope = animatedContentScope,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val displayTimeline = remember(combinedTimeline, selectedDate, isSearchActive) {
                            if (selectedDate == null && !isSearchActive) {
                                combinedTimeline.filter { it is TimelineItem.NotionTask }
                            } else {
                                combinedTimeline
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp, 
                                end = 16.dp, 
                                top = 0.dp,
                                bottom = 140.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (isSearchActive && searchQuery.isEmpty()) {
                                item {
                                    SearchSuggestionsSection(
                                        onSuggestionClick = { viewModel.updateSearchQuery(it) },
                                        theme = currentTheme
                                    )
                                }
                            }
                            if (!isSearchActive && selectedDate == null) {
                                // Title removed to avoid redundancy with DatabaseSelector
                            }

                            items(displayTimeline) { item ->
                                when (item) {
                                    is TimelineItem.NotionTask -> {
                                        TaskItem(
                                            task = item.task,
                                            onToggle = { viewModel.toggleTaskCompletion(item.task) },
                                            onDelete = { taskToDelete = item.task },
                                            onClick = { onEditTask(item.task) },
                                            propertyOrder = viewModel.propertyOrder,
                                            hiddenProperties = viewModel.hiddenProperties,
                                            theme = currentTheme,
                                            highlightQuery = searchQuery,
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedContentScope = animatedContentScope
                                        )
                                    }
                                    is TimelineItem.Event -> {
                                        EventSummaryItem(
                                            event = item.event,
                                            onClick = { onOpenEvent(item.event) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom UI
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(16.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                if (!isSearchActive) {
                    var showProfileMenu by remember { mutableStateOf(false) }
                    
                    // FAB Menu (Profile)
                    AnimatedVisibility(
                        visible = showProfileMenu,
                        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(bottom = 72.dp, start = 4.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            ProfileFabMenuItem(
                                label = "Tâches complétées",
                                icon = Icons.Default.CheckCircle,
                                onClick = {
                                    context.vibrateDevice()
                                    showProfileMenu = false
                                    viewModel.updateFilter(true)
                                    isSearchActive = true
                                }
                            )
                            ProfileFabMenuItem(
                                label = "Corbeille",
                                icon = Icons.Default.Delete,
                                onClick = { 
                                    context.vibrateDevice()
                                    showProfileMenu = false
                                    showTrashDialog = true
                                }
                            )
                            ProfileFabMenuItem(
                                label = "Paramètres",
                                icon = Icons.Default.Settings,
                                onClick = { 
                                    context.vibrateDevice()
                                    showProfileMenu = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }

                    PillSurface(
                        widthFraction = 0.95f,
                        height = 64.dp,
                        theme = currentTheme
                    ) {
                        Box(modifier = Modifier.padding(start = 4.dp)) {
                            IconButton(
                                onClick = { 
                                    context.vibrateDevice()
                                    showProfileMenu = !showProfileMenu 
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (showProfileMenu) Icons.Default.Close else Icons.Default.AccountCircle, 
                                    contentDescription = "Profil",
                                    modifier = Modifier.size(28.dp),
                                    tint = if (showProfileMenu) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (isSearchActive) {
                            FilledTonalIconButton(
                                onClick = { 
                                    context.vibrateDevice()
                                    isSearchActive = false 
                                },
                                modifier = Modifier.size(48.dp),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "Fermer la recherche",
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { 
                                    context.vibrateDevice()
                                    isSearchActive = true 
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "Rechercher",
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selectedDate == null) {
                                GlassySurface(
                                    onClick = { 
                                        context.vibrateDevice()
                                        onDateChange(LocalDate.now()) 
                                    },
                                    containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(12.dp),
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    alpha = 0.6f,
                                    shape = CircleShape,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
                                    ) {
                                        Icon(Icons.Default.Today, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Aujourd'hui", 
                                            style = MaterialTheme.typography.labelLarge, 
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }
                            } else {
                                GlassySurface(
                                    onClick = { 
                                        context.vibrateDevice()
                                        onDateChange(null) 
                                    },
                                    containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(12.dp),
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    alpha = 0.6f,
                                    shape = CircleShape,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Accueil", 
                                            style = MaterialTheme.typography.labelLarge, 
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        GlassySurface(
                            onClick = { 
                                context.vibrateDevice()
                                onOpenAddTask(selectedDate ?: LocalDate.now(), null) 
                            },
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            alpha = 1.0f,
                            shape = CircleShape,
                            blurRadius = 0f,
                            shadowElevation = 4.dp,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Ajouter", modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileFabMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        tonalElevation = 4.dp,
        modifier = Modifier.shadow(4.dp, CircleShape)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun tryParseDate(text: String): LocalDate? {
    return null // Placeholder logic
}

@Composable
fun SearchSuggestionsSection(onSuggestionClick: (String) -> Unit, theme: AppTheme) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            "SUGGESTIONS",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp
            ),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SuggestionTile("Aujourd'hui", Icons.Default.Today, { onSuggestionClick("Aujourd'hui") }, theme)
            SuggestionTile("Demain", Icons.Default.Event, { onSuggestionClick("Demain") }, theme)
            SuggestionTile("Urgent", Icons.Default.PriorityHigh, { onSuggestionClick("Urgent") }, theme)
        }
    }
}

@Composable
fun SuggestionTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    theme: AppTheme
) {
    val accentColor = MaterialTheme.colorScheme.primary
    
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        modifier = Modifier.width(140.dp).height(100.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(accentColor.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun FilterChips(
    filterCompleted: Boolean?,
    onFilterChange: (Boolean?) -> Unit,
    theme: AppTheme,
    filterDate: LocalDate?,
    onDateFilterChange: (LocalDate?) -> Unit,
    filterAssignee: String?,
    onAssigneeFilterChange: (String?) -> Unit,
    availableUsers: List<com.example.notiontasks.data.Person>,
    filterStatus: String?,
    onStatusFilterChange: (String?) -> Unit,
    filterTag: String?,
    onTagFilterChange: (String?) -> Unit,
    metadata: com.example.notiontasks.data.DatabaseMetadata?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        NotionFilterChip(
            selected = filterCompleted == null,
            onClick = { onFilterChange(null) },
            label = { Text("Tous") },
            theme = theme
        )
        NotionFilterChip(
            selected = filterCompleted == false,
            onClick = { onFilterChange(false) },
            label = { Text("À faire") },
            theme = theme
        )
        NotionFilterChip(
            selected = filterCompleted == true,
            onClick = { onFilterChange(true) },
            label = { Text("Terminé") },
            theme = theme
        )
        
        VerticalDivider(modifier = Modifier.height(32.dp).padding(horizontal = 4.dp))
        
        NotionFilterChip(
            selected = filterDate != null,
            onClick = { },
            label = { Text(filterDate?.toString() ?: "Date") },
            theme = theme
        )
    }
}
