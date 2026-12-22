package com.orbit.pedometer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class Star(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val alpha: Float,
    val phase: Float,
    val speed: Float,
)

/**
 * Poussière d'étoiles en parallaxe : 46 points, une seule animation flottante.
 * Coût négligeable, rendu « profondeur spatiale ».
 */
@Composable
fun Starfield(
    modifier: Modifier = Modifier,
    count: Int = 46,
) {
    val stars =
        remember(count) {
            val random = Random(1234)
            List(count) {
                Star(
                    x = random.nextFloat(),
                    y = random.nextFloat(),
                    radiusDp = 0.5f + random.nextFloat() * 1.3f,
                    alpha = 0.18f + random.nextFloat() * 0.55f,
                    phase = random.nextFloat() * (PI.toFloat() * 2f),
                    speed = 0.15f + random.nextFloat() * 0.5f,
                )
            }
        }
    val palette = LocalOrbitPalette.current
    val starColor = if (palette.isDark) Color.White else palette.violet
    val alphaScale = if (palette.isDark) 1f else 0.45f
    val time = rememberDecorativeMotion("temps", periodMillis = 40_000, restingValue = 0f)
    Canvas(modifier) {
        val timeValue = time.value
        stars.forEach { star ->
            val twinkle = 0.55f + 0.45f * sin(timeValue * 6.28f * 2f * star.speed + star.phase)
            val y = (star.y + timeValue * star.speed * 0.05f) % 1f
            drawCircle(
                color = starColor.copy(alpha = (star.alpha * twinkle * alphaScale).coerceIn(0f, 1f)),
                radius = star.radiusDp.dp.toPx(),
                center = Offset(star.x * size.width, y * size.height),
            )
        }
    }
}

/** Carte « héros » avec liseré dégradé qui tourne lentement. */
@Composable
fun HeroPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    animatedBorder: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalOrbitPalette.current
    val shape = RoundedCornerShape(30.dp)
    val transition = rememberInfiniteTransition(label = "liseré")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (animatedBorder) 12000 else 1, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            palette.surfaceHigh.copy(alpha = if (palette.isDark) 0.96f else 1f),
                            palette.surface.copy(alpha = if (palette.isDark) 0.94f else 1f),
                        ),
                    ),
                ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val radians = Math.toRadians(angle.toDouble())
            val reach = size.maxDimension
            val start =
                Offset(
                    center.x - (cos(radians) * reach).toFloat(),
                    center.y - (sin(radians) * reach).toFloat(),
                )
            val end =
                Offset(
                    center.x + (cos(radians) * reach).toFloat(),
                    center.y + (sin(radians) * reach).toFloat(),
                )
            val brush =
                Brush.linearGradient(
                    listOf(
                        palette.cyan.copy(alpha = 0.65f),
                        palette.violet.copy(alpha = 0.35f),
                        palette.turquoise.copy(alpha = 0.5f),
                        palette.cyan.copy(alpha = 0.65f),
                    ),
                    start = start,
                    end = end,
                )
            drawRoundRect(
                brush = brush,
                cornerRadius = CornerRadius(30.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** Compteur à chiffres roulants : chaque changement glisse verticalement. */
@Composable
fun OdometerText(
    value: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            (
                slideInVertically(tween(380, easing = FastOutSlowInEasing)) { height -> (height * 0.6f).toInt() } +
                    fadeIn(tween(300))
            ) togetherWith
                (
                    slideOutVertically(tween(380, easing = FastOutSlowInEasing)) { height -> (-height * 0.6f).toInt() } +
                        fadeOut(tween(220))
                )
        },
        label = "odometre",
        modifier = modifier,
    ) { text ->
        Text(text = text, style = style, color = color, maxLines = 1)
    }
}

/** Onde de choc jouée au franchissement d'un palier. */
@Composable
fun Shockwave(
    play: Boolean,
    modifier: Modifier = Modifier,
    color: Color? = null,
) {
    val palette = LocalOrbitPalette.current
    val tint = color ?: palette.cyan
    val progress = remember { Animatable(0f) }
    LaunchedEffect(play) {
        if (play) {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(1400, easing = LinearOutSlowInEasing))
        }
    }
    Canvas(modifier) {
        val value = progress.value
        repeat(3) { index ->
            val local = (value - index * 0.16f).coerceIn(0f, 1f)
            if (local > 0f && local < 1f) {
                drawCircle(
                    color = tint.copy(alpha = (1f - local) * 0.35f),
                    radius = size.minDimension * (0.24f + 0.30f * local),
                    center = center,
                    style = Stroke(width = (2.6f - 2f * local).dp.toPx()),
                )
            }
        }
    }
}

