package dev.cellguard.app.data.repo

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import dev.cellguard.app.core.model.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context) {

    suspend fun load(): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val packages = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
        }.getOrDefault(emptyList())
        if (packages.isEmpty()) return@withContext emptyList()
        val uidCounts = packages.mapNotNull { it.applicationInfo?.uid }.groupingBy { it }.eachCount()
        packages.mapNotNull { info ->
            val app = info.applicationInfo ?: return@mapNotNull null
            if (info.packageName == context.packageName) return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(app).toString() }
                .getOrDefault(info.packageName)
            AppEntry(
                packageName = info.packageName,
                label = label,
                uid = app.uid,
                isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                isEnabled = app.enabled,
                hasLauncher = runCatching { pm.getLaunchIntentForPackage(info.packageName) }.getOrNull() != null,
                versionName = info.versionName,
                targetSdk = app.targetSdkVersion,
                lastUpdateTime = info.lastUpdateTime,
                sharedUid = (uidCounts[app.uid] ?: 0) > 1,
            )
        }.sortedBy { it.label.lowercase() }
    }

    fun icon(packageName: String): Drawable? =
        runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
}
