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

Adaptive Dua combines a calm, minimalist spiritual interface (in Bengali, Arabic, and English) with real Android Home Screen widgets powered by Jetpack Glance. It synchronizes verified Islamic duas primarily from **UmmahAPI (`https://ummahapi.com`)** alongside curated Bengali seed duas, and recommends duas adaptively based on local time and date, user-defined routine/personal context, category preferences, feedback signals (Like, Dislike, Favorite), repetition history, and recent in-app usage events—while keeping full manual control in the user's hands.

Core principles:
- **Zero fabricated religious content**: Only source-verified duas may hold `VERIFIED` status. Neither local logic nor AI ever generates, edits, or invents Arabic text, Hadith/Quran references, or Bengali translations. When a remote dua has no approved Bengali translation, the app explicitly marks it `ENGLISH_ONLY` (showing transliteration + English translation) or `UNAVAILABLE` rather than synthesizing unverified Bengali.
- **Offline-first with UmmahAPI sync**: The full UmmahAPI Dua collection (currently 127 documented entries across 27 categories, automatically picking up new entries added by the provider without any app-side count cap) syncs with Room caching, background WorkManager refreshes, version checksums, and retry/rate-limit handling—no user registration or API key required.
- **User control & privacy**: No account or registration required. Manual overrides and locks always take priority over adaptive suggestions. Optional OpenAI-compatible AI API keys are encrypted locally using Android Keystore AES-256-GCM. Backups never auto-upload to any cloud server.

---

## Requirements

- **Min SDK**: 24 (Android 7.0)
- **Target / Compile SDK**: 36
- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3 + Jetpack Glance
- **Local Storage**: Room (SQLite via KSP, DB v4 with `MIGRATION_1_2`, `MIGRATION_2_3`, and `MIGRATION_3_4`) + Preferences DataStore
- **Background Work**: WorkManager (`WidgetUpdateWorker` & `UmmahApiSyncWorker`)
- **Networking**: Retrofit + OkHttp + Moshi + Kotlinx Serialization
- **Typography**: Inter (English), Noto Sans Bengali (Bengali), Noto Naskh Arabic (Arabic with RTL support)

---

## Architecture

The project follows **Clean MVVM (Model–View–ViewModel)** with unidirectional data flow:

- **UI Layer (`ui/`)**: Stateless/state-driven Jetpack Compose screens (`HomeScreen`, `WidgetCustomizeScreen`, `DuaLibraryScreen`, `SettingsScreen`), dialog sheets (`WidgetCustomizeDialogs`, `DuaLibraryDialogs`, `SettingsDialogs`), and shared previews (`WidgetPreviewCard`, `DuaDetailSheet`) observing `StateFlow` via `collectAsStateWithLifecycle()`.
- **Navigation (`ui/navigation/`)**: Type-safe Navigation Compose (`@Serializable` route keys) connecting Home, Widget Customization, Dua Library, and Settings with single-activity edge-to-edge layout.
- **Presentation Layer (`ui/viewmodel/`)**: `HomeViewModel`, `WidgetCustomizeViewModel`, `LibraryViewModel`, and `SettingsViewModel` coordinate repositories, engines, backup manager, and widget state updates.
- **Domain / Engine Layer (`domain/`)**:
  - `RecommendationEngine`: Adaptive context-aware scorer evaluating local time/date, user routine & focus keywords, `preference_profile`, `recommendation_history`, `feedback_events`, and recent in-app `usage_events`. Supports **keep-vs-switch decision evaluation** (`evaluateAdaptiveDecision` with hysteresis margin) instead of fixed rotation rules, and enforces `isEffectivelyVerified` on every candidate.
  - `BedtimeProtectionEngine`: Learns bedtime hours from user routine hints and night feedback patterns (`>= 2` LIKE/FAVORITE interactions on sleep duas) alongside editable custom schedules—never imposing a universal fixed bedtime or claiming to know whether the user is asleep.
  - `BackgroundSelectorEngine`: Selects backgrounds from the extensible Room catalog matching dua meaning keywords, category, and context tags; always honors manual locks first.
  - `ForegroundSessionTracker`: Uses `Application.ActivityLifecycleCallbacks` (`0 -> 1` started activity count, ignoring `isChangingConfigurations`) to detect genuine background-to-foreground transitions once per session for `"Change Dua When App Opens"`.
  - `BackgroundIntervalEngine`: Calculates adaptive evaluation intervals and enforces Android WorkManager's 15-minute minimum period.
  - `OpenAiCompatibleProvider`: Modular interface supporting OpenAI-compatible Chat Completions endpoints (`"action": "keep" | "switch"`) with strict `VERIFIED` ID validation against Room.
