package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbit.pedometer.R
import com.orbit.pedometer.domain.Fr
import com.orbit.pedometer.ui.OrbitUiState
import com.orbit.pedometer.ui.components.OrbitButton
import com.orbit.pedometer.ui.components.OrbitRing
import com.orbit.pedometer.ui.theme.LocalOrbitPalette

/**
 * Mode focus : uniquement l'anneau et les pas du jour, sans navigation ni
 * cartes. Pensé pour poser le téléphone sur un bureau ou pour une marche.
 */
@Composable
fun FocusScreen(
    state: OrbitUiState,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            OrbitRing(
                steps = state.todaySteps,
                goal = state.goal,
                modifier = Modifier.size(300.dp),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = Fr.dayMessage(state.todaySteps, state.goal, state.hasRecordToday),
                style = MaterialTheme.typography.titleMedium,
                color = palette.textSecondary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.focus_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }
        OrbitButton(
            text = stringResource(R.string.focus_exit),
            onClick = onExit,
            filled = false,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp),
        )
    }
}
