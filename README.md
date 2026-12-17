<div align="center">

<img src="res/drawable/ic_launcher.png" width="104" alt="Now Bar Color Icon" />

# Now Bar Color

**Customize the collapsed Now Bar capsule background on Samsung One UI 8.0, 8.5, 9.0, and 9.5+ (Lock Screen & AOD)**

[![One UI](https://img.shields.io/badge/One_UI-8.0_%7C_8.5_%7C_9.0_%7C_9.5+-0072DE?style=flat-square&logo=samsung&logoColor=white)](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases)
[![Framework](https://img.shields.io/badge/libxposed-API_102_(Vector_%7C_LSPosed)-EC407A?style=flat-square)](https://modules.lsposed.org/module/io.github.tavataan.nowbarcolor)
[![Release](https://img.shields.io/github/v/release/TAVATAAN/OneUI-Now-Bar-Color?style=flat-square&color=2EA043)](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases/latest)
[![Languages](https://img.shields.io/badge/I18n-EN_%7C_ES_%7C_PT-8A2BE2?style=flat-square)](#companion-app--usability)
[![License](https://img.shields.io/badge/License-MIT_%7C_LGPL--3.0_%7C_Apache--2.0-F1E05A?style=flat-square)](#license--author)

</div>

<br />

<p align="center">
  <img src="docs/screenshots/model2.png" width="340" alt="Now Bar Color Preview 1" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/model1.png" width="340" alt="Now Bar Color Preview 2" />
</p>

---

## Overview

**Now Bar Color** is an Xposed module (**libxposed API 102 only**) for rooted Samsung Galaxy devices running **One UI 8.0, 8.5, 9.0, or 9.5+** (Android 16–17), supporting both AMOLED phones and IPS/LCD tablets (`ClockPack`).

> **Note on One UI 7 (Android 15):** The APK intentionally targets `minSdk 35` so interested users on One UI 7 can install it and submit diagnostics from the app to help evaluate future support. One UI 7 is currently **untested and unsupported**.

It lets you customize the collapsed Lock Screen and Always On Display (AOD) Now Bar capsule backgrounds using solid colors, horizontal/vertical gradients, One UI 8.5-style frosted glass blur, wallpaper-adaptive palettes, cropped custom photos, animated GIFs/WebPs, trimmed **Shorts** video clips, neon edge borders, and real-time synced media lyrics—while keeping native icons, album art, text contrast, and animations intact.

The module ships as a single all-in-one APK (`arm64-v8a`) for all supported One UI versions and form factors. It uses **DexKit** on-device to dynamically scan your installed `SystemUI` and `AOD_Service` (or `ClockPack` on IPS/LCD tablets), so no separate patched `AOD_Service` APK or root flashable ZIP is needed. It supports Hot Reload, Direct Boot, and works on **RootTemporal** setups (temporary root with a locked bootloader).

---

## Screenshots

### Lock Screen & AOD

*(Captures from `v1.x`; see the [`6-2.1.0` release notes](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases/tag/6-2.1.0) for live **Image Mode** previews.)*

<div align="center">

| Media & Now Brief Gradients | Flashlight, Health & Media Blur | Red Gradient, Dark Pill & Translucent Blur |
| :---: | :---: | :---: |
| <img src="docs/screenshots/example1.png" width="260" alt="Now Media & Brief Gradient Examples" /> | <img src="docs/screenshots/example2.png" width="260" alt="Flashlight, Workout & Media Blur Examples" /> | <img src="docs/screenshots/example3.png" width="260" alt="Solid Dark Pill & Translucent Blur Examples" /> |

</div>

### Companion App

<div align="center">

| Global Finish & Image Mode | Per-Category Capsule Catalog |
| :---: | :---: |
| <img src="docs/screenshots/Interface1.jpg" width="280" alt="Companion App - Global Settings & Image Mode" /> | <img src="docs/screenshots/Interface2.jpg" width="280" alt="Companion App - 10-Category Capsule Catalog" /> |

</div>

---

## Features

### Visual Modes
All visual modes can be applied **globally** or **individually per Now Bar category**:

- **Custom Photo & Animated GIF / WebP (Image/GIF Mode):** Pick any photo, GIF (up to 30 MB), or animated WebP via Android's Photo Picker and frame it with an in-app pan-and-zoom pill cropper. Includes 6 visual filters (**Original**, **Glass Blur**, **Duotone** with 8 high-contrast presets + Monet, **Noir**, **Pixel**, and **Cinema** vignette), adjustable darkening scrim, tinted 1dp border, automatic text/icon contrast, and 45% AOD dimming (or option to hide on AOD).
- **Shorts (Video Clips):** Select MP4 videos (prioritizing Samsung Gallery) and trim them (`1–10s`, `15/20/24 fps`) with an interactive 4:1 pan-and-zoom video editor into smooth animated WebP capsule loops, with a darkening slider and automatic playback pause when hidden in the stack or on AOD.
- **Pure Solid Color:** Crisp solid backgrounds with accurate transparency across lock screen states, stacked cards, and media expand/collapse transitions.
- **Two-Stop Gradients (Horizontal & Vertical):** Smooth linear gradients with a one-tap **Rotate** toggle between horizontal (left → right) and vertical (top → bottom) orientations.
- **Glass Color Blur:** One UI 8.5-style frosted blur (`16px–100px`) with independent tint opacity (`25%–85%`), vivid color saturation, and a subtle diagonal glass rim.
- **Neon Border Lights:** Animated multicolor edge lighting with 8 presets + custom palette, 5 wave modes, adaptive wallpaper colors, and 30/45/60 FPS smoothness control.
- **Wallpaper-Adaptive:** Automatically extracts colors from the lock screen wallpaper's bottom zone, Monet accent, or dominant palette.
- **Real-Time Synced Lyrics (Media):** Fetches synchronized lyrics from LRCLIB with 3 animated background styles, automatic title/artist cleanup for YouTube, YouTube Music, and SoundCloud, an Ignored Apps list, optional +10 s lock screen timeout extension, and optional hiding of native media title/controls.

### Per-Category Controls
Each of the **10 Now Bar categories** can be enabled and styled independently with any visual mode and opacity level:

| # | Category | Covers |
| :---: | :--- | :--- |
| 1 | **Music & Media** | Active media playback capsule |
| 2 | **Clock, Timer & Stopwatch** | Standard and ongoing clock pills |
| 3 | **Voice Recorder** | Active recording chips |
| 4 | **Flashlight** | Active quick-toggle capsule |
| 5 | **Battery & Charging** | Charging capsule (including tall layouts) |
| 6 | **Now Brief / Galaxy AI** | Now Brief & GenUI pills |
| 7 | **Phone Calls** | Active call capsule |
| 8 | **Modes & Routines** | Active system & Bixby modes |
| 9 | **Sports, Maps & Health** | Navigation, live scores, and workouts |
| 10 | **Other Live Activities** | Interpreter, Smart View, and third-party chips |

### Companion App & Usability
- **Native One UI Design & Adaptive Layouts:** Collapsing headers, native **System / Light / Dark Mode**, One UI-style Swatches & Spectrum color picker, and responsive layouts for **Tablets, Foldables, and Samsung DeX**.
- **Live Interactive Preview:** Preview blur, glass sheen, and animated media waveforms directly inside the app before applying changes.
- **Extra Tweaks:** Persistent charging capsule option (with native lock screen charging text suppression) and full localization in **English, Spanish, and Portuguese (EN / ES / PT)**.
- **Built-In Diagnostics & Updates:** On-device hook diagnostics with direct one-tap report submission, an in-app GitHub Releases update checker, and convenient in-app `SystemUI` / `AOD_Service` restart once the module is active (no direct `su` permission needed for the companion app).

<details>
<summary><b>Technical Architecture & Internals (for developers & enthusiasts)</b></summary>
<br>

- **Xposed & Adapters:** Built exclusively on **libxposed API 102**. Version-specific hooks are isolated into dedicated adapters (`OneUi80Adapter`, `OneUi85Adapter`, `OneUi9Adapter`, `OneUi95Adapter`) managed from `NowBarHook.java`.
- **Dynamic Hook Resolution:** `AodScanner` uses on-device **DexKit** to scan both `SystemUI` and `AOD_Service` / `ClockPack` APKs, caching resolved slots via `HookMap` and serving configuration through `ConfigProvider`.
- **Target Views & Rendering:** Hooks `NowBarMediaCardView`, `NowBarBatteryCardView` (including `>145dp` tall layouts), `NowBarBriefCardView`, and `NowBarCardStackView`, avoiding GenUI double-painting artifacts and utilizing saturated `SemBlurInfo` curves for Glass Blur.
- **Performance Optimizations:** Visibility-driven evaluation pauses Neon Border and GIF/WebP animations when capsules are buried in `NowBarCardStackView`, paired with cached pre-baked image filters (avoiding GIF re-optimization), LRU image caching, batched color updates, cached native resource IDs, and deferred offscreen expanded panel inflation.
- **Companion App Architecture:** Pure-Java UI featuring `OneUiCollapsingScreen`, `SwitchPreferenceScreen`-style catalog subscreens, `OneUiThemePalette`, `OneUiNavigationRail` (2-column Global & List-Detail Catalog for large screens), `OneUiColorPickerDialog`, and authenticated in-app process restarts via `ProcessRestartGuard` (available after the initial post-install reboot).
- **Lyrics IPC:** LRCLIB requests are handled entirely inside the companion app and passed to `SystemUI` over IPC so `SystemUI` never performs network calls.

</details>

---

## Tested Environments

This project is actively evolving. Because ported ROMs often bundle newer flagship `AOD_Service` APKs, untested stock builds may occasionally hit unmapped hooks even with DexKit scanning.

| Device | Environment & One UI | Verified `AOD_Service` / `ClockPack` Build (`versionCode`) | Adapter |
| :--- | :--- | :--- | :--- |
| **Galaxy S23 Ultra** | Custom ROM / Port (`SM-S938B` base), One UI 9.0 (Android 17) | `8.9.65.90` (`896590000`) & `8.9.67.3` (`896703000`) | `OneUi9Adapter` |
| **Galaxy S20 FE (`SM-G780G`)** | Custom ROM / Port, One UI 9.5 (Android 17) | `8.9.81.55` (`898155010`) | `OneUi95Adapter` |
| **Galaxy S20 FE (`SM-G780G`)** | Custom ROM / Port, One UI 8.5 (Android 16) | `8.9.32.89` (`893289000`) | `OneUi85Adapter` |
| **Galaxy S22 Ultra** | Custom ROM / Port, One UI 8.0 (Android 16) | `8.9.15.39` (`891539000`) | `OneUi80Adapter` |
| **Galaxy Tab S10 FE** | One UI 9.0 (IPS/LCD Tablet), tested by [@ishigami98](https://github.com/ishigami98) | `ClockPack_v80` (`896597100`) | `OneUi9Adapter` |

- **RootTemporal:** Confirmed working on locked-bootloader temporary root setups via compatible libxposed API 102 managers without modifying system partitions.

---

## Downloads & Installation

| Source | Link |
| :--- | :--- |
| **GitHub Releases** | [Download Latest APK (`NowBarColor.apk`)](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases/latest) |
| **LSPosed / Vector Repo** | [`io.github.tavataan.nowbarcolor`](https://modules.lsposed.org/module/io.github.tavataan.nowbarcolor) |

### Setup Steps

1. Make sure an Xposed manager supporting **libxposed API 102** (such as **[LSPosed 2.2+](https://github.com/LSPosed/LSPosed)** or **Vector 2.2+**) is active on your One UI 8.0, 8.5, 9.0, or 9.5+ device. *(Legacy LSPosed v1.9.2 / API 82–100 is not supported.)*
2. Install `NowBarColor.apk` from GitHub Releases or the LSPosed / Vector Repository.
3. Enable **Now Bar Color** in your manager and check both recommended scopes:
   - **System UI** (`com.android.systemui`)
   - **Always On Display** (`com.samsung.android.app.aodservice`) *(or `ClockPack` on IPS/LCD tablets)*
4. Open the **Now Bar Color** app once so DexKit scans your `SystemUI` and `AOD_Service` / `ClockPack` APKs and caches the hook map.
5. **Reboot your device.** *(After this first reboot, future `SystemUI` / `AOD_Service` restarts can be triggered directly from inside the companion app.)*

<details>
<summary><b>Upgrading from legacy v1.x (removing old root ZIPs or standalone AOD_Service)</b></summary>
<br>

Do **not** flash legacy `v1.x` ZIPs on `v2.0.0+` (archived in [`4-1.3.0`](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases/tag/4-1.3.0)). If you are migrating from `v1.2.0` / `v1.3.0`:

1. Install the latest `NowBarColor.apk` directly over the old version (same signing key).
2. If you previously flashed `NowBar_LockScreen_Suite.zip`, disable or remove **`NowBar_LockScreen_Suite`** and **`LockScreenFix_OU9`** in KernelSU / Magisk / APatch, then reboot.
3. If you manually installed the `v1.x` standalone `AOD_Service.apk` on One UI 9.0+ and want to restore your ROM's stock version:
   ```bash
   su -c "pm uninstall-system-updates com.samsung.android.app.aodservice"
   ```
   Open **Now Bar Color** once to re-scan, then reboot.

</details>

---

## Troubleshooting

- **Module shows as inactive (`Module Active: false`):** Confirm you are using a manager with **libxposed API 102** support, verify the module is enabled with both `com.android.systemui` and `com.samsung.android.app.aodservice` (or `ClockPack`) selected in scopes, and reboot.
- **Colors stop working after a Galaxy Store AOD or system update:** The cached hook map is tied to your previous APK versions. Open **Now Bar Color**, tap **Re-scan** inside Diagnostics, and restart System UI / AOD from the app (or reboot).
- **Diagnostics reports `MISSING(...)` or `AMBIGUOUS(...)` slots:** Tap **Re-scan** first. If it persists, use the **Send Diagnostics** button right inside the app (with an optional note about your device/ROM)—it delivers the report directly to the developer's Telegram bot. You can also use **Copy Diagnostics** to open a [GitHub Issue](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/issues).
- **Duplicated cards or glitches after updating from `v1.x`:** Make sure legacy `NowBar_LockScreen_Suite` and `LockScreenFix_OU9` root modules are removed and the device has been rebooted.

---

## Privacy & Network

- **Zero network traffic inside `SystemUI` / `AOD_Service`:** The Xposed hook never opens network connections.
- **Companion App network requests are minimal and transparent:**
  - **LRCLIB (optional):** Used only when **Real-Time Synced Lyrics** is enabled, sending only sanitized track metadata (title/artist/duration) to fetch `.lrc` lyrics.
  - **GitHub Releases API:** Used for the in-app update checker to compare your installed version with the latest public release.
  - **Voluntary Diagnostics Upload:** Sent **only** when you explicitly submit a report from the Diagnostics screen. It uses an open-source Cloudflare Worker proxy (`docs/diagnostics-worker/`) with a 6-hour anti-spam cooldown to forward your technical hook report (and optional 500-character note) directly to the developer's Telegram bot. No personal files or tracking telemetry are collected.

---

## Building from Source

The repo uses a standalone Python build script (`build.py`) that works on Linux, desktop OSes, and Android (**Termux**).

### Requirements
- **Xposed Framework:** **[LSPosed 2.2+](https://github.com/LSPosed/LSPosed)** or **Vector 2.2+** (`libxposed` API 102)
- **Target Device:** Android 15+ (`minSdk 35`) — officially supported on One UI 8.0+ (Android 16+)
- **Python 3** (`python3`)
- **JDK 8+** (`javac`, `keytool`) *(JDK 17+ recommended when using Build Tools `35.0.0+`)*
- **Android SDK Platform `android-35+`** (via `--android-jar`, `ANDROID_HOME`, or `ANDROID_SDK_ROOT`)
- **Android SDK Build Tools `35.0.0+`** recommended (for `zipalign -P 16` 16 KB page alignment of `libdexkit.so` on Android 15+/16+; automatically falls back to `-p` on `34.0.0`)

### Build & Sign

```bash
git clone https://github.com/TAVATAAN/OneUI-Now-Bar-Color.git
cd OneUI-Now-Bar-Color

# Optional: run host unit tests
python3 tests/run_host_tests.py --android-jar <path-to-android.jar>

# Build and sign -> outputs build/NowBarColor.apk
python3 build.py
```

By default, `build.py` generates and reuses a debug keystore at `build/debug.keystore` (`androiddebugkey` / `android`). To sign with your own keystore:

```bash
export NOWBAR_STORE_PASS="your-store-password"
export NOWBAR_KEY_PASS="your-key-password"
python3 build.py --keystore /path/to/release.keystore --alias mykey
```

---

## Project Structure

```text
├── AndroidManifest.xml & build.py  # Manifest, provider, build & signing script
├── meta_xposed/ & SCOPE & SUMMARY  # LSPosed / Vector repository metadata
├── assets/ & res/                  # xposed_init, preview assets, vectors & strings
├── src/.../nowbarcolor/
│   ├── MainActivity, OneUi* & UI   # One UI 8.5 collapsing screens, Light Mode, Rail, Color Picker & I18n
│   ├── NowBarHook.java & adapters  # Xposed hooks & OneUi80/85/9/95 isolated adapters
│   ├── AodScanner & HookMap        # On-device DexKit scanner, cache & ConfigProvider
│   ├── NeonBorder* & MediaLyrics*  # Neon edge shader/visibility & LRCLIB synced lyrics engine
│   ├── Diagnostics* & UpdateCheck  # Voluntary diagnostics uploader, in-app restart & update checker
│   └── CapsuleStyle, Image & Blur  # Solid, H/V Gradient, GIF/Image & Color Blur rendering
├── docs/diagnostics-worker/        # Open-source Cloudflare Worker proxy for diagnostics
├── libs/                           # Prebuilt DexKit native/runtime JARs
├── LICENSES/                       # LGPL-3.0, Apache-2.0 & GPL-3.0 (legal companion to LGPL-3.0)
└── tests/                          # Host unit tests (run_host_tests.py)
```

---

## Support & Feedback

Found a bug or testing an unsupported/untested Galaxy model (including One UI 7)?

- **In-App Diagnostics (Fastest):** Tap **Send Diagnostics** inside the app to send your report directly to the developer.
- **Telegram:** [@Tava_Mon97](https://t.me/Tava_Mon97)
- **GitHub:** [Open an Issue](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/issues)

---

## License & Author

- **Source Code:** [MIT License](LICENSE)
- **Third-Party Libraries (`libs/`):** Includes prebuilt **DexKit Core (`libdexkit.so`)** under **GNU LGPL v3.0** *(the full GPL-3.0 text is bundled in `LICENSES/` solely as a legal requirement of LGPL-3.0)*, and **DexKit API (`dexkit.jar`)**, **FlatBuffers Java**, and **Kotlin Standard Library** under **Apache License 2.0**. Full attribution, upstream links, checksums, and license texts are in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
- **Author:** **tavataan** ([@Tava_Mon97](https://t.me/Tava_Mon97))
