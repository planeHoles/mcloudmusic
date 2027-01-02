# 开发环境、部署、API 与验证记录

## 1. 本机环境

| 组件 | 版本 / 状态 | 用途 |
| --- | --- | --- |
| macOS | 26.5.2（25F84），Apple M4 arm64 | 开发与运行主机 |
| Node.js | `/opt/homebrew/opt/node/bin/node` = 26.15.1；PATH 默认 `node` = 22.24.0 | 构建、pstack 安装、生产服务 |
| pnpm | 12.31.0 | 依赖管理 |
| DSH | 0.4.0-rc.2 | 当前宿主；pstack 插件已装 |
| dsh-pstack | 0.7.0（pstack 0.15.51） | 已安装到 `web` profile |
| React / Vite / TypeScript | 19.3.1 / 8.4.6 / 7.1.2 | 前端 |
| tsx / esbuild | 4.23.18 / 0.28.2 | 开发运行 / 服务端打包 |
| Playwright | Python 1.58.0 + Chromium 1208 | UI 自动化验收（系统已有，未加入项目依赖） |
| Navidrome | 1.16.1 | 现有音乐服务，`127.0.0.1:4533` |
| Tailscale | 1.106.7-td2641f8fb | 现有私网，自定义 socket |
| ffmpeg | **未安装** | 当前无法转码 |
| Android SDK / Xcode 完整版 | **未安装** | 本次不产出 APK/IPA |

> 项目脚本通过 `PATH="/opt/homebrew/opt/node/bin:$PATH"` 使用 Node 26；`node@22` 仍留给 DSH 宿主。服务端打包目标为 Node 22，因此生产运行不依赖 tsx。

## 2. 本地开发

```bash
cd mcloudmusic
export PATH="/opt/homebrew/opt/node/bin:$PATH"
pnpm install
pnpm dev
```

- Vite：<http://127.0.0.1:5173>，`/api` 代理到 `127.0.0.1:4580`
- API/生产静态服务：<http://127.0.0.1:4580>
- 若 4580 被常驻服务占用，开发时改 `MCLOUD_PORT=4581` 并同步修改 `vite.config.ts` 的 proxy，或先 `./scripts/uninstall-service.sh`。

常用脚本：

```bash
pnpm check          # tsc --noEmit
pnpm test           # Node test runner，9 个单元测试
pnpm build          # tsc + vite build + esbuild 服务端打包
pnpm start          # node dist-server/index.mjs
pnpm build:server   # 仅重新打包服务端
```

## 3. 配置

### 3.1 默认读取

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| `MCLOUD_HOST` | `127.0.0.1` | 只监听回环，由 Tailscale Serve 对外 |
| `MCLOUD_PORT` | `4580` | 服务端口 |
| `MCLOUD_NAVIDROME_URL` | `http://127.0.0.1:4533` | Navidrome 地址 |
| `MCLOUD_CONFIG_FILE` | `~/.quark-webdav/connection.txt` | 仅解析 `Navidrome` 段的 Username/Password |
| `MCLOUD_NAVIDROME_USER` / `MCLOUD_NAVIDROME_PASSWORD` | 未设置 | 显式环境变量优先于连接文件 |
| `MCLOUD_TAILSCALE_BIN` | `/opt/homebrew/opt/tailscale/bin/tailscale`（存在时） | Tailscale CLI |
| `MCLOUD_TAILSCALE_SOCKET` | `~/.quark-webdav/tailscale/tailscaled.sock`（存在时） | 自定义 userspace daemon socket |
| `MCLOUD_NAVIDROME_DB` | `~/.quark-webdav/navidrome/data/navidrome.db` | 只读统计曲库数量；不存在时返回 `null` |
| `MCLOUD_FEATURED_QUERY` | 空 | 首页「今日精选」选专辑的搜索词；未设置或没有结果时回退到最近入云 |

`.env.example` 仅作示例；当前服务直接用 LaunchAgent 环境变量和默认路径，没有加载 `.env` 文件。

### 3.2 安全

- 凭据只在 Node 进程内使用；前端所有请求走同源 `/api/*`。
- 服务端不打印凭据；错误只返回概要信息。
- 监听 `127.0.0.1`；Tailscale Serve 是 tailnet only，不是 Funnel。
- 封面/流接口校验 ID 字符集，避免路径注入。
- 收藏/最近播放仅存浏览器 localStorage。

## 4. API

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/health` | Navidrome ping、Tailscale 状态、曲库统计；6s 缓存 |
| GET | `/api/home` | 编辑精选 + 最近入云 + 随机曲目 + 艺术家 + 曲风；20s 缓存 |
| GET | `/api/albums?offset=&size=&type=` | 专辑分页；`type` 白名单，默认 `alphabeticalByName`，size 1–60 |
| GET | `/api/search?q=` | `search3`，歌曲 24 / 专辑 16 / 艺术家 16 |
| GET | `/api/album/:id` | 专辑与曲目；60s 缓存 |
| GET/HEAD | `/api/cover/:id?size=` | 封面代理；size 64–1400；缓存 24h |
| GET/HEAD | `/api/stream/:id` | 原始音频流，透传 Range/Content-Range；不转码 |
| POST | `/api/cache/clear` | 清空内存缓存（本地调试用） |

## 5. 生产部署

### 5.1 LaunchAgent

```bash
cd mcloudmusic
export PATH="/opt/homebrew/opt/node/bin:$PATH"
pnpm build
./scripts/install-service.sh
```

脚本行为：

1. 检查 `dist-server/index.mjs` 存在；
2. 复制 `dist/` 与 `dist-server/` 到 `~/.mcloudmusic/`；
3. 读取 `deploy/com.mcloudmusic.plist.template`，按当前用户环境生成 plist 并写入 `~/Library/LaunchAgents/`；
4. `launchctl bootout` 旧实例 → `bootstrap` 新实例 → `enable`；
5. 轮询 `http://127.0.0.1:4580/api/health` 直到通过。

运行时：

- 程序：`<node-bin> ~/.mcloudmusic/dist-server/index.mjs`
- 工作目录：`~/.mcloudmusic`
- 日志：`~/.mcloudmusic/logs/mcloudmusic.out.log` 与 `.err.log`
- `RunAtLoad=true`、`KeepAlive=true`、`ThrottleInterval=5`

**为什么不在 `~/Documents` 下跑**：macOS TCC 可能阻止 launchd 启动的 Node 读取/写入 Documents 下的脚本与日志，表现为进程 `state=running` 但日志为空、端口未监听。部署到 `~/.mcloudmusic` 后正常。`artifacts/` 是本地开发与验收产物目录，已被 `.gitignore` 排除。

更新代码后：`pnpm build && ./scripts/install-service.sh`。卸载：`./scripts/uninstall-service.sh`（不删 `~/.mcloudmusic`、源码和收藏）。

### 5.2 Tailscale Serve

```bash
./scripts/expose-tailnet.sh
```

等价命令：

```bash
/opt/homebrew/opt/tailscale/bin/tailscale \
  --socket="$HOME/.quark-webdav/tailscale/tailscaled.sock" \
  serve --bg --http=4580 http://127.0.0.1:4580
```

当前 Serve 配置（脱敏模板）：

```text
http://<mac-mini>:4533   → Navidrome
http://<mac-mini>:4580   → mcloudmusic
http://<mac-mini>:8080   → WebDAV
```

均标为 `(tailnet only)`。手机连接 Tailscale 后访问 `http://<mac-mini>.<tailnet>.ts.net:4580`。

**本机无法用 MagicDNS 自测**：本机 Tailscale 是 `userspace-networking`，未接管系统 DNS；访问自己的 MagicDNS 域名失败是预期。手机端走 Tailscale 客户端 DNS 可以访问（你原来的 Tempo/Navidrome 也依赖同一路径）。Serve 配置已确认生效，但手机真机访问仍需你确认。

## 6. 验证记录

### 6.1 自动测试

`pnpm test`：9/9 通过。

- `config.test.ts`：只解析 Navidrome 凭据、缺失文件不抛错、环境变量覆盖、非法端口拒绝。
- `normalize.test.ts`：歌曲默认值/数字转换、专辑/艺术家字段、艺术家索引展平、时长格式。

`pnpm build`：TypeScript 无错误，Vite 产物约 281 kB JS（gzip 86.8 kB）+ 47 kB CSS（gzip 9.6 kB），服务端打包 21 kB。

### 6.2 真实 API 冒烟

```text
GET /api/health  → 200；Navidrome 在线；Tailscale Running；曲库计数非零
GET /api/home    → 200；返回精选专辑与曲目、随机曲目、艺术家
GET /api/search?q=<artist> → 200；返回歌曲 / 专辑 / 艺术家分组
GET /api/cover/... → 200 image/jpeg
GET /api/stream/:id（Range 0-2047）→ 206 audio/flac；Content-Range 正常
```

### 6.3 浏览器验收（Playwright，系统已有）

移动端 390×844（DPR 2，触屏）：

- 首页加载并显示编辑精选专辑；
- 点播放精选专辑 → 队列建立，实际曲目开始播放；
- `navigator.mediaSession.playbackState` 从 `playing` 到暂停后的 `paused`；
- 全屏播放器进度连续推进（如 `0:02 → 0:06`），确认不是静态时间；
- 收藏后 `aria-pressed=true`，我的页收藏出现 1 首；
- 队列抽屉显示曲目并可以关闭；
- 探索：加载专辑网格；搜索艺术家返回艺术家/专辑/歌曲分组；打开专辑详情显示曲目；
- 页面无横向溢出；无失败请求；控制台仅 Chromium 对 `theme-color` 的一条无害提示。

桌面端 1440×900：

- 三栏布局（rail/main/player），无横向溢出；标题单行；
- 播放时右侧面板进度推进，无缓冲卡死；
- 导航到探索、我的均正常。

离线恢复：

- 拦截全部 `/api/**` → 显示「云端暂时失联」；
- 解除拦截并点「重新检测」→ 自动回到首页，离线页消失。

验收截图包含个人曲库内容，仅保存在本机 `artifacts/screens/`，已被 `.gitignore` 排除，不进入仓库。

## 7. 排查

### 播放卡在 0:00 / 一直转圈

1. 确认 `curl http://127.0.0.1:4580/api/health` 正常。
2. 确认 Navidrome 可流式播放：`curl -r 0-2047 .../api/stream/:id` 返回 206。
3. 大量封面与音频共用同源连接；封面已改为 IntersectionObserver 懒加载，若仍慢，检查夸克网盘挂载与 Navidrome 日志。
4. 当前曲目是 33 MB 级 FLAC；首播缓冲 1–3 秒属正常。若长期卡住，安装 ffmpeg 或配置转码。

### 服务启动失败

