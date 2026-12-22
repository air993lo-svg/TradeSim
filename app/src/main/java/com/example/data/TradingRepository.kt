package com.example.data

import com.example.model.AssetQuote
import com.example.model.DataStatus
import com.example.model.MarketAsset
import com.example.model.OrderSide
import com.example.model.OrderStatus
import com.example.model.OrderType
import com.example.model.PortfolioMetrics
import com.example.model.PortfolioSnapshot
import com.example.model.Position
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

                // Seed starter watchlist for immediate usability
                val starters = listOf(
                    Triple("AAPL", "Apple Inc.", "STOCK" to "NASDAQ"),
                    Triple("NVDA", "NVIDIA Corporation", "STOCK" to "NASDAQ"),
                    Triple("SPY", "SPDR S&P 500 ETF Trust", "ETF" to "NYSE ARCA"),
                    Triple("TLT", "iShares 20+ Year Treasury Bond", "BOND" to "NASDAQ"),
                    Triple("BTC-USD", "Bitcoin", "CRYPTO" to "SPOT")
                )
                for ((sym, name, catEx) in starters) {
                    val docId = Formatters.sanitizeDocId(sym)
                    val wRef = docRef.collection("watchlist").document(docId)
                    batch.set(
                        wRef,
                        mapOf(
                            "symbol" to sym,
                            "name" to name,
                            "category" to catEx.first,
                            "exchange" to catEx.second,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // Seed initial $100k portfolio equity snapshot
                val snapRef = docRef.collection("portfolio_snapshots").document("snap_initial")
                batch.set(
                    snapRef,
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
                        "name" to asset.name.take(120),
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

    suspend fun executeMarketOrder(
        userId: String,
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        quote: AssetQuote
    ): Result<TransactionRecord> {
        val orderId = "ord_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val posId = Formatters.sanitizeDocId(asset.symbol)
        val profileRef = userDoc(userId)
        val posRef = profileRef.collection("positions").document(posId)
        val orderRef = profileRef.collection("orders").document(orderId)
        val txRef = profileRef.collection("transactions").document(txId)

        return try {
            requireSignedInMatching(userId)
            val resultRecord = db.runTransaction { transaction ->
                val profileSnap = transaction.get(profileRef)
                val profile = profileSnap.toObject(UserProfile::class.java)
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

                // 1. Update virtual cash balance, realized PnL, fees
                transaction.update(
                    profileRef,
                    mapOf(
                        "cashBalance" to fill.newCashBalance,
                        "totalRealizedPnL" to fill.newTotalRealizedPnL,
                        "totalFeesPaid" to fill.newTotalFeesPaid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // 2. Create / Update / Delete position
                if (fill.newPositionQty <= 0.0) {
                    if (posSnap.exists()) transaction.delete(posRef)
                } else if (!posSnap.exists()) {
                    transaction.set(
                        posRef,
                        mapOf(
                            "symbol" to asset.symbol,
                            "name" to asset.name.take(120),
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

                // 3. Record filled market order
                transaction.set(
                    orderRef,
                    mapOf(
                        "symbol" to asset.symbol,
                        "name" to asset.name.take(120),
                        "category" to asset.category.name,
                        "side" to side.name,
                        "orderType" to OrderType.MARKET.name,
                        "quantity" to quantity,
                        "executedPrice" to quote.price,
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

                // 4. Write immutable transaction ledger entry
                transaction.set(
                    txRef,
                    mapOf(
                        "orderId" to orderId,
                        "symbol" to asset.symbol,
                        "name" to asset.name.take(120),
                        "category" to asset.category.name,
                        "side" to side.name,
                        "orderType" to OrderType.MARKET.name,
                        "quantity" to quantity,
                        "price" to quote.price,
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
                    orderId = orderId,
                    symbol = asset.symbol,
                    name = asset.name,
                    category = asset.category.name,
                    side = side.name,
                    orderType = OrderType.MARKET.name,
                    quantity = quantity,
                    price = quote.price,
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
                    "name" to asset.name.take(120),
                    "category" to asset.category.name,
                    "side" to side.name,
                    "orderType" to OrderType.LIMIT.name,
                    "quantity" to quantity,
                    "limitPrice" to limitPrice,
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
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val posId = Formatters.sanitizeDocId(asset.symbol)
        val profileRef = userDoc(userId)
        val posRef = profileRef.collection("positions").document(posId)
        val orderRef = profileRef.collection("orders").document(order.id)
        val txRef = profileRef.collection("transactions").document(txId)

        return try {
            requireSignedInMatching(userId)
            val filled = db.runTransaction { transaction ->
                val orderSnap = transaction.get(orderRef)
                val liveOrder = orderSnap.toObject(TradeOrder::class.java) ?: return@runTransaction false
                if (liveOrder.orderStatus() != OrderStatus.PENDING) return@runTransaction false

                val profileSnap = transaction.get(profileRef)
                val profile = profileSnap.toObject(UserProfile::class.java) ?: return@runTransaction false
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
                            "name" to asset.name.take(120),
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
                        "executedPrice" to execPrice,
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
                        "name" to asset.name.take(120),
                        "category" to asset.category.name,
                        "side" to liveOrder.side,
                        "orderType" to OrderType.LIMIT.name,
                        "quantity" to liveOrder.quantity,
                        "price" to execPrice,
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

    suspend fun resetVirtualAccount(userId: String): Result<Unit> {
        val profileRef = userDoc(userId)
        return try {
            requireSignedInMatching(userId)
            val positions = profileRef.collection("positions").get().await()
            val orders = profileRef.collection("orders").get().await()
            val txs = profileRef.collection("transactions").get().await()
            val snaps = profileRef.collection("portfolio_snapshots").get().await()

            val batch = db.batch()
            for (d in positions.documents) batch.delete(d.reference)
            for (d in orders.documents) batch.delete(d.reference)
            for (d in txs.documents) batch.delete(d.reference)
            for (d in snaps.documents) batch.delete(d.reference)

            batch.update(
                profileRef,
                mapOf(
                    "cashBalance" to UserProfile.INITIAL_VIRTUAL_BALANCE,
                    "totalRealizedPnL" to 0.0,
                    "totalFeesPaid" to 0.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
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
            batch.commit().await()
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
