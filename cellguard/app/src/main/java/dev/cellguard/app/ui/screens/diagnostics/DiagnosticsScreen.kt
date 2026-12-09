package dev.cellguard.app.ui.screens.diagnostics

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.cellguard.app.core.model.EngineStatus
import dev.cellguard.app.core.model.ProtectionState
import dev.cellguard.app.core.model.Transport
import dev.cellguard.app.ui.components.CgButton
import dev.cellguard.app.ui.components.CgCard
import dev.cellguard.app.ui.components.CgSnackbar
import dev.cellguard.app.ui.components.ButtonTone
import dev.cellguard.app.ui.components.IconAction
import dev.cellguard.app.ui.components.InfoBanner
import dev.cellguard.app.ui.components.SectionLabel
import dev.cellguard.app.ui.components.shortLabel
import dev.cellguard.app.ui.icons.CgIcons
import dev.cellguard.app.ui.theme.CgAccents
import dev.cellguard.app.ui.theme.LocalCgPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelfTest: () -> Unit,
    onBuildDump: () -> Unit,
    reportText: suspend () -> String,
    onExported: (Boolean) -> Unit,
    onDismissMessage: () -> Unit,
    onDismissSelfTest: () -> Unit,
) {
    val palette = LocalCgPalette.current
    val verified = state.protection == ProtectionState.ACTIVE
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(pending.toByteArray()) }
                }.isSuccess
            }
            onExported(ok)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconAction(CgIcons.ArrowBack, "Retour", onClick = onBack)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Diagnostic",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            "État réel du moteur et du réseau",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                    IconAction(CgIcons.Refresh, "Actualiser", onClick = onRefresh)
                }
            }

            item {
                CgCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    (if (verified) CgAccents.Turquoise else palette.warning)
                                        .copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (verified) CgIcons.ShieldCheck else CgIcons.Shield,
                                contentDescription = null,
                                tint = if (verified) CgAccents.Turquoise else palette.warning,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = when {
                                    state.protection == ProtectionState.CHECKING -> "Vérification en cours"
                                    state.protection == ProtectionState.ACTIVE && state.status.daemonRunning ->
                                        "Moteur opérationnel et vérifié"
                                    state.protection == ProtectionState.ACTIVE -> "Règles vérifiées · démon arrêté"
                                    state.protection == ProtectionState.OFF -> "Protection désactivée"
                                    state.protection == ProtectionState.PENDING -> "En attente du réseau cellulaire"
                                    !state.status.moduleInstalled -> "Module absent"
                                    else -> "Vérification en échec"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Version ${state.status.version.ifBlank { "—" }} · ${state.status.mode?.wire ?: "inconnu"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    DiagnosticRow("Accès root", if (state.root == true) "accordé" else "refusé", state.root == true)
                    DiagnosticRow("Module Magisk", if (state.status.moduleInstalled) "installé" else "absent", state.status.moduleInstalled)
                    DiagnosticRow("Démon", if (state.status.daemonRunning) "actif" else "arrêté", state.status.daemonRunning)
                    DiagnosticRow("iptables", if (state.status.iptables) "disponible" else "indisponible", state.status.iptables)
                    DiagnosticRow("ip6tables", if (state.status.ip6tables) "disponible" else "indisponible", state.status.ip6tables)
                    DiagnosticRow("Jump OUTPUT v4", if (state.status.jumpV4) "présent" else "absent", state.status.jumpV4)
                    DiagnosticRow("Jump OUTPUT v6", if (state.status.jumpV6) "présent" else "absent", state.status.jumpV6)
                    DiagnosticRow("Règles IPv4 / IPv6", "${state.status.rulesV4} / ${state.status.rulesV6}", state.status.rulesV4 > 0 || state.status.rulesV6 > 0)
                }
            }

            item {
                CgCard {
                    SectionLabel("Intégrité du noyau")
                    Spacer(Modifier.height(8.dp))
                    DiagnosticRow(
                        "Protocole moteur",
                        if (state.status.proto >= 2) "v${state.status.proto}" else "obsolète (v${state.status.proto})",
                        state.status.proto >= 2,
                    )
                    DiagnosticRow(
                        "Réponse complète",
                        if (state.status.complete) "oui" else "tronquée",
                        state.status.complete,
                    )
                    DiagnosticRow(
                        "Chaînes CELLGUARD",
                        state.status.chains.joinToString(", ").ifBlank { "aucune" },
                        state.status.chains.size <= 2,
                    )
                    DiagnosticRow(
                        "Renvois externes",
                        state.status.foreignJumps.size.toString(),
                        state.status.foreignJumps.isEmpty(),
                    )
                    DiagnosticRow(
                        "Lignes illisibles",
                        state.status.unparsedRules.size.toString(),
                        state.status.unparsedRules.isEmpty(),
                    )
                    state.protectionIssue?.let { issue ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            issue.shortLabel(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger,
                        )
                    }
                }
            }

            item {
                CgCard {
                    SectionLabel("Interfaces cellulaires")
                    Spacer(Modifier.height(8.dp))
                    if (state.interfaces.isEmpty()) {
                        Text(
                            "Aucune interface cellulaire détectée (données mobiles inactives).",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.warning,
                        )
                    } else {
                        state.interfaces.forEach { iface ->
                            Row(
                                modifier = Modifier.padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(CgAccents.Turquoise))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    iface,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    DiagnosticRow("Transport actif", transportLabel(state.network.transport), state.network.transport != Transport.NONE)
                    DiagnosticRow("Technologie", state.network.cellTech ?: "—", state.network.cellTech != null)
                    DiagnosticRow("Interface active", state.network.interfaceName ?: "—", state.network.interfaceName != null)
                    DiagnosticRow("IPv4", state.network.ipv4 ?: "—", state.network.ipv4 != null)
                    DiagnosticRow("IPv6", state.network.ipv6 ?: "—", state.network.ipv6 != null)
                    DiagnosticRow("VPN", if (state.network.vpnActive) "actif" else "inactif", !state.network.vpnActive)
                    DiagnosticRow(
                        "Surveillance réseau",
                        if (state.network.subscriptionFailed) "interrompue" else "active",
                        !state.network.subscriptionFailed,
                    )
                    if (state.network.vpnActive) {
                        Spacer(Modifier.height(8.dp))
                        InfoBanner(
                            text = "Un VPN actif peut contourner le filtrage par UID.",
                            tone = palette.warning,
                        )
                    }
                }
            }

            item {
                CgCard {
                    SectionLabel("Dernière synchronisation")
                    Spacer(Modifier.height(8.dp))
                    val format = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE) }
                    Text(
                        text = state.status.lastApplyAt?.let { format.format(Date(it * 1000)) } ?: "Jamais",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                    )
                    if (state.status.lastError != null) {
                        Spacer(Modifier.height(10.dp))
                        InfoBanner("Dernière erreur : ${state.status.lastError}", tone = palette.danger)
                    }
                    if (state.status.warnings.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        InfoBanner(
                            "Avertissements : ${state.status.warnings.joinToString(", ")}",
                            tone = palette.warning,
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CgButton(
                        text = "Auto-test",
                        icon = CgIcons.ShieldCheck,
                        tone = ButtonTone.Secondary,
                        onClick = onSelfTest,
                        modifier = Modifier.weight(1f),
                    )
                    CgButton(
                        text = "Rapport",
                        icon = CgIcons.Terminal,
                        tone = ButtonTone.Secondary,
                        onClick = onBuildDump,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                CgButton(
                    text = "Exporter le diagnostic",
                    icon = CgIcons.Share,
                    onClick = {
                        scope.launch {
                            pending = reportText()
                            launcher.launch("cellguard-diagnostic.txt")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (state.dump.isNotBlank()) {
                item {
                    CgCard {
                        SectionLabel("Rapport brut")
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.surfaceSunken)
                                .border(1.dp, palette.outline, RoundedCornerShape(14.dp))
                                .padding(12.dp)
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            Text(
                                text = state.dump,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.textSecondary,
                                ),
                            )
                        }
                    }
                }
            }
        }

        CgSnackbar(
            message = state.message,
            onDismiss = onDismissMessage,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
        )

        state.selfTestReport?.let { report ->
            AlertDialog(
                onDismissRequest = onDismissSelfTest,
                containerColor = palette.surfaceElevated,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Auto-test du moteur", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Text(
                        text = report,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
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
private fun DiagnosticRow(label: String, value: String, ok: Boolean) {
    val palette = LocalCgPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = if (ok) palette.textPrimary else palette.warning,
        )
    }
}

private fun transportLabel(transport: Transport): String = when (transport) {
    Transport.CELLULAR -> "Cellulaire"
    Transport.WIFI -> "Wi-Fi"
    Transport.VPN -> "VPN"
    Transport.ETHERNET -> "Ethernet"
    Transport.BLUETOOTH -> "Bluetooth"
    Transport.OTHER -> "Autre"
    Transport.NONE -> "Aucun"
}

private fun Context.noop() = Unit
