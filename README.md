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
18. [Voice & Audio Playback (Media3)](#voice--audio-playback-media3)
19. [Floating AI Bubble & Modal Chat Sheet](#floating-ai-bubble--modal-chat-sheet)
20. [Quran Reader & Sleep Timer](#quran-reader--sleep-timer)
21. [Build Instructions](#build-instructions)
22. [Testing](#testing)
23. [GitHub Actions](#github-actions)
24. [Changelog](#changelog)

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
- **Local Storage**: Room (SQLite via KSP, DB **v9** with `MIGRATION_1_2` -> `MIGRATION_8_9`, no destructive migration) + Preferences DataStore
- **Background Work**: WorkManager (`WidgetUpdateWorker` `"dua_rotation"` via `RotationScheduler`, `UmmahApiSyncWorker`, weekly unmetered `CatalogSyncWorker`, & unmetered resumable `QuranDownloadWorker`)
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
├── audio/
│   ├── DuaAudioCache.kt
│   ├── DuaAudioResolver.kt
│   ├── DuaPlaybackManager.kt
│   └── DuaPlaybackService.kt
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

1. **Splash (`SplashScreen`)**: Centered mosque logo badge, app title, `"Dua • Quran • AI"` subtitle, subtle green waves, and Android 12+ SplashScreen API integration (`ic_splash_mosque.xml`).
2. **Home (`HomeScreen`)**: Top bar with mosque badge, notification & search actions, filter chips (`All` / `Dua` / `Quran` / `AI`), `"Today's Dua"` gradient hero card with play/pause button, four flat rows (`Dua Library`, `Quran`, `AI Chat`, `Widget`), and the 5-item bottom navigation bar (`Home`, `Dua`, `Quran`, `AI`, `More`).
3. **Dua Detail (`DuaDetailScreen`)**: Full-screen view with mint category pill, large RTL Arabic (`Noto Naskh Arabic`), `উচ্চারণ` / `অর্থ` / `তথ্য` segmented tabs, favorite heart, previous/next/play/pause controls, and widget pinning.
4. **Dua Library (`DuaLibraryScreen`)**: Collapsible normalized multi-word search, category filter chips, colored outline category icons, and compact round play buttons on each dua row.
5. **Quran Home (`QuranListScreen`)**: `সূরা` / `পারা` / `বুকমার্ক` segmented tabs, ornamental 8-point rosette surah number badges, resume shortcut, and resumable offline full-Quran download progress.
6. **Surah Reader (`QuranReaderScreen`)**: Bismillah header (hidden for surahs 1 & 9), RTL Arabic with optional Bengali/English meanings, playing-ayah highlight, reader settings dialog, bottom playback controls, and overflow menu (sleep timer, repeat mode, offline downloads).
7. **AI Chat (`AiChatScreen` & `AiChatModalSheet`)**: Welcome card with green sparkle avatar, 3 outline-icon suggestion chips, pill input `"প্রশ্ন লিখুন..."` with voice input mic button and round send button, plus overflow menu for learned memory, action log, and undo chips.
8. **Widget (`WidgetHubScreen` & `WidgetCustomizeScreen`)**: Live mosque-gradient preview card with 4 pager dots, `কনটেন্ট` / `ডিজাইন` / `আপডেট সময়` (presets `15/20/30/60/120/360` min + custom `>= 15`), and full-width `"উইজেট যুক্ত করুন"` pin button.
9. **My Collection (`MyCollectionScreen`)**: `"প্রিয় দোয়া"` and `"সংগ্রহসমূহ"` segmented tabs backed by **Room v10** (`dua_collections` & `dua_collection_items`), supporting full custom collection CRUD (create, rename, delete, add/remove/move duas).
10. **Full Player (`FullPlayerScreen`)**: Opened by expanding and tapping the floating player bubble pill. Features large rounded mosque artwork, progress slider, shuffle/previous/play-pause/next/repeat controls, and Speed / Sleep Timer / Playlist action tiles.
11. **Settings (`SettingsScreen`)**: Clean flat 6-row layout (`বিজ্ঞপ্তি`, `অডিও`, `AI সেটিংস`, `উইজেট`, `ব্যাকআপ ও পুনরুদ্ধার`, `অ্যাপ সম্পর্কে`), each opening a focused Material 3 sheet/dialog (sleep schedule, reciter, Bengali voice, AI Keystore API config, encrypted `.adbak` backup/restore, and read-only `"সর্বশেষ আপডেট"` line in About). Manual update/data-source sync screens are not exposed in navigation.
12. **Appearance (`AppearanceScreen`)**: Theme cards (`আলো` / `অন্ধকার` / `সিস্টেম`), 5 dynamic app-wide accent color swatches (`green`, `blue`, `purple`, `pink`, `orange`), and font-size slider (`0.85f..1.35f`) with live Arabic + Bengali preview persisted in DataStore.

**Bottom Navigation `More` Sheet**: Tapping `More` opens a modal bottom sheet linking to `আমার সংগ্রহ`, `উইজেট`, `চেহারার ধরন`, and `সেটিংস`.

**Coordinated Floating Bubbles**: `FloatingAiBubbleOverlay` and `FloatingPlayerBubbleOverlay` share `BubbleLayoutManager.computeDualLayout(...)` with bottom-bar exclusion padding so they never overlap each other or cover the bottom navigation bar.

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
- Media3 (`1.6.1`: `exoplayer`, `session`, `datasource`, `database`, `common`)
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

Room Database (`adaptive_dua.db`, **version 8**, `MIGRATION_1_2` -> `MIGRATION_7_8`, no destructive migration):
- `duas` (including `searchBlob` in v5, AI translation columns in v4, and `quranRef`, `audioUrl`, `audioSource`, `sourceName`, indexed `quranRef`, SHA-256 `contentHash` in v7)
- `feedback_events`, `recommendation_history`, `preference_profile`
- `backgrounds`, `usage_events`, `dua_sync_sources`, `ummah_categories`
- **v6**: `ai_search_cache` (7-day TTL), `user_memory` (local-only AI preferences/feedback), `ai_chat_messages` (latest 200), and `agent_action_log` (audit & undo snapshots)
- **v8 (Isolated Quran Tables)**: `quran_surah` (114 rows) and `quran_ayah` (6236 rows). Strictly separated from `duas` — never included in widgets, dua search, AI recommendations, or the Dua Library.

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
- Audio URLs are cached and played on demand via Media3 (see [Voice & Audio Playback](#voice--audio-playback-media3)).
- **Weekly Background Sync (`CatalogSyncWorker`)**: Runs weekly via WorkManager (`NetworkType.UNMETERED`, `requiresBatteryNotLow = true`), completely separate from `WidgetUpdateWorker`.
- **Settings > "দোয়া সংগ্রহ" (`DuaCollectionScreen`)**: Shows per-source status (last sync, count, last error), **`"এখনই সিঙ্ক করুন"`**, and the **Coverage Report** (total duas, Quranic duas count, with/without audio URL, Hisn chapters covered, verified/unverified split).

---

## Voice & Audio Playback (Media3)

- **Playback Stack (`audio/`)**: `DuaPlaybackService` extends Media3 `MediaSessionService` backed by `ExoPlayer` (`USAGE_MEDIA`, `AUDIO_CONTENT_TYPE_SPEECH`, automatic audio focus, and becoming-noisy pause handling).
- **100 MB LRU Cache (`DuaAudioCache`)**: Uses `SimpleCache` (`cacheDir/dua_audio_cache`) with `StandaloneDatabaseProvider` so repeated duas play offline with zero extra data usage. Clearable from Settings (**`"অডিও ক্যাশ মুছুন"`**).
- **Strict Fallback Order (`DuaAudioResolver`)**:
  1. `dua.audioUrl` (HTTPS-upgraded; Al Quran Cloud CDN URLs rewritten to the selected reciter with original URL preserved as fallback)
  2. Android `TextToSpeech` fallback in Arabic (`ar`)
  3. Optional **`"অর্থ শুনুন"`** reads Bengali meaning with TTS (`bn-BD` if installed; otherwise surfaces a Bengali hint to install the voice)
- **App Controls (`DuaAudioControls`)**: Play/pause/stop on Home, Dua Library cards, and Detail Sheet; playback speed `0.75× / 1× / 1.25×`; repeat `1× / 3× / 7×`; 6 Al Quran Cloud reciters (default `ar.alafasy`); **`"অটো-প্লে"`** default **OFF**.
- **Widget Control**: Play/stop icon in the Glance bottom action bar (`ToggleDuaAudioWidgetAction`), automatically hidden on `2×2` and short heights (`WidgetTextFitter` includes it in auto-fit height math). Starts `DuaPlaybackService` as a `mediaPlayback` foreground service (API 34 permissions declared) **only while audio plays**, shows a notification with pause/stop actions, and stops itself when idle.
- **Background Safety**: `WidgetUpdateWorker` and `CatalogSyncWorker` **never** trigger audio playback.

---

## Floating AI Bubble & Modal Chat Sheet

- **In-App Overlay Only (No `SYSTEM_ALERT_WINDOW`)**: `FloatingAiBubbleOverlay` renders a `56dp` soft green gradient circle with a sparkle icon inside the root `Box` of `AdaptiveDuaNavGraph`. Visible on **Home** and **Dua Library**, hidden on other screens and while the chat sheet is open.
- **Drag, Snap & Persist**: Draggable across the screen with spring snap to the nearest horizontal edge (`AiBubbleGeometry`). Edge side and vertical fraction are persisted in DataStore (`AiBubbleSettings`) and kept clear of status bar, navigation bar, and IME insets.
- **Controls & Polish**: Long-press shows **`"লুকান"`** (hidden until next launch), Settings includes an enable/disable toggle, subtle idle breathing scale `1.0–1.04` automatically disabled when system animations are off, and a small indicator dot when AI has a new suggestion.
- **Full-Height Modal Chat Sheet (`AiChatModalSheet`)**: Tap opens chat as a swipe-to-dismiss `ModalBottomSheet` (`skipPartiallyExpanded = true`) with user-right / AI-left bubbles, typing indicator, quick chips (`"আজকের দোয়া সুপারিশ"`, `"ঘুমের দোয়া"`, `"রিফ্রেশ ৩০ মিনিট"`), multiline input + send button, agent confirmation cards with **`"পূর্বাবস্থায়"`** undo, and overflow menu (`শেখা তথ্য`, `অ্যাকশন লগ`, `চ্যাট মুছুন`). Reuses the existing `AiChatViewModel`, local memory, and settings agent logic intact.

---

## Quran Reader & Sleep Timer

- **App-Only & Isolated**: Stored in separate Room v8 tables (`quran_surah` 114, `quran_ayah` 6236) — never mixed into `duas`, widgets, dua search, or AI recommendations. Widget code remains completely untouched.
- **Data Sources & Offline Caching (`QuranReaderApi`, `QuranRepository`, `QuranDownloadWorker`)**:
  - Primary: Al Quran Cloud (`https://api.alquran.cloud/v1/surah/{n}/editions/quran-uthmani,bn.bengali,en.sahih`) downloaded once per surah on demand and cached in Room.
  - Fallback: Quran.com API v4 (`/verses/by_chapter/{n}`). Arabic text is never AI-generated or edited.
  - Resumable **`"সম্পূর্ণ কুরআন ডাউনলোড"`** button runs via WorkManager (`NetworkType.UNMETERED`) with progress reporting.
- **Bottom-Nav `"কুরআন"` Tab & Reader**:
  - 3-tab M3 `NavigationBar` (`হোম`, `দোয়া`, `কুরআন`) with non-overlapping **`FloatingPlayerBubbleOverlay`** (no docked bar or scrim).
  - Bundled `assets/quran_surahs.json` provides all 114 surahs immediately offline, with Bengali/English/Arabic/number normalized search, Juz 1–30 jump chips, and **`"পড়া চালিয়ে যান"`** last-read resume card.
  - `QuranReaderScreen` uses a stable-keyed `LazyColumn`, large RTL Arabic, Bengali/English toggles, **`"অনুবাদ: ..."`** attribution under the surah header, Bengali meaning shown directly under every ayah (independent of audio, highlighted during both gap and Bengali phases), font-size stepper, ayah bookmarks, auto-scroll to active ayah, tap-to-play from any ayah, and optional offline surah audio caching via the existing 100 MB `SimpleCache`.
- **Real-Reciter-Only Arabic Audio**: Always uses a real reciter (default `ar.alafasy`, selectable from the existing reciter list). **Never** uses `TextToSpeech` for Quran Arabic ayahs; if audio fails, shows **`"অডিও পাওয়া যায়নি"`** with a retry button.
- **Surah Sleep Timer (`SleepTimerController`)**:
  - Options: `15/30/45/60` minutes, **`"এই সূরা শেষে"`**, **`"n সূরা পরে"`**, and **`"বন্ধ"`**, showing remaining time in the surah player and settings sheet.
  - Pure clock-injectable state machine with **no wake locks and no AlarmManager**; stores absolute `endTimeEpochMs` in DataStore so timers survive process restarts and pause automatically when audio pauses.
  - When time ends: fades volume smoothly to `0` over **20 seconds**, pauses, releases audio focus, and stops the foreground service. Remembers last chosen option and adds **`"ঘুমের টাইমার ডিফল্ট"`** in Settings.
- **Listen with Bengali Meaning (`AyahPlaybackController`, `BengaliVoiceProvider`, `BengaliMeaningSourceChain`)**:
  - Single-source-of-truth DataStore keys (`quranWithBengali` default `false`, `quranReciter` default `ar.alafasy`, `bengaliTranslatorId` default `bn.bengali`, `bengaliVoiceSpeed` `0.8/1/1.2`, `gapBetweenArabicAndBengaliMs` default `400ms`) shared between Settings > **`"কুরআন শোনা"`** and **`"প্লেয়ার সেটিংস"`**.
  - **Per-ayah 4-tier `BengaliVoiceProvider` chain** (disk-cached by `(surah, ayah, provider, voice, speed)`, single-flight `Mutex` + `Deferred` map with 3-ayah prefetch):
    1. **`REAL`**: API Bengali recitation verified via HTTP `HEAD` before choosing (`"বাংলা: আসল অডিও"`).
    2. **`CLOUD_TTS` (Azure Speech REST)**: `bn-BD-NabanitaNeural` / `bn-BD-PradeepNeural` (verified via `/cognitiveservices/voices/list`). Configure key + region under **Settings > `কুরআন শোনা` > `বাংলা ভয়েস (ক্লাউড)`**. The key is stored encrypted with `AndroidKeyStoreCryptoManager`, only ayah text is transmitted (12 s timeout, retry once), cached MP3s play offline forever, per-surah download button (`"এই সূরার বাংলা অডিও ডাউনলোড"`) is shown in the reader, and a monthly character counter warns near Azure's **500,000-character free tier limit**. Label: `"বাংলা: এআই ভয়েস (ক্লাউড)"`.
    3. **`DEVICE_TTS`**: Enabled only if `setLanguage(bn-BD / bn-IN) >= LANG_AVAILABLE` **and** a 1-second test synthesis succeeds (cached once after TTS init). Label: `"বাংলা: এআই ভয়েস (ফোন)"`.
    4. **`NONE`**: Highlights Bengali text for `60 ms/char` (`2–12 s`), never skips silently, and shows a one-time banner (`"বাংলা ভয়েস নেই — সেটিংসে ক্লাউড ভয়েস কী দিন অথবা ফোনে বাংলা টিটিএস ইনস্টল করুন"`) with **`[সেটিংস]`** and **`[টিটিএস ইনস্টল]`** buttons.
  - **Voice Diagnostics**: **`"বাংলা ভয়েস পরীক্ষা করুন"`** in Settings (and `"ভয়েস পরীক্ষা"` in the player sheet) runs the full chain on a sample phrase and reports the active provider or exact failure reasons.
  - Auto-backfill & never-skip rule: `QuranRepository.ensureSurahLoaded` automatically fetches missing Bengali text if any cached ayah has blank `bengaliText`. `AyahPlaybackController` ALWAYS runs `ARABIC -> GAP -> BENGALI -> next` when `"বাংলা সহ"` is ON.
  - Full download (`QuranDownloadWorker`): uses `NetworkType.CONNECTED`, downloads Arabic + Bengali text for all 114 surahs (resumable), and reports the actual completed count (`"অফলাইন ক্যাশ: x/114"`).
- **Floating Bubble Player (`FloatingPlayerBubbleOverlay`, `BubbleLayoutManager`, `PlayerSettingsModalSheet`)**:
  - Replaces the docked card/bar mini-player completely — zero background band or scrim behind it.
  - Collapsed state: `52dp` light/dark-aware green-gradient circular bubble with soft shadow, thin circular progress ring, center play/pause icon (or retry on error), NO text/chips/time, and a tiny **`"AI"`** dot ONLY when a Bengali AI voice (`CLOUD_TTS` / `DEVICE_TTS`) or Dua `AI_TTS` is currently playing.
  - Tap toggles play/pause (or retry); long-press or expand chevron expands (`220ms`) into a compact pill with ONLY prev, next, gear icon, and one line (`"সূরার নাম • আয়াত ৭/৭"`), auto-collapsing after `4s` idle.
  - Drag anywhere, snap to nearest edge (persisted in DataStore `PlayerBubbleSettings`), never covers system bars/keyboard, and never overlaps the AI chat bubble (`BubbleLayoutManager`: default AI right, player left; vertical offset if snapped to same edge).
  - Dismiss by dragging onto the bottom-center **`"×"`** target (shown while dragging) or swiping downward to stop playback. Gear opens **`"প্লেয়ার সেটিংস"`** including the **`"বাংলা অনুবাদক"`** picker, active voice source label, `"ভয়েস পরীক্ষা"`, and `"ক্লাউড ভয়েস"` shortcut.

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
- **`BengaliVoiceProviderTest`**: Per-ayah `REAL -> CLOUD_TTS -> DEVICE_TTS -> NONE` chain order, concurrent single-flight fix (no 180 ms race), proportional text hold (`2–12 s`), device TTS `setLanguage` return-code check & probe caching, Azure SSML XML escaping & region sanitization, and never-skip diagnostics.
- **`CoreFeaturesUnitTest`**, **`RecommendationEngineTest`**, **`VerifiedDuaImporterTest`**, **`OpenAiCompatibleProviderTest`**, **`MultiSourceCatalogSyncTest`**, **`VoiceAndAiBubbleTest`**, **`QuranAndSleepTimerTest`**, **`QuranBengaliAndMiniPlayerTest`**, **`ExampleRobolectricTest`**.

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

### v1.8.0 (Media3 Voice Playback & Floating In-App AI Bubble)
- **Media3 Audio Playback (`DuaPlaybackService`, `DuaAudioCache`, `DuaAudioResolver`)**: Added `ExoPlayer` + `MediaSessionService` (`foregroundServiceType="mediaPlayback"`), 100 MB LRU `SimpleCache`, fallback order (`audioUrl` with reciter rewrite → Arabic TTS → optional `bn-BD` meaning TTS with missing-voice hint), reciter picker (default `ar.alafasy`), speed `0.75/1/1.25`, repeat `1/3/7`, and `"অটো-প্লে"` default OFF.
- **Widget & App Audio Controls**: Added play/pause/stop on Home, Dua Library cards, and Detail Sheet, plus a compact widget play/stop button automatically hidden on `2×2` or short widget heights. Background workers never play audio.
- **Floating In-App AI Bubble (`FloatingAiBubbleOverlay`)**: Replaced Home's inline `"AI চ্যাট"` banner with a draggable, edge-snapping `56dp` green gradient bubble (NO `SYSTEM_ALERT_WINDOW`), persisted edge/height position, long-press `"লুকান"`, Settings toggle, idle breathing scale (respecting animation scale), and suggestion dot.
- **Modal AI Chat Sheet (`AiChatModalSheet`)**: Opened from the bubble as a full-height swipeable `ModalBottomSheet` with quick chips (`"আজকের দোয়া সুপারিশ"`, `"ঘুমের দোয়া"`, `"রিফ্রেশ ৩০ মিনিট"`), typing indicator, multiline input, undo confirmation cards, and overflow menu (`শেখা তথ্য`, `অ্যাকশন লগ`, `চ্যাট মুছুন`).
- **Tests (`VoiceAndAiBubbleTest`)**: Added unit tests for audio fallback order, widget audio visibility, manifest permission safety, bubble edge-snapping, and Compose UI tests for drag-snap, hide menu, and chat sheet open/close.

### v1.9.0 (Full Quran Reader, Real-Reciter Audio Queue & Surah Sleep Timer)
- **Isolated Room v8 Quran Tables (`MIGRATION_7_8`)**: Added `quran_surah` (114) and `quran_ayah` (6236), completely separate from `duas` and widget rotation. Bundled `assets/quran_surahs.json` (verified 114 surahs / 6236 ayahs).
- **On-Demand & Resumable Full Download**: Added `QuranReaderApi` (Al Quran Cloud primary + Quran.com API v4 fallback), `QuranRepository` (preserving bookmarks on re-save), and unmetered `QuranDownloadWorker` with progress reporting.
- **`"কুরআন"` Bottom-Nav Tab & Surah Reader**: Added 3-tab M3 `NavigationBar` (`হোম`, `দোয়া`, `কুরআন`), normalized Bengali/English/Arabic/number search, Juz 1–30 jump chips, `"পড়া চালিয়ে যান"` last-read card, stable-keyed `LazyColumn`, translation toggles, font-size stepper, ayah bookmarks, and optional offline `SimpleCache` surah audio caching.
- **Media3 Real-Reciter Queue & Sleep Timer**: Added whole-surah Media3 playlist playback (auto-scroll, tap-to-play, repeat ayah/surah, NEVER TTS — shows `"অডিও পাওয়া যায়নি"` + retry on error), persistent `QuranMiniPlayer`, pure `SleepTimerController` with 20s volume fade and persisted `endTimeEpochMs`, `SleepTimerModalSheet` (`15/30/45/60` min, `"এই সূরা শেষে"`, `"n সূরা পরে"`, `"বন্ধ"`), and `"ঘুমের টাইমার ডিফল্ট"` in Settings.
- **Tests (`QuranAndSleepTimerTest`)**: Added tests for 114-surah/6236-ayah metadata, normalized multilingual search, Al Quran Cloud & Quran.com parsing, `MIGRATION_7_8`, bookmark preservation, last-read persistence, and pure sleep timer logic.

### v2.0.0 (Quran Bengali Meaning Listening & Redesigned Floating Mini Player)
- **Listen with Bengali Meaning**: Added single-source-of-truth DataStore settings (`quranWithBengali`, `quranReciter`, `bengaliVoiceSpeed`, `gapBetweenArabicAndBengaliMs`), Settings > `"কুরআন শোনা"`, `AyahPlaybackController` (`ARABIC -> GAP -> BENGALI -> next`), `QuranBengaliAudioSource` runtime real-audio discovery, cached `synthesizeToFile` Bengali TTS with 2-ayah lookahead, reader Bengali-phase highlight, and one-time `"ভয়েস ইনস্টল করুন"` hint. Quran Arabic remains strictly real-reciter-only.
- **Tests (`QuranBengaliAndMiniPlayerTest`)**: Added unit tests for source decision, state machine order, repeat/lookahead, cache filenames, and Moshi parsers.

### v2.1.0 (Bengali Meaning Provider Chain, Auto-Backfill Fix & Floating Bubble Player)
- **Root-Cause Fixes (Part A)**: Fixed Arabic-only cached surah loading (auto-backfills missing Bengali text via `BengaliMeaningSourceChain`), fixed `QuranDownloadWorker` reporting hardcoded 114 and switched to `NetworkType.CONNECTED` so full downloads run immediately and show real completed counts, and ensured `AyahPlaybackController` + `DuaPlaybackService` NEVER skip `GAP`/`BENGALI` even on first/last ayah or when real audio & TTS are unavailable (text-only hold display).
- **Multi-Provider `BengaliMeaningSource` Chain**: Added `AlQuranCloudBengaliMeaningSource`, `QuranComBengaliMeaningSource`, and `FawazAhmedBengaliMeaningSource` (jsDelivr CDN), prioritizing real Bengali audio from any provider over TTS, plus `"বাংলা অনুবাদক"` picker in Settings & `PlayerSettingsModalSheet` and `"অনুবাদ: ..."` attribution under the surah reader header.
- **Floating Bubble Player (Part B)**: Replaced the docked card mini-player completely with `FloatingPlayerBubbleOverlay` (`52dp` green-gradient circle, progress ring, tiny `"AI"` dot only for `AI_TTS`, `220ms` expanding pill auto-collapsing after `4s`, bottom `"×"` drag-dismiss target & downward fling dismiss, persisted edge/y-fraction, zero scrim/band) coordinated by `BubbleLayoutManager` so it never overlaps `FloatingAiBubbleOverlay`.
- **Tests (`QuranBengaliAndMiniPlayerTest`)**: Added tests reproducing the never-skip bug fix, provider-chain fallback & real-audio preference, JSON parsers, Room auto-backfill, `BubbleLayoutManager` collision math, and Compose UI tests for tap, expand/gear sheet, AI dot gating, edge-snap drag, downward dismiss, and non-overlapping coexistence with the AI bubble.

### v2.2.0 (4-Tier Bengali Voice Provider Chain, Azure Cloud TTS & Single-Flight Fix)
- **5 Root Causes Fixed**: Removed premature `bn-BD` assumption before TTS init, eliminated the 180 ms prefetch/current-ayah race with `BengaliVoiceSingleFlight` (`Mutex` + `Deferred<File?>` map), checked `TextToSpeech.setLanguage()` return code with a cached 1 s probe synthesis, switched source selection to per-ayah, and verified real API audio URLs via HTTP `HEAD`.
- **Azure Speech Cloud Neural TTS (`AzureCloudBengaliVoiceProvider`)**: Supports `bn-BD-NabanitaNeural` / `bn-BD-PradeepNeural` (verified via `/cognitiveservices/voices/list`), Keystore-encrypted API key + region under Settings > `কুরআন শোনা` > `বাংলা ভয়েস (ক্লাউড)`, 12 s timeout with retry once, permanent disk cache, per-surah download button (`"এই সূরার বাংলা অডিও ডাউনলোড"`), and monthly character usage counter with warning near the 500,000-char free tier limit.
- **Diagnostics & One-Time Banner**: Added `"বাংলা ভয়েস পরীক্ষা করুন"` in Settings (and player sheet shortcut) plus a one-time missing-voice banner with `[সেটিংস]` and `[টিটিএস ইনস্টল]` (`ACTION_INSTALL_TTS_DATA` with `TTS_SETTINGS` fallback).

### v2.3.0 (Verified Free Quran Sources, Optional Hosted Bengali Audio Server & AI-Voice Default OFF)
- **Verified Free Sources**:
  - **Text fallback order** (cached per surah in Room `quran_ayah.sourceName`, displayed as `"অনুবাদ: ..."`): `alquran.cloud (bn.bengali)` → **Quran API** (`https://quranapi.pages.dev/api/{n}.json`, supports both `verses` object array and parallel-array shapes) → **UmmahAPI** (`https://ummahapi.com/api/quran/surah/{n}?translation=bengali`).
  - **Arabic ayah audio fallback chain**: chosen reciter on `alquran.cloud` → Quran API `GET /audio/{surah}/{ayah}.json` `originalUrl` (everyayah.com) → `url` (github pages). Union reciter list includes Alafasy, Abu Bakr Al Shatri, Nasser Al Qatami, Yasser Al Dosari, and Hani Ar Rifai.
  - **MP3Quran** (`https://www.mp3quran.net/api/_arabic.json` merged with `_bengali.json` by `id`): added **only** as an optional **`"পুরো সূরা একটানা (শুধু আরবি)"`** mode playing `{Server}/{surah3}.mp3` (Arabic-only, one file per surah, no Bengali step).
  - *Note*: None of `quranapi.pages.dev`, `ummahapi.com`, or `mp3quran.net` provide Bengali-meaning audio.
- **Optional Hosted Bengali Audio Server (`HostedBengaliAudioSource`)**:
  - Configure under **Settings > `কুরআন শোনা` > `"বাংলা অডিও সার্ভার (ঐচ্ছিক)"`** (empty by default; **no** third-party dataset URL is hard-coded) with **`"পরীক্ষা করুন"`**.
  - Reads `{base}/manifest.json` (`version: 1`, `voice`, `translator`, `pattern: "{base}/bn/{surah3}_{ayah3}.mp3"`, `surahs: {"1": 7, ...}`), resolves per-ayah URLs, verifies with cached HTTP `HEAD`, and labels as **`"বাংলা: আসল কণ্ঠ"`** with manifest voice/translator attribution.
- **Minimize AI Voice (Strict Priority & Default OFF)**:
  - Per-ayah order: (1) `HostedBengaliAudioSource` (`REAL`) → (2) verified real Bengali audio edition from `alquran.cloud`/`Quran.com` (`REAL`) → (3) AI voice (**only** if Settings > **`"এআই ভয়েস (শেষ উপায়)"`** is ON, default **OFF**): Azure cloud TTS → verified device TTS → (4) **TEXT-ONLY** highlight (`60 ms/char`, `2–12 s`), one-time banner (`"বাংলা অর্থের আসল কণ্ঠ নেই — সেটিংসে বাংলা অডিও সার্ভার দিন অথবা এআই ভয়েস চালু করুন"`) with **`[সেটিংস]`**.
  - Exact player chip labels: **`"বাংলা: আসল কণ্ঠ"`** / **`"বাংলা: এআই ভয়েস"`** / **`"বাংলা: শুধু লেখা"`**.
- **Tests (`FreeQuranSourcesAndHostedAudioTest`)**: Covers AI-voice OFF/ON provider order, `manifest.json` parsing & `HEAD` cache/fallback, Quran API `originalUrl` vs `url`, Quran API/UmmahAPI text parsing & fallback order, MP3Quran merge parser, and never-skip text-only mode.

