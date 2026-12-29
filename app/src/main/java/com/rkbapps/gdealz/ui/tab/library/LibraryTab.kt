package com.rkbapps.gdealz.ui.tab.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.connect.ConnectedStore
import com.rkbapps.gdealz.connect.LibraryState
import com.rkbapps.gdealz.navigation.Routes
import com.rkbapps.gdealz.ui.composables.SelectableChip
import com.rkbapps.gdealz.ui.composables.StoreChip

/** Searches the libraries of the connected stores and says where each game is owned. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryTab(navController: NavHostController, viewModel: LibraryViewModel = hiltViewModel()) {
    val states by viewModel.states.collectAsStateWithLifecycle()
    val games by viewModel.games.collectAsStateWithLifecycle()
    val failures by viewModel.failures.collectAsStateWithLifecycle()
    val shownStore by viewModel.store.collectAsStateWithLifecycle()
    val counts by viewModel.counts.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val stores = states ?: return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.my_games)) },
                actions = {
                    if (stores.isNotEmpty()) {
                        IconButton(
                            onClick = viewModel::refresh,
                            enabled = LibraryState.READING !in stores.values
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.library_refresh))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (stores.isEmpty()) {
                Text(stringResource(R.string.library_connect_first), style = MaterialTheme.typography.bodyLarge)
                Button(onClick = { navController.navigate(Routes.Stores()) }) {
                    Text(stringResource(R.string.stores_title))
                }
                return@Column
            }

            OutlinedTextField(
                value = query,
                onValueChange = viewModel::search,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.library_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.search("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear_search))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (stores.size > 1) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelectableChip(
                        label = stringResource(R.string.all),
                        selected = shownStore == null,
                        onClick = { viewModel.show(null) }
                    )
                    stores.keys.forEach { store ->
                        SelectableChip(
                            label = "${store.displayName} (${counts[store] ?: 0})",
                            selected = store == shownStore,
                            onClick = { viewModel.show(store) }
                        )
                    }
                }
            }

            LibraryStatus(stores, failures)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (games.isNotEmpty()) {
                    item(key = "count") {
                        Text(
                            pluralStringResource(R.plurals.fav_games_count, games.size, games.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (query.isNotBlank()) {
                    val read = stores.filter { (store, state) ->
                        state == LibraryState.READ && (shownStore == null || store == shownStore)
                    }.keys
                    if (read.isNotEmpty()) item(key = "not_found") {
                        Text(
                            stringResource(R.string.library_not_found, read.joinToString(", ") { it.displayName }),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                items(games, key = { "game:${it.key}" }) { GameRow(it) }
            }
        }
    }
}

/** Says which lists are missing, so that "not found" is never mistaken for "not owned". */
@Composable
private fun LibraryStatus(stores: Map<ConnectedStore, LibraryState>, failures: Map<ConnectedStore, String>) {
    fun names(vararg wanted: LibraryState) =
        stores.filterValues { it in wanted }.keys.joinToString(", ") { it.displayName }

    val reading = names(LibraryState.READING)
    val missing = names(LibraryState.FAILED, LibraryState.UNREAD)
    if (reading.isNotEmpty()) {
        Text(stringResource(R.string.library_reading, reading), style = MaterialTheme.typography.bodyMedium)
    }
    if (missing.isNotEmpty()) {
        Text(
            stringResource(R.string.library_failed, missing),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
    stores.filterValues { it == LibraryState.FAILED }.keys.forEach { store ->
        failures[store]?.let {
            Text(
                "${store.displayName}: $it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameRow(game: LibraryGame) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(game.title, style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                game.stores.forEach { StoreChip(it.displayName) }
            }
        }
    }
}
