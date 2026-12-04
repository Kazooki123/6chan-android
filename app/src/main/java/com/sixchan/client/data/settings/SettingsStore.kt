package com.sixchan.client.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** Content display preferences shared by every list/detail screen. */
data class ContentPrefs(
    val blurNsfw: Boolean = true,
    val dataSaver: Boolean = false,
    val showFlags: Boolean = true,
)

/**
 * Small preferences store backed by Jetpack DataStore:
 *  - the API base URL (points the client at any 6chan server),
 *  - the set of favorite boards (surfaced as launcher shortcuts),
 *  - the board pinned to the home-screen widget,
 *  - a demo-data switch (browse a built-in dataset without a server),
 *  - content display options (NSFW blur, data saver, country flags).
 */
@Singleton
class SettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val baseUrl: Flow<String> = dataStore.data.map { it[BASE_URL] ?: DEFAULT_BASE_URL }
    val favoriteBoards: Flow<Set<String>> = dataStore.data.map { it[FAVORITE_BOARDS] ?: emptySet() }
    val widgetBoard: Flow<String?> = dataStore.data.map { it[WIDGET_BOARD] }
    val demoMode: Flow<Boolean> = dataStore.data.map { it[DEMO_MODE] ?: false }
    val blurNsfw: Flow<Boolean> = dataStore.data.map { it[BLUR_NSFW] ?: true }
    val dataSaver: Flow<Boolean> = dataStore.data.map { it[DATA_SAVER] ?: false }
    val showFlags: Flow<Boolean> = dataStore.data.map { it[SHOW_FLAGS] ?: true }

    /** The three display options bundled for ViewModel combines. */
    val contentPrefs: Flow<ContentPrefs> = combine(blurNsfw, dataSaver, showFlags) { blur, saver, flags ->
        ContentPrefs(blurNsfw = blur, dataSaver = saver, showFlags = flags)
    }

    suspend fun setBaseUrl(url: String) {
        dataStore.edit { it[BASE_URL] = url }
    }

    suspend fun setWidgetBoard(slug: String?) {
        dataStore.edit { prefs ->
            if (slug == null) prefs.remove(WIDGET_BOARD) else prefs[WIDGET_BOARD] = slug
        }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        dataStore.edit { it[DEMO_MODE] = enabled }
    }

    suspend fun setBlurNsfw(enabled: Boolean) {
        dataStore.edit { it[BLUR_NSFW] = enabled }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        dataStore.edit { it[DATA_SAVER] = enabled }
    }

    suspend fun setShowFlags(enabled: Boolean) {
        dataStore.edit { it[SHOW_FLAGS] = enabled }
    }

    suspend fun toggleFavoriteBoard(slug: String) {
        dataStore.edit { prefs ->
            val current = prefs[FAVORITE_BOARDS] ?: emptySet()
            prefs[FAVORITE_BOARDS] = if (slug in current) current - slug else current + slug
        }
    }

    companion object {
        /**
         * Default server: the host machine of a running emulator, which is
         * where a dev instance of the main app usually runs.
         */
        const val DEFAULT_BASE_URL: String = "http://10.0.2.2:8080/api/v1/"

        private val BASE_URL = stringPreferencesKey("base_url")
        private val FAVORITE_BOARDS = stringSetPreferencesKey("favorite_boards")
        private val WIDGET_BOARD = stringPreferencesKey("widget_board")
        private val DEMO_MODE = booleanPreferencesKey("demo_mode")
        private val BLUR_NSFW = booleanPreferencesKey("blur_nsfw")
        private val DATA_SAVER = booleanPreferencesKey("data_saver")
        private val SHOW_FLAGS = booleanPreferencesKey("show_flags")

        /**
         * Normalizes user input into a valid API base URL (adds the scheme if
         * missing, ensures a trailing slash), or returns null when the input
         * cannot possibly be a URL.
         */
        fun sanitizeBaseUrl(input: String): String? {
            var candidate = input.trim()
            if (candidate.isEmpty()) return null
            if (!candidate.startsWith("http://") && !candidate.startsWith("https://")) {
                candidate = "http://$candidate"
            }
            val url = candidate.toHttpUrlOrNull() ?: return null
            if (url.host.isBlank()) return null
            val path = if (url.encodedPath.endsWith("/")) url.encodedPath else "${url.encodedPath}/"
            return url.newBuilder().encodedPath(path).build().toString()
        }
    }
}
