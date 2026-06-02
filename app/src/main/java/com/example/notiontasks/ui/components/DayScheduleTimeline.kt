package com.example.notiontasks.ui.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import com.example.notiontasks.ui.components.vibrateDevice
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.data.Task
import com.example.notiontasks.ui.TimelineItem
import com.example.notiontasks.ui.theme.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

const val HOUR_HEIGHT_DP = 80f

data class LayoutInfo(
    val widthWeight: Float,
    val offsetXWeight: Float
)

data class TimelineGroup(
    val items: List<Pair<TimelineItem, LayoutInfo>>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun DayScheduleTimeline(
    selectedDate: LocalDate,
    combinedTimeline: List<TimelineItem>,
    onEditTask: (Task) -> Unit,
    onToggleTask: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit,
    onAddTaskAtTime: (LocalTime) -> Unit,
    onDeleteEvent: (CalendarEvent) -> Unit,
    onClickEvent: (CalendarEvent) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val isToday = selectedDate == LocalDate.now()
    val currentTime = LocalTime.now()
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current

    // Auto-scroll to current time or first task
    LaunchedEffect(selectedDate) {
        if (isToday) {
            val nowOffsetPx = with(density) {
                (currentTime.hour * HOUR_HEIGHT_DP + (currentTime.minute / 60f) * HOUR_HEIGHT_DP).dp.toPx()
            }
            val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
            // Center the "now" line (approximate, since header takes some space)
            val centerOffset = nowOffsetPx - (screenHeightPx / 2.5f)
            scrollState.scrollTo(centerOffset.toInt().coerceAtLeast(0))
        }
    }

    // 1. FILTRER ET SÉPARER LES ITEMS
    val (allDayItems, timedItems) = remember(combinedTimeline, selectedDate) {
        val filtered = combinedTimeline.filter { item ->
            val start = item.date ?: LocalDate.MIN
            val end = item.endDate ?: start
            !selectedDate.isBefore(start) && !selectedDate.isAfter(end)
        }

        filtered.partition { item ->
            when (item) {
                is TimelineItem.Event -> item.event.startTime == null
                is TimelineItem.NotionTask -> item.startTime == null
            }
        }
    }

    val dayItems = remember(allDayItems, timedItems) { allDayItems + timedItems }

    // Calcul des groupes pour le chevauchement (uniquement pour les timedItems)
    val timelineGroups = remember(timedItems, selectedDate) { 
        calculateOverlappingGroupsForDay(timedItems, selectedDate) 
    }
    
    var showFullDayDetail by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // CONTENT (Scrollable Timeline)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 135.dp) // Espace pour le SummaryHeader
        ) {
            // Section Toute la journée (Sticky)
            if (allDayItems.isNotEmpty()) {
                AllDaySection(
                    items = allDayItems,
                    onClickEvent = onClickEvent,
                    onEditTask = onEditTask,
                    selectedDate = selectedDate
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState)
            ) {
                // TIMELINE GRID
                Column(modifier = Modifier.fillMaxWidth()) {
                    val lineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                    repeat(24) { hour ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HOUR_HEIGHT_DP.dp)
                                .drawBehind {
                                    val strokeWidth = 0.5.dp.toPx()
                                    drawLine(
                                        color = lineColor,
                                        start = Offset(60.dp.toPx(), 0f),
                                        end = Offset(size.width, 0f),
                                        strokeWidth = strokeWidth
                                    )
                                },
                            contentAlignment = Alignment.TopStart
                        ) {
                            Text(
                                text = String.format(Locale.getDefault(), "%02d:00", hour),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { onAddTaskAtTime(LocalTime.of(hour, 0)) }
                            )
                        }
                    }
                }

                val screenWidth = LocalConfiguration.current.screenWidthDp.dp
                val timelineWidth = screenWidth - 60.dp

                // ITEMS (Tasks & Events)
                Box(modifier = Modifier.fillMaxWidth().padding(start = 60.dp)) {
                    timelineGroups.forEach { group ->
                        group.items.forEach { (item, layout) ->
                            val itemStartDay = item.date ?: selectedDate
                            val itemEndDay = item.endDate ?: itemStartDay
                            
                            val rawStartTime = item.startTime ?: LocalTime.MIDNIGHT
                            val rawEndTime = item.endTime ?: rawStartTime.plusMinutes(45)

                            val displayStartTime = if (itemStartDay.isBefore(selectedDate)) LocalTime.MIDNIGHT else rawStartTime
                            val displayEndTime = if (itemEndDay.isAfter(selectedDate)) LocalTime.MAX else rawEndTime

                            val startOffset = (displayStartTime.hour * HOUR_HEIGHT_DP + (displayStartTime.minute / 60f) * HOUR_HEIGHT_DP).dp
                            val durationMinutes = ChronoUnit.MINUTES.between(displayStartTime, displayEndTime).coerceAtLeast(15L)
                            val itemHeight = (durationMinutes / 60f) * HOUR_HEIGHT_DP

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(layout.widthWeight)
                                    .offset(
                                        x = timelineWidth * layout.offsetXWeight,
                                        y = startOffset
                                    )
                                    .padding(horizontal = 2.dp)
                                    .height(itemHeight.dp)
                                    .semantics {
                                        val timeStr = "${displayStartTime.format(DateTimeFormatter.ofPattern("HH:mm"))}"
                                        val title = when (item) {
                                            is TimelineItem.Event -> item.event.title
                                            is TimelineItem.NotionTask -> item.task.title
                                        }
                                        contentDescription = "À $timeStr: $title"
                                        role = Role.Button
                                    }
                            ) {
                                when (item) {
                                    is TimelineItem.Event -> TimelineEventItem(event = item.event, onClick = { onClickEvent(item.event) }, selectedDate = selectedDate)
                                    is TimelineItem.NotionTask -> TimelineTaskItem(
                                        task = item.task,
                                        onEdit = onEditTask,
                                        onToggle = onToggleTask,
                                        onDelete = onDeleteTask,
                                        selectedDate = selectedDate,
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedContentScope = animatedContentScope
                                    )
                                }
                            }
                        }
                    }

                    // NOW INDICATOR
                    if (isToday) {
                        val nowOffset = (currentTime.hour * HOUR_HEIGHT_DP + (currentTime.minute / 60f) * HOUR_HEIGHT_DP).dp
                        Row(modifier = Modifier.fillMaxWidth().offset(y = nowOffset - 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(text = currentTime.format(DateTimeFormatter.ofPattern("HH:mm")), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.width(60.dp).padding(start = 12.dp).offset(x = (-60).dp))
                            Box(modifier = Modifier.weight(1f).height(2.dp).background(MaterialTheme.colorScheme.error))
                            Box(modifier = Modifier.size(10.dp).background(MaterialTheme.colorScheme.error, CircleShape).offset(x = (-5).dp))
                        }
                    }
                }
            }
        }

        // STICKY SUMMARY HEADER (Glassmorphism fixed)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Background Layer with Blur
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        if (android.os.Build.VERSION.SDK_INT >= 31) {
                            clip = true
                            shape = RoundedCornerShape(32.dp)
                        }
                    }
                    .blur(if (android.os.Build.VERSION.SDK_INT >= 31) 20.dp else 0.dp)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        RoundedCornerShape(32.dp)
                    )
            )
            
            // Content Layer (Clear)
            DaySummaryHeader(
                dayItems = dayItems,
                selectedDate = selectedDate,
                onClick = { showFullDayDetail = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showFullDayDetail) {
        DayDetailDialog(
            selectedDate = selectedDate,
            dayItems = dayItems,
            onDismiss = { showFullDayDetail = false },
            onToggleTask = onToggleTask
        )
    }
}

