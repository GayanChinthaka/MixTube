package com.pokerlanka.flow.widget.core

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.pokerlanka.flow.BuildConfig
import com.pokerlanka.flow.R
import com.pokerlanka.flow.widget.core.theme.lastWidgetPreviewStamp
import com.pokerlanka.flow.widget.core.theme.lastWidgetThemeSignature
import com.pokerlanka.flow.widget.core.theme.widgetThemeSignatureFlow
import com.pokerlanka.flow.widget.core.theme.writeWidgetPreviewStamp
import com.pokerlanka.flow.widget.core.theme.writeWidgetThemeSignature
import com.pokerlanka.flow.widget.downloads.DownloadsWidget
import com.pokerlanka.flow.widget.downloads.DownloadsWidgetReceiver
import com.pokerlanka.flow.widget.playlist.PlaylistWidget
import com.pokerlanka.flow.widget.playlist.PlaylistWidgetReceiver
import com.pokerlanka.flow.widget.quickactions.QuickActionsWidget
import com.pokerlanka.flow.widget.quickactions.QuickActionsWidgetReceiver
import com.pokerlanka.flow.widget.recent.RecentlyPlayedWidget
import com.pokerlanka.flow.widget.recent.RecentlyPlayedWidgetReceiver
import kotlin.reflect.KClass

/** Registry of every Flow widget: re-renders them on theme changes, publishes previews, lists them in Settings. */
object FlowWidgets {
    /**
     * Re-renders every placed widget whenever the app's palette actually changes.
     *
     * The baseline is persisted rather than positional. Glance turns each `updateAll` into one
     * `SessionWorker` per placed instance, and a session lives about fifty seconds registering a
     * global snapshot write observer that taxes every frame the app draws in that window — so a
     * launch that re-renders widgets for nothing is expensive, and ten to twenty of them was the
     * measured cost of a `drop(1)` that could only ever mean "first value I have seen this
     * process", never "same as last time".
     *
     * Persisting it also closes the opposite hole: a theme change made while this Activity is not
     * alive (the TV appearance settings) used to be swallowed by that same `drop(1)`.
     */
    suspend fun observeThemeChanges(context: Context) {
        val appContext = context.applicationContext
        var lastSignature = appContext.lastWidgetThemeSignature()
        widgetThemeSignatureFlow(appContext).collect { signature ->
            val persisted = signature.persistedForm()
            publishPreviewsIfStale(appContext, persisted)
            if (persisted == lastSignature) return@collect
            lastSignature = persisted
            appContext.writeWidgetThemeSignature(persisted)
            updateAll(appContext)
        }
    }

    suspend fun updateAll(
        context: Context,
        except: Set<KClass<out GlanceAppWidget>> = emptySet(),
    ) {
        catalog.map { it.widget() }.filterNot { it::class in except }.forEach { it.updateAll(context) }
    }

    /**
     * Re-renders the picker previews (Android 15+) after an update or a palette change. The platform
     * rate-limits the call, so it runs once per version and theme, never on every launch.
     */
    private suspend fun publishPreviewsIfStale(
        context: Context,
        themeSignature: String,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val stamp = "${BuildConfig.VERSION_CODE}|$themeSignature"
        if (context.lastWidgetPreviewStamp() == stamp) return
        val manager = GlanceAppWidgetManager(context)
        // Some profiles, such as a Private Space, reject our own providers as invalid (#1357), and
        // Glance passes that binder exception straight through.
        val published =
            try {
                catalog.all { entry ->
                    manager.setWidgetPreviews(entry.receiver) == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS
                }
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Widget previews rejected: ${e.message}")
                false
            }
        Log.i(TAG, "Widget previews published: $published")
        if (published) context.writeWidgetPreviewStamp(stamp)
    }

    private const val TAG = "FlowWidgets"

    val catalog: List<FlowWidgetEntry> =
        listOf(
            FlowWidgetEntry(
                id = "playlist",
                receiver = PlaylistWidgetReceiver::class,
                widget = ::PlaylistWidget,
                label = R.string.widget_playlist_label,
                description = R.string.widget_playlist_description,
                icon = R.drawable.ic_widget_library,
            ),
            FlowWidgetEntry(
                id = "continue_watching",
                receiver = RecentlyPlayedWidgetReceiver::class,
                widget = ::RecentlyPlayedWidget,
                label = R.string.widget_recently_played_label,
                description = R.string.widget_recently_played_description,
                icon = R.drawable.ic_widget_history,
            ),
            FlowWidgetEntry(
                id = "downloads",
                receiver = DownloadsWidgetReceiver::class,
                widget = ::DownloadsWidget,
                label = R.string.widget_downloads_label,
                description = R.string.widget_downloads_description,
                icon = R.drawable.ic_widget_download,
            ),
            FlowWidgetEntry(
                id = "quick_actions",
                receiver = QuickActionsWidgetReceiver::class,
                widget = ::QuickActionsWidget,
                label = R.string.widget_quick_actions_label,
                description = R.string.widget_quick_actions_description,
                icon = R.drawable.ic_widget_search,
            ),
        )
}

/** One widget as Settings lists it: what to pin, and how to describe it. */
class FlowWidgetEntry(
    val id: String,
    val receiver: KClass<out GlanceAppWidgetReceiver>,
    val widget: () -> GlanceAppWidget,
    @StringRes val label: Int,
    @StringRes val description: Int,
    @DrawableRes val icon: Int,
)
