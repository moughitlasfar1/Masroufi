# Masroufi (`v1.7.0`)

**Masroufi** is a fast, offline-first, privacy-focused personal finance, pay-cycle budgeting, Moroccan fiscal planning, and credit simulation Android app built with Kotlin and Jetpack Compose (**Material 3 Expressive**). Designed for everyday money management in Morocco, it supports **Français**, **العربية** (full RTL), **الدارجة المغربية**, and **English** with exact integer-centime Moroccan Dirham (`DH` / `MAD`) arithmetic.

Available in two cleanly isolated build flavors:
- **`play` (Google Play)**: Full local-first experience plus optional Google Sign-In (`CredentialManager`), Zero-Tap Sign-In Restoration (`RestoreCredential`), Cloud Firestore sync, Firebase App Check (`PlayIntegrity`), and on-device ML Kit Receipt OCR.
- **`foss` (F-Droid / IzzyOnDroid)**: 100% open-source build with **zero** Firebase, GMS, Google Identity, or ML Kit dependencies (`allowBackup="false"`, reproducible APK metadata stripped).

---

## Key Features

### Adaptive Home (`Accueil`) & Material 3 Expressive UI
- **3-Level Tonal Design System (Dark & Light)**: High-contrast tonal hierarchy (`#0B0F14` → `#131922` → `#1B2330` in Dark; `#F6F8FB` → `#FFFFFF` → `#EEF2F7` in Light), semantic Emerald / Amber / Muted Crimson financial states, tabular numerals (`tnum`) across all DH figures, percentages, and countdowns, and clean Sentence case typography.
- **100% On-Device 4-Slot Adaptive `Accueil` (`AdaptiveHomeEngine`)**:
  1. **Adaptive Hero Card (`HomeMood`)**: Reflects real pay-cycle state (`DEFICIT`, `CAUTION`, `HEALTHY`, plus payday `J+1..J+3` awareness) with embedded `Revenu | Dépenses | Reste cycle` metrics.
  2. **Action Queue**: Surfaces pending bank notifications, overdue bills, and suspected duplicates—auto-collapsing cleanly when empty.
  3. **Top-3 Scored Modules**: Dynamically surfaces the 3 highest-priority modules with spring transitions, customizable via the TopAppBar **Pin** sheet (`Pin`, `Auto`, `Hide` per module).
  4. **Compact Recent Activity**: Displays the 3 latest operations inline with one-tap navigation to full activity.
- **Integrated Floating Bottom Dock & Adaptive Rail**:
  - Center **`+` Quick-Add CTA** integrated directly into the floating bottom bar (and navigation rail on tablets/foldables) with zero content overlap.
  - **Tap `+`** for instant 5-second expense entry; **long-press `+`** (or tap the Voice chip inside the sheet) for Moonshine walkie-talkie voice dictation.
- **4 Focused Tabs**:
  - **Accueil**: 4-slot adaptive feed with safe-to-spend guidance and live purchase impact preview.
  - **Analyses**: Weekly & monthly cycle hero cards, comparisons, cash-flow forecasts, What-If simulator, and seasonal planners.
  - **Plan**: Grouped into 3 clean sections (**Budget & Comptes**, **Engagements** including recurring rules, goals & bills, and **Outils Maroc**), with compact empty-state activation chips (e.g. `+ Activer une Daret`).
  - **Activité**: Always-visible high-contrast search bar, flat inline date headers for recent 1–3 operation days, swipe actions, offline **CSV & digital PDF** Bank Statement Importer (BCP, CIH, Attijariwafa, BMCE, CFG/SG), and on-device **Receipt OCR** (`play` flavor).

### Budgeting, Splits, Tags & Automation
- **Pay-Cycle Budgeting & Automatic Payday Salary**: Tracks safe-to-spend daily limits around custom paydays (`1..31` with month-end clamping `28/29/30/31`), rollover envelopes, and optional automatic salary crediting into your chosen bank account with zero double-counting.
- **Split Transactions & Custom Tags (`Room v6`)**: Split any expense or income across multiple budget envelopes with exact `Long` centime sum validation, organize operations with reusable custom tags, and search instantly offline via SQLite **FTS4**.
- **Accounts, Loans (`Sellef`) & Rotating Savings (`Daret`)**: Multi-account liquid net worth (cash, bank, mobile wallet), transfers, personal loans, Daret circles, and WhatsApp-ready RTL/LTR PNG share cards with one-tap amount masking (`••••`).

### Fast Capture, Hardware Shortcuts & Local LAN Companion
- **Double-Tap Power / Side Button (`Masroufi +`)**: Opt-in launcher alias (`MasroufiQuickAddLauncherAlias`) toggleable in **Settings** for direct Quick-Add launch.
- **Quick Settings Tiles, Widgets & App Actions**: 3 Quick Settings tiles (*Add Expense*, *Voice*, *Left Today*), customizable home-screen widgets, persistent Quick Capture notification, and Google Assistant App Actions.
- **Multilingual Voice Capture**: Walkie-talkie voice entry supporting Darija, Arabic, French, and English keywords (`qahwa`, `gheda`, `echa`, `dwa`, `khobz`, `طاكسي`, etc.) plus spoken budget queries.
- **On-Device Bank Notification Detection**: Parses Moroccan bank SMS and app notifications (card payments, ATM withdrawals, transfers) locally with OTP/3DS filtering and zero-PII diagnostic logs.
- **Opt-In Local Wi-Fi LAN Companion v2**: Off by default; pairs with a desktop browser on the same local network via a temporary PIN to browse, add/edit/delete operations, import CSV/PDF bank statements, and download encrypted Backup v3 files.

