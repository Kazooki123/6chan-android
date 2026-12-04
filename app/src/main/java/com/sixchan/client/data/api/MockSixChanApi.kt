package com.sixchan.client.data.api

import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import java.time.OffsetDateTime
import kotlin.random.Random

/**
 * In-memory demo implementation of [SixChanApi].
 *
 * Demo mode (Settings -> Connection) serves five boards with five sample
 * threads - four regular ones and one with a poll - so the whole client can
 * be explored without a server. Replies and poll votes mutate this object's
 * state and are therefore visible immediately, just like on a real backend.
 * Votes and demo replies live in memory only and reset when the app restarts.
 *
 * Mock image URLs use the `mock://` scheme (e.g. `mock://img/terminal.png`);
 * the UI renders themed placeholders for them so the demo works fully offline.
 */
object MockSixChanApi : SixChanApi {

    private class MockThread(
        var thread: Thread,
        val posts: MutableList<Post>,
    )

    private val lock = Any()
    private var nextPostId = 1_001_100L

    private val boards = listOf(
        Board(slug = "tech", title = "Technology", description = "Code, hardware and the open web"),
        Board(slug = "games", title = "Video Games", description = "Discuss and recommend games"),
        Board(slug = "anime", title = "Anime & Manga", description = "Seasonal shows and classics"),
        Board(slug = "music", title = "Music", description = "Share and discover music"),
        Board(slug = "meta", title = "6chan Meta", description = "Site feedback, news and polls"),
    )

    private val threadsByBoard: MutableMap<String, MutableList<MockThread>> = LinkedHashMap()

    init {
        seedThreads()
    }

    private fun minutesAgo(minutes: Long): String = OffsetDateTime.now().minusMinutes(minutes).toString()

    private fun thread(
        id: Long,
        board: String,
        subject: String,
        comment: String,
        createdMinutesAgo: Long,
        imageUrl: String? = null,
        sticky: Boolean = false,
        poll: Poll? = null,
        replies: List<Post> = emptyList(),
    ): MockThread {
        val op = Post(
            id = id,
            threadId = id,
            createdAt = minutesAgo(createdMinutesAgo),
            comment = comment,
            imageUrl = imageUrl,
            thumbUrl = imageUrl,
            fileName = imageUrl?.substringAfterLast('/'),
            fileSize = imageUrl?.let { (it.length * 38_000L) },
        )
        val images = replies.count { it.imageUrl != null } + if (imageUrl != null) 1 else 0
        val summary = Thread(
            id = id,
            board = board,
            subject = subject,
            createdAt = op.createdAt,
            replyCount = replies.size,
            imageCount = images,
            lastBumpAt = (replies.lastOrNull() ?: op).createdAt,
            thumbUrl = imageUrl,
            imageUrl = imageUrl,
            sticky = sticky,
            poll = poll,
        )
        val allPosts = mutableListOf(op).apply { addAll(replies) }
        return MockThread(summary, allPosts)
    }

    private fun reply(
        id: Long,
        threadId: Long,
        minutesAgo: Long,
        comment: String,
        imageUrl: String? = null,
    ): Post = Post(
        id = id,
        threadId = threadId,
        createdAt = minutesAgo(minutesAgo),
        comment = comment,
        imageUrl = imageUrl,
        thumbUrl = imageUrl,
        fileName = imageUrl?.substringAfterLast('/'),
        fileSize = imageUrl?.let { (it.length * 38_000L) },
    )

