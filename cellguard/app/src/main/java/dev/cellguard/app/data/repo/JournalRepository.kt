package dev.cellguard.app.data.repo

import android.content.Context
import dev.cellguard.app.core.model.JournalEntry
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class JournalRepository(private val context: Context) : JournalSink {

    companion object {
        private const val MAX_ENTRIES = 500
        private const val COMPACT_THRESHOLD = 700
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(context.filesDir, "journal.jsonl")
    private val _entries = MutableStateFlow<List<JournalEntry>>(emptyList())
    val entries: StateFlow<List<JournalEntry>> = _entries.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext
        val loaded = runCatching {
            file.readLines().mapNotNull { line ->
                runCatching { json.decodeFromString(JournalEntry.serializer(), line) }.getOrNull()
            }
        }.getOrDefault(emptyList())
        _entries.value = loaded.takeLast(MAX_ENTRIES)
    }

    override suspend fun record(entry: JournalEntry) = withContext(Dispatchers.IO) {
        runCatching { file.appendText(json.encodeToString(JournalEntry.serializer(), entry) + "\n") }
        _entries.update { (it + entry).takeLast(MAX_ENTRIES) }
        if (runCatching { file.readLines().size }.getOrDefault(0) > COMPACT_THRESHOLD) compact()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        runCatching { file.delete() }
        _entries.value = emptyList()
    }

    suspend fun exportText(): String = withContext(Dispatchers.IO) {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.FRANCE)
        _entries.value.asReversed().joinToString("\n") { entry ->
            val state = if (entry.success) "OK" else "ECHEC"
            "${format.format(Date(entry.timestamp))} | ${entry.action} | ${entry.label} " +
                "(${entry.packageName}) | $state | ${entry.detail}"
        }
    }

    private fun compact() {
        runCatching {
            file.writeText(
                _entries.value.joinToString("\n") {
                    json.encodeToString(JournalEntry.serializer(), it)
                } + "\n"
            )
        }
    }
}
