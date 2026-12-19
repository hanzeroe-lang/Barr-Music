<div align="center">

# 🎧 Dolby Music

### A sleek, powerful music player for Android

**Stream. Upload. Vibe.**  
Dolby Music is a feature-packed Android music app built for people who want their library, their style, and their sound in one place.

[![Latest Release](https://img.shields.io/github/v/release/hanzeroe-lang/dolby-music?style=for-the-badge&labelColor=0d1117&color=34C759)](https://github.com/hanzeroe-lang/dolby-music/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/hanzeroe-lang/dolby-music/total?style=for-the-badge&labelColor=0d1117&color=34C759)](https://github.com/hanzeroe-lang/dolby-music/releases)
[![Platform](https://img.shields.io/badge/Platform-Android-34C759?style=for-the-badge&labelColor=0d1117&logo=android&logoColor=white)](#-download)
[![Built with](https://img.shields.io/badge/Built%20with-Kotlin-7F52FF?style=for-the-badge&labelColor=0d1117&logo=kotlin&logoColor=white)](#)

<br/>

[**⬇️ Download**](#-download) • [**✨ Features**](#-features) • [**📤 Personal Uploads**](#-personal-music-uploads) • [**🔊 Spatial Audio**](#-spatial-audio-beta) • [**🛠️ Build**](#-build-from-source) • [**📄 Notes**](#-notes)

</div>

---

## ✨ Features

### 🎵 Playback & Library
- **YouTube Music streaming** — search, browse, and play songs, albums, artists, and playlists.
- **Personal Music uploads** — import your own audio files into the app (app-private storage) and play them like normal tracks.
- **Personal Music library section** — uploaded songs appear in a dedicated **Personal Music** area in your Library.
- **Local music support** — play audio already on your device.
- **Playlists & queue controls** — build your queue, reorder, shuffle, repeat, and keep the music flowing.
- **Offline downloads** — save music for listening when you're away from a connection.
- **Background playback** — keeps playing with proper media controls/notifications.

### 🔊 Sound & Player
- **Spatial Audio [Beta]** — real-time spatial processing for a wider, more immersive 3D soundstage (off by default, works on any phone).
- **Karaoke mode** — vocal-reduction/karaoke experience with auto-downloaded model support.
- **Automix / smart transitions** — smoother song-to-song listening (models auto-downloaded by default).
- **Volume bar lock** — optional setting to prevent accidental volume swipes (device volume buttons still work).
- **Clean player UI** — compact layout, polished controls, and artwork-focused now playing screen.
- **Lyrics support** — synced/plain lyrics display with multiple providers.

### 🎨 Experience & Customization
- **Dolby Music branding** — fresh identity, emerald accent UI, and custom icon.
- **Emerald accent theme** — selected nav/tabs and key UI accents use Dolby green.
- **Dynamic visuals** — beautiful now playing layouts and artwork-driven feel.
- **Replay / yearly recap** — jump back into your listening highlights.

### 🔌 Connectivity & Extras
- **Default Qobuz addon preconfigured** — `https://qbz-api.fly.dev` is included by default (no manual setup needed).
- **Source/addon support** — configurable music sources.
- **Spotify integration** (where supported) — connect and access playlists.
- **Discord Rich Presence** — show what you’re listening to.
- **Scrobbling support** — Last.fm / ListenBrainz integration.
- **In-app updates** — checks this repo's GitHub Releases for new Dolby Music versions.

---

## 📤 Personal Music Uploads

Dolby Music includes a built-in upload flow for your own tracks:

- 📁 Pick an **audio file** from your device
- 🖼️ Add a **still cover image** (image only)
- 🏷️ Set **title, artist(s), album, quality, explicit**
- 📝 Paste **lyrics** (optional)
- 💾 Files are copied into **app-private storage** (no extra storage permission flow needed for the imported copy)
- 📚 Uploaded tracks appear in **Library → Personal Music**
- 🗑️ Uploaded songs can be deleted from your library

> Tip: After uploading, open **Library** and tap **Personal Music**.

---

## 🔊 Spatial Audio [Beta]

Spatial Audio [Beta] is an optional real-time audio effect designed to make stereo tracks feel more immersive:

- 🌌 Wider, roomier soundstage
- 🎧 Works with regular headphones
- ⚡ Real-time processing in the player audio chain
- 🔕 Off by default (enable in **Settings**)

---

## ⬇️ Download

Get the latest APK from the **[Releases page](https://github.com/hanzeroe-lang/dolby-music/releases/latest)**.

### 📦 Which APK should I install?
- **`DolbyMusic-v*-universal.apk`** — recommended for most users
- **`DolbyMusic-v*-arm64-v8a.apk`** — smaller download for most modern Android phones

### 📲 Install steps
1. Download the APK from Releases
2. Open it on your Android device
3. Allow **Install unknown apps** if Android asks
4. Install and enjoy 🎶

---

## 🛠️ Build from Source

```bash
# Clone
git clone https://github.com/hanzeroe-lang/dolby-music.git
cd dolby-music

# Build (Windows PowerShell example)
$env:JAVA_HOME='C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot'
.\gradlew.bat :app:assembleProdRelease
```

### Requirements
- Android SDK
- JDK 21
- Gradle wrapper (included)

---

## 📱 Project Status

Dolby Music is actively being customized and improved.  
Current focus areas include:
- smoother uploads/library management
- better playback polish
- more reliable karaoke/automix behavior
- UI refinements and performance improvements

---

## 🙌 Credits

- Based on the open-source **[BitChord](https://github.com/kushagrasinghx/BitChord)** project and its contributors.
- Lyrics/provider ecosystem and upstream integrations credited to their respective original projects/authors.

---

## 📄 Notes

- This project is **not affiliated with or endorsed by YouTube, Google, Dolby Laboratories, or Spotify**.
- Dolby is a trademark of Dolby Laboratories; this project name/branding is used for this independent app build.
- Use responsibly and in accordance with local laws and platform terms.

---

<div align="center">

**Made with ❤️ for music lovers.**

</div>
