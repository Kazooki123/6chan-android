package com.sixchan.client.data.repository

import com.sixchan.client.data.api.ApiClientHolder
import com.sixchan.client.data.api.Bgm
import com.sixchan.client.data.api.Board
import com.sixchan.client.data.api.MediaObject
import com.sixchan.client.data.api.PollVoteRequest
import com.sixchan.client.data.api.Post
import com.sixchan.client.data.api.SixChanApi
import com.sixchan.client.data.api.Thread
import com.sixchan.client.data.api.WriteRequest
import com.sixchan.client.data.settings.SettingsStore
import com.sixchan.client.util.toPlainRequestBody
import kotlinx.coroutines.flow.first
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class PostDraft(
    val name: String? = null,
    val subject: String? = null,
    val comment: String,
    val nsfw: Boolean = false,
    val pollQuestion: String? = null,
    val pollOptions: String? = null,
    val captchaToken: String? = null,
    val captchaAnswer: String? = null,
)

/** Thread page payload: OP summary + posts + poll + background music. */
data class ThreadDetailData(
    val thread: Thread,
    val posts: List<Post>,
    val poll: com.sixchan.client.data.api.Poll?,
    val bgm: Bgm?,
)

/**
 * Single source of data for the UI.
 *
 * Every call resolves the current API instance from [ApiClientHolder] using
 * the base URL stored in [SettingsStore], so a URL change takes effect on
 * the very next request - no restart needed. When demo mode is enabled the
 * same calls are served from [DemoDataSource] instead of the network.
 *
 * Lists returned here are always sanitized: duplicate ids are dropped, so a
 * server that echoes a thread summary and its OP as two entries with the
 * same id can never produce duplicate LazyColumn keys (which would crash
 * the UI). Media URLs are rewritten to phone-reachable absolutes: the v1 API
 * documents that its raw MinIO `url` often points at localhost:9000, which a
 * phone cannot see, so relative `api_url` paths are joined onto the API host.
 */
