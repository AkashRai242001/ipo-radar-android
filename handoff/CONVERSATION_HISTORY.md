# Conversation History — IPO Radar Android App

Date: December 20, 2026 (IST)
Context: Planning and generating a personal local Android IPO suggestion app powered by Gemini + the user's `ipo-listing-flip-analyzer` skill, ready to continue in VS Code with Antigravity and push to GitHub.

---

## Turn 1 — User

I want to build an local android app only for me in my phone
1. This app is generally for IPO suggestion
2. Features:
  1. The app will have a LLM thinking brain such as GPT, Claude, Gemini which will search the IPO which is allegible to apply
  2. It should able to gather the data from all the internet about the IPO
  3. It should able to send me alert notification on my phone about the stock and suggest me is this alligble to apply or not
  4. Should be modern and minimilistic and lite app
  5. I have attached the skill and techniques that should be followed whenever there is stock come for application
  6. Whenever there is new stock comes for apply, app should be able to analyze and send notification on the phone when the user click the app's notification it should see the verdict and why we should not apply for that
3. I have written overall requirements, but if need any question or anything from me let me know
4. Also i want push this on github also

Attachments provided by user:
- `ipo-listing-flip-analyzer.md` (saved in `docs/reference-skill/ipo-listing-flip-analyzer.md`)
- `ipo-listing-flip-analyzer.skill` (saved in `docs/reference-skill/ipo-listing-flip-analyzer.skill`)

---

## Turn 1 — Assistant

Proposed a 100% local, serverless Android architecture splitting live web research (LLM with web search grounding) from deterministic scoring (`IpoScorer.kt` porting the exact 0–100 rubric, 7 hard overrides, and confidence tiers):
- **UI:** Kotlin + Jetpack Compose (Material 3) with 3 minimal screens (Home IPO Radar, Verdict Detail deep-link target, Settings).
- **Storage:** Room DB for offline caching and alert deduplication + encrypted local API key storage.
- **Background Monitor:** Android `WorkManager` + `NotificationManager` deep linking into the verdict screen.
- **Build & GitHub:** Standard Gradle project + GitHub Actions CI workflow to compile downloadable APKs without requiring local Android Studio.

Asked 4 clarifying questions:
1. Which LLM provider API key the user already has (Gemini / OpenAI / Claude).
2. Whether to notify on every new IPO (including SKIP/AVOID) and preferred IST auto-check times.
3. Whether to track Mainboard + SME or Mainboard only, and default `max_slots`.
4. Local build tools available (Android Studio / VS Code / Git / GitHub Actions).

---

## Turn 2 — User

1. Yes i have API key of gemini Pro
2. I want every new IPO including SKIP/AVOID
  1. auto check time 10:30 AM to 2:30 PM Mond - Friday
3. For now It should track only MainBoard
4. Currently i have Vscode, Git, but don't have Android Studio

---

## Turn 2 — Assistant

Generated the complete 52-file Kotlin + Jetpack Compose Android project (`ipo-radar-android/`) tailored to all four answers:
- **Gemini Pro + Google Search grounding** (`GeminiResearchProvider.kt`, `GeminiPromptBuilder.kt`) with model presets (`gemini-3.1-pro-preview` default, `gemini-4-hydrogen`, `gemini-4-carbon`, `gemini-4-neon`, `gemini-3.8-flash`, custom override), `thought` token skipping, balanced JSON parsing, and `groundingChunks` source merging.
- **Deterministic rubric port** (`IpoScorer.kt`) + unit tests (`IpoScorerTest.kt`) covering all 7 calibration cases from Section 13 of `ipo-listing-flip-analyzer.md`.
- **Mon–Fri, 10:30 AM – 2:30 PM IST scheduling** (`ScheduleCalculator.kt`, `ScanScheduler.kt`, `IpoScanWorker.kt`, `BootReceiver.kt`, `ScheduleCalculatorTest.kt`).
- **Notifications for all verdicts including SKIP & AVOID** (`NotificationHelper.kt`) deep-linking into `DetailScreen.kt` with a dedicated **"Why NOT to apply"** / **"Why to apply"** breakdown card.
- **Mainboard-only default** enforced in both prompt and `IpoRepository.kt` (SME toggleable in Settings).
- **Hardware-backed encrypted API key storage** (`SettingsStore.kt` using Preferences DataStore + Google Tink `AES256_GCM` + Android Keystore, with `allowBackup="false"`).
- **GitHub Actions cloud APK build** (`.github/workflows/build-apk.yml`) so the user can edit in VS Code, push via Git, and download `IpoRadar-debug.apk` from GitHub Actions without Android Studio.

---

## Turn 3 — User

Create a tar or zip file of all these and all the conversation because i want to share the chat and history and what we have done till now to antigravity installed in my vs code, i have github account and also git i will continue my work from there only

---

## Turn 3 — Assistant (Current Package)

Bundled the entire `ipo-radar-android/` project (all 52 code/config/workflow files), the original skill reference files (`docs/reference-skill/`), `handoff/ANTIGRAVITY_HANDOFF.md`, and `handoff/CONVERSATION_HISTORY.md` into a single ready-to-unzip archive: `ipo-radar-android-handoff.zip`.
