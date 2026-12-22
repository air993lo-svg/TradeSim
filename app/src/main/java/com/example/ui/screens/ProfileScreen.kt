package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.VerifiedUser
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.model.AlertStatus
import com.example.model.CustomWatchlist
import com.example.model.DirectorySyncInfo
import com.example.model.PortfolioMetrics
import com.example.model.PriceAlert
import com.example.ui.components.PaperSimPill
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BearRed
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.monoStyle
import com.example.util.Formatters

@Composable
fun ProfileScreen(
    displayName: String,
    email: String,
    metrics: PortfolioMetrics,
    totalTrades: Int,
    directoryInfo: DirectorySyncInfo,
    isSyncingDirectory: Boolean,
    customWatchlists: List<CustomWatchlist>,
    priceAlerts: List<PriceAlert>,
    notificationsEnabled: Boolean,
    providers: List<Pair<String, String>>,
    isResetting: Boolean,
    onToggleNotifications: (Boolean) -> Unit,
    onSyncDirectory: () -> Unit,
    onCreateCustomWatchlist: (String) -> Unit,
    onDeleteCustomWatchlist: (String) -> Unit,
    onToggleAlertActive: (PriceAlert) -> Unit,
    onDeleteAlert: (String) -> Unit,
    onResetAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var newWatchlistName by remember { mutableStateOf("") }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleNotifications(granted)
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = SlateElevated,
            title = { Text("Reset Paper Portfolio?", color = TextPrimary) },
            text = {
                Text(
                    "This clears all virtual positions, orders, trade history, and snapshots, resetting buying power back to $100,000.00. Your Firebase account, watchlists, and price alerts are preserved.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onResetAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BearRed)
                ) {
                    Text("Reset to $100K")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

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
                Text("Profile & Settings", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                PaperSimPill()
            }
        }

        // User Identity Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(BullEmerald.copy(alpha = 0.2f))
                        .border(1.dp, BullEmerald.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayName.firstOrNull()?.uppercase() ?: "T",
                        style = MaterialTheme.typography.headlineMedium,
                        color = BullEmerald
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName.ifBlank { "Paper Trader" },
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = email.ifBlank { "Google Account" },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = BullEmerald, modifier = Modifier.size(14.dp))
                        Text("Verified via Google Sign-In", style = MaterialTheme.typography.labelSmall, color = BullEmerald)
                    }
                }
            }
        }

        // Simulator Performance
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Simulator Performance", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                ProfileStatRow("Total Equity", Formatters.formatCurrency(metrics.totalValue))
                ProfileStatRow("Available Cash", Formatters.formatCurrency(metrics.cashBalance))
                ProfileStatRow("Executed Trades", "$totalTrades")
                ProfileStatRow("Realized P&L", Formatters.formatSignedCurrency(metrics.realizedPnL))
                ProfileStatRow("Simulated Fees Paid", Formatters.formatCurrency(metrics.totalFeesPaid))
            }
        }

        // Nasdaq Directory Sync Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                        Text("Nasdaq Symbol Directory", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    if (isSyncingDirectory) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentBlue)
                    }
                }
                ProfileStatRow("Source", directoryInfo.sourceLabel)
                ProfileStatRow("Total Listings", "${directoryInfo.totalCount} (${directoryInfo.stockCount} stocks, ${directoryInfo.etfCount} ETFs)")
                if (directoryInfo.newListingsCount > 0 || directoryInfo.delistedCount > 0) {
                    ProfileStatRow("Last Diff", "+${directoryInfo.newListingsCount} new / -${directoryInfo.delistedCount} delisted")
                }
                if (directoryInfo.fileCreationTime.isNotBlank()) {
                    ProfileStatRow("Directory Date", directoryInfo.fileCreationTime)
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onSyncDirectory,
                    enabled = !isSyncingDirectory,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_sync_directory_button")
                ) {
                    Text("Sync Official Nasdaq Directory", color = AccentBlue, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Local Notifications Toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Alert & Fill Notifications", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(
                        "Optional local alerts when limit orders fill or price targets hit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = notificationsEnabled,
                    onCheckedChange = { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onToggleNotifications(enable)
                        }
                    },
                    modifier = Modifier.testTag("profile_notifications_switch")
                )
            }
        }

        // Price Alerts Manager
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                    Text("Price Alerts (${priceAlerts.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                if (priceAlerts.isEmpty()) {
                    Text(
                        "Open any Nasdaq stock or ETF and tap the bell icon to create a price alert.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    priceAlerts.forEach { alert ->
                        val status = alert.alertStatus()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${alert.symbol} ${alert.condition} ${Formatters.formatPrice(alert.targetPrice)}",
                                    style = monoStyle(12.5f, FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                                Text(
                                    status.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when (status) {
                                        AlertStatus.ACTIVE -> BullEmerald
                                        AlertStatus.TRIGGERED -> WarningAmber
                                        AlertStatus.DISABLED -> TextMuted
                                    }
                                )
                            }
                            Row {
                                if (status != AlertStatus.TRIGGERED) {
                                    IconButton(onClick = { onToggleAlertActive(alert) }) {
                                        Icon(
                                            if (status == AlertStatus.ACTIVE) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (status == AlertStatus.ACTIVE) "Pause alert" else "Resume alert",
                                            tint = TextSecondary
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteAlert(alert.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete alert", tint = BearRed)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Custom Watchlists Manager
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.ListAlt, contentDescription = null, tint = BullEmerald, modifier = Modifier.size(18.dp))
                    Text("Custom Watchlists (${customWatchlists.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newWatchlistName,
                        onValueChange = { newWatchlistName = it.take(40) },
                        placeholder = { Text("e.g. AI Chips, Dividends", color = TextMuted) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newWatchlistName.isNotBlank()) {
                                onCreateCustomWatchlist(newWatchlistName.trim())
                                newWatchlistName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BullEmerald, contentColor = ObsidianCanvas),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Create watchlist")
                    }
                }
                customWatchlists.forEach { wl ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(wl.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("${wl.symbols.size} Nasdaq symbols", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        IconButton(onClick = { onDeleteCustomWatchlist(wl.id) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete watchlist ${wl.name}", tint = BearRed)
                        }
                    }
                }
            }
        }

        // Connected Market Data Providers Transparency
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SlateSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                    Text("Market Data Providers", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                providers.forEachIndexed { idx, (name, desc) ->
                    Column {
                        Text(name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    if (idx < providers.lastIndex) {
                        HorizontalDivider(color = HairlineBorder.copy(alpha = 0.5f))
                    }
                }
            }
        }

        // Honest Firebase / Backend Status Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(WarningAmber.copy(alpha = 0.1f))
                    .border(1.dp, WarningAmber.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Paper Trading & Firebase Notes", style = MaterialTheme.typography.titleSmall, color = WarningAmber)
                    Text(
                        "All balances and fills are 100% virtual. Existing Google Sign-In accounts remain preserved on Firebase project gen-lang-client-0472250511.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        "Optional future upgrades (Email/Password auth, account linking, Cloud Functions order validation) require manual activation in Firebase Console outside this build sandbox.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }

        // Reset Paper Account
        item {
            OutlinedButton(
                onClick = { showResetDialog = true },
                enabled = !isResetting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("profile_reset_button")
            ) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = null, tint = WarningAmber)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isResetting) "Resetting Portfolio…" else "Reset Virtual Balance to $100,000",
                    color = WarningAmber,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Sign Out
        item {
            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(containerColor = SlateElevated, contentColor = BearRed),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("profile_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = BearRed)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out", fontWeight = FontWeight.SemiBold)
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun ProfileStatRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(value, style = monoStyle(13.5f, FontWeight.SemiBold), color = TextPrimary)
    }
}
