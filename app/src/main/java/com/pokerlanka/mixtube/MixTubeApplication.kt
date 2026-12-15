package com.pokerlanka.mixtube

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.util.Log
import androidx.compose.material3.ComposeMaterial3Flags
import androidx.compose.material3.ExperimentalMaterial3Api
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.pokerlanka.mixtube.data.account.YouTubeAccountSession
import com.pokerlanka.mixtube.data.account.YouTubeAccountSyncManager
import com.pokerlanka.mixtube.data.contentfilter.aislist.AiListRepository
import com.pokerlanka.mixtube.data.local.PlayerPreferences
import com.pokerlanka.mixtube.data.local.SubscriptionRepository
import com.pokerlanka.mixtube.data.recommendation.MixTubeNeuroEngine
import com.pokerlanka.mixtube.data.repository.YouTubeRepository
import com.pokerlanka.mixtube.innertube.YouTube
import com.pokerlanka.mixtube.network.AppProxyManager
import com.pokerlanka.mixtube.network.VpnStateMonitor
import com.pokerlanka.mixtube.notification.BackgroundCheckScheduler
import com.pokerlanka.mixtube.notification.NotificationHelper
import com.pokerlanka.mixtube.player.PlaybackShutdown
import com.pokerlanka.mixtube.player.SleepTimerManager
import com.pokerlanka.mixtube.sync2.service.LinkedCatchUp
import com.pokerlanka.mixtube.sync2.service.LinkedForeground
import com.pokerlanka.mixtube.sync2.service.LinkedProfiles
import com.pokerlanka.mixtube.sync2.service.LinkedSync
import com.pokerlanka.mixtube.ui.screens.home.HomeFeedAccountReset
import com.pokerlanka.mixtube.ui.screens.home.HomeFeedLanguageReset
import com.pokerlanka.mixtube.utils.AppLanguageManager
import com.pokerlanka.mixtube.utils.MixTubeCrashHandler
import com.pokerlanka.mixtube.utils.PerformanceDispatcher
import com.pokerlanka.mixtube.utils.cipher.PipePipeNsigDecoder
import com.pokerlanka.mixtube.utils.contentYouTubeLocale
import com.pokerlanka.mixtube.utils.potoken.VisitorIdentityStore
import com.pokerlanka.mixtube.utils.potoken.WebPoTokenSession
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.Locale
import javax.inject.Inject

