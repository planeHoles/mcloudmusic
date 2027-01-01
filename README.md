# mcloudmusic · 你的私人云端唱片室

> 把 Mac mini 上挂载的网盘曲库，经由 Tailscale 私网，变成一台手机里愿意反复打开的唱片室。

`mcloudmusic` 是一个移动优先、可安装为 PWA 的音乐客户端：真实读取本机 Navidrome（Subsonic API）的曲库，支持流式播放、搜索、专辑详情、队列、收藏与最近播放；界面采用深墨底色、编辑式衬线标题、随封面动态取色的「暮色唱片室」视觉语言。

Android 原生版是 **夸克网盘直连播放器**：v0.8.0 起只保留夸克路径，旧的 Tailscale / 内嵌 tsnet / 私有 Navidrome 路径已从 Android 工程删除。根目录的 PWA/BFF 仍是独立的 Web 版本，Android 端不再依赖它。

> 本仓库只包含源码、通用部署模板与脱敏文档。个人曲库截图、日志、构建产物、`.env` 与本机连接信息均已通过 `.gitignore` 排除，不纳入版本控制。

## 功能

- **真实曲库接入**：Navidrome / Subsonic API，凭据只在服务端读取；浏览器不接触 Navidrome 密码。
- **真实流式播放**：`/api/stream/:id` 透传 `Range`，支持 `206 Partial Content`；FLAC 可连续播放、暂停、拖动进度。
- **完整播放器**：全屏「正在播放」、动态封面取色、进度条、上一首/下一首、随机、列表循环/单曲循环、队列抽屉、收藏与最近播放（localStorage，仅当前设备）。
- **首页编辑精选**：从真实曲库挑选专辑，展示曲目、最近入云、随机漫游、常听艺术家与曲库规模。
- **探索与搜索**：Subsonic `search3` 实时搜索歌曲/专辑/艺术家；A–Z 全部专辑分页加载；专辑详情抽屉可整张播放。
- **Tailscale 体验层**：顶部实时链路胶囊、「我的」页四段链路图（手机 → Tailscale → Navidrome → 网盘音乐源）、断线引导页与一键重连/唤起 Tailscale。
- **PWA**：manifest、192/512/maskable 图标、Service Worker 离线壳、Media Session 锁屏元数据与控制。
- **响应式**：手机优先；桌面端三栏布局；尊重 `prefers-reduced-motion`。

## 快速开始（开发）

要求：Node.js ≥ 22.20（推荐 Node 24/26）、pnpm、已运行的 Navidrome，以及本机 Tailscale（可选，只影响链路展示）。

```bash
git clone git@github.com:planeHoles/mcloudmusic.git
cd mcloudmusic
pnpm install
pnpm dev            # Vite :5173 + API :4580
# 或
pnpm build && pnpm start   # 生产构建，http://127.0.0.1:4580
pnpm test           # 9 个单元测试
```

默认从 `~/.quark-webdav/connection.txt` 的 **Navidrome** 段读取用户名/密码，不会读取或使用 WebDAV 段的密码。也可以复制 [.env.example](.env.example) 为 `.env` 或直接设置环境变量。

## 常驻部署（macOS LaunchAgent）

```bash
export PATH="/opt/homebrew/opt/node/bin:$PATH"   # 使用 Node 24/26
pnpm build
./scripts/install-service.sh     # 复制产物到 ~/.mcloudmusic，并加载 LaunchAgent
./scripts/expose-tailnet.sh      # tailscale serve --bg --http=4580 http://127.0.0.1:4580
./scripts/uninstall-service.sh   # 仅移除 LaunchAgent，不动源码和收藏
```

- 默认服务标签：`com.mcloudmusic.service`，可用 `MCLOUD_SERVICE_LABEL` 覆盖。
- 默认部署目录：`~/.mcloudmusic`，可用 `MCLOUD_DEPLOY_DIR` 覆盖。
- `deploy/com.mcloudmusic.plist.template` 中的 Node 路径、部署目录与标签在安装时由脚本生成，不含任何本机用户名。
- 部署目录默认选在用户主目录而不是 `~/Documents`：macOS 的 LaunchAgent 直接访问 Documents 下的脚本可能被 TCC 拦截。日志在 `~/.mcloudmusic/logs/`。

## 架构

```text
手机 Chrome / PWA
   │  HTTP over Tailscale 私网（tailnet only）
   ▼
Tailscale Serve :4580
   │
   ▼
mcloudmusic BFF（Node，127.0.0.1:4580）
   ├── 静态资源 / PWA 壳
   ├── /api/health    → Navidrome ping + Tailscale status + SQLite 曲库计数
   ├── /api/home      → 编辑精选 / 最近入云 / 随机漫游 / 艺术家
   ├── /api/search    → Subsonic search3
   ├── /api/album/:id → 专辑与曲目
   ├── /api/cover/:id → 封面代理（按视口懒加载）
   └── /api/stream/:id→ 音频流代理（保留 Range，不转码）
                              │
                              ▼
                   Navidrome 127.0.0.1:4533
                              │
                              ▼
                  网盘只读挂载（Fuse-T / rclone 等）
```

