package com.pokerlanka.mixtube.ui.screens.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.pokerlanka.mixtube.R

/** The Home logo: a tap does what tapping the Home tab again does, a long-press switches Incognito. */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.homeLogoClicks(
    clickLabel: String,
    longClickLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
): Modifier = combinedClickable(onClickLabel = clickLabel, onLongClickLabel = longClickLabel, onClick = onClick, onLongClick = onLongClick)

/** The MixTube badge the splash screen shows, in its own brand colours rather than the theme's. */
@Composable
internal fun HomeLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_mixtube_logo),
        contentDescription = stringResource(R.string.app_name),
        modifier = modifier,
    )
}
