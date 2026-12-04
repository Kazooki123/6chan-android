package com.sixchan.client.ui.screens.thread

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.sixchan.client.R
import com.sixchan.client.data.api.Bgm
import com.sixchan.client.data.api.CaptchaChallenge
import com.sixchan.client.data.api.Post
import com.sixchan.client.ui.components.ComposerSheet
import com.sixchan.client.ui.components.EmptyState
import com.sixchan.client.ui.components.ErrorState
import com.sixchan.client.ui.components.LoadingState
import com.sixchan.client.ui.components.PollCard
import com.sixchan.client.ui.components.ZoomableImageDialog
import com.sixchan.client.util.toFileSizeLabel
import com.sixchan.client.util.toRelativeTimeLabel
import kotlinx.coroutines.launch

/**
 * A full thread: OP plus replies, image attachments with a zoomable viewer,
 * one-tap quoting (>>id), an inline reply composer, poll voting, BGM banner
 * and the content options (NSFW blur, data saver, country flags). The
 * floating toolbar (reply / refresh / share / jump to latest) replaces the
 * old extended FAB.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadDetailScreen(
    boardSlug: String,
    threadId: Long,
    onBack: () -> Unit,
    viewModel: ThreadDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showComposer by rememberSaveable { mutableStateOf(false) }
    var prefill by rememberSaveable { mutableStateOf("") }
    var captcha by remember { mutableStateOf<CaptchaChallenge?>(null) }
    var viewerUrl by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val postedMessage = stringResource(R.string.posted)

    // Real API mode needs a fresh captcha every time the composer opens
    // (demo mode answers null and the composer hides the block).
    LaunchedEffect(showComposer) {
        if (showComposer) captcha = viewModel.fetchCaptcha()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.thread?.subject
                            ?: stringResource(R.string.thread_title, threadId),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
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
                state.loading && state.posts.isEmpty() -> LoadingState()
                state.error != null && state.posts.isEmpty() -> ErrorState(
                    message = state.error ?: "",
                    onRetry = viewModel::refresh,
                )

                state.posts.isEmpty() -> EmptyState(message = stringResource(R.string.empty_posts))

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 128.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    state.bgm?.let { bgm ->
                        item(key = "bgm") { BgmBanner(bgm = bgm) }
                    }

                    // Composite keys (index + id): guaranteed unique even if a
                    // server ever returns a duplicated post, which would crash
                    // LazyColumn with "key was already used".
                    itemsIndexed(state.posts, key = { index, post -> "$index-${post.id}" }) { _, post ->
                        PostCard(
                            post = post,
                            prefs = state.prefs,
                            voting = state.voting,
                            onVote = viewModel::vote,
                            onImageClick = { url -> viewerUrl = url },
                            onReply = {
                                prefill = ">>${post.id}\n"
                                showComposer = true
                            },
                        )
                    }
                }
            }

            // Floating toolbar: refresh on the left; share (sixchan:// deep
            // link) and jump-to-latest on the right; the primary action,
            // reply, as the filled center pill.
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
                            val link = "sixchan://thread/$boardSlug/$threadId"
                            val text = state.thread?.subject
                                ?.takeIf { it.isNotBlank() }
                                ?.let { "$it\n$link" } ?: link
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(Intent.createChooser(send, null))
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.cd_share),
                        )
                    }
                    IconButton(
                        onClick = {
                            if (state.posts.isNotEmpty()) {
                                scope.launch {
                                    listState.animateScrollToItem(
                                        listState.layoutInfo.totalItemsCount - 1,
                                    )
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_scroll_bottom),
                        )
                    }
                },
                content = {
                    FilledIconButton(
                        onClick = {
                            prefill = ""
                            showComposer = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Reply,
                            contentDescription = stringResource(R.string.reply),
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
            title = stringResource(R.string.composer_reply),
            showSubject = false,
            showPollFields = false,
            captcha = captcha,
            prefillComment = prefill,
            onDismiss = { showComposer = false },
            onPosted = {
                showComposer = false
                viewModel.refresh()
                scope.launch { snackbarHostState.showSnackbar(postedMessage) }
            },
            onPost = { draft, imageUri ->
                viewModel.createReply(draft, imageUri)
            },
        )
    }

    viewerUrl?.let { url ->
        ZoomableImageDialog(url = url, onDismiss = { viewerUrl = null })
    }
}

/** Thread BGM chip: the music player itself is on the roadmap. */
@Composable
private fun BgmBanner(bgm: Bgm) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bgm.meta?.title ?: stringResource(R.string.bgm_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val artist = bgm.meta?.artist ?: bgm.author
                if (!artist.isNullOrBlank()) {
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = stringResource(R.string.bgm_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun PostCard(
    post: Post,
    prefs: com.sixchan.client.data.settings.ContentPrefs,
    voting: Boolean,
    onVote: (pollId: Long?, optionId: Long) -> Unit,
    onImageClick: (String) -> Unit,
    onReply: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: name, tripcode, flag, sage, time, post number.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = post.author ?: stringResource(R.string.anonymous),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (!post.tripcode.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "!!${post.tripcode}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                if (prefs.showFlags && !post.flagCode.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = post.flagCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = MaterialTheme.shapes.small,
                            )
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                if (post.options == "sage") {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "sage",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                val time = post.createdAt.toRelativeTimeLabel()
                Text(
                    text = if (time.isEmpty()) "No. ${post.id}" else "$time  No. ${post.id}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!post.body.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                SelectionContainer { PostComment(comment = post.body) }
            }

            post.poll?.let { poll ->
                Spacer(Modifier.height(8.dp))
                PollCard(
                    poll = poll,
                    voting = voting,
                    onVote = { optionId -> onVote(poll.id, optionId) },
                )
            }

            PostMedia(
                post = post,
                prefs = prefs,
                onImageClick = onImageClick,
            )

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = onReply) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.reply))
                }
            }
        }
    }
}

