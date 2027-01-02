# mcloudmusic 会话交接文档

用途：把当前 Mac 会话的进度压缩成可移植上下文，供 DSH Go 蜂群里的手机端 Agent 接手。敏感信息（Auth Key、tailnet 域名、本机用户名、真实曲库明细）不写入本文。

## 1. 项目位置与仓库

- 工作目录：`mcloudmusic/`
- 公开仓库：`planeHoles/mcloudmusic`（public，`main`）
- 当前版本：`v0.19.0`（Release 精简版 + FFmpeg 音频软解 + 听歌识曲 + ID3 封面/歌词修复 + 网易云歌词兜底 + 视频控制层自动隐藏 + MP3 时间轴修复 + 歌曲/视频统一长按水波纹删除 + 手机竖屏视频全屏自适应 + 长歌名/视频名 LED 跑马灯 + 列表选中才走马灯，APK ~9.24 MB），应用显示名 **QuarkMedia**（包名仍 `com.mcloudmusic.app`；Android **仅夸克网盘直连**；v0.8.0 的完整 QR/夸克 App、短信 WebView、Cookie 登录；Tailscale/tsnet/Navidrome 路径已从 Android 删除；v0.9.0 视频页签/独立视频播放器（字幕、倍速、横竖屏）、霞鹜文楷歌词字体与白色主题 Now Playing 一致性；v0.9.1 修复夸克直链开放式 Range 限速导致的视频卡顿；v0.10.0 移除音乐库固定推荐大封面，音乐与视频各自支持多文件夹列表、独立索引与独立配置；v0.10.1 视频列表卡片显示夸克服务端海报帧并本地缓存；v0.10.2 修复退出播放后丢失文件夹/专辑层级并精简三点菜单；v0.10.3 自研暮色圆角律动图标、视频按住 2× 快进/松开恢复；v0.10.4 应用更名 QuarkMedia；v0.11.0 移除内置字体改用系统字体、R8+资源压缩 Release 将 APK 从 32.2 MB 精简到 3.2 MB、模拟器冷启动 657→259 ms；v0.11.1 圆角律动图标改为 7 根声柱、总宽 60% 并增加两侧留白；v0.12.0 接入 Jellyfin Media3 FFmpeg 音频软解修复 DTS/AC3 MKV 无声；v0.13.0 长按图标「听歌识曲」快捷方式 + Shazam 指纹识别、U盘合集 MP3 内嵌 ID3 封面/歌词与 LRCLIB 多候选匹配；Liquid Glass + Apple Music 风格界面；具体提交见 `git log`）
- APK 产物（不入 Git）：`artifacts/android/QuarkMedia-release-0.19.0.apk`（约 9.24 MB，无 libgojni.so；Release + debug keystore 签名；含 GPL-3.0 FFmpeg 音频解码扩展与 GPL-3.0-or-later song-recognizer 移植代码）

## 2. 已完成

- PWA（React/Vite）完整可用：真实 Navidrome 曲库、搜索、专辑、队列、全屏播放器、收藏、Tailscale 链路、离线页；Mac mini 常驻 LaunchAgent `com.mcloudmusic.service` + Tailscale Serve `:4580`。
- 原生 Android（Kotlin + Compose + Media3）：
  - Go `tsnet` 用户态节点内嵌，`libgojni.so`，无 `VpnService`/无 VPN 权限。
  - Go 回环代理：`httputil.ReverseProxy`，把 Host 重写为 `<mac-mini>.<tailnet>.ts.net:4580`，解决 Tailscale Serve 404。
  - Auth Key 与目标地址用 Android Keystore AES-256-GCM 加密保存；无明文、无备份。
  - `PlaybackService`（MediaSessionService + ExoPlayer）、`MediaController`、通知/锁屏控制代码已接入。
  - Android 16 arm64 模拟器：启动、Keystore 密文、tsnet 启动、无效 key 被控制面拒绝并正确显示错误。
  - Media3 仪器测试 `PlaybackServiceTest` 通过（真实 Service/Controller/ExoPlayer 播放回环 HTTP WAV，含 Range，位置前进）。
  - 本地 debug 直连 BFF（`adb reverse tcp:4580 tcp:4580` + `--ez dev_local_bff true`）实测：真实曲库加载成功，真实 FLAC 播放成功，MediaSession `PLAYING`、position≈3s、buffered≈53s，无 ExoPlayer/HTTP 错误。
  - Go 反向代理对真实 BFF `/api/health`、`/api/home`、`/api/stream`（Range 64KB FLAC）透传通过。
