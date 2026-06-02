package com.example.notiontasks.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.example.notiontasks.data.AppTheme
import com.example.notiontasks.ui.theme.CardDarkStandard
import com.example.notiontasks.ui.theme.SurfaceDarkStandard
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.VibrationAttributes
import android.os.CombinedVibration
import com.example.notiontasks.data.SettingsManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri

/**
 * Joue un son discret de succès (système)
 */
fun Context.playDoneSound() {
    try {
        val notification: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val mp = MediaPlayer.create(this, notification)
        mp.start()
        mp.setOnCompletionListener { it.release() }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

/**
 * Fournit un retour haptique discret.
 */
fun Context.vibrateDevice() {
    val settings = SettingsManager(this)
    if (!settings.isHapticEnabled) return

    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vibratorManager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    vibrator?.let {
        if (it.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Pour Android 13+ (Pixel 8 Pro), on utilise les primitives de composition
                // USAGE_TOUCH assure que la vibration respecte les réglages haptiques de l'utilisateur
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_TOUCH)
                    .build()
                
                val effect = if (it.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)) {
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                        .compose()
                } else {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                }
                it.vibrate(effect, attrs)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                it.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                it.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                it.vibrate(50)
            }
        }
    }
}

/**
 * Un effet de shimmer (brillance) pour les squelettes de chargement premium.
 */
fun Modifier.shimmerEffect(): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )

    val onSurface = MaterialTheme.colorScheme.onSurface
    val shimmerColors = listOf(
        onSurface.copy(alpha = 0.05f),
        onSurface.copy(alpha = 0.12f),
        onSurface.copy(alpha = 0.05f),
    )

    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start = Offset.Zero,
        end = Offset(x = translateAnim, y = translateAnim)
    )

    background(brush)
}

@Composable
fun EmptyState(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier,
    subMessage: String? = null,
    theme: AppTheme = AppTheme.MATERIAL_YOU,
    color: Color? = null
) {
    val accentColor = color ?: MaterialTheme.colorScheme.primary

    
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .background(accentColor.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = accentColor.copy(alpha = 0.6f)
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        if (subMessage != null) {
            Text(
                subMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp).padding(horizontal = 32.dp)
            )
        }
    }
}

