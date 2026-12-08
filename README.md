<div align="center">

<img src="mobile/src/stmobile/res/drawable-nodpi/ic_launcher_default.webp" alt="Vuzee Logo" width="96" height="96" />

# Vuzee

**A clean, fast, ad-free Android YouTube client featuring Liquid Glass & OLED Dark UI, AV1 software decoding (`libgav1`), real-time video filters, fast offline downloads, Live Chat Replay, and built-in SponsorBlock.**

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/Ceyhee/Vuzee/releases/latest)
[![Release](https://img.shields.io/github/v/release/Ceyhee/Vuzee?color=FF0033&label=Latest%20Release&logo=github)](https://github.com/Ceyhee/Vuzee/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Ceyhee/Vuzee/total?color=2EA44F&label=Downloads)](https://github.com/Ceyhee/Vuzee/releases)
[![Engine](https://img.shields.io/badge/Player-Media3%201.10%20%2B%20libgav1-2563EB)](#video-playback--av1-engine)
[![License](https://img.shields.io/badge/License-GPL--3.0-orange.svg)](LICENSE)

[**Download Latest APK**](https://github.com/Ceyhee/Vuzee/releases/latest) · [**Features**](#-features) · [**Installation**](#-installation) · [**Building from Source**](#-building-from-source) · [**Report Bug**](https://github.com/Ceyhee/Vuzee/issues/new/choose)

</div>

---

## 📥 Download

Download the latest signed APK directly from [**GitHub Releases**](https://github.com/Ceyhee/Vuzee/releases/latest):

| File | Compatibility | Size | Download |
| :--- | :--- | :---: | :--- |
| **`Vuzee-v9-Universal.apk`** | All Android devices (`arm64-v8a`, `armeabi-v7a`, `x86_64`) | ~62.2 MB | [**Download v9 Universal**](https://github.com/Ceyhee/Vuzee/releases/download/v9/Vuzee-v9-Universal.apk) |

> **Upgrade Note:** New releases are signed with the same signing key, so you can install updates directly over an existing Vuzee installation without uninstalling or losing your account/data.

---

## ✨ Features

### 🎬 Video Playback & AV1 Engine
- **Codec Selector (`Auto / AV1 / VP9 / H.264`)**: Pick your preferred streaming codec directly from player settings.
- **Bundled `libgav1` Software AV1 Decoder**: Smoothly plays AV1 up to **1080p60 / 1440p / 4K** even on devices without hardware AV1 support.
- **Safe 10-bit HDR Routing**: Routes 10-bit/12-bit HDR streams to native `MediaCodec` while keeping 8-bit SDR AV1 on `libgav1` with zero surface crashes.
- **Media3 1.10 + FFmpeg Audio**: Powered by AndroidX Media3 with bundled FFmpeg audio decoding (Dolby AC-3 / E-AC-3 support).
- **Background Playback & Picture-in-Picture (PiP)**: Seamless audio-only background play and floating mini-player.

### 🎨 Modern UI & Deep Customization
- **OLED Dark & Liquid Glass UI**: Pure OLED dark surfaces with customizable glass blur, tint density, card corner radius, title line limits, and navigation styles.
- **Color-Matched Blur Avatar Placeholders**: Smooth color-matched blurred orb placeholders sampled from each channel's real avatar palette while images load — zero jarring letter badges or layout shifts.
- **Real-Time Video Filters**: Adjust **Brightness, Contrast, Saturation, Warmth, Sharpness, and Gamma** live during playback with built-in presets (*Original, Vivid, Cinema, Warm, Crisp, Night*).
- **One-Tap Settings Backup & Restore**: Export and import your full Vuzee configuration as a single `.json` file.

### ⬇️ Fast Offline Downloader
- **Per-Download Codec Choice**: Choose **Auto**, **H.264 (MP4)**, **VP9 (WebM)**, or **AV1 (MP4)** directly in the download sheet.
- **Fast Zero-Reencode Muxing**: Joins DASH video + audio tracks in seconds (including archived livestream VODs).
- **Offline Subtitles & Clip Downloads**: Save subtitles alongside videos or download only a chosen start-to-end range.

### 🛡️ Ad-Free, Private & Complete
- **100% Ad-Free** with built-in **SponsorBlock**, **DeArrow**, and **Return YouTube Dislike**.
- **Live Chat Replay**: View synced live chat messages on recorded livestream VODs.
- **Google Account Sign-In**: Full support for Subscriptions, Watch History, Watch Later, Playlists, Likes, and Comments.
- **Full Bahasa Indonesia & English Support**: Switch languages anytime under **Settings → General → App language**.
- **No Forced Update Popups**: Clean, distraction-free experience with no third-party nag dialogs.

---

## 📱 Installation

1. Download **`Vuzee-v9-Universal.apk`** from [**Releases**](https://github.com/Ceyhee/Vuzee/releases/latest).
2. Open the downloaded `.apk` file on your Android device.
3. If prompted, allow **Install unknown apps** for your browser or file manager.
4. Tap **Install** and launch **Vuzee**.
5. *(Optional)* Sign in with your Google account from the profile menu to sync subscriptions and playlists.

---

## 🛠️ Building from Source

### Prerequisites
- **JDK 21** (e.g., Eclipse Temurin 21)
- **Android SDK** (`ANDROID_HOME` configured)
- **Git**

### Build Commands
```bash
git clone https://github.com/Ceyhee/Vuzee.git
cd Vuzee

# Fast build: Universal release APK only
./gradlew :mobile:assembleStmobileRelease -PuniversalOnly

# Full build: All ABI splits (arm64-v8a, armeabi-v7a, x86_64, universal)
./gradlew :mobile:assembleStmobileRelease
```

Built APKs are output to:
```text
mobile/build/outputs/apk/stmobile/release/
```

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) file for details.
