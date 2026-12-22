package com.example

import com.example.data.YahooFinanceProvider
import com.example.model.DataStatus
import com.example.model.NasdaqFallbackSeed
import com.example.model.QuoteErrorType
import com.example.model.QuoteFetchResult
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YahooFinanceProviderRobolectricTest {

    private fun seedAsset(symbol: String) =
        NasdaqFallbackSeed.assets.first { it.symbol == symbol }

    @Test
    fun yahooFinanceClassifiesHttpFailuresExplicitly() {
        val provider = YahooFinanceProvider(OkHttpClient())

        val rateLimited = provider.classifyHttpFailure("AAPL", 429, "")
        assertEquals(QuoteErrorType.RATE_LIMITED, rateLimited.errorType)
        assertEquals(429, rateLimited.httpCode)
        assertTrue(rateLimited.message.contains("429"))

        val notFound = provider.classifyHttpFailure("ZZZZW", 404, "")
        assertEquals(QuoteErrorType.UNSUPPORTED_SYMBOL, notFound.errorType)
        assertEquals(404, notFound.httpCode)

        val serverErr = provider.classifyHttpFailure(
            "MSFT",
            500,
            """{"chart":{"error":{"code":"Internal","description":"Upstream failure"}}}"""
        )
        assertEquals(QuoteErrorType.HTTP_ERROR, serverErr.errorType)
        assertEquals("Upstream failure", serverErr.message)
    }

    @Test
    fun yahooFinanceParsesDelayedQuoteAndRejectsMissingOrInvalidPrices() {
        val provider = YahooFinanceProvider(OkHttpClient())
        val aapl = seedAsset("AAPL")

        val validJson = """
            {
              "chart": {
                "result": [{
                  "meta": {
                    "regularMarketPrice": 225.5,
                    "chartPreviousClose": 220.0,
                    "regularMarketDayHigh": 226.8,
                    "regularMarketDayLow": 219.4,
                    "regularMarketVolume": 45000000,
                    "regularMarketTime": 1735000000
                  },
                  "indicators": { "quote": [{ "close": [221.0, 223.2, 225.5] }] }
                }],
                "error": null
              }
            }
        """.trimIndent()
        val ok = provider.parseQuoteResult(aapl, validJson)
        assertTrue(ok is QuoteFetchResult.Success)
        val quote = (ok as QuoteFetchResult.Success).quote
        assertEquals(225.5, quote.price, 1e-6)
        assertEquals(DataStatus.DELAYED, quote.dataStatus)
        assertEquals(3, quote.sparkline.size)

        val errorJson = """{"chart":{"result":null,"error":{"code":"Not Found","description":"No data found, symbol may be delisted"}}}"""
        val notFound = provider.parseQuoteResult(aapl, errorJson)
        assertTrue(notFound is QuoteFetchResult.Failure)
        assertEquals(QuoteErrorType.UNSUPPORTED_SYMBOL, (notFound as QuoteFetchResult.Failure).failure.errorType)

        val missingPriceJson = """{"chart":{"result":[{"meta":{"chartPreviousClose":220.0}}],"error":null}}"""
        val noData = provider.parseQuoteResult(aapl, missingPriceJson)
        assertTrue(noData is QuoteFetchResult.Failure)
        assertEquals(QuoteErrorType.NO_DATA, (noData as QuoteFetchResult.Failure).failure.errorType)
    }
}
