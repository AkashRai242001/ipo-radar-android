# IPO Radar (Personal Local Android App)

A minimalist, serverless, local-only Android app (Kotlin + Jetpack Compose + Material 3) that monitors **Indian Mainboard IPOs (NSE/BSE)** using **Gemini + Google Search grounding**, scores each IPO deterministically on-device using the `ipo-listing-flip-analyzer` rubric, and sends local push notifications for **every new IPO (including SKIP & AVOID)** during **Mon–Fri, 10:30 AM – 2:30 PM IST**.

Tap any notification to jump directly to the verdict card explaining **why to apply or why not to apply**, score breakdown, GMP source spread, day-wise trend sparkline, and clickable citations.

---

## No Android Studio Needed — Build APK on GitHub

This project includes a ready-to-run GitHub Actions workflow (`.github/workflows/build-apk.yml`) that:
1. Sets up JDK 17 + Android SDK API 36 + Gradle 9.3.1 (no `gradlew` jar needed locally).
2. Runs all unit tests (`IpoScorerTest` with all 7 rubric calibration cases + `ScheduleCalculatorTest`).
3. Builds `IpoRadar-debug.apk` and uploads it as a downloadable artifact for 30 days.

### Push from VS Code to GitHub (4 commands)
1. Create a **new empty Private repository** on GitHub (e.g. `ipo-radar-android`).
2. Open the `ipo-radar-android` folder in VS Code and open the integrated terminal:
   ```bash
   git init
   git add .
   git commit -m "Initial IPO Radar Android app"
   git branch -M main
   git remote add origin https://github.com/<YOUR-USERNAME>/ipo-radar-android.git
   git push -u origin main
   ```
3. On GitHub, open the **Actions** tab → click the running **Build IPO Radar APK** workflow → once green, download **`IpoRadar-debug-apk`**.
4. Unzip `IpoRadar-debug.apk` on your Android phone, tap it, allow "Install unknown apps" for your Files app, and install.

---

## First-Time Phone Setup
1. Open **IPO Radar** → allow notifications when prompted.
2. Tap the **Settings** gear icon → paste your **Gemini Pro API key**.
   - Encrypted locally on your phone with **Google Tink (`AES256_GCM`) + Android Keystore** inside Preferences DataStore.
   - Auto-backup is disabled so restored backups never break the hardware keyset.
   - **Never commit your API key to GitHub.**
3. Choose your model:
   - `gemini-3.1-pro-preview` (default — paid tier, deep search/reasoning)
   - `gemini-4-hydrogen` (fast — free tier available; check Google Search grounding billing terms)
   - `gemini-4-carbon`, `gemini-4-neon`, `gemini-3.8-flash`, or enter a custom model ID override.
4. Confirm defaults:
   - **Auto-check:** Mon–Fri, `10:30 AM, 12:30 PM & 2:30 PM IST` (switchable to `2x/day` or `Hourly 10:30–14:30 IST`).
   - **Scope:** Mainboard only (toggle **Include SME IPOs** anytime if you want SME later).
   - **Alerts:** Notify for ALL verdicts (`STRONG APPLY`, `APPLY`, `BORDERLINE`, `SKIP`, `AVOID`).
5. Tap **Test Alert** in Settings to preview a sample AVOID notification (Mahanadi Coalfields calibration case) without spending API quota, then tap **Scan Now** on the home screen.

---

## Tech Stack
- Kotlin (built-in via AGP `9.1.1`) + Jetpack Compose (Material 3, BOM `2026.02.01`)
- Room `2.7.0` (KSP `2.3.5`) for local IPO snapshots & notification deduplication
- WorkManager `2.11.0` + `BootReceiver` for battery-friendly Mon–Fri IST scheduling
- DataStore Preferences `1.1.7` + Tink Android `1.24.0` for hardware-backed API key encryption
- OkHttp `5.3.2` calling Gemini REST `v1beta/models/{model}:generateContent` with `google_search` grounding

## Disclaimer
Analysis tool only — not SEBI-registered investment advice. Always recheck live GMP and final-day QIB subscription before applying.
