package com.sixchan.client.ui.screens.thread

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sixchan.client.data.api.Bgm
import com.sixchan.client.data.api.CaptchaChallenge
import com.sixchan.client.data.api.CaptchaProvider
import com.sixchan.client.data.api.Post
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

data class ThreadUiState(
    val loading: Boolean = false,
    val thread: Thread? = null,
    val posts: List<Post> = emptyList(),
    val error: String? = null,
    val voting: Boolean = false,
    val bgm: Bgm? = null,
    val prefs: ContentPrefs = ContentPrefs(),
)

@HiltViewModel
class ThreadDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: BoardRepository,
    private val captchaProvider: CaptchaProvider,
    private val settings: SettingsStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    val boardSlug: String = savedStateHandle.get<String>("board").orEmpty()
    val threadId: Long = savedStateHandle.get<Long>("threadId") ?: 0L

    private val loading = MutableStateFlow(false)
    private val thread = MutableStateFlow<Thread?>(null)
    private val posts = MutableStateFlow<List<Post>>(emptyList())
    private val error = MutableStateFlow<String?>(null)
    private val voting = MutableStateFlow(false)
    private val bgm = MutableStateFlow<Bgm?>(null)

    /**
     * The server only reports THAT the viewer voted, never which option, so
     * the chosen option id is remembered client-side for the check mark.
     */
    private val rememberedVotes = mutableMapOf<Long, Long>()

    // kotlinx.coroutines supports at most five flows per combine call, so
    // the pairs are merged first.
    val state: StateFlow<ThreadUiState> = combine(
        combine(loading, thread, posts) { loading, thread, posts ->
            Triple(loading, thread, posts)
        },
        combine(error, voting, bgm) { error, voting, bgm ->
            Triple(error, voting, bgm)
        },
        settings.contentPrefs,
    ) { (loading, thread, posts), (error, voting, bgm), prefs ->
        ThreadUiState(
            loading = loading,
            thread = thread,
            posts = posts,
            error = error,
            voting = voting,
            bgm = bgm,
            prefs = prefs,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThreadUiState())

    init {
        refresh()
    }

    fun refresh() {
        if (loading.value) return
        viewModelScope.launch {
            loading.value = true
            error.value = null
            repository.threadDetail(threadId).fold(
                onSuccess = { data ->
                    thread.value = data.thread
                    bgm.value = data.bgm
                    posts.value = data.posts.map { post ->
                        if (post.poll == null) {
                            post
                        } else {
                            post.copy(poll = post.poll.copy(votedOptionId = rememberedVotes[threadId]))
                        }
                    }
                },
                onFailure = { error.value = it.userMessage() },
            )
            loading.value = false
        }
    }

    /**
     * Casts a vote on this thread's poll (by poll id on the real API). On
     * success the thread is re-read (demo mode reflects the local vote
     * immediately, a server round trip brings back fresh counts); on failure
     * the message surfaces through [ThreadUiState.error] without dropping
     * the already-loaded posts.
     */
    fun vote(pollId: Long?, optionId: Long) {
        if (voting.value) return
        viewModelScope.launch {
            voting.value = true
            repository.vote(threadId, pollId, optionId).fold(
                onSuccess = {
                    rememberedVotes[threadId] = optionId
                    refresh()
                },
                onFailure = { error.value = it.userMessage() },
            )
            voting.value = false
        }
    }

    /** Captcha challenge for the composer; null in demo mode. */
    suspend fun fetchCaptcha(): CaptchaChallenge? = captchaProvider.newChallenge()

    /**
     * Replies to this thread. The picked image [Uri] is copied to a cache
     * file first; the repository streams (and deletes) it.
     */
    suspend fun createReply(
        draft: PostDraft,
        imageUri: Uri?,
    ): Result<Unit> = repository.createPost(
        board = boardSlug,
        threadId = threadId,
        draft = draft,
        image = imageUri?.let { appContext.copyUriToCache(it) },
    )
}