```bash
launchctl print gui/$(id -u)/com.mcloudmusic.service | grep -E 'state =|last exit code|pid ='
tail -50 ~/.mcloudmusic/logs/mcloudmusic.err.log
curl -v http://127.0.0.1:4580/api/health
```

若日志为空且端口未监听，检查是否把脚本放回 Documents 下被 TCC 拦截。

### 封面不显示

- 部分专辑在 Navidrome 有 `coverArt` ID，但实际取图失败；前端会显示 Disc3 占位。
- 艺术家默认白星是 Navidrome 的占位图。
- 若全部封面不显示，检查 `/api/cover/:id` 与夸克挂载。

### 手机打不开 tailnet 地址

1. 手机 Tailscale 已连接且与 Mac mini 同一 tailnet；
2. 手机访问 `http://<mac-mini>.<tailnet>.ts.net:4533` 是否能打开 Navidrome（验证旧链路）；
3. 在 Mac mini 上 `tailscale --socket=... serve status` 确认 4580 映射存在；
4. 本机 `curl http://127.0.0.1:4580/api/health` 正常；
5. 检查 mac 是否休眠（系统设置 → 电池/节能，允许网络访问唤醒）。

## 8. Android 原生工程（已落地）

### 8.1 新增工具链

本次实际安装了：

- Go `1.27.5`（Homebrew）
- OpenJDK `17.0.21.1`（Homebrew `openjdk@17`）
- Android SDK Command-line Tools（`/opt/homebrew/share/android-commandlinetools`）
- Android SDK Platform 35、Build-Tools 35.0.0、Platform-Tools
- Android NDK `30.0.16248370`
- `golang.org/x/mobile/cmd/gomobile`
- Android Emulator + arm64 系统镜像（用于运行时验收）

### 8.2 构建与测试

```bash
cd android
./scripts/build-tailnet-aar.sh
./scripts/build-apk.sh
```

产物：

- `android/app/libs/tailnet.aar`（gitignored）
- `artifacts/android/mcloudmusic-debug.apk`（gitignored）

手动验证记录：

```bash
go test ./...                              # android/tailnet：3 项通过
./gradlew :app:testDebugUnitTest           # Android JVM：17 项通过
./gradlew :app:assembleDebug               # BUILD SUCCESSFUL
```

APK 审计：`com.mcloudmusic.app`，应用名 **QuarkMedia**，versionName 0.19.0，versionCode 32，minSdk 26，targetSdk 35，Release 构建（R8 + shrinkResources，debug keystore 签名便于覆盖升级），无 `libgojni.so`，无 VPN 权限，约 **9.24 MB（9,237,178 字节）**，无内置字体资源；含 Jellyfin Media3 FFmpeg 音频解码扩展（GPL-3.0，`libffmpegJNI.so` 四 ABI）与 song-recognizer 听歌识曲移植代码（GPL-3.0-or-later）；新增 `RECORD_AUDIO` 权限与 `RecognizerActivity`。

### 8.3 模拟器实测

- 安装并启动 APK，Compose UI 正常渲染，无崩溃；通知权限流程正常。
- 输入虚构测试 Auth Key 与目标地址后，SharedPreferences 仅出现密文（`tailnet_auth_key_v1` / `tailnet_target_v1`），无明文；重启 App 后可从 Keystore 解密并自动重试。
- 内嵌 tsnet 启动日志：`tsnet running state path .../files/tailnet/tailscaled.state`、`tsnet starting with hostname "mcloudmusic-android"`。
- 使用无效测试 key，控制面返回 `tailnet up: tsnet.Up: backend: invalid key: unable to validate API key`；App 正常展示错误、进程存活。说明真实启动链路已到控制面鉴权阶段，但**有效 key 的端到端 tailnet 访问仍需真机/真实 key 验证**。
- 实测中修复两个 Android 兼容问题：
  1. Go `net.Interfaces()` 在 Android 被 SELinux 拒绝 → `tailnet/android.go` 引入 `tailscale.com/feature/androidbin`（合成接口回退 + Android DNS/CA）。
  2. Tailscale `logpolicy` 在 Android 找不到可写日志目录导致 panic → `prepareDirs()` 创建并设置 `TS_LOGS_DIR`、`TMPDIR`、`XDG_CACHE_HOME`、`XDG_DATA_HOME` 到 App 私有目录。
- **v0.2.1 真机反馈修复**：真机上内嵌节点成功上线（获得 `100.x` 地址），但 Mac mini 端 `mcloudmusic` 完全没收到请求。排查确认 Android Network Security Config 对 IP 字面量 `127.0.0.1` 的明文放行不可靠，App 到本机回环代理的 HTTP 被系统拦截。已改为 `base-config cleartextTrafficPermitted=true`（代码仍只访问 `127.0.0.1` 代理），并增加 Go 代理拨号 3 次重试、Kotlin 健康检查 3 次重试、`lastDialError` 状态透传和更明确的错误提示。v0.2.1 已在模拟器重新安装启动通过，真实有效 Auth Key 的端到端复验待真机确认。
- **v0.2.2 真机复验修复**：v0.2.1 在真机上已经到达 Mac mini，但返回 `HTTP 404: 404 page not found`。原因是原始 TCP 回环代理转发了 `Host: 127.0.0.1:<本地端口>`，Tailscale Serve 按 MagicDNS 主机名路由，因而返回 Go 默认 404。v0.2.2 将回环代理改为 `httputil.ReverseProxy`，在 `Director` 中把 `Host` 重写为目标地址（`<mac-mini>.<tailnet>.ts.net:4580`），保留流式响应与 Range 透传；Go 单测新增 Host 重写与转发断言。v0.2.2 模拟器安装启动通过，待真机复验。
- **v0.2.3 播放诊断**：曲库已能加载但点播无反应，新增 MediaController 连接失败与 ExoPlayer 播放错误的可见错误卡片（错误码 + 消息），待真机截图定位根因。
- **模拟器播放仪器测试**：`./gradlew :app:connectedDebugAndroidTest` 在 Android 16 arm64 模拟器上 1/1 通过。测试使用真实 `PlaybackService`、`MediaController`、ExoPlayer 播放本机 HTTP WAV（含 Range），断言 `isPlaying=true` 且位置前进；Go 单测同时覆盖反向代理 Range 透传。结论：Media3 播放栈本身正常；仍需用有效 Auth Key 在模拟器/真机验证 tsnet + Mac mini 真实 FLAC 的完整链路。
- **模拟器真实 BFF/FLAC 直连验证（v0.2.4 debug harness）**：`adb reverse tcp:4580 tcp:4580` + `am start ... --ez dev_local_bff true`，真实曲库加载成功；点「播放整张」后 `dumpsys media_session` 为 `PLAYING`，position≈3s、buffered≈53s，logcat 无 ExoPlayer/HTTP 错误。临时 Go live test 对真实 BFF 的 `/api/health`、`/api/home`、`/api/stream`（Range 64KB FLAC）透传通过。该验证不依赖手机与 Auth Key，可作为后续快速回归基线；tsnet 最终一跳仍需真机/有效 key 验证。
- **v0.3.0 专辑与歌词实测**：模拟器真实 BFF 下点击「最近入云」专辑进入详情、点歌播放成功；点迷你播放器进入「正在播放」，BFF `/api/lyrics/:id` 返回 27 行同步歌词，界面显示并高亮当前行；系统返回键回到首页。新增 BFF 单测覆盖结构化/纯文本歌词解析，总计 11/11 通过；Android JVM 单测 5/5 通过。
- **v0.4.0 双来源与夸克直连实测**：见下方 8.5。

### 8.5 v0.4.0：夸克网盘直连、歌词页与图标

**架构**

- 新增第二套曲库来源「夸克网盘直连」，保留原有内嵌 Tailscale / Navidrome 来源；顶部品牌区来源标签进入「曲库来源」页切换，两套来源共用 Media3 播放服务但使用各自的 URI。
- `QuarkClient`（参考 Tingyu MIT 实现适配）：`GET /1/clouddrive/file/sort` 分页、`POST /1/clouddrive/file/download` 解析直链、统一 Cookie/Referer/UA、`Set-Cookie` 合并。实测发现下载响应会轮换 `__puus`，若只用旧 Cookie 访问 CDN 会得到 HTTP 412；现已在每次响应后合并轮换 Cookie，更新内存并回写 AES-256-GCM 加密存储，直链请求使用同一轮换后的 Cookie。
- `QuarkScanner`：广度优先、6 路并发、逐目录分页取全；根据 `file_type` 数字/字符串、`dir`、`format_type=="dir"` 联合判断文件夹，不按文件名字符集过滤。同一专辑目录里的封面图与同名 `.lrc` 直接绑定到音频，写入 `Song.coverFid` / `lyricsFid`。
- 本地索引：`QuarkLibraryController` 把元数据写入 `filesDir/quark-index.json`（不含 Cookie、直链）；启动先读缓存，超过 6 小时或不完整时后台重扫；扫描与缓存加载由 Application 级单例管理，离开页面不中断。
- 播放：`PlayerConnection` 为夸克曲目设置 `quark:///<fid>`；`QuarkPlaybackFactory` 在 ExoPlayer loader 线程懒解析直链，只给该请求加 Cookie/Referer/UA（不污染 Navidrome/BFF 或其他网络请求），遇 401/403/412 清缓存并刷新重试一次。`PlayerConnection` 保留当前队列的 `Song` 映射，供 UI 读取封面/歌词 FID。
- 封面与歌词：`QuarkAssets` 在可见时按需下载 `cover.jpg` / `.lrc` 并按 FID 缓存；`LrcParser` 支持 `[mm:ss]`、`[mm:ss.xx]`、`[mm:ss.xxx]`、一行多时间戳、`[offset]` 与纯文本回退；没有本地 `.lrc` 时调用 LRCLIB 搜索匹配。无封面时使用唱片风格占位图。
- 新「正在播放」布局：封面放大、缩放并高斯模糊为全屏背景，叠加四段深墨竖向渐变与暖色径向光保证对比度；顶部为紧凑封面+标题+来源胶囊；歌词区当前行白色加粗 21sp + 琥珀色短线，非当前行 42% 透明度，随播放自动滚动到居中位置；底部为半透明圆角控制栏 + 自绘圆形滑块和渐隐轨道。无歌词时显示大封面与空状态。
- 图标：v0.4.0 曾使用自绘暖橙唱片；**v0.4.1 已按用户要求替换为 Tempo 官方图标**（珊瑚粉圆底 + 黑色均衡器波形，来自 `CappielloAntonio/tempo` 的 `mipmap-*/ic_launcher*.png` 与 adaptive XML，含 monochrome 层），App 内 `BrandMark` 直接使用 Tempo 官方 `ic_launcher.png`。图标资产未修改；Tempo 为 GPL-3.0，归属与完整许可文本见根目录 `THIRD_PARTY_NOTICES.md` 与 `licenses/TEMPO-GPL-3.0.txt`。
- **v0.5.0 Liquid Glass 界面**：接入 `Kyant0/AndroidLiquidGlass` 的 `io.github.kyant0:backdrop:1.0.0`（Apache-2.0）；升级 Android 工具链为 Kotlin `2.2.21`、Compose UI/foundation `1.9.4`、Material3 `1.4.0`（仍使用 AGP 8.8.0 / Gradle 8.10.2 / compileSdk 35）。新增 `LiquidGlassUi.kt`：
  - `LiquidGlassMiniPlayer`：底部迷你播放器由不透明底栏改为悬浮胶囊（左右各 14dp 边距、`navigationBarsPadding`），`LayerBackdrop` 记录 LazyColumn 内容，`drawBackdrop` 叠加 vibrancy + blur + `lens`（API 33+）+ `Highlight` + `Shadow`；底色 `0xF2121118`（约 94% 墨色）以保证叠加在滚动列表文字上时仍清晰，边缘保留玻璃高光与折射。
  - `NowPlaying`：封面/渐变背景层通过 `glassBackdropSource` 记录；底部控制 dock 使用 `liquidGlassDock`；上一首/播放暂停/下一首为玻璃圆钮（`liquidGlassOrb`，播放键带暖橙表面色）；进度条轨道为 `liquidGlassTrack`，滑块为带色散 `lens` 的玻璃圆钮（中心琥珀点）；顶部来源胶囊为 `liquidGlassPill`。
  - 曲库、专辑详情、夸克曲库与夸克专辑详情均把内容滚动到玻璃迷你播放器后方，并以 108dp 底部内边距保证最后一条内容可滚动到播放器上方。
  - 模拟器实测：真实夸克 FLAC 继续播放（MediaSession `PLAYING`、position≈31s、buffered≈87s），「正在播放」同步歌词高亮、玻璃 dock/按钮/滑杆渲染正常，无 `RenderEffect`/`RuntimeShader`/崩溃；曲库与专辑页的悬浮玻璃播放器可折射下方专辑封面与列表。归属文本见 `THIRD_PARTY_NOTICES.md` 与 `licenses/ANDROID_LIQUID_GLASS-APACHE-2.0.txt`。
