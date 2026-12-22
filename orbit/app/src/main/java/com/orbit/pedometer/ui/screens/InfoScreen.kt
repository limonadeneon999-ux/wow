package com.orbit.pedometer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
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
import com.orbit.pedometer.domain.ChangelogEntry
import com.orbit.pedometer.domain.InfoSection
import com.orbit.pedometer.ui.components.OrbitCard
import com.orbit.pedometer.ui.components.OrbitIconButton
import com.orbit.pedometer.ui.theme.LocalOrbitPalette

/** Écran de lecture : sections titrées, sans interaction autre que le retour. */
@Composable
fun InfoScreen(
    title: String,
    sections: List<InfoSection>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    footer: String? = null,
) {
    val palette = LocalOrbitPalette.current
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OrbitIconButton(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.back),
                onClick = onBack,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        Spacer(Modifier.height(14.dp))
        sections.forEach { section ->
            OrbitCard {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.cyan,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = section.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        footer?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
            )
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Journal des versions : une carte par version, la plus récente en tête. */
@Composable
fun ChangelogScreen(
    entries: List<ChangelogEntry>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalOrbitPalette.current
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OrbitIconButton(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.back),
                onClick = onBack,
            )
            Text(
                text = stringResource(R.string.changelog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        Spacer(Modifier.height(14.dp))
        entries.forEach { entry ->
            OrbitCard {
                Text(
                    text = stringResource(R.string.changelog_version, entry.version),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.cyan,
                )
                Text(
                    text = entry.date,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
                Spacer(Modifier.height(8.dp))
                entry.items.forEach { item ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            text = "• ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.violet,
                        )
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}
