package com.pokerlanka.flow.ui.screens.playlists

import com.pokerlanka.flow.data.model.PlaylistInfo
import com.pokerlanka.flow.data.playlist.PlaylistListOrder
import com.pokerlanka.flow.data.playlist.sortedFor
import com.pokerlanka.flow.ui.components.library.PlaylistOwnershipFilter

/**
 * Owned playlists lead saved ones in every order except [PlaylistListOrder.CUSTOM], where the
 * viewer's own arrangement decides.
 */
internal fun orderedPlaylists(
    owned: List<PlaylistInfo>,
    saved: List<PlaylistInfo>,
    filter: PlaylistOwnershipFilter,
    order: PlaylistListOrder,
): List<PlaylistInfo> =
    if (order == PlaylistListOrder.CUSTOM) {
        filter.select(owned, saved).sortedFor(order)
    } else {
        filter.select(owned.sortedFor(order), saved.sortedFor(order))
    }
