<div align="center">

<img src="docs/assets/icon.png" width="112" alt="QuarkMedia icon" />

# QuarkMedia

**把云盘当硬盘用的极简 Android 影音播放器**

> 这个时代，流量基本不要钱；手机里真正珍贵的是那点存储。

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Release](https://img.shields.io/github/v/release/planeHoles/mcloudmusic)](https://github.com/planeHoles/mcloudmusic/releases/latest)
[![APK](https://img.shields.io/badge/APK-9.19%20MB-24292F?logo=android&logoColor=white)](https://github.com/planeHoles/mcloudmusic/releases/latest)

[主要功能](#主要功能) · [界面截图](#界面截图) · [快速开始](#快速开始) · [构建](#从源码构建) · [设计取舍](#为什么是-cloud-native) · [已知限制](#已知限制与免责声明)

</div>

---

## 为什么做 QuarkMedia

我们正在经历一个很有意思的变化：**移动流量越来越充足、越来越便宜，而手机本地存储依然珍贵**。为了听几首歌、看几部电影，把几十 GB 的文件反复下载、同步、占满手机，其实已经不划算了。

QuarkMedia 因此选择了另一条路：**云盘就是数据源，手机只做播放器。**

- **不下载媒体文件**：音乐、电影、课程视频直接从夸克网盘流式播放，音视频本体不落到手机存储。
- **不占手机媒体空间**：本机只保留极小的目录元数据索引（JSON）、已加密的登录凭据，以及按需缓存的封面/海报/歌词小文件。
- **不需要 NAS、不需要电脑常开、不需要 Tailscale/VPN**：Android 端只依赖手机和夸克网盘账号。
- **极简，没有多余功能**：没有推荐流、没有广告、没有社交、没有签到任务、没有游戏中心、没有“猜你喜欢”。打开就是选文件夹、看内容、播放。

> **Cloud-native media：把云盘当磁盘挂载进你的手机使用习惯，而不是把云盘同步进手机。**

## 主要功能

### 云盘直连（夸克网盘）

- 夸克 App 扫码登录、短信 WebView 登录、Cookie 粘贴登录三种方式
- Cookie 使用 Android Keystore **AES-256-GCM** 加密保存，退出登录即清理
- 原生直连 `file/sort` 分页遍历目录、`file/download` 解析直链；**没有中间服务器**
- 播放采用 20 MiB 定长 Range 分窗读取，绕过夸克 CDN 对开放式 Range 的限速
- 分块响应会从 `Content-Range` 解析资源总字节数并返回给 Media3，修复无 Xing/VBRI 时长头的 CBR MP3 被显示为 `0:00` / 进度滑块满格的问题
- 链接过期/401/403/412 自动刷新一次并重试

### 音乐

- **多文件夹列表**：可为音乐页签添加多个夸克文件夹，各自维护独立缓存与扫描状态；点进文件夹才展示其中的专辑与歌曲
- 专辑架 + 歌曲列表 + 搜索；支持 MP3 / FLAC / M4A 等常见音频
- **歌曲删除**：在歌曲列表或专辑详情**长按歌曲行约 0.7 秒**，水波纹扩散并显示「继续按住 / 松手删除」；达到时长后松手弹出确认框，确认后**同时从列表移除并永久删除夸克网盘原文件**。短按仍正常播放，提前松手或手指移出取消
- **真实总时长**：无 Xing/VBRI 时长头的 CBR MP3（如 U 盘合集）通过资源总大小估算时长，在「正在播放」显示真实总时长并正常推进
- 封面与歌词：优先使用目录内 `cover.*` 与同名 `.lrc`；若文件夹没有封面/歌词（如「U盘车载专用」这类合集），自动解析 MP3 的 ID3v2 标签：标题/歌手/专辑、内嵌 APIC 封面（同目录共享缓存、并发限流+失败重试）与 USLT 歌词；兼容「歌手 - 歌名」「歌手-歌名」「歌名--歌手」文件名与字段颠倒，歌词按 **网易云歌词 → LRCLIB** 顺序匹配（清洗 Live/Remix/音质描述括号，严格校验规范化歌名与歌手避免同名错配；纯音乐/DJ 混音/有声节目等无歌词曲目显示“暂无歌词”）
- 沉浸式「正在播放」：模糊封面背景、同步歌词、白瓷玻璃控制栏、暮色/晨光两套主题
- **长歌名 LED 跑马灯**：「正在播放」标题超出宽度时先停留显示开头，再匀速向左滚动展示完整歌名，停顿后回滚到开头循环；短标题保持静止。歌曲列表/专辑页默认仍为单行省略，**点一下歌曲行选中**（高亮 + 「再点播放」）后才开始走马灯，再点一次才播放；未选中项不滚动
- 后台播放、MediaSession 通知栏/锁屏控制
- **系统默认字体**（安装包不内置字体，不额外占体积）

### 视频

- 底部悬浮玻璃双页签「音乐 / 视频」；视频有自己的文件夹列表与缓存索引
- **自动封面帧**：通过夸克视频预览接口按需获取 640×360 海报帧并本地缓存，列表不再只是黑色占位
- **竖屏视频自适应（手机竖屏优化）**：读取夸克 `video_width / video_height` 与旋转标记写入视频索引；手机竖屏下播放竖屏视频时自动进入全屏沉浸式布局（全屏画面 + 自动隐藏的叠加控制层），不再被塞进 16:9 小框。播放器还会用实时 `VideoSize` 兜底，旧缓存没有宽高时也能识别竖屏。横屏视频保持原有“16:9 画面 + 下方信息/控制”布局；手动横屏、按住 2×、字幕、倍速与控制层自动隐藏全部保留
- **长视频文件名 LED 跑马灯**：播放页大标题与全屏顶部标题超出宽度时自动单行向左滚动展示完整文件名，停顿后回滚循环；短标题保持静止。标题需要滚动时，控制层自动隐藏会等到完整文件名展示一轮后再执行。**视频库卡片默认单行省略，点一下卡片选中**（描边高亮 + 「再点播放」）后，卡片标题与合集名才开始走马灯，再点一次才进入播放；顶部文件夹标题点一下也可触发走马灯，未选中项静止
- **视频删除**：与歌曲统一为**长按水波纹**手势：在视频库长按卡片约 0.7 秒，水波纹扩散并显示「继续按住 / 松手删除」；达到时长后松手弹出确认框，确认后**同时移出视频列表并永久删除夸克网盘原文件**。短按正常进入播放，提前松手或手指移出取消；播放页的按住 2× 快进不受影响
- 独立 ExoPlayer 视频播放页：竖屏 16:9 视频区 + 播放控制面板，横屏全屏
- 字幕：自动匹配同目录 `srt / vtt / ass / ssa`，也可从系统文件选择器选择本地字幕；Compose 叠加层渲染
- 倍速：0.5× / 0.75× / 1× / 1.25× / 1.5× / 2×
- **按住画面 2× 快进**，松开恢复之前选择的倍速
- **控制层自动隐藏**：播放中约 3 秒无操作，时间轴、标题/控制面板与竖屏下方信息自动淡出；轻点画面重新显示，再点隐藏；暂停、播放结束、缓冲时保持显示；打开倍速菜单或按住 2× 时不自动隐藏；横屏字幕保留，控制层隐藏时自动下移
- 进度拖动、播放/暂停/重播、横竖屏切换、下一个视频
- **FFmpeg 音频软解兜底**：DTS / DTS-HD、AC3 / EAC3、TrueHD / MLP、AAC、ALAC、FLAC、MP3；平台硬解优先，遇到手机不支持的影片音轨时自动软解，解决这类 DTS/AC3 片源“有画面没声音”的问题

### 听歌识曲

- **长按桌面 QuarkMedia 图标 → 点「听歌识曲」**，直接打开识别页（Android 静态 App Shortcut）
- **渐进式边听边识别**：最多聆听约 10 秒，在约第 4 秒、第 7 秒和采集结束时分别尝试匹配；任一次命中就立即停止录音并显示结果（多数清晰音乐 4–7 秒即可出结果）
- 16 kHz 单声道 PCM 在内存中生成 Shazam 音频指纹；**原始录音不落盘、不上传**，只向 Shazam 发送音频指纹
- 识别结果展示专辑封面、歌名、艺人、专辑；支持「再听一首」，权限被拒时可前往系统设置授权
- 基于开源的 [song-recognizer](https://github.com/knighthat/song-recognizer) 指纹与查询实现移植，无 API Key；调用 Shazam 未公开接口，可能随时变更
- 支持语言/地区自动跟随系统，每次识别请求至少间隔 3 秒自动节流

### 界面与体积

- Apple 风格极简界面：大标题、内容优先封面、悬浮玻璃页签/迷你播放器、自动弹性的文件夹列表
- 自研「圆角律动 · 暮色」自适应图标：炭黑暖底 + 琥珀柔光 + 7 根圆角声柱，含 monochrome 主题图标层
- 暮色（默认，炭黑 + 琥珀橙）/ 晨光（纯白 + 玫红）两套主题
- R8 代码压缩 + 资源压缩 Release 构建：完整功能 APK 约 **9.24 MB**（含四 ABI 的 FFmpeg 音频解码库与听歌识曲；不含 FFmpeg 时约 3.2 MB）
- 无广告、无统计 SDK、无第三方追踪

## 界面截图

> 以下截图均为 **暮色（暗色）主题** 实拍，来自开发测试网盘，仅用于展示界面与交互。

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/01-music-folders.jpg" width="280" alt="音乐文件夹列表" /><br />
      <sub><b>音乐页签</b> · 多文件夹列表，点进去看该文件夹的内容</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/02-music-library.jpg" width="280" alt="音乐文件夹详情" /><br />
      <sub><b>文件夹详情</b> · 专辑架 + 歌曲列表，不再挂固定推荐封面</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/03-now-playing.jpg" width="280" alt="正在播放" /><br />
      <sub><b>正在播放</b> · 模糊封面 + 同步歌词 + 系统字体 + 玻璃控制栏</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/04-video-folders.jpg" width="280" alt="视频文件夹列表" /><br />
      <sub><b>视频页签</b> · 音乐与视频文件夹互相独立，可各自添加多个</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/05-video-posters.jpg" width="280" alt="视频列表封面帧" /><br />
      <sub><b>视频库</b> · 自动获取真实封面帧，按需加载并本地缓存</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/06-video-subtitle.jpg" width="280" alt="视频字幕" /><br />
      <sub><b>视频播放</b> · 自动匹配/本地选择字幕，叠加显示在画面上</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/07-video-landscape.jpg" width="280" alt="横屏播放" /><br />
      <sub><b>横屏全屏</b> · 视频铺满，字幕与控制条叠加</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/08-hold-2x.jpg" width="280" alt="按住 2 倍快进" /><br />
      <sub><b>按住 2× 快进</b> · 按住画面进入 2×，松开恢复原倍速</sub>
    </td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/09-recognize.jpg" width="280" alt="听歌识曲" /><br />
  <sub><b>听歌识曲</b> · 长按桌面图标唤起，边听边识别，通常 4–7 秒出结果（最多约 10 秒）</sub>
</p>
<p align="center">
  <img src="docs/screenshots/10-video-longpress-ripple.png" width="280" alt="视频长按水波纹删除" /><br />
  <sub><b>视频删除</b> · 长按卡片约 0.7 秒出现水波纹，显示「松手删除」后松开确认，同时从列表和网盘彻底删除</sub>
</p>
<p align="center">
  <img src="docs/screenshots/12-song-longpress-ripple.png" width="280" alt="歌曲长按水波纹删除" /><br />
  <sub><b>歌曲删除</b> · 歌曲行同样长按约 0.7 秒触发水波与「松手删除」，提示文字完整位于独立胶囊内</sub>
</p>
<p align="center">
  <img src="docs/screenshots/13-portrait-video-fullscreen.png" width="280" alt="竖屏视频全屏沉浸式播放" /><br />
  <sub><b>竖屏视频自适应</b> · 手机竖屏下 X-Video 等竖屏素材自动全屏沉浸播放，控制层叠加显示并自动隐藏</sub>
</p>

## 快速开始

### 1. 安装

从 [GitHub Releases](https://github.com/planeHoles/mcloudmusic/releases/latest) 下载最新 `QuarkMedia-release-*.apk` 安装。要求 **Android 8.0（API 26）及以上**。

APK 使用 debug keystore 签名（便于个人侧载与覆盖升级）。如需正式分发，请在 `android/app/build.gradle.kts` 配置你自己的 release keystore。

### 2. 登录夸克网盘

首次打开按提示选择：

- **夸克 App 登录**：显示真实二维码，用手机夸克 App 扫码确认，App 每 2 秒轮询自动完成登录
- **短信登录**：内嵌夸克短信登录页，输入手机号与验证码
- **Cookie**：粘贴已登录网盘的 Cookie，校验后加密保存

### 3. 添加文件夹

- 进入「音乐」页签，点右上角 **＋** 选择夸克音乐文件夹；可重复添加多个
- 进入「视频」页签，点右上角 **＋** 选择视频文件夹；无需先添加音乐
- 在文件夹列表里点进去就是该文件夹的专辑/歌曲或视频；顶栏返回按钮回到文件夹列表
- 文件夹卡片的 `…` 可重新同步或从列表移除（不会删除云盘文件）
- 删除/隐藏记录按目录持久保存：重启、刷新或重新扫描仍保持；只有移除并重新导入该目录才清空隐藏记录（已彻底删除的云盘原文件无法恢复）

### 4. 播放

- **音乐**：歌曲行点一下先选中（高亮 + 「再点播放」，长歌名开始走马灯），再点已选中行开始播放；点专辑「播放」可直接播放整张；底部迷你播放器可进入「正在播放」；返回键会回到原来所在的文件夹/专辑
- **视频**：视频卡片点一下先选中（描边高亮 + 「再点播放」，长标题和合集名开始走马灯），再点已选中卡片进入播放页；顶部文件夹标题点一下也可触发走马灯；竖屏视频在手机竖屏下自动全屏沉浸播放，横屏视频保持 16:9 画面 + 下方信息/字幕/进度；点「横屏 / 竖屏」手动旋转；按住画面 2× 快进，松开恢复
- **听歌识曲**：长按桌面 QuarkMedia 图标，点「听歌识曲」；把手机靠近正在播放的音乐，应用会在聆听过程中提前尝试识别，通常几秒出结果，未命中最多继续听到约 10 秒

### 5. 删除歌曲 / 视频

- **歌曲**：在歌曲列表或专辑页长按歌曲行约 0.7 秒，等水波纹铺满并出现「松手删除」后松开，再确认「彻底删除」
- **视频**：在视频库长按视频卡片约 0.7 秒，等水波纹铺满并出现「松手删除」后松开，再确认「彻底删除」
- 两种删除都会**同时移除列表并永久删除夸克网盘中的原文件，无法恢复**；短按/提前松手不会触发
- **移除目录**（文件夹卡片 `…` → 从列表移除）只清理本机列表、索引、缓存和隐藏记录，**不会删除任何云端文件**
- 歌曲与视频统一使用长按水波纹删除，不再提供左右滑动或四种玻璃样式选择

## 从源码构建

环境：JDK 17、Android SDK Platform 35、Build-Tools 35.0.0。

```bash
cd android

# 运行 JVM 单元测试（44 项）
./gradlew :app:testDebugUnitTest

# Debug APK
./gradlew :app:assembleDebug

# Release APK（R8 + 资源压缩 + 已签名）
./gradlew :app:assembleRelease
```

产物位置：

- Debug：`android/app/build/outputs/apk/debug/app-debug.apk`
- Release：`android/app/build/outputs/apk/release/app-release.apk`

当前版本：`v0.19.0` / `versionCode 32`。Release 体积 **9,237,178 字节（约 9.24 MB）**。详细版本记录、实测数据与排障笔记见 [Android 工程说明](android/README.md) 与 [开发记录](docs/DEVELOPMENT.md)。

## 为什么是 Cloud-native

| 传统本地音乐/视频 App | QuarkMedia |
|---|---|
| 需要把文件下载/同步到手机 | 直接从云盘流式读取，不在手机存媒体文件 |
| 占用几十 GB 本地存储 | 只存目录元数据索引和小体积封面/海报/歌词缓存 |
| 需要电脑/NAS/内网穿透或 VPN | Android 直接连夸克接口，无后端依赖 |
| 功能越堆越多，界面臃肿 | 只有登录、选文件夹、播放和必要设置 |
| 开屏广告、推荐流、社交 | 没有广告、没有推荐、没有社区 |

## 技术栈与架构

```text
Jetpack Compose (Material 3 + Liquid Glass Backdrop)
  │
  ├─ QuarkScreens / VideoScreens / FolderListScreens
  │    └─ MusicNavigationState / VideoNavigationState（导航状态提升，播放返回不丢层级）
  │
  ├─ QuarkLibraryController / QuarkVideoController
  │    └─ 多文件夹独立缓存索引（quark-index-<hash>.json / quark-video-index-<hash>.json）
  │
  ├─ QuarkClient (OkHttp + Cookie 轮转 + AES-256-GCM Keystore)
  │    ├─ file/sort 分页、file/download 直链解析、file/delete 永久删除
  │    ├─ 视频预览接口 → 640×360 海报帧
  │    └─ 二维码登录（ZXing）与短信 WebView
  │
  └─ Media3 ExoPlayer
       ├─ QuarkDataSource：20 MiB 定长 Range 分窗、从 Content-Range 返回资源总长、seek 续传、401/403/412 重试
       ├─ QuarkRenderersFactory：平台 MediaCodec 音频优先 + FFmpeg 音频软解兜底
       ├─ 独立视频 ExoPlayer + Compose 字幕叠加层
       └─ 前台 PlaybackService + MediaSession（音乐后台播放）

RecognizerActivity（桌面长按「听歌识曲」快捷方式）
  ├─ AudioRecord 16 kHz 单声道 PCM（边听边识别：4s/7s 提前尝试 + 10s 最终尝试，命中即停，不落盘）
  ├─ SongSignature：FFT 峰值提取 + Shazam 指纹编码（移植自 song-recognizer）
  └─ ShazamRecognizer：OkHttp 查询 amp.shazam.com + org.json 解析歌曲信息
```

- 语言：Kotlin
- UI：Jetpack Compose 1.9.4 / Material3 1.4.0 / Coil 2.7.0 / AndroidLiquidGlass Backdrop 1.0.0
- 媒体：Media3 ExoPlayer 1.5.1 + Jellyfin Media3 FFmpeg decoder 1.5.0+1
- 网络：OkHttp 4.12.0
- 二维码：ZXing Core 3.5.3
- 最低 Android 8.0（minSdk 26），targetSdk 35
- 构建：AGP + Kotlin 2.2.21 / Compose Compiler；Release 开启 R8 minify 与 shrinkResources

### 工程数据

- Android JVM 单测：**47/47** 通过（`ModelsTest`、`QuarkModelsTest`、`LrcParserTest`、`VideoModelsTest`、`VideoSubtitleTest`、`QuarkRangeTest`、`LibraryFoldersTest`、`SongRecognizerTest`、`MusicTagTest`；其中 `VideoModelsTest` 新增视频宽高解析、旋转方向判定与索引往返测试，`QuarkRangeTest` 含 Content-Range 总长解析测试）
- 听歌识曲测试：`SongRecognizerTest` 6/6（含与上游一致的指纹长度/hash 基准、头部格式、静音无峰值、重采样音高、响应解析）；仪器/模拟器流程验证了长按快捷方式菜单、权限弹窗、聆听、识别请求与「没有听清」结果
- Android 仪器测试：`FfmpegSupportTest`（FFmpeg 加载 + DTS/DTS-HD/AC3/EAC3/TrueHD/AAC/FLAC/MP3 格式支持）、`PlaybackServiceTest`（MediaSession + ExoPlayer + 循环 HTTP WAV）通过
- 模拟器冷启动（`am start -W`，同 AVD）：debug v0.10.4 中位数 657 ms → release v0.11.0 中位数 **259 ms**（约 2.5×，仅代表模拟器冷启动指标）
- APK 体积：32.2 MB（debug）→ 3.2 MB（无内置字体、R8 Release）→ **9.24 MB（9,237,178 字节，v0.19.0：FFmpeg 音频软解 + 听歌识曲 + ID3/网易云歌词 + 视频控制层自动隐藏 + MP3 时间轴修复 + 歌曲/视频统一长按水波纹删除 + 手机竖屏视频全屏自适应 + 长歌名/视频名 LED 跑马灯 + 列表选中才走马灯）**

## 项目结构

```text
.
├── android/                       Android 原生 App（主项目）
│   ├── app/src/main/java/...      Kotlin 源码
│   ├── app/src/test/...           JVM 单元测试（47 项）
│   ├── app/src/androidTest/...    Android 仪器测试
│   ├── app/proguard-rules.pro      Release R8 规则
│   └── README.md                  Android 详细开发/验证记录
├── docs/screenshots/              README 使用的实机截图
├── docs/assets/                   图标等静态资源
├── THIRD_PARTY_NOTICES.md         第三方组件与许可说明
├── licenses/                      第三方许可证全文
├── src/ · server/ · deploy/       早期 Web/PWA + BFF 实验（Android 不依赖，保留供参考）
└── artifacts/                     本机构建产物（.gitignore，不进入 Git）
```

> 仓库名仍为 `mcloudmusic`，这是项目早期作为“私有云音乐室 PWA”时的名字；当前 Android 应用名为 **QuarkMedia**，包名 `com.mcloudmusic.app` 保持不变以支持老版本覆盖升级。根目录的 Web/PWA 代码是历史实验，和 Android App 的构建、运行无关。

## 已知限制与免责声明

- **非官方接口**：本项目使用夸克网盘消费者接口（`file/sort`、`file/download` 等），与夸克官方无关，也没有官方授权；接口可能随时变更、限速或触发风控。请仅用自己的账号、自行评估风险。
- **账号要求**：需要夸克网盘账号；部分清晰度、速度或转存能力可能受夸克会员权益和地区限制。本项目不提供任何绕过会员限制的功能。
- **扫码/短信登录**：登录协议已实现，模拟器验证了二维码生成、WebView 渲染与 Cookie 校验；真实手机扫码确认、真实短信验证码需要用户在真机上完成。
- **真实设备差异**：模拟器验证了真实夸克链接的播放、字幕、倍速、横屏、DTS/AC3 软解能力；不同厂商 ROM、网络和硬解能力可能影响体验。54 GB 的 4K HEVC 原片未在模拟器完整播放，仅解析原音轨并验证了设备端 FFmpeg 解码支持。
- **本地占用**：媒体文件本体不下载；但会保存极小的目录索引 JSON、封面/海报/歌词缓存和本地设置，卸载或在设置里退出登录可清理。说“不占任何本地存储”指不占媒体文件空间，特此说明。
- **视频功能范围**：视频仅在前台播放，无画中画/后台播放；多音轨默认由播放器自动选择，暂未提供手动音轨切换 UI（后续可以补）。画面目前不内置 HDR 色调映射，HDR 片源在部分设备上可能偏灰。
- **听歌识曲**：依赖 Shazam 未公开接口，可能因官方调整、限流或网络环境而无法使用；模拟器录音环境没有外部音乐，只验证了「没有听清」流程，真实歌曲匹配需要真机在音乐播放时验证。
- **遗留 Web/PWA**：根目录的 PWA/BFF 是早期实验版本，包含 Tailscale/Navidrome 历史实现，不作为本次 Android App 的功能承诺，构建 Android 不需要它。

## 参与贡献

欢迎 Issue 与 PR！提交前请：

1. 不要提交 Cookie、Token、密码、私有网盘链接或真实个人媒体截图
2. 运行 `cd android && ./gradlew :app:testDebugUnitTest` 与 `:app:assembleRelease` 确保通过
3. 涉及播放/解码变更时尽量补充仪器测试或说明真机验证环境

## License 与致谢

- 本项目自有代码采用 **MIT License**，见 [LICENSE](LICENSE)。
- 第三方组件、归属与许可证见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 与 [licenses/](licenses/)。
- **重要**：Release APK 内置的 Jellyfin Media3 FFmpeg 音频解码库为 **GPL-3.0**（见 [licenses/JELLYFIN-MEDIA3-FFMPEG-GPL-3.0.txt](licenses/JELLYFIN-MEDIA3-FFMPEG-GPL-3.0.txt)）；`SongSignature.kt` / `ShazamRecognizer.kt` 移植自 **song-recognizer（GPL-3.0-or-later）**（见 [licenses/SONG-RECOGNIZER-GPL-3.0.txt](licenses/SONG-RECOGNIZER-GPL-3.0.txt)）。因此分发包含这些组件的 APK 时需遵守 GPL-3.0；若不需要 DTS/AC3/TrueHD 软解，可移除 `org.jellyfin.media3:media3-ffmpeg-decoder` 依赖，APK 会回到约 3.2 MB。
- 致敬与感谢：夸克网盘直连登录协议参考了 [Tingyu](https://github.com/halunhaku/tingyu)（MIT）；播放与 UI 建立在 AndroidX Media3、Jetpack Compose、Coil、OkHttp、ZXing、[AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) 和 [Jellyfin AndroidX Media](https://github.com/jellyfin/jellyfin-androidx-media) 之上。早期研究参考过 Tempo，但 Tempo 的代码与图标均已不再包含在本项目中。

---

## English

**QuarkMedia** is a minimal, cloud-native Android music & video player that streams directly from your Quark Drive. Mobile data is cheap; phone storage is precious. Media files are never downloaded—only small metadata indexes and on-demand artwork/subtitle caches are kept locally. No NAS, no desktop server, no VPN. Just a clean Apple-inspired glass UI, multi-folder music and video libraries, synchronized lyrics, video subtitles, 0.5×–2× playback, press-and-hold 2× fast-forward, and DTS/AC3/TrueHD software audio fallback. Portrait videos now automatically use a fullscreen immersive layout on a phone held upright (with runtime video-size fallback for old caches), while landscape videos keep the original 16:9 card layout. Long titles scroll like an LED sign: in the playback screens (music Now Playing and video player/fullscreen header) overflowing titles scroll automatically and the video controls remain visible long enough to finish the reveal; in library lists only the selected item scrolls — tap a song row or video card once to select it (highlight + “tap again to play”; the title and collection start scrolling), then tap the selected item again to play; tapping a folder header selects it for marquee scrolling. Both song rows and video cards use the same hold-to-delete gesture: hold for about 0.7 seconds to trigger a swaying water ripple and the delete prompt, release after it fills to open the single permanent-delete confirmation; both remove the list entry and permanently delete the Quark Drive file, while removing a folder only clears local state. Long-press the app icon for **Shazam-powered song recognition**. Licensed MIT for original code; the bundled Jellyfin FFmpeg decoder is GPL-3.0 and the ported song-recognizer code is GPL-3.0-or-later.

<div align="center">
  <sub>QuarkMedia · 把云盘当硬盘，把手机还给生活。</sub>
</div>