- **v0.4.0 夸克网盘直连**：
  - `QuarkClient` / `QuarkModels` / `QuarkLibraryController` / `QuarkPlayback` / `QuarkScreens` / `LyricsSupport` 已接入；参考 Tingyu MIT 实现，归属见根目录 `THIRD_PARTY_NOTICES.md`。
  - 支持网页登录与粘贴 Cookie（Keystore AES-256-GCM 加密）；文件夹选择器分页取全 + 筛选，真实根目录 `music` 与 `/music` 下 746 个歌手目录均正常显示。
  - 本地 JSON 索引缓存：真实 `/music` 全量扫描 2289 个目录、1835 首歌曲、1433 张专辑，0 失败；后续启动读缓存秒开。
  - 目录内 `cover.jpg` / 同名 `.lrc` 直接绑定为封面/歌词；真实曲库 1410/1433 张专辑有封面、1831/1835 首有 `.lrc`；缺失 `.lrc` 回退 LRCLIB。
  - 真实 FLAC 直连播放通过：MediaSession `PLAYING`，position≈34s、buffered≈87s；「正在播放」加载并高亮同步歌词，封面为模糊背景，控件为半透明毛玻璃栏。
  - 修复夸克 `Set-Cookie: __puus` 轮换：直链下载响应后合并轮换 Cookie、更新内存并加密回写，否则 CDN 返回 HTTP 412。直链 401/403/412 自动刷新重试已实现。
  - v0.4.1 应用图标与顶部品牌标记替换为 Tempo 官方波形图标（珊瑚粉底 + 黑色均衡器条；来源 `CappielloAntonio/tempo`，GPL-3.0，完整许可文本见 `licenses/TEMPO-GPL-3.0.txt`）；Android JVM 单测 17/17 通过。
  - v0.5.0 接入 `Kyant0/AndroidLiquidGlass`（`io.github.kyant0:backdrop:1.0.0`，Apache-2.0）：升级 Kotlin 2.2.21 + Compose 1.9.4 + Material3 1.4.0；底部迷你播放器、Now Playing 控制 dock/圆形按钮/滑杆/来源胶囊全部使用 Backdrop blur + lens 折射；真实夸克 FLAC 播放与同步歌词回归通过，无 Shader/RenderEffect 错误。
  - v0.6.0 多主题：新增 `AppThemeMode { DARK(暮色), LIGHT(晨光), OCEAN(海雾) }`，在「曲库来源 → 玻璃配色」可实时切换；亮色为暖纸底 + 赤陶橙 + 白瓷玻璃，海雾为深海蓝绿 + 青色玻璃；同步系统栏图标明暗、玻璃表面/阴影按主题调校。按用户要求背景只用纯色或轻微渐变，移除曲库 Hero 卡 Tempo 图标水印；Now Playing 仍用模糊封面背景。模拟器验证三套主题与真实播放/歌词正常。
  - v0.6.1 纯白晨光：按用户要求将亮色背景从暖纸色改为纯白 `#FFFFFF`，卡片白色 + 中性灰细边框，玻璃表面改为中性白，Hero 仅保留极淡暖白渐变；模拟器真实夸克 FLAC 播放与歌词、迷你播放器、Now Playing 白瓷玻璃回归通过。
  - v0.7.0 Apple Music 式重设计：纯白 + 黑/灰 + 玫红 `#FA2B56`；全 UI 无衬线；夸克曲库大标题「资料库」+ 圆形操作按钮 + iOS 式浅灰搜索框 + 内容优先大封面与玫红圆形播放按钮 + 专辑架/干净歌曲行；专辑页居中大封面/粗体标题/玫红艺人名；正在播放所有主题固定深色沉浸封面背景 + 白色无衬线大号歌词 + 白玻璃圆钮/进度条；迷你播放器模糊 18dp + 高不透明度。模拟器真实播放/歌词/玻璃渲染通过。
  - v0.8.0 夸克-only 与完整登录：移植 Tingyu QR 登录（真实 token 二维码、2s 轮询、service ticket 换票、手动跟随重定向并合并 Set-Cookie、确认 `__pus`）、夸克 App 一键确认跳转与相册保存二维码；短信登录换成 Tingyu 的桌面 UA WebView（响应式视口 JS、intent fallback 改写、清除 Cookie、多域 Cookie 自动探测/校验）；保留 Cookie 粘贴校验。登录页改为 Apple 风格分段控件（夸克 App 登录 / 短信登录 / Cookie）。删除 Android 端 `tailnet` Go 模块/AAR、Auth Key、MCloudApi、私有曲库与来源切换；APK 降至约 22.7 MB。模拟器验证真实二维码生成并解码为 `su.quark.cn/4_eMHBJ`（client_id 532、32 位 token）、二维码保存到相册成功、短信页渲染正常、Cookie 表单正常、有效 Cookie 注入后进入文件夹选择器→扫描 `/music` 1835 首→资料库。真实扫码确认/真实短信验证码/一键跳转需真机用户操作，未在模拟器完成。
  - v0.9.0 视频播放器 / 字幕 / 歌词字体 / 白色一致性：`NowPlayingScreen` 不再强制深色，晨光主题改为白色柔光模糊封面 + 深色歌词 + 白瓷玻璃控制栏，暮色/海雾保持深色沉浸式；歌词改用内置 LXGW WenKai Lite（SIL OFL 1.1，`licenses/LXGW-WENKAI-LITE-OFL.txt`）。新增底部玻璃双页签「音乐 / 视频」、独立视频目录与索引（`QuarkVideo.kt`、`VideoScreens.kt`、`VideoSubtitles.kt`）、独立 ExoPlayer 视频播放页：同目录字幕自动匹配与本地字幕选择、0.5×–2× 倍速、横竖屏切换、进度拖动、下一个视频。模拟器用真实夸克 `/reddit` 7.2 MB MP4 验证播放与进度推进；选择本地 `demo.srt` 后竖屏/横屏（2400×1080）均以霞鹜文楷叠加显示同步字幕，1.5× 倍速正常；白色主题正在播放截图验证通过；Android JVM 单测 21/21。网盘当前无现成字幕文件，同目录字幕自动匹配未用真实网盘字幕文件实测；视频无后台 MediaSession/小窗，无视频首帧缩略图（仅目录内封面图，无封面用黑渐变占位）。
  - v0.9.1 视频卡顿修复：实测夸克 `file/download` 直链对开放式 `Range: bytes=N-` 限速约 0.10 MB/s，而带终点的定长 Range 可达 5–10 MB/s；ExoPlayer 默认发开放式 Range，导致《渤海小吏》1080p 视频（1.4–3.1 Mbps）反复缓冲。新增 `QuarkRange.kt` 与 `QuarkDataSource` 分窗逻辑，每次请求 20 MiB 定长窗口并顺序拼接、支持 seek/续传/401·403·412 刷新重试/416 收尾；视频 ExoPlayer 缓冲调为 30–120 秒、128 MB 目标。模拟器验证 1080p 2.27 Mbps 视频 0:00→0:57 连续、拖到 55:27 后平稳推进到 55:54；3.09 Mbps 视频 0:00→0:42 连续无停顿；单测 26/26。截图：`v091-bohai-1080p-playing.png`、`v091-bohai-seek.png`、`v091-bohai-3mbps.png`。
  - v0.10.0 多文件夹列表与独立页签：移除 `QuarkFeaturedCard` 固定推荐大封面（原展示了首张有封面的专辑，当前为周杰伦《叶惠美》）。新增 `LibraryFolders.kt`、`FolderListScreens.kt`；`SettingsStore` 增加 `musicFolders`/`videoFolders` 并迁移旧单根配置；两个控制器改为每文件夹独立缓存索引（`quark-index-<hash>.json`、`quark-video-index-<hash>.json`）、独立扫描状态与后台串行队列；列表支持添加多个文件夹、点进查看内容、单独重新同步、从列表移除（弹窗确认、不删网盘文件）；两页签在空状态也显示底部页签栏，登录后无需先添加音乐即可直接添加视频。模拟器验证升级迁移、添加 `A-Lin` 为第二个音乐文件夹（列表 `music` 1835 首 + `A-Lin` 5 首）、添加 `reddit` 为第二个视频文件夹（`渤海小吏` 16 个 + `reddit` 1 个）、分别点进内容、重启保留、全新安装不添加音乐直接添加 `reddit` 并播放成功；单测 30/30。截图：`v010-*.png`。
  - v0.10.1 视频列表封面帧：新增 `QuarkClient.fetchVideoPoster`（调用 `file/video/preview` 获取 640×360 WebP/PNG 海报帧，处理 `__puus` 轮转并在 401/403/412 时刷新直链重试一次）与 `VideoThumbnails`（按视频 id 哈希缓存到 `filesDir/quark-video-posters/`，可见卡片按需加载、最多 3 并发、退出登录清理）。`VideoCard` 在无目录 `coverFid` 时显示海报帧，加载中/失败保留占位。模拟器验证 `渤海小吏` 16 个视频全部显示不同画面帧，滚动后 16 张写入缓存，无错误；单测 30/30。截图：`v0101-video-thumbnails.png`、`v0101-video-thumbnails-more.png`。
  - v0.10.2 返回层级与菜单精简：新增 `LibraryNavigation.kt`（`MusicNavigationState`、`VideoNavigationState`）提升到 `MCloudRoot`，退出 NowPlaying 后保留文件夹/专辑/视频详情状态；`BackHandler` 逐级返回（播放→专辑/文件夹详情→文件夹列表）。`AppThemeMenuModes` 仅含暮色/晨光；三处三点菜单不再列海雾；文件夹列表菜单去掉重复添加文件夹项（顶部 + 保留），详情页「添加其他…文件夹」保留。模拟器验证 A-Lin 文件夹点《千寻》→ 正在播放 → 返回仍在 A-Lin 文件夹详情（5 首），再返回才到列表；专辑播放返回为专辑详情 → 文件夹详情 → 列表；菜单仅剩暮色/晨光、重新登录、退出登录；单测 30/30。截图：`v0102-back-to-album.png`、`v0102-back-to-folder.png`、`v0102-back-to-list.png`、`v0102-menu-clean.png`。
  - v0.10.3 暮色图标与按住 2×：落地「圆角律动·琥珀暖光」自适应图标（炭黑暖底+琥珀柔光+暖白到琥珀渐变圆角声柱，五档密度 + monochrome + legacy + `app_mark.png`），移除 Tempo 图标资产并更新声明；`VideoScreens` 增加按住画面 2×、松开恢复原倍速的手势与顶部提示。模拟器验证新图标显示正常、reddit 视频按住时显示「2× 快进中 / 松开恢复 1×」且进度加速（约 0:03→0:17），松手恢复 1× 播放到 0:25/0:26，无错误；单测 30/30。截图：`v0103-launcher.png`、`v0103-hold-2x.png`；配色方案板 `artifacts/design/dusk-capsule-board.png`。
  - v0.10.4 应用更名 QuarkMedia：`app_name`、应用内品牌字标、登录提示和二维码保存目录更新为 QuarkMedia；保留包名 `com.mcloudmusic.app` 与偏好/密钥存储名以支持覆盖升级保留数据。模拟器 `adb install -r` 升级成功，应用抽屉显示 `QuarkMedia` + 新暮色图标；`aapt2` 确认 `application-label:'QuarkMedia'`；单测 30/30。截图：`v0104-launcher-quarkmedia.png`。
  - v0.11.0 体积精简与性能：release 开启 R8 + shrinkResources，使用 debug keystore 签名；按用户决定删除内置霞鹜文楷，`LyricsFontFamily=FontFamily.Default` 使用系统字体；APK 32.2 MB→3.2 MB（3,324,685 字节，DEX 2.03 MB，无字体资源）；冷启动中位数 657→259 ms（约 2.5×，模拟器 am start -W）；真实夸克音乐/视频、系统字体歌词页、视频按住 2× 回归通过，单测 30/30。截图：`v0110-release-nowplaying.png`、`v0110-release-hold-2x.png`。
  - v0.11.1 圆角律动留白修正：11 根声柱→7 根，总宽 836→614 px（约 82%→60%），左右留白约 205 px；声柱渐变改为上下方向；重新生成各密度图标与 app_mark。模拟器实测应用抽屉 7 柱新图标显示正常、无贴边；Release v0.11.1 3,257,729 字节，单测 30/30。截图：`v0111-launcher.png`；备选与对比：`artifacts/design/icon-refined-board.png`、`refined-9-dusk.png`。
  - v0.12.0 DTS/AC3 无声修复：解析《沉默的羔羊》54 GB MKV 确认 2 条 DTS-HD MA 5.1 + 4 条 AC3 + 1 条评论轨；新增 `QuarkRenderersFactory` 在 MediaCodec 后追加 `FfmpegAudioRenderer`（依赖 `org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1`，GPL-3.0）；`PlaybackService` 与视频 ExoPlayer 均接入。仪器测试 `FfmpegSupportTest` 验证 DTS/DTS-HD/AC3/EAC3/TrueHD/AAC/FLAC/MP3 全部 FORMAT_HANDLED，`PlaybackServiceTest` 回归通过；JVM 30/30。Release v0.12.0 9,168,926 字节（~9.17 MB）。验证后 force-stop。
  - v0.13.0 听歌识曲：静态 App Shortcut `res/xml/shortcuts.xml`（长按图标 →「听歌识曲」）指向 `RecognizerActivity`；`SongRecognizerScreen` 申请 RECORD_AUDIO，**渐进式边听边识别**——最多 10 秒 16kHz 单声道 PCM（内存，不落盘），在约 4s、7s 提前尝试识别，10s 做最终尝试，任一次命中立即停止录音。`SongSignature.kt` 移植 song-recognizer 的 Shazam 指纹算法，`ShazamRecognizer.kt` 用 OkHttp+org.json 查询；显示封面/歌名/艺人/专辑。`SongRecognizerTest` 6/6（JVM 合计 42/42）；隔离模拟器验证长按菜单、权限、聆听、无匹配结果；真实音乐 4–7 秒命中耗时需真机音乐测试。Release v0.13.1 9,204,410 字节（~9.20 MB），SHA-256 `21d24be7e79f5c2b5a2a7e0e6d25d9660c37b2dbdf821202f63c43681172da46`。截图：`v013-recognizer-listening.png`、`v013-recognizer-result.png`、`v013-shortcut-menu.png`；README 加入 `docs/screenshots/09-recognize.jpg`。

  - v0.15.0 MP3 时间轴与删除：`QuarkRange.kt` 新增 `parseContentRangeTotal()`；`QuarkDataSource` 在 `openChunk()` 读取 `Content-Range` 总大小，`open()` 对开放式请求返回 `resourceLength - position`，修复无 Xing/VBRI 时长头 CBR MP3 的 0:00/滑块满格。隔离模拟器用同一首真实《难得有情人》临时副本播放显示 0:17 / 3:46 到 0:27 / 3:46。`QuarkClient.deleteFile()` 调 `file/delete`（`action_type=2`）永久删除；`deleteTrackFromCloud`/`deleteVideoFromCloud` 成功后移除本地列表与缓存，`removeFolder` 只清本机索引/列表/隐藏记录、不删云端文件（实测移除视频目录后网盘测试文件仍在）。歌曲列表/专辑页左右滑动（`SwipeDeleteUi.kt`）显示清水玻璃，四种样式 CLEAR/SHIMMER/FROST/DROP（默认 DROP 水滴聚焦）可在「更多操作 - 歌曲删除动效…」切换并持久化；玻璃覆盖层必须放在列表 backdrop source 的同级兄弟，避免 RenderThread SIGSEGV。视频库改用 `HoldDeleteUi.kt` 长按约 700ms 水波纹 +「继续按住/松手删除」，达标松手弹框；短按正常播放，提前松手/移出取消，播放页按住 2x 不变。删除弹窗只保留一个「彻底删除」，同时移除列表并永久删除网盘原文件。JVM 45/45；Release v0.15.0 / versionCode 28 = 9,241,258 字节（约 9.24 MB），SHA-256 `747a238cf8589d012edfcf9766eb2b2cf86b06c391fc336064910a4ce8bcb003`；截图 `docs/screenshots/10-video-longpress-ripple.png`、`11-delete-style-options.png`。

  - v0.16.0 统一长按水波纹删除：用户反馈歌曲滑动玻璃不好看，要求歌曲和视频都改为长按触发水波晃动并出现删除字样，并删除原先四种滑动删除特效。移除 `SwipeDeleteUi.kt` 的 SwipeDeleteBox/OverlayHost/SwipeGlassStyle CLEAR/SHIMMER/FROST/DROP 与所有滑动玻璃 modifier，文件重命名为 `DeleteConfirmUi.kt`（只保留 DeleteConfirmDialog、DeleteState、rememberDeleteState、DeleteDialogHost）；删除 SettingsStore.deleteGlassStyle、FolderListScreens 的歌曲删除动效菜单与样式弹窗、MainActivity 的 dev_swipe_style。QuarkScreens 的搜索行/歌曲行/专辑行改用 `HoldToDeleteRippleBox`，QuarkTrackRow/QuarkAlbumTrackRow 移除自身 clickable 与 onClick，短按由外层调用播放；视频仍用同一组件。HoldDeleteUi 提示胶囊：居中、圆角 999dp、背景 0xCC0A141C、1dp 白色 30% 描边、水平 18dp/垂直 9dp 内边距、图标 18dp、文字 14sp SemiBold letterSpacing 0.2sp、maxLines 1 softWrap false；进度 >0.35 淡入，达到 1.0 由「继续按住」切换「松手删除」。水波含蓝色水膜、径向光斑、三圈循环扩散圆环及两条 rippleTime 驱动的正弦摆动波线，中心高度 48%，长按期间轻微缩放。隔离 qmtest 用本地演示音乐目录（5 首歌曲 + 缓存封面）和真实 reddit 视频目录，安装最终 Release v0.16.0 录制效果视频 `artifacts/android/QuarkMedia-v0.16.0-delete-ripple-demo.mp4`（720x1600，13.39s，2,322,263 字节，screenrecord 5Mbps）；抽帧确认 4.0s 歌曲水波+松手删除、4.7s 歌曲确认框、11.5s 视频水波+松手删除、12.5s 视频确认框；演示只点取消未删除数据，无 FATAL/SIGSEGV；短按视频卡片仍打开播放器。JVM 45/45；Release v0.16.0 / versionCode 29 = 9,237,178 字节（约 9.24 MB），SHA-256 `ffc8af0649c87e28496d2590ab48d8b199aecf85c2adc3902d12e729dc24e6dc`；新截图 `docs/screenshots/10-video-longpress-ripple.png`、`12-song-longpress-ripple.png`。

  - v0.17.0 手机竖屏视频自适应：X-Video 素材为竖屏（API 返回 720x1280、720x862），旧播放器手机竖屏固定 16:9 画框导致很小。QuarkItem/VideoItem 新增 videoWidth/videoHeight/videoRotation，parseQuarkItem 解析 video_width/video_height/video_rotate（-1 规范化 0），buildVideoItems 透传，VideoIndex JSON 持久化并兼容旧缓存（缺字段为 0）。isPortraitVideoSize(width,height,rotationDegrees) 支持 90/270 旋转交换宽高与非法尺寸；VideoItem.isPortraitVideo 共用。VideoPlayerScreen 新增 playerPortraitVideo，轮询 ExoPlayer videoSize 实时判定并优先，未就绪回退索引元数据；手机竖屏且竖屏视频或手机横屏时进入全屏沉浸式分支（PlayerSurface fillMaxSize + 叠加自动隐藏标题/控制层/字幕，补缓冲 spinner）；旋转 chip 传实际 landscape（竖屏显示「横屏」）；全屏竖屏字幕左右 18dp、底部 148/32dp 动画；横屏视频在手机竖屏保持原 16:9 + 信息/字幕/进度布局；2x 长按/倍速/字幕/控制层自动隐藏保留。实测 qmtest 真实 X-Video：两个竖屏视频全屏沉浸式、3 秒后控件隐藏；从缓存移除宽高后仍通过实时 videoSize 全屏；1920x1080 电影保持原 16:9 布局；横屏旋转正常；无 FATAL/SIGSEGV/PlaybackException。VideoModelsTest 新增宽高解析/旋转/索引往返测试，JVM 47/47；Release v0.17.0 / versionCode 30 = 9,237,178 字节（约 9.24 MB），SHA-256 `c77e129d498e4adab0769b55b9cbb9cf28b34222187df05f7adf9deb5795113b`；截图 `docs/screenshots/13-portrait-video-fullscreen.png`、`14-portrait-video-clean.png`。

  - v0.18.0 长歌名/视频名 LED 跑马灯：用户反馈长文件名在播放页看不到完整名字。新增 `MarqueeText.kt` 通用 `LedMarqueeText`：用 `wrapContentWidth(align=Start, unbounded=true)` 测量单行完整文本，`onTextLayout` 与 `onSizeChanged` 比较视口宽度，仅在溢出时启动 Animatable；`graphicsLayer.translationX` 视觉滚动、不触发布局重排；节奏为初始停 1s -> 44dp/s 向左滚到完整末尾（时长 1.2-9s）-> 末尾停 1s -> 匀速回滚 -> 停 1s 循环；短标题静止；回调 onMarqueeStateChanged(overflowing, revealMillis) 汇报首轮展示耗时。接入 `NowPlayingScreen` 的 displayTitle、`VideoPlayerScreen` 全屏顶部标题（17sp SemiBold）与竖屏大标题（24sp Bold）。`VideoPlayerScreen` 新增 titleMarqueeRevealMs，自动隐藏延迟在溢出时改为 max(3000, revealMillis)，保证控制层等文件名完整展示一轮后再隐藏；普通标题仍 3 秒隐藏；暂停/结束/缓冲/出错/倍速菜单/按住 2x 逻辑不变。实测 qmtest（真实可播放素材 + 本地缓存长标题）：1920x1080 电影竖屏大标题 1.2/4/8/10.4s 帧显示开头->中段->后段->完整末尾，控制层约 11s 才隐藏；720x1280 X-Video 全屏顶部标题 1.2/4/10s 帧滚动，控制层约 12s 后隐藏；真实 FLAC《中国范儿》在正在播放中长标题 3s/5s 帧滚动到“歌名跑马灯测试特别纪念版）”，随后回滚循环；最终 Release v0.18.0 复验音乐跑马灯首帧/末尾帧通过；无 FATAL/SIGSEGV/PlaybackException；未修改云端真实文件名。JVM 47/47；Release v0.18.0 / versionCode 31 = 9,237,178 字节（约 9.24 MB），SHA-256 `b50932f8260b2c9775351569bab5c8d8c9ee159bf4dddbfde90c6ac01b23953d`。

  - v0.19.0 列表标题选中才走马灯：用户澄清此前截图是视频库列表界面，并明确“选中才走马灯”，不能全部卡片同时滚动。`LedMarqueeText` 新增 `scrolling` 参数（默认 true）：false 时直接渲染普通单行 Text + Ellipsis、不创建动画，true 时才测量并循环滚动；播放页标题仍默认 true。视频库 `VideoLibraryScreen` 新增 selectedVideoId；初次点卡片=选中（封面 2dp Accent 描边、标题/合集 Accent、缩略图「再点播放」、计数行「已选中 · 再点一次播放」），仅选中卡片的标题与合集滚动；再点选中卡才播放；点其他卡切换；搜索清空选中。顶部文件夹名加 titleSelected，点击标题切换 Accent 和滚动，音乐库顶部同样。音乐库与专辑页新增 selectedTrackId：点歌曲行先选中（Accent 背景+1dp 描边、标题 Accent 滚屏、右侧「再点播放」），再点已选中行才播放；未选中省略；切换选中会停止上一项；搜索清空选中；正在播放的 GraphicEq 保留。实测 qmtest（真实 1920x1080 视频 + 真实 FLAC，长文件夹/标题/合集为本地缓存测试值）：视频库初始全省略无动画，点选后描边+「再点播放」+ 标题与合集 1s/3s 帧滚动，再点成功打开播放器；点顶部文件夹名后 Accent 并滚动；音乐库初始省略，选中后行高亮+「再点播放」+标题滚到完整末尾，其他行静止，再点开始播放；最终 Release v0.19.0 复验视频库选中态通过。无 FATAL/SIGSEGV/PlaybackException。JVM 47/47；Release v0.19.0 / versionCode 32 = 9,237,178 字节（约 9.24 MB），SHA-256 `ae4537337f8767bd97ef579492f334f125626c817d7fbfb9c685ba5014b4c95b`。

