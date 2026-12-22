import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  type IdempotencyRecord,
  INITIAL_VIRTUAL_BALANCE,
  computeFill,
  computePortfolioSummary,
  resolveIdempotentExecution,
  shouldTriggerLimitOrder,
  validateOrderInput,
} from "./tradingLogic.ts";

describe("Server-side TradeSim trading engine", () => {
  const baseProfile = {
    userId: "user-123",
    cashBalance: INITIAL_VIRTUAL_BALANCE,
    initialBalance: INITIAL_VIRTUAL_BALANCE,
    totalRealizedPnL: 0,
    totalFeesPaid: 0,
  };

  it("handles fractional BUY and weighted average cost accurately", () => {
    const first = computeFill({
      profile: baseProfile,
      existingPosition: null,
      side: "BUY",
      quantity: 0.5,
      executionPrice: 200,
    });
    assert.equal(first.newCashBalance, 99900);
    assert.equal(first.newPositionQty, 0.5);
    assert.equal(first.newAverageCost, 200);

    const second = computeFill({
      profile: { ...baseProfile, cashBalance: first.newCashBalance },
      existingPosition: {
        symbol: "AAPL",
        name: "Apple Inc.",
        category: "STOCK",
        quantity: first.newPositionQty,
        averageCost: first.newAverageCost,
        totalCostBasis: first.newTotalCostBasis,
      },
      side: "BUY",
      quantity: 1.5,
      executionPrice: 240,
    });
    assert.equal(second.newPositionQty, 2);
    assert.equal(second.newAverageCost, 230);
    assert.equal(second.newCashBalance, 99540);
  });

  it("handles SELL with realized PnL and fees", () => {
    const sell = computeFill({
      profile: { ...baseProfile, cashBalance: 50000 },
      existingPosition: {
        symbol: "QQQ",
        name: "Invesco QQQ Trust",
        category: "ETF",
        quantity: 10,
        averageCost: 400,
        totalCostBasis: 4000,
      },
      side: "SELL",
      quantity: 10,
      executionPrice: 500,
      feeRateBps: 10,
    });
    assert.equal(sell.fee, 5);
    assert.equal(sell.netAmount, 4995);
    assert.equal(sell.realizedPnLDelta, 995);
    assert.equal(sell.newPositionQty, 0);
    assert.equal(sell.newCashBalance, 54995);
  });

  it("blocks overdraft and overselling", () => {
    assert.throws(
      () =>
        computeFill({
          profile: { ...baseProfile, cashBalance: 100 },
          existingPosition: null,
          side: "BUY",
          quantity: 1,
          executionPrice: 500,
        }),
      /Insufficient virtual cash/
    );

    assert.throws(
      () =>
        computeFill({
          profile: baseProfile,
          existingPosition: {
            symbol: "AAPL",
            name: "Apple Inc.",
            category: "STOCK",
            quantity: 0.25,
            averageCost: 200,
            totalCostBasis: 50,
          },
          side: "SELL",
          quantity: 0.5,
          executionPrice: 200,
        }),
      /Insufficient position quantity/
    );
  });

  it("prevents duplicate order execution via idempotency key resolution", () => {
    let executions = 0;
    const first = resolveIdempotentExecution(null, () => {
      executions += 1;
      return { orderId: "ord-001", newCashBalance: 99800 };
    });
    assert.equal(first.duplicate, false);
    assert.equal(executions, 1);

    const persisted: IdempotencyRecord<{ orderId: string; newCashBalance: number }> = {
      key: "idem-abc-12345678",
      response: first.response,
      createdAtMillis: Date.now(),
    };

    const replay = resolveIdempotentExecution(persisted, () => {
      executions += 1;
      return { orderId: "ord-002", newCashBalance: 99600 };
    });
    assert.equal(replay.duplicate, true);
    assert.equal(executions, 1);
    assert.equal(replay.response.orderId, "ord-001");
    assert.equal(replay.response.newCashBalance, 99800);
  });

  it("validates order inputs and strips client-supplied fee overrides", () => {
    const validated = validateOrderInput({
      symbol: " aapl ",
      side: "BUY",
      orderType: "MARKET",
      quantity: 2.5,
      idempotencyKey: "order_key_12345",
      feeRateBps: 999,
    });
    assert.equal(validated.symbol, "AAPL");
    assert.equal(validated.feeRateBps, 0);

    assert.throws(
      () =>
        validateOrderInput({
          symbol: "AAPL;DROP",
          side: "BUY",
          orderType: "MARKET",
          quantity: 1,
          idempotencyKey: "order_key_12345",
        }),
      /Invalid NASDAQ ticker/
    );

    assert.throws(
      () =>
        validateOrderInput({
          symbol: "AAPL",
          side: "BUY",
          orderType: "MARKET",
          quantity: 1,
          idempotencyKey: "short",
        }),
      /idempotencyKey/
    );
  });

  it("computes limit order triggers and portfolio summary accurately", () => {
    assert.equal(shouldTriggerLimitOrder("BUY", 200, 199.5), true);
    assert.equal(shouldTriggerLimitOrder("BUY", 200, 200.5), false);
    assert.equal(shouldTriggerLimitOrder("SELL", 250, 255), true);

    const summary = computePortfolioSummary(
      { ...baseProfile, cashBalance: 80000, totalRealizedPnL: 500, totalFeesPaid: 10 },
      [
        {
          symbol: "MSFT",
          name: "Microsoft",
          category: "STOCK",
          quantity: 50,
          averageCost: 400,
          totalCostBasis: 20000,
        },
      ],
      { MSFT: 420 }
    );
    assert.equal(summary.investedValue, 21000);
    assert.equal(summary.totalValue, 101000);
    assert.equal(summary.unrealizedPnL, 1000);
    assert.equal(summary.totalReturnPnL, 1000);
    assert.equal(summary.totalReturnPercent, 1);
  });
});
