package com.sixchan.client.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.imageLoader
import com.sixchan.client.data.api.Board
import com.sixchan.client.data.repository.BoardRepository
import com.sixchan.client.data.settings.ContentPrefs
import com.sixchan.client.data.settings.SettingsStore
import com.sixchan.client.util.toFileSizeLabel
import com.sixchan.client.util.userMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class SettingsUiState(
    val baseUrl: String = SettingsStore.DEFAULT_BASE_URL,
    val widgetBoard: String? = null,
    val boards: List<Board> = emptyList(),
    val boardsLoading: Boolean = false,
    val message: String? = null,
    val demoMode: Boolean = false,
    val prefs: ContentPrefs = ContentPrefs(),
    val cacheBytes: Long = 0L,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: BoardRepository,
    private val settings: SettingsStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val boards = MutableStateFlow<List<Board>>(emptyList())
    private val boardsLoading = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val cacheBytes = MutableStateFlow(0L)

    // Nested combine: kotlinx.coroutines supports at most five flows per
    // call, so the groups are merged first.
    val state: StateFlow<SettingsUiState> = combine(
        combine(settings.baseUrl, settings.widgetBoard, cacheBytes) { baseUrl, widgetBoard, cacheBytes ->
            Triple(baseUrl, widgetBoard, cacheBytes)
        },
        combine(boards, boardsLoading, message) { boards, loading, message ->
            Triple(boards, loading, message)
        },
        settings.demoMode,
        settings.contentPrefs,
    ) { (baseUrl, widgetBoard, cacheBytes), (boards, boardsLoading, message), demoMode, prefs ->
        SettingsUiState(
            baseUrl = baseUrl,
            widgetBoard = widgetBoard,
            boards = boards,
            boardsLoading = boardsLoading,
            message = message,
            demoMode = demoMode,
            prefs = prefs,
            cacheBytes = cacheBytes,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        loadBoards()
        refreshCacheSize()
        // The board picker should reflect demo / live data as it is toggled.
        viewModelScope.launch {
            settings.demoMode.collect { loadBoards() }
        }
    }

    fun loadBoards() {
        if (boardsLoading.value) return
        viewModelScope.launch {
            boardsLoading.value = true
            repository.boards().fold(
                onSuccess = { boards.value = it },
                onFailure = { /* the picker simply stays empty; the URL test surfaces errors */ },
            )
            boardsLoading.value = false
        }
    }

    /** Recomputes how much space the app cache directory is using. */
    fun refreshCacheSize() {
        viewModelScope.launch {
            cacheBytes.value = withContext(Dispatchers.IO) { dirSize(appContext.cacheDir) }
        }
    }

    /**
     * Clears every cached image and temporary file: Coil's memory and disk
     * caches first (the disk cache keeps its own journal), then anything
     * else left under the app's cache directory. DataStore preferences and
     * demo data live outside cacheDir and are untouched.
     */
    fun clearCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                val before = dirSize(appContext.cacheDir)
                appContext.imageLoader.memoryCache?.clear()
                runCatching { appContext.imageLoader.diskCache?.clear() }
                appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                before
            }
            cacheBytes.value = withContext(Dispatchers.IO) { dirSize(appContext.cacheDir) }
            message.value = "Cleared ${freed.toFileSizeLabel()} of cached data"
        }
    }

    /** Persists a normalized API base URL. */
    fun saveBaseUrl(input: String) {
        val sanitized = SettingsStore.sanitizeBaseUrl(input)
        if (sanitized == null) {
            message.value = "Enter a valid URL, e.g. ${SettingsStore.DEFAULT_BASE_URL}"
            return
        }
        viewModelScope.launch {
            settings.setBaseUrl(sanitized)
            message.value = "Saved API base URL: $sanitized"
            loadBoards()
        }
    }

    /** Saves the URL and immediately verifies it with a boards request. */
    fun saveAndTest(input: String) {
        val sanitized = SettingsStore.sanitizeBaseUrl(input)
        if (sanitized == null) {
            message.value = "Enter a valid URL, e.g. ${SettingsStore.DEFAULT_BASE_URL}"
            return
        }
        viewModelScope.launch {
            message.value = null
            settings.setBaseUrl(sanitized)
            repository.boards().fold(
                onSuccess = { fresh ->
                    boards.value = fresh
                    message.value = "Connection OK - ${fresh.size} boards"
                },
                onFailure = { message.value = "Saved, but the check failed: ${it.userMessage()}" },
            )
        }
    }

    fun setWidgetBoard(slug: String?) {
        viewModelScope.launch { settings.setWidgetBoard(slug) }
    }

    /** Switches between the built-in demo dataset and the live API. */
    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            settings.setDemoMode(enabled)
            message.value = if (enabled) {
                "Demo data enabled - browse the built-in dataset"
            } else {
                "Demo data off - the client talks to the API again"
            }
        }
    }

    /** Blurs NSFW media until tapped. */
    fun setBlurNsfw(enabled: Boolean) {
        viewModelScope.launch { settings.setBlurNsfw(enabled) }
    }

    /** Loads thumbnails instead of full images inside threads. */
    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { settings.setDataSaver(enabled) }
    }

    /** Shows the country flag chip next to authors. */
    fun setShowFlags(enabled: Boolean) {
        viewModelScope.launch { settings.setShowFlags(enabled) }
    }
}

/** Sums the size of every file under [dir], recursively. */
private fun dirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
}
