package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AllocationSlice
import com.example.model.AssetQuote
import com.example.model.OrderSide
import com.example.model.OrderStatus
import com.example.model.PortfolioMetrics
import com.example.model.PortfolioSnapshot
import com.example.model.Position
import com.example.model.TradeOrder
import com.example.model.TradingStats
import com.example.model.TransactionRecord
import com.example.model.UserProfile
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.ChangePill
import com.example.ui.components.LogoAttributionFooter
import com.example.ui.components.PaperSimPill
import com.example.ui.components.PortfolioAllocationChart
import com.example.ui.components.PortfolioPerformanceChart
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BearRed
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.monoStyle
import com.example.util.Formatters

@Composable
fun PortfolioScreen(
    metrics: PortfolioMetrics,
    tradingStats: TradingStats,
    allocationSlices: List<AllocationSlice>,
    positions: List<Position>,
    orders: List<TradeOrder>,
    transactions: List<TransactionRecord>,
    snapshots: List<PortfolioSnapshot>,
    quotes: Map<String, AssetQuote>,
    onOpenAsset: (String) -> Unit,
    onTradeAsset: (String, OrderSide) -> Unit,
    onCancelOrder: (String) -> Unit
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Positions (${positions.size})", "Orders (${orders.size})", "History (${transactions.size})")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Portfolio", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                PaperSimPill()
            }
        }

        // Performance Chart Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Total Virtual Value (USD)", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Text(
                            text = Formatters.formatCurrency(metrics.totalValue),
                            style = monoStyle(28f, FontWeight.Bold, -0.6f),
                            color = TextPrimary
                        )
                    }
                    ChangePill(changePercent = metrics.totalReturnPercent)
                }
                Spacer(modifier = Modifier.height(12.dp))
                PortfolioPerformanceChart(
                    snapshots = snapshots,
                    currentTotalValue = metrics.totalValue,
                    initialBalance = UserProfile.INITIAL_VIRTUAL_BALANCE
                )
            }
        }

        // Breakdown Stats Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PortfolioStatBox("Virtual Cash (USD)", Formatters.formatCurrency(metrics.cashBalance), TextPrimary, Modifier.weight(1f))
                    PortfolioStatBox("Invested Value", Formatters.formatCurrency(metrics.investedValue), TextPrimary, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PortfolioStatBox(
                        "Unrealized P&L",
                        Formatters.formatSignedCurrency(metrics.unrealizedPnL),
                        if (metrics.unrealizedPnL >= 0) BullEmerald else BearRed,
                        Modifier.weight(1f)
                    )
                    PortfolioStatBox(
                        "Realized P&L",
                        Formatters.formatSignedCurrency(metrics.realizedPnL),
                        if (metrics.realizedPnL >= 0) BullEmerald else BearRed,
                        Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PortfolioStatBox(
                        "Daily P&L",
                        Formatters.formatSignedCurrency(metrics.dailyPnL),
                        if (metrics.dailyPnL >= 0) BullEmerald else BearRed,
                        Modifier.weight(1f)
                    )
                    PortfolioStatBox(
                        "Sim. Fees Paid",
                        Formatters.formatCurrency(metrics.totalFeesPaid),
                        TextSecondary,
                        Modifier.weight(1f)
                    )
                }
            }
        }

        // Asset Allocation Donut Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Asset Allocation", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                PortfolioAllocationChart(slices = allocationSlices)
            }
        }

        // Trading Statistics Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Trading Statistics", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total Trades (Buy / Sell)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(
                        "${tradingStats.totalTrades} (${tradingStats.buyCount} / ${tradingStats.sellCount})",
                        style = monoStyle(12.5f, FontWeight.SemiBold),
                        color = TextPrimary
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Wins / Losses", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(
                        "${tradingStats.winningTrades}W / ${tradingStats.losingTrades}L",
                        style = monoStyle(12.5f, FontWeight.SemiBold),
                        color = TextPrimary
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Win Rate", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(
                        String.format(java.util.Locale.US, "%.1f%%", tradingStats.winRatePercent),
                        style = monoStyle(12.5f, FontWeight.SemiBold),
                        color = if (tradingStats.winRatePercent >= 50.0) BullEmerald else TextPrimary
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Avg Realized P&L / Close", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(
                        Formatters.formatSignedCurrency(tradingStats.averagePnLPerTrade),
                        style = monoStyle(12.5f, FontWeight.SemiBold),
                        color = if (tradingStats.averagePnLPerTrade >= 0) BullEmerald else BearRed
                    )
                }
                if (tradingStats.bestSymbol != null || tradingStats.worstSymbol != null) {
                    HorizontalDivider(color = HairlineBorder.copy(alpha = 0.5f))
                }
                tradingStats.bestSymbol?.let { sym ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Best Asset", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            "$sym ${Formatters.formatSignedCurrency(tradingStats.bestPnL)}",
                            style = monoStyle(12.5f, FontWeight.SemiBold),
                            color = if (tradingStats.bestPnL >= 0) BullEmerald else BearRed
                        )
                    }
                }
                tradingStats.worstSymbol?.let { sym ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Worst Asset", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            "$sym ${Formatters.formatSignedCurrency(tradingStats.worstPnL)}",
                            style = monoStyle(12.5f, FontWeight.SemiBold),
                            color = if (tradingStats.worstPnL >= 0) BullEmerald else BearRed
                        )
                    }
                }
            }
        }

        // Sub-navigation Tabs
        item {
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = SlateSurface,
                contentColor = AccentCyan,
                indicator = { tabPositions ->
                    if (selectedTabIndex < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                            color = AccentCyan
                        )
                    }
                },
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTabIndex == idx,
                        onClick = { selectedTabIndex = idx },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selectedTabIndex == idx) AccentCyan else TextSecondary
                            )
                        }
                    )
                }
            }
        }

        when (selectedTabIndex) {
            0 -> {
                if (positions.isEmpty()) {
                    item {
                        EmptyPortfolioCard("No open positions yet", "Execute a market or limit buy order in Trade to build your virtual portfolio.")
                    }
                } else {
                    items(positions, key = { it.symbol }) { pos ->
                        val livePrice = quotes[pos.symbol]?.price ?: pos.averageCost
                        val mktVal = pos.quantity * livePrice
                        val cost = pos.quantity * pos.averageCost
                        val pnl = mktVal - cost
                        val pnlPct = if (cost > 0) (pnl / cost) * 100.0 else 0.0
                        val pnlColor = if (pnl >= 0) BullEmerald else BearRed

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SlateSurface)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                                .clickable { onOpenAsset(pos.symbol) }
                                .padding(14.dp)
                                .testTag("position_card_${pos.symbol}")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AssetLogoAvatar(symbol = pos.symbol, category = pos.assetCategory())
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pos.symbol, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                    Text(
                                        text = "${Formatters.formatQuantity(pos.quantity)} shares • Avg ${Formatters.formatPrice(pos.averageCost)}",
                                        style = monoStyle(11f),
                                        color = TextSecondary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(Formatters.formatCurrency(mktVal), style = monoStyle(14.5f, FontWeight.Bold), color = TextPrimary)
                                    Text(
                                        text = "${Formatters.formatSignedCurrency(pnl)} (${Formatters.formatPercent(pnlPct)})",
                                        style = monoStyle(11f, FontWeight.SemiBold),
                                        color = pnlColor
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (quotes[pos.symbol] != null) "Market: ${Formatters.formatPrice(livePrice)}" else "Offline / quote unavailable (avg cost used)",
                                    style = monoStyle(11.5f),
                                    color = TextMuted
                                )
                                OutlinedButton(
                                    onClick = { onTradeAsset(pos.symbol, OrderSide.SELL) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Trade / Sell", style = MaterialTheme.typography.labelLarge, color = BearRed)
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (orders.isEmpty()) {
                    item { EmptyPortfolioCard("No orders recorded", "Your market and limit orders will appear here.") }
                } else {
                    items(orders, key = { it.id }) { order ->
                        val isBuy = order.orderSide() == OrderSide.BUY
                        val statusColor = when (order.orderStatus()) {
                            OrderStatus.FILLED -> BullEmerald
                            OrderStatus.PENDING -> WarningAmber
                            OrderStatus.CANCELLED -> TextMuted
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SlateSurface)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssetLogoAvatar(
                                symbol = order.symbol,
                                category = order.assetCategory(),
                                size = 36.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "${order.side} ${order.symbol}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isBuy) BullEmerald else BearRed
                                    )
                                    Text(
                                        "${order.orderType} • ${order.status}",
                                        style = monoStyle(10f, FontWeight.Bold),
                                        color = statusColor
                                    )
                                }
                                val displayPrice = order.executedPrice ?: order.limitPrice ?: 0.0
                                Text(
                                    "${Formatters.formatQuantity(order.quantity)} @ ${Formatters.formatPrice(displayPrice)} • ${order.provider}",
                                    style = monoStyle(11f),
                                    color = TextSecondary
                                )
                                Text(
                                    Formatters.formatDateTime(order.createdAtMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            if (order.orderStatus() == OrderStatus.PENDING) {
                                OutlinedButton(
                                    onClick = { onCancelOrder(order.id) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Cancel", color = BearRed)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                if (transactions.isEmpty()) {
                    item { EmptyPortfolioCard("No executed trades yet", "Every completed virtual buy and sell is logged immutably here.") }
                } else {
                    items(transactions, key = { it.id }) { tx ->
                        val isBuy = tx.orderSide() == OrderSide.BUY
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SlateSurface)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssetLogoAvatar(
                                symbol = tx.symbol,
                                category = tx.assetCategory(),
                                size = 36.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${tx.side} ${Formatters.formatQuantity(tx.quantity)} ${tx.symbol}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isBuy) BullEmerald else BearRed
                                )
                                Text(
                                    "Fill @ ${Formatters.formatPrice(tx.price)} • Fee ${Formatters.formatCurrency(tx.fee)}",
                                    style = monoStyle(11f),
                                    color = TextSecondary
                                )
                                Text(
                                    "${Formatters.formatDateTime(tx.createdAtMillis)} • ${tx.provider}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    Formatters.formatCurrency(tx.netAmount),
                                    style = monoStyle(13.5f, FontWeight.Bold),
                                    color = TextPrimary
                                )
                                if (!isBuy) {
                                    Text(
                                        "P&L ${Formatters.formatSignedCurrency(tx.realizedPnL)}",
                                        style = monoStyle(11f, FontWeight.SemiBold),
                                        color = if (tx.realizedPnL >= 0) BullEmerald else BearRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { LogoAttributionFooter() }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun PortfolioStatBox(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SlateSurface)
            .border(1.dp, HairlineBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextMuted)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = monoStyle(14.5f, FontWeight.Bold), color = valueColor)
    }
}

@Composable
private fun EmptyPortfolioCard(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SlateSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}
