package com.example.data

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
import com.example.util.Formatters
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class TradingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private fun requireSignedInMatching(expectedUserId: String) {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
    }

    private fun userDoc(userId: String) = db.collection("users").document(userId)

    suspend fun ensureUserProfileInitialized(
        userId: String,
        email: String,
        displayName: String
    ): Result<Unit> {
        val docRef = userDoc(userId)
        return try {
            requireSignedInMatching(userId)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val batch = db.batch()
                val profilePayload = mapOf(
                    "userId" to userId,
                    "email" to email.take(200),
                    "displayName" to displayName.ifBlank { "Paper Trader" }.take(120),
                    "cashBalance" to UserProfile.INITIAL_VIRTUAL_BALANCE,
                    "initialBalance" to UserProfile.INITIAL_VIRTUAL_BALANCE,
                    "totalRealizedPnL" to 0.0,
                    "totalFeesPaid" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(docRef, profilePayload)

                // Seed verified NASDAQ starter watchlist
                val starters = listOf(
                    Triple("AAPL", "Apple Inc. - Common Stock", "STOCK"),
                    Triple("MSFT", "Microsoft Corporation - Common Stock", "STOCK"),
                    Triple("NVDA", "NVIDIA Corporation - Common Stock", "STOCK"),
                    Triple("QQQ", "Invesco QQQ Trust, Series 1", "ETF"),
                    Triple("TLT", "iShares 20+ Year Treasury Bond ETF", "ETF")
                )
                for ((sym, name, cat) in starters) {
                    val docId = Formatters.sanitizeDocId(sym)
                    batch.set(
                        docRef.collection("watchlist").document(docId),
                        mapOf(
                            "symbol" to sym,
                            "name" to name,
                            "category" to cat,
                            "exchange" to "NASDAQ",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                batch.set(
                    docRef.collection("portfolio_snapshots").document("snap_initial"),
                    mapOf(
                        "totalValue" to UserProfile.INITIAL_VIRTUAL_BALANCE,
                        "cashBalance" to UserProfile.INITIAL_VIRTUAL_BALANCE,
                        "investedValue" to 0.0,
                        "unrealizedPnL" to 0.0,
                        "realizedPnL" to 0.0,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeProfile(userId: String): Flow<UserProfile?> =
        userDoc(userId)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                logIfActiveUser(userId, error, OperationType.GET, "users/$userId")
                throw error
            }

    fun observePositions(userId: String): Flow<List<Position>> =
        userDoc(userId).collection("positions")
            .snapshots()
            .map { snap ->
                snap.toObjects(Position::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.totalCostBasis }
            }
            .catch { error ->
                logIfActiveUser(userId, error, OperationType.LIST, "users/$userId/positions")
                throw error
            }

    fun observeOrders(userId: String): Flow<List<TradeOrder>> =
        userDoc(userId).collection("orders")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(TradeOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveUser(userId, error, OperationType.LIST, "users/$userId/orders")
                throw error
            }

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> =
        userDoc(userId).collection("transactions")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(TransactionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveUser(userId, error, OperationType.LIST, "users/$userId/transactions")
                throw error
            }

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> =
        userDoc(userId).collection("watchlist")
            .snapshots()
            .map { snap ->
                snap.toObjects(WatchlistItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.symbol }
            }
            .catch { error ->
                logIfActiveUser(userId, error, OperationType.LIST, "users/$userId/watchlist")
                throw error
            }

    fun observeCustomWatchlists(userId: String): Flow<List<CustomWatchlist>> =
        userDoc(userId).collection("watchlists")
            .snapshots()
            .map { snap ->
                snap.toObjects(CustomWatchlist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                logIfActiveUser(userId, error, OperationType.LIST, "users/$userId/watchlists")
                throw error
            }

    fun observePriceAlerts(userId: String): Flow<List<PriceAlert>> =
        userDoc(userId).collection("price_alerts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(PriceAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveUser(userId, error, OperationType.LIST, "users/$userId/price_alerts")
                throw error
            }

    fun observeSnapshots(userId: String): Flow<List<PortfolioSnapshot>> =
        userDoc(userId).collection("portfolio_snapshots")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(PortfolioSnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logIfActiveUser(userId, error, OperationType.LIST, "users/$userId/portfolio_snapshots")
                throw error
            }

    suspend fun toggleWatchlist(
        userId: String,
        asset: MarketAsset,
        currentlyWatchlisted: Boolean
    ): Result<Boolean> {
        val docId = Formatters.sanitizeDocId(asset.symbol)
        val docRef = userDoc(userId).collection("watchlist").document(docId)
        return try {
            requireSignedInMatching(userId)
            if (currentlyWatchlisted) {
                docRef.delete().await()
                Result.success(false)
            } else {
                docRef.set(
                    mapOf(
                        "symbol" to asset.symbol,
                        "name" to asset.name.take(160),
                        "category" to asset.category.name,
                        "exchange" to asset.exchange.take(40),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createCustomWatchlist(userId: String, name: String): Result<String> {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotEmpty()) { "Watchlist name cannot be empty." }
        val listId = "wl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val ref = userDoc(userId).collection("watchlists").document(listId)
        return try {
            requireSignedInMatching(userId)
            ref.set(
                mapOf(
                    "name" to cleanName,
                    "symbols" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(listId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun toggleSymbolInCustomWatchlist(
        userId: String,
        watchlist: CustomWatchlist,
        symbol: String
    ): Result<Boolean> {
        val ref = userDoc(userId).collection("watchlists").document(watchlist.id)
        return try {
            requireSignedInMatching(userId)
            val upper = symbol.trim().uppercase()
            val exists = watchlist.symbols.any { it.equals(upper, ignoreCase = true) }
            val updated = if (exists) {
                watchlist.symbols.filterNot { it.equals(upper, ignoreCase = true) }
            } else {
                (watchlist.symbols + upper).distinct().take(100)
            }
            ref.update(
                mapOf(
                    "symbols" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(!exists)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomWatchlist(userId: String, watchlistId: String): Result<Unit> {
        val ref = userDoc(userId).collection("watchlists").document(watchlistId)
        return try {
            requireSignedInMatching(userId)
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun createPriceAlert(
        userId: String,
        asset: MarketAsset,
        targetPrice: Double,
        condition: AlertCondition
    ): Result<String> {
        require(targetPrice.isFinite() && targetPrice > 0.0) { "Target price must be greater than zero." }
        val alertId = "al_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val ref = userDoc(userId).collection("price_alerts").document(alertId)
        return try {
            requireSignedInMatching(userId)
            ref.set(
                mapOf(
                    "symbol" to asset.symbol,
                    "name" to asset.name.take(160),
                    "targetPrice" to PaperTradingEngine.roundMoney(targetPrice),
                    "condition" to condition.name,
                    "status" to AlertStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(alertId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun markAlertTriggered(userId: String, alertId: String): Result<Unit> {
        val ref = userDoc(userId).collection("price_alerts").document(alertId)
        return try {
            requireSignedInMatching(userId)
            ref.update(
                mapOf(
                    "status" to AlertStatus.TRIGGERED.name,
                    "triggeredAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun setAlertActive(userId: String, alertId: String, active: Boolean): Result<Unit> {
        val ref = userDoc(userId).collection("price_alerts").document(alertId)
        return try {
            requireSignedInMatching(userId)
            ref.update(
                mapOf(
                    "status" to if (active) AlertStatus.ACTIVE.name else AlertStatus.DISABLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deletePriceAlert(userId: String, alertId: String): Result<Unit> {
        val ref = userDoc(userId).collection("price_alerts").document(alertId)
        return try {
            requireSignedInMatching(userId)
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun executeMarketOrder(
        userId: String,
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        quote: AssetQuote,
        idempotencyOrderId: String = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    ): Result<TransactionRecord> {
        val txId = "tx_${idempotencyOrderId.removePrefix("ord_")}"
        val posId = Formatters.sanitizeDocId(asset.symbol)
        val profileRef = userDoc(userId)
        val posRef = profileRef.collection("positions").document(posId)
        val orderRef = profileRef.collection("orders").document(idempotencyOrderId)
        val txRef = profileRef.collection("transactions").document(txId)

        return try {
            requireSignedInMatching(userId)
            val resultRecord = db.runTransaction { transaction ->
                // Idempotency guard prevents duplicate execution on retries
                if (transaction.get(orderRef).exists()) {
                    throw IllegalStateException("Duplicate order submission prevented.")
                }
                val profile = transaction.get(profileRef).toObject(UserProfile::class.java)
                    ?: throw IllegalStateException("Virtual account profile not found.")
                val posSnap = transaction.get(posRef)
                val existingPos = if (posSnap.exists()) posSnap.toObject(Position::class.java) else null

                val fill = PaperTradingEngine.computeFill(
                    profile = profile,
                    existingPosition = existingPos,
                    asset = asset,
                    side = side,
                    quantity = quantity,
                    executionPrice = quote.price
                ).getOrThrow()

                transaction.update(
                    profileRef,
                    mapOf(
                        "cashBalance" to fill.newCashBalance,
                        "totalRealizedPnL" to fill.newTotalRealizedPnL,
                        "totalFeesPaid" to fill.newTotalFeesPaid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (fill.newPositionQty <= 0.0) {
                    if (posSnap.exists()) transaction.delete(posRef)
                } else if (!posSnap.exists()) {
                    transaction.set(
                        posRef,
                        mapOf(
                            "symbol" to asset.symbol,
                            "name" to asset.name.take(160),
                            "category" to asset.category.name,
                            "quantity" to fill.newPositionQty,
                            "averageCost" to fill.newAverageCost,
                            "totalCostBasis" to fill.newTotalCostBasis,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    transaction.update(
                        posRef,
                        mapOf(
                            "quantity" to fill.newPositionQty,
                            "averageCost" to fill.newAverageCost,
                            "totalCostBasis" to fill.newTotalCostBasis,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                transaction.set(
                    orderRef,
                    mapOf(
                        "symbol" to asset.symbol,
                        "name" to asset.name.take(160),
                        "category" to asset.category.name,
                        "side" to side.name,
                        "orderType" to OrderType.MARKET.name,
                        "quantity" to PaperTradingEngine.roundQty(quantity),
                        "executedPrice" to PaperTradingEngine.roundMoney(quote.price),
                        "fee" to fill.fee,
                        "totalValue" to fill.grossAmount,
                        "status" to OrderStatus.FILLED.name,
                        "provider" to quote.provider.take(64),
                        "dataStatus" to quote.dataStatus.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "filledAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    txRef,
                    mapOf(
                        "orderId" to idempotencyOrderId,
                        "symbol" to asset.symbol,
                        "name" to asset.name.take(160),
                        "category" to asset.category.name,
                        "side" to side.name,
                        "orderType" to OrderType.MARKET.name,
                        "quantity" to PaperTradingEngine.roundQty(quantity),
                        "price" to PaperTradingEngine.roundMoney(quote.price),
                        "grossAmount" to fill.grossAmount,
                        "fee" to fill.fee,
                        "netAmount" to fill.netAmount,
                        "realizedPnL" to fill.realizedPnLDelta,
                        "provider" to quote.provider.take(64),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                TransactionRecord(
                    id = txId,
                    orderId = idempotencyOrderId,
                    symbol = asset.symbol,
                    name = asset.name,
                    category = asset.category.name,
                    side = side.name,
                    orderType = OrderType.MARKET.name,
                    quantity = PaperTradingEngine.roundQty(quantity),
                    price = PaperTradingEngine.roundMoney(quote.price),
                    grossAmount = fill.grossAmount,
                    fee = fill.fee,
                    netAmount = fill.netAmount,
                    realizedPnL = fill.realizedPnLDelta,
                    provider = quote.provider
                )
            }.await()

            Result.success(resultRecord)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, orderRef.path)
            Result.failure(e)
        }
    }

    suspend fun placeLimitOrder(
        userId: String,
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        limitPrice: Double,
        availableCash: Double,
        ownedQuantity: Double,
        providerName: String,
        dataStatus: DataStatus
    ): Result<String> {
        val orderId = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val orderRef = userDoc(userId).collection("orders").document(orderId)
        return try {
            requireSignedInMatching(userId)
            val preview = PaperTradingEngine.previewOrder(
                asset = asset,
                side = side,
                quantity = quantity,
                executionPrice = limitPrice,
                availableCash = availableCash,
                ownedQuantity = ownedQuantity
            )
            if (preview.validationError != null) {
                return Result.failure(IllegalArgumentException(preview.validationError))
            }

            orderRef.set(
                mapOf(
                    "symbol" to asset.symbol,
                    "name" to asset.name.take(160),
                    "category" to asset.category.name,
                    "side" to side.name,
                    "orderType" to OrderType.LIMIT.name,
                    "quantity" to preview.quantity,
                    "limitPrice" to PaperTradingEngine.roundMoney(limitPrice),
                    "fee" to preview.fee,
                    "totalValue" to preview.grossAmount,
                    "status" to OrderStatus.PENDING.name,
                    "provider" to providerName.ifBlank { "Limit Order Book" }.take(64),
                    "dataStatus" to dataStatus.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(orderId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, orderRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelPendingOrder(userId: String, orderId: String): Result<Unit> {
        val orderRef = userDoc(userId).collection("orders").document(orderId)
        return try {
            requireSignedInMatching(userId)
            orderRef.update(
                mapOf(
                    "status" to OrderStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, orderRef.path)
            Result.failure(e)
        }
    }

    suspend fun fillPendingLimitOrder(
        userId: String,
        order: TradeOrder,
        asset: MarketAsset,
        quote: AssetQuote
    ): Result<Boolean> {
        val txId = "tx_${order.id.removePrefix("ord_")}"
        val posId = Formatters.sanitizeDocId(asset.symbol)
        val profileRef = userDoc(userId)
        val posRef = profileRef.collection("positions").document(posId)
        val orderRef = profileRef.collection("orders").document(order.id)
        val txRef = profileRef.collection("transactions").document(txId)

        return try {
            requireSignedInMatching(userId)
            val filled = db.runTransaction { transaction ->
                val liveOrder = transaction.get(orderRef).toObject(TradeOrder::class.java) ?: return@runTransaction false
                if (liveOrder.orderStatus() != OrderStatus.PENDING) return@runTransaction false
                if (transaction.get(txRef).exists()) return@runTransaction false

                val profile = transaction.get(profileRef).toObject(UserProfile::class.java) ?: return@runTransaction false
                val posSnap = transaction.get(posRef)
                val existingPos = if (posSnap.exists()) posSnap.toObject(Position::class.java) else null

                val execPrice = liveOrder.limitPrice ?: quote.price
                val fill = PaperTradingEngine.computeFill(
                    profile = profile,
                    existingPosition = existingPos,
                    asset = asset,
                    side = liveOrder.orderSide(),
                    quantity = liveOrder.quantity,
                    executionPrice = execPrice
                ).getOrNull() ?: return@runTransaction false

                transaction.update(
                    profileRef,
                    mapOf(
                        "cashBalance" to fill.newCashBalance,
                        "totalRealizedPnL" to fill.newTotalRealizedPnL,
                        "totalFeesPaid" to fill.newTotalFeesPaid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (fill.newPositionQty <= 0.0) {
                    if (posSnap.exists()) transaction.delete(posRef)
                } else if (!posSnap.exists()) {
                    transaction.set(
                        posRef,
                        mapOf(
                            "symbol" to asset.symbol,
                            "name" to asset.name.take(160),
                            "category" to asset.category.name,
                            "quantity" to fill.newPositionQty,
                            "averageCost" to fill.newAverageCost,
                            "totalCostBasis" to fill.newTotalCostBasis,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    transaction.update(
                        posRef,
                        mapOf(
                            "quantity" to fill.newPositionQty,
                            "averageCost" to fill.newAverageCost,
                            "totalCostBasis" to fill.newTotalCostBasis,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                transaction.update(
                    orderRef,
                    mapOf(
                        "status" to OrderStatus.FILLED.name,
                        "executedPrice" to PaperTradingEngine.roundMoney(execPrice),
                        "fee" to fill.fee,
                        "totalValue" to fill.grossAmount,
                        "provider" to quote.provider.take(64),
                        "dataStatus" to quote.dataStatus.name,
                        "filledAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.set(
                    txRef,
                    mapOf(
                        "orderId" to order.id,
                        "symbol" to asset.symbol,
                        "name" to asset.name.take(160),
                        "category" to asset.category.name,
                        "side" to liveOrder.side,
                        "orderType" to OrderType.LIMIT.name,
                        "quantity" to liveOrder.quantity,
                        "price" to PaperTradingEngine.roundMoney(execPrice),
                        "grossAmount" to fill.grossAmount,
                        "fee" to fill.fee,
                        "netAmount" to fill.netAmount,
                        "realizedPnL" to fill.realizedPnLDelta,
                        "provider" to quote.provider.take(64),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                true
            }.await()
            Result.success(filled)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, orderRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordPortfolioSnapshot(
        userId: String,
        metrics: PortfolioMetrics
    ): Result<Unit> {
        val snapId = "snap_${System.currentTimeMillis()}"
        val snapRef = userDoc(userId).collection("portfolio_snapshots").document(snapId)
        return try {
            requireSignedInMatching(userId)
            snapRef.set(
                mapOf(
                    "totalValue" to metrics.totalValue,
                    "cashBalance" to metrics.cashBalance,
                    "investedValue" to metrics.investedValue,
                    "unrealizedPnL" to metrics.unrealizedPnL,
                    "realizedPnL" to metrics.realizedPnL,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, snapRef.path)
            Result.failure(e)
        }
    }

    /**
     * Resets ONLY simulator portfolio records back to $100,000.
     * NEVER deletes the user's Firebase account, credentials, or watchlists.
     */
    suspend fun resetVirtualAccount(userId: String): Result<Unit> {
        val profileRef = userDoc(userId)
        return try {
            requireSignedInMatching(userId)
            val positions = profileRef.collection("positions").get().await()
            val orders = profileRef.collection("orders").get().await()
            val txs = profileRef.collection("transactions").get().await()
            val snaps = profileRef.collection("portfolio_snapshots").get().await()

            val allRefs = positions.documents + orders.documents + txs.documents + snaps.documents
            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                for (d in chunk) batch.delete(d.reference)
                batch.commit().await()
            }

            val finalBatch = db.batch()
            finalBatch.update(
                profileRef,
                mapOf(
                    "cashBalance" to UserProfile.INITIAL_VIRTUAL_BALANCE,
                    "totalRealizedPnL" to 0.0,
                    "totalFeesPaid" to 0.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            finalBatch.set(
                profileRef.collection("portfolio_snapshots").document("snap_reset_${System.currentTimeMillis()}"),
                mapOf(
                    "totalValue" to UserProfile.INITIAL_VIRTUAL_BALANCE,
                    "cashBalance" to UserProfile.INITIAL_VIRTUAL_BALANCE,
                    "investedValue" to 0.0,
                    "unrealizedPnL" to 0.0,
                    "realizedPnL" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            finalBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, profileRef.path)
            Result.failure(e)
        }
    }

    private fun logIfActiveUser(
        userId: String,
        error: Throwable,
        opType: OperationType,
        path: String
    ) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) return
        val toLog = fsError ?: error
        if (auth.currentUser?.uid == userId) {
            handleFirestoreError(toLog, opType, path)
        }
    }
}
