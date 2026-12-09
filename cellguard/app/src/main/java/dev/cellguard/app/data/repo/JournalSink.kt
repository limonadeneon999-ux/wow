package dev.cellguard.app.data.repo

import dev.cellguard.app.core.model.JournalEntry

/** Activity journal, as the coordinator needs it. */
interface JournalSink {
    suspend fun record(entry: JournalEntry)
}
