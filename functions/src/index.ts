import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import {
  INITIAL_VIRTUAL_BALANCE,
  type OrderSide,
  type ServerPosition,
  type ServerUserProfile,
  computeFill,
  roundMoney,
  validateOrderInput,
} from "./tradingLogic";

initializeApp();

// Target the exact named Firestore database provisioned for TradeSim
const FIRESTORE_DATABASE_ID = "ai-studio-android-tradesim-0324790d-26a5-4752-b4ae-f15edfaa81e5";
const db = getFirestore(FIRESTORE_DATABASE_ID);

interface YahooQuoteMeta {
  price: number;
  name: string;
  exchange: string;
  instrumentType: string;
}

function yahooTickerForNasdaq(symbol: string): string {
  return symbol.replace(/\./g, "-");
}

/**
 * Authoritative server-side quote lookup from Yahoo Finance.
 * Never trusts client-supplied execution prices or cash balances.
 * Rejects non-NASDAQ securities and returns explicit HttpsError codes for 429/404/no-data.
 */
async function fetchAuthoritativeNasdaqQuote(symbol: string): Promise<YahooQuoteMeta> {
  const yahooSym = encodeURIComponent(yahooTickerForNasdaq(symbol));
  const url = `https://query1.finance.yahoo.com/v8/finance/chart/${yahooSym}?interval=5m&range=1d`;

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);

  let response: Response;
  try {
    response = await fetch(url, {
      method: "GET",
      headers: {
        "User-Agent": "TradeSim-Server/2.0",
        Accept: "application/json",
      },
      signal: controller.signal,
    });
  } catch (err) {
    throw new HttpsError(
      "unavailable",
      `Failed to fetch live quote for ${symbol}: ${(err as Error).message}`
    );
  } finally {
    clearTimeout(timeout);
  }

  if (response.status === 429) {
    throw new HttpsError(
      "resource-exhausted",
      "Market data provider rate limit reached (HTTP 429). Please retry shortly."
    );
  }
  if (response.status === 404) {
    throw new HttpsError(
      "not-found",
      `Symbol ${symbol} was not found on Yahoo Finance.`
    );
  }
  if (!response.ok) {
    throw new HttpsError(
      "unavailable",
      `Market data provider returned HTTP ${response.status} for ${symbol}.`
    );
  }

  const payload = (await response.json()) as {
    chart?: {
      error?: { description?: string } | null;
      result?: Array<{
        meta?: {
          regularMarketPrice?: number;
          shortName?: string;
          longName?: string;
          exchangeName?: string;
          instrumentType?: string;
        };
      }> | null;
    };
  };

  if (payload.chart?.error) {
    throw new HttpsError(
      "not-found",
      payload.chart.error.description ?? `No quote data found for ${symbol}.`
    );
  }

  const meta = payload.chart?.result?.[0]?.meta;
  const price = meta?.regularMarketPrice;
  if (typeof price !== "number" || !Number.isFinite(price) || price <= 0) {
    throw new HttpsError(
      "failed-precondition",
      `No active market price is currently available for ${symbol}.`
    );
  }

  const exchange = (meta?.exchangeName ?? "").toUpperCase();
  const isNasdaq =
    exchange === "NMS" ||
    exchange === "NGM" ||
    exchange === "NCM" ||
    exchange.includes("NASDAQ");
  if (!isNasdaq) {
    throw new HttpsError(
      "failed-precondition",
      `${symbol} is listed on ${exchange || "unknown exchange"}, not NASDAQ.`
    );
  }

  return {
    price: roundMoney(price),
    name: meta?.longName ?? meta?.shortName ?? symbol,
    exchange: "NASDAQ",
    instrumentType: (meta?.instrumentType ?? "EQUITY").toUpperCase(),
  };
}

function requireAuthUid(auth: { uid: string } | undefined): string {
  if (!auth?.uid) {
    throw new HttpsError("unauthenticated", "Sign in is required to execute virtual trades.");
  }
  return auth.uid;
}

/**
 * Executes a NASDAQ MARKET order atomically with idempotency protection.
 * Direct client writes to cashBalance, positions, orders, and transactions are disabled
 * in firestore.rules.server_authoritative.
 */
