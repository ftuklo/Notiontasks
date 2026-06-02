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
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.CheckboxDefaults
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import com.example.notiontasks.MainActivity
import com.example.notiontasks.data.AppTheme
import com.example.notiontasks.data.NotionRepository
import com.example.notiontasks.data.SettingsManager
import com.example.notiontasks.data.Task
import com.example.notiontasks.data.WidgetStyle
import com.example.notiontasks.data.local.toDomain
import com.example.notiontasks.ui.components.vibrateDevice
import com.example.notiontasks.worker.SyncWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.ExistingWorkPolicy
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

val widgetDbIdKey = stringPreferencesKey("widget_db_id")
val widgetSelectionModeKey = booleanPreferencesKey("widget_selection_mode")

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun repository(): NotionRepository
    fun settings(): SettingsManager
}

private val taskIdKey = ActionParameters.Key<String>("task_id")
private val isCompletedKey = ActionParameters.Key<Boolean>("is_completed")

private fun openAddTaskAction(): Action = actionStartActivity(
    Intent(Intent.ACTION_VIEW, Uri.parse("notiontasks://add_task?quick_add=true")).apply {
        setPackage("com.example.notiontasks")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    }
)

private class WidgetDeps(
    val repository: NotionRepository,
    val settings: SettingsManager
)

private fun getWidgetDeps(context: Context): WidgetDeps? {
    return try {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java
        )
        WidgetDeps(entryPoint.repository(), entryPoint.settings())
    } catch (e: Exception) {
        android.util.Log.e("NotionTasksWidget", "Failed to get dependencies", e)
        null
    }
}

private suspend fun updateAllWidgets(context: Context) {
    TaskWidgetOpaque().updateAll(context)
    TaskWidgetTransparent().updateAll(context)
    DailyCalendarWidgetOpaque().updateAll(context)
    DailyCalendarWidgetTransparent().updateAll(context)
}

