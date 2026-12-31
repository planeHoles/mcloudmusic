# mcloudmusic Android：把 Tailscale 真正装进 App

这是 mcloudmusic 的原生 Android 客户端（Kotlin + Jetpack Compose + Media3），与根目录的 PWA 共用同一套 Mac mini BFF / Navidrome 曲库。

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

### 关键代码

| 文件 | 作用 |
| --- | --- |
| `tailnet/tailnet.go` | Go 侧 `tsnet.Server` 启动、`tsnet.Dial`、回环 TCP 代理、状态 JSON；只暴露 `Start/Stop/Status/Version` 给 gomobile |
| `tailnet/tailnet_test.go` | target 规范化、502 响应单元测试 |
| `app/src/main/java/.../EncryptedSecretStore.kt` | Android Keystore AES-256-GCM 加密保存 Auth Key 与目标地址 |
| `SettingsStore.kt` | 加密凭据与 Control URL/节点名配置 |
| `PlayerConnection.kt` | Activity 侧 MediaController，把歌曲列表交给后台播放服务 |
| `PlaybackService.kt` | Media3 `MediaSessionService` + ExoPlayer 前台服务，负责后台播放、通知、锁屏控制 |
| `MCloudApi.kt` / `Models.kt` | 经回环代理访问 `/api/health`、`/api/home`、`/api/search` |
| `MainActivity.kt` | Compose UI：内嵌节点配置、状态、曲库、搜索、迷你播放器 |

## 安全设计

1. **Auth Key 不落明文**：用户输入后写入 `EncryptedSecretStore`；密钥由 Android Keystore 生成（AES-256-GCM，不可导出），SharedPreferences 只保存 IV + 密文。目标地址也以同样方式加密。
2. **不写日志、不进 Intent**：Auth Key 不打印、不通过 Intent 传递；保存后 UI 输入框清空，只显示「已保存」。
3. **密钥生命周期最短化**：`tsnet.Server.Up()` 成功后立即把 `Server.AuthKey` 清空；节点身份持久化在 App 私有目录 `filesDir/tailnet`，后续可复用节点状态。
4. **无系统 VPN**：Manifest 不声明 `BIND_VPN_SERVICE`，代码不实现 `VpnService`，不创建系统 VPN 配置。
5. **只监听回环**：Go 代理监听 `127.0.0.1:0`（系统分配随机端口），不监听 `0.0.0.0`；Android 侧代码只访问该回环地址。因 Android Network Security Config 对 IP 字面量放行不可靠，`base-config` 允许 cleartext，仅用于本机代理；Go 侧到 Mac mini 的流量由 tsnet 私网加密。
6. **禁止备份**：`allowBackup=false`、`fullBackupContent=false`、`dataExtractionRules` 排除备份/设备迁移。
7. **清除即删除**：设置页「清除密钥」会停止内嵌节点与播放服务、删除 Keystore 密钥、配置和 `filesDir/tailnet` 节点状态。已在 Tailscale 管理台注册的设备仍需在管理台手动撤销。

> Auth Key 是敏感凭据：不要提交到仓库、不要发到聊天里。建议使用短期、带标签的 key，并在不使用时撤销设备。

## 使用前提

- Android 8.0+（minSdk 26），当前 APK 内置 `arm64-v8a` 的 `libgojni.so`（现代 Android 手机）。
- Mac mini 上的 mcloudmusic BFF 正在运行，并通过 Tailscale Serve 暴露 `4580`（tailnet only）。
- 手机与 Mac mini 在同一 tailnet；新节点需要被 tailnet ACL 允许访问 Mac mini 的 `4580`。
- 一个 Tailscale Auth Key（在 Tailscale 管理台生成）。

## 构建

需要：

- Go 1.27+（`gomobile` 要求）
- JDK 17
- Android SDK：Platform 35、Build-Tools 35.0.0、Platform-Tools
- Android NDK（本次验证使用 r30 / `30.0.16248370`）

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

1. 在 Tailscale 管理台 → Settings → Keys 生成 Auth Key。
2. 打开 mcloudmusic，输入 Auth Key。
3. 输入 Mac mini 的 mcloudmusic 地址：`<mac-mini>.<tailnet>.ts.net:4580`（也可以是 Mac mini 的 `100.x.y.z:4580`）。
4. Control URL 可留空；使用 Headscale 时填写自建控制面。节点名称默认 `mcloudmusic-android`。
5. 点「启动内嵌 Tailscale」。首次会向控制面注册节点；成功后页面显示节点 IP、目标地址与回环代理，随后加载曲库。
6. 点歌曲或「播放整张」开始播放。Activity 退到后台后，Media3 前台服务继续播放；通知栏/锁屏提供播放控制。

设置页可替换 Auth Key、重启节点、停止节点或清除全部本地密钥/状态。

## 本地快速回归（无需手机、无需 Auth Key）

Debug 构建支持 `dev_local_bff` 启动参数：跳过 tsnet，直接访问经 `adb reverse` 映射到 Mac mini 的 BFF，用于快速验证真实曲库、真实音频播放和 UI。

```bash
adb reverse tcp:4580 tcp:4580
adb install -r ../artifacts/android/mcloudmusic-debug-0.2.4.apk
adb shell am start -n com.mcloudmusic.app/.MainActivity --ez dev_local_bff true
```