    private fun seedThreads() {
        // 1) /tech/ - regular thread with greentext, quotes and images.
        threadsByBoard["tech"] = mutableListOf(
            thread(
                id = 1000231L,
                board = "tech",
                subject = "Daily Programming Thread /dpt/",
                comment = "What are you working on, anon?\n\n" +
                    ">be me\n" +
                    ">finally refactor the auth module\n" +
                    ">all 214 tests green on the very first run\n" +
                    ">feel like a god",
                createdMinutesAgo = 300,
                imageUrl = "mock://img/terminal.png",
                sticky = true,
                replies = listOf(
                    reply(1000231L, 1000231L, 240, ">>1000231\nbased refactor anon, post the diff"),
                    reply(1000231L, 1000231L, 220,
                        ">writing rust for the first time\n" +
                            ">fighting the borrow checker for three hours\n" +
                            ">mfw it finally compiles\n" +
                            "it runs. it actually runs.",
                        imageUrl = "mock://img/ferris.png"),
                    reply(1000231L, 1000231L, 180, "Anyone else still on Java 21? Virtual threads are amazing for my scraper."),
                    reply(1000231L, 1000231L, 150, ">>1000257\nvirtual threads are the best thing since sliced bread, rewrote our whole backend with them"),
                    reply(1000231L, 1000231L, 90, "day 47 of writing my own engine. send help (and coffee)"),
                ),
            ),
        )

        // 2) /games/ - regular thread.
        threadsByBoard["games"] = mutableListOf(
            thread(
                id = 1000455L,
                board = "games",
                subject = "What are you playing this month?",
                comment = "Just finished the DLC and I'm hungry for more.\n\nWhat has /games/ been playing? Keep spoilers tagged.",
                createdMinutesAgo = 200,
                replies = listOf(
                    reply(1000455L, 1000455L, 170,
                        ">emulating old handhelds again\n>comfy winter gaming\nno regrets"),
                    reply(1000455L, 1000455L, 140, ">>1000461\nbased. nothing beats a warm blanket and a 20 year old RPG"),
                    reply(1000455L, 1000455L, 95, "Co-op night with the lads every friday. Eight players, zero sleep."),
                    reply(1000455L, 1000455L, 40, "Still chasing that S+ rank. My hands hurt but my spirit is willing.",
                        imageUrl = "mock://img/rank.png"),
                ),
            ),
        )

        // 3) /anime/ - regular thread with an OP image.
        threadsByBoard["anime"] = mutableListOf(
            thread(
                id = 1000782L,
                board = "anime",
                subject = "Winter 2026 seasonal thread",
                comment = "Halfway through the season. What is actually worth watching?\n\nKeeping a chart, will share once the spreadsheet stops being embarrassing.",
                createdMinutesAgo = 260,
                imageUrl = "mock://img/season.png",
                replies = listOf(
                    reply(1000782L, 1000782L, 210, "The original mecha this season is AOTS material, fight me"),
                    reply(1000782L, 1000782L, 190, ">>1000790\nthe OST alone carries it honestly"),
                    reply(1000782L, 1000782L, 120, "The slice of life about the ramen shop is the comfiest thing airing"),
                    reply(1000782L, 1000782L, 30,
                        ">start the isekai everyone hyped\n>it's another LN template\ninto the trash it goes"),
                ),
            ),
        )

        // 4) /music/ - regular thread, gear discussion.
        threadsByBoard["music"] = mutableListOf(
            thread(
                id = 1000912L,
                board = "music",
                subject = "Now Playing: share your setup",
                comment = "Post what you're listening WITH and ON. Gear thread, post headphones/speakers/whatever.",
                createdMinutesAgo = 160,
                replies = listOf(
                    reply(1000912L, 1000912L, 130, "Lossless files + open backs. Once you go flat you never go back."),
                    reply(1000912L, 1000912L, 100, ">>1000920\nvinyl still sounds warmer, cope"),
                    reply(1000912L, 1000912L, 70, "My 40 dollar IEMs say otherwise, but you do you anon"),
                    reply(1000912L, 1000912L, 20, "Jazz on cassette. Yes it's inconvenient. That's the point.",
                        imageUrl = "mock://img/tape.png"),
                ),
            ),
        )

        // 5) /meta/ - the poll thread.
        threadsByBoard["meta"] = mutableListOf(
            thread(
                id = 1001000L,
                board = "meta",
                subject = "6chan feedback - vote on the next feature!",
                comment = "The Android client is coming along nicely, so what should we build next?\n\n" +
                    "Vote in the poll and argue your case below.\n\n" +
                    ">screaming into the void edition",
                createdMinutesAgo = 120,
                sticky = true,
                poll = Poll(
                    id = "client-feature-2026-12",
                    question = "Which feature should the 6chan client build next?",
                    options = listOf(
                        PollOption(id = "live", text = "Live thread updates (auto-refresh)", votes = 47),
                        PollOption(id = "saved", text = "Saved and favorite threads", votes = 31),
                        PollOption(id = "search", text = "Thread search and archives", votes = 22),
                        PollOption(id = "push", text = "Reply push notifications", votes = 38),
                    ),
                ),
                replies = listOf(
                    reply(1001000L, 1001000L, 100, "Voted live updates. Refreshing manually to hunt for (You)s is suffering."),
                    reply(1001000L, 1001000L, 80, ">>1001010\nthis. push notifications are a close second though"),
                    reply(1001000L, 1001000L, 55, "Search would unironically change how I use the site"),
                    reply(1001000L, 1001000L, 10, "Save threads when the image dump starts. That's when."),
                ),
            ),
        )
    }

    private fun findThread(board: String, threadId: Long): MockThread? =
        synchronized(lock) { threadsByBoard[board]?.firstOrNull { it.thread.id == threadId } }

    private suspend fun simulateLatency() {
        delay(Random.nextLong(250, 650))
    }

