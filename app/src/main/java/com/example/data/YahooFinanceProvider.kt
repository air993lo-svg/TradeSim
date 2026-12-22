package com.example.data

import android.util.Log
import com.example.model.AssetCategory
import com.example.model.AssetQuote
import com.example.model.CandleStick
import com.example.model.ChartTimeframe
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.MarketSessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class YahooFinanceProvider(
    private val client: OkHttpClient
) : MarketDataProvider {

    override val providerName: String = "Yahoo Finance"

    override fun supports(asset: MarketAsset): Boolean =
        asset.category != AssetCategory.CRYPTO

    override suspend fun fetchQuote(asset: MarketAsset): AssetQuote? = withContext(Dispatchers.IO) {
        try {
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/${asset.yahooSymbol}?interval=5m&range=1d&includePrePost=false"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android; Mobile; TradeSim/1.0)")
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Yahoo quote HTTP ${response.code} for ${asset.symbol}")
                    return@withContext null
                }
                val body = response.body?.string() ?: return@withContext null
                parseQuoteResponse(asset, body)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo quote failed for ${asset.symbol}: ${e.message}")
            null
        }
    }

    override suspend fun fetchCandles(
        asset: MarketAsset,
        timeframe: ChartTimeframe
    ): List<CandleStick> = withContext(Dispatchers.IO) {
        try {
            val url = "https://query1.finance.yahoo.com/v8/finance/chart/${asset.yahooSymbol}" +
                "?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}&includePrePost=false"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Android; Mobile; TradeSim/1.0)")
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

    private fun parseQuoteResponse(asset: MarketAsset, jsonStr: String): AssetQuote? {
        val root = JSONObject(jsonStr)
        val result = root.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return null
        val meta = result.optJSONObject("meta") ?: return null

        val price = meta.optDouble("regularMarketPrice", Double.NaN)
        if (!price.isFinite() || price <= 0.0) return null

        val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
            .takeIf { it.isFinite() && it > 0.0 } ?: price
        val dayHigh = meta.optDouble("regularMarketDayHigh", price).takeIf { it.isFinite() && it > 0.0 } ?: price
        val dayLow = meta.optDouble("regularMarketDayLow", price).takeIf { it.isFinite() && it > 0.0 } ?: price
        val volume = meta.optDouble("regularMarketVolume", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val change = price - prevClose
        val changePercent = if (prevClose > 0.0) (change / prevClose) * 100.0 else 0.0
        val marketTimeSec = meta.optLong("regularMarketTime", System.currentTimeMillis() / 1000L)

        val session = parseMarketSession(meta)

        val sparkline = extractCloses(result).takeLast(24)

        return AssetQuote(
            symbol = asset.symbol,
            price = price,
            previousClose = prevClose,
            change = change,
            changePercent = changePercent,
            dayHigh = maxOf(dayHigh, price),
            dayLow = minOf(dayLow, price),
            volume = volume,
            provider = providerName,
            dataStatus = if (session == MarketSessionStatus.OPEN) DataStatus.DELAYED else DataStatus.DELAYED,
            marketSession = session,
            lastUpdatedMillis = marketTimeSec * 1000L,
            sparkline = sparkline
        )
    }

    private fun parseMarketSession(meta: JSONObject): MarketSessionStatus {
        val currentTradingPeriod = meta.optJSONObject("currentTradingPeriod")
        val nowSec = System.currentTimeMillis() / 1000L
        if (currentTradingPeriod != null) {
            val regular = currentTradingPeriod.optJSONObject("regular")
            val pre = currentTradingPeriod.optJSONObject("pre")
            val post = currentTradingPeriod.optJSONObject("post")
            if (regular != null && nowSec in regular.optLong("start")..regular.optLong("end")) {
                return MarketSessionStatus.OPEN
            }
            if (pre != null && nowSec in pre.optLong("start")..pre.optLong("end")) {
                return MarketSessionStatus.PRE_MARKET
            }
            if (post != null && nowSec in post.optLong("start")..post.optLong("end")) {
                return MarketSessionStatus.AFTER_HOURS
            }
        }
        return MarketSessionStatus.CLOSED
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