## 3. 当前未解决问题

### 3.1 手机播放无反应

- 手机已能加载曲库（tsnet 链路通），但点播无反应；尚未拿到 v0.2.3 错误卡片截图。
- 模拟器已排除：Media3 服务/ExoPlayer、真实 FLAC 解码、BFF、Go 反向代理、明文回环 HTTP。
- 下一步：
  1. 让用户在手机装 v0.2.3，点歌后提供错误卡片截图（MediaController 连接失败或 ExoPlayer 错误码）。
  2. 若蜂群接入手机端 Agent，让它抓 logcat / 截图 / 检查 `dumpsys media_session`。
  3. 若仍无信息，实现 Auth 浏览器登录后在模拟器跑真实 tsnet 全链路。

### 3.2 专辑与歌词（v0.3.0 已解决）

- 首页精选封面/标题整块可点，打开专辑详情；新增「最近入云」横向专辑卡与搜索相关专辑卡，均可进详情。
- 专辑详情含封面、艺术家、歌曲列表与「播放整张」；点歌曲行播放。
- 迷你播放器可点开「正在播放」；显示封面、标题、进度、上一首/播放暂停/下一首、歌词。
- BFF 新增 `/api/lyrics/:id`，调用 Navidrome `getLyricsBySongId`（失败回退 `getLyrics`）；同步歌词按播放时间高亮当前行并自动滚动，无歌词显示空状态。
- 模拟器已实测：专辑卡→详情→点歌→迷你播放器→正在播放→歌词显示/高亮→系统返回。

