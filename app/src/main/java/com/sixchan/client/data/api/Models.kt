package com.sixchan.client.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/*
 * DTOs for the real 6chan API v1 (public/api/api.php):
 *   GET  /api/v1/boards, /api/v1/threads?board=, /api/v1/threads/{id},
 *        /api/v1/threads/{id}/posts?after=, /api/v1/media/{key},
 *        /api/v1/media/{key}/meta, /api/v1/search, /api/v1/stats,
 *        /api/v1/captcha/new
 *   POST /api/v1/threads, /api/v1/threads/{id}/replies,
 *        /api/v1/polls/{id}/vote, /api/v1/react, /api/v1/reports
 *
 * Every response is a JSON object whose first key is `ok`, and every field
 * below carries a default so a slightly different server build can never
 * crash the deserializer. Media objects intentionally carry BOTH a raw MinIO
 * `url` (often localhost:9000 - invisible to phones) and an `api_url` that is
 * served through the API host; the client always prefers `api_url`.
 */

/* ─────────────────────────── response envelopes ─────────────────────────── */

@Serializable
data class BoardsResponse(
    val ok: Boolean = false,
    val boards: List<Board> = emptyList(),
)

@Serializable
data class ThreadsResponse(
    val ok: Boolean = false,
    val board: BoardRef? = null,
    val page: Int = 1,
    val limit: Int = 20,
    val total: Int = 0,
    val threads: List<Thread> = emptyList(),
)

@Serializable
data class BoardRef(
    val id: Long? = null,
    val slug: String? = null,
    val name: String? = null,
)

@Serializable
data class ThreadDetailResponse(
    val ok: Boolean = false,
    val thread: Thread? = null,
    val posts: List<Post> = emptyList(),
    val poll: Poll? = null,
    val bgm: Bgm? = null,
    /** Reaction map; shape is server-defined, so it stays generic for now. */
    val reactions: JsonElement? = null,
    val page: Int = 1,
    val limit: Int = 50,
    val total: Int = 0,
)

@Serializable
data class PostsAfterResponse(
    val ok: Boolean = false,
    @SerialName("thread_id") val threadId: Long? = null,
    val after: Long = 0,
    val posts: List<Post> = emptyList(),
    @SerialName("latest_id") val latestId: Long? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class CaptchaResponse(
    val ok: Boolean = false,
    val token: String = "",
    val ttl: Int = 0,
    /** "data:image/png;base64,..." PNG of the captcha challenge. */
    val image: String = "",
)

@Serializable
data class PollVoteRequest(
    @SerialName("option_id") val optionId: Long,
)

@Serializable
data class PollVoteResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val detail: String? = null,
    @SerialName("poll_id") val pollId: Long? = null,
    val total: Int = 0,
    @SerialName("voted_option_id") val votedOptionId: Long? = null,
    val results: List<PollOption> = emptyList(),
)

/** Body for POST /api/v1/threads and POST /api/v1/threads/{id}/replies. */
@Serializable
data class WriteRequest(
    val board: String? = null,
    val author: String? = null,
    val subject: String? = null,
    val body: String? = null,
    val nsfw: Boolean? = null,
    @SerialName("captcha_token") val captchaToken: String? = null,
    @SerialName("captcha_answer") val captchaAnswer: String? = null,
    @SerialName("poll_question") val pollQuestion: String? = null,
    /** 2-10 non-empty labels; the server also accepts a comma string. */
    @SerialName("poll_options") val pollOptions: List<String>? = null,
    @SerialName("poll_closes") val pollCloses: String? = null,
)

@Serializable
data class WriteResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val detail: String? = null,
    @SerialName("thread_id") val threadId: Long? = null,
    @SerialName("post_id") val postId: Long? = null,
    @SerialName("poll_id") val pollId: Long? = null,
)

/* ───────────────────────────── domain models ────────────────────────────── */

/**
 * A board on the imageboard, e.g. "/g/ - Technology".
 */
@Serializable
data class Board(
    val slug: String = "",
    val name: String = "",
    @SerialName("descript") val description: String? = null,
    @SerialName("robot9k_enabled") val robot9kEnabled: Boolean = false,
    @SerialName("thread_count") val threadCount: Int = 0,
    @SerialName("post_count") val postCount: Int = 0,
)

/**
 * One attachment. Prefer [fullUrl] / [bestThumbUrl] / [blurPreviewUrl] in the
 * UI: they fall back from the phone-safe `api_url` variants to the raw MinIO
 * `url` variants when a server omits the api fields.
 */