@Composable
fun FormButtons(
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String = "Annuler",
    saveText: String = "Enregistrer",
    isSaveEnabled: Boolean = true,
    saveColor: Color? = null,
    theme: AppTheme = AppTheme.MATERIAL_YOU,
    bottomPadding: Dp = 16.dp
) {
    val buttonShape = CircleShape // Pills for Expressive
    val finalSaveColor = saveColor ?: MaterialTheme.colorScheme.primary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = bottomPadding)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).height(48.dp),
            shape = buttonShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
        ) {
            Text(dismissText, fontWeight = FontWeight.Bold)
        }

        Button(
            onClick = onSave,
            enabled = isSaveEnabled,
            modifier = Modifier.weight(1f).height(48.dp),
            shape = buttonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = finalSaveColor,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text(saveText, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NLPFeedbackChips(
    date: LocalDateTime?,
    reminder: LocalDateTime?,
    theme: AppTheme = AppTheme.MATERIAL_YOU,
    color: Color = Color.Unspecified
) {
    val finalColor = if (color == Color.Unspecified) MaterialTheme.colorScheme.primary else color
    if (date != null || reminder != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            AnimatedVisibility(
                visible = date != null,
                enter = fadeIn() + expandHorizontally() + slideInVertically { it / 2 },
                exit = fadeOut() + shrinkHorizontally()
            ) {
                date?.let { NLPChip(it, Icons.Default.Event, theme, finalColor) }
            }
            
            AnimatedVisibility(
                visible = reminder != null,
                enter = fadeIn() + expandHorizontally() + slideInVertically { it / 2 },
                exit = fadeOut() + shrinkHorizontally()
            ) {
                reminder?.let { NLPChip(it, Icons.Default.NotificationsActive, theme, finalColor) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NLPChip(dateTime: LocalDateTime, icon: ImageVector, theme: AppTheme, color: Color) {
    val formatter = remember { DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.getDefault()) }
    FilterChip(
        selected = true,
        onClick = { },
        label = { 
            Text(
                dateTime.format(formatter),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            ) 
        },
        leadingIcon = { Icon(icon, null, modifier = Modifier.size(14.dp), tint = color) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = color.copy(alpha = 0.1f),
            selectedLabelColor = color
        ),
        border = FilterChipDefaults.filterChipBorder(selectedBorderColor = color, selected = true, enabled = true),
        shape = CircleShape
    )
}

@Composable
fun PillSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color? = null,
    widthFraction: Float = 0.9f,
    height: Dp = 48.dp,
    theme: AppTheme = AppTheme.MATERIAL_YOU,
    content: @Composable RowScope.() -> Unit
) {
    // Opacité augmentée à 0.8f pour la lisibilité
    val backgroundColor = color ?: MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f)
    val shape = MaterialTheme.shapes.extraLarge
    val contentColor = contentColorFor(MaterialTheme.colorScheme.surfaceContainerHigh)

    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .shadow(elevation = 8.dp, shape = shape)
            .clip(shape)
            .clickable(enabled = onClick != null) { onClick?.invoke() },
        contentAlignment = Alignment.Center
    ) {
        // Couche de fond avec Blur plus dense
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                        renderEffect = android.graphics.RenderEffect.createBlurEffect(
                            50f, 50f, android.graphics.Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
                }
                .background(backgroundColor)
        )

        // Bordure légèrement plus visible pour définir les contours
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    shape = shape
                )
        )

        // Couche de contenu avec couleur de texte explicite
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
fun GlassySurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color? = null,
    shape: Shape = MaterialTheme.shapes.medium,
    alpha: Float = 0.7f,
    blurRadius: Float = 40f,
    shadowElevation: Dp = 4.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val finalContentColor = contentColor ?: contentColorFor(containerColor)
    
    Box(
        modifier = modifier
            .shadow(elevation = shadowElevation, shape = shape)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        // Couche de flou
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                        renderEffect = android.graphics.RenderEffect.createBlurEffect(
                            blurRadius, blurRadius, android.graphics.Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
                }
                .background(containerColor.copy(alpha = alpha))
        )
        
        // Bordure
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(1.dp, containerColor.copy(alpha = 0.4f), shape)
        )

        // Contenu avec gestion automatique de la couleur
        CompositionLocalProvider(LocalContentColor provides finalContentColor) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
                content = content
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotionFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    theme: AppTheme = AppTheme.MATERIAL_YOU,
    color: Color? = null
) {
    val finalColor = color ?: MaterialTheme.colorScheme.primary
    
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier.semantics {
            role = Role.Checkbox
            stateDescription = if (selected) "Sélectionné" else "Non sélectionné"
        },
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(topStart = 16.dp, bottomEnd = 16.dp, topEnd = 4.dp, bottomStart = 4.dp), // Expressive Asymmetry
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            selectedBorderColor = finalColor
        ),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = finalColor.copy(alpha = 0.15f),
            selectedLabelColor = finalColor,
            selectedLeadingIconColor = finalColor,
            selectedTrailingIconColor = finalColor
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterChips(
    modifier: Modifier = Modifier,
    filterCompleted: Boolean?,
    onFilterChange: (Boolean?) -> Unit,
    theme: AppTheme = AppTheme.MATERIAL_YOU,
    color: Color? = null,
    filterDate: String? = null,
    onDateFilterChange: (String?) -> Unit = {},
    filterAssignee: String? = null,
    onAssigneeFilterChange: (String?) -> Unit = {},
    availableUsers: List<com.example.notiontasks.data.Person> = emptyList(),
    filterStatus: String? = null,
    onStatusFilterChange: (String?) -> Unit = {},
    filterTag: String? = null,
    onTagFilterChange: (String?) -> Unit = {},
    metadata: com.example.notiontasks.data.DatabaseMetadata? = null
) {
    val finalColor = color ?: MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val filters = listOf(
            null to "Tout",
            false to "À faire",
            true to "Terminé"
        )
        
        filters.forEach { (value, label) ->
            NotionFilterChip(
                selected = filterCompleted == value,
                onClick = { onFilterChange(value) },
                label = { 
                    Text(
                        label, 
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (filterCompleted == value) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.5.sp
                        )
                    ) 
                },
                theme = theme,
                color = finalColor
            )
        }

        // Add Date Filter Chip
        NotionFilterChip(
            selected = filterDate != null,
            onClick = { if (filterDate != null) onDateFilterChange(null) else onDateFilterChange("2024-01") }, // Simplified for now
            label = { Text(filterDate ?: "Date") },
            theme = theme,
            color = finalColor
        )

        // Add Assignee Filter Chip
        NotionFilterChip(
            selected = filterAssignee != null,
            onClick = { if (filterAssignee != null) onAssigneeFilterChange(null) },
            label = { Text(filterAssignee ?: "Assigné") },
            theme = theme,
            color = finalColor
        )

        // Add Status Filter Chip
        NotionFilterChip(
            selected = filterStatus != null,
            onClick = { if (filterStatus != null) onStatusFilterChange(null) },
            label = { Text(filterStatus ?: "Statut") },
            theme = theme,
            color = finalColor
        )

        // Add Tag Filter Chip
        NotionFilterChip(
            selected = filterTag != null,
            onClick = { if (filterTag != null) onTagFilterChange(null) },
            label = { Text(filterTag ?: "Tag") },
            theme = theme,
            color = finalColor
        )
    }
}

@Composable
fun DatabaseSelector(
    databases: List<com.example.notiontasks.data.NotionDatabase>,
    currentDatabaseId: String,
    onSelectDatabase: (String) -> Unit,
    theme: AppTheme = AppTheme.MATERIAL_YOU,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            "BASES DE DONNÉES",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp
            ),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NotionFilterChip(
                selected = currentDatabaseId == "all",
                onClick = { onSelectDatabase("all") },
                label = { Text("Toutes") },
                leadingIcon = if (currentDatabaseId == "all") {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else null,
                theme = theme
            )
            
            databases.forEach { db ->
                NotionFilterChip(
                    selected = currentDatabaseId == db.id,
                    onClick = { onSelectDatabase(db.id) },
                    label = { Text(db.name) },
                    leadingIcon = if (currentDatabaseId == db.id) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                    theme = theme
                )
            }
        }
    }
}

