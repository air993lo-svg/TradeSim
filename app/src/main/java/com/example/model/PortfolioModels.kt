package com.example.model

enum class OrderSide {
    BUY, SELL;

    companion object {
        fun fromRaw(raw: String?): OrderSide =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BUY
    }
}

enum class OrderType(val label: String) {
    MARKET("Market"),
    LIMIT("Limit");

    companion object {
        fun fromRaw(raw: String?): OrderType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MARKET
    }
}

enum class OrderStatus(val label: String) {
    PENDING("Pending"),
    FILLED("Filled"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class AlertCondition(val label: String) {
    ABOVE("Price rises to / above"),
    BELOW("Price drops to / below");

    companion object {
        fun fromRaw(raw: String?): AlertCondition =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ABOVE
    }
}

enum class AlertStatus(val label: String) {
    ACTIVE("Active"),
    TRIGGERED("Triggered"),
    DISABLED("Paused");

    companion object {
        fun fromRaw(raw: String?): AlertStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

data class UserProfile(
    val id: String = LOCAL_USER_ID,
    val userId: String = LOCAL_USER_ID,
    val email: String = "",
    val displayName: String = DEFAULT_DISPLAY_NAME,
    val cashBalance: Double = INITIAL_VIRTUAL_BALANCE,
    val initialBalance: Double = INITIAL_VIRTUAL_BALANCE,
    val totalRealizedPnL: Double = 0.0,
    val totalFeesPaid: Double = 0.0,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    companion object {
        const val LOCAL_USER_ID = "local_trader"
        const val DEFAULT_DISPLAY_NAME = "Paper Trader"
        const val INITIAL_VIRTUAL_BALANCE = 3_000.0
    }
}

data class Position(
    val id: String = "",
    val symbol: String = "",
    val name: String = "",
    val category: String = AssetCategory.STOCK.name,
    val quantity: Double = 0.0,
    val averageCost: Double = 0.0,
    val totalCostBasis: Double = 0.0,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
) {
    fun assetCategory(): AssetCategory = AssetCategory.fromRaw(category)
}

data class TradeOrder(
    val id: String = "",
    val symbol: String = "",
    val name: String = "",
    val category: String = AssetCategory.STOCK.name,
    val side: String = OrderSide.BUY.name,
    val orderType: String = OrderType.MARKET.name,
    val quantity: Double = 0.0,
    val limitPrice: Double? = null,
    val executedPrice: Double? = null,
    val fee: Double = 0.0,
    val totalValue: Double = 0.0,
    val status: String = OrderStatus.PENDING.name,
    val provider: String = "",
    val dataStatus: String = DataStatus.DELAYED.name,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val filledAtMillis: Long? = null
) {
    fun orderSide(): OrderSide = OrderSide.fromRaw(side)
    fun orderKind(): OrderType = OrderType.fromRaw(orderType)
    fun orderStatus(): OrderStatus = OrderStatus.fromRaw(status)
    fun assetCategory(): AssetCategory = AssetCategory.fromRaw(category)
    fun quoteStatus(): DataStatus = DataStatus.fromRaw(dataStatus)
}

data class TransactionRecord(
    val id: String = "",
    val orderId: String = "",
    val symbol: String = "",
    val name: String = "",
    val category: String = AssetCategory.STOCK.name,
    val side: String = OrderSide.BUY.name,
    val orderType: String = OrderType.MARKET.name,
    val quantity: Double = 0.0,
    val price: Double = 0.0,
    val grossAmount: Double = 0.0,
    val fee: Double = 0.0,
    val netAmount: Double = 0.0,
    val realizedPnL: Double = 0.0,
    val provider: String = "",
    val createdAtMillis: Long = 0L
) {
    fun orderSide(): OrderSide = OrderSide.fromRaw(side)
    fun orderKind(): OrderType = OrderType.fromRaw(orderType)
    fun assetCategory(): AssetCategory = AssetCategory.fromRaw(category)
}

data class WatchlistItem(
    val id: String = "",
    val symbol: String = "",
    val name: String = "",
    val category: String = AssetCategory.STOCK.name,
    val exchange: String = "NASDAQ",
    val createdAtMillis: Long = 0L
) {
    fun assetCategory(): AssetCategory = AssetCategory.fromRaw(category)
}

data class CustomWatchlist(
    val id: String = "",
    val name: String = "",
    val symbols: List<String> = emptyList(),
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

data class PriceAlert(
    val id: String = "",
    val symbol: String = "",
    val name: String = "",
    val targetPrice: Double = 0.0,
    val condition: String = AlertCondition.ABOVE.name,
    val status: String = AlertStatus.ACTIVE.name,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val triggeredAtMillis: Long? = null
) {
    fun alertCondition(): AlertCondition = AlertCondition.fromRaw(condition)
    fun alertStatus(): AlertStatus = AlertStatus.fromRaw(status)
}

data class PortfolioSnapshot(
    val id: String = "",
    val totalValue: Double = UserProfile.INITIAL_VIRTUAL_BALANCE,
    val cashBalance: Double = UserProfile.INITIAL_VIRTUAL_BALANCE,
    val investedValue: Double = 0.0,
    val unrealizedPnL: Double = 0.0,
    val realizedPnL: Double = 0.0,
    val createdAtMillis: Long = 0L
)

data class PortfolioMetrics(
    val totalValue: Double,
    val cashBalance: Double,
    val investedValue: Double,
    val costBasis: Double,
    val unrealizedPnL: Double,
    val dailyPnL: Double,
    val realizedPnL: Double,
    val totalReturnPnL: Double,
    val totalReturnPercent: Double,
    val totalFeesPaid: Double
)

data class TradingStats(
    val totalTrades: Int = 0,
    val buyCount: Int = 0,
    val sellCount: Int = 0,
    val winningTrades: Int = 0,
    val losingTrades: Int = 0,
    val winRatePercent: Double = 0.0,
    val averagePnLPerTrade: Double = 0.0,
    val bestSymbol: String? = null,
    val bestPnL: Double = 0.0,
    val worstSymbol: String? = null,
    val worstPnL: Double = 0.0,
    val totalFeesPaid: Double = 0.0
)

data class AllocationSlice(
    val label: String,
    val value: Double,
    val percent: Double,
    val isCash: Boolean = false
)
