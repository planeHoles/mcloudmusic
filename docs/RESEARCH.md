# 调研报告：pstack、Tempo、Tailscale 与 mcloudmusic 架构取舍

调研时间：2026-12-31（Asia/Shanghai）
环境：Apple M4 Mac mini，macOS 26.5.2，DSH `0.4.0-rc.2`，Node 26.15.1 / 22.24.0，pnpm 12.31.0

## 1. 结论先行

1. 已通过 `gh` 在 GitHub 定位到 Lauren Tan（poteto，也就是你提到的「x 土豆姐」）的 pstack，并安装面向 DeepSeek Harness 的原生适配插件 `dsh-pstack@0.7.0`；技能目录已实时刷新，本次 UI 验收使用了它带来的 `control-ui` 工作流。
2. 你手机上的 **Tempo** 是 `CappielloAntonio/tempo`：一个 Android 原生、GPL-3.0 的 Subsonic 客户端，不是音乐服务器。服务器是本机已在运行的 **Navidrome 1.16.1**；音乐文件来自 Fuse-T/rclone 挂载的夸克网盘。
3. 「把 Tailscale 和 Tempo 做成一个 App」有两种完全不同的含义：
   - **体验整合**：一个入口完成连网检测、断线重试、唤起 Tailscale、浏览和播放；Tailscale 仍是系统 VPN。本次交付的是这一层，并且做成了可安装 PWA。
   - **真正内嵌 VPN**：把 Tailscale 的用户态网络栈编进 App，不再依赖手机上的 Tailscale App。技术上可行，但需要 Android NDK/Go/JNI 原生工程、Tailscale 鉴权密钥管理、本地代理与后台保活，不是改几行 Tempo 代码能完成的。
4. 建议分三阶段：**PWA MVP（已完成）→ Android 壳/原生播放（下一步）→ 按需做内嵌 Tailscale 的探索版**。不要一开始 fork Tempo 改 UI：它的代码库偏旧、UI 与业务耦合、GPL 传染，改造成本高于做一个新客户端。

## 2. pstack 调研与安装记录

### 2.1 找到的来源

用 `gh api search/repositories` 与 `gh search users` 搜索 `pstack`、`tudoujie` 等关键词后，确认：

| 仓库 | 定位 | 与本次安装的关系 |
| --- | --- | --- |
| `cursor/plugins`（`pstack` 目录） | Lauren Tan（poteto）的官方 pstack：技能、原则、playbooks | 上游来源，未直接安装 |
| `backnotprop/pstack` | 官方 pstack 的独立镜像，约 10k stars | 参考，未安装 |
| `michael-denyer/pstack-claude` | 面向 Claude Code/Codex/Pi 等多 harness 的移植 | 参考，非 DSH 原生 |
| `l246804/dsh-pstack` | 面向 DeepSeek Harness 的移植，带 4 个 pstack 工具、3 个 subagent preset、60 个技能 | **本次安装** |
| `aa2246740/pstack-dsh` | 另一个 DSH 移植，偏旧版 DSH | 未安装 |

DSH 专用版比直接装裸 skills 更合适：它能接入 DSH 的工具、子 agent preset、模型角色配置和手动技能选择器。

### 2.2 版本与兼容性

- 本机 DSH：`0.4.0-rc.2`
- 安装命令：

  ```bash
  PATH="/opt/homebrew/opt/node/bin:$PATH" dsh plugin --profile web add dsh-pstack@0.7.0
  ```

- npm 稳定版：`dsh-pstack@0.7.0`；GitHub 主分支/release 已到 `0.8.0`，但 npm 尚未发布，本次选 npm 稳定版。
- 内置 pstack：`0.15.51`
- 要求：DSH `>=0.4.0-alpha.1`、Node `>=24.22.3`。本机全局默认 `node` 是 Homebrew `node@22`，但 `/opt/homebrew/opt/node/bin/node` 是 26.15.1；安装与构建时显式把 Node 26 放到 PATH 前面。
- 安装写入：`~/.dsh/profiles/web/package.json` 的依赖与 `dsh.profile.bundles`，以及 lockfile。
- 安装后现象：当前会话技能目录立即出现 `control-ui`、`deslop`、`docs-drift`、`domain-modeling`、`setup-pstack`、`writing-for-agents` 等 pstack 技能，说明插件已热加载。无需重启，也未改动 DSH 核心。
- 供应链提示：pnpm 报告 `domexception@4.0.0` 废弃、11 个 peer dependency 警告；这是 pstack 插件对 DSH 0.4.0-rc.1 基线 peer 的版本差，DSH 用自身声明的 `engines.dsh` 范围判断兼容性，安装和运行均成功。

