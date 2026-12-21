# WaVault — Offline-First WhatsApp Archive Viewer

WaVault is a privacy-first, local-storage Android application for importing, archiving, reading, searching, and analyzing exported WhatsApp conversations (`.zip` archives with media or standalone `.txt` transcripts) without any cloud upload of chat data. (`ML Kit Entity Extraction` merges `INTERNET` solely to download its on-device English entity model once; chat transcripts and media stay exclusively on your device.)

- **Package**: `com.anantyan.wavault`
- **License**: MIT ([LICENSE](LICENSE))
- **Platform**: Native Android (100% Kotlin + Jetpack Compose + Material Design 3)
- **SDK Targets**: `minSdk = 26` (Android 8.0), `targetSdk = 35`, `compileSdk = 36`
- **Toolchain**: AGP `9.0.1` (Built-in Kotlin), Kotlin `2.3.20`, Gradle `9.1.0`, JVM `17`

---

## 1. Design System — New Material 3 & Anti-AI-Slop Guidelines

WaVault follows authentic **Material Design 3 (Material You)** discipline designed for long-form reading and high-density message archives:

- **Dynamic Color & Tonal Fallbacks**:
  - **API 31+ (Android 12+)**: Uses `dynamicLightColorScheme` and `dynamicDarkColorScheme` derived from the user's system wallpaper.
  - **Curated Neutral Fallback**: Warm sage/teal accents on warm neutral surfaces for Light Mode, and soft charcoal/slate surfaces with muted sage-mint accents for Dark Mode (zero harsh `#000000` pure-black contrast shock).
- **Anti-AI-Slop Visual Rules**:
  - **Zero** neon gradients, **zero** glowing drop shadows, **zero** glassmorphism blur cards, and **zero** decorative clutter.
  - Elevation is communicated strictly via borderless Material 3 tonal surface hierarchy (`surfaceContainerLowest` → `surfaceContainerLow` → `surfaceContainer` → `surfaceContainerHigh` → `surfaceContainerHighest`), matching the unified `TonalCard` and grouped `SettingsScreen` layout.
- **Shape & Containment**:
  - Cards & vault banners: `20dp`–`24dp` corner radius (`TonalCard`).
  - Chat bubbles (`ChatBubbleSurface`): `16dp` outer corners with `4dp` grouped tail corners to visually cluster consecutive messages from the same sender.
  - Outgoing bubbles use `primaryContainer` / `onPrimaryContainer`; incoming bubbles use `surfaceContainerHigh` / `onSurface`.
- **Typography & Tabular Figures**:
  - Full Material 3 type scale (`displaySmall` through `labelSmall`).
  - Tabular numeric figures (`fontFeatureSettings = "tnum"`) enforced on timestamps, message counters, and analytics metrics to prevent horizontal jitter during scrolling and transitions.

---

## 2. Motion & Smooth Animated Transitions

- **Spring Physics (`WaVaultMotion`)**:
  - Standard physics tokens: `Spring.DampingRatioNoBouncy` with `Spring.StiffnessMediumLow` (`WaVaultMotion.standardSpring()` and `WaVaultMotion.boundsTransform()`).
- **Container Transform (`SharedTransitionLayout`)**:
  - Shared-element `sharedBounds` transitions bridge Chat Room cards in `:feature:home` directly to the top conversation header in `:feature:chatdetail`.
- **System Integration**:
  - Edge-to-edge rendering via `enableEdgeToEdge()` and proper `Scaffold` / `WindowInsets` handling (`statusBars`, `navigationBars`, `ime`).
  - Native Predictive Back navigation enabled via `android:enableOnBackInvokedCallback="true"`.

---

## 3. Functional Requirements (`FR-01` – `FR-08`)

