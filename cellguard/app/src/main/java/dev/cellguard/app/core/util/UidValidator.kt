package dev.cellguard.app.core.util

/**
 * Android application UIDs are built as userId * 100000 + appId, with appId in
 * [10000, 19999]. Anything else (root, system, isolated processes) must never be
 * handed to the firewall engine.
 */
object UidValidator {
    private val interfaceName = Regex("^[A-Za-z0-9_.-]{1,15}$")

    fun isAppUid(uid: Int): Boolean {
        if (uid < 10000) return false
        val appId = uid % 100000
        return appId in 10000..19999
    }

    fun isValidInterfaceName(name: String): Boolean = interfaceName.matches(name)
}