### Moroccan Fiscal & Credit Tools
- **Annual Bills Reserve (`com.masroufi.fiscal`)**: Breaks yearly expenses (Vignette TSAVA, car insurance, custom annual bills) into monthly reserves backed by Savings Goals and Recurring Bills.
- **Zakat & Hijri Hawl Tracker**: Offline Gold (`85g`) / Silver (`595g`) Nisab calculator with editable MAD/g rates and `java.time.chrono.HijrahDate` lunar Hawl tracking.
- **Moroccan Credit Simulator (`com.masroufi.credit`)**: BCP-aligned presets (**Consommation**, **Auto**, **Immobilier**), tiered DTI ceilings (`45%`–`60%`), HT + `10%` Moroccan TVA breakdown, optional grace period (*différé*), ADI insurance, and full amortization schedule.

### Privacy, Security & 2027 Google Play Readiness
- **Encrypted Local Storage**: SQLCipher-encrypted Room database (`sqlcipher-android:4.20.0`) + Android Keystore **AES-256-GCM** `SecureStore`.
- **Portable Encrypted Backups (v3) & Scheduled SAF Auto-Backups**: Password-protected PBKDF2-HMAC-SHA256 + AES-256-GCM JSON backups (preserving splits & tags) with preview/atomic restore, optional WorkManager + Storage Access Framework scheduled local auto-backups, and formula-injection-safe CSV export.
- **App Lock, `FLAG_SECURE` & Masking Everywhere**: 6–8 digit PBKDF2-HMAC-SHA256 PIN + Biometric App Lock with progressive lockout, `FLAG_SECURE` screen protection, `VISIBILITY_PRIVATE` notifications, and automatic `••••` masking across screens, widgets, and tiles.
- **2027 Play Compliance**:
  - **16 KB Page Size Alignment**: `jniLibs.useLegacyPackaging = false` with 16 KB-aligned native dependencies (`sqlcipher-android:4.20.0`).
  - **R8 Shrinking & Hardening**: Strict keep rules (`proguard-rules.pro`) and bounded bitmap/memory handling.
  - **Zero-Tap Sign-In Restoration (`play` flavor)**: Two-tier Android Credential Manager Restore Credentials (`MasroufiBackupAgent` + `MainActivity` restore + dual clear on sign-out) with strict Play-only backup exclusion rules (`backup_rules_play.xml`, `data_extraction_rules_play.xml`) and Firebase Cloud Functions WebAuthn scaffold (`functions/`). FOSS builds retain `android:allowBackup="false"` with zero backup agents.
  - **Large-Screen Readiness**: Responsive `WindowSizeClass` navigation rail and adaptive layouts for foldables and tablets (`600dp+`).

---

## Architecture & Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (Material 3 Expressive), Edge-to-Edge, Dark/Light/System themes, bundled `Plus Jakarta Sans` & `Readex Pro` fonts, full RTL support.
- **Architecture**: MVVM with `ViewModel`, `StateFlow`, and Kotlin Coroutines/Flow.
  - Core app: `com.example` (`data`, `domain`, `ui`, `lan`, `notifications`, `platform`, `security`, `voice`, `widget`)
  - Isolated Credit Simulator module: `com.masroufi.credit` (`domain`, `data`, `presentation`)
  - Isolated Fiscal & Zakat module: `com.masroufi.fiscal` (`domain`, `data`, `presentation`)
  - Statement Importer & OCR module: `com.masroufi.importer` (`domain`, `data`, `presentation`)
- **Persistence & Backend**: SQLCipher Room (v6 with FTS4), Android Keystore `SecureStore`, WorkManager, Ktor CIO (opt-in LAN Companion); optional Firebase Auth, Cloud Firestore (zero-trust owner-only rules), and Firebase App Check scoped strictly to `play`.

---

## Build, Test & Release

### Local Development (Play & FOSS Flavors)

```bash
# Build & test Google Play flavor (Debug)
./gradlew :app:assemblePlayDebug :app:testPlayDebugUnitTest

# Build & test 100% FOSS flavor (Debug — requires no google-services.json)
./gradlew :app:assembleFossDebug :app:testFossDebugUnitTest

# Verify zero proprietary dependencies in FOSS runtime classpath
./gradlew :app:dependencies --configuration fossDebugRuntimeClasspath | grep -iE 'firebase|play-services|gms|mlkit|credentials|googleid' || echo "FOSS_CLEAN"
```

### Firestore Security Rules Testing
Requires Firebase CLI and Node.js:

```bash
firebase emulators:start --only firestore
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

### Production Release (GitHub Actions)
Signed, R8-minified production builds (**Play AAB**, **Play APK**, and **FOSS APK**) are automated via `.github/workflows/release-production.yml`:
1. Configure secrets in **Repository Settings → Environments → `production`**:
   - `RELEASE_KEYSTORE_BASE64`
   - `STORE_PASSWORD`
   - `KEY_PASSWORD`
   - `GOOGLE_SERVICES_JSON`
2. Trigger via a version tag push (e.g., `v1.7.0`) or manual `workflow_dispatch` in GitHub Actions.
3. Signed **Play AAB**, **Play APK**, and **FOSS APK** artifacts are uploaded to the workflow run and published to the GitHub Release.