@Composable
fun AllDaySection(
    items: List<TimelineItem>,
    onClickEvent: (CalendarEvent) -> Unit,
    onEditTask: (Task) -> Unit,
    selectedDate: LocalDate
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 60.dp, end = 16.dp, bottom = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            when (item) {
                is TimelineItem.Event -> {
                    Surface(
                        onClick = { onClickEvent(item.event) },
                        color = GoogleBlue.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.fillMaxWidth().height(28.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CalendarToday, null, modifier = Modifier.size(12.dp), tint = GoogleBlue)
                            Spacer(Modifier.width(8.dp))
                            Text(item.event.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                is TimelineItem.NotionTask -> {
                    Surface(
                        onClick = { onEditTask(item.task) },
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.fillMaxWidth().height(28.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(item.task.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DayDetailDialog(
    selectedDate: LocalDate,
    dayItems: List<TimelineItem>,
    onDismiss: () -> Unit,
    onToggleTask: (Task) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.8f).padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Détail du jour",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) { 
                        Icon(Icons.Default.Close, "Fermer", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)) 
                    }
                }
                Spacer(Modifier.height(16.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { WeatherDetailHeader(selectedDate) }
                    items(dayItems) { item ->
                        when (item) {
                            is TimelineItem.Event -> EventSummaryItem(item.event)
                            is TimelineItem.NotionTask -> TaskSummaryItem(item.task, onToggle = { onToggleTask(item.task) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeatherDetailHeader(date: LocalDate) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        WeatherIndicator(date)
        Spacer(Modifier.width(16.dp))
        Column {
            Text("Météo prévue", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Ciel dégagé, 22°C", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun DaySummaryHeader(
    dayItems: List<TimelineItem>,
    selectedDate: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tasks = dayItems.filterIsInstance<TimelineItem.NotionTask>()
    val tasksCount = tasks.size
    val completedCount = tasks.count { it.task.isCompleted }
    val eventsCount = dayItems.count { it is TimelineItem.Event }
    
    Surface(
        onClick = onClick,
        modifier = modifier.height(130.dp),
        color = Color.Transparent
    ) {
        Card(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxSize(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(6.dp)),
            shape = RoundedCornerShape(topStart = 32.dp, bottomStart = 8.dp, topEnd = 32.dp, bottomEnd = 8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
        ) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedDate.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1).sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Badge(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) { Text("$tasksCount tâches") }
                        if (tasksCount > 0) {
                            Spacer(Modifier.width(8.dp))
                            @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                            LinearWavyProgressIndicator(
                                progress = { completedCount.toFloat() / tasksCount.toFloat() },
                                modifier = Modifier.width(80.dp).height(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                amplitude = { p -> if (p < 0.1f || p > 0.9f) 0.5f else 1f },
                                wavelength = 15.dp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Badge(containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) { Text("$eventsCount événements") }
                    }

                    if (selectedDate == LocalDate.now()) {
                        var dayProgress by remember { mutableFloatStateOf(0f) }
                        LaunchedEffect(Unit) {
                            while (true) {
                                val now = LocalTime.now()
                                dayProgress = (now.hour * 60 + now.minute).toFloat() / (24 * 60).toFloat()
                                kotlinx.coroutines.delay(60000)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                        LinearWavyProgressIndicator(
                            progress = { dayProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(16.dp),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                            amplitude = { p -> if (p < 0.05f) (p / 0.05f) else if (p > 0.95f) ((1f - p) / 0.05f) else 1f }
                        )
                    }
                }
                WeatherIndicator(selectedDate)
            }
        }
    }
}

@Composable
fun WeatherIndicator(date: LocalDate, small: Boolean = false) {
    val isSunny = date.dayOfMonth % 2 == 0
    val iconColor = if (isSunny) SunnyYellow else MaterialTheme.colorScheme.outline
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = if (isSunny) Icons.Default.WbSunny else Icons.Default.Cloud,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(if (small) 24.dp else 32.dp)
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TimelineTaskItem(
    task: Task,
    onEdit: (Task) -> Unit,
    onToggle: (Task) -> Unit,
    onDelete: (Task) -> Unit,
    selectedDate: LocalDate,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope
) {
    val context = LocalContext.current
    val animatedAlpha by animateFloatAsState(if (task.isCompleted) 0.5f else 1f, label = "alpha")
    val animatedScale by animateFloatAsState(if (task.isCompleted) 0.95f else 1f, label = "scale")

    with(sharedTransitionScope) {
        Surface(
            onClick = { 
                context.vibrateDevice()
                onEdit(task) 
            },
            modifier = Modifier
                .fillMaxSize()
                .sharedElement(
                    rememberSharedContentState(key = "task_card_${task.id}"),
                    animatedVisibilityScope = animatedContentScope
                )
                .padding(vertical = 2.dp, horizontal = 4.dp)
                .graphicsLayer { 
                    scaleX = animatedScale
                    scaleY = animatedScale
                },
            color = if (task.isCompleted) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 4.dp, topEnd = 8.dp, bottomEnd = 16.dp),
            shadowElevation = if (task.isCompleted) 0.dp else 4.dp,
            border = if (!task.isCompleted) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) else null
        ) {
            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { 
                        context.vibrateDevice()
                        onToggle(task) 
                    }, 
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = if (task.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (task.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f).alpha(animatedAlpha)) {
                    Text(
                        task.title, 
                        style = MaterialTheme.typography.bodyMedium, 
                        fontWeight = if (task.isCompleted) FontWeight.Normal else FontWeight.Bold, 
                        maxLines = 1, 
                        overflow = TextOverflow.Ellipsis, 
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                        modifier = Modifier.sharedElement(
                            rememberSharedContentState(key = "task_title_${task.id}"),
                            animatedVisibilityScope = animatedContentScope
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun TimelineEventItem(event: CalendarEvent, onClick: () -> Unit, selectedDate: LocalDate) {
    val isGoogle = event.sourceName == "Google Calendar"
    val contentColor = if (isGoogle) GoogleBlueDark else MaterialTheme.colorScheme.onTertiaryContainer
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxSize().padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
        color = if (isGoogle) GoogleBlue.copy(alpha = 0.15f) else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
        shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 16.dp, topEnd = 24.dp, bottomEnd = 4.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (isGoogle) GoogleBlue.copy(alpha = 0.3f) else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Cloud, null, tint = contentColor, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(6.dp))
                Text(event.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1, color = contentColor, overflow = TextOverflow.Ellipsis)
            }
            Text(text = event.startTime?.let { "$it - ${event.endTime ?: ""}" } ?: "Journée entière", style = MaterialTheme.typography.labelSmall, color = contentColor.copy(alpha = 0.7f), modifier = Modifier.padding(top = 2.dp))
            Text(text = event.sourceName, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = contentColor.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun EventSummaryItem(event: CalendarEvent, onClick: () -> Unit = {}) {
    val isGoogle = event.sourceName == "Google Calendar"
    val accentColor = if (isGoogle) GoogleBlue else MaterialTheme.colorScheme.secondary
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.1f))
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(32.dp).background(accentColor.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(if (isGoogle) Icons.Default.Cloud else Icons.Default.CalendarToday, null, tint = accentColor, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(event.title, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(event.startTime ?: "Journée entière", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Surface(color = accentColor.copy(alpha = 0.15f), shape = RoundedCornerShape(4.dp)) {
                        Text(text = event.sourceName.uppercase(), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.ExtraBold), color = accentColor)
                    }
                }
            }
        }
    }
}

@Composable
fun TaskSummaryItem(task: Task, onToggle: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggle) {
                Icon(
                    imageVector = if (task.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (task.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(task.title, fontWeight = FontWeight.Bold, textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null)
        }
    }
}

fun calculateOverlappingGroupsForDay(items: List<TimelineItem>, day: LocalDate): List<TimelineGroup> {
    if (items.isEmpty()) return emptyList()
    
    val sortedItems = items.sortedBy { item ->
        val startDay = item.date ?: day
        if (startDay.isBefore(day)) LocalTime.MIDNIGHT else item.startTime ?: LocalTime.MIDNIGHT
    }

    val groups = mutableListOf<TimelineGroup>()
    var currentGroupItems = mutableListOf<TimelineItem>()
    var groupEndTime: LocalTime? = null

    for (item in sortedItems) {
        val startDay = item.date ?: day
        val endDay = item.endDate ?: startDay
        val rawStartTime = item.startTime ?: LocalTime.MIDNIGHT
        val rawEndTime = item.endTime ?: rawStartTime.plusMinutes(45)

        val displayStart = if (startDay.isBefore(day)) LocalTime.MIDNIGHT else rawStartTime
        val displayEnd = if (endDay.isAfter(day)) LocalTime.MAX else rawEndTime

        if (groupEndTime == null || displayStart.isBefore(groupEndTime)) {
            currentGroupItems.add(item)
            if (groupEndTime == null || displayEnd.isAfter(groupEndTime)) groupEndTime = displayEnd
        } else {
            groups.add(buildGroupForDay(currentGroupItems, day))
            currentGroupItems = mutableListOf(item)
            groupEndTime = displayEnd
        }
    }
    if (currentGroupItems.isNotEmpty()) groups.add(buildGroupForDay(currentGroupItems, day))
    return groups
}

private fun buildGroupForDay(items: List<TimelineItem>, day: LocalDate): TimelineGroup {
    val columns = mutableListOf<MutableList<TimelineItem>>()
    for (item in items) {
        var placed = false
        val itemStartDay = item.date ?: day
        val displayStart = if (itemStartDay.isBefore(day)) LocalTime.MIDNIGHT else item.startTime ?: LocalTime.MIDNIGHT

        for (column in columns) {
            val lastItem = column.last()
            val lastEndDay = lastItem.endDate ?: (lastItem.date ?: day)
            val lastDisplayEnd = if (lastEndDay.isAfter(day)) LocalTime.MAX else (lastItem.endTime ?: (lastItem.startTime ?: LocalTime.MIDNIGHT).plusMinutes(45))
            
            if (!displayStart.isBefore(lastDisplayEnd)) {
                column.add(item)
                placed = true
                break
            }
        }
        if (!placed) columns.add(mutableListOf(item))
    }
    val colCount = columns.size
    val weight = 1f / colCount
    val result = mutableListOf<Pair<TimelineItem, LayoutInfo>>()
    columns.forEachIndexed { colIndex, column ->
        column.forEach { item -> result.add(item to LayoutInfo(widthWeight = weight, offsetXWeight = colIndex * weight)) }
    }
    return TimelineGroup(result)
}
