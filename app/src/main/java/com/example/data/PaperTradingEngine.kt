package com.example.data

import com.example.model.AssetQuote
import com.example.model.MarketAsset
import com.example.model.OrderSide
import com.example.model.PortfolioMetrics
import com.example.model.Position
import com.example.model.TradeOrder
import com.example.model.UserProfile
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

    fun calculateFee(asset: MarketAsset, grossAmount: Double): Double {
        if (grossAmount <= 0.0 || asset.feeRateBps <= 0.0) return 0.0
        return grossAmount * (asset.feeRateBps / 10_000.0)
    }

    fun previewOrder(
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        executionPrice: Double,
        availableCash: Double,
        ownedQuantity: Double
    ): OrderPreview {
        if (!quantity.isFinite() || quantity <= 0.0) {
            return OrderPreview(side, 0.0, executionPrice, 0.0, 0.0, 0.0, "Enter a quantity greater than 0")
        }
        if (!executionPrice.isFinite() || executionPrice <= 0.0) {
            return OrderPreview(side, quantity, 0.0, 0.0, 0.0, 0.0, "Price is unavailable")
        }
        val gross = quantity * executionPrice
        val fee = calculateFee(asset, gross)
        val net = if (side == OrderSide.BUY) gross + fee else (gross - fee).coerceAtLeast(0.0)

        val error = when (side) {
            OrderSide.BUY -> {
                if (net > availableCash + EPSILON) {
                    "Insufficient virtual cash"
                } else null
            }
            OrderSide.SELL -> {
                if (quantity > ownedQuantity + EPSILON) {
                    "Insufficient shares owned"
                } else null
            }
        }
        return OrderPreview(side, quantity, executionPrice, gross, fee, net, error)
    }

    fun computeFill(
        profile: UserProfile,
        existingPosition: Position?,
        asset: MarketAsset,
        side: OrderSide,
        quantity: Double,
        executionPrice: Double
    ): Result<FillComputation> {
        if (!quantity.isFinite() || quantity <= 0.0) {
            return Result.failure(IllegalArgumentException("Quantity must be greater than zero."))
        }
        if (!executionPrice.isFinite() || executionPrice <= 0.0) {
            return Result.failure(IllegalArgumentException("Execution price must be greater than zero."))
        }

        val gross = quantity * executionPrice
        val fee = calculateFee(asset, gross)
        val currentQty = existingPosition?.quantity ?: 0.0
        val currentAvg = existingPosition?.averageCost ?: 0.0

        return when (side) {
            OrderSide.BUY -> {
                val totalDebit = gross + fee
                if (totalDebit > profile.cashBalance + EPSILON) {
                    return Result.failure(IllegalArgumentException("Insufficient virtual cash balance."))
                }
                val newQty = currentQty + quantity
                val newBasis = (currentQty * currentAvg) + gross
                val newAvg = if (newQty > 0.0) newBasis / newQty else 0.0
                val newCash = (profile.cashBalance - totalDebit).coerceAtLeast(0.0)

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
                        newTotalRealizedPnL = profile.totalRealizedPnL,
                        newTotalFeesPaid = profile.totalFeesPaid + fee
                    )
                )
            }

            OrderSide.SELL -> {
                if (quantity > currentQty + EPSILON) {
                    return Result.failure(IllegalArgumentException("Insufficient position quantity to sell."))
                }
                val sellQty = minOf(quantity, currentQty)
                val proceedsNet = (gross - fee).coerceAtLeast(0.0)
                val costSold = sellQty * currentAvg
                val realizedDelta = (gross - costSold) - fee
                val remainingQty = (currentQty - sellQty).let { if (abs(it) < 1e-7) 0.0 else it }
                val remainingBasis = if (remainingQty == 0.0) 0.0 else remainingQty * currentAvg
                val remainingAvg = if (remainingQty == 0.0) 0.0 else currentAvg

                Result.success(
                    FillComputation(
                        newCashBalance = profile.cashBalance + proceedsNet,
                        newPositionQty = remainingQty,
                        newAverageCost = remainingAvg,
                        newTotalCostBasis = remainingBasis,
                        grossAmount = gross,
                        fee = fee,
                        netAmount = proceedsNet,
                        realizedPnLDelta = realizedDelta,
                        newTotalRealizedPnL = profile.totalRealizedPnL + realizedDelta,
                        newTotalFeesPaid = profile.totalFeesPaid + fee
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

        val totalValue = cash + invested
        val unrealized = invested - costBasis
        val totalReturn = totalValue - initial
        val totalReturnPct = if (initial > 0.0) (totalReturn / initial) * 100.0 else 0.0

        return PortfolioMetrics(
            totalValue = totalValue,
            cashBalance = cash,
            investedValue = invested,
            costBasis = costBasis,
            unrealizedPnL = unrealized,
            dailyPnL = dailyPnL,
            realizedPnL = realized,
            totalReturnPnL = totalReturn,
            totalReturnPercent = totalReturnPct,
            totalFeesPaid = fees
        )
    }
}
