package com.pokerlanka.mixtube.data.account

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.pokerlanka.mixtube.data.local.KeystoreSecretBox
import com.pokerlanka.mixtube.data.local.safePreferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Its own file, which neither the backup rules nor the in-app backup or sync payloads list, so the
 * sign-in never leaves this install. The cookie is sealed by the Keystore on top of that.
 */
private val Context.youTubeAccountDataStore by safePreferencesDataStore(name = "youtube_account")

private val KEY_COOKIE = stringPreferencesKey("cookie")
private val KEY_VISITOR_DATA = stringPreferencesKey("visitor_data")
private val KEY_DATA_SYNC_ID = stringPreferencesKey("data_sync_id")
private val KEY_NAME = stringPreferencesKey("name")
private val KEY_EMAIL = stringPreferencesKey("email")
private val KEY_CHANNEL_HANDLE = stringPreferencesKey("channel_handle")
private val KEY_AVATAR_URL = stringPreferencesKey("avatar_url")
private val KEY_SEND_WATCH_HISTORY = booleanPreferencesKey("send_watch_history")

/** The signed-in YouTube account and its settings, on this device only. */
@Singleton
class YouTubeAccountStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val store by lazy { context.youTubeAccountDataStore }

        /** The signed-in account, or null while signed out. */
        val account: Flow<YouTubeAccount?> =
            store.data
                .map { it.toAccount() }
                .distinctUntilChanged()
                .flowOn(Dispatchers.IO)

        /** Whether MixTube files what it plays in the account's YouTube watch history. On by default. */
        val sendWatchHistory: Flow<Boolean> =
            store.data
                .map { it[KEY_SEND_WATCH_HISTORY] ?: true }
                .distinctUntilChanged()

        suspend fun save(account: YouTubeAccount) {
            val sealed = withContext(Dispatchers.IO) { KeystoreSecretBox.seal(account.cookie) }
            store.edit { preferences ->
                preferences[KEY_COOKIE] = sealed
                preferences.putOrRemove(KEY_VISITOR_DATA, account.visitorData)
                preferences.putOrRemove(KEY_DATA_SYNC_ID, account.dataSyncId)
                preferences[KEY_NAME] = account.name
                preferences.putOrRemove(KEY_EMAIL, account.email)
                preferences.putOrRemove(KEY_CHANNEL_HANDLE, account.channelHandle)
                preferences.putOrRemove(KEY_AVATAR_URL, account.avatarUrl)
            }
        }

        /** Forgets the account. The watch history switch is a preference and is kept. */
        suspend fun clear() {
            store.edit { preferences ->
                listOf(KEY_COOKIE, KEY_VISITOR_DATA, KEY_DATA_SYNC_ID, KEY_NAME, KEY_EMAIL, KEY_CHANNEL_HANDLE, KEY_AVATAR_URL)
                    .forEach { preferences.remove(it) }
            }
        }

        suspend fun setSendWatchHistory(enabled: Boolean) {
            store.edit { it[KEY_SEND_WATCH_HISTORY] = enabled }
        }

        private fun Preferences.toAccount(): YouTubeAccount? {
            // A cookie whose Keystore key is gone (the app's data was wiped) opens as empty: signed out.
            val cookie = KeystoreSecretBox.open(this[KEY_COOKIE]).takeIf(String::isNotBlank) ?: return null
            return YouTubeAccount(
                cookie = cookie,
                visitorData = this[KEY_VISITOR_DATA],
                dataSyncId = this[KEY_DATA_SYNC_ID],
                name = this[KEY_NAME].orEmpty(),
                email = this[KEY_EMAIL],
                channelHandle = this[KEY_CHANNEL_HANDLE],
                avatarUrl = this[KEY_AVATAR_URL],
            )
        }

        private fun MutablePreferences.putOrRemove(
            key: Preferences.Key<String>,
            value: String?,
        ) {
            if (value.isNullOrBlank()) remove(key) else this[key] = value
        }
    }
