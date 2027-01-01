# mcloudmusic Android：内嵌 Tailscale + 夸克网盘直连

这是 mcloudmusic 的原生 Android 客户端（Kotlin + Jetpack Compose + Media3）。从 v0.4.0 起它有两套可随时切换的曲库来源：

1. **私有曲库**：与根目录的 PWA 共用 Mac mini BFF / Navidrome，并通过内嵌 `tsnet` 访问，不需要系统 VPN。
2. **夸克网盘直连**：在 App 内登录夸克、选择网盘文件夹、扫描并播放音频；不依赖 Mac mini 或 Tailscale。音频直链流式播放，专辑目录自带的 `cover.jpg` 与同名 `.lrc` 直接作为封面和同步歌词。

它不再依赖手机上的 Tailscale App，也不申请 Android `VpnService`：**Tailscale 的用户态网络栈 `tsnet` 被编译成 `libgojni.so`，运行在 App 自己的进程里**。App 只连接本机 `127.0.0.1` 的回环代理，由 Go 侧通过 `tsnet.Dial` 经私网访问 Mac mini。

## 架构

```text
┌──────────────────────── Android App 进程 ────────────────────────┐
│                                                                  │
│  Jetpack Compose UI                                              │
│      │  OkHttp/HttpURLConnection、Coil、Media3 ExoPlayer         │
│      ▼                                                           │
│  http://127.0.0.1:<随机端口>  ← Go 回环 TCP 代理（仅本机监听）   │
│      │  net.Conn ↔ tsnet.Dial("tcp", "<mac-mini>:4580")          │
│      ▼                                                           │
│  tsnet.Server（用户态 Tailscale 节点，内置 WireGuard/DERP/MagicDNS）│
│      │                                                           │
│      ▼                                                           │
│  MediaSessionService（Media3 前台服务 + 通知 + 锁屏控制）         │
│                                                                  │
└──────────────────────────────────────────────────────────────────┘
                              │ 私网 WireGuard
                              ▼
              Mac mini :4580 mcloudmusic BFF
                              │
                              ▼
              Navidrome 127.0.0.1:4533 → 网盘挂载
```

### 夸克网盘直连（v0.4.0）

```text
夸克网页登录 / 粘贴 Cookie / 调试 Cookie 注入
        │  Keystore AES-256-GCM 加密
        ▼
QuarkClient（file/sort 分页、file/download 直链、Set-Cookie __puus 轮换合并）
        │
        ├── 文件夹选择器：分页取全 + 本地筛选（ASCII / 中文 / emoji 均可）
        │
        ├── QuarkScanner：广度优先遍历所选目录
        │       ├── 音频 → Song(source=quark, albumId, coverFid, lyricsFid, sizeBytes)
        │       ├── cover.* → 封面 FID；同名 .lrc → 歌词 FID
        │       └── 结果写入 filesDir/quark-index.json（仅元数据，不含 Cookie / 直链）
        │
        ▼
曲库 UI ← 本地索引秒开 / 后台刷新
        │ 点击播放
        ▼
PlayerConnection → MediaItem(quark:///<fid>) → ExoPlayer
        ▼
QuarkPlaybackFactory：仅对该请求注入 Cookie/Referer/UA；401/403/412 刷新直链重试
        │
        ▼
夸克 CDN 流式音频（Range / FLAC）

封面：可见时按需下载 cover FID → filesDir/quark-covers/<fid>.img
歌词：按需下载 .lrc → filesDir/quark-lyrics/<fid>.lrc → LrcParser 同步解析；缺失时回退 LRCLIB
```

**要不要中间件或服务器索引？** 夸克直连模式不需要。App 自己维护一份只含元数据的本地索引：首次扫描写入 JSON，后续启动先读缓存（秒开），缓存超过 6 小时或不完整时后台重新扫描；封面与歌词文件按需读取并缓存。音频本身不落盘、不预下载。Mac mini 上的 Navidrome 仍可继续作为另一套私有曲库与备份，而不是夸克直连的必需中间件。

### 关键代码