### 3.3 Auth Key 体验

- 当前 Auth Key 只在首次注册新节点用；节点状态持久化在 `filesDir/tailnet`，升级/重启不需要重新输入；卸载/清数据后需重新注册。
- 一次性/ephemeral key 重装会失效；建议 reusable 非 ephemeral key，并在 Tailscale 管理台关闭该 Android 节点的 key expiry。
- 更优雅的长期方案：`tsnet` 浏览器交互登录（无 Auth Key，用户浏览器确认；重装后重新确认一次）。尚未实现。

### 3.4 夸克直连待真机确认

- 模拟器端到端使用 debug 版注入真实 Cookie 完成；网页二维码/短信登录与粘贴 Cookie UI 已实现并进入 APK，但未在模拟器完成真实扫码。
- 待真机验证：首次网页登录、Cookie 过期后重新登录、长时间播放/跨网络时直链自动刷新、不同 ROM 后台播放与通知封面。
- 缺失封面目前使用唱片占位图（无在线封面补全）；缺失 `.lrc` 已回退 LRCLIB。
- 夸克接口为消费者非官方接口，存在失效/风控风险；Tingyu 的封面/歌词问题通过「读取专辑目录自带 cover/.lrc + 本地缓存」解决，不依赖其在线补全匹配。

## 4. 本地快速验证命令（无需手机/无需 Auth Key）

