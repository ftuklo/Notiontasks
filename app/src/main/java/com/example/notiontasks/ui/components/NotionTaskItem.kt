package com.example.notiontasks.ui.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.notiontasks.data.AppTheme
import com.example.notiontasks.data.Task

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NotionTaskItem(
    task: Task,
    onEdit: (Task) -> Unit,
    onToggle: (Task) -> Unit,
    onDelete: (Task) -> Unit,
    theme: AppTheme,
    sharedTransitionScope: SharedTransitionScope,
    animatedContentScope: AnimatedContentScope,
    modifier: Modifier = Modifier,
    isImportable: Boolean = false,
    highlightQuery: String? = null
) {
    TaskItem(
        task = task,
        onToggle = { onToggle(task) },
        onDelete = { onDelete(task) },
        onClick = { onEdit(task) },
        propertyOrder = emptyList(), // Can be customized if needed
        hiddenProperties = emptySet(),
        theme = theme,
        sharedTransitionScope = sharedTransitionScope,
        animatedContentScope = animatedContentScope,
        modifier = modifier,
        highlightQuery = highlightQuery
    )
}
