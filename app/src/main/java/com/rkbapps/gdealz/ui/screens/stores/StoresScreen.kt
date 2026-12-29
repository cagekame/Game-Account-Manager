package com.rkbapps.gdealz.ui.screens.stores

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.connect.ConnectedStore
import com.rkbapps.gdealz.connect.StoreWebActivity
import com.rkbapps.gdealz.navigation.Routes

/** Asked once on first launch, and reachable from Settings afterwards. */
@Composable
fun StoresScreen(
    navController: NavHostController,
    isFirstRun: Boolean,
    viewModel: StoresViewModel = hiltViewModel(),
) {
    val connected by viewModel.connected.collectAsStateWithLifecycle()
    val autoClaim by viewModel.autoClaim.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        bottomBar = {
            Button(
                onClick = {
                    if (isFirstRun) {
                        viewModel.finishOnboarding {
                            navController.navigate(Routes.Main) {
                                popUpTo<Routes.Stores> { inclusive = true }
                            }
                        }
                    } else {
                        navController.navigateUp()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Text(
                    stringResource(
                        when {
                            !isFirstRun -> R.string.done
                            connected.isEmpty() -> R.string.stores_skip
                            else -> R.string.stores_continue
                        }
                    )
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.stores_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.stores_intro), style = MaterialTheme.typography.bodyMedium)

            ConnectedStore.entries.forEach { store ->
                StoreRow(
                    store = store,
                    isConnected = store in connected,
                    onConnect = { context.startActivity(StoreWebActivity.loginIntent(context, store)) },
                    onDisconnect = { viewModel.disconnect(store) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.auto_claim), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.auto_claim_desc), style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = autoClaim, onCheckedChange = viewModel::setAutoClaim)
            }

            Text(
                stringResource(R.string.stores_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StoreRow(
    store: ConnectedStore,
    isConnected: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(store.displayName, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(store.description), style = MaterialTheme.typography.bodySmall)
            }
            if (isConnected) {
                OutlinedButton(onClick = onDisconnect) { Text(stringResource(R.string.store_disconnect)) }
            } else {
                Button(onClick = onConnect) { Text(stringResource(R.string.store_connect)) }
            }
        }
    }
}
