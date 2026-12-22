package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AlertStatus
import com.example.model.AssetQuote
import com.example.model.CustomWatchlist
import com.example.model.DirectorySyncInfo
import com.example.model.MarketAsset
import com.example.model.MarketSessionStatus
import com.example.model.OrderSide
import com.example.model.PortfolioMetrics
import com.example.model.PriceAlert
import com.example.model.QuoteFetchFailure
import com.example.model.TradeOrder
import com.example.model.WatchlistItem
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.ChangePill
import com.example.ui.components.DataStatusBadge
import com.example.ui.components.FallbackDirectoryBanner
import com.example.ui.components.LogoAttributionFooter
import com.example.ui.components.MarketAssetRow
import com.example.ui.components.NasdaqSessionBadge
import com.example.ui.components.PaperSimPill
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BearRed
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldSoft
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.monoStyle
import com.example.util.Formatters
import com.example.util.NasdaqMarketClock

@Composable
fun HomeScreen(
    displayName: String,
    metrics: PortfolioMetrics,
    allAssets: List<MarketAsset>,
    quotes: Map<String, AssetQuote>,
    quoteErrors: Map<String, QuoteFetchFailure>,
    watchlist: List<WatchlistItem>,
    customWatchlists: List<CustomWatchlist>,
    selectedWatchlistId: String?,
    priceAlerts: List<PriceAlert>,
    pendingOrders: List<TradeOrder>,
    directoryInfo: DirectorySyncInfo,
    isSyncingDirectory: Boolean,
    marketSession: MarketSessionStatus,
    easternTimeLabel: String,
    lastSyncMillis: Long,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSyncDirectory: () -> Unit,
    onSelectWatchlist: (String?) -> Unit,
    onOpenAsset: (String) -> Unit,
    onQuickTrade: (String, OrderSide) -> Unit,
    onToggleWatchlist: (MarketAsset) -> Unit,
    onGoToMarkets: () -> Unit,
    onGoToAlerts: () -> Unit,
    onCancelOrder: (String) -> Unit
) {
    val assetIndex = remember(allAssets) { allAssets.associateBy { it.symbol.uppercase() } }
    val watchedSymbols = remember(watchlist) { watchlist.map { it.symbol.uppercase() }.toSet() }
    val activeAlerts = remember(priceAlerts) { priceAlerts.filter { it.alertStatus() == AlertStatus.ACTIVE } }

    val featuredSymbols = remember {
        listOf("AAPL", "MSFT", "NVDA", "GOOGL", "AMZN", "META", "TSLA", "AVGO", "QQQ", "TLT")
    }
    val movers = remember(assetIndex, quotes) {
        val withQuotes = featuredSymbols
            .mapNotNull { assetIndex[it] }
            .sortedByDescending { kotlin.math.abs(quotes[it.symbol]?.changePercent ?: 0.0) }
        if (withQuotes.isNotEmpty()) withQuotes.take(8) else allAssets.take(8)
    }

    val displayedWatchlistAssets = remember(selectedWatchlistId, watchlist, customWatchlists, assetIndex) {
        if (selectedWatchlistId == null) {
            watchlist.mapNotNull { assetIndex[it.symbol.uppercase()] }
        } else {
            val custom = customWatchlists.firstOrNull { it.id == selectedWatchlistId }
            custom?.symbols?.mapNotNull { assetIndex[it.uppercase()] }.orEmpty()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Brand & Refresh
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TradeSim",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (lastSyncMillis > 0L) {
                            "${directoryInfo.totalCount} Nasdaq listings • Synced ${Formatters.formatTimestamp(lastSyncMillis)}"
                        } else {
                            "${directoryInfo.totalCount} Nasdaq listings • Offline / awaiting delayed quotes"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PaperSimPill()
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier.testTag("home_refresh_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = AccentCyan
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh Nasdaq quotes",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Nasdaq Market Session Clock Banner
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NasdaqSessionBadge(session = marketSession, easternTimeLabel = easternTimeLabel)
                Text(
                    text = NasdaqMarketClock.sessionDetail(marketSession),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Fallback Directory Warning Banner
        if (!directoryInfo.isLiveDirectory) {
            item {
                FallbackDirectoryBanner(
                    totalCount = directoryInfo.totalCount,
                    errorMessage = directoryInfo.lastErrorMessage,
                    isSyncing = isSyncingDirectory,
                    onRetry = onSyncDirectory
                )
            }
        }

        // Hero Portfolio Equity Card
        item {
            val isUp = metrics.totalReturnPnL >= 0.0
            val pnlColor = if (isUp) BullEmerald else BearRed
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(colors = listOf(SlateElevated, SlateSurface))
                    )
                    .border(1.dp, HairlineBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${displayName.ifBlank { "Trader" }}'s Virtual Equity (USD)",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                        ChangePill(changePercent = metrics.totalReturnPercent)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = Formatters.formatCurrency(metrics.totalValue),
                        style = monoStyle(32f, FontWeight.Bold, -0.8f),
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "All-time: ${Formatters.formatSignedCurrency(metrics.totalReturnPnL)}",
                            style = monoStyle(12f, FontWeight.SemiBold),
                            color = pnlColor
                        )
                        Text(
                            text = "Today: ${Formatters.formatSignedCurrency(metrics.dailyPnL)}",
                            style = monoStyle(12f, FontWeight.Medium),
                            color = if (metrics.dailyPnL >= 0) BullEmerald else BearRed
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricMiniCard(
                            label = "Buying Power (USD)",
                            value = Formatters.formatCurrency(metrics.cashBalance),
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniCard(
                            label = "Invested",
                            value = Formatters.formatCurrency(metrics.investedValue),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onQuickTrade("AAPL", OrderSide.BUY) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BullEmerald,
                                contentColor = TextOnAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_quick_trade_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Trade Now", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onGoToMarkets,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_explore_markets_button")
                        ) {
                            Text("Nasdaq Markets", color = TextPrimary)
                        }
                    }
                }
            }
        }

        // Active Price Alerts Summary Strip
        if (activeAlerts.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentBlue.copy(alpha = 0.12f))
                        .border(1.dp, AccentBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onGoToAlerts)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("home_alerts_summary"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${activeAlerts.size} active price ${if (activeAlerts.size == 1) "alert" else "alerts"} watching",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    Text("Manage", style = MaterialTheme.typography.labelLarge, color = AccentBlue)
                }
            }
        }

        // Top Nasdaq Movers Carousel
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Nasdaq Movers",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Delayed Public Feed",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(movers, key = { it.symbol }) { asset ->
                    MoverChipCard(
                        asset = asset,
                        quote = quotes[asset.symbol],
                        onClick = { onOpenAsset(asset.symbol) }
                    )
                }
            }
        }

        // Pending Limit Orders
        if (pendingOrders.isNotEmpty()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Open Limit Orders (${pendingOrders.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
            }
            items(pendingOrders.take(3), key = { it.id }) { order ->
                PendingOrderCompactRow(order = order, onCancel = { onCancelOrder(order.id) })
            }
        }

        // Watchlist Header & Switcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Your Watchlists",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "${displayedWatchlistAssets.size} tracked",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedWatchlistId == null,
                        onClick = { onSelectWatchlist(null) },
                        label = { Text("Starred (${watchlist.size})", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BullEmeraldSoft,
                            selectedLabelColor = BullEmerald,
                            containerColor = SlateSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedWatchlistId == null,
                            borderColor = HairlineBorder,
                            selectedBorderColor = BullEmerald.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.testTag("home_watchlist_starred")
                    )
                }
                items(customWatchlists, key = { it.id }) { customWl ->
                    val selected = selectedWatchlistId == customWl.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectWatchlist(customWl.id) },
                        label = { Text("${customWl.name} (${customWl.symbols.size})", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BullEmeraldSoft,
                            selectedLabelColor = BullEmerald,
                            containerColor = SlateSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = HairlineBorder,
                            selectedBorderColor = BullEmerald.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.testTag("home_watchlist_${customWl.id}")
                    )
                }
            }
        }

        if (displayedWatchlistAssets.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SlateSurface)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = TextMuted, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No securities in this watchlist", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        "Star any Nasdaq stock or ETF in Markets, or add symbols from an asset page.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(displayedWatchlistAssets, key = { it.symbol }) { asset ->
                MarketAssetRow(
                    asset = asset,
                    quote = quotes[asset.symbol],
                    quoteError = quoteErrors[asset.symbol],
                    isWatchlisted = asset.symbol.uppercase() in watchedSymbols,
                    onClick = { onOpenAsset(asset.symbol) },
                    onToggleWatchlist = { onToggleWatchlist(asset) }
                )
            }
        }

        item { LogoAttributionFooter() }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun MetricMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianCanvas.copy(alpha = 0.65f))
            .border(1.dp, HairlineBorder.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextMuted)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = monoStyle(14.5f, FontWeight.Bold), color = TextPrimary)
    }
}

