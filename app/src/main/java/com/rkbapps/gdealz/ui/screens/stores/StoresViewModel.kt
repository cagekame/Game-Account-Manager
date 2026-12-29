package com.rkbapps.gdealz.ui.screens.stores

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rkbapps.gdealz.connect.ConnectedStore
import com.rkbapps.gdealz.connect.StoreConnections
import com.rkbapps.gdealz.connect.StoreLibrary
import com.rkbapps.gdealz.worker.notification.NotificationWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StoresViewModel @Inject constructor(
    private val connections: StoreConnections,
    private val library: StoreLibrary,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val connected = connections.connected
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val autoClaim = connections.autoClaim
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun setAutoClaim(enabled: Boolean) {
        viewModelScope.launch { connections.setAutoClaim(enabled) }
    }

    fun disconnect(store: ConnectedStore) {
        viewModelScope.launch {
            connections.disconnect(store)
            library.forget(store)
            NotificationWorker.primeSeenGiveaways(context)
        }
    }

    fun finishOnboarding(onDone: () -> Unit) {
        viewModelScope.launch {
            connections.setOnboardingDone()
            onDone()
        }
    }
}
