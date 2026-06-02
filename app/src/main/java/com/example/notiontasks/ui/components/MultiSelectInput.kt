package com.example.notiontasks.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.notiontasks.data.SelectOption
import com.example.notiontasks.ui.theme.SurfaceDarkStandard

import com.example.notiontasks.ui.theme.NotionColors

fun getNotionColor(notionColor: String?, isBackground: Boolean = false): Color {
    return when (notionColor?.lowercase()) {
        "gray", "grey" -> if (isBackground) NotionColors.GrayBackground else NotionColors.GrayText
        "brown" -> if (isBackground) NotionColors.BrownBackground else NotionColors.BrownText
        "orange" -> if (isBackground) NotionColors.OrangeBackground else NotionColors.OrangeText
        "yellow" -> if (isBackground) NotionColors.YellowBackground else NotionColors.YellowText
        "green" -> if (isBackground) NotionColors.GreenBackground else NotionColors.GreenText
        "blue" -> if (isBackground) NotionColors.BlueBackground else NotionColors.BlueText
        "purple" -> if (isBackground) NotionColors.PurpleBackground else NotionColors.PurpleText
        "pink" -> if (isBackground) NotionColors.PinkBackground else NotionColors.PinkText
        "red" -> if (isBackground) NotionColors.RedBackground else NotionColors.RedText
        else -> if (isBackground) Color.Transparent else Color.Unspecified
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiSelectInput(
    selected: List<String>,
    options: List<SelectOption>,
    onChanged: (List<String>) -> Unit,
    isNotion: Boolean
) {
    val chipShape = if (isNotion) RoundedCornerShape(3.dp) else CircleShape

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        options.forEach { opt ->
            val isSelected = selected.contains(opt.name)
            val textColor = if (isNotion) getNotionColor(opt.color) else MaterialTheme.colorScheme.onPrimaryContainer
            val bgColor = if (isNotion) getNotionColor(opt.color, true) else MaterialTheme.colorScheme.primaryContainer
            
            FilterChip(
                selected = isSelected,
                onClick = {
                    if (isSelected) onChanged(selected - opt.name)
                    else onChanged(selected + opt.name)
                },
                label = {
                    Text(
                        text = opt.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) {
                            if (isNotion && textColor != Color.Unspecified) textColor else Color.White
                        } else {
                            if (isNotion && textColor != Color.Unspecified) textColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                shape = chipShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (isNotion) bgColor else MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                border = if (isNotion && !isSelected) FilterChipDefaults.filterChipBorder(
                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                    borderWidth = 1.dp,
                    enabled = true,
                    selected = false
                ) else null
            )
        }
    }
}
