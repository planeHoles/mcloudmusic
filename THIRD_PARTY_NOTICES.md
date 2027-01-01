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

## LXGW WenKai Lite

- Project: <https://github.com/lxgw/LxgwWenKai-Lite>
- Font: `LXGWWenKaiLite-Medium.ttf` (v1.530), bundled as `res/font/lxgw_wenkai_medium.ttf`
- License: SIL Open Font License 1.1
- Used as the lyric font in Now Playing. Full license text:
  [`licenses/LXGW-WENKAI-LITE-OFL.txt`](licenses/LXGW-WENKAI-LITE-OFL.txt)

## Tempo

The Android launcher icon and in-app brand mark are copied from Tempo:

- Project: <https://github.com/CappielloAntonio/tempo>
- Author: CappielloAntonio
- License: GNU General Public License v3.0 (GPL-3.0)
- Source assets:
  - `app/src/main/res/mipmap-*/ic_launcher*.png`
  - `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
  - `drawable-nodpi/tempo_icon.png` (the official `ic_launcher.png`, used in-app as the brand mark)
- The icon assets are unmodified. If you redistribute mcloudmusic, the GPL-3.0
  terms for these icon assets apply; the full license text is in
  [`licenses/TEMPO-GPL-3.0.txt`](licenses/TEMPO-GPL-3.0.txt).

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