/**
 * Attachment rendering: NSFW media is blurred (server blur preview when the
 * API generated one, a client-side blur otherwise) until tapped; data saver
 * mode loads thumbnails instead of full images.
 */
@Composable
private fun PostMedia(
    post: Post,
    prefs: com.sixchan.client.data.settings.ContentPrefs,
    onImageClick: (String) -> Unit,
) {
    val media = post.media ?: return
    val fullUrl = media.fullUrl ?: return

    val revealed = remember(post.id, prefs.blurNsfw) {
        mutableStateOf(!post.nsfw || !prefs.blurNsfw)
    }

    if (!revealed.value) {
        // Blurred teaser; the server's pre-blurred preview is used when
        // present, otherwise the image itself is blurred client-side.
        val previewUrl = media.blurPreviewUrl
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable { revealed.value = true },
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(previewUrl ?: fullUrl)
                    .build(),
                contentDescription = stringResource(R.string.cd_image),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .then(if (previewUrl == null) Modifier.blur(18.dp) else Modifier),
            )
            Surface(
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(
                    text = stringResource(R.string.nsfw_reveal),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        return
    }

    val displayUrl = if (prefs.dataSaver) (media.bestThumbUrl ?: fullUrl) else fullUrl
    Column {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(displayUrl)
                .build(),
            contentDescription = stringResource(R.string.cd_image),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable { onImageClick(fullUrl) },
        )
        val label = post.fileName ?: media.fileName
        if (!label.isNullOrBlank()) {
            Text(
                text = "$label (${post.fileSize.toFileSizeLabel()})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Renders a post body with classic imageboard markup:
 *  - lines starting with ">>" (quote links) use the primary color,
 *  - lines starting with ">" (greentext) use the tertiary color.
 */
@Composable
private fun PostComment(comment: String) {
    val quoteColor = MaterialTheme.colorScheme.tertiary
    val linkColor = MaterialTheme.colorScheme.primary

    val annotated = remember(comment) {
        buildAnnotatedString {
            comment.split('\n').forEachIndexed { index, line ->
                if (index > 0) append('\n')
                val color = when {
                    line.startsWith(">>") -> linkColor
                    line.startsWith(">") -> quoteColor
                    else -> null
                }
                if (color != null) {
                    withStyle(SpanStyle(color = color)) { append(line) }
                } else {
                    append(line)
                }
            }
        }
    }

    Text(text = annotated, style = MaterialTheme.typography.bodyMedium)
}