- **v0.6.0 多主题与背景收敛**：
  - 新增 `AppThemeMode { DARK(暮色), LIGHT(晨光), OCEAN(海雾) }`，`AppThemeModeState` 为顶层 Compose state；`Ink/InkSurface/InkRaised/Accent/AccentEnd/OnAccent/Warm/Muted/Good/Bad/Hairline/Hero*` 改为 state-backed getter，因此既有 UI 引用自动随主题重组。`MCloudTheme` 在 light/dark `ColorScheme` 之间切换，并用 `SideEffect` 更新系统状态栏/导航栏图标明暗。
  - 「曲库来源 → 玻璃配色」加入三张主题卡片实时切换；`SettingsStore.themeMode` 持久化；debug 版支持 `--es dev_theme light|ocean|dark`。
  - 亮色晨光：`Ink=#F3EDE3`、`InkSurface=#FFFAF3`、`Accent=#B9572F`、`OnAccent=White`、`Warm=#211A15`；海雾：`Ink=#061820`、`InkSurface=#0B2630`、`Accent=#63D8D0`、`OnAccent=#04201F`；暮色保持原暖琥珀 + 深墨。玻璃 dock/迷你播放器/pill/orb/track 的表面色与阴影按主题分别调校（亮色为白瓷玻璃与更轻投影，海雾为深青玻璃）。
  - 按用户反馈，页面与 Hero 背景只用纯色或克制渐变：移除曲库 Hero 卡右上角的 Tempo 图标水印与相关装饰，仅保留 `HeroStart → HeroMid → InkSurface` 的轻微渐变；页面背景仍是纯色 `Ink`。Now Playing 的封面背景沿用前序明确需求，不视为应用图标背景。
  - 模拟器实测：真实夸克 FLAC 在晨光与海雾下均 `PLAYING`，同步歌词与玻璃按钮/滑杆/迷你播放器正常；在「玻璃配色」中点击「海雾」实时切换成功，状态栏/导航栏图标与配色同步变化，无 Shader/RenderEffect/崩溃。
- **v0.6.1 纯白晨光**：按用户「用白色试试」调整 `AppThemeMode.LIGHT`：`Ink=#FFFFFF`、`InkSurface=#FFFFFF`、`InkRaised=#F3F3F3`、`Warm=#121212`、`Muted=#737373`、`Accent` 保持赤陶橙 `#B9572F`；`Hairline` 改为中性黑 10%，`HeroStart=#FFF5EF`、`HeroMid=#FFFAF7`。`LiquidGlassUi` 亮色 dock 表面 `#80FFFFFF`、迷你播放器 `#F2FFFFFF`、pill `#99FFFFFF`。模拟器截图：`v061-white-library.png`、`v061-white-library-miniplayer.png`、`v061-white-miniplayer-album.png`、`v061-white-now-playing.png`；真实夸克 FLAC `PLAYING`、position≈32s、buffered≈87s，同步歌词正常。
- **v0.7.0 Apple Music 式重设计**：用户在纯白版本反馈「还是不太行，达不到苹果那种审美」，因此不再只调底色，而是重构信息架构与排版：
  - 晨光配色：`Ink/InkSurface=#FFFFFF`、`InkRaised=#F2F2F7`、`FieldFill=#F2F2F7`、`Accent=#FA2B56`、`AccentEnd=#FF375F`、`OnAccent=White`、`Warm=#000000`、`Muted=#6E6E73`、`Good=#34C759`、`Bad=#FF3B30`；`Hairline=#3C3C43 @ 12%`；Hero 仅保留极淡暖白渐变。全 UI 的 `FontFamily.Serif` 替换为 `FontFamily.SansSerif`，`SectionTitle` 改为 22sp Bold 无衬线、不再显示英文 overline。
  - 新增 `CleanUi.kt`：`CleanSearchField`（浅灰填充 12dp 圆角、无描边、15sp 占位文字）、`CircleActionButton`（38dp 浅灰圆形图标按钮）、`CleanBackBar`（仅返回箭头 + 居中 17sp 标题，无状态胶囊）。
  - 夸克曲库重写：`QuarkLibraryTopBar` 大标题「资料库」34sp Bold + 副标题「夸克网盘 · 1835 首歌曲」；刷新/更多操作收进圆形按钮，`DropdownMenu` 提供切换来源、更换文件夹、重新登录、退出；原统计 Hero 卡移除。首页内容依次为 `CleanSearchField`、大尺寸 1:1 精选专辑封面（22dp 圆角、柔和投影）+ 22sp Bold 标题 + 15sp 艺人/曲数 + 46dp 玫红圆形播放按钮，随后是「专辑」横向架（150dp 卡片、14sp 标题、12sp 艺人）与「歌曲」列表（48dp 8dp 圆角封面、15sp 标题、13sp 艺人、当前行 8% 粉底/玫红字）。搜索为空显示澄清灰文字。
  - 专辑详情：`CleanBackBar`；230dp 圆角 16dp 居中封面；26sp Bold 标题；17sp 玫红艺人名；13sp 灰色「N 首歌曲 · 夸克网盘」；玫红胶囊「播放」按钮；曲目行 32dp 序号 + 16sp 标题/13sp 艺人 + 11sp FLAC。Navidrome 专辑页与歌曲行同步套用一致的无衬线、颜色与尺寸层级。
  - 正在播放：不再跟随亮色主题，所有主题均为深色沉浸式封面模糊背景（固定深色 scrim）；「正在播放」15sp 白色标题、来源胶囊深色玻璃；封面缩略图 70dp/16dp 圆角；标题 22sp Bold 白色、艺人/专辑 14sp 70% 白；歌词为无衬线白色，当前行 22sp Bold 纯白、无额外琥珀短线，其他行 16sp Medium 40% 白，随播放居中滚动；控制 dock 使用 `forceDark=true` 的 Backdrop 深色玻璃，上一首/下一首为 10% 白玻璃圆钮、播放键为 92% 白玻璃圆钮 + 深色图标，进度条轨道为 14% 白玻璃、已播放段与 20dp 滑块为白色。
  - 悬浮迷你播放器：`LiquidGlassUi.liquidGlassBar` 模糊从 8dp 提高到 18dp，亮色表面 `#FAFFFFFF`（约 98% 白），降低列表文字透出重影；保留圆角高光、阴影、背景折射与玫红圆形播放键。
  - 模拟器实测（晨光/纯白）：真实夸克 FLAC `PLAYING`（position≈31s、buffered≈84s），同步歌词于忠实还原的深色播放页正常显示，专辑页与白玻璃迷你播放器渲染正常，无 Shader/RenderEffect/PlaybackException；截图：`v070-light-library.png`、`v070-light-album.png`、`v070-light-miniplayer-album.png`、`v070-now-playing.png`。
