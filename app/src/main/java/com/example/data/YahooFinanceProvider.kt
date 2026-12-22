package com.example.data

import android.util.Log
import com.example.model.AssetQuote
import com.example.model.CandleStick
import com.example.model.ChartTimeframe
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.QuoteErrorType
import com.example.model.QuoteFetchFailure
import com.example.model.QuoteFetchResult
import com.example.util.NasdaqMarketClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * Public Yahoo Finance chart v8 quote & historical candle provider for Nasdaq securities.
 * NOTE: Yahoo Finance public REST endpoints are NOT guaranteed real-time.
 * All quotes from this provider are strictly tagged DataStatus.DELAYED.
 * Failures are classified explicitly (rate limit 429, unsupported symbol, missing quote, network error)
 * and never replaced with fabricated prices.
 */
class YahooFinanceProvider(
    private val client: OkHttpClient
) : MarketDataProvider {

    override val providerName: String = "Yahoo Finance"

    override fun supports(asset: MarketAsset): Boolean =
        asset.exchange.equals("NASDAQ", ignoreCase = true)

    override suspend fun fetchQuote(asset: MarketAsset): AssetQuote? =
        (fetchQuoteResult(asset) as? QuoteFetchResult.Success)?.quote

    override suspend fun fetchQuoteResult(asset: MarketAsset): QuoteFetchResult =
        withContext(Dispatchers.IO) {
            if (!supports(asset)) {
                return@withContext QuoteFetchResult.Failure(
                    QuoteFetchFailure(
                        symbol = asset.symbol,
                        errorType = QuoteErrorType.UNSUPPORTED_SYMBOL,
                        message = "${asset.symbol} is not a Nasdaq-listed security supported by this feed."
                    )
                )
            }
            try {
                val encodedSymbol = URLEncoder.encode(asset.yahooSymbol, "UTF-8")
                val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encodedSymbol?interval=5m&range=1d&includePrePost=true"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Android; Mobile; TradeSim/2.0)")
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    val code = response.code
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val failure = classifyHttpFailure(asset.symbol, code, body)
                        Log.w(TAG, "Yahoo quote failed for ${asset.symbol}: HTTP $code (${failure.errorType})")
                        return@withContext QuoteFetchResult.Failure(failure)
                    }
                    parseQuoteResult(asset, body)
                }
            } catch (e: IOException) {
                Log.w(TAG, "Yahoo network error for ${asset.symbol}: ${e.message}")
                QuoteFetchResult.Failure(
                    QuoteFetchFailure(
                        symbol = asset.symbol,
                        errorType = QuoteErrorType.NETWORK_ERROR,
                        message = "Network error fetching ${asset.symbol}: ${e.localizedMessage ?: "connection failed"}"
                    )
                )
            } catch (e: Exception) {
                Log.w(TAG, "Yahoo parse/unexpected error for ${asset.symbol}: ${e.message}")
                QuoteFetchResult.Failure(
                    QuoteFetchFailure(
                        symbol = asset.symbol,
                        errorType = QuoteErrorType.PARSE_ERROR,
                        message = "Could not parse quote for ${asset.symbol}."
                    )
                )
            }
        }

    override suspend fun fetchCandles(
        asset: MarketAsset,
        timeframe: ChartTimeframe
    ): List<CandleStick> = withContext(Dispatchers.IO) {
        try {
            val encodedSymbol = URLEncoder.encode(asset.yahooSymbol, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encodedSymbol" +
                "?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}&includePrePost=false"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android; Mobile; TradeSim/2.0)")
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string() ?: return@withContext emptyList()
                val raw = parseCandlesResponse(body)
                if (timeframe.aggregateTo4h) aggregateCandles(raw, bucketMillis = 4L * 60L * 60L * 1000L)
                else raw
            }
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo candles failed for ${asset.symbol} (${timeframe.label}): ${e.message}")
            emptyList()
        }
    }

    internal fun classifyHttpFailure(symbol: String, httpCode: Int, body: String): QuoteFetchFailure {
        return when (httpCode) {
            429 -> QuoteFetchFailure(
                symbol = symbol,
                errorType = QuoteErrorType.RATE_LIMITED,
                message = "Yahoo Finance rate limit (HTTP 429). Cooling down before retrying.",
                httpCode = 429
            )
            404 -> QuoteFetchFailure(
                symbol = symbol,
                errorType = QuoteErrorType.UNSUPPORTED_SYMBOL,
                message = "$symbol was not found on Yahoo Finance (may be newly listed, halted, or warrant/unit class).",
                httpCode = 404
            )
            else -> {
                val apiError = try {
                    JSONObject(body).optJSONObject("chart")?.optJSONObject("error")?.optString("description")
                } catch (_: Exception) {
                    null
                }
                QuoteFetchFailure(
                    symbol = symbol,
                    errorType = QuoteErrorType.HTTP_ERROR,
                    message = apiError?.takeIf { it.isNotBlank() } ?: "Yahoo Finance HTTP $httpCode for $symbol.",
                    httpCode = httpCode
                )
            }
        }
    }

    internal fun parseQuoteResult(asset: MarketAsset, jsonStr: String): QuoteFetchResult {
        val root = JSONObject(jsonStr)
        val chart = root.optJSONObject("chart")
        val errorObj = chart?.optJSONObject("error")
        if (errorObj != null) {
            val code = errorObj.optString("code")
            val desc = errorObj.optString("description").ifBlank { "No quote available for ${asset.symbol}." }
            val type = if (code.contains("Not Found", ignoreCase = true) || desc.contains("delisted", ignoreCase = true)) {
                QuoteErrorType.UNSUPPORTED_SYMBOL
            } else {
                QuoteErrorType.NO_DATA
            }
            return QuoteFetchResult.Failure(
                QuoteFetchFailure(symbol = asset.symbol, errorType = type, message = desc)
            )
        }

        val result = chart?.optJSONArray("result")?.optJSONObject(0)
            ?: return QuoteFetchResult.Failure(
                QuoteFetchFailure(
                    symbol = asset.symbol,
                    errorType = QuoteErrorType.NO_DATA,
                    message = "Yahoo Finance returned no quote data for ${asset.symbol}."
                )
            )
        val meta = result.optJSONObject("meta")
            ?: return QuoteFetchResult.Failure(
                QuoteFetchFailure(
                    symbol = asset.symbol,
                    errorType = QuoteErrorType.NO_DATA,
                    message = "Missing price metadata for ${asset.symbol}."
                )
            )

        val price = meta.optDouble("regularMarketPrice", Double.NaN)
        if (!price.isFinite() || price <= 0.0) {
            return QuoteFetchResult.Failure(
                QuoteFetchFailure(
                    symbol = asset.symbol,
                    errorType = QuoteErrorType.NO_DATA,
                    message = "No active regular market price available for ${asset.symbol}."
                )
            )
        }

        val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
            .takeIf { it.isFinite() && it > 0.0 } ?: price
        val dayHigh = meta.optDouble("regularMarketDayHigh", price).takeIf { it.isFinite() && it > 0.0 } ?: price
        val dayLow = meta.optDouble("regularMarketDayLow", price).takeIf { it.isFinite() && it > 0.0 } ?: price
        val volume = meta.optDouble("regularMarketVolume", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val change = price - prevClose
        val changePercent = if (prevClose > 0.0) (change / prevClose) * 100.0 else 0.0
        val marketTimeSec = meta.optLong("regularMarketTime", System.currentTimeMillis() / 1000L)

        val session = NasdaqMarketClock.currentSession()
        val sparkline = extractCloses(result).takeLast(24)

        return QuoteFetchResult.Success(
            AssetQuote(
                symbol = asset.symbol,
                price = price,
                previousClose = prevClose,
                change = change,
                changePercent = changePercent,
                dayHigh = maxOf(dayHigh, price),
                dayLow = minOf(dayLow, price),
                volume = volume,
                provider = providerName,
                dataStatus = DataStatus.DELAYED, // Honest badge: never claim Yahoo public REST is guaranteed real-time
                marketSession = session,
                lastUpdatedMillis = marketTimeSec * 1000L,
                sparkline = sparkline
            )
        )
    }

    private fun extractCloses(result: JSONObject): List<Double> {
        val quoteObj = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0) ?: return emptyList()
        val closes = quoteObj.optJSONArray("close") ?: return emptyList()
        val list = ArrayList<Double>(closes.length())
        for (i in 0 until closes.length()) {
            val v = closes.optDouble(i, Double.NaN)
            if (v.isFinite() && v > 0.0) list.add(v)
        }
        return list
    }

    private fun parseCandlesResponse(jsonStr: String): List<CandleStick> {
        val root = JSONObject(jsonStr)
        val result = root.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return emptyList()
        val timestamps = result.optJSONArray("timestamp") ?: return emptyList()
        val quoteObj = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0) ?: return emptyList()
        val opens = quoteObj.optJSONArray("open") ?: return emptyList()
        val highs = quoteObj.optJSONArray("high") ?: return emptyList()
        val lows = quoteObj.optJSONArray("low") ?: return emptyList()
        val closes = quoteObj.optJSONArray("close") ?: return emptyList()
        val volumes = quoteObj.optJSONArray("volume")

        val out = ArrayList<CandleStick>(timestamps.length())
        for (i in 0 until timestamps.length()) {
            val o = opens.optDouble(i, Double.NaN)
            val h = highs.optDouble(i, Double.NaN)
            val l = lows.optDouble(i, Double.NaN)
            val c = closes.optDouble(i, Double.NaN)
            if (!o.isFinite() || !h.isFinite() || !l.isFinite() || !c.isFinite()) continue
            val ts = timestamps.optLong(i, 0L) * 1000L
            val vol = volumes?.optDouble(i, 0.0)?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            out.add(CandleStick(ts, o, h, l, c, vol))
        }
        return out
    }

    private fun aggregateCandles(source: List<CandleStick>, bucketMillis: Long): List<CandleStick> {
        if (source.isEmpty()) return emptyList()
        return source
            .groupBy { it.timestampMillis / bucketMillis }
            .toSortedMap()
            .values
            .mapNotNull { group ->
                if (group.isEmpty()) return@mapNotNull null
                CandleStick(
                    timestampMillis = group.first().timestampMillis,
                    open = group.first().open,
                    high = group.maxOf { it.high },
                    low = group.minOf { it.low },
                    close = group.last().close,
                    volume = group.sumOf { it.volume }
                )
            }
    }

    private companion object {
        const val TAG = "YahooFinanceProvider"
    }
}