@Serializable
data class MediaObject(
    val key: String? = null,
    /** image | video | audio | file, as classified by the server. */
    val type: String? = null,
    /** Raw MinIO URL (may point at localhost:9000 - unreachable on phones). */
    val url: String? = null,
    /** /api/v1/media/{key} - resolved through the API host, phone-safe. */
    @SerialName("api_url") val apiUrl: String? = null,
    @SerialName("thumb_url") val thumbUrl: String? = null,
    @SerialName("thumb_api_url") val thumbApiUrl: String? = null,
    /** Pre-blurred NSFW preview, only present for flagged media. */
    @SerialName("nsfw_preview_url") val nsfwPreviewUrl: String? = null,
    @SerialName("nsfw_preview_api_url") val nsfwPreviewApiUrl: String? = null,
    /** Audio posts only: the sidecar JSON for the future music player. */
    @SerialName("meta_api_url") val metaApiUrl: String? = null,
) {
    /** Best phone-reachable full-size URL. */
    val fullUrl: String? get() = apiUrl ?: url

    /** Small preview for lists and data-saver mode. */
    val bestThumbUrl: String? get() = thumbApiUrl ?: thumbUrl

    /** Pre-blurred NSFW preview if the server generated one. */
    val blurPreviewUrl: String? get() = nsfwPreviewApiUrl ?: nsfwPreviewUrl

    /** File name to display under an attachment ("img_xxx.jpg"). */
    val fileName: String? get() = key?.substringAfterLast('/')
}

/**
 * A thread summary as returned by a board listing.
 */
@Serializable
data class Thread(
    val id: Long = 0,
    val subject: String? = null,
    /** First 300 characters of the body, as sent by the board catalog. */
    val excerpt: String? = null,
    val author: String? = null,
    val tripcode: String? = null,
    @SerialName("flag_code") val flagCode: String? = null,
    @SerialName("flag_name") val flagName: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("bumped_at") val bumpedAt: String? = null,
    val pinned: Boolean = false,
    val locked: Boolean = false,
    val nsfw: Boolean = false,
    @SerialName("has_preview") val hasPreview: Boolean = false,
    @SerialName("has_image") val hasImage: Boolean = false,
    @SerialName("reply_count") val replyCount: Int = 0,
    val media: MediaObject? = null,
    /* board context, present on some endpoints (search results, detail) */
    val slug: String? = null,
    @SerialName("board_name") val boardName: String? = null,
    @SerialName("board_id") val boardId: Long? = null,
    /* Demo-only extras; no real endpoint sends these. */
    val board: String? = null,
    val imageCount: Int = 0,
    val poll: Poll? = null,
)

/**
 * A single post; the OP is returned as the first post of a thread.
 */
@Serializable
data class Post(
    val id: Long = 0,
    @SerialName("thread_id") val threadId: Long? = null,
    val author: String? = null,
    val tripcode: String? = null,
    val body: String? = null,
    @SerialName("flag_code") val flagCode: String? = null,
    @SerialName("flag_name") val flagName: String? = null,
    /** Reply options, e.g. "sage" (no bump). */
    val options: String? = null,
    val nsfw: Boolean = false,
    val media: MediaObject? = null,
    @SerialName("created_at") val createdAt: String? = null,
    /* Demo-only extras. */
    val fileName: String? = null,
    val fileSize: Long? = null,
    val poll: Poll? = null,
)

/**
 * One selectable answer of a [Poll]; the server calls it `label`.
 */
@Serializable
data class PollOption(
    val id: Long = 0,
    val label: String = "",
    val votes: Int = 0,
)

/**
 * A poll attached to a thread's opening post.
 *
 * The server only reveals THAT the viewer voted ([voted]) - never which
 * option - so `votedOptionId` is a client-side annotation: demo mode and the
 * thread ViewModel fill it in from their own session memory. The UI keeps a
 * check mark on the chosen option whenever it is known.
 */
@Serializable
data class Poll(
    val id: Long? = null,
    val question: String = "",
    val options: List<PollOption> = emptyList(),
    val voted: Boolean = false,
    val closed: Boolean = false,
    @SerialName("closes_at") val closesAt: String? = null,
    @SerialName("voted_option_id") val votedOptionId: Long? = null,
) {
    val totalVotes: Int get() = options.sumOf { it.votes }

    /** Share of votes for [optionId] in the 0f..1f range (0 when empty poll). */
    fun fractionOf(optionId: Long): Float =
        if (totalVotes <= 0) 0f else {
            (options.firstOrNull { it.id == optionId }?.votes ?: 0).toFloat() / totalVotes
        }
}

/* ─────────────────── BGM / audio sidecar (music player feed) ─────────────── */

/**
 * Thread background music: POST detail responses include `bgm` when the
 * thread has one. The [meta] sidecar is exactly the payload the planned
 * music player UI needs - title/artist/album/duration/cover plus lyrics
 * (plain text) and LRC (synced [{time, line}] pairs).
 */
@Serializable
data class Bgm(
    @SerialName("post_id") val postId: Long? = null,
    val author: String? = null,
    val media: MediaObject? = null,
    val meta: AudioMeta? = null,
)

@Serializable
data class AudioMeta(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val duration: Double? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("cover_api_url") val coverApiUrl: String? = null,
    /** Plain-text embedded lyrics, if any. */
    val lyrics: String? = null,
    /** Synced lyrics ready for a scroll view: [{time, line}, ...]. */
    val lrc: List<LrcLine>? = null,
)

@Serializable
data class LrcLine(
    val time: Double? = null,
    val line: String? = null,
)
