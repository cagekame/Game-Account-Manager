package com.rkbapps.gdealz.ui.tab.free

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.rkbapps.gdealz.connect.GiveawayClaimer
import com.rkbapps.gdealz.connect.StoreLibrary
import com.rkbapps.gdealz.connect.isOwned
import com.rkbapps.gdealz.db.dao.GiveawaysDao
import com.rkbapps.gdealz.models.FreeDealsFilter
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.util.matchesFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FreeDealsViewModel @Inject constructor(
    private val repository: FreeDealsRepository,
    private val gson: Gson,
    private val giveawaysDao: GiveawaysDao,
    private val claimer: GiveawayClaimer,
    library: StoreLibrary,
) : ViewModel() {

    private val _filter = MutableStateFlow(FreeDealsFilter())
    val filter = _filter.asStateFlow()


    val types = giveawaysDao.getTypes().map { rows -> rows.distinct().sorted() }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val giveaways = giveawaysDao.getGiveawaysByOrder()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // A game the user already has, on any connected store, is not offered again.
    private val allUnclaimed = giveawaysDao.getGiveawaysByClaimed(false).combine(library.ownedKeys) { items, ownedKeys ->
        items.filterNot { it.isOwned(ownedKeys) }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    /** Only stores that have something to show, plus any that is selected, so it can be deselected. */
    val stores = allUnclaimed.combine(_filter) { items, filter ->
        (items.map { it.storeName() } + filter.stores).filter { it.isNotEmpty() }.distinct().sorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unClaimedGiveaway = allUnclaimed.combine(_filter){ items, filter ->
        items.filter { it.matchesFilter(filter.stores, filter.types) }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val giveawayState = repository.giveawayState


    init {
        viewModelScope.launch {
            repository.getFreeGames()
        }
    }

    fun getGiveaways(currentSelectedOption: Int) {
        viewModelScope.launch {
            repository.getFreeGamesByFilter(currentSelectedOption = currentSelectedOption)
        }
    }

    fun getGiveawayJson(giveaway: Giveaway): String {
        return gson.toJson(giveaway)
    }

    fun updateFilter(filter: FreeDealsFilter) {
        _filter.value = filter
    }

    fun toggleStore(store: String) = _filter.update {
        it.copy(stores = if (store in it.stores) it.stores - store else it.stores + store)
    }

    fun clearFilter(){
        _filter.value = FreeDealsFilter()
    }

    /** Claims in place where the store allows it, otherwise opens the offer's page. */
    fun claim(context: Context, giveaway: Giveaway) {
        viewModelScope.launch { claimer.open(context, giveaway) }
    }

}
