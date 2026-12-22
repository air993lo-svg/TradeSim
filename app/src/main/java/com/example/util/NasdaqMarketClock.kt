package com.example.util

import com.example.model.MarketSessionStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Computes Nasdaq regular & extended-hours trading sessions using America/New_York Eastern Time.
 * Compatible with API 24+ (uses java.util.Calendar / TimeZone rather than java.time).
 */
object NasdaqMarketClock {

    private val easternTz: TimeZone = TimeZone.getTimeZone("America/New_York")

    fun currentSession(nowMillis: Long = System.currentTimeMillis()): MarketSessionStatus {
        val cal = Calendar.getInstance(easternTz).apply { timeInMillis = nowMillis }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
            return MarketSessionStatus.CLOSED
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val minutesFromMidnight = hour * 60 + minute

        return when (minutesFromMidnight) {
            in (4 * 60) until (9 * 60 + 30) -> MarketSessionStatus.PRE_MARKET
            in (9 * 60 + 30) until (16 * 60) -> MarketSessionStatus.OPEN
            in (16 * 60) until (20 * 60) -> MarketSessionStatus.AFTER_HOURS
            else -> MarketSessionStatus.CLOSED
        }
    }

    fun formattedEasternTime(nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("HH:mm 'ET'", Locale.US).apply { timeZone = easternTz }
        return fmt.format(Date(nowMillis))
    }

    fun sessionDetail(status: MarketSessionStatus): String = when (status) {
        MarketSessionStatus.OPEN -> "Regular Hours (09:30–16:00 ET)"
        MarketSessionStatus.PRE_MARKET -> "Pre-Market (04:00–09:30 ET)"
        MarketSessionStatus.AFTER_HOURS -> "After-Hours (16:00–20:00 ET)"
        MarketSessionStatus.CLOSED -> "Opens Mon–Fri 09:30 ET"
    }
}
