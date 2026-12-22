package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.PaperTradingEngine
import com.example.data.TradingRepository
import com.example.data.local.TradeSimDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.model.AlertCondition
import com.example.model.AssetQuote
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.DataStatus
import com.example.model.MarketSessionStatus
import com.example.model.NasdaqFallbackSeed
import com.example.model.OrderSide
import com.example.model.OrderStatus
import com.example.model.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalDatabaseRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: TradeSimDatabase
    private lateinit var repository: TradingRepository

    private fun seedAsset(symbol: String) =
        NasdaqFallbackSeed.assets.first { it.symbol == symbol }

    private fun delayedQuote(symbol: String, price: Double, prevClose: Double = price) =
        AssetQuote(
            symbol = symbol,
            price = price,
            previousClose = prevClose,
            change = price - prevClose,
            changePercent = if (prevClose > 0.0) ((price - prevClose) / prevClose) * 100.0 else 0.0,
            dayHigh = price,
            dayLow = price,
            volume = 1_000_000.0,
            provider = "Yahoo Finance",
            dataStatus = DataStatus.DELAYED,
            marketSession = MarketSessionStatus.OPEN,
            lastUpdatedMillis = 1_735_000_000_000L
        )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = TradeSimDatabase.createInMemory(context)
        repository = TradingRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun newUserInitializationSeedsThreeThousandUsdAndStarterWatchlist() = runBlocking {
        repository.ensureUserProfileInitialized().getOrThrow()

        val profile = repository.observeProfile().first()
        assertNotNull(profile)
        assertEquals(UserProfile.LOCAL_USER_ID, profile!!.userId)
        assertEquals(3_000.0, profile.cashBalance, 1e-6)
        assertEquals(3_000.0, profile.initialBalance, 1e-6)
        assertEquals(UserProfile.DEFAULT_DISPLAY_NAME, profile.displayName)

        val watchlist = repository.observeWatchlist().first()
        assertEquals(5, watchlist.size)
        assertEquals(
            setOf("AAPL", "MSFT", "NVDA", "QQQ", "TLT"),
            watchlist.map { it.symbol }.toSet()
        )

        val snapshots = repository.observeSnapshots().first()
        assertEquals(1, snapshots.size)
        assertEquals(3_000.0, snapshots.first().totalValue, 1e-6)
        assertEquals(3_000.0, snapshots.first().cashBalance, 1e-6)
    }

    @Test
    fun reRunningInitializationPreservesExistingBalanceAndHistory() = runBlocking {
        repository.ensureUserProfileInitialized(displayName = "Alex").getOrThrow()
        val aapl = seedAsset("AAPL")
        repository.executeMarketOrder(
            asset = aapl,
            side = OrderSide.BUY,
            quantity = 2.0,
            quote = delayedQuote("AAPL", 200.0)
        ).getOrThrow()

        // Simulate app restart calling ensureUserProfileInitialized again
        repository.ensureUserProfileInitialized(displayName = "Should Not Overwrite").getOrThrow()

        val profile = repository.observeProfile().first()!!
        assertEquals("Alex", profile.displayName)
        assertEquals(2_600.0, profile.cashBalance, 1e-6)
        assertEquals(1, repository.observePositions().first().size)
        assertEquals(1, repository.observeTransactions().first().size)
    }

    @Test
    fun fractionalMarketBuyUpdatesCashPositionOrderAndTransactionAtomically() = runBlocking {
        repository.ensureUserProfileInitialized().getOrThrow()
        val aapl = seedAsset("AAPL")

        repository.executeMarketOrder(
            asset = aapl,
            side = OrderSide.BUY,
            quantity = 0.5,
            quote = delayedQuote("AAPL", 200.0)
        ).getOrThrow()

        repository.executeMarketOrder(
            asset = aapl,
            side = OrderSide.BUY,
            quantity = 1.5,
            quote = delayedQuote("AAPL", 240.0)
        ).getOrThrow()

        val profile = repository.observeProfile().first()!!
        assertEquals(2_540.0, profile.cashBalance, 1e-6)

        val positions = repository.observePositions().first()
        assertEquals(1, positions.size)
        assertEquals(2.0, positions.first().quantity, 1e-6)
        assertEquals(230.0, positions.first().averageCost, 1e-6)

        val orders = repository.observeOrders().first()
        assertEquals(2, orders.size)
        assertTrue(orders.all { OrderStatus.fromRaw(it.status) == OrderStatus.FILLED })

        val transactions = repository.observeTransactions().first()
        assertEquals(2, transactions.size)
    }

    @Test
    fun duplicateIdempotencyOrderIdIsRejectedWithoutDoubleDebit() = runBlocking {
        repository.ensureUserProfileInitialized().getOrThrow()
        val aapl = seedAsset("AAPL")
        val orderId = "ord_duplicate_guard_01"

        val first = repository.executeMarketOrder(
            asset = aapl,
            side = OrderSide.BUY,
            quantity = 1.0,
            quote = delayedQuote("AAPL", 250.0),
            idempotencyOrderId = orderId
        )
        assertTrue(first.isSuccess)

        val second = repository.executeMarketOrder(
            asset = aapl,
            side = OrderSide.BUY,
            quantity = 1.0,
            quote = delayedQuote("AAPL", 250.0),
            idempotencyOrderId = orderId
        )
        assertTrue(second.isFailure)

        val profile = repository.observeProfile().first()!!
        assertEquals(2_750.0, profile.cashBalance, 1e-6)
        assertEquals(1, repository.observeOrders().first().size)
        assertEquals(1, repository.observeTransactions().first().size)
    }

    @Test
    fun marketSellUpdatesRealizedPnLFeesAndRemovesClosedPosition() = runBlocking {
        repository.ensureUserProfileInitialized().getOrThrow()
        val qqqWithFee = seedAsset("QQQ").copy(feeRateBps = 10.0) // 0.10% fee

        repository.executeMarketOrder(
            asset = qqqWithFee,
            side = OrderSide.BUY,
            quantity = 2.0,
            quote = delayedQuote("QQQ", 400.0)
        ).getOrThrow()

        // Buy gross = 800.0, fee = 0.80, total debit = 800.80 -> cash = 2,199.20
        val afterBuy = repository.observeProfile().first()!!
        assertEquals(2_199.20, afterBuy.cashBalance, 1e-6)
        assertEquals(0.80, afterBuy.totalFeesPaid, 1e-6)

        repository.executeMarketOrder(
            asset = qqqWithFee,
            side = OrderSide.SELL,
            quantity = 2.0,
            quote = delayedQuote("QQQ", 500.0)
        ).getOrThrow()

        // Sell gross = 1,000.0, fee = 1.00, net proceeds = 999.00 -> cash = 3,198.20
        // Realized PnL = 1,000.0 - 800.0 - 1.00 = 199.00
        val afterSell = repository.observeProfile().first()!!
        assertEquals(3_198.20, afterSell.cashBalance, 1e-6)
        assertEquals(199.00, afterSell.totalRealizedPnL, 1e-6)
        assertEquals(1.80, afterSell.totalFeesPaid, 1e-6)
        assertTrue(repository.observePositions().first().isEmpty())
    }

    @Test
    fun insufficientCashAndOversellFailWithoutMutatingDatabase() = runBlocking {
        repository.ensureUserProfileInitialized().getOrThrow()
        val nvda = seedAsset("NVDA")

        val overBuy = repository.executeMarketOrder(
            asset = nvda,
            side = OrderSide.BUY,
            quantity = 50.0,
            quote = delayedQuote("NVDA", 100.0) // $5,000 > $3,000
        )
        assertTrue(overBuy.isFailure)
        assertEquals(3_000.0, repository.observeProfile().first()!!.cashBalance, 1e-6)
        assertTrue(repository.observePositions().first().isEmpty())
        assertTrue(repository.observeOrders().first().isEmpty())

        repository.executeMarketOrder(
            asset = nvda,
            side = OrderSide.BUY,
            quantity = 1.0,
            quote = delayedQuote("NVDA", 100.0)
        ).getOrThrow()

        val overSell = repository.executeMarketOrder(
            asset = nvda,
            side = OrderSide.SELL,
            quantity = 2.0,
            quote = delayedQuote("NVDA", 100.0)
        )
        assertTrue(overSell.isFailure)
        assertEquals(2_900.0, repository.observeProfile().first()!!.cashBalance, 1e-6)
        assertEquals(1.0, repository.observePositions().first().first().quantity, 1e-6)
        assertEquals(1, repository.observeTransactions().first().size)
    }

    @Test
    fun limitOrderPlaceCancelAndFillWorkflow() = runBlocking {
        repository.ensureUserProfileInitialized().getOrThrow()
        val aapl = seedAsset("AAPL")

        val cancelId = repository.placeLimitOrder(
            asset = aapl,
            side = OrderSide.BUY,
            quantity = 1.0,
            limitPrice = 180.0,
            availableCash = 3_000.0,
            ownedQuantity = 0.0,
            providerName = "Yahoo Finance",
            dataStatus = DataStatus.DELAYED
        ).getOrThrow()

        repository.cancelPendingOrder(orderId = cancelId).getOrThrow()
        val cancelled = repository.observeOrders().first().first { it.id == cancelId }
        assertEquals(OrderStatus.CANCELLED.name, cancelled.status)

        val fillId = repository.placeLimitOrder(
            asset = aapl,
            side = OrderSide.BUY,
            quantity = 2.0,
            limitPrice = 190.0,
            availableCash = 3_000.0,
            ownedQuantity = 0.0,
            providerName = "Yahoo Finance",
            dataStatus = DataStatus.DELAYED
        ).getOrThrow()

        val pendingOrder = repository.observeOrders().first().first { it.id == fillId }
        val filled = repository.fillPendingLimitOrder(
            order = pendingOrder,
            asset = aapl,
            quote = delayedQuote("AAPL", 188.0)
        ).getOrThrow()
        assertTrue(filled)

        // Calling fill again should safely return false (idempotent)
        val doubleFill = repository.fillPendingLimitOrder(
            order = pendingOrder,
            asset = aapl,
            quote = delayedQuote("AAPL", 188.0)
        ).getOrThrow()
        assertEquals(false, doubleFill)

        // Filled at limitPrice (190 * 2 = 380 debit -> 2,620 cash)
        assertEquals(2_620.0, repository.observeProfile().first()!!.cashBalance, 1e-6)
        assertEquals(2.0, repository.observePositions().first().first().quantity, 1e-6)
        assertEquals(
            OrderStatus.FILLED.name,
            repository.observeOrders().first().first { it.id == fillId }.status
        )
        assertEquals(1, repository.observeTransactions().first().size)
    }

    @Test
    fun resetVirtualAccountRestoresThreeThousandUsdAndPreservesUserPrefsAndWatchlists() = runBlocking {
        repository.ensureUserProfileInitialized().getOrThrow()
        repository.updateDisplayName(displayName = "Jordan").getOrThrow()

        val aapl = seedAsset("AAPL")
        repository.executeMarketOrder(
            asset = aapl,
            side = OrderSide.BUY,
            quantity = 3.0,
            quote = delayedQuote("AAPL", 200.0)
        ).getOrThrow()

        val wlId = repository.createCustomWatchlist(name = "Growth").getOrThrow()
        val customWl = repository.observeCustomWatchlists().first().first { it.id == wlId }
        repository.toggleSymbolInCustomWatchlist(watchlist = customWl, symbol = "NVDA").getOrThrow()

        repository.createPriceAlert(
            asset = aapl,
            targetPrice = 250.0,
            condition = AlertCondition.ABOVE
        ).getOrThrow()

        val preResetWatchlistCount = repository.observeWatchlist().first().size

        repository.resetVirtualAccount().getOrThrow()

        val profile = repository.observeProfile().first()!!
        assertEquals("Jordan", profile.displayName)
        assertEquals(3_000.0, profile.cashBalance, 1e-6)
        assertEquals(3_000.0, profile.initialBalance, 1e-6)
        assertEquals(0.0, profile.totalRealizedPnL, 1e-6)
        assertEquals(0.0, profile.totalFeesPaid, 1e-6)

        assertTrue(repository.observePositions().first().isEmpty())
        assertTrue(repository.observeOrders().first().isEmpty())
        assertTrue(repository.observeTransactions().first().isEmpty())
        assertEquals(1, repository.observeSnapshots().first().size)
        assertEquals(3_000.0, repository.observeSnapshots().first().first().totalValue, 1e-6)

        assertEquals(preResetWatchlistCount, repository.observeWatchlist().first().size)
        val preservedCustom = repository.observeCustomWatchlists().first()
        assertEquals(1, preservedCustom.size)
        assertEquals(listOf("NVDA"), preservedCustom.first().symbols)
        assertEquals(1, repository.observePriceAlerts().first().size)
    }

    @Test
    fun offlinePortfolioMetricsWorkWithoutLiveQuotes() = runBlocking {
        repository.ensureUserProfileInitialized().getOrThrow()
        val msft = seedAsset("MSFT")

        repository.executeMarketOrder(
            asset = msft,
            side = OrderSide.BUY,
            quantity = 1.5,
            quote = delayedQuote("MSFT", 400.0)
        ).getOrThrow()

        val profile = repository.observeProfile().first()!!
        val positions = repository.observePositions().first()
        val metrics = PaperTradingEngine.calculatePortfolioMetrics(
            profile = profile,
            positions = positions,
            quotes = emptyMap() // offline / unavailable quotes
        )

        assertEquals(2_400.0, metrics.cashBalance, 1e-6)
        assertEquals(600.0, metrics.investedValue, 1e-6)
        assertEquals(3_000.0, metrics.totalValue, 1e-6)
        assertEquals(0.0, metrics.unrealizedPnL, 1e-6)
        assertNull(repository.observePositions().first().firstOrNull { it.symbol == "AAPL" })
    }

    @Test
    fun userPreferencesDataStorePersistsSettingsLocally() = runBlocking {
        val dataStore = UserPreferencesDataStore(context)
        dataStore.setDisplayName("Casey")
        dataStore.setNotificationsEnabled(true)
        dataStore.setLastTradeSymbol("QQQ")
        dataStore.setPreferredChartType(ChartType.LINE)
        dataStore.setPreferredTimeframe(ChartTimeframe.H4)

        val settings = dataStore.settingsFlow.first()
        assertEquals("Casey", settings.displayName)
        assertEquals(true, settings.notificationsEnabled)
        assertEquals("QQQ", settings.lastTradeSymbol)
        assertEquals(ChartType.LINE, settings.preferredChartType)
        assertEquals(ChartTimeframe.H4, settings.preferredTimeframe)
    }
}