| 文件 | 作用 |
| --- | --- |
| `tailnet/tailnet.go` | Go 侧 `tsnet.Server` 启动、`tsnet.Dial`、回环 TCP 代理、状态 JSON；只暴露 `Start/Stop/Status/Version` 给 gomobile |
| `tailnet/tailnet_test.go` | target 规范化、502 响应单元测试 |
| `app/src/main/java/.../EncryptedSecretStore.kt` | Android Keystore AES-256-GCM 加密保存 Auth Key 与目标地址 |
| `SettingsStore.kt` | 加密凭据与 Control URL/节点名配置 |
| `QuarkClient.kt` | 夸克 API 客户端：Cookie 规范化/轮换合并、目录分页、直链解析、资源下载（基于 Tingyu MIT 实现适配） |
| `QuarkModels.kt` | 目录/索引/专辑模型、宽容的文件夹类型判断、目录与直链响应解析、索引 JSON |
| `QuarkLibraryController.kt` | App 级夸克状态机：缓存加载、后台扫描、Cookie 轮换回写、封面/歌词磁盘缓存 |
| `QuarkPlayback.kt` | Media3 自定义 `DataSource.Factory`：`quark://` 懒解析、按请求请求头、直链 401/403/412 刷新 |
| `QuarkScreens.kt` | 夸克登录（WebView / Cookie）、文件夹选择器、扫描进度、曲库、专辑详情 |
| `LyricsSupport.kt` | LRC 解析、夸克本地歌词优先的歌词仓库、LRCLIB 回退 |
| `Branding.kt` | Tempo 品牌图标与封面/占位图组件（图标资产来自 Tempo，GPL-3.0，见根目录 `THIRD_PARTY_NOTICES.md`） |
| `LiquidGlassUi.kt` | AndroidLiquidGlass（Backdrop 1.0.0，Apache-2.0）封装：悬浮玻璃迷你播放器、播放控制玻璃 dock、圆形玻璃按钮、玻璃滑杆轨道/滑块、来源玻璃胶囊 |
| `PlayerConnection.kt` | Activity 侧 MediaController，把歌曲列表交给后台播放服务；支持 Navidrome 与 `quark://` |
| `PlaybackService.kt` | Media3 `MediaSessionService` + ExoPlayer 前台服务；注入 `QuarkPlaybackFactory` |
| `MCloudApi.kt` / `Models.kt` | 经回环代理访问 `/api/health`、`/api/home`、`/api/search` |
| `MainActivity.kt` | Compose UI：双来源入口、内嵌节点配置、Navidrome 曲库、歌词优先的「正在播放」、迷你播放器 |

## 安全设计

1. **Auth Key 不落明文**：用户输入后写入 `EncryptedSecretStore`；密钥由 Android Keystore 生成（AES-256-GCM，不可导出），SharedPreferences 只保存 IV + 密文。目标地址也以同样方式加密。
2. **不写日志、不进 Intent**：Auth Key 不打印、不通过 Intent 传递；保存后 UI 输入框清空，只显示「已保存」。
3. **密钥生命周期最短化**：`tsnet.Server.Up()` 成功后立即把 `Server.AuthKey` 清空；节点身份持久化在 App 私有目录 `filesDir/tailnet`，后续可复用节点状态。
4. **无系统 VPN**：Manifest 不声明 `BIND_VPN_SERVICE`，代码不实现 `VpnService`，不创建系统 VPN 配置。
5. **只监听回环**：Go 代理监听 `127.0.0.1:0`（系统分配随机端口），不监听 `0.0.0.0`；Android 侧代码只访问该回环地址。因 Android Network Security Config 对 IP 字面量放行不可靠，`base-config` 允许 cleartext，仅用于本机代理；Go 侧到 Mac mini 的流量由 tsnet 私网加密。
6. **禁止备份**：`allowBackup=false`、`fullBackupContent=false`、`dataExtractionRules` 排除备份/设备迁移。
7. **清除 Tailscale 密钥不影响夸克**：设置页「清除密钥」会停止内嵌节点与播放服务、删除 Tailscale Auth Key / 目标地址 / Control URL / `filesDir/tailnet` 节点状态；夸克 Cookie、夸克索引与播放队列缓存不受影响。已在 Tailscale 管理台注册的设备仍需在管理台手动撤销。
8. **夸克 Cookie 加密保存**：夸克 Cookie 与 Tailscale 凭据共用 Android Keystore 的 AES-256-GCM 主密钥；`shared_prefs/mcloud_secrets.xml` 只有 IV + 密文，不写明文、不写日志、不回显到 UI。夸克接口返回的 `Set-Cookie: __puus=...` 轮换会在内存中合并并回写到加密存储。
9. **请求头按 URI 隔离**：夸克 Cookie/Referer/UA 只注入 `quark://` 音频请求、夸克目录请求和夸克封面/歌词下载；不会成为全局默认头，不会发送给 Navidrome/BFF、Coil 远程图片或 LRCLIB。
10. **Debug 注入仅调试版**：`dev_quark_cookie_b64` 只存在于 `BuildConfig.DEBUG` 分支，保存后立即从 Intent 移除；发布构建不会读取该参数。不要把真实 Cookie 写进源码、文档或提交记录。

