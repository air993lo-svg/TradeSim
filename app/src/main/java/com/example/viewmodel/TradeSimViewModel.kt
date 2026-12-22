package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MarketDataRepository
import com.example.data.PaperTradingEngine
import com.example.data.TradingRepository
import com.example.model.AssetCategory
import com.example.model.AssetQuote
import com.example.model.CandleStick
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.MarketAsset
import com.example.model.MarketCatalog
import com.example.model.OrderSide
import com.example.model.OrderStatus
import com.example.model.OrderType
import com.example.model.PortfolioMetrics
import com.example.model.PortfolioSnapshot
import com.example.model.Position
import com.example.model.TradeOrder
import com.example.model.TransactionRecord
import com.example.model.UserProfile
import com.example.model.WatchlistItem
import com.example.util.Formatters
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

data class ChartState(
    val symbol: String = "AAPL",
    val timeframe: ChartTimeframe = ChartTimeframe.D1,
    val chartType: ChartType = ChartType.CANDLESTICK,
    val candles: List<CandleStick> = emptyList(),
    val providerName: String = "",
    val isLoading: Boolean = false,
    val isOfflineFallback: Boolean = false
)

enum class AppTab(val label: String) {
    HOME("Home"),
    MARKETS("Markets"),
    TRADE("Trade"),
    PORTFOLIO("Portfolio"),
    PROFILE("Profile")
}

