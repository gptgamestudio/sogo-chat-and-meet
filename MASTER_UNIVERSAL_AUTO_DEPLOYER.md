# MASTER UNIVERSAL AUTO DEPLOYER SYSTEM (v1.0)

Automated CI/CD, GitHub Release, Direct APK Distribution, and Store/Cloud Release Orchestration Blueprint.

---

## 1. End-to-End Release Pipeline

```
Code Changes & Repairs
  -> Local Verification (Tests + Build + Config Validation)
  -> Git Commit & Push (Main / Release Tag v*)
  -> GitHub Actions: Universal Verification Build
  -> GitHub Actions: Signed Release APK + Play AAB Assembly
  -> Real SHA-256 Checksum & app-update.json Metadata Generation
  -> GitHub Release Upload (latest + versioned v* tags)
  -> Google Play Console Deployment (Internal -> Closed -> Production)
  -> Approved Firebase Rules / Hosting Rollout
```

---

## 2. Hard Stop Gates (Zero Fake Releases)

Stop immediately and report `[BLOCKED]` whenever any prerequisite is missing:
- **Repository / SCM Gate:** Missing `.git` directory, unconfigured remote, or missing authentication (`gh` / GitHub token).
- **Firebase Rules / Backend Gate:** Any production Firebase rules deployment (`--only firestore:rules`) requires explicit human approval; Storage rules remain blocked until named-DB lookups match `firebase.json`; Cloud Functions remain blocked on Spark `$0/mo` plan.
- **Release Signing Gate:** Production release APK/AAB requires `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets (never commit `.jks` files).
- **Play Store Gate:** Play Console automated upload requires `PLAY_STORE_SERVICE_ACCOUNT_JSON` and initial Play Console app setup.
- **Update Metadata Gate:** Never publish a precomputed SHA-256 checksum or claim a release URL is live until CI builds the exact binary and computes `sha256sum` at release time.

---

## 3. Required GitHub Actions Secrets (Names Only)

Configure under **GitHub Repository -> Settings -> Secrets and variables -> Actions**:

| Secret Name | Purpose | Required For |
|---|---|---|
| `GOOGLE_SERVICES_JSON` | Firebase Android config (`com.sogo.chatandmeet`) | CI builds if config updates or ignored |
| `DEBUG_KEYSTORE_BASE64` | Base64 `debug.keystore` matching registered SHA-1 | Debug APK Google Sign-In |
| `RELEASE_KEYSTORE_BASE64` | Base64 upload keystore (`my-upload-key.jks`) | Signed Release APK & Play AAB |
| `STORE_PASSWORD` | Release keystore store password | Signed Release APK & Play AAB |
| `KEY_PASSWORD` | Release keystore `upload` alias password | Signed Release APK & Play AAB |
| `ADMOB_BANNER_UNIT_ID` | Optional override for `admob_banner_unit_id` | Custom Release AdMob Banner |
| `WEBRTC_TURN_URL` | TURN/TURNS relay URI(s) for WebRTC | NAT-traversal relay in Release |
| `WEBRTC_TURN_USERNAME` | TURN server username | Authenticated TURN relay |
| `WEBRTC_TURN_CREDENTIAL` | TURN server credential/password | Authenticated TURN relay |
| `PLAY_STORE_SERVICE_ACCOUNT_JSON` | Google Play Developer API JSON key (optional) | Automated Play Store track upload |

---

## 4. Firebase Safety Rules

- Always target explicit project & resource scope:
  `firebase deploy --only firestore:rules --project <PROJECT_ID>`
- Never execute bare `firebase deploy` when `storage.rules` or paid Functions are unverified or disabled.
- Keep `owner-admin-sync.mjs` strictly manual/operator-only using local `GOOGLE_APPLICATION_CREDENTIALS`.
