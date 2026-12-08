<div align="center">

# YouTube Mod (Android)

**A clean, fast, ad-free Android YouTube client with AV1 software decoding (`libgav1`), real-time video filters, codec-selectable fast downloader, Live Chat Replay, and YouTube-Original UI customization.**

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/Ceyhee/YouTube-Mod/releases/latest)
[![Release](https://img.shields.io/github/v/release/Ceyhee/YouTube-Mod?color=FF0000&label=Latest%20APK&logo=github)](https://github.com/Ceyhee/YouTube-Mod/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Ceyhee/YouTube-Mod/total?color=2EA44F&label=Downloads)](https://github.com/Ceyhee/YouTube-Mod/releases)
[![Engine](https://img.shields.io/badge/Player-Media3%201.10%20%2B%20libgav1-blue)](#video-playback--av1-engine)
[![License](https://img.shields.io/badge/License-GPL--3.0-orange.svg)](LICENSE)

[**Download Latest APK**](https://github.com/Ceyhee/YouTube-Mod/releases/latest) · [**Features**](#-features) · [**Installation**](#-installation) · [**Building from Source**](#-building-from-source)

</div>

---

## 📥 Download

Grab the prebuilt APK directly from the [**Releases**](https://github.com/Ceyhee/YouTube-Mod/releases/latest) page:

| Variant | Recommended For | Size | Direct Link |
| :--- | :--- | :---: | :--- |
| **`YouTube-Mod-v1.1.0-arm64-v8a.apk`** | Modern 64-bit Android phones (recommended) | ~35.6 MB | [Download arm64-v8a](https://github.com/Ceyhee/YouTube-Mod/releases/download/v1.1.0/YouTube-Mod-v1.1.0-arm64-v8a.apk) |
| **`YouTube-Mod-v1.1.0-Universal.apk`** | Older 32-bit phones, x86 emulators, or unsure | ~48.0 MB | [Download Universal](https://github.com/Ceyhee/YouTube-Mod/releases/download/v1.1.0/YouTube-Mod-v1.1.0-Universal.apk) |
| **`SHA256SUMS-v1.1.0.txt`** | Checksum verification | < 1 KB | [View Checksums](https://github.com/Ceyhee/YouTube-Mod/releases/download/v1.1.0/SHA256SUMS-v1.1.0.txt) |

> **Previous Releases:** Older versions (such as [`v1.0.0`](https://github.com/Ceyhee/YouTube-Mod/releases/tag/v1.0.0)) remain available in [**All Releases**](https://github.com/Ceyhee/YouTube-Mod/releases).

> **Tip:** Almost all Android phones released since 2018 use `arm64-v8a`. Pick the `arm64-v8a` APK for a smaller download, or `Universal` if it fails to install.

---

## ✨ Features

### 🎬 Video Playback & AV1 Engine
- **Codec Selector (Auto / AV1 / VP9 / H.264)**: Choose your preferred streaming video codec directly from player settings.
- **Bundled `libgav1` Software AV1 Decoder**: Play **AV1 up to 1080p60 / 1440p / 4K** smoothly even on Android phones without hardware AV1 decoding.
- **Safe 10-bit HDR Routing**: Automatically routes 10-bit/12-bit HDR AV1 streams to Android's native `MediaCodec` decoder while keeping 8-bit SDR AV1 on `libgav1` with zero Surface render crashes.
- **60fps Smart Auto-Selection**: Automatically lifts 30fps presets on 60fps-only HD/FHD YouTube streams so playback never gets trapped at 480p.
- **Media3 1.10 + FFmpeg Audio**: Powered by AndroidX Media3 1.10.1 with bundled Jellyfin FFmpeg audio decoder (Dolby AC-3 / E-AC-3 / Atmos support).

### 🎨 Real-Time Video Filters
Tune picture quality live while watching any video (with instant preview and one-tap presets):
- **Brightness**, **Contrast**, **Saturation**, **Warmth / Temperature**, **Sharpness**, and **Gamma** adjustments.
- Built-in presets (**Original**, **Vivid**, **Cinema**, **Warm**, **Crisp / Sharp**, **Night**).

### ⬇️ Fast Offline Downloader
- **Codec Choice per Download**: Pick **Auto (H.264 / VP9)**, **H.264 (MP4)**, **VP9 (WebM)**, or **AV1 (MP4)** right inside the download sheet.
- **Zero-Reencode `FastJoin` Muxing**: Joins DASH video + audio tracks in seconds (including recorded livestream VODs with non-zero broadcast timestamps), eliminating 30-minute FUSE muxing stalls.
- **Offline Subtitles**: Download WebVTT/TTML subtitle tracks alongside videos with automatic validation and Media3 1.10 transcoding support.
- **Reliable Offline Playback**: Local downloaded files play seamlessly both online and in airplane mode — never interrupted by streaming resolution caps or false *"No connection"* retries.
- **Clip / Partial Downloads**: Download only a selected start-to-end range of a video.

### 💬 Live Chat Replay, Bahasa Indonesia & YouTube-Original Experience
- **Full Bahasa Indonesia Localization (`values-in`)**: Complete Indonesian app translation selectable anytime under **Settings → General → App language (`Pengaturan → Umum → Bahasa aplikasi`)**.
- **YouTube-Original Default Experience**: Out-of-the-box **YouTube Original** theme (YouTube Dark `#0F0F0F`, docked flat bottom bar, sharp `0dp` video cards, YouTube Red accent), **Segment Bubble** topic chips, and **Fixed Top & Bottom Nav Bars** while scrolling.
- **Live Chat Replay on Recorded Livestreams**: Watch synced live chat messages on archived livestream VODs directly from the watch page.
- **Inline Channel Sort Chips**: Native **Latest / Popular / Oldest** sort chips on channel pages.
- **Always-Visible Home Topic Chips**: Browse **All, Music, Gaming, Live, ...** without hidden dropdown arrows (configurable under *Customization → Tabs and bars*).
- **Deep UI Customization**: Mix and match **YouTube-Original** visual mode, **Themes & Colors**, **Home & Video List**, **Watch Page & Player**, **Tabs & Bars**, and **Effects & Feedback**.

### 🛡️ Clean, Private & Clutter-Free
- **100% Ad-Free** with built-in **SponsorBlock**, **DeArrow**, and **Return YouTube Dislike**.
- **Full Google Account Sign-In**: Subscriptions, Watch History, Watch Later, Playlists, Likes, and Comments.
- **Background Playback & Picture-in-Picture (PiP)** out of the box.
- **No YouTube Music Clutter**: Focused purely on YouTube video watching.
- **No Forced Update Popups**: Third-party auto-update checks and update notifications are completely disabled.

---

## 📱 Installation

1. Download **`YouTube-Mod-arm64-v8a.apk`** (or **`YouTube-Mod-Universal.apk`**) from [**Releases**](https://github.com/Ceyhee/YouTube-Mod/releases/latest).
2. Open the downloaded `.apk` file on your Android device.
3. If prompted, allow **Install unknown apps** for your browser or file manager.
4. Tap **Install** and open **YouTube**.
5. *(Optional)* Sign in with your Google account from the profile menu to sync subscriptions and playlists.

---

## 🛠️ Building from Source

### Prerequisites
- **JDK 21** (e.g., Eclipse Temurin 21)
- **Android SDK** (`ANDROID_HOME` configured)
- **Git** (with submodule support)

### Build Commands
```bash
git clone --recursive https://github.com/Ceyhee/YouTube-Mod.git
cd YouTube-Mod

# Build all ABI APKs (arm64-v8a, armeabi-v7a, x86, universal)
./gradlew :mobile:assembleStmobileDebug -PemulatorAbi --no-daemon

# Run unit tests
./gradlew :common:testDebugUnitTest :mobile:testStmobileDebugUnitTest --no-daemon
```

Built APKs are output to:
```text
mobile/build/outputs/apk/stmobile/debug/
```

---

## 🙏 Credits & License

This project is a customized fork built on top of open-source work from:
- **[MeeTube](https://github.com/yashoncode/meetube)** & **[SmartTube](https://github.com/yuliskov/SmartTube)** — Core YouTube client architecture and InnerTube engine
- **[AndroidX Media3](https://github.com/androidx/media)** — Playback engine
- **[libgav1](https://chromium.googlesource.com/codecs/libgav1/)** — Software AV1 decoder (`lib-decoder-av1-release.aar`)
- **[Jellyfin Media3 FFmpeg Decoder](https://github.com/jellyfin/jellyfin-androidtv)** — Software audio decoding (AC-3 / E-AC-3 / Dolby)

Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) for full details.
