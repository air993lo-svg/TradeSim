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
import org.json.JSONArray
import org.json.JSONObject

class CryptoMarketProvider(
    private val client: OkHttpClient
) : MarketDataProvider {

    override val providerName: String = "Binance / Coinbase"

    override fun supports(asset: MarketAsset): Boolean =
        asset.category == AssetCategory.CRYPTO

    override suspend fun fetchQuote(asset: MarketAsset): AssetQuote? = withContext(Dispatchers.IO) {
        fetchBinanceQuote(asset, "https://api.binance.com", "Binance Spot")
            ?: fetchBinanceQuote(asset, "https://api.binance.us", "Binance US")
            ?: fetchCoinbaseQuote(asset)
            ?: fetchCoinGeckoQuote(asset)
    }

    override suspend fun fetchCandles(
        asset: MarketAsset,
        timeframe: ChartTimeframe
    ): List<CandleStick> = withContext(Dispatchers.IO) {
        fetchBinanceCandles(asset, timeframe, "https://api.binance.com")
            .ifEmpty { fetchBinanceCandles(asset, timeframe, "https://api.binance.us") }
            .ifEmpty { fetchCoinbaseCandles(asset, timeframe) }
    }

    private fun fetchBinanceQuote(
        asset: MarketAsset,
        baseUrl: String,
        label: String
    ): AssetQuote? {
        val sym = asset.binanceSymbol ?: return null
        return try {
            val url = "$baseUrl/api/v3/ticker/24hr?symbol=$sym"
            val req = Request.Builder().url(url).header("Accept", "application/json").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val obj = JSONObject(body)
                val price = obj.optString("lastPrice").toDoubleOrNull() ?: return null
                val open = obj.optString("openPrice").toDoubleOrNull() ?: price
                val change = obj.optString("priceChange").toDoubleOrNull() ?: (price - open)
                val changePct = obj.optString("priceChangePercent").toDoubleOrNull()
                    ?: if (open > 0) (change / open) * 100.0 else 0.0
                val high = obj.optString("highPrice").toDoubleOrNull() ?: price
                val low = obj.optString("lowPrice").toDoubleOrNull() ?: price
                val volume = obj.optString("volume").toDoubleOrNull() ?: 0.0
                val closeTime = obj.optLong("closeTime", System.currentTimeMillis())

                AssetQuote(
                    symbol = asset.symbol,
                    price = price,
                    previousClose = open,
                    change = change,
                    changePercent = changePct,
                    dayHigh = maxOf(high, price),
                    dayLow = minOf(low, price),
                    volume = volume,
                    provider = label,
                    dataStatus = DataStatus.LIVE,
                    marketSession = MarketSessionStatus.ALWAYS_OPEN,
                    lastUpdatedMillis = closeTime
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "$label quote failed for ${asset.symbol}: ${e.message}")
            null
        }
    }

    private fun fetchBinanceCandles(
        asset: MarketAsset,
        timeframe: ChartTimeframe,
        baseUrl: String
    ): List<CandleStick> {
        val sym = asset.binanceSymbol ?: return emptyList()
        return try {
            val url = "$baseUrl/api/v3/klines?symbol=$sym&interval=${timeframe.binanceInterval}&limit=${timeframe.binanceLimit}"
            val req = Request.Builder().url(url).header("Accept", "application/json").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val arr = JSONArray(body)
                val list = ArrayList<CandleStick>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    val ts = row.optLong(0)
                    val o = row.optString(1).toDoubleOrNull() ?: continue
                    val h = row.optString(2).toDoubleOrNull() ?: continue
                    val l = row.optString(3).toDoubleOrNull() ?: continue
                    val c = row.optString(4).toDoubleOrNull() ?: continue
                    val v = row.optString(5).toDoubleOrNull() ?: 0.0
                    list.add(CandleStick(ts, o, h, l, c, v))
                }
                list
            }
        } catch (e: Exception) {
            Log.w(TAG, "Binance candles failed for ${asset.symbol}: ${e.message}")
            emptyList()
        }
    }

    private fun fetchCoinbaseQuote(asset: MarketAsset): AssetQuote? {
        val pair = asset.coinbaseProductId ?: return null
        return try {
            val req = Request.Builder()
                .url("https://api.exchange.coinbase.com/products/$pair/stats")
                .header("User-Agent", "TradeSim-Android/1.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val obj = JSONObject(body)
                val price = obj.optString("last").toDoubleOrNull() ?: return null
                val open = obj.optString("open").toDoubleOrNull() ?: price
                val high = obj.optString("high").toDoubleOrNull() ?: price
                val low = obj.optString("low").toDoubleOrNull() ?: price
                val volume = obj.optString("volume").toDoubleOrNull() ?: 0.0
                val change = price - open
                val changePct = if (open > 0) (change / open) * 100.0 else 0.0

                AssetQuote(
                    symbol = asset.symbol,
                    price = price,
                    previousClose = open,
                    change = change,
                    changePercent = changePct,
                    dayHigh = maxOf(high, price),
                    dayLow = minOf(low, price),
                    volume = volume,
                    provider = "Coinbase",
                    dataStatus = DataStatus.LIVE,
                    marketSession = MarketSessionStatus.ALWAYS_OPEN,
                    lastUpdatedMillis = System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Coinbase quote failed for ${asset.symbol}: ${e.message}")
            null
        }
    }

    private fun fetchCoinbaseCandles(
        asset: MarketAsset,
        timeframe: ChartTimeframe
    ): List<CandleStick> {
        val pair = asset.coinbaseProductId ?: return emptyList()
        return try {
            val req = Request.Builder()
                .url("https://api.exchange.coinbase.com/products/$pair/candles?granularity=${timeframe.coinbaseGranularitySec}")
                .header("User-Agent", "TradeSim-Android/1.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val arr = JSONArray(body)
                val list = ArrayList<CandleStick>(arr.length())
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    val ts = row.optLong(0) * 1000L
                    val low = row.optDouble(1)
                    val high = row.optDouble(2)
                    val open = row.optDouble(3)
                    val close = row.optDouble(4)
                    val vol = row.optDouble(5)
                    list.add(CandleStick(ts, open, high, low, close, vol))
                }
                list.sortedBy { it.timestampMillis }.takeLast(120)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Coinbase candles failed for ${asset.symbol}: ${e.message}")
            emptyList()
        }
    }

    private fun fetchCoinGeckoQuote(asset: MarketAsset): AssetQuote? {
        val id = asset.coinGeckoId ?: return null
        return try {
            val req = Request.Builder()
                .url("https://api.coingecko.com/api/v3/simple/price?ids=$id&vs_currencies=usd&include_24hr_change=true&include_24hr_vol=true&include_last_updated_at=true")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val data = JSONObject(body).optJSONObject(id) ?: return null
                val price = data.optDouble("usd", Double.NaN)
                if (!price.isFinite() || price <= 0.0) return null
                val changePct = data.optDouble("usd_24h_change", 0.0).takeIf { it.isFinite() } ?: 0.0
                val prev = price / (1.0 + (changePct / 100.0))
                val vol = data.optDouble("usd_24h_vol", 0.0).takeIf { it.isFinite() } ?: 0.0
                val updatedSec = data.optLong("last_updated_at", System.currentTimeMillis() / 1000L)

                AssetQuote(
                    symbol = asset.symbol,
                    price = price,
                    previousClose = prev,
                    change = price - prev,
                    changePercent = changePct,
                    dayHigh = price,
                    dayLow = price,
                    volume = vol,
                    provider = "CoinGecko",
                    dataStatus = DataStatus.DELAYED,
                    marketSession = MarketSessionStatus.ALWAYS_OPEN,
                    lastUpdatedMillis = updatedSec * 1000L
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "CoinGecko quote failed for ${asset.symbol}: ${e.message}")
            null
        }
    }

    private companion object {
        const val TAG = "CryptoMarketProvider"
    }
}
