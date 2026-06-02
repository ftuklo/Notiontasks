package com.example.notiontasks.ui.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import com.example.notiontasks.ui.components.vibrateDevice
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.notiontasks.data.AppTheme
import com.example.notiontasks.data.Task
import com.example.notiontasks.data.TaskProperty

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun TaskItem(
    task: Task,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    propertyOrder: List<String>,
    hiddenProperties: Set<String>,
    theme: AppTheme,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    isFirst: Boolean = true,
    isShort: Boolean = false,
    highlightQuery: String? = null
) {
    val context = LocalContext.current
    val expressiveShape = RoundedCornerShape(
        topStart = 28.dp, 
        bottomStart = 8.dp, 
        topEnd = 8.dp, 
        bottomEnd = 28.dp
    )
    val cardShape = shape ?: expressiveShape
    
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            when (it) {
                SwipeToDismissBoxValue.EndToStart -> {
                    context.vibrateDevice()
                    onDelete()
                    false 
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    context.vibrateDevice()
                    onToggle()
                    false 
                }
                else -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier
            .clip(cardShape)
            .semantics {
                // Add custom actions for accessibility (TalkBack menu)
                customActions = listOf(
                    CustomAccessibilityAction(if (task.isCompleted) "Marquer comme à faire" else "Marquer comme terminé") {
                        onToggle()
                        true
                    },
                    CustomAccessibilityAction("Supprimer") {
                        onDelete()
                        true
                    }
                )
            },
        backgroundContent = {
            val colorScheme = MaterialTheme.colorScheme
            val (color, contentColor) = when (dismissState.targetValue) {
                SwipeToDismissBoxValue.EndToStart -> colorScheme.error.copy(alpha = 0.8f) to colorScheme.onError
                SwipeToDismissBoxValue.StartToEnd -> colorScheme.primary.copy(alpha = 0.8f) to colorScheme.onPrimary
                else -> Color.Transparent to colorScheme.onSurface
            }
            val alignment = when (dismissState.targetValue) {
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.Center
            }
            val icon = when (dismissState.targetValue) {
                SwipeToDismissBoxValue.EndToStart -> Icons.Default.Delete
                SwipeToDismissBoxValue.StartToEnd -> if (task.isCompleted) Icons.Default.RadioButtonUnchecked else Icons.Default.CheckCircle
                else -> null
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color, cardShape)
                    .padding(horizontal = 16.dp),
                contentAlignment = alignment
            ) {
                icon?.let { Icon(it, contentDescription = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) "Supprimer" else "Basculer l'état", tint = contentColor) }
            }
        }
    ) {
        with(sharedTransitionScope) {
            Card(
                onClick = {
                    context.vibrateDevice()
                    onClick()
                },
                modifier = Modifier
                    .fillMaxSize()
                    .sharedElement(
                        rememberSharedContentState(key = "task_card_${task.id}"),
                        animatedVisibilityScope = animatedContentScope
                    )
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = buildString {
                            append(if (task.isCompleted) "Tâche terminée: " else "Tâche à faire: ")
                            append(task.title)
                            val otherProps = task.allProperties.entries
                                .filter { it.key != "Name" && it.value.displayValue.isNotBlank() }
                                .joinToString { "${it.key}: ${it.value.displayValue}" }
                            if (otherProps.isNotEmpty()) {
                                append(", ")
                                append(otherProps)
                            }
                        }
                    },
                shape = cardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = if (isFirst) (if (isShort) 4.dp else 12.dp) else 8.dp)
                        .heightIn(
                            min = if (isFirst) (if (isShort) 32.dp else 48.dp) else 32.dp,
                            max = 120.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isFirst) {
                        Checkbox(
                            checked = task.isCompleted,
                            onCheckedChange = { 
                                context.vibrateDevice()
                                onToggle() 
                            },
                            modifier = (if (isShort) Modifier.scale(0.8f) else Modifier)
                                .clearAndSetSemantics { }, // Semantics are handled by the Card
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                uncheckedColor = MaterialTheme.colorScheme.outline
                            )
                        )
                        Spacer(modifier = Modifier.width(if (isShort) 4.dp else 8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val highlightBgColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                            val highlightTextColor = MaterialTheme.colorScheme.primary
                            
                            val titleText = remember(task.title, highlightQuery, highlightBgColor, highlightTextColor) {
                                if (highlightQuery.isNullOrBlank()) {
                                    buildAnnotatedString { append(task.title) }
                                } else {
                                    buildAnnotatedString {
                                        val text = task.title
                                        val startIndex = text.indexOf(highlightQuery, ignoreCase = true)
                                        if (startIndex >= 0) {
                                            append(text.substring(0, startIndex))
                                            withStyle(style = SpanStyle(
                                                background = highlightBgColor,
                                                fontWeight = FontWeight.Bold,
                                                color = highlightTextColor
                                            )) {
                                                append(text.substring(startIndex, startIndex + highlightQuery.length))
                                            }
                                            append(text.substring(startIndex + highlightQuery.length))
                                        } else {
                                            append(text)
                                        }
                                    }
                                }
                            }

                            Text(
                                text = titleText,
                                style = if (isShort) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (task.isCompleted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = if (isShort) 1 else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.sharedElement(
                                    rememberSharedContentState(key = "task_title_${task.id}"),
                                    animatedVisibilityScope = animatedContentScope
                                )
                            )

                            val visibleProps = if (isShort) emptyList() else remember(task.allProperties, hiddenProperties, propertyOrder) {
                                task.allProperties.entries
                                    .filter { (name, prop) ->
                                        val value = prop.displayValue.trim()
                                        name != "Name" && 
                                        name !in hiddenProperties && 
                                        value.isNotBlank() &&
                                        prop.type != "checkbox" &&
                                        !value.equals("Not started", ignoreCase = true) &&
                                        !value.equals("To do", ignoreCase = true) &&
                                        !value.equals("À faire", ignoreCase = true) &&
                                        !value.equals("Pas commencé", ignoreCase = true)
                                    }
                                    .sortedBy { entry ->
                                        val index = propertyOrder.indexOf(entry.key.lowercase())
                                        if (index == -1) 100 else index
                                    }
                            }
                            
                            if (visibleProps.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    visibleProps.forEach { (_, prop) ->
                                        PropertyBadge(prop)
                                    }
                                }
                            }
                        }
                        
                        // Permanent Delete Button
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(40.dp) // Increased size for better touch target
                                .clearAndSetSemantics { }, // Semantics are handled by the Card and customActions
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Supprimer définitivement",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        // Middle or Last part of a spanning task
                        Text(
                            task.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 44.dp) // Align with text above (checkbox 32dp + spacer 8dp + some padding)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PropertyBadge(property: TaskProperty) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val icon = remember(property.type) {
                when (property.type.lowercase()) {
                    "date" -> Icons.Default.CalendarToday
                    "select", "multi_select" -> Icons.AutoMirrored.Filled.Label
                    "people" -> Icons.Default.Person
                    "url" -> Icons.Default.Link
                    "email" -> Icons.Default.Email
                    "phone_number" -> Icons.Default.Phone
                    "checkbox" -> Icons.Default.CheckCircle
                    else -> Icons.Default.Info
                }
            }
            Icon(
                icon, 
                contentDescription = null, 
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                property.displayValue,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TaskItemShimmer(
    isNotion: Boolean,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(topStart = 24.dp, bottomStart = 8.dp, topEnd = 8.dp, bottomEnd = 24.dp)
    
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp),
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .shimmerEffect()
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .shimmerEffect()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.3f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .shimmerEffect()
                )
            }
        }
    }
}
