<div align="center">

<img src="app/src/main/res/drawable/ic_sogo_launcher.png" alt="SOGO CHAT AND MEET App Icon" width="110" />

# SOGO CHAT AND MEET

**Global 18+ Social Connection Platform — Stories, Community Groups, Worldwide Discovery, Free WebRTC Voice/Video Calls, AI Translation &amp; Private Chat**

*Dark Obsidian &amp; Gold • Warm Daylight • Android 7.0+ (API 24+)*

[![Download APK](https://img.shields.io/badge/Download-SOGO--CHAT--AND--MEET.apk-2EE59D?style=for-the-badge&logo=android&logoColor=0F0E11)](../../releases/latest/download/SOGO-CHAT-AND-MEET.apk)
[![All Releases](https://img.shields.io/badge/GitHub-Releases-D4AF37?style=for-the-badge&logo=github&logoColor=0F0E11)](../../releases)
[![Official Site](https://img.shields.io/badge/Website-GitHub%20Pages-6D1226?style=for-the-badge&logo=googlechrome&logoColor=D4AF37)](https://gptgamestudio.github.io/sogo-chat-and-meet/)

[![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-6D1226?style=for-the-badge&logo=android&logoColor=D4AF37)](https://developer.android.com)
[![Age Rating](https://img.shields.io/badge/Community-18%2B%20Adults%20Only-17151B?style=for-the-badge&labelColor=D4AF37)](https://gptgamestudio.github.io/sogo-chat-and-meet/terms.html)
[![Privacy Policy](https://img.shields.io/badge/Policy-Privacy%20%26%20Safety-6D1226?style=for-the-badge&logo=googledocs&logoColor=white)](https://gptgamestudio.github.io/sogo-chat-and-meet/privacy-policy.html)

<br />

<img src="docs/images/sogo-hero-showcase.jpg" alt="SOGO CHAT AND MEET App Showcase" width="100%" />

</div>

---

## Official Hosting, APK Download &amp; Policies

- **Official Website (GitHub Pages):** [https://gptgamestudio.github.io/sogo-chat-and-meet/](https://gptgamestudio.github.io/sogo-chat-and-meet/)
- **Direct APK Link (Latest Release):** [`SOGO-CHAT-AND-MEET.apk`](https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk)
- **Update Manifest (`app-update.json`):** [GitHub Releases `app-update.json`](https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/app-update.json) | [GitHub Pages Mirror](https://gptgamestudio.github.io/sogo-chat-and-meet/app-update.json)
- **Privacy Policy:** [https://gptgamestudio.github.io/sogo-chat-and-meet/privacy-policy.html](https://gptgamestudio.github.io/sogo-chat-and-meet/privacy-policy.html)
- **Terms &amp; Safety Policy:** [https://gptgamestudio.github.io/sogo-chat-and-meet/terms.html](https://gptgamestudio.github.io/sogo-chat-and-meet/terms.html)
- **AdMob `app-ads.txt`:** [https://gptgamestudio.github.io/sogo-chat-and-meet/app-ads.txt](https://gptgamestudio.github.io/sogo-chat-and-meet/app-ads.txt) (`pub-9786472984542330`)

> **Automated GitHub Releases &amp; Pages Deployment:** On pushes to `main` or `v*` tags, `.github/workflows/publish-apk.yml` builds `SOGO-CHAT-AND-MEET.apk`, generates SHA-256 metadata in `app-update.json`, and publishes to `releases/latest`. `.github/workflows/deploy-pages.yml` automatically publishes the landing site, Privacy Policy, Terms, `app-ads.txt`, sitemap, and live `app-update.json` to GitHub Pages.

---

## Global Platform Features (v2.0.0)

- **Global Home Dashboard:** Online Friends bar, 24-hour Stories strip, Recommended Friends, Recent Conversations, Community Feed, and Notifications Center.
- **Worldwide Discovery:** Filter online, active, and new members globally by country, spoken language, interests, age range, and search query.
- **Friends &amp; Community:** Friend requests, followers/following, favorite friends, rich posts (text, photos, reactions, replies, reposts), and Community Groups.
- **Enhanced Real-Time Messaging:** Message requests, conversation search, message replies, emoji reactions, typing indicators, read receipts, unread counts, and optional AI message translation.
- **WebRTC Voice &amp; Video Calls:** Free 1-on-1 real-time calling with live call controls and incoming call signaling.
- **Complete Profiles &amp; Safety:** Profile &amp; cover photos, about me, interests, spoken languages, country, light/dark themes, privacy controls, block/report tools, and full account deletion.
- **Live Production Google AdMob Ads:** Verified publisher configuration (`ca-app-pub-9786472984542330~4017093946`) across banner, primary/secondary interstitials, and rewarded units with zero test IDs.

---

## App Photos &amp; Screen Previews

<div align="center">

| Global Discovery &amp; Feed | Private One-on-One Chat |
| :---: | :---: |
| <img src="docs/images/sogo-discovery-dashboard.jpg" alt="SOGO CHAT AND MEET Discovery Dashboard" width="340" /> | <img src="docs/images/sogo-private-chat.jpg" alt="SOGO CHAT AND MEET Private Chat" width="340" /> |

</div>

---

## Security &amp; Repository Operations

- **Firebase Rules Verification:** `npm run test:rules` (Firestore &amp; Storage rules tests)
- **Android Unit Tests:** `gradle :app:testDebugUnitTest -PexcludeEmulatorTests=true --no-daemon --console=plain`
- **Admin Security Tests:** `node --test admin-tools/owner-security.test.js`
- **Firestore Production Rules Deploy (Spark-safe):** `firebase deploy --only firestore:rules --project gen-lang-client-0431487205`

---

<div align="center">

**Package ID:** `com.sogo.chatandmeet` • **Minimum Android:** 7.0 (API 24) • **18+ Community Standards Enforced** • **Support:** `gptgamestudioph@gmail.com`

</div>
