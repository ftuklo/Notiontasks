package com.example.notiontasks.ui

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.notiontasks.data.Task
import java.time.LocalDate

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MainScreen(
    viewModel: NotionViewModel,
    onOpenSettings: () -> Unit,
    onOpenAddTask: (LocalDate?, java.time.LocalTime?) -> Unit,
    onEditTask: (Task) -> Unit,
    onOpenEvent: (com.example.notiontasks.data.CalendarEvent) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    isTablet: Boolean = false
) {
    var calendarState by remember { mutableStateOf<LocalDate?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            CalendarScreen(
                viewModel = viewModel, 
                onOpenSettings = onOpenSettings, 
                onOpenAddTask = onOpenAddTask, 
                onEditTask = onEditTask,
                onOpenEvent = onOpenEvent,
                externalDate = calendarState,
                onDateChange = { calendarState = it },
                isTablet = isTablet,
                sharedTransitionScope = sharedTransitionScope,
                animatedContentScope = animatedContentScope
            )
        }
    }
}
