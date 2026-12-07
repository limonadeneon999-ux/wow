package dev.cellguard.app.core.util

import dev.cellguard.app.core.model.AppEntry

enum class AppFilter { ALL, ALLOWED, BLOCKED }
enum class AppScope { ALL, USER, SYSTEM }
enum class AppSort { NAME, BLOCKED_FIRST, ALLOWED_FIRST }

object AppQuery {

    fun apply(
        apps: List<AppEntry>,
        blocked: Set<String>,
        query: String,
        filter: AppFilter,
        scope: AppScope,
        sort: AppSort,
        hideSystemComponents: Boolean,
    ): List<AppEntry> {
        val needle = query.trim()
        val filtered = apps.asSequence()
            .filter { entry ->
                when (scope) {
                    AppScope.ALL -> true
                    AppScope.USER -> !entry.isSystem
                    AppScope.SYSTEM -> entry.isSystem
                }
            }
            .filter { entry -> !hideSystemComponents || !entry.isSystem || entry.hasLauncher }
            .filter { entry ->
                when (filter) {
                    AppFilter.ALL -> true
                    AppFilter.ALLOWED -> entry.packageName !in blocked
                    AppFilter.BLOCKED -> entry.packageName in blocked
                }
            }
            .filter { entry ->
                needle.isEmpty() ||
                    entry.label.contains(needle, ignoreCase = true) ||
                    entry.packageName.contains(needle, ignoreCase = true)
            }

        val comparator: Comparator<AppEntry> = when (sort) {
            AppSort.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }
            AppSort.BLOCKED_FIRST -> compareByDescending<AppEntry> { it.packageName in blocked }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
            AppSort.ALLOWED_FIRST -> compareBy<AppEntry> { it.packageName in blocked }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        }
        return filtered.sortedWith(comparator).toList()
    }
}
