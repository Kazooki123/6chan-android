package com.sixchan.client.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * Copies a content [Uri] (e.g. from the photo picker) into a cache file that
 * the uploader can stream to the server. Returns null when nothing could be
 * read from the resolver.
 */
fun Context.copyUriToCache(uri: Uri): File? = runCatching {
    val name = queryDisplayName(uri)?.replace('/', '_') ?: "attachment.jpg"
    val file = File(cacheDir, "upload_${System.currentTimeMillis()}_$name")
    contentResolver.openInputStream(uri)?.use { input ->
        file.outputStream().use { output -> input.copyTo(output) }
    } ?: return null
    if (file.length() == 0L) null else file
}.getOrNull()

private fun Context.queryDisplayName(uri: Uri): String? = runCatching {
    contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
}.getOrNull()
