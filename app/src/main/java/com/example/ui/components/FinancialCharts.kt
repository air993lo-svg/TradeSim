package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.AllocationSlice
import com.example.model.CandleStick
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.PortfolioSnapshot
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.BearRed
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.monoStyle
import com.example.util.Formatters
import kotlin.math.roundToInt

@Composable
fun MiniSparkline(
    values: List<Double>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val strokeColor = if (isPositive) BullEmerald else BearRed
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minVal = values.minOrNull() ?: return@Canvas
        val maxVal = values.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).takeIf { it > 0.0 } ?: (maxVal * 0.01).coerceAtLeast(1.0)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        values.forEachIndexed { idx, v ->
            val x = idx * stepX
            val normalized = ((v - minVal) / range).toFloat()
            val y = size.height - (normalized * size.height * 0.84f) - size.height * 0.08f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(strokeColor.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = size.height
            )
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun InteractiveMarketChart(
    candles: List<CandleStick>,
    chartType: ChartType,
    timeframe: ChartTimeframe,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    isUnavailable: Boolean = false,
    showOhlcHeader: Boolean = true,
    onCrosshairCandle: ((CandleStick?) -> Unit)? = null
) {
    var visibleCount by remember(candles.size) { mutableIntStateOf(candles.size.coerceIn(20, 60)) }
    var panOffset by remember(candles.size) { mutableFloatStateOf(0f) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    val safeVisibleCount = visibleCount.coerceIn(10, candles.size.coerceAtLeast(10))
    val maxStart = (candles.size - safeVisibleCount).coerceAtLeast(0)
    val startIndex = (maxStart - panOffset.roundToInt()).coerceIn(0, maxStart)
    val endIndex = (startIndex + safeVisibleCount).coerceAtMost(candles.size)
    val visibleCandles = if (candles.isNotEmpty()) candles.subList(startIndex, endIndex) else emptyList()

    val activeCandle = selectedIndex?.let { idx ->
        visibleCandles.getOrNull(idx)
    } ?: visibleCandles.lastOrNull()

    val isPositiveSeries = if (visibleCandles.size >= 2) {
        visibleCandles.last().close >= visibleCandles.first().open
    } else true
    val seriesColor = if (isPositiveSeries) BullEmerald else BearRed

    Column(modifier = modifier) {
        if (showOhlcHeader && activeCandle != null) {
            val isIntraday = timeframe in setOf(
                ChartTimeframe.M1, ChartTimeframe.M5, ChartTimeframe.M15,
                ChartTimeframe.M30, ChartTimeframe.H1, ChartTimeframe.H4
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OhlcTag("O", Formatters.formatPrice(activeCandle.open), TextSecondary)
                    OhlcTag("H", Formatters.formatPrice(activeCandle.high), BullEmerald)
                    OhlcTag("L", Formatters.formatPrice(activeCandle.low), BearRed)
                    OhlcTag("C", Formatters.formatPrice(activeCandle.close), TextPrimary)
                }
                Text(
                    text = Formatters.formatChartLabel(activeCandle.timestampMillis, isIntraday),
                    style = monoStyle(10f, FontWeight.Medium),
                    color = TextMuted
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianCanvas.copy(alpha = 0.55f))
                .pointerInput(candles, safeVisibleCount) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (candles.isNotEmpty() && zoom != 1f) {
                            val newCount = (visibleCount / zoom).roundToInt()
                                .coerceIn(12, candles.size.coerceAtLeast(12))
                            visibleCount = newCount
                        }
                        if (pan.x != 0f && size.width > 0) {
                            val candleWidthPx = size.width / safeVisibleCount.toFloat()
                            val shift = pan.x / candleWidthPx.coerceAtLeast(4f)
                            panOffset = (panOffset + shift).coerceIn(0f, maxStart.toFloat())
                        }
                    }
                }
                .pointerInput(visibleCandles) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (visibleCandles.isNotEmpty()) {
                                val chartW = size.width * 0.82f
                                val idx = ((offset.x / chartW).coerceIn(0f, 1f) * (visibleCandles.size - 1)).roundToInt()
                                selectedIndex = idx
                                onCrosshairCandle?.invoke(visibleCandles.getOrNull(idx))
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (visibleCandles.isNotEmpty()) {
                                val chartW = size.width * 0.82f
                                val idx = ((change.position.x / chartW).coerceIn(0f, 1f) * (visibleCandles.size - 1)).roundToInt()
                                selectedIndex = idx
                                onCrosshairCandle?.invoke(visibleCandles.getOrNull(idx))
                            }
                        },
                        onDragEnd = {
                            selectedIndex = null
                            onCrosshairCandle?.invoke(null)
                        },
                        onDragCancel = {
                            selectedIndex = null
                            onCrosshairCandle?.invoke(null)
                        }
                    )
                }
        ) {
            if (isLoading && visibleCandles.isEmpty()) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = BullEmerald,
                    strokeWidth = 2.dp
                )
            } else if (visibleCandles.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isUnavailable) "Historical data unavailable" else "No chart data available",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    if (isUnavailable) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "No synthetic candles are generated. Try another timeframe or retry when the provider responds.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val maxPrice = visibleCandles.maxOf { it.high }
                val minPrice = visibleCandles.minOf { it.low }
                val priceRange = (maxPrice - minPrice).takeIf { it > 0.0 } ?: (maxPrice * 0.01).coerceAtLeast(1.0)
                val maxVol = visibleCandles.maxOf { it.volume }.takeIf { it > 0.0 } ?: 1.0

                Row(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .weight(0.83f)
                            .fillMaxSize()
                            .padding(start = 6.dp, top = 8.dp, bottom = 6.dp)
                    ) {
                        val w = size.width
                        val h = size.height
                        val priceAreaH = h * 0.78f
                        val volTopY = h * 0.82f
                        val volH = h - volTopY

                        // Subtle horizontal dashed gridlines
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        for (i in 0..3) {
                            val gy = (priceAreaH / 3f) * i
                            drawLine(
                                color = HairlineBorder.copy(alpha = 0.65f),
                                start = Offset(0f, gy),
                                end = Offset(w, gy),
                                strokeWidth = 1f,
                                pathEffect = dash
                            )
                        }

                        fun priceToY(p: Double): Float {
                            val norm = ((p - minPrice) / priceRange).toFloat()
                            return priceAreaH - (norm * priceAreaH * 0.92f) - priceAreaH * 0.04f
                        }

                        val slotW = w / visibleCandles.size.coerceAtLeast(1)

                        // Volume histogram bars at bottom
                        visibleCandles.forEachIndexed { i, c ->
                            val isUp = c.close >= c.open
                            val barColor = (if (isUp) BullEmerald else BearRed).copy(alpha = 0.30f)
                            val barH = ((c.volume / maxVol).toFloat() * volH).coerceAtLeast(2f)
                            val barW = (slotW * 0.62f).coerceAtLeast(2f)
                            val cx = i * slotW + slotW / 2f
                            drawRect(
                                color = barColor,
                                topLeft = Offset(cx - barW / 2f, h - barH),
                                size = Size(barW, barH)
                            )
                        }

                        when (chartType) {
                            ChartType.CANDLESTICK -> {
                                val bodyW = (slotW * 0.64f).coerceIn(2.5f, 18f)
                                visibleCandles.forEachIndexed { i, c ->
                                    val isUp = c.close >= c.open
                                    val color = if (isUp) BullEmerald else BearRed
                                    val cx = i * slotW + slotW / 2f
                                    val yHigh = priceToY(c.high)
                                    val yLow = priceToY(c.low)
                                    val yOpen = priceToY(c.open)
                                    val yClose = priceToY(c.close)

                                    drawLine(
                                        color = color,
                                        start = Offset(cx, yHigh),
                                        end = Offset(cx, yLow),
                                        strokeWidth = 1.6f
                                    )
                                    val topY = minOf(yOpen, yClose)
                                    val rectH = kotlin.math.abs(yClose - yOpen).coerceAtLeast(2f)
                                    drawRect(
                                        color = color,
                                        topLeft = Offset(cx - bodyW / 2f, topY),
                                        size = Size(bodyW, rectH)
                                    )
                                }
                            }

                            ChartType.LINE, ChartType.AREA, ChartType.TRADINGVIEW -> {
                                val linePath = Path()
                                val fillPath = Path()
                                visibleCandles.forEachIndexed { i, c ->
                                    val cx = i * slotW + slotW / 2f
                                    val cy = priceToY(c.close)
                                    if (i == 0) {
                                        linePath.moveTo(cx, cy)
                                        fillPath.moveTo(cx, priceAreaH)
                                        fillPath.lineTo(cx, cy)
                                    } else {
                                        linePath.lineTo(cx, cy)
                                        fillPath.lineTo(cx, cy)
                                    }
                                }
                                if (visibleCandles.isNotEmpty()) {
                                    val lastX = (visibleCandles.size - 1) * slotW + slotW / 2f
                                    fillPath.lineTo(lastX, priceAreaH)
                                    fillPath.close()
                                }
                                if (chartType == ChartType.AREA || chartType == ChartType.TRADINGVIEW) {
                                    drawPath(
                                        path = fillPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(seriesColor.copy(alpha = 0.30f), Color.Transparent),
                                            startY = 0f,
                                            endY = priceAreaH
                                        )
                                    )
                                }
                                drawPath(
                                    path = linePath,
                                    color = seriesColor,
                                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }

                        // Latest price dashed reference line
                        val latestCloseY = priceToY(visibleCandles.last().close)
                        drawLine(
                            color = seriesColor.copy(alpha = 0.55f),
                            start = Offset(0f, latestCloseY),
                            end = Offset(w, latestCloseY),
                            strokeWidth = 1.2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                        )

                        // Crosshair scrub overlay
                        selectedIndex?.let { sIdx ->
                            val c = visibleCandles.getOrNull(sIdx) ?: return@let
                            val cx = sIdx * slotW + slotW / 2f
                            val cy = priceToY(c.close)
                            drawLine(
                                color = TextSecondary.copy(alpha = 0.7f),
                                start = Offset(cx, 0f),
                                end = Offset(cx, h),
                                strokeWidth = 1.3f,
                                pathEffect = dash
                            )
                            drawLine(
                                color = TextSecondary.copy(alpha = 0.7f),
                                start = Offset(0f, cy),
                                end = Offset(w, cy),
                                strokeWidth = 1.3f,
                                pathEffect = dash
                            )
                            drawCircle(color = TextPrimary, radius = 5.dp.toPx(), center = Offset(cx, cy))
                            drawCircle(color = seriesColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
                        }
                    }

                    // Right Price Scale Axis
                    Column(
                        modifier = Modifier
                            .weight(0.17f)
                            .fillMaxSize()
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(Formatters.formatPrice(maxPrice), style = monoStyle(9.5f), color = TextMuted)
                        Text(Formatters.formatPrice(minPrice + priceRange * 0.66), style = monoStyle(9.5f), color = TextMuted)
                        Text(Formatters.formatPrice(minPrice + priceRange * 0.33), style = monoStyle(9.5f), color = TextMuted)
                        Text(Formatters.formatPrice(minPrice), style = monoStyle(9.5f), color = TextMuted)
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun OhlcTag(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = "$label ", style = monoStyle(10f, FontWeight.Bold), color = TextMuted)
        Text(text = value, style = monoStyle(10f, FontWeight.SemiBold), color = color)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TradingViewEmbedChart(
    tradingViewSymbol: String,
    interval: String,
    modifier: Modifier = Modifier
) {
    val html = remember(tradingViewSymbol, interval) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
          <style>
            html, body, #tv_container { margin:0; padding:0; width:100%; height:100%; background:#090C12; overflow:hidden; }
          </style>
        </head>
        <body>
          <div id="tv_container"></div>
          <script type="text/javascript" src="https://s3.tradingview.com/tv.js"></script>
          <script type="text/javascript">
            new TradingView.widget({
              "autosize": true,
              "symbol": "$tradingViewSymbol",
              "interval": "$interval",
              "timezone": "Etc/UTC",
              "theme": "dark",
              "style": "1",
              "locale": "en",
              "backgroundColor": "#090C12",
              "gridColor": "rgba(35, 45, 66, 0.45)",
              "hide_top_toolbar": false,
              "hide_legend": false,
              "save_image": false,
              "allow_symbol_change": false,
              "container_id": "tv_container"
            });
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianCanvas)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    setBackgroundColor(android.graphics.Color.parseColor("#090C12"))
                    webViewClient = WebViewClient()
                    loadDataWithBaseURL("https://www.tradingview.com", html, "text/html", "UTF-8", null)
                }
            },
            update = { webView ->
                webView.loadDataWithBaseURL("https://www.tradingview.com", html, "text/html", "UTF-8", null)
            }
        )
    }
}

