package com.rkbapps.gdealz.ui.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.rkbapps.gdealz.R
import com.rkbapps.gdealz.ui.theme.BrandShapes
import com.rkbapps.gdealz.ui.theme.PriceTextStyles
import com.rkbapps.gdealz.ui.theme.extendedColors

/**
 * Discount badge: lime Sunny for a price cut, gold Burst for a giveaway.
 * The shape alone tells the two apart, so it never relies on color.
 */
@Composable
fun DiscountBadge(
    cut: Int,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp,
    textStyle: TextStyle = PriceTextStyles.small.copy(fontSize = 15.sp),
) {
    val isFree = cut == 100
    val colors = MaterialTheme.extendedColors
    Box(
        modifier = modifier
            .size(size)
            .background(
                color = if (isFree) colors.giftFill else colors.dealFill,
                shape = if (isFree) BrandShapes.giveaway else BrandShapes.discount
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (isFree) stringResource(R.string.free).uppercase() else "-$cut%",
            style = textStyle,
            color = if (isFree) colors.onGiftFill else colors.onDealFill,
            maxLines = 1,
        )
    }
}

/** Box art with a clover placeholder while loading or when the store has no art. */
@Composable
fun DealPoster(url: String?, modifier: Modifier = Modifier) {
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
        loading = { PosterPlaceholder() },
        error = { PosterPlaceholder() },
    )
}

@Composable
private fun PosterPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = (-10).dp, y = 26.dp)
                .scale(1.3f)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), BrandShapes.placeholder)
        )
    }
}