class TradeSimViewModel(
    private val tradingRepo: TradingRepository,
    val marketRepo: MarketDataRepository,
    val currentUserId: String,
    private val userEmail: String,
    private val userDisplayName: String
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _detailSymbol = MutableStateFlow<String?>(null)
    val detailSymbol: StateFlow<String?> = _detailSymbol.asStateFlow()

    private val _tradeSymbol = MutableStateFlow("AAPL")
    val tradeSymbol: StateFlow<String> = _tradeSymbol.asStateFlow()

    private val _tradeSide = MutableStateFlow(OrderSide.BUY)
    val tradeSide: StateFlow<OrderSide> = _tradeSide.asStateFlow()

    private val _marketSearchQuery = MutableStateFlow("")
    val marketSearchQuery: StateFlow<String> = _marketSearchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<AssetCategory?>(null)
    val selectedCategory: StateFlow<AssetCategory?> = _selectedCategory.asStateFlow()

    private val _chartState = MutableStateFlow(ChartState())
    val chartState: StateFlow<ChartState> = _chartState.asStateFlow()

    private val _tradeChartState = MutableStateFlow(ChartState())
    val tradeChartState: StateFlow<ChartState> = _tradeChartState.asStateFlow()

    private val _isSubmittingOrder = MutableStateFlow(false)
    val isSubmittingOrder: StateFlow<Boolean> = _isSubmittingOrder.asStateFlow()

    private val _isResettingAccount = MutableStateFlow(false)
    val isResettingAccount: StateFlow<Boolean> = _isResettingAccount.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val quotes: StateFlow<Map<String, AssetQuote>> = marketRepo.quotes
    val lastSyncMillis: StateFlow<Long> = marketRepo.lastGlobalSyncMillis
    val isRefreshingPrices: StateFlow<Boolean> = marketRepo.isRefreshing

    // Two-tier Flow unwrapping for Firestore streams
    val profileState: StateFlow<DataUiState<UserProfile?>> = tradingRepo.observeProfile(currentUserId)
        .map<UserProfile?, DataUiState<UserProfile?>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load account profile") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val positionsState: StateFlow<DataUiState<List<Position>>> = tradingRepo.observePositions(currentUserId)
        .map<List<Position>, DataUiState<List<Position>>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load positions") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val ordersState: StateFlow<DataUiState<List<TradeOrder>>> = tradingRepo.observeOrders(currentUserId)
        .map<List<TradeOrder>, DataUiState<List<TradeOrder>>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load orders") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val transactionsState: StateFlow<DataUiState<List<TransactionRecord>>> = tradingRepo.observeTransactions(currentUserId)
        .map<List<TransactionRecord>, DataUiState<List<TransactionRecord>>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load transactions") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val watchlistState: StateFlow<DataUiState<List<WatchlistItem>>> = tradingRepo.observeWatchlist(currentUserId)
        .map<List<WatchlistItem>, DataUiState<List<WatchlistItem>>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load watchlist") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val snapshotsState: StateFlow<DataUiState<List<PortfolioSnapshot>>> = tradingRepo.observeSnapshots(currentUserId)
        .map<List<PortfolioSnapshot>, DataUiState<List<PortfolioSnapshot>>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load performance history") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val portfolioMetrics: StateFlow<PortfolioMetrics> = combine(
        profileState,
        positionsState,
        quotes
    ) { profState, posState, qMap ->
        val prof = (profState as? DataUiState.Success)?.data
        val pos = (posState as? DataUiState.Success)?.data.orEmpty()
        PaperTradingEngine.calculatePortfolioMetrics(prof, pos, qMap)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        PaperTradingEngine.calculatePortfolioMetrics(null, emptyList(), marketRepo.quotes.value)
    )

    val filteredAssets: StateFlow<List<MarketAsset>> = combine(
        _marketSearchQuery,
        _selectedCategory
    ) { query, category ->
        MarketCatalog.search(query, category)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), MarketCatalog.defaultAssets)

    private var lastSnapshotSavedMillis = 0L

    init {
        viewModelScope.launch {
            tradingRepo.ensureUserProfileInitialized(currentUserId, userEmail, userDisplayName)
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Could not initialize virtual account") }
        }
        startLiveMarketPolling()
        loadTradeMiniChart(_tradeSymbol.value, ChartTimeframe.D1)
    }

    private fun startLiveMarketPolling() {
        viewModelScope.launch {
            while (isActive) {
                val updatedQuotes = marketRepo.refreshQuotes()
                evaluatePendingLimitOrders(updatedQuotes)
                maybeRecordPortfolioSnapshot()
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun evaluatePendingLimitOrders(latestQuotes: Map<String, AssetQuote>) {
        val orders = (ordersState.value as? DataUiState.Success)?.data.orEmpty()
        val pending = orders.filter { it.orderStatus() == OrderStatus.PENDING }
        for (order in pending) {
            val quote = latestQuotes[order.symbol] ?: continue
            val asset = MarketCatalog.findBySymbol(order.symbol) ?: continue
            if (PaperTradingEngine.shouldTriggerLimitOrder(order, quote.price)) {
                tradingRepo.fillPendingLimitOrder(currentUserId, order, asset, quote)
                    .onSuccess { filled ->
                        if (filled) {
                            _snackbarEvents.tryEmit(
                                "Limit ${order.side} filled: ${Formatters.formatQuantity(order.quantity)} ${order.symbol} @ ${Formatters.formatPrice(order.limitPrice ?: quote.price)}"
                            )
                        }
                    }
            }
        }
    }

    private suspend fun maybeRecordPortfolioSnapshot() {
        val now = System.currentTimeMillis()
        if (now - lastSnapshotSavedMillis < SNAPSHOT_INTERVAL_MS) return
        val prof = (profileState.value as? DataUiState.Success)?.data ?: return
        val metrics = portfolioMetrics.value
        if (prof.createdAt != null && metrics.totalValue > 0.0) {
            lastSnapshotSavedMillis = now
            tradingRepo.recordPortfolioSnapshot(currentUserId, metrics)
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun openAssetDetail(symbol: String) {
        _detailSymbol.value = symbol
        loadDetailChart(symbol, _chartState.value.timeframe)
        viewModelScope.launch {
            marketRepo.refreshSingleQuote(symbol)
        }
    }

    fun closeAssetDetail() {
        _detailSymbol.value = null
    }

    fun openTradeFor(symbol: String, side: OrderSide = OrderSide.BUY) {
        _detailSymbol.value = null
        _tradeSymbol.value = symbol
        _tradeSide.value = side
        _selectedTab.value = AppTab.TRADE
        loadTradeMiniChart(symbol, _tradeChartState.value.timeframe)
        viewModelScope.launch {
            marketRepo.refreshSingleQuote(symbol)
        }
    }

    fun setTradeSide(side: OrderSide) {
        _tradeSide.value = side
    }

    fun setTradeSymbol(symbol: String) {
        _tradeSymbol.value = symbol
        loadTradeMiniChart(symbol, _tradeChartState.value.timeframe)
        viewModelScope.launch { marketRepo.refreshSingleQuote(symbol) }
    }

    fun updateSearchQuery(query: String) {
        _marketSearchQuery.value = query
    }

    fun selectCategory(category: AssetCategory?) {
        _selectedCategory.value = category
    }

    fun refreshMarketsNow() {
        viewModelScope.launch {
            val updated = marketRepo.refreshQuotes()
            evaluatePendingLimitOrders(updated)
        }
    }

    fun setDetailTimeframe(timeframe: ChartTimeframe) {
        val sym = _detailSymbol.value ?: return
        _chartState.value = _chartState.value.copy(timeframe = timeframe)
        loadDetailChart(sym, timeframe, forceRefresh = true)
    }

    fun setDetailChartType(chartType: ChartType) {
        _chartState.value = _chartState.value.copy(chartType = chartType)
    }

    fun setTradeTimeframe(timeframe: ChartTimeframe) {
        _tradeChartState.value = _tradeChartState.value.copy(timeframe = timeframe)
        loadTradeMiniChart(_tradeSymbol.value, timeframe, forceRefresh = true)
    }

    private fun loadDetailChart(
        symbol: String,
        timeframe: ChartTimeframe,
        forceRefresh: Boolean = false
    ) {
        val asset = MarketCatalog.findBySymbol(symbol) ?: return
        _chartState.value = _chartState.value.copy(
            symbol = symbol,
            timeframe = timeframe,
            isLoading = true
        )
        viewModelScope.launch {
            val result = marketRepo.loadCandles(asset, timeframe, forceRefresh)
            if (_chartState.value.symbol == symbol && _chartState.value.timeframe == timeframe) {
                _chartState.value = _chartState.value.copy(
                    candles = result.candles,
                    providerName = result.providerName,
                    isOfflineFallback = result.isOfflineFallback,
                    isLoading = false
                )
            }
        }
    }

    private fun loadTradeMiniChart(
        symbol: String,
        timeframe: ChartTimeframe,
        forceRefresh: Boolean = false
    ) {
        val asset = MarketCatalog.findBySymbol(symbol) ?: return
        _tradeChartState.value = _tradeChartState.value.copy(
            symbol = symbol,
            timeframe = timeframe,
            chartType = ChartType.AREA,
            isLoading = true
        )
        viewModelScope.launch {
            val result = marketRepo.loadCandles(asset, timeframe, forceRefresh)
            if (_tradeChartState.value.symbol == symbol && _tradeChartState.value.timeframe == timeframe) {
                _tradeChartState.value = _tradeChartState.value.copy(
                    candles = result.candles,
                    providerName = result.providerName,
                    isOfflineFallback = result.isOfflineFallback,
                    isLoading = false
                )
            }
        }
    }

    fun toggleWatchlist(asset: MarketAsset) {
        val currentList = (watchlistState.value as? DataUiState.Success)?.data.orEmpty()
        val isSaved = currentList.any { it.symbol.equals(asset.symbol, ignoreCase = true) }
        viewModelScope.launch {
            tradingRepo.toggleWatchlist(currentUserId, asset, isSaved)
                .onSuccess { added ->
                    _snackbarEvents.tryEmit(
                        if (added) "Added ${asset.symbol} to watchlist"
                        else "Removed ${asset.symbol} from watchlist"
                    )
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Failed to update watchlist")
                }
        }
    }

    fun submitOrder(
        asset: MarketAsset,
        side: OrderSide,
        orderType: OrderType,
        quantity: Double,
        limitPrice: Double?
    ) {
        if (_isSubmittingOrder.value) return
        val quote = quotes.value[asset.symbol] ?: return
        val profile = (profileState.value as? DataUiState.Success)?.data ?: return
        val position = (positionsState.value as? DataUiState.Success)?.data
            ?.firstOrNull { it.symbol.equals(asset.symbol, ignoreCase = true) }

        _isSubmittingOrder.value = true
        viewModelScope.launch {
            try {
                when (orderType) {
                    OrderType.MARKET -> {
                        val freshQuote = marketRepo.refreshSingleQuote(asset.symbol) ?: quote
                        tradingRepo.executeMarketOrder(currentUserId, asset, side, quantity, freshQuote)
                            .onSuccess { tx ->
                                _snackbarEvents.tryEmit(
                                    "${tx.side} ${Formatters.formatQuantity(tx.quantity)} ${tx.symbol} filled @ ${Formatters.formatPrice(tx.price)}"
                                )
                                tradingRepo.recordPortfolioSnapshot(currentUserId, portfolioMetrics.value)
                            }
                            .onFailure { e ->
                                _snackbarEvents.tryEmit(e.message ?: "Order failed")
                            }
                    }

                    OrderType.LIMIT -> {
                        val targetLimit = limitPrice ?: 0.0
                        if (targetLimit <= 0.0) {
                            _snackbarEvents.tryEmit("Enter a valid limit price.")
                            return@launch
                        }
                        val immediateFill = (side == OrderSide.BUY && quote.price <= targetLimit) ||
                            (side == OrderSide.SELL && quote.price >= targetLimit)
                        if (immediateFill) {
                            tradingRepo.executeMarketOrder(currentUserId, asset, side, quantity, quote)
                                .onSuccess { tx ->
                                    _snackbarEvents.tryEmit(
                                        "Limit met immediately: ${tx.side} ${Formatters.formatQuantity(tx.quantity)} ${tx.symbol} @ ${Formatters.formatPrice(tx.price)}"
                                    )
                                }
                                .onFailure { e ->
                                    _snackbarEvents.tryEmit(e.message ?: "Limit order failed")
                                }
                        } else {
                            tradingRepo.placeLimitOrder(
                                userId = currentUserId,
                                asset = asset,
                                side = side,
                                quantity = quantity,
                                limitPrice = targetLimit,
                                availableCash = profile.cashBalance,
                                ownedQuantity = position?.quantity ?: 0.0,
                                providerName = quote.provider,
                                dataStatus = quote.dataStatus
                            ).onSuccess {
                                _snackbarEvents.tryEmit(
                                    "Limit ${side.name} placed: ${Formatters.formatQuantity(quantity)} ${asset.symbol} @ ${Formatters.formatPrice(targetLimit)}"
                                )
                            }.onFailure { e ->
                                _snackbarEvents.tryEmit(e.message ?: "Could not place limit order")
                            }
                        }
                    }
                }
            } finally {
                _isSubmittingOrder.value = false
            }
        }
    }

    fun cancelOrder(orderId: String) {
        viewModelScope.launch {
            tradingRepo.cancelPendingOrder(currentUserId, orderId)
                .onSuccess { _snackbarEvents.tryEmit("Pending order cancelled") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to cancel order") }
        }
    }

    fun resetPaperAccount() {
        if (_isResettingAccount.value) return
        _isResettingAccount.value = true
        viewModelScope.launch {
            try {
                tradingRepo.resetVirtualAccount(currentUserId)
                    .onSuccess { _snackbarEvents.tryEmit("Paper account reset to $100,000.00") }
                    .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to reset account") }
            } finally {
                _isResettingAccount.value = false
            }
        }
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<DataUiState<T>>.emitError(
        error: Throwable,
        fallback: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, fallback, root)
        emit(DataUiState.Error(root.message ?: fallback))
    }

    private companion object {
        const val TAG = "TradeSimVM"
        const val POLL_INTERVAL_MS = 12_000L
        const val SNAPSHOT_INTERVAL_MS = 300_000L // every 5 minutes
    }
}
