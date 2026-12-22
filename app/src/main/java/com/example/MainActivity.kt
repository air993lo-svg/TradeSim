package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.performSignOut
import com.example.data.MarketDataRepository
import com.example.data.TradingRepository
import com.example.model.OrderStatus
import com.example.ui.screens.AssetDetailScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MarketsScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.TradeScreen
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldSoft
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TradeSimTheme
import com.example.viewmodel.AppTab
import com.example.viewmodel.DataUiState
import com.example.viewmodel.TradeSimViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TradeSimTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = { /* Stay on AuthScreen with visible button */ },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            val viewModel: TradeSimViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        TradeSimViewModel(
                            tradingRepo = TradingRepository(db),
                            marketRepo = MarketDataRepository(app),
                            currentUserId = user.uid,
                            userEmail = user.email.orEmpty(),
                            userDisplayName = user.displayName.orEmpty(),
                            appContext = app
                        )
                    }
                }
            )

            TradeSimScaffold(
                viewModel = viewModel,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty(),
                onSignOut = {
                    performSignOut(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}

private data class NavItem(
    val tab: AppTab,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector
)

private val mainNavItems = listOf(
    NavItem(AppTab.HOME, Icons.Filled.Home, Icons.Outlined.Home),
    NavItem(AppTab.MARKETS, Icons.Filled.ShowChart, Icons.Outlined.ShowChart),
    NavItem(AppTab.TRADE, Icons.Filled.SwapHoriz, Icons.Outlined.SwapHoriz),
    NavItem(AppTab.PORTFOLIO, Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavItem(AppTab.PROFILE, Icons.Filled.Person, Icons.Outlined.Person)
)

@Composable
private fun TradeSimScaffold(
    viewModel: TradeSimViewModel,
    userEmail: String,
    userDisplayName: String,
    onSignOut: () -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val detailSymbol by viewModel.detailSymbol.collectAsStateWithLifecycle()
    val tradeSymbol by viewModel.tradeSymbol.collectAsStateWithLifecycle()
    val tradeSide by viewModel.tradeSide.collectAsStateWithLifecycle()

    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val allAssets by viewModel.allAssets.collectAsStateWithLifecycle()
    val filteredAssets by viewModel.filteredAssets.collectAsStateWithLifecycle()
    val pagedAssets by viewModel.pagedAssets.collectAsStateWithLifecycle()
    val directoryInfo by viewModel.directoryInfo.collectAsStateWithLifecycle()
    val isSyncingDirectory by viewModel.isSyncingDirectory.collectAsStateWithLifecycle()

    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val quoteErrors by viewModel.quoteErrors.collectAsStateWithLifecycle()
    val rateLimitCooldownUntilMillis by viewModel.rateLimitCooldownUntilMillis.collectAsStateWithLifecycle()
    val lastSyncMillis by viewModel.lastSyncMillis.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingPrices.collectAsStateWithLifecycle()
    val marketSession by viewModel.marketSession.collectAsStateWithLifecycle()
    val easternTimeLabel by viewModel.easternTimeLabel.collectAsStateWithLifecycle()

    val metrics by viewModel.portfolioMetrics.collectAsStateWithLifecycle()
    val tradingStats by viewModel.tradingStats.collectAsStateWithLifecycle()
    val allocationSlices by viewModel.allocationSlices.collectAsStateWithLifecycle()
    val selectedWatchlistId by viewModel.selectedWatchlistId.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()

    val detailChartState by viewModel.chartState.collectAsStateWithLifecycle()
    val tradeChartState by viewModel.tradeChartState.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmittingOrder.collectAsStateWithLifecycle()
    val isResetting by viewModel.isResettingAccount.collectAsStateWithLifecycle()

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val positionsState by viewModel.positionsState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val customWatchlistsState by viewModel.customWatchlistsState.collectAsStateWithLifecycle()
    val priceAlertsState by viewModel.priceAlertsState.collectAsStateWithLifecycle()
    val snapshotsState by viewModel.snapshotsState.collectAsStateWithLifecycle()

    val profile = (profileState as? DataUiState.Success)?.data
    val positions = (positionsState as? DataUiState.Success)?.data.orEmpty()
    val orders = (ordersState as? DataUiState.Success)?.data.orEmpty()
    val pendingOrders = orders.filter { it.orderStatus() == OrderStatus.PENDING }
    val transactions = (transactionsState as? DataUiState.Success)?.data.orEmpty()
    val watchlist = (watchlistState as? DataUiState.Success)?.data.orEmpty()
    val customWatchlists = (customWatchlistsState as? DataUiState.Success)?.data.orEmpty()
    val priceAlerts = (priceAlertsState as? DataUiState.Success)?.data.orEmpty()
    val snapshots = (snapshotsState as? DataUiState.Success)?.data.orEmpty()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val openDetailAsset = detailSymbol?.let { sym -> viewModel.marketRepo.findBySymbol(sym) }
    if (openDetailAsset != null) {
        val watched = watchlist.any { it.symbol.equals(openDetailAsset.symbol, ignoreCase = true) }
        val pos = positions.firstOrNull { it.symbol.equals(openDetailAsset.symbol, ignoreCase = true) }
        AssetDetailScreen(
            asset = openDetailAsset,
            quote = quotes[openDetailAsset.symbol],
            quoteError = quoteErrors[openDetailAsset.symbol],
            position = pos,
            chartState = detailChartState,
            isWatchlisted = watched,
            customWatchlists = customWatchlists,
            onBack = { viewModel.closeAssetDetail() },
            onToggleWatchlist = { viewModel.toggleWatchlist(openDetailAsset) },
            onToggleInCustomWatchlist = { wl, sym -> viewModel.toggleInCustomWatchlist(wl, sym) },
            onCreateCustomWatchlist = { name -> viewModel.createCustomWatchlist(name) },
            onCreatePriceAlert = { target, cond -> viewModel.createPriceAlert(openDetailAsset, target, cond) },
            onTimeframeChange = { viewModel.setDetailTimeframe(it) },
            onChartTypeChange = { viewModel.setDetailChartType(it) },
            onTrade = { side -> viewModel.openTradeFor(openDetailAsset.symbol, side) }
        )
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas)
    ) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = ObsidianCanvas,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SlateSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        mainNavItems.forEach { item ->
                            val selected = selectedTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.activeIcon else item.inactiveIcon,
                                        contentDescription = item.tab.label
                                    )
                                },
                                label = { Text(item.tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = BullEmerald,
                                    selectedTextColor = BullEmerald,
                                    indicatorColor = BullEmeraldSoft,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SlateSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        mainNavItems.forEach { item ->
                            val selected = selectedTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.activeIcon else item.inactiveIcon,
                                        contentDescription = item.tab.label
                                    )
                                },
                                label = { Text(item.tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = BullEmerald,
                                    selectedTextColor = BullEmerald,
                                    indicatorColor = BullEmeraldSoft,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        AppTab.HOME -> HomeScreen(
                            displayName = profile?.displayName ?: userDisplayName,
                            metrics = metrics,
                            allAssets = allAssets,
                            quotes = quotes,
                            quoteErrors = quoteErrors,
                            watchlist = watchlist,
                            customWatchlists = customWatchlists,
                            selectedWatchlistId = selectedWatchlistId,
                            priceAlerts = priceAlerts,
                            pendingOrders = pendingOrders,
                            directoryInfo = directoryInfo,
                            isSyncingDirectory = isSyncingDirectory,
                            marketSession = marketSession,
                            easternTimeLabel = easternTimeLabel,
                            lastSyncMillis = lastSyncMillis,
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.refreshMarketsNow() },
                            onSyncDirectory = { viewModel.syncNasdaqDirectoryNow() },
                            onSelectWatchlist = { viewModel.selectHomeWatchlist(it) },
                            onOpenAsset = { viewModel.openAssetDetail(it) },
                            onQuickTrade = { sym, side -> viewModel.openTradeFor(sym, side) },
                            onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                            onGoToMarkets = { viewModel.selectTab(AppTab.MARKETS) },
                            onGoToAlerts = { viewModel.selectTab(AppTab.PROFILE) },
                            onCancelOrder = { viewModel.cancelOrder(it) }
                        )

                        AppTab.MARKETS -> MarketsScreen(
                            filters = filters,
                            pagedAssets = pagedAssets,
                            totalFilteredCount = filteredAssets.size,
                            quotes = quotes,
                            quoteErrors = quoteErrors,
                            rateLimitCooldownUntilMillis = rateLimitCooldownUntilMillis,
                            watchlist = watchlist,
                            directoryInfo = directoryInfo,
                            isSyncingDirectory = isSyncingDirectory,
                            lastSyncMillis = lastSyncMillis,
                            isRefreshing = isRefreshing,
                            onUpdateFilters = { transform -> viewModel.updateFilters(transform) },
                            onResetFilters = { viewModel.resetFilters() },
                            onLoadMore = { viewModel.loadMoreAssets() },
                            onSyncDirectory = { viewModel.syncNasdaqDirectoryNow() },
                            onRefresh = { viewModel.refreshMarketsNow() },
                            onOpenAsset = { viewModel.openAssetDetail(it) },
                            onToggleWatchlist = { viewModel.toggleWatchlist(it) }
                        )

                        AppTab.TRADE -> TradeScreen(
                            selectedSymbol = tradeSymbol,
                            selectedSide = tradeSide,
                            allAssets = allAssets,
                            quotes = quotes,
                            quoteError = quoteErrors[tradeSymbol.uppercase()],
                            profile = profile,
                            positions = positions,
                            pendingOrders = pendingOrders,
                            chartState = tradeChartState,
                            isSubmitting = isSubmitting,
                            onSelectSymbol = { viewModel.setTradeSymbol(it) },
                            onSelectSide = { viewModel.setTradeSide(it) },
                            onOpenDetail = { viewModel.openAssetDetail(it) },
                            onSubmitOrder = { asset, side, type, qty, limit ->
                                viewModel.submitOrder(asset, side, type, qty, limit)
                            },
                            onCancelOrder = { viewModel.cancelOrder(it) }
                        )

                        AppTab.PORTFOLIO -> PortfolioScreen(
                            metrics = metrics,
                            tradingStats = tradingStats,
                            allocationSlices = allocationSlices,
                            positions = positions,
                            orders = orders,
                            transactions = transactions,
                            snapshots = snapshots,
                            quotes = quotes,
                            onOpenAsset = { viewModel.openAssetDetail(it) },
                            onTradeAsset = { sym, side -> viewModel.openTradeFor(sym, side) },
                            onCancelOrder = { viewModel.cancelOrder(it) }
                        )

                        AppTab.PROFILE -> ProfileScreen(
                            displayName = profile?.displayName ?: userDisplayName,
                            email = profile?.email ?: userEmail,
                            metrics = metrics,
                            totalTrades = transactions.size,
                            directoryInfo = directoryInfo,
                            isSyncingDirectory = isSyncingDirectory,
                            customWatchlists = customWatchlists,
                            priceAlerts = priceAlerts,
                            notificationsEnabled = notificationsEnabled,
                            providers = viewModel.marketRepo.getProviderSummary(),
                            isResetting = isResetting,
                            onToggleNotifications = { viewModel.setNotificationsEnabled(it) },
                            onSyncDirectory = { viewModel.syncNasdaqDirectoryNow() },
                            onCreateCustomWatchlist = { viewModel.createCustomWatchlist(it) },
                            onDeleteCustomWatchlist = { viewModel.deleteCustomWatchlist(it) },
                            onToggleAlertActive = { viewModel.toggleAlertActive(it) },
                            onDeleteAlert = { viewModel.deleteAlert(it) },
                            onResetAccount = { viewModel.resetPaperAccount() },
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}
