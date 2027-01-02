# mcloudmusic Android：夸克网盘直连播放器

这是 mcloudmusic 的原生 Android 客户端（Kotlin + Jetpack Compose + Media3）。**v0.8.0 起只保留夸克网盘直连这一条路径**：扫码/短信/Cookie 登录、选择网盘文件夹、建立本地索引、直链播放，专辑目录自带的 `cover.jpg` 与同名 `.lrc` 直接作为封面和同步歌词。

v0.9.0 新增底部「音乐 / 视频」双页签：视频独立选择夸克文件夹、扫描并播放，支持同目录／本地字幕、0.5×–2× 倍速、横竖屏切换。v0.9.0 曾使用内置 LXGW WenKai Lite，v0.11.0 起移除内置字体，歌词与字幕统一使用 Android 系统默认字体；正在播放不再强制黑色，白色主题下同样使用浅色玻璃界面。

v0.9.1 修复视频卡顿：夸克 CDN 会限速不带终点的开放式 Range 请求（约 0.1 MB/s）。`QuarkPlayback` 现通过 `QuarkRangePlanner` 把每次读取切成 20 MiB 的定长 Range 分片并顺序拼接，视频页的 ExoPlayer 同步放大缓冲（30–120 秒、目标 128 MB）。

v0.10.0 调整音乐/视频页签结构：音乐库不再固定显示推荐专辑大封面；两个页签顶部都显示用户添加的文件夹列表，可添加多个文件夹并分别建立独立缓存索引，点进文件夹查看里面的专辑、歌曲或视频。两个页签互相独立，首次登录后可直接切到视频页签添加视频，不再要求先配置音乐。

v0.10.1 为视频列表增加真实封面帧：没有目录封面图时，通过夸克 `file/video/preview` 接口按需获取 640×360 的服务端海报帧（WebP/PNG），缓存到 `filesDir/quark-video-posters/` 并在卡片中显示。

v0.10.2 修复播放返回层级：`MusicNavigationState` / `VideoNavigationState` 提升到 `MCloudRoot`，打开「正在播放」不再丢失当前文件夹/专辑状态；三点菜单移除「海雾外观」与文件夹列表里重复的添加文件夹入口。

v0.10.3 换用自研「圆角律动 · 暮色」自适应图标（炭黑暖底 + 琥珀声柱），并提供视频按住 2× 快进、松开恢复原倍速的手势。

v0.10.4 应用更名为 **QuarkMedia**：桌面名称、应用内品牌字标、登录提示与二维码保存目录均已更新；包名与原有存储名称不变，可覆盖升级。

v0.11.0 精简安装包：R8 minify + shrinkResources + 已签名的 Release 构建；移除内置霞鹜文楷（改用 Android 系统默认字体），APK 约 3.2 MB，冷启动中位数 259 ms（较 debug 657 ms 约 2.5 倍）。

v0.11.1 修正圆角律动图标留白：由 11 根声柱改为 7 根更粗的圆角声柱，图标画布内声波总宽约 60%，左右各留约 205 px 安全边距；声柱渐变改为上下方向。

v0.12.0 修复部分 MKV 只有画面没声音：接入 `org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1`，通过 `QuarkRenderersFactory` 在平台 MediaCodec 音频渲染器之后追加 FFmpeg 音频软解（DTS/DTS-HD、AC3/EAC3、TrueHD/MLP、AAC、ALAC、FLAC、MP3）。APK 约 9.17 MB，仍低于 10 MB。

v0.13.0 新增「听歌识曲」：长按桌面图标出现「听歌识曲」快捷方式，点开后在独立的暮色主题页面边听边识别并调用 Shazam 指纹查询；只发送音频指纹，原始录音不落盘。

原先的 Tailscale / 内嵌 tsnet / 私有 Navidrome 曲库路径已经删除：`android/tailnet` Go 模块、`libtailnet.aar`、Auth Key 设置、私有曲库界面与 Android 端 BFF 客户端均已移除。APK 不再包含 `libgojni.so`，体积从约 66 MB 降到约 22.7 MB，不再需要 Mac mini、Tailscale 或系统 VPN。根目录的 PWA/BFF 属于独立的 Web 版本，Android 端不再依赖它。

## 架构

```text
┌──────────────────── 登录（三选一） ────────────────────┐
│ 夸克 App 登录：实时二维码 + 夸克 App 一键确认 + 轮询换票 │
│ 短信登录：桌面 UA WebView（响应式视口 + intent 改写）   │
│ Cookie：粘贴 → validateCookieAndGetCookie 校验           │
└───────────────────────┬───────────────────────────────┘
                        │ Cookie（Android Keystore AES-256-GCM）
                        ▼
QuarkClient：file/sort 分页、file/download 直链、Cookie 轮换
                        │
        QuarkScanner：广度优先遍历所选目录
        ├── 音频 → Song(albumId/coverFid/lyricsFid/size)
        ├── 目录内 cover.* / .lrc 绑定到曲目
        └── files/quark-index.json（只存元数据）
                        │
                        ▼
曲库 UI（资料库大标题 / 大封面 / 专辑架 / 歌曲列表）
                        │
                        ▼
Media3 ExoPlayer ← QuarkPlaybackFactory（quark:///<fid>，懒解析直链、
                   按请求注入 Cookie/Referer/UA，401/403/412 刷新重试）
```

本地索引：`QuarkLibraryController` 把扫描结果写入 `filesDir/quark-index.json`（不含 Cookie、不含直链）。启动先读缓存，超过 6 小时或不完整时后台重新扫描；封面/歌词按需下载缓存；没有 `.lrc` 时回退 LRCLIB；没有封面时使用设计占位图。音频不下载到本机，直接流式播放。

## 登录实现（v0.8.0）

### 1. 夸克 App 登录 / 二维码（默认页）

- 调用夸克登录接口 `getTokenForQrcodeLogin` 获取真实 token 与 Cookie Jar；二维码内容为 `https://su.quark.cn/4_eMHBJ?token=<token>&client_id=532&ssb=weblogin&uc_param_str=&uc_biz_str=...`，由 ZXing 生成二维码图片，不是静态图或假页面。
- 每 2 秒调用 `getServiceTicketByQrcodeToken`：
  - `50004001` 继续等待；
  - `50004002` 二维码过期；
  - `2000000` 拿 `service_ticket` 后访问 `pan.quark.cn/account/info?st=...&lw=scan&fr=pc&platform=pc`，手动跟随最多 6 跳并逐跳合并 `Set-Cookie`，再访问网盘首页与 file/sort 补齐 drive-pc 域 Cookie；确认拿到 `__pus` 后才视为登录成功。
- 支持「刷新二维码」「保存到相册」（MediaStore 写入 `Pictures/mcloudmusic/mcloudmusic_quark_login_*.png`，API 29+ 无需存储权限）。
- 已安装夸克 App（`com.quark.clouddrive` / `com.quark.browser`）时显示「打开夸克 App 确认登录」，携带二维码内容显式跳转夸克包；`AndroidManifest.xml` 已声明 `<queries>` 包可见性。未安装时显示二维码扫码提示。

### 2. 短信登录（WebView）

移植 Tingyu 的完整 WebView 处理：

- 使用桌面 Electron UA 打开 `https://uop.quark.cn/cas/custom/login?custom_login_type=mobile&client_id=532&display=pc`（移动端默认 WebView UA 会被夸克当作内嵌 App 而要求下载 App）。
- 在夸克登录域注入响应式视口脚本（`width=device-width, initial-scale=1.0, maximum-scale=5.0`），修复旧页面过分缩小导致验证码输入框看不清的问题。
- 改写 `intent://` 链接的 `S.browser_fallback_url` 到 WebView 内部，避免跳到应用商店或外部浏览器；拦截 APK 下载。
- 每 2 秒读取 `pan/drive/drive-pc/passport/uop.quark.cn` 的 Cookie，检测到 `__pus/__puus` 后自动校验；也保留「我已登录，继续」手动按钮。支持刷新页面与清除 Cookie 重登。

> 实际短信验证码发送与登录成功需要用户自己的手机号/验证码；模拟器能验证的是登录页加载、视口/输入框/按钮渲染与 WebView 回调代码路径。

### 3. Cookie

粘贴完整 Cookie 请求头（需包含 `__pus` / `__puus`），通过 `file/sort` 校验后保存；Cookie 只存在本机，Keystore AES-256-GCM 加密，不写日志、不回显。

## 关键代码

| 文件 | 作用 |
| --- | --- |
| `QuarkClient.kt` | 夸克 API 客户端：Cookie 规范化/轮换合并、目录分页、直链、QR token/ticket 交换与 WebView 用 User-Agent |
| `QuarkModels.kt` | 目录/索引/专辑模型、QR 会话与轮询结果、目录与直链 JSON 解析 |
| `QuarkLibraryController.kt` | App 级状态：缓存加载、扫描、Cookie 轮换回写、封面/歌词缓存 |
| `QuarkPlayback.kt` | Media3 自定义 DataSource：`quark://` 懒解析、按请求请求头、直链刷新 |
| `QuarkScreens.kt` | 登录向导（App 扫码 / Cookie）、文件夹选择器、扫描进度、资料库、专辑详情 |
| `QuarkSmsLogin.kt` | 短信登录 WebView（响应式视口、intent 改写、Cookie 探测） |
| `QuarkAppLauncher.kt` | 检测夸克 App 并打开一键确认登录 |
| `NowPlayingScreen.kt` | 沉浸式正在播放：模糊封面背景、歌词、玻璃控制条与滑杆 |
| `LiquidGlassUi.kt` | AndroidLiquidGlass `backdrop:1.0.0` 玻璃组件封装 |
| `CleanUi.kt` | iOS/Apple Music 风格搜索框、圆形按钮、分段控件、返回栏 |
| `MainActivity.kt` | Quark-only 入口、主题、极简根状态与顶部栏 |
| `PlayerConnection.kt` / `PlaybackService.kt` | Media3 控制器、后台播放服务 |
| `LyricsSupport.kt` | LRC 解析、目录 `.lrc` 优先、LRCLIB 回退 |
| `QuarkVideo.kt` / `VideoScreens.kt` | 视频模型、递归扫描、本地缓存、视频库与独立 ExoPlayer 播放页（字幕/倍速/横竖屏） |
| `VideoSubtitles.kt` | SRT / WebVTT / ASS-SSA 字幕解析与本地/网盘字幕加载 |
| `Branding.kt` | Tempo 品牌图标与封面/占位图 |
| `SettingsStore.kt` / `EncryptedSecretStore.kt` | 主题/夸克目录配置与 Keystore 加密 Cookie |

