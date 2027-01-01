# mcloudmusic · 你的私人云端唱片室

> 把 Mac mini 上挂载的网盘曲库，经由 Tailscale 私网，变成一台手机里愿意反复打开的唱片室。

`mcloudmusic` 是一个移动优先、可安装为 PWA 的音乐客户端：真实读取本机 Navidrome（Subsonic API）的曲库，支持流式播放、搜索、专辑详情、队列、收藏与最近播放；界面采用深墨底色、编辑式衬线标题、随封面动态取色的「暮色唱片室」视觉语言。

Android 原生版同时提供两种曲库来源：**内嵌 Tailscale 访问 Mac mini 上的私有 Navidrome**，以及 **夸克网盘直连**（在 App 内选目录、建立本地索引、直接流式播放网盘音频，不经过 Mac mini）。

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

## Android 原生版：内嵌 Tailscale + 夸克网盘直连

`android/` 目录是原生 Android 工程（Kotlin + Compose + Media3），与 PWA 共用 Mac mini BFF；v0.4.0 起新增独立的夸克直连来源：

- **内嵌 Tailscale**：Go `tsnet` 用户态节点编译为 `libgojni.so` 跑在 App 进程内，不需要手机安装/打开 Tailscale App，也不申请 `VpnService` 或系统 VPN 权限。
- **本机回环代理**：Go 侧监听 `127.0.0.1:<随机端口>`，通过 `tsnet.Dial` + MagicDNS 访问 Mac mini 的 `:4580`；Android 侧所有 HTTP/封面/音频请求只访问这个回环地址。
- **夸克网盘直连（v0.4.0）**：支持网页登录 / 粘贴 Cookie（Keystore AES-256-GCM 加密保存）；文件夹选择器完整分页并支持筛选，真实 `/music` 目录下 700+ 个歌手文件夹正常显示；递归扫描后写入本地 JSON 索引，重开 App 秒进曲库并在后台增量刷新；专辑目录自带的 `cover.jpg` 和同名 `.lrc` 直接作为封面与同步歌词，缺失歌词时回退 LRCLIB；播放走 Media3 自定义 DataSource，按请求注入 Cookie/Referer/UA，遇到 401/403/412 自动刷新直链，并合并夸克轮换的 `__puus` Cookie。
- **双来源随时切换**：顶部品牌区的来源标签进入「曲库来源」页；切换来源不会清空另一边的登录、索引与缓存，也不会打断正在播放的队列。
- **视觉更新（v0.4.0 / v0.4.1）**：应用图标与 App 内品牌标记改为 Tempo 的官方波形图标（珊瑚粉圆底 + 黑色均衡器条）；「正在播放」改为歌词优先布局——封面放大模糊为背景，叠加深墨渐变压暗保证可读性，当前歌词高亮并自动居中滚动，底部使用半透明毛玻璃控制栏。
- **Liquid Glass 界面（v0.5.0）**：接入 Kyant0/AndroidLiquidGlass（`io.github.kyant0:backdrop:1.0.0`，Apache-2.0）。底部迷你播放器变为悬浮液态玻璃胶囊，实时对下方滚动的曲库/专辑内容做背景模糊、折射与高光；「正在播放」底部控制栏、上一首/播放/下一首圆形按钮、进度滑杆轨道与圆形滑块、来源胶囊都使用同一套背部折射效果；文字区域保留足够压暗强度以保证可读性。
- **三套玻璃配色（v0.6.0 / v0.6.1）**：在「曲库来源」页的「玻璃配色」中实时切换——**暮色**（暖琥珀 + 深墨）、**晨光**（纯白背景 + 赤陶橙 + 白瓷玻璃，v0.6.1 按用户要求从暖纸色改为 #FFFFFF 纯白）、**海雾**（深海蓝绿 + 青色玻璃）。页面背景只用纯色或克制的轻微渐变，不再把 App 图标作为背景水印；曲库 Hero 卡右上角的装饰图标已移除，只保留干净的纯色/渐变与文字层级。
- **Apple Music 式信息架构与排版（v0.7.0）**：晨光主题改为纯白 + 黑色/中性灰 + 苹果式玫红强调色（`#FA2B56`），标题与正文全部改用无衬线字体；夸克曲库改为大标题「资料库」+ 右上角圆形刷新/更多按钮，管理项收进菜单；搜索改为 iOS 风格浅灰填充搜索框；首页改为内容优先的大尺寸专辑封面 + 标题/艺人 + 圆形播放按钮，下方横向专辑架与干净歌曲行；专辑页改为居中大封面、粗体无衬线标题、玫红艺人名与简洁曲目列表；正在播放页在所有主题下都保持沉浸深色模糊封面背景、白色无衬线大号歌词、白色玻璃控制圆钮与白色进度条，更接近 Apple Music 的构图与层级。
- **Auth Key 管理**：Auth Key 与目标地址由 Android Keystore 的 AES-256-GCM 密钥加密保存，不写日志、不进 Intent；清除 Tailscale 密钥不会删除夸克登录。
- **后台播放**：Media3 `MediaSessionService` + ExoPlayer 前台服务，Activity 退到后台后继续播放，提供通知/锁屏控制。
- **已验证**：Go 单测、Android JVM 单测 17/17、AAR 构建、Debug APK 构建与 APK 审计（arm64-v8a、无 VPN 权限、v2 调试签名）；Android 16 arm64 模拟器实测启动、Keystore 密文存储与内嵌 tsnet 启动（故意无效的测试 key 被控制面正确拒绝并显示错误）。v0.2.1 修复回环明文策略与重试；v0.2.2 修复 Tailscale Serve 的 Host/404；v0.2.3 增加播放器连接与播放错误诊断；v0.3.0 增加专辑选择/专辑详情/正在播放与同步歌词显示；v0.4.0 在模拟器用真实夸克 `/music` 目录完成全量扫描（2289 个目录、1835 首歌曲、1433 张专辑），真实 FLAC 直连播放 `PLAYING`、同名 `.lrc` 加载并高亮、封面来自网盘 `cover.jpg`；v0.4.1 将应用图标与 App 内品牌标记替换为 Tempo 官方波形图标；v0.5.0 接入 AndroidLiquidGlass，悬浮玻璃迷你播放器、控制 dock、圆形按钮与滑杆在真实播放与歌词页回归通过；v0.6.0 增加暮色/晨光/海雾三套玻璃配色，并在曲库来源页实测实时切换、亮色与海雾下真实夸克 FLAC 播放与同步歌词正常，Hero 卡与页面背景已去掉应用图标水印；v0.6.1 将晨光背景改为纯白 #FFFFFF、卡片白色 + 中性灰细边框、玻璃表面改中性白，模拟器真实播放与同步歌词回归通过；v0.7.0 完成 Apple Music 式重设计（大标题资料库、灰底搜索框、内容优先大封面、无衬线排版、玫红强调色、沉浸深色正在播放与白玻璃控制 dock），模拟器真实夸克 FLAC 播放与同步歌词回归通过。真实有效 Tailscale Auth Key 的端到端播放与后台保活仍待真机复验；夸克接口为非官方接口，存在失效/风控风险。

构建、安装、安全设计与限制详见 [Android 原生工程说明](android/README.md)。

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
- Tempo：`CappielloAntonio/tempo`（GPL-3.0），本项目的调研对象、回退客户端以及 Android 应用图标来源；图标资产未修改，完整 GPL-3.0 文本与归属见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 与 [licenses/TEMPO-GPL-3.0.txt](licenses/TEMPO-GPL-3.0.txt)。公开分发时需遵守 GPL-3.0 对图标资产的要求。
- Navidrome、Tailscale：本机基础设施，本项目只做只读集成。
- 本项目自有代码采用 MIT License（未复制 Tempo 代码；Tempo 图标资产仍受 GPL-3.0 约束）。
- 听屿（Tingyu）：`halunhaku/tingyu`（MIT），夸克网盘目录读取、直链解析与网页登录流程的参考实现；归属与完整许可见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