@Composable
fun PortfolioPerformanceChart(
    snapshots: List<PortfolioSnapshot>,
    currentTotalValue: Double,
    initialBalance: Double,
    modifier: Modifier = Modifier
) {
    val points = remember(snapshots, currentTotalValue, initialBalance) {
        val list = snapshots.map { it.totalValue }.toMutableList()
        if (list.isEmpty()) list.add(initialBalance)
        list.add(currentTotalValue)
        if (list.size == 2 && list[0] == list[1]) {
            list.add(0, initialBalance)
        }
        list
    }
    val isPositive = currentTotalValue >= initialBalance
    val lineColor = if (isPositive) BullEmerald else BearRed

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SlateElevated.copy(alpha = 0.4f))
        ) {
            val minVal = (points.minOrNull() ?: initialBalance).let { minOf(it, initialBalance) }
            val maxVal = (points.maxOrNull() ?: initialBalance).let { maxOf(it, initialBalance) }
            val pad = ((maxVal - minVal) * 0.15).coerceAtLeast((initialBalance * 0.04).coerceAtLeast(25.0))
            val low = minVal - pad
            val high = maxVal + pad
            val range = (high - low).coerceAtLeast(1.0)

            fun valToY(v: Double): Float {
                val norm = ((v - low) / range).toFloat()
                return size.height - (norm * size.height * 0.88f) - size.height * 0.06f
            }

            // Baseline initial balance dashed line
            val baselineY = valToY(initialBalance)
            drawLine(
                color = HairlineBorder,
                start = Offset(0f, baselineY),
                end = Offset(size.width, baselineY),
                strokeWidth = 1.4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            )

            val stepX = size.width / (points.size - 1).coerceAtLeast(1)
            val linePath = Path()
            val fillPath = Path()
            points.forEachIndexed { i, v ->
                val x = i * stepX
                val y = valToY(v)
                if (i == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(size.width, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                    startY = 0f,
                    endY = size.height
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val lastX = size.width
            val lastY = valToY(points.last())
            drawCircle(color = lineColor.copy(alpha = 0.3f), radius = 8.dp.toPx(), center = Offset(lastX - 6f, lastY))
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(lastX - 6f, lastY))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Start ${Formatters.formatCurrency(initialBalance)}", style = monoStyle(10.5f), color = TextMuted)
            Text("Now ${Formatters.formatCurrency(currentTotalValue)}", style = monoStyle(10.5f, FontWeight.SemiBold), color = lineColor)
        }
    }
}

