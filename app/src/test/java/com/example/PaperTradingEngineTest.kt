package com.example

import com.example.data.NasdaqDirectoryParser
import com.example.data.PaperTradingEngine
import com.example.model.AlertCondition
import com.example.model.AlertStatus
import com.example.model.AssetCategory
import com.example.model.AssetQuote
import com.example.model.DataStatus
import com.example.model.DirectorySyncInfo
import com.example.model.MarketSessionStatus
import com.example.model.NasdaqFallbackSeed
import com.example.model.NasdaqMarketTier
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.PriceAlert
import com.example.model.TradeOrder
import com.example.model.TransactionRecord
import com.example.model.UserProfile
import com.example.util.NasdaqMarketClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PaperTradingEngineTest {

    private fun seedAsset(symbol: String) =
        NasdaqFallbackSeed.assets.first { it.symbol == symbol }

    @Test
    fun fractionalBuyAndWeightedAverageCostAreExact() {
        val apple = seedAsset("AAPL")
        val profile = UserProfile(userId = "u1", cashBalance = UserProfile.INITIAL_VIRTUAL_BALANCE)

        val firstFill = PaperTradingEngine.computeFill(
            profile = profile,
            existingPosition = null,
            asset = apple,
            side = OrderSide.BUY,
            quantity = 0.5,
            executionPrice = 200.0
        ).getOrThrow()

        assertEquals(2_900.0, firstFill.newCashBalance, 1e-6)
        assertEquals(0.5, firstFill.newPositionQty, 1e-6)
        assertEquals(200.0, firstFill.newAverageCost, 1e-6)
        assertEquals(0.0, firstFill.fee, 1e-6)

        val secondFill = PaperTradingEngine.computeFill(
            profile = profile.copy(cashBalance = firstFill.newCashBalance),
            existingPosition = Position(
                symbol = "AAPL",
                quantity = firstFill.newPositionQty,
                averageCost = firstFill.newAverageCost,
                totalCostBasis = firstFill.newTotalCostBasis
            ),
            asset = apple,
            side = OrderSide.BUY,
            quantity = 1.5,
            executionPrice = 240.0
        ).getOrThrow()

        assertEquals(2.0, secondFill.newPositionQty, 1e-6)
        assertEquals(230.0, secondFill.newAverageCost, 1e-6)
        assertEquals(2_540.0, secondFill.newCashBalance, 1e-6)
    }

    @Test
    fun sellCalculatesRealizedPnLAndFeeAccurately() {
        val qqqWithFee = seedAsset("QQQ").copy(feeRateBps = 10.0) // 0.10% fee test
        val profile = UserProfile(userId = "u1", cashBalance = 50_000.0)
        val pos = Position(symbol = "QQQ", quantity = 10.0, averageCost = 400.0, totalCostBasis = 4_000.0)

        val sell = PaperTradingEngine.computeFill(
            profile = profile,
            existingPosition = pos,
            asset = qqqWithFee,
            side = OrderSide.SELL,
            quantity = 10.0,
            executionPrice = 500.0
        ).getOrThrow()

        // Gross = 5,000; Fee = 0.10% = 5.0; Net proceeds = 4,995.0
        // Cost sold = 4,000; Realized PnL = 5,000 - 4,000 - 5 = 995.0
        assertEquals(5.0, sell.fee, 1e-6)
        assertEquals(4_995.0, sell.netAmount, 1e-6)
        assertEquals(995.0, sell.realizedPnLDelta, 1e-6)
        assertEquals(0.0, sell.newPositionQty, 1e-6)
        assertEquals(54_995.0, sell.newCashBalance, 1e-6)
    }

    @Test
    fun blocksOverdraftAndOverselling() {
        val qqq = seedAsset("QQQ")
        val poorProfile = UserProfile(userId = "u1", cashBalance = 100.0)

        val overBuy = PaperTradingEngine.computeFill(
            profile = poorProfile,
            existingPosition = null,
            asset = qqq,
            side = OrderSide.BUY,
            quantity = 1.0,
            executionPrice = 500.0
        )
        assertTrue(overBuy.isFailure)

        val overSell = PaperTradingEngine.computeFill(
            profile = poorProfile,
            existingPosition = Position(symbol = "QQQ", quantity = 0.25, averageCost = 500.0),
            asset = qqq,
            side = OrderSide.SELL,
            quantity = 0.5,
            executionPrice = 500.0
        )
        assertTrue(overSell.isFailure)
    }

    @Test
    fun limitOrderTriggerLogic() {
        val buyLimit = TradeOrder(side = "BUY", orderType = "LIMIT", limitPrice = 200.0)
        assertTrue(PaperTradingEngine.shouldTriggerLimitOrder(buyLimit, 199.5))
        assertTrue(PaperTradingEngine.shouldTriggerLimitOrder(buyLimit, 200.0))
        assertFalse(PaperTradingEngine.shouldTriggerLimitOrder(buyLimit, 200.5))

        val sellLimit = TradeOrder(side = "SELL", orderType = "LIMIT", limitPrice = 250.0)
        assertTrue(PaperTradingEngine.shouldTriggerLimitOrder(sellLimit, 250.0))
        assertTrue(PaperTradingEngine.shouldTriggerLimitOrder(sellLimit, 255.0))
        assertFalse(PaperTradingEngine.shouldTriggerLimitOrder(sellLimit, 249.9))
    }

    @Test
    fun priceAlertTriggerLogic() {
        val above = PriceAlert(
            symbol = "NVDA",
            targetPrice = 150.0,
            condition = AlertCondition.ABOVE.name,
            status = AlertStatus.ACTIVE.name
        )
        assertTrue(PaperTradingEngine.shouldTriggerPriceAlert(above, 150.0))
        assertTrue(PaperTradingEngine.shouldTriggerPriceAlert(above, 152.5))
        assertFalse(PaperTradingEngine.shouldTriggerPriceAlert(above, 149.99))

        val below = above.copy(condition = AlertCondition.BELOW.name, targetPrice = 120.0)
        assertTrue(PaperTradingEngine.shouldTriggerPriceAlert(below, 120.0))
        assertTrue(PaperTradingEngine.shouldTriggerPriceAlert(below, 118.0))
        assertFalse(PaperTradingEngine.shouldTriggerPriceAlert(below, 120.01))

        val disabled = above.copy(status = AlertStatus.DISABLED.name)
        assertFalse(PaperTradingEngine.shouldTriggerPriceAlert(disabled, 200.0))
    }

    @Test
    fun tradingStatsAndAllocationComputeCorrectly() {
        val txs = listOf(
            TransactionRecord(symbol = "AAPL", side = "BUY", quantity = 1.0, price = 200.0, fee = 0.0),
            TransactionRecord(symbol = "AAPL", side = "SELL", quantity = 1.0, price = 220.0, fee = 1.0, realizedPnL = 19.0),
            TransactionRecord(symbol = "MSFT", side = "SELL", quantity = 1.0, price = 390.0, fee = 0.5, realizedPnL = -10.5)
        )
        val stats = PaperTradingEngine.calculateTradingStats(txs, emptyList(), emptyMap())
        assertEquals(3, stats.totalTrades)
        assertEquals(1, stats.buyCount)
        assertEquals(2, stats.sellCount)
        assertEquals(1, stats.winningTrades)
        assertEquals(1, stats.losingTrades)
        assertEquals(50.0, stats.winRatePercent, 1e-6)
        assertEquals(4.25, stats.averagePnLPerTrade, 1e-6)
        assertEquals("AAPL", stats.bestSymbol)
        assertEquals("MSFT", stats.worstSymbol)
        assertEquals(1.5, stats.totalFeesPaid, 1e-6)

        val positions = listOf(Position(symbol = "AAPL", quantity = 10.0, averageCost = 200.0))
        val slices = PaperTradingEngine.calculateAllocation(cashBalance = 8_000.0, positions = positions, quotes = emptyMap())
        assertEquals(2, slices.size)
        assertEquals("AAPL", slices[0].label)
        assertEquals(20.0, slices[0].percent, 1e-4)
        assertEquals("Cash", slices[1].label)
        assertEquals(80.0, slices[1].percent, 1e-4)
    }

    @Test
    fun nasdaqDirectoryParserExcludesTestIssuesAndClassifiesEtfs() {
        val sample = """
            Symbol|Security Name|Market Category|Test Issue|Financial Status|Round Lot Size|ETF|NextShares
            AAPL|Apple Inc. - Common Stock|Q|N|N|100|N|N
            TLT|iShares 20+ Year Treasury Bond ETF|G|N|N|100|Y|N
            ZXZZT|NASDAQ TEST STOCK|Q|Y|N|100|N|N
            ABCD|Example Small Cap Corp.|S|N|D|100|N|N
            File Creation Time: 1221202618:00|||||||
        """.trimIndent()

        val result = NasdaqDirectoryParser.parse(sample)
        assertEquals(3, result.assets.size)
        assertEquals("1221202618:00", result.fileCreationTime)

        val aapl = result.assets.first { it.symbol == "AAPL" }
        assertEquals(AssetCategory.STOCK, aapl.category)
        assertEquals(NasdaqMarketTier.GLOBAL_SELECT, aapl.marketTier)
        assertFalse(aapl.isEtf)

        val tlt = result.assets.first { it.symbol == "TLT" }
        assertEquals(AssetCategory.ETF, tlt.category)
        assertTrue(tlt.isEtf)
        assertEquals(NasdaqMarketTier.GLOBAL_MARKET, tlt.marketTier)

        val abcd = result.assets.first { it.symbol == "ABCD" }
        assertEquals(NasdaqMarketTier.CAPITAL_MARKET, abcd.marketTier)
        assertEquals("Deficient", abcd.financialStatusLabel())

        assertTrue(result.assets.none { it.symbol == "ZXZZT" })
    }

    @Test
    fun nasdaqMarketClockSessionsInEasternTime() {
        val et = TimeZone.getTimeZone("America/New_York")
        fun timeMillis(dayOfWeek: Int, hour: Int, minute: Int): Long {
            val cal = Calendar.getInstance(et)
            cal.set(2026, Calendar.MONDAY.let { Calendar.DECEMBER }, 21, hour, minute, 0) // Dec 21, 2026 is Monday
            if (dayOfWeek == Calendar.SATURDAY) cal.set(Calendar.DAY_OF_MONTH, 26)
            return cal.timeInMillis
        }

        assertEquals(MarketSessionStatus.PRE_MARKET, NasdaqMarketClock.currentSession(timeMillis(Calendar.MONDAY, 7, 0)))
        assertEquals(MarketSessionStatus.OPEN, NasdaqMarketClock.currentSession(timeMillis(Calendar.MONDAY, 10, 30)))
        assertEquals(MarketSessionStatus.AFTER_HOURS, NasdaqMarketClock.currentSession(timeMillis(Calendar.MONDAY, 17, 15)))
        assertEquals(MarketSessionStatus.CLOSED, NasdaqMarketClock.currentSession(timeMillis(Calendar.MONDAY, 21, 0)))
        assertEquals(MarketSessionStatus.CLOSED, NasdaqMarketClock.currentSession(timeMillis(Calendar.SATURDAY, 11, 0)))
    }

    @Test
    fun orderValidationRejectsZeroAndNegativeInputsAndPreservesAccountState() {
        val aapl = seedAsset("AAPL")
        val existingAccount = UserProfile(
            userId = UserProfile.LOCAL_USER_ID,
            email = "",
            displayName = "Original Trader",
            cashBalance = 2_000.0,
            totalRealizedPnL = 125.0,
            totalFeesPaid = 1.5
        )

        val zeroQty = PaperTradingEngine.computeFill(existingAccount, null, aapl, OrderSide.BUY, 0.0, 200.0)
        assertTrue(zeroQty.isFailure)

        val negQty = PaperTradingEngine.computeFill(existingAccount, null, aapl, OrderSide.BUY, -5.0, 200.0)
        assertTrue(negQty.isFailure)

        val zeroPrice = PaperTradingEngine.computeFill(existingAccount, null, aapl, OrderSide.BUY, 1.0, 0.0)
        assertTrue(zeroPrice.isFailure)

        // Portfolio calculation preserves existing account ID, cash balance, realized PnL, and fees
        val positions = listOf(Position(symbol = "AAPL", quantity = 4.0, averageCost = 200.0, totalCostBasis = 800.0))
        val quotes = mapOf(
            "AAPL" to AssetQuote(
                symbol = "AAPL",
                price = 250.0,
                previousClose = 245.0,
                change = 5.0,
                changePercent = (5.0 / 245.0) * 100.0,
                dayHigh = 252.0,
                dayLow = 244.0,
                volume = 1_000_000.0,
                provider = "Yahoo Finance",
                dataStatus = DataStatus.DELAYED,
                marketSession = MarketSessionStatus.OPEN,
                lastUpdatedMillis = 1_735_000_000_000L
            )
        )
        val metrics = PaperTradingEngine.calculatePortfolioMetrics(existingAccount, positions, quotes)
        assertEquals(2_000.0, metrics.cashBalance, 1e-6)
        assertEquals(1_000.0, metrics.investedValue, 1e-6)
        assertEquals(3_000.0, metrics.totalValue, 1e-6)
        assertEquals(200.0, metrics.unrealizedPnL, 1e-6)
        assertEquals(20.0, metrics.dailyPnL, 1e-6)
        assertEquals(125.0, metrics.realizedPnL, 1e-6)
        assertEquals(1.5, metrics.totalFeesPaid, 1e-6)
    }

    @Test
    fun initialVirtualBalanceIsExactlyThreeThousandUsd() {
        assertEquals(3_000.0, UserProfile.INITIAL_VIRTUAL_BALANCE, 1e-6)
        val freshProfile = UserProfile()
        assertEquals(3_000.0, freshProfile.cashBalance, 1e-6)
        assertEquals(3_000.0, freshProfile.initialBalance, 1e-6)
        val snapshot = com.example.model.PortfolioSnapshot()
        assertEquals(3_000.0, snapshot.totalValue, 1e-6)
        assertEquals(3_000.0, snapshot.cashBalance, 1e-6)
    }

    @Test
    fun fallbackDirectoryMetadataCarriesWarningReason() {
        val fallback = DirectorySyncInfo(
            totalCount = NasdaqFallbackSeed.assets.size,
            stockCount = NasdaqFallbackSeed.assets.count { !it.isEtf },
            etfCount = NasdaqFallbackSeed.assets.count { it.isEtf },
            isLiveDirectory = false,
            lastErrorMessage = "HTTP 503"
        )
        assertFalse(fallback.isLiveDirectory)
        assertNotNull(fallback.lastErrorMessage)
        assertEquals("HTTP 503", fallback.lastErrorMessage)
    }
}
