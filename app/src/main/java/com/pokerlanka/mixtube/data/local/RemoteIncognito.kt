package com.pokerlanka.mixtube.data.local

/**
 * Incognito that a linked device driving this one asked for, apart from this device's own switch.
 * It lasts until a device drives this one without Incognito, the driving device lets go, or someone
 * starts a video here. Kept in memory only, so it never outlives the playback it covers.
 */
object RemoteIncognito {
    @Volatile var isActive: Boolean = false
        private set

    fun set(active: Boolean) {
        isActive = active
    }

    fun end() = set(false)
}
