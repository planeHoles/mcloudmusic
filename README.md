# mcloudmusic · 你的私人云端唱片室

> 把 Mac mini 上挂载的网盘曲库，经由 Tailscale 私网，变成一台手机里愿意反复打开的唱片室。

`mcloudmusic` 是一个移动优先、可安装为 PWA 的音乐客户端：真实读取本机 Navidrome（Subsonic API）的曲库，支持流式播放、搜索、专辑详情、队列、收藏与最近播放；界面采用深墨底色、编辑式衬线标题、随封面动态取色的「暮色唱片室」视觉语言。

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

## Android 原生版：真正内嵌 Tailscale

`android/` 目录是新的原生 Android 工程（Kotlin + Compose + Media3），与 PWA 共用 Mac mini BFF：

- **内嵌 Tailscale**：Go `tsnet` 用户态节点编译为 `libgojni.so` 跑在 App 进程内，不需要手机安装/打开 Tailscale App，也不申请 `VpnService` 或系统 VPN 权限。
- **本机回环代理**：Go 侧监听 `127.0.0.1:<随机端口>`，通过 `tsnet.Dial` + MagicDNS 访问 Mac mini 的 `:4580`；Android 侧所有 HTTP/封面/音频请求只访问这个回环地址。
- **Auth Key 管理**：Auth Key 与目标地址由 Android Keystore 的 AES-256-GCM 密钥加密保存，不写日志、不进 Intent；清除密钥会删除 Keystore 密钥、配置与 tsnet 节点状态。
- **后台播放**：Media3 `MediaSessionService` + ExoPlayer 前台服务，Activity 退到后台后继续播放，提供通知/锁屏控制。
- **已验证**：Go 单测、Android JVM 单测、AAR 构建、Debug APK 构建与 APK 审计（arm64-v8a、无 VPN 权限、v2 调试签名）；Android 16 arm64 模拟器实测启动、Keystore 密文存储与内嵌 tsnet 启动（故意无效的测试 key 被控制面正确拒绝并显示错误）。v0.2.1 修复回环明文策略与重试；v0.2.2 修复 Tailscale Serve 的 Host/404；v0.2.3 增加播放器连接与播放错误诊断；v0.3.0 增加专辑选择/专辑详情/正在播放与同步歌词显示，模拟器真实 BFF 下验证通过；真实有效 Auth Key 的端到端播放与后台保活待真机复验。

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
- Tempo：`CappielloAntonio/tempo`（GPL-3.0），本项目的调研对象与回退客户端。
- Navidrome、Tailscale：本机基础设施，本项目只做只读集成。
- 本项目自有代码采用 MIT License（Tempo 代码未复制进本项目）。
