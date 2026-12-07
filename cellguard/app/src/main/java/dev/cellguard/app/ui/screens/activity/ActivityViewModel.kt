package dev.cellguard.app.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cellguard.app.core.model.JournalEntry
import dev.cellguard.app.core.model.UiMessage
import dev.cellguard.app.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class JournalFilter { ALL, SUCCESS, FAILED }

data class ActivityUiState(
    val entries: List<JournalEntry> = emptyList(),
    val filter: JournalFilter = JournalFilter.ALL,
    val message: UiMessage? = null,
) {
    val isEmpty: Boolean get() = entries.isEmpty()
}

class ActivityViewModel(private val container: AppContainer) : ViewModel() {

    private val filter = MutableStateFlow(JournalFilter.ALL)
    private val _state = MutableStateFlow(ActivityUiState())
    val state: StateFlow<ActivityUiState> = _state.asStateFlow()

    private var messageId = 0L

    init {
        viewModelScope.launch {
            combine(container.journalRepository.entries, filter) { entries, selected ->
                val visible = when (selected) {
                    JournalFilter.ALL -> entries
                    JournalFilter.SUCCESS -> entries.filter { it.success }
                    JournalFilter.FAILED -> entries.filterNot { it.success }
                }
                visible.asReversed()
            }.collect { list ->
                _state.update { it.copy(entries = list, filter = filter.value) }
            }
        }
    }

    fun setFilter(value: JournalFilter) {
        filter.value = value
        _state.update { it.copy(filter = value) }
    }

    fun clear() {
        viewModelScope.launch {
            container.journalRepository.clear()
            _state.update { it.copy(message = UiMessage(++messageId, "Historique effacé")) }
        }
    }

    suspend fun exportText(): String = container.journalRepository.exportText()

    fun notify(text: String, error: Boolean = false) {
        _state.update { it.copy(message = UiMessage(++messageId, text, error)) }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }
}
