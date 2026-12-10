<div align="center">
  <img alt="MixTube" src="Assets/logo.png" width="120">

  <h3>A privacy-respecting YouTube client for Android phones and Android TV, with a recommendation engine that runs on your device.</h3>

  <p>
    <a href="https://github.com/GayanChinthaka/MixTube/releases/latest"><b>Download APK</b></a> ·
    <a href="#features"><b>Features</b></a> ·
    <a href="#building"><b>Build it yourself</b></a>
  </p>
</div>

---

This is a personal fork of [Flow](https://github.com/Flow-Tube/Flow) by A-EDev, trimmed down for use on one phone and one Android TV box. Compared with the original it has:

- no YouTube Music player, lyrics, Discord, scrobbling, donation prompt, notes or first-run onboarding;
- a single build (no separate FOSS build), whose in-app updater checks this repository's releases;
- English only.

---

## Features

### Video
- Playback with ExoPlayer (Media3), with quality switching
- SponsorBlock, DeArrow and Return YouTube Dislike
- Background playback and Picture-in-Picture
- Casting to smart TVs and media boxes over DLNA/UPnP
- Chapters, subtitles, playback speed, sleep timer and an equalizer
- Gesture controls for brightness, volume and seeking
- Downloads, and playback of media files already on the device

### Phone and TV
- An Android TV interface that works with a remote
- Device sync: copy your data to another device once with a QR code, or keep devices linked
- "Play on": send what you are watching to another of your devices

### Recommendations (MixTubeNeuro)
- Runs entirely on the device: no account, no server, no telemetry
- Learns from what you watch, skip, like, dislike and search for
- Keeps the feed from collapsing into the same few topics
- Shows what it has learned, and lets you adjust, export or reset it

### Library and privacy
- Watch history, playlists, subscriptions and Shorts, all stored locally
- No Google account, ads, analytics or tracking
- Backup and restore, and import from NewPipe and YouTube (Google Takeout)

---

## Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center"><b>Home</b><br><img src="Assets/Home.jpeg" width="240"></td>
      <td align="center"><b>Video player</b><br><img src="Assets/VideoPlayer.jpeg" width="240"></td>
      <td align="center"><b>Shorts</b><br><img src="Assets/Shorts.jpeg" width="240"></td>
    </tr>
    <tr>
      <td align="center"><b>Subscriptions</b><br><img src="Assets/Subscriptions.jpeg" width="240"></td>
      <td align="center"><b>Channel</b><br><img src="Assets/Channel.jpeg" width="240"></td>
      <td align="center"><b>Playlist</b><br><img src="Assets/Playlist.jpeg" width="240"></td>
    </tr>
    <tr>
      <td align="center"><b>Library</b><br><img src="Assets/Library.jpeg" width="240"></td>
      <td align="center"><b>Your taste</b><br><img src="Assets/YourTaste.jpeg" width="240"></td>
      <td align="center"></td>
    </tr>
  </table>
</div>

The screenshots come from the original project and may show features this fork no longer has.

---

## Download

Get the APK from the [latest release](https://github.com/GayanChinthaka/MixTube/releases/latest).

| Your device | APK |
| :--- | :--- |
| Most phones and TV boxes (64-bit, `arm64-v8a`) | `mixtube-arm64-v8a.apk` |
| Older 32-bit devices (`armeabi-v7a`) | `mixtube-armeabi-v7a.apk` |
| Any device (universal, larger download) | `mixtube.apk` |

`checksums.txt` in each release lists the SHA-256 of every APK. Requires Android 8.0 or newer.

The APKs are signed with this certificate (SHA-256), which you can check with [AppVerifier](https://github.com/soupslurpr/AppVerifier):
`19:3E:10:11:06:EF:81:F7:64:92:E2:AC:5E:D0:31:84:E0:8F:39:D1:9A:BF:F0:EC:1D:C6:99:B4:47:95:16:79`

---

<a id="building"></a>
## Building

Debug build:

```bash
./gradlew :app:assembleGithubDebug
```

Release build, signed with your own key:

1. Put the keystore at `app/keystore/release.keystore` (ignored by git).
2. Add the signing details to `local.properties` in the project root (also ignored by git):

   ```properties
   STORE_PASSWORD=...
   STORE_ALIAS=...
   KEY_PASSWORD=...
   ```

3. Build:

   ```bash
   ./gradlew :app:assembleGithubRelease
   ```

The APKs are written to `app/build/outputs/apk/github/release/`.

---

## Acknowledgments

- **[Flow](https://github.com/Flow-Tube/Flow)** by A-EDev, the project this fork is based on.
- **[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor)** and **[NewPipe](https://github.com/TeamNewPipe/NewPipe)**, where MixTube's data extraction began.
- **[PipePipe](https://codeberg.org/NullPointerException/PipePipe)** and its [developer docs](https://priveetee.github.io/Docs-PipePipe/), for the SABR and InnerTube playback reference.
- **[LibreTube](https://github.com/LibreTube/LibreTube)**, for SponsorBlock and DeArrow handling.
- **[Media3 / ExoPlayer](https://github.com/androidx/media)**, **[Jetpack Compose](https://developer.android.com/jetpack/compose)** and **[Material Design 3](https://m3.material.io/)**.

---

## License

MixTube is free software under the **GNU General Public License v3** ([License](License)).

Copyright © 2025-2026 A-EDev. Changes in this fork are distributed under the same license.