> Auth Key 是敏感凭据：不要提交到仓库、不要发到聊天里。建议使用短期、带标签的 key，并在不使用时撤销设备。

## 使用前提

- Android 8.0+（minSdk 26），当前 APK 内置 `arm64-v8a` 的 `libgojni.so`（现代 Android 手机）。
- **夸克网盘直连**：互联网连接 + 夸克账号即可，不需要 Mac mini、Tailscale 或 Navidrome。
- **私有曲库**：Mac mini 上的 mcloudmusic BFF 正在运行，并通过 Tailscale Serve 暴露 `4580`（tailnet only）；手机与 Mac mini 在同一 tailnet；需要一个 Tailscale Auth Key（在 Tailscale 管理台生成）。

## 构建

需要：

- Go 1.27+（`gomobile` 要求）
- JDK 17
- Android SDK：Platform 35、Build-Tools 35.0.0、Platform-Tools
- Android NDK（本次验证使用 r30 / `30.0.16248370`）
- Android 端 Kotlin `2.2.21`、Compose `1.9.4`、Material3 `1.4.0`；Liquid Glass 依赖 `io.github.kyant0:backdrop:1.0.0`（Apache-2.0）

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
export ANDROID_NDK_HOME=/opt/homebrew/share/android-ndk
export PATH="/opt/homebrew/bin:$PATH"

# 可选：Go 模块代理；国内网络可用 https://goproxy.cn,direct
export GOPROXY="${GOPROXY:-https://proxy.golang.org,direct}"

