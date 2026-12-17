# Adaptive Dua

**Adaptive Dua** is a native Android application built with Kotlin, Jetpack Compose, Material 3, Jetpack Glance, Room, DataStore, and WorkManager. It provides verified Islamic duas (supplications) with context-aware adaptive recommendations, local preference learning, intelligent launcher-responsive Jetpack Glance home screen widgets, an unlimited extensible background and dua catalog, bedtime protection, app-open randomization, encrypted full-application `.adbak` backup & restore, and optional user-configured OpenAI-compatible AI reasoning with strict religious-content integrity safeguards.

---

## Table of Contents

1. [Project Overview](#project-overview)
2. [Requirements](#requirements)
3. [Architecture](#architecture)
4. [Project Structure](#project-structure)
5. [Screen Descriptions](#screen-descriptions)
6. [Design System and Exact Colors](#design-system-and-exact-colors)
7. [Dependencies](#dependencies)
8. [Widget Implementation & Intelligent Resizing](#widget-implementation--intelligent-resizing)
9. [AI Architecture & Advanced Adaptive Recommendation](#ai-architecture--advanced-adaptive-recommendation)
10. [Unlimited Dynamic Background System](#unlimited-dynamic-background-system)
11. [App-Open Randomization & Bedtime Protection](#app-open-randomization--bedtime-protection)
12. [Complete Encrypted Backup & Restore](#complete-encrypted-backup--restore)
13. [API Configuration](#api-configuration)
14. [Database Schema](#database-schema)
15. [Feedback Learning](#feedback-learning)
16. [Security and Privacy](#security-and-privacy)
17. [Unlimited Dua Catalog, Sync & Duplicate Detection](#unlimited-dua-catalog-sync--duplicate-detection)
18. [Build Instructions](#build-instructions)
19. [Testing](#testing)
20. [GitHub Actions](#github-actions)
21. [Known Limitations](#known-limitations)
22. [Completed and Pending Tasks](#completed-and-pending-tasks)
23. [Changelog](#changelog)

---

## Project Overview

Adaptive Dua combines a calm, minimalist spiritual interface (in Bengali, Arabic, and English) with real Android Home Screen widgets powered by Jetpack Glance. The app recommends verified duas based on local time and date, user-defined routine/personal context, category preferences, feedback signals (Like, Dislike, Favorite), repetition history, and recent in-app usage events—while keeping full manual control in the user's hands.

Core principles:
- **Zero fabricated religious content**: Only source-verified duas may hold `VERIFIED` status. AI never generates, edits, or invents Arabic text, translations, or Hadith/Quran references, and never recommends `UNVERIFIED` or personal user-added entries.
- **Offline-first & low API cost**: All time-based scoring, repetition avoidance, feedback learning, dynamic background selection, bedtime protection, app-open randomization, and widget refreshes execute locally without network calls. An external AI API is purely optional and strictly selects from existing verified Dua IDs.
- **User control & privacy**: No account or registration required. Manual overrides and locks always take priority over adaptive suggestions. User-supplied API keys are encrypted locally using Android Keystore AES-256-GCM. Backups never auto-upload to any cloud server.

---

## Requirements

- **Min SDK**: 24 (Android 7.0)
- **Target / Compile SDK**: 36
- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3 + Jetpack Glance
- **Local Storage**: Room (SQLite via KSP, DB v2 with `MIGRATION_1_2`) + Preferences DataStore
- **Background Work**: WorkManager
- **Networking**: Retrofit + OkHttp + Moshi + Kotlinx Serialization
- **Typography**: Inter (English), Noto Sans Bengali (Bengali), Noto Naskh Arabic (Arabic with RTL support)

---

## Architecture

The project follows **Clean MVVM (Model–View–ViewModel)** with unidirectional data flow:

- **UI Layer (`ui/`)**: Stateless/state-driven Jetpack Compose screens (`HomeScreen`, `WidgetCustomizeScreen`, `DuaLibraryScreen`, `SettingsScreen`), dialog sheets (`WidgetCustomizeDialogs`, `DuaLibraryDialogs`, `SettingsDialogs`), and shared previews (`WidgetPreviewCard`, `DuaDetailSheet`) observing `StateFlow` via `collectAsStateWithLifecycle()`.
- **Navigation (`ui/navigation/`)**: Type-safe Navigation Compose (`@Serializable` route keys) connecting Home, Widget Customization, Dua Library, and Settings with single-activity edge-to-edge layout.
- **Presentation Layer (`ui/viewmodel/`)**: `HomeViewModel`, `WidgetCustomizeViewModel`, `LibraryViewModel`, and `SettingsViewModel` coordinate repositories, engines, backup manager, and widget state updates.
- **Domain / Engine Layer (`domain/`)**:
  - `RecommendationEngine`: Deterministic local context-aware scorer evaluating local time/date, user routine & focus keywords, `preference_profile`, `recommendation_history`, `feedback_events`, and recent in-app `usage_events`, while filtering strictly to `isEffectivelyVerified` duas.
  - `BedtimeProtectionEngine`: Evaluates overnight wrap-around bedtime windows (`startHour:startMinute` -> `endHour:endMinute`), personal context routine hints, user overrides, and preserves verified sleeping duas while suppressing ordinary randomization.
  - `BackgroundSelectorEngine`: Selects backgrounds from the unlimited Room catalog honoring manual locks first, then category matching, AI/context tag alignment, or random selection excluding the current background.
  - `ForegroundSessionTracker`: Uses `Application.ActivityLifecycleCallbacks` (`0 -> 1` started activity count, ignoring `isChangingConfigurations`) to detect genuine background-to-foreground transitions once per session for `"Change Dua When App Opens"`.
  - `BackgroundIntervalEngine`: Calculates adaptive random intervals and enforces Android WorkManager's 15-minute minimum period.
  - `OpenAiCompatibleProvider`: Modular interface supporting OpenAI-compatible Chat Completions endpoints with strict `VERIFIED` ID validation against Room.
- **Data Layer (`data/`)**:
  - `local/db/`: Room v2 entities, DAOs (`DuaDao` with SQL `LIMIT/OFFSET` pagination, `FeedbackDao`, `BackgroundDao`, `UsageAndSyncDao`), `MIGRATION_1_2`, `VerifiedSeedDuas`, and `VerifiedDuaImporter` (ID, SHA-256 `contentHash`, and diacritic-normalized Arabic duplicate detection).
  - `local/prefs/`: `UserPreferencesRepository` and `WidgetConfig` / `AppBehaviorConfig` / `PersonalContextConfig` DataStore persistence.
  - `backup/`: `BackupManager` and `BackupModels` for PBKDF2 + AES-256-GCM + SHA-256 encrypted `.adbak` full-app archive creation, validation, and transactional restore (`MERGE` / `REPLACE_ALL`).
  - `security/`: `AndroidKeyStoreCryptoManager` for encrypting/decrypting user-supplied API keys.
  - `repository/`: `DuaRepository`, `BackgroundRepository`, and `RecommendationRepository`.
- **Widget & Worker Layer (`widget/`, `worker/`)**:
  - `AdaptiveDuaGlanceWidget` & `AdaptiveDuaWidgetReceiver`: Real Jetpack Glance AppWidget with 6 responsive breakpoints (`SizeMode.Responsive`), immediate `onAppWidgetOptionsChanged` resize handling, `WidgetLayoutSpec.fromSize(...)`, `RGB_565` bitmap downsampling, readability scrims, and direct `ActionCallback` actions.
  - `WidgetUpdateWorker` & `WidgetRefreshScheduler`: Periodic and adaptive interval WorkManager tasks.

---

## Project Structure

```text
app/src/main/java/com/example/
├── AdaptiveDuaApplication.kt
├── MainActivity.kt
├── data/
│   ├── backup/
│   │   ├── BackupManager.kt
│   │   └── BackupModels.kt
│   ├── local/
│   │   ├── db/
│   │   │   ├── AdaptiveDuaDatabase.kt
│   │   │   ├── BackgroundAndUsageDao.kt
│   │   │   ├── BackgroundItemEntity.kt
│   │   │   ├── DuaDao.kt
│   │   │   ├── DuaEntity.kt
│   │   │   ├── FeedbackDao.kt
│   │   │   ├── FeedbackEntity.kt
│   │   │   ├── PreferenceProfileEntity.kt
│   │   │   ├── RecommendationHistoryEntity.kt
│   │   │   ├── UsageAndSyncEntities.kt
│   │   │   ├── VerifiedDuaImporter.kt
│   │   │   └── VerifiedSeedDuas.kt
│   │   └── prefs/
│   │       ├── UserPreferencesRepository.kt
│   │       └── WidgetConfig.kt
│   ├── remote/
│   │   ├── AIProvider.kt
│   │   ├── OpenAiCompatibleProvider.kt
│   │   └── OpenAiDtos.kt
│   ├── repository/
│   │   ├── BackgroundRepository.kt
│   │   ├── DuaRepository.kt
│   │   └── RecommendationRepository.kt
│   └── security/
│       └── KeyStoreCryptoManager.kt
├── domain/
│   ├── model/
│   │   ├── ContextTimeSlot.kt
│   │   └── RecommendationResult.kt
│   ├── recommendation/
│   │   ├── BackgroundIntervalEngine.kt
│   │   ├── BackgroundSelectorEngine.kt
│   │   ├── BedtimeProtectionEngine.kt
│   │   └── RecommendationEngine.kt
│   └── session/
│       └── ForegroundSessionTracker.kt
├── ui/
│   ├── components/
│   │   ├── DuaDetailSheet.kt
│   │   └── WidgetPreviewCard.kt
│   ├── navigation/
│   │   └── AppNavGraph.kt
│   ├── screens/
│   │   ├── DuaLibraryDialogs.kt
│   │   ├── DuaLibraryScreen.kt
│   │   ├── HomeScreen.kt
│   │   ├── SettingsDialogs.kt
│   │   ├── SettingsScreen.kt
│   │   ├── WidgetCustomizeDialogs.kt
│   │   └── WidgetCustomizeScreen.kt
│   ├── theme/
│   │   ├── Color.kt
│   │   ├── Theme.kt
│   │   └── Type.kt
│   └── viewmodel/
│       ├── HomeViewModel.kt
│       ├── LibraryViewModel.kt
│       ├── SettingsViewModel.kt
│       └── WidgetCustomizeViewModel.kt
├── widget/
│   ├── AdaptiveDuaGlanceWidget.kt
│   ├── AdaptiveDuaWidgetReceiver.kt
│   ├── WidgetActions.kt
│   ├── WidgetPinHelper.kt
│   └── WidgetUpdater.kt
└── worker/
    ├── WidgetRefreshScheduler.kt
    └── WidgetUpdateWorker.kt
```

---

## Screen Descriptions

1. **Home (`HomeScreen`)**:
   - Top bar with emerald mosque emblem, app title, and Settings action.
   - Misty dawn mosque hero banner fading into the surface background.
   - Context-aware Bengali greeting (`আসসালামু আলাইকুম`), Bedtime Protection active indicator + quick resume/override control when active, and active recommendation card (`HomeRecommendedDuaCard`).
   - Interactive feedback/action row: Like, Dislike, Favorite, Refresh, and Detail/Next.
   - Full-width primary CTA (`+ হোম স্ক্রিনে উইজেট যোগ করুন`) invoking Android's widget pinning API or showing launcher manual placement instructions.
   - Three quick-action cards: Customize (`কাস্টমাইজ`), Dua Library (`দোয়া লাইব্রেরি`), and Favorites (`পছন্দের দোয়া`).
2. **Widget Customization (`WidgetCustomizeScreen`, `WidgetCustomizeDialogs`)**:
   - Live responsive preview (`LiveWidgetPreviewCard`) driven by the same `WidgetLayoutSpec.fromSize(...)` breakpoints as the Glance widget, with size simulation tabs (Small / Medium / Large).
   - Segmented pill tabs: Content (`কনটেন্ট`), Design (`ডিজাইন`), and AI (`এআই`).
   - Content controls: Language mode, Font family (`Noto Sans Bengali`, `Inter`, `Noto Naskh Arabic`), Arabic/Bengali text sizes, content visibility toggles, and widget preview size.
   - Design controls: Unlimited Background Picker & Discovery dialog (browse unlimited built-in, gradient, Photo Picker imports, and HTTPS online background manifests/images; favorite, manually lock/unlock, or delete), plus auto-change-background-with-dua toggle, contrast-safe text swatches, transparency, and corner radius sliders.
   - AI controls: Dua update mode (AI Recommended, Random, Category-based, Manual), dynamic background mode, adaptive interval controls, and manual override clear button.
   - Save button (`সংরক্ষণ করুন`) persisting to DataStore and immediately updating all active Glance widgets.
3. **Dua Library (`DuaLibraryScreen`, `DuaLibraryDialogs`, `DuaDetailSheet`)**:
   - SQL-paginated catalog (`LIMIT 30 OFFSET ...` with automatic load-more) supporting search across Arabic, Bengali, English, and references, category chips, Favorites filter, and Verified-Only filter.
   - Distinct verification badges (`যাচাইকৃত` green verified vs `অযাচাইকৃত` amber unverified) so personal/unverified notes are never confused with source-verified content.
   - Top bar & quick tools: **Add Personal Dua** dialog (`USER_ADDED`, strictly `UNVERIFIED`), **Online HTTPS JSON Sync** dialog (`DuaSyncSourceEntity` tracking with duplicate detection), and local **JSON Verified Pack Import**.
   - Selecting any dua opens `DuaDetailSheet` with full RTL Arabic text, Bengali pronunciation, Bengali meaning, English translation, source reference, verification badge, and a **"Pin to Widget Now"** manual override button.
4. **Settings (`SettingsScreen`, `SettingsDialogs`)**:
   - **App-Open Randomization & Bedtime Protection**: Toggle `"Change Dua When App Opens"`, toggle Bedtime Protection, edit bedtime start/end times (`HourStepperChip`), select bedtime verified sleeping dua, and toggle temporary bedtime override.
   - **AI API Configuration**: Protocol selector, Base URL, Model Name, encrypted API Key entry, Save, Edit, Delete, Test Connection button, and client-side key security notice.
   - **Adaptive AI & Personal Context**: Enable/Disable AI, Enable/Disable Personalization, edit routine note, focus keywords, preferred sleep/wake hours.
   - **Theme Settings**: Light, Dark, or System default theme selector.
   - **Backup & Restore (`.adbak`)**: Export encrypted full-app backup (with optional API key opt-in toggle, OFF by default) via `CreateDocument`, and validate + restore `.adbak` files via `OpenDocument` with manifest preview and `MERGE` vs `REPLACE_ALL` conflict strategy selection.
   - **Learning & Data Management**: View learned category scores, reset learned preference profile & usage events, clear personal context, import verified JSON packs.

---

## Design System and Exact Colors

### Light Theme
- Background: `#F6F8F7`
- Surface: `#FFFFFF`
- Primary: `#0B6B52`
- Primary Dark: `#07513F`
- Primary Light: `#DCEFE8`
- Secondary: `#EAF0ED`
- Text: `#17231F`
- Secondary Text: `#68756F`
- Border: `#E6ECE9`

### Widget Palette
- Navy: `#123B59`
- Blue: `#244B68`
- Purple: `#55536E`
- White Text: `#FFFFFF`

### Dark Theme
- Background: `#101714`
- Surface: `#18211D`
- Primary: `#55B995`
- Text: `#F1F6F3`
- Secondary Text: `#AAB8B0`

### Typography
- English: `Inter` (`res/font/inter.ttf`)
- Bengali: `Noto Sans Bengali` (`res/font/noto_sans_bengali.ttf`)
- Arabic: `Noto Naskh Arabic` (`res/font/noto_naskh_arabic.ttf`) with RTL layout direction support.

---

## Dependencies

- Jetpack Compose BOM (`androidx.compose:compose-bom`) + Material 3 + Material Icons Extended
- Jetpack Glance (`androidx.glance:glance-appwidget:1.1.1`, `androidx.glance:glance-material3:1.1.1`)
- Navigation Compose (`androidx.navigation:navigation-compose:2.8.9`)
- Kotlinx Serialization (`org.jetbrains.kotlinx:kotlinx-serialization-json`)
- Room (`androidx.room:room-runtime`, `androidx.room:room-ktx`, KSP `androidx.room:room-compiler`)
- Preferences DataStore (`androidx.datastore:datastore-preferences:1.1.7`)
- WorkManager (`androidx.work:work-runtime-ktx:2.10.0`)
- Retrofit + Moshi + OkHttp + Logging Interceptor
- Coil Compose (`io.coil-kt:coil-compose:2.7.0`) for user-picked and cached widget images
- Robolectric + Compose UI Test + Coroutines Test for JVM testing

---

## Widget Implementation & Intelligent Resizing

Implemented via `AdaptiveDuaGlanceWidget : GlanceAppWidget` and `AdaptiveDuaWidgetReceiver : GlanceAppWidgetReceiver`:
- Uses `SizeMode.Responsive` across **6 launcher size buckets** (`110x100`, `160x100`, `240x115`, `240x175`, `310x190`, `310x260` dp) mapped to **COMPACT**, **MEDIUM**, and **EXPANDED** layout tiers via `WidgetLayoutSpec.fromSize(DpSize, WidgetConfig)`.
- **Immediate Launcher Resize Response**: `AdaptiveDuaWidgetReceiver.onAppWidgetOptionsChanged(...)` uses `goAsync()` to push an immediate Glance update (`AdaptiveDuaGlanceWidget().update(context, glanceId)`) whenever the user resizes the widget on the launcher, avoiding clipped or overlapping text.
- Adapts Arabic/Bengali typography scale, line limits (`arabicMaxLines`, `meaningMaxLines`), optional pronunciation/English/source visibility, header badges, and action controls (`Refresh` + `Open App` in compact; full `Like / Dislike / Favorite / Refresh / More` bar in medium/expanded) to actual available space.
- Reads persisted `WidgetConfig` from DataStore and renders cached/scenic backgrounds safely downsampled (`RGB_565`) within `RemoteViews` memory limits (`<= 6 * W * H` bytes) with protective contrast scrims.
- Supports in-app widget pinning on Android 8.0+ (`AppWidgetManager.requestPinAppWidget`) with fallback manual instructions.

---

## AI Architecture & Advanced Adaptive Recommendation

Adaptive Dua uses a **Hybrid Local-First + Optional Compact AI** pipeline:
1. **Local Deterministic Engine (`RecommendationEngine`)**:
   - Evaluates local time slot (`MORNING`, `AFTERNOON`, `EVENING`, `NIGHT`), day of week (`FRIDAY`), and date-seeded deterministic tie-breaking.
   - Matches user routine notes, preferred sleep/wake hours, and focus keywords (without fabricating user activity claims when context is absent).
   - Incorporates learned `preference_profile` weights, explicit `feedback_events` likes/dislikes, recency repetition decay from `recommendation_history`, and recent in-app `usage_events` (e.g., recently viewed details or filtered categories).
   - Enforces `dua.isEffectivelyVerified` on every candidate so unverified/user-added content is never recommended.
   - Manual pinned duas (`manualPinnedDuaId`) always override automatic scoring until refreshed or unpinned.
2. **Optional AI Enhancement (`OpenAiCompatibleProvider`)**:
   - Invoked only when AI is enabled, configured with valid Base URL/API Key/Model, cooldown has elapsed, and bedtime protection is not locking the current dua.
   - Compact JSON prompt strictly restricts AI to picking one `selectedDuaId` from Room-verified candidates (`max_tokens = 96`). Any invalid or unverified ID is rejected and falls back cleanly to the local engine.

---

## Unlimited Dynamic Background System

Managed by `BackgroundRepository`, `BackgroundDao`, and `BackgroundSelectorEngine`:
- **Unlimited Room Catalog (`backgrounds`)**: No fixed cap on built-in scenic art, multi-stop gradients, solid palettes, Android Photo Picker imports, or online-discovered HTTPS images.
- **Online Discovery & Caching**: Imports HTTPS image URLs or JSON background manifest packs (`id`, `title`, `imageUrl`, `categoryTags`, `attribution`, `licenseInfo`), tracks attribution/license metadata, and downsamples images cleanly to `filesDir/bg_cache/` (respecting network, storage, and widget rendering budgets).
- **Selection Modes**: Honors manual locks (`isLockedManual`) above all else; otherwise matches dua `category` + `contextTags` + current `ContextTimeSlot`, picks favorites/random alternatives excluding the active background, and optionally auto-updates whenever the displayed dua changes (`autoChangeBackgroundWithDua`).
- **Offline Fallback**: If a cached file is missing offline, falls back cleanly to the built-in twilight scenic backdrop while keeping text readability via contrast scrims.

---

## App-Open Randomization & Bedtime Protection

- **App-Open Randomization (`ForegroundSessionTracker`)**:
  - Configurable via Settings (`"Change Dua When App Opens"`).
  - Tracks `Application.ActivityLifecycleCallbacks` (`startedActivities`: `0 -> 1`) while ignoring activity recreations where `activity.isChangingConfigurations == true`.
  - Deduplicates refreshes via `lastForegroundSessionId` so navigating between screens or rotating within the same foreground session never triggers duplicate dua/background changes.
  - Refreshes the verified dua + dynamic background and pushes an immediate Home Screen widget update.
- **Bedtime Protection (`BedtimeProtectionEngine`)**:
  - Evaluates user-configured bedtime window (`bedtimeStartHour:Minute` to `bedtimeEndHour:Minute`, supporting overnight wrap-around such as `22:00 -> 05:00`) and personal context routine hints.
  - Locks and preserves the user's chosen verified sleeping dua (defaulting to `bukhari_6324_sleep`) during active bedtime, preventing ordinary randomization or app-open swaps.
  - Supports temporary user override (`bedtimeOverrideActive`) from Home or Settings when the user explicitly wants normal recommendations during bedtime hours.

---

## Complete Encrypted Backup & Restore

Implemented via `BackupManager` and `BackupModels` (`.adbak` JSON envelope):
- **Cryptography & Integrity**:
  - Key derivation: `PBKDF2WithHmacSHA256` (120,000 iterations, random 16-byte salt).
  - Authenticated encryption: `AES/GCM/NoPadding` (256-bit key, random 12-byte IV, 128-bit GCM auth tag).
  - Integrity verification: SHA-256 checksum over decrypted payload checked alongside GCM authentication; versioned manifest (`schemaVersion = 1`) inspected before restore.
- **Included Scope**:
  - Theme mode, WidgetConfig, AppBehaviorConfig, PersonalContextConfig, active/pinned/reason/source metadata.
  - All `duas` (seed, imported, synced, and user-added), `backgrounds` + embedded cached asset blobs (up to 1.5 MB per file), `feedback_events`, `recommendation_history`, `preference_profile`, `usage_events`, and `dua_sync_sources`.
  - AI provider configuration (Protocol, Base URL, Model Name, AI/personalization toggles); **API key excluded by default** unless user explicitly opts in during export.
- **Restore & Conflict Strategies**:
  - User previews backup manifest counts and explicitly chooses **`MERGE`** (keeps existing local entries when IDs/hashes match) or **`REPLACE_ALL`** (atomically wipes & restores Room tables in a transaction).
  - Restores cached background files safely into `filesDir/bg_cache/` with path traversal sanitization and updates Home Screen widgets afterward.
  - Zero automatic cloud backup or upload.

---

## API Configuration

- Protocol: `OpenAI-Compatible Chat Completions` (`POST {baseUrl}/chat/completions`)
- User-configurable fields: Protocol, Base URL, API Key, Model Name.
- No hardcoded URLs, API keys, or model names exist in source code.
- Input validation: Base URL requires `https://` (or local emulator/loopback `http://localhost` / `10.0.2.2`), valid URL parsing, HTTP status check, and strict Moshi JSON parsing.
- **Test Connection** sends a minimal 8-token verification request and reports connection status without logging or exposing the API key.

---

## Database Schema

Room Database (`adaptive_dua.db`, **version 2**, migrated cleanly from v1 via `MIGRATION_1_2`):
1. **`duas`**:
   - `id: String` (PK), `titleBn`, `titleEn`, `arabicText`, `bengaliPronunciation`, `bengaliMeaning`, `englishTranslation`, `sourceReference`, `category` (indexed), `contextTags`, `isVerified`, `verificationNote`, `isFavorite`, `createdAt`, plus v2 fields: `verificationStatus` (`VERIFIED` | `UNVERIFIED`), `sourceType` (`SEED` | `IMPORTED` | `SYNCED_ONLINE` | `USER_ADDED`), `sourceAttribution`, `contentHash` (indexed).
2. **`feedback_events`**:
   - `id: Long` (PK auto), `duaId` (indexed), `actionType`, `timeSlot`, `timestamp`.
3. **`recommendation_history`**:
   - `id: Long` (PK auto), `duaId` (indexed), `timeSlot`, `source`, `reason`, `timestamp`.
4. **`preference_profile`**:
   - `category` (PK), `score`, `likeCount`, `dislikeCount`, `lastUpdated`.
5. **`backgrounds`** *(v2)*:
   - `id: String` (PK), `title`, `type` (`BUILT_IN_SCENIC` | `GRADIENT` | `SOLID` | `PHOTO_PICKER` | `ONLINE_IMPORTED`), `drawableName`, `imageUrl`, `localCachePath`, `gradientStartHex`, `gradientEndHex`, `solidColorHex`, `categoryTags`, `attribution`, `licenseInfo`, `isFavorite`, `isLockedManual`, `createdAt`.
6. **`usage_events`** *(v2)*:
   - `id: Long` (PK auto), `eventType`, `duaId`, `category` (indexed), `timeSlot`, `timestamp` (indexed).
7. **`dua_sync_sources`** *(v2)*:
   - `url: String` (PK), `name`, `lastSyncedAt`, `importedCount`, `lastStatus`.

---

## Feedback Learning

- **Like**: Increments category preference score (`+0.35`, clamped `<= 3.0`) in `preference_profile`, logs `LIKE` event in `feedback_events`.
- **Dislike**: Decrements category preference score (`-0.45`, clamped `>= -2.5`) and applies a temporary cooldown penalty to the specific dua, logs `DISLIKE` event.
- **Favorite**: Toggles `isFavorite` independently on `duas`, logs `FAVORITE`/`UNFAVORITE`.
- **Reset Learning**: Clears `preference_profile`, `feedback_events`, `recommendation_history`, and `usage_events` cleanly on user request.

---

## Security and Privacy

- **Keystore Encryption**: User API keys are encrypted via AES-256-GCM using a non-exportable `SecretKey` stored in `AndroidKeyStore` (`AndroidKeyStoreCryptoManager`), storing only Base64(IV + ciphertext) in DataStore.
- **Zero Key Leakage**: OkHttp logging uses `HEADERS` or redacted mode; Authorization headers and API keys are never logged, exposed in UI errors, or exported in backups unless explicitly opted in.
- **Encrypted Local Backups**: `.adbak` files use PBKDF2-HMAC-SHA256 + AES-256-GCM + SHA-256 integrity verification with no automatic cloud transmission.
- **Minimal Data**: Zero telemetry, zero analytics SDKs, zero accounts required.

---

## Unlimited Dua Catalog, Sync & Duplicate Detection

- **Scalable SQL Pagination**: `DuaDao.getPagedCatalogDuas(...)` loads slices (`LIMIT 30 OFFSET ...`) directly from SQLite so catalogs of thousands of entries stay fast and memory-light.
- **Duplicate Detection (`VerifiedDuaImporter`)**: Prevents duplicate imports/additions by checking:
  1. Existing `id`
  2. SHA-256 `contentHash` over normalized Arabic + meaning
  3. Diacritic- and whitespace-normalized Arabic text (`DuaEntity.normalizeArabicForDedup`)
- **Online Sync (`DuaRepository.syncOnlineDuaSource`)**: Fetches verified HTTPS JSON feeds, records sync status in `dua_sync_sources`, deduplicates entries, and enforces verification requirements.
- **User-Added Content Separation**: Custom user notes (`addUserDua`) are strictly tagged `sourceType = USER_ADDED` and `verificationStatus = UNVERIFIED`, visually flagged in the Library, and completely excluded from adaptive/AI recommendations.

---

## Build Instructions

1. Ensure JDK 17+ (CI uses JDK 21) and Android SDK (API 36) are configured (`ANDROID_SDK_ROOT`).
2. Build debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
3. Run all unit and Robolectric tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Run Android Lint:
   ```bash
   ./gradlew :app:lintDebug
   ```

---

## Testing

All 26 unit & Robolectric tests run locally on JVM (`@Config(sdk = [36])`):
- **`CoreFeaturesUnitTest`**:
  - Widget resizing (`WidgetLayoutSpec.fromSize` across compact, medium, and expanded breakpoints)
  - Bedtime protection (overnight wrap-around windows + user override)
  - Recommendation randomization, usage-event affinity & strict unverified exclusion
  - Dynamic background selection (manual lock override, AI/context tag matching, random exclusion)
- **`BackupAndRestoreRobolectricTest`**:
  - Encrypted `.adbak` backup creation (API key excluded by default, opt-in key export)
  - Backup integrity verification (wrong passphrase & tampered archive rejection)
  - Full restore correctness across wiped DB/cache/prefs (`REPLACE_ALL` and `MERGE` conflict strategies)
  - App foreground session detection (`ForegroundSessionTracker` genuine transition deduplication & config-change immunity)
  - Bedtime protection preservation across app-open randomization + offline background fallback + SQL pagination + widget `onAppWidgetOptionsChanged` safety
  - API credential encrypted storage & deletion verification
  - Real SQLite `AdaptiveDuaDatabase.MIGRATION_1_2` upgrade preserving v1 rows and creating v2 tables
- **`VerifiedDuaImporterTest`**: Verified JSON acceptance, unverified content separation/rejection, ID & diacritic-normalized Arabic duplicate detection, malformed JSON handling.
- **`RecommendationEngineTest`**: Time slot/context scoring, bedtime context, category filtering, repetition suppression, WorkManager interval enforcement.
- **`OpenAiCompatibleProviderTest`**: Base URL HTTPS validation, hallucinated ID rejection, verified ID acceptance, zero API key leakage.
- **`ExampleRobolectricTest`**: App name verification, Room seeding/retrieval, Compose UI rendering & navigation flow.

---

## GitHub Actions

Workflow defined in `.github/workflows/android-build.yml`:
- Runs on `push` and `pull_request` to `main` (plus `workflow_dispatch`).
- Sets up JDK 21 (Temurin), Android SDK 36 (`android-actions/setup-android@v3`), Gradle caching, and restores `debug.keystore` from `debug.keystore.base64` when missing.
- Executes `./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug`, and `./gradlew :app:assembleDebug`, piping full logs into `ci-logs/`.
- Supports optional signed release APK build when GitHub Secrets (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_PASSWORD`) are configured.
- Includes an `if: always()` diagnostic log collector parsing JUnit XML failures and Gradle error tails into `$GITHUB_STEP_SUMMARY` and uploading `ci-error-and-test-logs` artifacts.

---

## Known Limitations

- **Client-side API key storage**: Even with Android Keystore AES-256-GCM encryption, any API key used directly by a client app must be decrypted in device memory when making requests.
- **Background widget update timing**: Android WorkManager enforces a 15-minute minimum periodic interval and applies Doze / App Standby Bucket throttling; exact wall-clock widget update times cannot be guaranteed by the OS.
- **Widget font rendering**: Android `RemoteViews` (used by Jetpack Glance) restricts arbitrary custom `.ttf` Typeface injection on `Text` without pre-rendered bitmaps; Glance widgets use clean system sans-serif/Arabic shaping while in-app UI and live preview render `Inter`, `Noto Sans Bengali`, and `Noto Naskh Arabic` directly.
- **Launcher pinning support**: Some third-party Android launchers do not support `AppWidgetManager.requestPinAppWidget()`; the app detects this and shows step-by-step manual placement instructions.
- **Backup asset embedding cap**: Embedded cached background blobs in `.adbak` backups are capped at 1.5 MB per asset to keep archives portable and responsive; larger external images re-download cleanly if online URLs exist.

---

## Completed and Pending Tasks

### Completed
- [x] Project specification & full v2 architecture documentation (`README.md`)
- [x] Project setup, dependencies, bundled fonts (`Inter`, `Noto Sans Bengali`, `Noto Naskh Arabic`), and custom adaptive launcher icon
- [x] Material 3 design system (`Color.kt`, `Theme.kt`, `Type.kt`) and type-safe Navigation Compose (`AppNavGraph.kt`)
- [x] Room Database v2 (`AdaptiveDuaDatabase`, `MIGRATION_1_2`) with scalable SQL pagination, verified seed data (`VerifiedSeedDuas`), duplicate-detecting importer (`VerifiedDuaImporter`), online HTTPS JSON sync (`DuaSyncSourceEntity`), and strict unverified user-note separation
- [x] Unlimited Dynamic Background System (`BackgroundItemEntity`, `BackgroundRepository`, `BackgroundSelectorEngine`) supporting built-in scenic art, gradients, solids, Photo Picker, HTTPS image/manifest import, local downsampled cache, favorites, manual lock, auto-change-with-dua, and offline fallback
- [x] Intelligent Launcher-Responsive Glance Widgets (`AdaptiveDuaGlanceWidget` 6-tier `SizeMode.Responsive`, `WidgetLayoutSpec`, immediate `onAppWidgetOptionsChanged` resize handling, `WidgetPinHelper`) + matching live preview size simulator
- [x] Advanced Adaptive Recommendation Engine (`RecommendationEngine`) using time/date, personal context, category weights, feedback history, repetition suppression, and recent in-app usage events (`AppUsageEventEntity`)
- [x] App-Open Randomization (`ForegroundSessionTracker` genuine foreground transition detection) & Bedtime Protection (`BedtimeProtectionEngine` overnight windows + overrides)
- [x] Complete Encrypted Backup & Restore (`BackupManager` PBKDF2 + AES-256-GCM + SHA-256 `.adbak` archives, default API key exclusion, `MERGE` / `REPLACE_ALL` restore)
- [x] Modular OpenAI-compatible AI Provider (`OpenAiCompatibleProvider`) with verified ID enforcement & Android Keystore encryption (`AndroidKeyStoreCryptoManager`)
- [x] GitHub Actions CI workflow (`.github/workflows/android-build.yml`) with JDK 21, SDK 36 setup, keystore restore, and diagnostic error logging
- [x] Comprehensive unit & Robolectric test suite (26/26 passing across widget resizing, foreground detection, bedtime protection, recommendation/background engines, encrypted backup/restore, API credential security, Room v1->v2 migration, and dua import/dedup)

### Pending
- [ ] On-device physical launcher widget resize & pin verification on target OEM launchers (not runnable in headless container without ADB/emulator)

---

## Changelog

### v1.1.0 (Adaptive Core Expansion)
- **Intelligent Widget Resizing**: Upgraded `AdaptiveDuaGlanceWidget` to 6 `SizeMode.Responsive` breakpoints (`WidgetLayoutSpec.fromSize`), immediate `onAppWidgetOptionsChanged` updates in `AdaptiveDuaWidgetReceiver`, and a matching size simulator inside `LiveWidgetPreviewCard`.
- **Advanced Adaptive AI**: Added in-app usage tracking (`AppUsageEventEntity`), date/time-slot weighting, repetition decay, and routine keyword affinity while isolating unverified entries from recommendation pools.
- **Unlimited Dynamic Backgrounds**: Added `backgrounds` Room table, `BackgroundRepository`, `BackgroundSelectorEngine`, HTTPS image/manifest import + local downsampled caching, favorites, manual lock, auto-change-with-dua, and offline fallback.
- **App-Open Randomization & Bedtime Protection**: Added `ForegroundSessionTracker` (`ActivityLifecycleCallbacks` config-change-safe session tracking) and `BedtimeProtectionEngine` (overnight windows, verified sleeping dua lock, and temporary override).
- **Encrypted Backup & Restore (`.adbak`)**: Added `BackupManager` (PBKDF2WithHmacSHA256 + AES-256-GCM + SHA-256 manifest verification, default API key exclusion, `MERGE` vs `REPLACE_ALL` strategies).
- **Unlimited Extensible Dua Catalog**: Upgraded Room schema to v2 (`MIGRATION_1_2`) with SQL pagination, online HTTPS sync sources, user-added unverified notes, and strict ID/SHA-256/diacritic-normalized Arabic duplicate detection.
- **Comprehensive Testing**: Added `CoreFeaturesUnitTest` and `BackupAndRestoreRobolectricTest` covering all 10 required reliability & security areas (26/26 passing).

### v1.0.1 (CI Fix & Error Log System)
- Updated `.github/workflows/android-build.yml` to use JDK 21, configure Android SDK 36 & licenses, restore `debug.keystore` from `debug.keystore.base64`, and collect structured CI error/test logs into `$GITHUB_STEP_SUMMARY` and `ci-error-and-test-logs` artifacts.
- Updated `app/build.gradle.kts` `testOptions.unitTests` with `maxHeapSize = "2048m"` and `TestExceptionFormat.FULL` logging.

### v1.0.0 (Verified Build & Test Pass)
- Implemented initial Adaptive Dua Android application in Kotlin, Jetpack Compose, Material 3, Jetpack Glance, Room, DataStore, WorkManager, and Retrofit/OkHttp/Moshi.
- Generated custom emerald mosque dome adaptive launcher icon (`ic_adaptive_dua_logo`) and scenic UI artwork (`img_hero_mosque_dawn`, `img_widget_twilight`), plus bundled `Inter`, `Noto Sans Bengali`, and `Noto Naskh Arabic` fonts in `res/font/`.