- **v0.8.0 夸克-only 与完整登录**：
  - 用户反馈旧登录页没有二维码、短信登录不好使，要求只保留夸克路径并删除 Tailscale。Android 端现在只剩夸克直连：`MCloudApi.kt`、`tailnet` Go 模块/AAR、Auth Key 设置、私有曲库与来源切换界面全部移除；`MainActivity.kt` 精简为 Quark-only 根状态，`PlayerConnection.play(songs, index)` 不再接收 BFF 地址；`PlaybackService` 只走 QuarkPlaybackFactory；APK 22,752,635 字节，无 `libgojni.so`。
  - `QuarkClient` 新增 QR 登录协议：`startQrLogin()` 调 `getTokenForQrcodeLogin` 获取 token；`pollQrLogin()` 调 `getServiceTicketByQrcodeToken` 处理 waiting/expired/confirmed；`exchangeTicket()` 手动跟随最多 6 跳并逐跳合并 Set-Cookie，访问 `pan.quark.cn/account/info?st=...&lw=scan&fr=pc&platform=pc`、网盘首页与 file/sort 补齐 Cookie，确认 `__pus` 后才返回；QR 内容为 `https://su.quark.cn/4_eMHBJ?token=...&client_id=532&ssb=weblogin&uc_param_str=&uc_biz_str=...`（与 Tingyu 协议一致）。
  - 新登录页（Apple 风格分段控件）：`夸克 App 登录`（ZXing 实时二维码、未安装夸克时提示；已安装时「打开夸克 App 确认登录」；刷新；保存到相册 Pictures/mcloudmusic；2s 轮询；过期/错误状态）、`短信登录`（移植 Tingyu 的完整 WebView：桌面 Electron UA、`uop...custom_login_type=mobile`、响应式视口 JS、intent fallback 改写、清除 Cookie、自动读取多域 Cookie 并校验、手动“我已登录，继续”）、`Cookie`（粘贴校验 + Keystore 保存）。
  - 新增 `QuarkSmsLogin.kt`、`QuarkAppLauncher.kt`；AndroidManifest 增加 `<queries>`（com.quark.clouddrive / com.quark.browser）；build.gradle 增加 ZXing core 3.5.3。
  - 模拟器验证：`pm clear` 后全新启动，真实二维码生成并显示（保存到相册后用 ZXing 解码得到 host `su.quark.cn`、path `/4_eMHBJ`、client_id `532`、ssb `weblogin`、token 32 位）；等待轮询无错误；切到短信登录后 WebView 加载真实夸克短信登录页，手机号/验证码/获取验证码/登录按钮在响应式视口中清晰可见；Cookie 表单正常；点击保存到相册成功写入 `/sdcard/Pictures/mcloudmusic/mcloudmusic_quark_login_*.png`（6178 bytes）。之后用有效登录态（调试 Cookie 注入）验证登录后路径：自动进入文件夹选择器并显示 `music` → 选择 `/music` 扫描 1835 首 → 进入资料库。截图：`v080-login-qr.png`、`v080-login-qr-saved.png`、`v080-login-sms.png`、`v080-login-cookie.png`、`v080-after-login-folders.png`、`v080-library.png`。
  - 不能在模拟器自动完成的部分（已在文档如实标注）：用用户手机夸克 App 实际扫码确认、真实手机号短信验证码发送/登录、已装夸克 App 时的一键跳转（模拟器未装夸克 App）。
  - Android JVM 单测 14/14 通过（`ModelsTest` 2、`QuarkModelsTest` 8、`LrcParserTest` 4）。
- **v0.9.0 视频播放器 / 字幕 / 歌词字体 / 白色一致性**：
  - 白色主题一致性：`NowPlayingScreen` 不再强制深色。晨光主题下改为白色柔光模糊封面背景、深色歌词文字、白瓷玻璃 dock/按钮/滑杆（Accent 粉色播放键与进度），暮色/海雾仍保持深色沉浸式风格。
  - 歌词字体：内置 `res/font/lxgw_wenkai_medium.ttf`（LXGW WenKai Lite v1.530 Medium，SIL OFL 1.1，许可文本 `licenses/LXGW-WENKAI-LITE-OFL.txt`，已写入 `THIRD_PARTY_NOTICES.md`）；歌词当前句 24sp/SemiBold、其余 17sp/Normal。
  - 视频页签：新增 `QuarkVideo.kt`（`VideoItem`、递归扫描 `QuarkVideoScanner`、`filesDir/quark-video-index.json` 缓存、`QuarkVideoController`）、`VideoScreens.kt`（`MainTab.MUSIC/VIDEO`、底部悬浮玻璃双页签、视频目录选择器、视频库双列卡片、独立 ExoPlayer 播放页）与 `VideoSubtitles.kt`（SRT / WebVTT / ASS-SSA 解析与加载）。视频使用独立的 `videoRootFid` 设置，不复用音乐目录索引；播放页支持同目录字幕自动匹配与本地字幕选择、0.5×/0.75×/1×/1.25×/1.5×/2× 倍速、横竖屏切换、进度拖动和下一个视频。字幕由 Compose 叠加层以霞鹜文楷渲染（修复正则 `\{[^}]*\}` 在 Android ICU 的语法异常）。
  - 模拟器实测：真实夸克 `/reddit` 目录 7.2 MB MP4 播放成功、进度推进、无播放/HTTP/解码错误；系统文件选择器选择 `demo.srt` 后竖屏与横屏（2400×1080）均正确叠加字幕，切到 1.5× 后控件显示 1.5× 并继续播放；白色主题正在播放页显示浅色玻璃 + 霞鹜文楷歌词；无崩溃。当前网盘目录没有现成字幕文件，同目录字幕自动匹配已实现但未用真实网盘字幕文件实测。
  - 截图（本机 `artifacts/android/`，不入 Git）：`v090-music-library-tabs.png`、`v090-video-library.png`、`v090-video-player-portrait.png`、`v090-video-subtitle.png`、`v090-video-landscape.png`、`v090-light-now-playing.png`。
  - Android JVM 单测 21/21 通过（新增 `VideoModelsTest` 3 项、`VideoSubtitleTest` 4 项）。APK `mcloudmusic-debug-0.9.0.apk`：32,345,044 字节，SHA-256 `72fe99f54e4e0eabf41394ddd3fe8926fdc9469349094c9dc8997eb98f637362`。
- **v0.9.1 视频卡顿修复（定长 Range 分片 + 大缓冲）**：
  - 用户反馈观看网盘视频容易卡、夸克 App 直接看正常。以《渤海小吏《B站充电专属视频合集》》16 个真实文件定位：大小 0.64–2.17 GB、时长 64–138 分钟、720p/1080p、1.10–3.09 Mbps；`file/download` 直链对开放式 `Range: bytes=N-` 限速约 0.10 MB/s（≈0.8 Mbps），对定长 `Range: bytes=N-M`（20–55 MB）实测 5–10 MB/s。ExoPlayer 对渐进式 MP4 默认发开放式请求，故 1080p 反复缓冲；官方 App 使用自研播放通道，不复用该直链取流方式。
  - 新增 `QuarkRange.kt`（`QuarkRangePlanner`，20 MiB 分窗）；`QuarkPlayback.kt` 的 `QuarkDataSource` 将原始 DataSpec 透明拆成有限 Range 窗口，逐窗顺序读取并拼接，支持任意位置 seek、窗口提前结束后的断点续传、401/403/412 刷新链接一次与 416 正常收尾；音乐流同样受益。
  - `VideoScreens.kt` 为视频 ExoPlayer 配置 `DefaultLoadControl`：最小 30 秒 / 最大 120 秒缓冲、起播 3 秒、重缓冲后 8 秒、目标缓冲 128 MB 且优先按时间而非字节数控制。
  - 模拟器实测（真实夸克网盘）：20250807《香火的秘密》1080p 1.4 GB / 2.27 Mbps 从 0:00 连续播放到 0:57 无停顿（约每 2 秒采样一次），拖到 55:27 后继续平稳推进到 55:54；20251221《改革三部曲终章》1080p 3.09 Mbps 从 0:00 连续播放到 0:42 无停顿；无 FATAL / PlaybackException / HTTP 4xx/5xx。截图：`v091-bohai-1080p-playing.png`、`v091-bohai-seek.png`、`v091-bohai-3mbps.png`。
  - Android JVM 单测 26/26 通过（新增 `QuarkRangeTest` 5 项）。APK `mcloudmusic-debug-0.9.1.apk`：31,863,024 字节，SHA-256 `59761040661986a572f49899a6d5ede51dccd15fcebba82a76d62878ee03fd0b`。
- **v0.10.0 多文件夹列表 / 移除固定推荐封面 / 音乐与视频独立配置**：
  - 根因与调整：音乐库顶部固定的大封面来自 `QuarkLibraryScreen` 的 `QuarkFeaturedCard`（按封面与曲目数自动选中首张专辑，当前曲库恰好是周杰伦《叶惠美》），已彻底移除；详情页直接从专辑架与歌曲列表开始。音乐和视频原先各自只有单一 `rootFid`，`QuarkRoot` 在音乐根为空时直接显示选目录页且没有页签栏，导致必须配置音乐后才能进入视频页签。
  - 多文件夹存储：新增 `LibraryFolders.kt`（`LibraryFolder`、列表 JSON 编解码与去重、SHA-256 缓存键）；`SettingsStore` 增加 `musicFolders` / `videoFolders`，首次读取自动迁移旧单文件夹键；`QuarkLibraryController`、`QuarkVideoController` 状态改为文件夹列表，每个文件夹独立缓存、扫描进度、错误与重试；`QuarkIndexStore` / `QuarkVideoIndexStore` 改为每文件夹独立索引文件（并兼容迁移旧单文件），支持单文件夹移除与重新同步。
  - 界面：新增 `FolderListScreens.kt`，共享文件夹列表页与扫描详情页；两页签在空状态、列表、详情、扫描期间均保留底部玻璃页签栏与迷你播放器；音乐/视频页签各自有「添加音乐文件夹 / 添加视频文件夹」按钮，选择器改为「添加并同步」并禁止重复添加，添加后回到文件夹列表；详情页顶栏带返回按钮 + 文件夹名 + 单独刷新/添加其他文件夹/外观/重新登录/退出菜单；文件夹卡片菜单支持重新同步与从列表移除（仅移除本地列表与索引，弹出确认，不删网盘文件）。
  - 模拟器实测：升级迁移后音乐列表显示 `music`（1835 首 · 1433 张专辑），点进无固定大封面；再添加 `A-Lin` 后列表 2 项，点进只有 5 首；视频列表显示 `渤海小吏`（16 个）并再添加 `reddit`（1 个），分别点进只显示各自内容；重启后列表与缓存保留；全新安装仅注入登录态时两页签均显示独立空状态，不添加音乐即可从视频空状态添加 `reddit` 并进入播放器（进度 0:05，无错误）。
  - 截图：`v010-music-folders.png`、`v010-music-two-folders.png`、`v010-music-folder-detail.png`、`v010-video-folders.png`、`v010-video-two-folders.png`、`v010-fresh-music-empty.png`、`v010-fresh-video-empty.png`、`v010-fresh-video-added.png`。
  - Android JVM 单测 30/30 通过（新增 `LibraryFoldersTest` 4 项）。APK `mcloudmusic-debug-0.10.0.apk`：31,912,180 字节，SHA-256 `c22fd9c926983b61418493d7660c3515ddf8e65fbb123b85a18f884c0454ee68`。
- **v0.10.1 视频列表封面帧**：
  - 用户反馈视频列表卡片显示黑色，期望有封面帧。原实现只在目录内找 `cover.*` 图片，`渤海小吏` 等目录没有封面文件时就用黑渐变 + 视频图标占位。
  - 新增 `QuarkClient.fetchVideoPoster(cookie, fid)`：调用夸克视频预览接口 `file/video/preview`（640×360 WebP/PNG 海报帧），合并 Set-Cookie 并在 401/403/412 时先通过 `resolveLink(force=true)` 刷新一次直链以获得轮转后的 `__puus` 再重试；校验 Content-Type 与大小（≤4 MB）。
  - 新增 `VideoThumbnails`：按视频 id 哈希缓存到 `filesDir/quark-video-posters/<hash>.img`，仅在可见卡片 `LaunchedEffect` 中按需请求，最多 3 个并发；退出登录时清理。
  - `VideoCard`：目录 `coverFid` 优先；否则显示加载好的封面帧（Coil `AsyncImage`）；加载中或失败保留原黑色渐变 + 图标占位。
  - 模拟器实测：`渤海小吏` 列表 16 个视频均显示不同画面帧；首屏可见的 8 张写入缓存，滚动到底后缓存 16 张，无错误。截图：`v0101-video-thumbnails.png`、`v0101-video-thumbnails-more.png`。
  - Android JVM 单测 30/30 通过。APK `mcloudmusic-debug-0.10.1.apk`：31,912,176 字节，SHA-256 `2dc56f5ec1bb9566f76957639d0440ec02362963fd99943816867ac086e6e7d3`。