cd android
./scripts/build-tailnet-aar.sh   # gomobile bind → app/libs/tailnet.aar（arm64-v8a）
./scripts/build-apk.sh           # JVM 单测 + assembleDebug → ../artifacts/android/mcloudmusic-debug.apk
```

如果 `$HOME/.android` 不可写（某些沙箱/容器），设置可写目录：

```bash
export ANDROID_USER_HOME="$PWD/../.android-user-home"
export GRADLE_USER_HOME="$PWD/../.gradle-user-home"
```

安装到手机：

```bash
adb install -r ../artifacts/android/mcloudmusic-debug.apk
```

> `app/libs/tailnet.aar`、`app/build/` 与 APK 都是构建产物，已在 `.gitignore` 中排除；克隆仓库后按上面两步重建即可。

## 首次使用

### 方式 A：私有曲库（内嵌 Tailscale）

1. 在 Tailscale 管理台 → Settings → Keys 生成 Auth Key。
2. 打开 mcloudmusic，输入 Auth Key。
3. 输入 Mac mini 的 mcloudmusic 地址：`<mac-mini>.<tailnet>.ts.net:4580`（也可以是 Mac mini 的 `100.x.y.z:4580`）。
4. Control URL 可留空；使用 Headscale 时填写自建控制面。节点名称默认 `mcloudmusic-android`。
5. 点「启动内嵌 Tailscale」。首次会向控制面注册节点；成功后页面显示节点 IP、目标地址与回环代理，随后加载曲库。
6. 点歌曲或「播放整张」开始播放。Activity 退到后台后，Media3 前台服务继续播放；通知栏/锁屏提供播放控制。

设置页可替换 Auth Key、重启节点、停止节点或清除 Tailscale 本地密钥/节点状态（不会删除夸克登录与索引）。

### 方式 B：夸克网盘直连

1. 在启动页点「也可以：直接用夸克网盘听歌」，或在任意曲库页点顶部品牌区下方的「来源 · … ⇄」，进入「曲库来源」并选择「夸克网盘 · 直连」。
2. 登录夸克：推荐「网页登录」（桌面 UA，扫码/短信登录后自动校验）；也可以「粘贴 Cookie」（从电脑浏览器已登录的 pan.quark.cn 复制完整 Cookie 请求头）。
3. 进入文件夹选择器：根目录及 `/music` 等目录分页取全，`music`、中文、emoji 名称均正常显示；顶部支持筛选当前目录。点开目标文件夹，按底部「开始扫描」。
4. 首次扫描会遍历所选目录并写入本地索引（模拟器实测 `/music` 约 2200+ 个目录、约 1800 首歌曲，耗时约 1 分钟）；之后启动直接读取缓存，后台按需刷新。
5. 曲库页可搜索、打开专辑、点歌或「播放整张」。专辑封面优先取目录内 `cover.*`，歌词优先取同名 `.lrc`；没有 `.lrc` 时尝试 LRCLIB。
6. 「正在播放」中封面会成为模糊背景，当前歌词高亮居中；底部可暂停/切歌/拖动进度。

> 夸克直连依赖夸克网盘的消费者接口（非官方开放 API），Cookie 可能过期、接口可能变动或触发风控。Cookie 过期时在曲库页错误卡片或文件夹选择器点「重新登录」即可。

## 本地快速回归（无需手机、无需 Auth Key）

Debug 构建支持 `dev_local_bff` 启动参数：跳过 tsnet，直接访问经 `adb reverse` 映射到 Mac mini 的 BFF，用于快速验证真实曲库、真实音频播放和 UI。

```bash
adb reverse tcp:4580 tcp:4580
adb install -r ../artifacts/android/mcloudmusic-debug-0.7.0.apk
adb shell am start -n com.mcloudmusic.app/.MainActivity --ez dev_local_bff true
```

夸克直连也可以用调试版做模拟器回归，不需要把真实 Cookie 写进任何文件：

```bash
# 主机侧把 quark.env 中的 QUARK_COOKIE 读入内存并做 base64（不打印 Cookie）
COOKIE_B64=$(python3 - <<'PY'
from pathlib import Path
import base64
for line in (Path.home()/".quark-webdav/quark.env").read_text().splitlines():
    if line.startswith("QUARK_COOKIE="):
        print(base64.b64encode(line.split("=", 1)[1].strip().encode()).decode(), end="")
        break
PY
)
adb shell am start -n com.mcloudmusic.app/.MainActivity \
  --ez dev_local_bff true --es dev_source quark --es dev_quark_cookie_b64 "$COOKIE_B64"
