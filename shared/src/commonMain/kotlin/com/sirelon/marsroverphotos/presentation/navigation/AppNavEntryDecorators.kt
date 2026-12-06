package com.sirelon.marsroverphotos.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.result.rememberResultEventBusNavEntryDecorator

/**
 * Per entry: saveable state, a `ViewModelStore` keyed by the entry's contentKey (cleared when the
 * entry is popped), and the app-wide `ResultEventBus` that dialogs send their results through.
 */
@Composable
fun rememberAppNavEntryDecorators(): List<NavEntryDecorator<NavKey>> {
    val savedStateDecorator = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
    val viewModelStoreDecorator = rememberViewModelStoreNavEntryDecorator<NavKey>()
    val resultEventBusDecorator = rememberResultEventBusNavEntryDecorator<NavKey>()
    return remember(savedStateDecorator, viewModelStoreDecorator, resultEventBusDecorator) {
        listOf(savedStateDecorator, viewModelStoreDecorator, resultEventBusDecorator)
    }
}
