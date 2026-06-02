package com.example.notiontasks.ui.dialogs

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.notiontasks.NotificationHelper
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Segment
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.notiontasks.data.*
import com.example.notiontasks.ui.NotionViewModel
import com.example.notiontasks.ui.components.*
import com.example.notiontasks.ui.theme.CardDarkStandard
import com.example.notiontasks.ui.theme.SurfaceDarkStandard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun TaskFormOverlay(
    title: String,
    task: Task? = null,
    initialTitle: String? = null,
    initialDate: LocalDate? = null,
    viewModel: NotionViewModel,
    onDismiss: () -> Unit,
    onSave: (Map<String, TaskProperty>) -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedContentScope: AnimatedContentScope? = null
) {
    if (sharedTransitionScope != null && animatedContentScope != null && task != null) {
        // Full screen version with Shared Elements
        with(sharedTransitionScope) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .sharedElement(
                        rememberSharedContentState(key = "task_card_${task.id}"),
                        animatedVisibilityScope = animatedContentScope
                    ),
                color = MaterialTheme.colorScheme.surface
            ) {
                TaskFormContent(
                    title = title,
                    task = task,
                    initialTitle = initialTitle,
                    initialDate = initialDate,
                    viewModel = viewModel,
                    onDismiss = onDismiss,
                    onSave = onSave,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedContentScope = animatedContentScope
                )
            }
        }
    } else {
        // Bottom sheet version
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.extraLarge
        ) {
            TaskFormContent(
                title = title,
                task = task,
                initialTitle = initialTitle,
                initialDate = initialDate,
                viewModel = viewModel,
                onDismiss = onDismiss,
                onSave = onSave
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun TaskFormContent(
    title: String,
    task: Task? = null,
    initialTitle: String? = null,
    initialDate: LocalDate? = null,
    focusRequesterOverride: FocusRequester? = null,
    viewModel: NotionViewModel,
    onDismiss: () -> Unit,
    onSave: (Map<String, TaskProperty>) -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedContentScope: AnimatedContentScope? = null
) {
    val focusManager = LocalFocusManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = LocalDensity.current

    // Logique de reconnaissance vocale (sans UI Google)
    var isListening by remember { mutableStateOf(false) }
    var showOfflineHint by remember { mutableStateOf(false) }
    val speechRecognizer = remember { android.speech.SpeechRecognizer.createSpeechRecognizer(context) }
    
    // Animation pour le feedback NLP
    val nlpFeedbackAlpha = remember { Animatable(0f) }
    var lastNlpProp by remember { mutableStateOf<String?>(null) }
    
    // État pour la waveform du micro
    val waveformAnim = remember { Animatable(0f) }
    LaunchedEffect(isListening) {
        if (isListening) {
            while(true) {
                waveformAnim.animateTo(1f, animationSpec = tween(400))
                waveformAnim.animateTo(0.2f, animationSpec = tween(400))
            }
        } else {
            waveformAnim.snapTo(0f)
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    var taskTitle by remember { mutableStateOf(if (task == null) (initialTitle ?: "") else "") }
    
    // Détermination de la propriété de titre (Notion type "title")
    // On cherche d'abord dans les métadonnées, puis dans la tâche, sinon par défaut "Name"
    val titlePropertyName = remember(uiState.databaseMetadata, task) {
        uiState.databaseMetadata?.properties?.entries?.find { it.value.type == "title" }?.key 
            ?: task?.allProperties?.entries?.find { it.value.isTitle }?.key 
            ?: "Name"
    }

    val propertyValues = remember(task, titlePropertyName) { 
        mutableStateMapOf<String, Any?>().apply {
            if (task != null) {
                task.allProperties.forEach { (name, prop) ->
                    if (name != titlePropertyName) {
                        val value: Any? = when(prop.type) {
                            "multi_select" -> prop.multiSelect.map { it.name }
                            "people" -> prop.extraData
                            "checkbox" -> prop.value
                            else -> prop.displayValue
                        }
                        put(name, value)
                    }
                }
                // S'assurer que la propriété de titre est bien renseignée
                put(titlePropertyName, task.title)
            } else {
                put(titlePropertyName, taskTitle)
                if (initialDate != null) {
                    // Pré-remplissage de la date si on est en vue jour
                    val dateStr = initialDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    // On cherche une propriété de type "date" pour y mettre la date initiale
                    uiState.databaseMetadata?.properties?.forEach { (name, meta) ->
                        if (meta.type == "date") {
                            put(name, dateStr)
                        }
                    }
                }
            }
        }
    }

    // Synchronisation de la barre d'ajout rapide avec le champ Titre uniquement en mode création
    LaunchedEffect(taskTitle) {
        if (task == null) {
            propertyValues[titlePropertyName] = taskTitle
        }
    }

    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    val currentTheme = viewModel.appTheme
    val isNotion = false

    // Détermination des propriétés à afficher
    val databaseProps = uiState.databaseMetadata?.properties ?: emptyMap()
    val displayProps = remember(databaseProps, task, titlePropertyName) {
        if (databaseProps.isNotEmpty()) {
            databaseProps.mapValues { it.value.type }
        } else if (task != null) {
            task.allProperties.mapValues { it.value.type }
        } else {
            mapOf(titlePropertyName to "title")
        }
    }

    var lastParsedDate by remember { mutableStateOf<LocalDateTime?>(null) }
    var lastParsedReminder by remember { mutableStateOf<LocalDateTime?>(null) }
    var lastAutoCleanedTitle by remember { mutableStateOf("") }

    // Extraction NLP en temps réel
    LaunchedEffect(taskTitle) {
        if (taskTitle.length > 3) {
            val result = com.example.notiontasks.ui.tryParseDate(
                taskTitle,
                morningTime = viewModel.morningTime,
                noonTime = viewModel.noonTime,
                eveningTime = viewModel.eveningTime
            )
            val parsed = result.mainDate
            val parsedReminder = result.reminderDate
            
            var workingTitle = result.cleanedTitle.replace(Regex("\\b(je|tu|il|elle|on|nous|vous|ils|elles|dois|doit|devons|devez|doivent|vais|vas|va|allons|allez|vont|a|ont)\\b", RegexOption.IGNORE_CASE), "").trim()
            
            val statusPropId = displayProps.entries.find { it.value == "status" || it.value == "select" }?.key

            // 0. Commandes Spéciales (Slash commands)
            val urgentRegex = Regex("/urgent|/prio|/p1", RegexOption.IGNORE_CASE)
            if (urgentRegex.containsMatchIn(workingTitle)) {
                // On cherche une propriété de type statut ou select qui pourrait correspondre à une priorité
                val priorityPropId = displayProps.entries.find { 
                    it.key.lowercase().contains("prio") || it.key.lowercase().contains("urgence") 
                }?.key ?: statusPropId
                
                if (priorityPropId != null) {
                    val availableOptions = if (databaseProps.containsKey(priorityPropId)) {
                        val prop = databaseProps[priorityPropId]
                        (if (prop?.type == "select") prop.select?.options else prop?.status?.options)?.map { it.name } ?: emptyList()
                    } else emptyList()
                    
                    val urgentOption = availableOptions.find { it.contains("Urgent", true) || it.contains("High", true) || it.contains("P1", true) }
                    if (urgentOption != null) {
                        propertyValues[priorityPropId] = urgentOption
                        workingTitle = workingTitle.replace(urgentRegex, "").trim()
                        lastNlpProp = priorityPropId
                    }
                }
            }

            // 1. Reconnaissance des Personnes (Supporte désormais @nom)
            val peoplePropId = displayProps.entries.find { it.value == "people" }?.key
            if (peoplePropId != null) {
                val foundPeople = mutableListOf<String>()
                viewModel.availableUsers.forEach { user ->
                    val name = user.name
                    val id = user.id
                    if (name != null && id != null) {
                        val nameRegex = Regex("(@${Regex.escape(name)})|\\b${Regex.escape(name)}\\b", RegexOption.IGNORE_CASE)
                        if (nameRegex.containsMatchIn(workingTitle)) {
                            foundPeople.add(id)
                            workingTitle = workingTitle.replace(nameRegex, "").trim()
                        }
                    }
                }
                if (foundPeople.isNotEmpty()) {
                    propertyValues[peoplePropId] = foundPeople
                    context.vibrateDevice()
                }
            }
            
            // 2. Reconnaissance des Tags
            val tagsPropId = displayProps.entries.find { it.value == "multi_select" }?.key
            if (tagsPropId != null) {
                val availableTags = databaseProps[tagsPropId]?.multi_select?.options ?: emptyList()
                val foundTags = mutableListOf<String>()
                availableTags.forEach { tag ->
                    val tagRegex = Regex("\\btag\\s+${Regex.escape(tag.name)}\\b|\\b${Regex.escape(tag.name)}\\b", RegexOption.IGNORE_CASE)
                    if (tagRegex.containsMatchIn(workingTitle)) {
                        foundTags.add(tag.name)
                        workingTitle = workingTitle.replace(tagRegex, "").trim()
                    }
                }
                if (foundTags.isNotEmpty()) {
                    propertyValues[tagsPropId] = foundTags
                    context.vibrateDevice()
                }
            }
            
            // 3. Reconnaissance du Statut
            if (statusPropId != null) {
                val availableStatus = if (databaseProps.containsKey(statusPropId)) {
                    val prop = databaseProps[statusPropId]
                    (if (prop?.type == "select") prop.select?.options else prop?.status?.options)?.map { it.name } ?: emptyList()
                } else emptyList()
                
                availableStatus.forEach { status ->
                    val statusRegex = Regex("\\bstatus\\s+${Regex.escape(status)}\\b", RegexOption.IGNORE_CASE)
                    if (statusRegex.containsMatchIn(workingTitle)) {
                        propertyValues[statusPropId] = status
                        workingTitle = workingTitle.replace(statusRegex, "").trim()
                        context.vibrateDevice()
                    }
                }
            }
            
            // 4. Auto-catégorisation intelligente (Heuristique)
            if (tagsPropId != null && (propertyValues[tagsPropId] as? List<*>)?.isEmpty() == true) {
                val availableTags = databaseProps[tagsPropId]?.multi_select?.options ?: emptyList()
                val suggestedTags = mutableListOf<String>()
                
                val lowerTitle = taskTitle.lowercase()
                when {
                    lowerTitle.contains(Regex("acheter|courses|pain|lait|manger")) -> {
                        availableTags.find { it.name.contains(Regex("courses|shopping|personnel", RegexOption.IGNORE_CASE)) }?.let { suggestedTags.add(it.name) }
                    }
                    lowerTitle.contains(Regex("réunion|appel|call|client|rdv|rendez-vous|projet")) -> {
                        availableTags.find { it.name.contains(Regex("travail|work|professionnel", RegexOption.IGNORE_CASE)) }?.let { suggestedTags.add(it.name) }
                    }
                    lowerTitle.contains(Regex("sport|gym|muscu|courir|santé")) -> {
                        availableTags.find { it.name.contains(Regex("santé|health|sport", RegexOption.IGNORE_CASE)) }?.let { suggestedTags.add(it.name) }
                    }
                }
                
                if (suggestedTags.isNotEmpty()) {
                    propertyValues[tagsPropId] = suggestedTags
                    // On ne vibre pas forcément pour une suggestion automatique silencieuse, 
                    // mais on pourrait marquer le champ comme "nouveau"
                    lastNlpProp = tagsPropId
                }
            }

            // Nettoyage final des doubles espaces et ponctuation résiduelle
            val finalTitle = workingTitle.replace(Regex("\\s+"), " ").replace(Regex("^[,\\.\\s]+|[,\\.\\s]+$"), "").trim()

            // Mise à jour du champ Titre dans la liste
            val currentListTitle = propertyValues[titlePropertyName]?.toString() ?: ""
            if (currentListTitle == lastAutoCleanedTitle || currentListTitle.isBlank() || currentListTitle == taskTitle) {
                propertyValues[titlePropertyName] = finalTitle
                lastAutoCleanedTitle = finalTitle
            }

            if (parsed != null) {
                // On compare date + heure pour la date principale
                val isNewDate = lastParsedDate == null || 
                    parsed != lastParsedDate

                if (isNewDate) {
                    lastParsedDate = parsed
                    context.vibrateDevice()
                    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                    val dateStr = parsed.format(formatter)
                                        displayProps.forEach { (name, type) ->
                        if (type == "date" && !name.lowercase().contains("rappel") && !name.lowercase().contains("reminder")) {
                            propertyValues[name] = dateStr
                            lastNlpProp = name
                            scope.launch {
                                nlpFeedbackAlpha.snapTo(1.5f)
                                nlpFeedbackAlpha.animateTo(0f, animationSpec = tween(1500))
                            }
                        }
                    }
                }
            } else if (lastParsedDate != null) {
                // Effacer si le NLP ne détecte plus de date principale (ex: converti en rappel seul)
                lastParsedDate = null
                displayProps.forEach { (name, type) ->
                    if (type == "date" && !name.lowercase().contains("rappel") && !name.lowercase().contains("reminder")) {
                        propertyValues[name] = ""
                    }
                }
            }

            if (parsedReminder != null) {
                val isNewReminder = lastParsedReminder == null || 
                    parsedReminder != lastParsedReminder

                if (isNewReminder) {
                    lastParsedReminder = parsedReminder
                    context.vibrateDevice()
                    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                    val reminderStr = parsedReminder.format(formatter)
                    
                    displayProps.forEach { (name, type) ->
                        val lowerName = name.lowercase()
                        if (lowerName.contains("rappel") || lowerName.contains("reminder")) {
                            propertyValues[name] = reminderStr
                            lastNlpProp = name
                            scope.launch {
                                nlpFeedbackAlpha.snapTo(1.5f)
                                nlpFeedbackAlpha.animateTo(0f, animationSpec = tween(1500))
                            }
                        }
                    }
                }
            } else if (lastParsedReminder != null) {
                lastParsedReminder = null
                displayProps.forEach { (name, type) ->
                    if (name.lowercase().contains("rappel") || name.lowercase().contains("reminder")) {
                        propertyValues[name] = ""
                    }
                }
            }
        }
    }

    // Déclenchement d'un refresh si les métadonnées sont absentes (cas de l'ajout en mode "Toutes les bases")
    LaunchedEffect(uiState.databaseMetadata) {
        if (uiState.databaseMetadata == null && viewModel.databases.isNotEmpty()) {
            viewModel.refresh()
        }
    }

    // Validation
    val currentListTitle = propertyValues[titlePropertyName]?.toString() ?: ""
    val isTitleValid = taskTitle.isNotBlank() || currentListTitle.isNotBlank()
    val invalidDateFields = remember(propertyValues, displayProps) {
        displayProps.filter { (name, type) ->
            val value = propertyValues[name]
            if (type == "date" && value != null && value.toString().isNotBlank()) {
                val dateStr = value.toString()
                // On essaie de parser pour vérifier la validité, mais on est souple
                try {
                    if (dateStr.contains("T")) {
                        OffsetDateTime.parse(dateStr)
                    } else if (dateStr.contains(" ")) {
                        val datePart = dateStr.split(" ")[0]
                        LocalDate.parse(datePart)
                    } else {
                        LocalDate.parse(dateStr)
                    }
                    false 
                } catch (e: Exception) {
                    true 
                }
            } else {
                false
            }
        }.keys
    }
    val isFormValid = isTitleValid && invalidDateFields.isEmpty()

    val androidContext = androidx.compose.ui.platform.LocalContext.current

    val handleSave = {
        if (!isSaving) {
            val listTitle = propertyValues[titlePropertyName]?.toString()
            val finalTitle = if (!listTitle.isNullOrBlank()) listTitle else taskTitle
            
            if (finalTitle.isNotBlank()) {
                isSaving = true
                context.vibrateDevice()
                
                val props = mutableMapOf<String, TaskProperty>()
                
                // Propriété Titre
                props[titlePropertyName] = TaskProperty(
                    name = titlePropertyName,
                    type = "title",
                    valueJson = finalTitle.toJsonElement(),
                    isTitle = true
                )
                
                // Autres propriétés
                propertyValues.forEach { (name, value) ->
                    if (name != titlePropertyName) {
                        val type = displayProps[name] ?: "rich_text"
                        props[name] = TaskProperty(
                            name = name,
                            type = type,
                            valueJson = value.toJsonElement(),
                            extraDataJson = if (value is List<*>) value.toJsonElement() else JsonNull
                        )
                    }
                }

                // Planification des notifications de rappel
                val reminderPropName = displayProps.entries.find { it.value == "date" && (it.key.lowercase().contains("rappel") || it.key.lowercase().contains("reminder")) }?.key
                val reminderValue = propertyValues[reminderPropName]?.toString()
                
                if (!reminderValue.isNullOrBlank()) {
                    try {
                        val dt = if (reminderValue.contains("T")) {
                            OffsetDateTime.parse(reminderValue).toLocalDateTime()
                        } else if (reminderValue.contains(" ")) {
                            val parts = reminderValue.split(" ")
                            LocalDate.parse(parts[0]).atTime(LocalTime.parse(parts[1]))
                        } else {
                            LocalDate.parse(reminderValue).atStartOfDay()
                        }
                        
                        val timeInMillis = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        if (timeInMillis > System.currentTimeMillis()) {
                            NotificationHelper.scheduleReminder(
                                androidContext,
                                finalTitle.hashCode(),
                                "Rappel : $finalTitle",
                                "Il est l'heure de s'occuper de votre tâche !",
                                timeInMillis
                            )
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                onSave(props)
            } else {
                isSaving = false
            }
        }
    }

    // Gestion de la permission de notification (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 1. Remove Dialog and just return the layout.
    // Since this is used in NavGraph.kt via composable<Route>, it already has a surface.

    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { isGranted -> }

    val startSpeechRecognition = {
        val permissionCheck = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.RECORD_AUDIO
        )
        
        if (permissionCheck != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        } else {
            context.vibrateDevice()
            if (isListening) {
                speechRecognizer.stopListening()
                isListening = false
            } else {
                val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }

                speechRecognizer.setRecognitionListener(object : android.speech.RecognitionListener {
                    override fun onReadyForSpeech(params: android.os.Bundle?) { 
                        isListening = true
                        showOfflineHint = false 
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() { isListening = false }
                    override fun onError(error: Int) {
                        isListening = false
                        if (error == android.speech.SpeechRecognizer.ERROR_NETWORK || error == android.speech.SpeechRecognizer.ERROR_SERVER) {
                            showOfflineHint = true
                        }
                    }
                    override fun onResults(results: android.os.Bundle?) {
                        val matches = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            taskTitle = matches[0]
                            context.vibrateDevice()
                        }
                        isListening = false
                    }
                    override fun onPartialResults(partialResults: android.os.Bundle?) {
                        val matches = partialResults?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            taskTitle = matches[0]
                        }
                    }
                    override fun onEvent(p0: Int, p1: android.os.Bundle?) {}
                })
                speechRecognizer.startListening(intent)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { speechRecognizer.destroy() }
    }

    val colorScheme = MaterialTheme.colorScheme
    val isKeyboardVisible = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp
    val barThemeColor = MaterialTheme.colorScheme.primary
    val pillColor = MaterialTheme.colorScheme.surfaceContainer
    
    // Helper pour formater les dates en langage naturel
    val formatNaturalDate = { dateStr: String?, isReminder: Boolean ->
        if (dateStr.isNullOrBlank()) "..." 
        else {
            try {
                val dt = if (dateStr.contains("T")) {
                    OffsetDateTime.parse(dateStr).toLocalDateTime()
                } else if (dateStr.contains(" ")) {
                    val parts = dateStr.split(" ")
                    LocalDate.parse(parts[0]).atTime(LocalTime.parse(parts[1]))
                } else {
                    LocalDate.parse(dateStr).atStartOfDay()
                }
                
                val now = LocalDate.now()
                val targetDate = dt.toLocalDate()

                // Logique spéciale pour le rappel "le jour-même"
                val datePropName = displayProps.entries.find { it.value == "date" && !it.key.lowercase().contains("rappel") && !it.key.lowercase().contains("reminder") }?.key
                val mainDateValue = propertyValues[datePropName]?.toString()
                val isSameDayAsMain = if (isReminder && !mainDateValue.isNullOrBlank()) {
                    try {
                        val mainDt = if (mainDateValue.contains("T")) OffsetDateTime.parse(mainDateValue).toLocalDate()
                                     else if (mainDateValue.contains(" ")) LocalDate.parse(mainDateValue.split(" ")[0])
                                     else LocalDate.parse(mainDateValue)
                        targetDate.isEqual(mainDt)
                    } catch(e: Exception) { false }
                } else false

                if (isReminder && isSameDayAsMain) {
                    dt.format(DateTimeFormatter.ofPattern("HH:mm"))
                } else {
                    val prefix = when {
                        targetDate.isEqual(now) -> "aujourd'hui"
                        targetDate.isEqual(now.plusDays(1)) -> "demain"
                        else -> dt.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
                    }
                    
                    if (dt.hour != 0 || dt.minute != 0) {
                        val timeStr = dt.format(DateTimeFormatter.ofPattern("HH:mm"))
                        "$prefix à $timeStr"
                    } else {
                        prefix
                    }
                }
            } catch (e: Exception) {
                dateStr
            }
        }
    }

    // États pour les sélecteurs invoqués depuis les chips
    var showDatePickerFor by remember { mutableStateOf<String?>(null) }
    var showPeoplePickerFor by remember { mutableStateOf<String?>(null) }
    var showTagsPickerFor by remember { mutableStateOf<String?>(null) }
    var showStatusPickerFor by remember { mutableStateOf<String?>(null) }
    var showPropertyMenu by remember { mutableStateOf(false) }
    var showDatabasePicker by remember { mutableStateOf(false) }

    val focusRequester = focusRequesterOverride ?: remember { FocusRequester() }
    
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm && task != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Supprimer la tâche", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("Voulez-vous vraiment supprimer cette tâche ?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTask(task.id)
                        onDismiss()
                        showDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Annuler") }
            },
            shape = MaterialTheme.shapes.extraLarge
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (isNotion) SurfaceDarkStandard else MaterialTheme.colorScheme.surface
    ) {
        // Dialogue de sélection de base de données
        if (showDatabasePicker) {
            Dialog(onDismissRequest = { showDatabasePicker = false }) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.padding(16.dp).fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("CHOISIR LA DESTINATION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(16.dp))
                        LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                            items(viewModel.databases) { db ->
                                val isSelected = uiState.databaseMetadata?.id == db.id
                                Surface(
                                    onClick = { 
                                        viewModel.selectDatabase(db.id)
                                        showDatabasePicker = false 
                                    },
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Text(
                                        db.name,
                                        modifier = Modifier.padding(12.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dialogues flottants pour les sélecteurs
        if (showDatePickerFor != null) {
            val name = showDatePickerFor!!
            Dialog(onDismissRequest = { showDatePickerFor = null }) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(name.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(16.dp))
                        DateInput(
                            value = propertyValues[name]?.toString() ?: "",
                            onChanged = { 
                                propertyValues[name] = it
                            },
                            isNotion = isNotion,
                            isError = name in invalidDateFields
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { propertyValues[name] = ""; showDatePickerFor = null }) {
                                Text("VIDER")
                            }
                            Spacer(Modifier.width(12.dp))
                            Button(onClick = { showDatePickerFor = null }) {
                                Text("OK")
                            }
                        }
                    }
                }
            }
        }

        if (showPeoplePickerFor != null) {
            val name = showPeoplePickerFor!!
            Dialog(onDismissRequest = { showPeoplePickerFor = null }) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isNotion) CardDarkStandard else MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("ASSIGNER À", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(16.dp))
                        PeopleInput(
                            selectedIds = (propertyValues[name] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                            availableUsers = viewModel.availableUsers,
                            onChanged = { propertyValues[name] = it },
                            isNotion = isNotion
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            StyledButton(text = "VIDER", onClick = { propertyValues[name] = emptyList<String>(); showPeoplePickerFor = null }, isSecondary = true)
                            Spacer(Modifier.width(12.dp))
                            StyledButton(text = "OK", onClick = { showPeoplePickerFor = null })
                        }
                    }
                }
            }
        }

        if (showTagsPickerFor != null) {
            val name = showTagsPickerFor!!
            Dialog(onDismissRequest = { showTagsPickerFor = null }) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isNotion) CardDarkStandard else MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("TAGS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(16.dp))
                        MultiSelectInput(
                            selected = (propertyValues[name] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                            options = databaseProps[name]?.multi_select?.options ?: emptyList(),
                            onChanged = { propertyValues[name] = it },
                            isNotion = isNotion
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            StyledButton(text = "VIDER", onClick = { propertyValues[name] = emptyList<String>(); showTagsPickerFor = null }, isSecondary = true)
                            Spacer(Modifier.width(12.dp))
                            StyledButton(text = "OK", onClick = { showTagsPickerFor = null })
                        }
                    }
                }
            }
        }

        if (showStatusPickerFor != null) {
            val name = showStatusPickerFor!!
            Dialog(onDismissRequest = { showStatusPickerFor = null }) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isNotion) CardDarkStandard else MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("STATUT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(16.dp))
                        val options = if (databaseProps.containsKey(name)) {
                            val prop = databaseProps[name]
                            (if (prop?.type == "select") prop.select?.options else prop?.status?.options)?.map { it.name } ?: emptyList()
                        } else emptyList()
                        
                        SelectInput(
                            selected = propertyValues[name] as? String,
                            options = options,
                            onChanged = { propertyValues[name] = it }
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            StyledButton(text = "VIDER", onClick = { propertyValues[name] = null; showStatusPickerFor = null }, isSecondary = true)
                            Spacer(Modifier.width(12.dp))
                            StyledButton(text = "OK", onClick = { showStatusPickerFor = null })
                        }
                    }
                }
            }
        }

        Scaffold(
            containerColor = if (isNotion) SurfaceDarkStandard else MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (!isKeyboardVisible) {
                    TopAppBar(
                        modifier = Modifier.statusBarsPadding(),
                        title = { 
                            Text(
                                title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Fermer", tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        actions = {
                            if (task != null) {
                                IconButton(onClick = { showDeleteConfirm = true }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Supprimer",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding())
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 140.dp)
                ) {
                    // Interface "Texte à trous" minimaliste
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                        Surface(
                                onClick = { 
                                    context.vibrateDevice()
                                    showDatabasePicker = true 
                                },
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.padding(bottom = 24.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        (uiState.databaseMetadata?.title?.firstOrNull()?.plainText ?: "Toutes les bases").uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                                }
                            }

                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                maxItemsInEachRow = Int.MAX_VALUE
                            ) {
                                val textStyle = MaterialTheme.typography.headlineSmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 38.sp
                                )
                                
                                val currentTitle = propertyValues[titlePropertyName]?.toString() ?: taskTitle
                                
                                // Extraction des IDs pour identifier les propriétés déjà affichées dans la phrase
                                val datePropName = displayProps.entries.find { it.value == "date" && !it.key.lowercase().contains("rappel") && !it.key.lowercase().contains("reminder") }?.key
                                val reminderPropName = displayProps.entries.find { it.value == "date" && (it.key.lowercase().contains("rappel") || it.key.lowercase().contains("reminder")) }?.key
                                val peoplePropName = displayProps.entries.find { it.value == "people" }?.key
                                val tagsPropName = displayProps.entries.find { it.value == "multi_select" }?.key
                                
                                val selectedPeople = (propertyValues[peoplePropName] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                                val peopleNames = selectedPeople.mapNotNull { id -> 
                                    viewModel.availableUsers.find { it.id == id }?.name 
                                }

                                val dateValue = propertyValues[datePropName]?.toString()
                                val reminderValue = propertyValues[reminderPropName]?.toString()
                                val selectedTags = (propertyValues[tagsPropName] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                                val statusPropName = displayProps.entries.find { it.value == "status" || it.value == "select" }?.key
                                val statusValue = propertyValues[statusPropName]?.toString()

                                if (peopleNames.isNotEmpty()) {
                                    Text("Pour ", style = textStyle, modifier = Modifier.padding(vertical = 10.dp))
                                    SentenceChips(
                                        text = peopleNames.joinToString(", "),
                                        isActive = true,
                                        onClick = { 
                                            context.vibrateDevice()
                                            showPeoplePickerFor = peoplePropName 
                                        },
                                        color = getPropertyColor(peoplePropName ?: "", "people", colorScheme),
                                        textStyle = textStyle,
                                        suffix = " :",
                                        isPulsing = lastNlpProp == peoplePropName,
                                        pulseAlpha = nlpFeedbackAlpha.value
                                    )
                                    Text(" ", style = textStyle, modifier = Modifier.padding(vertical = 10.dp))
                                } else {
                                    Text("Je note : ", style = textStyle, modifier = Modifier.padding(vertical = 10.dp))
                                }
                                
                                val placeholders = remember {
                                    listOf(
                                        "quelque chose de nouveau",
                                        "Quelle est la prochaine mission ?",
                                        "Nouvelle chose à faire, je t'écoute",
                                        "Qu'est-ce qu'on planifie aujourd'hui ?",
                                        "Une idée à noter ?",
                                        "On ajoute quoi à la liste ?"
                                    )
                                }
                                val randomPlaceholder = remember { placeholders.random() }
                                val titleText = currentTitle.ifBlank { randomPlaceholder }
                                
                                if (sharedTransitionScope != null && animatedContentScope != null && task != null) {
                                    with(sharedTransitionScope) {
                                        Box(modifier = Modifier.sharedElement(
                                            rememberSharedContentState(key = "task_title_${task.id}"),
                                            animatedVisibilityScope = animatedContentScope
                                        )) {
                                            SentenceChips(
                                                text = titleText,
                                                isActive = currentTitle.isNotBlank(),
                                                onClick = { 
                                                    context.vibrateDevice()
                                                    taskTitle = currentTitle
                                                    focusRequester.requestFocus()
                                                },
                                                color = MaterialTheme.colorScheme.primary,
                                                textStyle = textStyle,
                                                suffix = if (dateValue.isNullOrBlank() && currentTitle.isNotBlank()) "." else "",
                                                isPulsing = lastNlpProp == titlePropertyName,
                                                pulseAlpha = nlpFeedbackAlpha.value,
                                                splitByWords = false
                                            )
                                        }
                                    }
                                } else {
                                    SentenceChips(
                                        text = titleText,
                                        isActive = currentTitle.isNotBlank(),
                                        onClick = { 
                                            context.vibrateDevice()
                                            taskTitle = currentTitle
                                            focusRequester.requestFocus()
                                        },
                                        color = MaterialTheme.colorScheme.primary,
                                        textStyle = textStyle,
                                        suffix = if (dateValue.isNullOrBlank() && currentTitle.isNotBlank()) "." else "",
                                        isPulsing = lastNlpProp == titlePropertyName,
                                        pulseAlpha = nlpFeedbackAlpha.value,
                                        splitByWords = false
                                    )
                                }

                                if (!dateValue.isNullOrBlank()) {
                                    val formattedDate = formatNaturalDate(dateValue, false)
                                    val datePrefix = if (formattedDate.startsWith("aujourd'hui") || formattedDate.startsWith("demain")) " d'ici " else " d'ici le "
                                    
                                    Text(datePrefix, style = textStyle, modifier = Modifier.padding(vertical = 10.dp))
                                    SentenceChips(
                                        text = formattedDate,
                                        isActive = true,
                                        onClick = { 
                                            context.vibrateDevice()
                                            showDatePickerFor = datePropName 
                                        },
                                        color = getPropertyColor(datePropName ?: "", "date", colorScheme),
                                        textStyle = textStyle,
                                        suffix = ".",
                                        isPulsing = lastNlpProp == datePropName,
                                        pulseAlpha = nlpFeedbackAlpha.value
                                    )
                                }

                                if (!reminderValue.isNullOrBlank()) {
                                    val formattedReminder = formatNaturalDate(reminderValue, true)
                                    val isTimeOnly = !formattedReminder.contains(" ") && formattedReminder.contains(":")
                                    val reminderPrefix = when {
                                        isTimeOnly -> " Je vous le rappellerai à "
                                        formattedReminder.startsWith("aujourd'hui") || formattedReminder.startsWith("demain") -> " Je vous le rappellerai "
                                        else -> " Je vous le rappellerai le "
                                    }
                                    
                                    Text(reminderPrefix, style = textStyle, modifier = Modifier.padding(vertical = 10.dp))
                                    SentenceChips(
                                        text = formattedReminder,
                                        isActive = true,
                                        onClick = { 
                                            context.vibrateDevice()
                                            showDatePickerFor = reminderPropName 
                                        },
                                        color = getPropertyColor(reminderPropName ?: "", "date", colorScheme),
                                        textStyle = textStyle,
                                        suffix = ".",
                                        isPulsing = lastNlpProp == reminderPropName,
                                        pulseAlpha = nlpFeedbackAlpha.value
                                    )
                                }

                                if (selectedTags.isNotEmpty()) {
                                    Text(" ", style = textStyle, modifier = Modifier.padding(vertical = 10.dp))
                                    val tagsText = selectedTags.joinToString(", ")
                                    val tagsSuffix = if (!statusValue.isNullOrBlank()) ")." else ")"
                                    SentenceChips(
                                        text = tagsText,
                                        isActive = true,
                                        prefix = "(",
                                        suffix = tagsSuffix,
                                        onClick = { 
                                            context.vibrateDevice()
                                            showTagsPickerFor = tagsPropName 
                                        },
                                        color = getPropertyColor(tagsPropName ?: "", "multi_select", colorScheme),
                                        textStyle = textStyle
                                    )
                                }

                                if (!statusValue.isNullOrBlank()) {
                                    Text(" État actuel : ", style = textStyle, modifier = Modifier.padding(vertical = 10.dp))
                                    SentenceChips(
                                        text = statusValue,
                                        isActive = true,
                                        onClick = { 
                                            context.vibrateDevice()
                                            showStatusPickerFor = statusPropName 
                                        },
                                        color = getPropertyColor(statusPropName ?: "", "status", colorScheme),
                                        textStyle = textStyle
                                    )
                                }
                            }
                        }
                    }
                }

                // Barre de saisie style Messages (Minimaliste)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. Auto-complétion dynamique
                    val suggestions = listOf("Demain", "Lundi", "Urgent", "Moi", "Aujourd'hui")
                    val filteredSuggestions = if (taskTitle.isNotBlank()) {
                        suggestions.filter { 
                            it.startsWith(taskTitle, ignoreCase = true) && 
                            !it.equals(taskTitle, ignoreCase = true) 
                        }
                    } else emptyList()

                    if (isKeyboardVisible && filteredSuggestions.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filteredSuggestions.forEach { sug ->
                                Surface(
                                    onClick = { taskTitle = sug },
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                                ) {
                                    Text(
                                        sug, 
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            // Plus Button (Menu des propriétés)
                            Box {
                                IconButton(
                                    onClick = { 
                                        context.vibrateDevice()
                                        showPropertyMenu = true 
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Ajouter un champ", tint = MaterialTheme.colorScheme.onSurface)
                                }
                                
                                DropdownMenu(
                                    expanded = showPropertyMenu,
                                    onDismissRequest = { showPropertyMenu = false },
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f), MaterialTheme.shapes.medium)
                                        .padding(vertical = 8.dp)
                                ) {
                                    // On affiche ici tous les champs disponibles (sauf titre et cases à cocher de statut/done)
                                    displayProps.keys.filter { name ->
                                        val type = displayProps[name]
                                        name != titlePropertyName && 
                                        !(type == "checkbox" && (name.equals("Done", ignoreCase = true) || name.equals("Terminé", ignoreCase = true)))
                                    }.forEach { name ->
                                        val type = displayProps[name] ?: "rich_text"
                                        val propColor = getPropertyColor(name, type, colorScheme)
                                        
                                        Surface(
                                            onClick = {
                                                context.vibrateDevice()
                                                showPropertyMenu = false
                                                when(type) {
                                                    "date" -> showDatePickerFor = name
                                                    "people" -> showPeoplePickerFor = name
                                                    "multi_select" -> showTagsPickerFor = name
                                                    "status", "select" -> showStatusPickerFor = name
                                                    else -> { /* Autres champs si besoin */ }
                                                }
                                            },
                                            color = propColor.copy(alpha = 0.1f),
                                            shape = MaterialTheme.shapes.small,
                                            border = BorderStroke(1.dp, propColor.copy(alpha = 0.2f)),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).widthIn(min = 180.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(getPropertyIcon(type), contentDescription = null, modifier = Modifier.size(16.dp), tint = propColor)
                                                Spacer(Modifier.width(12.dp))
                                                Text(name.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            // Input Field
                            TextField(
                                value = taskTitle,
                                onValueChange = { taskTitle = it },
                                placeholder = { Text("Tapez ici...", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)) },
                                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    cursorColor = MaterialTheme.colorScheme.primary
                                ),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { handleSave() })
                            )

                            // Dynamic Button (Mic or Send)
                            val showSendButton = taskTitle.isNotBlank()
                            
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(end = 4.dp)) {
                                if (showSendButton) {
                                    IconButton(
                                        onClick = { handleSave() },
                                        enabled = isFormValid && !isSaving,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        if (isSaving) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                                        } else {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Send,
                                                contentDescription = "Enregistrer",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                } else {
                                    IconButton(
                                        onClick = startSpeechRecognition,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isListening) {
                                                // 5. Waveform animée
                                                androidx.compose.foundation.Canvas(modifier = Modifier.size(30.dp)) {
                                                    val bars = 5
                                                    val spacingPx = 4.dp.toPx()
                                                    val barWidthPx = 3.dp.toPx()
                                                    val totalWidthPx = bars * barWidthPx + (bars - 1) * spacingPx
                                                    val startXPx = (size.width - totalWidthPx) / 2
                                                    val colorError = colorScheme.error
                                                    
                                                    for (i in 0 until bars) {
                                                        val variation = Math.sin(waveformAnim.value * 2 * Math.PI + i).toFloat()
                                                        val heightPx = size.height * (0.3f + 0.6f * Math.abs(variation))
                                                        drawRoundRect(
                                                            color = colorError,
                                                            topLeft = Offset(startXPx + i * (barWidthPx + spacingPx), (size.height - heightPx) / 2),
                                                            size = Size(barWidthPx, heightPx),
                                                            cornerRadius = CornerRadius(2.dp.toPx())
                                                        )
                                                    }
                                                }
                                            } else {
                                                Icon(
                                                    Icons.Default.Mic,
                                                    contentDescription = "Dictée",
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SentenceChips(
    text: String,
    isActive: Boolean,
    color: Color,
    prefix: String = "",
    suffix: String = "",
    textStyle: TextStyle,
    isPulsing: Boolean = false,
    pulseAlpha: Float = 0f,
    splitByWords: Boolean = true,
    onClick: () -> Unit
) {
    val segments = if (splitByWords) text.split(Regex("\\s+")).filter { it.isNotEmpty() } else listOf(text)
    
    segments.forEachIndexed { index, segment ->
        val isFirst = index == 0
        val isLast = index == segments.size - 1
        
        Surface(
            onClick = onClick,
            color = Color.Transparent, 
            modifier = Modifier
                .padding(vertical = 2.dp)
                .drawBehind {
                    val bw = 1.dp.toPx()
                    val baseAlpha = if (isActive) 0.4f else 0.1f
                    val pulseEffect = if (isPulsing) pulseAlpha else 0f
                    
                    val bc = color.copy(alpha = (baseAlpha + pulseEffect).coerceAtMost(1f))
                    val bgColor = color.copy(alpha = (0.05f + (pulseEffect * 0.2f)).coerceAtMost(0.4f))
                    
                    val r = 8.dp.toPx()
                    val widthPx = size.width
                    val heightPx = size.height
                    
                    // 1. Fond (toujours un polygone fermé pour le remplissage)
                    val fillPath = Path().apply {
                        if (isFirst && isLast) {
                            addRoundRect(RoundRect(Rect(0f, 0f, widthPx, heightPx), CornerRadius(r)))
                        } else if (isFirst) {
                            moveTo(widthPx, 0f)
                            lineTo(r, 0f)
                            arcTo(Rect(0f, 0f, r * 2, r * 2), 270f, -90f, false)
                            lineTo(0f, heightPx - r)
                            arcTo(Rect(0f, heightPx - r * 2, r * 2, heightPx), 180f, -90f, false)
                            lineTo(widthPx, heightPx)
                            close()
                        } else if (isLast) {
                            moveTo(0f, 0f)
                            lineTo(widthPx - r, 0f)
                            arcTo(Rect(widthPx - r * 2, 0f, widthPx, r * 2), 270f, 90f, false)
                            lineTo(widthPx, heightPx - r)
                            arcTo(Rect(widthPx - r * 2, heightPx - r * 2, widthPx, heightPx), 0f, 90f, false)
                            lineTo(0f, heightPx)
                            close()
                        } else {
                            addRect(Rect(0f, 0f, widthPx, heightPx))
                        }
                    }
                    drawPath(fillPath, bgColor)
                    
                    // 2. Bordure (tracé ouvert pour éviter les lignes verticales internes)
                    val strokePath = Path().apply {
                        if (isFirst && isLast) {
                            addRoundRect(RoundRect(Rect(0f, 0f, widthPx, heightPx), CornerRadius(r)))
                        } else if (isFirst) {
                            moveTo(widthPx, 0f)
                            lineTo(r, 0f)
                            arcTo(Rect(0f, 0f, r * 2, r * 2), 270f, -90f, false)
                            lineTo(0f, heightPx - r)
                            arcTo(Rect(0f, heightPx - r * 2, r * 2, heightPx), 180f, -90f, false)
                            lineTo(widthPx, heightPx)
                        } else if (isLast) {
                            moveTo(0f, 0f)
                            lineTo(widthPx - r, 0f)
                            arcTo(Rect(widthPx - r * 2, 0f, widthPx, r * 2), 270f, 90f, false)
                            lineTo(widthPx, heightPx - r)
                            arcTo(Rect(widthPx - r * 2, heightPx - r * 2, widthPx, heightPx), 0f, 90f, false)
                            lineTo(0f, heightPx)
                        } else {
                            moveTo(0f, 0f)
                            lineTo(widthPx, 0f)
                            moveTo(0f, heightPx)
                            lineTo(widthPx, heightPx)
                        }
                    }
                    drawPath(strokePath, bc, style = Stroke(bw + pulseEffect * 2f))
                }
        ) {
            val content = buildString {
                if (isFirst) append(prefix)
                append(segment)
                if (isLast) append(suffix)
            }
            Text(
                text = content,
                modifier = Modifier.padding(
                    start = if (isFirst) 14.dp else 10.dp,
                    end = if (isLast) 14.dp else 10.dp,
                    top = 4.dp,
                    bottom = 4.dp
                ),
                style = textStyle.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) color else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                )
            )
        }
    }
}

fun getPropertyColor(name: String, type: String, colorScheme: ColorScheme): Color {
    val lowerName = name.lowercase()
    return when {
        type == "people" -> colorScheme.secondary
        type == "date" && (lowerName.contains("rappel") || lowerName.contains("reminder")) -> colorScheme.tertiary
        type == "date" -> colorScheme.primary
        type == "multi_select" -> colorScheme.secondary
        type == "status" || type == "select" -> colorScheme.primary
        else -> colorScheme.primary
    }
}

fun getPropertyIcon(type: String): ImageVector {
    return when (type) {
        "date" -> Icons.Default.CalendarToday
        "people" -> Icons.Default.People
        "select", "status" -> Icons.AutoMirrored.Filled.Segment
        "multi_select" -> Icons.Default.LocalOffer
        "checkbox" -> Icons.Default.CheckCircleOutline
        "url" -> Icons.Default.Link
        "email" -> Icons.Default.Email
        "phone_number" -> Icons.Default.Phone
        "number" -> Icons.Default.Numbers
        else -> Icons.AutoMirrored.Filled.Notes
    }
}

@Composable
fun StyledButton(
    text: String,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.primary,
    isSecondary: Boolean = false
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val finalColor = if (isSecondary) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f) else color
    Surface(
        onClick = {
            context.vibrateDevice()
            onClick()
        },
        color = finalColor.copy(alpha = 0.1f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, finalColor.copy(alpha = 0.2f)),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                color = finalColor
            )
        )
    }
}
