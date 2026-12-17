# Adaptive Dua

**Adaptive Dua** is a native Android application built with Kotlin, Jetpack Compose, Material 3, Jetpack Glance, Room, DataStore, and WorkManager. It provides verified Islamic duas (supplications) with context-aware adaptive recommendations, local preference learning, full Jetpack Glance home screen widget customization, and optional user-configured OpenAI-compatible AI reasoning with strict religious-content integrity safeguards.

---

## Table of Contents

1. [Project Overview](#project-overview)
2. [Requirements](#requirements)
3. [Architecture](#architecture)
4. [Project Structure](#project-structure)
5. [Screen Descriptions](#screen-descriptions)
6. [Design System and Exact Colors](#design-system-and-exact-colors)
7. [Dependencies](#dependencies)
8. [Widget Implementation](#widget-implementation)
9. [AI Architecture](#ai-architecture)
10. [API Configuration](#api-configuration)
11. [Database Schema](#database-schema)
12. [Recommendation Logic](#recommendation-logic)
13. [Feedback Learning](#feedback-learning)
14. [Security and Privacy](#security-and-privacy)
15. [Verified Content & Import Mechanism](#verified-content--import-mechanism)
16. [Build Instructions](#build-instructions)
17. [Testing](#testing)
18. [GitHub Actions](#github-actions)
19. [Known Limitations](#known-limitations)
20. [Completed and Pending Tasks](#completed-and-pending-tasks)
21. [Changelog](#changelog)

---

## Project Overview

Adaptive Dua combines a calm, minimalist spiritual interface (in Bengali, Arabic, and English) with real Android Home Screen widgets powered by Jetpack Glance. The app recommends verified duas based on local time of day, day of week, user-defined routine/context, and personal feedback signals (Like, Dislike, Favorite), while keeping full manual control in the user's hands.

Core principles:
- **Zero fabricated religious content**: Only expert-reviewed, source-verified duas may be marked verified. AI never generates, edits, or invents Arabic text, translations, or Hadith/Quran references.
- **Offline-first & low API cost**: All time-based scoring, repetition avoidance, feedback learning, random intervals, and widget refreshes execute locally without network calls. An external AI API is purely optional and strictly selects from existing verified Dua IDs.
- **User control & privacy**: No account or registration required. Manual overrides always take priority over adaptive suggestions. User-supplied API keys are encrypted locally using Android Keystore AES-256-GCM.

---

## Requirements

- **Min SDK**: 24 (Android 7.0)
- **Target / Compile SDK**: 36
- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3 + Jetpack Glance
- **Local Storage**: Room (SQLite via KSP) + Preferences DataStore
- **Background Work**: WorkManager
- **Networking**: Retrofit + OkHttp + Moshi
- **Typography**: Inter (English), Noto Sans Bengali (Bengali), Noto Naskh Arabic (Arabic with RTL support)

---

## Architecture

The project follows **Clean MVVM (Model–View–ViewModel)** with unidirectional data flow:

- **UI Layer (`ui/`)**: Stateless/state-driven Jetpack Compose screens (`HomeScreen`, `WidgetCustomizeScreen`, `DuaLibraryScreen`, `DuaDetailSheet`, `SettingsScreen`) observing `StateFlow` via `collectAsStateWithLifecycle()`.
- **Navigation (`ui/navigation/`)**: Type-safe Navigation Compose (`@Serializable` route keys) connecting Home, Widget Customization, Dua Library, and Settings, with single-activity edge-to-edge layout.
- **Presentation Layer (`ui/viewmodel/`)**: ViewModels coordinate repositories, recommendation engine, AI provider, and widget state updates.
- **Domain / Engine Layer (`domain/`)**:
  - `RecommendationEngine`: Deterministic local context-aware scorer (time slot, day/Friday, user routine & personal context, category preferences, feedback scores, repetition penalty).
  - `AdaptiveContextBuilder`: Compacts local state into minimal token prompts for optional AI selection.
  - `AIProvider` & `OpenAiCompatibleProvider`: Modular interface supporting OpenAI-compatible Chat Completions endpoints with strict ID validation against Room.
  - `BackgroundIntervalEngine`: Calculates adaptive random intervals and respects Android battery/background policies.
- **Data Layer (`data/`)**:
  - `local/db/`: Room entities, DAOs, database, and verified seed + JSON importer.
  - `local/prefs/`: DataStore repositories for theme, widget configuration, AI settings, and personal context.
  - `security/`: Android Keystore `KeyStoreCryptoManager` for encrypting/decrypting user-supplied API keys.
  - `repository/`: `DuaRepository`, `RecommendationRepository`, `SettingsRepository`.
- **Widget & Worker Layer (`widget/`, `worker/`)**:
  - `AdaptiveDuaGlanceWidget` & `AdaptiveDuaWidgetReceiver`: Real Jetpack Glance AppWidget supporting Small, Medium, Large responsive layouts and direct action callbacks (Like, Dislike, Favorite, Refresh, Open App).
  - `WidgetUpdateWorker`: Periodic and adaptive interval WorkManager tasks.

---

## Project Structure

```text
app/src/main/java/com/example/
├── AdaptiveDuaApplication.kt
├── MainActivity.kt
├── data/
│   ├── local/
│   │   ├── db/
│   │   │   ├── AdaptiveDuaDatabase.kt
│   │   │   ├── DuaDao.kt
│   │   │   ├── DuaEntity.kt
│   │   │   ├── FeedbackDao.kt
│   │   │   ├── FeedbackEntity.kt
│   │   │   ├── PreferenceProfileEntity.kt
│   │   │   ├── RecommendationHistoryEntity.kt
│   │   │   └── VerifiedDuaImporter.kt
│   │   └── prefs/
│   │       ├── UserPreferencesRepository.kt
│   │       └── WidgetConfig.kt
│   ├── remote/
│   │   ├── AIProvider.kt
│   │   ├── OpenAiCompatibleProvider.kt
│   │   └── OpenAiDtos.kt
│   ├── repository/
│   │   ├── DuaRepository.kt
│   │   └── RecommendationRepository.kt
│   └── security/
│       └── KeyStoreCryptoManager.kt
├── domain/
│   ├── model/
│   │   ├── ContextTimeSlot.kt
│   │   └── RecommendationResult.kt
│   └── recommendation/
│       ├── BackgroundIntervalEngine.kt
│       └── RecommendationEngine.kt
├── ui/
│   ├── components/
│   │   ├── DuaCardArtwork.kt
│   │   └── WidgetPreviewCard.kt
│   ├── navigation/
│   │   └── AppNavGraph.kt
│   ├── screens/
│   │   ├── DuaLibraryScreen.kt
│   │   ├── HomeScreen.kt
│   │   ├── SettingsScreen.kt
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
   - Top bar with Adaptive Dua emerald mosque emblem, app title, and Settings action.
   - Misty dawn mosque hero banner fading softly into the surface background.
   - Context-aware Bengali greeting (`আসসালামু আলাইকুম`) and contextual prompt.
   - Recommended Dua Hero Card with twilight mountain backdrop, crescent indicator, RTL Arabic text, Bengali title, pronunciation, meaning, optional English translation, pagination dots, and action row (Like, Dislike, Favorite, Refresh, Detail/Next).
   - Full-width primary CTA (`+ হোম স্ক্রিনে উইজেট যোগ করুন`) invoking Android's widget pinning API or showing launcher manual instructions.
   - Three quick-action cards: Customize (`কাস্টমাইজ`), Dua Library (`দোয়া লাইব্রেরি`), and Favorites (`পছন্দের দোয়া`).
2. **Widget Customization (`WidgetCustomizeScreen`)**:
   - Live interactive widget preview at the top with size switcher dots.
   - Segmented pill tabs: Content (`কনটেন্ট`), Design (`ডিজাইন`), and AI (`এআই`).
   - Content controls: Language mode (Arabic+Bengali, Arabic+Bengali+English, Arabic only, etc.), Font family (`Noto Sans Bengali`, `Inter`, `Noto Naskh Arabic`), Font size slider, Content visibility toggles, and Widget size selector (Small / Medium / Large).
   - Design controls: Font weight, text alignment, Arabic font scale, text color swatches, background mode (Gradient, Built-in Scenic, Custom Photo Picker image), corner radius, and transparency sliders.
   - AI controls: Background update mode (AI Recommended, Random, Category-based, Manual), adaptive interval settings, and manual override options.
   - Save button (`সংরক্ষণ করুন`) persisting to DataStore and updating active Glance widgets.
3. **Dua Library (`DuaLibraryScreen`)**:
   - Full collection of verified duas with search bar, category filter chips, Favorites filter toggle, and JSON Verified Pack Import/Export controls.
   - Selecting any dua opens a detailed bottom sheet / view showing full RTL Arabic text, Bengali pronunciation, Bengali meaning, English translation, source reference, verification badge, and a "Pin to Widget Now" manual override button.
   - Clean empty state when no verified duas match or after clearing user-imported packs.
4. **Settings (`SettingsScreen`)**:
   - **AI API Configuration**: Protocol selector, Base URL, Model Name, encrypted API Key entry, Save, Edit, Delete, Test Connection button, and clear client-side key security notice.
   - **Adaptive AI Controls**: Enable/Disable AI, Enable/Disable Personalization, Background Mode selection, AI cooldown & token cap info.
   - **Personal Context**: User routine notes (e.g., sleep schedule, study/work hours, travel) and context tags used by the recommendation engine.
   - **Theme Settings**: Light, Dark, or System default theme selector.
   - **Learning & Data Management**: View learned category scores, reset learned preference profile, clear personal context, import verified dua JSON pack.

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
- Coil Compose (`io.coil-kt:coil-compose:2.7.0`) for user-picked custom widget images
- Robolectric + Compose UI Test + Coroutines Test for JVM testing

---

## Widget Implementation

Implemented via `AdaptiveDuaGlanceWidget : GlanceAppWidget` and `AdaptiveDuaWidgetReceiver : GlanceAppWidgetReceiver`:
- Uses `SizeMode.Responsive` for **Small** (`110.dp x 110.dp`), **Medium** (`250.dp x 110.dp`), and **Large** (`250.dp x 220.dp`) launcher sizes so launcher resizing smoothly adapts layout density.
- Reads persisted `WidgetConfig` from DataStore and the active recommended/pinned Dua from Room/DataStore.
- Downsamples background scenic or custom bitmaps safely within `RemoteViews` memory limits (`<= 6 * W * H` bytes) using `RGB_565` before `provideContent`.
- Supports interactive `ActionCallback` buttons on the Home Screen widget: **Like**, **Dislike**, **Favorite**, **Refresh**, and **Open App / More**.
- Supports in-app widget pinning on Android 8.0+ (`AppWidgetManager.requestPinAppWidget`) with a clear fallback instruction dialog if the launcher does not support pinning.

---

## AI Architecture

Adaptive Dua uses a **Hybrid Local-First + Optional Compact AI** pipeline:
1. **Local Deterministic Engine (Default & Fallback)**: Handles 100% of time-slot detection, feedback learning, repetition suppression, category variety, background mode evaluation, and widget refresh with **zero network tokens**.
2. **Optional AI Enhancement**: Only invoked when AI is enabled, configured with a valid Base URL/API Key/Model, cooldown has elapsed, and the user requests a contextual refresh or complex context reasoning (e.g., interpreting custom routine notes).
3. **Strict Religious Safeguards**:
   - The AI receives only a compact JSON list of existing verified Dua IDs + short category/context tags (never full user history).
   - Prompts strictly require returning `{"selectedDuaId": "...", "reason": "..."}` with `max_tokens = 96`.
   - Every returned `selectedDuaId` is validated against Room (`duaDao.getVerifiedDuaById(id)`). Invalid or unverified IDs are discarded and handled by the local engine.
   - AI output never modifies Arabic text, Bengali pronunciation, Bengali meaning, English translation, or Hadith/Quran references.

---

## API Configuration

- Protocol: `OpenAI-Compatible Chat Completions` (`POST {baseUrl}/chat/completions`)
- User-configurable fields: Protocol, Base URL, API Key, Model Name.
- No hardcoded URLs, API keys, or model names exist in source code.
- Input validation: Base URL must use `https://` (or `http://localhost` / `10.0.2.2` only when testing local models), valid path construction, HTTP status check, and strict Moshi JSON parsing.
- **Test Connection** sends a minimal 8-token verification request and reports connection status without logging or exposing the API key.
- **Client-side API key limitation**: Storing a user-supplied API key on a mobile device—even encrypted with Android Keystore—means the key resides on the user's device and is decrypted in memory at request time. Users should use scoped/rate-limited keys with spending caps.

---

## Database Schema

Room Database (`adaptive_dua.db`, version 1):
1. **`duas`**:
   - `id: String` (PK), `titleBn: String`, `titleEn: String`, `arabicText: String`, `bengaliPronunciation: String`, `bengaliMeaning: String`, `englishTranslation: String`, `sourceReference: String`, `category: String`, `contextTags: String` (comma-separated tags), `isVerified: Boolean`, `verificationNote: String`, `isFavorite: Boolean`, `createdAt: Long`
2. **`feedback_events`**:
   - `id: Long` (PK auto), `duaId: String` (indexed), `actionType: String` (`LIKE`, `DISLIKE`, `FAVORITE`, `UNFAVORITE`, `SKIP`), `timeSlot: String`, `timestamp: Long`
3. **`recommendation_history`**:
   - `id: Long` (PK auto), `duaId: String` (indexed), `timeSlot: String`, `source: String` (`LOCAL`, `AI`, `MANUAL`), `reason: String`, `timestamp: Long`
4. **`preference_profile`**:
   - `category: String` (PK), `score: Double`, `likeCount: Int`, `dislikeCount: Int`, `lastUpdated: Long`

---

## Recommendation Logic

The local `RecommendationEngine` computes a weighted score for every verified dua:
- **Time Slot & Context Alignment**: Matches current local time (`MORNING`, `AFTERNOON`, `EVENING`, `NIGHT`) and day (`FRIDAY` / weekend) against dua `contextTags`. E.g., late-night / bedtime routine boosts `sleep`/`night` tags without assuming time alone dictates user activity.
- **Personal Context Keyword Matching**: Matches user-entered routine/context keywords (e.g., "study", "travel", "sleep", "work", "ঘুম", "ভ্রমণ", "কাজ") against dua `contextTags` and categories.
- **Category Preference Score**: Adds learned weight from `preference_profile`.
- **Repetition Suppression & Variety**: Applies a recency decay penalty to recently shown duas and recently shown categories in `recommendation_history`.
- **Manual Priority**: Manually pinned/selected duas override automatic selection until refreshed or expired.

---

## Feedback Learning

- **Like**: Increments category preference score (`+0.35`, clamped) in `preference_profile`, logs `LIKE` event in `feedback_events`.
- **Dislike**: Decrements category preference score (`-0.45`, clamped) and applies a temporary cooldown penalty to the specific dua, logs `DISLIKE` event.
- **Favorite**: Toggles `isFavorite` independently on `duas` without forcing recommendation bias, logs `FAVORITE`/`UNFAVORITE`.
- **Reset Learning**: Clears `preference_profile`, `feedback_events`, and `recommendation_history` cleanly on user request.

---

## Security and Privacy

- **Keystore Encryption**: User API keys are encrypted via AES-256-GCM using a non-exportable `SecretKey` stored in `AndroidKeyStore` (`KeyStoreCryptoManager`), storing only Base64(IV + ciphertext) in DataStore.
- **Zero Key Leakage**: OkHttp logging uses `HEADERS` or redacted mode; Authorization headers and API keys are never logged or included in UI error strings.
- **Minimal Data**: No telemetry, no analytics SDK, no account creation. All personal context and learning data can be cleared in one tap from Settings.

---

## Verified Content & Import Mechanism

To uphold strict religious-content rules:
- The database ships only with a concise set of canonical, verbatim Sahih al-Bukhari / Sahih Muslim / Quran / Sunan Abi Dawud / Ibn Majah duas, each carrying exact source citations.
- **Verified JSON Import**: Users can import additional expert-reviewed JSON files via Android's document picker (`OpenDocument` — zero storage permissions needed). Each entry is validated for non-empty `id`, `arabicText`, `bengaliMeaning`, `sourceReference`, and `isVerified == true`.
- Expected JSON schema:
```json
[
  {
    "id": "dua_custom_01",
    "titleBn": "দোয়ার শিরোনাম",
    "titleEn": "Dua Title",
    "arabicText": "...",
    "bengaliPronunciation": "...",
    "bengaliMeaning": "...",
    "englishTranslation": "...",
    "sourceReference": "Sahih al-Bukhari XXXX",
    "category": "Morning",
    "contextTags": "morning,gratitude",
    "isVerified": true,
    "verificationNote": "Source-verified by ..."
  }
]
```

---

## Build Instructions

1. Ensure JDK 17+ and Android SDK (API 36) are configured (`ANDROID_SDK_ROOT`).
2. Build debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
3. Run unit and Robolectric tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. Run Android Lint:
   ```bash
   ./gradlew :app:lintDebug
   ```

---

## Testing

- **Unit Tests**: `RecommendationEngineTest`, `BackgroundIntervalEngineTest`, `VerifiedDuaImporterTest`, `OpenAiCompatibleProviderTest` (using MockWebServer / fakes).
- **Robolectric Tests**: `AdaptiveDuaDatabaseTest`, `KeyStoreCryptoManagerTest`, `AdaptiveDuaAppRobolectricTest` verifying Room persistence, preference learning, UI navigation, and widget receiver behavior on JVM (`@Config(sdk = [36])`).

---

## GitHub Actions

Workflow defined in `.github/workflows/android-build.yml`:
- Runs on `push` and `pull_request` to `main` (plus `workflow_dispatch`).
- Sets up JDK 21 (Temurin), Android SDK 36 (`android-actions/setup-android@v3`), Gradle caching, and restores `debug.keystore` from `debug.keystore.base64` when missing.
- Executes `./gradlew :app:testDebugUnitTest` (with `2048m` test heap and full test logging), `./gradlew :app:lintDebug`, and `./gradlew :app:assembleDebug`, piping full logs into `ci-logs/`.
- Supports optional signed release APK build when GitHub Secrets (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_PASSWORD`) are configured.
- Includes an `if: always()` diagnostic log collector that parses JUnit XML test failures and Gradle error tails into `$GITHUB_STEP_SUMMARY` and uploads `ci-error-and-test-logs` artifacts.

---

## Known Limitations

- **Client-side API key storage**: Even with Android Keystore AES-256-GCM encryption, any API key used directly by a client app must be decrypted in device memory when making requests.
- **Background widget update timing**: Android WorkManager enforces a 15-minute minimum periodic interval and applies Doze / App Standby Bucket throttling; exact wall-clock widget update times cannot be guaranteed by the OS.
- **Widget font rendering**: Android `RemoteViews` (used by Jetpack Glance) restricts arbitrary custom `.ttf` Typeface injection on `Text` without pre-rendered bitmaps; Glance widgets use clean system sans-serif/Arabic shaping while in-app UI and live preview render `Inter`, `Noto Sans Bengali`, and `Noto Naskh Arabic` directly.
- **Launcher pinning support**: Some third-party Android launchers do not support `AppWidgetManager.requestPinAppWidget()`; the app detects this and shows step-by-step manual placement instructions.

---

## Completed and Pending Tasks

### Completed
- [x] Project specification & architecture documentation (`README.md`)
- [x] Project setup, dependencies, bundled fonts (`Inter`, `Noto Sans Bengali`, `Noto Naskh Arabic`), and custom adaptive launcher icon
- [x] Material 3 design system (`Color.kt`, `Theme.kt`, `Type.kt`) and type-safe Navigation Compose (`AppNavGraph.kt`)
- [x] Room database (`AdaptiveDuaDatabase`), verified canonical seed data (`VerifiedSeedDuas`), and pure-Kotlin JSON import validator (`VerifiedDuaImporter`)
- [x] DataStore preferences (`UserPreferencesRepository`) and Android Keystore AES-256-GCM encryption (`AndroidKeyStoreCryptoManager`)
- [x] Local Adaptive Recommendation Engine (`RecommendationEngine`) & Learning System (`DuaRepository`)
- [x] Modular OpenAI-compatible AI Provider (`OpenAiCompatibleProvider`) with verified ID enforcement, cooldown, and deduplication
- [x] Home, Widget Customization, Dua Library (with detail sheet), and Settings screens
- [x] Jetpack Glance Home Screen Widgets (`AdaptiveDuaGlanceWidget`, `AdaptiveDuaWidgetReceiver`, `WidgetActions`, `WidgetPinHelper`)
- [x] WorkManager background interval scheduler (`WidgetRefreshScheduler`, `WidgetUpdateWorker`, `BackgroundIntervalEngine`)
- [x] GitHub Actions CI workflow (`.github/workflows/android-build.yml`) with JDK 21, SDK 36 setup, keystore restore, and diagnostic error logging
- [x] Unit + Robolectric tests (`RecommendationEngineTest`, `VerifiedDuaImporterTest`, `OpenAiCompatibleProviderTest`, `ExampleRobolectricTest`, `ExampleUnitTest`) and build verification

### Pending
- [ ] On-device physical launcher widget resize & pin verification on target OEM launchers (not runnable in headless container without ADB/emulator)

---

## Changelog

### v1.0.1 (CI Fix & Error Log System)
- Updated `.github/workflows/android-build.yml` to use JDK 21, configure Android SDK 36 & licenses, restore `debug.keystore` from `debug.keystore.base64`, and collect structured CI error/test logs into `$GITHUB_STEP_SUMMARY` and `ci-error-and-test-logs` artifacts.
- Updated `app/build.gradle.kts` `testOptions.unitTests` with `maxHeapSize = "2048m"` and `TestExceptionFormat.FULL` logging.

### v1.0.0 (Verified Build & Test Pass)
- Implemented complete Adaptive Dua Android application in Kotlin, Jetpack Compose, Material 3, Jetpack Glance, Room, DataStore, WorkManager, and Retrofit/OkHttp/Moshi.
- Generated custom emerald mosque dome adaptive launcher icon (`ic_adaptive_dua_logo`) and scenic UI artwork (`img_hero_mosque_dawn`, `img_widget_twilight`), plus bundled `Inter`, `Noto Sans Bengali`, and `Noto Naskh Arabic` fonts in `res/font/`.
- Verified `./gradlew :app:testDebugUnitTest` (14/14 unit and Robolectric tests passing) and `compile_applet` Debug APK build.

