package com.basketplaybook.ui.viewer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.basketplaybook.data.PlayRepository
import com.basketplaybook.model.Play
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ViewerUiState {
    data object Loading : ViewerUiState
    data object NotFound : ViewerUiState
    data class Ready(val play: Play) : ViewerUiState
}

class ViewerViewModel(
    private val repository: PlayRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val playId: Long = savedStateHandle.get<Long>(ARG_PLAY_ID) ?: -1L
    private val _state = MutableStateFlow<ViewerUiState>(ViewerUiState.Loading)
    val state: StateFlow<ViewerUiState> = _state.asStateFlow()

    init { reload() }

    /** Ponowne wczytanie (np. po powrocie z edycji). */
    fun reload() {
        viewModelScope.launch {
            _state.value = repository.get(playId)?.let { ViewerUiState.Ready(it) } ?: ViewerUiState.NotFound
        }
    }

    companion object {
        const val ARG_PLAY_ID = "playId"
    }
}
