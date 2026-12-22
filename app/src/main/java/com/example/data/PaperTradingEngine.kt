package com.example.data

import com.example.model.AlertCondition
import com.example.model.AlertStatus
import com.example.model.AllocationSlice
import com.example.model.AssetQuote
import com.example.model.MarketAsset
import com.example.model.OrderSide
import com.example.model.PortfolioMetrics
import com.example.model.Position
import com.example.model.PriceAlert
import com.example.model.TradeOrder
import com.example.model.TradingStats
import com.example.model.TransactionRecord
import com.example.model.UserProfile
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object PaperTradingEngine {

    const val EPSILON = 1e-8

    data class OrderPreview(
        val side: OrderSide,
        val quantity: Double,
        val executionPrice: Double,
        val grossAmount: Double,
        val fee: Double,
        val netAmount: Double,
        val validationError: String? = null
    )

    data class FillComputation(
        val newCashBalance: Double,
        val newPositionQty: Double,
        val newAverageCost: Double,
        val newTotalCostBasis: Double,
        val grossAmount: Double,
        val fee: Double,
        val netAmount: Double,
        val realizedPnLDelta: Double,
        val newTotalRealizedPnL: Double,
        val newTotalFeesPaid: Double
    )

    fun roundMoney(value: Double): Double =
        if (!value.isFinite()) 0.0
        else BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).toDouble()

    fun roundQty(value: Double): Double =
        if (!value.isFinite()) 0.0
        else BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).toDouble()

    fun calculateFee(asset: MarketAsset, grossAmount: Double): Double {
        if (grossAmount <= 0.0 || asset.feeRateBps <= 0.0) return 0.0
        return roundMoney(grossAmount * (asset.feeRateBps / 10_000.0))
    }

    fun previewOrder(
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        executionPrice: Double,
        availableCash: Double,
        ownedQuantity: Double
    ): OrderPreview {
        val cleanQty = roundQty(quantity)
        if (!cleanQty.isFinite() || cleanQty <= 0.0) {
            return OrderPreview(side, 0.0, executionPrice, 0.0, 0.0, 0.0, "Enter a quantity greater than 0")
        }
        if (!executionPrice.isFinite() || executionPrice <= 0.0) {
            return OrderPreview(side, cleanQty, 0.0, 0.0, 0.0, 0.0, "Live quote unavailable — cannot price order yet")
        }
        val gross = roundMoney(cleanQty * executionPrice)
        val fee = calculateFee(asset, gross)
        val net = if (side == OrderSide.BUY) roundMoney(gross + fee) else roundMoney((gross - fee).coerceAtLeast(0.0))

        val error = when (side) {
            OrderSide.BUY -> if (net > availableCash + EPSILON) "Insufficient virtual cash" else null
            OrderSide.SELL -> if (cleanQty > ownedQuantity + EPSILON) "Insufficient shares owned" else null
        }
        return OrderPreview(side, cleanQty, executionPrice, gross, fee, net, error)
    }

    fun computeFill(
        profile: UserProfile,
        existingPosition: Position?,
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        executionPrice: Double
    ): Result<FillComputation> {
        val cleanQty = roundQty(quantity)
        if (!cleanQty.isFinite() || cleanQty <= 0.0) {
            return Result.failure(IllegalArgumentException("Quantity must be greater than zero."))
        }
        if (!executionPrice.isFinite() || executionPrice <= 0.0) {
            return Result.failure(IllegalArgumentException("Execution price must be greater than zero."))
        }

        val gross = roundMoney(cleanQty * executionPrice)
        val fee = calculateFee(asset, gross)
        val currentQty = existingPosition?.quantity ?: 0.0
        val currentAvg = existingPosition?.averageCost ?: 0.0

        return when (side) {
            OrderSide.BUY -> {
                val totalDebit = roundMoney(gross + fee)
                if (totalDebit > profile.cashBalance + EPSILON) {
                    return Result.failure(IllegalArgumentException("Insufficient virtual cash balance."))
                }
                val newQty = roundQty(currentQty + cleanQty)
                val newBasis = roundMoney((currentQty * currentAvg) + gross)
                val newAvg = if (newQty > 0.0) roundMoney(newBasis / newQty) else 0.0
                val newCash = roundMoney((profile.cashBalance - totalDebit).coerceAtLeast(0.0))

                Result.success(
                    FillComputation(
                        newCashBalance = newCash,
                        newPositionQty = newQty,
                        newAverageCost = newAvg,
                        newTotalCostBasis = newBasis,
                        grossAmount = gross,
                        fee = fee,
                        netAmount = totalDebit,
                        realizedPnLDelta = 0.0,
                        newTotalRealizedPnL = roundMoney(profile.totalRealizedPnL),
                        newTotalFeesPaid = roundMoney(profile.totalFeesPaid + fee)
                    )
                )
            }

            OrderSide.SELL -> {
                if (cleanQty > currentQty + EPSILON) {
                    return Result.failure(IllegalArgumentException("Insufficient position quantity to sell."))
                }
                val sellQty = minOf(cleanQty, currentQty)
                val proceedsNet = roundMoney((gross - fee).coerceAtLeast(0.0))
                val costSold = roundMoney(sellQty * currentAvg)
                val realizedDelta = roundMoney((gross - costSold) - fee)
                val remainingQty = roundQty(currentQty - sellQty).let { if (abs(it) < 1e-6) 0.0 else it }
                val remainingBasis = if (remainingQty == 0.0) 0.0 else roundMoney(remainingQty * currentAvg)
                val remainingAvg = if (remainingQty == 0.0) 0.0 else currentAvg

                Result.success(
                    FillComputation(
                        newCashBalance = roundMoney(profile.cashBalance + proceedsNet),
                        newPositionQty = remainingQty,
                        newAverageCost = remainingAvg,
                        newTotalCostBasis = remainingBasis,
                        grossAmount = gross,
                        fee = fee,
                        netAmount = proceedsNet,
                        realizedPnLDelta = realizedDelta,
                        newTotalRealizedPnL = roundMoney(profile.totalRealizedPnL + realizedDelta),
                        newTotalFeesPaid = roundMoney(profile.totalFeesPaid + fee)
                    )
                )
            }
        }
    }

    fun shouldTriggerLimitOrder(order: TradeOrder, currentPrice: Double): Boolean {
        if (!currentPrice.isFinite() || currentPrice <= 0.0) return false
        val limit = order.limitPrice ?: return false
        if (limit <= 0.0) return false
        return when (order.orderSide()) {
            OrderSide.BUY -> currentPrice <= limit
            OrderSide.SELL -> currentPrice >= limit
        }
    }

    fun shouldTriggerPriceAlert(alert: PriceAlert, currentPrice: Double): Boolean {
        if (alert.alertStatus() != AlertStatus.ACTIVE) return false
        if (!currentPrice.isFinite() || currentPrice <= 0.0 || alert.targetPrice <= 0.0) return false
        return when (alert.alertCondition()) {
            AlertCondition.ABOVE -> currentPrice >= alert.targetPrice
            AlertCondition.BELOW -> currentPrice <= alert.targetPrice
        }
    }

    fun calculatePortfolioMetrics(
        profile: UserProfile?,
        positions: List<Position>,
        quotes: Map<String, AssetQuote>
    ): PortfolioMetrics {
        val cash = profile?.cashBalance ?: UserProfile.INITIAL_VIRTUAL_BALANCE
        val initial = profile?.initialBalance ?: UserProfile.INITIAL_VIRTUAL_BALANCE
        val realized = profile?.totalRealizedPnL ?: 0.0
        val fees = profile?.totalFeesPaid ?: 0.0

        var invested = 0.0
        var costBasis = 0.0
        var dailyPnL = 0.0

        for (pos in positions) {
            val quote = quotes[pos.symbol]
            val currentPrice = quote?.price ?: pos.averageCost
            val prevClose = quote?.previousClose ?: currentPrice
            invested += pos.quantity * currentPrice
            costBasis += pos.quantity * pos.averageCost
            dailyPnL += pos.quantity * (currentPrice - prevClose)
        }

        val totalValue = roundMoney(cash + invested)
        val unrealized = roundMoney(invested - costBasis)
        val totalReturn = roundMoney(totalValue - initial)
        val totalReturnPct = if (initial > 0.0) (totalReturn / initial) * 100.0 else 0.0

        return PortfolioMetrics(
            totalValue = totalValue,
            cashBalance = roundMoney(cash),
            investedValue = roundMoney(invested),
            costBasis = roundMoney(costBasis),
            unrealizedPnL = unrealized,
            dailyPnL = roundMoney(dailyPnL),
            realizedPnL = roundMoney(realized),
            totalReturnPnL = totalReturn,
            totalReturnPercent = totalReturnPct,
            totalFeesPaid = roundMoney(fees)
        )
    }

    fun calculateTradingStats(
        transactions: List<TransactionRecord>,
        positions: List<Position>,
        quotes: Map<String, AssetQuote>
    ): TradingStats {
        val buys = transactions.count { it.orderSide() == OrderSide.BUY }
        val sells = transactions.filter { it.orderSide() == OrderSide.SELL }
        val winning = sells.count { it.realizedPnL > EPSILON }
        val losing = sells.count { it.realizedPnL < -EPSILON }
        val closedTotal = winning + losing
        val winRate = if (closedTotal > 0) (winning.toDouble() / closedTotal) * 100.0 else 0.0
        val avgPnL = if (sells.isNotEmpty()) sells.sumOf { it.realizedPnL } / sells.size else 0.0
        val totalFees = transactions.sumOf { it.fee }

        // Combined per-symbol PnL (realized + unrealized)
        val pnlBySymbol = mutableMapOf<String, Double>()
        for (tx in sells) {
            pnlBySymbol[tx.symbol] = (pnlBySymbol[tx.symbol] ?: 0.0) + tx.realizedPnL
        }
        for (pos in positions) {
            val price = quotes[pos.symbol]?.price ?: pos.averageCost
            val unrealized = (price - pos.averageCost) * pos.quantity
            pnlBySymbol[pos.symbol] = (pnlBySymbol[pos.symbol] ?: 0.0) + unrealized
        }

        val best = pnlBySymbol.maxByOrNull { it.value }
        val worst = pnlBySymbol.minByOrNull { it.value }

        return TradingStats(
            totalTrades = transactions.size,
            buyCount = buys,
            sellCount = sells.size,
            winningTrades = winning,
            losingTrades = losing,
            winRatePercent = winRate,
            averagePnLPerTrade = roundMoney(avgPnL),
            bestSymbol = best?.key,
            bestPnL = roundMoney(best?.value ?: 0.0),
            worstSymbol = worst?.key,
            worstPnL = roundMoney(worst?.value ?: 0.0),
            totalFeesPaid = roundMoney(totalFees)
        )
    }

    fun calculateAllocation(
        cashBalance: Double,
        positions: List<Position>,
        quotes: Map<String, AssetQuote>
    ): List<AllocationSlice> {
        val rawSlices = mutableListOf<Pair<String, Double>>()
        for (pos in positions) {
            val price = quotes[pos.symbol]?.price ?: pos.averageCost
            val mktVal = (pos.quantity * price).coerceAtLeast(0.0)
            if (mktVal > 0.01) rawSlices.add(pos.symbol to mktVal)
        }
        rawSlices.sortByDescending { it.second }
        val total = (cashBalance.coerceAtLeast(0.0) + rawSlices.sumOf { it.second }).coerceAtLeast(0.01)

        val out = mutableListOf<AllocationSlice>()
        for ((sym, value) in rawSlices.take(6)) {
            out.add(AllocationSlice(label = sym, value = value, percent = (value / total) * 100.0))
        }
        if (rawSlices.size > 6) {
            val otherVal = rawSlices.drop(6).sumOf { it.second }
            out.add(AllocationSlice(label = "Other", value = otherVal, percent = (otherVal / total) * 100.0))
        }
        if (cashBalance > 0.01 || out.isEmpty()) {
            out.add(
                AllocationSlice(
                    label = "Cash",
                    value = cashBalance.coerceAtLeast(0.0),
                    percent = (cashBalance.coerceAtLeast(0.0) / total) * 100.0,
                    isCash = true
                )
            )
        }
        return out
    }
}