### 2.3 本次如何使用 pstack

- 阅读其 `control-ui` 技能，使用本机已安装的 Playwright（Python 1.58.0，Chromium 1208）搭建临时验收脚本，对移动端 390×844 与桌面端 1440×900 做真实交互与截图。
- 未调用 `/poteto-mode` 完整编排（该技能偏手动触发，当前会话技能目录只暴露了辅助技能）；但本次流程遵循了其「先验证、再交付」的思路：单元测试、真实 API、真实播放、离线恢复、截图验收。

## 3. 本机现有链路勘查

### 3.1 实际在跑的东西

| 层 | 发现 |
| --- | --- |
| 夸克网盘挂载 | `fuse-t:/quark` 挂载在 `~/.quark-webdav/mnt`；`run.sh` 启动 `quarkdrive-webdav`，监听 127.0.0.1:8080；`music` 目录约 84 个一级文件/目录条目 |
| Navidrome | `~/.quark-webdav/tools/navidrome-bin/navidrome -c ~/.quark-webdav/navidrome/navidrome.toml`，监听 `127.0.0.1:4533` |
| Navidrome 配置 | `MusicFolder=~/.quark-webdav/mnt/music`，数据目录 `~/.quark-webdav/navidrome/data`，无转码器配置 |
| Tailscale | 用户态 `tailscaled --tun=userspace-networking --socket=~/.quark-webdav/tailscale/tailscaled.sock`；`BackendState=Running`，`Self.Online=true`，版本 `1.106.7-td2641f8fb` |
| Tailscale Serve | 原有 `:4533 → Navidrome`、`:8080 → WebDAV`；本次新增 `:4580 → mcloudmusic`，全部 tailnet only |
| 曲库规模 | 以本机 `/api/health` 实时统计为准，不在仓库记录个人曲库明细 |
| 启动方式 | 用户级 LaunchAgent（Navidrome、网盘挂载、Tailscale 等） |

### 3.2 关键发现

- `connection.txt` 里同时有 Navidrome 与 WebDAV 两组凭据。mcloudmusic 的解析器只读取 **Navidrome 段**，并有单元测试保证不会把 WebDAV 密码带进来。
- 本机访问 MagicDNS 域名 `<mac-mini>.<tailnet>.ts.net:4533` 可能返回 502/无法解析，原因是 userspace Tailscale 在本机不做系统 DNS/回环；手机通过 Tailscale 访问是正常的。因此 mcloudmusic 服务端只访问 `127.0.0.1:4533`，由手机访问 tailnet 的 `:4580`。
- `getArtists` 返回的艺术家头像中，部分可能是 Navidrome 默认白星占位图；这是源数据，不是前端错误。mcloudmusic 对缺失/失败封面做了 Disc3 占位与 shimmer。
- 实测 `getRandomSongs`、`search3`、`getAlbum`、`getCoverArt`、`stream` 均正常；`stream` 支持 Range（206）。
- 实测 `format=mp3&maxBitRate=320` 返回 Subsonic XML 错误，因为本机没有 `ffmpeg` 转码器；所以 mcloudmusic 不做转码，直接代理原始 FLAC。
- 本机移动工具链：`xcodebuild` 存在但指向 Command Line Tools，没有完整 Xcode、没有 iOS Simulator；没有 Android SDK / adb / emulator / Flutter / Dart。**因此本次选择 PWA，而不是假装已经产出原生 APK/IPA。**

## 4. Tempo 调研

| 项 | 结论 |
| --- | --- |
| 仓库 | `CappielloAntonio/tempo` |
| 最新 release | v3.9.0（2024-12-31） |
| 最近 push | 2025-01-31（调研时约 23 个月前） |
| Stars / forks | 2,281 / 128（调研时） |
| 语言 | Java 为主，Kotlin 辅助；225 个 Java + 97 个 Kotlin 文件 |
| UI 技术 | 传统 Android View + ViewBinding/RecyclerView，非 Jetpack Compose |
| 播放 | AndroidX Media3 / ExoPlayer，MediaLibraryService、前台服务 |
| 功能 | Subsonic 浏览/搜索/流媒体、离线、播放列表、Last.fm scrobble、Android Auto、Chromecast、转码 |
| 协议 | GPL-3.0 |

### 4.1 为什么不直接 fork Tempo 改 UI

