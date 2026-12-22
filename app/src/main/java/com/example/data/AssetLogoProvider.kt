package com.example.data

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.OkHttpClient
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Resolves official stock & ETF logo URLs from the Elbstream Logo API
 * (https://elbstream.com/logos) — free tier requires visible attribution.
 *
 * Strictly validates ticker symbols so malformed inputs never trigger incorrect
 * lookups and immediately render the local first-letter fallback badge.
 */
object AssetLogoProvider {

    const val ATTRIBUTION_LABEL = "Logos provided by Elbstream"
    const val ATTRIBUTION_URL = "https://elbstream.com"
    private const val BASE_URL = "https://api.elbstream.com/logos/symbol/"
    private const val DISK_CACHE_DIR_NAME = "asset_logos_cache"
    private const val DISK_CACHE_MAX_BYTES = 40L * 1024L * 1024L // 40 MB
    private const val MEMORY_CACHE_PERCENT = 0.20
    private val VALID_SYMBOL_REGEX = Regex("^[A-Z0-9.-]{1,10}$")

    @Volatile
    private var cachedImageLoader: ImageLoader? = null

    /**
     * Normalizes a ticker symbol for logo lookup.
     * Returns null if blank or not a valid NASDAQ ticker shape.
     */
    fun normalizeSymbol(rawSymbol: String): String? {
        val clean = rawSymbol.trim().uppercase(Locale.US)
        if (clean.isEmpty() || !VALID_SYMBOL_REGEX.matches(clean)) return null
        return clean
    }

    /**
     * Builds the Elbstream PNG logo URL for a validated ticker symbol,
     * or null if the symbol is invalid.
     */
    fun buildLogoUrl(rawSymbol: String, sizePx: Int = 128): String? {
        val symbol = normalizeSymbol(rawSymbol) ?: return null
        val clampedSize = sizePx.coerceIn(64, 512)
        val encoded = URLEncoder.encode(symbol, StandardCharsets.UTF_8.name())
        return "$BASE_URL$encoded?format=png&size=$clampedSize"
    }

    /**
     * Returns the single uppercase fallback initial shown when a logo
     * cannot be loaded or while offline.
     */
    fun fallbackInitial(rawSymbol: String): String {
        val first = rawSymbol.trim().firstOrNull { it.isLetterOrDigit() }
        return first?.uppercase(Locale.US) ?: "?"
    }

    /**
     * Shared Coil ImageLoader with aggressive local disk and memory caching
     * so logos persist locally across scrolling, restarts, and offline views.
     */
    fun getOrCreateImageLoader(context: Context): ImageLoader {
        return cachedImageLoader ?: synchronized(this) {
            cachedImageLoader ?: buildImageLoader(context.applicationContext).also {
                cachedImageLoader = it
            }
        }
    }

    private fun buildImageLoader(appContext: Context): ImageLoader {
        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "TradeSim-Android/1.0")
                    .header("Accept", "image/png,image/webp,image/*;q=0.8")
                    .build()
                chain.proceed(request)
            }
            .build()

        return ImageLoader.Builder(appContext)
            .okHttpClient(okHttpClient)
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(MEMORY_CACHE_PERCENT)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, DISK_CACHE_DIR_NAME))
                    .maxSizeBytes(DISK_CACHE_MAX_BYTES)
                    .build()
            }
            // Cache resolved logos locally regardless of short server max-age headers
            // to minimize network usage and keep logos visible offline.
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }
}