## 重要边界（请先读）

1. **这不是把 Tailscale VPN 嵌进 App 的版本**。手机仍需打开 Tailscale；本版本把链路状态、断线引导、重连与唤起 Tailscale 做成一体化体验。真正的单 App 内嵌 VPN 需要原生 Android 工程（`libtailscale`/`tsnet` + 鉴权密钥 + 本地代理，或 fork `tailscale-android`），详见 [调研报告](docs/RESEARCH.md)。
2. **这是可安装的 PWA，不是 APK/IPA**。它提供浏览器级后台播放与 Media Session 锁屏控制，但 Android Auto、Chromecast、离线下载、系统级后台保活尚未实现。
3. **Tempo 仍是可用的回退客户端**。本项目没有 fork 它的 Java/Kotlin 代码，而是复用同一套 Subsonic 后端；如要 fork Tempo，需遵守 GPL-3.0。
4. **不转码**。当前直接流式传输原始音频（如 FLAC）。如要兼容更多编码或省流量，应安装 ffmpeg 或启用 Navidrome 转码。
5. **不修改你的网盘、Navidrome 曲库或 Tailscale 账号**。部署只新增本地服务、LaunchAgent 与 tailnet Serve 映射。

## Android 原生版：QuarkMedia（夸克网盘直连，v0.12.0）

`android/` 是原生 Android 工程（Kotlin + Compose + Media3），当前只支持夸克网盘：

