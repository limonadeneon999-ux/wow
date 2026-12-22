package com.orbit.pedometer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbit.pedometer.ui.theme.LocalOrbitPalette
import kotlin.math.cos
import kotlin.math.sin

/** Petit emblème orbital, réutilisé dans l'en-tête et les écrans. */
@Composable
fun BrandMark(
    diameter: Dp = 30.dp,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Canvas(modifier.size(diameter)) {
        val stroke = this.size.minDimension * 0.10f
        val radius = this.size.minDimension / 2f - stroke
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(
            brush =
                Brush.sweepGradient(
                    0f to palette.cyan,
                    0.45f to palette.violet,
                    0.8f to palette.turquoise,
                    1f to palette.cyan,
                    center = center,
                ),
            radius = radius,
            center = center,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        val angle = Math.toRadians(-55.0)
        drawCircle(
            color = Color.White,
            radius = stroke * 1.15f,
            center =
                Offset(
                    center.x + radius * cos(angle).toFloat(),
                    center.y + radius * sin(angle).toFloat(),
                ),
        )
    }
}

@Composable
fun OrbitWordmark(modifier: Modifier = Modifier) {
    val palette = LocalOrbitPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BrandMark(28.dp)
        Text(
            text = "ORBIT",
            style =
                MaterialTheme.typography.titleLarge.copy(
                    letterSpacing = 6.sp,
                    fontSize = 17.sp,
                ),
            color = palette.textPrimary,
        )
    }
}
