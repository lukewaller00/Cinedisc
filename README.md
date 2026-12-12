<div align="center">

<img src="docs/assets/logo.png" alt="CollectorApp Logo" width="120" />

# CollectorApp

**A modern Android library manager for physical DVD, Blu-ray, and 4K UHD movie & TV collections.**

[![Latest Release](https://img.shields.io/github/v/release/lukewaller00/CollectorApp?style=for-the-badge&color=3949AB)](https://github.com/lukewaller00/CollectorApp/releases/latest)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Keyless Release](https://img.shields.io/badge/Release%20APK-Keyless%20%26%20Encrypted-FFB870?style=for-the-badge)

[Download APK](https://github.com/lukewaller00/CollectorApp/releases/latest) · [Features](#-features) · [Tech Stack](#-tech-stack) · [API Keys Setup](#-api-keys-setup) · [Cloud & Backups](#-cloud-sync--local-backups) · [Build from Source](#-building--testing)

<br />

<img src="docs/assets/banner.png" alt="CollectorApp Banner" width="100%" />

</div>

---

## 📦 Download & Quick Start

Pre-built signed release APKs are published on the [**Releases**](https://github.com/lukewaller00/CollectorApp/releases/latest) page. Release builds are **completely keyless** — no personal API keys are ever bundled into the APK.

1. Download **`CollectorApp-v1.0.0.apk`** from [**Releases**](https://github.com/lukewaller00/CollectorApp/releases/latest) and install it on Android 8.0+.
2. Open **Settings → API Keys** and paste your free **TMDB** key (plus optional **OMDb** and **eBay Developer** keys).
3. Tap **Scan** to scan a disc barcode or **Add title** to search TMDB and start cataloguing your shelves.

---

## ✨ Features

### 📚 Library, Wishlist & Custom Shelves
- **Three Library Layouts:** Switch effortlessly between **Poster Grid**, **Compact List**, and **Shelves / Custom Tag Groups** views.
- **Detailed Physical Copy Tracking:** Record multiple copies and editions per title across **4K UHD**, **Blu-ray**, **3D Blu-ray**, **DVD**, **Digital Code**, and **Other**, along with edition labels (*SteelBook*, *Criterion Collection*, *Collector's Edition*, *Director's Cut*, etc.), disc count, region (`Free`, `A`, `B`, `C`, `1`, `2`, `4`), condition (*Mint* to *Poor*), purchase price & date, shelf location, `#custom-tags`, and personal notes.
- **Deep Filtering & Sorting:** Search across titles, original titles, directors, genres, editions, shelves, tags, and notes. Filter by media type, format, genres (**Any / All**), custom tags (**Any / All**), director/creator, minimum IMDb/TMDB rating, Rotten Tomatoes score, age certification, shelf (including *Unshelved*), and decade — sorted 8 ways (*Title*, *Release Year*, *Recently Added*, *IMDb*, *TMDB*, *Director*, *Shelf*).
- **Wishlist Management:** Track wanted releases separately and convert them into owned library copies in one tap with **"I bought it"**.

### 📺 TV Series & Season Tracking
- **Per-Copy Season Coverage:** Log individual seasons, multi-season box sets, or **Complete Series** editions for every physical TV copy.
- **Owned vs. Missing Indicators:** Every TV series page highlights which seasons you already own and lets you quick-add missing seasons straight from the season list.

### 📷 Smart Barcode Scanner
- **Live CameraX + ML Kit Scanning:** Instantly reads **UPC-A**, **UPC-E**, **EAN-13**, and **EAN-8** barcodes with built-in torch toggle and manual barcode entry.
- **Duplicate & Wishlist Detection:** Immediately alerts you if the scanned barcode (or another edition of the same title) is already in your library or wishlist.
- **Automatic Title & Edition Parsing:** Resolves unknown barcodes via **UPCitemdb + TMDB**, cleans noisy retail listings (`TitleCleaner`), and pre-fills format, edition, region, and TV seasons — plus shows a live second-hand eBay price banner right inside the scan sheet.

### 🎬 Rich Title & Cast/Crew Pages
- **Full Metadata & Ratings:** High-resolution posters & backdrops, synopses, runtimes, UK/US certifications, and scores from **TMDB**, **IMDb**, **Rotten Tomatoes**, and **Metacritic** (via OMDb).
- **Interactive Filmographies:** Tap any actor, director, creator, writer, composer, or crew member to view their biography and full filmography — with badges highlighting titles you already own.
- **Quick External Links:** Jump straight to **IMDb**, **TMDB**, or **eBay Sold Listings** from any title page.

### 💰 Second-Hand Valuation & Price History
- **Live eBay Browse API Estimates:** Fetch second-hand market valuations across **UK (£)**, **US ($)**, **Germany (€)**, **Australia (A$)**, **Canada (C$)**, and **France (€)** marketplaces using GTIN-first matching with keyword fallbacks and outlier trimming.
- **Interactive Value Charts:** Track individual copy value and whole-collection valuation over time with carry-forward history charts, purchase-price reference lines, and **History** / **vs. Paid** trend badges.
- **Manual Valuations & Auto-Tracking:** Log manual price snapshots anytime or enable optional weekly background price refreshes via WorkManager.

### 📊 Collection Stats & Insights
- **At-a-Glance Dashboard:** View owned copies, unique titles, Movies vs. TV split, wishlist count, total spend, total movie runtime, and estimated second-hand collection value.
- **Breakdowns & Leaderboards:** Explore your **Most Valuable Items**, format distribution, top genres, top directors/creators, and titles by decade.

### ☁️ Offline Device Backups & Google Drive Sync
- **One-Tap Device Backups:** Save timestamped JSON snapshots directly to `Downloads/CollectorApp/` (no storage permissions needed on Android 10+).
- **Linked Auto-Backup File:** Link any local or cloud-provider SAF file so edits automatically update your offline backup in the background.
- **Portable JSON Export / Import:** Non-destructive, last-writer-wins merge across devices with full support for items, cached metadata, shelves, tags, and price history.
- **Google Drive Sync (`appDataFolder`):** Optional private, app-scoped two-way sync using tombstone deletes so removals propagate cleanly across devices.

### 🔒 Privacy, Security & Material You
- **Keyless Release APKs:** Release builds never embed personal API keys (`BuildConfig` key fields are locked to `""` in release).
- **On-Device Encryption:** User-entered API keys are encrypted at rest using **AES-256-GCM via Android Keystore** and are never written to JSON backups or Google Drive sync.
- **Hardened Transport & Storage:** HTTPS-only (`cleartextTrafficPermitted="false"`), Android Auto Backup & device-transfer disabled (`allowBackup="false"`), bounded backup import reads, and validated external URLs.
- **Material 3 (Material You):** Dynamic wallpaper theming on Android 12+, Light / Dark / System modes, and 6 selectable display currencies (`£`, `$`, `€`, `¥`, `A$`, `C$`).

---

## 🛠 Tech Stack

| Layer | Libraries & Services |
| :--- | :--- |
| **UI & Navigation** | Kotlin 2.1 · Jetpack Compose · Material 3 · Navigation Compose · Coil |
| **Architecture & DI** | MVVM · Hilt · Kotlin Coroutines & Flow · WorkManager |
| **Local Storage & Security** | Room (SQLite, schema v4) · Preferences DataStore · Android Keystore (AES-256-GCM) |
| **Networking & APIs** | Retrofit · OkHttp · kotlinx.serialization · TMDB · OMDb · UPCitemdb · eBay Browse API |
| **Scanning & Sync** | CameraX · ML Kit Barcode Scanning · Google Identity AuthorizationClient · Drive REST v3 |

---

## 🔑 API Keys Setup

All metadata and pricing integrations use free developer keys that you enter directly in **Settings**:

| Service | Purpose | Where to Get a Key |
| :--- | :--- | :--- |
| **TMDB** *(required for search & metadata)* | Movie/TV details, posters, backdrops, seasons, cast & crew | [themoviedb.org](https://www.themoviedb.org/) → **Settings → API** (v3 key or v4 Read Access Token) |
| **OMDb** *(optional)* | IMDb, Rotten Tomatoes, and Metacritic ratings | [omdbapi.com/apikey.aspx](https://www.omdbapi.com/apikey.aspx) (1,000 free requests/day) |
| **eBay Developer** *(optional)* | Second-hand market estimates & price history graphs | [developer.ebay.com](https://developer.ebay.com/) → **Application Keys → Production** (App ID & Cert ID) |

> **Note on Release vs. Debug Builds:** Release builds (`assembleRelease`) **always** ship without bundled keys. For local debug development only, you can optionally place keys in `local.properties` (gitignored) or pass `-PstripApiKeys=true` for a keyless debug build.

---

## ☁️ Cloud Sync & Local Backups

- **Local Device Backups** work out of the box with no account or cloud setup required (via **Settings → Device Backup**).
- **Google Drive Sync** stores `collection.json` in your Drive's private `appDataFolder`.

<details>
<summary><strong>Optional: Enabling Google Drive Sync in Your Own Build</strong></summary>

1. Open [Google Cloud Console](https://console.cloud.google.com/) and create (or select) a project.
2. Enable the **Google Drive API**.
3. Configure the **OAuth consent screen** (External/Testing with your Google account as a test user) and add the scope `https://www.googleapis.com/auth/drive.appdata`.
4. Go to **Credentials → Create Credentials → OAuth client ID**:
   - Application type: **Android**
   - Package name: `com.collector.app`
   - SHA-1 certificate fingerprint: run `./gradlew signingReport` (or `keytool -list -v -keystore <your-keystore>`) and register your debug/release SHA-1.

</details>

---

## 🧑‍💻 Building & Testing

Set `JAVA_HOME` to Android Studio's JBR (or JDK 17+) and ensure `local.properties` points to your Android SDK (`sdk.dir=...`):

```powershell
# Run unit tests (debug & release)
.\gradlew.bat testDebugUnitTest testReleaseUnitTest --no-daemon

# Build debug APK
.\gradlew.bat assembleDebug --no-daemon

# Build signed keyless release APK
# Requires RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS,
# and RELEASE_KEY_PASSWORD in local.properties or environment variables.
.\gradlew.bat assembleRelease --no-daemon
```

- Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
- Signed keyless release APK output: `app/build/outputs/apk/release/app-release.apk`
