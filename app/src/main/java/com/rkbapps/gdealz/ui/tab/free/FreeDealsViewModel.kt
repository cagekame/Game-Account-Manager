package com.rkbapps.gdealz.ui.tab.free

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.rkbapps.gdealz.connect.GiveawayClaimer
import com.rkbapps.gdealz.connect.StoreLibrary
import com.rkbapps.gdealz.connect.isOwned
import com.rkbapps.gdealz.connect.isUsableWith
import com.rkbapps.gdealz.db.NotificationPreferencesRepository
import com.rkbapps.gdealz.db.PreferenceManager
import com.rkbapps.gdealz.db.dao.GiveawaysDao
import com.rkbapps.gdealz.models.FreeDealsFilter
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.models.isDlc
import com.rkbapps.gdealz.models.visibleWith
import com.rkbapps.gdealz.network.GiveawayPlatformNames
import com.rkbapps.gdealz.network.GiveawayTypes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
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
    private val preferences: PreferenceManager,
    private val notificationPreferences: NotificationPreferencesRepository,
    library: StoreLibrary,
) : ViewModel() {

    private val _filter = MutableStateFlow(FreeDealsFilter())
    val filter = _filter.asStateFlow()


    val types = giveawaysDao.getTypes().map { rows -> rows.distinct().sorted() }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val giveaways = giveawaysDao.getGiveawaysByOrder()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // A game the user already has, on any connected store, is not offered again; DLC only for games they have.
    private val allUnclaimed = giveawaysDao.getGiveawaysByClaimed(false).combine(library.games) { items, games ->
        val ownedKeys = games.map { it.matchKey }.toSet()
        items.filter { !it.isOwned(ownedKeys) && it.isUsableWith(games) }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    /** All of them, even with nothing to show today: the choice also holds for later offers. */
    val stores = GiveawayPlatformNames.ALL

    val hasDlc = allUnclaimed.map { items -> items.any { it.isDlc } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val unClaimedGiveaway = allUnclaimed.combine(_filter){ items, filter ->
        items.visibleWith(filter)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val giveawayState = repository.giveawayState


    init {
        viewModelScope.launch {
            val saved = preferences.getObjectSynchronous(PreferenceManager.HOME_STORES, Array<String>::class.java)
            _filter.update { it.copy(stores = saved.orEmpty().filter { store -> store in stores }) }
            _filter.map { it.stores }.distinctUntilChanged().drop(1).collect {
                preferences.saveObject(PreferenceManager.HOME_STORES, it)
            }
        }
        // DLC chosen in the settings is listed from the start; the chip changes it for the moment.
        viewModelScope.launch {
            notificationPreferences.preferences.map { GiveawayTypes.DLC in it.types }.distinctUntilChanged()
                .collect { chosen -> _filter.update { it.copy(showDlc = chosen) } }
        }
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

    fun showAllStores() = _filter.update { it.copy(stores = emptyList()) }

    fun toggleDlc() = _filter.update { it.copy(showDlc = !it.showDlc) }

    fun clearFilter(){
        _filter.value = FreeDealsFilter()
    }

    /** Claims in place where the store allows it, otherwise opens the offer's page. */
    fun claim(context: Context, giveaway: Giveaway) {
        viewModelScope.launch { claimer.open(context, giveaway) }
    }

}
