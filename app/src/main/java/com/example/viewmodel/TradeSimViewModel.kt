package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MarketDataRepository
import com.example.data.PaperTradingEngine
import com.example.data.TradingRepository
import com.example.data.local.UserPreferencesDataStore
import com.example.model.AlertCondition
import com.example.model.AlertStatus
import com.example.model.AllocationSlice
import com.example.model.AssetCategory
import com.example.model.AssetQuote
import com.example.model.CandleStick
import com.example.model.ChangeFilter
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.CustomWatchlist
import com.example.model.DirectorySyncInfo
import com.example.model.MarketAsset
import com.example.model.MarketSortOption
import com.example.model.NasdaqMarketTier
import com.example.model.OrderSide
import com.example.model.OrderStatus
import com.example.model.OrderType
import com.example.model.PortfolioMetrics
import com.example.model.PortfolioSnapshot
import com.example.model.Position
import com.example.model.PriceAlert
import com.example.model.TradeOrder
import com.example.model.TradingStats
import com.example.model.TransactionRecord
import com.example.model.UserProfile
import com.example.model.WatchlistItem
import com.example.util.Formatters
import com.example.util.NasdaqMarketClock
import com.example.util.NotificationHelper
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
    val isUnavailable: Boolean = false
)

data class MarketFilters(
    val query: String = "",
    val category: AssetCategory? = null,
    val marketTier: NasdaqMarketTier? = null,
    val changeFilter: ChangeFilter = ChangeFilter.ALL,
    val minPrice: Double? = null,
    val maxPrice: Double? = null,
    val sortOption: MarketSortOption = MarketSortOption.TICKER_ASC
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
    private val preferencesDataStore: UserPreferencesDataStore,
    val currentUserId: String = UserProfile.LOCAL_USER_ID,
    private val appContext: Context
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _detailSymbol = MutableStateFlow<String?>(null)
    val detailSymbol: StateFlow<String?> = _detailSymbol.asStateFlow()

    private val _tradeSymbol = MutableStateFlow("AAPL")
    val tradeSymbol: StateFlow<String> = _tradeSymbol.asStateFlow()

    private val _tradeSide = MutableStateFlow(OrderSide.BUY)
    val tradeSide: StateFlow<OrderSide> = _tradeSide.asStateFlow()

    private val _filters = MutableStateFlow(MarketFilters())
    val filters: StateFlow<MarketFilters> = _filters.asStateFlow()

    private val _visiblePageCount = MutableStateFlow(PAGE_SIZE)
    val visiblePageCount: StateFlow<Int> = _visiblePageCount.asStateFlow()

    private val _selectedWatchlistId = MutableStateFlow<String?>(null) // null = Default Starred
    val selectedWatchlistId: StateFlow<String?> = _selectedWatchlistId.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(
        NotificationHelper.hasNotificationPermission(appContext)
    )
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _marketSession = MutableStateFlow(NasdaqMarketClock.currentSession())
    val marketSession = _marketSession.asStateFlow()

    private val _easternTimeLabel = MutableStateFlow(NasdaqMarketClock.formattedEasternTime())
    val easternTimeLabel = _easternTimeLabel.asStateFlow()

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
    val quoteErrors = marketRepo.quoteErrors
    val rateLimitCooldownUntilMillis = marketRepo.rateLimitCooldownUntilMillis
    val directoryInfo: StateFlow<DirectorySyncInfo> = marketRepo.directoryInfo
    val isSyncingDirectory: StateFlow<Boolean> = marketRepo.isSyncingDirectory
    val allAssets: StateFlow<List<MarketAsset>> = marketRepo.assets
    val lastSyncMillis: StateFlow<Long> = marketRepo.lastGlobalSyncMillis
    val isRefreshingPrices: StateFlow<Boolean> = marketRepo.isRefreshing

    // Room reactive streams (100% local & offline-ready)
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

    val customWatchlistsState: StateFlow<DataUiState<List<CustomWatchlist>>> = tradingRepo.observeCustomWatchlists(currentUserId)
        .map<List<CustomWatchlist>, DataUiState<List<CustomWatchlist>>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load custom watchlists") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val priceAlertsState: StateFlow<DataUiState<List<PriceAlert>>> = tradingRepo.observePriceAlerts(currentUserId)
        .map<List<PriceAlert>, DataUiState<List<PriceAlert>>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load price alerts") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val snapshotsState: StateFlow<DataUiState<List<PortfolioSnapshot>>> = tradingRepo.observeSnapshots(currentUserId)
        .map<List<PortfolioSnapshot>, DataUiState<List<PortfolioSnapshot>>> { DataUiState.Success(it) }
        .catch { emitError(it, "Failed to load performance history") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val filteredAssets: StateFlow<List<MarketAsset>> = combine(
        allAssets,
        _filters,
        quotes
    ) { _, f, qMap ->
        marketRepo.queryAssets(
            query = f.query,
            category = f.category,
            marketTier = f.marketTier,
            changeFilter = f.changeFilter,
            minPrice = f.minPrice,
            maxPrice = f.maxPrice,
            sortOption = f.sortOption,
            quotesMap = qMap
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), marketRepo.assets.value)

    val pagedAssets: StateFlow<List<MarketAsset>> = combine(
        filteredAssets,
        _visiblePageCount
    ) { list, count ->
        list.take(count)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), marketRepo.assets.value.take(PAGE_SIZE))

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
        PaperTradingEngine.calculatePortfolioMetrics(null, emptyList(), emptyMap())
    )

    val tradingStats: StateFlow<TradingStats> = combine(
        transactionsState,
        positionsState,
        quotes
    ) { txState, posState, qMap ->
        val txs = (txState as? DataUiState.Success)?.data.orEmpty()
        val pos = (posState as? DataUiState.Success)?.data.orEmpty()
        PaperTradingEngine.calculateTradingStats(txs, pos, qMap)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TradingStats())

    val allocationSlices: StateFlow<List<AllocationSlice>> = combine(
        profileState,
        positionsState,
        quotes
    ) { profState, posState, qMap ->
        val cash = (profState as? DataUiState.Success)?.data?.cashBalance ?: UserProfile.INITIAL_VIRTUAL_BALANCE
        val pos = (posState as? DataUiState.Success)?.data.orEmpty()
        PaperTradingEngine.calculateAllocation(cash, pos, qMap)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private var lastSnapshotSavedMillis = 0L

    init {
        viewModelScope.launch {
            var restoredInitialPrefs = false
            preferencesDataStore.settingsFlow.collect { settings ->
                _notificationsEnabled.value = settings.notificationsEnabled &&
                    NotificationHelper.hasNotificationPermission(appContext)
                if (!restoredInitialPrefs) {
                    restoredInitialPrefs = true
                    _tradeSymbol.value = settings.lastTradeSymbol
                    _chartState.value = _chartState.value.copy(
                        chartType = settings.preferredChartType,
                        timeframe = settings.preferredTimeframe
                    )
                }
            }
        }
        viewModelScope.launch {
            tradingRepo.ensureUserProfileInitialized(currentUserId)
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Could not initialize local virtual account") }
        }
        viewModelScope.launch {
            marketRepo.initializeDirectory(forceNetworkSync = false)
            refreshActiveQuotes()
            loadTradeMiniChart(_tradeSymbol.value, ChartTimeframe.D1)
        }
        startLiveMarketPolling()
    }

    private fun startLiveMarketPolling() {
        viewModelScope.launch {
            var pollTick = 0
            while (isActive) {
                pollTick++
                _marketSession.value = NasdaqMarketClock.currentSession()
                _easternTimeLabel.value = NasdaqMarketClock.formattedEasternTime()
                // Auto-retry Nasdaq directory download if still on fallback seed or cache expired
                if (pollTick % 4 == 0 && marketRepo.isDirectoryStale()) {
                    marketRepo.initializeDirectory(forceNetworkSync = false)
                }
                refreshActiveQuotes()
                maybeRecordPortfolioSnapshot()
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun collectActiveSymbols(): Set<String> {
        val set = LinkedHashSet<String>()
        set.add(_tradeSymbol.value)
        _detailSymbol.value?.let { set.add(it) }
        // Starter featured Nasdaq movers so Home looks lively immediately
        listOf("AAPL", "MSFT", "NVDA", "GOOGL", "AMZN", "META", "TSLA", "QQQ", "TLT", "AVGO")
            .forEach { set.add(it) }
        (watchlistState.value as? DataUiState.Success)?.data?.forEach { set.add(it.symbol) }
        (customWatchlistsState.value as? DataUiState.Success)?.data?.forEach { wl ->
            wl.symbols.forEach { set.add(it) }
        }
        (positionsState.value as? DataUiState.Success)?.data?.forEach { set.add(it.symbol) }
        (ordersState.value as? DataUiState.Success)?.data
            ?.filter { it.orderStatus() == OrderStatus.PENDING }
            ?.forEach { set.add(it.symbol) }
        (priceAlertsState.value as? DataUiState.Success)?.data
            ?.filter { it.alertStatus() == AlertStatus.ACTIVE }
            ?.forEach { set.add(it.symbol) }
        // Add currently visible page items
        pagedAssets.value.take(20).forEach { set.add(it.symbol) }
        return set
    }

    private suspend fun refreshActiveQuotes() {
        val updated = marketRepo.refreshQuotes(collectActiveSymbols())
        evaluatePendingLimitOrders(updated)
        evaluatePriceAlerts(updated)
    }

    private suspend fun evaluatePendingLimitOrders(latestQuotes: Map<String, AssetQuote>) {
        val orders = (ordersState.value as? DataUiState.Success)?.data.orEmpty()
        val pending = orders.filter { it.orderStatus() == OrderStatus.PENDING }
        for (order in pending) {
            val quote = latestQuotes[order.symbol] ?: continue
            val asset = marketRepo.findBySymbol(order.symbol) ?: continue
            if (PaperTradingEngine.shouldTriggerLimitOrder(order, quote.price)) {
                tradingRepo.fillPendingLimitOrder(currentUserId, order, asset, quote)
                    .onSuccess { filled ->
                        if (filled) {
                            val msg = "Limit ${order.side} filled: ${Formatters.formatQuantity(order.quantity)} ${order.symbol} @ ${Formatters.formatPrice(order.limitPrice ?: quote.price)}"
                            _snackbarEvents.tryEmit(msg)
                            if (_notificationsEnabled.value) {
                                NotificationHelper.showAlertNotification(appContext, "TradeSim Order Filled", msg)
                            }
                        }
                    }
            }
        }
    }

    private suspend fun evaluatePriceAlerts(latestQuotes: Map<String, AssetQuote>) {
        val alerts = (priceAlertsState.value as? DataUiState.Success)?.data.orEmpty()
        val active = alerts.filter { it.alertStatus() == AlertStatus.ACTIVE }
        for (alert in active) {
            val quote = latestQuotes[alert.symbol] ?: continue
            if (PaperTradingEngine.shouldTriggerPriceAlert(alert, quote.price)) {
                tradingRepo.markAlertTriggered(currentUserId, alert.id)
                    .onSuccess {
                        val msg = "${alert.symbol} hit ${Formatters.formatPrice(quote.price)} (target ${Formatters.formatPrice(alert.targetPrice)})"
                        _snackbarEvents.tryEmit("Price Alert: $msg")
                        if (_notificationsEnabled.value) {
                            NotificationHelper.showAlertNotification(appContext, "TradeSim Price Alert", msg)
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
        if (prof.createdAtMillis > 0L && metrics.totalValue > 0.0) {
            lastSnapshotSavedMillis = now
            tradingRepo.recordPortfolioSnapshot(currentUserId, metrics)
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        viewModelScope.launch { preferencesDataStore.setNotificationsEnabled(enabled) }
    }

    fun updateDisplayName(name: String) {
        val clean = name.trim().ifBlank { UserProfile.DEFAULT_DISPLAY_NAME }.take(80)
        viewModelScope.launch {
            preferencesDataStore.setDisplayName(clean)
            tradingRepo.updateDisplayName(currentUserId, clean)
                .onSuccess { _snackbarEvents.tryEmit("Trader name updated to $clean") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to update name") }
        }
    }

    fun selectHomeWatchlist(watchlistId: String?) {
        _selectedWatchlistId.value = watchlistId
    }

    fun updateFilters(transform: (MarketFilters) -> MarketFilters) {
        _filters.value = transform(_filters.value)
        _visiblePageCount.value = PAGE_SIZE
        viewModelScope.launch {
            val nextPageSymbols = filteredAssets.value.take(20).map { it.symbol }
            marketRepo.refreshQuotes(nextPageSymbols)
        }
    }

    fun resetFilters() {
        _filters.value = MarketFilters()
        _visiblePageCount.value = PAGE_SIZE
    }

    fun loadMoreAssets() {
        val nextCount = _visiblePageCount.value + PAGE_SIZE
        val prevCount = _visiblePageCount.value
        _visiblePageCount.value = nextCount
        viewModelScope.launch {
            val newlyVisible = filteredAssets.value.drop(prevCount).take(20).map { it.symbol }
            if (newlyVisible.isNotEmpty()) {
                marketRepo.refreshQuotes(newlyVisible)
            }
        }
    }

    fun syncNasdaqDirectoryNow() {
        viewModelScope.launch {
            marketRepo.initializeDirectory(forceNetworkSync = true)
            val info = marketRepo.directoryInfo.value
            _snackbarEvents.tryEmit(
                if (info.isLiveDirectory) {
                    "Synced ${info.totalCount} Nasdaq listings (${info.etfCount} ETFs)"
                } else {
                    "Sync failed (${info.lastErrorMessage ?: "offline"}). Showing ${info.totalCount}-item fallback seed."
                }
            )
            refreshActiveQuotes()
        }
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
        viewModelScope.launch { marketRepo.refreshSingleQuote(symbol) }
    }

    fun setTradeSide(side: OrderSide) {
        _tradeSide.value = side
    }

    fun setTradeSymbol(symbol: String) {
        _tradeSymbol.value = symbol
        viewModelScope.launch { preferencesDataStore.setLastTradeSymbol(symbol) }
        loadTradeMiniChart(symbol, _tradeChartState.value.timeframe)
        viewModelScope.launch { marketRepo.refreshSingleQuote(symbol) }
    }

    fun refreshMarketsNow() {
        viewModelScope.launch {
            refreshActiveQuotes()
        }
    }

    fun setDetailTimeframe(timeframe: ChartTimeframe) {
        val sym = _detailSymbol.value ?: return
        _chartState.value = _chartState.value.copy(timeframe = timeframe)
        viewModelScope.launch { preferencesDataStore.setPreferredTimeframe(timeframe) }
        loadDetailChart(sym, timeframe, forceRefresh = true)
    }

    fun setDetailChartType(chartType: ChartType) {
        _chartState.value = _chartState.value.copy(chartType = chartType)
        viewModelScope.launch { preferencesDataStore.setPreferredChartType(chartType) }
    }

    private fun loadDetailChart(
        symbol: String,
        timeframe: ChartTimeframe,
        forceRefresh: Boolean = false
    ) {
        val asset = marketRepo.findBySymbol(symbol) ?: return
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
                    isUnavailable = result.isUnavailable,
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
        val asset = marketRepo.findBySymbol(symbol) ?: return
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
                    isUnavailable = result.isUnavailable,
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
                        if (added) "Starred ${asset.symbol}"
                        else "Removed ${asset.symbol} from starred"
                    )
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to update watchlist") }
        }
    }

    fun createCustomWatchlist(name: String) {
        viewModelScope.launch {
            tradingRepo.createCustomWatchlist(currentUserId, name)
                .onSuccess { _snackbarEvents.tryEmit("Created watchlist \"$name\"") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed creating watchlist") }
        }
    }

    fun toggleInCustomWatchlist(watchlist: CustomWatchlist, symbol: String) {
        viewModelScope.launch {
            tradingRepo.toggleSymbolInCustomWatchlist(currentUserId, watchlist, symbol)
                .onSuccess { added ->
                    _snackbarEvents.tryEmit(
                        if (added) "Added $symbol to ${watchlist.name}"
                        else "Removed $symbol from ${watchlist.name}"
                    )
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed updating watchlist") }
        }
    }

    fun deleteCustomWatchlist(watchlistId: String) {
        if (_selectedWatchlistId.value == watchlistId) _selectedWatchlistId.value = null
        viewModelScope.launch {
            tradingRepo.deleteCustomWatchlist(currentUserId, watchlistId)
                .onSuccess { _snackbarEvents.tryEmit("Deleted custom watchlist") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed deleting watchlist") }
        }
    }

    fun createPriceAlert(asset: MarketAsset, targetPrice: Double, condition: AlertCondition) {
        viewModelScope.launch {
            tradingRepo.createPriceAlert(currentUserId, asset, targetPrice, condition)
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        "Alert set: ${asset.symbol} ${condition.name.lowercase()} ${Formatters.formatPrice(targetPrice)}"
                    )
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed creating alert") }
        }
    }

    fun toggleAlertActive(alert: PriceAlert) {
        val next = alert.alertStatus() != AlertStatus.ACTIVE
        viewModelScope.launch {
            tradingRepo.setAlertActive(currentUserId, alert.id, next)
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed updating alert") }
        }
    }

    fun deleteAlert(alertId: String) {
        viewModelScope.launch {
            tradingRepo.deletePriceAlert(currentUserId, alertId)
                .onSuccess { _snackbarEvents.tryEmit("Price alert deleted") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed deleting alert") }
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
        val quote = quotes.value[asset.symbol]
        val profile = (profileState.value as? DataUiState.Success)?.data ?: return
        val position = (positionsState.value as? DataUiState.Success)?.data
            ?.firstOrNull { it.symbol.equals(asset.symbol, ignoreCase = true) }

        _isSubmittingOrder.value = true
        viewModelScope.launch {
            try {
                when (orderType) {
                    OrderType.MARKET -> {
                        val freshQuote = marketRepo.refreshSingleQuote(asset.symbol) ?: quote
                        if (freshQuote == null || freshQuote.price <= 0.0) {
                            _snackbarEvents.tryEmit("Live price unavailable for ${asset.symbol}. Please retry.")
                            return@launch
                        }
                        tradingRepo.executeMarketOrder(currentUserId, asset, side, quantity, freshQuote)
                            .onSuccess { tx ->
                                val msg = "${tx.side} ${Formatters.formatQuantity(tx.quantity)} ${tx.symbol} filled @ ${Formatters.formatPrice(tx.price)}"
                                _snackbarEvents.tryEmit(msg)
                                if (_notificationsEnabled.value) {
                                    NotificationHelper.showAlertNotification(appContext, "TradeSim Order Executed", msg)
                                }
                                tradingRepo.recordPortfolioSnapshot(currentUserId, portfolioMetrics.value)
                            }
                            .onFailure { _snackbarEvents.tryEmit(it.message ?: "Order failed") }
                    }

                    OrderType.LIMIT -> {
                        val targetLimit = limitPrice ?: 0.0
                        if (targetLimit <= 0.0) {
                            _snackbarEvents.tryEmit("Enter a valid limit price.")
                            return@launch
                        }
                        val immediateFill = quote != null && (
                            (side == OrderSide.BUY && quote.price <= targetLimit) ||
                                (side == OrderSide.SELL && quote.price >= targetLimit)
                            )
                        if (immediateFill && quote != null) {
                            tradingRepo.executeMarketOrder(currentUserId, asset, side, quantity, quote)
                                .onSuccess { tx ->
                                    val msg = "Limit met: ${tx.side} ${Formatters.formatQuantity(tx.quantity)} ${tx.symbol} @ ${Formatters.formatPrice(tx.price)}"
                                    _snackbarEvents.tryEmit(msg)
                                    if (_notificationsEnabled.value) {
                                        NotificationHelper.showAlertNotification(appContext, "TradeSim Order Executed", msg)
                                    }
                                }
                                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Limit order failed") }
                        } else {
                            tradingRepo.placeLimitOrder(
                                userId = currentUserId,
                                asset = asset,
                                side = side,
                                quantity = quantity,
                                limitPrice = targetLimit,
                                availableCash = profile.cashBalance,
                                ownedQuantity = position?.quantity ?: 0.0,
                                providerName = quote?.provider ?: "Yahoo Finance",
                                dataStatus = quote?.dataStatus ?: com.example.model.DataStatus.DELAYED
                            ).onSuccess {
                                _snackbarEvents.tryEmit(
                                    "Limit ${side.name} placed: ${Formatters.formatQuantity(quantity)} ${asset.symbol} @ ${Formatters.formatPrice(targetLimit)}"
                                )
                            }.onFailure { _snackbarEvents.tryEmit(it.message ?: "Could not place limit order") }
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
                    .onSuccess {
                        _snackbarEvents.tryEmit(
                            "Paper portfolio reset to ${Formatters.formatCurrency(UserProfile.INITIAL_VIRTUAL_BALANCE)} USD (watchlists & alerts preserved)"
                        )
                    }
                    .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to reset portfolio") }
            } finally {
                _isResettingAccount.value = false
            }
        }
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<DataUiState<T>>.emitError(
        error: Throwable,
        fallback: String
    ) {
        if (error is CancellationException) throw error
        Log.w(TAG, fallback, error)
        emit(DataUiState.Error(error.message ?: fallback))
    }

    private companion object {
        const val TAG = "TradeSimVM"
        const val PAGE_SIZE = 30
        const val POLL_INTERVAL_MS = 15_000L
        const val SNAPSHOT_INTERVAL_MS = 300_000L
    }
}
