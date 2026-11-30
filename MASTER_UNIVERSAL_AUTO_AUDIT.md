# MASTER UNIVERSAL AUTO AUDIT SYSTEM (v1.0)

Standardized 18-phase read-only engineering audit protocol for Android, Web, Desktop, Games, AI, and Cloud applications.

---

## 1. Evidence & Truthfulness Standard

Every audit item must be backed by concrete source paths, line numbers, command output, or CI logs and classified strictly using one of these labels:

- `[VERIFIED]` — Confirmed directly via source inspection plus successful execution of tests, linters, or builds in this environment.
- `[PARTIALLY VERIFIED]` — Core implementation and partial automated checks pass, while specific environments, devices, or integrations could not run.
- `[CODE VERIFIED ONLY]` — Source code, rules, or manifests were inspected and appear sound, but runtime execution did not occur.
- `[NOT VERIFIED]` — Requires external console access, physical devices, or live credentials unavailable in the build environment.
- `[FAILED]` — Automated check, test, build, or validation failed during execution.
- `[NOT IMPLEMENTED]` — Expected capability or backend component does not exist in the repository.
- `[BLOCKED]` — Execution cannot proceed due to missing prerequisites (for example, missing `.git`, missing keystores, rate-limited remote downloads, or Spark billing limits).

**Hard Rules**
1. Complete the initial read-only audit before modifying any project files.
2. Never claim a feature works simply because a UI button, model, or stub exists.
3. Never expose API keys, OAuth secrets, signing passwords, or private tokens in audit reports.

---

## 2. 18-Phase Audit Checklist

### Phase 1 — Repository & Project Detection
- Inventory languages, frameworks, build tools (`Gradle`, `npm`, `Cargo`, `Python`, etc.), CI workflows, Firebase/cloud manifests, and version catalogs.
- Verify git state (`.git`), remote origin, and active branch if present.

### Phase 2 — Architecture & Entry Points
- Map application entry points (`Application`, `MainActivity`, routes, ViewModels, repositories, services, background workers).
- Verify clean separation of UI, state management, and data/service layers.

### Phase 3 — UI, Navigation & Accessibility
- Verify navigation stack or back-handling (`BackHandler` on custom destinations), responsive layouts, readable typography, touch target minimums (`>= 48dp`), `contentDescription`, and UI `testTag` coverage.
- Confirm zero dead-end buttons or unimplemented interactive stubs.

### Phase 4 — Authentication & Session Security
- Verify sign-in provider enforcement (e.g., Credential Manager + Google Sign-In, exact `default_web_client_id` match, provider claims validation, session nonces, and clean sign-out cleanup).
- Confirm legacy/unsupported provider sessions are gated cleanly.

### Phase 5 — Database Schema & Persistence
- Verify collection schemas, deterministic document IDs, data validation, offline/cache settings, and named-database targeting where applicable.
- Confirm no destructive schema migrations are triggered automatically.

### Phase 6 — Security Rules & Authorization
- Audit `firestore.rules`, `storage.rules`, or backend route middleware for least-privilege ownership checks, block enforcement, role/claim protections, and parity between proposed and canonical rule files.
- Check cross-service rules references (such as Cloud Storage lookups targeting `(default)` vs named Firestore databases).

### Phase 7 — Real-Time Messaging & Social Safety
- Audit friend requests, duplicate-request guards, blocking/unblocking, reporting (`content_reports` / `user_reports`), immutable message rules, and presence indicators.

### Phase 8 — Real-Time Media, WebRTC & Notifications
- Verify STUN/TURN configuration loading (`BuildConfig` / environment injection without hardcoded credentials), graceful STUN fallback, ICE/SDP signaling rules, camera/mic runtime permission handling, resource release on call end, and FCM incoming push dispatch architecture.

### Phase 9 — Dependency Hygiene & Supply Chain
- Identify unused dependencies bloating binary size (`Room`, `Retrofit`, `Moshi`, `OkHttp`, etc. when unused).
- Audit lockfiles (`package-lock.json`, `libs.versions.toml`) and deprecated/vulnerable dependencies.

### Phase 10 — Environment Variables, Secrets & Keystores
- Inspect `.env.example`, `.gitignore`, `Secrets Gradle Plugin`, and CI secret references.
- Confirm zero plaintext credentials or upload keystores are tracked in the repository.

### Phase 11 — Android Manifest, Permissions & Play Policy
- Verify `applicationId`, `namespace`, `minSdk`/`targetSdk`/`compileSdk`, least-privilege permissions, photo picker usage (no broad media permissions), `allowBackup`, exported component flags, and manifest merger warnings.

### Phase 12 — Monetization & Compliance
- Audit AdMob / billing integrations: test unit IDs in debug builds, production IDs in release builds, `app-ads.txt` alignment, and non-blocking ad placement (never blocking auth, onboarding, or safety actions).

### Phase 13 — Admin Tools & Billing Plan Constraints
- Verify privileged admin separation (e.g., server-only `firebase-admin` scripts vs mobile client), custom claims checks, and billing-tier guardrails (such as staying within Firebase Spark `$0/month` limits unless upgraded explicitly).

### Phase 14 — Automated Test Suite Audit
- Inventory all unit, Robolectric, rules-emulator, and instrumented tests.
- Execute tests with real outputs and inspect XML/console reports (`passed`, `failed`, `skipped`).
- Detect Robolectric SDK version traps (e.g., offline rate-limiting on uncached API levels) and `failFast` masking.

### Phase 15 — Build, ProGuard/R8 & Binary Verification
- Run full compilation (`compile_applet` / `assembleDebug` / release checks when keystores exist).
- Inspect APK/AAB outputs, package names, and real SHA-256 checksums.

### Phase 16 — CI/CD & Workflow Audit
- Audit `.github/workflows/*.yml`: verify exact Gradle invocations, test coverage breadth (no silently excluded passing suites), keystore handling, SHA-1 warnings, secret injection, and absence of unsafe production deploys.

### Phase 17 — Distribution & Update Metadata
- Audit release hosting (GitHub Releases, `app-update.json`, Google Play tracks) and confirm metadata checksums/URLs match actual built artifacts.

### Phase 18 — External & Physical Device Blockers
- Separate code-level readiness from checks that strictly require live cloud consoles, release signing keys, Firebase emulators, or physical two-device verification.
