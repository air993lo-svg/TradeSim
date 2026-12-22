package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ChartTimeframe
import com.example.model.ChartType
import com.example.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.tradeSimDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tradesim_user_prefs"
)

data class UserSettings(
    val displayName: String = UserProfile.DEFAULT_DISPLAY_NAME,
    val notificationsEnabled: Boolean = false,
    val lastTradeSymbol: String = "AAPL",
    val preferredChartType: ChartType = ChartType.CANDLESTICK,
    val preferredTimeframe: ChartTimeframe = ChartTimeframe.D1
)

class UserPreferencesDataStore(
    private val context: Context
) {
    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val LAST_TRADE_SYMBOL = stringPreferencesKey("last_trade_symbol")
        val PREFERRED_CHART_TYPE = stringPreferencesKey("preferred_chart_type")
        val PREFERRED_TIMEFRAME = stringPreferencesKey("preferred_timeframe")
    }

    val settingsFlow: Flow<UserSettings> = context.tradeSimDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserSettings(
                displayName = prefs[Keys.DISPLAY_NAME]?.ifBlank { UserProfile.DEFAULT_DISPLAY_NAME }
                    ?: UserProfile.DEFAULT_DISPLAY_NAME,
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: false,
                lastTradeSymbol = prefs[Keys.LAST_TRADE_SYMBOL]?.ifBlank { "AAPL" } ?: "AAPL",
                preferredChartType = prefs[Keys.PREFERRED_CHART_TYPE]?.let { raw ->
                    ChartType.entries.firstOrNull { it.name == raw }
                } ?: ChartType.CANDLESTICK,
                preferredTimeframe = prefs[Keys.PREFERRED_TIMEFRAME]?.let { raw ->
                    ChartTimeframe.entries.firstOrNull { it.name == raw }
                } ?: ChartTimeframe.D1
            )
        }

    suspend fun setDisplayName(name: String) {
        val clean = name.trim().ifBlank { UserProfile.DEFAULT_DISPLAY_NAME }.take(80)
        context.tradeSimDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = clean
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.tradeSimDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setLastTradeSymbol(symbol: String) {
        val clean = symbol.trim().uppercase()
        if (clean.isEmpty()) return
        context.tradeSimDataStore.edit { prefs ->
            prefs[Keys.LAST_TRADE_SYMBOL] = clean
        }
    }

    suspend fun setPreferredChartType(chartType: ChartType) {
        context.tradeSimDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_CHART_TYPE] = chartType.name
        }
    }

    suspend fun setPreferredTimeframe(timeframe: ChartTimeframe) {
        context.tradeSimDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_TIMEFRAME] = timeframe.name
        }
    }
}