## 安全

1. Quark Cookie 使用 Android Keystore 的 AES-256-GCM 密钥加密保存；`shared_prefs/mcloud_secrets.xml` 只有 IV + 密文。
2. Cookie 不写日志、不通过明文 Intent 传递；调试用 `dev_quark_cookie_b64` 仅存在于 `BuildConfig.DEBUG` 分支，保存后立即从 Intent 移除。
3. 夸克 Cookie/Referer/UA 只注入 `quark://` 音频请求、夸克目录请求和夸克封面/歌词下载，不成为全局默认头，不发送给 LRCLIB。
4. 无 `VpnService`、无内嵌 Tailscale、无 `libgojni.so`；`allowBackup=false`。

## 构建

需要 JDK 17、Android SDK Platform 35、Build-Tools 35.0.0。Kotlin 2.2.21、Compose 1.9.4、Material3 1.4.0、Backdrop 1.0.0、ZXing core 3.5.3。

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
cd android
./scripts/build-apk.sh      # JVM 单测 + assembleDebug → ../artifacts/android/mcloudmusic-debug.apk
```

无需 Go / gomobile / NDK / Tailscale AAR。`app/libs/` 为空目录（gitignored）。

## 首次使用

1. 打开 App，进入「登录夸克网盘」，默认是「夸克 App 登录」：用手机夸克 App 扫描二维码，或在已安装夸克 App 的手机上点「打开夸克 App 确认登录」，在夸克里确认后 App 会自动轮询并继续。
2. 需要短信登录时切「短信登录」，在 App 内 WebView 输入手机号与验证码；登录成功后自动读取并校验 Cookie。
3. 也可以切「Cookie」粘贴完整 Cookie 请求头。
4. 登录成功后进入文件夹选择器，选择 `music` 或任意音乐目录；首次扫描完成后进入 Apple Music 风格「资料库」。
5. 右上角刷新按钮重新同步；「…」菜单可更换文件夹、重新登录、退出或切换暮色/晨光/海雾外观。

## v0.8.0 验证记录（模拟器 + 真实接口）

- 安装 debug APK 后 `pm clear` 全新启动：登录页默认显示「夸克 App 登录」，调用真实夸克接口生成了二维码；保存二维码到相册后用 ZXing 解码成功，内容为 `https://su.quark.cn/4_eMHBJ?client_id=532&ssb=weblogin&token=<32位>&...`；等待期间状态为「请使用夸克 App 扫码登录」，未出现轮询错误。
- 切「短信登录」：WebView 加载真实夸克短信登录页，响应式视口下手机号、短信验证码、获取验证码与登录按钮清晰可点；日志无崩溃。
- 切「Cookie」：校验表单正常显示。
- 点击「保存到相册」：提示成功，`/sdcard/Pictures/mcloudmusic/mcloudmusic_quark_login_*.png` 文件存在，大小 6178 字节。
- 登录后路径：用另一次有效登录态（调试 Cookie 注入）进入 App，自动进入文件夹选择器并显示 `music`；选择 `/music` 后首次扫描 1835 首歌曲，进入「资料库」并显示专辑封面。
- Android JVM 单测 14/14 通过（`ModelsTest` 2、`QuarkModelsTest` 8、`LrcParserTest` 4）。
- APK：`com.mcloudmusic.app` versionName 0.8.0 / versionCode 13，约 22.7 MB，无 `libgojni.so`、无任何 VPN 权限。

## v0.9.0 验证补充（视频 / 字幕 / 字体 / 白色一致性）

- 真实夸克 `/reddit` 目录扫描到 1 个 MP4（约 7.2 MB）；点开后独立 ExoPlayer 正常播放，进度从 0:01 → 0:05 → … 推进，无播放/HTTP/解码错误。
- 字幕：当前夸克网盘根目录没有 `.srt/.vtt/.ass` 文件，先用系统文件选择器选择本地 `demo.srt` 验证；界面显示「已匹配字幕 / demo.srt / 字幕 开」，视频画面叠加显示霞鹜文楷字幕文本并与播放时间同步。代码同时支持自动匹配网盘同目录 srt/vtt/ass/ssa。
- 倍速：菜单列出 0.5×/0.75×/1×/1.25×/1.5×/2×；选择 1.5× 后控件显示 1.5× 并继续播放。
- 横竖屏：竖屏为 16:9 视频区 + 标题/字幕/控制面板；点「横屏」后 Activity 旋转为 2400×1080，视频铺满、控制条叠加在底部、按钮变为「竖屏」，横屏下字幕仍显示。
- 白色一致性：晨光主题进入「正在播放」不再变黑，背景为白色柔光模糊封面、深色歌词与白瓷玻璃 dock/按钮；歌词切换为霞鹜文楷，当前句 24sp、其余 17sp。
- 截图：`v090-music-library-tabs.png`、`v090-video-library.png`、`v090-video-player-portrait.png`、`v090-video-subtitle.png`、`v090-video-landscape.png`、`v090-light-now-playing.png`。
- Android JVM 单测 21/21 通过（新增 `VideoModelsTest` 3 项、`VideoSubtitleTest` 4 项）。
- APK：`com.mcloudmusic.app` versionName 0.9.0 / versionCode 14，约 32.3 MB，无 `libgojni.so`、无任何 VPN 权限。

## v0.9.1 视频卡顿修复与验证

- 根因：`file/download` 直链对开放式 `Range: bytes=N-` 限速约 0.10 MB/s（≈0.8 Mbps），而带明确终点的 `Range: bytes=N-M` 实测可达 5–10 MB/s。ExoPlayer 播放渐进式 MP4 时默认发出开放式请求，因此低码率 720p 勉强能播，1080p 的渤海小吏视频（实测 16 个文件：720p 0.76–2.10 Mbps，1080p 1.10–3.09 Mbps）反复缓冲。夸克官方 App 使用自研播放通道/播放器，不复用这条第三方直链取流方式。
- 修复：`QuarkDataSource` 对原始 DataSpec 透明分窗——每次只请求 `min(20 MiB, 剩余长度)` 的有限 Range，读完一个窗口后从下一字节重新打开；支持任意位置 seek、窗口提前断开后续传、401/403/412 刷新链接一次与 416 正常收尾。`VideoScreens` 的 ExoPlayer 使用 `DefaultLoadControl(30s…120s, 3s, 8s, 128MB, prioritizeTime)`。
- 验证（Android 16 模拟器，真实夸克网盘）：20250807《香火的秘密》1080p 1.4 GB / 2.27 Mbps，修复前同类 1080p 视频进度反复停顿；修复后 0:00 → 0:57 连续播放，每 2 秒采样一次（uiautomator 开销下每轮约前进 4 秒）、控制按钮持续为「暂停」，无缓冲区等待；点击进度条拖到 55:27 后从 55:27 平稳推进到 55:54。20251221《改革三部曲终章》1080p 3.09 Mbps 从 0:00 连续播放到 0:42，无错误。日志无 FATAL / PlaybackException / HTTP 4xx/5xx。
- 截图：`v091-bohai-1080p-playing.png`、`v091-bohai-seek.png`、`v091-bohai-3mbps.png`。
- Android JVM 单测 26/26 通过（新增 `QuarkRangeTest` 5 项）。
- APK：`com.mcloudmusic.app` versionName 0.9.1 / versionCode 15，31,863,024 字节，SHA-256 `59761040661986a572f49899a6d5ede51dccd15fcebba82a76d62878ee03fd0b`。

## v0.10.0 多文件夹与独立页签验证

- 存储：`SettingsStore` 新增 `music_folders` / `video_folders`（JSON 文件夹列表），首次读取时自动迁移旧的 `quark_root_fid/name` 与 `video_root_fid/name` 单文件夹配置；`LibraryFolders.kt` 提供列表编解码、去重和稳定的文件夹缓存键。
- 控制器：`QuarkLibraryController` 与 `QuarkVideoController` 状态改为文件夹列表；每个文件夹独立维护索引、扫描进度、错误与缓存文件（`quark-index-<hash>.json`、`quark-video-index-<hash>.json`），旧的 `quark-index.json` / `quark-video-index.json` 也会自动迁移。添加、重新同步、从列表移除（仅本地列表与索引，不删除网盘文件）、退出登录均按文件夹处理；扫描在后台队列中逐个执行。
- 界面：新增共享 `FolderListScreens.kt`（文件夹列表、空状态、添加按钮、文件夹操作菜单、移除确认弹窗、独立扫描详情页、底部玻璃页签与迷你播放器）。音乐详情页移除 `QuarkFeaturedCard` 固定推荐大封面；两个详情页顶栏改为返回按钮 + 文件夹名称。
- 模拟器验证（Android 16，真实夸克网盘）：
  - 升级安装后旧配置自动迁移：音乐列表显示 `music`（1835 首 · 1433 张专辑），视频列表显示 `渤海小吏《B站充电专属视频合集》`（16 个视频）；点进 `music` 顶部不再有固定大封面，直接是专辑架与歌曲列表。
  - 音乐页签再添加 `A-Lin` → 列表显示两个文件夹（`music` 1835 首、`A-Lin` 5 首）；点进 `A-Lin` 只显示该文件夹的 5 首歌曲/5 张专辑，返回按钮回到列表。
  - 视频页签再添加 `reddit` → 列表显示两个文件夹（`渤海小吏` 16 个、`reddit` 1 个）；点进 `reddit` 只显示其 1 个视频，返回正常。
  - 强制停止并重启后两个列表和缓存计数都保留；偏好文件中写入 `music_folders`、`video_folders` 列表，每个文件夹有独立索引文件。
  - 清除数据后仅注入登录态：音乐页签显示「还没有音乐文件夹」并保留底部页签栏；不添加任何音乐，直接切到视频页签显示「还没有视频文件夹」，从空状态添加 `reddit` 成功进入视频列表（1 个视频），偏好中只有 `video_folders`、没有 `music_folders`。之后点开视频播放回归正常（进度 0:05、无错误）。
