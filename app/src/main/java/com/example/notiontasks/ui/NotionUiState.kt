package com.example.notiontasks.ui

import com.example.notiontasks.data.DatabaseMetadata
import com.example.notiontasks.data.Task
import com.example.notiontasks.data.CalendarEvent

data class NotionUiState(
    val tasks: List<Task> = emptyList(),
    val icalEvents: List<CalendarEvent> = emptyList(),
    val globalSearchResults: List<Task> = emptyList(),
    val isRefreshing: Boolean = false,
    val isSearchingGlobal: Boolean = false,
    val searchQuery: String = "",
    val filterCompleted: Boolean? = null,
    val filterDate: String? = null,
    val filterAssignee: String? = null,
    val filterStatus: String? = null,
    val filterTag: String? = null,
    val databaseMetadata: DatabaseMetadata? = null,
    val error: String? = null,
    val searchNextCursor: String? = null,
    val hasMoreGlobalResults: Boolean = false,
    val lastSyncTime: Long = 0L,
    val combinedTimeline: List<TimelineItem> = emptyList(),
    val availableGoogleCalendars: List<String> = emptyList(),
    val messages: List<UiMessage> = emptyList()
)
