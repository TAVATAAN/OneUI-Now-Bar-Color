<div align="center">

<img src="res/drawable/ic_launcher.png" width="104" alt="Now Bar Color Icon" />

# Now Bar Color

**Customize the collapsed Now Bar capsule background on Samsung One UI 8.0, 8.5, 9.0, and 9.5+ (Android 15+ / Lock Screen & AOD)**

[![One UI](https://img.shields.io/badge/One_UI-8.0_%7C_8.5_%7C_9.0_%7C_9.5+-0072DE?style=flat-square&logo=samsung&logoColor=white)](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases)
[![Framework](https://img.shields.io/badge/Framework-LSPosed_%7C_Vector-EC407A?style=flat-square)](https://modules.lsposed.org/module/io.github.tavataan.nowbarcolor)
[![Release](https://img.shields.io/github/v/release/TAVATAAN/OneUI-Now-Bar-Color?style=flat-square&color=2EA043)](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases/latest)
[![Languages](https://img.shields.io/badge/I18n-EN_%7C_ES_%7C_PT-8A2BE2?style=flat-square)](#features)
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

**Now Bar Color** is an Xposed module (libxposed API 102, LSPosed / Vector) for rooted Samsung Galaxy devices running **Android 15+ (`minSdk 35`)** with **One UI 8.0, 8.5, 9.0, or 9.5+**, including AMOLED phones and IPS/LCD tablets (`ClockPack_v80`).

It lets you customize the collapsed Lock Screen and Always On Display (AOD) Now Bar capsule backgrounds using solid colors, horizontal/vertical two-stop gradients, One UI 8.5-style frosted glass blur, wallpaper-adaptive palettes, cropped custom photos or animated GIFs/WebPs, neon edge borders, and real-time synced media lyrics—while keeping native icons, album art, text contrast, and animations intact.

The module ships as a single universal APK (`arm64-v8a`). It uses **DexKit** on-device to scan your installed `SystemUI` and `AOD_Service` / `ClockPack` APKs dynamically, so no separate patched `AOD_Service` APK or root flashable ZIP is needed. It supports Hot Reload, Direct Boot, and works on **RootTemporal** setups (temporary root with a locked bootloader).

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
- **Custom Photo & Animated GIF / WebP (Image Mode):** Pick any photo, GIF (up to 30 MB), or animated WebP via Android's Photo Picker and frame it with an in-app pan-and-zoom pill cropper. Includes 6 styles (**Original**, **Glass Blur**, **Duotone** with 8 curated high-contrast presets plus Monet, **Noir**, **Pixel**, and **Cinema** vignette), cached pre-baked re-filtering without re-optimizing GIFs, visibility-driven stack animation, uniform or reading-gradient darkening scrim, tinted 1dp border, automatic text/icon contrast, and 45% AOD dimming (or hidden on AOD).
- **Pure Solid Color:** Crisp solid backgrounds with accurate `<100%` opacity across lock screen states, backstack cards, and media expand/collapse transitions.
- **Two-Stop Gradients (Horizontal & Vertical):** Smooth linear gradients globally or per category with a one-tap **Rotate** toggle between horizontal (left → right) and vertical (top → bottom) orientations, without GenUI double-painting artifacts.
- **Glass Color Blur:** One UI 8.5-style frosted blur (`16px–100px`) with independent tint opacity (`25%–85%`), saturated `SemBlurInfo` curves, and a subtle diagonal glass rim.
- **Neon Border Lights:** Animated multicolor edge lighting with 8 presets + custom palette, 5 wave modes, adaptive wallpaper colors, 30/45/60 FPS smoothness control, and visibility-driven animation in `NowBarCardStackView`.
- **Real-Time Synced Lyrics (Media):** Powered by LRCLIB via companion-app IPC (`zero` network traffic inside `SystemUI`), featuring 3 animated background styles, YouTube / YouTube Music / SoundCloud metadata sanitization, an Ignored Apps manager, optional +10 s lock screen timeout extension, and optional hiding of native media title/controls.
- **Wallpaper-Adaptive:** Automatically pulls colors from the lock screen wallpaper's bottom zone, Monet accent, or dominant palette.

### Per-Category Controls
Each of the **10 Now Bar categories** can be toggled and styled independently (color, gradient, photo, and opacity) with live vector badges in the companion app:

| # | Category | Scope |
| :---: | :--- | :--- |
| 1 | **Music & Media** | `NowBarMediaCardView` |
| 2 | **Clock, Timer & Stopwatch** | Standard and ongoing clock pills |
| 3 | **Voice Recorder** | Active recording chips |
| 4 | **Flashlight** | Active quick-toggle capsule |
| 5 | **Battery & Charging** | `NowBarBatteryCardView` (including tall `>145dp` layouts) |
| 6 | **Now Brief / Galaxy AI** | `NowBarBriefCardView` & GenUI pills |
| 7 | **Phone Calls** | Active call capsule |
| 8 | **Modes & Routines** | Active system/Bixby modes |
| 9 | **Sports, Maps & Health** | Navigation, live scores, and workouts |
| 10 | **Other Live Activities** | Interpreter, Smart View, and third-party chips |

### Companion App & Performance
- **One UI 8.5 Adaptive Design & Native Light Mode:** `OneUiCollapsingScreen` three-stage headers, `SwitchPreferenceScreen`-style category catalog with dedicated subscreens, native **Light Mode** (`OneUiThemePalette` System/Light/Dark), and responsive layouts for **Tablets, Foldables, and Samsung DeX** (`OneUiNavigationRail`, 2-column Global, and List-Detail Catalog).
- **Interactive Preview & Controls:** Simulated lock screen blur, glass sheen, animated audio waveforms, pure-Java One UI 8 Swatches/Spectrum color picker (`OneUiColorPickerDialog`), persistent charging capsule option (with native lockscreen charging info suppression), and **EN / ES / PT** localization.
- **Diagnostics, Rootless Restart & Updates:** On-device DexKit diagnostics with voluntary Cloudflare Worker report upload (6-hour anti-spam cooldown & 500-char optional note), rootless authenticated `SystemUI` / `AOD_Service` restart (`ProcessRestartGuard`), and an in-app GitHub Releases update checker.
- **Smooth Performance:** Stacked-capsule visibility evaluation for Neon and GIF animations, batched color updates, deferred offscreen expanded panel inflation, cached native resource IDs, and LRU-cached pre-baked image rendering.

---

## Tested Environments

This project is still actively evolving. Because ported ROMs often bundle newer flagship `AOD_Service` APKs, untested stock builds may occasionally hit unmapped hooks even with DexKit scanning.

| Device | Environment & One UI | Verified `AOD_Service` Build (`versionCode`) | Adapter |
| :--- | :--- | :--- | :--- |
| **Galaxy S23 Ultra** | Custom ROM / Port (`SM-S938B`), One UI 9.0 (Android 17) | `8.9.65.90` (`896590000`) & `8.9.67.3` (`896703000`) | `OneUi9Adapter` |
| **Galaxy S20 FE (`SM-G780G`)** | Custom ROM / Port, One UI 9.5 (Android 17) | `8.9.81.55` (`898155010`) | `OneUi95Adapter` |
| **Galaxy S20 FE (`SM-G780G`)** | Custom ROM / Port, One UI 8.5 (Android 16) | `8.9.32.89` (`893289000`) | `OneUi85Adapter` |
| **Galaxy S22 Ultra** | Custom ROM / Port (`SM-S901E`), One UI 8.0 (Android 16) | `8.9.15.39` (`891539000`) | `OneUi80Adapter` |
| **Galaxy Tab S10 FE** | One UI 9.0 (IPS/LCD Tablet), tested by [@ishigami98](https://github.com/ishigami98) | `ClockPack_v80` (`896597100`) | `OneUi9Adapter` |

- **RootTemporal:** Confirmed working on locked-bootloader temporary root setups via LSPosed / Vector without modifying system partitions.

---

## Downloads & Installation

| Source | Link |
| :--- | :--- |
| **GitHub Releases** | [Download Latest APK (`NowBarColor.apk`)](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases/latest) |
| **LSPosed / Vector Repo** | [`io.github.tavataan.nowbarcolor`](https://modules.lsposed.org/module/io.github.tavataan.nowbarcolor) |

### Setup Steps

1. Make sure **LSPosed** (or **Vector** / JingMatrix fork) is active on your One UI 8.0, 8.5, or 9.0+ device.
2. Install `NowBarColor.apk` from GitHub Releases or the LSPosed / Vector Repository.
3. Enable **Now Bar Color** in your manager and check both recommended scopes:
   - **System UI** (`com.android.systemui`)
   - **Always On Display** (`com.samsung.android.app.aodservice`)
4. Open the **Now Bar Color** app once so DexKit scans your `AOD_Service` / `ClockPack` APK and caches the hook map.
5. **Reboot** (recommended), or restart both target processes manually:
   ```bash
   su -c "pkill -f com.android.systemui; pkill -f com.samsung.android.app.aodservice"
   ```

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

- **Module shows as inactive (`Module Active: false`):** Verify the module is enabled in LSPosed / Vector, confirm both `com.android.systemui` and `com.samsung.android.app.aodservice` are selected in scopes, and reboot.
- **Colors stop working after a Galaxy Store AOD update:** The cached hook map is tied to the previous `AOD_Service` version. Open **Now Bar Color** (or tap **Re-scan** inside Diagnostics), then restart System UI / AOD or reboot.
- **Diagnostics reports `MISSING(...)` or `AMBIGUOUS(...)` slots:** Try **Re-scan** first. If it persists, tap **Copy Diagnostics** and send the output along with your device model and ROM info via [GitHub Issues](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/issues) or Telegram ([@Tava_Mon97](https://t.me/Tava_Mon97)).
- **Duplicated cards or glitches after updating from `v1.x`:** Make sure legacy `NowBar_LockScreen_Suite` and `LockScreenFix_OU9` root modules are removed and the device has been rebooted.

---

## Building from Source

The repo uses a standalone Python build script (`build.py`) that works on Linux, desktop OSes, and Android (**Termux**).

### Requirements
- **Target Device:** Android 15+ (`minSdk 35`)
- **JDK 8+** (`javac`, `keytool`)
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
│   ├── Diagnostics* & UpdateCheck  # Voluntary diagnostics uploader, rootless restart & update checker
│   └── CapsuleStyle, Image & Blur  # Solid, H/V Gradient, GIF/Image & Color Blur rendering
├── docs/diagnostics-worker/        # Open-source Cloudflare Worker proxy for diagnostics
├── libs/                           # Prebuilt DexKit native/runtime JARs
├── LICENSES/                       # Full LGPL-3.0, GPL-3.0 & Apache-2.0 texts
└── tests/                          # Host unit tests (run_host_tests.py)
```

---

## Support & Feedback

Found a bug or want to share diagnostics from an untested Galaxy model or stock ROM?

- **Telegram:** [@Tava_Mon97](https://t.me/Tava_Mon97) *(include **Copy Diagnostics** from the app for bug reports)*
- **GitHub:** [Open an Issue](https://github.com/TAVATAAN/OneUI-Now-Bar-Color/issues)

---

## License & Author

- **Source Code:** [MIT License](LICENSE)
- **Third-Party Libraries (`libs/`):** Includes prebuilt **DexKit Core (`libdexkit.so`)** under **GNU LGPL v3.0**, and **DexKit API (`dexkit.jar`)**, **FlatBuffers Java**, and **Kotlin Standard Library** under **Apache License 2.0**. Full attribution, upstream links, checksums, and license texts are in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
- **Author:** **tavataan** ([@Tava_Mon97](https://t.me/Tava_Mon97))