- 截图：`v010-music-folders.png`、`v010-music-two-folders.png`、`v010-music-folder-detail.png`、`v010-video-folders.png`、`v010-video-two-folders.png`、`v010-fresh-music-empty.png`、`v010-fresh-video-empty.png`、`v010-fresh-video-added.png`。
- Android JVM 单测 30/30 通过（新增 `LibraryFoldersTest` 4 项）。
- APK：`com.mcloudmusic.app` versionName 0.10.0 / versionCode 16，31,912,180 字节，SHA-256 `c22fd9c926983b61418493d7660c3515ddf8e65fbb123b85a18f884c0454ee68`。

## v0.10.1 视频列表封面帧验证

- 取帧方式：实测夸克视频预览接口 `GET /1/clouddrive/file/video/preview?fid=<fid>&pr=ucpro&fr=pc` 返回 640×360 WebP（`渤海小吏` 视频约 12–13 KB）或 PNG（`reddit` 视频）；接口要求最新的 `__puus` Cookie，`QuarkClient.fetchVideoPoster` 会合并 Set-Cookie，遇到 401/403/412 时先刷新一次直链拿到轮转后的 Cookie 再重试，失败则保留黑色渐变占位，不影响列表使用。
- 缓存：`VideoThumbnails` 使用 3 个并发许可，仅对 `LazyColumn` 中可见的视频卡片请求；成功后写入 `filesDir/quark-video-posters/<hash>.img`，下次启动直接命中缓存；退出登录时清理。
- 卡片优先级：目录内已有 `cover.*` 时继续用目录封面；否则显示视频海报帧，未加载完成或取帧失败时显示原黑色渐变 + 视频图标的占位。
- 模拟器实测：`渤海小吏` 文件夹 16 个视频列表显示 16 张不同的视频画面封面（含标题、字幕的原始画面帧）；首屏加载 8 张，滚动后全部 16 张写入本地缓存；无 FATAL / PlaybackException / QuarkException 错误。截图：`v0101-video-thumbnails.png`、`v0101-video-thumbnails-more.png`。
- Android JVM 单测 30/30 通过。
- APK：`com.mcloudmusic.app` versionName 0.10.1 / versionCode 17，31,912,176 字节，SHA-256 `2dc56f5ec1bb9566f76957639d0440ec02362963fd99943816867ac086e6e7d3`。

## v0.10.2 返回层级与菜单精简验证

- 返回层级修复：原 `QuarkRoot` 在 `MainActivity` 的 `when` 分支里用局部 `remember` 保存 `selectedFolderFid` / `selectedAlbumId`；切到 `NowPlayingScreen` 时整个 `QuarkRoot` 离开组合，状态丢失，退出播放后直接回到最外层文件夹列表。现新增 `LibraryNavigation.kt`（`MusicNavigationState`、`VideoNavigationState`），在 `MCloudRoot` 用 `remember` 持有并传入 `QuarkRoot` / `QuarkVideoRoot`；`showNowPlaying` 分支切换不会丢失导航状态。视频页签同样保留。退出登录时重置导航。
- 系统返回键：文件夹详情、无缓存扫描详情、视频库详情新增 `BackHandler`；专辑详情原有 `BackHandler`。层级为：正在播放 →（返回）专辑详情/文件夹详情 →（返回）文件夹列表；视频播放 → 视频库详情 → 视频文件夹列表。
- 三点菜单精简：新增 `AppThemeMenuModes = [DARK, LIGHT]`，所有菜单只列出暮色/晨光，不再列出海雾（旧 `ocean` 配置仍可解析保持兼容）。文件夹列表页的三点菜单移除「添加音乐文件夹…」「添加视频文件夹…」项，因为顶栏右侧已有独立 ＋ 按钮；详情页顶栏没有 ＋，其「添加其他音乐/视频文件夹…」保留。
- 模拟器实测（Android 16，真实夸克网盘）：
  - `A-Lin` 文件夹（5 首）点《千寻》→ 迷你播放器 → 「正在播放」→ 系统返回：回到 `A-Lin` 文件夹详情（标题 `A-Lin`、`夸克网盘 · 5 首歌曲`）；再返回才回文件夹列表。截图：`v0102-back-to-folder.png`。
  - 点开专辑《千古玦尘 电视剧影视原声带》→ 播放 → 「正在播放」→ 返回：回到专辑详情（顶栏「专辑」+ 专辑封面/1 首歌曲）；再返回回到 `A-Lin` 文件夹详情；再返回回到文件夹列表。截图：`v0102-back-to-album.png`、`v0102-back-to-list.png`。
  - 三点菜单仅显示：暮色外观、✓ 晨光外观、重新登录夸克…、退出夸克登录；无海雾、无添加音乐文件夹。截图：`v0102-menu-clean.png`。
  - 无 FATAL / PlaybackException；Android JVM 单测 30/30 通过。
- APK：`com.mcloudmusic.app` versionName 0.10.2 / versionCode 18，31,912,180 字节，SHA-256 `dfa2af75840886b1d108198004de58bab4a82ded7181ed6dbef4034bcdb30b9a`。

## v0.10.3 暮色图标与视频按住 2× 验证

- 图标：选用「圆角律动 / Soft Capsules」的暮色配色方案（琥珀暖光）。背景从炭黑 `#0C0B0F` 渐变到暖棕 `#351C16`，中心带琥珀 `#F2A65A` 柔光；声柱从暖白 `#FFF7EC` 经 `#F8D6A3` 过渡到琥珀金 `#F2A65A`；共 11 根圆角声柱。输出 5 档密度自适应图标层：`ic_launcher_background.png`（不透明渐变）、`ic_launcher_foreground.png`（透明底声柱 + 柔光）、`ic_launcher_monochrome.png`（白声柱透明底）、`ic_launcher.png`（兼容用 squircle）以及 `drawable-nodpi/app_mark.png`；`BrandMark` 改为使用 `app_mark`，移除原 `tempo_icon.png`。
- 视频按住 2×：`VideoPlayerScreen` 增加 `holdingFast` 状态，`LaunchedEffect(exoPlayer, speed, holdingFast)` 设置 `setPlaybackSpeed(if (holdingFast) 2.0f else speed)`；竖屏视频区与横屏视频中部（避开顶栏和底部控制条）使用 `pointerInput` + `detectTapGestures(onPress = { onHoldChanged(true); tryAwaitRelease(); finally onHoldChanged(false) })`。按住时顶部显示 `HoldSpeedHint`：「2× 快进中 · 松开恢复 1×」（若先前选了其他倍速则显示对应恢复值）。
- 模拟器实测（Android 16，暮色主题）：应用抽屉与主屏幕显示新的暮色圆角声柱图标；视频播放页按住画面后 UI 出现「2× 快进中 / 松开恢复 1×」，进度从约 0:03 加速到 0:17；松手后提示消失、倍速恢复 1×、播放到 0:25/0:26；无 FATAL/PlaybackException。截图：`v0103-launcher.png`、`v0103-hold-2x.png`。
- 图标方案板与三套暮色配色（琥珀暖光 / 余烬红陶 / 奶油炭黑）保存在本机 `artifacts/design/dusk-capsule-board.png`（不入 Git）。
- Android JVM 单测 30/30 通过。
- APK：`com.mcloudmusic.app` versionName 0.10.3 / versionCode 19，32,191,038 字节，SHA-256 `1022f000c70284c0ed3a2ea8ba5ce19d4c418a8d97401c36e0f775aea605b3ec`。

### 未在模拟器完成的部分（需要真实用户操作）

- 用手机夸克 App 实际扫描二维码并点确认（需要用户手机；本次已验证真实二维码内容、token 生成、等待状态与保存相册）。
- 真实手机号短信验证码发送/登录（需要用户手机号与验证码）。
- 已安装夸克 App 时「打开夸克 App 确认登录」的包间跳转（模拟器未安装夸克 App，因此本次显示未检测到夸克 App 的提示）。

## 已知限制

- 夸克网盘接口为非官方消费者接口，存在接口变动、Cookie 过期与风控风险；二维码过期后需刷新。
- 首次全量扫描 `/music` 约 1 分钟（模拟器实测 2200+ 目录、1800+ 歌曲）；后续启动读缓存秒开。
- 没有封面时使用占位图；没有 `.lrc` 时回退 LRCLIB。
- 当前为 debug 签名 APK，正式分发需自己的 release keystore。
- 直链过期自动刷新已实现（401/403/412），但跨网络切换与长时间播放的专项自动化未覆盖。

## 第三方归属

- Tingyu（听屿，MIT）：夸克目录/直链协议、二维码登录协议、WebView 登录与夸克 App 跳转实现的参考；完整许可见根目录 `licenses/` 与 `THIRD_PARTY_NOTICES.md`。
- AndroidLiquidGlass / Backdrop（Apache-2.0）：液态玻璃模糊与折射。
- Tempo（GPL-3.0）：应用图标资产。
- ZXing core（Apache-2.0）：二维码生成。


## v0.10.4 应用更名 QuarkMedia

- `res/values/strings.xml` 的 `app_name` 改为 `QuarkMedia`（桌面图标名称、最近任务与系统应用信息均读取该资源）。
- `MainActivity.kt` 的品牌字标由 `mcloud.music` 改为 `Quark`（暖白 SemiBold）+ `Media`（Accent 强调色 Medium）双色字标，仍搭配暮色图标 `BrandMark`。
- 登录提示文案改为「切回 QuarkMedia」；二维码保存文件名前缀改为 `QuarkMedia_quark_login_*.png`，保存目录改为 `Pictures/QuarkMedia`。
- 保留不变：`applicationId`/namespace `com.mcloudmusic.app`、`mcloud_settings`/`mcloud_secrets` 偏好名与 `mcloudmusic.secret.v1` Keystore 别名，确保旧版覆盖安装后登录 Cookie、文件夹列表、主题与缓存继续可用；Git 仓库名仍为 `mcloudmusic`。
- 模拟器验证：`adb install -r` 覆盖安装成功（versionName 0.10.4 / versionCode 20），应用抽屉中的旧 `mcloudmusic` 名称已变为 `QuarkMedia`，新暮色图标显示正常；`aapt2 dump badging` 输出 `application-label:'QuarkMedia'`。截图：`v0104-launcher-quarkmedia.png`。
- Android JVM 单测 30/30 通过。
- APK：`QuarkMedia-debug-0.10.4.apk`（包名 `com.mcloudmusic.app`），32,191,038 字节，SHA-256 `d148432771aecbab647fbe775f63c70603c5ee53ab9546670ce8de7b8e673244`。


