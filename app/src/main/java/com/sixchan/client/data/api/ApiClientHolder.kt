package com.sixchan.client.data.api

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds and caches [SixChanApi] instances per base URL.
 *
 * The API base URL is user-editable at runtime (Settings screen), so a plain
 * Hilt provider would not be enough: instances are cached per URL and a
 * changed setting transparently produces a new client on the next call.
 */
@Singleton
class ApiClientHolder @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {

    private val cache = ConcurrentHashMap<String, SixChanApi>()

    fun api(baseUrl: String): SixChanApi = cache.getOrPut(baseUrl) {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SixChanApi::class.java)
    }
}
