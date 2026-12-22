export type OrderSide = "BUY" | "SELL";
export type OrderType = "MARKET" | "LIMIT";
export type AssetCategory = "STOCK" | "ETF";

export const EPSILON = 1e-8;
export const INITIAL_VIRTUAL_BALANCE = 100000;
export const MAX_QUANTITY = 100_000_000;
export const MAX_PRICE = 100_000_000;
export const TICKER_PATTERN = /^[A-Z0-9][A-Z0-9.\-]{0,11}$/;
export const IDEMPOTENCY_KEY_PATTERN = /^[a-zA-Z0-9_\-]{8,128}$/;

export interface ServerUserProfile {
  userId: string;
  cashBalance: number;
  initialBalance: number;
  totalRealizedPnL: number;
  totalFeesPaid: number;
}

export interface ServerPosition {
  symbol: string;
  name: string;
  category: AssetCategory;
  quantity: number;
  averageCost: number;
  totalCostBasis: number;
}

export interface ValidatedOrderRequest {
  symbol: string;
  side: OrderSide;
  orderType: OrderType;
  quantity: number;
  limitPrice?: number;
  idempotencyKey: string;
  feeRateBps: number;
}

export interface FillComputation {
  newCashBalance: number;
  newPositionQty: number;
  newAverageCost: number;
  newTotalCostBasis: number;
  grossAmount: number;
  fee: number;
  netAmount: number;
  realizedPnLDelta: number;
  newTotalRealizedPnL: number;
  newTotalFeesPaid: number;
}

export function roundMoney(value: number): number {
  if (!Number.isFinite(value)) return 0;
  return Math.round((value + Number.EPSILON) * 10000) / 10000;
}

export function roundQty(value: number): number {
  if (!Number.isFinite(value)) return 0;
  return Math.round((value + Number.EPSILON) * 1_000_000) / 1_000_000;
}

export function calculateFee(grossAmount: number, feeRateBps: number): number {
  if (!Number.isFinite(grossAmount) || grossAmount <= 0) return 0;
  if (!Number.isFinite(feeRateBps) || feeRateBps <= 0) return 0;
  return roundMoney(grossAmount * (feeRateBps / 10_000));
}

export function validateOrderInput(raw: Record<string, unknown>): ValidatedOrderRequest {
  const symbolRaw = typeof raw.symbol === "string" ? raw.symbol.trim().toUpperCase() : "";
  if (!TICKER_PATTERN.test(symbolRaw)) {
    throw new Error("Invalid NASDAQ ticker symbol format.");
  }

  const sideRaw = raw.side;
  if (sideRaw !== "BUY" && sideRaw !== "SELL") {
    throw new Error("Order side must be BUY or SELL.");
  }

  const orderTypeRaw = raw.orderType;
  if (orderTypeRaw !== "MARKET" && orderTypeRaw !== "LIMIT") {
    throw new Error("Order type must be MARKET or LIMIT.");
  }

  const quantityNum = typeof raw.quantity === "number" ? raw.quantity : Number.NaN;
  const cleanQty = roundQty(quantityNum);
  if (!Number.isFinite(cleanQty) || cleanQty <= 0 || cleanQty > MAX_QUANTITY) {
    throw new Error("Quantity must be a positive number within allowed bounds.");
  }

  const idempotencyKey = typeof raw.idempotencyKey === "string" ? raw.idempotencyKey.trim() : "";
  if (!IDEMPOTENCY_KEY_PATTERN.test(idempotencyKey)) {
    throw new Error("Valid idempotencyKey (8-128 alphanumeric, _, - chars) is required.");
  }

  let limitPrice: number | undefined;
  if (orderTypeRaw === "LIMIT") {
    const lp = typeof raw.limitPrice === "number" ? raw.limitPrice : Number.NaN;
    if (!Number.isFinite(lp) || lp <= 0 || lp > MAX_PRICE) {
      throw new Error("Limit price must be a positive number within allowed bounds.");
    }
    limitPrice = roundMoney(lp);
  }

  // Server enforces fee policy (currently 0 bps for NASDAQ stocks/ETFs paper sim).
  // Any client-supplied feeRateBps is ignored intentionally.
  return {
    symbol: symbolRaw,
    side: sideRaw,
    orderType: orderTypeRaw,
    quantity: cleanQty,
    limitPrice,
    idempotencyKey,
    feeRateBps: 0,
  };
}

