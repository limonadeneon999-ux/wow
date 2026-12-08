package dev.cellguard.app.ui.screens.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.cellguard.app.BuildConfig
import dev.cellguard.app.core.model.BlockMode
import dev.cellguard.app.core.model.ThemeMode
import dev.cellguard.app.ui.components.CgButton
import dev.cellguard.app.ui.components.CgCard
import dev.cellguard.app.ui.components.CgSnackbar
import dev.cellguard.app.ui.components.ButtonTone
import dev.cellguard.app.ui.components.ScreenHeader
import dev.cellguard.app.ui.components.SectionLabel
import dev.cellguard.app.ui.components.SegmentedControl
import dev.cellguard.app.ui.icons.CgIcons
import dev.cellguard.app.ui.theme.CgAccents
import dev.cellguard.app.ui.theme.LocalCgPalette

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onTheme: (ThemeMode) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onProtectSystem: (Boolean) -> Unit,
    onShowSystemComponents: (Boolean) -> Unit,
    onConfirmBulk: (Boolean) -> Unit,
    onBlockMode: (BlockMode) -> Unit,
    onApply: () -> Unit,
    onRestartDaemon: () -> Unit,
    onSelfTest: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onInstall: () -> Unit,
    onPanic: () -> Unit,
    onDismissMessage: () -> Unit,
    onDismissSelfTest: () -> Unit,
) {
    val palette = LocalCgPalette.current
    var confirmPanic by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 118.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ScreenHeader(
                    title = "Réglages",
                    subtitle = "Moteur, apparence et récupération",
                )
            }

            item {
                SettingsGroup(title = "Apparence") {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Text("Thème", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                        Spacer(Modifier.height(10.dp))
                        SegmentedControl(
                            options = listOf(
                                ThemeMode.SYSTEM.name to "Système",
                                ThemeMode.LIGHT.name to "Clair",
                                ThemeMode.DARK.name to "Sombre",
                            ),
                            selected = state.settings.themeMode.name,
                            onSelect = { onTheme(ThemeMode.valueOf(it)) },
                        )
                    }
                    DividerLine()
                    SwitchRow(
                        title = "Couleurs dynamiques",
                        subtitle = "Adapter la palette au fond d'écran (Android 12+)",
                        checked = state.settings.dynamicColor,
                        onCheckedChange = onDynamicColor,
                    )
                }
            }

            item {
                SettingsGroup(title = "Moteur") {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Text("Mode de blocage", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Rejet immédiat : les applications échouent vite. " +
                                "Silencieux : les paquets sont ignorés sans réponse.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.height(10.dp))
                        SegmentedControl(
                            options = listOf(
                                BlockMode.REJECT.wire to "Rejet",
                                BlockMode.DROP.wire to "Silencieux",
                            ),
                            selected = state.rules.mode.wire,
                            onSelect = { wire -> BlockMode.fromWire(wire)?.let(onBlockMode) },
                        )
                    }
                    DividerLine()
                    SwitchRow(
                        title = "Protéger les applications système",
                        subtitle = "Empêche de bloquer les composants critiques",
                        checked = state.settings.protectSystemApps,
                        onCheckedChange = onProtectSystem,
                    )
                    DividerLine()
                    SwitchRow(
                        title = "Afficher les composants système",
                        subtitle = "Inclure les services sans icône dans la liste",
                        checked = state.settings.showSystemComponents,
                        onCheckedChange = onShowSystemComponents,
                    )
                    DividerLine()
                    SwitchRow(
                        title = "Confirmer les actions groupées",
                        subtitle = "Demander confirmation avant un blocage massif",
                        checked = state.settings.confirmBulkActions,
                        onCheckedChange = onConfirmBulk,
                    )
                }
            }

            item {
                SettingsGroup(title = "Synchronisation") {
                    ActionRow(
                        title = "Appliquer les règles",
                        subtitle = "Réappliquer la configuration et vérifier le moteur",
                        icon = CgIcons.Refresh,
                        onClick = onApply,
                    )
                    DividerLine()
                    ActionRow(
                        title = "Redémarrer le démon",
                        subtitle = "Relancer le service de persistance",
                        icon = CgIcons.Power,
                        onClick = onRestartDaemon,
                    )
                    DividerLine()
                    ActionRow(
                        title = "Auto-test du moteur",
                        subtitle = "Vérifier iptables, ip6tables et le support UID",
                        icon = CgIcons.ShieldCheck,
                        onClick = onSelfTest,
                    )
                    DividerLine()
                    ActionRow(
                        title = "Diagnostic complet",
                        subtitle = "Interfaces, règles, erreurs et export",
                        icon = CgIcons.Terminal,
                        onClick = onOpenDiagnostics,
                    )
                }
            }

            if (!state.status.moduleInstalled) {
                item {
                    CgCard {
                        Text("Module manquant", style = MaterialTheme.typography.titleSmall, color = palette.warning)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Le module Magisk est nécessaire pour appliquer les règles au niveau réseau.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        CgButton(
                            text = "Installer le moteur",
                            icon = CgIcons.Download,
                            onClick = onInstall,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                SettingsGroup(title = "Récupération") {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            "Arrêt d'urgence",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Supprime uniquement les règles CELLGUARD. Les règles d'Android et des autres modules restent intactes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        CgButton(
                            text = "Désactiver toutes les restrictions",
                            icon = CgIcons.Warning,
                            tone = ButtonTone.Danger,
                            onClick = { confirmPanic = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                SettingsGroup(title = "À propos") {
                    ActionRow(
                        title = "CELLGUARD",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} · moteur ${state.status.version.ifBlank { "—" }}",
                        icon = CgIcons.Shield,
                        onClick = {},
                    )
                    DividerLine()
                    ActionRow(
                        title = "Mode de fonctionnement",
                        subtitle = "iptables / ip6tables, chaînes dédiées, UID Android",
                        icon = CgIcons.Info,
                        onClick = {},
                    )
                }
            }
        }

        CgSnackbar(
            message = state.message,
            onDismiss = onDismissMessage,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
        )

        if (confirmPanic) {
            AlertDialog(
                onDismissRequest = { confirmPanic = false },
                containerColor = palette.surfaceElevated,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Désactiver la protection ?", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Text(
                        "Toutes les règles CELLGUARD seront supprimées et les applications retrouveront l'accès aux données mobiles.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmPanic = false
                        onPanic()
                    }) { Text("Désactiver", color = palette.danger, fontWeight = FontWeight.SemiBold) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmPanic = false }) { Text("Annuler", color = palette.textSecondary) }
                },
            )
        }

        state.selfTestReport?.let { report ->
            AlertDialog(
                onDismissRequest = onDismissSelfTest,
                containerColor = palette.surfaceElevated,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Auto-test", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Text(
                        text = report,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismissSelfTest) { Text("Fermer", color = palette.accent) }
                },
            )
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column {
        SectionLabel(title, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        CgCard(padding = PaddingValues(0.dp)) { content() }
    }
}

@Composable
private fun DividerLine() {
    val palette = LocalCgPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .height(1.dp)
            .background(palette.outline.copy(alpha = 0.6f))
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalCgPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CgAccents.Turquoise,
                uncheckedThumbColor = palette.textMuted,
                uncheckedTrackColor = palette.trackOff,
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val palette = LocalCgPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(palette.surfaceSunken),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        Icon(CgIcons.ChevronRight, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
    }
}