```

调试版会在 `BuildConfig.DEBUG` 分支把 Cookie 写入 Keystore 加密存储并立即从 Intent 移除，日志中不出现 Cookie。该参数仅用于模拟器验收；真机由用户通过网页登录或粘贴 Cookie 输入。

模拟器实测（v0.4.0）：真实夸克 `/music` 目录在文件夹选择器中可见并分页取全（8 页、746 个歌手子目录）；全量扫描得到 2289 个目录、1835 首歌曲、1433 张专辑，1831 首关联到目录内 `.lrc`，1784 首关联到目录内封面；曲库页显示真实封面；点歌后 MediaSession 为 `PLAYING`（position 约 34 秒、buffered 约 87 秒），「正在播放」加载并高亮同步歌词，无崩溃、无 ExoPlayer/HTTP 错误。

## Auth Key 的更优雅方案

当前版本使用 Auth Key 是为了让 `tsnet` 首次注册节点。它的限制需要区分清楚：

- **Auth Key 只在首次注册新节点时使用**；节点身份持久化在 App 私有目录 `filesDir/tailnet`。正常升级 App、重启 App 不需要重新输入 key；只有卸载/清除数据后节点身份丢失，才需要再次注册。
- **一次性/临时（ephemeral）key 卸载重装后必然失效**；改用 reusable、非 ephemeral 的 key 可以在有效期内重装复用。
- Auth Key 的 90 天是注册密钥有效期，不是已注册节点的存活期；已注册节点不会因 key 到期掉线。节点的 key expiry 是另一项设置，可在 Tailscale 管理台对设备关闭 key expiry。

更优雅的长期方案（尚未实现，建议作为下一步）：

1. **浏览器交互登录（推荐）**：`tsnet` 支持不传 Auth Key，启动后在 `UserLogf`/状态里给出登录 URL，用户在浏览器用 Tailscale 账号确认即可注册节点。App 只需展示「用 Tailscale 登录」按钮，不需要用户复制/保管 90 天 key；节点状态仍持久化在 App 私有目录。卸载重装后重新点一次浏览器登录即可，不再有 auth key 过期问题。
2. **短期保留 Auth Key**：改用 reusable 非 ephemeral key，并在 Tailscale 管理台关闭该 Android 节点的 key expiry；重装时重新粘贴同一个 reusable key。
3. **不内嵌节点**：改用系统 Tailscale App + PWA（完全无 key），或由 Mac mini BFF 持有 OAuth client 动态签发短期 key（需要额外配对/鉴权设计，不把 client secret 放进 APK）。

## 已验证 / 未验证

已验证：

- Go 单元测试通过（target 规范化、Host 重写、HTTP 反向代理转发、Range 透传）。
- Android AAR 生成成功，包含 `tailnet/Tailnet.class` 与 `jni/arm64-v8a/libgojni.so`。
- Android JVM 单元测试 17/17 通过（BFF JSON 解析、health、tailnet 状态、专辑详情、同步歌词；夸克目录/直链解析、ASCII/中文/emoji 文件夹、Cookie 合并与轮换、索引缓存往返、LRC 多时间戳/offset/纯文本回退）。
- Debug APK 构建成功；`aapt2`/`apksigner` 审计：包名 `com.mcloudmusic.app`、minSdk 26、targetSdk 35、v2 调试签名、arm64-v8a 原生库、无任何 VPN 权限。
- **Android 16 arm64 模拟器实测启动成功**，界面正常渲染；通知权限流程正常，无崩溃。
- **真机反馈修复（v0.2.1）**：内嵌节点已上线但 mcloudmusic 无响应。根因是 Android Network Security Config 对 IP 字面量 `127.0.0.1` 的明文放行不可靠，导致 App 到本机回环代理的 HTTP 请求被系统拦截。已改为允许回环代理明文，并增加代理拨号 3 次重试、健康检查重试、`lastDialError` 透传与更明确的错误提示。v0.2.1 模拟器重新安装启动通过，真实 tailnet 请求待真机复验。
- **真机复验修复（v0.2.2）**：v0.2.1 在真机上已能到达 Mac mini，但返回 `HTTP 404: 404 page not found`。原因是原回环代理原样转发了 `Host: 127.0.0.1:<本地端口>`，而 Tailscale Serve 按 Mac mini 的 MagicDNS 主机名路由。v0.2.2 将回环代理改为 HTTP 反向代理（`httputil.ReverseProxy`），转发时把 `Host` 重写为目标的 `<mac-mini>.<tailnet>.ts.net:4580`；保留 Range/流式响应，并继续使用 tsnet.Dial 的 3 次重试。Go 代理单测覆盖 Host 重写与转发，v0.2.2 模拟器安装启动通过，待真机复验。
- **播放诊断（v0.2.3）**：真机已能刷出曲库，但点播无反应。v0.2.3 增加 MediaController 连接失败与 ExoPlayer `onPlayerError` 的可见错误卡片（含错误码和消息），便于定位是服务绑定、音频流、解码还是输出问题；待真机截图确认根因。
- **Android 模拟器播放仪器测试通过**：`./gradlew :app:connectedDebugAndroidTest` 在 Android 16 arm64 模拟器上运行 `PlaybackServiceTest` 通过。测试启动真实 `PlaybackService`、通过 `MediaController` 绑定、由 ExoPlayer 播放本机 `127.0.0.1` HTTP 服务器提供的带 Range 的 WAV 音频，断言 `isPlaying=true` 且播放位置前进。证明 Android Media3 播放栈、服务绑定、明文回环 HTTP 与 Range 播放可用；但**带真实有效 Auth Key 的 tsnet + Mac mini 真实 FLAC 端到端播放尚未在模拟器验证**（需要有效 Auth Key）。
- **模拟器真实 BFF/FLAC 播放通过（debug 直连）**：通过 `adb reverse` + `dev_local_bff` 加载真实曲库并播放真实 FLAC，MediaSession 状态 `PLAYING`、进度前进、缓冲正常、无 ExoPlayer 错误；Go 代理对真实 BFF 的 health/home/stream Range 透传也通过。该模式跳过 tsnet，用于把 App/Media3/HTTP 问题与 tsnet 问题分开定位。
- **v0.3.0 专辑选择 + 歌词显示（模拟器实测）**：首页精选封面/标题整块可点，打开专辑详情；新增「最近入云」横向专辑卡与搜索相关专辑卡。专辑详情含封面、艺术家、歌曲列表与「播放整张」；点歌曲行可播放。迷你播放器可点开「正在播放」，显示进度、上一首/播放暂停/下一首，并从 BFF `/api/lyrics/:id` 加载 Navidrome `getLyricsBySongId` 同步歌词，随播放时间高亮当前行；无歌词显示「这首歌暂无歌词」。系统返回键已接入专辑详情/正在播放页。模拟器实测：专辑卡→详情→点歌→迷你播放器→正在播放→歌词显示/高亮→系统返回，均通过。
- **v0.4.0 夸克网盘直连（模拟器 + 真实账号）**：真实 `/music` 根目录在文件夹选择器中显示（`music` 为 `file_type:0`），进入后分页取全 746 个歌手子目录；选择 `/music` 后首次全量扫描 2289 个目录、1835 首歌曲、1433 张专辑，0 个失败目录；曲库页与专辑详情显示来自网盘专辑目录的真实 `cover.jpg`；点播真实 FLAC 后 `dumpsys media_session` 为 `PLAYING`、position≈34s、buffered≈87s；「正在播放」加载目录内 `.lrc` 同步歌词并高亮当前行，封面作为模糊背景；MiniPlayer 与通知栏封面正常，无崩溃/ExoPlayer/HTTP 错误。测试过程中定位并修复夸克下载响应轮换 `__puus` 导致 CDN 返回 HTTP 412 的问题；旧 Cookie 仍留作目录读取但无法取直链，因此同时实现了 Set-Cookie 合并、内存更新与 Keystore 加密回写。
- **v0.4.0 安全实测**：`shared_prefs/mcloud_secrets.xml` 中存在 `quark_cookie_v1` 密文项，检索不到 `__pus=` / `__puus=` 明文；记录中未打印 Cookie。
- **v0.4.1 图标替换**：应用自适应图标改为 Tempo 官方图标（珊瑚粉底 + 黑色波形条，含 background/foreground/monochrome 三层），App 内顶部/加载页/装饰水印的 `BrandMark` 同步改为该图标；模拟器启动器实测图标显示正常。图标资产未修改，GPL-3.0 归属与完整文本见根目录 `THIRD_PARTY_NOTICES.md` 与 `licenses/TEMPO-GPL-3.0.txt`。
- **v0.5.0 Liquid Glass 界面（模拟器实测）**：接入 `Kyant0/AndroidLiquidGlass` 的 `backdrop:1.0.0`，升级工具链到 Kotlin 2.2.21 + Compose 1.9.4 + Material3 1.4.0。底部迷你播放器改为悬浮玻璃胶囊（`LayerBackdrop` 记录滚动列表，叠加 vibrancy/blur/`lens`、高光与阴影边），在曲库/专辑详情中可透出并折射下方专辑封面与列表；「正在播放」的底部 dock、上一首/暂停/下一首圆形按钮、进度滑杆玻璃轨道与圆形滑块、来源胶囊全部使用 Backdrop。模拟器用真实夸克 FLAC 验证播放 `PLAYING`、同步歌词与所有玻璃控件正常渲染，无 RenderEffect/RuntimeShader 崩溃；为可读性把迷你播放器底色提高到 94% 墨色并加大模糊（避免列表文字透出重影），Now Playing dock 保持更通透的折射效果。归属与 Apache-2.0 全文见 `THIRD_PARTY_NOTICES.md` / `licenses/ANDROID_LIQUID_GLASS-APACHE-2.0.txt`。
- **v0.6.0 三套玻璃配色（模拟器实测）**：`AppThemeMode` 支持暮色（DARK）、晨光（LIGHT）、海雾（OCEAN），配色通过 state-backed getter 驱动整个 Compose 树与 MaterialTheme，状态栏/导航栏图标随亮色/深色自动切换；设置保存在 `SettingsStore.themeMode`，可在「曲库来源 → 玻璃配色」点击主题卡片实时切换，调试版也可用 `--es dev_theme light|ocean|dark`。亮色模式为暖纸底 + 赤陶橙 CTA + 白瓷玻璃；海雾为深海蓝绿底 + 青色强调；玻璃 dock/迷你播放器/按钮/滑杆/胶囊的表面色与阴影按主题分别调整。已用真实夸克 FLAC 在亮色与海雾下验证 `PLAYING`、同步歌词与控件渲染，无 Shader/RenderEffect/崩溃。按用户要求，背景只用纯色或轻微渐变：曲库 Hero 卡移除了 Tempo 图标水印，只留克制的 Hero 渐变；页面背景保持纯色，Now Playing 仍按既有需求使用模糊封面作为背景。
- **v0.6.1 纯白配色（模拟器实测）**：按用户「用白色试试」的要求，晨光背景从暖纸色改为纯白 `#FFFFFF`，`InkSurface` 也改为白色、边框改为中性黑 10% `Hairline`、文字改为中性深色、Hero 渐变改为 `#FFF5EF → #FFFAF7 → #FFFFFF` 的极淡暖白；玻璃 dock/迷你播放器/pill 改为中性白表面（`#80FFFFFF` / `#F2FFFFFF`）。已在模拟器验证白底曲库、白瓷玻璃 Now Playing/悬浮迷你播放器与真实夸克 FLAC 播放、同步歌词正常，无 Shader/RenderEffect/崩溃；暮色与海雾不受影响。调试参数 `--es dev_theme light` 现在显示的就是纯白版本。
- **v0.7.0 Apple Music 式重设计（模拟器实测）**：晨光配色改为白底 + 黑/中性灰 + 玫红 `#FA2B56` / `#FF375F`，`Warm=#000000`、`Muted=#6E6E73`、`Good=#34C759`、`Bad=#FF3B30`；所有标题/正文由衬线改为系统无衬线。新增 `CleanUi.kt`（`CleanSearchField` 浅灰分组填充搜索框、`CircleActionButton` 圆形操作按钮、`CleanBackBar` 极简返回栏）。夸克曲库重写为 Apple Music 式信息架构：固定大标题「资料库」+ 歌曲数副标题，右上角刷新与更多菜单（切换来源/更换文件夹/重新登录/退出）；搜索框无描边灰底；首页为大尺寸专辑封面 + 粗体标题/艺人 + 玫红圆形播放按钮，下面是「专辑」横向架与干净「歌曲」列表；专辑页为居中大封面 + 粗体标题 + 玫红艺人名 + 圆角播放按钮和简洁曲目行（序号、标题、艺人、FLAC，当前行浅粉底/玫红字）。正在播放改为所有主题下都保持深色模糊封面背景（白字、当前歌词白色加粗、其余压低透明度、白色玻璃圆形按钮/白色进度条/深色玻璃 dock），更接近 Apple Music 的沉浸式播放页。模拟器实测：白底资料库、专辑页、白玻璃迷你播放器（模糊 18dp + 高不透明度避免列表文字穿透）、沉浸式播放页与真实夸克 FLAC 播放/同步歌词全部正常，无 Shader/RenderEffect/崩溃。
- **Keystore 加密实测**：输入测试用 Auth Key 与目标地址后，`shared_prefs/mcloud_secrets.xml` 中只有 IV+密文，搜索不到明文；重启 App 后可用同一 Keystore 密钥解密并自动重试。
- **内嵌 tsnet 实测启动**：模拟器日志出现 `tsnet running state path .../files/tailnet/tailscaled.state`、`tsnet starting with hostname "mcloudmusic-android"`；使用故意无效的测试 key 时，控制面返回 `tailnet up: tsnet.Up: backend: invalid key: unable to validate API key`，App 正常显示错误且进程保持存活。
- 模拟器验证中发现并修复了两个真实 Android 兼容问题：
  1. `tsnet.Start()` 调用 Go `net.Interfaces()` 被 Android 拒绝（`netlinkrib: permission denied`）→ 通过 `android.go` 引入 `tailscale.com/feature/androidbin`，注册合成接口回退与 Android DNS/CA 支持。
  2. Tailscale `logpolicy` 在 Android 上找不到可写日志目录导致 panic → 启动前设置 `TS_LOGS_DIR`、`TMPDIR`、`XDG_CACHE_HOME`、`XDG_DATA_HOME` 到 App 私有目录并创建目录。

