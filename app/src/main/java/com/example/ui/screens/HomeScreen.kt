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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AssetQuote
import com.example.model.MarketAsset
import com.example.model.MarketCatalog
import com.example.model.OrderSide
import com.example.model.OrderStatus
import com.example.model.PortfolioMetrics
import com.example.model.TradeOrder
import com.example.model.WatchlistItem
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.ChangePill
import com.example.ui.components.DataStatusBadge
import com.example.ui.components.MarketAssetRow
import com.example.ui.components.PaperSimPill
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BearRed
import com.example.ui.theme.BullEmerald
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

@Composable
fun HomeScreen(
    displayName: String,
    metrics: PortfolioMetrics,
    quotes: Map<String, AssetQuote>,
    watchlist: List<WatchlistItem>,
    pendingOrders: List<TradeOrder>,
    lastSyncMillis: Long,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenAsset: (String) -> Unit,
    onQuickTrade: (String, OrderSide) -> Unit,
    onToggleWatchlist: (MarketAsset) -> Unit,
    onGoToMarkets: () -> Unit,
    onCancelOrder: (String) -> Unit
) {
    val watchedSymbols = watchlist.map { it.symbol }.toSet()
    val movers = MarketCatalog.defaultAssets
        .sortedByDescending { kotlin.math.abs(quotes[it.symbol]?.changePercent ?: 0.0) }
        .take(6)

    val watchedAssets = watchlist.mapNotNull { MarketCatalog.findBySymbol(it.symbol) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Brand & Sync Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TradeSim",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (lastSyncMillis > 0L) "Feed synced ${Formatters.formatTimestamp(lastSyncMillis)}"
                        else "Connecting to public market feeds…",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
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
                                contentDescription = "Refresh market prices",
                                tint = TextSecondary
                            )
                        }
                    }
                }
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
                        Brush.linearGradient(
                            colors = listOf(SlateElevated, SlateSurface)
                        )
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
                            text = "${displayName.ifBlank { "Trader" }}'s Virtual Equity",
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
                            label = "Buying Power",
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
                            Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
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
                            Text("Explore Markets", color = TextPrimary)
                        }
                    }
                }
            }
        }

        // Top Movers Carousel
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Market Movers",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "24H / Day Change",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(movers, key = { it.symbol }) { asset ->
                    val q = quotes[asset.symbol]
                    MoverChipCard(
                        asset = asset,
                        quote = q,
                        onClick = { onOpenAsset(asset.symbol) }
                    )
                }
            }
        }

        // Pending Limit Orders if any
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

        // Watchlist Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Your Watchlist",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "${watchedAssets.size} tracked",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
            }
        }

        if (watchedAssets.isEmpty()) {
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
                    Text("No watchlisted assets yet", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(
                        "Star any stock, ETF, bond, or crypto in Markets to track it here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(watchedAssets, key = { it.symbol }) { asset ->
                MarketAssetRow(
                    asset = asset,
                    quote = quotes[asset.symbol],
                    isWatchlisted = asset.symbol in watchedSymbols,
                    onClick = { onOpenAsset(asset.symbol) },
                    onToggleWatchlist = { onToggleWatchlist(asset) }
                )
            }
        }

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
    val price = quote?.price ?: asset.referencePrice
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
            AssetLogoAvatar(symbol = asset.symbol, category = asset.category, modifier = Modifier.size(32.dp))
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
            text = Formatters.formatPrice(price),
            style = monoStyle(13.5f, FontWeight.SemiBold),
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        ChangePill(changePercent = pct)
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
