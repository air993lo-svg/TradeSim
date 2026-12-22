package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.AssetLogoProvider
import com.example.model.AssetCategory
import com.example.model.AssetQuote
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.MarketSessionStatus
import com.example.model.NasdaqMarketTier
import com.example.model.QuoteFetchFailure
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedSoft
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldSoft
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LogoPlateLight
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberSoft
import com.example.ui.theme.monoStyle
import com.example.util.Formatters

@Composable
fun DataStatusBadge(status: DataStatus, modifier: Modifier = Modifier) {
    val (bg, fg, dot) = when (status) {
        DataStatus.LIVE -> Triple(BullEmeraldSoft, BullEmerald, true)
        DataStatus.DELAYED -> Triple(WarningAmberSoft, WarningAmber, false)
        DataStatus.CACHED -> Triple(Color(0x243B82F6), AccentBlue, false)
        DataStatus.REFERENCE -> Triple(Color(0x2464748B), TextSecondary, false)
        DataStatus.UNAVAILABLE -> Triple(BearRedSoft, BearRed, false)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (dot) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
        }
        Text(
            text = status.label,
            style = monoStyle(9.5f, FontWeight.Bold, 0.4f),
            color = fg
        )
    }
}

@Composable
fun NasdaqSessionBadge(
    session: MarketSessionStatus,
    easternTimeLabel: String,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (session) {
        MarketSessionStatus.OPEN -> BullEmeraldSoft to BullEmerald
        MarketSessionStatus.PRE_MARKET -> Color(0x243B82F6) to AccentBlue
        MarketSessionStatus.AFTER_HOURS -> WarningAmberSoft to WarningAmber
        MarketSessionStatus.CLOSED -> Color(0x2464748B) to TextSecondary
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(fg)
        )
        Text(
            text = session.label.uppercase(),
            style = monoStyle(9.5f, FontWeight.Bold, 0.4f),
            color = fg
        )
        Text(
            text = easternTimeLabel,
            style = monoStyle(9.5f, FontWeight.Medium),
            color = fg.copy(alpha = 0.85f)
        )
    }
}

@Composable
fun NasdaqTierBadge(tier: NasdaqMarketTier, modifier: Modifier = Modifier) {
    if (tier == NasdaqMarketTier.UNKNOWN) return
    val shortLabel = when (tier) {
        NasdaqMarketTier.GLOBAL_SELECT -> "NGS"
        NasdaqMarketTier.GLOBAL_MARKET -> "NGM"
        NasdaqMarketTier.CAPITAL_MARKET -> "NCM"
        NasdaqMarketTier.UNKNOWN -> ""
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0x1F94A3B8))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = shortLabel,
            style = monoStyle(9f, FontWeight.SemiBold, 0.3f),
            color = TextSecondary
        )
    }
}

@Composable
fun FallbackDirectoryBanner(
    totalCount: Int,
    errorMessage: String?,
    isSyncing: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WarningAmberSoft)
            .border(1.dp, WarningAmber.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("fallback_directory_warning"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = "Fallback directory warning",
            tint = WarningAmber,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Showing fallback seed ($totalCount Nasdaq items)",
                style = MaterialTheme.typography.labelLarge,
                color = WarningAmber
            )
            Text(
                text = errorMessage?.let { "Official directory failed: $it" }
                    ?: "Could not download nasdaqlisted.txt yet.",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = onRetry,
            enabled = !isSyncing,
            modifier = Modifier.testTag("fallback_retry_button")
        ) {
            Text(
                text = if (isSyncing) "Syncing…" else "Retry",
                color = WarningAmber,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PaperSimPill(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WarningAmberSoft)
            .border(1.dp, WarningAmber.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(WarningAmber)
        )
        Text(
            text = "NASDAQ PAPER TRADING",
            style = monoStyle(9.5f, FontWeight.Bold, 0.5f),
            color = WarningAmber
        )
    }
}

@Composable
fun ChangePill(changePercent: Double, modifier: Modifier = Modifier) {
    val isPos = changePercent >= 0.0
    val bg = if (isPos) BullEmeraldSoft else BearRedSoft
    val fg = if (isPos) BullEmerald else BearRed
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = Formatters.formatPercent(changePercent),
            style = monoStyle(11f, FontWeight.SemiBold),
            color = fg
        )
    }
}

