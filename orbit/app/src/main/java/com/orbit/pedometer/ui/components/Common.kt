package com.orbit.pedometer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.ui.theme.LocalOrbitPalette

/** Carte « verre » : dégradé sombre, liseré lumineux, coins généreux. */
@Composable
fun OrbitCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalOrbitPalette.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(26.dp)
    val topColor = if (highlighted) palette.surfaceHigh else palette.surface
    val borderBrush =
        if (highlighted) {
            Brush.linearGradient(listOf(palette.cyan.copy(alpha = 0.55f), palette.violet.copy(alpha = 0.45f)))
        } else {
            Brush.linearGradient(
                listOf(palette.outline.copy(alpha = 0.9f), palette.outline.copy(alpha = 0.45f)),
            )
        }
    val base =
        modifier
            .pressScale(interaction)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        topColor.copy(alpha = if (palette.isDark) 0.94f else 1f),
                        palette.surface.copy(alpha = if (palette.isDark) 0.86f else 1f),
                    ),
                ),
            )
            .border(1.dp, borderBrush, shape)
    val interactive =
        if (onClick != null) {
            base.clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
        } else {
            base
        }
    Column(modifier = interactive.padding(contentPadding), content = content)
}

/** Titre de section en petites capitales espacées. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
            modifier =
                Modifier
                    .weight(1f)
                    .semantics { contentDescription = title },
        )
        trailing?.invoke()
    }
}

/** Tuile statistique : glyphe, valeur, libellé. */
@Composable
fun StatTile(
    value: String,
    label: String,
    glyph: @Composable (Color) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    accent: Color? = null,
) {
    val palette = LocalOrbitPalette.current
    val tint = accent ?: palette.cyan
    OrbitCard(modifier = modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
        Box(
            modifier =
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            glyph(tint)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = palette.textPrimary,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
            )
        }
    }
}

@Composable
fun OrbitButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    icon: ImageVector? = null,
) {
    val palette = LocalOrbitPalette.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    val background =
        if (filled) {
            Brush.horizontalGradient(listOf(palette.cyan, palette.violet))
        } else {
            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
        }
    val textColor = if (filled) palette.onAccent else palette.cyan
    Row(
        modifier =
            modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .pressScale(interaction)
                .clip(shape)
                .background(background)
                .border(
                    1.dp,
                    if (filled) Color.Transparent else palette.cyan.copy(alpha = 0.45f),
                    shape,
                )
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = textColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
        )
    }
}

/** Bandeau d'information (permission, capteur absent, suivi suspendu). */
@Composable
fun InfoBanner(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val palette = LocalOrbitPalette.current
    val tint = accent ?: palette.warning
    OrbitCard(modifier = modifier, highlighted = true) {
        Row(verticalAlignment = Alignment.Top) {
            if (icon != null) {
                Box(
                    modifier =
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text(body, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                if (action != null) {
                    Spacer(Modifier.height(14.dp))
                    action()
                }
            }
        }
    }
}

/** État vide illustré : aucune valeur inventée n'est affichée. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 28.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Illustration purement décorative : le titre et le corps portent le sens.
        Canvas(Modifier.size(96.dp).clearAndSetSemantics { }) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.36f
            drawCircle(
                brush =
                    Brush.radialGradient(
                        listOf(palette.cyan.copy(alpha = 0.16f), Color.Transparent),
                        center = center,
                        radius = radius * 1.9f,
                    ),
                radius = radius * 1.9f,
                center = center,
            )
            drawCircle(
                color = palette.outline,
                radius = radius,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.035f),
            )
            drawArc(
                brush =
                    Brush.sweepGradient(
                        0f to palette.cyan.copy(alpha = 0.8f),
                        0.5f to palette.violet.copy(alpha = 0.5f),
                        1f to Color.Transparent,
                        center = center,
                    ),
                startAngle = 135f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style =
                    androidx.compose.ui.graphics.drawscope.Stroke(
                        width = size.minDimension * 0.035f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    ),
            )
            drawCircle(color = palette.cyan, radius = size.minDimension * 0.045f, center = center)
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** Sélecteur segmenté animé (thème, etc.). */
@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surfaceHigh.copy(alpha = if (palette.isDark) 0.6f else 1f))
                .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val background by animateColorAsState(
                targetValue = if (isSelected) palette.cyan.copy(alpha = if (palette.isDark) 0.18f else 0.22f) else Color.Transparent,
                animationSpec = tween(220),
                label = "segment",
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) palette.textPrimary else palette.textMuted,
                animationSpec = tween(220),
                label = "segmentText",
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(background)
                        .clickable(role = Role.RadioButton) { onSelect(value) }
                        .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = textColor)
            }
        }
    }
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = valueColor ?: palette.textPrimary,
        )
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.outline.copy(alpha = 0.5f)),
    )
}

/**
 * Bouton icône de 48 dp : la zone tactile reste conforme même quand le dessin
 * est plus petit (les IconButton Material font 40 dp de large).
 */
@Composable
fun OrbitIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    background: Color? = null,
) {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            modifier
                .size(48.dp)
                .clip(CircleShape)
                .then(if (background != null) Modifier.background(background) else Modifier)
                .clickable(role = Role.Button, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint =
                (tint ?: palette.textPrimary).let {
                    if (enabled) it else it.copy(alpha = 0.35f)
                },
        )
    }
}

/** Champ de saisie ORBIT : même langage visuel que les cartes, focus cyan. */
@Composable
fun OrbitTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Number,
    isError: Boolean = false,
) {
    val palette = LocalOrbitPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        singleLine = true,
        isError = isError,
        shape = RoundedCornerShape(18.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Search),
        textStyle = MaterialTheme.typography.bodyLarge,
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.cyan,
                unfocusedBorderColor = palette.outline,
                focusedLabelColor = palette.cyan,
                unfocusedLabelColor = palette.textMuted,
                cursorColor = palette.cyan,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary,
                errorBorderColor = palette.warning,
                errorLabelColor = palette.warning,
            ),
        modifier = modifier.semantics { contentDescription = label },
    )
}

/** Sélecteur segmenté ORBIT : un seul choix actif, annoncé comme bouton radio. */
@Composable
fun OrbitSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, label ->
            val active = index == selectedIndex
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) palette.cyan.copy(alpha = 0.16f) else palette.surfaceHigh)
                        .border(
                            width = 1.dp,
                            color = if (active) palette.cyan else palette.outline,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .selectable(
                            selected = active,
                            role = Role.RadioButton,
                            onClick = { onSelect(index) },
                        )
                        .padding(vertical = 10.dp)
                        .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) palette.cyan else palette.textSecondary,
                )
            }
        }
    }
}
