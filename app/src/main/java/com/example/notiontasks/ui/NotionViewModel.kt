package com.example.notiontasks.ui

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.notiontasks.data.*
import com.example.notiontasks.data.local.toDomain
import com.example.notiontasks.domain.usecase.GetCombinedTimelineUseCase
import com.example.notiontasks.domain.usecase.GetFilteredTasksUseCase
import com.example.notiontasks.ui.components.playDoneSound
import com.example.notiontasks.ui.components.vibrateDevice
import com.example.notiontasks.widget.DailyCalendarWidgetTransparent
import com.example.notiontasks.widget.DailyCalendarWidgetOpaque
import com.example.notiontasks.widget.TaskWidgetTransparent
import com.example.notiontasks.widget.TaskWidgetOpaque
import androidx.glance.appwidget.updateAll
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import com.google.api.client.googleapis.extensions.android.gms.auth.UserRecoverableAuthIOException
import android.content.Intent
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.*
import javax.inject.Inject

@HiltViewModel
class NotionViewModel @Inject constructor(
    private val application: Application,
    val repository: NotionRepository,
    private val settingsManager: SettingsManager,
    private val okHttpClient: OkHttpClient,
    val googleCalendarManager: GoogleCalendarManager,
    private val getFilteredTasksUseCase: com.example.notiontasks.domain.usecase.GetFilteredTasksUseCase,
    private val getCombinedTimelineUseCase: com.example.notiontasks.domain.usecase.GetCombinedTimelineUseCase,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(NotionUiState())
    val uiState: StateFlow<NotionUiState> = _uiState.asStateFlow()

    private val _errorEvents = MutableSharedFlow<String>()
    val errorEvents: SharedFlow<String> = _errorEvents.asSharedFlow()

    private val _recoveryIntents = MutableSharedFlow<Intent>()
    val recoveryIntents: SharedFlow<Intent> = _recoveryIntents.asSharedFlow()

    // Filtered tasks flow
    val filteredTasks: StateFlow<List<Task>> = _uiState
        .map { state -> getFilteredTasksUseCase(state, morningTime, noonTime, eveningTime) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var databases by mutableStateOf(settingsManager.databases)
    var currentDatabaseId by mutableStateOf(settingsManager.currentDatabaseId ?: (databases.firstOrNull()?.id ?: ""))
    val apiKey: String get() = databases.find { it.id == currentDatabaseId }?.apiKey ?: ""
    val databaseId: String get() = currentDatabaseId
    var onboardingCompleted by mutableStateOf(settingsManager.onboardingCompleted)
    var appTheme by mutableStateOf(settingsManager.theme)
    var morningTime by mutableIntStateOf(settingsManager.morningTime)
    var noonTime by mutableIntStateOf(settingsManager.noonTime)
    var eveningTime by mutableIntStateOf(settingsManager.eveningTime)
    var widgetOpacity by mutableFloatStateOf(settingsManager.widgetOpacity)
    var widgetBlur by mutableFloatStateOf(settingsManager.widgetBlur)
    var iCalSources by mutableStateOf(settingsManager.iCalSources)
    var hiddenProperties by mutableStateOf(settingsManager.hiddenProperties)
    var propertyOrder by mutableStateOf(settingsManager.propertyOrder)
    var isBiometricEnabled by mutableStateOf(settingsManager.isBiometricEnabled)
    var isHapticEnabled by mutableStateOf(settingsManager.isHapticEnabled)
    var appPassword by mutableStateOf(settingsManager.appPassword)
    var isCalendarEnabled by mutableStateOf(settingsManager.isCalendarEnabled)
    var enabledGoogleCalendars by mutableStateOf(settingsManager.enabledGoogleCalendars)
        private set
    
    val availableUsers: List<Person> get() = repository.availableUsers
    
    // Internal state to trigger UI refresh on deletion
    private val _deletedICalIds = MutableStateFlow(settingsManager.deletedICalIds)

    val deletedTasks: Flow<List<Task>> = repository.taskDao.getDeletedTasks().map { entities ->
        entities.map { it.toDomain() }
    }

    // Multi-selection state
    var selectedTaskIds = mutableStateListOf<String>()
    var isMultiSelectMode by mutableStateOf(false)

    var userName: String?
        get() = settingsManager.userName
        set(value) {
            settingsManager.userName = value
        }

    private var searchJob: Job? = null

    init {
        observeTasks()
        observeICalEvents()
        observeCombinedTimeline()
        refresh()
    }

    private fun observeTasks() {
        viewModelScope.launch {
            snapshotFlow { currentDatabaseId }.collectLatest { dbId ->
                val flow = if (dbId == ALL_DATABASES) repository.getAllTasksFlow() else repository.getTasksFlow(dbId)
                flow.collect { tasks -> 
                    _uiState.update { it.copy(
                        tasks = tasks,
                        databaseMetadata = repository.databaseMetadata
                    ) } 
                }
            }
        }
    }

    private fun observeICalEvents() {
        viewModelScope.launch {
            combine(repository.getICalEventsFlow(), _deletedICalIds) { events, deletedIds ->
                events.filter { it.id !in deletedIds }
            }.collect { filteredEvents ->
                _uiState.update { it.copy(icalEvents = filteredEvents) }
            }
        }
    }

    private fun observeCombinedTimeline() {
        viewModelScope.launch {
            combine(
                _uiState.map { it.tasks },
                _uiState.map { it.icalEvents },
                _uiState.map { it.searchQuery },
                _uiState.map { it.filterCompleted }
            ) { tasks, icalEvents, searchQuery, filterCompleted ->
                getCombinedTimelineUseCase(
                    tasks,
                    icalEvents,
                    searchQuery,
                    filterCompleted,
                    morningTime,
                    noonTime,
                    eveningTime
                )
            }.collect { timeline ->
                _uiState.update { it.copy(combinedTimeline = timeline) }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                if (currentDatabaseId != "" && currentDatabaseId != ALL_DATABASES) {
                    repository.refreshTasks(apiKey, databaseId)
                    _uiState.update { it.copy(databaseMetadata = repository.databaseMetadata) }
                } else if (currentDatabaseId == ALL_DATABASES) {
                    // Fallback for metadata when in "All Databases" mode
                    databases.firstOrNull()?.let { firstDb ->
                        repository.fetchMetadata(firstDb.apiKey, firstDb.id)
                        _uiState.update { it.copy(databaseMetadata = repository.databaseMetadata) }
                    }
                }
                fetchICalEvents()
                fetchGoogleCalendarEvents()
                val now = System.currentTimeMillis()
                _uiState.update { it.copy(lastSyncTime = now) }
                settingsManager.lastSyncTime = now
                // Update ALL widgets (Transparent and Opaque) after sync
                DailyCalendarWidgetTransparent().updateAll(application)
                DailyCalendarWidgetOpaque().updateAll(application)
                TaskWidgetTransparent().updateAll(application)
                TaskWidgetOpaque().updateAll(application)
            } catch (e: Exception) {
                e.printStackTrace()
                _errorEvents.emit("Erreur de synchronisation : ${e.localizedMessage ?: "Problème réseau"}")
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    private suspend fun fetchICalEvents() = repository.refreshICalEvents(iCalSources)

    private suspend fun fetchGoogleCalendarEvents() = withContext(Dispatchers.IO) {
        val account = googleCalendarManager.getLastSignedInAccount() ?: return@withContext
        try {
            val events = googleCalendarManager.fetchEvents(account)
            
            // Extract available calendar names
            val availableNames = events.map { it.sourceName }.distinct()
            _uiState.update { it.copy(availableGoogleCalendars = availableNames) }

            // Filtrer les événements en fonction des calendriers activés
            val filteredEvents = if (enabledGoogleCalendars.isEmpty()) {
                events // Par défaut, on montre tout si rien n'est sélectionné (ex: premier branchement)
            } else {
                events.filter { enabledGoogleCalendars.contains(it.sourceName) }
            }
            
            // On supprime d'abord les anciens événements Google pour s'assurer que ceux décochés disparaissent
            repository.deleteICalEventsBySource("google_calendar_primary")
            repository.saveICalEvents("google_calendar_primary", filteredEvents)
        } catch (e: UserRecoverableAuthIOException) {
            _recoveryIntents.emit(e.intent)
        } catch (e: Exception) {
            e.printStackTrace()
            val message = e.localizedMessage ?: e.message ?: e.javaClass.simpleName
            emitError("Erreur Google Calendar : $message")
        }
    }

    fun deleteICalEvent(eventId: String) {
        val currentDeleted = settingsManager.deletedICalIds.toMutableSet()
        currentDeleted.add(eventId)
        settingsManager.deletedICalIds = currentDeleted
        _deletedICalIds.value = currentDeleted
        viewModelScope.launch { repository.deleteICalEventLocally(eventId) }
    }

    fun restoreICalEvent(eventId: String) {
        val currentDeleted = settingsManager.deletedICalIds.toMutableSet()
        currentDeleted.remove(eventId)
        settingsManager.deletedICalIds = currentDeleted
        _deletedICalIds.value = currentDeleted
        refresh()
    }

    fun updateSearchQuery(q: String) {
        _uiState.update { it.copy(searchQuery = q) }
        searchJob?.cancel()
        if (q.isBlank()) {
            _uiState.update { it.copy(globalSearchResults = emptyList(), searchNextCursor = null, hasMoreGlobalResults = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(500)
            performGlobalSearch(q)
        }
    }

    private suspend fun performGlobalSearch(query: String, cursor: String? = null) {
        if (apiKey.isBlank()) return
        _uiState.update { it.copy(isSearchingGlobal = true) }
        try {
            val (results, nextCursor, hasMore) = repository.searchGlobal(apiKey, query, cursor)
            _uiState.update { state ->
                val newResults = if (cursor == null) results else state.globalSearchResults + results
                state.copy(globalSearchResults = newResults, searchNextCursor = nextCursor, hasMoreGlobalResults = hasMore, isSearchingGlobal = false)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            _uiState.update { it.copy(isSearchingGlobal = false) }
        }
    }

    fun loadMoreGlobalResults() {
        val currentState = _uiState.value
        if (currentState.isSearchingGlobal || !currentState.hasMoreGlobalResults || currentState.searchNextCursor == null) return
        viewModelScope.launch { performGlobalSearch(currentState.searchQuery, currentState.searchNextCursor) }
    }

    fun updateFilter(filter: Boolean?) { _uiState.update { it.copy(filterCompleted = filter) } }
    fun updateDateFilter(date: String?) { _uiState.update { it.copy(filterDate = date) } }
    fun updateAssigneeFilter(userId: String?) { _uiState.update { it.copy(filterAssignee = userId) } }
    fun updateStatusFilter(status: String?) { _uiState.update { it.copy(filterStatus = status) } }
    fun updateTagFilter(tag: String?) { _uiState.update { it.copy(filterTag = tag) } }
    
    fun resetFilters() {
        _uiState.update { it.copy(
            filterCompleted = null,
            filterDate = null,
            filterAssignee = null,
            filterStatus = null,
            filterTag = null
        ) }
    }

    fun emitError(message: String) {
        viewModelScope.launch {
            _errorEvents.emit(message)
            _uiState.update { it.copy(messages = it.messages + UiMessage(message = message)) }
        }
    }

    fun dismissMessage(messageId: Long) {
        _uiState.update { state ->
            state.copy(messages = state.messages.filterNot { it.id == messageId })
        }
    }
    
    fun triggerWidgetUpdate() {
        viewModelScope.launch {
            DailyCalendarWidgetTransparent().updateAll(application)
            DailyCalendarWidgetOpaque().updateAll(application)
            TaskWidgetTransparent().updateAll(application)
            TaskWidgetOpaque().updateAll(application)
        }
    }

    fun addNewTaskWithProps(properties: Map<String, TaskProperty>) = viewModelScope.launch {
        val targetDbId = if (currentDatabaseId == ALL_DATABASES) databases.firstOrNull()?.id else currentDatabaseId
        if (!targetDbId.isNullOrEmpty()) {
            repository.addTaskLocal(targetDbId, properties)
            triggerWidgetUpdate()
            refresh()
        }
    }

    fun updateTaskProperties(task: Task, properties: Map<String, TaskProperty>) = viewModelScope.launch { 
        repository.updateTaskPropertiesLocalForUnknownDb(task, properties)
        triggerWidgetUpdate()
        refresh() 
    }

    fun updateTheme(theme: AppTheme) {
        // Method kept for potential future expansion, but currently a no-op as we use Material You
    }
    fun updateNlpTimes(morning: Int, noon: Int, evening: Int) {
        settingsManager.morningTime = morning
        settingsManager.noonTime = noon
        settingsManager.eveningTime = evening
        morningTime = morning
        noonTime = noon
        eveningTime = evening
    }

    fun updateWidgetStyle(opacity: Float, blur: Float) {
        settingsManager.widgetOpacity = opacity
        settingsManager.widgetBlur = blur
        widgetOpacity = opacity
        widgetBlur = blur
        // Update widgets
        viewModelScope.launch {
            DailyCalendarWidgetTransparent().updateAll(application)
            DailyCalendarWidgetOpaque().updateAll(application)
            TaskWidgetTransparent().updateAll(application)
            TaskWidgetOpaque().updateAll(application)
        }
    }
    fun savePropertySettings(order: List<String>, hidden: Set<String>) { settingsManager.propertyOrder = order; settingsManager.hiddenProperties = hidden; propertyOrder = order; hiddenProperties = hidden }
    fun addDatabase(name: String, id: String, apiKey: String) { settingsManager.addDatabase(NotionDatabase(id, name, apiKey)); databases = settingsManager.databases; currentDatabaseId = settingsManager.currentDatabaseId ?: ""; refresh() }
    fun selectDatabase(id: String) { currentDatabaseId = id; settingsManager.currentDatabaseId = id; refresh() }
    
    fun completeOnboarding() {
        settingsManager.onboardingCompleted = true
        onboardingCompleted = true
    }

    fun removeDatabase(id: String) {
        val current = settingsManager.databases.toMutableList()
        current.removeAll { it.id == id }
        settingsManager.databases = current
        databases = current
        if (currentDatabaseId == id) {
            val nextId = current.firstOrNull()?.id ?: ""
            selectDatabase(nextId)
        }
    }

    fun updateDatabase(id: String, name: String, apiKey: String) {
        val current = settingsManager.databases.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index != -1) {
            current[index] = NotionDatabase(id, name, apiKey)
            settingsManager.databases = current
            databases = current
            refresh()
        }
    }

    fun addICalSource(source: ICalSource) {
        val current = settingsManager.iCalSources.toMutableList()
        current.add(source)
        settingsManager.iCalSources = current
        iCalSources = current
        refresh()
    }

    fun removeICalSource(url: String) {
        val current = settingsManager.iCalSources.toMutableList()
        current.removeAll { it.url == url }
        settingsManager.iCalSources = current
        iCalSources = current
        refresh()
    }

    fun updateICalSource(oldUrl: String, newSource: ICalSource) {
        val current = settingsManager.iCalSources.toMutableList()
        val index = current.indexOfFirst { it.url == oldUrl }
        if (index != -1) {
            current[index] = newSource
            settingsManager.iCalSources = current
            iCalSources = current
            refresh()
        }
    }

    fun signOutGoogle(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.deleteICalEventsBySource("google_calendar_primary")
            googleCalendarManager.signOut {
                onComplete()
                refresh()
            }
        }
    }

    fun clearAllICalEvents() {
        viewModelScope.launch {
            repository.clearAllICalEvents()
            refresh()
        }
    }

    fun createGoogleEvent(
        title: String,
        startDate: LocalDate,
        endDate: LocalDate? = null,
        startTime: LocalTime? = null,
        endTime: LocalTime? = null,
        location: String? = null,
        description: String? = null
    ) {
        viewModelScope.launch {
            val account = googleCalendarManager.getLastSignedInAccount()
            if (account == null) {
                emitError("Vous devez être connecté à Google pour créer un événement.")
                return@launch
            }
            
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                googleCalendarManager.createEvent(account, title, startDate, endDate, startTime, endTime, location, description)
                refresh() // Sync back to get the new event locally
            } catch (e: UserRecoverableAuthIOException) {
                _recoveryIntents.emit(e.intent)
                _uiState.update { it.copy(isRefreshing = false) }
            } catch (e: Exception) {
                e.printStackTrace()
                val message = e.localizedMessage ?: e.message ?: e.javaClass.simpleName
                emitError("Échec de la création de l'événement sur Google Calendar : $message")
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun updateSecurity(password: String?, enabled: Boolean) {
        settingsManager.appPassword = password
        settingsManager.isBiometricEnabled = enabled
        appPassword = password
        isBiometricEnabled = enabled
    }

    fun updateHapticEnabled(enabled: Boolean) {
        settingsManager.isHapticEnabled = enabled
        isHapticEnabled = enabled
        if (enabled) {
            application.vibrateDevice()
        }
    }

    fun updateCalendarEnabled(enabled: Boolean) {
        settingsManager.isCalendarEnabled = enabled
        isCalendarEnabled = enabled
    }

    fun updateEnabledGoogleCalendars(enabledIds: Set<String>) {
        settingsManager.enabledGoogleCalendars = enabledIds
        enabledGoogleCalendars = enabledIds
        // Trigger a refresh to filter/refetch as needed
        viewModelScope.launch {
            fetchGoogleCalendarEvents()
        }
    }

    fun toggleTaskCompletion(task: Task) = viewModelScope.launch {
        val newState = !task.isCompleted
        if (newState) {
            application.vibrateDevice()
            application.playDoneSound()
        }
        repository.updateTaskStatusLocalForUnknownDb(task, newState)
        triggerWidgetUpdate()
        refresh()
    }
    fun deleteTask(id: String) = viewModelScope.launch { 
        repository.markForDeletionLocal(id)
        triggerWidgetUpdate()
        refresh() 
    }
    fun restoreTask(id: String) = viewModelScope.launch { 
        repository.taskDao.restoreTask(id)
        triggerWidgetUpdate()
        refresh() 
    }
    fun deleteTaskPermanently(id: String) = viewModelScope.launch { 
        repository.taskDao.deleteTaskPermanently(id)
        triggerWidgetUpdate()
        refresh() 
    }

    fun findTaskById(taskId: String): Task? {
        val state = _uiState.value
        return state.tasks.find { it.id == taskId }
            ?: state.globalSearchResults.find { it.id == taskId }
            ?: state.combinedTimeline.findTaskById(taskId)
    }

    fun findEventById(eventId: String): CalendarEvent? {
        val state = _uiState.value
        return state.icalEvents.find { it.id == eventId }
            ?: state.combinedTimeline.findEventById(eventId)
    }

    companion object {
        const val ALL_DATABASES = "all"
    }
}
