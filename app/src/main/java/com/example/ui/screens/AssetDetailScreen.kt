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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AlertCondition
import com.example.model.AssetQuote
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.CustomWatchlist
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.OrderSide
import com.example.model.Position
import com.example.model.QuoteFetchFailure
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.ChangePill
import com.example.ui.components.DataStatusBadge
import com.example.ui.components.InteractiveMarketChart
import com.example.ui.components.LogoAttributionFooter
import com.example.ui.components.NasdaqTierBadge
import com.example.ui.components.TradingViewEmbedChart
import com.example.ui.theme.AccentBlue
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
    quoteError: QuoteFetchFailure? = null,
    position: Position?,
    chartState: ChartState,
    isWatchlisted: Boolean,
    customWatchlists: List<CustomWatchlist>,
    onBack: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleInCustomWatchlist: (CustomWatchlist, String) -> Unit,
    onCreateCustomWatchlist: (String) -> Unit,
    onCreatePriceAlert: (Double, AlertCondition) -> Unit,
    onTimeframeChange: (ChartTimeframe) -> Unit,
    onChartTypeChange: (ChartType) -> Unit,
    onTrade: (OrderSide) -> Unit
) {
    BackHandler { onBack() }

    val hasQuote = quote != null && quote.price > 0.0
    val price = quote?.price ?: 0.0
    val change = quote?.change ?: 0.0
    val changePct = quote?.changePercent ?: 0.0
    val isPos = changePct >= 0.0

    var showAlertDialog by remember { mutableStateOf(false) }
    var showWatchlistDialog by remember { mutableStateOf(false) }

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
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            AssetLogoAvatar(
                symbol = asset.symbol,
                category = asset.category,
                size = 38.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(asset.symbol, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    NasdaqTierBadge(tier = asset.marketTier)
                    DataStatusBadge(
                        status = quote?.dataStatus ?: if (quoteError != null) DataStatus.UNAVAILABLE else DataStatus.REFERENCE
                    )
                }
                Text(
                    "${asset.name} • ${asset.exchange}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { showAlertDialog = true },
                modifier = Modifier.testTag("detail_alert_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsNone,
                    contentDescription = "Set price alert for ${asset.symbol}",
                    tint = AccentBlue
                )
            }
            IconButton(
                onClick = { showWatchlistDialog = true },
                modifier = Modifier.testTag("detail_custom_watchlist_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.BookmarkAdd,
                    contentDescription = "Add ${asset.symbol} to custom watchlist",
                    tint = TextSecondary
                )
            }
            IconButton(
                onClick = onToggleWatchlist,
                modifier = Modifier.testTag("detail_watchlist_toggle")
            ) {
                Icon(
                    imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (isWatchlisted) "Remove ${asset.symbol} from starred" else "Star ${asset.symbol}",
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
            // Quote Header
            item {
                Column {
                    Text(
                        text = if (hasQuote) Formatters.formatPrice(price) else "—",
                        style = monoStyle(34f, FontWeight.Bold, -0.8f),
                        color = if (hasQuote) TextPrimary else TextMuted
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (hasQuote) {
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
                                text = "${quote!!.provider} • ${Formatters.formatTimestamp(quote.lastUpdatedMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = quoteError?.message
                                ?: "Quote unavailable or loading from Yahoo Finance delayed feed.",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (quoteError != null) BearRed else WarningAmber,
                            modifier = Modifier.testTag("detail_quote_error_message")
                        )
                    }
                }
            }

            // Chart Type Selector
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
                        if (chartState.isUnavailable && !chartState.isLoading) {
                            Text(
                                text = "Historical candles unavailable — no synthetic data generated",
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
                            isUnavailable = chartState.isUnavailable,
                            showOhlcHeader = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 9 Timeframes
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

            // Your Position Card
            if (position != null) {
                item {
                    val evalPrice = if (hasQuote) price else position.averageCost
                    val mktValue = position.quantity * evalPrice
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
                            text = if (hasQuote) {
                                "Unrealized P&L: ${Formatters.formatSignedCurrency(pnl)} (${Formatters.formatPercent(pnlPct)})"
                            } else {
                                "Unrealized P&L waiting for latest quote"
                            },
                            style = monoStyle(12.5f, FontWeight.SemiBold),
                            color = if (!hasQuote) TextMuted else if (pnl >= 0) BullEmerald else BearRed
                        )
                    }
                }
            }

            // Official Nasdaq Listing Metadata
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
                    Text("Market & Nasdaq Listing Details", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DetailStat("Day High", if (hasQuote) Formatters.formatPrice(quote!!.dayHigh) else "—")
                        DetailStat("Day Low", if (hasQuote) Formatters.formatPrice(quote!!.dayLow) else "—")
                        DetailStat("Prev Close", if (hasQuote) Formatters.formatPrice(quote!!.previousClose) else "—")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DetailStat("Volume", if (hasQuote) Formatters.formatVolume(quote!!.volume) else "—")
                        DetailStat("Category", asset.category.label)
                        DetailStat("Round Lot", "${asset.roundLotSize}")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DetailStat("Nasdaq Tier", asset.marketTier.label)
                        DetailStat("Fin. Status", asset.financialStatusLabel())
                        DetailStat("ETF Flag", if (asset.isEtf) "Yes (ETF)" else "No")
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
                    Text(
                        text = asset.description.ifBlank {
                            "Official ${asset.exchange} ${asset.marketTier.label} listing imported from the Nasdaq Trader Symbol Directory."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
            item { LogoAttributionFooter() }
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

    if (showAlertDialog) {
        var condition by remember { mutableStateOf(AlertCondition.ABOVE) }
        var priceText by remember { mutableStateOf(if (hasQuote) String.format(java.util.Locale.US, "%.2f", price) else "") }

        AlertDialog(
            onDismissRequest = { showAlertDialog = false },
            containerColor = SlateSurface,
            title = { Text("Set Price Alert: ${asset.symbol}", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = condition == AlertCondition.ABOVE,
                            onClick = { condition = AlertCondition.ABOVE },
                            label = { Text("Above") }
                        )
                        FilterChip(
                            selected = condition == AlertCondition.BELOW,
                            onClick = { condition = AlertCondition.BELOW },
                            label = { Text("Below") }
                        )
                    }
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Target Price (USD)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (hasQuote) "Current delayed quote: ${Formatters.formatPrice(price)}"
                        else "Alerts trigger automatically once quotes load and match.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = priceText.toDoubleOrNull()
                        if (target != null && target > 0.0) {
                            onCreatePriceAlert(target, condition)
                            showAlertDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BullEmerald, contentColor = TextOnAccent)
                ) {
                    Text("Save Alert", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAlertDialog = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    if (showWatchlistDialog) {
        var newListName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWatchlistDialog = false },
            containerColor = SlateSurface,
            title = { Text("Add ${asset.symbol} to Watchlist", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (customWatchlists.isEmpty()) {
                        Text(
                            "Create your first custom Nasdaq watchlist below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        customWatchlists.forEach { wl ->
                            val inList = wl.symbols.any { it.equals(asset.symbol, ignoreCase = true) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggleInCustomWatchlist(wl, asset.symbol) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = inList,
                                    onCheckedChange = { onToggleInCustomWatchlist(wl, asset.symbol) }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(wl.name, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("${wl.symbols.size} symbols", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newListName,
                        onValueChange = { newListName = it.take(40) },
                        label = { Text("New Watchlist Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (newListName.isNotBlank()) {
                                onCreateCustomWatchlist(newListName.trim())
                                newListName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create Watchlist")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWatchlistDialog = false }) {
                    Text("Done", color = BullEmerald, fontWeight = FontWeight.Bold)
                }
            }
        )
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
