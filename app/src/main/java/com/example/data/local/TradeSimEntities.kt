package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.CustomWatchlist
import com.example.model.PortfolioSnapshot
import com.example.model.Position
import com.example.model.PriceAlert
import com.example.model.TradeOrder
import com.example.model.TransactionRecord
import com.example.model.UserProfile
import com.example.model.WatchlistItem
import org.json.JSONArray

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val userId: String,
    val displayName: String,
    val email: String,
    val cashBalance: Double,
    val initialBalance: Double,
    val totalRealizedPnL: Double,
    val totalFeesPaid: Double,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "positions")
data class PositionEntity(
    @PrimaryKey val symbol: String,
    val name: String,
    val category: String,
    val quantity: Double,
    val averageCost: Double,
    val totalCostBasis: Double,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "orders",
    indices = [Index(value = ["createdAtMillis"]), Index(value = ["status"])]
)
data class TradeOrderEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val name: String,
    val category: String,
    val side: String,
    val orderType: String,
    val quantity: Double,
    val limitPrice: Double?,
    val executedPrice: Double?,
    val fee: Double,
    val totalValue: Double,
    val status: String,
    val provider: String,
    val dataStatus: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val filledAtMillis: Long?
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["orderId"], unique = true),
        Index(value = ["createdAtMillis"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val orderId: String,
    val symbol: String,
    val name: String,
    val category: String,
    val side: String,
    val orderType: String,
    val quantity: Double,
    val price: Double,
    val grossAmount: Double,
    val fee: Double,
    val netAmount: Double,
    val realizedPnL: Double,
    val provider: String,
    val createdAtMillis: Long
)

@Entity(tableName = "watchlist_items")
data class WatchlistItemEntity(
    @PrimaryKey val symbol: String,
    val name: String,
    val category: String,
    val exchange: String,
    val createdAtMillis: Long
)

@Entity(tableName = "custom_watchlists")
data class CustomWatchlistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val symbolsJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "price_alerts",
    indices = [Index(value = ["createdAtMillis"]), Index(value = ["status"])]
)
data class PriceAlertEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val name: String,
    val targetPrice: Double,
    val condition: String,
    val status: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val triggeredAtMillis: Long?
)

@Entity(
    tableName = "portfolio_snapshots",
    indices = [Index(value = ["createdAtMillis"])]
)
data class PortfolioSnapshotEntity(
    @PrimaryKey val id: String,
    val totalValue: Double,
    val cashBalance: Double,
    val investedValue: Double,
    val unrealizedPnL: Double,
    val realizedPnL: Double,
    val createdAtMillis: Long
)

// Mapping helpers
fun UserProfileEntity.toModel(): UserProfile = UserProfile(
    id = userId,
    userId = userId,
    email = email,
    displayName = displayName,
    cashBalance = cashBalance,
    initialBalance = initialBalance,
    totalRealizedPnL = totalRealizedPnL,
    totalFeesPaid = totalFeesPaid,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun PositionEntity.toModel(): Position = Position(
    id = symbol,
    symbol = symbol,
    name = name,
    category = category,
    quantity = quantity,
    averageCost = averageCost,
    totalCostBasis = totalCostBasis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun TradeOrderEntity.toModel(): TradeOrder = TradeOrder(
    id = id,
    symbol = symbol,
    name = name,
    category = category,
    side = side,
    orderType = orderType,
    quantity = quantity,
    limitPrice = limitPrice,
    executedPrice = executedPrice,
    fee = fee,
    totalValue = totalValue,
    status = status,
    provider = provider,
    dataStatus = dataStatus,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    filledAtMillis = filledAtMillis
)

fun TransactionEntity.toModel(): TransactionRecord = TransactionRecord(
    id = id,
    orderId = orderId,
    symbol = symbol,
    name = name,
    category = category,
    side = side,
    orderType = orderType,
    quantity = quantity,
    price = price,
    grossAmount = grossAmount,
    fee = fee,
    netAmount = netAmount,
    realizedPnL = realizedPnL,
    provider = provider,
    createdAtMillis = createdAtMillis
)

fun WatchlistItemEntity.toModel(): WatchlistItem = WatchlistItem(
    id = symbol,
    symbol = symbol,
    name = name,
    category = category,
    exchange = exchange,
    createdAtMillis = createdAtMillis
)

fun CustomWatchlistEntity.toModel(): CustomWatchlist = CustomWatchlist(
    id = id,
    name = name,
    symbols = decodeSymbolsList(symbolsJson),
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun PriceAlertEntity.toModel(): PriceAlert = PriceAlert(
    id = id,
    symbol = symbol,
    name = name,
    targetPrice = targetPrice,
    condition = condition,
    status = status,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    triggeredAtMillis = triggeredAtMillis
)

fun PortfolioSnapshotEntity.toModel(): PortfolioSnapshot = PortfolioSnapshot(
    id = id,
    totalValue = totalValue,
    cashBalance = cashBalance,
    investedValue = investedValue,
    unrealizedPnL = unrealizedPnL,
    realizedPnL = realizedPnL,
    createdAtMillis = createdAtMillis
)

fun encodeSymbolsList(symbols: List<String>): String {
    val arr = JSONArray()
    symbols.forEach { arr.put(it) }
    return arr.toString()
}

fun decodeSymbolsList(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim().uppercase()
                if (s.isNotEmpty()) add(s)
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