1. **GPL-3.0**：分发衍生 App 必须开源，且需保留版权/许可声明；若未来考虑闭源或商业分发会受限。
2. **UI 技术旧**：原 UI 是传统 View/XML 体系，要做「大幅美化」需要重写大量页面；直接改不如用现代组件体系重做。
3. **构建链陈旧**：AGP 8.8、Kotlin 1.8、compileSdk 35、Gradle 8.10.2，需要完整 JDK/Android SDK 与旧依赖兼容调试；本机目前没有这些工具。
4. **业务与 UI 耦合**：Tempo 的 repository/service/viewmodel 与 UI 绑定较深，换皮不如新客户端直接接 Subsonic API 干净。
5. **Tempo 仍然有价值**：它已经实现原生后台播放、离线、Android Auto；在 mcloudmusic 尚未达到原生能力前，保留它作为回退是务实选择。

### 4.2 Tempo 的 UI 为什么显得「丑」

以官方截图（`mockup/feat/1_screenshot.png`）为例：

- 白底 Material 风格，大面积纯白 + 高饱和紫/粉，缺乏音乐氛围；
- 首页「Discovery / Made for you」卡片文字直接压在复杂封面上，对比度不稳；
- 标题、正文、说明层级靠字号硬拉，留白与节奏不均；
- 底部导航与内容同色系，视觉重心散；没有统一的动态取色与沉浸式播放页。

这些是设计系统层面的问题，不是换一张图能解决的。我们的设计方案见 [DESIGN.md](DESIGN.md)。

## 5. 「一个 App」的四种技术路线

| 方案 | 单 App 体验 | 是否内嵌 VPN | 成本 / 风险 | 结论 |
| --- | --- | --- | --- | --- |
| A. Fork Tempo，把 Tailscale Android 代码并进去 | 是 | 是 | 极高：两套大工程、GPL、VPN 权限/账号/密钥、合并冲突、维护成本 | 不推荐作为第一步 |
| B. 新原生 Android（Kotlin/Compose + Media3），用 `libtailscale` 做进程内 tailnet | 是 | 可做到 | 高：需 Android NDK + Go 交叉编译 + JNI/本地代理 + 鉴权密钥安全存储；`libtailscale` 是 C 库，不是现成 Android SDK | 可做探索版/长期目标 |
| C. 新移动客户端（本次 PWA），Tailscale 保持系统 VPN，App 做链路体验 | 接近一体 | 否（外部 VPN） | 低到中：可立即验证 UI/播放；需引导用户开 Tailscale | **本次采用** |
| D. Tailscale Funnel 公网暴露，手机不用连 VPN | 是 | 否 | 安全面扩大：服务直接暴露公网，需要强认证/限流/审计；不符合「私网」心智 | 不建议默认开启 |

### 5.1 方案 C 的边界与补偿

- 手机能打开 mcloudmusic，就说明 Tailscale 路径已通；顶部胶囊与「我的」链路图实时展示 Mac mini Tailscale / Navidrome / 曲库状态。
- 如果打不开，Service Worker 提供离线壳，显示「云端暂时失联」引导页：重新检测 + 打开 Tailscale。
- 在 Android WebView/Capacitor 壳里，可调用原生 `openTailscale()` 直接拉起 `com.tailscale.ipn`；在普通 Android Chrome 里尝试 `intent://`；桌面浏览器打开 Tailscale 下载页。
- 这解决的是「用户不用理解四个组件」的体验问题，**没有**解决「不安装 Tailscale App」的问题；文档和 UI 都不对此夸大。

### 5.2 如果一定要真正内嵌 Tailscale

调研到 `tailscale/libtailscale`（BSD-3-Clause，C 库，368 stars）确实能在进程内启动 userspace Tailscale，API 包含 `TsnetDial`、`TsnetSetAuthKey`、`TsnetSetControlURL`、`TsnetStatusJSON` 等。可行路径：

1. 用 Android NDK 交叉编译 `libtailscale` 为 `arm64-v8a`（以及可选 `armeabi-v7a`）。
2. JNI 封装：App 启动时设置独立 state dir、hostname、auth key，启动 embedded node。
3. 在 App 内起一个仅本机可访问的 HTTP 代理：把请求经 `TsnetDial` 送到 `<mac-mini-tailnet-name>:4533`；播放器/WebView 请求该代理。
4. 鉴权：不要让用户把长期 auth key 写进前端；用 Android Keystore 保存，或走 OAuth/设备授权；最好由 Mac mini 侧或受控后端签发短期 key。
5. 处理电池、网络切换、状态展示、注销/撤销设备、Tailscale ACL。

这条路能把「Tailscale 集成进 App」做实，但工作量和安全责任都显著高于当前 PWA。

### 5.3 本次已落地：`tsnet` + gomobile + 原生 Android

实际实现选择了 `tsnet`（`tailscale.com/tsnet`）而不是直接写 `libtailscale` 的 C/JNI 封装，原因是 tsnet 已经封装了节点状态机、MagicDNS、DERP、WireGuard 与状态持久化，并且可以用 gomobile 直接绑定为 Java API。落地结果：

