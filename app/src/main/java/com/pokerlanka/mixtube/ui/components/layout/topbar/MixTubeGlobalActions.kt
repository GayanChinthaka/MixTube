package com.pokerlanka.mixtube.ui.components.layout.topbar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * App-shell destinations that must stay reachable from every root screen.
 *
 * Root tabs 3 (Subscriptions) and 4 (Library) can never be hidden, so rendering these actions on
 * every backless destination keeps Settings reachable for any navigation configuration, even with
 * Home turned off.
 */
@Immutable
data class MixTubeGlobalActions(
    val onOpenSettings: () -> Unit,
)

/**
 * Static because the provided value is remembered for the lifetime of the shell and never changes;
 * reading it must never invalidate a screen.
 */
val LocalMixTubeGlobalActions = staticCompositionLocalOf<MixTubeGlobalActions?> { null }

/**
 * Publishes the shell's global actions to every [MixTubeTopBar] below it. Call once, around the
 * `NavHost`.
 */
@Composable
fun ProvideMixTubeGlobalActions(
    onOpenSettings: () -> Unit,
    content: @Composable () -> Unit,
) {
    val actions =
        remember(onOpenSettings) {
            MixTubeGlobalActions(
                onOpenSettings = onOpenSettings,
            )
        }
    CompositionLocalProvider(LocalMixTubeGlobalActions provides actions, content = content)
}
