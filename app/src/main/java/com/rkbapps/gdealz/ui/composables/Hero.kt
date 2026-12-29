@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.rkbapps.gdealz.ui.composables

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Sits on artwork, so it is the same in both themes. */
private val HeroButtonScrim = Color(0xA8131318)

/** Keeps the light status bar icons readable on bright art. */
@Composable
internal fun HeroStatusBarScrim() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent)))
    )
}

/** Light status bar icons over the hero art; the theme's own icons once the bar turns solid. */
@Composable
internal fun HeroStatusBarIcons(isPastHero: Boolean) {
    val window = LocalActivity.current?.window
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    DisposableEffect(window, isPastHero, isLightSurface) {
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (!isPastHero) controller?.isAppearanceLightStatusBars = false
        onDispose {
            // Past the hero nothing was changed, and the screenshot viewer may own the icons by now.
            if (!isPastHero) controller?.isAppearanceLightStatusBars = isLightSurface
        }
    }
}

/** Full height of a top bar drawn over the hero, status bar included. */
@Composable
internal fun heroTopBarHeightPx(): Int {
    val density = LocalDensity.current
    return WindowInsets.statusBars.getTop(density) +
        with(density) { TopAppBarDefaults.TopAppBarExpandedHeight.roundToPx() }
}

/** True once the first item (the hero) no longer fills the area behind the top bar. */
internal fun LazyListState.isPastHero(topBarHeightPx: Int): Boolean {
    val hero = layoutInfo.visibleItemsInfo.firstOrNull() ?: return false
    return hero.index > 0 || hero.size + hero.offset < topBarHeightPx
}

/** Clear over the hero art, solid once page content would otherwise run under the clock and buttons. */
@Composable
internal fun heroTopBarColors(isPastHero: Boolean): TopAppBarColors {
    val surface = MaterialTheme.colorScheme.surface
    val container by animateColorAsState(
        targetValue = if (isPastHero) surface else surface.copy(alpha = 0f),
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()
    )
    return TopAppBarDefaults.topAppBarColors(
        containerColor = container,
        scrolledContainerColor = container,
    )
}

@Composable
internal fun HeroButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = HeroButtonScrim,
        contentColor = Color.White,
        modifier = modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
        }
    }
}
