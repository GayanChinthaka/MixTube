package com.pokerlanka.mixtube.data.account

import android.util.Log
import android.webkit.CookieManager
import com.pokerlanka.mixtube.di.ApplicationScope
import com.pokerlanka.mixtube.innertube.InnerTubeAccount
import com.pokerlanka.mixtube.innertube.NotSignedInException
import com.pokerlanka.mixtube.innertube.YouTube
import com.pokerlanka.mixtube.innertube.accountInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "YouTubeAccountSession"

/**
 * Signing in and out, and keeping InnerTube's account in step with [YouTubeAccountStore]. The store
 * is the only source of truth: InnerTube only ever holds a copy of what it says.
 */
@Singleton
class YouTubeAccountSession
    @Inject
    constructor(
        private val store: YouTubeAccountStore,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val started = AtomicBoolean(false)

        val account: Flow<YouTubeAccount?> = store.account

        val signedIn: Flow<Boolean> = store.account.map { it != null }.distinctUntilChanged()

        /**
         * Follows the store for the life of the process. [onSignedInChanged] runs when the account
         * signs in or out after the first reading, not for the state the process started in.
         */
        fun start(onSignedInChanged: suspend () -> Unit) {
            if (!started.compareAndSet(false, true)) return
            scope.launch(Dispatchers.IO) {
                var previous: Boolean? = null
                store.account.collect { account ->
                    applyToInnerTube(account)
                    val signedIn = account != null
                    if (previous != null && previous != signedIn) onSignedInChanged()
                    previous = signedIn
                }
            }
        }

        /**
         * The signed-in account, applied to InnerTube before it is returned, so a request made before
         * [start] has read the store still carries it.
         */
        suspend fun current(): YouTubeAccount? = store.account.first().also(::applyToInnerTube)

        /**
         * Checks with YouTube that the session behind [cookie] is signed in and whose it is, and only
         * then saves it. Nothing is saved when the check fails.
         */
        suspend fun signIn(
            cookie: String,
            visitorData: String?,
            dataSyncId: String?,
        ): Result<YouTubeAccount> {
            val candidate = InnerTubeAccount(cookie = cookie, visitorData = visitorData, dataSyncId = dataSyncId)
            if (!candidate.isSignedIn) return Result.failure(NotSignedInException())
            return YouTube.accountInfo(candidate).mapCatching { info ->
                YouTubeAccount(
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId,
                    name = info.name,
                    email = info.email,
                    channelHandle = info.channelHandle,
                    avatarUrl = info.avatarUrl,
                ).also { account ->
                    store.save(account)
                    applyToInnerTube(account)
                }
            }
        }

        /**
         * Forgets the account and the WebView's Google session, so the next sign-in starts from the
         * sign-in form. The anonymous visitor identity playback runs on is not touched.
         */
        suspend fun signOut() {
            withContext(NonCancellable) {
                store.clear()
                applyToInnerTube(null)
                withContext(Dispatchers.Main) {
                    runCatching {
                        CookieManager.getInstance().removeAllCookies(null)
                        CookieManager.getInstance().flush()
                    }.onFailure { Log.w(TAG, "Could not clear the WebView session: ${it::class.simpleName}") }
                }
            }
        }

        private fun applyToInnerTube(account: YouTubeAccount?) {
            val current = YouTube.account
            if (account == null) {
                YouTube.account = null
                return
            }
            val unchanged =
                current != null &&
                    current.cookie == account.cookie &&
                    current.visitorData == account.visitorData &&
                    current.dataSyncId == account.dataSyncId
            if (!unchanged) YouTube.account = account.toInnerTubeAccount()
        }
    }
