package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.DirectorySyncInfo
import com.example.model.MarketAsset
import com.example.model.NasdaqFallbackSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

class NasdaqDirectoryProvider(
    private val context: Context?,
    private val client: OkHttpClient
) {
    private val cacheFile: File? = context?.filesDir?.let { File(it, CACHE_FILE_NAME) }
    private val metaFile: File? = context?.filesDir?.let { File(it, META_FILE_NAME) }

    data class SyncOutcome(
        val assets: List<MarketAsset>,
        val info: DirectorySyncInfo
    )

    data class NetworkSyncAttempt(
        val outcome: SyncOutcome?,
        val errorMessage: String? = null
    )

    suspend fun loadCachedOrFallback(): SyncOutcome = withContext(Dispatchers.IO) {
        val cachedText = try {
            cacheFile?.takeIf { it.exists() && it.length() > 100L }?.readText()
        } catch (_: Exception) {
            null
        }

        if (!cachedText.isNullOrBlank()) {
            val parsed = NasdaqDirectoryParser.parse(cachedText)
            if (parsed.assets.isNotEmpty()) {
                val meta = readMeta()
                return@withContext SyncOutcome(
                    assets = parsed.assets,
                    info = DirectorySyncInfo(
                        totalCount = parsed.assets.size,
                        stockCount = parsed.assets.count { !it.isEtf },
                        etfCount = parsed.assets.count { it.isEtf },
                        newListingsCount = meta.optInt("newCount", 0),
                        delistedCount = meta.optInt("delistedCount", 0),
                        fileCreationTime = parsed.fileCreationTime.ifBlank { meta.optString("fileCreationTime") },
                        lastSyncedMillis = meta.optLong("lastSyncedMillis", 0L),
                        sourceLabel = "Nasdaq Trader Directory (Cached)",
                        isLiveDirectory = true,
                        lastErrorMessage = null
                    )
                )
            }
        }

        val seed = NasdaqFallbackSeed.assets
        SyncOutcome(
            assets = seed,
            info = DirectorySyncInfo(
                totalCount = seed.size,
                stockCount = seed.count { !it.isEtf },
                etfCount = seed.count { it.isEtf },
                newListingsCount = 0,
                delistedCount = 0,
                fileCreationTime = "",
                lastSyncedMillis = 0L,
                sourceLabel = "Fallback Seed (Offline)",
                isLiveDirectory = false,
                lastErrorMessage = null
            )
        )
    }

    suspend fun syncFromNasdaqTrader(previousSymbols: Set<String>): NetworkSyncAttempt =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(NASDAQ_DIRECTORY_URL)
                    .header("User-Agent", "TradeSim-Android/2.0 (Educational Simulator)")
                    .header("Accept", "text/plain,*/*")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = "Nasdaq Trader returned HTTP ${response.code}"
                        Log.w(TAG, err)
                        return@withContext NetworkSyncAttempt(null, err)
                    }
                    val body = response.body?.string()
                    if (body.isNullOrBlank()) {
                        return@withContext NetworkSyncAttempt(null, "Nasdaq Trader returned an empty response")
                    }
                    val parsed = NasdaqDirectoryParser.parse(body)
                    if (parsed.assets.size < 100) {
                        val err = "Unexpected Nasdaq payload size (${parsed.assets.size} rows)"
                        Log.w(TAG, err)
                        return@withContext NetworkSyncAttempt(null, err)
                    }

                    val newSymbols = parsed.assets.map { it.symbol }.toSet()
                    val addedCount = if (previousSymbols.size > 100) (newSymbols - previousSymbols).size else 0
                    val removedCount = if (previousSymbols.size > 100) (previousSymbols - newSymbols).size else 0
                    val now = System.currentTimeMillis()

                    // Persist locally for instant cold start & offline resilience
                    try {
                        cacheFile?.writeText(body)
                        val metaJson = JSONObject().apply {
                            put("lastSyncedMillis", now)
                            put("newCount", addedCount)
                            put("delistedCount", removedCount)
                            put("fileCreationTime", parsed.fileCreationTime)
                        }
                        metaFile?.writeText(metaJson.toString())
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed writing Nasdaq directory cache: ${e.message}")
                    }

                    NetworkSyncAttempt(
                        outcome = SyncOutcome(
                            assets = parsed.assets,
                            info = DirectorySyncInfo(
                                totalCount = parsed.assets.size,
                                stockCount = parsed.assets.count { !it.isEtf },
                                etfCount = parsed.assets.count { it.isEtf },
                                newListingsCount = addedCount,
                                delistedCount = removedCount,
                                fileCreationTime = parsed.fileCreationTime,
                                lastSyncedMillis = now,
                                sourceLabel = "Nasdaq Trader Symbol Directory",
                                isLiveDirectory = true,
                                lastErrorMessage = null
                            )
                        )
                    )
                }
            } catch (e: Exception) {
                val err = e.localizedMessage?.take(120) ?: "Unable to reach nasdaqtrader.com"
                Log.w(TAG, "Failed syncing Nasdaq directory: $err")
                NetworkSyncAttempt(null, err)
            }
        }

    private fun readMeta(): JSONObject = try {
        metaFile?.takeIf { it.exists() }?.readText()?.let { JSONObject(it) } ?: JSONObject()
    } catch (_: Exception) {
        JSONObject()
    }

    companion object {
        const val NASDAQ_DIRECTORY_URL = "https://www.nasdaqtrader.com/dynamic/SymDir/nasdaqlisted.txt"
        private const val CACHE_FILE_NAME = "nasdaqlisted_cache.txt"
        private const val META_FILE_NAME = "nasdaqlisted_meta.json"
        private const val TAG = "NasdaqDirectory"
    }
}
