package com.rkbapps.gdealz.ui.tab.free

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.models.Giveaway
import com.rkbapps.gdealz.navigation.Routes
import com.rkbapps.gdealz.network.GiveawayTypes
import com.rkbapps.gdealz.ui.composables.ErrorScreen
import com.rkbapps.gdealz.ui.composables.DealPoster
import com.rkbapps.gdealz.ui.composables.DiscountBadge
import com.rkbapps.gdealz.ui.composables.SelectableChip
import com.rkbapps.gdealz.ui.theme.GroupedListGap
import com.rkbapps.gdealz.ui.theme.GroupedListShapes
import com.rkbapps.gdealz.ui.theme.PriceTextStyles
import com.rkbapps.gdealz.ui.theme.extendedColors
import com.rkbapps.gdealz.util.toPlatformList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import androidx.compose.ui.platform.LocalLocale


/** The featured card's corners: hero on top, then it joins the grouped list below. */
private val FeaturedShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 8.dp, bottomEnd = 8.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FreeDealsTabExpressive(
    navController: NavHostController,
    viewModel: FreeDealsViewModel = hiltViewModel()
) {
    val hasHidden by viewModel.hasHidden.collectAsStateWithLifecycle()
    val hasDlc by viewModel.hasDlc.collectAsStateWithLifecycle()
    val unclaimed by viewModel.unClaimedGiveaway.collectAsStateWithLifecycle()
    val giveawayState by viewModel.giveawayState.collectAsStateWithLifecycle()
    val appliedFilter by viewModel.filter.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val now = rememberNow()

    val openDetails: (Giveaway) -> Unit = { navController.navigate(Routes.FreeGameDetails(it.id)) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // In the list of hidden games the same gesture brings one back.
    val toggleHidden: (Giveaway) -> Unit = { giveaway ->
        val hide = !appliedFilter.showHidden
        viewModel.setHidden(giveaway, hide)
        if (hide) scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = context.getString(R.string.game_hidden, giveaway.title),
                actionLabel = context.getString(R.string.undo),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.setHidden(giveaway, false)
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    FreeHeader(liveCount = unclaimed.count { isActive(it, now) })
                }
            )
        }
    ){ innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(top = innerPadding.calculateTopPadding())
        ) {


            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SelectableChip(
                    label = stringResource(R.string.all),
                    selected = appliedFilter.stores.isEmpty(),
                    onClick = viewModel::showAllStores
                )
                viewModel.stores.forEach { store ->
                    SelectableChip(
                        label = store,
                        selected = store in appliedFilter.stores,
                        onClick = { viewModel.toggleStore(store) }
                    )
                }
                if (hasDlc) {
                    SelectableChip(
                        label = GiveawayTypes.DLC,
                        selected = appliedFilter.showDlc,
                        onClick = viewModel::toggleDlc
                    )
                }
                if (hasHidden) {
                    SelectableChip(
                        label = stringResource(R.string.hidden_games),
                        selected = appliedFilter.showHidden,
                        onClick = viewModel::toggleHidden
                    )
                }
            }

            when {
                giveawayState.isLoading -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator(modifier = Modifier.size(64.dp))
                }

                giveawayState.error != null -> ErrorScreen(
                    giveawayState.error ?: stringResource(R.string.unknown)
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(GroupedListGap * 2),
                ) {
                    unclaimedItems(
                        giveaways = unclaimed,
                        now = now,
                        onOpen = openDetails,
                        onClaim = { viewModel.claim(context, it) },
                        onLongPress = toggleHidden
                    )
                }
            }
        }
    }
}

/** Current time that ticks every minute, so countdowns stay honest while the tab is open. */
@Composable
internal fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1.minutes)
            now = System.currentTimeMillis()
        }
    }
    return now
}

private val apiDateFormat get() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

internal fun parseApiDate(value: String): Long? =
    runCatching { apiDateFormat.parse(value)?.time }.getOrNull()

private fun isActive(giveaway: Giveaway, now: Long): Boolean =
    parseApiDate(giveaway.endDate)?.let { it > now } ?: true

/** GamerPower lists "PC" alongside the actual storefront; the storefront is what users care about. */
internal fun Giveaway.storeName(): String {
    val platforms = platforms.toPlatformList()
    return platforms.firstOrNull { it != "PC" && it != "DRM-Free" } ?: platforms.firstOrNull() ?: ""
}

