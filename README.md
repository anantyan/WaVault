<p align="center">
  <img src="docs/brand/wavault-icon.svg" width="112" height="112" alt="WaVault icon: a teal chat bubble with a vault padlock">
</p>

<h1 align="center">WaVault</h1>

<p align="center">
  <b>Offline-first Android digital forensics &amp; WhatsApp chat archive analysis tool.</b><br>
  Keep, read, search, and preserve exported chats completely on-device — built with Kotlin + Jetpack Compose<br>
  and a native Rust (UniFFI) engine for safe extraction, fast streaming parsing, and delta updates.
</p>

<p align="center">
  <img alt="Kotlin + Rust (UniFFI)" src="https://img.shields.io/badge/Kotlin%20%2B%20Rust-UniFFI%200.33-b7410e?style=flat-square&logo=rust">
  <img alt="Android 8.0+ (API 26–36)" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9336)-3ddc84?style=flat-square&logo=android&logoColor=white">
  <img alt="Digital Forensics" src="https://img.shields.io/badge/Focus-Digital%20Forensics-28665E?style=flat-square">
  <img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-3a3a3a?style=flat-square">
  <br>
  <a href="https://github.com/anantyan/WaVault/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/anantyan/WaVault/actions/workflows/ci.yml/badge.svg"></a>
  <a href="https://github.com/anantyan/WaVault/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/anantyan/WaVault?style=flat-square&color=28665E"></a>
</p>

<p align="center">
  <a href="#digital-forensics--field-use-cases">Forensics use cases</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#two-ways-to-import">Two ways to import</a> ·
  <a href="#features">Features</a> ·
  <a href="#under-the-hood">Under the hood</a> ·
  <a href="#privacy--security">Privacy &amp; security</a> ·
  <a href="#get-started">Get started</a> ·
  <a href="#status">Status</a> ·
  <a href="#downloads">Downloads</a> ·
  <a href="#license">License</a>
</p>

<br>

> [!NOTE]
> **Your chat archives stay on your device.** WaVault has no account system, no telemetry, and no cloud upload.
> The merged `INTERNET` permission comes solely from on-device **ML Kit Entity Extraction**, which downloads its ~12 MB model once when you scan the *Info Penting* tab.

<br>

<table>
  <tr>
    <td width="25%" valign="top">
      <h3>🦀 Rust + UniFFI Engine</h3>
      Safe ZIP extraction, streaming transcript parsing, lazy SHA-256 duplicate filtering, and delta/incremental replace across <code>arm64-v8a</code>, <code>armeabi-v7a</code>, and <code>x86_64</code> (16 KB ELF page-aligned).
    </td>
    <td width="25%" valign="top">
      <h3>⚡ Smooth at 100k+ Chats</h3>
      Powered by Paging <code>3.5.3</code> with a bounded in-memory window (<code>maxSize = 300</code>), per-room scroll restoration, flicker-free jump-to-bottom, and indexed SQLite FTS4 search.
    </td>
    <td width="25%" valign="top">
      <h3>🔒 Local-First Privacy</h3>
      Zero cloud uploads, <code>allowBackup="false"</code>, strict Zip Slip and symlink rejection, <code>content://</code> URI enforcement, offline link safety warnings, and Biometric / Device Credential lock.
    </td>
    <td width="25%" valign="top">
      <h3>🎨 Material 3 Craft</h3>
      Dynamic Material You colors with warm neutral fallbacks, adaptive two-pane layout on tablets/foldables, inline Coil 3 media, Media3 playback, built-in PDF/vCard/text viewers, and local insights.
    </td>
  </tr>
</table>

<br>

