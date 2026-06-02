package com.example.notiontasks.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.color.ColorProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.CheckboxDefaults
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.data.NotionRepository
import com.example.notiontasks.data.Task
import com.example.notiontasks.data.WidgetStyle
import com.example.notiontasks.data.local.toDomain
import com.example.notiontasks.ui.components.vibrateDevice
import dagger.hilt.android.EntryPointAccessors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.updateAll
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.example.notiontasks.data.SettingsManager
import com.example.notiontasks.worker.SyncWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.launch
import android.util.Log

sealed class PlanningItem {
    data class Header(val date: LocalDate) : PlanningItem()
    data class Event(val event: CalendarEvent) : PlanningItem()
    data class NotionTask(val task: Task) : PlanningItem()
}

abstract class BaseDailyCalendarWidget(private val widgetStyle: WidgetStyle) : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = LocalDate.now().toString()
        val tomorrow = LocalDate.now().plusDays(1).toString()

        val deps = withContext(Dispatchers.IO) {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
                entryPoint.repository() to entryPoint.settings()
            } catch (e: Exception) { null }
        }

        provideContent {
            val itemsState by produceState<List<PlanningItem>>(initialValue = emptyList(), deps) {
                if (deps != null) {
                    try {
                        val repo = deps.first
                        repo.taskDao.getPlanningTasksFlow(today, tomorrow).combine(repo.icalDao.getUpcomingEventsFlow(today)) { tasks, events ->
                            processData(tasks.map { it.toDomain() }, events.map { it.toDomain() })
                        }.collect { value = it }
                    } catch (e: Exception) {
                        value = emptyList()
                    }
                }
            }

            GlanceTheme {
                if (deps == null) {
                    Box(
                        modifier = GlanceModifier.fillMaxSize().background(Color.DarkGray),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Démarrage...", style = TextStyle(color = ColorProvider(day = Color.White, night = Color.White)))
                    }
                } else {
                    WidgetContent(
                        items = itemsState,
                        widgetOpacity = try { deps.second.widgetOpacity } catch(e: Exception) { 0.85f },
                        lastSyncTime = try { deps.second.lastSyncTime } catch(e: Exception) { 0L }
                    )
                }
            }
        }
    }

    private fun processData(tasks: List<Task>, events: List<CalendarEvent>): List<PlanningItem> {
        val today = LocalDate.now()
        val result = mutableListOf<PlanningItem>()
        
        // 1. Filter Tasks and collect dates
        val filteredTasks = tasks.mapNotNull { task ->
            val dateProp = task.allProperties.values.find { it.type == "date" }?.date
            val dateStr = dateProp?.start?.take(10)
            if (dateStr == null) return@mapNotNull null
            
            try {
                val date = LocalDate.parse(dateStr)
                if (!date.isBefore(today)) task to date else null
            } catch(e: Exception) { null }
        }

        // 2. Filter Events and collect dates
        val filteredEvents = events.mapNotNull { event ->
            val date = event.localDate
            if (date != null && !date.isBefore(today)) event to date else null
        }

        // 3. Collect all unique dates
        val allDates = (filteredTasks.map { it.second } + filteredEvents.map { it.second }).distinct().sorted()

        // 4. Group by date
        allDates.forEach { date ->
            result.add(PlanningItem.Header(date))
            
            // Events for this date
            filteredEvents.filter { it.second == date }.forEach { 
                result.add(PlanningItem.Event(it.first))
            }
            
            // Tasks for this date
            filteredTasks.filter { it.second == date }.forEach { 
                result.add(PlanningItem.NotionTask(it.first))
            }
        }

        return result
    }

    @Composable
    private fun WidgetContent(
        items: List<PlanningItem>,
        widgetOpacity: Float,
        lastSyncTime: Long
    ) {
        val isTransparent = widgetStyle == WidgetStyle.TRANSPARENT
        
        val backgroundColor = if (isTransparent) {
            ColorProvider(
                day = Color.White.copy(alpha = widgetOpacity),
                night = Color.Black.copy(alpha = widgetOpacity.coerceAtMost(0.8f))
            )
        } else {
            GlanceTheme.colors.primary
        }

        val onSurfaceColor = if (isTransparent) {
            GlanceTheme.colors.onSurface
        } else {
            GlanceTheme.colors.onPrimary
        }

        val secondaryTextColor = if (isTransparent) {
            GlanceTheme.colors.onSurfaceVariant
        } else {
            ColorProvider(
                day = Color.White.copy(alpha = 0.8f),
                night = Color.White.copy(alpha = 0.8f)
            )
        }

        val itemBackgroundColor = if (isTransparent) {
            ColorProvider(
                day = Color.LightGray.copy(alpha = 0.5f),
                night = Color.DarkGray.copy(alpha = 0.5f)
            )
        } else {
            GlanceTheme.colors.onPrimary
        }

        val itemTextColor = if (isTransparent) {
            GlanceTheme.colors.onSurface
        } else {
            GlanceTheme.colors.primary
        }

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(backgroundColor)
                .appWidgetBackground()
                .cornerRadius(28.dp)
        ) {
            Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
                // Header Statique simple
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val today = LocalDate.now()
                    val dateStr = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
                        .replaceFirstChar { it.uppercase() }
                    
                    Text(
                        text = dateStr,
                        style = TextStyle(
                            color = onSurfaceColor,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = GlanceModifier.defaultWeight()
                    )
                }

                    if (items.isEmpty()) {
                    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Rien de prévu",
                        style = TextStyle(color = secondaryTextColor, fontSize = 14.sp)
                    )
                    }
                } else {
                    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                        items(items) { item ->
                            when (item) {
                                is PlanningItem.Header -> {
                                    HeaderView(item.date, onSurfaceColor)
                                }
                                is PlanningItem.Event -> {
                                    val timeRange = if (item.event.startTime != null) {
                                        if (item.event.endTime != null) "${item.event.startTime} - ${item.event.endTime}"
                                        else item.event.startTime
                                    } else "Journée"
                                    
                                    Box(modifier = GlanceModifier.padding(vertical = 4.dp)) {
                                        ItemRow(
                                            title = item.event.title, 
                                            sub = "📅 $timeRange",
                                            action = openEventAction(item.event.id),
                                            backgroundColor = itemBackgroundColor,
                                            textColor = itemTextColor
                                        )
                                    }
                                }
                                is PlanningItem.NotionTask -> {
                                    val dateProp = item.task.allProperties.values.find { it.type == "date" }?.date
                                    val startStr = dateProp?.start
                                    val endStr = dateProp?.end
                                    
                                    val startTime = if (startStr != null && startStr.contains("T")) {
                                        startStr.substringAfter("T").take(5)
                                    } else null
                                    
                                    val endTime = if (endStr != null && endStr.contains("T")) {
                                        endStr.substringAfter("T").take(5)
                                    } else null
                                    
                                    val timeRange = if (startTime != null) {
                                        if (endTime != null) "$startTime - $endTime"
                                        else startTime
                                    } else null
                                    
                                    val subText = timeRange ?: ""

                                    Box(modifier = GlanceModifier.padding(vertical = 4.dp)) {
                                        ItemRow(
                                            title = item.task.title, 
                                            sub = subText,
                                            action = openTaskAction(item.task.id),
                                            backgroundColor = itemBackgroundColor,
                                            textColor = itemTextColor,
                                            isTask = true,
                                            isCompleted = item.task.isCompleted,
                                            onToggle = actionRunCallback<com.example.notiontasks.widget.ToggleTaskAction>(
                                                actionParametersOf(
                                                    ActionParameters.Key<String>("task_id") to item.task.id, 
                                                    ActionParameters.Key<Boolean>("is_completed") to !item.task.isCompleted
                                                )
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Header et Bouton + alignés
            Box(
                modifier = GlanceModifier.fillMaxWidth().padding(top = 12.dp, end = 12.dp),
                contentAlignment = Alignment.TopEnd
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Freshness Indicator à gauche du bouton +
                    if (lastSyncTime > 0) {
                        val timeStr = java.time.Instant.ofEpochMilli(lastSyncTime)
                            .atZone(java.time.ZoneId.systemDefault())
                            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                        
                        Text(
                            text = "MàJ $timeStr",
                            style = TextStyle(color = secondaryTextColor, fontSize = 10.sp, fontWeight = FontWeight.Normal),
                            modifier = GlanceModifier.padding(end = 4.dp)
                        )
                    }

                    // Bouton de synchronisation forcée
                    Box(
                        modifier = GlanceModifier
                            .size(28.dp)
                            .padding(end = 8.dp)
                            .clickable(actionRunCallback<RefreshDailyCalendarAction>()),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(android.R.drawable.stat_notify_sync),
                            contentDescription = "Synchroniser",
                            modifier = GlanceModifier.size(18.dp),
                            colorFilter = ColorFilter.tint(secondaryTextColor)
                        )
                    }

                    Box(
                        modifier = GlanceModifier
                            .size(36.dp)
                            .background(ColorProvider(day = Color(0xFFD0BCFF), night = Color(0xFFD0BCFF)))
                            .cornerRadius(18.dp)
                            .clickable(openAddTaskAction()),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(android.R.drawable.ic_input_add),
                            contentDescription = "Ajouter une tâche",
                            modifier = GlanceModifier.size(24.dp),
                            colorFilter = ColorFilter.tint(ColorProvider(day = Color(0xFF381E72), night = Color(0xFF381E72)))
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun HeaderView(date: LocalDate, textColor: GlanceColorProvider) {
        val label = when (date) {
            LocalDate.now() -> "Aujourd'hui"
            LocalDate.now().plusDays(1) -> "Demain"
            else -> date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
        }
        Text(
            text = label.uppercase(),
            style = TextStyle(
                color = textColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            ),
            modifier = GlanceModifier.padding(top = 10.dp, start = 8.dp, bottom = 4.dp)
        )
    }

    @Composable
    private fun ItemRow(
        title: String, 
        sub: String, 
        action: Action? = null,
        backgroundColor: GlanceColorProvider,
        textColor: GlanceColorProvider,
        isTask: Boolean = false,
        isCompleted: Boolean = false,
        onToggle: Action? = null
    ) {
        var rowModifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(backgroundColor)
            .cornerRadius(16.dp)
            .padding(16.dp)
        
        if (action != null) {
            rowModifier = rowModifier.clickable(action)
        }

        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isTask && onToggle != null) {
                CheckBox(
                    checked = isCompleted,
                    onCheckedChange = onToggle,
                    colors = CheckboxDefaults.colors(),
                    modifier = GlanceModifier.padding(end = 12.dp)
                )
            }

            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = title,
                    style = TextStyle(
                        color = textColor, 
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (isCompleted) androidx.glance.text.TextDecoration.LineThrough else androidx.glance.text.TextDecoration.None
                    ),
                    maxLines = 1
                )
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = TextStyle(
                            color = textColor,
                            fontSize = 12.sp
                        )
                    )
                }
            }
        }
    }

    private fun openTaskAction(taskId: String): Action = actionStartActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse("notiontasks://task?id=$taskId")).apply {
            setPackage("com.example.notiontasks")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )

    private fun openEventAction(eventId: String): Action = actionStartActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse("notiontasks://event?id=$eventId")).apply {
            setPackage("com.example.notiontasks")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )

    private fun openAddTaskAction(): Action = actionStartActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse("notiontasks://add_task?quick_add=true")).apply {
            setPackage("com.example.notiontasks")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
}

