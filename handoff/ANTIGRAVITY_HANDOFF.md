# Antigravity Handoff Brief — IPO Radar Android App

Use this file to orient Antigravity (in VS Code) immediately so you can continue building, testing, pushing to GitHub, and compiling your APK without repeating context.

## 1. Project Goal
Build a **personal, 100% local, serverless Android app** ("IPO Radar") for the user's own phone that:
- Uses **Gemini Pro API** with **Google Search grounding** to discover currently open and upcoming **Indian Mainboard IPOs (NSE/BSE)** and fetch live GMP quotes (3+ independent trackers), day-wise GMP history, stage-adjusted subscription numbers, anchor details, issue structure, and fundamentals.
- Runs the user's exact **`ipo-listing-flip-analyzer` rubric** deterministically on-device (`IpoScorer.kt`) so scoring arithmetic, median GMP, source spread, confidence tiers, and all 7 hard overrides never drift.
- Checks automatically on a battery-friendly schedule during **Monday–Friday, 10:30 AM – 2:30 PM IST** via Android `WorkManager` + `BootReceiver`.
- Sends a local push notification for **EVERY new IPO — including `SKIP` and `AVOID` verdicts** (plus verdict changes or transitions into Final Day).
- Tapping any notification deep-links straight into `DetailScreen` showing the verdict badge, clear **"Why NOT to apply"** (or **"Why to apply"**) bullets, score breakdown, GMP trend sparkline, ticket/lot math, and clickable citations.
- Minimalist, lightweight Material 3 UI (Jetpack Compose, dark/light theme).

## 2. Confirmed User Preferences & Environment
- **LLM API Key:** User already has a **Gemini Pro API key** (stored locally on the phone via Preferences DataStore + Google Tink `AES256_GCM` + Android Keystore — NEVER commit API keys to GitHub).
- **Notifications:** Alert for **every new IPO**, including `SKIP` and `AVOID`.
- **Auto-check window:** **Mon–Fri, 10:30 AM – 2:30 PM IST** (defaults to 3x/day: 10:30, 12:30, 14:30 IST; switchable in Settings to 2x/day or hourly 10:30–14:30).
- **IPO Scope:** **Mainboard only** for now (SME filtering enforced in both Gemini prompt and `IpoRepository.kt`; SME scoring rubric is still implemented and toggleable in Settings later).
- **Dev Setup:** User has **VS Code + Git + GitHub account**, and **does NOT have Android Studio installed**. Therefore the app is built in the cloud via **GitHub Actions** (`.github/workflows/build-apk.yml`) which runs unit tests and outputs a downloadable `IpoRadar-debug.apk` artifact.

## 3. Current Project Status (What Is Already Built)
All 52 Android project files are generated and ready inside this directory (`ipo-radar-android/`):
- **Gradle & CI:**
  - `gradle/libs.versions.toml` (AGP `9.1.1`, Kotlin `2.2.10` built-in, KSP `2.3.5`, Compose BOM `2026.02.01`, Room `2.7.0`, WorkManager `2.11.0`, DataStore `1.1.7`, Tink `1.24.0`, OkHttp `5.3.2`)
  - `.github/workflows/build-apk.yml` (JDK 17, Android SDK API 36 / Build Tools `36.0.0`, Gradle `9.3.1`, unit tests + APK upload)
- **Domain Layer (`app/src/main/java/com/iporadar/app/domain/`):**
  - `Models.kt` — data models, verdicts, stages, `ScanSettings` (preset models: `gemini-3.1-pro-preview` default, `gemini-4-hydrogen`, `gemini-4-carbon`, `gemini-4-neon`, `gemini-3.8-flash`, plus custom model ID override)
  - `IpoScorer.kt` — full deterministic port of `docs/reference-skill/ipo-listing-flip-analyzer.md`
  - `ScheduleCalculator.kt` — exact `Asia/Kolkata` Mon–Fri 10:30 AM–2:30 PM IST slot calculator
- **Data Layer (`app/src/main/java/com/iporadar/app/data/`):**
  - `local/` — Room (`IpoDatabase`, `IpoDao`, `IpoEntity` + `ScanMetaEntity`) and Tink-encrypted `SettingsStore`
  - `remote/` — Pluggable `IpoResearchProvider` interface + `GeminiPromptBuilder` + `GeminiResearchProvider` (calls `v1beta/models/{model}:generateContent` with `google_search` tool, strips `thought` parts, extracts balanced JSON, merges `groundingChunks` URLs)
  - `repository/IpoRepository.kt` — orchestrates scan, Mainboard filtering, deduplication/change detection for alerts, plus offline Mahanadi Coalfields sample test case
- **Workers & Notifications (`app/src/main/java/com/iporadar/app/worker/`):**
  - `NotificationHelper.kt`, `ScanScheduler.kt`, `IpoScanWorker.kt`, `BootReceiver.kt`
- **UI (`app/src/main/java/com/iporadar/app/ui/`):**
  - `MainActivity.kt`, `MainViewModel.kt`, `theme/Theme.kt`, `components/CommonComponents.kt`, `screens/HomeScreen.kt`, `screens/DetailScreen.kt`, `screens/SettingsScreen.kt`
- **Unit Tests (`app/src/test/java/com/iporadar/app/`):**
  - `IpoScorerTest.kt` — verifies all 7 historical calibration cases from Section 13 of the skill rubric + override tests
  - `ScheduleCalculatorTest.kt` — verifies IST weekday/weekend scheduling logic
- **Reference Skill:**
  - `docs/reference-skill/ipo-listing-flip-analyzer.md` & `ipo-listing-flip-analyzer.skill`

## 4. Important Verification Note (Not Yet Compiled)
This codebase was generated cleanly without running Gradle inside the chat environment. **Immediate next steps for Antigravity:**
1. Initialize git in `ipo-radar-android/`, create/connect a **Private** GitHub repository, and push to `main`.
2. Trigger/watch the **Build IPO Radar APK** GitHub Actions workflow.
3. Inspect the Actions log:
   - Verify `gradle testDebugUnitTest` passes all calibration & schedule tests.
   - Verify `gradle assembleDebug` compiles cleanly; fix any transitive dependency, KSP/AGP 9.1.1, Compose, or Tink API mismatch if the compiler reports one.
4. Download `IpoRadar-debug-apk` from the workflow artifact, install on phone, enter the Gemini API key in Settings, test the offline **Test Alert** button, and run a live **Scan Now**.
5. Optional future enhancements (only if requested by the user):
   - Add OpenAI / Claude implementations of `IpoResearchProvider` alongside Gemini.
   - Add a manual IPO lookup/search bar ("analyze this specific IPO name/symbol").
   - Add a signed Release APK workflow using GitHub Secrets.
