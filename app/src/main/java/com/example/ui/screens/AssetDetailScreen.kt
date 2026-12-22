package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AssetQuote
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.OrderSide
import com.example.model.Position
import com.example.ui.components.ChangePill
import com.example.ui.components.DataStatusBadge
import com.example.ui.components.InteractiveMarketChart
import com.example.ui.components.TradingViewEmbedChart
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
import com.example.viewmodel.ChartState

@Composable
fun AssetDetailScreen(
    asset: MarketAsset,
    quote: AssetQuote?,
    position: Position?,
    chartState: ChartState,
    isWatchlisted: Boolean,
    onBack: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onTimeframeChange: (ChartTimeframe) -> Unit,
    onChartTypeChange: (ChartType) -> Unit,
    onTrade: (OrderSide) -> Unit
) {
    BackHandler { onBack() }

    val price = quote?.price ?: asset.referencePrice
    val change = quote?.change ?: 0.0
    val changePct = quote?.changePercent ?: 0.0
    val isPos = changePct >= 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(asset.symbol, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    DataStatusBadge(status = quote?.dataStatus ?: DataStatus.REFERENCE)
                }
                Text(
                    "${asset.name} • ${asset.exchange} • ${quote?.marketSession?.label ?: "Closed"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = onToggleWatchlist,
                modifier = Modifier.testTag("detail_watchlist_toggle")
            ) {
                Icon(
                    imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Toggle watchlist",
                    tint = if (isWatchlisted) WarningAmber else TextSecondary
                )
            }
        }

        // Main Scrollable Content
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Price Header
            item {
                Column {
                    Text(
                        text = Formatters.formatPrice(price),
                        style = monoStyle(34f, FontWeight.Bold, -0.8f),
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = Formatters.formatSignedCurrency(change),
                            style = monoStyle(13.5f, FontWeight.SemiBold),
                            color = if (isPos) BullEmerald else BearRed
                        )
                        ChangePill(changePercent = changePct)
                        Text(
                            text = "${quote?.provider ?: "Reference"} • ${Formatters.formatTimestamp(quote?.lastUpdatedMillis ?: 0L)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            // Chart Type Selector (Candles / Line / Area / TV Widget)
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ChartType.entries) { type ->
                        val active = chartState.chartType == type
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) AccentCyan.copy(alpha = 0.16f) else SlateSurface)
                                .border(1.dp, if (active) AccentCyan else HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable { onChartTypeChange(type) }
                                .padding(horizontal = 14.dp)
                                .testTag("chart_type_${type.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) AccentCyan else TextSecondary
                            )
                        }
                    }
                }
            }

            // Chart Container
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SlateSurface)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(10.dp)
                ) {
                    if (chartState.chartType == ChartType.TRADINGVIEW) {
                        Text(
                            text = "TradingView Widget (${asset.tradingViewSymbol}) • Official Embed",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentCyan,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        TradingViewEmbedChart(
                            tradingViewSymbol = asset.tradingViewSymbol,
                            interval = chartState.timeframe.tradingViewInterval,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(310.dp)
                        )
                    } else {
                        if (chartState.isOfflineFallback) {
                            Text(
                                text = "Offline Preview — Connect to internet for real OHLCV candles",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        } else if (chartState.providerName.isNotEmpty()) {
                            Text(
                                text = "Source: ${chartState.providerName} • Pinch to zoom, drag to inspect",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        InteractiveMarketChart(
                            candles = chartState.candles,
                            chartType = chartState.chartType,
                            timeframe = chartState.timeframe,
                            isLoading = chartState.isLoading,
                            showOhlcHeader = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // All 9 Requested Timeframes: 1m, 5m, 15m, 30m, 1h, 4h, 1d, 1w, 1M
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChartTimeframe.entries) { tf ->
                            val selected = chartState.timeframe == tf
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) BullEmerald.copy(alpha = 0.2f) else SlateElevated)
                                    .border(1.dp, if (selected) BullEmerald else HairlineBorder, RoundedCornerShape(8.dp))
                                    .clickable { onTimeframeChange(tf) }
                                    .padding(horizontal = 12.dp)
                                    .testTag("tf_${tf.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tf.label,
                                    style = monoStyle(11.5f, if (selected) FontWeight.Bold else FontWeight.Medium),
                                    color = if (selected) BullEmerald else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Your Position Card (if owned)
            if (position != null) {
                item {
                    val mktValue = position.quantity * price
                    val pnl = mktValue - (position.quantity * position.averageCost)
                    val pnlPct = if (position.totalCostBasis > 0) (pnl / position.totalCostBasis) * 100.0 else 0.0
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SlateSurface)
                            .border(1.dp, BullEmerald.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Your Virtual Position", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            DetailStat("Shares Owned", Formatters.formatQuantity(position.quantity))
                            DetailStat("Avg Cost", Formatters.formatPrice(position.averageCost))
                            DetailStat("Market Value", Formatters.formatCurrency(mktValue))
                        }
                        Text(
                            text = "Unrealized P&L: ${Formatters.formatSignedCurrency(pnl)} (${Formatters.formatPercent(pnlPct)})",
                            style = monoStyle(12.5f, FontWeight.SemiBold),
                            color = if (pnl >= 0) BullEmerald else BearRed
                        )
                    }
                }
            }

            // Market Stats Grid
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SlateSurface)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Market Statistics", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DetailStat("Day High", Formatters.formatPrice(quote?.dayHigh ?: price))
                        DetailStat("Day Low", Formatters.formatPrice(quote?.dayLow ?: price))
                        DetailStat("Prev Close", Formatters.formatPrice(quote?.previousClose ?: price))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DetailStat("Volume", Formatters.formatVolume(quote?.volume ?: 0.0))
                        DetailStat("Category", asset.category.label)
                        DetailStat("Sim Fee", if (asset.feeRateBps == 0.0) "0.00%" else "0.10%")
                    }
                }
            }

            // Description
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SlateSurface)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Text("About ${asset.name}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(asset.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
        }

        // Sticky Bottom BUY / SELL Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlateSurface)
                .border(1.dp, HairlineBorder.copy(alpha = 0.6f))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { onTrade(OrderSide.BUY) },
                colors = ButtonDefaults.buttonColors(containerColor = BullEmerald, contentColor = TextOnAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("detail_buy_button")
            ) {
                Text("BUY ${asset.symbol}", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { onTrade(OrderSide.SELL) },
                colors = ButtonDefaults.buttonColors(containerColor = BearRed, contentColor = TextPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("detail_sell_button")
            ) {
                Text("SELL ${asset.symbol}", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DetailStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, style = monoStyle(13f, FontWeight.SemiBold), color = TextPrimary)
    }
}
