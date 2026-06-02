package com.example.notiontasks.ui.dialogs

import android.content.Context
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.notiontasks.R
import com.example.notiontasks.data.ICalSource
import com.example.notiontasks.data.NotionDatabase
import com.example.notiontasks.data.SettingsManager
import com.example.notiontasks.ui.NotionViewModel
import com.example.notiontasks.ui.components.vibrateDevice
import com.example.notiontasks.ui.theme.*

@Composable
fun SettingsOverlay(
    viewModel: NotionViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isAuthenticated by remember { mutableStateOf(!viewModel.isBiometricEnabled) }

    val biometricPrompt = if (viewModel.isBiometricEnabled && !isAuthenticated) {
        val activity = context as? FragmentActivity
        if (activity != null) {
            BiometricPrompt(activity, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isAuthenticated = true
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onDismiss()
                }
            })
        } else null
    } else null

    LaunchedEffect(Unit) {
        if (viewModel.isBiometricEnabled && !isAuthenticated) {
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Authentification requise")
                .setSubtitle("Accédez aux paramètres")
                .setNegativeButtonText("Annuler")
                .build()
            biometricPrompt?.authenticate(promptInfo)
        }
    }

    if (isAuthenticated) {
        SettingsContent(viewModel, onDismiss)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(
    viewModel: NotionViewModel,
    onDismiss: () -> Unit
) {
    val localContext = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    
    var showAddDatabaseDialog by remember { mutableStateOf(false) }
    var databaseToEdit by remember { mutableStateOf<NotionDatabase?>(null) }
    
    var showAddICalDialog by remember { mutableStateOf(false) }
    var icalToEdit by remember { mutableStateOf<ICalSource?>(null) }

    var tempMorning by remember { mutableIntStateOf(viewModel.morningTime) }
    var tempNoon by remember { mutableIntStateOf(viewModel.noonTime) }
    var tempEvening by remember { mutableIntStateOf(viewModel.eveningTime) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Paramètres", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // Databases Section
            Text(
                "BASES DE DONNÉES NOTION", 
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            viewModel.databases.forEach { db ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Storage, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(db.name, fontWeight = FontWeight.Bold)
                            Text(db.id.take(8) + "...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { 
                            localContext.vibrateDevice()
                            databaseToEdit = db 
                        }) {
                            Icon(Icons.Default.Edit, null, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { 
                            localContext.vibrateDevice()
                            viewModel.removeDatabase(db.id) 
                        }) {
                            Icon(Icons.Default.Delete, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            
            Button(
                onClick = { showAddDatabaseDialog = true },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(localContext.getString(R.string.settings_add_database))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // iCal Section
            Text(
                "CALENDRIERS EXTERNES (ICAL)", 
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            viewModel.iCalSources.forEach { source ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(12.dp).background(Color(source.color), CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(source.name, fontWeight = FontWeight.Bold)
                            Text(source.url.take(20) + "...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { 
                            localContext.vibrateDevice()
                            icalToEdit = source 
                        }) {
                            Icon(Icons.Default.Edit, null, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { 
                            localContext.vibrateDevice()
                            viewModel.removeICalSource(source.url) 
                        }) {
                            Icon(Icons.Default.Delete, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            
            Button(
                onClick = { showAddICalDialog = true },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(localContext.getString(R.string.settings_add_ical))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // Google Calendars Section
            Text(
                "AGENDAS GOOGLE", 
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
            
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (uiState.availableGoogleCalendars.isNotEmpty()) {
                        uiState.availableGoogleCalendars.forEach { calendarName ->
                            val isEnabled = viewModel.enabledGoogleCalendars.contains(calendarName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val newSet = viewModel.enabledGoogleCalendars.toMutableSet()
                                        if (isEnabled) {
                                            newSet.remove(calendarName)
                                        } else {
                                            newSet.add(calendarName)
                                        }
                                        viewModel.updateEnabledGoogleCalendars(newSet)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isEnabled,
                                    onCheckedChange = null
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = calendarName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Text(
                            "Aucun agenda trouvé. Lancez une synchronisation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    TextButton(
                        onClick = { viewModel.refresh() },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Forcer la synchronisation Google", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // Widget Customization
            Text(
                "PERSONNALISATION WIDGETS", 
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
            Text("Ajustez la transparence et le flou du mode Glassmorphism", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
            
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Opacity, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Opacité", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Slider(
                                value = viewModel.widgetOpacity,
                                onValueChange = { viewModel.updateWidgetStyle(it, viewModel.widgetBlur) },
                                valueRange = 0.3f..1f,
                                modifier = Modifier.height(24.dp)
                            )
                        }
                        Text("${(viewModel.widgetOpacity * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp), textAlign = TextAlign.End)
                    }
                    
                    Spacer(Modifier.height(16.dp))
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BlurOn, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Flou (Blur)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Slider(
                                value = viewModel.widgetBlur,
                                onValueChange = { viewModel.updateWidgetStyle(viewModel.widgetOpacity, it) },
                                valueRange = 0f..100f,
                                modifier = Modifier.height(24.dp)
                            )
                        }
                        Text("${viewModel.widgetBlur.toInt()}px", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp), textAlign = TextAlign.End)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // NLP Shortcuts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    localContext.getString(R.string.settings_nlp_shortcuts), 
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
                TextButton(onClick = {
                    tempMorning = 9
                    tempNoon = 12
                    tempEvening = 18
                }) {
                    Text(localContext.getString(R.string.settings_default), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(localContext.getString(R.string.settings_nlp_description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(localContext.getString(R.string.settings_morning), tempMorning, Icons.Default.WbSunny),
                    Triple(localContext.getString(R.string.settings_noon), tempNoon, Icons.Default.LightMode),
                    Triple(localContext.getString(R.string.settings_evening), tempEvening, Icons.Default.WbTwilight)
                ).forEachIndexed { index, (label, value, icon) ->
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 8.dp, topEnd = 8.dp, bottomEnd = 24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                Icon(icon, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), letterSpacing = 1.sp)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                            CircleShape
                                        )
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            CircleShape
                                        )
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    BasicTextField(
                                        value = value.toString(),
                                        onValueChange = { newVal ->
                                            val intVal = newVal.toIntOrNull() ?: value
                                            when(index) {
                                                0 -> tempMorning = intVal
                                                1 -> tempNoon = intVal
                                                2 -> tempEvening = intVal
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        decorationBox = { inner ->
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                inner()
                                                Text(localContext.getString(R.string.settings_hour_suffix), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            // Security Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 8.dp, topEnd = 8.dp, bottomEnd = 24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "BIOMÉTRIE", 
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = viewModel.isBiometricEnabled,
                        onCheckedChange = { viewModel.updateSecurity(null, it) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 24.dp, topEnd = 24.dp, bottomEnd = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Vibration, null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "RETOUR HAPTIQUE", 
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = viewModel.isHapticEnabled,
                        onCheckedChange = { viewModel.updateHapticEnabled(it) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            
            Button(
                onClick = { 
                    viewModel.updateNlpTimes(tempMorning, tempNoon, tempEvening)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = CircleShape
            ) {
                Text(localContext.getString(R.string.settings_save), fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Onboarding reset
            Text(
                "EXPÉRIENCE", 
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.padding(bottom = 8.dp)
            )
            OutlinedButton(
                onClick = {
                    viewModel.onboardingCompleted = false
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(localContext.getString(R.string.settings_review_onboarding))
            }
            
            Spacer(modifier = Modifier.height(140.dp))
        }
    }

    if (showAddDatabaseDialog || databaseToEdit != null) {
        val isEditing = databaseToEdit != null
        var name by remember { mutableStateOf(databaseToEdit?.name ?: "") }
        var id by remember { mutableStateOf(databaseToEdit?.id ?: "") }
        var apiKey by remember { mutableStateOf(databaseToEdit?.apiKey ?: "") }
        var showApiKeyLocal by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { 
                showAddDatabaseDialog = false
                databaseToEdit = null
            },
            title = { Text(if (isEditing) localContext.getString(R.string.db_dialog_edit) else localContext.getString(R.string.db_dialog_add), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(6.dp),
            shape = RoundedCornerShape(28.dp),
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(localContext.getString(R.string.db_dialog_name_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )
                    OutlinedTextField(
                        value = id,
                        onValueChange = { id = it },
                        label = { Text(localContext.getString(R.string.db_dialog_id_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isEditing,
                        shape = RoundedCornerShape(16.dp)
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text(localContext.getString(R.string.db_dialog_api_key_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        visualTransformation = if (showApiKeyLocal) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKeyLocal = !showApiKeyLocal }) {
                                Icon(if (showApiKeyLocal) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
                            }
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalId = SettingsManager.extractId(id)
                        
                        if (isEditing) {
                            viewModel.updateDatabase(finalId, name, apiKey)
                        } else {
                            viewModel.addDatabase(name, finalId, apiKey)
                        }
                        showAddDatabaseDialog = false
                        databaseToEdit = null
                    },
                    enabled = name.isNotBlank() && id.isNotBlank() && apiKey.isNotBlank()
                ) {
                    Text(localContext.getString(R.string.settings_validate))
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    showAddDatabaseDialog = false
                    databaseToEdit = null
                }) {
                    Text(localContext.getString(R.string.settings_cancel))
                }
            }
        )
    }

    if (showAddICalDialog || icalToEdit != null) {
        val isEditing = icalToEdit != null
        val originalUrl = remember(icalToEdit) { icalToEdit?.url }
        var name by remember { mutableStateOf(icalToEdit?.name ?: "") }
        var url by remember { mutableStateOf(icalToEdit?.url ?: "") }
        
        // Final Comprehensive Material You Palette
        val materialColors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.error,
            SuccessGreen,
            WarningOrange,
            ActionPurple,
            InfoCyan
        )

        var selectedColor by remember { mutableStateOf(if (isEditing) Color(icalToEdit!!.color) else materialColors.first()) }

        AlertDialog(
            onDismissRequest = { 
                showAddICalDialog = false
                icalToEdit = null
            },
            title = { Text(if (isEditing) localContext.getString(R.string.ical_dialog_edit) else localContext.getString(R.string.ical_dialog_add), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
            containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(6.dp),
            shape = RoundedCornerShape(28.dp),
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(localContext.getString(R.string.ical_dialog_name_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text(localContext.getString(R.string.ical_dialog_url_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )
                    Text(localContext.getString(R.string.ical_dialog_color_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        materialColors.forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(color, CircleShape)
                                    .border(
                                        width = if (selectedColor == color) 3.dp else 1.dp, 
                                        color = if (selectedColor == color) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), 
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = color }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newSource = ICalSource(url.trim(), name.trim(), selectedColor.toArgb())
                        if (isEditing && originalUrl != null) {
                            viewModel.updateICalSource(originalUrl, newSource)
                        } else {
                            viewModel.addICalSource(newSource)
                        }
                        showAddICalDialog = false
                        icalToEdit = null
                    },
                    enabled = name.isNotBlank() && url.isNotBlank()
                ) {
                    Text(localContext.getString(R.string.settings_validate))
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    showAddICalDialog = false
                    icalToEdit = null
                }) {
                    Text(localContext.getString(R.string.settings_cancel))
                }
            }
        )
    }
}

@Composable
fun PropertyDragItem(
    name: String,
    isVisible: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    dragModifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = dragModifier
                    .size(32.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.DragHandle, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            
            Spacer(Modifier.width(16.dp))
            
            Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
            
            Spacer(Modifier.width(12.dp))
            
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyLarge
            )
            
            if (!isVisible) {
                Icon(
                    Icons.Default.VisibilityOff,
                    null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                )
            }
        }
    }
}
