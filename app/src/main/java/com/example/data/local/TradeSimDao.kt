package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TradeSimDao {

    // --- User Profile ---
    @Query("SELECT * FROM user_profile WHERE userId = :userId LIMIT 1")
    fun observeProfile(userId: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE userId = :userId LIMIT 1")
    suspend fun getProfileOnce(userId: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProfileIfAbsent(profile: UserProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: UserProfileEntity)

    // --- Positions ---
    @Query("SELECT * FROM positions ORDER BY totalCostBasis DESC")
    fun observePositions(): Flow<List<PositionEntity>>

    @Query("SELECT * FROM positions WHERE symbol = :symbol LIMIT 1")
    suspend fun getPositionOnce(symbol: String): PositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPosition(position: PositionEntity)

    @Query("DELETE FROM positions WHERE symbol = :symbol")
    suspend fun deletePosition(symbol: String)

    @Query("DELETE FROM positions")
    suspend fun clearPositions()

    // --- Orders ---
    @Query("SELECT * FROM orders ORDER BY createdAtMillis DESC")
    fun observeOrders(): Flow<List<TradeOrderEntity>>

    @Query("SELECT * FROM orders WHERE id = :orderId LIMIT 1")
    suspend fun getOrderOnce(orderId: String): TradeOrderEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOrder(order: TradeOrderEntity)

    @Update
    suspend fun updateOrder(order: TradeOrderEntity)

    @Query("DELETE FROM orders")
    suspend fun clearOrders()

    // --- Transactions ---
    @Query("SELECT * FROM transactions ORDER BY createdAtMillis DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE orderId = :orderId LIMIT 1")
    suspend fun getTransactionByOrderId(orderId: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    // --- Starred Watchlist ---
    @Query("SELECT * FROM watchlist_items ORDER BY symbol ASC")
    fun observeWatchlist(): Flow<List<WatchlistItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchlistItem(item: WatchlistItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWatchlistItemsIgnore(items: List<WatchlistItemEntity>)

    @Query("DELETE FROM watchlist_items WHERE symbol = :symbol")
    suspend fun deleteWatchlistItem(symbol: String)

    // --- Custom Watchlists ---
    @Query("SELECT * FROM custom_watchlists ORDER BY LOWER(name) ASC")
    fun observeCustomWatchlists(): Flow<List<CustomWatchlistEntity>>

    @Query("SELECT * FROM custom_watchlists WHERE id = :id LIMIT 1")
    suspend fun getCustomWatchlistOnce(id: String): CustomWatchlistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomWatchlist(watchlist: CustomWatchlistEntity)

    @Query("DELETE FROM custom_watchlists WHERE id = :id")
    suspend fun deleteCustomWatchlist(id: String)

    // --- Price Alerts ---
    @Query("SELECT * FROM price_alerts ORDER BY createdAtMillis DESC")
    fun observePriceAlerts(): Flow<List<PriceAlertEntity>>

    @Query("SELECT * FROM price_alerts WHERE id = :id LIMIT 1")
    suspend fun getPriceAlertOnce(id: String): PriceAlertEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPriceAlert(alert: PriceAlertEntity)

    @Query("DELETE FROM price_alerts WHERE id = :id")
    suspend fun deletePriceAlert(id: String)

    // --- Portfolio Snapshots ---
    @Query("SELECT * FROM portfolio_snapshots ORDER BY createdAtMillis ASC")
    fun observeSnapshots(): Flow<List<PortfolioSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: PortfolioSnapshotEntity)

    @Query("DELETE FROM portfolio_snapshots")
    suspend fun clearSnapshots()
}
