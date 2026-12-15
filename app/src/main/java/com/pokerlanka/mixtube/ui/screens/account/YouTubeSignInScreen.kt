package com.pokerlanka.mixtube.ui.screens.account

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokerlanka.mixtube.R
import com.pokerlanka.mixtube.innertube.utils.parseCookieString
import com.pokerlanka.mixtube.ui.components.layout.topbar.MixTubeGlobalActionsMode
import com.pokerlanka.mixtube.ui.components.layout.topbar.MixTubeTopBar
import com.pokerlanka.mixtube.ui.components.shared.MixTubeLoadingIndicator
import com.pokerlanka.mixtube.ui.screens.settings.account.AdvancedLoginDialog
import com.pokerlanka.mixtube.ui.screens.settings.account.AdvancedLoginTokens
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject

const val YOUTUBE_SIGN_IN_ROUTE = "youtube_sign_in"

private const val TAG = "YouTubeSignIn"
private const val YOUTUBE_ORIGIN = "https://www.youtube.com"
private val YouTubeHosts = setOf("www.youtube.com", "m.youtube.com")

/**
 * Google's sign-in for youtube.com. `passive=true` lets an existing Google session in the WebView
 * fall straight through, and continuing through `youtube.com/signin?action_handle_signin=true` is
 * the site's own session hand-off.
 */
private const val SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin" +
        "?service=youtube" +
        "&passive=true" +
        "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue" +
        "%26next%3Dhttps%253A%252F%252Fwww.youtube.com%252F"

/** The signed-in page's visitor id and DATASYNC_ID, from whichever config object the page defines. */
private const val READ_CONFIG_SCRIPT =
    "(function(){var c=(window.ytcfg&&window.ytcfg.data_)||(window.yt&&window.yt.config_)||{};" +
        "return {v:c.VISITOR_DATA||null,d:c.DATASYNC_ID||null};})()"

/** An anonymous visit sets cookies too; only SAPISID proves a sign-in. */
private fun signedInCookie(): String? =
    runCatching { CookieManager.getInstance().getCookie(YOUTUBE_ORIGIN) }
        .getOrNull()
        ?.takeIf { !parseCookieString(it)["SAPISID"].isNullOrBlank() }

private fun isIdentifierPage(url: String?): Boolean {
    val uri = url?.let(Uri::parse) ?: return false
    return uri.host == "accounts.google.com" && uri.path.orEmpty().contains("signin/identifier")
}

private fun isYouTubePage(url: String?): Boolean = url?.let(Uri::parse)?.host in YouTubeHosts

/**
 * Writes [email] into Google's identifier field without submitting it. Google ignores every
 * server-side prefill parameter on this form, and only the native value setter makes the page's
 * own change tracking notice the write.
 */
private fun emailPrefillScript(email: String): String {
    val quoted = JSONObject.quote(email)
    return "(function(){var f=document.querySelector('input[name=identifier]')||document.querySelector('#identifierId');" +
        "if(!f)return 'no-field';" +
        "Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype,'value').set.call(f,$quoted);" +
        "f.dispatchEvent(new Event('input',{bubbles:true}));f.dispatchEvent(new Event('change',{bubbles:true}));" +
        "return 'ok';})()"
}

private fun chooseGoogleAccountIntent(): Intent =
    AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)

/** `{"v":…,"d":…}` from [READ_CONFIG_SCRIPT]; nulls when the page had no config. */
private fun parseConfig(result: String?): Pair<String?, String?> =
    runCatching {
        val config = Json.parseToJsonElement(result.orEmpty()).jsonObject

        fun read(key: String) =
            config[key]
                ?.jsonPrimitive
                ?.takeIf { it.isString }
                ?.content
                ?.takeIf(String::isNotBlank)
        read("v") to read("d")
    }.getOrDefault(null to null)

