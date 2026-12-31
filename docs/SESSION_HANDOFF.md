# mcloudmusic 会话交接文档

用途：把当前 Mac 会话的进度压缩成可移植上下文，供 DSH Go 蜂群里的手机端 Agent 接手。敏感信息（Auth Key、tailnet 域名、本机用户名、真实曲库明细）不写入本文。

## 1. 项目位置与仓库

- 工作目录：`mcloudmusic/`
- 私有仓库：`planeHoles/mcloudmusic`（private，`main`）
- 最新提交：`e5a3629`（本地 debug BFF harness）；播放错误诊断在 `2a7082e`
- APK 产物（不入 Git，已上传夸克网盘 /「安装包」）：
  - `mcloudmusic-debug-0.2.3.apk`：带播放器连接/播放错误卡片的真机测试版
  - `mcloudmusic-debug-0.2.4.apk`：本地 debug harness（`dev_local_bff`）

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

## 4. 本地快速验证命令（无需手机/无需 Auth Key）

```bash
cd mcloudmusic/android
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest   # 需要模拟器

# 真实 BFF/真实 FLAC 的 debug harness
adb reverse tcp:4580 tcp:4580
adb install -r ../artifacts/android/mcloudmusic-debug-0.2.4.apk
adb shell am start -n com.mcloudmusic.app/.MainActivity --ez dev_local_bff true
```

注意：`dev_local_bff` 仅 `BuildConfig.DEBUG` + 显式 Intent extra 生效，跳过 tsnet 直连 `127.0.0.1:4580`，用于把 App/Media3/HTTP 问题与 tsnet 问题分开定位。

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