- **完整登录**：默认「夸克 App 登录」实时生成真实二维码（`uop.quark.cn` token + `su.quark.cn/4_eMHBJ` 内容，ZXing 渲染），支持夸克 App 一键确认跳转、2 秒轮询换票、刷新二维码、保存到相册；「短信登录」使用桌面 UA WebView（响应式视口、intent 内嵌改写、Cookie 自动探测）；「Cookie」粘贴校验。三种方式最终都写入 Keystore AES-256-GCM 加密的 Cookie 存储。
- **夸克直连**：目录完整分页 + 筛选（真实 `/music` 下 746 个歌手目录）；递归扫描写入本地 JSON 索引（元数据，不含 Cookie/直链）；专辑目录内 `cover.jpg` 与同名 `.lrc` 直接作为封面和同步歌词，缺失 `.lrc` 回退 LRCLIB；Media3 自定义 DataSource 按请求注入 Cookie/Referer/UA，401/403/412 刷新直链重试，并处理夸克 `__puus` Cookie 轮换。
- **Tailscale 已删除**：`android/tailnet` Go 模块、`tailnet.aar`、Auth Key 设置与私有曲库界面全部移除；APK 无 `libgojni.so`、无 VPN 权限，不再需要 Mac mini / Navidrome / BFF。
- **Apple Music 风格界面**：资料库大标题、灰色搜索框、内容优先大封面、无衬线排版、玫红强调色、沉浸深色正在播放、白色玻璃控制 dock/按钮/滑杆、悬浮玻璃迷你播放器；支持暮色/纯白晨光/海雾三套主题（右上角「…」菜单切换）。
- **视频页签（v0.9.0）**：底部悬浮玻璃页签「音乐 / 视频」。视频独立选择夸克文件夹并建立索引；支持真实网盘 MP4 播放、字幕（自动匹配同目录 srt/vtt/ass/ssa，也可选择本地字幕）、0.5×–2× 倍速、横竖屏切换、进度拖动与“下一个视频”。白色主题下视频库/播放页保持白色，仅视频画面区域为黑色。
- **歌词字体与白色一致性（v0.9.0，v0.11.0 字体调整）**：v0.9.0 曾改用内置 LXGW WenKai Lite（霞鹜文楷）；v0.11.0 为精简体积移除内置字体，歌词与字幕改用 Android 系统默认字体。「正在播放」不再强制黑色，白色主题下为白色柔光模糊封面 + 深色文字 + 白瓷玻璃控制栏，暮色/海雾保持深色沉浸式风格。
- **视频播放优化（v0.9.1）**：夸克 CDN 会对无限定终点的开放式 Range 请求限速到约 0.1 MB/s；播放器现改为定长 20 MiB 分片取流并设置更大缓冲（30–120 秒、128 MB），1080p 渤海小吏视频可连续流畅播放，拖动后重新定位也正常。该优化同时作用于夸克音乐流。
- **多文件夹与独立页签（v0.10.0）**：移除音乐库顶部固定的推荐专辑大封面。音乐、视频各自显示已添加的文件夹列表，支持添加多个文件夹、点击进入该文件夹的专辑/歌曲或视频内容、单独重新同步或从列表移除（不删除网盘文件）。两个页签互不依赖，空状态下也能直接切换并添加视频，不再强制先添加音乐；旧单文件夹配置自动迁移，每个文件夹使用独立缓存索引。
- **视频列表封面帧（v0.10.1）**：视频卡片不再只显示黑色占位；没有目录封面图时，自动通过夸克视频预览接口获取 640×360 服务端海报帧（WebP/PNG），只对可见卡片按需请求并缓存到本机 `filesDir/quark-video-posters/`，下次打开直接复用。目录内已有 `cover.*` 时仍优先使用目录封面。
- **返回层级与菜单精简（v0.10.2）**：修复从播放界面退出后直接掉回顶层文件夹列表的问题。音乐与视频的导航状态提升到应用根节点，关闭「正在播放」后回到原来的专辑或文件夹详情；系统返回键按「专辑 → 文件夹详情 → 文件夹列表」逐级返回。三点菜单移除「海雾外观」与列表页重复的「添加音乐/视频文件夹」入口，只保留外观（暮色/晨光）、重新登录、退出登录。
- **暮色图标与视频按住 2×（v0.10.3）**：应用图标替换为自研的「圆角律动 · 暮色」自适应图标（炭黑暖底 + 琥珀暖光 + 暖白到琥珀渐变的圆角声柱，含 monochrome 层与应用内品牌标记）。视频播放页新增按住加速手势：手指按在视频画面上进入 2× 快进，顶部显示「2× 快进中 · 松开恢复 1×」，松开后恢复原倍速。
- **应用更名 QuarkMedia（v0.10.4）**：桌面显示名、应用内品牌字标、登录提示文案与二维码保存目录改为 QuarkMedia（相册目录 `Pictures/QuarkMedia`）。包名 `com.mcloudmusic.app`、SharedPreferences 名称与 Keystore 别名保持不变，已有安装可直接覆盖升级并保留登录态与文件夹配置。
- **体积精简与性能（v0.11.0）**：开启 R8 混淆、资源压缩并移除 13.8 MB 内置字体（歌词/字幕改用 Android 系统默认字体）；Release APK 从 32.2 MB 降至 **3.2 MB**（3,324,685 字节，约 -90%）。模拟器冷启动 `am start -W` 中位数从 657 ms 降至 259 ms（约 2.5 倍）；覆盖升级保留登录与文件夹配置，音乐播放、系统字体歌词页、视频播放与按住 2× 均验证通过。
- **图标留白修正（v0.11.1）**：圆角律动改为 7 根更粗的暖白→琥珀上下渐变色声柱，声波总宽从约 82% 收到 60%，左右各留 205 px（1024 画布）安全边距，整体居中；图标仍为暮色炭黑暖底 + 琥珀柔光，APK 约 3.26 MB。
- **DTS / AC3 无声修复（v0.12.0）**：《沉默的羔羊》4K MKV 有 7 条音轨（2 条 DTS-HD MA 5.1 + 4 条 Dolby Digital AC3 + 评论轨）；手机没有 DTS/AC3 硬解时 ExoPlayer 会跳过音轨只剩画面。接入 Media3 FFmpeg 音频解码扩展（DTS/DTS-HD、AC3/EAC3、TrueHD/MLP、AAC、FLAC、MP3 软解），平台解码器仍优先，FFmpeg 仅作兜底；Release APK 约 9.17 MB，仍低于 10 MB。
- **已验证（v0.8.0–v0.12.0 模拟器）**：全新安装后真实二维码生成（解码内容为 `su.quark.cn/4_eMHBJ?client_id=532&ssb=weblogin&token=...`）、等待轮询无错误、短信 WebView 真实登录页正常渲染、Cookie 表单正常、二维码保存到相册成功；调试注入有效登录态后自动进入文件夹选择器 → 选择 `/music` → 扫描 1835 首歌曲 → 进入「资料库」。v0.9.0 实测真实夸克 `/reddit` 视频 7.2MB MP4 播放成功，选择本地 `demo.srt` 后字幕叠加渲染、1.5× 倍速与横屏 2400×1080 切换均通过；白色主题正在播放页浅色玻璃 + 霞鹜文楷歌词正常。v0.9.1 实测渤海小吏 1080p 视频（2.27 Mbps 与 3.09 Mbps）从 0:00 连续播放到 0:57 / 0:42 无缓冲，拖动到 55:27 后继续平稳推进。v0.10.0 验证旧配置自动迁移、音乐列表同时显示 `music`（1835 首）和 `A-Lin`（5 首）且点进无固定大封面，视频列表同时显示 `渤海小吏`（16 个）和 `reddit`（1 个）；全新安装后不添加音乐、直接在视频页签添加 `reddit` 成功并正常播放。v0.10.1 实测 `渤海小吏` 视频列表显示 16 个不同视频画面封面帧，滚动后全部 16 张海报缓存到本机，无错误。v0.10.2 验证从 `A-Lin` 文件夹点歌进入「正在播放」后返回仍是 `A-Lin` 文件夹详情，再次返回才回文件夹列表；从专辑进入播放后返回依次为专辑详情 → `A-Lin` 文件夹详情 → 文件夹列表；三点菜单只剩暮色/晨光外观、重新登录、退出登录。v0.10.3 验证新暮色图标在应用抽屉正常显示；reddit 视频按住画面出现「2× 快进中 / 松开恢复 1×」提示，进度从约 0:03 加速到 0:17，松开后提示消失、恢复 1× 并播放到 0:25/0:26，无错误。v0.10.4 验证覆盖安装成功，应用抽屉名称与 `aapt2` 均显示 `QuarkMedia`，新暮色图标正常、原登录与文件夹配置保留。v0.11.0 验证 Release 覆盖安装成功、登录与文件夹保留；冷启动 3 次为 259/206/357 ms，中位数 259 ms（v0.10.4 debug 基线 687/657/650 ms，中位数 657 ms，约 2.5 倍）；真实夸克音乐《千寻》播放成功（MediaSession PLAYING，10.7s/缓冲 63s）、系统字体正在播放页正常；reddit 视频播放及按住 2×、松开恢复 1× 正常；无 FATAL/ClassNotFoundException/PlaybackException。v0.11.1 验证覆盖安装成功，应用抽屉中的 QuarkMedia 图标更新为 7 根居中声柱、两侧留白明显、无贴边；应用名称、登录与文件夹数据保持。v0.12.0 验证 FFmpeg 原生库正常加载（Lavc60.3.100），DTS、DTS-HD、AC3、EAC3、TrueHD、AAC、FLAC、MP3 均返回 FORMAT_HANDLED；PlaybackService/MediaController 仪器回归测试通过。Android JVM 单测 30/30 通过；Release APK 约 9.17 MB（9,168,926 字节）。
- **仍需真机完成**：实际用手机夸克 App 扫码并确认（需要用户手机）、真实手机号短信验证码登录、已安装夸克 App 时的一键跳转确认；夸克接口为非官方接口，存在失效与风控风险。