    override suspend fun getBoards(): List<Board> {
        simulateLatency()
        return synchronized(lock) {
            boards.map { board ->
                board.copy(
                    threadCount = threadsByBoard[board.slug]?.size ?: 0,
                    postCount = threadsByBoard[board.slug]?.sumOf { it.posts.size }?.toLong() ?: 0L,
                )
            }
        }
    }

    override suspend fun getThreads(board: String, page: Int): List<Thread> {
        simulateLatency()
        if (page > 1) return emptyList() // the demo has a single page per board
        return synchronized(lock) { threadsByBoard[board]?.map { it.thread } ?: emptyList() }
    }

    override suspend fun getPosts(board: String, threadId: Long): List<Post> {
        simulateLatency()
        return synchronized(lock) { findThread(board, threadId)?.posts?.toList() ?: emptyList() }
    }

    override suspend fun getThread(board: String, threadId: Long): Thread {
        simulateLatency()
        return synchronized(lock) {
            findThread(board, threadId)?.thread
                ?: throw IllegalStateException("Demo data has no thread #$threadId on /$board/")
        }
    }

    override suspend fun votePoll(board: String, threadId: Long, optionId: String): Thread {
        simulateLatency()
        return synchronized(lock) {
            val mock = findThread(board, threadId)
                ?: throw IllegalStateException("Demo data has no thread #$threadId on /$board/")
            val poll = mock.thread.poll
                ?: throw IllegalStateException("This thread has no poll")
            check(poll.votedOptionId == null) { "You have already voted in this poll" }
            val option = poll.options.firstOrNull { it.id == optionId }
                ?: throw IllegalStateException("Unknown poll option")

            val updatedPoll = poll.copy(
                options = poll.options.map {
                    if (it.id == optionId) it.copy(votes = it.votes + 1) else it
                },
                votedOptionId = optionId,
            )
            mock.thread = mock.thread.copy(poll = updatedPoll)
            mock.thread
        }
    }

    override suspend fun createPost(
        board: RequestBody,
        threadId: RequestBody,
        name: RequestBody?,
        subject: RequestBody?,
        comment: RequestBody,
        file: MultipartBody.Part?,
    ): ResponseBody {
        simulateLatency()
        val boardSlug = board.readBodyText()
        val parentThreadId = threadId.readBodyText().toLongOrNull() ?: 0L
        val nameText = name?.readBodyText()?.takeIf { it.isNotBlank() }
        val subjectText = subject?.readBodyText()?.takeIf { it.isNotBlank() }
        val commentText = comment.readBodyText()
        val fileName = file?.headers?.values("Content-Disposition")
            ?.firstOrNull()
            ?.substringAfter("filename=", missingDelimiterValue = "")
            ?.trim('"')
            ?.takeIf { it.isNotBlank() }
            ?: file?.let { "attachment.png" }
        val fileSize = file?.body?.contentLength()?.takeIf { it > 0 } ?: 128_000L

        synchronized(lock) {
            val post = Post(
                id = nextPostId++,
                threadId = parentThreadId.takeIf { it > 0 },
                createdAt = OffsetDateTime.now().toString(),
                comment = commentText,
                imageUrl = fileName?.let { "mock://upload/$it" },
                thumbUrl = fileName?.let { "mock://upload/$it" },
                fileName = fileName,
                fileSize = if (fileName != null) fileSize else null,
            )

            if (parentThreadId > 0) {
                val mock = findThread(boardSlug, parentThreadId)
                    ?: throw IllegalStateException("Demo data has no thread #$parentThreadId on /$boardSlug/")
                mock.posts.add(post)
                mock.thread = mock.thread.copy(
                    replyCount = mock.posts.size - 1,
                    imageCount = mock.posts.count { it.imageUrl != null },
                    lastBumpAt = post.createdAt,
                )
            } else {
                val summary = Thread(
                    id = post.id,
                    board = boardSlug,
                    subject = subjectText ?: commentText.lineSequence().firstOrNull(),
                    createdAt = post.createdAt,
                    replyCount = 0,
                    imageCount = if (post.imageUrl != null) 1 else 0,
                    lastBumpAt = post.createdAt,
                    thumbUrl = post.thumbUrl,
                    imageUrl = post.imageUrl,
                )
                threadsByBoard.getOrPut(boardSlug) { mutableListOf() }
                    .add(0, MockThread(summary, mutableListOf(post)))
            }
        }
        return "{\"status\":\"ok\"}".toResponseBody("application/json".toMediaType())
    }

    /** Reads a small plain-text multipart part. */
    private fun RequestBody.readBodyText(): String = runCatching {
        okio.Buffer().also { writeTo(it) }.readUtf8()
    }.getOrDefault("")
}
