package com.pokerlanka.mixtube.ui.components.layout.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.data.local.DEFAULT_NAV_TAB_ORDER

/** The downloads page other screens open over themselves, with a back arrow. */
const val DOWNLOADS_ROUTE = "downloads"

/** The Downloads tab's own copy of that page, so the page opened from Library never shows the bar. */
const val DOWNLOADS_TAB_ROUTE = "downloadsTab"

/**
 * A root destination of the app's primary navigation.
 *
 * [id] is what `navTabOrder` and `defaultNavTabIndex` persist, so it must never be renumbered.
 */
enum class MixTubeTab(
    val id: Int,
    val route: String,
    @StringRes val labelRes: Int,
) {
    Home(0, "home", R.string.nav_home),
    Shorts(1, "shorts", R.string.nav_shorts),
    Subscriptions(3, "subscriptions", R.string.nav_subs),
    Library(4, "library", R.string.nav_library),
    Search(5, "search", R.string.nav_search),
    Explore(6, "categories", R.string.nav_explore),
    Downloads(7, DOWNLOADS_TAB_ROUTE, R.string.nav_downloads),
    ;

    companion object {
        fun fromId(id: Int): MixTubeTab? = entries.firstOrNull { it.id == id }
    }
}

@Composable
fun MixTubeTab.icon(selected: Boolean): ImageVector =
    when (this) {
        MixTubeTab.Home -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
        MixTubeTab.Shorts -> ImageVector.vectorResource(if (selected) R.drawable.ic_shorts_filled else R.drawable.ic_shorts)
        MixTubeTab.Subscriptions -> if (selected) Icons.Filled.Subscriptions else Icons.Outlined.Subscriptions
        MixTubeTab.Library -> if (selected) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
        MixTubeTab.Search -> if (selected) Icons.Filled.Search else Icons.Outlined.Search
        MixTubeTab.Explore -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
        MixTubeTab.Downloads -> if (selected) Icons.Filled.Download else Icons.Outlined.Download
    }

data class NavigationVisibility(
    val home: Boolean = true,
    val shorts: Boolean = true,
    val search: Boolean = false,
    val categories: Boolean = false,
    val downloads: Boolean = false,
)

/**
 * The tabs to show, in the user's order. Subscriptions and Library cannot be hidden: every root
 * destination carries Notifications and Settings in its top bar, so one must always exist.
 */
fun visibleMixTubeTabs(
    order: List<Int>,
    visibility: NavigationVisibility,
): List<MixTubeTab> {
    val enabled =
        buildSet {
            if (visibility.home) add(MixTubeTab.Home)
            if (visibility.shorts) add(MixTubeTab.Shorts)
            add(MixTubeTab.Subscriptions)
            add(MixTubeTab.Library)
            if (visibility.search) add(MixTubeTab.Search)
            if (visibility.categories) add(MixTubeTab.Explore)
            if (visibility.downloads) add(MixTubeTab.Downloads)
        }
    return (order + DEFAULT_NAV_TAB_ORDER)
        .distinct()
        .mapNotNull(MixTubeTab::fromId)
        .filter(enabled::contains)
}

fun resolveDefaultMixTubeTab(
    preferredId: Int,
    order: List<Int>,
    visibility: NavigationVisibility,
): MixTubeTab {
    val visible = visibleMixTubeTabs(order, visibility)
    return visible.firstOrNull { it.id == preferredId } ?: visible.first()
}
