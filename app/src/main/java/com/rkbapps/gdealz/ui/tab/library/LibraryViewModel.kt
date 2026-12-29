package com.rkbapps.gdealz.ui.tab.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rkbapps.gdealz.connect.ConnectedStore
import com.rkbapps.gdealz.connect.StoreLibrary
import com.rkbapps.gdealz.connect.StoreParsers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** One game, with every store it is owned on. */
data class LibraryGame(val key: String, val title: String, val stores: List<ConnectedStore>)

@HiltViewModel
class LibraryViewModel @Inject constructor(private val library: StoreLibrary) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()

    val states = library.states.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val failures = library.failures

    private val allGames = library.games.map { games ->
        games.groupBy { it.matchKey }.map { (key, copies) ->
            LibraryGame(
                key = key,
                title = copies.first().title,
                stores = copies.map { ConnectedStore.valueOf(it.store) }.distinct().sorted()
            )
        }
    }.flowOn(Dispatchers.Default)

    private val _store = MutableStateFlow<ConnectedStore?>(null)

    /** The store whose games are shown, or null for all. Dropped when that store is disconnected. */
    val store = combine(_store, library.states) { store, states -> store?.takeIf { it in states } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val counts = allGames.map { games -> games.flatMap { it.stores }.groupingBy { it }.eachCount() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val games = combine(allGames, _query, store) { all, query, store ->
        val games = if (store == null) all else all.filter { store in it.stores }
        val wanted = StoreParsers.matchKey(query)
        when {
            query.isBlank() -> games
            wanted.isEmpty() -> emptyList()
            else -> games.filter { wanted in it.key }
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun show(store: ConnectedStore?) {
        _store.value = store
    }

    fun search(query: String) {
        _query.value = query
    }

    fun refresh() = library.refreshAll()
}