<p align="center">
  <table>
    <tr>
      <td width="25%" align="center" valign="top">
        <img src="docs/images/home.png" alt="WaVault Home screen showing two imported WhatsApp archives, total message count, and storage size" width="100%"><br>
        <sub><b>Vault Home:</b> imported rooms, sizes, and instant import FAB.</sub>
      </td>
      <td width="25%" align="center" valign="top">
        <img src="docs/images/chat-detail.png" alt="WaVault chat viewer with grouped bubbles, edited indicator, document attachment card, date divider, and jump-to-bottom button" width="100%"><br>
        <sub><b>Chat Viewer:</b> grouped bubbles, edited tags, docs, and jump-to-bottom.</sub>
      </td>
      <td width="25%" align="center" valign="top">
        <img src="docs/images/search.png" alt="WaVault offline FTS4 search screen showing highlighted matches for release across multiple chat archives" width="100%"><br>
        <sub><b>Offline Search:</b> instant FTS4 matches with room &amp; media filters.</sub>
      </td>
      <td width="25%" align="center" valign="top">
        <img src="docs/images/insights.png" alt="WaVault Insights screen displaying total indexed messages, text vs media ratio, top senders, and 24-hour activity chart" width="100%"><br>
        <sub><b>Vault Insights:</b> SQLite counts, top senders, and 24-hour activity.</sub>
      </td>
    </tr>
  </table>
</p>

<br>

## Digital Forensics &amp; Field Use Cases

WaVault is designed as a standalone tool for **mobile digital forensics, incident response, and offline WhatsApp archive analysis**, keeping all evidence strictly on-device:

- **Offline WhatsApp Archive Triage &amp; Preservation:** Zero cloud upload, safe ZIP extraction, and atomic/non-destructive replace keep exported `.zip` and `.txt` chat archives intact on the examiner's device without mutating prior records on parse failure.
- **Deterministic Deduplication &amp; Evidence Search:** Lazy memoized SHA-256 duplicate filtering, indexed SQLite FTS4 search with room/sender/media/date filters, and opt-in on-device ML Kit entity extraction for dates, phone numbers, and URLs accelerate timeline review.
- **Air-Gapped Evidence Hygiene:** Disables cloud backups (`allowBackup="false"`), enforces strict Zip Slip and symlink rejection, validates `content://` URIs at the import boundary, flags suspicious links offline (`LinkSafetyAnalyzer`), and protects access with Biometric / Device Credential lock.

## How it works

WaVault processes every archive in the background via `WorkManager` so reading and navigation never stutter, even on 25,000–100,000+ message exports:

1. **Pick or Share:** send an exported `.zip` or `.txt` straight from WhatsApp's share sheet, or pick one from local storage through Android's Storage Access Framework (SAF).
2. **Probe & Extract in Rust:** every entry in a `.zip` is validated against Zip Slip and symlink escapes before writing. For an existing room, Rust extracts **only the primary `.txt` transcript** first and checks its head, last 5 messages, and media count against Room:
   - **`UP_TO_DATE`:** finishes immediately — zero new rows, zero media decompression, zero FTS4 deletes.
   - **`COMPATIBLE`:** skips unchanged media by byte size, skips already-imported messages in memory (preserving cross-boundary duplicate detection), and appends only the new messages.
   - **`INCOMPATIBLE`:** falls back safely to a full import in a fresh room and swaps atomically after parsing succeeds.
3. **Stream & Index in Room:** new messages stream from Rust to Kotlin in **2,000-row batches** with throttled progress updates (250 ms), indexed by `(room_id, sequence_index)` and synced into SQLite **FTS4** for instant offline search.
4. **Read, Search & Analyze:** open any room right where you left off, jump directly to search results or back to the newest message, preview attachments locally, and inspect SQLite-backed conversation statistics.

## Two ways to import

