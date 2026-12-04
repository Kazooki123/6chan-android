package com.sixchan.client.data.api

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.sixchan.client.data.settings.SettingsStore
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** A captcha challenge ready to be shown in the composer. */
data class CaptchaChallenge(
    val token: String,
    val image: ImageBitmap,
)

/**
 * Fetches captcha challenges for the write gauntlet.
 *
 * The API is anon-first: every POST (threads, replies, votes) needs
 * `captcha_token` + `captcha_answer` from GET /api/v1/captcha/new, and the
 * session cookie set by that call must travel with the write - the shared
 * OkHttp cookie jar handles the cookie part. In demo mode this returns null
 * because the built-in dataset does not run the gauntlet.
 */
@Singleton
class CaptchaProvider @Inject constructor(
    private val apiClient: ApiClientHolder,
    private val settings: SettingsStore,
) {

    /** New challenge, or null in demo mode / when the server is unreachable. */
    suspend fun newChallenge(): CaptchaChallenge? {
        if (settings.demoMode.first()) return null
        return runCatching {
            val response = apiClient.api(settings.baseUrl.first()).newCaptcha()
            val base64 = response.image.substringAfter("base64,", missingDelimiterValue = "")
            if (response.token.isBlank() || base64.isBlank()) return null
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            CaptchaChallenge(token = response.token, image = bitmap.asImageBitmap())
        }.getOrNull()
    }
}
