# Security Summary

**Reviewed Files**: 86 repository files (Kotlin sources, Android manifests, Gradle configs, Firestore/Storage rules, Admin tools, unit/Robolectric tests, and GitHub Actions workflows)
**Issues Resolved**: 6

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Rules Parity Drift | `firestore.owner-admin.proposed.rules` | 1 | Proposed rules copy had drifted behind `firestore.rules` (missing `relationshipStatus`, `/fcm_tokens/{tokenId}`, and callee `DECLINED`/`ENDED` call session rules). | Medium | Fixed | Synchronized `firestore.owner-admin.proposed.rules` identically with canonical `firestore.rules` without modifying production Firebase rules. |
| CI & Test Coverage Blind Spots | `app/build.gradle.kts`, `.github/workflows/ci.yml`, `.github/workflows/publish-apk.yml` | 75, 164, 186 | `failFast = true` aborted downstream suites on first failure, Robolectric SDK-36 fetches hit rate limits, and CI `--tests` filters skipped Call/ICE/FCM/Social/Owner tests. | Medium | Fixed | Pinned `@Config(sdk = [35])` on auth/emulator tests, set `failFast = false`, added explicit `-PexcludeEmulatorTests=true` support, and updated workflows to run all 26 non-emulator test suites (134 tests). |
| Unused Binary Libraries & CI TURN Wiring | `app/build.gradle.kts`, `.github/workflows/publish-apk.yml` | 115–157, 188 | Unused Room/Retrofit/Moshi/OkHttp libraries increased APK size, and release workflow lacked optional `.env` injection for `WEBRTC_TURN_*` secrets. | Low | Fixed | Commented out verified-unused dependencies in `app/build.gradle.kts` and added build-time `.env` generation for TURN secrets with STUN-only fallback. |
| Profile & Cover Crop Bounds / Payload Limit | `PhotoCropMath.kt`, `ProfilePhotoHelper.kt`, `MovablePhotoEditor.kt` | 48, 118, 1 | Interactive photo pan/zoom could exceed source pixel boundaries or generate Data URIs exceeding Firestore's `65,000`-char `photoUrl`/`coverPhotoUrl` rules cap. | Low | Fixed | Clamped zoom `[1f..4f]` and pan offsets against image dimensions, preserved EXIF orientation cleanly, and compressed cropped bitmaps below `60,000` chars only on explicit Save. |
| Activity Photo Cut-Off, Quality Crush & Preview Mismatch | `PostCreationSheet.kt`, `ActivityFeed.kt`, `ProfilePhotoHelper.kt`, `PhotoCropMath.kt`, `MovablePhotoEditor.kt` | 113, 588, 136, 29, 219 | Activity uploads bypassed the movable editor (`cropAspect = null`), forced `320px` + `RGB_565` downscaling, and clipped `170dp`/`210dp` `ContentScale.Crop` boxes inconsistently. | Medium | Fixed | Added `PhotoCropAspect.ACTIVITY_POST` (`fitWholeByDefault = true`, `1080px` ceiling, `ARGB_8888`, progressive clarity encoder under `60,000` chars, session bitmap reuse), aspect-matched `ContentScale.Fit` previews/cards, and full-screen pinch-zoom viewer. |
| Chat Text Contrast & Inset / Light-Mode UI Defects | `MessageAppearanceSettings.kt`, `ProfileAndChatScreen.kt`, `OwnProfileTab.kt`, `MemberProfileSetupScreen.kt` | 65, 117 | Custom chat message text colors (e.g., Yellow/White on Light Ivory or Black on dark Burgundy) risked invisible bubbles, while double navigation insets and hardcoded dark-only colors clipped or hid UI in Light mode. | Low | Fixed | Enforced WCAG `>= 4.5:1` bubble/text contrast adaptation, replaced double `navigationBars` insets with `consumeWindowInsets(innerPadding)`, enabled multi-line chat input, and converted screens to `LocalSogoPalette`. |
| Cloud Storage Named-DB Lookup Mismatch | `storage.rules` | 51–74 | Storage rules check `(default)` instead of named Firestore database `ai-studio-android-sogochat-d6957863-dbb1-4924-8f85-bce544f69089`. | High (if Storage enabled) | Needs Follow-Up | Android app currently stores compact data URIs in Firestore without Firebase Storage SDK; keep Storage excluded from deployments (`--only firestore:rules`) until updated and tested for named DB. |
| Background Call FCM Server Dispatch | `SogoRepository.kt`, `SogoCallMessagingService.kt` | — | Android client saves FCM tokens and handles incoming call pushes, but no server trigger dispatches FCM notifications while app is killed. | Medium | Needs Follow-Up | Firebase Cloud Functions require Blaze billing while project enforces Spark (`$0/mo`); requires explicit billing/backend approval to enable server push triggers. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Google-Only Authentication | `firestore.rules`, `AuthComponents.kt`, `FirebaseAuthListener.kt` | Client signs in exclusively through Jetpack `CredentialManager` with Google Sign-In; non-Google sessions are routed to recovery sign-out, and Firestore rules verify `sign_in_provider == 'google.com'` on every read/write. |
| Owner Admin Isolation | `firestore.rules`, `admin-tools/owner-admin-sync.mjs`, `OwnerAdminScreen.kt` | Owner read access requires Google sign-in, exact verified owner email (`gptgamestudioph@gmail.com`), and server-assigned `owner: true` + `admin: true` custom claims; client SDK writes to `admin_*` collections are denied. |
| Private Messaging, Blocks & Call Sessions | `firestore.rules`, `SogoRepository.kt`, `WebRtcCallController.kt` | Blocked pairs cannot read or modify conversations, friend requests, or call sessions; ICE candidates cannot be added after calls transition to `DECLINED` or `ENDED`. |
| Photo Crop & Chat Contrast Safety | `PhotoCropMath.kt`, `ProfilePhotoHelper.kt`, `MessageAppearanceSettings.kt` | Crop rectangles are bounded inside source pixels with zero stretching, Data URIs remain `<= 60,000` chars with EXIF correction, and custom chat bubble text preserves `>= 4.5:1` WCAG contrast in Dark and Light themes. |
| Credential & Secret Boundaries | `.env.example`, `.gitignore`, `IceServerConfig.kt` | No live API keys, OAuth secrets, release keystores, or TURN credentials are committed to source code; placeholder values fall back safely to Google STUN servers, and `IceServerConfig` redacts credentials from summaries. |
| Play Policy & Ad Safety | `AdMobManager.kt`, `ProfilePhotoHelper.kt`, `AndroidManifest.xml` | Media selection uses zero-permission Android Photo Picker (`PickVisualMedia`); all builds resolve configured live AdMob unit IDs (`ca-app-pub-9786472984542330/...`) with warmup/cooldown guards and never block auth or safety flows. |

