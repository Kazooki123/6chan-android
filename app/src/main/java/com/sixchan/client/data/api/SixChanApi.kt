package com.sixchan.client.data.api

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit description of the real 6chan API v1 (public/api/api.php).
 *
 * The front controller supports three route styles (pretty rewrite,
 * PATH_INFO, ?route= query). This client uses the plain relative paths below
 * ("api/v1/..."), which work with the rewrite config and can also be reached
 * through api.php with a server-side rewrite; the base URL setting decides
 * the host. Writes go through the same gauntlet as the web form - ban check,
 * token bucket, tripcode, captcha, automod, robot9k, plugin chain - so the
 * composer fetches GET /api/v1/captcha/new first and keeps the session
 * cookie (the shared OkHttp client has a cookie jar).
 */
interface SixChanApi {

    /* ── reads ─────────────────────────────────────────────────────────── */

    @GET("api/v1/boards")
    suspend fun getBoards(): BoardsResponse

    /** One page of thread summaries for a board (pinned first, then bumps). */
    @GET("api/v1/threads")
    suspend fun getThreads(
        @Query("board") board: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
    ): ThreadsResponse

    /** Full thread: OP + posts page + poll + BGM + reactions. */
    @GET("api/v1/threads/{threadId}")
    suspend fun getThread(
        @Path("threadId") threadId: Long,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 100,
    ): ThreadDetailResponse

    /**
     * Incremental post cursor: "everything after the id I already have".
     * The shape mobile refresh loops (and later, notifications) are built
     * around - kept here so the client can adopt it without an API change.
     */
    @GET("api/v1/threads/{threadId}/posts")
    suspend fun getPostsAfter(
        @Path("threadId") threadId: Long,
        @Query("after") after: Long = 0,
        @Query("limit") limit: Int = 50,
    ): PostsAfterResponse

    /** Captcha token + PNG (data URI) needed before every write. */
    @GET("api/v1/captcha/new")
    suspend fun newCaptcha(): CaptchaResponse

    /* ── writes ────────────────────────────────────────────────────────── */

    /** Toggle-style vote; one vote per ip_hash per poll, voting moves it. */
    @POST("api/v1/polls/{pollId}/vote")
    suspend fun votePoll(
        @Path("pollId") pollId: Long,
        @Body body: PollVoteRequest,
    ): PollVoteResponse

    /** New thread (optionally with a poll) as JSON, without an attachment. */
    @POST("api/v1/threads")
    suspend fun createThread(@Body body: WriteRequest): WriteResponse

    /** New thread with a multipart "image" attachment (and optional "lrc"). */
    @Multipart
    @POST("api/v1/threads")
    suspend fun createThreadMultipart(@Part parts: List<MultipartBody.Part>): WriteResponse

    /** Reply (sage honored) as JSON, without an attachment. */
    @POST("api/v1/threads/{threadId}/replies")
    suspend fun createReply(
        @Path("threadId") threadId: Long,
        @Body body: WriteRequest,
    ): WriteResponse

    /** Reply with a multipart "image" attachment (and optional "lrc"). */
    @Multipart
    @POST("api/v1/threads/{threadId}/replies")
    suspend fun createReplyMultipart(
        @Path("threadId") threadId: Long,
        @Part parts: List<MultipartBody.Part>,
    ): WriteResponse
}