@Composable
private fun remainingText(endMillis: Long, now: Long): String {
    val minutes = ((endMillis - now) / 60_000).coerceAtLeast(0)
    val days = minutes / (60 * 24)
    val hours = (minutes / 60) % 24
    return when {
        minutes <= 0 -> stringResource(R.string.giveaway_ended)
        days > 0 -> stringResource(R.string.duration_days_hours, days, hours)
        hours > 0 -> stringResource(R.string.duration_hours_minutes, hours, minutes % 60)
        else -> stringResource(R.string.duration_minutes, minutes)
    }
}

@Composable
private fun FreeHeader(liveCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f),) {
            Text(
                text = pluralStringResource(R.plurals.giveaways_live, liveCount, liveCount),
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.extendedColors.giftContent,
            )
            Text(
                text = stringResource(R.string.free_to_keep),
                style = MaterialTheme.typography.displayMediumEmphasized,
            )
        }
    }
}

private fun LazyListScope.unclaimedItems(
    giveaways: List<Giveaway>,
    now: Long,
    onOpen: (Giveaway) -> Unit,
    onClaim: (Giveaway) -> Unit,
    onLongPress: (Giveaway) -> Unit,
) {
    if (giveaways.isEmpty()) {
        item(key = "empty") { ErrorScreen(stringResource(R.string.no_active_giveaways)) }
        return
    }
    val featured = giveaways.first()
    item(key = featured.id) {
        FeaturedGiveaway(
            giveaway = featured,
            now = now,
            shape = if (giveaways.size == 1) MaterialTheme.shapes.extraLarge else FeaturedShape,
            onOpen = { onOpen(featured) },
            onClaim = { onClaim(featured) },
            onLongPress = { onLongPress(featured) },
            modifier = Modifier.animateItem()
        )
    }
    val rest = giveaways.drop(1)
    itemsIndexed(rest, key = { _, it -> it.id }) { index, giveaway ->
        // Index + 1 because the featured card already occupies the top of the group.
        GiveawayRow(
            giveaway = giveaway,
            shape = GroupedListShapes.forIndex(index + 1, rest.size + 1),
            onClick = { onOpen(giveaway) },
            onLongClick = { onLongPress(giveaway) },
            trailing = {
                parseApiDate(giveaway.endDate)?.let { end ->
                    Text(
                        text = stringResource(R.string.time_left, remainingText(end, now)),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = MaterialTheme.extendedColors.giftContent,
                    )
                }
            },
            modifier = Modifier.animateItem()
        )
    }
}

@Composable
private fun FeaturedGiveaway(
    giveaway: Giveaway,
    now: Long,
    shape: Shape,
    onOpen: () -> Unit,
    onClaim: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gift = MaterialTheme.extendedColors
    val end = parseApiDate(giveaway.endDate)
    val published = parseApiDate(giveaway.publishedDate)
    val store = giveaway.storeName()

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
    ) {
        Column {
            Box {
                DealPoster(
                    url = giveaway.image,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                )
                DiscountBadge(
                    cut = 100,
                    size = 72.dp,
                    textStyle = PriceTextStyles.small.copy(fontSize = 16.sp),
                    modifier = Modifier.padding(14.dp)
                )
            }
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = giveaway.title,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        MetaLine(giveaway, showWorth = true)
                    }
                    TypeTag(giveaway.type)
                }

                if (end != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.ends_in, remainingText(end, now)),
                                style = MaterialTheme.typography.labelLargeEmphasized
                            )
                            Text(
                                text = SimpleDateFormat("EEE, d MMM · h:mm a", LocalLocale.current.platformLocale).format(end),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // Time left in the offer, draining as the deadline approaches.
                        val remaining = if (published != null && end > published) {
                            ((end - now).toFloat() / (end - published)).coerceIn(0f, 1f)
                        } else 1f
                        LinearWavyProgressIndicator(
                            progress = { remaining },
                            color = gift.giftContent,
                            trackColor = gift.giftContainer,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onClaim,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = gift.giftFill,
                            contentColor = gift.onGiftFill
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (store.isNotEmpty()) stringResource(R.string.claim_on, store)
                            else stringResource(R.string.claim),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GiveawayRow(
    giveaway: Giveaway,
    shape: Shape,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DealPoster(
                url = giveaway.thumbnail,
                modifier = Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.large)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = giveaway.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MetaLine(giveaway, showWorth = false)
            }
            trailing()
        }
    }
}

@Composable
private fun MetaLine(giveaway: Giveaway, showWorth: Boolean) {
    Row {
        Text(
            text = listOf(giveaway.storeName(), giveaway.type).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (showWorth && giveaway.worth.isNotBlank() && giveaway.worth != "N/A") {
            Text(
                text = " · ",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = giveaway.worth,
                style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TypeTag(type: String) {
    Text(
        text = type.uppercase(),
        style = MaterialTheme.typography.labelMediumEmphasized,
        maxLines = 1,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