```bash
cd mcloudmusic/android
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest   # 需要模拟器

# 真实 BFF/真实 FLAC 的 debug harness
adb reverse tcp:4580 tcp:4580
adb install -r ../artifacts/android/QuarkMedia-release-0.13.1.apk
adb shell am start -n com.mcloudmusic.app/.MainActivity --es dev_theme light
```

注意：`dev_local_bff` 仅 `BuildConfig.DEBUG` + 显式 Intent extra 生效，跳过 tsnet 直连 `127.0.0.1:4580`，用于把 App/Media3/HTTP 问题与 tsnet 问题分开定位。

夸克直连调试：同一 APK 可加 `--es dev_source quark --es dev_quark_cookie_b64 <base64>`（仅 debug 分支读取，保存后从 Intent 移除）；真实 Cookie 从 `~/.quark-webdav/quark.env` 在主机内存中读取并 base64，不写入仓库或日志。详见 `android/README.md`。

## 5. 蜂群协作方式

- 当前 Mac 是 `ds-harness-remote` 的 inbound-only host；`remote_list_hosts` 返回 `REMOTE_DISCOVERY_FAILED`，Mac 不能主动发现手机上的本地 Agent。
- 让手机 DSH Go 把当前 Mac Agent/会话拉进 Hive 群，或把手机端开成可发现 Remote Host 并完成身份信任。
- 蜂群共享的是群消息，不会自动复制本会话历史；手机端 Agent 可读本交接文档，或由 Mac 会话导出 `/export` ZIP / Copy Session as Markdown 给它。