## v0.11.0 体积精简与性能验证

- 体积：旧 debug APK 32,191,038 字节（~32.2 MB）；新 Release APK **3,324,685 字节（约 3.2 MB，降低约 90%）**，已低于 10 MB 目标。
- 优化项：
  1. `buildTypes.release` 开启 `isMinifyEnabled = true`、`isShrinkResources = true`，使用 `proguard-android-optimize.txt` + 应用 `proguard-rules.pro`，并用 debug keystore 签名以便直接覆盖升级。R8 后 DEX 从 21.22 MB（压缩）降至 2.03 MB；resources.arsc 从 0.86 MB 降至 0.49 MB；res 从 8.39 MB 降至 0.45 MB。
  2. 按用户要求彻底移除内置字体（原 `res/font/lxgw_wenkai_medium.ttf` 13.8 MB 原始 / 8.08 MB APK 压缩），`LyricsFontFamily = FontFamily.Default`，歌词与字幕使用 Android 系统默认字体；同步删除 `licenses/LXGW-WENKAI-LITE-OFL.txt` 并更新 `THIRD_PARTY_NOTICES.md`。完整原字体仅保留在本机 `artifacts/fonts/lxgw_wenkai_medium_full.ttf` 作为设计存档，不进入 APK 或 Git。
- 性能基准（Android 16 模拟器，同一 AVD、同一数据，`adb shell am start -W -n com.mcloudmusic.app/.MainActivity`，force-stop 后冷启动）：
  - debug v0.10.4：687 / 657 / 650 ms，合计中位数 **657 ms**。
  - release v0.11.0：259 / 206 / 357 ms，合计中位数 **259 ms**，约 **2.5 倍**冷启动提升。
  - 说明：这是模拟器冷启动的实测数据，不等于所有设备、所有场景都能严格 2×；UI 滑动与解码性能会受设备影响，未做假数据承诺。
- 功能回归（Release，debug 签名覆盖安装，原登录/文件夹/A-Lin 索引/视频缓存保留）：
  - 应用启动后音乐文件夹列表显示 `A-Lin · 5 首歌曲 · 5 张专辑`；进入文件夹并播放《千寻》成功，MediaSession 为 `PLAYING`（position≈10.7s、buffered≈63s），系统默认字体「正在播放」歌词页正常（`v0110-release-nowplaying.png`）。
  - 视频页签进入 reddit 播放，按住视频画面显示 `2× 快进中 / 松开恢复 1×`，松开后恢复 `1×`；无 `FATAL EXCEPTION`、`ClassNotFoundException`、`NoSuchMethodError`、`PlaybackException`（`v0110-release-hold-2x.png`）。
  - 验证后已 force-stop 应用，当前无播放进程/会话，避免模拟器在电脑上继续出声。
- Android JVM 单测 30/30 通过（`./gradlew :app:testDebugUnitTest` 仍是 debug 测试任务；Release 通过 `:app:assembleRelease` 构建）。
- 产物：`artifacts/android/QuarkMedia-release-0.11.0.apk`，包名仍 `com.mcloudmusic.app`，应用名 `QuarkMedia`，versionName 0.11.0 / versionCode 21，3,324,685 字节，SHA-256 `a44eeec0723897f2371c950fdf32425b5dbf9ef8311f6e09720e7fe9351bcd2a`。


## v0.11.1 圆角律动图标留白修正

- 反馈：v0.10.3 的「圆角律动·琥珀暖光」仍不够好看，最两侧声波离图标边缘太近。原 11 根声柱总宽 836/1024 px（约 82%），超出 Android 自适应图标约 66% 的安全区，圆形/圆角遮罩下两侧显得贴边。
- 修正：
  - 声柱数量 11 → 7，宽度 46 → 50 px、间距 33 → 44 px，声波组总宽 614/1024 px（约 60%），左右各 205 px 留白；最高 372 px（36%）。
  - 渐变方向由横向改为纵向（78°）：暖白 `#FFF9F0` → `#F8D3A0` → 琥珀 `#F2A65A`，左右更平衡；背景保持暮色炭黑暖底 + 琥珀柔光；同步重新生成五档密度 foreground/background/monochrome、legacy `ic_launcher` 与 `app_mark.png`。
  - 备选 9 根内缩版（610 px 宽、约 60%）保留在 `artifacts/design/refined-9-dusk.png`；对比板 `artifacts/design/icon-refined-board.png`（均不入 Git）。
- 模拟器验证（Android 16，覆盖安装 v0.11.0）：`QuarkMedia` 名称与新 7 柱图标在应用抽屉正常显示，两侧留白明显、无裁切；应用保持未运行、无播放活动。截图：`v0111-launcher.png`。
- 构建：Release v0.11.1 / versionCode 22，`aapt2` 确认 `package: com.mcloudmusic.app`、`application-label:'QuarkMedia'`；Android JVM 单测 30/30 通过。
- APK：`artifacts/android/QuarkMedia-release-0.11.1.apk`，3,257,729 字节（约 3.26 MB），SHA-256 `b814addcc0d10319e71e236d222c4dd2b89055c67449731791fe4f36142ca030`。


## v0.12.0 DTS / AC3 无声修复

- 现象与定位：用户截图中的《沉默的羔羊》4K UHD MKV（54,112,932,982 字节）在部分手机上播放有画面没声音。读取该 MKV 的 Matroska 头部 `Tracks` 元素确认共 7 条音轨：
  - 轨 2：`A_DTS`，English DTS-HD Master Audio 5.1（48 kHz / 6ch / 24-bit）
  - 轨 3：`A_DTS`，Mandarin DTS-HD Master Audio 5.1（重混东影新配上译）
  - 轨 4：`A_AC3`，Mandarin Dolby Digital 5.1 @384kbps（上译国配）
  - 轨 5/6：`A_AC3`，Mandarin Dolby Digital 2.0 @128kbps（八一/央视国配）
  - 轨 7：`A_AC3`，English Dolby Digital 2.0 @64kbps Commentary
  - 另有 8 条 PGS 图形字幕轨。
  - 该手机缺少 DTS/AC3 硬解时，原播放器只保留平台 MediaCodec 音频渲染器，ExoPlayer 无可用音频解码器，于是视频正常播放但无声。
- 修复：新增 `QuarkRenderersFactory`（继承 `DefaultRenderersFactory`），在 `buildAudioRenderers` 调用 super（平台 MediaCodec 优先）之后追加 `FfmpegAudioRenderer(eventHandler, eventListener, audioSink)`；`PlaybackService` 和 `VideoPlayerScreen` 的 `ExoPlayer.Builder` 均设置该 RenderersFactory。依赖 `org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1`（含 `libffmpegJNI.so`，FFmpeg `Lavc60.3.100`，四个 ABI）；原生库加载失败时 `runCatching { FfmpegLibrary.isAvailable() }` 安全退化，不影响普通 AAC/MP3 播放。
- 仪器测试：新增 `androidTest/.../FfmpegSupportTest.kt`，在 Android 16 arm64 模拟器上加载 `libffmpegJNI.so`，`FfmpegAudioRenderer.supportsFormat` 对 DTS、DTS-HD、AC3、EAC3、TrueHD、AAC、FLAC、MP3 的 `RendererCapabilities.getFormatSupport` 全部为 `C.FORMAT_HANDLED`（原始返回值 172），测试 1/1 通过；原有 `PlaybackServiceTest`（MediaSession + ExoPlayer + 循环 HTTP WAV）回归 1/1 通过；JVM 单测 30/30 通过。
- 体积：Release v0.12.0 / versionCode 23 为 **9,168,926 字节（约 9.17 MB）**，仍低于 10 MB；其中 4 个 ABI 的 `libffmpegJNI.so` 共约 5.9 MB（未压缩存储）。应用名仍 QuarkMedia，包名 `com.mcloudmusic.app`；图标沿用 v0.11.1 的 7 根极简暮色版。
- 许可：FFmpeg/Media3 解码扩展为 GPL-3.0；新增 `licenses/JELLYFIN-MEDIA3-FFMPEG-GPL-3.0.txt` 并在 `THIRD_PARTY_NOTICES.md` 说明。个人侧载无影响；公开分发 APK 需遵守 GPL-3.0。
- 验证后应用已强制停止（无播放/音频输出）。注意：54 GB 4K HEVC 原片未在模拟器完整播放；已通过原文件音轨解析与设备端 FFmpeg 解码能力测试确认修复依据。
- APK：`artifacts/android/QuarkMedia-release-0.12.0.apk`，SHA-256 `949d534e237f2df2542eecb1b41fe318909c17f5e9e752f8f624d63bf78f3992`。


## v0.13.0 听歌识曲（长按图标快捷方式）

- 桌面快捷方式：`res/xml/shortcuts.xml` 定义静态 App Shortcut `recognize_music`，`MainActivity` 通过 `android.app.shortcuts` meta-data 暴露。`android:shortcutShortLabel=听歌识曲`、`longLabel=听歌识曲 · 识别正在播放的音乐`，intent 指向 `com.mcloudmusic.app.RecognizerActivity`。模拟器长按图标菜单已出现「听歌识曲」项。
- `RecognizerActivity`：独立、`exported=true` 的 Compose Activity，沿用 `SettingsStore.themeMode` 与 `MCloudTheme`（暮色/晨光），关闭后直接回到桌面；Manifest 新增 `RECORD_AUDIO` 权限。
- `SongRecognizerScreen`：
  - 进入即申请麦克风权限；拒绝时展示说明、可重新授权或跳转系统设置；从设置返回后自动检测权限并重新开始。
  - `AudioRecord`（MIC，16 kHz，单声道，PCM 16-bit，**最多 10 秒**）在 `Dispatchers.IO` 录音；每块计算 RMS 驱动 Compose 波形和进度；取消/退出时 `ensureActive()` + `finally` 停止并释放录音。音频只存在内存，不写文件。
  - **渐进式边听边识别**：`recordAndRecognize` 在录音循环中设置 4 s、7 s 两个提前检查点，并在 10 s 录音结束时做最终尝试；`attemptRecognition` 期间 UI 标题切到「正在识别…」并提示「已捕捉到声音，正在比对音频指纹，没命中会继续听」，未命中则回到「正在聆听…」继续录音，任一次命中立即跳出循环停止录音。
  - 识别结果、无匹配、错误各有独立界面；结果卡展示封面、歌名、艺人、专辑，支持「再听一首」「完成」。
