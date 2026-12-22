package com.example

import com.example.data.PaperTradingEngine
import com.example.model.MarketCatalog
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.TradeOrder
import com.example.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperTradingEngineTest {

    @Test
    fun fractionalBuyAndWeightedAverageCostAreExact() {
        val apple = MarketCatalog.findBySymbol("AAPL")!!
        val profile = UserProfile(userId = "u1", cashBalance = 100_000.0)

        val firstFill = PaperTradingEngine.computeFill(
            profile = profile,
            existingPosition = null,
            asset = apple,
            side = OrderSide.BUY,
            quantity = 0.5,
            executionPrice = 200.0
        ).getOrThrow()

        assertEquals(99_900.0, firstFill.newCashBalance, 1e-6)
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

        // (0.5 * 200 + 1.5 * 240) / 2.0 = 460 / 2 = 230.0
        assertEquals(2.0, secondFill.newPositionQty, 1e-6)
        assertEquals(230.0, secondFill.newAverageCost, 1e-6)
        assertEquals(99_540.0, secondFill.newCashBalance, 1e-6)
    }

    @Test
    fun cryptoSellDeductsFeeAndCalculatesRealizedPnL() {
        val btc = MarketCatalog.findBySymbol("BTC-USD")!!
        val profile = UserProfile(userId = "u1", cashBalance = 50_000.0)
        val pos = Position(symbol = "BTC-USD", quantity = 0.25, averageCost = 90_000.0, totalCostBasis = 22_500.0)

        val sell = PaperTradingEngine.computeFill(
            profile = profile,
            existingPosition = pos,
            asset = btc,
            side = OrderSide.SELL,
            quantity = 0.25,
            executionPrice = 100_000.0
        ).getOrThrow()

        // Gross = 25,000; Fee = 0.10% = 25.0; Net proceeds = 24,975.0
        // Cost sold = 22,500; Realized PnL = 25,000 - 22,500 - 25 = 2,475.0
        assertEquals(25.0, sell.fee, 1e-6)
        assertEquals(24_975.0, sell.netAmount, 1e-6)
        assertEquals(2_475.0, sell.realizedPnLDelta, 1e-6)
        assertEquals(0.0, sell.newPositionQty, 1e-6)
        assertEquals(74_975.0, sell.newCashBalance, 1e-6)
    }

    @Test
    fun blocksOverdraftAndOverselling() {
        val spy = MarketCatalog.findBySymbol("SPY")!!
        val poorProfile = UserProfile(userId = "u1", cashBalance = 100.0)

        val overBuy = PaperTradingEngine.computeFill(
            profile = poorProfile,
            existingPosition = null,
            asset = spy,
            side = OrderSide.BUY,
            quantity = 1.0,
            executionPrice = 500.0
        )
        assertTrue(overBuy.isFailure)

        val overSell = PaperTradingEngine.computeFill(
            profile = poorProfile,
            existingPosition = Position(symbol = "SPY", quantity = 0.25, averageCost = 500.0),
            asset = spy,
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
}
