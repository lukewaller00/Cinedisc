# CollectorApp

An Android (Kotlin + Jetpack Compose + Material 3) app for cataloguing and curating a physical **DVD / Blu-ray / 4K UHD** collection, including **movies and TV series / season box sets**.

## Features

- **Material 3 (Material You):** Dynamic colour on Android 12+, light/dark/system themes.
- **Library & Wishlist:** Poster grid and list views, search, filters (Movies/TV, format, genre), sorting, multi-copy/edition support, and one-tap *"Bought"* conversion from Wishlist to Library.
- **TV Series & Season Tracking:** Record individual seasons, multi-season packs, or Complete Series box sets per copy, with owned/missing season indicators on every series page.
- **Barcode Scanner (CameraX + ML Kit):** Scan UPC/EAN barcodes (or type them manually) to check if you already own a disc or have it on your wishlist, identify unknown releases via UPCitemdb + TMDB, and pre-fill format/edition/region/seasons.
- **Rich Title & Person Pages:** Metadata, posters, backdrops, cast/crew filmographies (highlighting titles you own), and ratings from **IMDb, Rotten Tomatoes, Metacritic** (via OMDb) and **TMDB**.
- **Cloud Sync & Local Device Backups:** Two-way timestamped sync with **Google Drive (`appDataFolder`)**, one-tap backups to `Downloads/CollectorApp/`, an optional linked local backup file for automatic offline backups, and portable JSON export/import via Android's system file picker (API keys are never exported).
- **Collection Stats:** Breakdown by format, media type, genre, directors/creators, decade, spend, and movie runtime.

---

## API Keys & Security

The app requires free API keys for movie/TV metadata and IMDb/critic ratings:

1. **TMDB API Key** (free): create an account at [themoviedb.org](https://www.themoviedb.org/) → **Settings → API** (either v3 API key or v4 Read Access Token works).
2. **OMDb API Key** (free, 1,000 requests/day): request a key at [omdbapi.com/apikey.aspx](https://www.omdbapi.com/apikey.aspx) for IMDb, Rotten Tomatoes, and Metacritic ratings.
3. **eBay Developer Keys (optional, for second-hand pricing & price history):** create a Production keyset at [developer.ebay.com](https://developer.ebay.com/) and copy the **App ID (Client ID)** and **Cert ID (Client Secret)**.

### Keyless Release Builds
- **Release APKs (`assembleRelease`) NEVER bundle API keys**, even if keys exist in `local.properties` or environment variables.
- Install the release APK and enter your keys in **Settings → API Keys** / **eBay Second-Hand Pricing**.
- User-entered keys are encrypted on-device with **AES-256-GCM via Android Keystore**, excluded from Android cloud/ADB backups (`allowBackup="false"`), and omitted from Google Drive sync and local JSON backups.
- For local **debug** development only, you can optionally place `TMDB_API_KEY`, `OMDB_API_KEY`, `EBAY_CLIENT_ID`, and `EBAY_CLIENT_SECRET` in `local.properties` (never committed to git), or pass `-PstripApiKeys=true` for a keyless debug build.

---

## Google Drive Sync Setup

Google Drive sync stores `collection.json` in your Drive's private, app-scoped `appDataFolder`. To enable Google Sign-In & Drive authorization in your own build:

1. Open [Google Cloud Console](https://console.cloud.google.com/) and create (or select) a project.
2. Enable the **Google Drive API**.
3. Configure the **OAuth consent screen** (External/Testing with your Google account as a test user) and add scope `https://www.googleapis.com/auth/drive.appdata`.
4. Go to **Credentials → Create Credentials → OAuth client ID**:
   - Application type: **Android**
   - Package name: `com.collector.app`
   - SHA-1 certificate fingerprint: run `./gradlew signingReport` (or `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android`) and paste the debug/release SHA-1.

---

## Building & Testing

Set `JAVA_HOME` to Android Studio's JBR (or JDK 17+) and ensure `local.properties` points to your Android SDK (`sdk.dir=...`):

```powershell
# Run unit tests
.\gradlew.bat testDebugUnitTest --no-daemon

# Build debug APK
.\gradlew.bat assembleDebug --no-daemon

# Build signed keyless release APK (requires RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD,
# RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD in local.properties or environment variables)
.\gradlew.bat assembleRelease --no-daemon
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk` and the release APK at `app/build/outputs/apk/release/app-release.apk`.
