package com.orbit.pedometer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import com.orbit.pedometer.ui.theme.StepCounterStyle
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f

/**
 * Compteur circulaire : arc dégradé animé, halo respirant, graduations et
 * tête lumineuse. Aucune animation infinie coûteuse : uniquement deux valeurs
 * dérivées, recalculées à l'image.
 */
@Composable
fun OrbitRing(
    steps: Long,
    goal: Int,
    modifier: Modifier = Modifier,
    celebrate: Boolean = false,
    pulseKey: Int = 0,
) {
    val palette = LocalOrbitPalette.current
    val density = LocalDensity.current
    // Recréé uniquement quand les pas ou l'objectif changent : une simple
    // recomposition (thème, minute, bannière) ne relance pas l'animation.
    val progress =
        remember(steps, goal) {
            if (goal > 0) (steps.toFloat() / goal.toFloat()).coerceIn(0f, 1f) else 0f
        }
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessLow),
        label = "progressionAnneau",
    )
    var pulse by remember { mutableStateOf(false) }
    LaunchedEffect(pulseKey) {
        if (pulseKey > 0) {
            pulse = true
            delay(1500)
            pulse = false
        }
    }

    val reduceMotion = LocalReduceMotion.current
    val rotation: Float
    val breathe: Float
    if (reduceMotion) {
        // Aucune animation infinie : valeurs fixes, même rendu, zéro réveil.
        rotation = 0f
        breathe = 1f
    } else {
        val infinite = rememberInfiniteTransition(label = "anneau")
        rotation =
            infinite.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
                label = "rotation",
            ).value
        breathe =
            infinite.animateFloat(
                initialValue = 0.45f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "respiration",
            ).value
    }

    val percentage = if (goal > 0) ((steps.toFloat() / goal) * 100f).roundToInt() else 0
    val reached = goal > 0 && steps >= goal
    val description = stringResource(R.string.ring_description, Fr.number(steps), Fr.number(goal), percentage)
    val fontScale = density.fontScale.coerceIn(1f, 1.35f)
    val stepsStyle = StepCounterStyle.copy(fontSize = (68f / fontScale).sp, lineHeight = (72f / fontScale).sp)

    val stateLabel =
        if (reached) {
            stringResource(R.string.ring_state_reached)
        } else {
            stringResource(R.string.ring_state_progress, percentage)
        }
    Box(
        modifier =
            modifier.semantics {
                contentDescription = description
                stateDescription = stateLabel
                // Les changements de valeur sont annoncés sans voler le focus.
                liveRegion = LiveRegionMode.Polite
                traversalIndex = 1f
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val stroke = size.minDimension * 0.066f
            val inset = stroke * 2.7f
            val diameter = size.minDimension - inset * 2f
            val topLeft = Offset(center.x - diameter / 2f, center.y - diameter / 2f)
            val arcSize = Size(diameter, diameter)
            val radius = diameter / 2f

            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(palette.cyan.copy(alpha = 0.13f * breathe), Color.Transparent),
                        center = center,
                        radius = size.minDimension * 0.5f,
                    ),
                radius = size.minDimension * 0.5f,
                center = center,
            )

            // Graduations
            val ticks = 60
            for (index in 0 until ticks) {
                val t = index / (ticks - 1f)
                val angle = Math.toRadians((START_ANGLE + SWEEP_ANGLE * t).toDouble())
                val outer = radius + stroke * 0.95f
                val inner = outer - if (index % 5 == 0) stroke * 0.55f else stroke * 0.26f
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                val lit = t <= animatedProgress
                drawLine(
                    color = if (lit) palette.cyan.copy(alpha = 0.6f) else palette.ringTrack.copy(alpha = 0.9f),
                    start = Offset(center.x + outer * cosA, center.y + outer * sinA),
                    end = Offset(center.x + inner * cosA, center.y + inner * sinA),
                    strokeWidth = if (index % 5 == 0) stroke * 0.15f else stroke * 0.08f,
                    cap = StrokeCap.Round,
                )
            }

            // Piste fine : une piste aussi épaisse que la progression se lisait
            // comme une pilule grise flottante sur la portion non parcourue.
            drawArc(
                color = palette.ringTrack.copy(alpha = 0.55f),
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_ANGLE,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke * 0.42f, cap = StrokeCap.Butt),
            )

            if (animatedProgress > 0.003f) {
                val brush =
                    Brush.sweepGradient(
                        0f to palette.cyan,
                        0.35f to palette.violet,
                        0.72f to palette.turquoise,
                        1f to palette.cyan,
                        center = center,
                    )
                drawArc(
                    brush = brush,
                    startAngle = START_ANGLE,
                    sweepAngle = (SWEEP_ANGLE * animatedProgress - 6f).coerceAtLeast(0f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    alpha = 0.18f,
                    // Capuchon droit : un capuchon rond dépassait de l'arc et se
                    // lisait comme une bande sombre collée à la tête.
                    style = Stroke(width = stroke * 1.95f, cap = StrokeCap.Butt),
                )
                drawArc(
                    brush = brush,
                    startAngle = START_ANGLE,
                    sweepAngle = SWEEP_ANGLE * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )

                val headAngle = Math.toRadians((START_ANGLE + SWEEP_ANGLE * animatedProgress).toDouble())
                val head =
                    Offset(
                        center.x + radius * cos(headAngle).toFloat(),
                        center.y + radius * sin(headAngle).toFloat(),
                    )
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors =
                                listOf(
                                    Color.White.copy(alpha = 0.5f),
                                    palette.cyan.copy(alpha = 0.14f),
                                    Color.Transparent,
                                ),
                            center = head,
                            radius = stroke * 2.0f,
                        ),
                    radius = stroke * 2.0f,
                    center = head,
                )
                drawCircle(color = Color.White, radius = stroke * 0.33f, center = head)
            }

            // Orbite intérieure et satellites
            drawCircle(
                color = palette.violet.copy(alpha = 0.12f),
                radius = radius * 0.80f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            val satA = Math.toRadians(rotation.toDouble())
            val satB = Math.toRadians((-rotation * 1.7f + 120f).toDouble())
            val sat1 =
                Offset(
                    center.x + (cos(satA) * radius * 0.80f).toFloat(),
                    center.y + (sin(satA) * radius * 0.80f).toFloat(),
                )
            val sat2 =
                Offset(
                    center.x + (cos(satB) * radius * 1.04f).toFloat(),
                    center.y + (sin(satB) * radius * 1.04f).toFloat(),
                )
            drawCircle(
                brush =
                    Brush.radialGradient(
                        listOf(palette.cyan.copy(alpha = 0.5f), Color.Transparent),
                        center = sat1,
                        radius = stroke * 1.5f,
                    ),
                radius = stroke * 1.5f,
                center = sat1,
            )
            drawCircle(color = palette.cyan, radius = stroke * 0.15f, center = sat1)
            drawCircle(
                brush =
                    Brush.radialGradient(
                        listOf(palette.violet.copy(alpha = 0.5f), Color.Transparent),
                        center = sat2,
                        radius = stroke * 1.2f,
                    ),
                radius = stroke * 1.2f,
                center = sat2,
            )
            drawCircle(color = palette.violet, radius = stroke * 0.12f, center = sat2)
        }

        Column(
            modifier = Modifier.fillMaxWidth(0.62f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OdometerText(
                value = Fr.number(steps),
                style = stepsStyle,
                color = palette.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.goal_of, Fr.number(goal)),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (reached) {
                                Brush.horizontalGradient(
                                    listOf(palette.turquoise.copy(alpha = 0.24f), palette.cyan.copy(alpha = 0.16f)),
                                )
                            } else {
                                Brush.horizontalGradient(
                                    listOf(palette.surfaceHigh, palette.surfaceHigh),
                                )
                            },
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (reached) palette.turquoise else palette.cyan),
                )
                Text(
                    text =
                        if (reached) {
                            "$percentage % · ${stringResource(R.string.goal_reached)}"
                        } else {
                            "$percentage %"
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (reached) palette.turquoise else palette.textSecondary,
                )
            }
        }

        if (celebrate) {
            ConfettiBurst(Modifier.fillMaxSize())
        }
        if (pulse) {
            Shockwave(play = true, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Gerbe de particules jouée une seule fois au franchissement de l'objectif. */
@Composable
fun ConfettiBurst(modifier: Modifier = Modifier) {
    val palette = LocalOrbitPalette.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = tween(1500, easing = LinearEasing))
    }
    Canvas(modifier) {
        val value = progress.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val count = 28
        repeat(count) { index ->
            val angle = (index * 360f / count + 12f) * PI / 180.0
            val distance = size.minDimension * (0.30f + 0.20f * value)
            val position =
                Offset(
                    center.x + (cos(angle) * distance).toFloat(),
                    center.y + (sin(angle) * distance).toFloat(),
                )
            val color =
                when (index % 3) {
                    0 -> palette.cyan
                    1 -> palette.violet
                    else -> palette.turquoise
                }
            drawCircle(
                color = color.copy(alpha = (1f - value).coerceIn(0f, 1f) * 0.9f),
                radius = size.minDimension * 0.009f * (1f - value * 0.45f),
                center = position,
            )
        }
    }
}