- 指纹与查询：
  - `SongSignature.kt`：完整移植 `song-recognizer`（KnightHat，GPL-3.0-or-later）的 Shazam 签名算法（FFT 2048 / hop 128、4 个频段峰值提取、4 通道打包、CRC32、Base64），仅将 Base64 改为 `java.util.Base64`。算法原始来源为 Metrolist ShazamSignatureGenerator 与 SongRec。
  - `ShazamRecognizer.kt`：使用现有 OkHttp + org.json 实现 `POST https://amp.shazam.com/discovery/v5/{lang}/{country}/android/-/tag/{uuid}/{uuid}`，请求体 `signature.uri/samplems/timestamp`、`timestamp`、`timezone`；使用系统语言/国家/时区；同一进程请求最小间隔 3 秒；404 或 200 但无 `track` 均视为无匹配，不误报网络错误；解析 `track.title/subtitle`、`sections` 中 `SONG` 的 `Album`、`images.coverarthq/coverart` 与 `share.href`。
  - 测试：新增 `SongRecognizerTest` 6/6 通过——噪声指纹长度 13241 / String.hashCode -771824122 与上游基准一致、`data:audio/vnd.shazam.sig;base64,gCX+y` 头部、纯静音 0 峰值、44.1k→16k 重采样误差 ≤2、Shazam track JSON 解析、no-match/坏 JSON 返回 null。JVM 单测合计 **44/44**（含 `MusicTagTest` 8 项）。
- 模拟器验证（隔离的 Android 16 AVD）：`adb shell pm grant … RECORD_AUDIO` 后启动 `RecognizerActivity`，界面显示「正在聆听…」「请把手机靠近正在播放的音乐；会边听边识别」，采集进度约 23% → 58% → 96%；静音麦克风无峰值时提前请求快速返回，10 秒最终结果为「没有听清 / 请靠近音源、调大音量，保持环境安静后再试一次」，进程存活、无 FATAL/PlaybackException。曾修复把 200 无 `track` 响应误报为「识别结果解析失败」的问题。真实音乐在 4–7 秒提前命中的耗时需要真机播放音乐验证；静音环境无法产生指纹峰值。
- 许可：新增 `licenses/SONG-RECOGNIZER-GPL-3.0.txt`，更新 `THIRD_PARTY_NOTICES.md`。`SongSignature.kt` 与 `ShazamRecognizer.kt` 文件头保留 GPL-3.0-or-later 声明及上游归属。Shazam 无公开 API，该功能调用其未公开 Android 端点，可能受官方调整、限流或网络环境影响；与 Shazam 官方无关。
- 体积与性能：新增代码约 700 行 Kotlin，复用现有 OkHttp/Coil/Compose，无新增依赖；Release v0.13.1 / versionCode 25 为 **9,204,410 字节（约 9.20 MB）**，仍低于 10 MB；冷启动仍为 R8 Release。
- 截图：`docs/screenshots/09-recognize.jpg`（暮色主题「正在聆听」界面）。
- APK：`artifacts/android/QuarkMedia-release-0.13.1.apk`，SHA-256 `21d24be7e79f5c2b5a2a7e0e6d25d9660c37b2dbdf821202f63c43681172da46`。


## v0.13.1 补充：U盘合集 MP3 内嵌封面与歌词（ID3v2）

- 反馈与定位：用户截图中的夸克分享目录「U盘车载专用 3068 首 24G」有 20 个子目录（如 `01抖音流行最新歌曲-不改音响提升数倍`），扫描得到 3066 首 MP3、20 个专辑组；目录内没有任何 `cover.jpg` 或 `.lrc`，文件名为 `005.曾惜 - 讲真的.mp3` 等。下载样本前 1 MiB 解析 ID3v2.3：每个 MP3 内嵌 `TIT2`（歌名）、`TPE1`（歌手）、`TALB`（专辑）与 `APIC`（约 99.8 KB 的 JPEG 封面，如 `image/jpeg`、`图片类型 3`、`PRIV` 等），但没有 `USLT` 内嵌歌词。旧扫描器不会读 ID3，把整个文件名当作标题、把分类目录当作歌手/专辑，导致封面为空、LRCLIB 用错误元数据查不到歌词。
- 修复 1（扫描器解析文件名）：`Id3Tag.kt` 新增 `splitArtistAndTitle`，`buildQuarkTracks` 对 `NNN.歌手 - 歌名.mp3` 优先拆出歌手与歌名（如 `曾惜` / `讲真的`、`G.E.M.邓紫棋` / `光年之外`）；无该格式时保持原目录逻辑，`titleFromFileName` 兼容旧测试。
- 修复 2（按需读取内嵌封面与标签）：
  - `QuarkClient.fetchPrefix(cookie, fid, maxBytes)`：用带终点的 Range 只取 MP3 前缀（初始 512 KiB，若 ID3 标签更大按 `requiredTagBytes` 补取到 4 MiB 上限），与现有 401/403/412 Cookie 轮转刷新逻辑一致。
  - `Id3Tag.kt` 的纯 Kotlin `Id3TagParser` 解析 ID3v2.3/v2.4：`TIT2`/`TPE1`/`TPE2`/`TALB`/`USLT`/`APIC`；文本编码 0 对非 ASCII 回退 GB18030（兼容中文老式 ID3 标签），支持 UTF-16 BOM 与 UTF-8；APIC 校验 JPEG/PNG 魔数。
  - `QuarkEmbeddedAssets.kt`：按歌曲 fid 缓存 `EmbeddedTags`（内存 + `failedTags` 防重复失败）；`albumCoverFile(context, albumKey, songId)` 将内嵌 APIC 存入 `filesDir/quark-covers/tag-<hash(albumKey)>.img`，同一专辑/目录的卡片与歌曲行共享缓存，只发一次网络请求；新增 `quark-tag-cover:` 虚拟封面模型。
  - `Artwork` 支持 `quark-tag-cover:<albumKey>|<songId>`；`PlayerConnection.snapshotOf` 在无目录封面时自动回退到 `embeddedCoverModel(song)`，迷你播放器与正在播放页由此获得内嵌封面；`QuarkScreens` 的专辑卡/歌曲行/专辑详情使用 `QuarkEmbeddedAssets.albumCoverModel/trackCoverModel`。
  - `NowPlayingScreen` 在 MP3 播放时异步读取 ID3 标签，用标签的标题/歌手/专辑覆盖旧扫描结果进行显示（如 `嘴巴嘟嘟 / 刘子璇 · 律动车载音乐`）。
- 修复 3（歌词匹配）：
  - `LyricsRepository.load` 先尝试目录 `.lrc`，再尝试 ID3 `USLT` 内嵌歌词；都没有时用多个候选查询 LRCLIB：ID3 标签（优先）→ 扫描元数据 → 歌手/歌名交换 → `A - B` 文件名拆分两种方向 → 仅标题；单个 LRCLIB 请求 8 秒超时，网络异常立即停止后续候选避免长时间转圈，HTTP 200 无匹配才继续候选。
  - 修复旧索引中标题为 `沙漠骆驼 - 展展与罗罗`、歌手为分类目录名的历史缓存也能通过拆分候选找到正确歌词（样例 003 的 ID3 把标题/歌手标反，交换候选 `沙漠骆驼 / 展展与罗罗` 命中）。
- 测试：新增 `MusicTagTest` 6 项（GBK ID3 文本与 APIC 封面、UTF-8 文本与 USLT 歌词、非法数据拒绝、文件名拆分、合集目录 `buildQuarkTracks` 解析、LRCLIB 交换/旧文件名候选）；JVM 合计 **42/42** 通过。
- 模拟器端到端验证（Android 16，真实夸克网盘，debug 与 R8 release 均验证）：
  - 扫描「U盘车载专用 3068 首 24G」得到 `3066 首歌曲 · 20 张专辑`；专辑卡与歌曲行显示内嵌的「全网音乐排行榜」JPEG 封面；`files/quark-covers/tag-*.img` 出现多个 99,809 字节缓存文件。
  - 播放《嘴巴嘟嘟》：正在播放页显示 ID3 标题/歌手/专辑、内嵌封面作为头像与模糊背景；LRCLIB 返回同步歌词（如「春风吹 吹开花枝上只蝶」等 33 行）。截图：`v013-udisk-folder-detail.png`、`v013-release-udisk-nowplaying.png`。
  - 说明：首版 release 测试出现一次标签读取异常/歌词请求超时（覆盖缓存封面仍在），最终构建已通过 debug/release 双端复验；最终 Release v0.13.1 / versionCode 25 为 **9,204,410 字节（约 9.20 MB）**，SHA-256 `21d24be7e79f5c2b5a2a7e0e6d25d9660c37b2dbdf821202f63c43681172da46`。

- v0.13.1：在并行合入的听歌识曲「边录边识别」改进（b481ffb）之上，重新加入 U盘合集 ID3 封面/歌词修复并构建最终 Release（versionCode 25）。


## v0.14.0 U盘合集封面/歌词覆盖率修复

