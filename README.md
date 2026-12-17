<div align="center">
  <img alt="MixTube" src="Assets/logo.png" width="120">

  <h3>A YouTube client for Android phones and Android TV, with recommendations worked out on your own device.</h3>

  <p>
    <a href="https://github.com/GayanChinthaka/MixTube/releases/latest"><b>Download</b></a> ·
    <a href="#features"><b>Features</b></a> ·
    <a href="#building"><b>Build it yourself</b></a>
  </p>
</div>

---

MixTube is a personal fork of [Flow](https://github.com/Flow-Tube/Flow) by A-EDev, kept small for one phone and one Android TV box. It has one build, in English only, and its updater installs new versions from this repository's releases.

## Features

### Watching
- Video playback built on Media3 (ExoPlayer), with quality, speed, subtitles, chapters, a sleep timer and an equalizer
- Background play and picture-in-picture
- Swipe gestures for brightness, volume and seeking
- Casting to Google Cast devices, with the phone working as the remote
- Downloads, and playback of video and audio files already on the device

### Feed and recommendations
- Recommendations from MixTubeNeuro, which runs on the device and learns from what you watch, skip, like and search for
- Home, Subscriptions and Shorts feeds, each with its own settings for Shorts, watched videos and shelves
- SponsorBlock, DeArrow and Return YouTube Dislike
- A filter that hides channels listed as AI-generated content
- MixTube Recap: what you watched, by day and by month

### Your devices
- An Android TV interface that works with the remote
- Sync devices: link up to two devices with a QR code or a 6-digit code, and keep library, history and profile in step, end-to-end encrypted
- Play on: move what you are watching to your other device, or control playback on it
- Optional YouTube sign-in, to sync subscriptions, playlists, liked videos and watch history both ways

### Privacy
- No ads, analytics or tracking
- History, playlists and subscriptions are stored on the device
- Incognito mode, which pauses learning and search history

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
      <td align="center"><b>Library</b><br><img src="Assets/Library.jpeg" width="240"></td>
    </tr>
  </table>
</div>

The screenshots come from Flow and do not show every change in MixTube.

## Download

Get the APK from the [latest release](https://github.com/GayanChinthaka/MixTube/releases/latest). MixTube needs Android 8.0 or newer.

| Device | File |
| :--- | :--- |
| Most phones and TV boxes (64-bit ARM) | `mixtube-arm64-v8a.apk` |
| Older 32-bit ARM devices | `mixtube-armeabi-v7a.apk` |
| Emulators and x86 devices | `mixtube-x86_64.apk`, `mixtube-x86.apk` |
| Any device (larger download) | `mixtube.apk` |

Each release has a `checksums-sha256.txt` with the SHA-256 of every APK. The APKs are signed with this certificate, which [AppVerifier](https://github.com/soupslurpr/AppVerifier) can check:

`19:3E:10:11:06:EF:81:F7:64:92:E2:AC:5E:D0:31:84:E0:8F:39:D1:9A:BF:F0:EC:1D:C6:99:B4:47:95:16:79`

After the first install, open **Settings > Updater** to check for and install new versions.

<a id="building"></a>
## Building

Debug build:

```bash
./gradlew :app:assembleGithubDebug
```

Release build, signed with your own key:

1. Put the keystore at `app/keystore/release.keystore`. Git ignores it.
2. Add the signing details to `local.properties` in the project root, which git also ignores:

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

## Acknowledgments

- **[Flow](https://github.com/Flow-Tube/Flow)** by A-EDev, the project MixTube is based on
- **[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor)** and **[NewPipe](https://github.com/TeamNewPipe/NewPipe)**, where the data extraction began
- **[PipePipe](https://codeberg.org/NullPointerException/PipePipe)** and its [developer docs](https://priveetee.github.io/Docs-PipePipe/), for the playback reference
- **[LibreTube](https://github.com/LibreTube/LibreTube)**, for SponsorBlock and DeArrow handling
- **[Media3](https://github.com/androidx/media)**, **[Jetpack Compose](https://developer.android.com/jetpack/compose)** and **[Material Design 3](https://m3.material.io/)**

## License

MixTube is free software under the **GNU General Public License v3** (see [License](License)).

Copyright © 2025-2026 A-EDev. Changes in this fork are distributed under the same license.
