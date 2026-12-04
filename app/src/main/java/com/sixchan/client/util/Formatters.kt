package com.sixchan.client.util

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Converts this string into a plain-text multipart [RequestBody]. */
fun String.toPlainRequestBody(): RequestBody = toRequestBody("text/plain".toMediaType())

/**
 * Parses a timestamp that may be an ISO-8601 string or epoch seconds/millis
 * and renders a short relative label such as "now", "5m", "3h" or "2d".
 */
fun String?.toRelativeTimeLabel(): String {
    if (isNullOrBlank()) return ""
    val instant = parseTimestamp() ?: return ""
    val duration = Duration.between(instant, Instant.now())
    return when {
        duration.isNegative || duration.toMinutes() < 1 -> "now"
        duration.toMinutes() < 60 -> "${duration.toMinutes()}m"
        duration.toHours() < 24 -> "${duration.toHours()}h"
        duration.toDays() < 30 -> "${duration.toDays()}d"
        else -> DateTimeFormatter.ofPattern("MMM d, yyyy")
            .withZone(ZoneId.systemDefault())
            .format(instant)
    }
}

private fun String.parseTimestamp(): Instant? = runCatching {
    OffsetDateTime.parse(this).toInstant()
}.recoverCatching {
    Instant.parse(this)
}.recoverCatching {
    val number = trim().toLongOrNull() ?: throw IllegalArgumentException("not a timestamp")
    // Heuristic: values above one trillion are milliseconds.
    if (number > 1_000_000_000_000) Instant.ofEpochMilli(number) else Instant.ofEpochSecond(number)
}.getOrNull()

/** Renders a byte count as "1.4 MB" and friends. */
fun Long?.toFileSizeLabel(): String {
    val bytes = this ?: return ""
    return when {
        bytes < 1024 -> "${bytes}B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024f)
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024f * 1024))
        else -> "%.1f GB".format(bytes / (1024f * 1024 * 1024))
    }
}

/** Maps common client errors to a short human-readable message. */
fun Throwable.userMessage(): String = when (this) {
    is HttpException -> apiErrorMessage(this)
    is IOException -> "Network error - check your connection and the API base URL"
    is SerializationException -> "Could not read the server response"
    else -> message ?: "Something went wrong"
}

/**
 * Machine-readable error codes the v1 API returns with JSON errors
 * ({ok:false, error: code, detail: ...}): captcha_failed, blocked_by_automod,
 * r9k_duplicate, blocked_by_plugin, thread_locked, banned, rate_limited, ...
 */
private val API_ERROR_MESSAGES: Map<String, String> = mapOf(
    "captcha_failed" to "Wrong or expired captcha answer - open the composer again for a fresh captcha",
    "blocked_by_automod" to "Blocked by automod: the content violates 6chan's rules",
    "r9k_duplicate" to "Duplicate content - that exact post has already been made on this board",
    "blocked_by_plugin" to "Blocked by a board plugin (wordfilter)",
    "thread_locked" to "This thread is locked - no new replies",
    "banned" to "You are banned from posting",
    "rate_limited" to "Rate limited - wait a moment and try again",
    "body_required" to "The server requires a comment body",
    "name_spoof" to "That name imitates a tripcode ID - pick another",
    "invalid_poll" to "Polls need 2-10 non-empty options",
    "thread_not_found" to "Thread not found",
    "board_not_found" to "Board not found",
    "poll_closed" to "This poll has closed",
    "upload_error" to "Upload rejected by the server",
    "board_required" to "The server is missing the board on this request",
)

private val lenientJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }

/** Extracts {error, detail} from a JSON error body and phrases it. */
private fun apiErrorMessage(exception: HttpException): String {
    val body = runCatching { exception.response()?.errorBody()?.string() }.getOrNull()
    if (!body.isNullOrBlank()) {
        val pair = runCatching {
            val obj = lenientJson.parseToJsonElement(body) as? kotlinx.serialization.json.JsonObject
            val code = obj?.get("error")?.jsonPrimitive?.contentOrNull
            val detail = obj?.get("detail")?.jsonPrimitive?.contentOrNull
            code to detail
        }.getOrNull()
        if (pair != null) {
            val (code, detail) = pair
            val phrase = API_ERROR_MESSAGES[code] ?: code ?: "Server error (HTTP ${exception.code()})"
            return if (detail.isNullOrBlank()) phrase else "$phrase - $detail"
        }
    }
    return "Server error (HTTP ${exception.code()})"
}
