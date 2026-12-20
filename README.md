<div align="center">

# ðŸŽ§ BarrMusic

### A sleek, powerful music player for Android

**Stream. Upload. Vibe.**  
BarrMusic is a feature-packed Android music app built for people who want their library, their style, and their sound in one place.

[![Latest Release](https://img.shields.io/github/v/release/hanzeroe-lang/barrmusic?style=for-the-badge&labelColor=0d1117&color=34C759)](https://github.com/hanzeroe-lang/barrmusic/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/hanzeroe-lang/barrmusic/total?style=for-the-badge&labelColor=0d1117&color=34C759)](https://github.com/hanzeroe-lang/barrmusic/releases)
[![Platform](https://img.shields.io/badge/Platform-Android-34C759?style=for-the-badge&labelColor=0d1117&logo=android&logoColor=white)](#-download)
[![Built with](https://img.shields.io/badge/Built%20with-Kotlin-7F52FF?style=for-the-badge&labelColor=0d1117&logo=kotlin&logoColor=white)](#)

<br/>

[**â¬‡ï¸ Download**](#-download) â€¢ [**âœ¨ Features**](#-features) â€¢ [**ðŸ“¤ Personal Uploads**](#-personal-music-uploads) â€¢ [**ðŸ”Š Spatial Audio**](#-spatial-audio-beta) â€¢ [**ðŸ› ï¸ Build**](#-build-from-source) â€¢ [**ðŸ“„ Notes**](#-notes)

</div>

---

## âœ¨ Features

### ðŸŽµ Playback & Library
- **YouTube Music streaming** â€” search, browse, and play songs, albums, artists, and playlists.
- **Personal Music uploads** â€” import your own audio files into the app (app-private storage) and play them like normal tracks.
- **Personal Music library section** â€” uploaded songs appear in a dedicated **Personal Music** area in your Library.
- **Local music support** â€” play audio already on your device.
- **Playlists & queue controls** â€” build your queue, reorder, shuffle, repeat, and keep the music flowing.
- **Offline downloads** â€” save music for listening when you're away from a connection.
- **Background playback** â€” keeps playing with proper media controls/notifications.

### ðŸ”Š Sound & Player
- **Spatial Audio [Beta]** â€” real-time spatial processing for a wider, more immersive 3D soundstage (off by default, works on any phone).
- **Karaoke mode** â€” vocal-reduction/karaoke experience with auto-downloaded model support.
- **Automix / smart transitions** â€” smoother song-to-song listening (models auto-downloaded by default).
- **Volume bar lock** â€” optional setting to prevent accidental volume swipes (device volume buttons still work).
- **Clean player UI** â€” compact layout, polished controls, and artwork-focused now playing screen.
- **Lyrics support** â€” synced/plain lyrics display with multiple providers.

### ðŸŽ¨ Experience & Customization
- **BarrMusic branding** â€” fresh identity, emerald accent UI, and custom icon.
- **Emerald accent theme** â€” selected nav/tabs and key UI accents use Dolby green.
- **Dynamic visuals** â€” beautiful now playing layouts and artwork-driven feel.
- **Replay / yearly recap** â€” jump back into your listening highlights.

### ðŸ”Œ Connectivity & Extras
- **Default Qobuz addon preconfigured** â€” `https://qbz-api.fly.dev` is included by default (no manual setup needed).
- **Source/addon support** â€” configurable music sources.
- **Spotify integration** (where supported) â€” connect and access playlists.
- **Discord Rich Presence** â€” show what youâ€™re listening to.
- **Scrobbling support** â€” Last.fm / ListenBrainz integration.
- **In-app updates** â€” checks this repo's GitHub Releases for new BarrMusic versions.

---

## ðŸ“¤ Personal Music Uploads

BarrMusic includes a built-in upload flow for your own tracks:

- ðŸ“ Pick an **audio file** from your device
- ðŸ–¼ï¸ Add a **still cover image** (image only)
- ðŸ·ï¸ Set **title, artist(s), album, quality, explicit**
- ðŸ“ Paste **lyrics** (optional)
- ðŸ’¾ Files are copied into **app-private storage** (no extra storage permission flow needed for the imported copy)
- ðŸ“š Uploaded tracks appear in **Library â†’ Personal Music**
- ðŸ—‘ï¸ Uploaded songs can be deleted from your library

> Tip: After uploading, open **Library** and tap **Personal Music**.

---

## ðŸ”Š Spatial Audio [Beta]

Spatial Audio [Beta] is an optional real-time audio effect designed to make stereo tracks feel more immersive:

- ðŸŒŒ Wider, roomier soundstage
- ðŸŽ§ Works with regular headphones
- âš¡ Real-time processing in the player audio chain
- ðŸ”• Off by default (enable in **Settings**)

---

## â¬‡ï¸ Download

Get the latest APK from the **[Releases page](https://github.com/hanzeroe-lang/barrmusic/releases/latest)**.

### ðŸ“¦ Which APK should I install?
- **`BarrMusic-v*-universal.apk`** â€” recommended for most users
- **`BarrMusic-v*-arm64-v8a.apk`** â€” smaller download for most modern Android phones

### ðŸ“² Install steps
1. Download the APK from Releases
2. Open it on your Android device
3. Allow **Install unknown apps** if Android asks
4. Install and enjoy ðŸŽ¶

---

## ðŸ› ï¸ Build from Source

```bash
# Clone
git clone https://github.com/hanzeroe-lang/barrmusic.git
cd barrmusic

# Build (Windows PowerShell example)
$env:JAVA_HOME='C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot'
.\gradlew.bat :app:assembleProdRelease
```

### Requirements
- Android SDK
- JDK 21
- Gradle wrapper (included)

---

## ðŸ“± Project Status

BarrMusic is actively being customized and improved.  
Current focus areas include:
- smoother uploads/library management
- better playback polish
- more reliable karaoke/automix behavior
- UI refinements and performance improvements

---

## ðŸ™Œ Credits

- Based on the open-source **[BitChord](https://github.com/kushagrasinghx/BitChord)** project and its contributors.
- Lyrics/provider ecosystem and upstream integrations credited to their respective original projects/authors.

---

## ðŸ“„ Notes

- This project is **not affiliated with or endorsed by YouTube, Google, Dolby Laboratories, or Spotify**.
- Dolby is a trademark of Dolby Laboratories; this project name/branding is used for this independent app build.
- Use responsibly and in accordance with local laws and platform terms.

---

<div align="center">

**Made with â¤ï¸ for music lovers.**

</div>