class DailyCalendarWidgetOpaque : BaseDailyCalendarWidget(WidgetStyle.OPAQUE)
class DailyCalendarWidgetTransparent : BaseDailyCalendarWidget(WidgetStyle.TRANSPARENT)

class DailyCalendarWidgetOpaqueReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyCalendarWidgetOpaque()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        handleDateChange(context, intent)
    }
}

class DailyCalendarWidgetTransparentReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyCalendarWidgetTransparent()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        handleDateChange(context, intent)
    }
}

private fun handleDateChange(context: Context, intent: Intent) {
    val action = intent.action
    if (action == Intent.ACTION_DATE_CHANGED || 
        action == Intent.ACTION_TIMEZONE_CHANGED ||
        action == Intent.ACTION_TIME_CHANGED) {
        
        // On ne peut pas facilement récupérer pendingResult ici sans passer l'original,
        // mais updateAll est asynchrone de toute façon.
        kotlinx.coroutines.MainScope().launch {
            DailyCalendarWidgetOpaque().updateAll(context)
            DailyCalendarWidgetTransparent().updateAll(context)
        }
    }
}

class RefreshDailyCalendarAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val workManager = WorkManager.getInstance(context)
        val request = OneTimeWorkRequestBuilder<SyncWorker>().build()
        workManager.enqueueUniqueWork("manual_sync", ExistingWorkPolicy.REPLACE, request)
    }
}
