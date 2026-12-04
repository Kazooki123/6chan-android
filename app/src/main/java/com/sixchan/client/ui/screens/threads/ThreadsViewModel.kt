package com.sixchan.client.ui.screens.threads

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sixchan.client.data.api.CaptchaChallenge
import com.sixchan.client.data.api.CaptchaProvider
import com.sixchan.client.data.api.Thread
import com.sixchan.client.data.repository.BoardRepository
import com.sixchan.client.data.repository.PostDraft
import com.sixchan.client.data.settings.ContentPrefs
import com.sixchan.client.data.settings.SettingsStore
import com.sixchan.client.util.copyUriToCache
import com.sixchan.client.util.userMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ThreadsUiState(
    val loading: Boolean = false,
    val threads: List<Thread> = emptyList(),
    val page: Int = 1,
    val endReached: Boolean = false,
    val error: String? = null,
    val prefs: ContentPrefs = ContentPrefs(),
)

@HiltViewModel
class ThreadsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: BoardRepository,
    private val captchaProvider: CaptchaProvider,
    private val settings: SettingsStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    val boardSlug: String = savedStateHandle.get<String>("slug").orEmpty()
    val boardTitle: String = savedStateHandle.get<String>("title").orEmpty()

    private val loading = MutableStateFlow(false)
    private val threads = MutableStateFlow<List<Thread>>(emptyList())
    private val page = MutableStateFlow(1)
    private val endReached = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)

    val state: StateFlow<ThreadsUiState> = combine(
        combine(loading, threads, page) { loading, threads, page ->
            Triple(loading, threads, page)
        },
        combine(endReached, error) { endReached, error ->
            endReached to error
        },
        settings.contentPrefs,
    ) { (loading, threads, page), (endReached, error), prefs ->
        ThreadsUiState(
            loading = loading,
            threads = threads,
            page = page,
            endReached = endReached,
            error = error,
            prefs = prefs,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThreadsUiState())

    init {
        refresh()
    }

    fun refresh() {
        if (loading.value) return
        viewModelScope.launch {
            loading.value = true
            error.value = null
            repository.threads(boardSlug, page = 1).fold(
                onSuccess = { fresh ->
                    threads.value = fresh
                    page.value = 1
                    endReached.value = fresh.isEmpty()
                },
                onFailure = { error.value = it.userMessage() },
            )
            loading.value = false
        }
    }

    fun loadMore() {
        if (loading.value || endReached.value) return
        viewModelScope.launch {
            loading.value = true
            val nextPage = page.value + 1
            repository.threads(boardSlug, page = nextPage).fold(
                onSuccess = { more ->
                    threads.value = (threads.value + more).distinctBy { it.id }
                    page.value = nextPage
                    endReached.value = more.isEmpty()
                },
                onFailure = { error.value = it.userMessage() },
            )
            loading.value = false
        }
    }

    /** Captcha challenge for the composer; null in demo mode. */
    suspend fun fetchCaptcha(): CaptchaChallenge? = captchaProvider.newChallenge()

    /**
     * Starts a new thread on this board. The picked image [Uri] is copied to
     * a cache file first; the repository streams (and deletes) it.
     */
    suspend fun createThread(
        draft: PostDraft,
        imageUri: Uri?,
    ): Result<Unit> = repository.createPost(
        board = boardSlug,
        threadId = null,
        draft = draft,
        image = imageUri?.let { appContext.copyUriToCache(it) },
    )
}