---

## PoC Verification

### 1. Rules Parity Drift in Proposed Firestore Rules
#### Summary
| Field | Value |
|---|---|
| Issue Type | Inconsistent Staging Security Rules Coverage |
| Impact | Medium |
| Affected File | `firestore.owner-admin.proposed.rules:1` |
| Test Scenario | Callee declines an incoming `RINGING` call (`status = "DECLINED"`) or signed-in owner updates `users/{uid}/fcm_tokens/{tokenId}` or `relationshipStatus`. |

#### How It Was Fixed
Synchronized `firestore.owner-admin.proposed.rules` to match the canonical `firestore.rules` definitions for `fcm_tokens`, `relationshipStatus`, `call_sessions` transitions, and `activities` reaction updates.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | A member updates `/users/{uid}/fcm_tokens/{tokenId}` or `/call_sessions/{callId}` (`DECLINED`). | Request hits matching rules in `firestore.rules` and `firestore.owner-admin.proposed.rules`. |
| 2 | Rules verify `isSignedIn()` (Google provider), deterministic ID format, field allowlists, and `request.auth.uid == existing().calleeId`. | Rule predicate validates caller/callee ownership and schema bounds. |
| 3 | Final result (`diff -u firestore.rules firestore.owner-admin.proposed.rules` returns empty diff). | **Handled Safely** |

