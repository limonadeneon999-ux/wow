package com.orbit.pedometer.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbit.pedometer.R
import com.orbit.pedometer.ui.components.Glyph
import com.orbit.pedometer.ui.components.GlyphIcon
import com.orbit.pedometer.ui.components.pressScale
import com.orbit.pedometer.ui.theme.LocalOrbitPalette

enum class OrbitDestination(
    val route: String,
    val labelRes: Int,
    val glyph: Glyph,
) {
    HOME("accueil", R.string.nav_home, Glyph.HOME),
    STATS("statistiques", R.string.nav_stats, Glyph.STATS),
    WALK("marche", R.string.nav_walk, Glyph.WALK),
    HISTORY("historique", R.string.nav_history, Glyph.HISTORY),
    ACHIEVEMENTS("reussites", R.string.nav_achievements, Glyph.ACHIEVEMENTS),
}

const val SETTINGS_ROUTE = "parametres"
val WALK_ROUTE: String = OrbitDestination.WALK.route
const val WALK_DETAIL_ROUTE = "marche-detail"
const val PRIVACY_ROUTE = "confidentialite"
const val CHANGELOG_ROUTE = "nouveautes"
const val FOCUS_ROUTE = "focus"

/** Barre flottante avec pilule lumineuse qui glisse d'un onglet à l'autre. */
@Composable
fun OrbitBottomBar(
    currentRoute: String?,
    onNavigate: (OrbitDestination) -> Unit,
    modifier: Modifier = Modifier,
    walkActive: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val palette = LocalOrbitPalette.current
    val destinations = OrbitDestination.entries
    val selectedIndex = destinations.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    val shape = RoundedCornerShape(30.dp)
    val itemShape = RoundedCornerShape(24.dp)

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            palette.surfaceHigh.copy(alpha = if (palette.isDark) 0.96f else 1f),
                            palette.surface.copy(alpha = if (palette.isDark) 0.97f else 1f),
                        ),
                    ),
                )
                .border(1.dp, palette.outline.copy(alpha = 0.55f), shape)
                .padding(6.dp),
    ) {
        val gap = 4.dp
        val itemWidth = (maxWidth - gap * (destinations.size - 1)) / destinations.size
        val pillOffset by animateDpAsState(
            targetValue = (itemWidth + gap) * selectedIndex,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            label = "pilule",
        )

        Box(
            modifier =
                Modifier
                    .offset { IntOffset(pillOffset.roundToPx(), 0) }
                    .width(itemWidth)
                    .height(58.dp)
                    .clip(itemShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                palette.cyan.copy(alpha = if (palette.isDark) 0.20f else 0.16f),
                                palette.violet.copy(alpha = if (palette.isDark) 0.12f else 0.10f),
                            ),
                        ),
                    )
                    .border(1.dp, palette.cyan.copy(alpha = 0.24f), itemShape),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEachIndexed { index, destination ->
                val selected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val tint by animateColorAsState(
                    targetValue = if (selected) palette.cyan else palette.textMuted,
                    animationSpec = tween(220),
                    label = "teinteOnglet",
                )
                Column(
                    modifier =
                        Modifier
                            .pressScale(interaction, pressedScale = 0.93f)
                            .width(itemWidth)
                            .height(58.dp)
                            .clip(itemShape)
                            .selectable(
                                selected = selected,
                                interactionSource = interaction,
                                indication = LocalIndication.current,
                                role = Role.Tab,
                                onClick = {
                                    if (!selected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onNavigate(destination)
                                },
                            ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        GlyphIcon(
                            glyph = destination.glyph,
                            tint = tint,
                            modifier = Modifier.size(21.dp),
                            strokeWidth = if (selected) 2.1f else 1.7f,
                        )
                        if (walkActive && destination == OrbitDestination.WALK) {
                            val liveLabel = stringResource(R.string.walk_banner_title)
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 5.dp, y = (-3).dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(palette.turquoise)
                                        .border(1.5.dp, palette.surfaceHigh, CircleShape)
                                        .semantics { contentDescription = liveLabel },
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(destination.labelRes),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp),
                        color = tint,
                    )
                }
            }
        }
    }
}
