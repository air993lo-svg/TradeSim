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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.data.PaperTradingEngine
import com.example.model.AssetQuote
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.MarketCatalog
import com.example.model.OrderSide
import com.example.model.OrderType
import com.example.model.Position
import com.example.model.TradeOrder
import com.example.model.UserProfile
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.ChangePill
import com.example.ui.components.DataStatusBadge
import com.example.ui.components.InteractiveMarketChart
import com.example.ui.components.PaperSimPill
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedSoft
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
import com.example.viewmodel.ChartState

@Composable
fun TradeScreen(
    selectedSymbol: String,
    selectedSide: OrderSide,
    quotes: Map<String, AssetQuote>,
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
    val asset = MarketCatalog.findBySymbol(selectedSymbol) ?: MarketCatalog.defaultAssets.first()
    val quote = quotes[asset.symbol]
    val livePrice = quote?.price ?: asset.referencePrice
    val availableCash = profile?.cashBalance ?: UserProfile.INITIAL_VIRTUAL_BALANCE
    val ownedQty = positions.firstOrNull { it.symbol.equals(asset.symbol, ignoreCase = true) }?.quantity ?: 0.0

    var orderType by remember { mutableStateOf(OrderType.MARKET) }
    var useDollarAmount by remember { mutableStateOf(false) }
    var quantityInput by remember(selectedSymbol) { mutableStateOf("0.5") }
    var limitPriceInput by remember(selectedSymbol) {
        mutableStateOf(String.format(java.util.Locale.US, "%.2f", livePrice))
    }
    var assetMenuExpanded by remember { mutableStateOf(false) }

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header + Paper Sim Badge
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

        // Asset Switcher Card
        item {
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SlateSurface)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                        .clickable { assetMenuExpanded = true }
                        .padding(14.dp)
                        .testTag("trade_asset_selector"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssetLogoAvatar(symbol = asset.symbol, category = asset.category)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(asset.symbol, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Switch asset", tint = TextSecondary, modifier = Modifier.size(20.dp))
                            DataStatusBadge(status = quote?.dataStatus ?: DataStatus.REFERENCE)
                        }
                        Text(
                            text = "${asset.name} • ${quote?.provider ?: "Reference"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Formatters.formatPrice(livePrice), style = monoStyle(16f, FontWeight.Bold), color = TextPrimary)
                        ChangePill(changePercent = quote?.changePercent ?: 0.0)
                    }
                    IconButton(onClick = { onOpenDetail(asset.symbol) }) {
                        Icon(Icons.Filled.OpenInFull, contentDescription = "Full chart", tint = AccentCyan, modifier = Modifier.size(18.dp))
                    }
                }

                DropdownMenu(
                    expanded = assetMenuExpanded,
                    onDismissRequest = { assetMenuExpanded = false },
                    modifier = Modifier
                        .background(SlateElevated)
                        .height(320.dp)
                ) {
                    MarketCatalog.defaultAssets.forEach { itemAsset ->
                        val itemPrice = quotes[itemAsset.symbol]?.price ?: itemAsset.referencePrice
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${itemAsset.symbol}  ${itemAsset.name}", color = TextPrimary, maxLines = 1)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(Formatters.formatPrice(itemPrice), style = monoStyle(12f), color = TextSecondary)
                                }
                            },
                            onClick = {
                                assetMenuExpanded = false
                                onSelectSymbol(itemAsset.symbol)
                            }
                        )
                    }
                }
            }
        }

        // Compact Live Preview Chart
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .padding(10.dp)
            ) {
                if (chartState.isOfflineFallback) {
                    Text(
                        text = "Offline preview curve — reconnect for live candles",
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
                                if (type == OrderType.LIMIT) {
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
                        text = if (useDollarAmount) "Amount (USD)" else "Quantity (Shares/Units)",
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
                                quantityInput = if (useDollarAmount) "500" else "0.5"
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
                        val presets = listOf("0.1", "0.25", "0.5", "1", "1.75", "5")
                        items(presets) { p ->
                            PresetChip(label = p, onClick = { quantityInput = p })
                        }
                    } else {
                        val usdPresets = listOf("100", "500", "1000", "5000", "10000")
                        items(usdPresets) { p ->
                            PresetChip(label = "$$p", onClick = { quantityInput = p })
                        }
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
                    SummaryRow("Available Cash", Formatters.formatCurrency(availableCash))
                    SummaryRow("Shares Owned", "${Formatters.formatQuantity(ownedQty)} ${asset.symbol}")
                    SummaryRow(
                        if (orderType == OrderType.MARKET) "Est. Fill Price" else "Target Limit Price",
                        Formatters.formatPrice(effectiveLimitPrice)
                    )
                    SummaryRow(
                        "Est. Shares",
                        Formatters.formatQuantity(calculatedQty)
                    )
                    SummaryRow(
                        "Est. Trading Fee (${if (asset.feeRateBps == 0.0) "0%" else "0.10%"})",
                        Formatters.formatCurrency(preview.fee)
                    )
                    SummaryRow(
                        if (selectedSide == OrderSide.BUY) "Total Virtual Debit" else "Est. Virtual Proceeds",
                        Formatters.formatCurrency(preview.netAmount),
                        highlight = true
                    )
                }

                preview.validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = BearRed
                    )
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
                    enabled = !isSubmitting && preview.validationError == null,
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

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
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