/** Barre de progression segmentée, façon console orbitale. */
@Composable
fun SegmentedProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    segments: Int = 24,
    height: Dp = 10.dp,
) {
    val palette = LocalOrbitPalette.current
    val safe = progress.coerceIn(0f, 1f)
    val filled = safe * segments
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(segments) { index ->
            val fill = (filled - index).coerceIn(0f, 1f)
            val background =
                when {
                    fill >= 0.99f -> Brush.horizontalGradient(listOf(palette.cyan, palette.violet))
                    fill <= 0.01f ->
                        Brush.horizontalGradient(
                            listOf(palette.ringTrack.copy(alpha = 0.9f), palette.ringTrack.copy(alpha = 0.9f)),
                        )
                    else ->
                        Brush.horizontalGradient(
                            listOf(palette.cyan.copy(alpha = fill), palette.violet.copy(alpha = fill)),
                        )
                }
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(height)
                        .clip(RoundedCornerShape(50))
                        .background(background),
            )
        }
    }
}

/** Pastille lumineuse avec halo, réutilisée dans les en-têtes. */
@Composable
fun GlowDot(
    color: Color,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(size)) {
        drawCircle(
            brush =
                Brush.radialGradient(
                    listOf(color.copy(alpha = 0.5f), Color.Transparent),
                    center = center,
                    radius = this.size.minDimension,
                ),
            radius = this.size.minDimension,
            center = center,
        )
        drawCircle(color = color, radius = this.size.minDimension * 0.28f, center = center)
    }
}

/** Petit badge de tendance (+12 %, -4 %). */
@Composable
fun TrendBadge(
    text: String,
    positive: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    val tint = if (positive) palette.turquoise else palette.warning
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(50))
                .background(tint.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text = text, style = androidx.compose.material3.MaterialTheme.typography.labelMedium, color = tint)
    }
}

/** Trait lumineux décoratif. */
@Composable
fun GlowDivider(modifier: Modifier = Modifier) {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            palette.cyan.copy(alpha = 0.5f),
                            palette.violet.copy(alpha = 0.4f),
                            Color.Transparent,
                        ),
                    ),
                ),
    )
}

/**
 * Micro-interaction : léger rebond élastique à l'appui. La lecture de l'état
 * se fait dans graphicsLayer (phase de dessin) pour éviter de recomposer.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec =
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        label = "appui",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Bouton d'action principal : dégradé vibrant, halo pulsant, icône animée.
 * Retour haptique fourni par l'appelant.
 */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    glyph: Glyph? = null,
) {
    val palette = LocalOrbitPalette.current
    val interaction = remember { MutableInteractionSource() }
    val transition = rememberInfiniteTransition(label = "action")
    val halo by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "halo",
    )
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier =
            modifier
                .pressScale(interaction)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(palette.cyan, palette.violet, palette.turquoise),
                    ),
                )
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 22.dp, vertical = 17.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.White.copy(alpha = 0.16f * halo), Color.Transparent),
                        ),
                    ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.size(10.dp))
            }
            if (glyph != null) {
                GlyphIcon(glyph, palette.onAccent, Modifier.size(20.dp), strokeWidth = 2f)
                Spacer(Modifier.size(10.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = palette.onAccent,
            )
        }
    }
}

/** Vrai si l'utilisateur a demandé la suppression des animations dans Android. */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * Animation décorative en boucle (0..1). Figée quand les animations système
 * sont désactivées : plus aucun cycle d'animation, donc aucune batterie
 * consommée pour du décor.
 */
@Composable
fun rememberDecorativeMotion(
    label: String,
    periodMillis: Int,
    reverse: Boolean = false,
    restingValue: Float = 0.5f,
): State<Float> {
    if (LocalReduceMotion.current) return remember { mutableStateOf(restingValue) }
    val transition = rememberInfiniteTransition(label = label)
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(periodMillis, easing = LinearEasing),
                repeatMode = if (reverse) RepeatMode.Reverse else RepeatMode.Restart,
            ),
        label = label,
    )
}