@Composable
fun AssetLogoAvatar(
    symbol: String,
    category: AssetCategory,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val context = LocalContext.current
    val normalizedSymbol = remember(symbol) { symbol.trim().uppercase() }
    val logoUrl = remember(normalizedSymbol) {
        AssetLogoProvider.buildLogoUrl(normalizedSymbol, sizePx = 128)
    }
    val initial = remember(normalizedSymbol) {
        AssetLogoProvider.fallbackInitial(normalizedSymbol)
    }
    val tint = when (category) {
        AssetCategory.STOCK -> AccentBlue
        AssetCategory.ETF -> AccentCyan
        AssetCategory.BOND -> AccentPurple
    }
    var isLogoLoaded by remember(logoUrl) { mutableStateOf(false) }

    val imageRequest = remember(logoUrl, context) {
        logoUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCacheKey("logo_$normalizedSymbol")
                .diskCacheKey("logo_$normalizedSymbol")
                .build()
        }
    }

    val containerBg = if (isLogoLoaded) LogoPlateLight else tint.copy(alpha = 0.16f)
    val borderColor = if (isLogoLoaded) HairlineBorder.copy(alpha = 0.45f) else tint.copy(alpha = 0.36f)
    val logoInnerPadding = (size * 0.14f).coerceIn(3.dp, 6.dp)
    val initialFontSp = (size.value * 0.42f).coerceIn(11f, 19f)
    val showEtfBadge = category == AssetCategory.ETF && !isLogoLoaded && size >= 28.dp

    Box(
        modifier = modifier
            .size(size)
            .testTag("asset_logo_$normalizedSymbol")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(containerBg)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!isLogoLoaded) {
                Text(
                    text = initial,
                    style = monoStyle(initialFontSp, FontWeight.Bold),
                    color = tint,
                    maxLines = 1
                )
            }

            if (imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = if (category == AssetCategory.ETF) {
                        "$normalizedSymbol ETF logo"
                    } else {
                        "$normalizedSymbol company logo"
                    },
                    contentScale = ContentScale.Fit,
                    onSuccess = { isLogoLoaded = true },
                    onError = { isLogoLoaded = false },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(logoInnerPadding)
                        .clip(CircleShape)
                )
            }
        }

        if (showEtfBadge) {
            val badgeSize = (size * 0.38f).coerceIn(12.dp, 16.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(ObsidianCanvas)
                    .border(1.dp, AccentCyan.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Layers,
                    contentDescription = "ETF fund icon",
                    tint = AccentCyan,
                    modifier = Modifier.size(badgeSize * 0.65f)
                )
            }
        }
    }
}

@Composable
fun LogoAttributionFooter(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = AssetLogoProvider.ATTRIBUTION_LABEL,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                textDecoration = TextDecoration.Underline
            ),
            color = TextMuted,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { uriHandler.openUri(AssetLogoProvider.ATTRIBUTION_URL) }
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .testTag("logo_attribution_link")
        )
    }
}

@Composable
fun MarketAssetRow(
    asset: MarketAsset,
    quote: AssetQuote?,
    isWatchlisted: Boolean,
    onClick: () -> Unit,
    onToggleWatchlist: () -> Unit,
    modifier: Modifier = Modifier,
    quoteError: QuoteFetchFailure? = null
) {
    val hasValidQuote = quote != null && quote.price > 0.0
    val changePct = quote?.changePercent ?: 0.0
    val isPositive = changePct >= 0.0
    val sparkValues = quote?.sparkline.orEmpty()
    val status = quote?.dataStatus ?: if (quoteError != null) DataStatus.UNAVAILABLE else DataStatus.REFERENCE

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SlateSurface)
            .border(1.dp, HairlineBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
            .testTag("asset_row_${asset.symbol}"),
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
                    text = asset.symbol,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1
                )
                NasdaqTierBadge(tier = asset.marketTier)
                DataStatusBadge(status = status)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = asset.name,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (sparkValues.size >= 2) {
            MiniSparkline(
                values = sparkValues,
                isPositive = isPositive,
                modifier = Modifier
                    .width(44.dp)
                    .height(24.dp)
                    .padding(horizontal = 4.dp)
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (hasValidQuote) Formatters.formatPrice(quote!!.price) else "—",
                style = monoStyle(13.5f, FontWeight.SemiBold),
                color = if (hasValidQuote) TextPrimary else TextMuted
            )
            Spacer(modifier = Modifier.height(3.dp))
            if (hasValidQuote) {
                ChangePill(changePercent = changePct)
            } else if (quoteError != null) {
                Text(
                    text = quoteError.errorType.badgeLabel,
                    style = monoStyle(9f, FontWeight.Bold),
                    color = BearRed
                )
            } else {
                Text(
                    text = if (asset.isEtf) "ETF" else "NASDAQ",
                    style = monoStyle(9.5f, FontWeight.Medium),
                    color = TextMuted
                )
            }
        }

        IconButton(
            onClick = onToggleWatchlist,
            modifier = Modifier.testTag("watchlist_toggle_${asset.symbol}")
        ) {
            Icon(
                imageVector = if (isWatchlisted) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (isWatchlisted) "Remove ${asset.symbol} from watchlist" else "Add ${asset.symbol} to watchlist",
                tint = if (isWatchlisted) WarningAmber else TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
