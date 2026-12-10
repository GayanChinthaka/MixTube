package com.pokerlanka.mixtube.player

import android.app.ActivityManager
import android.content.Context

/**
 * Ends the player the way closing it yourself does, so its service stops and its
 * notification goes. It holds no Activity, so it works however the timer was set and whether or not
 * a screen is still open.
 */
internal object PlaybackShutdown {
    /** The sleep timer's Close app: also removes MixTube's tasks. The process is left to Android: with nothing running it is only cached. */
    fun closeApp(context: Context) {
        stopPlayers()
        context.getSystemService(ActivityManager::class.java)?.appTasks?.forEach { it.finishAndRemoveTask() }
    }

    private fun stopPlayers() {
        EnhancedPlayerManager.getInstance().stopBackgroundService()
        GlobalPlayerState.release()
    }
}
