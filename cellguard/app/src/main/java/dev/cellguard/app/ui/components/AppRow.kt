package dev.cellguard.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.ui.icons.CgIcons
import dev.cellguard.app.ui.theme.CgAccents
import dev.cellguard.app.ui.theme.LocalCgPalette
import androidx.compose.foundation.Image

@Composable
fun AppIcon(
    packageName: String,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
) {
    val loader = LocalAppIconLoader.current
    val palette = LocalCgPalette.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = loader?.load(packageName)
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(palette.surfaceSunken)
            .border(1.dp, palette.outline.copy(alpha = 0.65f), shape),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(5.dp),
            )
        } else {
            Text(
                text = label.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = palette.textMuted,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRow(
    entry: AppEntry,
    blocked: Boolean,
    locked: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    /** Blocked by configuration, but not enforced in the kernel yet. */
    pending: Boolean = false,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCgPalette.current
    val shape = RoundedCornerShape(20.dp)
    val background by animateColorAsState(
        when {
            selected -> palette.accent.copy(alpha = 0.14f)
            blocked -> palette.danger.copy(alpha = 0.06f)
            else -> Color.Transparent
        },
        animationSpec = tween(200),
        label = "rowBg",
    )
    val borderColor by animateColorAsState(
        when {
            selected -> palette.accent.copy(alpha = 0.5f)
            blocked -> palette.danger.copy(alpha = 0.18f)
            else -> Color.Transparent
        },
        animationSpec = tween(200),
        label = "rowBorder",
    )
    Row(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = entry.packageName, label = entry.label)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (blocked) CgIcons.SignalOff else CgIcons.CellSignal,
                    contentDescription = null,
                    tint = if (blocked) palette.danger else palette.textMuted,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = when {
                        !blocked -> "Données mobiles autorisées"
                        pending -> "Blocage en attente du réseau cellulaire"
                        else -> "Données mobiles bloquées"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        !blocked -> palette.textSecondary
                        pending -> palette.warning
                        else -> palette.danger
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.isSystem || entry.sharedUid) {
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (entry.isSystem) MiniBadge("Système")
                    if (entry.sharedUid) MiniBadge("UID partagé")
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        when {
            selectionMode -> SelectionDot(selected = selected)
            locked -> Icon(
                imageVector = CgIcons.Lock,
                contentDescription = "Protégée",
                tint = palette.textMuted,
                modifier = Modifier.size(18.dp).padding(end = 6.dp),
            )
            else -> GuardSwitch(checked = !blocked, onCheckedChange = { onToggle(it) })
        }
    }
}

@Composable
private fun MiniBadge(text: String) {
    val palette = LocalCgPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = palette.textMuted,
        modifier = Modifier
            .clip(CircleShape)
            .background(palette.surfaceSunken)
            .border(1.dp, palette.outline.copy(alpha = 0.8f), CircleShape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
fun SelectionDot(selected: Boolean) {
    val palette = LocalCgPalette.current
    val scale by animateFloatAsState(if (selected) 1f else 0.6f, spring(stiffness = 600f), label = "sel")
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) CgAccents.Turquoise else Color.Transparent)
            .border(1.5.dp, if (selected) CgAccents.Turquoise else palette.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                CgIcons.Check,
                contentDescription = null,
                tint = Color(0xFF03211C),
                modifier = Modifier.size(15.dp).scale(scale),
            )
        }
    }
}