- **Data Layer (`data/`)**:
  - `remote/`: `UmmahApiClient` (`https://ummahapi.com`, Retrofit + OkHttp sliding-window rate pacing + 429/5xx bounded retries), `UmmahApiDtos` + `UmmahApiParser`, and `OpenAiCompatibleProvider`.
  - `local/db/`: Room v4 entities (`DuaEntity`, `DuaCategoryEntity`, `BackgroundItemEntity`, `FeedbackEntity`, `RecommendationHistoryEntity`, `PreferenceProfileEntity`, `AppUsageEventEntity`, `DuaSyncSourceEntity`), DAOs, `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, `VerifiedSeedDuas`, and `VerifiedDuaImporter`.
  - `local/prefs/`: `UserPreferencesRepository` and `WidgetConfig` / `AppBehaviorConfig` / `PersonalContextConfig` DataStore persistence.
  - `backup/`: `BackupManager` and `BackupModels` for PBKDF2 + AES-256-GCM + SHA-256 encrypted `.adbak` full-app archive creation, validation, and transactional restore (`MERGE` / `REPLACE_ALL`).
  - `security/`: `AndroidKeyStoreCryptoManager` for encrypting/decrypting optional user-supplied AI API keys.
  - `repository/`: `UmmahApiRepository`, `DuaRepository`, `BackgroundRepository`, and `RecommendationRepository`.
- **Widget, Receiver & Worker Layer (`widget/`, `receiver/`, `worker/`)**:
  - `AdaptiveDuaGlanceWidget` & `AdaptiveDuaWidgetReceiver`: Real Jetpack Glance AppWidget with `resizeMode="horizontal|vertical"`, proper `minWidth`/`minResizeWidth`/`maxResizeWidth`/`targetCellWidth` provider metadata, `SizeMode.Exact` exact-dimension layout sizing, clean `super.onAppWidgetOptionsChanged(...)` handling, dynamic long-dua fitting via `WidgetLayoutSpec.fromSize(...)` with tap-to-open-full-Dua overflow action, `RGB_565` bitmap downsampling, compact Like/Dislike/Favorite/More controls visible across all widget sizes, and direct `ActionCallback` actions.
  - `DeviceUnlockReceiver`: Handles `Intent.ACTION_USER_PRESENT` (with synchronized 4-second deduplication window) to select a new verified Dua and update widgets on every device unlock while strictly honoring Bedtime Protection and manual pins.
  - `WidgetUpdateWorker`, `UmmahApiSyncWorker`, & `WidgetRefreshScheduler`: Adaptive evaluation and 24-hour periodic UmmahAPI sync tasks.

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
│   │   ├── OpenAiDtos.kt
│   │   ├── UmmahApiClient.kt
│   │   └── UmmahApiDtos.kt
│   ├── repository/
│   │   ├── BackgroundRepository.kt
│   │   ├── DuaRepository.kt
│   │   ├── RecommendationRepository.kt
│   │   └── UmmahApiRepository.kt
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
    ├── UmmahApiSyncWorker.kt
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
   - Live responsive preview (`LiveWidgetPreviewCard`) driven by the same `WidgetLayoutSpec.fromSize(...)` layout engine as the Glance widget. In-app resize sliders/dots were intentionally removed so resizing works strictly through native Android Home Screen drag handles.
   - Segmented pill tabs: Content (`কনটেন্ট`), Design (`ডিজাইন`), and AI (`এআই`).
   - Content controls: **Four independent visibility toggles** (`Arabic Original`, `Bengali Meaning`, `Bengali Pronunciation`, `English Translation`) plus Title toggle, with automatic AI fallback translation when unavailable (explicitly labeled `✦ AI অনুবাদ`), Font family picker (`Noto Sans Bengali`, `Inter`, `Noto Naskh Arabic`, `SansSerif`, `Serif`, `Monospace`, `Cursive`), and body text size. Selected languages are never silently hidden by widget size.
   - Design controls: Unlimited Background Picker & Discovery dialog, Arabic font size slider, **Bold / Italic / Weight**, **Text Alignment**, **Line Spacing** presets (`1.15x`, `1.32x`, `1.55x`), text color swatches, transparency, and corner radius sliders.
   - AI controls: Dua update mode (AI Recommended, Random, Category-based, Manual), dynamic background mode, adaptive interval controls, and manual override clear button.
   - Save button (`সংরক্ষণ করুন`) persisting to DataStore and immediately updating all active Glance widgets.
3. **Dua Library (`DuaLibraryScreen`, `DuaDetailSheet`)**:
   - Clean, user-friendly SQL-paginated catalog (`LIMIT 30 OFFSET ...`) with one search bar, simple category filter chips, Favorites filter toggle, clean Dua cards, and Favorite actions.
   - UmmahAPI catalog synchronization runs automatically in the background without exposing technical API/random/verification chips in the Library UI.
   - Selecting any dua opens `DuaDetailSheet` with full RTL Arabic text, Bengali pronunciation, Bengali meaning, English translation, optional **Translate with AI** action when missing (`✦ AI অনুবাদ`), source reference, verification badge, and **"Pin to Widget Now"** manual override button.
4. **Settings (`SettingsScreen`, `SettingsDialogs`)**:
   - **Theme Settings**: Light, Dark, or System default theme selector.
   - **AI API Configuration & Adaptive AI**: Protocol, Base URL, Model Name, encrypted API Key entry, Save, Edit, Delete, Test Connection, Enable/Disable AI & Personalization, and Personal Context (routine note, focus keywords, preferred sleep/wake hours).
   - **App Behavior & Bedtime Protection**: Toggle `"Change Dua When App Opens"`, toggle `"Unlock Refresh"` (`refreshOnDeviceUnlock`), toggle Bedtime Protection, edit bedtime start/end times (`HourStepperChip`), select bedtime verified sleeping dua, and toggle temporary bedtime override.
   - **Backup & Restore (`.adbak`)**, **Learning Reset**, and a secondary **Catalog Sync & Import (Advanced)** card housing manual UmmahAPI sync, custom HTTPS sync, JSON import, and personal Dua creation.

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

Implemented via `AdaptiveDuaGlanceWidget : GlanceAppWidget`, `AdaptiveDuaWidgetReceiver : GlanceAppWidgetReceiver`, and `res/xml/adaptive_dua_widget_info.xml`:
- **Native Launcher Resize Handles (`AppWidgetProviderInfo`)**:
  - `android:resizeMode="horizontal|vertical"`
  - `android:minWidth="250dp"`, `android:minHeight="110dp"` (4x2 default footprint)
  - `android:minResizeWidth="110dp"`, `android:minResizeHeight="100dp"` (allows shrinking to 2x2)
  - `android:maxResizeWidth="640dp"`, `android:maxResizeHeight="640dp"` (allows expanding on phones & tablets)
  - `android:targetCellWidth="4"`, `android:targetCellHeight="2"` (Android 12+ launcher grid metadata)
- **Glance Lifecycle & Anti-Clipping Responsiveness**:
  - Uses `SizeMode.Exact` so `LocalSize.current` tracks the launcher's actual resized dimensions immediately across any cell aspect ratio without responsive bucket fallback mismatches.
  - `AdaptiveDuaWidgetReceiver.onAppWidgetOptionsChanged(...)` delegates cleanly to `super.onAppWidgetOptionsChanged(...)` (preventing duplicate `goAsync()` conflicts inside `GlanceAppWidgetReceiver`).
  - Never hides any user-selected language based on widget size; instead drops decorative chrome first, reduces font size, padding, and spacing dynamically, allocates proportional line budgets across enabled sections, and shows an interactive `"সম্পূর্ণ দোয়া দেখুন ↗"` action (opening the full Dua in `MainActivity`) if content still overflows.
  - Compact bottom action bar keeps Like (`ic_widget_thumb_up` / `ic_widget_thumb_up_filled`), Dislike (`ic_widget_thumb_down` / `ic_widget_thumb_down_filled`), Favorite, and More actions visible and functional across **every** supported widget size without occupying reading space.
  - Renders cached/scenic backgrounds downsampled (`RGB_565`) within `RemoteViews` memory limits (`<= 6 * W * H` bytes) with protective contrast scrims.
  - Supports in-app widget pinning on Android 8.0+ (`AppWidgetManager.requestPinAppWidget`) with fallback manual instructions.

---

## AI Architecture & Advanced Adaptive Recommendation

Adaptive Dua uses a **Hybrid Local-First + Optional Compact AI** pipeline without rigid time-slot or category rotation rules:
1. **Local Adaptive Decision Engine (`RecommendationEngine`)**:
   - Evaluates local time slot (`MORNING`, `AFTERNOON`, `EVENING`, `NIGHT`), day of week (`FRIDAY`), user routine notes, focus keywords, learned `preference_profile` weights, explicit `feedback_events`, recency decay from `recommendation_history`, and in-app `usage_events`.
   - Uses `evaluateAdaptiveDecision(...)` with a switch hysteresis threshold (`SWITCH_HYSTERESIS_MARGIN = 0.85`): on app-open or periodic background evaluation, the engine **retains the current Dua** when it remains relevant instead of forcing swaps on every tick, and switches only when personalization/context shifts meaningfully or the user explicitly refreshes/dislikes.
   - Enforces `dua.isEffectivelyVerified` on every candidate so unverified/user-added content is never recommended.
2. **Optional AI Decision (`OpenAiCompatibleProvider`)**:
   - Evaluates whether to **`keep`** the currently displayed Dua or **`switch`** to another verified ID from Room (`"action": "keep" | "switch"`, `selectedDuaId`, `reason`). Any unverified or unknown ID is rejected and falls back cleanly to the local engine.

---

## Unlimited Dynamic Background System

Managed by `BackgroundRepository`, `BackgroundDao`, and `BackgroundSelectorEngine`:
- **No Fixed Background Limit**: Extensible `backgrounds` Room table supports built-in scenic art, gradients, solids, Android Photo Picker imports, and unlimited online-discovered HTTPS images/JSON manifests.
- **Meaning & Context Selection**: `BackgroundSelectorEngine` scores candidate backgrounds against Dua meaning keywords (`titleEn`, `englishTranslation`, `bengaliMeaning`), Dua `category`, `contextTags`, and current `ContextTimeSlot`, while always giving manual locks (`isLockedManual`) top priority.
- **Offline Fallback**: Missing local cache files fall back cleanly to built-in twilight scenic art with contrast scrims.

---

## App-Open Behavior & Learned Bedtime Protection

- **App-Open Adaptive Evaluation (`ForegroundSessionTracker`)**:
  - Configurable via Settings (`"Change Dua When App Opens"`).
  - Tracks `Application.ActivityLifecycleCallbacks` (`startedActivities`: `0 -> 1`, ignoring `isChangingConfigurations == true`) and deduplicates via `lastForegroundSessionId`.
  - Triggers `RecommendationRepository.handleAppOpenRefresh()` (`evaluateTransition = true`), allowing the AI/local engine to decide whether a transition is warranted (or selecting an alternative in `RANDOM` mode).
- **Learned & User-Editable Bedtime Protection (`BedtimeProtectionEngine`)**:
  - **No Universal Fixed Schedule**: By default (`bedtimeHasCustomSchedule = false`, `hasUserConfiguredSleepSchedule = false`), no hardcoded bedtime hours are forced.
  - Learns a personalized bedtime window automatically from `>= 2` night-time `LIKE`/`FAVORITE` interactions on verified sleeping duas (`20:00–04:59`), or from user-saved routine/sleep preferences, or from explicit user-edited schedule steppers.
  - Never claims to detect whether the user is physically asleep; simply preserves the chosen verified sleeping dua during learned/configured bedtime unless temporarily overridden (`bedtimeOverrideActive`).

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

Room Database (`adaptive_dua.db`, **version 4**, migrated cleanly via `MIGRATION_1_2` -> `MIGRATION_2_3` -> `MIGRATION_3_4`):
1. **`duas`**:
   - `id: String` (PK), `titleBn`, `titleEn`, `arabicText`, `bengaliPronunciation`, `bengaliMeaning`, `englishTranslation`, `sourceReference`, `category` (indexed), `contextTags`, `isVerified`, `verificationNote`, `isFavorite`, `createdAt`, v2 (`verificationStatus`, `sourceType`, `sourceAttribution`, `contentHash` indexed), v3 (`transliteration`, `translationStatus` (`BENGALI_APPROVED` | `ENGLISH_ONLY` | `UNAVAILABLE` | `AI_GENERATED`), `remoteId`, `providerUpdatedAt`), plus **v4 AI translation fields**: `aiBengaliTranslation`, `aiEnglishTranslation`, `aiTranslationModel`.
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
7. **`dua_sync_sources`** *(v2 + v3 checksum tracking)*:
   - `url: String` (PK), `name`, `lastSyncedAt`, `importedCount`, `lastStatus`, `catalogChecksum`, `providerTotalCount`.
8. **`ummah_categories`** *(v3)*:
   - `slug: String` (PK), `name`, `duaCount`, `syncedAt`.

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

## Primary Islamic API (UmmahAPI), Sync & Caching

- **Primary Provider**: **UmmahAPI** (`https://ummahapi.com/`, documentation at `https://ummahapi.com/duas-api`). Used directly without requiring users to register or configure any API key.
- **Supported Endpoints**:
  - `GET /api/duas` (full catalog + automatic `pagination` traversal when pages exist)
  - `GET /api/duas/categories`
  - `GET /api/duas/random`
  - `GET /api/duas/search?q={query}`
  - `GET /api/duas/category/{category}`
  - `GET /api/duas/{id}`