- 复查原因（20 个子目录抽样）：
  - 20/20 抽样文件均有 ID3v2.3 + APIC 内嵌封面；但部分文件的 `TIT2/TPE1` 为空帧（仅 `TALB=律动车载音乐`），必须依赖文件名拆分或内嵌标签兜底。
  - 文件名格式多样：`5 带泪的鱼 - 透明`、`阿涵-过客（Dj-Raycus-2018_Mix）`、`爱--雷婷`、`001_ANU-FLY-飞【不改音响…】`、`Two-Steps-From-Hell-Star-Sky【…】` 等；旧拆分只认带空格 `" - "`，许多歌曲仍把整段文件名当标题、分类目录当歌手。
  - 封面：原 `QuarkEmbeddedAssets.tags` 无并发限制，列表同时请求多个 `file/download` + Range 前缀时容易触发夸克限流/超时，且失败会被永久加入 `failedTags`，导致之后一直显示占位；封面按 albumKey 共享时，一首失败会让同目录大片歌曲无封面。
  - 歌词：LRCLIB 对中文流行/怀旧/翻唱曲库覆盖有限（抽样 20 首仅约 3 首命中），不同源同名歌曲又多，宽松匹配容易配错歌词。
- 修复：
  - `QuarkEmbeddedAssets`：`Semaphore(3)` 限制并发前缀读取，初始读取降到 160 KiB（不足按 ID3 头大小补取），失败自动退避重试 3 次（350/700/1050ms），移除永久失败集合；内嵌封面缓存仍按 `albumKey` 共享。
  - `Id3Tag.splitArtistAndTitle`：支持无空格 `歌手-歌名`、`歌名--歌手`，只拆括号外单个连字符（`Two-Steps-From-Hell…` 保持完整），并清理 CJK 歌手前的曲目编号（`6 带泪的鱼` → `带泪的鱼`）。
  - `LyricsRepository`：查询顺序改为 **网易云歌词优先（最多 8 个候选、单次 6s）→ LRCLIB（最多 10 个候选、单次 8s）**；新增清洗版候选（去掉 `(Live)`、`（Dj-...Mix）`、`【不改音响…】`、`_Muse` 等）；严格匹配：规范化歌名必须相等、有歌手时必须与候选歌手互相包含/相等，标题-only 查询仅在歌手缺失或等于目录分类名时使用，避免同名不同歌手的错误歌词。网易云接口使用 `music.163.com/api/search/get` 与 `/api/song/lyric`，无需登录。
- 验证：
  - 清空 debug APK 的 `files/quark-covers/tag-*.img` 缓存后重新打开 U盘合集，首屏加载 6 张专辑封面；连续向左滑动专辑架 6 次，封面缓存从 6→9→11→14→16→18→**20**（20 个分类文件夹全部加载成功），无永久失败。
  - 模拟器真实播放《一千零一个愿望》：NowPlaying 头部显示 ID3 标签「一千零一个愿望 / 4 IN LOVE · 律动车载音乐」与内嵌封面；网易云歌词成功返回，界面显示「明天就像是盒子里的巧克力糖…」等同步歌词（`source=netease`，52 行）。截图：`artifacts/android/v014-release-netease-nowplaying.png`。
  - 反例校验：`Brian、Higher`、`透明`（带泪的鱼）等网易云无可信匹配时不显示其它歌手的同名歌词；`4 IN LOVE` 等主流曲目可正常命中。该批文件中 DJ 混音、纯音乐、有声节目等本身没有歌词，会显示「这首歌暂无歌词」，这是诚实结果而非加载失败。
  - JVM 单测 44/44 通过（`MusicTagTest` 扩展至 8 项，新增清洗标题/歌手、标题-only 限制测试）；Release v0.14.1（versionCode 27，含 v0.14.1 自动隐藏控制层）9,220,794 字节，SHA-256 `75e6a101d471bbf73e66558a03156582a63628bce423a710a937cf5473875717`；验证结束 force-stop，无播放。


## v0.14.1 视频控制层自动隐藏

- 用户反馈视频播放时时间轴、标题和其他干扰信息一直显示。`VideoPlayerScreen` 新增 `controlsVisible` / `controlsInteraction` / `speedMenuOpen`：
  - 播放中且无操作约 **3 秒** 后自动淡出（`AnimatedVisibility` fadeIn/fadeOut）；轻点画面通过 `onVideoTap` 重新显示，若正在播放再次轻点则隐藏。
  - 暂停、播放结束、缓冲、出错时保持可见（`LaunchedEffect(playing, ended, error)`）；打开倍速菜单或按住 2× 时不会自动隐藏。
  - 横屏：隐藏顶部返回/标题栏、上下渐变遮罩和底部 VideoControlPanel（进度条/时间/字幕/倍速/横屏按钮）；字幕保留，底部间距随控制层显示状态在 148dp/32dp 间动画过渡。
  - 竖屏：保留顶部「视频」返回栏，隐藏下方标题、字幕卡片、进度/控制面板与下一个视频区域。
  - 任何控制操作（拖动进度、播放/暂停、字幕开关、选择字幕、倍速、横竖屏、下一个视频）都会重置 3 秒计时；`holdForDoubleSpeed` 改为可组合 `Modifier`，用 `rememberUpdatedState` 避免手势捕获过期状态；短按（<300ms）触发控制层切换，长按仍是 2× 快进/松开恢复。
- 隔离 Android 16 模拟器（qmtest/emulator-5556，debug v0.14.x）实测：
  - 竖屏播放约 3 秒时控件可见（`0:03`、`横屏`、`无字幕` 等），再过 4 秒后只剩顶部「视频」返回栏；轻点视频中心后控件重新出现（`0:12` 等）。
  - 横屏播放：1 秒时控制条/标题可见；3.5 秒后进度、标题、按钮全部隐藏；轻点中心后控制条重新显示（`0:10`）。
  - 视频播放结束状态控件保持显示（出现「重播」）；无 FATAL/PlaybackException。截图：`artifacts/android/v0132-portrait-controls-hidden.png`、`v0132-landscape-controls.png`、`v0132-landscape-controls-hidden.png`。
- JVM 单测 **44/44** 通过。
- APK：`artifacts/android/QuarkMedia-release-0.14.1.apk`，9,220,794 字节（约 9.22 MB），SHA-256 `75e6a101d471bbf73e66558a03156582a63628bce423a710a937cf5473875717`，versionName 0.14.1 / versionCode 27。

## v0.15.0 MP3 时间轴修复 + 歌曲滑动玻璃删除 + 视频长按水波纹删除

- **时间轴修复**
  - 根因：这些 CBR MP3 没有 Xing/VBRI 时长头，Media3 需要使用资源总字节数 ÷ 码率估算时长；v0.9.1 的 20 MiB 分块 Range 改造后，`QuarkDataSource.open()` 对开放式 DataSpec 返回了 `C.LENGTH_UNSET`，导致 duration 不可用，界面显示 `0:00` 且滑块槽位满格。
  - `QuarkRange.kt` 新增 `parseContentRangeTotal()`，从 `Content-Range: bytes a-b/total` 解析完整资源大小；`QuarkRangeTest` 新增测试（该测试类 6 项，JVM 合计 45 项）。
  - `QuarkPlayback.kt` 的 `QuarkDataSource` 在 `openChunk()` 的 `delegate.open(prepared)` 后读取响应头并记录 `resourceLength`；`open()` 对开放式请求返回 `resourceLength - dataSpec.position`，有界请求仍返回 `remaining`。
  - 隔离模拟器实测：使用同一首真实 MP3《难得有情人》的临时副本（放在隔离测试文件夹，经夸克直连播放），Now Playing 显示 `0:17 / 3:46`，随后推进到 `0:27`，总时长保持 `3:46`，无 PlaybackException。当前测试环境网页 Cookie 对该 U 盘合集原始分享保存文件的 `file/download` 返回 `21001 file not found`（CLI 授权通道可正常下载），因此验证使用同一文件的临时副本；未触碰或删除真实合集文件。
- **永久删除 API 与本地状态**
  - `QuarkClient.deleteFile(cookie, fid)`：`POST /1/clouddrive/file/delete?pr=ucpro&fr=pc`，JSON `{"action_type":2,"filelist":[fid],"exclude_fids":[]}`；先 `drive-pc.quark.cn` 后 `drive.quark.cn`；继续使用 `postApi` 的 Cookie 轮转、401/403 处理和 429 重试；仅当 `status in 200..299 && code == 0` 视为成功，同时清除直链缓存。
  - 控制器新增 `deleteTrackFromCloud(folderFid, trackId)` 与 `deleteVideoFromCloud(folderFid, videoId)`：先调用网盘彻底删除，成功后再清本地封面/歌词/视频缩略图缓存并从列表移除；`removeTrackFromList` / `removeVideoFromList` 私有化，仅作为成功后的本地簿记，不再暴露“仅列表删除”。
  - 隐藏记录按导入目录的 FID 持久化（`hidden_music_by_folder_v1` / `hidden_video_by_folder_v1`，JSON map）；重启、刷新或重新扫描仍保持移除状态。`removeFolder` 只删除本机列表项、缓存索引和该目录隐藏记录，**绝不调用网盘删除接口**。
- **歌曲：左右滑动清水玻璃删除（`SwipeDeleteUi.kt`）**
  - 歌曲列表与专辑详情中，歌曲行**向左或向右**滑动均会显示 Liquid Glass 覆盖层，覆盖当前行并提示「继续滑动 / 松手删除」；超过约 34% 宽度松手弹出确认框。
  - 关键实现：覆盖层由屏幕级 `SwipeDeleteOverlayHost` 绘制为列表 `glassBackdropSource` 的**同级兄弟**，避免在 backdrop source 子树内再次 `drawBackdrop` 递归引用导致模拟器 RenderThread SIGSEGV；条目仅负责手势与上报根坐标/进度。
  - 提供四种可切换并持久化的玻璃效果（`SwipeGlassStyle`）：`CLEAR` 清水透镜（强折射 + 色散）、`SHIMMER` 流光水波（折射 + 流动白色水光）、`FROST` 磨砂雾面（14dp 强模糊、柔和表面）、`DROP` 水滴聚焦（右侧水滴透镜 + 行描边，默认）。入口：文件夹列表「更多操作 → 歌曲删除动效…」，`SettingsStore.deleteGlassStyle` 保存；水滴内图标与文字使用 18dp 水平内边距，确保完整包在水滴内。
