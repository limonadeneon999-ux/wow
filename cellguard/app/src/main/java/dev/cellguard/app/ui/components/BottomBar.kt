package dev.cellguard.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.cellguard.app.ui.icons.CgIcons
import dev.cellguard.app.ui.theme.LocalCgPalette

enum class CgTab(val label: String, val icon: ImageVector) {
    HOME("Accueil", CgIcons.Home),
    APPS("Apps", CgIcons.Grid),
    ACTIVITY("Activité", CgIcons.Pulse),
    SETTINGS("Réglages", CgIcons.Settings),
}

@Composable
fun CgBottomBar(
    selected: CgTab,
    onSelect: (CgTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCgPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .shadow(18.dp, RoundedCornerShape(26.dp), ambientColor = palette.accent.copy(alpha = 0.12f))
            .clip(RoundedCornerShape(26.dp))
            .background(palette.surface.copy(alpha = 0.96f))
            .border(1.dp, palette.outline.copy(alpha = 0.85f), RoundedCornerShape(26.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CgTab.entries.forEach { tab ->
            NavItem(tab = tab, selected = tab == selected, onClick = { onSelect(tab) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun NavItem(tab: CgTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalCgPalette.current
    val tint by animateColorAsState(
        if (selected) palette.accent else palette.textMuted,
        animationSpec = tween(200),
        label = "navTint",
    )
    val scale by animateFloatAsState(if (selected) 1f else 0.94f, spring(stiffness = 500f), label = "navScale")
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 42.dp, height = 28.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) palette.accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = tab.label,
                tint = tint,
                modifier = Modifier.size(19.dp).scale(scale),
            )
        }
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = tint,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
