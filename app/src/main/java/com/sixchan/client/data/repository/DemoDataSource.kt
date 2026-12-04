package com.sixchan.client.data.repository

import android.content.Context
import com.sixchan.client.data.api.Board
import com.sixchan.client.data.api.MediaObject
import com.sixchan.client.data.api.Poll
import com.sixchan.client.data.api.PollOption
import com.sixchan.client.data.api.Post
import com.sixchan.client.data.api.Thread
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Built-in dataset that powers **demo mode** (Settings -> Demo data).
 *
 * It exists so the client can be explored, demoed and tested without a
 * reachable 6chan server: two boards, five threads (four regular ones and
 * one poll thread), replies with greentext, quotes, tripcodes and country
 * flags, one NSFW-flagged attachment (shows the blur-and-reveal UI), and
 * bundled vector artwork instead of network images - everything works
 * offline. Posts and votes made in demo mode are kept in memory for the
 * lifetime of the process, so replies and votes feel real.
 *
 * The data mirrors the shapes of the real /api/v1 responses (author, body,
 * excerpt, media objects, flag_code/flag_name, pinned/locked/nsfw), so the
 * UI code runs the exact same paths in both modes.
 */
@Singleton
class DemoDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** A demo thread: its summary plus the full post list. */
    private class DemoThread(
        val board: String,
        val thread: Thread,
        val posts: MutableList<Post>,
    )

    private val demoBoards = listOf(
        Board(
            slug = "g",
            name = "Technology",
            description = "Code, gadgets and the machines that ruin your life.",
            robot9kEnabled = true,
            threadCount = 3,
            postCount = 10,
        ),
        Board(
            slug = "meta",
            name = "Site Discussion",
            description = "News, questions and feedback about 6chan itself.",
            threadCount = 2,
            postCount = 6,
        ),
    )

    private val threads = mutableListOf(
        thread(
            board = "g",
            id = 101,
            subject = "Desktop thread - ricing edition",
            author = null,
            minutesAgo = 6 * 60,
            body = ">tfw finally cleaned up my rice\n" +
                ">still 300 packages installed\n" +
                "what are you running, anon?",
            media = imageMedia(drawable("demo_desktop")),
            fileName = "rice.png",
            fileSize = 482_133L,
            nsfw = true, // demo: exercises the NSFW blur-and-reveal UI
            replies = listOf(
                reply(102, 5 * 60, null, quote(101) + ">300 packages\npleb. i have 12.\n>no audio\n>no wifi\npure system.", flag = "PH"),
                reply(103, 4 * 60, "Windowser", tripcode = "t9Kz2mQ", comment = "W11 with nothing but wallpaper engine. Does that count?", flag = "US"),
                reply(104, 2 * 60, null, ">>103\nbased and wangblowspilled", flag = "JP"),
            ),
        ),
        thread(
            board = "g",
            id = 111,
            subject = "Is 6chan fast now?",
            author = "Admin",
            tripcode = "3GqY1vXt",
            minutesAgo = 3 * 60,
            body = "Rewrote the whole backend last weekend. Post results from your " +
                "side, please.\n>inb4 it's still slow",
            replies = listOf(
                reply(112, 2 * 60, null, quote(111) + "loads instantly on 4G, nice", flag = "DE"),
                reply(113, 60, null, quote(111) + "still 2 seconds per page on my potato\n>server error\n>server error\nit's a sign"),
                reply(114, 30, null, "page loads so fast i thought i was offline", flag = "PH"),
            ),
        ),
        thread(
            board = "g",
            id = 121,
            subject = "What should the mobile client be built with?",
            author = null,
            minutesAgo = 60,
            body = "Poll attached. Choose wisely, there are no revotes.\n" +
                ">yes i know you can just clear app data\nplease don't",
            poll = Poll(
                id = 1,
                question = "What should the official 6chan mobile client be built with?",
                options = listOf(
                    PollOption(id = 1, label = "Kotlin + Jetpack Compose", votes = 43),
                    PollOption(id = 2, label = "Flutter", votes = 17),
                    PollOption(id = 3, label = "React Native", votes = 9),
                    PollOption(id = 4, label = "A single HTML file", votes = 31),
                ),
            ),
            replies = listOf(
                reply(122, 45, null, quote(121) + "voted for the html file out of principle", flag = "US"),
                reply(123, 30, "Dev", tripcode = "Kx7p0wLt", comment = quote(121) + "it's literally already built in Kotlin, this poll is rigged", flag = "JP"),
                reply(124, 12, null, "democracy in action", flag = "PH"),
            ),
        ),
        thread(
            board = "meta",
            id = 201,
            subject = "Welcome to 6chan - read this first",
            author = "Admin",
            tripcode = "3GqY1vXt",
            minutesAgo = 3 * 24 * 60,
            pinned = true,
            body = "Welcome anon.\nRules:\n>be excellent to each other\n" +
                ">no illegal content\n>the code stays AGPL v3, forever\n" +
                "Report site issues in this thread. Enjoy your stay.",
            media = imageMedia(drawable("demo_logo")),
            fileName = "sixchan.png",
            fileSize = 12_006L,
            replies = listOf(
                reply(202, 2 * 24 * 60, null, quote(201) + ">the code stays AGPL v3, forever\nbased license choice", flag = "DE"),
                reply(203, 24 * 60, null, "first! ...i mean, two hundred and third!", flag = "PH"),
            ),
        ),
        thread(
            board = "meta",
            id = 211,
            subject = "How do I greentext?",
            author = null,
            minutesAgo = 5 * 60,
            body = "newfriend here. how do i make my text green like the oldheads?",
            replies = listOf(
                reply(212, 4 * 60, null, quote(211) + "just start the line with > like this\n>see, green", flag = "JP"),
                reply(213, 3 * 60, null, quote(212) + ">replying seriously to a newfriend\nyou are too kind", flag = "US"),
            ),
        ),
    )

    /** Extra votes cast this session: thread id -> (option id -> extra votes). */
    private val localVotes = mutableMapOf<Long, MutableMap<Long, Int>>()

    /** Option each thread was voted for this session: thread id -> option id. */
    private val votedOptions = mutableMapOf<Long, Long>()

    private var nextPostId = 1_000L

    fun boards(): List<Board> = demoBoards

    /** All demo threads of a board live on page 1; later pages are empty. */
    fun threads(board: String, page: Int): List<Thread> {
        if (page > 1) return emptyList()
        return threads.filter { it.board == board }
            .map { it.thread.copy(poll = it.thread.poll?.effective()) }
    }

    /** Full thread page payload, mirroring the real GET /threads/{id} shape. */
    fun threadDetail(threadId: Long): ThreadDetailData {
        val demo = threadById(threadId)
            ?: return ThreadDetailData(thread = Thread(id = threadId), posts = emptyList(), poll = null, bgm = null)
        val poll = demo.thread.poll?.effective()
        return ThreadDetailData(
            thread = demo.thread.copy(poll = poll),
            posts = posts(threadId),
            poll = poll,
            bgm = null,
        )
    }

    fun posts(threadId: Long): List<Post> = threadById(threadId)?.let { demo ->
        demo.posts.map { post ->
            if (post.poll == null) post else post.copy(poll = demo.thread.poll?.effective())
        }
    } ?: emptyList()

    /** Appends a reply to a demo thread and returns its post id. */
    fun addReply(threadId: Long, name: String?, comment: String, imageFile: File?): Post {
        val demo = threadById(threadId) ?: error("unknown demo thread $threadId")
        val media = imageFile?.let { persistImage(it) }
        val post = Post(
            id = nextPostId++,
            threadId = threadId,
            author = name?.takeIf { it.isNotBlank() },
            createdAt = nowIso(),
            body = comment,
            media = media,
            fileName = imageFile?.name,
            fileSize = imageFile?.length(),
        )
        demo.posts += post
        bump(demo, post)
        return post
    }

    /** Prepends a new demo thread to a board and returns its id. */
    fun addThread(board: String, name: String?, subject: String?, comment: String, imageFile: File?): Long {
        val id = 100_000L + nextPostId++
        val media = imageFile?.let { persistImage(it) }
        val post = Post(
            id = id,
            threadId = id,
            author = name?.takeIf { it.isNotBlank() },
            createdAt = nowIso(),
            body = comment,
            media = media,
            fileName = imageFile?.name,
            fileSize = imageFile?.length(),
        )
        threads.add(
            0,
            DemoThread(
                board = board,
                thread = Thread(
                    id = id,
                    board = board,
                    subject = subject?.takeIf { it.isNotBlank() },
                    author = post.author,
                    excerpt = comment.take(300),
                    createdAt = nowIso(),
                    replyCount = 0,
                    imageCount = if (imageFile != null) 1 else 0,
                    hasImage = imageFile != null,
                    bumpedAt = nowIso(),
                    media = post.media,
                ),
                posts = mutableListOf(post),
            ),
        )
        return id
    }

    /** Casts one vote; returns the updated poll or null when the thread has none. */
    fun vote(threadId: Long, optionId: Long): Poll? {
        val demo = threadById(threadId) ?: return null
        val poll = demo.thread.poll ?: return null
        if (votedOptions[threadId] != null || poll.closed) return poll.effective()
        votedOptions[threadId] = optionId
        localVotes.getOrPut(threadId) { mutableMapOf() }[optionId] =
            (localVotes[threadId]?.get(optionId) ?: 0) + 1
        return poll.effective()
    }

    fun hasVoted(threadId: Long): Long? = votedOptions[threadId]

    // ---------------------------------------------------------------- helpers

    private fun threadById(threadId: Long): DemoThread? =
        threads.firstOrNull { it.thread.id == threadId }

    private fun bump(demo: DemoThread, post: Post) {
        val summary = demo.thread
        val updated = summary.copy(
            replyCount = demo.posts.size - 1,
            imageCount = demo.posts.count { it.media != null },
            bumpedAt = post.createdAt,
        )
        val index = threads.indexOfFirst { it.thread.id == summary.id }
        if (index >= 0) {
            threads[index] = DemoThread(demo.board, updated, demo.posts)
        }
    }

    /** Poll with this session's extra votes and vote marker applied. */
    private fun Poll.effective(): Poll {
        val threadId = threads.firstOrNull { it.thread.poll === this }?.thread?.id
            ?: return copy()
        val extra = localVotes[threadId]
        val voted = votedOptions[threadId]
        return copy(
            options = options.map { opt ->
                opt.copy(votes = opt.votes + (extra?.get(opt.id) ?: 0))
            },
            voted = voted != null,
            votedOptionId = voted,
        )
    }

    private fun drawable(name: String): String =
        "android.resource://${context.packageName}/drawable/$name"

    /** Demo media object: a bundled vector or a persisted local image file. */
    private fun imageMedia(url: String): MediaObject =
        MediaObject(
            key = url.substringAfterLast('/'),
            type = "image",
            url = url,
            apiUrl = url,
        )

    /** Copies a picked image into the demo cache so it outlives the upload flow. */
    private fun persistImage(source: File): MediaObject {
        val target = File(context.cacheDir, "demo_${System.nanoTime()}_${source.name}")
        source.copyTo(target, overwrite = true)
        return MediaObject(
            key = target.name,
            type = "image",
            url = target.toURI().toString(),
            apiUrl = target.toURI().toString(),
        )
    }

    private fun nowIso(): String = Instant.now().toString()

    private fun isoMinutesAgo(minutes: Long): String =
        Instant.now().minusSeconds(minutes * 60).toString()

    private fun quote(postId: Long) = ">>$postId\n"

    private fun thread(
        board: String,
        id: Long,
        subject: String,
        author: String?,
        minutesAgo: Long,
        body: String,
        replies: List<Post>,
        tripcode: String? = null,
        pinned: Boolean = false,
        media: MediaObject? = null,
        fileName: String? = null,
        fileSize: Long? = null,
        nsfw: Boolean = false,
        poll: Poll? = null,
    ): DemoThread {
        val created = isoMinutesAgo(minutesAgo)
        val lastReply = replies.lastOrNull()
        val threadMedia = if (fileName != null) {
            media?.copy(key = fileName)
        } else {
            media
        }
        val op = Post(
            id = id,
            threadId = id,
            author = author,
            tripcode = tripcode,
            createdAt = created,
            body = body,
            nsfw = nsfw,
            media = threadMedia,
            fileName = fileName,
            fileSize = fileSize,
            poll = poll,
        )
        return DemoThread(
            board = board,
            thread = Thread(
                id = id,
                board = board,
                subject = subject,
                author = author,
                tripcode = tripcode,
                excerpt = body.take(300),
                createdAt = created,
                replyCount = replies.size,
                imageCount = replies.count { it.media != null } + if (threadMedia != null) 1 else 0,
                hasImage = threadMedia != null,
                bumpedAt = lastReply?.createdAt ?: created,
                pinned = pinned,
                nsfw = nsfw,
                media = threadMedia,
                poll = poll,
            ),
            posts = mutableListOf(op).apply { addAll(replies) },
        )
    }

    private fun reply(
        id: Long,
        minutesAgo: Long,
        author: String?,
        comment: String,
        tripcode: String? = null,
        flag: String? = null,
    ): Post = Post(
        id = id,
        threadId = null,
        author = author,
        tripcode = tripcode,
        flagCode = flag,
        createdAt = isoMinutesAgo(minutesAgo),
        body = comment,
    )
}
