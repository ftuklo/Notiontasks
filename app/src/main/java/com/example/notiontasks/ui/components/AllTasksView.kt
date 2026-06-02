package com.example.notiontasks.ui.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.notiontasks.data.AppTheme
import com.example.notiontasks.data.NotionDatabase
import com.example.notiontasks.data.Task
import com.example.notiontasks.ui.NotionViewModel
import com.example.notiontasks.ui.TimelineItem
import java.time.LocalDate

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AllTasksView(
    displayTimeline: List<TimelineItem>,
    globalResults: List<Task>,
    isSearchActive: Boolean,
    parsedDate: LocalDate?,
    currentDatabaseId: String,
    databases: List<NotionDatabase>,
    currentTheme: AppTheme,
    viewModel: NotionViewModel,
    onDateChange: (LocalDate?) -> Unit,
    onEditTask: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit,
    taskToImport: (Task) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(displayTimeline.filterIsInstance<TimelineItem.NotionTask>()) { item ->
            NotionTaskItem(
                task = item.task,
                onEdit = onEditTask,
                onToggle = { viewModel.toggleTaskCompletion(it) },
                onDelete = onDeleteTask,
                theme = currentTheme,
                sharedTransitionScope = sharedTransitionScope,
                animatedContentScope = animatedContentScope
            )
        }
    }
}
