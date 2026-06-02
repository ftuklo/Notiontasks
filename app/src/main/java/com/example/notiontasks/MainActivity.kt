package com.example.notiontasks

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.rememberNavController
import com.example.notiontasks.ui.NotionViewModel
import com.example.notiontasks.ui.navigation.NavGraph
import com.example.notiontasks.ui.theme.NotionTasksTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val viewModel: NotionViewModel by viewModels()
    private var _initialTaskTitle = mutableStateOf<String?>(null)
    private var _targetTaskId = mutableStateOf<String?>(null)
    private var _targetEventId = mutableStateOf<String?>(null)
    private var _openAddSheet = mutableStateOf(false)
    private var _openSettings = mutableStateOf(false)
    private var _isQuickAdd = mutableStateOf(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        handleIntent(intent)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val isTablet = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            
            val navController = rememberNavController()
            val taskTitle by _initialTaskTitle
            val targetTaskId by _targetTaskId
            val targetEventId by _targetEventId
            val openAddSheet by _openAddSheet
            val openSettings by _openSettings
            val isQuickAdd by _isQuickAdd
            val currentTheme = viewModel.appTheme
            val snackbarHostState = remember { SnackbarHostState() }

            val recoveryLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == RESULT_OK) {
                    viewModel.refresh()
                }
            }
            
            // Listen for error events from ViewModel
            LaunchedEffect(viewModel.errorEvents) {
                viewModel.errorEvents.collect { message ->
                    snackbarHostState.showSnackbar(
                        message = message,
                        duration = SnackbarDuration.Long
                    )
                }
            }

            // Listen for recovery intents from ViewModel
            LaunchedEffect(viewModel.recoveryIntents) {
                viewModel.recoveryIntents.collect { intent ->
                    recoveryLauncher.launch(intent)
                }
            }
            
            NotionTasksTheme(theme = currentTheme) {
                // Demande de permission de notification pour Android 13+
                NotificationPermissionHandler()

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { _ ->
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        NavGraph(
                            navController = navController, 
                            initialTitle = taskTitle,
                            forceOpenAddSheet = openAddSheet,
                            forceOpenSettings = openSettings,
                            targetTaskId = targetTaskId,
                            targetEventId = targetEventId,
                            isTablet = isTablet,
                            isQuickAdd = isQuickAdd
                        )
                        
                        // Clear intents only when they have been processed (LaunchedEffects in NavGraph)
                        // We use SideEffect or simple state reset but with a slight delay or condition
                        LaunchedEffect(taskTitle, targetTaskId, targetEventId, openAddSheet, openSettings) {
                            if (taskTitle != null) _initialTaskTitle.value = null
                            if (targetTaskId != null) _targetTaskId.value = null
                            if (targetEventId != null) _targetEventId.value = null
                            if (openAddSheet) _openAddSheet.value = false
                            if (openSettings) _openSettings.value = false
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun NotificationPermissionHandler() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val context = LocalContext.current
            var hasPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                )
            }

            val launcher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { isGranted ->
                hasPermission = isGranted
            }

            LaunchedEffect(Unit) {
                if (!hasPermission) {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                _initialTaskTitle.value = it
            }
        }

        if (intent.action == Intent.ACTION_VIEW) {
            val data = intent.data
            if (data?.scheme == "notiontasks" && data.host == "task") {
                val id = data.getQueryParameter("id")
                if (id != null) {
                    _targetTaskId.value = id
                }
            }
            if (data?.scheme == "notiontasks" && data.host == "event") {
                val id = data.getQueryParameter("id")
                if (id != null) {
                    _targetEventId.value = id
                }
            }
        }

        if (intent.action == "com.example.notiontasks.ACTION_ADD_TASK" || 
            intent.getBooleanExtra("ACTION_ADD_TASK", false) ||
            (intent.action == Intent.ACTION_VIEW && intent.data?.scheme == "notiontasks" && (intent.data?.host == "add_task" || intent.data?.host == "settings"))) {
            if (intent.data?.host == "settings") {
                _openSettings.value = true
            } else {
                _isQuickAdd.value = intent.data?.getQueryParameter("quick_add") == "true"
                _openAddSheet.value = true
            }
        }

        // Action personnalisée pour rafraîchir les données depuis le widget
        if (intent.action == "com.example.notiontasks.ACTION_REFRESH_DATA") {
            viewModel.refresh()
        }
    }
}
