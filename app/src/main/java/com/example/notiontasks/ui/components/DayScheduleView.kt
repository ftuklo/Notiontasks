package com.example.notiontasks.ui.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.notiontasks.data.AppTheme
import com.example.notiontasks.data.CalendarEvent
import com.example.notiontasks.data.Task
import com.example.notiontasks.ui.NotionViewModel
import com.example.notiontasks.ui.TimelineItem
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun DayScheduleView(
    selectedDate: LocalDate,
    combinedTimeline: List<TimelineItem>,
    onEditTask: (Task) -> Unit,
    onToggleTask: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit,
    onAddTaskAtTime: (LocalTime) -> Unit,
    onDeleteEvent: (CalendarEvent) -> Unit,
    onClickEvent: (CalendarEvent) -> Unit,
    viewModel: NotionViewModel,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    modifier: Modifier = Modifier
) {
    DayScheduleTimeline(
        selectedDate = selectedDate,
        combinedTimeline = combinedTimeline,
        onEditTask = onEditTask,
        onToggleTask = onToggleTask,
        onDeleteTask = onDeleteTask,
        onAddTaskAtTime = onAddTaskAtTime,
        onDeleteEvent = onDeleteEvent,
        onClickEvent = onClickEvent,
        sharedTransitionScope = sharedTransitionScope,
        animatedContentScope = animatedContentScope,
        modifier = modifier
    )
}
