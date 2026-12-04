package com.sixchan.client.di

import com.sixchan.client.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Minimal session cookie jar: keeps cookies per host in memory for the
 * lifetime of the process. The v1 write gauntlet needs exactly this - the
 * captcha session cookie set by GET /api/v1/captcha/new must ride along on
 * the POST that verifies it.
 */
private class SessionCookieJar : CookieJar {
    private val store = LinkedHashMap<String, MutableMap<String, Cookie>>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val host = store.getOrPut(url.host) { mutableMapOf() }
        cookies.forEach { host[it.name] = it }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        store[url.host].orEmpty().values.filter { it.matches(url) }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * Lenient JSON: the models carry defaults for every optional field and
     * unknown keys from the server are ignored, which keeps the client
     * resilient to small API changes.
     */
    @OptIn(ExperimentalSerializationApi::class)
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        // Writes need the captcha session cookie (GET /api/v1/captcha/new
        // sets it; the POST verifies it), so keep a cookie jar.
        .cookieJar(SessionCookieJar())
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
                )
            }
        }
        .build()
}
