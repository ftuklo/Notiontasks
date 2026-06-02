package com.example.notiontasks.domain.usecase

import com.example.notiontasks.data.Task
import com.example.notiontasks.ui.NotionUiState
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class GetFilteredTasksUseCase @Inject constructor() {
    operator fun invoke(state: NotionUiState, morningTime: Int, noonTime: Int, eveningTime: Int): List<Task> {
        val tasks = state.tasks
        val searchQuery = state.searchQuery
        val filterCompleted = state.filterCompleted
        val filterDate = state.filterDate
        val filterAssignee = state.filterAssignee
        val filterStatus = state.filterStatus
        val filterTag = state.filterTag

        if (tasks.isEmpty()) return emptyList()

        val searchLower = searchQuery.lowercase()
        val parsedDate = com.example.notiontasks.ui.tryParseDate(searchQuery, morningTime, noonTime, eveningTime)
        val searchIsoDate = parsedDate.mainDate?.toLocalDate()?.toString()

        return tasks.filter { task ->
            // --- Search Filter ---
            val matchesSearch = if (searchLower.isEmpty()) true else {
                task.title.contains(searchLower, ignoreCase = true) ||
                        task.allProperties.values.any { prop ->
                            val displayValue = prop.displayValue.lowercase()
                            displayValue.contains(searchLower) ||
                                    (searchIsoDate != null && displayValue.contains(searchIsoDate))
                        }
            }

            // --- Completion Filter ---
            val matchesFilter = when (filterCompleted) {
                true -> task.isCompleted
                false -> !task.isCompleted
                null -> true
            }

            // --- Date Filter ---
            val matchesDateFilter = if (filterDate == null) true else {
                task.allProperties.values.any { prop ->
                    val dateStart = prop.date?.start ?: (if (prop.type == "date") prop.displayValue else null)
                    dateStart?.startsWith(filterDate) == true
                }
            }

            // --- Assignee Filter ---
            val matchesAssigneeFilter = if (filterAssignee == null) true else {
                task.allProperties.values.any { prop ->
                    prop.type == "people" && prop.extraDataJson is kotlinx.serialization.json.JsonArray &&
                            prop.extraDataJson.any { (it as? kotlinx.serialization.json.JsonObject)?.get("id")?.toString()?.removeSurrounding("\"") == filterAssignee }
                }
            }

            // --- Status Filter ---
            val matchesStatusFilter = if (filterStatus == null) true else {
                task.allProperties.values.any { prop ->
                    prop.type == "status" && prop.displayValue == filterStatus
                }
            }

            // --- Tags Filter ---
            val matchesTagFilter = if (filterTag == null) true else {
                task.allProperties.values.any { prop ->
                    prop.type == "multi_select" && prop.multiSelect.any { it.name == filterTag }
                }
            }

            matchesSearch && matchesFilter && matchesDateFilter && matchesAssigneeFilter && matchesStatusFilter && matchesTagFilter
        }
    }
}
