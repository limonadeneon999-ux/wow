package dev.cellguard.app.ui.screens.activity

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cellguard.app.core.model.JournalEntry
import dev.cellguard.app.ui.components.CgSnackbar
import dev.cellguard.app.ui.components.EmptyState
import dev.cellguard.app.ui.components.FilterChip
import dev.cellguard.app.ui.components.IconAction
import dev.cellguard.app.ui.components.ScreenHeader
import dev.cellguard.app.ui.icons.CgIcons
import dev.cellguard.app.ui.theme.LocalCgPalette
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun ActivityScreen(
    state: ActivityUiState,
    onFilter: (JournalFilter) -> Unit,
    onClear: () -> Unit,
    onDismissMessage: () -> Unit,
    exportText: suspend () -> String,
    onExported: (Boolean) -> Unit,
) {
    val palette = LocalCgPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(pending.toByteArray()) }
                }.isSuccess
            }
            onExported(ok)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreenHeader(
                    title = "Activité",
                    subtitle = "${state.entries.size} événement${if (state.entries.size > 1) "s" else ""}",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconAction(CgIcons.Share, "Exporter") {
                                scope.launch {
                                    pending = exportText()
                                    launcher.launch("cellguard-journal.txt")
                                }
                            }
                            IconAction(CgIcons.Delete, "Effacer") { onClear() }
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip("Tout", state.filter == JournalFilter.ALL) { onFilter(JournalFilter.ALL) }
                    FilterChip("Succès", state.filter == JournalFilter.SUCCESS) { onFilter(JournalFilter.SUCCESS) }
                    FilterChip("Échecs", state.filter == JournalFilter.FAILED) { onFilter(JournalFilter.FAILED) }
                }
            }

            if (state.entries.isEmpty()) {
                EmptyState(
                    icon = CgIcons.History,
                    title = "Aucune activité",
                    message = "Les modifications de règles apparaîtront ici.",
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 118.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                var currentDay = ""
                state.entries.forEach { entry ->
                    val day = dayLabel(entry.timestamp)
                    if (day != currentDay) {
                        currentDay = day
                        item(key = "header-$day-${entry.id}") {
                            Text(
                                text = day.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.textMuted,
                                modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 4.dp),
                            )
                        }
                    }
                    item(key = entry.id) { JournalRow(entry) }
                }
            }
        }

        CgSnackbar(
            message = state.message,
            onDismiss = onDismissMessage,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
        )
    }
}

@Composable
private fun JournalRow(entry: JournalEntry) {
    val palette = LocalCgPalette.current
    val tone = if (entry.success) palette.success else palette.danger
    val time = remember(entry.timestamp) {
        SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(entry.timestamp))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tone.copy(alpha = 0.12f))
                .border(1.dp, tone.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (entry.success) CgIcons.Check else CgIcons.Warning,
                contentDescription = null,
                tint = tone,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.label,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.detail,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = actionLabel(entry.action),
                style = MaterialTheme.typography.labelSmall,
                color = tone,
            )
            Text(
                text = time,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
            )
        }
    }
}

private fun actionLabel(action: String): String = when (action) {
    "BLOCK" -> "BLOQUÉE"
    "ALLOW" -> "AUTORISÉE"
    "BLOCK_BULK" -> "BLOCAGE"
    "ALLOW_BULK" -> "AUTORISATION"
    "PANIC" -> "URGENCE"
    "APPLY" -> "MOTEUR"
    "INSTALL" -> "MODULE"
    else -> action
}

private fun dayLabel(timestamp: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = timestamp }
    val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
    val dayOfYearNow = now.get(Calendar.DAY_OF_YEAR)
    val dayOfYearThen = then.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayOfYearNow == dayOfYearThen -> "Aujourd'hui"
        sameYear && dayOfYearNow - dayOfYearThen == 1 -> "Hier"
        else -> SimpleDateFormat("d MMMM yyyy", Locale.FRANCE).format(Date(timestamp))
    }
}
