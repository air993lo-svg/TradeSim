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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AssetCategory
import com.example.model.AssetQuote
import com.example.model.ChangeFilter
import com.example.model.DirectorySyncInfo
import com.example.model.MarketAsset
import com.example.model.MarketSortOption
import com.example.model.NasdaqMarketTier
import com.example.model.QuoteFetchFailure
import com.example.model.WatchlistItem
import com.example.ui.components.FallbackDirectoryBanner
import com.example.ui.components.LogoAttributionFooter
import com.example.ui.components.MarketAssetRow
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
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
import com.example.ui.theme.WarningAmberSoft
import com.example.ui.theme.monoStyle
import com.example.util.Formatters
import com.example.viewmodel.MarketFilters

@Composable
fun MarketsScreen(
    filters: MarketFilters,
    pagedAssets: List<MarketAsset>,
    totalFilteredCount: Int,
    quotes: Map<String, AssetQuote>,
    quoteErrors: Map<String, QuoteFetchFailure>,
    rateLimitCooldownUntilMillis: Long,
    watchlist: List<WatchlistItem>,
    directoryInfo: DirectorySyncInfo,
    isSyncingDirectory: Boolean,
    lastSyncMillis: Long,
    isRefreshing: Boolean,
    onUpdateFilters: ((MarketFilters) -> MarketFilters) -> Unit,
    onResetFilters: () -> Unit,
    onLoadMore: () -> Unit,
    onSyncDirectory: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAsset: (String) -> Unit,
    onToggleWatchlist: (MarketAsset) -> Unit
) {
    val watchedSymbols = remember(watchlist) { watchlist.map { it.symbol.uppercase() }.toSet() }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }

    val activeExtraFilters = (if (filters.marketTier != null) 1 else 0) +
        (if (filters.changeFilter != ChangeFilter.ALL) 1 else 0) +
        (if (filters.minPrice != null) 1 else 0) +
        (if (filters.maxPrice != null) 1 else 0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas)
            .padding(top = 12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NASDAQ Markets",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = if (lastSyncMillis > 0L) {
                        "Quotes ${Formatters.formatTimestamp(lastSyncMillis)} • Yahoo Finance (Delayed)"
                    } else {
                        "Loading delayed public quotes…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row {
                IconButton(
                    onClick = onSyncDirectory,
                    enabled = !isSyncingDirectory,
                    modifier = Modifier.testTag("markets_sync_directory_button")
                ) {
                    if (isSyncingDirectory) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentBlue)
                    } else {
                        Icon(
                            Icons.Outlined.CloudDownload,
                            contentDescription = "Sync Nasdaq symbol directory",
                            tint = TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.testTag("markets_refresh_button")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentCyan)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh quotes", tint = TextSecondary)
                    }
                }
            }
        }

        // Compact Nasdaq Directory Metadata Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SlateSurface)
                .border(1.dp, HairlineBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${directoryInfo.totalCount} total • ${directoryInfo.stockCount} stocks • ${directoryInfo.etfCount} ETFs",
                style = monoStyle(10.5f, FontWeight.SemiBold),
                color = TextSecondary
            )
            Text(
                text = if (directoryInfo.isLiveDirectory) {
                    buildString {
                        append("Official Dir")
                        if (directoryInfo.newListingsCount > 0) append(" +${directoryInfo.newListingsCount}")
                        if (directoryInfo.delistedCount > 0) append(" -${directoryInfo.delistedCount}")
                    }
                } else {
                    "Seed Cache"
                },
                style = monoStyle(9.5f, FontWeight.Bold),
                color = if (directoryInfo.isLiveDirectory) BullEmerald else WarningAmber
            )
        }

        if (!directoryInfo.isLiveDirectory) {
            Spacer(modifier = Modifier.height(6.dp))
            FallbackDirectoryBanner(
                totalCount = directoryInfo.totalCount,
                errorMessage = directoryInfo.lastErrorMessage,
                isSyncing = isSyncingDirectory,
                onRetry = onSyncDirectory,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        val cooldownSeconds = ((rateLimitCooldownUntilMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        if (cooldownSeconds > 0L) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(WarningAmberSoft)
                    .border(1.dp, WarningAmber.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("markets_rate_limit_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                Text(
                    text = "Yahoo Finance rate limit (HTTP 429) active — cooling down ~${cooldownSeconds}s. Existing quotes are unchanged; no fabricated prices shown.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Search input
        OutlinedTextField(
            value = filters.query,
            onValueChange = { q -> onUpdateFilters { it.copy(query = q) } },
            placeholder = { Text("Search Nasdaq ticker or name (AAPL, QQQ…)", color = TextMuted) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary) },
            trailingIcon = {
                if (filters.query.isNotEmpty()) {
                    IconButton(onClick = { onUpdateFilters { it.copy(query = "") } }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SlateElevated,
                unfocusedContainerColor = SlateSurface,
                focusedBorderColor = BullEmerald,
                unfocusedBorderColor = HairlineBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("markets_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Category Filter Chips + Sort + Advanced Filter controls
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = filters.category == null,
                    onClick = { onUpdateFilters { it.copy(category = null) } },
                    label = { Text("All", fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BullEmeraldSoft,
                        selectedLabelColor = BullEmerald,
                        containerColor = SlateSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filters.category == null,
                        borderColor = HairlineBorder,
                        selectedBorderColor = BullEmerald.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.testTag("filter_chip_all")
                )
            }
            items(AssetCategory.entries) { cat ->
                val isSelected = filters.category == cat
                FilterChip(
                    selected = isSelected,
                    onClick = { onUpdateFilters { it.copy(category = cat) } },
                    label = { Text(cat.pluralLabel, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BullEmeraldSoft,
                        selectedLabelColor = BullEmerald,
                        containerColor = SlateSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = HairlineBorder,
                        selectedBorderColor = BullEmerald.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.testTag("filter_chip_${cat.name.lowercase()}")
                )
            }
            item {
                Box {
                    FilterChip(
                        selected = false,
                        onClick = { showSortMenu = true },
                        leadingIcon = { Icon(Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(filters.sortOption.label, fontWeight = FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = SlateElevated, labelColor = TextPrimary),
                        modifier = Modifier.testTag("markets_sort_chip")
                    )
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        MarketSortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        option.label,
                                        fontWeight = if (option == filters.sortOption) FontWeight.Bold else FontWeight.Normal,
                                        color = if (option == filters.sortOption) BullEmerald else TextPrimary
                                    )
                                },
                                onClick = {
                                    onUpdateFilters { it.copy(sortOption = option) }
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
            }
            item {
                FilterChip(
                    selected = activeExtraFilters > 0,
                    onClick = { showFilterDialog = true },
                    leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (activeExtraFilters > 0) "Filters ($activeExtraFilters)" else "Filters") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentBlue.copy(alpha = 0.2f),
                        selectedLabelColor = AccentBlue,
                        containerColor = SlateElevated,
                        labelColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("markets_filters_chip")
                )
            }
        }

        // Result count strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Showing ${pagedAssets.size} of $totalFilteredCount securities",
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
            if (activeExtraFilters > 0 || filters.query.isNotEmpty() || filters.category != null) {
                Text(
                    text = "Reset",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = AccentCyan,
                    modifier = Modifier
                        .clickable { onResetFilters() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Asset list with pagination
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (filters.category == AssetCategory.BOND && pagedAssets.isEmpty()) {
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
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No verified individual Nasdaq bonds",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "The official Nasdaq Trader symbol directory flags equities and ETFs (not individual corporate/Treasury bonds). Bond ETFs such as TLT, IEF, SHY, and BND carry ETF=Y and are correctly listed under ETFs so TradeSim never misclassifies them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = { onUpdateFilters { it.copy(category = AssetCategory.ETF) } },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Browse Nasdaq ETFs", color = BullEmerald, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (pagedAssets.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No matching Nasdaq securities",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Adjust your search query or clear active filters.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(pagedAssets, key = { it.symbol }) { asset ->
                    MarketAssetRow(
                        asset = asset,
                        quote = quotes[asset.symbol],
                        quoteError = quoteErrors[asset.symbol],
                        isWatchlisted = asset.symbol.uppercase() in watchedSymbols,
                        onClick = { onOpenAsset(asset.symbol) },
                        onToggleWatchlist = { onToggleWatchlist(asset) }
                    )
                }

                if (pagedAssets.size < totalFilteredCount) {
                    item {
                        OutlinedButton(
                            onClick = onLoadMore,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .height(48.dp)
                                .testTag("markets_load_more_button")
                        ) {
                            Text(
                                text = "Load More (${pagedAssets.size} / $totalFilteredCount)",
                                color = BullEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            item { LogoAttributionFooter() }
        }
    }

    if (showFilterDialog) {
        MarketFiltersDialog(
            current = filters,
            onDismiss = { showFilterDialog = false },
            onApply = { updated ->
                onUpdateFilters { updated }
                showFilterDialog = false
            },
            onReset = {
                onResetFilters()
                showFilterDialog = false
            }
        )
    }
}

@Composable
private fun MarketFiltersDialog(
    current: MarketFilters,
    onDismiss: () -> Unit,
    onApply: (MarketFilters) -> Unit,
    onReset: () -> Unit
) {
    var tier by remember { mutableStateOf(current.marketTier) }
    var changeFilter by remember { mutableStateOf(current.changeFilter) }
    var minPriceText by remember { mutableStateOf(current.minPrice?.toString().orEmpty()) }
    var maxPriceText by remember { mutableStateOf(current.maxPrice?.toString().orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = { Text("Nasdaq Market Filters", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Nasdaq Listing Tier", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = tier == null,
                            onClick = { tier = null },
                            label = { Text("All Tiers") }
                        )
                    }
                    items(listOf(NasdaqMarketTier.GLOBAL_SELECT, NasdaqMarketTier.GLOBAL_MARKET, NasdaqMarketTier.CAPITAL_MARKET)) { t ->
                        FilterChip(
                            selected = tier == t,
                            onClick = { tier = t },
                            label = { Text(t.label) }
                        )
                    }
                }

                Text("Daily Performance", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChangeFilter.entries.forEach { cf ->
                        FilterChip(
                            selected = changeFilter == cf,
                            onClick = { changeFilter = cf },
                            label = { Text(cf.label) }
                        )
                    }
                }

                Text("Loaded Quote Price Range (USD)", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minPriceText,
                        onValueChange = { minPriceText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxPriceText,
                        onValueChange = { maxPriceText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Max") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(
                        current.copy(
                            marketTier = tier,
                            changeFilter = changeFilter,
                            minPrice = minPriceText.toDoubleOrNull(),
                            maxPrice = maxPriceText.toDoubleOrNull()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = BullEmerald, contentColor = TextOnAccent)
            ) {
                Text("Apply", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("Reset", color = WarningAmber) }
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
            }
        }
    )
}
