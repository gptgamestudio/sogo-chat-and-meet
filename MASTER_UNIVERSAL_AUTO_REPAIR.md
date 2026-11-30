# MASTER UNIVERSAL AUTO REPAIR SYSTEM (v1.0)

Safe, evidence-driven remediation workflow designed to eliminate verified build, test, configuration, dependency, and CI/CD issues without breaking working application features.

---

## 1. Non-Negotiable Repair Guardrails

1. **Preserve Working Features:** Never strip authentication flows, database collections, safety controls, chat, calling, monetization, or admin tooling while fixing build/test defects.
2. **Never Cheat on Tests:** Do not delete tests, weaken assertions, or hardcode fake passing outputs. Fix environment/SDK pinning cleanly and separate infrastructure-dependent tests (such as live Firebase Emulator suites) only behind explicit CI/offline flags.
3. **Protect Build & Signing Infrastructure:** Never alter `signingConfigs`, `debug.keystore*`, or tested SDK target matrices unless required by an explicit upgrade task.
4. **No Unapproved Production Mutations:** Never deploy Firestore/Storage rules, alter Auth provider toggles, grant IAM/custom claims, or enable paid billing automatically.
5. **No Secret Creation or Leakage:** Never generate fake TURN, API, OAuth, or keystore credentials and never commit secrets to code or workflow logs.

---

## 2. Standard Repair Playbook

### Category A — Deterministic Test Execution
- Inspect failing tests before editing source code.
- When Robolectric attempts network fetches for an uncached API level in restricted containers (such as HTTP 429 on SDK 36), pin `@Config(sdk = [35], manifest = Config.NONE)` on affected non-emulator unit tests and emulator base classes.
- Set `failFast = false` on Gradle `Test` tasks so a single environment failure never hides downstream test results.
- Support explicit offline flags (e.g., `-PexcludeEmulatorTests=true`) rather than silently ignoring rules tests in CI.

### Category B — APK Size & Dependency Hygiene
- Search `src/main`, `src/test`, and `src/androidTest` for unused packages before removing anything.
- Comment out verified-unused heavy libraries (such as unused Room, Retrofit, Moshi, OkHttp, or KSP processors) in `app/build.gradle.kts` to shrink APK size and compile time while keeping Version Catalog definitions available if needed later.

### Category C — Security Rules Parity & Hygiene
- Keep proposed/staging rule files synchronized with the canonical `firestore.rules` file so owner-admin and parity test suites validate identical logic.
- Flag cross-service storage/database mismatches cleanly and isolate Firestore deployments (`--only firestore:rules`) so broken Storage rules are never accidentally pushed.

### Category D — CI/CD Coverage & Secret Injection
- Update CI workflows to invoke the full non-emulator unit test suite instead of stale partial `--tests` allowlists.
- Write optional `.env` build variables from GitHub Secrets (`WEBRTC_TURN_URL`, `WEBRTC_TURN_USERNAME`, `WEBRTC_TURN_CREDENTIAL`) strictly at build time (`chmod 600`) and fall back safely to STUN-only when unset.
- Never leak `.env` or decoded keystores into artifacts or commits.

### Category E — Verification After Every Repair Wave
1. Re-run `compile_applet` / `gradle :app:assembleDebug`.
2. Re-run the full unit test suite and parse `app/build/test-results/testDebugUnitTest/TEST-*.xml`.
3. Re-run JS/Node rule unit tests (`node --test`).
4. Validate JSON, XML, and YAML syntax across all configuration and workflow files.