/**
 * Signs MixTube in to YouTube through Google's own pages in a WebView. When they land on youtube.com
 * signed in, the session is confirmed with YouTube and saved, and the screen closes; nothing is
 * restarted, the new account applies at once.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeSignInScreen(
    onBack: () -> Unit,
    viewModel: YouTubeSignInViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentState by rememberUpdatedState(state)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var offeredAccountPicker by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val failedText = stringResource(R.string.youtube_sign_in_failed)

    val accountPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
            val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.takeIf(String::isNotBlank)
            // Best effort: Google can rename the field, and then typing it is the fallback.
            email?.let { webView?.evaluateJavascript(emailPrefillScript(it), null) }
        }

    fun offerAccountPicker() {
        runCatching { accountPicker.launch(chooseGoogleAccountIntent()) }
            .onFailure { Log.w(TAG, "Device account picker unavailable: ${it::class.simpleName}") }
    }

    fun completeFrom(view: WebView) {
        val cookie = signedInCookie() ?: return
        view.evaluateJavascript(READ_CONFIG_SCRIPT) { result ->
            val (visitorData, dataSyncId) = parseConfig(result)
            viewModel.complete(cookie, visitorData, dataSyncId)
        }
    }

    fun leave() {
        val view = webView
        if (view != null && currentState == SignInState.BROWSING && signedInCookie() != null) {
            completeFrom(view)
        } else if (currentState != SignInState.CHECKING) {
            onBack()
        }
    }

    LaunchedEffect(state) {
        if (state == SignInState.DONE) {
            onBack()
        } else if (state == SignInState.FAILED) {
            viewModel.failureShown()
            snackbar.showSnackbar(failedText)
        }
    }

    val advancedLoginRunning by viewModel.advancedLoginRunning.collectAsStateWithLifecycle()
    val advancedLoginFailedText = stringResource(R.string.youtube_account_advanced_login_failed)
    var showAdvancedLogin by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.advancedLoginResults.collect { signedIn ->
            if (signedIn) showAdvancedLogin = false else snackbar.showSnackbar(advancedLoginFailedText)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MixTubeTopBar(
                title = stringResource(R.string.youtube_sign_in_title),
                onBack = ::leave,
                globalActions = MixTubeGlobalActionsMode.None,
                actions = {
                    IconButton(onClick = ::offerAccountPicker) {
                        Icon(Icons.Outlined.PersonSearch, contentDescription = stringResource(R.string.youtube_sign_in_choose_account))
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { showAdvancedLogin = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.youtube_account_advanced_login))
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient =
                            object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val scheme = request.url.scheme?.lowercase()
                                    // App links (intent://, vnd.youtube://) would leave the WebView; stay on the site.
                                    if (scheme == "http" || scheme == "https") return false
                                    view.loadUrl("$YOUTUBE_ORIGIN/")
                                    return true
                                }

                                override fun onPageFinished(
                                    view: WebView,
                                    url: String?,
                                ) {
                                    if (isIdentifierPage(url) && !offeredAccountPicker) {
                                        offeredAccountPicker = true
                                        offerAccountPicker()
                                    }
                                    // The parsed host, not a substring: the sign-in url carries youtube.com in its query.
                                    if (isYouTubePage(url) && currentState == SignInState.BROWSING) completeFrom(view)
                                }
                            }
                        webView = this
                        loadUrl(SIGN_IN_URL)
                    }
                },
                onRelease = { view ->
                    view.stopLoading()
                    view.destroy()
                    webView = null
                },
            )
            if (state == SignInState.CHECKING) {
                MixTubeLoadingIndicator()
            }
        }
    }

    BackHandler {
        val view = webView
        if (view?.canGoBack() == true && state != SignInState.CHECKING) view.goBack() else leave()
    }

    if (showAdvancedLogin) {
        AdvancedLoginDialog(
            initial = AdvancedLoginTokens.Empty,
            running = advancedLoginRunning,
            onSignIn = viewModel::signInWithTokens,
            onDismiss = { showAdvancedLogin = false },
        )
    }
}
