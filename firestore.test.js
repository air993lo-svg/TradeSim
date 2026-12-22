const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_1";
const BOB_UID = "bob_trader_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function ts(offsetMs = -1000) {
  return new Date(Date.now() + offsetMs);
}

test("Unauthenticated users are denied all reads and writes", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.doc(`users/${ALICE_UID}`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/positions`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/watchlist`).get());
  await assertFails(
    db.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      cashBalance: 100000,
      initialBalance: 100000,
      totalRealizedPnL: 0,
      totalFeesPaid: 0,
      createdAt: ts(-2000),
      updatedAt: ts(-2000),
    })
  );
});

test("Owner can initialize virtual $100,000 account and cannot cheat initial balance", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = ts(-5000);

  // Cheating initial cashBalance must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      cashBalance: 999999,
      initialBalance: 100000,
      totalRealizedPnL: 0,
      totalFeesPaid: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Ghost field injection must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      cashBalance: 100000,
      initialBalance: 100000,
      totalRealizedPnL: 0,
      totalFeesPaid: 0,
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid creation succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      cashBalance: 100000,
      initialBalance: 100000,
      totalRealizedPnL: 0,
      totalFeesPaid: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user read/write blocked
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}`).update({ cashBalance: 0, updatedAt: ts() })
  );

  // Valid trade cash balance update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      cashBalance: 95000.5,
      totalRealizedPnL: 0,
      totalFeesPaid: 2.5,
      updatedAt: ts(),
    })
  );

  // Negative cash balance rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      cashBalance: -10,
      updatedAt: ts(),
    })
  );

  // Immutable createdAt cannot be mutated
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      createdAt: ts(),
      updatedAt: ts(),
    })
  );
});

test("Positions, orders, transactions, watchlist, and snapshots follow strict ownership & terminal locks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = ts(-5000);

  // Empty subcollection list works for owner, denied for non-owner
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/positions`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/positions`).get());

  // Position create & update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/positions/BTC-USD`).set({
      symbol: "BTC-USD",
      name: "Bitcoin",
      category: "CRYPTO",
      quantity: 0.25,
      averageCost: 92000.0,
      totalCostBasis: 23000.0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/positions/BTC-USD`).update({
      quantity: 0.5,
      averageCost: 93000.0,
      totalCostBasis: 46500.0,
      updatedAt: ts(),
    })
  );
  // Zero quantity rejected on update (must delete when closed)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/positions/BTC-USD`).update({
      quantity: 0,
      updatedAt: ts(),
    })
  );

  // Limit order lifecycle: PENDING -> FILLED (then locked!)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/orders/ord_1`).set({
      symbol: "AAPL",
      name: "Apple Inc.",
      category: "STOCK",
      side: "BUY",
      orderType: "LIMIT",
      quantity: 1.75,
      limitPrice: 220.0,
      fee: 0.0,
      totalValue: 385.0,
      status: "PENDING",
      provider: "Yahoo Finance",
      dataStatus: "DELAYED",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/orders/ord_1`).update({
      status: "FILLED",
      executedPrice: 219.5,
      fee: 0.0,
      totalValue: 384.125,
      provider: "Yahoo Finance",
      dataStatus: "DELAYED",
      filledAt: ts(),
      updatedAt: ts(),
    })
  );
  // Terminal state lock: cannot cancel an already FILLED order
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/orders/ord_1`).update({
      status: "CANCELLED",
      updatedAt: ts(),
    })
  );

  // Immutable transaction ledger
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_1`).set({
      orderId: "ord_1",
      symbol: "AAPL",
      name: "Apple Inc.",
      category: "STOCK",
      side: "BUY",
      orderType: "LIMIT",
      quantity: 1.75,
      price: 219.5,
      grossAmount: 384.125,
      fee: 0.0,
      netAmount: 384.125,
      realizedPnL: 0.0,
      provider: "Yahoo Finance",
      createdAt: now,
    })
  );
  // Transactions cannot be mutated
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/transactions/tx_1`).update({
      price: 1.0,
    })
  );

  // Watchlist add & future timestamp rejection
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/watchlist/NVDA`).set({
      symbol: "NVDA",
      name: "NVIDIA Corporation",
      category: "STOCK",
      exchange: "NASDAQ",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/watchlist/TSLA`).set({
      symbol: "TSLA",
      name: "Tesla Inc.",
      category: "STOCK",
      exchange: "NASDAQ",
      createdAt: ts(60000),
    })
  );

  // Portfolio snapshot
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/portfolio_snapshots/snap_1`).set({
      totalValue: 100500.25,
      cashBalance: 77000.0,
      investedValue: 23500.25,
      unrealizedPnL: 500.25,
      realizedPnL: 0.0,
      createdAt: now,
    })
  );

  // Custom watchlists
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/watchlists/wl_tech`).set({
      name: "Mega Tech",
      symbols: ["AAPL", "MSFT", "NVDA"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/watchlists/wl_tech`).update({
      name: "Nasdaq Leaders",
      symbols: ["AAPL", "MSFT", "NVDA", "AVGO"],
      updatedAt: ts(),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/watchlists/wl_tech`).get());

  // Price alerts
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/price_alerts/al_1`).set({
      symbol: "AAPL",
      name: "Apple Inc.",
      targetPrice: 240.0,
      condition: "ABOVE",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/price_alerts/al_1`).update({
      status: "TRIGGERED",
      triggeredAt: ts(),
      updatedAt: ts(),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/price_alerts/al_bad`).set({
      symbol: "AAPL",
      name: "Apple Inc.",
      targetPrice: -10,
      condition: "ABOVE",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/price_alerts/al_1`).delete());
});
