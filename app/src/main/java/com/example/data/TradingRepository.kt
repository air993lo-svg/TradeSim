package com.example.data

import androidx.room.withTransaction
import com.example.data.local.CustomWatchlistEntity
import com.example.data.local.PortfolioSnapshotEntity
import com.example.data.local.PositionEntity
import com.example.data.local.PriceAlertEntity
import com.example.data.local.TradeOrderEntity
import com.example.data.local.TradeSimDatabase
import com.example.data.local.TransactionEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.WatchlistItemEntity
import com.example.data.local.decodeSymbolsList
import com.example.data.local.encodeSymbolsList
import com.example.data.local.toModel
import com.example.model.AlertCondition
import com.example.model.AlertStatus
import com.example.model.AssetQuote
import com.example.model.CustomWatchlist
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.OrderSide
import com.example.model.OrderStatus
import com.example.model.OrderType
import com.example.model.PortfolioMetrics
import com.example.model.PortfolioSnapshot
import com.example.model.Position
import com.example.model.PriceAlert
import com.example.model.TradeOrder
import com.example.model.TransactionRecord
import com.example.model.UserProfile
import com.example.model.WatchlistItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Local Room-backed trading repository.
 * Completely independent from remote market data providers so portfolio data,
 * positions, order history, watchlists, and alerts work 100% offline.
 */
