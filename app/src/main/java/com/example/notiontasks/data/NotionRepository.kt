package com.example.notiontasks.data

import android.content.Context
import com.example.notiontasks.data.remote.IcsParser
import com.example.notiontasks.data.remote.NotionMapper
import com.example.notiontasks.data.local.*
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotionRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiService: NotionApiService,
    val taskDao: TaskDao,
    val icalDao: ICalEventDao,
    private val okHttpClient: OkHttpClient,
    private val icsParser: IcsParser,
    private val notionMapper: NotionMapper
) {
    var databaseMetadata: DatabaseMetadata? = null
    var availableUsers: List<Person> = emptyList()

    private val globalSearchCache = mutableMapOf<String, Pair<List<Task>, String?>>()

    fun getTasksFlow(databaseId: String): Flow<List<Task>> {
        return taskDao.getTasksForDatabase(databaseId).map { entities: List<TaskEntity> ->
            entities.map { it.toDomain() }
        }
    }

    fun getAllTasksFlow(): Flow<List<Task>> {
        return taskDao.getAllTasks().map { entities: List<TaskEntity> ->
            entities.map { it.toDomain() }
        }
    }

    fun getICalEventsFlow(): Flow<List<CalendarEvent>> {
        return icalDao.getAllEventsFlow().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    suspend fun getICalEventsSync(): List<CalendarEvent> = withContext(Dispatchers.IO) {
        icalDao.getAllEventsFlow().first().map { it.toDomain() }
    }

    suspend fun getUpcomingICalEventsSync(today: String): List<CalendarEvent> = withContext(Dispatchers.IO) {
        icalDao.getUpcomingEventsSync(today).map { it.toDomain() }
    }

    suspend fun saveICalEvents(sourceUrl: String, events: List<CalendarEvent>) = withContext(Dispatchers.IO) {
        val entities = events.map { it.toEntity(sourceUrl) }
        icalDao.refreshEventsForSource(sourceUrl, entities)
    }

    suspend fun deleteICalEventLocally(eventId: String) = withContext(Dispatchers.IO) {
        icalDao.deleteEventById(eventId)
    }

    suspend fun deleteICalEventsBySource(sourceUrl: String) = withContext(Dispatchers.IO) {
        icalDao.deleteEventsBySource(sourceUrl)
    }

    suspend fun clearAllICalEvents() = withContext(Dispatchers.IO) {
        icalDao.clearAllEvents()
    }

    suspend fun getTasksSync(databaseId: String): List<Task> = withContext(Dispatchers.IO) {
        taskDao.getTasksForDatabase(databaseId).first().map { it.toDomain() }
    }

    suspend fun getAllTasksSync(): List<Task> = withContext(Dispatchers.IO) {
        taskDao.getAllTasks().first().map { it.toDomain() }
    }

    suspend fun getPlanningTasksSync(today: String, tomorrow: String): List<Task> = withContext(Dispatchers.IO) {
        taskDao.getPlanningTasksSync(today, tomorrow).map { it.toDomain() }
    }

    suspend fun getPendingTasks(): List<TaskEntity> {
        return taskDao.getPendingTasks()
    }

    suspend fun markAsSynced(taskId: String) {
        val entity = taskDao.getPendingTasks().find { it.id == taskId }
        if (entity != null) {
            taskDao.insertTasks(listOf(entity.copy(pendingSync = false)))
        }
    }

    suspend fun deleteTaskPermanently(taskId: String) {
        taskDao.deleteTaskPermanently(taskId)
    }

    suspend fun fetchMetadata(apiKey: String, databaseId: String) {
        try {
            databaseMetadata = apiService.getDatabase("Bearer $apiKey", databaseId)
            availableUsers = apiService.listUsers("Bearer $apiKey").results
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun searchGlobal(
        apiKey: String, 
        query: String, 
        cursor: String? = null,
        useCache: Boolean = true
    ): Triple<List<Task>, String?, Boolean> = withContext(Dispatchers.IO) {
        if (useCache && cursor == null && globalSearchCache.containsKey(query)) {
            val cached = globalSearchCache[query]!!
            return@withContext Triple(cached.first, cached.second, cached.second != null)
        }

        try {
            val response = apiService.search(
                "Bearer $apiKey",
                SearchRequest(
                    query = query, 
                    filter = SearchFilter(value = "page", property = "object"),
                    page_size = 20,
                    start_cursor = cursor
                )
            )
            
            val tasks = mapResponseToTasks(response)
            val nextCursor = response.nextCursor
            val hasMore = response.hasMore

            if (cursor == null) {
                globalSearchCache[query] = tasks to nextCursor
            } else {
                val existing = globalSearchCache[query]?.first ?: emptyList()
                globalSearchCache[query] = (existing + tasks) to nextCursor
            }

            Triple(tasks, nextCursor, hasMore)
        } catch (e: Exception) {
            e.printStackTrace()
            Triple(emptyList(), null, false)
        }
    }

    fun clearSearchCache() {
        globalSearchCache.clear()
    }

    private suspend fun mapResponseToTasks(response: NotionResponse, databaseId: String = ""): List<Task> = withContext(Dispatchers.Default) {
        notionMapper.mapResponseToTasks(response, databaseId)
    }

    suspend fun refreshICalEvents(sources: List<ICalSource>) = withContext(Dispatchers.IO) {
        sources.forEach { source ->
            try {
                val request = Request.Builder().url(source.url).build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val icsContent = response.body?.string() ?: ""
                        val events = icsParser.parse(icsContent, source)
                        saveICalEvents(source.url, events)
                    }
                }
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    suspend fun refreshTasks(apiKey: String, databaseId: String) {
        try {
            // Force fetch metadata if databaseId is different or metadata is null
            if (databaseMetadata == null || databaseMetadata?.id?.replace("-", "") != databaseId.replace("-", "")) {
                fetchMetadata(apiKey, databaseId)
            }
            val response = apiService.queryDatabase("Bearer $apiKey", databaseId)
            val remoteTasks = mapResponseToTasks(response, databaseId)
            
            // CONFLICT RESOLUTION: "Last Write Wins"
            // We don't want to overwrite local tasks that have pending changes.
            val pendingIds = taskDao.getPendingTasks().map { it.id }.toSet()
            val tasksToInsert = remoteTasks.filter { it.id !in pendingIds }
            
            taskDao.insertTasks(tasksToInsert.map { it.toEntity(databaseId) })
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        }
    }

    suspend fun updateTaskStatusLocal(databaseId: String, task: Task, isCompleted: Boolean) {
        val updatedTask = task.copy(isCompleted = isCompleted, lastSynced = System.currentTimeMillis())
        taskDao.insertTasks(listOf(updatedTask.toEntity(databaseId, pendingSync = true)))
        scheduleSync()
    }

    suspend fun updateTaskStatusLocalForUnknownDb(task: Task, isCompleted: Boolean) = withContext(Dispatchers.IO) {
        val entity = taskDao.getTaskById(task.id)
        val dbId = entity?.databaseId ?: task.databaseId
        if (dbId.isNotEmpty()) {
            updateTaskStatusLocal(dbId, task, isCompleted)
        }
    }

    suspend fun updateTaskPropertiesLocalForUnknownDb(task: Task, properties: Map<String, TaskProperty>) = withContext(Dispatchers.IO) {
        val entity = taskDao.getTaskById(task.id)
        val title = properties.values.find { it.isTitle }?.value?.toString() ?: task.title
        val updatedTask = task.copy(
            title = title,
            allProperties = properties, 
            lastSynced = System.currentTimeMillis()
        )
        val dbId = entity?.databaseId ?: task.databaseId
        if (dbId.isNotEmpty()) {
            taskDao.insertTasks(listOf(updatedTask.toEntity(dbId, pendingSync = true)))
            scheduleSync()
        }
    }

    suspend fun updateTaskStatus(apiKey: String, taskId: String, checkboxPropName: String, isCompleted: Boolean) {
        val request = UpdatePageRequest(
            properties = buildJsonObject {
                put(checkboxPropName, buildJsonObject {
                    put("checkbox", isCompleted)
                })
            }
        )
        apiService.updatePage("Bearer $apiKey", taskId, request)
    }

    suspend fun updateTaskProperties(apiKey: String, taskId: String, properties: Map<String, TaskProperty>) {
        val request = UpdatePageRequest(
            properties = buildJsonObject {
                properties.forEach { (name, prop) ->
                    val propObj = when (prop.type) {
                        "title" -> buildJsonObject {
                            putJsonArray("title") {
                                addJsonObject { putJsonObject("text") { put("content", (prop.value as? String) ?: "") } }
                            }
                        }
                        "rich_text" -> buildJsonObject {
                            putJsonArray("rich_text") {
                                addJsonObject { putJsonObject("text") { put("content", (prop.value as? String) ?: "") } }
                            }
                        }
                        "checkbox" -> buildJsonObject {
                            put("checkbox", (prop.value as? Boolean) ?: false)
                        }
                        "date" -> buildJsonObject {
                            val dateStr = prop.value as? String
                            if (!dateStr.isNullOrBlank()) {
                                put("date", buildJsonObject { put("start", dateStr) })
                            } else {
                                put("date", JsonNull)
                            }
                        }
                        "number" -> buildJsonObject {
                            val num = when(val v = prop.value) {
                                is Double -> v
                                is String -> v.toDoubleOrNull()
                                else -> null
                            }
                            if (num != null) put("number", num) else put("number", JsonNull)
                        }
                        "select" -> buildJsonObject {
                            val selectedName = prop.value as? String
                            if (!selectedName.isNullOrBlank()) {
                                put("select", buildJsonObject { put("name", selectedName) })
                            } else {
                                put("select", JsonNull)
                            }
                        }
                        "status" -> buildJsonObject {
                            val statusName = prop.value as? String
                            if (!statusName.isNullOrBlank()) {
                                put("status", buildJsonObject { put("name", statusName) })
                            } else {
                                put("status", JsonNull)
                            }
                        }
                        "multi_select" -> buildJsonObject {
                            val multiValues = when(val v = prop.extraData) {
                                is List<*> -> v.filterIsInstance<String>()
                                else -> emptyList()
                            }
                            putJsonArray("multi_select") {
                                multiValues.forEach { valName ->
                                    addJsonObject { put("name", valName) }
                                }
                            }
                        }
                        "people" -> buildJsonObject {
                             val peopleIds = when(val v = prop.extraData) {
                                is List<*> -> v.filterIsInstance<String>()
                                else -> emptyList()
                            }
                            putJsonArray("people") {
                                peopleIds.forEach { id ->
                                    addJsonObject { put("id", id) }
                                }
                            }
                        }
                        else -> null
                    }
                    if (propObj != null) {
                        put(name, propObj)
                    }
                }
            }
        )
        apiService.updatePage("Bearer $apiKey", taskId, request)
    }

    suspend fun addTask(apiKey: String, databaseId: String, properties: Map<String, TaskProperty>): String {
        val request = CreatePageRequest(
            parent = Parent(databaseId),
            properties = buildJsonObject {
                properties.forEach { (name, prop) ->
                    val propObj = when (prop.type) {
                        "title" -> buildJsonObject {
                            putJsonArray("title") {
                                addJsonObject { putJsonObject("text") { put("content", (prop.value as? String) ?: "") } }
                            }
                        }
                        "rich_text" -> buildJsonObject {
                            putJsonArray("rich_text") {
                                addJsonObject { putJsonObject("text") { put("content", (prop.value as? String) ?: "") } }
                            }
                        }
                        "checkbox" -> buildJsonObject {
                            put("checkbox", (prop.value as? Boolean) ?: false)
                        }
                        "date" -> {
                            val dateStr = prop.value as? String
                            if (!dateStr.isNullOrBlank()) {
                                buildJsonObject { put("date", buildJsonObject { put("start", dateStr) }) }
                            } else null
                        }
                        "number" -> {
                            val num = when(val v = prop.value) {
                                is Double -> v
                                is String -> v.toDoubleOrNull()
                                else -> null
                            }
                            if (num != null) buildJsonObject { put("number", num) } else null
                        }
                        "select" -> {
                            val selectedName = prop.value as? String
                            if (!selectedName.isNullOrBlank()) {
                                buildJsonObject { put("select", buildJsonObject { put("name", selectedName) }) }
                            } else null
                        }
                        "status" -> {
                            val statusName = prop.value as? String
                            if (!statusName.isNullOrBlank()) {
                                buildJsonObject { put("status", buildJsonObject { put("name", statusName) }) }
                            } else null
                        }
                        "multi_select" -> {
                            val multiValues = when(val v = prop.extraData) {
                                is List<*> -> v.filterIsInstance<String>()
                                else -> emptyList()
                            }
                            if (multiValues.isNotEmpty()) {
                                buildJsonObject {
                                    putJsonArray("multi_select") {
                                        multiValues.forEach { valName ->
                                            addJsonObject { put("name", valName) }
                                        }
                                    }
                                }
                            } else null
                        }
                        "people" -> {
                             val peopleIds = when(val v = prop.extraData) {
                                is List<*> -> v.filterIsInstance<String>()
                                else -> emptyList()
                            }
                            if (peopleIds.isNotEmpty()) {
                                buildJsonObject {
                                    putJsonArray("people") {
                                        peopleIds.forEach { id ->
                                            addJsonObject { put("id", id) }
                                        }
                                    }
                                }
                            } else null
                        }
                        else -> null
                    }
                    if (propObj != null) {
                        put(name, propObj)
                    }
                }
            }
        )
        val response = apiService.createPage("Bearer $apiKey", request)
        return response.id
    }

    suspend fun addTaskLocal(databaseId: String, properties: Map<String, TaskProperty>) {
        val tempId = "local_" + System.currentTimeMillis()
        val titleProp = properties.values.find { it.isTitle }
        val title = titleProp?.value?.toString() ?: "Sans titre"
        val task = Task(id = tempId, title = title, isCompleted = false, allProperties = properties)
        taskDao.insertTasks(listOf(task.toEntity(databaseId, pendingSync = true)))
        scheduleSync()
    }

    suspend fun markForDeletionLocal(taskId: String) {
        taskDao.markForDeletion(taskId)
        scheduleSync()
    }

    private fun scheduleSync() {
        val workManager = androidx.work.WorkManager.getInstance(context)
        val request = androidx.work.OneTimeWorkRequestBuilder<com.example.notiontasks.worker.SyncWorker>()
            .setConstraints(
                androidx.work.Constraints.Builder()
                    .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                    .build()
            )
            .build()
        workManager.enqueueUniqueWork("notion_sync", androidx.work.ExistingWorkPolicy.REPLACE, request)
    }

    suspend fun deleteTask(apiKey: String, taskId: String) {
        apiService.updatePage("Bearer $apiKey", taskId, UpdatePageRequest(archived = true))
        taskDao.deleteTaskPermanently(taskId)
    }

    suspend fun addColumn(apiKey: String, databaseId: String, name: String, type: String) {
        val typeKey = when (type) {
            "checkbox" -> "checkbox"
            "date" -> "date"
            "rich_text" -> "rich_text"
            "number" -> "number"
            "select" -> "select"
            "multi_select" -> "multi_select"
            "people" -> "people"
            "status" -> "status"
            else -> "rich_text"
        }
        
        val request = UpdateDatabaseRequest(
            properties = buildJsonObject {
                put(name, buildJsonObject {
                    put(typeKey, buildJsonObject { })
                })
            }
        )
        apiService.updateDatabase("Bearer $apiKey", databaseId, request)
    }
}
