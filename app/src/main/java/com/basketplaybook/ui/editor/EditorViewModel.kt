package com.basketplaybook.ui.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.basketplaybook.data.PlayRepository
import com.basketplaybook.editor.PlayEditor
import com.basketplaybook.model.Play
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.Point
import com.basketplaybook.model.TokenType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorUiState(
    val loading: Boolean = true,
    val playId: Long = 0,
    val name: String = "",
    val createdAt: Long = 0,
    val data: PlayData = PlayData(),
    val dirty: Boolean = false,
    val canUndo: Boolean = false,
    val dragId: String? = null,
    val dragPath: List<Point> = emptyList(),
    val saving: Boolean = false,
)

class EditorViewModel(
    private val repository: PlayRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<PlayData>()

    /** Jednorazowe komunikaty (snackbar). */
    private val _messages = MutableStateFlow<String?>(null)
    val messages: StateFlow<String?> = _messages.asStateFlow()

    init {
        val id = savedStateHandle.get<Long>(ARG_PLAY_ID) ?: -1L
        viewModelScope.launch {
            val existing = if (id > 0) repository.get(id) else null
            _state.value = if (existing != null) {
                EditorUiState(
                    loading = false, playId = existing.id, name = existing.name,
                    createdAt = existing.createdAt, data = PlayEditor.ensureBall(existing.data),
                )
            } else {
                EditorUiState(loading = false, name = "Zagrywka ${repository.count() + 1}", data = newPlayTemplate())
            }
        }
    }

    private fun mutate(transform: (PlayData) -> PlayData) {
        val before = _state.value.data
        val after = transform(before)
        if (after == before) return
        undoStack.addLast(before)
        if (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        _state.update { it.copy(data = after, dirty = true, canUndo = true) }
    }

    fun onDragStart(id: String) {
        val pos = PlayEditor.currentPositions(_state.value.data)[id] ?: return
        _state.update { it.copy(dragId = id, dragPath = listOf(pos)) }
    }

    fun onDragMove(p: Point) {
        _state.update { if (it.dragId == null) it else it.copy(dragPath = it.dragPath + p) }
    }

    fun onDragEnd() {
        val s = _state.value
        val id = s.dragId ?: return
        val path = s.dragPath
        _state.update { it.copy(dragId = null, dragPath = emptyList()) }
        val before = s.data
        mutate { PlayEditor.commitDrag(it, id, path) }
        val isBall = before.token(id)?.type == TokenType.BALL
        if (isBall && _state.value.data == before && path.size > 1 && path.first().distanceTo(path.last()) > 0.5f) {
            _messages.value = "Upuść piłkę przy zawodniku – piłka zawsze musi być u jednego z zawodników"
        }
    }

    fun addToken(type: TokenType) = mutate { PlayEditor.addToken(it, type) }
    fun removeToken(id: String) {
        if (!PlayEditor.canRemove(_state.value.data, id)) {
            _messages.value = "Na boisku musi zostać co najmniej jeden zawodnik z piłką"
            return
        }
        mutate { PlayEditor.removeToken(it, id) }
    }

    /** Zwraca komunikat błędu albo null, jeśli numer został ustawiony. */
    fun setLabel(id: String, label: String): String? {
        val data = _state.value.data
        return when {
            !com.basketplaybook.model.PlayerLabel.isValid(label) -> "Dozwolone numery: 00 oraz 0–99"
            PlayEditor.isLabelTaken(data, id, label) -> "Numer $label jest już zajęty w tej drużynie"
            else -> { mutate { PlayEditor.setLabel(it, id, label) }; null }
        }
    }

    fun addStep() = mutate { PlayEditor.addStep(it) }
    fun removeLastStep() = mutate { PlayEditor.removeLastStep(it) }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        _state.update { it.copy(data = previous, dirty = true, canUndo = undoStack.isNotEmpty()) }
    }

    fun rename(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == _state.value.name) return
        _state.update { it.copy(name = trimmed, dirty = true) }
    }

    fun consumeMessage() { _messages.value = null }

    fun save(onSaved: () -> Unit = {}) {
        val s = _state.value
        if (s.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            // Puste kroki na końcu nic nie wnoszą do odtwarzania.
            val cleaned = s.data.copy(steps = s.data.steps.dropLastWhile { it.moves.isEmpty() })
            val id = repository.save(Play(id = s.playId, name = s.name, data = cleaned, createdAt = s.createdAt))
            _state.update { it.copy(playId = id, saving = false, dirty = it.data != s.data || it.name != s.name) }
            _messages.value = "Zapisano „${s.name}”"
            onSaved()
        }
    }

    companion object {
        const val ARG_PLAY_ID = "playId"
        private const val MAX_UNDO = 100

        /** Nowa zagrywka: 5 zawodników ataku z piłką u rozgrywającego (nr 1). */
        fun newPlayTemplate(): PlayData {
            var data = PlayData()
            repeat(5) { data = PlayEditor.addToken(data, TokenType.OFFENSE) }
            return data
        }

    }
}