- **Catalog Scope & Growth**: The currently documented UmmahAPI Dua collection contains **127 entries across 27 categories** (this is not claimed to be literally unlimited). The app imposes **no arbitrary Dua count cap**, computes a SHA-256 `catalogChecksum` per sync in `dua_sync_sources`, skips redundant writes when unchanged, and automatically caches new entries whenever the upstream provider expands.
- **Translation Integrity**: Approved Bengali translations from the curated seed/packs are labeled `BENGALI_APPROVED` and preserved on duplicate Arabic matches. Remote entries lacking Bengali remain `ENGLISH_ONLY` (`transliteration` + `englishTranslation`) with a clear notice—never fabricated Bengali.
- **Rate-Limit, Retry & Error Handling**: `UmmahApiClient` enforces client-side sliding-window pacing (80 requests/min < 100/min limit), respects HTTP `429 Retry-After` headers with bounded exponential backoff retries across `429`, `5xx`, and `IOException`, and falls back seamlessly to cached Room entries offline via `UmmahApiSyncWorker` (every 24h) and `DuaDao.getPagedCatalogDuas`.
- **User-Added Content Separation**: Custom user notes (`addUserDua`) stay strictly `sourceType = USER_ADDED` and `verificationStatus = UNVERIFIED`, excluded from adaptive/AI recommendations.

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

