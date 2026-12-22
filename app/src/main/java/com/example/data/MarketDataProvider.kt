package com.example.data

import com.example.model.AssetQuote
import com.example.model.CandleStick
import com.example.model.ChartTimeframe
import com.example.model.MarketAsset
import com.example.model.QuoteErrorType
import com.example.model.QuoteFetchFailure
import com.example.model.QuoteFetchResult

interface MarketDataProvider {
    val providerName: String
    fun supports(asset: MarketAsset): Boolean
    suspend fun fetchQuote(asset: MarketAsset): AssetQuote?
    suspend fun fetchQuoteResult(asset: MarketAsset): QuoteFetchResult {
        val quote = fetchQuote(asset)
        return if (quote != null) {
            QuoteFetchResult.Success(quote)
        } else {
            QuoteFetchResult.Failure(
                QuoteFetchFailure(
                    symbol = asset.symbol,
                    errorType = QuoteErrorType.NO_DATA,
                    message = "Quote unavailable from $providerName"
                )
            )
        }
    }
    suspend fun fetchCandles(asset: MarketAsset, timeframe: ChartTimeframe): List<CandleStick>
}