export const executeMarketOrder = onCall({ region: "us-central1" }, async (request) => {
  const uid = requireAuthUid(request.auth);

  let input;
  try {
    input = validateOrderInput({
      ...(request.data as Record<string, unknown>),
      orderType: "MARKET",
    });
  } catch (err) {
    throw new HttpsError("invalid-argument", (err as Error).message);
  }

  const quote = await fetchAuthoritativeNasdaqQuote(input.symbol);
  const category = quote.instrumentType === "ETF" ? "ETF" : "STOCK";

  const userRef = db.collection("users").doc(uid);
  const idempotencyRef = userRef.collection("idempotency").doc(input.idempotencyKey);
  const positionRef = userRef.collection("positions").doc(input.symbol);
  const orderRef = userRef.collection("orders").doc();
  const txRef = userRef.collection("transactions").doc();

  return db.runTransaction(async (txn) => {
    const idemSnap = await txn.get(idempotencyRef);
    if (idemSnap.exists) {
      return {
        duplicate: true,
        ...(idemSnap.data()?.response as Record<string, unknown>),
      };
    }

    const userSnap = await txn.get(userRef);
    if (!userSnap.exists) {
      throw new HttpsError("failed-precondition", "User virtual profile has not been initialized.");
    }
    const posSnap = await txn.get(positionRef);

    const profileData = userSnap.data() as ServerUserProfile;
    const existingPos = posSnap.exists ? (posSnap.data() as ServerPosition) : null;

    let fill;
    try {
      fill = computeFill({
        profile: profileData,
        existingPosition: existingPos,
        side: input.side,
        quantity: input.quantity,
        executionPrice: quote.price,
        feeRateBps: input.feeRateBps,
      });
    } catch (err) {
      throw new HttpsError("failed-precondition", (err as Error).message);
    }

    const now = FieldValue.serverTimestamp();

    txn.update(userRef, {
      cashBalance: fill.newCashBalance,
      totalRealizedPnL: fill.newTotalRealizedPnL,
      totalFeesPaid: fill.newTotalFeesPaid,
      updatedAt: now,
    });

    if (fill.newPositionQty <= 0) {
      if (posSnap.exists) txn.delete(positionRef);
    } else if (posSnap.exists) {
      txn.update(positionRef, {
        quantity: fill.newPositionQty,
        averageCost: fill.newAverageCost,
        totalCostBasis: fill.newTotalCostBasis,
        updatedAt: now,
      });
    } else {
      txn.set(positionRef, {
        symbol: input.symbol,
        name: quote.name,
        category,
        quantity: fill.newPositionQty,
        averageCost: fill.newAverageCost,
        totalCostBasis: fill.newTotalCostBasis,
        createdAt: now,
        updatedAt: now,
      });
    }

    txn.set(orderRef, {
      symbol: input.symbol,
      name: quote.name,
      category,
      side: input.side,
      orderType: "MARKET",
      quantity: input.quantity,
      executedPrice: quote.price,
      fee: fill.fee,
      totalValue: fill.netAmount,
      status: "FILLED",
      provider: "Yahoo Finance (Server)",
      dataStatus: "DELAYED",
      createdAt: now,
      updatedAt: now,
      filledAt: now,
    });

    txn.set(txRef, {
      orderId: orderRef.id,
      symbol: input.symbol,
      name: quote.name,
      category,
      side: input.side,
      orderType: "MARKET",
      quantity: input.quantity,
      price: quote.price,
      grossAmount: fill.grossAmount,
      fee: fill.fee,
      netAmount: fill.netAmount,
      realizedPnL: fill.realizedPnLDelta,
      provider: "Yahoo Finance (Server)",
      createdAt: now,
    });

    const response = {
      orderId: orderRef.id,
      transactionId: txRef.id,
      symbol: input.symbol,
      side: input.side,
      quantity: input.quantity,
      executedPrice: quote.price,
      fee: fill.fee,
      netAmount: fill.netAmount,
      newCashBalance: fill.newCashBalance,
      realizedPnLDelta: fill.realizedPnLDelta,
    };

    txn.set(idempotencyRef, {
      key: input.idempotencyKey,
      orderId: orderRef.id,
      response,
      createdAt: now,
    });

    return { duplicate: false, ...response };
  });
});