## 6. 关键文档

- `README.md`
- `docs/RESEARCH.md`
- `docs/DESIGN.md`
- `docs/DEVELOPMENT.md`
- `android/README.md`

  - v0.13.1 补充 U盘合集封面/歌词：新增 `Id3Tag.kt`、`QuarkEmbeddedAssets.kt`、`MusicTagTest.kt`；`QuarkClient.fetchPrefix` 远程读 MP3 前缀，解析 ID3v2.3/2.4 内嵌 APIC 封面与 TIT2/TPE1/TALB/USLT；同 albumKey 共享内嵌封面缓存（`quark-covers/tag-<hash>.img`），NowPlaying 以 ID3 标签修正标题/歌手/专辑；LRCLIB 多候选（标签/扫描/交换/旧文件名/仅标题，单次 8s 超时、网络错误停止）。模拟器真实验证 U盘 3066 首/20 专辑封面与《嘴巴嘟嘟》33 行同步歌词；JVM 42/42。最终 Release v0.13.1 9,204,410 字节，SHA-256 `21d24be7e79f5c2b5a2a7e0e6d25d9660c37b2dbdf821202f63c43681172da46`。截图：`v013-udisk-folder-detail.png`、`v013-release-udisk-nowplaying.png`。

  - v0.14.0 覆盖率修复：抽样 20 个子目录确认 MP3 均有 APIC 封面但部分 TIT2/TPE1 为空；内嵌封面读取改为 Semaphore(3)+3 次退避重试并去掉永久 failedTags；文件名解析支持无空格 `歌手-歌名`/`歌名--歌手` 与前置数字清理；`LyricsRepository` 改为网易云优先（8 候选，6s 超时）+ LRCLIB 后备（10 候选，8s 超时），清洗 Live/Remix/音质括号并严格校验歌名+歌手，标题-only 仅在歌手不可靠时使用。模拟器清缓存验证 20/20 分类封面随横扫加载完成；《一千零一个愿望》显示内嵌封面、ID3 元数据与网易云 52 行歌词；JVM 44/44。Release v0.14.1 9,220,794 字节，SHA-256 `75e6a101d471bbf73e66558a03156582a63628bce423a710a937cf5473875717`（含自动隐藏控制层）。截图 `artifacts/android/v014-release-netease-nowplaying.png`、`artifacts/android/v0132-portrait-controls-hidden.png`、`v0132-landscape-controls.png`、`v0132-landscape-controls-hidden.png`。

  - v0.14.1 视频控制层自动隐藏：`VideoPlayerScreen` 新增 controlsVisible/controlsInteraction/speedMenuOpen；播放中约 3 秒自动淡出（横屏隐藏顶部标题栏/渐变/底部控制面板，竖屏隐藏下方标题/字幕卡/进度控制与下一个视频；字幕保留并在横屏下移）；轻点画面切换，暂停/结束/缓冲保持可见，倍速菜单打开或按住 2× 时不隐藏；短按<300ms 与长按 2× 手势区分（rememberUpdatedState 避免过期捕获）。隔离模拟器验证竖屏 3s 控件可见→4s 后隐藏→轻点重现，横屏 1s 可见→3.5s 后隐藏→轻点重现，无崩溃；JVM 44/44；Release v0.14.1 / versionCode 27 = 9,220,794 字节，SHA-256 `75e6a101d471bbf73e66558a03156582a63628bce423a710a937cf5473875717`。
