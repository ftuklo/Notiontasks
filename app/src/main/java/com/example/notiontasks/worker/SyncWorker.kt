package com.example.notiontasks.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.example.notiontasks.data.NotionRepository
import com.example.notiontasks.widget.DailyCalendarWidgetOpaque
import com.example.notiontasks.widget.DailyCalendarWidgetTransparent
import com.example.notiontasks.widget.TaskWidgetOpaque
import com.example.notiontasks.widget.TaskWidgetTransparent
import androidx.glance.appwidget.updateAll
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.coroutineScope
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: NotionRepository,
    private val settings: com.example.notiontasks.data.SettingsManager,
    private val googleCalendarManager: com.example.notiontasks.data.GoogleCalendarManager
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = coroutineScope {
        try {
            // 1. Sync Google Calendar if connected
            val account = googleCalendarManager.getLastSignedInAccount()
            if (account != null) {
                try {
                    val events = googleCalendarManager.fetchEvents(account)
                    val enabledCalendars = settings.enabledGoogleCalendars
                    val filteredEvents = if (enabledCalendars.isEmpty()) events else events.filter { enabledCalendars.contains(it.sourceName) }
                    repository.deleteICalEventsBySource("google_calendar_primary")
                    repository.saveICalEvents("google_calendar_primary", filteredEvents)
                } catch (e: Exception) { e.printStackTrace() }
            }

            // 2. Refresh Notion Tasks
            settings.databases.forEach { db ->
                try {
                    repository.refreshTasks(db.apiKey, db.id)
                } catch (e: Exception) { }
            }
            
            // 3. Sync Pending Notion Tasks (Upload local changes)
            val pendingTasks = repository.getPendingTasks()
            pendingTasks.forEach { entity ->
                val db = settings.databases.find { it.id == entity.databaseId }
                if (db != null) {
                    try {
                        if (entity.isDeleted) {
                            repository.deleteTask(db.apiKey, entity.id)
                        } else if (entity.id.startsWith("local_")) {
                            val newId = repository.addTask(db.apiKey, entity.databaseId, entity.allProperties)
                            repository.deleteTaskPermanently(entity.id)
                            val finalEntity = entity.copy(id = newId, pendingSync = false, lastRemoteSync = System.currentTimeMillis())
                            repository.taskDao.insertTasks(listOf(finalEntity))
                        } else {
                            repository.updateTaskProperties(db.apiKey, entity.id, entity.allProperties)
                            repository.markAsSynced(entity.id)
                        }
                    } catch (e: Exception) { e.printStackTrace() }
                }
            }
            
            // 4. Refresh iCal Events
            try {
                repository.refreshICalEvents(settings.iCalSources)
            } catch (e: Exception) { }

            // 5. Update Widgets
            settings.lastSyncTime = System.currentTimeMillis()
            DailyCalendarWidgetOpaque().updateAll(appContext)
            DailyCalendarWidgetTransparent().updateAll(appContext)
            TaskWidgetOpaque().updateAll(appContext)
            TaskWidgetTransparent().updateAll(appContext)
            
            if (tags.contains("midnight_refresh")) {
                enqueueMidnightRefresh(appContext)
            }
            
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val WORK_NAME = "com.example.notiontasks.worker.SyncWorker"
        private const val MIDNIGHT_WORK_NAME = "com.example.notiontasks.worker.MidnightRefresh"

        fun enqueuePeriodicWork(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val workRequest = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
            
            enqueueMidnightRefresh(context)
        }

        fun enqueueMidnightRefresh(context: Context) {
            val now = LocalDateTime.now()
            val tomorrowMidnight = now.plusDays(1).with(LocalTime.MIDNIGHT)
            val initialDelay = Duration.between(now, tomorrowMidnight)

            val workRequest = OneTimeWorkRequestBuilder<SyncWorker>()
                .setInitialDelay(initialDelay.toMillis(), TimeUnit.MILLISECONDS)
                .addTag("midnight_refresh")
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                MIDNIGHT_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                workRequest
            )
        }
    }
}
