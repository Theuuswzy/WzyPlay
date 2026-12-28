package com.wzyplay.store.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.wzyplay.store.ui.navigation.StoreTab

/** Owns the store's top-level destination so navigation survives recomposition. */
class StoreNavigationViewModel : ViewModel() {
    var activeTab by mutableStateOf(StoreTab.HOME)
        private set

    fun navigate(destination: StoreTab) {
        activeTab = destination
    }
}
