package com.pokerlanka.mixtube.ui

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.notification.NotificationHelper
import com.pokerlanka.mixtube.player.GlobalPlayerState
import com.pokerlanka.mixtube.ui.components.settings.SettingsDestination
import com.pokerlanka.mixtube.ui.components.settings.SettingsTarget
import com.pokerlanka.mixtube.ui.screens.update.UPDATE_ROUTE
import kotlinx.coroutines.launch

/** What MainActivity is started or re-delivered with: a link, a widget or notification route or a share. */
internal class IncomingIntents(
    private val activity: ComponentActivity,
    private val links: IncomingLinks,
) {
    /** Whether the launch intent of an activity created from [savedState] was already opened. */
    fun isRestoring(savedState: Bundle?): Boolean = savedState != null

    /** [isRestoringState]: a recreated activity gets its launch intent again. */
    fun handle(
        intent: Intent,
        isRestoringState: Boolean,
    ) {
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_LINKED, false)) {
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_LINKED)
            links.openRoute("settings?target=${SettingsTarget(SettingsDestination.SYNC).encode()}")
            return
        }
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_UPDATE, false)) {
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_UPDATE)
            links.openRoute(UPDATE_ROUTE)
            return
        }
        val notificationVideoId = intent.getStringExtra("notification_video_id") ?: intent.getStringExtra("video_id")

        val widgetRoute =
            intent.getStringExtra(
                com.pokerlanka.mixtube.widget.core.action.WidgetDeepLink.EXTRA_WIDGET_ROUTE,
            )
        if (widgetRoute != null) {
            intent.removeExtra(com.pokerlanka.mixtube.widget.core.action.WidgetDeepLink.EXTRA_WIDGET_ROUTE)
            links.openRoute(widgetRoute)
            return
        }

        val linkText = linkTextOf(intent)
        if (linkText != null && intent.component?.className?.endsWith(DOWNLOAD_SHARE_ALIAS) == true) {
            if (!isRestoringState && !links.openDownload(linkText)) {
                Toast.makeText(activity, R.string.share_download_not_a_video, Toast.LENGTH_LONG).show()
            }
            return
        }
        if (linkText != null) {
            val understood = links.openLink(linkText, isShared = intent.action == Intent.ACTION_SEND, isRestoring = isRestoringState)
            if (!understood && !isRestoringState) Toast.makeText(activity, R.string.link_not_supported, Toast.LENGTH_LONG).show()
            return
        }

        if (intent.getBooleanExtra("open_video_player", false)) {
            intent.removeExtra("open_video_player")
            val currentVideoId = GlobalPlayerState.currentVideo.value?.id
            if (currentVideoId != null) links.openVideo(currentVideoId)
            return
        }

        val isShort = intent.getBooleanExtra("is_short", false) || intent.getBooleanExtra("is_shorts", false)
        notificationVideoId?.let { links.openVideo(it, isShort = isShort) }
    }

    private companion object {
        /** The share-menu entry Download with MixTube: an activity-alias of MainActivity in the manifest. */
        const val DOWNLOAD_SHARE_ALIAS = ".DownloadShareAlias"
    }
}
