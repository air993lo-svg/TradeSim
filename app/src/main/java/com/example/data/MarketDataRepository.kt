package com.example.data

import com.example.model.AssetCategory
import com.example.model.AssetQuote
import com.example.model.CandleStick
import com.example.model.ChartTimeframe
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.MarketCatalog
import com.example.model.MarketSessionStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class MarketDataRepository(
    val assets: List<MarketAsset> = MarketCatalog.defaultAssets
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()

    // Extensible provider registry: add FinnhubProvider / PolygonProvider / AlphaVantageProvider here
    private val providers: List<MarketDataProvider> = listOf(
        CryptoMarketProvider(httpClient),
        YahooFinanceProvider(httpClient)
    )

    private val _quotes = MutableStateFlow<Map<String, AssetQuote>>(buildInitialReferenceQuotes())
    val quotes: StateFlow<Map<String, AssetQuote>> = _quotes.asStateFlow()

    private val _lastGlobalSyncMillis = MutableStateFlow(0L)
    val lastGlobalSyncMillis: StateFlow<Long> = _lastGlobalSyncMillis.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val candleCache = mutableMapOf<String, Pair<Long, List<CandleStick>>>()

    private fun buildInitialReferenceQuotes(): Map<String, AssetQuote> {
        val now = System.currentTimeMillis()
        return assets.associate { asset ->
            val session = if (asset.category == AssetCategory.CRYPTO) {
                MarketSessionStatus.ALWAYS_OPEN
            } else {
                MarketSessionStatus.CLOSED
            }
            asset.symbol to AssetQuote(
                symbol = asset.symbol,
                price = asset.referencePrice,
                previousClose = asset.referencePrice,
                change = 0.0,
                changePercent = 0.0,
                dayHigh = asset.referencePrice,
                dayLow = asset.referencePrice,
                volume = 0.0,
                provider = "Catalog Reference",
                dataStatus = DataStatus.REFERENCE,
                marketSession = session,
                lastUpdatedMillis = now,
                sparkline = emptyList()
            )
        }
    }

    suspend fun refreshQuotes(targetSymbols: Collection<String>? = null): Map<String, AssetQuote> =
        coroutineScope {
            _isRefreshing.value = true
            try {
                val subset = if (targetSymbols == null) assets else assets.filter { it.symbol in targetSymbols }
                val semaphore = Semaphore(permits = 6)
                val updatedEntries = subset.map { asset ->
                    async {
                        semaphore.withPermit {
                            val provider = providers.firstOrNull { it.supports(asset) }
                            val fetched = provider?.fetchQuote(asset)
                            asset.symbol to fetched
                        }
                    }
                }.awaitAll()

                val currentMap = _quotes.value.toMutableMap()
                var anyFresh = false
                for ((symbol, fetched) in updatedEntries) {
                    if (fetched != null) {
                        val existingSpark = currentMap[symbol]?.sparkline.orEmpty()
                        currentMap[symbol] = if (fetched.sparkline.isEmpty() && existingSpark.isNotEmpty()) {
                            fetched.copy(sparkline = existingSpark)
                        } else {
                            fetched
                        }
                        anyFresh = true
                    } else {
                        val prev = currentMap[symbol]
                        if (prev != null && (prev.dataStatus == DataStatus.LIVE || prev.dataStatus == DataStatus.DELAYED)) {
                            currentMap[symbol] = prev.copy(dataStatus = DataStatus.CACHED)
                        }
                    }
                }
                _quotes.value = currentMap
                if (anyFresh) _lastGlobalSyncMillis.value = System.currentTimeMillis()
                currentMap
            } finally {
                _isRefreshing.value = false
            }
        }

    suspend fun refreshSingleQuote(symbol: String): AssetQuote? {
        val asset = assets.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) } ?: return null
        val provider = providers.firstOrNull { it.supports(asset) } ?: return null
        val fetched = provider.fetchQuote(asset)
        val currentMap = _quotes.value.toMutableMap()
        if (fetched != null) {
            val prevSpark = currentMap[asset.symbol]?.sparkline.orEmpty()
            val merged = if (fetched.sparkline.isEmpty() && prevSpark.isNotEmpty()) {
                fetched.copy(sparkline = prevSpark)
            } else {
                fetched
            }
            currentMap[asset.symbol] = merged
            _quotes.value = currentMap
            _lastGlobalSyncMillis.value = System.currentTimeMillis()
            return merged
        }
        return currentMap[asset.symbol]
    }

    data class CandleResult(
        val candles: List<CandleStick>,
        val providerName: String,
        val isOfflineFallback: Boolean
    )

    suspend fun loadCandles(
        asset: MarketAsset,
        timeframe: ChartTimeframe,
        forceRefresh: Boolean = false
    ): CandleResult {
        val cacheKey = "${asset.symbol}_${timeframe.name}"
        val now = System.currentTimeMillis()
        val cached = candleCache[cacheKey]
        if (!forceRefresh && cached != null && now - cached.first < 20_000L) {
            val providerLabel = _quotes.value[asset.symbol]?.provider
                ?: providers.firstOrNull { it.supports(asset) }?.providerName.orEmpty()
            return CandleResult(cached.second, providerLabel, isOfflineFallback = false)
        }

        val provider = providers.firstOrNull { it.supports(asset) }
        val fetched = provider?.fetchCandles(asset, timeframe).orEmpty()
        if (fetched.isNotEmpty()) {
            candleCache[cacheKey] = now to fetched
            // Update sparkline from daily/intraday closes if missing
            val closes = fetched.map { it.close }.takeLast(24)
            val currentMap = _quotes.value.toMutableMap()
            currentMap[asset.symbol]?.let { q ->
                currentMap[asset.symbol] = q.copy(sparkline = closes)
                _quotes.value = currentMap
            }
            return CandleResult(
                candles = fetched,
                providerName = provider?.providerName ?: "Public Market Feed",
                isOfflineFallback = false
            )
        }

        if (cached != null && cached.second.isNotEmpty()) {
            return CandleResult(
                candles = cached.second,
                providerName = "Cached Chart Data",
                isOfflineFallback = true
            )
        }

        // Never masquerade synthetic bars as live data: clearly flagged isOfflineFallback = true
        val anchor = _quotes.value[asset.symbol]?.price?.takeIf { it > 0 } ?: asset.referencePrice
        return CandleResult(
            candles = buildOfflinePreviewCandles(asset.symbol, anchor, timeframe),
            providerName = "Offline Preview (No Live Feed)",
            isOfflineFallback = true
        )
    }

    private fun buildOfflinePreviewCandles(
        symbol: String,
        anchorPrice: Double,
        timeframe: ChartTimeframe
    ): List<CandleStick> {
        val count = 60
        val stepMillis = when (timeframe) {
            ChartTimeframe.M1 -> 60_000L
            ChartTimeframe.M5 -> 300_000L
            ChartTimeframe.M15 -> 900_000L
            ChartTimeframe.M30 -> 1_800_000L
            ChartTimeframe.H1 -> 3_600_000L
            ChartTimeframe.H4 -> 14_400_000L
            ChartTimeframe.D1 -> 86_400_000L
            ChartTimeframe.W1 -> 604_800_000L
            ChartTimeframe.MN1 -> 2_592_000_000L
        }
        val seed = abs(symbol.hashCode() + timeframe.ordinal * 31)
        val now = System.currentTimeMillis()
        var price = anchorPrice * 0.98
        val list = ArrayList<CandleStick>(count)
        for (i in 0 until count) {
            val t = now - (count - 1 - i) * stepMillis
            val wave = sin((i + seed) * 0.35) * 0.008 + cos((i * 1.7 + seed) * 0.22) * 0.005
            val open = price
            val close = if (i == count - 1) anchorPrice else (open * (1.0 + wave)).coerceAtLeast(0.01)
            val spread = maxOf(abs(close - open), open * 0.004)
            val high = maxOf(open, close) + spread * 0.45
            val low = (minOf(open, close) - spread * 0.45).coerceAtLeast(0.01)
            list.add(CandleStick(t, open, high, low, close, 1_000.0 + (i % 7) * 250.0))
            price = close
        }
        return list
    }

    fun getProviderSummary(): List<Pair<String, String>> = listOf(
        "Yahoo Finance v8" to "Stocks, ETFs, Bonds & Indices (Exchange-reported, delayed)",
        "Binance Public API" to "Crypto spot prices & 1m–1M OHLCV candles (Live feed)",
        "Coinbase Exchange" to "Crypto failover spot ticker & candles",
        "CoinGecko Simple API" to "Secondary crypto quote failover",
        "TradingView Embed Widget" to "Optional interactive web chart on Asset Detail"
    )
}
