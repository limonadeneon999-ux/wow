package com.carstudio.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carstudio.app.data.AppEntry
import com.carstudio.app.ui.theme.LocalThemeSpec

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    tint: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val spec = LocalThemeSpec.current
    val shape = MaterialTheme.shapes.large
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val glass = spec.glassIntensity.coerceIn(0.4f, 1f)
    val sheen = spec.metalSheen.coerceIn(0f, 1f)
    val depth = spec.shadowDepth.coerceIn(0.3f, 2.5f)
    val border = ((0.06f + 0.30f * glass) * (0.5f + spec.borderGlow)).coerceIn(0.02f, 0.55f)
    val base = lerp(tint, accent, 0.05f)
    val style = spec.cardStyle
    val fill = when (style) {
        "solid" -> Brush.verticalGradient(
            listOf(lerp(base, Color.White, 0.05f), lerp(base, Color.Black, 0.10f))
        )
        "outline" -> Brush.verticalGradient(
            listOf(tint.copy(alpha = 0.07f), Color.Transparent)
        )
        else -> Brush.verticalGradient(
            listOf(
                lerp(base, Color.White, 0.06f * glass),
                lerp(base, Color.Black, 0.07f * glass)
            )
        )
    }
    val elevation = if (style == "outline") 0.dp else ((8f + 18f * glass) * depth).dp
    val strokeWidth = if (style == "outline") 1.5.dp else 1.dp
    val strokeAlpha = if (style == "outline") (border + 0.22f).coerceAtMost(0.65f) else border
    CompositionLocalProvider(LocalContentColor provides ink) {
        Box(
            modifier
                .shadow(elevation, shape, clip = false)
                .clip(shape)
                .background(fill)
                .border(
                    strokeWidth,
                    Brush.linearGradient(
                        listOf(
                            lerp(ink, accent, 0.45f).copy(alpha = strokeAlpha),
                            ink.copy(alpha = 0.02f)
                        )
                    ),
                    shape
                )
        ) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(ink.copy(alpha = 0.02f + 0.06f * glass), Color.Transparent)
                        )
                    )
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.16f * sheen),
                                Color.Transparent,
                                Color.Transparent
                            )
                        )
                    )
            )
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun StatusPill(icon: ImageVector, label: String = "") {
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            modifier = Modifier.size(16.dp)
        )
        if (label.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, hint: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 1.6.sp
        )
        if (hint != null) {
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
fun AppIcon(
    app: AppEntry,
    size: Dp,
    shape: Shape,
    modifier: Modifier = Modifier,
    favorite: Boolean = false
) {
    val spec = LocalThemeSpec.current
    val tint = Color(app.color)
    val sheen = spec.metalSheen.coerceIn(0f, 1f)
    val borderGlow = spec.borderGlow.coerceIn(0f, 0.8f)
    Box(
        modifier
            .size(size)
            .shadow(
                elevation = ((if (favorite) 20f else 14f) * spec.shadowDepth.coerceIn(0.3f, 2.5f)).dp,
                shape = shape,
                ambientColor = tint.copy(alpha = if (favorite) 0.75f else 0.45f),
                spotColor = tint.copy(alpha = if (favorite) 0.75f else 0.45f)
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
                        listOf(lerp(MaterialTheme.colorScheme.surface, tint, 0.82f), tint)
                    } else {
                        listOf(
                            lerp(MaterialTheme.colorScheme.surface, tint, 0.55f),
                            lerp(MaterialTheme.colorScheme.surface, tint, 0.20f)
                        )
                    }
                )
            )
            .border(
                1.dp,
                Color.White.copy(alpha = (if (favorite) 0.55f else 0.16f) + 0.25f * borderGlow),
                shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.20f), Color.Transparent)
                    )
                )
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.34f * sheen),
                            Color.Transparent,
                            Color.Transparent
                        )
                    )
                )
        )
        val icon = app.icon
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = app.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size * 0.62f)
            )
        } else {
            Icon(
                glyphFor(app.pkg),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(size * 0.42f)
            )
        }
    }
}

private fun glyphFor(pkg: String) = when {
    pkg.contains("maps") || pkg.contains("waze") || pkg.contains("nav") -> Icons.Rounded.Map
    pkg.contains("music") || pkg.contains("spotify") -> Icons.Rounded.MusicNote
    pkg.contains("podcast") -> Icons.Rounded.Podcasts
    pkg.contains("radio") -> Icons.Rounded.Radio
    pkg.contains("message") || pkg.contains("sms") -> Icons.Rounded.Message
    pkg.contains("video") || pkg.contains("youtube") -> Icons.Rounded.PlayCircle
    pkg.contains("file") -> Icons.Rounded.Folder
    pkg.contains("phone") || pkg.contains("dial") -> Icons.Rounded.Phone
    pkg.contains("album") || pkg.contains("photo") -> Icons.Rounded.Album
    else -> Icons.Rounded.Apps
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: AppEntry,
    iconSize: Dp,
    shape: Shape,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        label = "appTileScale"
    )

    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(app, iconSize, shape, favorite = favorite)
        Spacer(Modifier.height(9.dp))
        Text(
            app.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SettingCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    GlassCard(modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(3.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
        if (content != null) {
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    SettingCard(title, description, trailing = {
        Switch(checked = checked, onCheckedChange = onChange)
    })
}

@Composable
fun SliderRow(
    title: String,
    description: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onChange: (Float) -> Unit
) {
    SettingCard(title, description) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun ChoiceRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, label) ->
            val isSelected = id == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                    )
                    .clickable { onSelect(id) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorSwatches(
    colors: List<Long>,
    selected: Long,
    onSelect: (Long) -> Unit
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        colors.forEach { value ->
            val isSelected = value == selected
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(value))
                    .border(
                        if (isSelected) 3.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                        CircleShape
                    )
                    .clickable { onSelect(value) }
            )
        }
    }
}