Unit and Robolectric tests run locally on JVM (`@Config(sdk = [36])`):
- **`UmmahApiAndArchitectureTest`**:
  - Packaged & Robolectric `AppWidgetProviderInfo` verification (`RESIZE_BOTH`, `minWidth`/`minHeight`, `minResizeWidth`/`minResizeHeight`, `maxResizeWidth`/`maxResizeHeight`, `targetCellWidth=4`, `targetCellHeight=2`) + compact anti-clipping `WidgetLayoutSpec` checks
  - UmmahAPI parser & OkHttp mock tests across all 6 endpoints, pagination > 127 entries, HTTP `429 Retry-After` recovery, offline `IOException` resilience, and zero fabricated Bengali (`ENGLISH_ONLY` status)
  - `UmmahApiRepository` Room caching, `catalogChecksum` deduplication/incremental updates, and approved Bengali seed preservation
  - Adaptive recommendation `evaluateAdaptiveDecision` (retains still-relevant dua; switches when context shifts) & AI `"action":"keep"` handling
  - Learned bedtime behavior (no fixed default window; learns from `>= 2` night sleep-dua feedback events) & meaning-based background selection
- **`CoreFeaturesUnitTest`**:
  - Widget resizing (`WidgetLayoutSpec.fromSize`), bedtime overnight wrap-around & unconfigured absence check, recommendation unverified exclusion, dynamic background selection