- **v0.10.2 播放返回层级修复与菜单精简**：
  - 用户反馈从歌曲播放界面退出后直接回到最外层 `music` 目录，希望先回到点进去的歌曲所在文件夹/专辑，再返回才到外层文件夹列表。根因：`QuarkRoot` / `QuarkVideoRoot` 在 `MainActivity` 的 `when` 分支内用局部 `remember` 保存 `selectedFolderFid`、`selectedAlbumId`、`selectedVideoId`；显示 `NowPlayingScreen` 时根 Composable 离开组合，退出后状态重置。新增 `LibraryNavigation.kt` 的 `MusicNavigationState` / `VideoNavigationState`，在 `MCloudRoot` 持有并传入两个根组件；退出登录时调用 `backToFolderList()`。同时给文件夹详情/扫描详情/视频库详情补 `BackHandler`，返回层级为：正在播放 → 专辑详情/文件夹详情 → 文件夹列表；视频播放 → 视频库详情 → 视频文件夹列表。
  - 菜单精简：`AppThemeMenuModes` 仅保留暮色/晨光，三处三点菜单不再显示海雾（旧 `ocean` 配置解析保留兼容）；文件夹列表页菜单去掉重复的「添加音乐/视频文件夹…」，详情页没有 ＋ 按钮因此保留「添加其他音乐/视频文件夹…」。
  - 模拟器实测：`A-Lin` 文件夹点《千寻》→ 迷你播放器 → 正在播放 → 返回后仍是 `A-Lin` 文件夹详情（5 首歌曲），再返回才回列表；进入专辑《千古玦尘 电视剧影视原声带》播放 → 返回依次为专辑详情 → `A-Lin` 文件夹详情 → 文件夹列表；三点菜单仅显示暮色外观、✓ 晨光外观、重新登录夸克…、退出夸克登录。无 FATAL/PlaybackException；单测 30/30。截图：`v0102-back-to-album.png`、`v0102-back-to-folder.png`、`v0102-back-to-list.png`、`v0102-menu-clean.png`。
  - APK `mcloudmusic-debug-0.10.2.apk`：31,912,180 字节，SHA-256 `dfa2af75840886b1d108198004de58bab4a82ded7181ed6dbef4034bcdb30b9a`。
- **v0.10.3 自研暮色图标 + 视频按住 2×**：
  - 用户选定「圆角律动」结构，反馈原配色与默认暮色主题不一致并要求去掉黑色硬线、使用声波与渐变。生成三套暮色配色（琥珀暖光 / 余烬红陶 / 奶油炭黑），落地「琥珀暖光」：炭黑 `#0C0B0F → #1A1213 → #351C16` 渐变 + 琥珀 `#F2A65A` 中心柔光；11 根圆角声柱 `#FFF7EC → #F8D6A3 → #F2A65A`；输出自适应图标 background/foreground/monochrome 五档密度与 legacy ic_launcher，`drawable-nodpi/app_mark.png` 替换 `tempo_icon.png`，`BrandMark` 改为引用 `app_mark`；THIRD_PARTY_NOTICES 更新 Tempo 仅作研究/回退客户端，不再包含其图标资产。
  - 视频按住 2×：`VideoPlayerScreen` 增加 `holdingFast`；竖屏视频区与横屏中部避开控件的区域用 `pointerInput` + `detectTapGestures(onPress=...)`，按下 `holdingFast=true`，`LaunchedEffect(exoPlayer, speed, holdingFast)` 设置 2×，`tryAwaitRelease()` 结束在 `finally` 置回 false，恢复用户之前选择的倍速；按住期间顶部显示 `HoldSpeedHint`「2× 快进中 · 松开恢复 1×」。
  - 模拟器实测（Android 16 暮色主题）：新图标在应用抽屉正常显示（`v0103-launcher.png`）；reddit 视频播放页按住视频，界面显示「2× 快进中 / 松开恢复 1×」，进度约 0:03→0:17；松手后提示消失、控制条保持 1×，播放继续到 0:25/0:26，无错误（`v0103-hold-2x.png`）；单测 30/30。APK `mcloudmusic-debug-0.10.3.apk`：32,191,038 字节，SHA-256 `1022f000c70284c0ed3a2ea8ba5ce19d4c418a8d97401c36e0f775aea605b3ec`。
- **v0.10.4 应用更名 QuarkMedia**：
  - 用户指定应用名 `QuarkMedia`。`strings.xml` 的 `app_name` 改为 `QuarkMedia`；`MCloudTopBar` 品牌字标改为 `Quark`（Warm）+ `Media`（Accent）；登录提示改为「切回 QuarkMedia」；二维码保存文件名与 `MediaStore.RELATIVE_PATH` 改为 `QuarkMedia_quark_login_*.png` / `Pictures/QuarkMedia`。
  - 保持包名 `com.mcloudmusic.app`、偏好名 `mcloud_settings`/`mcloud_secrets`、密钥别名 `mcloudmusic.secret.v1` 与仓库名不变，确保覆盖升级保留登录和用户数据。
  - 模拟器验证：`adb install -r` 升级成功（versionName 0.10.4 / versionCode 20）；应用抽屉中名称显示为 `QuarkMedia`，新暮色图标正常（`v0104-launcher-quarkmedia.png`）；`aapt2 dump badging` 确认 `application-label:'QuarkMedia'`；应用保持未运行、无播放会话。单测 30/30。
  - APK `QuarkMedia-debug-0.10.4.apk`（包名仍为 `com.mcloudmusic.app`）：32,191,038 字节，SHA-256 `d148432771aecbab647fbe775f63c70603c5ee53ab9546670ce8de7b8e673244`。
- **v0.11.0 体积精简与性能验证**：
  - 用户要求把 APK 精简到 10 MB 内、功能不受影响、性能尽量翻倍；随后决定移除大体积内置字体，直接使用系统字体。原 APK 32.2 MB 中：debug DEX 21.22 MB（压缩）、`lxgw_wenkai_medium.ttf` 8.08 MB（13.8 MB 原始）、resources.arsc 0.86 MB、res 其余约 0.3 MB。
  - 构建：`release` 开启 R8（`isMinifyEnabled = true`、`proguard-android-optimize.txt` + `proguard-rules.pro`）与 `isShrinkResources = true`，用 debug keystore 签名；保留包名/存储名以覆盖升级。最终 **3,324,685 字节（~3.2 MB）**：DEX 2.03 MB、resources.arsc 0.49 MB、res 0.45 MB、native libs 合计 ~0.04 MB，无字体资源；`aapt2` 显示 `application-label:'QuarkMedia'`、versionName 0.11.0 / versionCode 21。
  - 字体：`LyricsFontFamily = FontFamily.Default`（系统字体）；删除 `res/font/lxgw_wenkai_medium.ttf` 与 `licenses/LXGW-WENKAI-LITE-OFL.txt`，更新 `THIRD_PARTY_NOTICES.md`（无内置字体）；完整原字体备份仅存本机 `artifacts/fonts/`。曾尝试用 hb-subset 生成 9,635 字常用简繁子集（4.6 MB 原始），但最终按用户决定直接删掉内置字体，APK 不再包含任何字体文件。
  - 性能：同一模拟器 `am start -W` 冷启动，debug v0.10.4 三次 687/657/650 ms（中位数 657 ms）；release v0.11.0 三次 259/206/357 ms（中位数 **259 ms**），约 **2.5 倍**；仅代表该模拟器冷启动指标，不保证所有设备/场景严格 2×。
  - 功能回归（Release 覆盖安装，原数据保留）：音乐文件夹 `A-Lin` 正常、真实夸克《千寻》播放成功（MediaSession PLAYING，position≈10.7s、buffered≈63s）、系统字体 NowPlaying 正常；reddit 视频播放正常，按住画面显示「2× 快进中 / 松开恢复 1×」、松开恢复 1×；无 FATAL / ClassNotFoundException / NoSuchMethodError / PlaybackException；单测 30/30。验证后已 force-stop 应用。截图：`v0110-release-nowplaying.png`、`v0110-release-hold-2x.png`。
  - APK：`artifacts/android/QuarkMedia-release-0.11.0.apk`，SHA-256 `a44eeec0723897f2371c950fdf32425b5dbf9ef8311f6e09720e7fe9351bcd2a`。

- **v0.11.1 圆角律动图标留白修正**：
  - 用户反馈 v0.10.3 图标仍偏丑、最外侧声波离边缘太近。测量：原 11 根声柱总宽 11*46+10*33=836 px（约 82% 画布），远超 Android 自适应图标约 66% 安全区，左右仅约 94 px。
  - 重新生成暮色圆角律动图标：7 根声柱、宽 50 px、间距 44 px，总宽 614 px（约 60%），左右各 205 px；最高 372 px（约 36%）；声柱渐变色改为上下方向 `#FFF9F0 → #F8D3A0 → #F2A65A`（78°）以平衡左右，背景保持 `#0C0B0F → #1A1213 → #351C16` + `#F2A65A` 中心柔光。重新输出五档密度 foreground/background/monochrome、legacy `ic_launcher` 与 `app_mark.png`。备选 9 根内缩版（610 px 宽、约 60%）在 `artifacts/design/refined-9-dusk.png`，对比板 `artifacts/design/icon-refined-board.png`。
  - 构建 Release v0.11.1 / versionCode 22：3,257,729 字节（约 3.26 MB），`aapt2` 确认 package/label；应用抽屉实测显示新 7 柱图标、QuarkMedia 名称正常、无贴边（`v0111-launcher.png`）；应用保持未运行、无播放；单测 30/30。SHA-256 `b814addcc0d10319e71e236d222c4dd2b89055c67449731791fe4f36142ca030`。