/**
 * Places a pending NASDAQ LIMIT order with idempotency protection.
 */
export const placeLimitOrder = onCall({ region: "us-central1" }, async (request) => {
  const uid = requireAuthUid(request.auth);

  let input;
  try {
    input = validateOrderInput({
      ...(request.data as Record<string, unknown>),
      orderType: "LIMIT",
    });
  } catch (err) {
    throw new HttpsError("invalid-argument", (err as Error).message);
  }

  // Verify the symbol is a real NASDAQ-listed security
  const quote = await fetchAuthoritativeNasdaqQuote(input.symbol);
  const category = quote.instrumentType === "ETF" ? "ETF" : "STOCK";
  const limitPrice = input.limitPrice!;
  const estTotal = roundMoney(input.quantity * limitPrice);

  const userRef = db.collection("users").doc(uid);
  const idempotencyRef = userRef.collection("idempotency").doc(input.idempotencyKey);
  const orderRef = userRef.collection("orders").doc();

  return db.runTransaction(async (txn) => {
    const idemSnap = await txn.get(idempotencyRef);
    if (idemSnap.exists) {
      return {
        duplicate: true,
        ...(idemSnap.data()?.response as Record<string, unknown>),
      };
    }

    const now = FieldValue.serverTimestamp();
    txn.set(orderRef, {
      symbol: input.symbol,
      name: quote.name,
      category,
      side: input.side as OrderSide,
      orderType: "LIMIT",
      quantity: input.quantity,
      limitPrice,
      fee: 0,
      totalValue: estTotal,
      status: "PENDING",
      provider: "Yahoo Finance (Server)",
      dataStatus: "DELAYED",
      createdAt: now,
      updatedAt: now,
    });

    const response = {
      orderId: orderRef.id,
      symbol: input.symbol,
      side: input.side,
      quantity: input.quantity,
      limitPrice,
      status: "PENDING",
    };

    txn.set(idempotencyRef, {
      key: input.idempotencyKey,
      orderId: orderRef.id,
      response,
      createdAt: now,
    });

    return { duplicate: false, ...response };
  });
});

/**
 * Cancels a PENDING limit order owned by the authenticated user.
 */
export const cancelPendingOrder = onCall({ region: "us-central1" }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const orderId = typeof request.data?.orderId === "string" ? request.data.orderId.trim() : "";
  if (!/^[a-zA-Z0-9_\-]{1,128}$/.test(orderId)) {
    throw new HttpsError("invalid-argument", "Invalid orderId.");
  }

  const orderRef = db.collection("users").doc(uid).collection("orders").doc(orderId);
  return db.runTransaction(async (txn) => {
    const snap = await txn.get(orderRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Order not found.");
    }
    if (snap.data()?.status !== "PENDING") {
      throw new HttpsError("failed-precondition", "Only PENDING orders can be cancelled.");
    }
    txn.update(orderRef, {
      status: "CANCELLED",
      updatedAt: FieldValue.serverTimestamp(),
    });
    return { orderId, status: "CANCELLED" };
  });
});

/**
 * Resets ONLY the virtual trading ledger (cash -> $100,000, clears positions/orders/transactions/snapshots).
 * Preserves the user's Firebase UID, email, displayName, watchlists, custom watchlists, and price alerts.
 */
export const resetVirtualPortfolio = onCall({ region: "us-central1" }, async (request) => {
  const uid = requireAuthUid(request.auth);
  const userRef = db.collection("users").doc(uid);

  const subcollections = ["positions", "orders", "transactions", "portfolio_snapshots"];
  const batch = db.batch();

  for (const name of subcollections) {
    const snap = await userRef.collection(name).get();
    for (const doc of snap.docs) {
      batch.delete(doc.ref);
    }
  }

  batch.update(userRef, {
    cashBalance: INITIAL_VIRTUAL_BALANCE,
    initialBalance: INITIAL_VIRTUAL_BALANCE,
    totalRealizedPnL: 0,
    totalFeesPaid: 0,
    updatedAt: FieldValue.serverTimestamp(),
  });

  await batch.commit();
  return { cashBalance: INITIAL_VIRTUAL_BALANCE, resetAt: Date.now() };
});
