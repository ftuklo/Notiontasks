package com.example.notiontasks.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notiontasks.data.*
import com.example.notiontasks.ui.components.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.*

@Composable
fun SyncStatusBar(isRefreshing: Boolean, lastSyncTime: Long?) {
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val timeStr = remember(lastSyncTime) {
        lastSyncTime?.let {
            val dateTime = LocalDateTime.ofEpochSecond(it / 1000, 0, java.time.ZoneOffset.UTC)
            dateTime.format(formatter)
        }
    }

    AnimatedVisibility(
        visible = isRefreshing || lastSyncTime != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        GlassySurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .height(32.dp),
            containerColor = if (isRefreshing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            alpha = 0.4f,
            blurRadius = 30f,
            shape = CircleShape
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Synchronisation...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                } else if (timeStr != null) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "À jour ($timeStr)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun NotionTaskScreen(
    viewModel: NotionViewModel,
    onEditTask: (Task) -> Unit,
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope,
    animatedContentScope: androidx.compose.animation.AnimatedContentScope,
    onGoToDate: (LocalDate) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val filteredTasks by viewModel.filteredTasks.collectAsState()
    
    val dailyBrief = remember(uiState.combinedTimeline) {
        val today = LocalDate.now()
        val todayItems = uiState.combinedTimeline.filter { it.date == today }
        val tasks = todayItems.filterIsInstance<TimelineItem.NotionTask>()
        val events = todayItems.filterIsInstance<TimelineItem.Event>()
        
        if (tasks.isEmpty() && events.isEmpty()) {
            "Journée calme en perspective. Profitez-en pour planifier demain !"
        } else {
            val taskMsg = if (tasks.isNotEmpty()) "${tasks.size} tâches au programme" else ""
            val eventMsg = if (events.isNotEmpty()) "${events.size} événements" else ""
            val join = if (taskMsg.isNotEmpty() && eventMsg.isNotEmpty()) " et " else ""
            
            val urgentTasks = tasks.count { it.task.title.contains("urgent", true) || it.task.allProperties.values.any { p -> p.displayValue.contains("urgent", true) } }
            val urgentMsg = if (urgentTasks > 0) ". Attention, $urgentTasks sont prioritaires !" else "."
            
            "Bonjour ! Aujourd'hui, vous avez $taskMsg$join$eventMsg$urgentMsg"
        }
    }
    
    val isRefreshing = uiState.isRefreshing
    val searchQuery = uiState.searchQuery
    val currentTheme = viewModel.appTheme
    val filterCompleted = uiState.filterCompleted
    val filterDate = uiState.filterDate
    val filterAssignee = uiState.filterAssignee
    val filterStatus = uiState.filterStatus
    val filterTag = uiState.filterTag

    val databases = viewModel.databases
    val currentDatabaseId = viewModel.currentDatabaseId

    var taskToDelete by remember { mutableStateOf<Task?>(null) }
    var taskToImport by remember { mutableStateOf<Task?>(null) }
    val listState = rememberLazyListState()

    val parsedDate = remember(searchQuery) { tryParseDate(searchQuery, viewModel.morningTime, viewModel.noonTime, viewModel.eveningTime) }

    val globalResults = remember(uiState.globalSearchResults, uiState.tasks) {
        uiState.globalSearchResults.filter { global ->
            uiState.tasks.none { it.id == global.id }
        }
    }

    val shouldLoadMore = remember {
        derivedStateOf {
            val lastVisibleItem = listState.layoutInfo.visibleItemsInfo.lastOrNull()
            lastVisibleItem != null && lastVisibleItem.index >= listState.layoutInfo.totalItemsCount - 5
        }
    }

    LaunchedEffect(shouldLoadMore.value) {
        if (shouldLoadMore.value && uiState.hasMoreGlobalResults && !uiState.isSearchingGlobal) {
            viewModel.loadMoreGlobalResults()
        }
    }

    if (taskToDelete != null) {
        AlertDialog(
            onDismissRequest = { taskToDelete = null },
            title = { Text("Confirmer la suppression") },
            text = { Text("Voulez-vous vraiment supprimer la tâche \"${taskToDelete?.title}\" ?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        taskToDelete?.let { viewModel.deleteTask(it.id) }
                        taskToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { taskToDelete = null }) {
                    Text("Annuler")
                }
            }
        )
    }

    if (taskToImport != null) {
        AlertDialog(
            onDismissRequest = { taskToImport = null },
            title = { Text("Tâche hors ligne") },
            text = { Text("Cette tâche n'est pas encore synchronisée sur votre appareil. Voulez-vous l'ajouter à votre liste locale ?") },
            confirmButton = {
                Button(
                    onClick = {
                        taskToImport?.let { task ->
                            viewModel.addNewTaskWithProps(task.allProperties)
                        }
                        taskToImport = null
                    }
                ) {
                    Text("Importer localement")
                }
            },
            dismissButton = {
                TextButton(onClick = { taskToImport = null }) {
                    Text("Plus tard")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Barre d'état de synchronisation avec hauteur fixe pour éviter le jump
        Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.Center) {
            SyncStatusBar(isRefreshing = isRefreshing, lastSyncTime = uiState.lastSyncTime)
        }

        // Point 14: Résumé du Jour (Daily Brief)
        AnimatedVisibility(
            visible = !isRefreshing && dailyBrief.isNotBlank(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = dailyBrief,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.weight(1f)
        ) {
            AnimatedContent(
                targetState = isRefreshing && filteredTasks.isEmpty(),
                transitionSpec = {
                    fadeIn() togetherWith fadeOut()
                },
                label = "shimmer_transition"
            ) { showShimmer ->
                if (showShimmer) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(5) {
                            TaskItemShimmer(isNotion = false)
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                    item {
                        Text(
                            "FILTRES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }

                    item {
                        FilterChips(
                            modifier = Modifier.padding(horizontal = 0.dp), // Remove extra padding as LazyColumn already has it
                            filterCompleted = filterCompleted,
                            onFilterChange = { viewModel.updateFilter(it) },
                            theme = currentTheme,
                            filterDate = filterDate,
                            onDateFilterChange = { viewModel.updateDateFilter(it) },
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

                    item {
                        Text(
                            "BASES DE DONNÉES",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 2.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                        )
                    }

                    item {
                        // Database Selector Filter inside the list
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NotionFilterChip(
                                selected = currentDatabaseId == NotionViewModel.ALL_DATABASES,
                                onClick = { viewModel.selectDatabase(NotionViewModel.ALL_DATABASES) },
                                label = { Text("Toutes") },
                                leadingIcon = if (currentDatabaseId == NotionViewModel.ALL_DATABASES) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null,
                                theme = currentTheme
                            )
                            
                            databases.forEach { db ->
                                NotionFilterChip(
                                    selected = currentDatabaseId == db.id,
                                    onClick = { viewModel.selectDatabase(db.id) },
                                    label = { Text(db.name) },
                                    leadingIcon = if (currentDatabaseId == db.id) {
                                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                    } else null,
                                    theme = currentTheme
                                )
                            }
                        }
                    }

                    if (parsedDate.mainDate != null) {
                        item {
                            val formatter = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault())
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                onClick = { 
                                    context.vibrateDevice()
                                    onGoToDate(parsedDate.mainDate.toLocalDate()) 
                                },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Event, null)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Aller au " + parsedDate.mainDate.format(formatter).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold)
                                        Text("Voir le calendrier pour ce jour", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Icon(Icons.Default.ChevronRight, null)
                                }
                            }
                        }
                    }

                    if (filteredTasks.isEmpty() && globalResults.isEmpty() && parsedDate.mainDate == null) {
                            item {
                                EmptyState(
                                    icon = if (searchQuery.isNotEmpty()) Icons.Default.SearchOff else Icons.Default.TaskAlt,
                                    message = if (searchQuery.isNotEmpty()) "Aucun résultat trouvé" else "Aucune tâche",
                                    subMessage = if (searchQuery.isNotEmpty()) "Essayez de modifier votre recherche" else "Toutes vos tâches sont terminées ou aucun filtre ne correspond."
                                )
                            }
                        } else {
                            items(
                                items = filteredTasks,
                                key = { it.id },
                                contentType = { "task" }
                            ) { task ->
                                val onToggle = remember(task, viewModel) { { viewModel.toggleTaskCompletion(task); Unit } }
                                val onDelete = remember(task) { { taskToDelete = task } }
                                val onClick = remember(task, onEditTask) { { onEditTask(task) } }

                                TaskItem(
                                    task = task,
                                    onToggle = onToggle,
                                    onDelete = onDelete,
                                    onClick = onClick,
                                    propertyOrder = viewModel.propertyOrder,
                                    hiddenProperties = viewModel.hiddenProperties,
                                    theme = currentTheme,
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedContentScope = animatedContentScope
                                )
                            }

                            if (globalResults.isNotEmpty()) {
                                item {
                                    Text(
                                        "Résultats dans Notion (non synchronisés)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                                    )
                                }
                                items(
                                    items = globalResults,
                                    key = { "global_${it.id}" },
                                    contentType = { "task" }
                                ) { task ->
                                    TaskItem(
                                        task = task,
                                        onToggle = { /* Empêcher toggle sur non-sync */ },
                                        onDelete = { },
                                        onClick = { taskToImport = task },
                                        propertyOrder = viewModel.propertyOrder,
                                        hiddenProperties = viewModel.hiddenProperties,
                                        theme = currentTheme,
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedContentScope = animatedContentScope
                                    )
                                }
                            }

                            if (uiState.isSearchingGlobal) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp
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
}
