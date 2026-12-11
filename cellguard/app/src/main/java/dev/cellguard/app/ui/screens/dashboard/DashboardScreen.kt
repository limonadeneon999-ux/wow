package dev.cellguard.app.ui.screens.dashboard

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.NetInfo
import dev.cellguard.app.core.model.ProtectionIssue
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.Transport
import dev.cellguard.app.ui.components.CgButton
import dev.cellguard.app.ui.components.CgCard
import dev.cellguard.app.ui.components.CgSnackbar
import dev.cellguard.app.ui.components.ButtonTone
import dev.cellguard.app.ui.components.GuardSwitch
import dev.cellguard.app.ui.components.InfoBanner
import dev.cellguard.app.ui.components.ProtectionRing
import dev.cellguard.app.ui.components.PulsingDot
import dev.cellguard.app.ui.components.ScreenHeader
import dev.cellguard.app.ui.components.SectionLabel
import dev.cellguard.app.ui.components.explain
import dev.cellguard.app.ui.components.shortLabel
import dev.cellguard.app.ui.components.StatusPill
import dev.cellguard.app.ui.icons.CgIcons
import dev.cellguard.app.ui.theme.CgAccents
import dev.cellguard.app.ui.theme.LocalCgPalette
import dev.cellguard.app.ui.theme.SpaceGrotesk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val COUNTER_ISSUES = setOf(
    ProtectionIssue.RULES_MISMATCH,
    ProtectionIssue.JUMP_MISSING,
    ProtectionIssue.UID_MISMATCH,
    ProtectionIssue.RESIDUAL_RULES,
)

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onRefresh: () -> Unit,
    onToggleProtection: (Boolean) -> Unit,
    onApply: () -> Unit,
    onInstall: () -> Unit,
    onPanic: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    val palette = LocalCgPalette.current
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 118.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ScreenHeader(
                    title = "CELLGUARD",
                    subtitle = "Pare-feu cellulaire par application",
                    trailing = {
                        StatusPill(
                            text = when (state.rootAvailable) {
                                true -> "ROOT"
                                false -> "SANS ROOT"
                                null -> "VÉRIFICATION"
                            },
                            color = when (state.rootAvailable) {
                                true -> CgAccents.Turquoise
                                false -> palette.danger
                                null -> palette.textMuted
                            },
                            icon = if (state.rootAvailable == true) CgIcons.Lock else CgIcons.Warning,
                        )
                    },
                )
            }

            item {
                HeroCard(
                    state = state,
                    onToggleProtection = onToggleProtection,
                    onRefresh = onRefresh,
                    onApply = onApply,
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = "Autorisées",
                        value = state.allowedCount,
                        accent = palette.success,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Bloquées",
                        value = state.blockedCount,
                        accent = palette.danger,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Total",
                        value = state.total,
                        accent = palette.accentAlt,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item { NetworkCard(network = state.network) }

            item {
                EngineCard(
                    status = state.status,
                    busy = state.busy,
                    onApply = onApply,
                    onPanic = onPanic,
                    onOpenDiagnostics = onOpenDiagnostics,
                )
            }

            if (state.rootAvailable == false) {
                item {
                    InfoBanner(
                        text = "L'accès superutilisateur est refusé. Accordez-le dans Magisk pour activer le moteur.",
                        tone = palette.danger,
                    )
                }
            }

            if (state.rootAvailable == true && !state.status.moduleInstalled) {
                item { InstallCard(installing = state.installing, onInstall = onInstall) }
            }

            if (state.status.warnings.contains("no_cell_interface")) {
                item {
                    InfoBanner(
                        text = "Aucune interface cellulaire active : les règles existantes restent en place et s'appliqueront au retour des données mobiles.",
                        tone = palette.warning,
                    )
                }
            }

            if (state.protection == ProtectionState.ERROR) {
                item {
                    InfoBanner(
                        text = buildString {
                            append(state.protectionIssue.explain() ?: "L'état des règles ne peut pas être vérifié.")
                            if (state.protectionIssue in COUNTER_ISSUES) {
                                append(
                                    " Noyau : ${state.status.rulesV4} règle(s) IPv4, " +
                                        "${state.status.rulesV6} IPv6, ${state.status.blockedUidCount} UID, " +
                                        "${state.status.cellInterfaces.size} interface(s)."
                                )
                            }
                            append(" Aucune modification n'est annoncée comme appliquée sans vérification.")
                        },
                        tone = palette.danger,
                    )
                }
            }

            if (state.network.subscriptionFailed) {
                item {
                    InfoBanner(
                        text = "Android ne transmet plus les changements de réseau : l'application ne peut pas savoir si le réseau a changé. " +
                            "Aucun état n'est présenté comme actuel jusqu'au rétablissement de la surveillance (nouvelle tentative automatique).",
                        tone = palette.danger,
                    )
                }
            }

            if (state.network.vpnActive) {
                item {
                    InfoBanner(
                        text = "Un VPN est actif. Le filtrage par UID s'applique au trafic direct ; le trafic relayé par le VPN peut échapper aux règles.",
                        tone = palette.warning,
                    )
                }
            }

            item {
                Text(
                    text = "Le Wi-Fi reste indépendant : seules les interfaces cellulaires sont filtrées.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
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
private fun HeroCard(
    state: DashboardUiState,
    onToggleProtection: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onApply: () -> Unit,
) {
    val palette = LocalCgPalette.current
    val protection = state.protection
    val active = protection == ProtectionState.ACTIVE
    val accent = when (protection) {
        ProtectionState.CHECKING -> palette.textSecondary
        ProtectionState.ACTIVE -> CgAccents.Turquoise
        ProtectionState.PENDING -> palette.warning
        ProtectionState.ERROR -> palette.danger
        ProtectionState.OFF -> palette.textMuted
    }
    val fraction = if (state.total == 0) 0f else state.blockedCount.toFloat() / state.total.toFloat()
    CgCard(padding = PaddingValues(0.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            CgAccents.Turquoise.copy(alpha = 0.14f),
                            CgAccents.Violet.copy(alpha = 0.08f),
                            Color.Transparent,
                        )
                    )
                )
                .padding(22.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Protection cellulaire")
                    Spacer(Modifier.width(8.dp))
                    PulsingDot(if (active) CgAccents.Turquoise else palette.textMuted)
                    Spacer(Modifier.weight(1f))
                    GuardSwitch(checked = state.rules.enabled, onCheckedChange = onToggleProtection)
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (protection) {
                                ProtectionState.CHECKING -> "VÉRIFICATION"
                                ProtectionState.ACTIVE -> "ACTIVE"
                                ProtectionState.PENDING -> "EN ATTENTE"
                                ProtectionState.ERROR -> "ERREUR"
                                ProtectionState.OFF -> "INACTIVE"
                            },
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontFamily = SpaceGrotesk,
                                letterSpacing = 1.sp,
                            ),
                            color = accent,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when (protection) {
                                ProtectionState.CHECKING -> "Lecture du noyau en cours"
                                ProtectionState.OFF -> "Aucune restriction n'est appliquée"
                                ProtectionState.ERROR -> state.protectionIssue.shortLabel()
                                ProtectionState.PENDING ->
                                    if (state.blockedCount == 0) "Aucune application bloquée pour l'instant"
                                    else "${state.blockedCount} application${if (state.blockedCount > 1) "s" else ""} enregistrée${if (state.blockedCount > 1) "s" else ""} · en attente du réseau cellulaire"
                                ProtectionState.ACTIVE ->
                                    if (state.blockedCount == 0) "Aucune application bloquée pour l'instant"
                                    else "${state.blockedCount} application${if (state.blockedCount > 1) "s" else ""} privée${if (state.blockedCount > 1) "s" else ""} de données mobiles"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (active) CgIcons.ShieldCheck else CgIcons.Shield,
                                contentDescription = null,
                                tint = if (active) CgAccents.Turquoise else palette.textMuted,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    protection == ProtectionState.CHECKING -> "Vérification en cours"
                                    protection == ProtectionState.ACTIVE && state.status.daemonRunning ->
                                        "Moteur opérationnel"
                                    protection == ProtectionState.ACTIVE -> "Règles vérifiées · démon arrêté"
                                    else -> "Moteur inactif"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) CgAccents.Turquoise else palette.textMuted,
                            )
                        }
                    }
                    ProtectionRing(blockedFraction = fraction, active = active, size = 132.dp)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CgButton(
                        text = "Synchroniser",
                        icon = CgIcons.Refresh,
                        tone = ButtonTone.Secondary,
                        onClick = onRefresh,
                        modifier = Modifier.weight(1f),
                    )
                    CgButton(
                        text = "Appliquer",
                        icon = CgIcons.Power,
                        tone = ButtonTone.Primary,
                        onClick = onApply,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: Int, accent: Color, modifier: Modifier = Modifier) {
    val palette = LocalCgPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface.copy(alpha = 0.9f))
            .border(1.dp, palette.outline.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .padding(vertical = 14.dp, horizontal = 12.dp),
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = SpaceGrotesk),
            color = accent,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NetworkCard(network: NetInfo) {
    val palette = LocalCgPalette.current
    val (icon, label, tone) = when (network.transport) {
        Transport.CELLULAR -> Triple(CgIcons.CellSignal, network.cellTech ?: "Cellulaire", CgAccents.Turquoise)
        Transport.WIFI -> Triple(CgIcons.Wifi, "Wi-Fi", CgAccents.Cyan)
        Transport.VPN -> Triple(CgIcons.Vpn, "VPN", CgAccents.Violet)
        Transport.ETHERNET -> Triple(CgIcons.Smartphone, "Ethernet", palette.textSecondary)
        Transport.NONE -> Triple(CgIcons.SignalOff, "Hors ligne", palette.textMuted)
        else -> Triple(CgIcons.Smartphone, "Autre", palette.textSecondary)
    }
    CgCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tone.copy(alpha = 0.12f))
                    .border(1.dp, tone.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Réseau actuel", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                val operator = network.operatorName
                if (!operator.isNullOrBlank()) {
                    Text(
                        text = operator,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
            StatusPill(
                text = when (network.transport) {
                    Transport.CELLULAR -> "DONNÉES MOBILES"
                    Transport.WIFI -> "WI-FI"
                    Transport.VPN -> "VPN"
                    Transport.NONE -> "AUCUN"
                    else -> "RÉSEAU"
                },
                color = tone,
            )
        }
        Spacer(Modifier.height(14.dp))
        InfoRow("Interface", network.interfaceName ?: "—")
        InfoRow("IPv4", network.ipv4 ?: "—")
        InfoRow("IPv6", network.ipv6 ?: "—")
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@Composable
private fun EngineCard(
    status: EngineStatus,
    busy: Boolean,
    onApply: () -> Unit,
    onPanic: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val palette = LocalCgPalette.current
    val format = remember { SimpleDateFormat("HH:mm:ss", Locale.FRANCE) }
    CgCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Moteur de filtrage")
            Spacer(Modifier.weight(1f))
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = palette.accent,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        EngineRow("Magisk / module", status.moduleInstalled, if (status.moduleInstalled) "Installé" else "Absent")
        EngineRow("Démon", status.daemonRunning, if (status.daemonRunning) "Actif" else "Arrêté")
        EngineRow(
            "Règles vérifiées",
            status.ruleCount > 0,
            "${status.rulesV4} IPv4 · ${status.rulesV6} IPv6",
            neutral = status.ruleCount == 0,
        )
        EngineRow(
            "Dernière synchronisation",
            status.lastApplyAt != null,
            status.lastApplyAt?.let { format.format(Date(it * 1000)) } ?: "Jamais",
            neutral = status.lastApplyAt == null,
        )
        if (status.lastError != null) {
            Spacer(Modifier.height(8.dp))
            InfoBanner(text = "Dernière erreur : ${status.lastError}", tone = palette.danger)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CgButton(
                text = "Diagnostic",
                icon = CgIcons.Terminal,
                tone = ButtonTone.Secondary,
                onClick = onOpenDiagnostics,
                modifier = Modifier.weight(1f),
            )
            CgButton(
                text = "Urgence",
                icon = CgIcons.Shield,
                tone = ButtonTone.Danger,
                onClick = onPanic,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "L'arrêt d'urgence retire uniquement les règles CELLGUARD.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
        )
    }
}

@Composable
private fun EngineRow(label: String, ok: Boolean, value: String, neutral: Boolean = false) {
    val palette = LocalCgPalette.current
    val dot = when {
        neutral -> palette.textMuted
        ok -> CgAccents.Turquoise
        else -> palette.danger
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = if (neutral) palette.textMuted else palette.textPrimary,
        )
    }
}

@Composable
private fun InstallCard(installing: Boolean, onInstall: () -> Unit) {
    val palette = LocalCgPalette.current
    CgCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(CgAccents.Violet.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(CgIcons.Download, contentDescription = null, tint = CgAccents.Violet, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Installer le moteur", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                Text(
                    "Module Magisk requis pour appliquer les règles",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        CgButton(
            text = if (installing) "Installation…" else "Installer maintenant",
            icon = CgIcons.Download,
            enabled = !installing,
            onClick = onInstall,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
