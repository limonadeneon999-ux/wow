package dev.cellguard.app.core.util

/**
 * Packages that keep the phone working. Blocking them can break telephony,
 * system UI or the network stack itself, so the UI refuses to restrict them.
 */
object CriticalApps {
    private val exact = setOf(
        "android",
        "com.android.phone",
        "com.android.systemui",
        "com.android.settings",
        "com.android.shell",
        "com.android.server.telecom",
        "com.android.bluetooth",
        "com.android.se",
        "com.android.networkstack",
        "com.android.networkstack.tethering",
        "com.android.networkstack.permissionconfig",
        "com.android.providers.settings",
        "com.android.providers.telephony",
        "com.android.providers.contacts",
        "com.google.android.networkstack",
        "com.google.android.networkstack.tethering",
        "com.qualcomm.qti.services.secureui",
    )

    private val prefixes = listOf(
        "com.android.ims",
        "com.android.internal.",
        "com.android.providers.",
        "com.android.telephony",
        "com.android.networkstack.",
        "com.qualcomm.qti.",
        "org.codeaurora.ims",
    )

    /** Packages that deserve a confirmation dialog but remain configurable. */
    private val sensitive = setOf(
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.gms.location.history",
    )

    fun isProtected(packageName: String, ownPackage: String): Boolean =
        packageName == ownPackage || packageName in exact || prefixes.any { packageName.startsWith(it) }

    fun isSensitive(packageName: String): Boolean = packageName in sensitive
}
