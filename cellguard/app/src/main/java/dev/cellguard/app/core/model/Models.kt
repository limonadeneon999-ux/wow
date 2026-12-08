package dev.cellguard.app.core.model

import kotlinx.serialization.Serializable

enum class BlockMode(val wire: String) {
    REJECT("reject"),
    DROP("drop");

    companion object {
        fun fromWire(value: String?): BlockMode = entries.firstOrNull { it.wire == value } ?: REJECT
    }
}

data class AppEntry(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystem: Boolean,
    val isEnabled: Boolean,
    val hasLauncher: Boolean,
    val versionName: String?,
    val targetSdk: Int,
    val lastUpdateTime: Long,
    val sharedUid: Boolean,
)

enum class Transport { WIFI, CELLULAR, VPN, ETHERNET, BLUETOOTH, OTHER, NONE }

data class NetInfo(
    val transport: Transport = Transport.NONE,
    val cellTech: String? = null,
    val interfaceName: String? = null,
    val ipv4: String? = null,
    val ipv6: String? = null,
    val operatorName: String? = null,
    val vpnActive: Boolean = false,
    val validated: Boolean = false,
) {
    val isCellular: Boolean get() = transport == Transport.CELLULAR
}

data class EngineStatus(
    val reachable: Boolean = false,
    val version: String = "",
    val moduleInstalled: Boolean = false,
    val daemonRunning: Boolean = false,
    val enabled: Boolean = false,
    val mode: BlockMode = BlockMode.REJECT,
    val cellInterfaces: List<String> = emptyList(),
    val blockedUidCount: Int = 0,
    val iptables: Boolean = false,
    val ip6tables: Boolean = false,
    val jumpV4: Boolean = false,
    val jumpV6: Boolean = false,
    val rulesV4: Int = 0,
    val rulesV6: Int = 0,
    val lastApplyAt: Long? = null,
    val lastError: String? = null,
    val warnings: List<String> = emptyList(),
    /** Rules actually read from the kernel, in canonical form. */
    val rules: List<InstalledRule> = emptyList(),
    /** CELLGUARD jumps actually present in OUTPUT. */
    val jumps: List<InstalledJump> = emptyList(),
    /** Rules whose shape could not be understood: the family is not verifiable. */
    val unparsedRules: List<String> = emptyList(),
    val rulesReadableV4: Boolean = false,
    val rulesReadableV6: Boolean = false,
) {
    /** True when the configured rules are actually enforced by the kernel. */
    val enforced: Boolean
        get() {
            if (!enabled || !moduleInstalled) return false
            if (blockedUidCount == 0) return true
            val v4ok = !iptables || jumpV4
            val v6ok = !ip6tables || jumpV6
            return v4ok && v6ok && (jumpV4 || jumpV6)
        }

    /** True when rules are enforced and the persistence daemon is alive. */
    val active: Boolean get() = enforced && daemonRunning
    val ruleCount: Int get() = rulesV4 + rulesV6
}

data class CommandResult(val ok: Boolean, val error: String?)

data class RuleSet(
    val enabled: Boolean = false,
    val mode: BlockMode = BlockMode.REJECT,
    val blockedPackages: Set<String> = emptySet(),
)

data class EngineCommand(
    val output: String,
    val status: EngineStatus,
    val result: CommandResult,
)

@Serializable
data class JournalEntry(
    val id: Long,
    val timestamp: Long,
    val packageName: String,
    val label: String,
    val action: String,
    val detail: String,
    val success: Boolean,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val protectSystemApps: Boolean = true,
    val showSystemComponents: Boolean = false,
    val confirmBulkActions: Boolean = true,
)

data class UiMessage(val id: Long, val text: String, val error: Boolean = false)