| ID | Feature | Scope Summary |
| :--- | :--- | :--- |
| **FR-01** | **SAF Import & Safe Extraction** | Import `.zip` archives and `.txt` exports via Storage Access Framework (SAF) or Android Share Sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) using `WorkManager` streaming ingestion with strict Zip Slip validation and `content://` URI enforcement. |
| **FR-02** | **Multi-Format Text Parser** | Parse Android (`dd/MM/yyyy` / `dd.MM.yyyy`) and iOS (`[date, time]`) formats, 12h/24h clocks (including `\u202F`), invisible bidi marks, multiline messages, media tags, and system events in pure Kotlin. |
| **FR-03** | **Vault Home & Room Management** | Manage imported chat rooms (rename, atomic delete DB + media dir), real-time WorkManager progress indicator, adaptive `NavigableListDetailPaneScaffold`, and quick entry to search, analytics, & settings. |
| **FR-04** | **High-Performance Read-Only Chat Viewer** | Smooth reversed-timeline reading via `Paging 3` + `Room` (`ORDER BY sequence_index DESC`), sticky date dividers, grouped sender bubbles, clean `<Media tidak disertakan>` caption banners, offline link safety inspection dialog, jump-to-message tonal highlight, and owner identity / "Saya" sender matching. |
| **FR-05** | **Local Media & Multi-Format Document Viewer** | Display locally extracted photos/stickers via `Coil 3` with full-screen pinch-to-zoom, inline voice note & video playback via `Media3`, built-in offline `PdfRenderer` viewer (`.pdf`), inline text viewer, `.vcf` contact card viewer with decoded Base64 contact photos, `.apk` safety prompt, and least-privilege `FileProvider` handoff. |
| **FR-06** | **Instant Full-Text Search** | Offline search backed by Room `FTS4` (`FtsQuerySanitizer`) with animated room/media/sender/date filters, highlighted snippets, and accurate jump-to-message scrolling. |
| **FR-07** | **On-Device Insights & Entities** | Local SQLite chat statistics (message counts, top senders, 24h histogram, 7-day breakdown, monthly trend) plus on-device `ML Kit Entity Extraction` (`DATE_TIME`, `PHONE`, `URL`, `EMAIL`, `ADDRESS`) with jump-to-source message. |
| **FR-08** | **Settings & Biometric Vault Lock** | Material 3 Expressive grouped settings backed by `DataStore Preferences` (Owner Phone/Display Name for automatic right-hand bubbles, Theme Mode, Material You Dynamic Color, Font Scale `0.85x–1.30x`), `BiometricPrompt` lock (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`) guarded by `BiometricManager`, and `allowBackup="false"`. |

---

## 4. Architecture & Gradle Multi-Module Structure

WaVault adopts **MVVM + Clean Architecture + Modularization** with Single-Activity Navigation Compose (`@Serializable` type-safe routes) and Dagger Hilt DI:

```text
WaVault/
├── app/                   # Application shell, Hilt root, MainActivity, NavHost & type-safe routes
├── core/
│   ├── model/             # Pure Kotlin domain models & parser contracts (JVM)
│   ├── native/            # Rust + UniFFI native ZIP extractor, transcript parser & SHA-256 dedup (Android)
│   ├── database/          # Room database, Entities, FTS4, DAOs & PagingSource (Android)
│   ├── datastore/         # DataStore Preferences for vault settings & privacy flags (Android)
│   ├── media/             # Local media file storage & Media3 ExoPlayer helpers (Android)
│   └── ui/                # WaVaultTheme, WaVaultMotion, TonalCard, ChatBubbleSurface, EmptyStateView
└── feature/
    ├── home/              # Vault room list, import trigger, and navigation entrypoints
    ├── chatdetail/        # Paged chat timeline, sender switching, and shared header transition
    ├── search/            # Offline FTS4 search screen and result jump triggers
    └── analytics/         # Conversation metrics & ML Kit entity breakdown screen
```

---

## 5. Local Database Schema (Room + FTS4)

Implemented local persistence schema in `:core:database` (`WaVaultDatabase`, version `1`):

- **`chat_rooms`**: `id` (PK), `title`, `my_sender_name`, `message_count`, `last_message_preview`, `last_message_epoch`, `media_dir_path`, `created_at_epoch`.
- **`chat_messages`**: `id` (PK), `room_id` (FK → `chat_rooms.id` `ON DELETE CASCADE`), `sequence_index`, `timestamp_raw`, `timestamp_epoch`, `sender`, `content`, `media_relative_path`, `media_type`, with composite indexes `(room_id, sequence_index)` and `(room_id, timestamp_epoch)`.
- **`chat_messages_fts`**: `@Fts4(contentEntity = ChatMessageEntity::class)` indexing `sender` and `content` for instant offline full-text queries (`MATCH`).

---

## 6. Quality, Performance & Security Standards

- **Zero Main-Thread I/O & Main-Thread ExoPlayer**: Parsing, ZIP extraction, Room queries, and ML Kit extraction execute off the Main thread via `Dispatchers.IO` / `Dispatchers.Default` and `WorkManager`; shared `ExoPlayer` calls are confined to `Dispatchers.Main.immediate`.
- **OOM-Safe Streaming & Zip Slip Protection**: Large `.zip` archives and `.txt` files are streamed via `BufferedReader` (`batchSize = 500`) + `ZipInputStream` with strict canonical path traversal rejection (`SecurityException`), `content://` URI scheme enforcement, and atomic rollback on failure.
- **Privacy & Merged Permissions**: `android:allowBackup="false"`, `MainActivity` is the sole exported component, `PendingIntent.FLAG_IMMUTABLE` on foreground notifications, and `BiometricPrompt` lock protected against lockouts via `BiometricManager.canAuthenticate(...)`. Note that `com.google.mlkit:entity-extraction` transitively merges `INTERNET` / `ACCESS_NETWORK_STATE` strictly for its one-time ~12 MB model download when scanning Info Penting; no chat messages leave the device.
- **Accessibility & Insets**: Explicit `contentDescription` / semantics on interactive elements, proper edge-to-edge system bar contrast (`SystemBarStyle`), and IME inset handling.

---

## 7. Verification Gates, CI/CD Releases & Optional Signing

Run all verification checks from the project root using the Gradle wrapper (also enforced via `.github/workflows/android-ci.yml`):

```powershell
cargo test --manifest-path rust/wavault_core/Cargo.toml
.\gradlew.bat :core:native:buildRustLibs --console=plain
.\gradlew.bat :core:model:test :core:native:testDebugUnitTest testDebugUnitTest assembleDebug assembleRelease lint --console=plain
```

### Automated GitHub Actions CI/CD & Auto-Tagging
Every push to `main` (and manual `workflow_dispatch` trigger) runs `.github/workflows/android-ci.yml`:
1. **`verify` job**: Runs `cargo test`, builds Rust `.so` libraries + UniFFI bindings via `:core:native:buildRustLibs`, then runs `:core:model:test`, `:core:native:testDebugUnitTest`, `testDebugUnitTest`, and Android `lint`.
2. **`build-and-release` job**:
   - Reads the latest `v*.*.*` git tag and automatically computes the next semantic version (`v1.0.0` initially, then bumping `patch` by default — or `minor`/`major` via manual workflow dispatch) with monotonic `versionCode = MAJOR * 10000 + MINOR * 100 + PATCH`.
   - Builds both `assembleDebug` and `assembleRelease` (`WaVault-<tag>-debug.apk` and `WaVault-<tag>-release.apk`) plus `SHA256SUMS.txt`.
   - Uploads APK artifacts, pushes the annotated version tag (`refs/tags/vX.Y.Z`), and creates a GitHub Release with attached APKs and generated release notes.
3. **Optional Production Release Signing Secrets** (Repository Settings → Secrets and variables → Actions):
   - `SIGNING_KEYSTORE_BASE64`: Base64-encoded `.jks`/`.keystore` file.
   - `SIGNING_KEYSTORE_PASSWORD`: Keystore password.
   - `SIGNING_KEY_ALIAS`: Signing key alias.
   - `SIGNING_KEY_PASSWORD`: Signing key password.
   - When unset, `assembleRelease` falls back to debug signing so CI APKs remain directly installable on test devices.

### Optional Firebase Crashlytics & Performance Monitoring
WaVault builds out-of-the-box without requiring `google-services.json`. To enable Firebase Crashlytics and Performance Monitoring in your own release environment:
1. Register `com.anantyan.wavault` in Firebase Console and place `google-services.json` inside `app/`.
2. Add the `com.google.gms.google-services`, `com.google.firebase.crashlytics`, and `com.google.firebase.firebase-perf` plugins + `firebase-bom` dependencies (`firebase-crashlytics`, `firebase-perf`) to `gradle/libs.versions.toml` and `app/build.gradle.kts`.
3. Never commit `google-services.json` or signing keystores to version control.

---

## 8. License

Released under the **MIT License** — see [LICENSE](LICENSE) for details.
