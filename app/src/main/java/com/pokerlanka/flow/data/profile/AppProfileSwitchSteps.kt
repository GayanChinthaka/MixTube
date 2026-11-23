package com.pokerlanka.flow.data.profile

import android.app.ActivityOptions
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.window.SplashScreen
import dagger.hilt.android.qualifiers.ApplicationContext
import com.pokerlanka.flow.data.backup.BackupCoordinator
import com.pokerlanka.flow.data.recommendation.FlowNeuroEngine
import com.pokerlanka.flow.data.stats.VideoStatsRecorder
import com.pokerlanka.flow.notification.NotificationHelper
import com.pokerlanka.flow.player.PlaybackShutdown
import com.pokerlanka.flow.sync.SyncManager
import com.pokerlanka.flow.sync2.service.LinkedSync
import com.pokerlanka.flow.utils.potoken.PoTokenGenerator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject

/** The switch steps on a device. It only calls the release and save paths the app already has. */
class AppProfileSwitchSteps
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val neuroEngine: FlowNeuroEngine,
        private val videoStats: VideoStatsRecorder,
        private val sync: dagger.Lazy<SyncManager>,
        private val linked: dagger.Lazy<LinkedSync>,
        private val backups: dagger.Lazy<BackupCoordinator>,
        private val slices: dagger.Lazy<ProfileSlices>,
    ) : ProfileSwitchSteps {
        private val registry: ProfileRegistry get() = ActiveProfile.registry(context)

        override suspend fun refusal(target: String): SwitchRefusal? =
            when {
                target == ActiveProfile.get(context).id -> SwitchRefusal.ALREADY_ACTIVE

                // Both write this profile's data until they finish; the restart would cut them off halfway.
                sync.get().isBusy || linked.get().syncing.value -> SwitchRefusal.SYNC_RUNNING

                backups.get().isRunning -> SwitchRefusal.BACKUP_RUNNING

                registry.state
                    .first()
                    .profiles
                    .none { it.id == target } -> SwitchRefusal.UNKNOWN_PROFILE

                else -> null
            }

        private var gateClosedAt = 0L

        override fun closeGate(target: String) {
            gateClosedAt = SystemClock.elapsedRealtime()
            ProfileSwitchGate.close(target)
        }

        override fun reopenGate() {
            ProfileSwitchGate.reopen()
            SwitchIntentQueue.drop()
        }

        override fun finishOpenSessions() = BeforeProfileSwitch.run()

        override suspend fun stopPlayback() = PlaybackShutdown.stopForSwitch()

        override suspend fun awaitWrites() {
            neuroEngine.awaitWrites()
            videoStats.awaitWrites()
        }

        override suspend fun writeSlice() = slices.get().writeSwitchSlice()

        override suspend fun cancelProfileWork() {
            ProfileWork.cancelAll(context)
            NotificationHelper.cancelProfileNotifications(context)
        }

        override suspend fun clearCaches() {
            // InnerTube's cache may hold search suggestions and visitor responses; the share folders, exports.
            listOf("innertube_http_cache", "recap", "lyrics", "playlists").forEach { File(context.cacheDir, it).deleteRecursively() }
            if (ProfileWebView.clearedAtSwitch) PoTokenGenerator.resetSession()
        }

        override suspend fun persistActive(target: String) {
            registry.setActive(target)
        }

        override suspend fun restart() {
            // The switching screen stays long enough to be read rather than flash.
            delay(MIN_SWITCHING_SCREEN_MS - (SystemClock.elapsedRealtime() - gateClosedAt))
            val relaunch = SwitchIntentQueue.relaunchIntent(context)
            // Measured in PR 2.0: a start that does not come from the launcher gets a splash without the icon.
            val options =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ActivityOptions.makeBasic().setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_ICON).toBundle()
                } else {
                    null
                }
            context.startActivity(relaunch, options)
            Runtime.getRuntime().exit(0)
        }
    }

private const val MIN_SWITCHING_SCREEN_MS = 500L
