package com.pokerlanka.mixtube.sync.protocol

/** Canonical collection identifiers exchanged over the wire */
object SyncCollection {
    const val WATCH_HISTORY = "watch_history"
    const val PLAYLISTS = "playlists"
    const val LIKES = "likes"
    const val SETTINGS = "settings"
    const val MIXTUBE_NEURO_BRAIN = "flow_neuro_brain"

    /** Subscription **groups** (the folders), not the channels themselves. */
    const val SUBSCRIPTIONS = "subscriptions"

    /** The channels the user actually follows. Separate from [SUBSCRIPTIONS] on the wire because a
     * group only references channel ids — it can neither create a subscription that is in no group
     * nor express an unsubscribe. */
    const val SUBSCRIBED_CHANNELS = "subscribed_channels"

    /** Collections Android can exchange. */
    val ANDROID_SYNCABLE =
        listOf(
            WATCH_HISTORY,
            PLAYLISTS,
            LIKES,
            SETTINGS,
            MIXTUBE_NEURO_BRAIN,
            SUBSCRIBED_CHANNELS,
            SUBSCRIPTIONS,
        )
}
