package com.example.notiontasks.ui.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.notiontasks.R
import com.example.notiontasks.ui.NotionViewModel
import com.example.notiontasks.ui.MainScreen
import com.example.notiontasks.ui.OnboardingScreen
import com.example.notiontasks.ui.dialogs.SettingsOverlay
import com.example.notiontasks.ui.dialogs.TaskFormOverlay
import com.example.notiontasks.ui.dialogs.AddUniversalOverlay
import com.example.notiontasks.data.toJsonElement
import kotlinx.serialization.Serializable

@Serializable
object OnboardingRoute

@Serializable
object MainRoute

@Serializable
object SettingsRoute

@Serializable
data class AddUniversalRoute(
    val initialTitle: String? = null,
    val date: String? = null,
    val time: String? = null,
    val quickAdd: Boolean = false
)

@Serializable
data class EditTaskRoute(val taskId: String)

@Serializable
data class EventDetailRoute(val eventId: String)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NavGraph(
    navController: NavHostController,
    initialTitle: String? = null,
    forceOpenAddSheet: Boolean = false,
    forceOpenSettings: Boolean = false,
    targetTaskId: String? = null,
    targetEventId: String? = null,
    isTablet: Boolean = false,
    isQuickAdd: Boolean = false
) {
    val viewModel: NotionViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(forceOpenAddSheet) {
        if (forceOpenAddSheet) {
            navController.navigate(AddUniversalRoute(
                initialTitle = initialTitle,
                quickAdd = isQuickAdd
            ))
        }
    }

    LaunchedEffect(forceOpenSettings) {
        if (forceOpenSettings) {
            navController.navigate(SettingsRoute)
        }
    }

    LaunchedEffect(targetTaskId) {
        if (targetTaskId != null) {
            navController.navigate(EditTaskRoute(targetTaskId))
        }
    }

    LaunchedEffect(targetEventId) {
        if (targetEventId != null) {
            navController.navigate(EventDetailRoute(targetEventId))
        }
    }
    
    val startDestination = if (viewModel.onboardingCompleted) MainRoute else OnboardingRoute

    SharedTransitionLayout {
        NavHost(
            navController = navController,
            startDestination = startDestination
        ) {
            composable<OnboardingRoute> {
                OnboardingScreen(
                    viewModel = viewModel,
                    onFinished = {
                        viewModel.completeOnboarding()
                        navController.navigate(MainRoute) {
                            popUpTo(OnboardingRoute) { inclusive = true }
                        }
                    }
                )
            }

            composable<MainRoute> {
                MainScreen(
                    viewModel = viewModel,
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenAddTask = { date, time -> 
                        navController.navigate(AddUniversalRoute(
                            date = date?.toString(),
                            time = time?.toString()
                        ))
                    },
                    onEditTask = { task -> navController.navigate(EditTaskRoute(task.id)) },
                    onOpenEvent = { event -> navController.navigate(EventDetailRoute(event.id)) },
                    isTablet = isTablet,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }

            composable<SettingsRoute> {
                SettingsOverlay(
                    viewModel = viewModel,
                    onDismiss = { navController.popBackStack() }
                )
            }

            composable<AddUniversalRoute> { backStackEntry ->
                val route: AddUniversalRoute = backStackEntry.toRoute()
                AddUniversalOverlay(
                    initialTitle = route.initialTitle,
                    initialDate = route.date?.let { java.time.LocalDate.parse(it) },
                    initialTime = route.time?.let { java.time.LocalTime.parse(it) },
                    viewModel = viewModel,
                    onDismiss = { navController.popBackStack() },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }

            composable<EditTaskRoute> { backStackEntry ->
                val route: EditTaskRoute = backStackEntry.toRoute()
                val task = remember(route.taskId, uiState.tasks, uiState.globalSearchResults, uiState.combinedTimeline) {
                    viewModel.findTaskById(route.taskId)
                }
                
                if (task != null) {
                    TaskFormOverlay(
                        title = stringResource(R.string.task_form_edit_title),
                        task = task,
                        viewModel = viewModel,
                        onDismiss = { navController.popBackStack() },
                        onSave = { props ->
                            viewModel.updateTaskProperties(task, props)
                            navController.popBackStack()
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedContentScope = this@composable
                    )
                } else {
                    LaunchedEffect(route.taskId) {
                        navController.popBackStack()
                    }
                }
            }

            composable<EventDetailRoute> { backStackEntry ->
                val route: EventDetailRoute = backStackEntry.toRoute()
                val event = remember(route.eventId, uiState.icalEvents, uiState.combinedTimeline) {
                    viewModel.findEventById(route.eventId)
                }

                if (event != null) {
                    com.example.notiontasks.ui.dialogs.EventDetailDialog(
                        event = event,
                        onDismiss = { navController.popBackStack() },
                        onDelete = {
                            viewModel.deleteICalEvent(event.id)
                            navController.popBackStack()
                        },
                        onImportAsTask = {
                            val props = mutableMapOf<String, com.example.notiontasks.data.TaskProperty>()
                            props["Name"] = com.example.notiontasks.data.TaskProperty("Name", "title", event.title.toJsonElement(), isTitle = true)
                            if (event.startDate.isNotBlank()) {
                                props["Date"] = com.example.notiontasks.data.TaskProperty("Date", "date", event.startDate.toJsonElement(), extraDataJson = kotlinx.serialization.json.buildJsonObject { put("start", event.startDate.toJsonElement()) })
                            }
                            viewModel.addNewTaskWithProps(props)
                            navController.popBackStack()
                        }
                    )
                } else {
                    LaunchedEffect(route.eventId, uiState.isRefreshing) {
                        if (!uiState.isRefreshing && viewModel.findEventById(route.eventId) == null) {
                            navController.popBackStack()
                        }
                    }
                    
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        com.example.notiontasks.ui.components.TaskSkeleton()
                    }
                }
            }
        }
    }
}