- **视频：长按水波纹删除（`HoldDeleteUi.kt`）**
  - 视频库卡片长按约 700ms：Canvas 绘制半透明蓝色水膜、径向光斑和三圈循环扩散水波，并显示「继续按住 / 松手删除」；达到时长后松手才弹出同一删除确认框。
  - 短按仍进入播放器，提前松手或手指移出取消；视频播放页的按住 2× 快进逻辑不变，互不冲突。
  - 视频卡片不再使用左右滑动玻璃；删除样式设置仅作用于歌曲列表，对话框与选择器中有说明。
- **统一确认框**
  - 删除确认框只保留一个「彻底删除」动作与取消：同时从列表和夸克网盘永久删除原文件，无法恢复；不再提供“仅从列表移除”选项。删除使用柔和的暖橙色图标/描边（不再使用红色覆盖层）。
- **实测记录（隔离 qmtest / emulator-5556，debug v0.15.0，2026-01-01）**
  - 时间轴：真实 MP3 副本 Now Playing `0:17 / 3:46` → `0:27 / 3:46`，无错误。
  - 歌曲右滑与左滑均显示水滴玻璃；松手后单一确认框；确认后行消失，CLI 查看夸克网盘对应临时文件已消失。
  - 视频长按 1.4s 截到水波纹与「松手删除」；松手后弹确认框；此前验证视频彻底删除后云端文件消失；短按正常进入播放器。
  - 目录安全：从应用移除视频测试目录后，CLI 确认夸克网盘测试视频仍在；临时测试文件与测试目录随后清理，第三方 API 搜索该目录 0 个结果，未删除任何真实媒体文件。
  - 样式选择：菜单显示四种效果，默认 ✓ 水滴聚焦；切到流光水波与切回水滴聚焦均写入 SharedPreferences。
  - 原生崩溃复查：重构后左右滑动/长按均无 FATAL、SIGSEGV 或 PlaybackException。
- **构建与产物**
  - clean worktree 基于 HEAD `27e4367`；`./gradlew :app:testDebugUnitTest :app:assembleRelease` 通过。
  - JVM 单测 **45/45**（`QuarkRangeTest` 6 项）。
  - Release：`artifacts/android/QuarkMedia-release-0.15.0.apk`，**9,241,258 字节（约 9.24 MB）**，SHA-256 `747a238cf8589d012edfcf9766eb2b2cf86b06c391fc336064910a4ce8bcb003`，`versionName 0.15.0 / versionCode 28`，`application-label: QuarkMedia`。
  - 效果对比截图：`artifacts/android/delete-style-options.png`（A/B/C/D），水滴最终效果见 `docs/screenshots/11-delete-style-options.png`（仅预览，不作为默认样式依据：默认 DROP）。

## v0.16.0 歌曲与视频统一长按水波纹删除（移除四种滑动玻璃）

- **用户反馈**：歌曲删除的滑动玻璃效果不理想，要求歌曲也改为长按触发水波晃动、随后出现删除字样；移除原先四种滑动删除特效；注意文字布局；并录制效果视频。
- **移除内容**
  - 删除 `SwipeDeleteUi.kt` 中全部滑动删除实现：`SwipeDeleteBox`、`SwipeDeleteOverlayHost`、`SwipeGlassStyle`（CLEAR/SHIMMER/FROST/DROP）、四个 `drawBackdrop` 玻璃 modifier、`SwipeGlassStyleState` / `SwipeGlassStyleOverride` / `parseSwipeGlassStyle`；文件重命名为 `DeleteConfirmUi.kt`，仅保留统一确认框 `DeleteConfirmDialog`、`DeleteState`、`rememberDeleteState()`、`DeleteDialogHost()`。
  - 删除 `SettingsStore.deleteGlassStyle`；`FolderListScreens` 移除「歌曲删除动效…」菜单项与四样式选择弹窗；`MainActivity` 移除 `dev_swipe_style` 调试覆盖和样式状态初始化。用户不再看到任何滑动玻璃样式入口。
- **歌曲改为长按水波纹**
  - `QuarkScreens.kt` 中搜索歌曲行、普通歌曲列表、专辑详情歌曲行全部改用 `HoldToDeleteRippleBox`；`QuarkTrackRow` / `QuarkAlbumTrackRow` 移除自身的 `clickable(onClick)` 与 `onClick` 参数，短按由外层长按手势组件统一调用播放，避免点击与长按冲突。歌曲行 shape 12dp（专辑行 16dp）。
  - 长按约 700ms 触发水波；达到时长后松手才调用 `deleteState.request(song.id, song.title)` 弹出唯一「彻底删除」确认框；短按仍播放，提前松手/移出取消。
  - 移除两个歌曲列表页面的 `SwipeDeleteOverlayHost`；`glassBackdrop` 仍仅用于迷你播放器和底部页签。
- **视频保持同一长按水波纹**
  - `VideoScreens.kt` 状态命名同步为 `rememberDeleteState()` / `DeleteDialogHost`，视频卡片仍使用 `HoldToDeleteRippleBox`；播放页按住 2× 快进逻辑未改动。
- **文字布局与动效（`HoldDeleteUi.kt`）**
  - 提示文字放在居中的独立深色胶囊内：`RoundedCornerShape(999.dp)`、背景 `0xCC0A141C`、1dp 白色 30% 描边、水平 18dp / 垂直 9dp 内边距；图标 18dp、文字 14sp SemiBold、letterSpacing 0.2sp、`maxLines = 1`、`softWrap = false`，确保「继续按住 / 松手删除」完整在胶囊内且不挤压溢出；进度 > 0.35 时淡入，进度达到 1.0 文案由「继续按住」切换为「松手删除」。
  - 水波动效：蓝色半透明水膜、中心径向光斑、三圈循环扩散圆环，并新增两条随时间摆动的正弦水波线（由 `rippleTime` 驱动），让短行歌曲和方形视频卡片都呈现“水波晃荡”；中心点调整为高度 48%，长按中卡片轻微缩放 1.5%。
- **验证与录制（隔离 qmtest / emulator-5556）**
  - 使用本地演示数据：`车载金曲` 音乐目录（5 首演示歌曲 + 缓存封面）与真实 `reddit` 测试视频目录（仅本机缓存/应用列表，不修改云端文件）；安装最终 Release v0.16.0 录制。
  - 歌曲：长按歌曲行约 1.3s，水波与「松手删除」胶囊完整显示，松手后弹出单一确认框（仅「彻底删除」/「取消」），点取消后返回；无文字溢出或截断。
  - 视频：长按卡片约 1.3s，水波纹/摆线 +「松手删除」胶囊 + 确认框正常；短按视频卡片仍正常打开播放器；播放页 2× 长按未受影响。
  - 录屏：`adb shell screenrecord --size 720x1600 --bit-rate 5000000 --time-limit 17`，输出 `artifacts/android/QuarkMedia-v0.16.0-delete-ripple-demo.mp4`（720x1600，13.39s，2,322,263 字节）；PyAV 抽帧确认 4.0s 歌曲水波+松手删除、4.7s 歌曲确认框、11.5s 视频水波+松手删除、12.5s 视频确认框；演示只点取消，没有删除任何演示数据。无 FATAL/SIGSEGV。
  - 文档截图更新：`docs/screenshots/10-video-longpress-ripple.png`（新视频水波帧）、新增 `docs/screenshots/12-song-longpress-ripple.png`（新歌曲水波帧）；v0.15.0 的 `11-delete-style-options.png` 仅作为历史记录保留，不再在 README 展示。
- **构建与产物**
  - clean worktree 基于 HEAD `82d929e`；`./gradlew :app:testDebugUnitTest :app:assembleRelease` 通过；JVM **45/45**。
  - Release：`artifacts/android/QuarkMedia-release-0.16.0.apk`，**9,237,178 字节（约 9.24 MB）**，SHA-256 `ffc8af0649c87e28496d2590ab48d8b199aecf85c2adc3902d12e729dc24e6dc`，`versionName 0.16.0 / versionCode 29`，`application-label: QuarkMedia`。

## v0.17.0 手机竖屏视频自适应（X-Video 竖屏素材全屏沉浸播放）

- **问题**：X-Video 下视频实际是竖屏素材（API 返回 `video_width/video_height` 如 720×1280、720×862），旧播放器在手机竖屏时仍固定使用 16:9 横向画框 + `RESIZE_MODE_FIT`，竖屏视频只占中间一小块，明显不适合手机观看。
- **元数据**
  - `QuarkItem` 新增 `videoWidth`、`videoHeight`、`videoRotation`；`parseQuarkItem()` 从 `video_width/video_height/video_rotate`（兼容 `width/height/rotate`）解析，`video_rotate=-1` 规范化为 0。
  - `VideoItem` 新增 `videoWidth/videoHeight/videoRotation` 与 `isPortraitVideo` 计算属性；`buildVideoItems()` 透传；`VideoIndex.toJson()` / `parseVideoIndex()` 持久化这些字段（旧缓存缺字段默认 0，不破坏兼容）。
  - `isPortraitVideoSize(width, height, rotationDegrees)` 纯函数：宽高非法返回 false；旋转 90/270 时交换宽高后再判断；`VideoItem.isPortraitVideo` 与播放器运行时识别共用。
- **播放器布局（`VideoPlayerScreen`）**
  - 新增 `playerPortraitVideo` 状态，轮询中读取 ExoPlayer `videoSize`，用 `isPortraitVideoSize(..., unappliedRotationDegrees)` 计算；优先使用播放器实时结果，未就绪时回退到索引元数据，旧缓存也能在起播后自动切换。
  - 手机竖屏且视频为竖屏（或手机横屏）时进入全屏沉浸式分支：`PlayerSurface(fillMaxSize)` + 顶部叠加标题/返回 + 底部叠加进度/播放/字幕/倍速/旋转控制层；控制层仍按 3 秒自动隐藏、轻点切换；手势层避开上下控制区；全屏分支补充缓冲 spinner。
  - 旋转按钮在分支内传入实际方向 `landscape = landscape`（不再硬编码 true），竖屏竖屏视频仍显示「横屏」；横屏旋转回来显示「竖屏」。
  - 全屏竖屏下字幕左右 padding 18dp（横屏仍 120dp），底部间距随控制层显示 148dp/32dp 动画；横屏视频在手机竖屏仍走原 16:9 + 信息/字幕/进度布局。
