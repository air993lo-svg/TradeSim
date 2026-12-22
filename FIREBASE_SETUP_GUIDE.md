# TradeSim — Firebase Configuration, Email Auth Linking & Server-Side Trading Guide

## 1. Existing Firebase Project (Preserved — Do Not Replace)

| Resource | Value |
| --- | --- |
| Firebase Project ID | `gen-lang-client-0472250511` |
| Project Number | `585954271578` |
| Android `applicationId` | `com.aistudio.tradesim.vxkqzp` |
| Named Firestore Database ID | `ai-studio-android-tradesim-0324790d-26a5-4752-b4ae-f15edfaa81e5` |
| Debug SHA-1 Registered | `f037f04e7445392d55e69f5b467f0c7a718f0e56` |

> **Data Safety Guarantee**: None of the steps below delete or reset existing `users/{uid}` documents, portfolios, orders, transactions, watchlists, custom watchlists, or price alerts.

---

## 2. Configuration Files Audit

### Already Present in Project
- `app/google-services.json` — valid config for `gen-lang-client-0472250511` / `com.aistudio.tradesim.vxkqzp`
- `app/src/main/res/values/firebase_applet_config.xml` — contains `firestore_database_id`
- `firebase.json` — Firestore rules & emulator config (`127.0.0.1:8085`)
- `.firebaserc` — default project alias (`gen-lang-client-0472250511`)
- `firebase-blueprint.json` — schema documentation
- `firestore.rules` — active owner-only validated rules (used by current preview build)
- `firestore.test.js` — emulator security rules test suite
- `firestore.rules.server_authoritative` — production zero-trust rules locking out direct client ledger writes
- `functions/` — Cloud Functions v2 TypeScript backend (`executeMarketOrder`, `placeLimitOrder`, `cancelPendingOrder`, `resetVirtualPortfolio`)

### Still Missing / Requires Your Manual Action in Firebase Console
1. **Email/Password Sign-In Provider** must be enabled in Firebase Console → Authentication → Sign-in method.
2. **Email Verification & Password Reset Templates** (optional custom branding/sender) in Firebase Console → Authentication → Templates.
3. **Firebase Blaze Plan** is required before deploying `functions/` (Cloud Functions v2).
4. **Release Signing Keystore SHA-1 & SHA-256** must be added in Firebase Console → Project Settings → Your Android App (`com.aistudio.tradesim.vxkqzp`), then download an updated `google-services.json`.
5. **Firebase App Check (Play Integrity)** should be registered and enforced in Firebase Console → App Check before Play Store distribution.
6. **Client SDK Integration for Cloud Functions** (`com.google.firebase:firebase-functions`) should be added when you switch from `firestore.rules` to `firestore.rules.server_authoritative`.

---

## 3. Enabling Email/Password Authentication & Preserving Existing Google Accounts

> **Why Email/Password is not active in the AI Studio preview build**: This build environment enforces Google Sign-In via Jetpack `CredentialManager` exclusively inside `app/src/main/` so preview builds remain aligned with platform authentication policy.

When you export this project to Android Studio for standalone deployment:

### Step A — Enable in Firebase Console
1. Open [Firebase Console](https://console.firebase.google.com/project/gen-lang-client-0472250511/authentication/providers).
2. Enable **Email/Password** (leave "Email link (passwordless)" off unless you want magic links).
3. Under **Authentication → Settings → User account linking**, select **Link accounts that use the same email** so Firebase prevents duplicate UIDs for matching verified emails.

### Step B — Account Linking Reference (Preserves Original Google UID & Data)
Use `linkWithCredential` on the currently signed-in `FirebaseUser` when an existing Google user adds a password — never call `createUserWithEmailAndPassword` on an already signed-in user:

```kotlin
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await

// 1. Register new email/password account (only when signed OUT)
suspend fun registerWithEmail(email: String, password: String): Result<Unit> = runCatching {
    val result = Firebase.auth.createUserWithEmailAndPassword(email.trim(), password).await()
    result.user?.sendEmailVerification()?.await()
}

// 2. Sign in with email/password
suspend fun signInWithEmail(email: String, password: String): Result<Unit> = runCatching {
    Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await()
}

// 3. Password reset email
suspend fun sendPasswordReset(email: String): Result<Unit> = runCatching {
    Firebase.auth.sendPasswordResetEmail(email.trim()).await()
}

// 4. Link Email/Password to an EXISTING signed-in Google account (preserves UID & portfolio!)
suspend fun linkPasswordToCurrentAccount(email: String, password: String): Result<Unit> = runCatching {
    val currentUser = Firebase.auth.currentUser
        ?: error("Sign in with Google first before linking a password.")
    val credential = EmailAuthProvider.getCredential(email.trim(), password)
    try {
        currentUser.linkWithCredential(credential).await()
        currentUser.sendEmailVerification().await()
    } catch (e: FirebaseAuthUserCollisionException) {
        // Email already exists on another UID — prompt user to sign in to the original account
        // instead of creating a duplicate portfolio.
        throw IllegalStateException(
            "An account already exists for $email. Sign in with the original provider to keep your portfolio.",
            e
        )
    }
}
```

---

## 4. Deploying Server-Side Trading Security (`/functions/` + Zero-Trust Rules)

> **Important**: Do **not** overwrite `firestore.rules` with `firestore.rules.server_authoritative` until **after** Cloud Functions are deployed and the Android client calls them, or trades in the preview build will be rejected with `PERMISSION_DENIED`.

### Deployment Order (Zero Downtime, Preserves All Existing Data)
1. **Install & verify Cloud Functions**:
   ```bash
   cd functions
   npm install
   npm test
   npm run build
   ```
2. **Deploy Cloud Functions v2** (requires Blaze plan):
   ```bash
   firebase deploy --only functions
   ```
   Deployed callable functions (all bound to named DB `ai-studio-android-tradesim-0324790d-26a5-4752-b4ae-f15edfaa81e5`):
   - `executeMarketOrder({ symbol, side, quantity, idempotencyKey })`
   - `placeLimitOrder({ symbol, side, quantity, limitPrice, idempotencyKey })`
   - `cancelPendingOrder({ orderId })`
   - `resetVirtualPortfolio({})`

3. **Switch Android client `TradingRepository`** to invoke those callable functions with a unique UUID `idempotencyKey` per user order tap instead of writing directly to `users/{uid}`, `positions`, `orders`, or `transactions`.

4. **Activate strict zero-trust Firestore rules**:
   ```bash
   cp firestore.rules.server_authoritative firestore.rules
   firebase deploy --only firestore:rules
   ```
   Once active:
   - Direct client edits to `cashBalance`, `initialBalance`, `totalRealizedPnL`, and `totalFeesPaid` are **blocked**.
   - Direct client writes to `positions`, `orders`, and `transactions` are **blocked**.
   - `users/{uid}/idempotency/{key}` is **server-only** (no client read or write).
   - Existing user accounts, watchlists, custom watchlists, price alerts, and historical records stay completely intact.

---

## 5. Release Keystore Fingerprints (Before APK/AAB Release)
Generate SHA-1 and SHA-256 from your release keystore (never commit passwords or keystores to Git):
```bash
keytool -list -v -keystore /path/to/your-release.keystore -alias your-key-alias
```
Add both fingerprints in Firebase Console → Project Settings → Android App (`com.aistudio.tradesim.vxkqzp`), download the updated `google-services.json`, and place it in `app/google-services.json`.