尚未由自动化验证（需要真实 Auth Key 与真机）：

- 用**有效** Tailscale Auth Key 完成 `tsnet.Up()`，并从模拟器/手机访问 Mac mini 的 `/api/health` 与音频流。
- 真实音频播放、后台播放服务通知、锁屏控制在具体 ROM 上的表现（不同厂商省电策略可能影响）。
- 真实手机上的 Android Keystore（模拟器已验证加密存储与解密重试）。

## 已知限制

- 当前 APK 仅打包 `arm64-v8a`；x86_64 模拟器需要重新以 `-target=android/arm64,android/amd64` 构建 AAR。
- 需要 Auth Key；尚未实现 Tailscale OAuth 交互登录/设备授权 UI。
- 夸克网盘直连使用非官方的消费者接口（参考 Tingyu MIT 实现），存在 Cookie 过期、接口变动和风控风险；网页登录界面与 Cookie 粘贴界面已实现，但本次自动化验收用调试版注入真实 Cookie 完成，未在模拟器里走完扫码登录；WebView 登录流程仍需真机复验。
- 夸克直连的本地索引为 App 内 JSON 缓存（元数据），不是全文/服务端索引；首次全量扫描需要 1 分钟左右（与本机网络和网盘目录规模有关），后续启动秒开。封面、歌词按需下载缓存；没有封面时使用设计占位图（尚未接入在线封面补全），没有 `.lrc` 时回退 LRCLIB。
- 直链过期自动刷新已实现（401/403/412 时刷新并重试），但长时间播放/跨网切换下的过期专项自动化尚未覆盖。
- 歌单、离线下载、Android Auto/Chromecast 尚未实现；原生端专辑详情、同步歌词、搜索与夸克来源已具备。
- 音频直连 mcloudmusic BFF 的原始流（如 FLAC），不转码；与 PWA 共用同一限制。
- Debug 签名仅用于开发验证，不适合直接分发；正式发布需要自己的 release keystore 与签名配置。
- 需要 mcloudmusic BFF 在线；只配置 Navidrome 直连地址时不会自动完成 Subsonic 鉴权（本原生客户端设计为复用 BFF）。
- 没有实现 iOS 版本；iOS 需要独立工程、Network Extension/签名与 App Store 评估。
