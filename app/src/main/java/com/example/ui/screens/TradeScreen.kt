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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.PaperTradingEngine
import com.example.model.AssetQuote
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.NasdaqFallbackSeed
import com.example.model.OrderSide
import com.example.model.OrderType
import com.example.model.Position
import com.example.model.QuoteFetchFailure
import com.example.model.TradeOrder
import com.example.model.UserProfile
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.ChangePill
import com.example.ui.components.DataStatusBadge
import com.example.ui.components.InteractiveMarketChart
import com.example.ui.components.LogoAttributionFooter
import com.example.ui.components.NasdaqTierBadge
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
import com.example.viewmodel.ChartState

@Composable
fun TradeScreen(
    selectedSymbol: String,
    selectedSide: OrderSide,
    allAssets: List<MarketAsset>,
    quotes: Map<String, AssetQuote>,
    quoteError: QuoteFetchFailure? = null,
    profile: UserProfile?,
    positions: List<Position>,
    pendingOrders: List<TradeOrder>,
    chartState: ChartState,
    isSubmitting: Boolean,
    onSelectSymbol: (String) -> Unit,
    onSelectSide: (OrderSide) -> Unit,
    onOpenDetail: (String) -> Unit,
    onSubmitOrder: (MarketAsset, OrderSide, OrderType, Double, Double?) -> Unit,
    onCancelOrder: (String) -> Unit
) {
    val asset = remember(selectedSymbol, allAssets) {
        allAssets.firstOrNull { it.symbol.equals(selectedSymbol, ignoreCase = true) }
            ?: NasdaqFallbackSeed.assets.first()
    }
    val quote = quotes[asset.symbol]
    val hasQuote = quote != null && quote.price > 0.0
    val livePrice = quote?.price ?: 0.0
    val availableCash = profile?.cashBalance ?: UserProfile.INITIAL_VIRTUAL_BALANCE
    val ownedQty = positions.firstOrNull { it.symbol.equals(asset.symbol, ignoreCase = true) }?.quantity ?: 0.0

    var orderType by remember { mutableStateOf(OrderType.MARKET) }
    var useDollarAmount by remember { mutableStateOf(false) }
    var quantityInput by remember(selectedSymbol) { mutableStateOf("1") }
    var limitPriceInput by remember(selectedSymbol) { mutableStateOf("") }
    var showPickerDialog by remember { mutableStateOf(false) }

    // Seed limit price input once a valid quote arrives for the selected symbol
    LaunchedEffect(selectedSymbol, livePrice) {
        if (limitPriceInput.isBlank() && livePrice > 0.0) {
            limitPriceInput = String.format(java.util.Locale.US, "%.2f", livePrice)
        }
    }

    val parsedInput = quantityInput.toDoubleOrNull() ?: 0.0
    val effectiveLimitPrice = if (orderType == OrderType.LIMIT) {
        limitPriceInput.toDoubleOrNull() ?: 0.0
    } else livePrice

    val calculatedQty = if (useDollarAmount) {
        if (effectiveLimitPrice > 0.0) parsedInput / effectiveLimitPrice else 0.0
    } else parsedInput

    val preview = PaperTradingEngine.previewOrder(
        asset = asset,
        side = selectedSide,
        quantity = calculatedQty,
        executionPrice = effectiveLimitPrice,
        availableCash = availableCash,
        ownedQuantity = ownedQty
    )

    val canSubmit = !isSubmitting &&
        preview.validationError == null &&
        (orderType == OrderType.LIMIT || hasQuote)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Trade Terminal", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                PaperSimPill()
            }
        }

        // Asset Switcher Card (opens searchable dialog)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                    .clickable { showPickerDialog = true }
                    .padding(14.dp)
                    .testTag("trade_asset_selector"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssetLogoAvatar(symbol = asset.symbol, category = asset.category)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            asset.symbol,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        NasdaqTierBadge(tier = asset.marketTier)
                        Icon(
                            Icons.Filled.ArrowDropDown,
                            contentDescription = "Search Nasdaq securities",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        DataStatusBadge(
                            status = quote?.dataStatus ?: if (quoteError != null) DataStatus.UNAVAILABLE else DataStatus.REFERENCE
                        )
                    }
                    Text(
                        text = "${asset.name} • ${asset.exchange}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (hasQuote) Formatters.formatPrice(livePrice) else "—",
                        style = monoStyle(16f, FontWeight.Bold),
                        color = if (hasQuote) TextPrimary else TextMuted
                    )
                    if (hasQuote) {
                        ChangePill(changePercent = quote!!.changePercent)
                    } else if (quoteError != null) {
                        Text(quoteError.errorType.badgeLabel, style = monoStyle(9.5f, FontWeight.Bold), color = BearRed)
                    } else {
                        Text("Loading quote", style = monoStyle(9.5f), color = TextMuted)
                    }
                }
                IconButton(onClick = { onOpenDetail(asset.symbol) }) {
                    Icon(Icons.Filled.OpenInFull, contentDescription = "Full chart", tint = AccentCyan, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Compact Preview Chart
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .padding(10.dp)
            ) {
                if (chartState.isUnavailable && !chartState.isLoading) {
                    Text(
                        text = "Historical chart unavailable — no synthetic candles generated",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningAmber,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                InteractiveMarketChart(
                    candles = chartState.candles,
                    chartType = ChartType.AREA,
                    timeframe = ChartTimeframe.D1,
                    isLoading = chartState.isLoading,
                    isUnavailable = chartState.isUnavailable,
                    showOhlcHeader = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                )
            }
        }

        // Order Ticket Card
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
                // Buy / Sell Segmented Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianCanvas)
                        .padding(4.dp)
                ) {
                    SideToggleButton(
                        label = "BUY",
                        selected = selectedSide == OrderSide.BUY,
                        activeColor = BullEmerald,
                        onClick = { onSelectSide(OrderSide.BUY) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("trade_side_buy")
                    )
                    SideToggleButton(
                        label = "SELL",
                        selected = selectedSide == OrderSide.SELL,
                        activeColor = BearRed,
                        onClick = { onSelectSide(OrderSide.SELL) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("trade_side_sell")
                    )
                }

                // Order Type: Market vs Limit
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OrderType.entries.forEach { type ->
                        val active = orderType == type
                        OutlinedButton(
                            onClick = {
                                orderType = type
                                if (type == OrderType.LIMIT && livePrice > 0.0) {
                                    limitPriceInput = String.format(java.util.Locale.US, "%.2f", livePrice)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (active) AccentCyan.copy(alpha = 0.16f) else ObsidianCanvas,
                                contentColor = if (active) AccentCyan else TextSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("order_type_${type.name.lowercase()}")
                        ) {
                            Text("${type.label} Order", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Shares vs Dollars toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (useDollarAmount) "Amount (USD)" else "Quantity (Shares)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Text(
                        text = if (useDollarAmount) "Switch to Shares" else "Switch to USD",
                        style = MaterialTheme.typography.labelLarge,
                        color = AccentCyan,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                useDollarAmount = !useDollarAmount
                                quantityInput = if (useDollarAmount) "500" else "1"
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp)
                    )
                }

                // Quantity / Dollar Input
                OutlinedTextField(
                    value = quantityInput,
                    onValueChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,6}$"))) {
                            quantityInput = input
                        }
                    },
                    prefix = { if (useDollarAmount) Text("$", style = monoStyle(16f), color = TextSecondary) },
                    suffix = { if (!useDollarAmount) Text(asset.symbol, style = monoStyle(12f), color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    textStyle = monoStyle(18f, FontWeight.Bold).copy(color = TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianCanvas,
                        unfocusedContainerColor = ObsidianCanvas,
                        focusedBorderColor = if (selectedSide == OrderSide.BUY) BullEmerald else BearRed,
                        unfocusedBorderColor = HairlineBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trade_quantity_input")
                )

                // Fractional preset chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!useDollarAmount) {
                        val presets = listOf("0.1", "0.25", "0.5", "1", "5", "10")
                        items(presets) { p -> PresetChip(label = p, onClick = { quantityInput = p }) }
                    } else {
                        val usdPresets = listOf("100", "250", "500", "1000", "2500")
                        items(usdPresets) { p -> PresetChip(label = "$$p", onClick = { quantityInput = p }) }
                    }
                    if (selectedSide == OrderSide.SELL && ownedQty > 0.0) {
                        item {
                            PresetChip(
                                label = "MAX",
                                onClick = {
                                    useDollarAmount = false
                                    quantityInput = Formatters.formatQuantity(ownedQty)
                                }
                            )
                        }
                    }
                }

                // Limit Price Field when LIMIT selected
                if (orderType == OrderType.LIMIT) {
                    OutlinedTextField(
                        value = limitPriceInput,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,4}$"))) {
                                limitPriceInput = input
                            }
                        },
                        label = { Text("Limit Price (USD)", color = TextSecondary) },
                        prefix = { Text("$", style = monoStyle(15f), color = TextSecondary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        textStyle = monoStyle(16f, FontWeight.SemiBold).copy(color = TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ObsidianCanvas,
                            unfocusedContainerColor = ObsidianCanvas,
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = HairlineBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trade_limit_price_input")
                    )
                }

                HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))

                // Order Breakdown Summary
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SummaryRow("Available Cash (USD)", Formatters.formatCurrency(availableCash))
                    SummaryRow("Shares Owned", "${Formatters.formatQuantity(ownedQty)} ${asset.symbol}")
                    SummaryRow(
                        if (orderType == OrderType.MARKET) "Est. Fill Price" else "Target Limit Price",
                        if (effectiveLimitPrice > 0.0) Formatters.formatPrice(effectiveLimitPrice) else "—"
                    )
                    SummaryRow("Est. Shares", Formatters.formatQuantity(calculatedQty))
                    SummaryRow(
                        "Est. Trading Fee (${if (asset.feeRateBps == 0.0) "0%" else "${asset.feeRateBps / 100.0}%"})",
                        Formatters.formatCurrency(preview.fee)
                    )
                    SummaryRow(
                        if (selectedSide == OrderSide.BUY) "Total Virtual Debit" else "Est. Virtual Proceeds",
                        Formatters.formatCurrency(preview.netAmount),
                        highlight = true
                    )
                }

                if (orderType == OrderType.MARKET && !hasQuote) {
                    Text(
                        text = quoteError?.message
                            ?: "Waiting for valid Yahoo Finance quote for ${asset.symbol} before executing a market order.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (quoteError != null) BearRed else WarningAmber,
                        modifier = Modifier.testTag("trade_quote_error_message")
                    )
                } else {
                    preview.validationError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = BearRed
                        )
                    }
                }

                Button(
                    onClick = {
                        onSubmitOrder(
                            asset,
                            selectedSide,
                            orderType,
                            calculatedQty,
                            if (orderType == OrderType.LIMIT) effectiveLimitPrice else null
                        )
                    },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedSide == OrderSide.BUY) BullEmerald else BearRed,
                        contentColor = if (selectedSide == OrderSide.BUY) TextOnAccent else TextPrimary,
                        disabledContainerColor = SlateElevated
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("trade_submit_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = TextPrimary)
                    } else {
                        val verb = if (orderType == OrderType.LIMIT) "Place Limit" else "Execute Market"
                        Text(
                            text = "$verb ${selectedSide.name} • ${asset.symbol}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // Open Pending Orders
        if (pendingOrders.isNotEmpty()) {
            item {
                Text(
                    text = "Open Pending Orders (${pendingOrders.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            items(pendingOrders, key = { it.id }) { order ->
                PendingOrderCompactRow(order = order, onCancel = { onCancelOrder(order.id) })
            }
        }

        item { LogoAttributionFooter() }
        item { Spacer(modifier = Modifier.height(8.dp)) }
    }

    if (showPickerDialog) {
        SearchableNasdaqPickerDialog(
            allAssets = allAssets,
            quotes = quotes,
            onDismiss = { showPickerDialog = false },
            onSelect = { sym ->
                showPickerDialog = false
                onSelectSymbol(sym)
            }
        )
    }
}

@Composable
private fun SearchableNasdaqPickerDialog(
    allAssets: List<MarketAsset>,
    quotes: Map<String, AssetQuote>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val results = remember(query, allAssets) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            allAssets.take(40)
        } else {
            allAssets.filter {
                it.symbol.lowercase().contains(q) || it.name.lowercase().contains(q)
            }.sortedWith(
                compareByDescending<MarketAsset> { it.symbol.lowercase() == q }
                    .thenByDescending { it.symbol.lowercase().startsWith(q) }
                    .thenBy { it.symbol }
            ).take(40)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text("Select Nasdaq Security", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search ticker or company…", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(results, key = { it.symbol }) { itemAsset ->
                        val qPrice = quotes[itemAsset.symbol]?.price
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(itemAsset.symbol) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssetLogoAvatar(
                                symbol = itemAsset.symbol,
                                category = itemAsset.category,
                                size = 34.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(itemAsset.symbol, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                    NasdaqTierBadge(tier = itemAsset.marketTier)
                                }
                                Text(
                                    itemAsset.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (qPrice != null && qPrice > 0.0) Formatters.formatPrice(qPrice) else "—",
                                style = monoStyle(12f, FontWeight.SemiBold),
                                color = if (qPrice != null && qPrice > 0.0) TextPrimary else TextMuted
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
        }
    )
}

@Composable
private fun SideToggleButton(
    label: String,
    selected: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) activeColor.copy(alpha = 0.2f) else androidx.compose.ui.graphics.Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) activeColor else androidx.compose.ui.graphics.Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (selected) activeColor else TextMuted
        )
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SlateElevated)
            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = monoStyle(12f, FontWeight.SemiBold), color = TextPrimary)
    }
}

@Composable
private fun SummaryRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (highlight) TextPrimary else TextSecondary
        )
        Text(
            text = value,
            style = monoStyle(if (highlight) 14.5f else 12.5f, if (highlight) FontWeight.Bold else FontWeight.Medium),
            color = TextPrimary
        )
    }
}