#### Conclusion
**Fix Verified** — Staging and canonical Firestore rules now enforce identical field, ownership, block, and Google-provider protections with zero drift.

---

### 2. Incomplete Unit Test Coverage & Masked Failures in Gradle / CI
#### Summary
| Field | Value |
|---|---|
| Issue Type | Masked Test Execution & Missing Security/Call Suites in CI |
| Impact | Medium |
| Affected File | `app/build.gradle.kts:75`, `.github/workflows/ci.yml:164`, `AuthComponentsTest.kt:46` |
| Test Scenario | Running `gradle :app:testDebugUnitTest -PexcludeEmulatorTests=true :app:assembleDebug` without external Robolectric SDK-36 Maven downloads. |

#### How It Was Fixed
Set `failFast = false`, pinned `@Config(sdk = [35], manifest = Config.NONE)` on auth and emulator Robolectric test classes, added explicit `-PexcludeEmulatorTests=true` scoping, and removed the narrow `--tests` filter in CI workflows.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Gradle executes `:app:testDebugUnitTest -PexcludeEmulatorTests=true --no-daemon --console=plain`. | All 26 non-emulator unit and Robolectric suites are executed. |
| 2 | `AuthComponentsTest`, `FirebaseAuthListenerTest`, `CallReliabilityTest`, `IceServerConfigTest`, `IncomingCallNotificationTest`, `OwnerAdminTest`, `GoogleSessionGuardTest`, `SocialProfileAndConnectionsTest`, `PhotoCropMathTest`, `ActivityPhotoPipelineTest`, `MovablePhotoEditorActivityTest`, and `MessageAppearanceTest` initialize cleanly on cached SDK 35. | Zero network `429` aborts and zero silent skips. |
| 3 | Final XML report check across `app/build/test-results/testDebugUnitTest/TEST-*.xml` plus `npm run test:rules` and `admin-tools/owner-security.test.js`. | **134/134 Android Tests, 40/40 Firestore Rules, 25/25 Storage Rules, and 4/4 Owner Tests Passed (0 Failed, 0 Skipped)** |

#### Conclusion
**Fix Verified** — All non-emulator Android unit/Robolectric suites, Firebase emulator rules suites, and Owner Admin security tests pass deterministically.

---

### 3. Build-Time WebRTC TURN Secret Injection Without Hardcoding
#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Build-Time Environment Wiring for Optional TURN Credentials |
| Impact | Low |
| Affected File | `.github/workflows/publish-apk.yml:188`, `IceServerConfig.kt:34` |
| Test Scenario | Building with unset/placeholder `WEBRTC_TURN_*` secrets vs. valid TURN environment variables. |

#### How It Was Fixed
Updated release and universal workflows to generate a mode-`600` `.env` file at build time only when all three `WEBRTC_TURN_*` secrets are non-empty, leaving `.env` absent otherwise so `IceServerConfig` gracefully falls back to Google STUN servers without failing builds or logging credentials.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `IceServerConfig.resolveFromBuildConfig(context)` reads `BuildConfig.WEBRTC_TURN_*` at runtime (`IceServerConfig.kt:35-37`). | Placeholder `*_DEFAULT_VALUE` strings from `.env.example` or empty values are filtered by `isPlaceholderOrBlank()`. |
| 2 | `IceServerConfigTest` validates empty, partial, and valid comma-separated `turn:`/`turns:` inputs. | Missing password/malformed URI falls back to STUN; valid TURN URLs redact credentials in `redactedSummary`. |
| 3 | `compile_applet` and `gradle :app:assembleDebug` compile cleanly without real TURN secrets present. | **Handled Safely** |

#### Conclusion
**Fix Verified** — Builds succeed with zero hardcoded credentials and switch cleanly between STUN fallback and authenticated TURN relay.