@Singleton
class BoardRepository @Inject constructor(
    private val apiClient: ApiClientHolder,
    private val settings: SettingsStore,
    private val demo: DemoDataSource,
) {

    private suspend fun api(): SixChanApi = apiClient.api(settings.baseUrl.first())

    private suspend fun demoMode(): Boolean = settings.demoMode.first()

    suspend fun boards(): Result<List<Board>> =
        if (demoMode()) Result.success(demo.boards())
        else runCatching { api().getBoards().boards }

    suspend fun threads(board: String, page: Int): Result<List<Thread>> =
        if (demoMode()) Result.success(demo.threads(board, page).distinctBy { it.id })
        else runCatching { resolveMediaForThreads(api().getThreads(board, page).threads) }.sanitize { it.id }

    /** Full thread page: OP + replies + poll + BGM, media already resolved. */
    suspend fun threadDetail(threadId: Long): Result<ThreadDetailData> =
        if (demoMode()) {
            Result.success(demo.threadDetail(threadId))
        } else runCatching {
            val response = api().getThread(threadId)
            ThreadDetailData(
                thread = response.thread ?: Thread(id = threadId),
                posts = resolveMediaForPosts(response.posts).distinctBy { it.id },
                poll = response.poll,
                bgm = response.bgm,
            )
        }

    /**
     * Publish a reply ([threadId] != null) or start a new thread
     * ([threadId] == null). [image] is a local cache file that is deleted
     * once the upload attempt finishes (in demo mode its content is copied
     * first, so the attachment keeps showing).
     *
     * Real mode posts through the same gauntlet as the web form: JSON when
     * there is no attachment, multipart with the `image` field when there
     * is one; captcha token/answer travel with the request (required by
     * api_write_preflight).
     */
    suspend fun createPost(
        board: String,
        threadId: Long?,
        draft: PostDraft,
        image: File?,
    ): Result<Unit> = if (demoMode()) {
        runCatching {
            if (threadId != null) {
                demo.addReply(threadId, draft.name, draft.comment, image)
            } else {
                demo.addThread(board, draft.name, draft.subject, draft.comment, image)
            }
            Unit
        }
    } else {
        runCatching {
            val response = if (image != null) {
                val parts = buildList {
                    fun field(name: String, value: String) {
                        add(MultipartBody.Part.createFormData(name, null, value.toPlainRequestBody()))
                    }
                    field("board", board)
                    field("body", draft.comment)
                    draft.name?.let { field("author", it) }
                    draft.subject?.let { field("subject", it) }
                    if (draft.nsfw) field("nsfw", "true")
                    draft.captchaToken?.let { field("captcha_token", it) }
                    draft.captchaAnswer?.let { field("captcha_answer", it) }
                    draft.pollQuestion?.let { field("poll_question", it) }
                    draft.pollOptions?.let { field("poll_options", it) }
                    add(
                        MultipartBody.Part.createFormData(
                            name = "image",
                            filename = image.name,
                            body = image.asRequestBody("application/octet-stream".toMediaType()),
                        ),
                    )
                }
                if (threadId != null) api().createReplyMultipart(threadId, parts)
                else api().createThreadMultipart(parts)
            } else {
                val request = WriteRequest(
                    board = board,
                    author = draft.name,
                    subject = draft.subject,
                    body = draft.comment,
                    nsfw = if (draft.nsfw) true else null,
                    captchaToken = draft.captchaToken,
                    captchaAnswer = draft.captchaAnswer,
                    pollQuestion = draft.pollQuestion,
                    pollOptions = draft.pollOptions
                        ?.split(',')
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        ?.takeIf { it.isNotEmpty() },
                )
                if (threadId != null) api().createReply(threadId, request)
                else api().createThread(request)
            }
            check(response.ok) { response.error ?: response.detail ?: "The server rejected the post" }
            Unit
        }
    }.also {
        image?.delete()
    }

    /**
     * Casts a vote on a thread's poll. Real mode votes by poll id (POST
     * /api/v1/polls/{id}/vote); demo mode keys off the thread id. Returns
     * the updated poll when the vote was accepted (demo always accepts).
     */
    suspend fun vote(threadId: Long, pollId: Long?, optionId: Long): Result<Unit> =
        if (demoMode()) {
            runCatching { demo.vote(threadId, optionId) ?: error("This thread has no poll") }
        } else {
            runCatching {
                val pid = pollId ?: error("The server did not send a poll id for this vote")
                val response = api().votePoll(pid, PollVoteRequest(optionId))
                check(response.ok) { response.error ?: response.detail ?: "The vote was rejected" }
            }
        }

    /** Drops duplicate ids so list screens can use ids as stable keys safely. */
    private fun <T> Result<List<T>>.sanitize(idOf: (T) -> Long): Result<List<T>> =
        map { it.distinctBy(idOf) }

    /* media URL resolution */

    /**
     * Joins relative `api_url` paths onto the API host so Coil fetches media
     * from a host the phone can actually reach (302 presigned redirect or
     * byte proxy, depending on the server's S3_PRESIGN setting).
     */
    private suspend fun resolveMediaForThreads(threads: List<Thread>): List<Thread> =
        threads.map { it.copy(media = absolutize(it.media)) }

    private suspend fun resolveMediaForPosts(posts: List<Post>): List<Post> =
        posts.map { it.copy(media = absolutize(it.media)) }

    private suspend fun absolutize(media: MediaObject?): MediaObject? {
        if (media == null) return null
        if (
            media.apiUrl == null && media.thumbApiUrl == null && media.nsfwPreviewApiUrl == null
        ) {
            return media // no relative paths to resolve
        }
        val base = settings.baseUrl.first().toHttpUrlOrNull() ?: return media

        fun abs(url: String?): String? {
            if (url == null || url.startsWith("http://") || url.startsWith("https://")) return url
            return base.resolve(url)?.toString() ?: url
        }

        return media.copy(
            apiUrl = abs(media.apiUrl),
            thumbApiUrl = abs(media.thumbApiUrl),
            nsfwPreviewApiUrl = abs(media.nsfwPreviewApiUrl),
            metaApiUrl = abs(media.metaApiUrl),
        )
    }
}