- **v0.12.0 DTS / AC3 无声修复**：
  - 用户反馈部分视频只有画面无声音，示例为夸克「来自：分享/沉默的羔羊...5Audio.DTS-HD.MA.5.1.x265」目录内的 54,112,932,982 字节 4K UHD MKV。通过 Quark `file/download` 获取有界 Range 的前 1 MiB，并用 EBML/Matroska 解析器读取 `Tracks`：轨 2 英文 DTS-HD MA 5.1、轨 3 国语 DTS-HD MA 5.1、轨 4 国语 AC3 5.1、轨 5/6 国语 AC3 2.0、轨 7 英文 AC3 2.0 评论；8 条 PGS 字幕。手机无 DTS/AC3 解码器时原实现只有 MediaCodec 音频渲染器，ExoPlayer 无法解码任何音轨 → 无声。
  - 修复：新增 `QuarkRenderersFactory.kt`（继承 `DefaultRenderersFactory`；`super.buildAudioRenderers` 之后追加 `FfmpegAudioRenderer(eventHandler, eventListener, audioSink)`，平台硬解优先、FFmpeg 兜底；`FfmpegLibrary.isAvailable()` 失败可安全退化）；`PlaybackService` 与 `VideoScreens.VideoPlayerScreen` 的 `ExoPlayer.Builder` 都设置该工厂。
  - 依赖：`org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1`（Media3 FFmpeg 扩展，FFmpeg `Lavc60.3.100`，支持 dca/DTS/DTS-HD、ac3、eac3、truehd/mlp、aac、alac、flac、mp3；`libffmpegJNI.so` 四个 ABI 共约 5.9 MB）。新增 `licenses/JELLYFIN-MEDIA3-FFMPEG-GPL-3.0.txt` 与 `THIRD_PARTY_NOTICES.md` 条目（GPL-3.0；公开分发 APK 需遵守 GPL-3.0，个人侧载不受影响）。
  - 验证：新增仪器测试 `FfmpegSupportTest`：模拟器加载 `libffmpegJNI.so` 成功，`FfmpegAudioRenderer.supportsFormat` 对 DTS / DTS-HD / AC3 / EAC3 / TrueHD / AAC / FLAC / MP3 的格式支持均为 `FORMAT_HANDLED`，1/1 通过；原有 `PlaybackServiceTest`（MediaSession + ExoPlayer + 循环 WAV）1/1 通过；JVM 单测 30/30。Release APK 9,168,926 字节（约 9.17 MB），仍低于 10 MB；SHA-256 `949d534e237f2df2542eecb1b41fe318909c17f5e9e752f8f624d63bf78f3992`。应用名 QuarkMedia、图标为 v0.11.1；验证后 force-stop，无播放。54 GB 4K HEVC 原片未在模拟器完整播放（仅解析原文件音轨并验证设备端解码能力）。

- **v0.13.0 听歌识曲（长按图标快捷方式）**：
  - 用户要求增加听歌识曲功能，并通过长按 App 图标调用。实现为 Android 静态 App Shortcut：`res/xml/shortcuts.xml` + MainActivity `android.app.shortcuts` meta-data，target 为 `RecognizerActivity`，图标 `res/drawable/ic_shortcut_recognize.xml`；模拟器长按图标菜单出现「听歌识曲」。
  - `RecognizerActivity` 独立入口，复用 `SettingsStore.themeMode` / `MCloudTheme`（原 private 改 internal）；`SongRecognizerScreen` 完成权限申请/拒绝说明/设置跳转/返回自动检测、最多 10 秒 16 kHz 单声道 PCM 录音（AudioRecord，内存缓冲，不落盘）、实时波形与进度、结果卡（封面/歌名/艺人/专辑）、无匹配与错误重试。
  - 识别实现：移植 `knighthat/song-recognizer`（KnightHat，GPL-3.0-or-later）的 `Signature.kt` 为 `SongSignature.kt`（FFT/峰值/四频段打包/CRC32/Base64；Base64 改 `java.util.Base64`）；`ShazamRecognizer.kt` 用现有 OkHttp + org.json 重写 Ktor 查询/解析，使用系统 locale/timezone，3 秒节流；404 或 200 无 `track` 返回 null。`SongRecognizerTest` 6 项（参考长度/hash、头部、静音、重采样、解析、无匹配）通过，JVM 合计 36/36。
  - 初版把 HTTP 200 的无 `track` 响应当异常抛出导致 UI 显示「识别结果解析失败」；已改为返回 null 并重新构建 Release。隔离 Android 16 AVD（qmtest/emulator-5556）验证：聆听界面正常、录音进度推进、10 秒后向 Shazam 发起请求、静音麦克风得到「没有听清」并保持进程存活，无崩溃；长按菜单/权限弹窗/麦克风授权在模拟器验证。真实歌曲识别成功需真机播放音乐测试（模拟器无有效外部声音）。
  - 许可：新增 `licenses/SONG-RECOGNIZER-GPL-3.0.txt` 与 THIRD_PARTY_NOTICES 条目；原 MIT 自有代码加上 GPL 组件后，公开分发 APK 需按 GPL 合规。README 已加入功能描述、暮色主题截图 `09-recognize.jpg`、限制说明与英文简介。
  - 渐进式「边听边识别」改进（v0.13.1，commit b481ffb）：用户询问是否必须等 10 秒。`SongRecognizerScreen` 重构为 `recordAndRecognize`：录音循环在约 4 s、7 s 检查点调用 `attemptRecognition` 用当前 PCM 前缀生成指纹并请求 Shazam，10 s 录音结束时再做一次完整尝试；任一次命中立即跳出循环并停止/释放 AudioRecord，未命中则继续聆听。UI 在尝试期间把标题切为「正在识别…」，副标题提示「已捕捉到声音，正在比对音频指纹，没命中会继续听」，尝试完恢复「正在聆听…」。仍保留每 3 秒最小请求间隔；最多 3 次请求。静音/无峰值时提前尝试会立即返回，不产生额外网络请求。隔离模拟器验证了聆听进度 23%→58%→96%、最终「没有听清」与进程存活；真实音乐在 4–7 秒命中的端到端耗时需真机音乐测试。
  - 并行任务 ID3 内嵌封面/歌词修复已提交为 d9ca09e，并与听歌识曲一起包含在最终 Release v0.13.1；ID3 部分详见下文。
  - 最终 Release v0.13.1 / versionCode 25（clean worktree 基于 HEAD d9ca09e 构建）：9,204,410 字节，SHA-256 `21d24be7e79f5c2b5a2a7e0e6d25d9660c37b2dbdf821202f63c43681172da46`。




**验证**

- Android JVM 单测 17/17 通过（新增 `QuarkModelsTest` 8 项、`LrcParserTest` 4 项；原 `ModelsTest` 5 项）。
- 真实夸克 `/music` 目录：选择器根目录可见 `music`；进入 `/music` 分页 8 页返回 746 个歌手目录；全量扫描完成：2289 个目录、1835 首歌曲、1433 张专辑、0 个失败目录；1433 张专辑中 1410 张有目录内封面，1835 首中 1831 首有目录内 `.lrc`。
- 模拟器真实播放：`MediaSession` 状态 `PLAYING`，position≈34s，buffered≈87s，无 ExoPlayer/HTTP 错误；「正在播放」加载并高亮真实 `.lrc` 同步歌词；通知栏封面无异常；音乐继续播放时切换来源页不中断。
- 安全：`shared_prefs/mcloud_secrets.xml` 存在 `quark_cookie_v1` 密文项，未出现 Cookie 明文；调试注入参数仅存在于 debug 分支并在保存后从 Intent 移除。
- 截图保存在本机 `artifacts/android/`（已 `.gitignore`，不进入仓库）：`v040-quark-folder-picker.png`、`v040-quark-music-folder.png`、`v040-quark-library.png`、`v040-quark-album.png`、`v040-quark-miniplayer.png`、`v040-now-playing-lyrics.png`、`v040-source-picker.png`、`v040-app-drawer.png` / `v040-icon.png`。

**尚未覆盖**

- 模拟器端到端验收通过 debug 版真实 Cookie 注入完成；WebView 扫码/短信登录与粘贴 Cookie 校验 UI 已编译并进入 APK，但未在模拟器完成真实扫码。真机首次使用仍需用户走网页登录或粘贴 Cookie。
- 夸克接口为消费者非官方接口；Cookie 过期、轮换频率、限流/风控与直链 401/403/412 的长时自动刷新尚未做长时间自动化；当前网络下首扫约 1 分钟，后续启动读缓存秒开。
- 仍无在线封面补全（缺失封面用占位图）；PWA 图标未随本次 Android 图标一起更换（本次只改 Android 启动图标与 App 内品牌标记）。

### 8.6 仍待验证/实现

- 用有效 Auth Key 完成 `tsnet.Up()`，验证从设备访问 Mac mini BFF 的 `/api/health` 与 `/api/stream`。
- 真实音频播放、Media3 前台服务通知、锁屏控制、不同 ROM 的省电/后台保活。
- 夸克直连真机验收：WebView 登录/粘贴 Cookie、真实账号扫码、长时播放续链、不同网络环境下的 Cookie 轮换与风控表现。
- iOS：需要完整 Xcode 与签名/Network Extension 权限；`libtailscale` 有 iOS 构建支持，但 App Store 审核、VPN 权限与后台播放需单独评估。


## v0.13.1 补充：U盘合集 MP3 内嵌封面与歌词

- 用户反馈夸克「来自：分享/U盘车载专用 3068 首 24G」下音乐没有封面与字幕（歌词）。该目录 20 个子目录、3066 首 MP3、20 个专辑组，只有 `005.曾惜 - 讲真的.mp3` 这类文件名，没有 `cover.jpg` 与 `.lrc`。读取真实 MP3 前 1 MiB 的 ID3v2.3：含 `TIT2`/`TPE1`/`TALB` 与约 99.8 KB 的 `APIC` JPEG 封面；旧扫描器不懂 ID3，且把整个文件名当标题、分类目录当歌手/专辑，导致封面没有、LRCLIB 查询失败。
- 新文件：`Id3Tag.kt`（纯 Kotlin ID3v2.3/2.4 解析：TIT2/TPE1/TPE2/TALB/USLT/APIC；encoding 0 非 ASCII 回退 GB18030、UTF-16/UTF-8；`splitArtistAndTitle` 拆分 `NNN.歌手 - 歌名`）、`QuarkEmbeddedAssets.kt`（标签内存缓存、`albumCoverFile` 按 albumKey 共享缓存 `quark-covers/tag-<hash>.img`、`trackCoverModel/albumCoverModel/embeddedCoverModel`）、`MusicTagTest.kt`（6 项）。
- 修改：`QuarkClient.fetchPrefix`（有界 Range 取前缀，512 KiB 起按 ID3 头大小补取至 4 MiB，Cookie 轮转/401/403/412 重试）；`QuarkModels.buildQuarkTracks` 优先使用文件名解析出的歌手/标题；`Branding.kt` 的 `Artwork` 支持 `quark-tag-cover:` 虚拟封面；`PlayerConnection`/`QuarkScreens`/`NowPlayingScreen` 用内嵌 APIC 封面与 ID3 标题/歌手/专辑；`LyricsRepository` 增加 ID3 USLT 与多候选 LRCLIB 查询（标签→扫描元数据→交换→旧标题拆分→仅标题，LRCLIB 单次 8s 超时，网络异常立即停止候选）；`QuarkLibraryController.logout` 清理嵌入缓存。
- 验证：JVM 42/42；debug 和最终 R8 Release 都在模拟器（emulator-5554）真实夸克网盘验证：U盘文件夹 3066 首/20 专辑，专辑卡与歌曲行显示内嵌封面；播放《嘴巴嘟嘟》显示标题/歌手/专辑「嘴巴嘟嘟 / 刘子璇 · 律动车载音乐」、内嵌封面模糊背景、LRCLIB 同步歌词 33 行；无 FATAL/PlaybackException。曾观察到一次 release 标签/歌词加载异常（封面缓存已存在、LRCLIB 慢/超时）；通过增加 8s 单次超时、网络错误停止候选、清除临时诊断日志并重装最终 Release 后复验通过。验证结束 force-stop，无播放。
- 最终 Release v0.13.1 / versionCode 25（含并行合入的听歌识曲功能）：9,204,410 字节（约 9.20 MB），SHA-256 `21d24be7e79f5c2b5a2a7e0e6d25d9660c37b2dbdf821202f63c43681172da46`；截图：`artifacts/android/v013-udisk-folder-detail.png`、`v013-release-udisk-nowplaying.png`。


