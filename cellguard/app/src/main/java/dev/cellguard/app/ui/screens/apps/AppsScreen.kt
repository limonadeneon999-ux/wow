package dev.cellguard.app.ui.screens.apps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.cellguard.app.core.model.AppEntry
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.util.AppFilter
import dev.cellguard.app.core.util.AppScope
import dev.cellguard.app.core.util.AppSort
import dev.cellguard.app.ui.components.explain
import dev.cellguard.app.ui.components.AppIcon
import dev.cellguard.app.ui.components.AppRow
import dev.cellguard.app.ui.components.CgButton
import dev.cellguard.app.ui.components.CgSnackbar
import dev.cellguard.app.ui.components.ButtonTone
import dev.cellguard.app.ui.components.EmptyState
import dev.cellguard.app.ui.components.FilterChip
import dev.cellguard.app.ui.components.IconAction
import dev.cellguard.app.ui.components.SearchField
import dev.cellguard.app.ui.components.ScreenHeader
import dev.cellguard.app.ui.icons.CgIcons
import dev.cellguard.app.ui.theme.CgAccents
import dev.cellguard.app.ui.theme.LocalCgPalette

@Composable
fun AppsScreen(
    state: AppsUiState,
    onQuery: (String) -> Unit,
    onFilter: (AppFilter) -> Unit,
    onScope: (AppScope) -> Unit,
    onSort: (AppSort) -> Unit,
    onToggle: (AppEntry, Boolean) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onClick: (AppEntry) -> Unit,
    onSelectAllVisible: () -> Unit,
    onClearSelection: () -> Unit,
    onBulkRequest: (Boolean, Set<String>) -> Unit,
    onBulkConfirm: () -> Unit,
    onBulkCancel: () -> Unit,
    onUndo: () -> Unit,
    onDismissMessage: () -> Unit,
    onShowDetails: (AppEntry) -> Unit,
    onHideDetails: () -> Unit,
    isProtected: (AppEntry) -> Boolean,
) {
    val palette = LocalCgPalette.current
    var menuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var scopeMenuOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreenHeader(
                    title = "Applications",
                    subtitle = "${state.filtered.size} affichée${if (state.filtered.size > 1) "s" else ""} · " +
                        "${state.apps.count { it.packageName in state.blocked }} bloquée" +
                        if (state.apps.count { it.packageName in state.blocked } > 1) "s" else "",
                    trailing = {
                        Box {
                            IconAction(CgIcons.MoreVert, "Options") { menuOpen = true }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Tout autoriser", style = MaterialTheme.typography.bodyMedium) },
                                    onClick = {
                                        menuOpen = false
                                        onBulkRequest(false, state.filtered.map { it.packageName }.toSet())
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Tout bloquer", style = MaterialTheme.typography.bodyMedium) },
                                    onClick = {
                                        menuOpen = false
                                        onBulkRequest(true, state.filtered.map { it.packageName }.toSet())
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Sélection multiple", style = MaterialTheme.typography.bodyMedium) },
                                    onClick = {
                                        menuOpen = false
                                        onSelectAllVisible()
                                    },
                                )
                            }
                        }
                    },
                )
                if (state.rules.enabled && state.protection != ProtectionState.ACTIVE) {
                    ProtectionBanner(state.protection, state.protectionIssue, state.lastError)
                }
                SearchField(
                    value = state.query,
                    onValueChange = onQuery,
                    placeholder = "Rechercher une application",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip("Toutes", state.filter == AppFilter.ALL) { onFilter(AppFilter.ALL) }
                    FilterChip("Bloquées", state.filter == AppFilter.BLOCKED) { onFilter(AppFilter.BLOCKED) }
                    FilterChip("Autorisées", state.filter == AppFilter.ALLOWED) { onFilter(AppFilter.ALLOWED) }
                    Spacer(Modifier.weight(1f))
                    Box {
                        IconAction(
                            icon = CgIcons.Sort,
                            contentDescription = "Trier",
                        ) { sortMenuOpen = true }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            SortItem("Nom (A-Z)", AppSort.NAME, state.sort) { onSort(it); sortMenuOpen = false }
                            SortItem("Bloquées d'abord", AppSort.BLOCKED_FIRST, state.sort) { onSort(it); sortMenuOpen = false }
                            SortItem("Autorisées d'abord", AppSort.ALLOWED_FIRST, state.sort) { onSort(it); sortMenuOpen = false }
                        }
                    }
                    Box {
                        IconAction(icon = CgIcons.Filter, contentDescription = "Portée") { scopeMenuOpen = true }
                        DropdownMenu(expanded = scopeMenuOpen, onDismissRequest = { scopeMenuOpen = false }) {
                            ScopeItem("Toutes", AppScope.ALL, state.scope) { onScope(it); scopeMenuOpen = false }
                            ScopeItem("Utilisateur", AppScope.USER, state.scope) { onScope(it); scopeMenuOpen = false }
                            ScopeItem("Système", AppScope.SYSTEM, state.scope) { onScope(it); scopeMenuOpen = false }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = state.selectionMode,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                SelectionBar(
                    count = state.selected.size,
                    onBlock = { onBulkRequest(true, state.selected) },
                    onAllow = { onBulkRequest(false, state.selected) },
                    onSelectAll = onSelectAllVisible,
                    onClose = onClearSelection,
                )
            }

            if (state.filtered.isEmpty() && !state.loading) {
                EmptyState(
                    icon = CgIcons.Search,
                    title = "Aucune application",
                    message = "Ajustez la recherche ou les filtres.",
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 118.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(items = state.filtered, key = { it.packageName }) { entry ->
                    AppRow(
                        entry = entry,
                        blocked = entry.packageName in state.blocked,
                        pending = state.protection == ProtectionState.PENDING,
                        locked = isProtected(entry),
                        selected = entry.packageName in state.selected,
                        selectionMode = state.selectionMode,
                        onToggle = { allow -> onToggle(entry, allow) },
                        onClick = { onClick(entry) },
                        onLongClick = { onLongPress(entry) },
                    )
                }
            }
        }

        CgSnackbar(
            message = state.message,
            onDismiss = onDismissMessage,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
            actionLabel = if (state.undo != null) "Annuler" else null,
            onAction = onUndo,
        )

        state.pendingBulk?.let { bulk ->
            AlertDialog(
                onDismissRequest = onBulkCancel,
                containerColor = palette.surfaceElevated,
                shape = RoundedCornerShape(24.dp),
                title = {
                    Text(
                        text = if (bulk.block) "Bloquer ${bulk.packages.size} applications ?" else "Autoriser ${bulk.packages.size} applications ?",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                },
                text = {
                    Text(
                        text = if (bulk.block) {
                            "Leur accès aux données mobiles sera coupé. Le Wi-Fi reste disponible et les autres applications ne sont pas affectées."
                        } else {
                            "Ces applications pourront de nouveau utiliser les données mobiles."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                },
                confirmButton = {
                    TextButton(onClick = onBulkConfirm) {
                        Text(
                            text = if (bulk.block) "Bloquer" else "Autoriser",
                            color = if (bulk.block) palette.danger else palette.accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = onBulkCancel) {
                        Text("Annuler", color = palette.textSecondary)
                    }
                },
            )
        }

        state.details?.let { entry ->
            AppDetailsDialog(
                entry = entry,
                blocked = entry.packageName in state.blocked,
                locked = isProtected(entry),
                onToggle = { allow ->
                    onToggle(entry, allow)
                    onHideDetails()
                },
                onDismiss = onHideDetails,
            )
        }
    }
}

@Composable
private fun SortItem(label: String, value: AppSort, selected: AppSort, onClick: (AppSort) -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (value == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        },
        onClick = { onClick(value) },
    )
}

@Composable
private fun ScopeItem(label: String, value: AppScope, selected: AppScope, onClick: (AppScope) -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (value == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        },
        onClick = { onClick(value) },
    )
}

@Composable
private fun ProtectionBanner(state: ProtectionState, issue: ProtectionIssue?, lastError: String?) {
    val palette = LocalCgPalette.current
    val (text, tone) = when (state) {
        ProtectionState.CHECKING ->
            "Vérification du noyau en cours…" to palette.textMuted
        ProtectionState.PENDING ->
            (issue.explain() ?: "Configuration enregistrée : le moteur ne l'a pas encore appliquée.") to palette.warning
        ProtectionState.ERROR -> {
            val message = issue.explain()
                ?: if (lastError != null) {
                    "La dernière application a échoué. Les règles précédentes sont conservées ; consultez le diagnostic."
                } else {
                    "Les règles du noyau ne correspondent pas à la configuration. Consultez le diagnostic."
                }
            message to palette.danger
        }
        else -> return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tone.copy(alpha = 0.10f))
            .border(1.dp, tone.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (state == ProtectionState.ERROR) CgIcons.Warning else CgIcons.CellSignal,
            contentDescription = null,
            tint = tone,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onBlock: () -> Unit,
    onAllow: () -> Unit,
    onSelectAll: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalCgPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CgAccents.Turquoise.copy(alpha = 0.10f))
            .border(1.dp, CgAccents.Turquoise.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "$count sélectionnée${if (count > 1) "s" else ""}",
            style = MaterialTheme.typography.labelLarge,
            color = palette.textPrimary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "Tout",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = CgAccents.Turquoise,
            modifier = Modifier.clickable(onClick = onSelectAll).padding(6.dp),
        )
        Text(
            text = "Bloquer",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.danger,
            modifier = Modifier.clickable(onClick = onBlock).padding(6.dp),
        )
        Text(
            text = "Autoriser",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.accent,
            modifier = Modifier.clickable(onClick = onAllow).padding(6.dp),
        )
        Icon(
            imageVector = CgIcons.Close,
            contentDescription = "Quitter la sélection",
            tint = palette.textMuted,
            modifier = Modifier.size(18.dp).clickable(onClick = onClose),
        )
    }
}

@Composable
private fun AppDetailsDialog(
    entry: AppEntry,
    blocked: Boolean,
    locked: Boolean,
    onToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalCgPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        shape = RoundedCornerShape(26.dp),
        title = null,
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(packageName = entry.packageName, label = entry.label, size = 54.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = entry.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                DetailLine("UID", entry.uid.toString())
                DetailLine("Type", if (entry.isSystem) "Application système" else "Application utilisateur")
                DetailLine("Version", entry.versionName ?: "—")
                DetailLine("targetSdk", entry.targetSdk.toString())
                DetailLine("État", if (blocked) "Bloquée (cellulaire)" else "Autorisée (cellulaire)")
                if (entry.sharedUid) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Cet UID est partagé avec d'autres applications : la règle s'applique à toutes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.warning,
                    )
                }
                if (locked) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Composant protégé : modification impossible depuis l'application.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
                Spacer(Modifier.height(18.dp))
                if (!locked) {
                    CgButton(
                        text = if (blocked) "Autoriser les données mobiles" else "Bloquer les données mobiles",
                        icon = if (blocked) CgIcons.Check else CgIcons.SignalOff,
                        tone = if (blocked) ButtonTone.Primary else ButtonTone.Danger,
                        onClick = { onToggle(blocked) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fermer", color = palette.textSecondary)
            }
        },
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    val palette = LocalCgPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = palette.textSecondary,
        )
    }
}