- `android/tailnet/tailnet.go`：`tsnet.Server` 启动、`tsnet.Dial`、`127.0.0.1` 回环代理、状态 JSON；`android.go` 在 Android/Linux 下引入 `tailscale.com/feature/androidbin`，解决 Android 拒绝 `net.Interfaces()` 的 `netlinkrib: permission denied`。
- 通过 `gomobile bind -target=android/arm64 -androidapi 26` 生成 14 MB AAR，包含 `libgojni.so`；APK 不声明 `BIND_VPN_SERVICE`，不实现 `VpnService`。
- Kotlin 侧 `EncryptedSecretStore` 使用 Android Keystore AES-256-GCM 保存 Auth Key 与目标地址；模拟器实测 SharedPreferences 只有 IV+密文，重启后可解密重试。
- 模拟器实测内嵌 tsnet 启动并到达控制面；故意使用无效测试 key 时返回 `invalid key: unable to validate API key`，App 显示错误且进程存活。另修复了 Android 上 Tailscale `logpolicy` 找不到可写日志目录的 panic（设置 `TS_LOGS_DIR`/`TMPDIR`/`XDG_*` 到 App 私有目录）。
- 尚未完成：用有效 Auth Key 完成 `tsnet.Up()` 并从设备实际访问 Mac mini；真实设备上的后台播放/锁屏通知与不同 ROM 保活表现。原生 Android 详细说明见 [`android/README.md`](../android/README.md)。

## 6. 最终架构决策

### 6.1 客户端：React 19 + Vite 8 + TypeScript 7 的移动优先 PWA

- 一套代码覆盖手机浏览器、桌面浏览器、PWA 安装；
- 开发迭代快，方便先验证 UI 与交互；
- 后续可用 Capacitor 包一层 Android WebView，补原生媒体服务；或把 UI 设计系统移植到 Compose。

### 6.2 服务端：Node BFF 代理，浏览器不碰凭据

- `Navidrome` 密码只存在服务端内存与 `connection.txt`；
- 前端调用 `/api/*`，服务端生成 Subsonic `t/s` 令牌；
- 封面/音频流同源代理，避免 CORS 与混合内容；
- `/api/stream/:id` 透传 Range，支持拖动和渐进播放；
- 静态资源由同一个 Node 进程提供，生产只暴露一个端口。

### 6.3 部署：LaunchAgent + Tailscale Serve

- 生产入口 `~/.mcloudmusic/dist-server/index.mjs`，由 `com.mcloudmusic.service` 常驻；
- 监听 `127.0.0.1:4580`，只通过 Tailscale Serve 发布给 tailnet；
- 为什么不直接 0.0.0.0：避免局域网/公网绕过 Tailscale；
- 为什么部署到 `~/.mcloudmusic`：macOS TCC 阻止 LaunchAgent 访问 `~/Documents` 下的脚本与日志（实测：进程 running 但无日志、无监听；迁移后立即正常）。

## 7. 风险、限制与后续

| 风险/限制 | 影响 | 应对 |
| --- | --- | --- |
| 手机仍要开 Tailscale | 与「真正一个 App」有差距 | 文档明确；下一步做原生壳/内嵌探索 |
| PWA 后台播放依赖浏览器 | 锁屏/长时间后台可能被系统挂起 | 已用 Media Session；原生阶段用 Media3 前台服务 |
| 原始 FLAC 不转码 | 首播缓冲、流量较大（33MB/首） | 安装 ffmpeg 或配置 Navidrome 转码；服务端加转码参数 |
| 夸克挂载慢或掉线 | 封面/音频超时 | 服务端超时与占位；后续做重试/缓存/健康告警 |
| Navidrome 数据有重复曲目 | 队列/专辑出现同名重复 | 源数据问题；后续可在展示层按指纹去重，不改库 |
| 无离线下载/Android Auto/Chromecast | 不如 Tempo 原生完整 | 保留 Tempo 回退；原生阶段再补 |
| 未在真机手机验证 | 仅本机 + Tailscale Serve 配置验证 | 用户用手机打开 tailnet 地址确认；有问题可查 `~/.mcloudmusic/logs` |

## 8. 参考

- pstack 官方：<https://github.com/cursor/plugins/tree/main/pstack>
- pstack 独立镜像：<https://github.com/backnotprop/pstack>
- DSH 适配版：<https://github.com/l246804/dsh-pstack>
- Tempo：<https://github.com/CappielloAntonio/tempo>
- libtailscale：<https://github.com/tailscale/libtailscale>
- tailscale-android：<https://github.com/tailscale/tailscale-android>
- Navidrome Subsonic API：Navidrome 1.16.1 本机实测
