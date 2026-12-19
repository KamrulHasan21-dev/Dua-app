# Adaptive Dua — Optimization Summary

This document summarizes the performance, size, memory, battery, and startup optimizations applied alongside the AI Voice labeling feature (`audioType`).

## Targets
- **Cold start (mid-range phone):** `< 1.5 s`
- **Library scroll performance:** `< 16 ms` frame time (no jank)
- **Release APK size:** Reduced via R8 code shrinking, resource shrinking, and removing unused `logging-interceptor`

## Changes Implemented

### 1. Startup & StrictMode
- `AdaptiveDuaApplication.onCreate()` no longer runs WorkManager scheduling, legacy work cancellation, or disk `cacheDir` lookup on the main thread. All initialization (`configureCacheDir`, `cancelLegacyWork`, `ensureUmmahApiSyncScheduled`, `ensureWeeklyCatalogSyncScheduled`, `ensureRotationIfWidgetsExist`, `ensureSeededIfFirstLaunch`, `syncFullCatalogIfStale`) runs inside a deferred `Dispatchers.IO` coroutine.
- Removed duplicate `syncFullCatalogIfStale()` invocation from `LibraryViewModel.init`.
- Enabled `StrictMode` (thread disk/network + VM leaked closables/SQLite/activity checks with `penaltyLog()`) in `BuildConfig.DEBUG` builds (skipped under Robolectric).
- Added a Robolectric startup timing guard (`applicationOnCreate_completesFastWithoutBlockingMainThread`).

### 2. Build, R8, Stability & Baseline Profile
- Enabled `isMinifyEnabled = true` and `isShrinkResources = true` for `release` builds in `app/build.gradle.kts` (preserving existing signing configs).
- Expanded `app/proguard-rules.pro` with keep rules for Glance `ActionCallback`, Moshi (`@Json`/`@JsonClass`), Room entities/DAOs/databases, WorkManager `ListenableWorker` subclasses, Kotlinx Serialization, and Media3 (`ExoPlayer`/`MediaSessionService`).
- Commented out unused `libs.logging.interceptor` dependency (zero usages in `app/src`).
- Added `app/compose_compiler_config.conf` marking immutable DB/preference/domain models stable and wired it via `composeCompiler { stabilityConfigurationFiles }`.
- Added starter `app/src/main/baseline-prof.txt` covering startup, home, library, Quran reader, widget rendering, and audio playback classes.

### 3. Compose State & Lists
- Verified all `LazyColumn` screens (`AiChatScreen`, `AiChatModalSheet`, `DuaLibraryScreen`, `QuranListScreen`, `QuranReaderScreen`) use stable `key` parameters.
- Marked `HomeUiState`, `LibraryUiState`, `SettingsUiState`, and `DuaPlaybackState` with `@Immutable`.
- Confirmed screens use `collectAsStateWithLifecycle` (no plain `collectAsState()`).

### 4. Data & Room Database
- Added Room indices on `duas(audioType)`, `duas(isVerified)`, `duas(isFavorite)`, and `duas(verificationStatus)` alongside existing indices (`category`, `contentHash`, `quranRef`).
- Added `MIGRATION_8_9` (DB v8 → v9) to add and backfill `audioType` (`REAL`, `AI_TTS`, `NONE`) and create the new indices.
- Explicitly enabled `RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING` (WAL) on `AdaptiveDuaDatabase`.

### 5. Networking
- Consolidated all 5 `OkHttpClient.Builder()` sites (`DuaSource`, `UmmahApiClient`, `OpenAiCompatibleProvider`, `BackgroundRepository`, `DuaRepository`) onto a single shared singleton `SourceHttpHelper.sharedClient()` with:
  - 16 MB disk HTTP `Cache` (`cacheDir/http_cache`)
  - 15 s connect/read/write/call timeouts
  - `retryOnConnectionFailure(true)`

### 6. Battery & Background Work
- Single periodic rotation worker (`"dua_rotation"`) with `setRequiresBatteryNotLow(true)` and zero network constraint.
- Updated `ensureUmmahApiSyncScheduled` to require `NetworkType.UNMETERED` + `setRequiresBatteryNotLow(true)` (matching `ensureWeeklyCatalogSyncScheduled`).
- Audio foreground service (`DuaPlaybackService`) runs only during active playback and calls `stopSelf()` when stopped/idle; no wake locks or polling loops are used.

### 7. Widget & Memory
- Added an in-memory `LruCache<String, Bitmap>` (max 6 entries) in `AdaptiveDuaGlanceWidget` keyed by rendered dimensions, background style, alpha, corner radius, and baked-corner flag to avoid redrawing identical backgrounds on every `provideGlance`.
- Added fingerprint-based skip-update logic in `WidgetUpdater.updateAllWidgets(context, force = false)` so duplicate updates with unchanged dua, reaction, config, playing state, and `useAiVoiceFallback` setting do not trigger redundant `updateAll` calls.
- Kept existing `inSampleSize` downsampling for photo backgrounds and bounded pixel/byte caps for widget bitmaps.

## Measurement Notes (Device-Only Items)
Because this cloud build environment has no Android Emulator or ADB-connected device:
- **Macrobenchmark & real-device Baseline Profile generation** (`BaselineProfileRule` + `StartupTimingMetric` / `FrameTimingMetric`) cannot be executed here and should be run against a physical mid-range device before Play release to confirm `< 1.5 s` cold start and `< 16 ms` frame times and refresh `app/src/main/baseline-prof.txt`.
- **LeakCanary** heap-dump verification and live **StrictMode** logcat inspection require an interactive device run on a debug build.
- **Release APK size** should be compared before/after R8 using `apksigner` / `ls -lh app/build/outputs/apk/release/` once release signing keys (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) are provided.
