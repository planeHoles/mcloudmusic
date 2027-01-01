# Third-party notices

## AndroidLiquidGlass (Backdrop)

The Liquid Glass blur, lens refraction, highlight and shadow surfaces are
powered by Backdrop from AndroidLiquidGlass:

- Project: <https://github.com/Kyant0/AndroidLiquidGlass>
- Author: Kyant0
- Version: `io.github.kyant0:backdrop:1.0.0`
- License: Apache License 2.0
- Used in: `android/app/src/main/java/com/mcloudmusic/app/LiquidGlassUi.kt`
  (bottom mini player, Now Playing dock, glass buttons, slider track/thumb and
  source pill). The library is consumed as a Maven dependency; no library
  source is copied into this repository.
- License text: [`licenses/ANDROID_LIQUID_GLASS-APACHE-2.0.txt`](licenses/ANDROID_LIQUID_GLASS-APACHE-2.0.txt)

## ZXing

- Project: <https://github.com/zxing/zxing>
- Artifact: `com.google.zxing:core:3.5.3`
- License: Apache License 2.0 (same license text as above)
- Used for generating the Quark login QR code bitmap in `QuarkScreens.kt`.

## Jellyfin Media3 FFmpeg decoder

The software audio fallback in `QuarkRenderersFactory` uses Jellyfin's Media3
FFmpeg decoder extension to decode DTS / DTS-HD, AC3, EAC3, TrueHD / MLP, AAC,
ALAC, FLAC and MP3 when the Android device has no platform decoder:

- Project: <https://github.com/jellyfin/jellyfin-androidx-media>
- Artifact: `org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1`
- Bundled native library: `libffmpegJNI.so` (FFmpeg `Lavc60.3.100`, arm64-v8a / armeabi-v7a / x86_64 / x86)
- License: GNU General Public License v3.0 (GPL-3.0)
- Used in: `android/app/src/main/java/com/mcloudmusic/app/QuarkRenderersFactory.kt`
- License text: [`licenses/JELLYFIN-MEDIA3-FFMPEG-GPL-3.0.txt`](licenses/JELLYFIN-MEDIA3-FFMPEG-GPL-3.0.txt)
- Note: Because this GPL-3.0 decoder is linked into the Release APK, redistribution of that APK must comply with GPL-3.0. Personal sideloading is unaffected.

## song-recognizer (Shazam fingerprint & lookup adapter)

The 听歌识曲 (song recognition) feature ports the Shazam signature algorithm
and lookup/parse flow from song-recognizer by KnightHat:

- Project: <https://github.com/knighthat/song-recognizer>
- Author: KnightHat
- License: GNU General Public License v3.0 or later (GPL-3.0-or-later)
- Used in: `SongSignature.kt`, `ShazamRecognizer.kt`, `SongRecognizerScreen.kt` and `RecognizerActivity.kt`
- Upstream note: the signature algorithm is adapted from Metrolist's
  ShazamSignatureGenerator (GPL-3.0) and SongRec (GPL-3.0).
- Changes: Signature.kt is used with `java.util.Base64`; the Shazam HTTP call and
  JSON parsing are reimplemented on QuarkMedia's existing OkHttp + org.json
  stack; the launcher-shortcut UI and AudioRecord capture are new.
- License text: [`licenses/SONG-RECOGNIZER-GPL-3.0.txt`](licenses/SONG-RECOGNIZER-GPL-3.0.txt)
- Shazam has no public API. The recognizer calls Shazam's undocumented Android
  endpoint, is not affiliated with or endorsed by Shazam, and may stop working
  or be rate-limited at any time. Only the audio fingerprint signature is sent;
  raw recordings stay on the phone.

## Fonts

No custom font is bundled in the Android APK as of v0.11.0. Lyrics and video
subtitles use the Android system default typeface, so there is no extra font
payload or font-license dependency.

## Tempo

Tempo is only referenced as a research subject and fallback client. Its icon
and code are no longer included in the Android app: as of v0.10.3 the launcher
icon and in-app brand mark are original assets (the "Soft Capsules" Dusk icon).
The historical GPL-3.0 reference text remains in
`licenses/TEMPO-GPL-3.0.txt`.

## Tingyu (听屿)

The Quark Drive folder-listing, direct-link resolution, rotating-cookie and
in-app WebView login flow in the Android client were adapted from Tingyu:

- Project: <https://github.com/halunhaku/tingyu>
- Reference revision: `main` at `3b5eb1d` (2026-12-20)
- Used in: `android/app/src/main/java/com/mcloudmusic/app/QuarkClient.kt`,
  `QuarkModels.kt`, `QuarkScreens.kt` and related files.

```
MIT License

Copyright (c) 2026 halunhaku

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
