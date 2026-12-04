package com.sixchan.client.ui.screens.threads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.sixchan.client.R
import com.sixchan.client.data.api.CaptchaChallenge
import com.sixchan.client.data.api.Thread
import com.sixchan.client.ui.components.ComposerSheet
import com.sixchan.client.ui.components.EmptyState
import com.sixchan.client.ui.components.ErrorState
import com.sixchan.client.ui.components.LoadingState
import com.sixchan.client.util.toRelativeTimeLabel
import kotlinx.coroutines.launch

/**
 * Thread listing for one board: thumbnails, reply counters, sticky and lock
 * markers, NSFW badges, "load more" pagination, and a Material 3 Expressive
 * floating toolbar (refresh / jump to top / start a thread, the primary
 * action as the toolbar's center pill) instead of a plain extended FAB.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadsScreen(
    boardSlug: String,
    boardTitle: String,
    onBack: () -> Unit,
    onOpenThread: (Long) -> Unit,
    viewModel: ThreadsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showComposer by rememberSaveable { mutableStateOf(false) }
    var captcha by remember { mutableStateOf<CaptchaChallenge?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val postedMessage = stringResource(R.string.posted)

    // Fresh captcha per composer session (null in demo mode).
    LaunchedEffect(showComposer) {
        if (showComposer) captcha = viewModel.fetchCaptcha()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(boardTitle.ifBlank { "/${boardSlug}/" }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.loading && state.threads.isEmpty() -> LoadingState()
                state.error != null && state.threads.isEmpty() -> ErrorState(
                    message = state.error ?: "",
                    onRetry = viewModel::refresh,
                )

                state.threads.isEmpty() -> EmptyState(stringResource(R.string.empty_threads))

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 128.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Composite keys: a server page with a duplicated thread
                    // id can never crash the list with "key was already used".
                    itemsIndexed(state.threads, key = { index, thread -> "$index-${thread.id}" }) { _, thread ->
                        ThreadCard(thread = thread, onClick = { onOpenThread(thread.id) })
                    }

                    if (!state.endReached) {
                        item(key = "load-more") {
                            OutlinedButton(
                                onClick = viewModel::loadMore,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (state.loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(stringResource(R.string.load_more))
                            }
                        }
                    }
                }
            }

            // Floating toolbar over the list: refresh on the left, jump to
            // top on the right, and the primary action (start a thread) as
            // the filled center pill.
            HorizontalFloatingToolbar(
                expanded = true,
                leadingContent = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh),
                        )
                    }
                },
                trailingContent = {
                    IconButton(
                        onClick = {
                            if (state.threads.isNotEmpty()) {
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.cd_scroll_top),
                        )
                    }
                },
                content = {
                    FilledIconButton(onClick = { showComposer = true }) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.cd_new_thread),
                        )
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = -FloatingToolbarDefaults.ScreenOffset)
                    .zIndex(1f),
            )
        }
    }

    if (showComposer) {
        ComposerSheet(
            title = stringResource(R.string.composer_new_thread),
            showSubject = true,
            showPollFields = true,
            captcha = captcha,
            onDismiss = { showComposer = false },
            onPosted = {
                showComposer = false
                viewModel.refresh()
                scope.launch { snackbarHostState.showSnackbar(postedMessage) }
            },
            onPost = viewModel::createThread,
        )
    }
}

@Composable
private fun ThreadCard(thread: Thread, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Lists always use the small preview; full images are the
            // thread detail's business (data saver decides there).
            val thumb = thread.media?.bestThumbUrl
                ?: thread.media?.fullUrl
            if (thumb != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(thumb)
                        .build(),
                    contentDescription = stringResource(R.string.cd_thumbnail),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.medium),
                )
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (thread.pinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = stringResource(R.string.cd_sticky),
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    if (thread.locked) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = stringResource(R.string.cd_locked),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = thread.subject ?: stringResource(R.string.no_subject),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (thread.poll != null) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.HowToVote,
                            contentDescription = stringResource(R.string.cd_poll),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                if (!thread.excerpt.isNullOrBlank()) {
                    Text(
                        text = thread.excerpt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val bumped = (thread.bumpedAt ?: thread.createdAt).toRelativeTimeLabel()
                Text(
                    text = "R: ${thread.replyCount}" +
                        if (bumped.isNotEmpty()) "  $bumped" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (thread.nsfw) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.nsfw_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}
