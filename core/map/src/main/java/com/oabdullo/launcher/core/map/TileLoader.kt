package com.oabdullo.launcher.core.map

import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** One slippy-map tile. [x] may be outside 0 until 2^z (the map wraps); [fetchX] is the real column. */
data class TileKey(val z: Int, val x: Int, val y: Int) {
    val fetchX: Int get() = Math.floorMod(x, 1 shl z)
}

/**
 * Loads map tiles from the connected-services backend
 * (`<baseUrl>/tiles/<style>/<z>/<x>/<y>.png`, which caches them on disk) and
 * keeps recently drawn tiles decoded in memory, shared process-wide.
 */
class TileLoader(baseUrl: String) {
    private val base = baseUrl.trimEnd('/')

    fun cached(style: String, key: TileKey): ImageBitmap? = memory.get(id(style, key))

    suspend fun load(style: String, key: TileKey): ImageBitmap? {
        cached(style, key)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url("$base/tiles/$style/${key.z}/${key.fetchX}/${key.y}.png").build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val bytes = resp.body?.bytes() ?: return@withContext null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        ?.also { memory.put(id(style, key), it) }
                }
            } catch (t: Throwable) {
                Log.d("TileLoader", "tile $key: ${t.message}")
                null
            }
        }
    }

    private fun id(style: String, k: TileKey) = "$style/${k.z}/${k.fetchX}/${k.y}"

    private companion object {
        /** ~120 decoded 256px tiles is about 30 MB. */
        val memory = LruCache<String, ImageBitmap>(120)
        val http: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }
}