@Composable
fun PortfolioAllocationChart(
    slices: List<AllocationSlice>,
    modifier: Modifier = Modifier
) {
    val palette = remember {
        listOf(
            BullEmerald,
            AccentBlue,
            AccentCyan,
            AccentPurple,
            WarningAmber,
            BearRed,
            Color(0xFF94A3B8)
        )
    }

    if (slices.isEmpty()) {
        Text(
            text = "No allocation data yet.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = modifier
        )
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(124.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 18.dp.toPx()
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                var startAngle = -90f
                val totalPct = slices.sumOf { it.percent }.coerceAtLeast(0.01)

                slices.forEachIndexed { idx, slice ->
                    val sweep = ((slice.percent / totalPct) * 360.0).toFloat()
                    val color = if (slice.isCash) TextSecondary.copy(alpha = 0.6f)
                    else palette[idx % palette.size]
                    drawArc(
                        color = color,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 1.5f).coerceAtLeast(0.5f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${slices.size}",
                    style = monoStyle(16f, FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = if (slices.size == 1) "Bucket" else "Buckets",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            slices.forEachIndexed { idx, slice ->
                val color = if (slice.isCash) TextSecondary.copy(alpha = 0.6f)
                else palette[idx % palette.size]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f%%", slice.percent),
                        style = monoStyle(11f, FontWeight.SemiBold),
                        color = TextSecondary
                    )
                }
            }
        }
    }
}