@HiltAndroidApp
class MixTubeApplication :
    Application(),
    SingletonImageLoader.Factory {
    @Inject
    lateinit var imageLoader: ImageLoader

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var vpnStateMonitor: VpnStateMonitor

    @Inject
    lateinit var visitorIdentityStore: VisitorIdentityStore

    @Inject
    internal lateinit var homeFeedLanguageReset: HomeFeedLanguageReset

    @Inject
    internal lateinit var homeFeedAccountReset: HomeFeedAccountReset

    @Inject
    lateinit var youTubeAccountSession: YouTubeAccountSession

    @Inject
    lateinit var youTubeAccountSyncManager: dagger.Lazy<YouTubeAccountSyncManager>

    @Inject
    lateinit var linkedForeground: LinkedForeground

    @Inject
    lateinit var linkedProfiles: dagger.Lazy<LinkedProfiles>

    @Inject
    lateinit var linkedSync: dagger.Lazy<LinkedSync>

    @Inject
    lateinit var aiList: AiListRepository

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader

    companion object {
        private const val TAG = "MixTubeApplication"
        lateinit var appContext: Context
            private set
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguageManager.wrapContext(base, AppLanguageManager.resolveLanguageTag(base)))
    }

    @OptIn(ExperimentalCoroutinesApi::class, ExperimentalMaterial3Api::class)
    override fun onCreate() {
        super.onCreate()
        // A sheet re-anchored mid-animation (a menu that became shorter than half the window) throws
        // AnchoredDraggableUninitializedException with this on; off, M3 places it a frame later (#2065).
        ComposeMaterial3Flags.isAnchoredDraggableComponentsStrictOffsetCheckEnabled = false
        appContext = applicationContext
        linkedForeground.install()
        YouTube.cacheDirectory = cacheDir.resolve("innertube_http_cache")

        val playerPreferences = PlayerPreferences(this)

        // Install crash handler for real-time monitoring
        MixTubeCrashHandler.install(this)

        try {
            com.pokerlanka.mixtube.utils.cipher.CipherDeobfuscator
                .initialize(this)
            Log.d(TAG, "CipherDeobfuscator initialized")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize CipherDeobfuscator", e)
        }

        PipePipeNsigDecoder.initialize(this)

        // Initialize notification channels
        NotificationHelper.createNotificationChannels(this)
        Log.d(TAG, "Notification channels created")

        /*
        try {
            // Initialize YoutubeDL
            com.yausername.youtubedl_android.YoutubeDL.getInstance().init(this)
            Log.d(TAG, "YoutubeDL initialized")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize YoutubeDL", e)
        }
         */

        LinkedCatchUp.start(CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            if (linkedProfiles.get().catchingUp()) linkedSync.get().syncNow()
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            MixTubeNeuroEngine.getInstance(this@MixTubeApplication).aiListMatcher = aiList::currentMatcher
            BackgroundCheckScheduler.follow(this@MixTubeApplication, playerPreferences)
        }
        SleepTimerManager.attachExitCallback { PlaybackShutdown.closeApp(this) }

        val warmups = StartupWarmups(this)
        warmups.startWithFirstActivity()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            playerPreferences.proxyConfig
                .distinctUntilChanged()
                .flatMapLatest { config ->
                    if (config.watchesVpn()) {
                        vpnStateMonitor.vpnActive().map { vpnActive -> config to vpnActive }
                    } else {
                        flowOf(config to false)
                    }
                }.collectLatest { (proxyConfig, vpnActive) ->
                    applyProxyConfig(proxyConfig, vpnActive)
                    warmups.onProxyApplied()
                }
        }

        YouTube.onVisitorDataChanged = visitorIdentityStore::save
        youTubeAccountSession.start(onSignedInChanged = homeFeedAccountReset::onAccountChanged)
        youTubeAccountSyncManager.get().startObserving()
        WebPoTokenSession.bindIdentityStore(visitorIdentityStore)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                visitorIdentityStore.restore()?.let { restored ->
                    YouTube.visitorData = restored
                    Log.d(TAG, "visitorData restored")
                }
            } catch (e: Exception) {
                Log.w(TAG, "visitorData restore error: ${e.message}")
            }
            warmups.onIdentityRestored()
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            AppLanguageManager.appliedLanguage.filterNotNull().collect { tag ->
                if (playerPreferences.appLanguage.first() != tag) playerPreferences.setAppLanguage(tag)
            }
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            combine(
                AppLanguageManager.appliedLanguage.filterNotNull(),
                playerPreferences.contentLanguage,
                playerPreferences.trendingRegion,
            ) { appLanguage, contentLanguage, region ->
                contentYouTubeLocale(appLanguage, contentLanguage, region, AppLanguageManager.deviceLocale(this@MixTubeApplication))
            }.distinctUntilChanged().collectLatest { newLocale ->
                YouTube.locale = newLocale
                Log.d(TAG, "Dynamic YouTube Locale updated: gl=${newLocale.gl}, hl=${newLocale.hl}")
                homeFeedLanguageReset.onContentLanguage(newLocale.hl)
            }
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            var lastRegion: String? = null
            playerPreferences.trendingRegion.collectLatest { region ->
                if (lastRegion != null && lastRegion != region) {
                    Log.d(TAG, "Trending region changed from $lastRegion to $region. Invalidate visitor data.")
                    YouTube.visitorData = null

                    YouTube
                        .visitorData()
                        .onSuccess { data ->
                            if (!data.isNullOrEmpty()) {
                                YouTube.visitorData = data
                                Log.d(TAG, "Fresh visitorData fetched for region: $region")
                            }
                        }.onFailure { e ->
                            Log.w(TAG, "Failed to fetch fresh visitorData: ${e.message}")
                        }
                }
                lastRegion = region
            }
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repository = SubscriptionRepository.getInstance(this@MixTubeApplication)
                val youtubeRepository = YouTubeRepository.getInstance(playerPreferences)
                val repaired =
                    repository.repairVideoThumbnailSubscriptions { channelId ->
                        // Startup's own fetches hold the InnerTube connections for a while; nothing waits on this.
                        withTimeoutOrNull(20_000L) {
                            youtubeRepository.fetchChannelAvatarById(channelId)
                        }.orEmpty()
                    }
                if (repaired > 0) {
                    Log.i(TAG, "Repaired $repaired subscription thumbnails")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Subscription thumbnail repair failed: ${e.message}")
            }
        }
    }

    private fun applyProxyConfig(
        config: com.pokerlanka.mixtube.network.AppProxyConfig,
        vpnActive: Boolean,
    ) {
        AppProxyManager.update(config, vpnActive)
        YouTube.proxy = AppProxyManager.currentProxy()
        YouTube.proxyAuth = AppProxyManager.currentHttpProxyAuthorizationHeader()
    }

    override fun onTerminate() {
        super.onTerminate()
        // Clean up performance dispatcher resources
        PerformanceDispatcher.shutdown()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        MixTubeCrashHandler.recordPhase("memory", "MixTubeApplication.onLowMemory")
        releaseVolatileMemory()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        MixTubeCrashHandler.recordPhase("memory", "MixTubeApplication.onTrimMemory level=$level")
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            releaseVolatileMemory()
        }
    }

    private fun releaseVolatileMemory() {
        if (::imageLoader.isInitialized) {
            imageLoader.memoryCache?.clear()
        }
        if (::okHttpClient.isInitialized) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                okHttpClient.connectionPool.evictAll()
            }
        }
    }
}
