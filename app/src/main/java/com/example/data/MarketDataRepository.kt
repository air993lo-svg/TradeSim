package com.example.data

import android.content.Context
import com.example.model.AssetCategory
import com.example.model.AssetQuote
import com.example.model.CandleStick
import com.example.model.ChangeFilter
import com.example.model.ChartTimeframe
import com.example.model.DataStatus
import com.example.model.DirectorySyncInfo
import com.example.model.MarketAsset
import com.example.model.MarketSortOption
import com.example.model.NasdaqFallbackSeed
import com.example.model.NasdaqMarketTier
import com.example.model.QuoteErrorType
import com.example.model.QuoteFetchFailure
import com.example.model.QuoteFetchResult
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

class MarketDataRepository(
    context: Context? = null
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(7, TimeUnit.SECONDS)
        .build()

    private val directoryProvider = NasdaqDirectoryProvider(context?.applicationContext, httpClient)

    // Extensible provider registry: add FinnhubProvider / PolygonProvider / Nasdaq Data Link here when licensed keys are provided
    private val providers: List<MarketDataProvider> = listOf(
        YahooFinanceProvider(httpClient)
    )

    private val _assets = MutableStateFlow<List<MarketAsset>>(NasdaqFallbackSeed.assets)
    val assets: StateFlow<List<MarketAsset>> = _assets.asStateFlow()

    private var assetIndex: Map<String, MarketAsset> =
        NasdaqFallbackSeed.assets.associateBy { it.symbol.uppercase() }

    private val _directoryInfo = MutableStateFlow(
        DirectorySyncInfo(
            totalCount = NasdaqFallbackSeed.assets.size,
            stockCount = NasdaqFallbackSeed.assets.count { !it.isEtf },
            etfCount = NasdaqFallbackSeed.assets.count { it.isEtf },
            sourceLabel = "Fallback Seed (Offline)",
            isLiveDirectory = false
        )
    )
    val directoryInfo: StateFlow<DirectorySyncInfo> = _directoryInfo.asStateFlow()

    private val _isSyncingDirectory = MutableStateFlow(false)
    val isSyncingDirectory: StateFlow<Boolean> = _isSyncingDirectory.asStateFlow()

    private val _quotes = MutableStateFlow<Map<String, AssetQuote>>(emptyMap())
    val quotes: StateFlow<Map<String, AssetQuote>> = _quotes.asStateFlow()

    private val _quoteErrors = MutableStateFlow<Map<String, QuoteFetchFailure>>(emptyMap())
    val quoteErrors: StateFlow<Map<String, QuoteFetchFailure>> = _quoteErrors.asStateFlow()

    private val _rateLimitCooldownUntilMillis = MutableStateFlow(0L)
    val rateLimitCooldownUntilMillis: StateFlow<Long> = _rateLimitCooldownUntilMillis.asStateFlow()

    private val _lastGlobalSyncMillis = MutableStateFlow(0L)
    val lastGlobalSyncMillis: StateFlow<Long> = _lastGlobalSyncMillis.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val candleCache = mutableMapOf<String, Pair<Long, List<CandleStick>>>()

    fun findBySymbol(symbol: String): MarketAsset? =
        assetIndex[symbol.trim().uppercase()]

    fun isDirectoryStale(): Boolean {
        val info = _directoryInfo.value
        if (!info.isLiveDirectory) return true
        return (System.currentTimeMillis() - info.lastSyncedMillis) > DIRECTORY_TTL_MS
    }

    suspend fun initializeDirectory(forceNetworkSync: Boolean = false) {
        if (_isSyncingDirectory.value) return
        _isSyncingDirectory.value = true
        try {
            val cached = directoryProvider.loadCachedOrFallback()
            applyDirectory(cached.assets, cached.info)

            val ageMillis = System.currentTimeMillis() - cached.info.lastSyncedMillis
            val needsSync = forceNetworkSync || !cached.info.isLiveDirectory || ageMillis > DIRECTORY_TTL_MS
            if (needsSync) {
                val previousSymbols = cached.assets.map { it.symbol }.toSet()
                val attempt = directoryProvider.syncFromNasdaqTrader(previousSymbols)
                if (attempt.outcome != null) {
                    applyDirectory(attempt.outcome.assets, attempt.outcome.info)
                } else {
                    _directoryInfo.value = _directoryInfo.value.copy(
                        lastErrorMessage = attempt.errorMessage ?: "Unable to reach nasdaqtrader.com"
                    )
                }
            }
        } finally {
            _isSyncingDirectory.value = false
        }
    }

    private fun applyDirectory(list: List<MarketAsset>, info: DirectorySyncInfo) {
        _assets.value = list
        assetIndex = list.associateBy { it.symbol.uppercase() }
        _directoryInfo.value = info
    }

    fun queryAssets(
        query: String,
        category: AssetCategory?,
        marketTier: NasdaqMarketTier?,
        changeFilter: ChangeFilter,
        minPrice: Double?,
        maxPrice: Double?,
        sortOption: MarketSortOption,
        quotesMap: Map<String, AssetQuote>
    ): List<MarketAsset> {
        val trimmed = query.trim().uppercase()

        val filtered = _assets.value.filter { asset ->
            if (category != null && asset.category != category) return@filter false
            if (marketTier != null && asset.marketTier != marketTier) return@filter false
            if (trimmed.isNotEmpty()) {
                val symMatch = asset.symbol.contains(trimmed, ignoreCase = true)
                val nameMatch = asset.name.contains(trimmed, ignoreCase = true)
                if (!symMatch && !nameMatch) return@filter false
            }
            val quote = quotesMap[asset.symbol]
            if (minPrice != null && (quote == null || quote.price < minPrice)) return@filter false
            if (maxPrice != null && (quote == null || quote.price > maxPrice)) return@filter false
            when (changeFilter) {
                ChangeFilter.ALL -> true
                ChangeFilter.GAINERS -> quote != null && quote.changePercent > 0.0
                ChangeFilter.LOSERS -> quote != null && quote.changePercent < 0.0
            }
        }

        if (trimmed.isNotEmpty() && sortOption == MarketSortOption.TICKER_ASC) {
            return filtered.sortedWith(
                compareBy<MarketAsset> {
                    when {
                        it.symbol.equals(trimmed, ignoreCase = true) -> 0
                        it.symbol.startsWith(trimmed, ignoreCase = true) -> 1
                        it.symbol.contains(trimmed, ignoreCase = true) -> 2
                        else -> 3
                    }
                }.thenBy { it.symbol }
            )
        }

        return when (sortOption) {
            MarketSortOption.TICKER_ASC -> filtered.sortedBy { it.symbol }
            MarketSortOption.TICKER_DESC -> filtered.sortedByDescending { it.symbol }
            MarketSortOption.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
            MarketSortOption.PRICE_DESC -> filtered.sortedByDescending { quotesMap[it.symbol]?.price ?: -1.0 }
            MarketSortOption.PRICE_ASC -> filtered.sortedBy { quotesMap[it.symbol]?.price ?: Double.MAX_VALUE }
            MarketSortOption.CHANGE_DESC -> filtered.sortedByDescending { quotesMap[it.symbol]?.changePercent ?: -9999.0 }
            MarketSortOption.CHANGE_ASC -> filtered.sortedBy { quotesMap[it.symbol]?.changePercent ?: 9999.0 }
        }
    }

    /**
     * Fetches quotes ONLY for the requested set of visible/active symbols (pagination-safe).
     * Never invents or generates fake prices when a provider fails; records typed QuoteFetchFailure instead.
     */
    suspend fun refreshQuotes(targetSymbols: Collection<String>): Map<String, AssetQuote> =
        coroutineScope {
            val cleanSymbols = targetSymbols.map { it.trim().uppercase() }.distinct().take(40)
            if (cleanSymbols.isEmpty()) return@coroutineScope _quotes.value
            val now = System.currentTimeMillis()
            if (now < _rateLimitCooldownUntilMillis.value) {
                return@coroutineScope _quotes.value
            }

            _isRefreshing.value = true
            try {
                val semaphore = Semaphore(permits = 6)
                val updatedEntries = cleanSymbols.mapNotNull { sym ->
                    val asset = assetIndex[sym] ?: return@mapNotNull null
                    async {
                        semaphore.withPermit {
                            val provider = providers.firstOrNull { it.supports(asset) }
                            val result = provider?.fetchQuoteResult(asset)
                                ?: QuoteFetchResult.Failure(
                                    QuoteFetchFailure(
                                        symbol = asset.symbol,
                                        errorType = QuoteErrorType.UNSUPPORTED_SYMBOL,
                                        message = "No market data provider supports ${asset.symbol}."
                                    )
                                )
                            asset.symbol to result
                        }
                    }
                }.awaitAll()

                val currentMap = _quotes.value.toMutableMap()
                val errorMap = _quoteErrors.value.toMutableMap()
                var anyFresh = false
                var hitRateLimit = false

                for ((symbol, result) in updatedEntries) {
                    when (result) {
                        is QuoteFetchResult.Success -> {
                            val fetched = result.quote
                            val existingSpark = currentMap[symbol]?.sparkline.orEmpty()
                            currentMap[symbol] = if (fetched.sparkline.isEmpty() && existingSpark.isNotEmpty()) {
                                fetched.copy(sparkline = existingSpark)
                            } else {
                                fetched
                            }
                            errorMap.remove(symbol)
                            anyFresh = true
                        }
                        is QuoteFetchResult.Failure -> {
                            errorMap[symbol] = result.failure
                            if (result.failure.errorType == QuoteErrorType.RATE_LIMITED) {
                                hitRateLimit = true
                            }
                            val prev = currentMap[symbol]
                            if (prev != null && (prev.dataStatus == DataStatus.LIVE || prev.dataStatus == DataStatus.DELAYED)) {
                                currentMap[symbol] = prev.copy(dataStatus = DataStatus.CACHED)
                            }
                        }
                    }
                }

                if (hitRateLimit) {
                    _rateLimitCooldownUntilMillis.value = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                } else if (anyFresh) {
                    _rateLimitCooldownUntilMillis.value = 0L
                }

                _quotes.value = currentMap
                _quoteErrors.value = errorMap
                if (anyFresh) _lastGlobalSyncMillis.value = System.currentTimeMillis()
                currentMap
            } finally {
                _isRefreshing.value = false
            }
        }

    suspend fun refreshSingleQuote(symbol: String): AssetQuote? {
        val asset = findBySymbol(symbol) ?: return null
        val provider = providers.firstOrNull { it.supports(asset) } ?: return null
        val currentMap = _quotes.value.toMutableMap()
        val errorMap = _quoteErrors.value.toMutableMap()

        when (val result = provider.fetchQuoteResult(asset)) {
            is QuoteFetchResult.Success -> {
                val fetched = result.quote
                val prevSpark = currentMap[asset.symbol]?.sparkline.orEmpty()
                val merged = if (fetched.sparkline.isEmpty() && prevSpark.isNotEmpty()) {
                    fetched.copy(sparkline = prevSpark)
                } else {
                    fetched
                }
                currentMap[asset.symbol] = merged
                errorMap.remove(asset.symbol)
                _quotes.value = currentMap
                _quoteErrors.value = errorMap
                _rateLimitCooldownUntilMillis.value = 0L
                _lastGlobalSyncMillis.value = System.currentTimeMillis()
                return merged
            }
            is QuoteFetchResult.Failure -> {
                errorMap[asset.symbol] = result.failure
                _quoteErrors.value = errorMap
                if (result.failure.errorType == QuoteErrorType.RATE_LIMITED) {
                    _rateLimitCooldownUntilMillis.value = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                }
                return currentMap[asset.symbol]
            }
        }
    }

    data class CandleResult(
        val candles: List<CandleStick>,
        val providerName: String,
        val isUnavailable: Boolean
    )

    suspend fun loadCandles(
        asset: MarketAsset,
        timeframe: ChartTimeframe,
        forceRefresh: Boolean = false
    ): CandleResult {
        val cacheKey = "${asset.symbol}_${timeframe.name}"
        val now = System.currentTimeMillis()
        val cached = candleCache[cacheKey]
        if (!forceRefresh && cached != null && now - cached.first < 25_000L) {
            return CandleResult(cached.second, "Yahoo Finance (Delayed)", isUnavailable = false)
        }

        val provider = providers.firstOrNull { it.supports(asset) }
        val fetched = provider?.fetchCandles(asset, timeframe).orEmpty()
        if (fetched.isNotEmpty()) {
            candleCache[cacheKey] = now to fetched
            val closes = fetched.map { it.close }.takeLast(24)
            val currentMap = _quotes.value.toMutableMap()
            currentMap[asset.symbol]?.let { q ->
                currentMap[asset.symbol] = q.copy(sparkline = closes)
                _quotes.value = currentMap
            }
            return CandleResult(
                candles = fetched,
                providerName = "Yahoo Finance (Delayed)",
                isUnavailable = false
            )
        }

        if (cached != null && cached.second.isNotEmpty()) {
            return CandleResult(
                candles = cached.second,
                providerName = "Cached Chart Data",
                isUnavailable = false
            )
        }

        // Honest empty state — NEVER invent fake candlesticks or prices
        return CandleResult(
            candles = emptyList(),
            providerName = "Historical data unavailable",
            isUnavailable = true
        )
    }

    fun getProviderSummary(): List<Pair<String, String>> = listOf(
        "Nasdaq Trader Symbol Directory" to "Official listing feed (nasdaqlisted.txt) for Nasdaq Stocks & ETFs with 12h auto-refresh & offline cache",
        "Yahoo Finance Chart v8" to "Quotes & 1m–1M OHLCV history (strictly tagged DELAYED, 429 rate-limit backoff, explicit errors)",
        "TradingView Embed Widget" to "Optional interactive NASDAQ chart overlay on Asset Detail",
        "Elbstream Logo API" to "Stock & ETF brand logos cached locally on device (Logos provided by Elbstream — elbstream.com)",
        "Licensed Data Extensions" to "Ready for Finnhub / Polygon / Nasdaq Data Link API keys in future builds"
    )

    companion object {
        private const val DIRECTORY_TTL_MS = 12L * 60L * 60L * 1000L // 12 hours
        private const val RATE_LIMIT_COOLDOWN_MS = 45_000L // 45s cooldown after HTTP 429
    }
}
