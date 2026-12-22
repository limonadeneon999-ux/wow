package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.R
import com.orbit.pedometer.ui.components.Glyph
import com.orbit.pedometer.ui.components.GlyphIcon
import com.orbit.pedometer.ui.components.OrbitBackground
import com.orbit.pedometer.ui.components.OrbitButton
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.OrbitWordmark
import com.orbit.pedometer.ui.theme.LocalOrbitPalette

/**
 * Bienvenue du premier lancement : trois promesses vérifiables, aucune
 * inscription, aucun engagement. Le bouton mène à l'accueil où la permission
 * de reconnaissance d'activité est demandée explicitement.
 */
@Composable
fun WelcomeScreen(
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current

    OrbitBackground(modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OrbitWordmark()
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.welcome_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(24.dp))

            OrbitCard {
                WelcomePoint(
                    glyph = Glyph.TARGET,
                    title = stringResource(R.string.welcome_point_sensor_title),
                    body = stringResource(R.string.welcome_point_sensor_body),
                    tint = palette.cyan,
                )
                Spacer(Modifier.height(14.dp))
                WelcomePoint(
                    glyph = Glyph.INFO,
                    title = stringResource(R.string.welcome_point_offline_title),
                    body = stringResource(R.string.welcome_point_offline_body),
                    tint = palette.violet,
                )
                Spacer(Modifier.height(14.dp))
                WelcomePoint(
                    glyph = Glyph.STAR,
                    title = stringResource(R.string.welcome_point_control_title),
                    body = stringResource(R.string.welcome_point_control_body),
                    tint = palette.turquoise,
                )
            }

            Spacer(Modifier.height(24.dp))

            OrbitButton(
                text = stringResource(R.string.welcome_start),
                onClick = onStart,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.welcome_footnote),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun WelcomePoint(
    glyph: Glyph,
    title: String,
    body: String,
    tint: androidx.compose.ui.graphics.Color,
) {
    val palette = LocalOrbitPalette.current
    Row(verticalAlignment = Alignment.Top) {
        GlyphIcon(glyph, tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
    }
}
