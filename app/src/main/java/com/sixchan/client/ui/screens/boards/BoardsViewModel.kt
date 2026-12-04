package com.sixchan.client.ui.screens.boards

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sixchan.client.data.api.Board
import com.sixchan.client.data.repository.BoardRepository
import com.sixchan.client.data.settings.SettingsStore
import com.sixchan.client.shortcuts.ShortcutsController
import com.sixchan.client.util.userMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BoardsUiState(
    val loading: Boolean = false,
    val boards: List<Board> = emptyList(),
    val query: String = "",
    val favorites: Set<String> = emptySet(),
    val error: String? = null,
    val demoMode: Boolean = false,
)

@HiltViewModel
class BoardsViewModel @Inject constructor(
    private val repository: BoardRepository,
    private val settings: SettingsStore,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val loading = MutableStateFlow(false)
    private val boards = MutableStateFlow<List<Board>>(emptyList())
    private val query = MutableStateFlow("")
    private val error = MutableStateFlow<String?>(null)

    // Nested combine: kotlinx.coroutines supports at most five flows per
    // call, so the two triplets are merged first.
    val state: StateFlow<BoardsUiState> = combine(
        combine(loading, boards, query) { loading, boards, query -> Triple(loading, boards, query) },
        combine(error, settings.favoriteBoards, settings.demoMode) { error, favorites, demo ->
            Triple(error, favorites, demo)
        },
    ) { (loading, boards, query), (error, favorites, demoMode) ->
        BoardsUiState(
            loading = loading,
            boards = boards,
            query = query,
            favorites = favorites,
            error = error,
            demoMode = demoMode,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BoardsUiState())

    init {
        refresh()
        // Keep the launcher's dynamic shortcuts in sync with favorites.
        viewModelScope.launch {
            combine(boards, settings.favoriteBoards) { allBoards, favorites ->
                allBoards to favorites
            }.collect { (allBoards, favorites) ->
                ShortcutsController.sync(appContext, allBoards, favorites)
            }
        }
        // React to demo-mode switches made in Settings while this screen
        // stays on the back stack.
        viewModelScope.launch {
            settings.demoMode.drop(1).collect { refresh() }
        }
    }

    fun refresh() {
        if (loading.value) return
        viewModelScope.launch {
            loading.value = true
            error.value = null
            repository.boards().fold(
                onSuccess = { boards.value = it },
                onFailure = { error.value = it.userMessage() },
            )
            loading.value = false
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun toggleFavorite(slug: String) {
        viewModelScope.launch { settings.toggleFavoriteBoard(slug) }
    }

    /** Switches the whole client to the built-in demo dataset. */
    fun enableDemoMode() {
        viewModelScope.launch {
            settings.setDemoMode(true)
            refresh()
        }
    }
}