- **实测（隔离 qmtest / emulator-5556，真实夸克 X-Video 与电影目录）**
  - X-Video 扫描缓存确认写入 `videoWidth/videoHeight`：720×1280、720×862。
  - 播放 X-Video 两个竖屏视频：手机竖屏自动全屏沉浸式，画面占满宽度；控制层显示时底部有 0:01 / 1:19、暂停、无字幕、1×、横屏；4 秒后控制层自动隐藏，仅剩完整竖屏画面（截图 `docs/screenshots/13-portrait-video-fullscreen.png`、`14-portrait-video-clean.png`）。
  - 旧缓存兼容：手动从 X-Video 索引移除 `videoWidth/videoHeight` 后重启播放，仍通过播放器实时 `videoSize` 进入全屏竖屏布局。
  - 横屏回归：`电影` 目录 1920×1080 视频在手机竖屏保持原布局（顶部「视频」返回栏 + 16:9 画面 + 标题/大小/字幕/进度/控制），未被误判为竖屏。
  - 旋转：竖屏全屏竖屏视频点击「横屏」正常切到横屏全屏（竖屏视频居中显示）；返回后恢复竖屏全屏。无 FATAL/SIGSEGV/PlaybackException。
- **测试/构建**
  - `VideoModelsTest` 新增宽高解析/`video_rotate=-1` 规范化/索引往返测试、旋转 90/270/180 与非法宽高判定测试；JVM **47/47** 通过。
  - clean worktree 基于 HEAD `1025e16`；Release `artifacts/android/QuarkMedia-release-0.17.0.apk`：**9,237,178 字节（约 9.24 MB）**，SHA-256 `c77e129d498e4adab0769b55b9cbb9cf28b34222187df05f7adf9deb5795113b`，`versionName 0.17.0 / versionCode 30`；已安装最终 Release 复验真实 X-Video 竖屏视频全屏播放。

## v0.18.0 长歌名 / 长视频名 LED 电子屏跑马灯

- **用户反馈**：视频文件名或音乐文件名过长时，点进播放页看不到完整文件名，要求做成电子屏左右滚动效果。
- **通用组件（新增 `MarqueeText.kt`）**
  - `LedMarqueeText` 使用 `Modifier.wrapContentWidth(unbounded = true)` + `Text(onTextLayout)` 测量完整单行文字宽度，与容器宽度比较；仅在 `textWidth > viewportWidth + 1` 时启动滚动，短标题保持静止、不换行、不省略。
  - 文本始终单行 `maxLines = 1`、`softWrap = false`、`overflow = TextOverflow.Visible`，外层 `clipToBounds()`，用 `graphicsLayer.translationX` 做视觉滚动（不触发布局重排）。
  - 滚动节奏：初始停留 **1 秒** → 以 **44 dp/s** 匀速向左滚到完整末尾（时长限制 1.2–9 秒）→ 末尾停留 **1 秒** → 匀速回滚到开头 → 停留 1 秒后循环；`Animatable.animateTo(..., tween(LinearEasing))`。通过 `onMarqueeStateChanged(overflowing, revealMillis)` 把是否溢出与首轮完整展示所需时间回传给视频播放页。
- **接入位置**
  - 音乐「正在播放」（`NowPlayingScreen.kt`）：`displayTitle` 替换为 `LedMarqueeText`（22sp Bold、lineHeight 27sp、letterSpacing -0.3sp），长歌名在封面右侧标题区域自动左右滚动循环，短歌名不变。
  - 视频全屏沉浸式顶部标题（`VideoScreens.kt` 的 `VideoPlayerScreen`）：全屏横屏与竖屏视频顶部标题改为 `LedMarqueeText`（17sp SemiBold），不再截断省略。
  - 视频竖屏非全屏大标题：24sp Bold、lineHeight 29sp、letterSpacing -0.4sp 的标题改为 `LedMarqueeText`，不再换行/截断。
  - 视频控制层自动隐藏：`titleMarqueeRevealMs` 状态由回调更新；`LaunchedEffect` 将标题溢出时的自动隐藏延迟设置为 `max(3000ms, revealMillis)`，保证完整文件名展示一轮后再隐藏；普通短标题仍为 3 秒自动隐藏；暂停/播放结束/缓冲/出错仍保持显示，倍速菜单、按住 2× 逻辑不变。
- **实测（隔离 qmtest / emulator-5556，真实可播放素材 + 本地缓存长标题）**
  - 长标题横屏视频（1920×1080，真实 2.7 GB 电影目录文件，缓存标题替换为 50+ 字符长名）在竖屏大标题区域：1.2s 显示开头 → 4s 滚到中段 → 8s 到后段 → 10.4s 接近完整末尾，控制层在标题展示一轮后约 11 秒才自动隐藏；无截断/溢出屏幕。
  - 长标题竖屏视频（真实 X-Video 720×1280，缓存标题替换为 50+ 字符长名）在全屏顶部标题：1.2s 开头 → 4s 滚动中段 → 10s 显示后半段完整文件名；控制层延后到约 12 秒自动隐藏；无 FATAL/崩溃。
  - 音乐「正在播放」：用真实可播放 FLAC（玖月奇迹《中国范儿》，标题替换为“中国范儿（超长歌名跑马灯测试特别纪念版）”）验证：标题区先显示开头，约 3 秒后显示滚动后的“（超长歌名跑马灯测试特别纪念…）”，约 5 秒可见完整结尾“歌名跑马灯测试特别纪念版）”，随后停顿并回滚到开头循环；最终 Release v0.18.0 复验同样通过（首帧与滚到末尾帧对比确认）。
  - 无 FATAL / SIGSEGV / PlaybackException；长标题只在本地测试缓存中替换，未改动云端真实文件名。
- **构建与产物**
  - clean worktree 基于 HEAD `ba703e1`；`./gradlew :app:testDebugUnitTest :app:assembleRelease` 通过；JVM **47/47**（本次无新增 JVM 单测，纯 UI 行为通过模拟器验证）。
  - Release：`artifacts/android/QuarkMedia-release-0.18.0.apk`，**9,237,178 字节（约 9.24 MB）**，SHA-256 `b50932f8260b2c9775351569bab5c8d8c9ee159bf4dddbfde90c6ac01b23953d`，`versionName 0.18.0 / versionCode 31`，`application-label: QuarkMedia`。

## v0.19.0 列表标题“选中才走马灯”（视频库/音乐库/专辑页）

- **反馈**：用户指出此前看到的是视频库列表界面，不是仅播放页；要求列表/网格里的长文件名也能看全，但随即明确“**选中才走马灯**”，避免所有卡片同时滚动。
- **通用组件 `LedMarqueeText` 增加 `scrolling: Boolean = true`**
  - `scrolling = false`（未选中/未激活）时直接渲染普通单行 `Text`，`overflow = TextOverflow.Ellipsis`，不创建动画、不滚动。
  - `scrolling = true`（选中/播放页）时沿用原溢出测量与跑马灯循环；长短标题判断不变。播放页 NowPlaying/VideoPlayer 默认 `scrolling = true`，始终按溢出滚动。
- **视频库（`VideoLibraryScreen` / `VideoCard`）**
  - 新增 `selectedVideoId` 状态。未选中任何卡片时所有卡片标题/合集名保持原单行省略；点一下视频卡片先选中（`selected = true`）：封面出现 2dp Accent 描边、标题/合集变 Accent、缩略图显示「再点播放」、计数行显示「已选中 · 再点一次播放」，该卡片的标题和合集名才开始跑马灯。再点已选中卡片才 `onPlayVideo(video)` 进入播放页；点另一张卡片则切换选中；搜索输入变化会清空选中。
  - 顶部文件夹名 `LedMarqueeText` 增加 `titleSelected`，点击标题切换选中/取消（选中变为 Accent 并滚动，未选中省略）；不影响返回、刷新、更多按钮。音乐库顶部同样处理。
  - 视频卡片的小标题/合集使用较柔和速度：`velocity = 28.dp`、初始/末尾停留 800ms；顶部文件夹名 `velocity = 36.dp`。
- **音乐库与专辑页（`QuarkScreens`）**
  - `QuarkLibraryScreen` 与 `QuarkAlbumDetailScreen` 各新增 `selectedTrackId`；搜索/普通歌曲列表/专辑歌曲行：点一下选中（Accent 背景+1dp 描边、标题/序号变 Accent、标题开始跑马灯、非正在播放的行右侧显示「再点播放」），再点已选中行才 `onPlay`；其他未选中歌曲保持单行省略；切换选中会停止上一项的动画；搜索输入变化清空选中。当前正在播放的 active 行仍保留 GraphicEq 图标；选中与正在播放可同时存在。
- **实测（隔离 qmtest / emulator-5556，debug + 最终 Release v0.19.0）**
  - 视频库（长文件夹名“渤海小吏《B站充电专属视频合集》超长文件夹名称测试”、长视频标题/长合集名的真实 1920×1080 可播放文件）：初始截图所有标题单行省略无滚动；点卡片一次后封面橙色描边、「再点播放」、计数变「已选中 · 再点一次播放」，标题与合集名在 1s/3s 帧明显左移滚动；再点一次成功打开视频播放页。点击顶部文件夹名后变 Accent 并开始滚动（两个时间帧位置不同），其他卡片保持静止。
  - 音乐库（真实可播放 FLAC《中国范儿》，本地缓存长标题）：初始歌曲行标题单行省略无滚动；点一下选中后该行高亮、显示「再点播放」、标题在 1s/3s 帧滚动到完整末尾；其他歌曲行静止；再点一次开始播放（出现“正在播放”标记与迷你播放器暂停按钮）。
  - 最终 Release v0.19.0 安装后复验视频库选中态：选中提示、再点播放、长标题/合集名跑马灯均正常；无 FATAL/SIGSEGV/PlaybackException。
- **构建与产物**
  - clean worktree 基于 HEAD `e7d768b`；JVM **47/47**；Release `artifacts/android/QuarkMedia-release-0.19.0.apk`：**9,237,178 字节（约 9.24 MB）**，SHA-256 `ae4537337f8767bd97ef579492f334f125626c817d7fbfb9c685ba5014b4c95b`，`versionName 0.19.0 / versionCode 32`。