export function computeFill(params: {
  profile: ServerUserProfile;
  existingPosition: ServerPosition | null;
  side: OrderSide;
  quantity: number;
  executionPrice: number;
  feeRateBps?: number;
}): FillComputation {
  const { profile, existingPosition, side, executionPrice } = params;
  const feeRateBps = params.feeRateBps ?? 0;
  const cleanQty = roundQty(params.quantity);

  if (!Number.isFinite(cleanQty) || cleanQty <= 0 || cleanQty > MAX_QUANTITY) {
    throw new Error("Quantity must be greater than zero.");
  }
  if (!Number.isFinite(executionPrice) || executionPrice <= 0 || executionPrice > MAX_PRICE) {
    throw new Error("Execution price must be greater than zero.");
  }
  if (!Number.isFinite(profile.cashBalance) || profile.cashBalance < 0) {
    throw new Error("Invalid virtual cash balance.");
  }

  const gross = roundMoney(cleanQty * executionPrice);
  const fee = calculateFee(gross, feeRateBps);
  const currentQty = existingPosition ? existingPosition.quantity : 0;
  const currentAvg = existingPosition ? existingPosition.averageCost : 0;

  if (side === "BUY") {
    const totalDebit = roundMoney(gross + fee);
    if (totalDebit > profile.cashBalance + EPSILON) {
      throw new Error("Insufficient virtual cash balance.");
    }
    const newQty = roundQty(currentQty + cleanQty);
    const newBasis = roundMoney(currentQty * currentAvg + gross);
    const newAvg = newQty > 0 ? roundMoney(newBasis / newQty) : 0;
    const newCash = roundMoney(Math.max(0, profile.cashBalance - totalDebit));

    return {
      newCashBalance: newCash,
      newPositionQty: newQty,
      newAverageCost: newAvg,
      newTotalCostBasis: newBasis,
      grossAmount: gross,
      fee,
      netAmount: totalDebit,
      realizedPnLDelta: 0,
      newTotalRealizedPnL: roundMoney(profile.totalRealizedPnL),
      newTotalFeesPaid: roundMoney(profile.totalFeesPaid + fee),
    };
  }

  // SELL
  if (cleanQty > currentQty + EPSILON) {
    throw new Error("Insufficient position quantity to sell.");
  }
  const sellQty = Math.min(cleanQty, currentQty);
  const proceedsNet = roundMoney(Math.max(0, gross - fee));
  const costSold = roundMoney(sellQty * currentAvg);
  const realizedDelta = roundMoney(gross - costSold - fee);
  let remainingQty = roundQty(currentQty - sellQty);
  if (Math.abs(remainingQty) < 1e-6) remainingQty = 0;
  const remainingBasis = remainingQty === 0 ? 0 : roundMoney(remainingQty * currentAvg);
  const remainingAvg = remainingQty === 0 ? 0 : currentAvg;

  return {
    newCashBalance: roundMoney(profile.cashBalance + proceedsNet),
    newPositionQty: remainingQty,
    newAverageCost: remainingAvg,
    newTotalCostBasis: remainingBasis,
    grossAmount: gross,
    fee,
    netAmount: proceedsNet,
    realizedPnLDelta: realizedDelta,
    newTotalRealizedPnL: roundMoney(profile.totalRealizedPnL + realizedDelta),
    newTotalFeesPaid: roundMoney(profile.totalFeesPaid + fee),
  };
}

export function shouldTriggerLimitOrder(
  side: OrderSide,
  limitPrice: number,
  currentPrice: number
): boolean {
  if (!Number.isFinite(currentPrice) || currentPrice <= 0) return false;
  if (!Number.isFinite(limitPrice) || limitPrice <= 0) return false;
  return side === "BUY" ? currentPrice <= limitPrice : currentPrice >= limitPrice;
}

export interface PortfolioSummary {
  totalValue: number;
  cashBalance: number;
  investedValue: number;
  costBasis: number;
  unrealizedPnL: number;
  realizedPnL: number;
  totalReturnPnL: number;
  totalReturnPercent: number;
  totalFeesPaid: number;
}

export function computePortfolioSummary(
  profile: ServerUserProfile,
  positions: ServerPosition[],
  quotes: Record<string, number>
): PortfolioSummary {
  let invested = 0;
  let costBasis = 0;

  for (const pos of positions) {
    const qPrice = quotes[pos.symbol];
    const currentPrice = Number.isFinite(qPrice) && qPrice > 0 ? qPrice : pos.averageCost;
    invested += pos.quantity * currentPrice;
    costBasis += pos.quantity * pos.averageCost;
  }

  const totalValue = roundMoney(profile.cashBalance + invested);
  const unrealizedPnL = roundMoney(invested - costBasis);
  const totalReturnPnL = roundMoney(totalValue - profile.initialBalance);
  const totalReturnPercent =
    profile.initialBalance > 0 ? (totalReturnPnL / profile.initialBalance) * 100 : 0;

  return {
    totalValue,
    cashBalance: roundMoney(profile.cashBalance),
    investedValue: roundMoney(invested),
    costBasis: roundMoney(costBasis),
    unrealizedPnL,
    realizedPnL: roundMoney(profile.totalRealizedPnL),
    totalReturnPnL,
    totalReturnPercent,
    totalFeesPaid: roundMoney(profile.totalFeesPaid),
  };
}

export interface IdempotencyRecord<T> {
  key: string;
  response: T;
  createdAtMillis: number;
}

export interface IdempotencyResult<T> {
  duplicate: boolean;
  response: T;
}

/**
 * Pure helper modeling atomic idempotency reservation inside a Firestore transaction.
 * Rejects duplicate execution while returning the original persisted order response.
 */
export function resolveIdempotentExecution<T>(
  existingRecord: IdempotencyRecord<T> | null,
  computeFresh: () => T
): IdempotencyResult<T> {
  if (existingRecord !== null) {
    return { duplicate: true, response: existingRecord.response };
  }
  return { duplicate: false, response: computeFresh() };
}
