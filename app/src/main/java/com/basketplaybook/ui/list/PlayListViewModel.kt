package com.basketplaybook.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.basketplaybook.data.PlayRepository
import com.basketplaybook.data.PlaySummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlayListViewModel(private val repository: PlayRepository) : ViewModel() {
    val plays: StateFlow<List<PlaySummary>?> = repository.observeSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }
}
