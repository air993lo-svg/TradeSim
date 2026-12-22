package com.example.data

import com.example.model.AssetQuote
import com.example.model.CandleStick
import com.example.model.ChartTimeframe
import com.example.model.MarketAsset

interface MarketDataProvider {
    val providerName: String
    fun supports(asset: MarketAsset): Boolean
    suspend fun fetchQuote(asset: MarketAsset): AssetQuote?
    suspend fun fetchCandles(asset: MarketAsset, timeframe: ChartTimeframe): List<CandleStick>
}