## v0.14.0 U盘合集封面/歌词覆盖率修复

- 用户反馈 v0.13.1 后「U盘车载专用 3068 首 24G」大部分仍无歌词和封面。重新抽样 20 个子目录各 1 首 MP3：20/20 带 ID3v2.3 APIC 封面（约 100KB），部分 `TIT2/TPE1` 为空帧，需文件名/标签兜底；文件名有 `6 带泪的鱼 - 透明`、`阿涵-过客（Dj-Raycus-2018_Mix）`、`爱--雷婷`、`001_ANU-FLY-飞【不改音响…】`、`Two-Steps-From-Hell-Star-Sky【…】` 等。
- 根因：`QuarkEmbeddedAssets.tags` 没有并发上限，打开合集时多张专辑卡/可见歌曲行同时触发 `file/download` + Range 读取，易触发限流/超时，且失败被写入永久 `failedTags`；旧文件名解析只认空格 `" - "`；歌词只有 LRCLIB，中文曲库覆盖有限且宽松匹配易串歌。
- 修复：`QuarkEmbeddedAssets` 用 `Semaphore(3)`、160KiB 初始前缀、失败退避重试 3 次并去掉永久失败；`Id3Tag.splitArtistAndTitle` 增加无空格单连字符/双连字符、括号外判断和 CJK 前置曲目号清理；`LyricsRepository` 新增网易云搜索/歌词 API 并置于 LRCLIB 之前，清洗 Live/Remix/音质噪声，规范化歌名必须相等且歌手必须匹配（标题-only 只在歌手不可靠时使用），网络/超时快速回退。
- 验证：清空 tag 封面缓存后打开 U盘合集并横扫专辑架，`tag-*.img` 缓存数 6→9→11→14→16→18→20，全部 20 个分类封面成功加载；debug 与最终 Release 播放《一千零一个愿望》显示 ID3 标题/歌手/专辑、内嵌封面与网易云歌词（52 行，source=netease）。注意 `Brian、Higher`、`透明（带泪的鱼）` 等源库无可信匹配，不会显示错误歌词；DJ 混音、纯音乐、有声节目等本无歌词，显示暂无歌词。截图：`artifacts/android/v014-release-netease-nowplaying.png`。
- JVM 单测 44/44；Release v0.14.1 / versionCode 27（含自动隐藏控制层）：9,220,794 字节，SHA-256 `75e6a101d471bbf73e66558a03156582a63628bce423a710a937cf5473875717`。


## v0.14.1 视频控制层自动隐藏

- 用户反馈视频播放时时间轴/其他干扰信息不会随时间隐藏。`VideoPlayerScreen` 新增 `controlsVisible`、`controlsInteraction`、`speedMenuOpen` 状态：
  - 播放中约 3 秒无操作后自动隐藏控制层（横屏隐藏顶部标题栏、渐变遮罩、底部进度/时间/字幕/倍速/横屏控制面板；竖屏隐藏下方标题、字幕卡、进度控制与下一个视频区；字幕保留，横屏字幕底部 padding 在 148dp/32dp 间动画过渡）。
  - 轻点画面重新显示/隐藏；暂停、播放结束、缓冲或错误时保持显示；打开倍速菜单或按住 2× 时不会自动隐藏；任意控制操作重置计时。
  - `holdForDoubleSpeed` 改为可组合 Modifier + `rememberUpdatedState`，`detectTapGestures(onPress)` 内手动判定 <300ms 短按切换控制层，长按仍触发 2× 快进，松开（含取消）恢复原倍速。
- 隔离模拟器（qmtest/emulator-5556，debug）验证：竖屏 3 秒控件可见，再 4 秒后仅剩「视频」返回栏，轻点视频中心控件重现；横屏 1 秒控件可见，3.5 秒后进度/标题/按钮全部隐藏，轻点中心重现；播放结束时控件保持显示；无 FATAL/PlaybackException。截图：`v0132-portrait-controls-hidden.png`、`v0132-landscape-controls.png`、`v0132-landscape-controls-hidden.png`。
- JVM 单测 44/44；Release v0.14.1 / versionCode 27：9,220,794 字节，SHA-256 `75e6a101d471bbf73e66558a03156582a63628bce423a710a937cf5473875717`。

## v0.15.0 MP3 时间轴修复 + 歌曲滑动玻璃删除 + 视频长按水波纹删除

- **MP3 时间轴 0:00 修复**
  - 根因：U 盘合集等 CBR MP3 无 Xing/VBRI 时长头，Media3 需用资源总字节数 ÷ 码率估算时长；v0.9.1 分块 Range 后 `QuarkDataSource.open()` 对开放式请求返回 `C.LENGTH_UNSET`，duration 不可用，UI 显示 `0:00` 且滑块满格。
  - `QuarkRange.kt` 新增 `parseContentRangeTotal()`（解析 `Content-Range: bytes a-b/total`）；`QuarkPlayback.kt` 的 `QuarkDataSource.openChunk()` 在 delegate.open 后读取响应头并记录总长；`open()` 对开放式请求返回 `resourceLength - position`，有界请求仍返回 `remaining`。`QuarkRangeTest` 新增解析测试（JVM 合计 45/45）。
  - 隔离模拟器用同一首真实《难得有情人》MP3 的临时副本经夸克直连播放：Now Playing `0:17 / 3:46` → `0:27 / 3:46`，无 PlaybackException。该分享保存文件在当前网页 Cookie 下 `file/download` 返回 21001（CLI OpenAPI 可下载），故用同文件副本验证；真实合集未改动。
- **永久删除 API**
  - `QuarkClient.deleteFile()` 调用 `POST /1/clouddrive/file/delete?pr=ucpro&fr=pc`，`action_type=2`、`filelist=[fid]`、`exclude_fids=[]`；先 drive-pc 后 cdn；沿用 Cookie 轮转/401/403/429；仅 `status 2xx && code==0` 成功，并清直链缓存。
  - `QuarkLibraryController.deleteTrackFromCloud(folderFid, trackId)` / `QuarkVideoController.deleteVideoFromCloud(folderFid, videoId)` 先删云端，成功后再清本地封面/歌词/视频缩略图缓存与列表项；`removeTrackFromList` / `removeVideoFromList` 私有化，仅作成功后本地簿记。隐藏记录按目录 fid 持久化（`hidden_music_by_folder_v1` / `hidden_video_by_folder_v1`），重启/刷新/重扫仍保持；`removeFolder` 只清本机列表/索引缓存/该目录隐藏记录，**不调用任何云端删除接口**。
- **歌曲：左右滑动清水玻璃删除（`SwipeDeleteUi.kt`）**
  - 歌曲列表与专辑详情中，歌曲行左右滑动均可，覆盖层由屏幕级 `SwipeDeleteOverlayHost` 作为列表 `glassBackdropSource` 的同级兄弟绘制（避免在 backdrop 源子树内递归 `drawBackdrop` 引发 RenderThread SIGSEGV）；滑过约 34% 宽度松手弹单一确认框。
  - `SwipeGlassStyle` 四种可选并可持久化（`SettingsStore.deleteGlassStyle`）：`CLEAR` 清水透镜、`SHIMMER` 流光水波、`FROST` 磨砂雾面、`DROP` 水滴聚焦（默认）。入口：文件夹列表「更多操作 → 歌曲删除动效…」。水滴内图标/文字使用 18dp 水平内边距，保证完整位于水滴内。
- **视频：长按水波纹删除（`HoldDeleteUi.kt`）**
  - 视频库卡片长按约 700ms：Canvas 半透明蓝色水膜 + 径向光斑 + 三圈循环扩散水波，显示「继续按住 / 松手删除」；达到时长后松手才弹删除确认。短按仍进入播放，提前松手或手指移出取消；播放页按住 2× 快进不变。视频不再使用左右滑动玻璃，歌曲样式选择器仅作用于歌曲列表。
- **统一确认**：删除弹窗只保留一个「彻底删除」+ 取消，同时从列表和网盘永久删除原文件；不再提供“仅从列表移除”。强调色为柔和暖橙，非红色覆盖层。
- **实测（隔离 qmtest / emulator-5556，debug v0.15.0）**：真实 MP3 时长 `0:17 / 3:46` → `0:27 / 3:46`；歌曲左右滑动水滴玻璃与单一确认成功，确认后 CLI 查网盘文件消失；视频长按 1.4s 截到水波纹与「松手删除」，松手弹确认，短按正常打开播放器；移除视频目录后 CLI 确认网盘测试文件仍在；四种样式菜单可切换且默认 ✓水滴聚焦，切换/恢复均持久化；重构后无 SIGSEGV/FATAL；所有临时测试文件与测试目录已清理（第三方 API 搜索 0 结果），未删除真实媒体。
- **构建**：clean worktree 基于 HEAD `27e4367`，JVM **45/45**；Release v0.15.0 / versionCode 28：**9,241,258 字节（约 9.24 MB）**，SHA-256 `747a238cf8589d012edfcf9766eb2b2cf86b06c391fc336064910a4ce8bcb003`。截图：`docs/screenshots/10-video-longpress-ripple.png`、`docs/screenshots/11-delete-style-options.png`。

## v0.16.0 歌曲与视频统一长按水波纹删除（移除四种滑动玻璃）