- **`BackupAndRestoreRobolectricTest`**:
  - Encrypted `.adbak` backup/restore, `ForegroundSessionTracker` genuine transition & keep-vs-switch behavior, bedtime protection across app-open, Room `MIGRATION_1_2` -> `MIGRATION_2_3` up to v3
- **`VerifiedDuaImporterTest`**, **`RecommendationEngineTest`**, **`OpenAiCompatibleProviderTest`**, and **`ExampleRobolectricTest`**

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

- **UmmahAPI catalog size & language scope**: The documented UmmahAPI collection currently provides 127 entries in Arabic, transliteration, and English (no native Bengali). Approved Bengali translations are supplied for curated seed entries; UmmahAPI entries without approved Bengali are explicitly shown as `ENGLISH_ONLY`.
- **Headless build container**: Physical Android launcher drag-resizing cannot be interactively executed in a headless container without ADB/emulator; native `AppWidgetProviderInfo` XML attributes and `AppWidgetManager` provider registration are verified programmatically via packaged XML & Robolectric.
- **Client-side AI API key storage**: Even with Android Keystore AES-256-GCM encryption, optional user-configured AI keys must be decrypted in device memory during requests.
- **Background widget update timing**: WorkManager enforces a 15-minute minimum periodic interval and OS Doze throttling applies.
- **Widget font rendering**: Android `RemoteViews` restricts custom `.ttf` Typeface injection; Glance widgets use system rendering while in-app UI uses `Inter`, `Noto Sans Bengali`, and `Noto Naskh Arabic`.

