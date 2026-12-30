<div align="center">
  <img src="docs/logo.png" width="132" alt="Daylit logo"/>
  <h1>Daylit · 见光</h1>
  <p>Use spare moments to let forgotten photos in your gallery <b>see the light of day</b>—quickly decide whether to keep, move, or delete.</p><br/>
  <p>
    <img alt="platform" src="https://img.shields.io/badge/Android-7.0%2B-green"/>
    <a href="#4-installation--feedback"><img alt="release" src="https://img.shields.io/badge/release-v3.7-blue"/></a>
    <img alt="lang" src="https://img.shields.io/badge/Kotlin-2.0.21-orange"/>
    <img alt="offline" src="https://img.shields.io/badge/Network-100%25%20Offline-informational"/>
    <a href="LICENSE"><img alt="license" src="https://img.shields.io/badge/License-MIT-brightgreen"/></a>
  </p>
  <p><a href="README.md">简体中文</a> · <b>English</b> · <a href="#4-installation--feedback"><b>⬇️ Download</b></a></p>
</div>

---

## Table of Contents

- [Table of Contents](#table-of-contents)
- [1. Screenshots](#1-screenshots)
- [2. Key Features](#2-key-features)
  - [2.1 Declutter Your Gallery](#21-declutter-your-gallery)
  - [2.2 Organize \& Rediscover Photos Faster](#22-organize--rediscover-photos-faster)
  - [2.3 Experience First](#23-experience-first)
- [3. Quick Trigger \& System Gesture Integration](#3-quick-trigger--system-gesture-integration)
- [4. Installation \& Feedback](#4-installation--feedback)
- [5. Permissions](#5-permissions)
- [6. Build from Source](#6-build-from-source)
- [7. Tech Stack \& Architecture Highlights](#7-tech-stack--architecture-highlights)
- [8. License](#8-license)

## 1. Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center"><img src="docs/screenshots/gallary.jpg" width="175" alt="Built-in Gallery"/><br/><sub>Built-in Gallery</sub></td>
      <td align="center"><img src="docs/screenshots/亮屏整理.gif" width="175" alt="Screen-On Sorting"/><br/><sub>Screen-On Sorting</sub></td>
      <td align="center"><img src="docs/screenshots/快捷方式.gif" width="175" alt="Quick Trigger"/><br/><sub>Quick Trigger</sub></td>
      <td align="center"><img src="docs/screenshots/喜欢和延迟.gif" width="175" alt="Like & Defer"/><br/><sub>Like &amp; Defer</sub></td>
    </tr>
    <tr>
      <td align="center"><img src="docs/screenshots/标签和待办.gif" width="175" alt="Tags & Reminders"/><br/><sub>Tags &amp; Reminders</sub></td>
      <td align="center"><img src="docs/screenshots/待办效果.gif" width="175" alt="Reminder Popup"/><br/><sub>Reminder Popup</sub></td>
      <td align="center"><img src="docs/screenshots/长按定位.gif" width="175" alt="Long-Press to Locate"/><br/><sub>Long-Press to Locate</sub></td>
      <td align="center"><img src="docs/screenshots/附近.gif" width="175" alt="Sort Nearby Photos"/><br/><sub>Sort Nearby Photos</sub></td>
    </tr>
  </table>
</div>

## 2. Key Features

### 2.1 Declutter Your Gallery
- **Four Sorting Modes**: Choose from **Existing Only**, **Incremental · All Albums**, **Incremental · Selected Albums**, or **Incremental Only**:
  1. *Existing Mode* — Randomly resurfaces older photos from selected albums so you can effortlessly keep, move, or delete them over time.
  2. *Incremental Mode* — Queues newly saved photos right away so screenshots and clutter never pile up.
  3. Existing Albums and Incremental Albums can be selected independently.
- **Sort on Screen Unlock**: Pops up a lightweight glass card upon screen unlock with a configurable batch size (3 / 5 / 8 / 10 / 15 / 20) of unreviewed photos and videos. Keep, move to another album, pull in nearby shots, defer via a radial wheel (3 rounds / 1 day / 3 days), or delete—with long-press rapid batch keep/delete and an embedded final confirmation page where you can swipe back anytime to revise choices.
- **Instant Manual Triggers**: Launch a sorting round anytime via **Quick Settings tile**, **app icon long-press shortcut**, **ongoing notification button**, or the public Android Intent Action (`com.changakira.daylit.action.START_SESSION`).
- **Do Not Disturb**: Supports scheduled DND hours, one-tap **Temporary DND** (ideal when lending your phone to someone), and system DND detection—pausing both automatic popups and manual triggers whenever active.
- **Duplicate Finder**: Built-in two-mode scanner supporting **Exact Match (SHA-256)** and **Similar Photos (64-bit perceptual hash)**, smartly recommending the highest-quality original while respecting locked items.
- **Long-Press to Locate & Lock Protection**: Long-press any photo in the sorting card, duplicate results, or virtual tag albums to jump straight to its position in the real album; lock individual photos, videos, or entire albums against accidental deletion.

### 2.2 Organize & Rediscover Photos Faster
- **Lightweight Built-in Gallery**: Create and rename albums, set custom covers, sort albums freely, view media details, play videos inline, and automatically stay in sync with external folder renames.
- **Pinned "Liked" Album**: Heart favorite shots anywhere in the app to collect them in the pinned Liked album (which also powers the built-in *Daylit Puzzle* mini-game).
- **Multi-Tagging & Virtual Tag Albums**: Add multiple semicolon-separated tags with initial-letter search, filter by tag combinations, or browse virtual tag albums.
- **In-Place Offline OCR (PP-OCRv5) & Search by Text in Images**: Tap the text button in the sorting card or Gallery viewer for system-gallery-style **In-Place OCR**—recognized lines light up directly over the original photo via rounded scrim cutouts, with tap-to-select, drag-across-lines, and draggable teardrop handles to copy exact substrings or turn them into tags in one tap, powered by short-edge-preserving vertical tiled inference (`PP-OCRv5 Mobile` + `NCNN`) for crisp long screenshots; 3-tier local indexing (opportunistic, smart text-rich album batch indexer, and charging-only background worker) lets you search text inside images across All Albums and within albums with highlighted context snippets, 100% open-source dependencies, and zero network permissions.
- **Photo Reminders**: Long-press the bell button to schedule a reminder (**In 10 min / In 1 hour / Custom Time**) with an optional note. Fires a floating reminder card, high-priority notification, and a single gentle haptic tap on time, surviving device reboots.
- **Privacy-Safe Share, On This Day & Local Device Migration**: Strip GPS & device EXIF metadata in one tap and apply frosted-glass mosaic over detected text lines or custom regions into a clean temporary share copy without touching the original file; optionally mix 1 *On This Day* photo into your first daily round, track cumulative freed storage with a gentle put-phone-down closing note, and export/import a single offline JSON backup that relinks everything on a new phone via file fingerprints.

### 2.3 Experience First
- **Less Intrusive**: Built around the author's favorite HCI philosophy—**Calm Technology**. If you start using your phone right after unlocking (configurable window: `0.8s`, `1.2s`, `1.8s`, or `Off`), Daylit assumes you have something urgent to handle and stays out of the way; otherwise, it pops up. In fact, screen-on popups can be turned off entirely so you only sort via manual triggers.
- **Personalization & Languages**: Built-in Material You dynamic wallpaper colors + 8 curated low-saturation palettes, 4 haptic-free delete animations (*Light Dust* (default), *Fade & Settle*, *Fold In*, *None*), real-time optical **Liquid Glass** (gracefully falling back to soft Gaussian frosted blur when disabled), custom app background, and **English / Simplified Chinese** UI switching.
- **100% Offline**: Requests **zero `INTERNET` permission**—never uploads media, never stores duplicate photo copies, and keeps all data strictly on your device.

## 3. Quick Trigger & System Gesture Integration

Beyond built-in **Quick Settings tiles**, **launcher shortcuts**, and **notification actions**, Daylit exposes a standard public Intent Action for system sidebars, back-tap gestures, and automation apps:

- **Action**: `com.changakira.daylit.action.START_SESSION`
- **Component (optional)**: `com.changakira.daylit/.ui.trigger.TriggerSessionActivity`

| OS / Brand                           | Recommended Entry                                     | Setup                                                                                                                                                                                                                                 |
| ------------------------------------ | ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Honor MagicOS / Huawei HarmonyOS** | Multi-Window Sidebar / Home Shortcut / YOYO Scenarios | Long-press Daylit icon → drag **Sort Now** to your home screen or sidebar, or bind the app shortcut in Scenarios.                                                                                                                     |
| **Xiaomi HyperOS / MIUI**            | Back Tap / Gesture Shortcuts / Mi AI                  | Settings → Additional settings → Gesture shortcuts → **Back tap**, or bind via Shortcut Maker to `com.changakira.daylit.action.START_SESSION`.                                                                                        |
| **OPPO ColorOS / OnePlus / realme**  | Smart Sidebar / Breeno Routines                       | Pin the **Sort Now** app shortcut to Smart Sidebar or trigger it in Breeno Routines.                                                                                                                                                  |
| **vivo OriginOS / iQOO**             | Origin Kits / Jovi Scenarios                          | Add **App Shortcut → Daylit → Sort Now** in Jovi or Quick Settings tiles.                                                                                                                                                             |
| **Samsung One UI**                   | Modes & Routines / Edge Panels / RegiStar             | Bind the **Sort Now** app shortcut in Modes & Routines, Edge Panels, or Good Lock **RegiStar** Back-Tap.                                                                                                                              |
| **Tasker / MacroDroid / ADB**        | Standard Intent                                       | - **Tasker / MacroDroid**: Send Intent (`Target: Activity`, `Action: com.changakira.daylit.action.START_SESSION`, `Package: com.changakira.daylit`).<br>- **ADB**: `adb shell am start -a com.changakira.daylit.action.START_SESSION` |

## 4. Installation & Feedback

Download the latest signed APK from any of the channels below:
- **GitHub Releases**: [Download here](https://github.com/ChangAkira/Daylit/releases)
- **Gitee Releases**: [Download here](https://gitee.com/changakira1/Daylit/releases)
- **Lanzou Cloud**: [https://wwbql.lanzoul.com/b01jtpuwve](https://wwbql.lanzoul.com/b01jtpuwve) (Password: `c9ot`)
- **QQ Group**: `1128458383`

Feedback & bug reports are welcome via [GitHub Issues](https://github.com/ChangAkira/Daylit/issues) or QQ Group `1128458383`.

> ⭐ If you find **Daylit** helpful, please consider giving it a **Star** — it's the biggest encouragement for this project!

## 5. Permissions

| Permission                                                        | Purpose                                                             | Requirement               |
| ----------------------------------------------------------------- | ------------------------------------------------------------------- | ------------------------- |
| Media Access (`READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / Storage) | Read local albums, preview photos/videos, and scan duplicates       | Required                  |
| Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)                   | Show screen-on sorting cards and due photo reminder cards           | Required                  |
| Notifications (`POST_NOTIFICATIONS`)                              | Maintain foreground service, milestones, and reminder notifications | Required (Android 13+)    |
| Vibration (`VIBRATE`)                                             | Provides a single subtle haptic tap when a photo reminder is due    | Declared (fires only once on due reminders) |
| Boot Completed (`RECEIVE_BOOT_COMPLETED`)                         | Reschedule pending photo reminders after device reboot              | Declared                  |
| Alarms & Reminders (`SCHEDULE_EXACT_ALARM`)                       | Deliver photo reminders at the exact scheduled minute               | Optional (Android 12+)    |
| Ignore Battery Optimizations / Auto-start                         | Prevent background service termination on aggressive OEM ROMs       | Recommended               |
| All Files Access (`MANAGE_EXTERNAL_STORAGE`)                      | Seamless Delete (skip system confirmation dialogs)                  | Optional (Off by default) |

## 6. Build from Source

Requirements: Standard OpenJDK 17 / 21, Android SDK 36 (with NDK / CMake), built-in Gradle Wrapper. Daylit ships as a single unified 100% FLOSS build (zero proprietary SDKs, zero network permissions, and `dependenciesInfo` disabled for F-Droid Reproducible Builds):

```bash
# Debug APK
./gradlew assembleDebug

# Signed Release APK (place keystore/photosmanager-release.jks and keystore.properties in project root)
./gradlew assembleRelease
```

## 7. Tech Stack & Architecture Highlights

**Core Stack**: Kotlin 2.0.21 · Jetpack Compose (Material 3) · Room · DataStore Preferences · Coil · AGSL (`RuntimeShader` / `RenderEffect`)

- **Zero-Wait Screen-On Preloader (`SessionPreloader`)**: Tracks dual image/video `ContentObserver` media versions while idle or screen-off to pre-reconcile albums, plan the next sorting queue, and pre-decode viewport-sized bitmaps/video first frames into Coil's memory cache—attaching the floating window on unlock with zero main-thread I/O.
- **Optical Liquid Glass & Shared Blur Cache**: Uses a custom Android 13+ AGSL `RuntimeShader` (analytical rounded-box SDF convex lens refraction, chromatic dispersion, and dual Fresnel rim highlights) with `RenderEffect` Gaussian blur fallback; introduces generation-tracked shared hardware blur slots (`SharedBlurSlot`) and dirty-checked layer reuse so list scrolling and bottom-sheet animations incur zero per-frame re-blurring.
- **Order-Preserving Scoped Storage Migration & Self-Healing Tags**: Prioritizes in-place `MediaStore` `RELATIVE_PATH` updates, falls back to chronological migration with automatic rollback on legacy/cross-path edge cases, and atomically migrates all URI-bound states (tags, Liked order, locks, covers, deferred items, and reminders). Tags live purely in local Room tables with lightweight file fingerprints for automatic self-healing after external moves—never altering original EXIF metadata.
- **Two-Stage Deduplication Engine**: *Exact Match* buckets files by byte size in O(N) before streaming `SHA-256` only on colliding candidates; *Similar Photos* computes downsampled 64-bit difference perceptual hashes (`dHash`) clustered by Hamming distance.
- **Active QS Tiles & Single Foreground Service**: Quick Settings tiles run in `ACTIVE_TILE` mode to avoid 5-second passive rebind stalls on custom Android skins, backed by a single lightweight `specialUse` foreground service.
- **Privacy-Safe Export, Cross-Device Fingerprint Migration & Native PP-OCRv5 In-Place Indexing**: Privacy Share strips sensitive EXIF tags in-place or renders irreversible frosted-mosaic copies inside a `FileProvider` cache directory without polluting MediaStore; single-file JSON backups use 4-tier file-fingerprint matching (`URI` -> exact 4-tuple fingerprint -> `displayName + byteSize` -> unique `sizeSpec`) to relink media across devices offline; native C++/JNI `PP-OCRv5 Mobile` + Tencent `NCNN` inference provides overlapping vertical tile stitching, CTC per-character bounding positions for zoom-synchronized in-place selection, and Room CJK substring + Pinyin-initial search with strictly zero network permissions.

## 8. License

Released under the [MIT License](LICENSE).