class TradingRepository(
    private val database: TradeSimDatabase
) {
    private val dao = database.tradeSimDao()

    suspend fun ensureUserProfileInitialized(
        userId: String = UserProfile.LOCAL_USER_ID,
        email: String = "",
        displayName: String = UserProfile.DEFAULT_DISPLAY_NAME
    ): Result<Unit> = runSafe {
        database.withTransaction {
            val existing = dao.getProfileOnce(userId)
            if (existing == null) {
                val now = System.currentTimeMillis()
                dao.insertProfileIfAbsent(
                    UserProfileEntity(
                        userId = userId,
                        displayName = displayName.ifBlank { UserProfile.DEFAULT_DISPLAY_NAME }.take(80),
                        email = email.take(200),
                        cashBalance = UserProfile.INITIAL_VIRTUAL_BALANCE,
                        initialBalance = UserProfile.INITIAL_VIRTUAL_BALANCE,
                        totalRealizedPnL = 0.0,
                        totalFeesPaid = 0.0,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )

                val starters = listOf(
                    WatchlistItemEntity("AAPL", "Apple Inc. - Common Stock", "STOCK", "NASDAQ", now),
                    WatchlistItemEntity("MSFT", "Microsoft Corporation - Common Stock", "STOCK", "NASDAQ", now),
                    WatchlistItemEntity("NVDA", "NVIDIA Corporation - Common Stock", "STOCK", "NASDAQ", now),
                    WatchlistItemEntity("QQQ", "Invesco QQQ Trust, Series 1", "ETF", "NASDAQ", now),
                    WatchlistItemEntity("TLT", "iShares 20+ Year Treasury Bond ETF", "ETF", "NASDAQ", now)
                )
                dao.insertWatchlistItemsIgnore(starters)

                dao.insertSnapshot(
                    PortfolioSnapshotEntity(
                        id = "snap_initial",
                        totalValue = UserProfile.INITIAL_VIRTUAL_BALANCE,
                        cashBalance = UserProfile.INITIAL_VIRTUAL_BALANCE,
                        investedValue = 0.0,
                        unrealizedPnL = 0.0,
                        realizedPnL = 0.0,
                        createdAtMillis = now
                    )
                )
            }
        }
    }

    suspend fun updateDisplayName(
        userId: String = UserProfile.LOCAL_USER_ID,
        displayName: String
    ): Result<Unit> = runSafe {
        val clean = displayName.trim().ifBlank { UserProfile.DEFAULT_DISPLAY_NAME }.take(80)
        database.withTransaction {
            val existing = dao.getProfileOnce(userId)
                ?: throw IllegalStateException("Local trader profile not found.")
            dao.updateProfile(
                existing.copy(
                    displayName = clean,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun observeProfile(userId: String = UserProfile.LOCAL_USER_ID): Flow<UserProfile?> =
        dao.observeProfile(userId).map { it?.toModel() }

    fun observePositions(userId: String = UserProfile.LOCAL_USER_ID): Flow<List<Position>> =
        dao.observePositions().map { list -> list.map { it.toModel() } }

    fun observeOrders(userId: String = UserProfile.LOCAL_USER_ID): Flow<List<TradeOrder>> =
        dao.observeOrders().map { list -> list.map { it.toModel() } }

    fun observeTransactions(userId: String = UserProfile.LOCAL_USER_ID): Flow<List<TransactionRecord>> =
        dao.observeTransactions().map { list -> list.map { it.toModel() } }

    fun observeWatchlist(userId: String = UserProfile.LOCAL_USER_ID): Flow<List<WatchlistItem>> =
        dao.observeWatchlist().map { list -> list.map { it.toModel() } }

    fun observeCustomWatchlists(userId: String = UserProfile.LOCAL_USER_ID): Flow<List<CustomWatchlist>> =
        dao.observeCustomWatchlists().map { list -> list.map { it.toModel() } }

    fun observePriceAlerts(userId: String = UserProfile.LOCAL_USER_ID): Flow<List<PriceAlert>> =
        dao.observePriceAlerts().map { list -> list.map { it.toModel() } }

    fun observeSnapshots(userId: String = UserProfile.LOCAL_USER_ID): Flow<List<PortfolioSnapshot>> =
        dao.observeSnapshots().map { list -> list.map { it.toModel() } }

    suspend fun toggleWatchlist(
        userId: String = UserProfile.LOCAL_USER_ID,
        asset: MarketAsset,
        currentlyWatchlisted: Boolean
    ): Result<Boolean> = runSafe {
        val symbol = asset.symbol.trim().uppercase()
        if (currentlyWatchlisted) {
            dao.deleteWatchlistItem(symbol)
            false
        } else {
            dao.insertWatchlistItem(
                WatchlistItemEntity(
                    symbol = symbol,
                    name = asset.name.take(160),
                    category = asset.category.name,
                    exchange = asset.exchange.take(40),
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun createCustomWatchlist(
        userId: String = UserProfile.LOCAL_USER_ID,
        name: String
    ): Result<String> = runSafe {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotEmpty()) { "Watchlist name cannot be empty." }
        val now = System.currentTimeMillis()
        val listId = "wl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        dao.upsertCustomWatchlist(
            CustomWatchlistEntity(
                id = listId,
                name = cleanName,
                symbolsJson = encodeSymbolsList(emptyList()),
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        listId
    }

    suspend fun toggleSymbolInCustomWatchlist(
        userId: String = UserProfile.LOCAL_USER_ID,
        watchlist: CustomWatchlist,
        symbol: String
    ): Result<Boolean> = runSafe {
        val upper = symbol.trim().uppercase()
        database.withTransaction {
            val current = dao.getCustomWatchlistOnce(watchlist.id)
                ?: throw IllegalStateException("Watchlist not found.")
            val currentSymbols = decodeSymbolsList(current.symbolsJson)
            val exists = currentSymbols.any { it.equals(upper, ignoreCase = true) }
            val updated = if (exists) {
                currentSymbols.filterNot { it.equals(upper, ignoreCase = true) }
            } else {
                (currentSymbols + upper).distinct().take(100)
            }
            dao.upsertCustomWatchlist(
                current.copy(
                    symbolsJson = encodeSymbolsList(updated),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            !exists
        }
    }

    suspend fun deleteCustomWatchlist(
        userId: String = UserProfile.LOCAL_USER_ID,
        watchlistId: String
    ): Result<Unit> = runSafe {
        dao.deleteCustomWatchlist(watchlistId)
    }

    suspend fun createPriceAlert(
        userId: String = UserProfile.LOCAL_USER_ID,
        asset: MarketAsset,
        targetPrice: Double,
        condition: AlertCondition
    ): Result<String> = runSafe {
        require(targetPrice.isFinite() && targetPrice > 0.0) { "Target price must be greater than zero." }
        val now = System.currentTimeMillis()
        val alertId = "al_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        dao.upsertPriceAlert(
            PriceAlertEntity(
                id = alertId,
                symbol = asset.symbol.trim().uppercase(),
                name = asset.name.take(160),
                targetPrice = PaperTradingEngine.roundMoney(targetPrice),
                condition = condition.name,
                status = AlertStatus.ACTIVE.name,
                createdAtMillis = now,
                updatedAtMillis = now,
                triggeredAtMillis = null
            )
        )
        alertId
    }

    suspend fun markAlertTriggered(
        userId: String = UserProfile.LOCAL_USER_ID,
        alertId: String
    ): Result<Unit> = runSafe {
        database.withTransaction {
            val current = dao.getPriceAlertOnce(alertId) ?: return@withTransaction
            val now = System.currentTimeMillis()
            dao.upsertPriceAlert(
                current.copy(
                    status = AlertStatus.TRIGGERED.name,
                    triggeredAtMillis = now,
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun setAlertActive(
        userId: String = UserProfile.LOCAL_USER_ID,
        alertId: String,
        active: Boolean
    ): Result<Unit> = runSafe {
        database.withTransaction {
            val current = dao.getPriceAlertOnce(alertId) ?: return@withTransaction
            dao.upsertPriceAlert(
                current.copy(
                    status = if (active) AlertStatus.ACTIVE.name else AlertStatus.DISABLED.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deletePriceAlert(
        userId: String = UserProfile.LOCAL_USER_ID,
        alertId: String
    ): Result<Unit> = runSafe {
        dao.deletePriceAlert(alertId)
    }

    suspend fun executeMarketOrder(
        userId: String = UserProfile.LOCAL_USER_ID,
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        quote: AssetQuote,
        idempotencyOrderId: String = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    ): Result<TransactionRecord> = runSafe {
        val txId = "tx_${idempotencyOrderId.removePrefix("ord_")}"
        val symbol = asset.symbol.trim().uppercase()

        database.withTransaction {
            // Idempotency guard prevents duplicate order execution
            if (dao.getOrderOnce(idempotencyOrderId) != null ||
                dao.getTransactionByOrderId(idempotencyOrderId) != null
            ) {
                throw IllegalStateException("Duplicate order submission prevented.")
            }

            val profileEntity = dao.getProfileOnce(userId)
                ?: throw IllegalStateException("Local virtual account profile not found.")
            val existingPosEntity = dao.getPositionOnce(symbol)

            val fill = PaperTradingEngine.computeFill(
                profile = profileEntity.toModel(),
                existingPosition = existingPosEntity?.toModel(),
                asset = asset,
                side = side,
                quantity = quantity,
                executionPrice = quote.price
            ).getOrThrow()

            val now = System.currentTimeMillis()

            dao.updateProfile(
                profileEntity.copy(
                    cashBalance = fill.newCashBalance,
                    totalRealizedPnL = fill.newTotalRealizedPnL,
                    totalFeesPaid = fill.newTotalFeesPaid,
                    updatedAtMillis = now
                )
            )

            if (fill.newPositionQty <= 0.0) {
                dao.deletePosition(symbol)
            } else {
                dao.upsertPosition(
                    PositionEntity(
                        symbol = symbol,
                        name = asset.name.take(160),
                        category = asset.category.name,
                        quantity = fill.newPositionQty,
                        averageCost = fill.newAverageCost,
                        totalCostBasis = fill.newTotalCostBasis,
                        createdAtMillis = existingPosEntity?.createdAtMillis ?: now,
                        updatedAtMillis = now
                    )
                )
            }

            val cleanQty = PaperTradingEngine.roundQty(quantity)
            val execPrice = PaperTradingEngine.roundMoney(quote.price)

            dao.insertOrder(
                TradeOrderEntity(
                    id = idempotencyOrderId,
                    symbol = symbol,
                    name = asset.name.take(160),
                    category = asset.category.name,
                    side = side.name,
                    orderType = OrderType.MARKET.name,
                    quantity = cleanQty,
                    limitPrice = null,
                    executedPrice = execPrice,
                    fee = fill.fee,
                    totalValue = fill.grossAmount,
                    status = OrderStatus.FILLED.name,
                    provider = quote.provider.take(64),
                    dataStatus = quote.dataStatus.name,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    filledAtMillis = now
                )
            )

            val txEntity = TransactionEntity(
                id = txId,
                orderId = idempotencyOrderId,
                symbol = symbol,
                name = asset.name.take(160),
                category = asset.category.name,
                side = side.name,
                orderType = OrderType.MARKET.name,
                quantity = cleanQty,
                price = execPrice,
                grossAmount = fill.grossAmount,
                fee = fill.fee,
                netAmount = fill.netAmount,
                realizedPnL = fill.realizedPnLDelta,
                provider = quote.provider.take(64),
                createdAtMillis = now
            )
            dao.insertTransaction(txEntity)
            txEntity.toModel()
        }
    }

    suspend fun placeLimitOrder(
        userId: String = UserProfile.LOCAL_USER_ID,
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        limitPrice: Double,
        availableCash: Double,
        ownedQuantity: Double,
        providerName: String,
        dataStatus: DataStatus
    ): Result<String> = runSafe {
        val preview = PaperTradingEngine.previewOrder(
            asset = asset,
            side = side,
            quantity = quantity,
            executionPrice = limitPrice,
            availableCash = availableCash,
            ownedQuantity = ownedQuantity
        )
        if (preview.validationError != null) {
            throw IllegalArgumentException(preview.validationError)
        }
        val orderId = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val now = System.currentTimeMillis()
        dao.insertOrder(
            TradeOrderEntity(
                id = orderId,
                symbol = asset.symbol.trim().uppercase(),
                name = asset.name.take(160),
                category = asset.category.name,
                side = side.name,
                orderType = OrderType.LIMIT.name,
                quantity = preview.quantity,
                limitPrice = PaperTradingEngine.roundMoney(limitPrice),
                executedPrice = null,
                fee = preview.fee,
                totalValue = preview.grossAmount,
                status = OrderStatus.PENDING.name,
                provider = providerName.ifBlank { "Limit Order Book" }.take(64),
                dataStatus = dataStatus.name,
                createdAtMillis = now,
                updatedAtMillis = now,
                filledAtMillis = null
            )
        )
        orderId
    }

    suspend fun cancelPendingOrder(
        userId: String = UserProfile.LOCAL_USER_ID,
        orderId: String
    ): Result<Unit> = runSafe {
        database.withTransaction {
            val current = dao.getOrderOnce(orderId)
                ?: throw IllegalStateException("Order not found.")
            if (OrderStatus.fromRaw(current.status) != OrderStatus.PENDING) {
                throw IllegalStateException("Only pending orders can be cancelled.")
            }
            dao.updateOrder(
                current.copy(
                    status = OrderStatus.CANCELLED.name,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun fillPendingLimitOrder(
        userId: String = UserProfile.LOCAL_USER_ID,
        order: TradeOrder,
        asset: MarketAsset,
        quote: AssetQuote
    ): Result<Boolean> = runSafe {
        val txId = "tx_${order.id.removePrefix("ord_")}"
        val symbol = asset.symbol.trim().uppercase()

        database.withTransaction {
            val liveOrder = dao.getOrderOnce(order.id) ?: return@withTransaction false
            if (OrderStatus.fromRaw(liveOrder.status) != OrderStatus.PENDING) return@withTransaction false
            if (dao.getTransactionByOrderId(order.id) != null) return@withTransaction false

            val profileEntity = dao.getProfileOnce(userId) ?: return@withTransaction false
            val existingPosEntity = dao.getPositionOnce(symbol)

            val execPrice = PaperTradingEngine.roundMoney(liveOrder.limitPrice ?: quote.price)
            val fill = PaperTradingEngine.computeFill(
                profile = profileEntity.toModel(),
                existingPosition = existingPosEntity?.toModel(),
                asset = asset,
                side = OrderSide.fromRaw(liveOrder.side),
                quantity = liveOrder.quantity,
                executionPrice = execPrice
            ).getOrNull() ?: return@withTransaction false

            val now = System.currentTimeMillis()

            dao.updateProfile(
                profileEntity.copy(
                    cashBalance = fill.newCashBalance,
                    totalRealizedPnL = fill.newTotalRealizedPnL,
                    totalFeesPaid = fill.newTotalFeesPaid,
                    updatedAtMillis = now
                )
            )

            if (fill.newPositionQty <= 0.0) {
                dao.deletePosition(symbol)
            } else {
                dao.upsertPosition(
                    PositionEntity(
                        symbol = symbol,
                        name = asset.name.take(160),
                        category = asset.category.name,
                        quantity = fill.newPositionQty,
                        averageCost = fill.newAverageCost,
                        totalCostBasis = fill.newTotalCostBasis,
                        createdAtMillis = existingPosEntity?.createdAtMillis ?: now,
                        updatedAtMillis = now
                    )
                )
            }

            dao.updateOrder(
                liveOrder.copy(
                    status = OrderStatus.FILLED.name,
                    executedPrice = execPrice,
                    fee = fill.fee,
                    totalValue = fill.grossAmount,
                    provider = quote.provider.take(64),
                    dataStatus = quote.dataStatus.name,
                    filledAtMillis = now,
                    updatedAtMillis = now
                )
            )

            dao.insertTransaction(
                TransactionEntity(
                    id = txId,
                    orderId = liveOrder.id,
                    symbol = symbol,
                    name = asset.name.take(160),
                    category = asset.category.name,
                    side = liveOrder.side,
                    orderType = OrderType.LIMIT.name,
                    quantity = liveOrder.quantity,
                    price = execPrice,
                    grossAmount = fill.grossAmount,
                    fee = fill.fee,
                    netAmount = fill.netAmount,
                    realizedPnL = fill.realizedPnLDelta,
                    provider = quote.provider.take(64),
                    createdAtMillis = now
                )
            )
            true
        }
    }

    suspend fun recordPortfolioSnapshot(
        userId: String = UserProfile.LOCAL_USER_ID,
        metrics: PortfolioMetrics
    ): Result<Unit> = runSafe {
        val now = System.currentTimeMillis()
        dao.insertSnapshot(
            PortfolioSnapshotEntity(
                id = "snap_$now",
                totalValue = metrics.totalValue,
                cashBalance = metrics.cashBalance,
                investedValue = metrics.investedValue,
                unrealizedPnL = metrics.unrealizedPnL,
                realizedPnL = metrics.realizedPnL,
                createdAtMillis = now
            )
        )
    }

    /**
     * Resets ONLY virtual portfolio records back to exactly $3,000.00 USD.
     * Preserves trader display name, watchlists, custom watchlists, and price alerts.
     */
    suspend fun resetVirtualAccount(
        userId: String = UserProfile.LOCAL_USER_ID
    ): Result<Unit> = runSafe {
        database.withTransaction {
            dao.clearPositions()
            dao.clearOrders()
            dao.clearTransactions()
            dao.clearSnapshots()

            val now = System.currentTimeMillis()
            val existing = dao.getProfileOnce(userId)
            if (existing != null) {
                dao.updateProfile(
                    existing.copy(
                        cashBalance = UserProfile.INITIAL_VIRTUAL_BALANCE,
                        initialBalance = UserProfile.INITIAL_VIRTUAL_BALANCE,
                        totalRealizedPnL = 0.0,
                        totalFeesPaid = 0.0,
                        updatedAtMillis = now
                    )
                )
            } else {
                dao.insertProfileIfAbsent(
                    UserProfileEntity(
                        userId = userId,
                        displayName = UserProfile.DEFAULT_DISPLAY_NAME,
                        email = "",
                        cashBalance = UserProfile.INITIAL_VIRTUAL_BALANCE,
                        initialBalance = UserProfile.INITIAL_VIRTUAL_BALANCE,
                        totalRealizedPnL = 0.0,
                        totalFeesPaid = 0.0,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )
            }

            dao.insertSnapshot(
                PortfolioSnapshotEntity(
                    id = "snap_reset_$now",
                    totalValue = UserProfile.INITIAL_VIRTUAL_BALANCE,
                    cashBalance = UserProfile.INITIAL_VIRTUAL_BALANCE,
                    investedValue = 0.0,
                    unrealizedPnL = 0.0,
                    realizedPnL = 0.0,
                    createdAtMillis = now
                )
            )
        }
    }

    private suspend inline fun <T> runSafe(crossinline block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