@Composable
private fun MoverChipCard(
    asset: MarketAsset,
    quote: AssetQuote?,
    onClick: () -> Unit
) {
    val hasQuote = quote != null && quote.price > 0.0
    val pct = quote?.changePercent ?: 0.0
    Column(
        modifier = Modifier
            .width(142.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SlateSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("mover_card_${asset.symbol}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssetLogoAvatar(symbol = asset.symbol, category = asset.category, size = 32.dp)
            if (quote != null) DataStatusBadge(status = quote.dataStatus)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = asset.symbol,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
            maxLines = 1
        )
        Text(
            text = asset.name,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasQuote) Formatters.formatPrice(quote!!.price) else "—",
            style = monoStyle(13.5f, FontWeight.SemiBold),
            color = if (hasQuote) TextPrimary else TextMuted
        )
        Spacer(modifier = Modifier.height(4.dp))
        if (hasQuote) {
            ChangePill(changePercent = pct)
        } else {
            Text(
                text = if (asset.isEtf) "ETF" else "NASDAQ",
                style = monoStyle(9.5f, FontWeight.Medium),
                color = TextMuted
            )
        }
    }
}

@Composable
fun PendingOrderCompactRow(
    order: TradeOrder,
    onCancel: () -> Unit
) {
    val isBuy = order.orderSide() == OrderSide.BUY
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SlateSurface)
            .border(1.dp, WarningAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssetLogoAvatar(
            symbol = order.symbol,
            category = order.assetCategory(),
            size = 34.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${order.side} ${order.symbol}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isBuy) BullEmerald else BearRed
                )
                Text(
                    text = "LIMIT ${order.orderStatus().label.uppercase()}",
                    style = monoStyle(9.5f, FontWeight.Bold),
                    color = WarningAmber
                )
            }
            Text(
                text = "${Formatters.formatQuantity(order.quantity)} @ ${Formatters.formatPrice(order.limitPrice ?: 0.0)}",
                style = monoStyle(12f),
                color = TextSecondary
            )
        }
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("cancel_order_${order.id}")
        ) {
            Text("Cancel", style = MaterialTheme.typography.labelLarge, color = BearRed)
        }
    }
}
