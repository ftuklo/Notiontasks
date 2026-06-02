package com.example.notiontasks.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.notiontasks.data.Person
import com.example.notiontasks.ui.theme.SurfaceDarkStandard

import androidx.compose.foundation.shape.RoundedCornerShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeopleInput(
    selectedIds: List<String>,
    availableUsers: List<Person>,
    onChanged: (List<String>) -> Unit,
    isNotion: Boolean = true
) {
    val chipShape = if (isNotion) RoundedCornerShape(3.dp) else CircleShape

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp), 
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        availableUsers
            .filter { user -> 
                user.type == "person" && 
                !(user.name?.contains("mcp", ignoreCase = true) ?: false) &&
                !(user.name?.contains("automatisation", ignoreCase = true) ?: false)
            }
            .forEach { user ->
                val id = user.id ?: return@forEach
                val isSelected = id in selectedIds
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        val next = if (isSelected) selectedIds - id else selectedIds + id
                        onChanged(next)
                    },
                    label = {
                        Text(
                            user.name ?: "Utilisateur",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    },
                    shape = chipShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = if (isNotion && !isSelected) FilterChipDefaults.filterChipBorder(
                        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                        borderWidth = 1.dp,
                        enabled = true,
                        selected = false
                    ) else null,
                    leadingIcon = {
                        user.avatarUrl?.let { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                )
            }
    }
}