---

## Completed and Pending Tasks

### Completed
- [x] Native launcher widget resize configuration (`adaptive_dua_widget_info.xml` `horizontal|vertical` resize + 4x2 target grid + fixed `GlanceAppWidgetReceiver.onAppWidgetOptionsChanged`) & anti-clipping `WidgetLayoutSpec`
- [x] Primary Islamic API integration with **UmmahAPI (`https://ummahapi.com`)** across all 6 `/api/duas*` endpoints, pagination, rate-limit/retry handling, SHA-256 checksum updates, `UmmahApiSyncWorker`, and honest `BENGALI_APPROVED` / `ENGLISH_ONLY` / `UNAVAILABLE` labeling
- [x] AI-driven adaptive personalization (`keep` vs `switch` with hysteresis margin, no rigid rotation rules)
- [x] Learned & editable Bedtime Protection (no forced universal schedule, feedback-learned night patterns, manual override)
- [x] Meaning- & category-aware Dynamic Background System with unlimited Room catalog, Photo Picker, online import/cache, and offline fallback
- [x] Room Database v3 (`MIGRATION_1_2`, `MIGRATION_2_3`), encrypted `.adbak` backup & restore, Keystore API encryption, and comprehensive unit/Robolectric test suite

### Pending
- [ ] Physical device launcher drag-handle UX verification on target OEM launchers (unable to run interactive ADB/emulator session inside headless container)

---

## Changelog

### v1.4.0 (Independent Widget Languages, Fresh Unlock Refresh, Universal Widget Actions & Library Redesign)
- **Four Independent Widget Languages**: Replaced language preset radios with 4 independent switches (`Arabic Original`, `Bengali Meaning`, `Bengali Pronunciation`, `English Translation`). Selected languages are never silently hidden on compact widgets; unavailable translations generate via the configured AI provider and carry explicit `✦ AI অনুবাদ` badges.
- **Unlock Refresh**: Fixed `DeviceUnlockReceiver` and `RecommendationRepository.handleDeviceUnlockRefresh()` so every normal device unlock selects a fresh verified Dua and updates widgets without retaining the previous Dua, while honoring Bedtime Protection, manual pins, and synchronized duplicate-broadcast protection.
- **Universal Widget Like/Dislike**: Removed height thresholds hiding Like/Dislike controls so all compact widget actions stay visible and functional across every supported widget size.
- **Long Dua Anti-Clipping & Open-in-App**: Updated `AdaptiveDuaGlanceWidget` to `SizeMode.Exact` with proportional line allocation, adaptive font/spacing scaling, and deep-linked `"সম্পূর্ণ দোয়া দেখুন ↗"` -> `MainActivity` full Dua sheet.
- **Dua Library Redesign**: Simplified `DuaLibraryScreen` to one search bar, category chips, Favorites filter, and clean Dua cards with automatic background UmmahAPI sync; moved technical sync/import controls into a secondary Settings section.

