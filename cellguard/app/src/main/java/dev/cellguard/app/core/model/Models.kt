package dev.cellguard.app.core.model

import kotlinx.serialization.Serializable

enum class BlockMode(val wire: String) {
    REJECT("reject"),
    DROP("drop");

    companion object {
        /**
         * Strict decoding: an unknown, empty or missing mode is not a mode. The
         * caller must treat null as a protocol error instead of silently falling
         * back to REJECT, which would make a corrupted value look valid.
         */
        fun fromWire(value: String?): BlockMode? = entries.firstOrNull { it.wire == value }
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
    /** ConnectivityManager refused to answer: the network is unknown, not absent. */
    val readFailed: Boolean = false,
    /**
     * Live network observation is not registered: the network will not be
     * reported when it changes, so no state may be presented as current.
     */
    val subscriptionFailed: Boolean = false,
) {
    val isCellular: Boolean get() = transport == Transport.CELLULAR
}

data class EngineStatus(
    val reachable: Boolean = false,
    val version: String = "",
    val moduleInstalled: Boolean = false,
    val daemonRunning: Boolean = false,
    val enabled: Boolean = false,
    /** Null when the engine reported no valid mode: never guessed. */
    val mode: BlockMode? = null,
    val cellInterfaces: List<String> = emptyList(),
    val blockedUidCount: Int = 0,
    /** The exact configured UID set, as announced by the engine. */
    val blockedSet: Set<Int> = emptySet(),
    /** Fingerprint of the configuration file this reply was read with. */
    val configGen: String? = null,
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
    /** Protocol version announced by the engine (2 for the structural listing). */
    val proto: Int = 0,
    /** True only when the reply ended with its explicit END marker. */
    val complete: Boolean = false,
    /** Every CELLGUARD chain present in the filter table. */
    val chains: List<String> = emptyList(),
    /** Jumps to a CELLGUARD chain that do not come from OUTPUT. */
    val foreignJumps: List<InstalledJump> = emptyList(),
    /** Keys the engine protocol requires and that this reply does not contain. */
    val missingKeys: List<String> = emptyList(),
    /** Keys repeated in one reply: the value to trust would be arbitrary. */
    val duplicateKeys: List<String> = emptyList(),
    /** Configuration error reported by the engine (never repaired by guessing). */
    val configError: String? = null,
    /** Where the interface list comes from: "app", "sysfs" or "none". */
    val interfacesSource: String? = null,
    /** CELLGUARD chains the engine announced for each family. */
    val chainsV4: Int = 0,
    val chainsV6: Int = 0,
    /** Jumps to a CELLGUARD chain outside OUTPUT, as announced by the engine. */
    val foreignJumpCountV4: Int = 0,
    val foreignJumpCountV6: Int = 0,
    /** Rules the engine could not describe, as announced for each family. */
    val unparsedCountV4: Int = 0,
    val unparsedCountV6: Int = 0,
    /** Record count announced by each family's own E| marker (null when absent). */
    val listingRecordsV4: Int? = null,
    val listingRecordsV6: Int? = null,
    /** True when the engine could not list an accessible family (END=partial). */
    val listingPartial: Boolean = false,
    /** True when the listing was taken without the engine lock (may catch a swap). */
    val racySnapshot: Boolean = false,
    /** Keys whose value is not a valid protocol value: never read as false or 0. */
    val invalidKeys: List<String> = emptyList(),
) {
    val ruleCount: Int get() = rulesV4 + rulesV6

    /** The reply is usable as a whole: complete, unambiguous and well formed. */
    val trustworthy: Boolean
        get() = complete && missingKeys.isEmpty() && duplicateKeys.isEmpty() &&
            invalidKeys.isEmpty()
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