- **变更**：用户反馈歌曲滑动玻璃效果不理想，要求歌曲也改为长按触发水波晃动并出现删除字样；移除原先四种滑动删除特效；注意文字布局；录制效果视频。
- **移除滑动删除**：`SwipeDeleteUi.kt` 重命名为 `DeleteConfirmUi.kt`，仅保留统一确认框/状态/弹窗宿主；删除 `SwipeDeleteBox`、`SwipeDeleteOverlayHost`、`SwipeGlassStyle`（CLEAR/SHIMMER/FROST/DROP）、四个 backdrop 玻璃 modifier 及样式状态/解析/调试覆盖；删除 `SettingsStore.deleteGlassStyle`、`FolderListScreens` 的「歌曲删除动效…」菜单与样式弹窗、`MainActivity` 的 `dev_swipe_style`。
- **歌曲长按**：`QuarkScreens.kt` 搜索行、歌曲列表行、专辑行全部改用 `HoldToDeleteRippleBox`；`QuarkTrackRow`/`QuarkAlbumTrackRow` 移除自身 clickable/onClick，短按由外层统一调用播放；移除 `SwipeDeleteOverlayHost`。长按约 700ms 后松手弹单一「彻底删除」确认框；短按播放、提前松手/移出取消。视频继续使用同一长按组件，状态命名同步为 `rememberDeleteState()`/`DeleteDialogHost`。
- **文字与动效（`HoldDeleteUi.kt`）**：提示胶囊居中，圆角 999dp、深色背景 `0xCC0A141C`、1dp 白色 30% 描边、水平 18dp/垂直 9dp 内边距；图标 18dp、文字 14sp SemiBold、letterSpacing 0.2sp、`maxLines=1`、`softWrap=false`；进度 >0.35 淡入，达到 1.0 显示「松手删除」（之前「继续按住」）。水波包含蓝色水膜、径向光斑、三圈循环扩散圆环，并新增两条由 `rippleTime` 驱动的正弦摆动水波线；中心高度 48%，长按期间轻微缩放。
- **验证/视频**：隔离 qmtest 使用本地演示音乐目录（5 首演示歌曲 + 缓存封面）和真实 reddit 视频目录；安装最终 Release v0.16.0 录制 `artifacts/android/QuarkMedia-v0.16.0-delete-ripple-demo.mp4`（720x1600，13.39s，2,322,263 字节，5Mbps，`screenrecord --time-limit 17`）。抽帧确认歌曲水波+「松手删除」（4.0s）→ 单一确认框（4.7s）→ 视频水波+「松手删除」（11.5s）→ 确认框（12.5s）；只点取消，没有删除演示数据；无 FATAL/SIGSEGV。短按视频卡片仍打开播放器，播放页 2× 不变。新截图 `docs/screenshots/10-video-longpress-ripple.png`、`docs/screenshots/12-song-longpress-ripple.png`。
- **构建**：clean worktree 基于 HEAD `82d929e`；JVM **45/45**；Release v0.16.0 / versionCode 29：**9,237,178 字节（约 9.24 MB）**，SHA-256 `ffc8af0649c87e28496d2590ab48d8b199aecf85c2adc3902d12e729dc24e6dc`。

## v0.17.0 手机竖屏视频自适应

- **问题**：用户指出 X-Video 下部分视频明显适合竖屏观看，旧播放器在手机竖屏仍固定 16:9 横向画框 + FIT，导致竖屏素材显示很小。查询真实 X-Video 元数据：`video_width/video_height` 为 720×1280 和 720×862（均为竖屏）。
- **元数据**：`QuarkItem` 增加 `videoWidth/videoHeight/videoRotation` 并从 `video_width/video_height/video_rotate` 解析（`-1` 规范化为 0）；`VideoItem` 增加同名字段与 `isPortraitVideo`；`buildVideoItems` 透传；`VideoIndex` JSON 读写兼容旧缓存（缺字段默认 0）。新增 `isPortraitVideoSize(width,height,rotationDegrees)`，支持 90/270 旋转交换宽高、非法尺寸返回 false。
- **播放器**：`VideoPlayerScreen` 增加 `playerPortraitVideo`，从 ExoPlayer 轮询 `videoSize` 实时判定并优先使用，未就绪时回退索引元数据；手机竖屏且视频为竖屏（或手机横屏）时进入全屏沉浸式分支（全屏 PlayerSurface + 叠加自动隐藏控制层/标题/字幕/进度/按钮，缓冲 spinner）。旋转 chip 传实际 `landscape` 方向（竖屏显示「横屏」）；全屏竖屏字幕左右 18dp、底部间距随控制层 148dp/32dp 动画；横屏视频在手机竖屏仍保持原 16:9 + 信息/字幕/进度布局。播放页 2× 长按、倍速、字幕、控制层自动隐藏均保留。
- **实测（qmtest，真实夸克 X-Video / 电影目录）**：X-Video 缓存写入 720×1280、720×862；播放两个竖屏视频均自动全屏沉浸式，控制层显示时底部有进度/暂停/无字幕/1×/横屏，约 3 秒后自动隐藏；手动移除缓存宽高后仍通过播放器实时 `videoSize` 全屏；1920×1080 电影在手机竖屏保持原 16:9 布局；旋转「横屏」正常、返回后竖屏全屏；无 FATAL/SIGSEGV/PlaybackException。截图 `docs/screenshots/13-portrait-video-fullscreen.png`、`14-portrait-video-clean.png`。
- **测试/构建**：`VideoModelsTest` 新增宽高解析/旋转/索引往返测试，JVM **47/47**；clean worktree HEAD `1025e16`；Release v0.17.0 / versionCode 30：**9,237,178 字节（约 9.24 MB）**，SHA-256 `c77e129d498e4adab0769b55b9cbb9cf28b34222187df05f7adf9deb5795113b`；最终 Release 已在模拟器复验真实 X-Video 竖屏全屏播放。

## v0.18.0 长歌名 / 长视频名 LED 电子屏跑马灯

- **需求**：视频文件名或音乐文件名过长时，点进播放页看不到完整名字，需要电子屏左右滚动效果。
- **实现**：新增 `MarqueeText.kt` 通用 `LedMarqueeText`。用 `wrapContentWidth(align = Alignment.Start, unbounded = true)` 测量单行完整文字宽度，外层 `clipToBounds`；`onTextLayout` 取得完整文本宽度并与 `onSizeChanged` 的视口宽度比较，仅在溢出时启动 `Animatable` 动画，`graphicsLayer.translationX` 视觉位移、不触发布局重排。节奏：初始停留 1s → 44 dp/s 向左滚动到完整末尾（时长 1.2–9s）→ 末尾停留 1s → 匀速回滚 → 停留 1s 循环；短标题不滚动。回调 `onMarqueeStateChanged(overflowing, revealMillis)` 汇报首轮展示耗时。
- **接入**：`NowPlayingScreen` 的 `displayTitle`、`VideoPlayerScreen` 全屏顶部标题（17sp SemiBold）与竖屏大标题（24sp Bold）均改用 `LedMarqueeText`。`VideoPlayerScreen` 新增 `titleMarqueeRevealMs`，`LaunchedEffect` 自动隐藏延迟改为溢出时 `max(3000, revealMillis)`，确保控制层不会在文件名滚完前消失；普通标题仍 3 秒隐藏；暂停/结束/缓冲/出错、倍速菜单、按住 2× 逻辑不变。
- **实测（qmtest，真实可播放素材 + 本地缓存长标题）**：真实 1920×1080 电影竖屏大标题在 1.2/4/8/10.4s 帧中依次显示开头→中段→后段→完整末尾，控制层约 11s 才隐藏；真实 X-Video 720×1280 全屏顶部标题 1.2/4/10s 帧显示开头→中段→后半段，控制层约 12s 后隐藏；真实 FLAC（玖月奇迹《中国范儿》）在「正在播放」中长标题先显示开头，3s/5s 帧显示滚动后的尾部“歌名跑马灯测试特别纪念版）”，随后回滚到开头循环；最终 Release v0.18.0 复验音乐跑马灯首帧/末尾帧通过。无 FATAL/SIGSEGV/PlaybackException；未修改云端真实文件名。
- **构建**：clean worktree HEAD `ba703e1`；JVM **47/47**；Release v0.18.0 / versionCode 31：**9,237,178 字节（约 9.24 MB）**，SHA-256 `b50932f8260b2c9775351569bab5c8d8c9ee159bf4dddbfde90c6ac01b23953d`。

## v0.19.0 列表标题选中才走马灯

- **需求澄清**：用户指出需要走马灯的是视频库列表界面；并明确“选中才走马灯”，不能所有卡片同时滚动。
- **组件**：`LedMarqueeText` 新增 `scrolling: Boolean = true`；未选中时返回普通 `Text(maxLines=1, overflow=Ellipsis)`、不启动动画；选中/播放页才执行完整测量与循环滚动。播放页标题默认仍 `scrolling=true`。
- **视频库**：`VideoLibraryScreen` 新增 `selectedVideoId`；卡片初次点击选中（封面 2dp Accent 描边、标题/合集 Accent、缩略图「再点播放」、计数行「已选中 · 再点一次播放」），此时 `VideoCard(selected=true)` 的标题与合集才滚动；再次点击选中卡片才进入播放；点击其他卡片切换；搜索输入清空选中。顶部文件夹名增加 `titleSelected`，点击标题切换选中/Accent/滚动；音乐库顶部同样。
- **音乐库/专辑页**：两处新增 `selectedTrackId`；点击歌曲行先选中（Accent 背景+1dp 描边、标题 Accent 并滚屏、右侧「再点播放」），再点已选中行才播放；未选中标题省略；切换选中会停止上一项；搜索输入清空选中。正在播放 active 的 GraphicEq 保留，可与选中并存。
- **实测（qmtest，真实 1920×1080 视频 + 真实 FLAC，长文件夹名/长标题/长合集名为本地缓存测试值）**：视频库初始所有标题单行省略无动画；点选后橙色描边+「再点播放」+标题与合集名在 1s/3s 帧滚动；再点选中卡成功进入播放器；点击顶部文件夹名后变 Accent 并滚动。音乐库初始标题省略；选中后该行高亮+「再点播放」+标题滚到完整末尾，其他行静止；再点选中行开始播放（正在播放+迷你播放器暂停）。最终 Release v0.19.0 安装到模拟器复验视频库选中态通过；无 FATAL/SIGSEGV/PlaybackException。
- **构建**：HEAD `e7d768b`；JVM **47/47**；Release v0.19.0 / versionCode 32：**9,237,178 字节（约 9.24 MB）**，SHA-256 `ae4537337f8767bd97ef579492f334f125626c817d7fbfb9c685ba5014b4c95b`。