### v1.3.0 (Settings Cleanup, Typography, AI Translation Fallback, Unlock Refresh & Anti-Clipping Fix)
- **Settings & Resizer Cleanup**: Removed redundant Settings options (duplicate recommendation-mode chips and destructive library-wipe button) and merged AI toggles with Personal Context. Completely removed in-app widget size preset buttons and preview dimension sliders so resizing relies natively on Android Home Screen drag handles.
- **Full Typography Controls**: Added Bold, Italic, alignment, line spacing presets (`1.15x`, `1.32x`, `1.55x`), and expanded font family options applied across previews and Glance widgets (`SansSerif`/`Serif`/`Monospace`/`Cursive` in `RemoteViews`).
- **Preferred Language & AI Translation Fallback**: Added 7 `WidgetLanguageMode` combinations with automatic/on-demand AI translation (`OpenAiCompatibleProvider.translateDua`) stored separately in Room v4 (`MIGRATION_3_4`) and explicitly labeled `✦ AI অনুবাদ` (never overwriting scholar-approved status).
- **Compact Widget Like/Dislike & Feedback Persistence**: Added filled/outlined state icons (`ic_widget_thumb_up_filled`, `ic_widget_thumb_down_filled`), kept the `24dp` bottom bar visible across widget sizes, and resolved Duas reliably via `getAnyDuaById`.
- **Phone Unlock Refresh**: Added `DeviceUnlockReceiver` (`ACTION_USER_PRESENT`) with debounce guard and user toggle (`refreshOnDeviceUnlock`), respecting Bedtime Protection and manual pins.
- **Long Dua Anti-Clipping**: Updated `WidgetLayoutSpec.fromSize(...)` to inspect Dua character lengths and scale font size, spacing, optional metadata, and `maxLines` dynamically to prevent clipping.

### v1.2.0 (UmmahAPI, Native Widget Resize & Adaptive AI Update)
- **Native Widget Resizing Fixed**: Updated `res/xml/adaptive_dua_widget_info.xml` (`minWidth=250dp`, `minHeight=110dp`, `minResizeWidth=110dp`, `minResizeHeight=100dp`, `maxResizeWidth=640dp`, `maxResizeHeight=640dp`, `targetCellWidth=4`, `targetCellHeight=2`, `resizeMode="horizontal|vertical"`), fixed `GlanceAppWidgetReceiver.onAppWidgetOptionsChanged` duplicate `goAsync()` bug, and tightened compact sizing to eliminate clipping.
- **UmmahAPI Primary Provider**: Implemented `UmmahApiClient`, `UmmahApiDtos`/`UmmahApiParser`, `UmmahApiRepository`, and `UmmahApiSyncWorker` for all 6 documented endpoints (`https://ummahapi.com/duas-api`) with rate pacing, 429 retry, SHA-256 catalog checksum tracking, offline Room cache, and honest `ENGLISH_ONLY` vs `BENGALI_APPROVED` display (zero fabricated Bengali).
- **Room v3 (`MIGRATION_2_3`)**: Added `ummah_categories` table and `transliteration`, `translationStatus`, `remoteId`, `providerUpdatedAt`, `catalogChecksum`, `providerTotalCount` columns.
- **AI Keep-vs-Switch & Learned Bedtime**: Removed fixed rotation rules; added hysteresis decision evaluation (`evaluateAdaptiveDecision`), AI `"action": "keep" | "switch"` support, and feedback-driven bedtime learning without forcing a universal fixed schedule.

### v1.1.0 (Adaptive Core Expansion)
- Added `SizeMode.Responsive` Glance widget, in-app usage events, unlimited `backgrounds` catalog, `ForegroundSessionTracker`, `BedtimeProtectionEngine`, and AES-256-GCM `.adbak` backup & restore.

### v1.0.1 (CI Fix & Error Log System)
- Configured `.github/workflows/android-build.yml` for JDK 21, SDK 36, keystore restore, and diagnostic JUnit/Gradle log artifacts.

### v1.0.0 (Initial Release)
- Built initial Adaptive Dua Android app with Jetpack Compose, Material 3, Glance, Room, DataStore, and WorkManager.
