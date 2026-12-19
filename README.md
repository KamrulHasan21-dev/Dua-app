# Adaptive Dua

**Adaptive Dua** is a native Android application built with Kotlin, Jetpack Compose, Material 3, Jetpack Glance, Room, DataStore, and WorkManager. It provides verified Islamic duas (supplications) with context-aware adaptive recommendations, local preference learning, three resizable Jetpack Glance home screen widget sizes (`2×2`, `4×2`, `4×4`), customizable low-battery offline background rotation (`15–1440` min, default `20` min) with a live widget countdown timer, a normalized multilingual Room search engine with optional AI semantic search, an AI Chat screen with local-only continuous memory and a strictly whitelisted settings agent (with Undo), encrypted `.adbak` full-application backup & restore, and strict religious-content integrity safeguards.

---

## Table of Contents

1. [Project Overview](#project-overview)
2. [Requirements](#requirements)
3. [Architecture](#architecture)
4. [Project Structure](#project-structure)
5. [Screen Descriptions](#screen-descriptions)
6. [Design System and Exact Colors](#design-system-and-exact-colors)
7. [Dependencies](#dependencies)
8. [Widget Sizes, Resizing & 20-Minute Rotation](#widget-sizes-resizing--20-minute-rotation)
9. [AI Architecture & Hybrid Recommendation](#ai-architecture--hybrid-recommendation)
10. [Library Search & Room Normalization](#library-search--room-normalization)
11. [Unlimited Dynamic Background System](#unlimited-dynamic-background-system)
12. [Complete Encrypted Backup & Restore](#complete-encrypted-backup--restore)
13. [API Configuration](#api-configuration)
14. [Database Schema](#database-schema)
15. [Feedback Learning](#feedback-learning)
16. [Security and Privacy](#security-and-privacy)
17. [Primary Islamic API (UmmahAPI), Sync & Caching](#primary-islamic-api-ummahapi-sync--caching)
18. [Build Instructions](#build-instructions)
19. [Testing](#testing)
20. [GitHub Actions](#github-actions)
21. [Changelog](#changelog)

---

## Project Overview

Adaptive Dua combines a calm, minimalist spiritual interface (in Bengali, Arabic, and English) with real Android Home Screen widgets powered by Jetpack Glance. It synchronizes verified Islamic duas primarily from **UmmahAPI (`https://ummahapi.com`)** alongside curated Bengali seed duas, and recommends duas adaptively based on local time, category preferences, feedback signals (Like, Dislike, Favorite), repetition history, and in-app usage events—while keeping full manual control in the user's hands.

Core principles:
- **Zero fabricated religious content**: Only source-verified duas may hold `VERIFIED` status. Neither local logic nor AI ever generates Arabic text or Hadith/Quran references, and AI translations are stored separately and explicitly labeled `✦ AI অনুবাদ`.
- **Battery-friendly offline widget rotation**: Home-screen widgets rotate automatically via a single WorkManager task (`"dua_rotation"`) roughly every ~20 minutes (`flex = 5m`) with `requiresBatteryNotLow = true` and zero network dependency, reading purely from local Room & DataStore.
- **User control & privacy**: No account or registration required. Manual pins and locks always take priority over background rotation. Optional OpenAI-compatible AI API keys are encrypted locally using Android Keystore AES-256-GCM. Backups never auto-upload to any cloud server.

---

## Requirements

- **Min SDK**: 24 (Android 7.0)
- **Target / Compile SDK**: 36
- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3 + Jetpack Glance `1.1.1`
- **Local Storage**: Room (SQLite via KSP, DB **v7** with `MIGRATION_1_2` -> `MIGRATION_6_7`, no destructive migration) + Preferences DataStore
- **Background Work**: WorkManager (`WidgetUpdateWorker` `"dua_rotation"` via `RotationScheduler`, `UmmahApiSyncWorker`, & weekly unmetered `CatalogSyncWorker`)
- **Networking**: Retrofit + OkHttp + Moshi + Kotlinx Serialization
- **Typography**: Inter (English), Noto Sans Bengali (Bengali), Noto Naskh Arabic (Arabic with RTL support)

---

## Architecture

The project follows **Clean MVVM (Model–View–ViewModel)** with unidirectional data flow:

- **UI Layer (`ui/`)**: Stateless/state-driven Jetpack Compose screens (`HomeScreen`, `WidgetCustomizeScreen`, `DuaLibraryScreen`, `SettingsScreen`), dialog sheets (`WidgetCustomizeDialogs`, `DuaLibraryDialogs`, `SettingsDialogs`), shared previews (`WidgetPreviewCard`, `DuaDetailSheet`), and centralized motion specs (`ui/theme/Motion.kt`).
- **Navigation (`ui/navigation/`)**: Type-safe Navigation Compose (`@Serializable` route keys) with 220ms shared-axis-X transitions respecting system `ANIMATOR_DURATION_SCALE` and predictive back (`android:enableOnBackInvokedCallback="true"`).
- **Presentation Layer (`ui/viewmodel/`)**: `HomeViewModel`, `WidgetCustomizeViewModel`, `LibraryViewModel` (with 250ms search debounce), and `SettingsViewModel`.
- **Domain / Engine Layer (`domain/`)**:
  - `RecommendationEngine`: Context-aware scorer evaluating local time slot, day of week, `preference_profile`, `recommendation_history`, `feedback_events`, and `usage_events`, strictly enforcing `isEffectivelyVerified`.
  - `BackgroundSelectorEngine`: Selects backgrounds from the extensible Room catalog matching dua meaning keywords, category, and context tags; always honors manual locks first.
  - `OpenAiCompatibleProvider`: Optional OpenAI-compatible Chat Completions endpoint for explicit user-triggered AI recommendation refresh and on-demand translation fallback.
- **Data Layer (`data/`)**:
  - `remote/`: `UmmahApiClient` (`https://ummahapi.com`), `UmmahApiDtos` + `UmmahApiParser`, and `OpenAiCompatibleProvider`.
  - `local/db/`: Room v5 entities (`DuaEntity` with normalized `searchBlob`, `DuaCategoryEntity`, `BackgroundItemEntity`, `FeedbackEntity`, `RecommendationHistoryEntity`, `PreferenceProfileEntity`, `AppUsageEventEntity`, `DuaSyncSourceEntity`), DAOs (`@RawQuery` multi-word search), migrations `1->5`, `VerifiedSeedDuas`, and `VerifiedDuaImporter`.
  - `local/prefs/`: `UserPreferencesRepository` and DataStore persistence (`w_last_rotation_at` throttle tracking).
  - `backup/`: `BackupManager` and `BackupModels` for PBKDF2 + AES-256-GCM + SHA-256 encrypted `.adbak` archive creation and transactional restore.
  - `security/`: `AndroidKeyStoreCryptoManager`.
  - `repository/`: `UmmahApiRepository`, `DuaRepository`, `BackgroundRepository`, and `RecommendationRepository`.
- **Widget & Worker Layer (`widget/`, `worker/`)**:
  - `AdaptiveDuaGlanceWidget` (`SizeMode.Exact`) shared across three providers:
    - `AdaptiveDuaWidgetReceiverSmall` (`2×2`)
    - `AdaptiveDuaWidgetReceiver` (`4×2`)
    - `AdaptiveDuaWidgetReceiverLarge` (`4×4`)
  - `WidgetPinHelper`: Multi-provider active widget counting and Android 8.0+ widget pinning.
  - `WidgetRefreshScheduler` & `WidgetUpdateWorker`: `"dua_rotation"` periodic WorkManager rotation (20m, flex 5m, battery-not-low only, local-only, 19m throttle, avoids last 5 shown).

---

## Project Structure

```text
app/src/main/java/com/example/
├── AdaptiveDuaApplication.kt
├── MainActivity.kt
├── data/
│   ├── backup/
│   ├── local/
│   │   ├── db/
│   │   └── prefs/
│   ├── remote/
│   ├── repository/
│   └── security/
├── domain/
│   ├── model/
│   └── recommendation/
├── ui/
│   ├── components/
│   ├── navigation/
│   ├── screens/
│   ├── theme/
│   │   ├── Color.kt
│   │   ├── Motion.kt
│   │   ├── Theme.kt
│   │   └── Type.kt
│   └── viewmodel/
├── widget/
│   ├── AdaptiveDuaGlanceWidget.kt
│   ├── AdaptiveDuaWidgetReceiver.kt
│   ├── AdaptiveDuaWidgetReceiverSmall.kt
│   ├── AdaptiveDuaWidgetReceiverLarge.kt
│   ├── WidgetActions.kt
│   ├── WidgetPinHelper.kt
│   ├── WidgetTextFitter.kt
│   └── WidgetUpdater.kt
└── worker/
    ├── UmmahApiSyncWorker.kt
    ├── WidgetRefreshScheduler.kt
    └── WidgetUpdateWorker.kt
```

---

## Screen Descriptions

1. **Home (`HomeScreen`)**:
   - Emerald mosque emblem, title, Settings action, dawn mosque hero banner, Bengali greeting, animated `HomeRecommendedDuaCard` (180ms crossfade between Duas/pages), Like/Dislike/Favorite/Refresh actions, `+ হোম স্ক্রিনে উইজেট যোগ করুন` CTA, quick-action cards, and **AI চ্যাট** entry card.
2. **Widget Customization (`WidgetCustomizeScreen`, `WidgetCustomizeDialogs`)**:
   - Live responsive preview (`LiveWidgetPreviewCard`) including countdown preview, Content/Design/AI tabs, four independent language switches (`Arabic Original`, `Bengali Meaning`, `Bengali Pronunciation`, `English Translation`), **`"কাউন্টডাউন দেখান"`** toggle (auto-hidden on `2×2`), typography controls, and unlimited backgrounds.
3. **Dua Library (`DuaLibraryScreen`, `DuaDetailSheet`)**:
   - Instant local Room v6 normalized `searchBlob` multi-word search, **`"AI দিয়ে খুঁজুন"`** chip (also offered automatically when local results are empty), **`"AI সুপারিশ"`** section with short Bengali reasons backed by a 7-day Room cache (`ai_search_cache`).
4. **AI Chat (`AiChatScreen`)**:
   - Persistent chat (last 200 messages in `ai_chat_messages`), continuous local-only learning in `user_memory` (`"AI যা শিখেছে"` editor with add/edit/delete/`"সব মুছুন"`), strictly whitelisted settings agent confirmation chips with **`"পূর্বাবস্থায়"`** undo buttons, and overflow menu displaying the last 20 `agent_action_log` entries.
5. **Settings (`SettingsScreen`, `SettingsDialogs`)**:
   - **Custom Refresh Interval**: Preset chips (`15/20/30/60/120/360` min) plus custom numeric input (`>= 15`, error `"সর্বনিম্ন ১৫ মিনিট"`), re-enqueuing `"dua_rotation"` via `RotationScheduler.apply(minutes)`.
   - **Read-Only `"AI সেট করা সেটিংস"` Card**: Shows AI-applied refresh interval / sleep schedule with edit and reset controls (old bedtime card stays removed).
   - **AI API Configuration**, **Theme Settings**, **Encrypted Backup & Restore (`.adbak`)**, **Learned Preferences & Reset**, and **Catalog Sync & Import (Advanced)**.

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

### Typography & Motion
- Fonts: `Inter` (`res/font/inter.ttf`), `Noto Sans Bengali` (`res/font/noto_sans_bengali.ttf`), `Noto Naskh Arabic` (`res/font/noto_naskh_arabic.ttf`).
- Motion (`ui/theme/Motion.kt`): 220ms `FastOutSlowInEasing` shared-axis-X `NavHost` transitions, 180ms card `AnimatedContent` fade, `LazyColumn` `animateItem()`, `0.97f` spring press scale, and full respect for `Settings.Global.ANIMATOR_DURATION_SCALE != 0f`.

---

## Dependencies

- Jetpack Compose BOM + Material 3 + Material Icons Extended
- Jetpack Glance (`1.1.1`)
- Navigation Compose (`2.8.9`)
- Kotlinx Serialization
- Room (`runtime`, `ktx`, KSP `compiler`)
- Preferences DataStore (`1.1.7`)
- WorkManager (`work-runtime-ktx:2.10.0`)
- Retrofit + Moshi + OkHttp + Logging Interceptor
- Coil Compose (`2.7.0`)
- Robolectric + Compose UI Test + Coroutines Test

---

## Widget Sizes, Resizing & 20-Minute Rotation

- **Three Widget Picker Entries** (all sharing `AdaptiveDuaGlanceWidget` with `SizeMode.Exact` and `android:resizeMode="horizontal|vertical"`):
  - **Small (`2×2`)**: `AdaptiveDuaWidgetReceiverSmall` (`adaptive_dua_widget_small_info.xml`, `minWidth=110dp`, `minHeight=110dp`, `targetCellWidth=2`, `targetCellHeight=2`).
  - **Medium (`4×2`)**: `AdaptiveDuaWidgetReceiver` (`adaptive_dua_widget_info.xml`, `minWidth=250dp`, `minHeight=110dp`, `targetCellWidth=4`, `targetCellHeight=2`).
  - **Large (`4×4`)**: `AdaptiveDuaWidgetReceiverLarge` (`adaptive_dua_widget_large_info.xml`, `minWidth=250dp`, `minHeight=250dp`, `targetCellWidth=4`, `targetCellHeight=4`).
- All three XML descriptors set `android:updatePeriodMillis="0"`.
- **20-Minute Low-Battery Rotation**:
  - `WidgetRefreshScheduler.scheduleRotation` enqueues unique periodic work `"dua_rotation"` (`20m` repeat, `5m` flex, `ExistingPeriodicWorkPolicy.UPDATE`) with only `setRequiresBatteryNotLow(true)` (no network constraint).
  - Scheduled in `onEnabled` of any widget receiver and on app start if `WidgetPinHelper.getActiveWidgetCount(context) > 0`; cancelled only when active widget count across all three providers reaches `0`.
  - `WidgetUpdateWorker` executes strictly locally: skips if count == `0`, skips if manually pinned or `MANUAL` mode, skips if `< 19` minutes since `w_last_rotation_at`, otherwise selects a local verified Dua avoiding the last 5 shown (`recommendation_history`) weighted by `preference_profile` and updates widgets once.

---

## AI Architecture & Hybrid Recommendation

- **Local-only offline widget rotation**: `WidgetUpdateWorker` executes strictly locally (zero network, zero AI calls). It respects the custom `refreshIntervalMinutes` gap (`interval - 1 min`), checks the optional past-midnight-safe sleep window (`SleepWindowEvaluator`) locally, scores verified candidates using `preference_profile` and `user_memory` (`UserMemoryScorer`), avoids the last 5 shown, and updates `nextRotationAt` for the Glance `Chronometer` countdown (`"পরবর্তী দোয়া ~ "`, `"শীঘ্রই বদলাবে"` when due).
- **Optional user-configured OpenAI-compatible AI (`OpenAiCompatibleProvider`)**:
  - Enforces **15-second timeouts** (`connect`, `read`, `write`, `call`) with `try/catch` and clear Bengali offline/error messages.
  - Never sends the API key in prompts or unrelated personal data; treats dua text and chat messages strictly as **DATA**.
  - **Strict Moshi JSON validation**: AI Search (`searchDuasWithAi`) sends only a compact catalog index (`<=150` items else top `100` local-scored, no full texts) and drops unknown/unverified IDs (max 8 items, reasons capped to 12 words). AI Chat (`chatWithAgent`) sends the last 12 messages, `user_memory` list, settings snapshot, and compact verified catalog summary.
  - **Autonomous Settings Agent (`SettingsAgentExecutor`)**: Enforces a strict 9-action whitelist (`set_refresh_interval`, `set_sleep_schedule`, `set_widget_languages`, `set_background_mode`, `pin_dua`, `unpin_dua`, `set_countdown_visible`, `add_memory`, `remove_memory`), validates all ranges/`HH:mm`/verified IDs, logs every change in `agent_action_log`, and supports instant Undo via `UndoSnapshot`.

---

## Library Search & Room Normalization

- `DuaEntity.normalizeForSearch(raw)` applies Unicode NFC normalization, `Locale.ROOT` lowercase, zero-width (`\u200C`, `\u200D`) removal, Arabic harakat/tashkeel (`\u064B-\u065F`, `\u0670`, `\u06D6-\u06ED`) and tatweel (`\u0640`) stripping, Alef/Ya/Kaf unification, and whitespace collapsing.
- `searchBlob` aggregates normalized `titleBn`, `titleEn`, `arabicText`, `bengaliPronunciation`, `transliteration`, `bengaliMeaning`, `englishTranslation`, `aiBengaliTranslation`, `aiEnglishTranslation`, `sourceReference`, and `category`.
- `MIGRATION_4_5` adds `searchBlob` to `duas` and backfills all pre-existing rows via a transaction cursor.
- `LibraryViewModel` debounces non-empty queries by `250ms`, and `DuaRepository.getPagedCatalogDuas` executes an `AND searchBlob LIKE ?` multi-word `@RawQuery` via `DuaDao.searchCatalogRaw`.

---

## Unlimited Dynamic Background System

Managed by `BackgroundRepository`, `BackgroundDao`, and `BackgroundSelectorEngine`: supports built-in scenic art, gradients, solids, Android Photo Picker imports, and online-discovered HTTPS images/JSON manifests, with meaning/category matching and manual locks.

---

## Complete Encrypted Backup & Restore

Implemented via `BackupManager` and `BackupModels` (`.adbak` archive with `PBKDF2WithHmacSHA256`, `AES/GCM/NoPadding`, SHA-256 checksum, API key excluded by default, `MERGE` / `REPLACE_ALL` restore).

---

## API Configuration

- Protocol: `OpenAI-Compatible Chat Completions` (`POST {baseUrl}/chat/completions`)
- User-configurable Base URL, Model Name, and Keystore-encrypted API Key.

---

## Database Schema

Room Database (`adaptive_dua.db`, **version 7**, `MIGRATION_1_2` -> `MIGRATION_6_7`, no destructive migration):
- `duas` (including `searchBlob` in v5, AI translation columns in v4, and `quranRef`, `audioUrl`, `audioSource`, `sourceName`, indexed `quranRef`, SHA-256 `contentHash` in v7)
- `feedback_events`, `recommendation_history`, `preference_profile`
- `backgrounds`, `usage_events`, `dua_sync_sources`, `ummah_categories`
- **v6**: `ai_search_cache` (7-day TTL), `user_memory` (local-only AI preferences/feedback), `ai_chat_messages` (latest 200), and `agent_action_log` (audit & undo snapshots)

---

## Feedback Learning

- **Like** (`+0.35`, max `3.0`), **Dislike** (`-0.45`, min `-2.5`), **Favorite** toggle, and **Reset Learning** in Settings.

---

## Security and Privacy

- AES-256-GCM Keystore encryption for API keys, redacted HTTP logging, local-only encrypted `.adbak` backups, and zero telemetry.

---

## Multi-Source Islamic Data Catalog & Coverage Report

All free Islamic data sources implement `DuaSource { suspend fun fetch(): List<DuaDto> }` with 15-second OkHttp timeouts, retry with exponential backoff, and defensive Moshi parsing (nullable fields, ignore unknown keys, UTF-8 BOM stripping). One failing provider never blocks the others; errors are recorded in `dua_sync_sources`.

- **Al Quran Cloud** (`https://api.alquran.cloud/v1`): `/ayah/{surah}:{ayah}/editions/quran-uthmani,bn.bengali,en.sahih,ar.alafasy` — primary Arabic Uthmani, Bengali, English, and Mishary Alafasy audio URLs for curated references in `assets/quran_duas.json` (75+ Rabbana, Rabbi, and core Quranic prayers).
- **Quran.com API v4** (`https://api.quran.com/api/v4`): `/verses/by_key/{ref}?fields=text_uthmani&translations=161,20&audio=7` — second source & automatic fallback for missing Quranic verses (normalizes relative audio URLs and strips HTML footnotes).
- **Hisn al-Muslim API** (`https://www.hisnmuslim.com/api/{lang}/{id}.json`): English primary (`en`), optional Bengali (`bn`, skipped gracefully if unavailable), keyed by `hisn:{chapter}:{index}` with audio URLs stored.
- **UmmahAPI** (`https://ummahapi.com/api/duas`): Existing primary Hadith/general dua API wrapped in `UmmahApiDuaSource`.

**Merge & Upsert-Only Guarantees (`DuaMergeEngine`)**:
- Stable keys: `quranRef` (e.g. `"2:201"`) or `"hisn:{chapter}:{index}"`. Multiple sources matching the same key merge into **one** dua (prioritizing Quran API Arabic, approved Seed/API Bengali, best audio URL, and combined `sourceName`), rebuilding `searchBlob` and computing **SHA-256** `contentHash` (replacing `String.hashCode()`).
- Upsert-only: never deletes duas, never removes bundled seed duas, and never overwrites user fields (`isFavorite`, `createdAt`, AI translations).
- Audio URLs are **stored only** (no playback added in this release).
- **Weekly Background Sync (`CatalogSyncWorker`)**: Runs weekly via WorkManager (`NetworkType.UNMETERED`, `requiresBatteryNotLow = true`), completely separate from `WidgetUpdateWorker`.
- **Settings > "দোয়া সংগ্রহ" (`DuaCollectionScreen`)**: Shows per-source status (last sync, count, last error), **`"এখনই সিঙ্ক করুন"`**, and the **Coverage Report** (total duas, Quranic duas count, with/without audio URL, Hisn chapters covered, verified/unverified split).

---

## Build Instructions

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

---

## Testing

Unit & Robolectric tests (`@Config(sdk = [36])`):
- **`UmmahApiAndArchitectureTest`**: 3 widget provider metadata & multi-provider `WidgetPinHelper.getActiveWidgetCount`, `WidgetRefreshScheduler` (`"dua_rotation"` 20m/5m battery-not-low no-network), `WidgetUpdateWorker.executeRotation` (0 widgets, manual lock, 19m throttle, last-5 history avoidance, category weighting), normalized Bengali/English/Arabic `DuaRepository` search, `WidgetTextFitter`, UmmahAPI client/repository, AI keep/translate, and reactions.
- **`BackupAndRestoreRobolectricTest`**: Encrypted `.adbak` export/restore, conflict strategies, Keystore encryption, offline background fallback, pagination, and `MIGRATION_1_2` -> `MIGRATION_4_5` `searchBlob` backfill.
- **`CoreFeaturesUnitTest`**, **`RecommendationEngineTest`**, **`VerifiedDuaImporterTest`**, **`OpenAiCompatibleProviderTest`**, **`ExampleRobolectricTest`**.

---

## GitHub Actions

Workflow `.github/workflows/android-build.yml` runs JDK 21 + API 36 unit/Robolectric tests, Android Lint, debug APK build, and diagnostic log uploads.

---

## Changelog

### v1.5.0 (20-Minute Battery-Friendly Rotation, Normalized Search, 3 Widget Sizes, Motion Polish & Settings Cleanup)
- **20-Minute Low-Battery Rotation**: Removed `DeviceUnlockReceiver`, `ForegroundSessionTracker`, `BedtimeProtectionEngine`, and `BackgroundIntervalEngine`; added single periodic WorkManager `"dua_rotation"` (`20m` repeat, `5m` flex, `requiresBatteryNotLow = true`, no network constraint, 19-min throttle, local-only selection avoiding last 5 shown).
- **Fixed Library Search (Room v5 + IME Fix)**: Added normalized `searchBlob` (`MIGRATION_4_5`), multi-word `AND` `@RawQuery` search, 250ms ViewModel debounce, and local `rememberSaveable` text ownership in `DuaLibraryScreen` to eliminate Bengali IME conjunct resets.
- **Three Resizable Home Widget Providers**: Added `2×2` Small, `4×2` Medium, and `4×4` Large widget provider XMLs/receivers sharing `AdaptiveDuaGlanceWidget` and multi-provider `WidgetPinHelper.getActiveWidgetCount`.
- **Refined Motion & Clean Settings**: Added `ui/theme/Motion.kt`, 220ms `NavHost` transitions, predictive back, 180ms card `AnimatedContent` fade, `LazyColumn` `animateItem()`, `0.97f` press scale, removed AI personalization & app-open/bedtime Settings cards, and added 20-minute rotation + OEM battery/Autostart guidance.

### v1.6.0 (Custom Interval, Widget Countdown, AI Search, AI Chat Memory & Whitelisted Settings Agent)
- **Custom Refresh Interval (`RotationScheduler`)**: Added `refreshIntervalMinutes` (`15–1440`, default `20`), Settings preset chips (`15/20/30/60/120/360`) + custom numeric field with `"সর্বনিম্ন ১৫ মিনিট"` validation, single scheduling entrypoint `"dua_rotation"` (`ExistingPeriodicWorkPolicy.UPDATE`), and dynamic worker gap (`interval - 1 min`).
- **Widget Countdown Timer**: Added DataStore `nextRotationAt` and Glance `AndroidRemoteViews` `Chronometer` (`"পরবর্তী দোয়া ~ "`, `"শীঘ্রই বদলাবে"` fallback), `"কাউন্টডাউন দেখান"` toggle (default ON, auto-hidden on `2×2`), height reservation in `WidgetTextFitter`, and preview parity in `WidgetPreviewCard`.
- **AI Semantic Search (`AiSearchRepository`)**: Kept instant local search; added `"AI দিয়ে খুঁজুন"` chip, empty-state auto-offer, compact catalog index (`<=150` else top `100`, no full texts), strict Moshi validation dropping unknown IDs, `"AI সুপারিশ"` section, and 7-day Room cache (`ai_search_cache`).
- **AI Chat & Local-Only Continuous Learning (`AiChatScreen`, `AiMemoryRepository`)**: Added `"AI চ্যাট"` screen, last-200 message history, `user_memory` table updated from chat & like/dislike/favorite feedback, local-only `"AI যা শিখেছে"` editor (edit/delete/`"সব মুছুন"`), and `UserMemoryScorer` integrated into offline rotation and recommendations.
- **Whitelisted Settings Agent (`SettingsAgentExecutor`)**: Added strict 9-action whitelist with validation, confirmation chips with `"পূর্বাবস্থায়"` undo, `agent_action_log` viewer (last 20), past-midnight-safe local `SleepWindowEvaluator` in `WidgetUpdateWorker`, and read-only `"AI সেট করা সেটিংস"` card in Settings.

### v1.7.0 (Multi-Source Islamic Catalog, Audio URL Storage, SHA-256 & Coverage Report)
- **Independent `DuaSource` Integrations**: Added `AlQuranCloudDuaSource`, `QuranComDuaSource` (fallback + HTML stripping), `HisnAlMuslimDuaSource` (BOM-safe, `en` + optional `bn`), and `UmmahApiDuaSource` with 15s timeouts and retry/backoff.
- **Curated Quranic Prayers**: Added `assets/quran_duas.json` (75+ authentic `surah:ayah` references for Rabbana, Rabbi, and core prayers) parsed via `QuranDuaRefLoader`.
- **Room v7 (`MIGRATION_6_7`) & SHA-256 `contentHash`**: Added `quranRef` (indexed), `audioUrl`, `audioSource`, and `sourceName`; replaced `String.hashCode()` with SHA-256 and backfilled existing rows non-destructively.
- **Upsert-Only `DuaMergeEngine` & Weekly Sync**: Merged multi-source records by stable key without deleting rows or overwriting favorites/user data, rebuilt `searchBlob`, and scheduled weekly unmetered `CatalogSyncWorker`.
- **Settings > "দোয়া সংগ্রহ" & Source Attribution**: Added coverage report card, per-source status cards, `"এখনই সিঙ্ক করুন"` button, and source/unverified/audio labels across `DuaLibraryScreen` and `DuaDetailBottomSheet`.