- **Direct from WhatsApp (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`):** in WhatsApp, open *Export chat* (with or without media) and share directly to **WaVault**.
- **From local storage (SAF):** open WaVault and choose a `.zip` archive (with media) or a standalone `.txt` transcript (plus optional sibling media files).

### Automatic replace by contact, chat, or group name

When you re-export an updated chat with the same name, WaVault automatically updates the existing archive instead of creating duplicates:

- Strips WhatsApp export prefixes (case-insensitive English and Indonesian, e.g. `WhatsApp Chat with`, `WhatsApp Chat -`, `Chat WhatsApp dengan`) and trailing copy counters like `(1)`, `(2)`, or `- copy` while preserving 4-digit years such as `(2025)`.
- Generic fallback titles (`_chat.txt`, `import_0`, or `"Imported Chat"`) **never** auto-replace another room. If a renamed `.zip` contains a named transcript (e.g. `Chat WhatsApp dengan Budi.txt`), WaVault reads the name from that transcript.
- Keeps your per-room bubble alignment setting (`mySenderName`) across full replaces and never deletes old data if extraction or parsing fails.
- Full-replace cleanup of old media directories runs asynchronously in the background after commit.

> **Caveat:** If you replace an archive exported *with media* using a newer export *without media*, the delta probe treats the media-count mismatch as `INCOMPATIBLE` and runs a full replace, which removes the previous room's media folder. Two different contacts that share the exact same display name cannot be distinguished from filename alone.

## Features

| Area | What it does |
| :--- | :--- |
| **Vault Home** | Lists imported rooms with message counts, media folder sizes, timestamps, atomic rename/delete (DB + local media), live `WorkManager` import progress, and adaptive tablet/foldable list-detail layout. |
| **Archive Viewer** | Reversed timeline backed by Paging `3.5.3` + Room (`ORDER BY sequence_index DESC`), grouped sender bubbles, sticky date headers (`Hari ini`, `Kemarin`, `id-ID`), edited/omitted/deleted placeholders, owner identity matching (`Saya` / phone number), persistent scroll position (`chat_scroll_positions`), and animated jump-to-bottom shortcut. |
| **Media & Document Viewers** | Photos & stickers (`Coil 3` with EXIF-aware aspect ratios and pinch-to-zoom), inline voice notes & videos (`Media3 ExoPlayer`), offline `PdfRenderer` viewer (`.pdf`), inline text viewer (`.txt`, `.csv`, `.json`, `.xml`, `.md`, `.log`, `.kt`, `.java`, `.html`), `.vcf` contact cards with decoded Base64 photos, `.apk` risk prompt, and least-privilege `FileProvider` handoff. |
| **Offline Search** | Instant full-text search via Room **FTS4** (`FtsQuerySanitizer`) with room, sender, media type, and date filters, highlighted snippets, and exact jump-to-message scrolling. |
| **Vault Insights** | On-device SQLite aggregations (message totals, text vs. media ratio, top senders, 24-hour activity, day-of-week breakdown, 12-month trend) plus opt-in **ML Kit Entity Extraction** (*Info Penting*: dates, phones, URLs, emails, addresses) with jump-to-source message. |
| **Settings & Lock** | Material 3 grouped settings backed by DataStore Preferences: owner phone/display name, theme mode (System/Light/Dark), Material You dynamic color, font scale (`0.85x–1.30x`), and `BiometricPrompt` lock (`BIOMETRIC_STRONG \| DEVICE_CREDENTIAL`). |

## Under the hood

```text
WaVault/
├── app/                   # Application shell, Hilt root, MainActivity, NavHost, SAF/Share importer & settings
├── core/
│   ├── model/             # Pure Kotlin domain models, formatters, vCard parser, link safety analyzer (JVM)
│   ├── native/            # Rust + UniFFI Android bridge, JNA @aar packaging, Hilt binding & generated FFI
│   ├── database/          # Room v2 DB (chat_rooms, chat_messages, chat_messages_fts, chat_scroll_positions)
│   ├── datastore/         # DataStore Preferences for theme, scale, identity & biometric lock
│   ├── media/             # Local media helpers & shared Media3 ExoPlayer controller
│   └── ui/                # WaVaultTheme, WaVaultMotion, TonalCard, ChatBubbleSurface, EmptyStateView
├── feature/
│   ├── home/              # Vault room list, import trigger, rename/delete & WorkManager progress banner
│   ├── chatdetail/        # Paged timeline, scroll restore, jump-to-bottom & AttachmentViewerScreen
│   ├── search/            # Offline FTS4 search & filtered jump triggers
│   └── analytics/         # SQLite chat statistics & ML Kit entity extraction
├── rust/wavault_core/     # Pure-Rust UniFFI crate (zip, sha2, chrono, chrono-tz, regex)
└── docs/brand/            # Original WaVault SVG mark
```

### What runs in Rust vs. SQLite & Kotlin

- **Rust (`rust/wavault_core/` — 7 exported UniFFI functions):**
  - `zip_extract.rs`: `extract_whatsapp_zip`, `extract_whatsapp_zip_incremental`, `extract_whatsapp_transcript_only` — raw Zip Slip/symlink checks, `__MACOSX` skip, 64 KB buffered streaming.
  - `parser.rs` & `date_parse.rs`: `parse_whatsapp_transcript`, `parse_whatsapp_transcript_from`, `probe_whatsapp_delta`, `parse_whatsapp_timestamp_millis` — 12+ Android/iOS timestamp formats, `chrono-tz` + fixed-offset fallback, multiline merge, media classification, and delta anchor verification.
  - `dedup.rs`: consecutive same-minute, same-sender duplicate suppression using case-insensitive filenames, lazy memoized SHA-256 hashing (canonical path-contained), and omitted-media placeholder normalization.
- **SQLite & Kotlin:**
  - Room v2 (`WaVaultDatabase`, `MIGRATION_1_2`) stores `chat_rooms`, `chat_messages`, `chat_messages_fts`, and `chat_scroll_positions` (isolated table so scroll writes never trigger `HomeViewModel` directory scans).
  - Analytics counts (`COUNT(*)`, `GROUP BY`, `strftime`) execute natively inside SQLite's C engine rather than copying rows across FFI.
  - UI, navigation, `Paging 3.5.3`, `WorkManager`, `Coil 3`, `Media3`, and `BiometricPrompt` stay pure Kotlin + Jetpack Compose.

**Toolchain:** AGP `9.0.1` · Kotlin `2.3.20` · KSP `2.3.12` · Gradle `9.1.0` · JVM `17` · Compose BOM `2025.12.01` · Paging `3.5.3` · Room `2.7.2` · Hilt `2.60.1` · UniFFI `0.33.0` · `cargo-ndk 4.1.2` · NDK `27.0.12077973`.

## Privacy & security

- **Offline storage:** transcripts and extracted media live exclusively under app-private `filesDir/chats/<roomId>/` with `android:allowBackup="false"`.
- **Safe archive handling:** rejects blank entries, leading `/` or `\`, parent traversal (`..`), Windows drive-prefixed tricks (`C:...`), symlinks, and canonical escapes outside `destDir` before writing bytes.
- **Least privilege:** enforces `content://` URIs at the import boundary, exports only `MainActivity`, uses `PendingIntent.FLAG_IMMUTABLE` on foreground notifications, and shares files via `FileProvider` with an explicit confirmation dialog before opening `.apk` attachments.
- **Link inspection:** tapping a URL inside a chat opens an offline risk dialog (`LinkSafetyAnalyzer`) before handing off to a browser.
- **Vault lock:** `BiometricPrompt` is guarded by `BiometricManager.canAuthenticate(...)` to avoid lockout on devices without configured credentials.
- **Permission transparency:** `com.google.mlkit:entity-extraction` transitively merges `INTERNET` / `ACCESS_NETWORK_STATE` solely for its one-time ~12 MB model download when running *Info Penting*. No chat text is uploaded.

## Get started

### Prerequisites

- **JDK 17** and **Android SDK** (`compileSdk = 36`, `minSdk = 26`, **NDK `27.0.12077973`**)
- **Rust** (`rustup`) with Android targets and `cargo-ndk`:

```sh
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk --locked --version 4.1.2
```

### Build and verify

```sh
git clone https://github.com/anantyan/WaVault.git
cd WaVault

# 1. Test the Rust engine
cargo test --manifest-path rust/wavault_core/Cargo.toml

# 2. Build Android .so libraries (arm64-v8a, armeabi-v7a, x86_64) & UniFFI Kotlin bindings
./gradlew :core:native:buildRustLibs --console=plain

# 3. Run unit tests, Android Lint, and build Debug + Release APKs
./gradlew :core:model:test :core:native:testDebugUnitTest :app:testDebugUnitTest testDebugUnitTest lint assembleDebug assembleRelease --console=plain
```

On Windows PowerShell, replace `./gradlew` with `.\gradlew.bat`. If NDK is not auto-detected, export `ANDROID_NDK_HOME` pointing to your NDK `27.x` folder first.

## Status

> [!IMPORTANT]
> **Status:** Active development. What works today and current known limitations:
>
> - **Works today:** SAF & WhatsApp Share Sheet import (`.zip` / `.txt`), Rust UniFFI extraction + streaming parser + SHA-256 duplicate suppression + delta/incremental replace, Room v2 + `MIGRATION_1_2` + FTS4 offline search, Paging `3.5.3` bounded cache with per-room scroll restoration and jump-to-bottom button, local media/PDF/vCard/text viewers, SQLite chat insights, ML Kit entity extraction, Material 3 dynamic theming, adaptive two-pane layout, and biometric lock.
> - **Known limits:**
>   - `exportSchema` is currently `false` on `WaVaultDatabase`; future schema changes must be verified manually against the generated `WaVaultDatabase_Impl`.
>   - Delta replace checks the first message, last 5 messages, and media count — edits to older messages in the middle of an archive are not detected unless a full replace runs.
>   - Background cleanup of replaced media directories is best-effort; if the OS kills the process immediately after commit, an orphan folder could remain.
>   - `net.java.dev.jna:jna@aar` also packages `libjnidispatch.so` for legacy ABIs (`armeabi`, `mips`, `mips64`, `x86`, ~532 KB total) until `abiFilters` are configured.
>   - Firebase Crashlytics / Performance Monitoring are not enabled by default; WaVault builds cleanly without `google-services.json`.

## Downloads

Pre-built APKs are published on GitHub Releases via [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml). Check the [latest release](https://github.com/anantyan/WaVault/releases/latest) or browse [all releases](https://github.com/anantyan/WaVault/releases).

| Asset | Notes |
| :--- | :--- |
| `WaVault-<ver>-release.apk` | Minified & resource-shrunk release build (R8 enabled). Falls back to debug signing when signing secrets are not set. |
| `WaVault-<ver>-debug.apk` | Debuggable build for local inspection and testing. |
| `SHA256SUMS.txt` | SHA-256 checksums for every APK in the release. |

Verify a downloaded APK:

```sh
sha256sum -c SHA256SUMS.txt
```

### Automated CI/CD & optional release signing

Every push to `main` (and manual `workflow_dispatch` with `patch` / `minor` / `major` bump) runs two jobs:
1. **`verify`:** Rust unit tests (`cargo test`), cached `cargo-ndk 4.1.2`, `:core:native:buildRustLibs`, Kotlin unit tests, and Android Lint.
2. **`build-and-release`:** computes the next semantic version tag (`vX.Y.Z`, monotonic `versionCode = MAJOR*10000 + MINOR*100 + PATCH`), builds both APKs + `SHA256SUMS.txt`, uploads artifacts, pushes the tag, and publishes a GitHub Release.

To sign releases with your own keystore, add these repository secrets under **Settings → Secrets and variables → Actions** (never commit keystores to Git):
- `SIGNING_KEYSTORE_BASE64`
- `SIGNING_KEYSTORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

## License

Released under the [MIT License](LICENSE).

Screenshots show synthetic sample conversations created for documentation.

<p align="center">
  <img src="docs/brand/wavault-icon.svg" width="28" height="28" alt="WaVault"><br>
  <sub>Built with Kotlin, Jetpack Compose, Room, and Rust (UniFFI).</sub>
</p>