模拟器实测：真实曲库 1836 首 / 1433 张专辑 / 713 位艺术家加载成功；点「播放整张」后 MediaSession 为 `PLAYING`，position 约 3 秒、buffered 约 53 秒，无 ExoPlayer 错误。另用临时 Go live test 验证了反向代理对真实 BFF `/api/health`、`/api/home` 与 `/api/stream`（Range 64 KB FLAC）透传通过。因此 App 的 Media3 播放与 Go HTTP 代理本身均正常，剩余真机问题优先看 v0.2.3 错误卡片或手机端 tsnet/网络状态。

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
- Android JVM 单元测试 5/5 通过（BFF JSON 解析、health、tailnet 状态、专辑详情、同步歌词）。
- Debug APK 构建成功；`aapt2`/`apksigner` 审计：包名 `com.mcloudmusic.app`、minSdk 26、targetSdk 35、v2 调试签名、arm64-v8a 原生库、无任何 VPN 权限。
- **Android 16 arm64 模拟器实测启动成功**，界面正常渲染；通知权限流程正常，无崩溃。
- **真机反馈修复（v0.2.1）**：内嵌节点已上线但 mcloudmusic 无响应。根因是 Android Network Security Config 对 IP 字面量 `127.0.0.1` 的明文放行不可靠，导致 App 到本机回环代理的 HTTP 请求被系统拦截。已改为允许回环代理明文，并增加代理拨号 3 次重试、健康检查重试、`lastDialError` 透传与更明确的错误提示。v0.2.1 模拟器重新安装启动通过，真实 tailnet 请求待真机复验。
- **真机复验修复（v0.2.2）**：v0.2.1 在真机上已能到达 Mac mini，但返回 `HTTP 404: 404 page not found`。原因是原回环代理原样转发了 `Host: 127.0.0.1:<本地端口>`，而 Tailscale Serve 按 Mac mini 的 MagicDNS 主机名路由。v0.2.2 将回环代理改为 HTTP 反向代理（`httputil.ReverseProxy`），转发时把 `Host` 重写为目标的 `<mac-mini>.<tailnet>.ts.net:4580`；保留 Range/流式响应，并继续使用 tsnet.Dial 的 3 次重试。Go 代理单测覆盖 Host 重写与转发，v0.2.2 模拟器安装启动通过，待真机复验。
- **播放诊断（v0.2.3）**：真机已能刷出曲库，但点播无反应。v0.2.3 增加 MediaController 连接失败与 ExoPlayer `onPlayerError` 的可见错误卡片（含错误码和消息），便于定位是服务绑定、音频流、解码还是输出问题；待真机截图确认根因。
- **Android 模拟器播放仪器测试通过**：`./gradlew :app:connectedDebugAndroidTest` 在 Android 16 arm64 模拟器上运行 `PlaybackServiceTest` 通过。测试启动真实 `PlaybackService`、通过 `MediaController` 绑定、由 ExoPlayer 播放本机 `127.0.0.1` HTTP 服务器提供的带 Range 的 WAV 音频，断言 `isPlaying=true` 且播放位置前进。证明 Android Media3 播放栈、服务绑定、明文回环 HTTP 与 Range 播放可用；但**带真实有效 Auth Key 的 tsnet + Mac mini 真实 FLAC 端到端播放尚未在模拟器验证**（需要有效 Auth Key）。
- **模拟器真实 BFF/FLAC 播放通过（debug 直连）**：通过 `adb reverse` + `dev_local_bff` 加载真实曲库并播放真实 FLAC，MediaSession 状态 `PLAYING`、进度前进、缓冲正常、无 ExoPlayer 错误；Go 代理对真实 BFF 的 health/home/stream Range 透传也通过。该模式跳过 tsnet，用于把 App/Media3/HTTP 问题与 tsnet 问题分开定位。
- **v0.3.0 专辑选择 + 歌词显示（模拟器实测）**：首页精选封面/标题整块可点，打开专辑详情；新增「最近入云」横向专辑卡与搜索相关专辑卡。专辑详情含封面、艺术家、歌曲列表与「播放整张」；点歌曲行可播放。迷你播放器可点开「正在播放」，显示进度、上一首/播放暂停/下一首，并从 BFF `/api/lyrics/:id` 加载 Navidrome `getLyricsBySongId` 同步歌词，随播放时间高亮当前行；无歌词显示「这首歌暂无歌词」。系统返回键已接入专辑详情/正在播放页。模拟器实测：专辑卡→详情→点歌→迷你播放器→正在播放→歌词显示/高亮→系统返回，均通过。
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
- 曲库/搜索目前覆盖歌曲播放与搜索，专辑详情/歌单/离线下载/Android Auto/Chromecast 尚未实现。
- 音频直连 mcloudmusic BFF 的原始流（如 FLAC），不转码；与 PWA 共用同一限制。
- Debug 签名仅用于开发验证，不适合直接分发；正式发布需要自己的 release keystore 与签名配置。
- 需要 mcloudmusic BFF 在线；只配置 Navidrome 直连地址时不会自动完成 Subsonic 鉴权（本原生客户端设计为复用 BFF）。
- 没有实现 iOS 版本；iOS 需要独立工程、Network Extension/签名与 App Store 评估。