构建、登录实现与验证细节见 [Android 原生工程说明](android/README.md)。

## 文档

- [调研报告：pstack、Tempo、Tailscale 集成与架构取舍](docs/RESEARCH.md)
- [设计方案：暮色唱片室视觉系统、信息架构与交互](docs/DESIGN.md)
- [开发环境、部署、API 与验证记录](docs/DEVELOPMENT.md)
- [会话交接文档（供 DSH Go 蜂群/手机端 Agent 接手）](docs/SESSION_HANDOFF.md)

## 目录

```text
mcloudmusic/
├── src/                 React 19 + TypeScript 客户端
│   ├── components/      首页、探索、我的、播放器、专辑抽屉、离线页
│   ├── hooks/           链路检测、封面取色、PWA 安装
│   ├── player/          播放队列与 Media Session
│   └── styles.css       设计系统与响应式样式
├── server/              Node BFF、Subsonic 客户端、配置、单元测试
├── public/              PWA manifest、Service Worker、图标
├── scripts/             图标生成、服务安装/卸载、Tailscale Serve
├── deploy/              LaunchAgent 通用模板
├── android/             原生 Android 工程（内嵌 tsnet + Media3）
└── docs/                调研、设计、开发文档
```

## 致谢与许可

- pstack：Lauren Tan（poteto）的工程工作流；DSH 适配版 `l246804/dsh-pstack`（MIT），内置 pstack `0.15.51`。
- Tempo：`CappielloAntonio/tempo`（GPL-3.0），本项目的调研对象与回退客户端；v0.10.3 起 Android 应用图标与品牌标记均为自研资产，不再包含 Tempo 图标。历史 GPL-3.0 参考文本保留在 [licenses/TEMPO-GPL-3.0.txt](licenses/TEMPO-GPL-3.0.txt)。
- Navidrome、Tailscale：本机基础设施，本项目只做只读集成。
- 本项目自有代码采用 MIT License（未复制 Tempo 代码；Tempo 图标资产已不再包含）。
- 听屿（Tingyu）：`halunhaku/tingyu`（MIT），夸克网盘目录读取、直链解析与网页登录流程的参考实现；归属与完整许可见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
