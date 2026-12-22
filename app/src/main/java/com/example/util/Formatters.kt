package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val usd2 = NumberFormat.getCurrencyInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }

    private val usd4 = NumberFormat.getCurrencyInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 4
    }

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val dateTimeFormat = SimpleDateFormat("MMM d, HH:mm", Locale.US)
    private val chartDateFormat = SimpleDateFormat("MMM d", Locale.US)

    fun formatPrice(value: Double): String {
        if (!value.isFinite()) return "$0.00"
        return if (abs(value) in 0.0001..1.9999) usd4.format(value) else usd2.format(value)
    }

    fun formatCurrency(value: Double): String {
        if (!value.isFinite()) return "$0.00"
        return usd2.format(value)
    }

    fun formatSignedCurrency(value: Double): String {
        if (!value.isFinite()) return "$0.00"
        val prefix = if (value > 0) "+" else if (value < 0) "-" else ""
        return "$prefix${usd2.format(abs(value))}"
    }

    fun formatPercent(value: Double): String {
        if (!value.isFinite()) return "0.00%"
        val prefix = if (value > 0) "+" else ""
        return String.format(Locale.US, "%s%.2f%%", prefix, value)
    }

    fun formatQuantity(value: Double): String {
        if (!value.isFinite()) return "0"
        return when {
            value == 0.0 -> "0"
            abs(value) >= 100 -> String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
            abs(value) >= 1 -> String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
            else -> String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
        }
    }

    fun formatVolume(volume: Double): String {
        if (!volume.isFinite() || volume <= 0.0) return "—"
        return when {
            volume >= 1_000_000_000 -> String.format(Locale.US, "%.2fB", volume / 1_000_000_000.0)
            volume >= 1_000_000 -> String.format(Locale.US, "%.2fM", volume / 1_000_000.0)
            volume >= 1_000 -> String.format(Locale.US, "%.1fK", volume / 1_000.0)
            else -> String.format(Locale.US, "%.0f", volume)
        }
    }

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return "—"
        return timeFormat.format(Date(millis))
    }

    fun formatDateTime(date: Date?): String {
        if (date == null) return "Pending"
        return dateTimeFormat.format(date)
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "Pending"
        return dateTimeFormat.format(Date(millis))
    }

    fun formatChartLabel(millis: Long, isIntraday: Boolean): String {
        return if (isIntraday) {
            SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))
        } else {
            chartDateFormat.format(Date(millis))
        }
    }

    fun sanitizeDocId(symbol: String): String {
        return symbol.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9_\\-]"), "_")
    }
}
