package com.example

import com.example.data.AssetLogoProvider
import com.example.model.NasdaqFallbackSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetLogoProviderTest {

    @Test
    fun majorNasdaqStocksAndEtfsBuildValidElbstreamUrls() {
        val requiredSymbols = listOf(
            "AAPL", "MSFT", "NVDA", "TSLA", "AMZN", "GOOGL", "AMD",
            "QQQ", "QQQM", "TQQQ", "TLT", "IEF", "SHY", "BND", "VGIT"
        )
        requiredSymbols.forEach { symbol ->
            val url = AssetLogoProvider.buildLogoUrl(symbol)
            assertNotNull("Expected logo URL for $symbol", url)
            assertEquals(
                "https://api.elbstream.com/logos/symbol/$symbol?format=png&size=128",
                url
            )
        }
    }

    @Test
    fun allFallbackSeedAssetsProduceValidUrlsAndInitials() {
        NasdaqFallbackSeed.assets.forEach { asset ->
            val url = AssetLogoProvider.buildLogoUrl(asset.symbol)
            assertNotNull("Expected logo URL for ${asset.symbol}", url)
            assertTrue(url!!.startsWith("https://api.elbstream.com/logos/symbol/"))
            val initial = AssetLogoProvider.fallbackInitial(asset.symbol)
            assertEquals(1, initial.length)
            assertEquals(asset.symbol.first().uppercase(), initial)
        }
    }

    @Test
    fun normalizesWhitespaceCaseAndClampsSize() {
        assertEquals("AAPL", AssetLogoProvider.normalizeSymbol("  aapl "))
        assertEquals(
            "https://api.elbstream.com/logos/symbol/BRK.B?format=png&size=64",
            AssetLogoProvider.buildLogoUrl("brk.b", sizePx = 12)
        )
        assertEquals(
            "https://api.elbstream.com/logos/symbol/NVDA?format=png&size=512",
            AssetLogoProvider.buildLogoUrl("nvda", sizePx = 2048)
        )
    }

    @Test
    fun rejectsMalformedSymbolsToPreventWrongRequests() {
        assertNull(AssetLogoProvider.buildLogoUrl(""))
        assertNull(AssetLogoProvider.buildLogoUrl("   "))
        assertNull(AssetLogoProvider.buildLogoUrl("AAPL/../../secret"))
        assertNull(AssetLogoProvider.buildLogoUrl("MSFT?foo=bar"))
        assertNull(AssetLogoProvider.buildLogoUrl("AAPL SPACE"))
        assertNull(AssetLogoProvider.buildLogoUrl("ABCDEFGHIJK")) // > 10 chars
    }

    @Test
    fun fallbackInitialHandlesNormalAndEmptyInputs() {
        assertEquals("A", AssetLogoProvider.fallbackInitial("AAPL"))
        assertEquals("Q", AssetLogoProvider.fallbackInitial(" qqq"))
        assertEquals("?", AssetLogoProvider.fallbackInitial("   "))
        assertEquals("?", AssetLogoProvider.fallbackInitial(""))
    }
}