abstract class BaseTaskWidget(private val widgetStyle: WidgetStyle) : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Chargement ultra-rapide des dépendances
        val deps = withContext(Dispatchers.IO) { 
            getWidgetDeps(context)
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val dbId = prefs[widgetDbIdKey] ?: "all"
            val isSelectionMode = prefs[widgetSelectionModeKey] ?: false
            
            // État des tâches chargé de manière asynchrone
            val taskList by produceState<List<Task>>(initialValue = emptyList(), dbId, deps) {
                if (deps != null) {
                    try {
                        val flow = when {
                            dbId == "all" -> deps.repository.getAllTasksFlow()
                            dbId.isNotBlank() -> deps.repository.getTasksFlow(dbId)
                            else -> flowOf(emptyList())
                        }
                        flow.collect { value = it }
                    } catch (e: Exception) {
                        value = emptyList()
                    }
                }
            }
            
            GlanceTheme { 
                if (deps == null) {
                    // Fallback visuel si Hilt est bloqué
                    Box(
                        modifier = GlanceModifier.fillMaxSize().background(Color.DarkGray),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Démarrage...", style = TextStyle(color = ColorProvider(day = Color.White, night = Color.White)))
                    }
                } else if (isSelectionMode) {
                    DatabaseSelectorContent(deps, dbId)
                } else {
                    WidgetContent(
                        tasks = taskList, 
                        deps = deps, 
                        dbId = dbId,
                        widgetOpacity = try { deps.settings.widgetOpacity } catch(e: Exception) { 0.85f },
                        lastSyncTime = try { deps.settings.lastSyncTime } catch(e: Exception) { 0L }
                    )
                }
            }
        }
    }

    @Composable
    private fun DatabaseSelectorContent(deps: WidgetDeps, currentDbId: String) {
        val isTransparent = widgetStyle == WidgetStyle.TRANSPARENT
        
        val backgroundColor = if (isTransparent) {
            // Balanced Glassmorphism: higher opacity for readability
            ColorProvider(
                day = Color.White.copy(alpha = 0.85f),
                night = Color.Black.copy(alpha = 0.7f)
            )
        } else {
            // Opaque widget uses the adaptive system background
            GlanceTheme.colors.widgetBackground
        }

        val onSurfaceColor = GlanceTheme.colors.onSurface

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(backgroundColor)
                .appWidgetBackground()
                .cornerRadius(28.dp)
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Choisir une liste",
                    style = TextStyle(color = onSurfaceColor, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    modifier = GlanceModifier.defaultWeight()
                )
                Image(
                    provider = ImageProvider(android.R.drawable.ic_menu_close_clear_cancel),
                    contentDescription = "Fermer le sélecteur",
                    modifier = GlanceModifier.size(20.dp).clickable(actionRunCallback<ToggleSelectionModeAction>()),
                    colorFilter = ColorFilter.tint(onSurfaceColor)
                )
            }
            
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                item {
                    DatabaseSelectItem("Toutes les tâches", "all", currentDbId == "all", onSurfaceColor)
                }
                items(deps.settings.databases, itemId = { it.id.hashCode().toLong() }) { db ->
                    DatabaseSelectItem(db.name, db.id, currentDbId == db.id, onSurfaceColor)
                }
            }
        }
    }

    @Composable
    private fun DatabaseSelectItem(name: String, id: String, isSelected: Boolean, onSurfaceColor: GlanceColorProvider) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clickable(actionRunCallback<SelectDatabaseAction>(actionParametersOf(SelectDatabaseAction.dbIdParam to id))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = name, 
                style = TextStyle(
                    color = onSurfaceColor, 
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                ),
                modifier = GlanceModifier.defaultWeight()
            )
            if (isSelected) {
                Image(
                    provider = ImageProvider(android.R.drawable.checkbox_on_background),
                    contentDescription = "Sélectionné",
                    modifier = GlanceModifier.size(16.dp),
                    colorFilter = ColorFilter.tint(onSurfaceColor)
                )
            }
        }
    }

    @Composable
    private fun WidgetContent(
        tasks: List<Task>, 
        deps: WidgetDeps, 
        dbId: String,
        widgetOpacity: Float,
        lastSyncTime: Long
    ) {
        val isTransparent = widgetStyle == WidgetStyle.TRANSPARENT

        val backgroundColor = if (isTransparent) {
            // Balanced Glassmorphism: higher opacity for readability
            ColorProvider(
                day = Color.White.copy(alpha = widgetOpacity),
                night = Color.Black.copy(alpha = widgetOpacity.coerceAtMost(0.8f))
            )
        } else {
            // Opaque widget uses the adaptive system background
            GlanceTheme.colors.widgetBackground
        }

        val onSurfaceColor = GlanceTheme.colors.onSurface
        val secondaryTextColor = GlanceTheme.colors.onSurfaceVariant

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(backgroundColor)
                .appWidgetBackground()
                .cornerRadius(28.dp)
        ) {
            Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val currentDb = deps.settings.databases.find { it.id == dbId }
                    val title = when {
                        dbId == "all" -> "Toutes les tâches"
                        currentDb != null -> currentDb.name
                        else -> "Notion Tasks"
                    }

                    Row(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(actionRunCallback<ToggleSelectionModeAction>()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = TextStyle(color = onSurfaceColor, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Image(
                            provider = ImageProvider(android.R.drawable.arrow_down_float),
                            contentDescription = "Changer de liste",
                            modifier = GlanceModifier.size(12.dp),
                            colorFilter = ColorFilter.tint(onSurfaceColor)
                        )
                    }
                }

                if (tasks.isEmpty()) {
                    Box(modifier = GlanceModifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Aucune tâche\nAppuyez pour actualiser", 
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center),
                            modifier = GlanceModifier.clickable(actionRunCallback<RefreshTasksAction>())
                        )
                    }
                } else {
                    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                        items(tasks, itemId = { it.id.hashCode().toLong() }) { task -> 
                            TaskItem(task)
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
                            .clickable(actionRunCallback<RefreshTasksAction>()),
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
    private fun TaskItem(task: Task) {
        val textColor = GlanceTheme.colors.onSurface
        val secondaryTextColor = GlanceTheme.colors.onSurfaceVariant

        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            CheckBox(
                checked = task.isCompleted,
                onCheckedChange = actionRunCallback<ToggleTaskAction>(
                    actionParametersOf(taskIdKey to task.id, isCompletedKey to !task.isCompleted)
                ),
                colors = CheckboxDefaults.colors()
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("notiontasks://task?id=${task.id}")).apply {
                        setPackage("com.example.notiontasks")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }))
            ) {
                Text(
                    text = task.title,
                    style = TextStyle(
                        color = textColor,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    maxLines = 2
                )
                
                Row(
                    modifier = GlanceModifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val dateProp = task.allProperties.values.find { it.type == "date" }?.date
                    if (dateProp != null) {
                        val dateText = try {
                            val start = dateProp.start
                            if (start != null) {
                                val date = LocalDate.parse(start.take(10))
                                date.format(DateTimeFormatter.ofPattern("dd MMM"))
                            } else {
                                ""
                            }
                        } catch (e: Exception) { dateProp.start ?: "" }
                        
                        if (dateText.isNotBlank()) {
                            Text(
                                text = "📅 $dateText",
                                style = TextStyle(color = secondaryTextColor, fontSize = 11.sp)
                            )
                            Spacer(modifier = GlanceModifier.width(8.dp))
                        }
                    }
                    
                    val tags = task.allProperties.values.find { it.type == "multi_select" }?.multiSelect ?: emptyList()
                    if (tags.isNotEmpty()) {
                        Text(
                            text = "🏷️ ${tags.first().name}${if (tags.size > 1) " +${tags.size - 1}" else ""}",
                            style = TextStyle(color = secondaryTextColor, fontSize = 11.sp)
                        )
                    }
                }
            }
        }
    }
}

class TaskWidgetOpaque : BaseTaskWidget(WidgetStyle.OPAQUE)
class TaskWidgetTransparent : BaseTaskWidget(WidgetStyle.TRANSPARENT)

class RefreshTasksAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val workManager = WorkManager.getInstance(context)
        val request = OneTimeWorkRequestBuilder<SyncWorker>().build()
        workManager.enqueueUniqueWork("manual_sync", ExistingWorkPolicy.REPLACE, request)
    }
}

class ToggleTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[taskIdKey] ?: return
        val targetState = parameters[isCompletedKey] ?: return
        val deps = getWidgetDeps(context) ?: return
        
        context.vibrateDevice()
        
        withContext(Dispatchers.IO) {
            try {
                val taskEntity = deps.repository.taskDao.getTaskById(taskId) ?: return@withContext
                val task = taskEntity.toDomain()
                deps.repository.updateTaskStatusLocalForUnknownDb(task, targetState)
                updateAllWidgets(context)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}

class ToggleSelectionModeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { prefs ->
            val current = prefs[widgetSelectionModeKey] ?: false
            prefs[widgetSelectionModeKey] = !current
        }
        TaskWidgetOpaque().update(context, glanceId)
        TaskWidgetTransparent().update(context, glanceId)
    }
}

class SelectDatabaseAction : ActionCallback {
    companion object {
        val dbIdParam = ActionParameters.Key<String>("db_id")
    }
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val newDbId = parameters[dbIdParam] ?: "all"
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[widgetDbIdKey] = newDbId
            prefs[widgetSelectionModeKey] = false
        }
        TaskWidgetOpaque().update(context, glanceId)
        TaskWidgetTransparent().update(context, glanceId)
    }
}
