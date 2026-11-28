package com.basketplaybook.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.basketplaybook.BasketPlayBookApp
import com.basketplaybook.ui.editor.EditorViewModel
import com.basketplaybook.ui.list.PlayListViewModel
import com.basketplaybook.ui.viewer.ViewerViewModel

object AppViewModelFactory {
    val Factory = viewModelFactory {
        initializer { PlayListViewModel(app().playRepository) }
        initializer { EditorViewModel(app().playRepository, createSavedStateHandle()) }
        initializer { ViewerViewModel(app().playRepository, createSavedStateHandle()) }
    }

    private fun androidx.lifecycle.viewmodel.CreationExtras.app() = this[APPLICATION_KEY] as BasketPlayBookApp
}
