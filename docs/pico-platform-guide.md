# PICO（PSP）开发与分发平台手册

> 适用：PICO OS 6 / PICO Spatial SDK 6.3.x，Android/Kotlin + Compose 空间应用。
> 编写日期：2026-12-07。本文以本机 PICO Spatial SDK 6.3 文档快照、PICO 开发者平台公开文档和本项目实测为依据；查不到官方依据的结论明确标注“未确认”，不把推测写成事实。
>
> 标注约定：`[O#]` 官方在线文档，`[L#]` 本机 PICO SDK 6.3 文档快照，`[P#]` 本项目代码/配置，`[T#]` 已记录的实测，`[实测]` 未编号的本机检查，`[建议]` 工程建议（非平台承诺），`[未确认]` 未找到官方依据。

## 0. 先看结论

- **空间应用的基本单位是空间容器**：WindowContainer（Planar/Volumetric）和 Stage；默认容器在启动时自动打开，非默认容器必须显式 `openWindowContainer()`。[O2][O3][L3]
- **Shared Space 允许多应用/多窗口共存；打开 Stage 会切换到 Full Space，其他应用的窗口被隐藏到后台。** 这是“串流/全屏应用抢占空间”的根本机制。[O2][L4]
- **WindowContainer 有标准 Android 生命周期**：最小化触发 `ON_PAUSE → ON_STOP`，重新打开是 `ON_START → ON_RESUME`；关闭才 `ON_DESTROY`。[L1]
- **官方属性表里没有“置顶/常驻/保持前台可见”的普通应用开关。** 窗口可见性由系统空间/焦点管理；后台进程可能被回收，前台服务能保住进程但不保窗口。[L3][L1][T1][未确认]
- **通知分两条线**：本地 Android `NotificationManager`（本项目当前用法）和 PICO Push Pack（云端下发到通知中心，支持 `notification_heads_up` 横幅控制）。本地通知的 PICO 横幅策略没有公开文档，不能假设一定弹横幅。[O16][O17][T3][未确认]
- **分发有三条路**：pico-cli/ADB 本地安装（无商店审核）、PICO 商店（消费者/企业商店，审核 5–7 个工作日）、企业设备管理平台/企业商店定向部署。[O6][O8][O9][O15]
- **商店上架强制签名且要求签名一致；PICO 会在上传后做平台签名。** 当前项目只有 debug 签名配置，release 没有 signingConfig。[O10][O11][P1]
- **SDK 6.3.4 对应 PICO OS 6 v6.3 / API 35；低版本 SDK 可跑在高版本 OS，高版本 SDK 不能跑在低版本 OS。** 本项目 compile/min/target 均为 35，仅 arm64-v8a。[L5][L7][P1][P2]

---

## 1. 开发环境与工具链

### 1.1 版本基线

| 项 | 本项目/官方要求 | 来源 |
|---|---|---|
| PICO Spatial SDK BOM | `6.3.4`（本机 SDK 目录为 6.3） | [P2][L7] |
| PICO OS 运行时 | PICO OS 6 **v6.3**；SDK 6.3.4 不支持 v6.2 | [L5] |
| Spatial Plugin / Editor / Emulator | 与 SDK 的 `major.minor` 一致（6.3.x） | [L5][L8] |
| Android Studio | 2025.1.x 或更高，推荐 2026.1.4；也可用 CLI 不装 IDE | [L8][O5] |
| Android SDK Platform | API 35（Android 15）及 Sources for Android 35 | [L8] |
| 本项目 compileSdk / minSdk / targetSdk | `35 / 35 / 35` | [P1] |
| 构建工具 | AGP `8.13.2`，Kotlin `2.1.20`，Compose Compiler 插件 | [P2] |
| ABI | `arm64-v8a` | [P1] |
| macOS 要求 | macOS 14.0+、16GB 内存、40GB 磁盘、M1 Pro 或更高；Intel Mac 不支持 | [L8] |
| 本机 JDK | 使用 OpenJDK 21 执行 Gradle（`JAVA_HOME` 指向 openjdk@21） | [实测] |

说明：SDK 文档中 6.3.4 的 release notes 日期为 2026-12-02；本手册按 6.3.4 编写。[L7]

### 1.2 构建方式

```bash
cd psp-notification-pet

# Debug APK
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
  ./gradlew :app:assembleDebug --no-daemon

# 单元测试
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
  ./gradlew :app:testDebugUnitTest --no-daemon

# 从干净状态重打（发布/验收前推荐）
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home \
  ./gradlew :app:clean :app:assembleDebug --no-daemon
```

- Debug APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。[P1]
- Release buildType 存在，但本项目的 `app/build.gradle.kts` **没有 signingConfig**，`assembleRelease` 产物不会带可用发布签名；见第 3 节。[P1]
- 本项目使用 `com.pico.spatial:bom:6.3.4` 和 spatial core/ui/foundation/sense/tracking 模块；不要只升级 BOM 而不同步 Plugin/Editor 的 6.3.x。[P2][L5][L6]

### 1.3 pico-cli 命令面

pico-cli 是本地空间开发/设备工作流 CLI；下面是从官方命令参考和本机 `pico-cli --help` 归纳的常用面。[O6]

| 命令组 | 用途 | 常用子命令/示例 |
|---|---|---|
| `setup` / `doctor` | 用户级工具链/项目诊断 | `pico-cli doctor --project <dir> --format json` |
| `auth` | PICO 账号登录/状态/刷新/退出 | `pico-cli auth status`（具体 flags 以 help 为准） |
| `project` | 创建/检测/配置 Spatial 项目 | `pico-cli project create --sdk-type spatial --template planar --dir ...` |
| `emulator` | 模拟器生命周期 | `emulator install/create/start/stop/doctor/dump-logs` |
| `device` | 设备连接与信息 | `device list`、`device connect <ip:5555>`、`device info`、`device props` |
| `app` | 安装/启动/停止/卸载/崩溃监控 | `app install <apk> -r`、`app launch <pkg>`、`app info`、`app watch-crash <pkg>` |
| `files` | 设备文件推拉 | `files push/pull/ls/stat` |
| `log` | 读取 logcat | `log -b crash -n 200`、`app logcat` |
| `shell` | 一次性 shell | `pico-cli shell "dumpsys ..."` |
| `capture` | 截图/录屏/相机 | `capture screenshot -o shot.png`、`capture record -t 30 -o clip.mp4`、`capture screenshot --spatial --size 1920x1080` |
| `camera` | 独立相机移动/观察/追踪 | `camera move --text "..."`、`camera reset` |
| `interact` | 查询语义节点并执行动作 | `interact query --package <pkg>`、`interact act --package ...` |
| `perf` | 性能 trace | `perf record/query/inspect` |
| `scene-inspector` | 检查运行中的 Spatial ECS 场景 | `scene-inspector start/hierarchy/events` |
| `editor` | Spatial Editor 下载/打包 | `editor install/pack/start` |
| `app-function` | 真机 App Function（系统剪贴板/重置视角/免打扰等） | `app-function list`、`system status` |
| `url` / `workflow` / `accessibility` / `telemetry` / `update` | Web 应用、Workflow 包、空间无障碍、遥测、更新 | 以 `--help` 为准 |
| `adb`（隐藏组） | 原生 ADB 透传 | `adb connect/devices/forward/reverse/install/logcat/shell` |

补充：官方还提供独立的 **Release CLI**（准备发布配置、保存草稿、提交审核、查询状态）和 **Auth CLI**；它们不是 `pico-cli app install` 的本地安装链路。[O6]

### 1.4 设备连接（adb / Wi-Fi / hdc）

**官方链路是 ADB。** 步骤：

1. 头显开启 **开发者模式**：设置 > 通用 > 关于本机/关于，连续点击“软件版本”直到出现 Developer，进入后打开 **USB 调试**。[O7][L11]
2. USB 连接：`adb devices` 或 `pico-cli device list` 应能看到设备。[O6]
3. Wi-Fi 连接（同一局域网）：设备开启 USB 调试后，用 `pico-cli device connect <IP>:5555`；官方 quickstart 示例为 `pico-cli device connect 192.168.1.42:5555`。[O5]
4. 也可走隐藏 `pico-cli adb connect <IP>:5555` 或原生 `adb connect <IP>:5555`；日常优先用封装的 `device connect`。[O6]
5. 确认：`pico-cli device list --long`、`pico-cli device info`、`adb shell getprop ro.product.model`。[O6]

**hdc：未确认。** 本机 PICO SDK 6.3 文档和 PICO 官方开发者文档目前只描述 ADB/PDC 的 ADB 调试链路；没有找到 PICO OS 6 支持 hdc（HarmonyOS Device Connector）的官方说明。不要把 hdc 作为默认接入方式；如团队有 hdc 需求，先向 PICO 支持确认。[未确认]

**PDC（PICO Developer Center）工具**：官方 PC 端工具，集成 ADB 命令、实时预览、性能监控、截屏录屏；使用前同样需要开发者模式/USB 调试和 streaming service。注意 PDC 与 PICO Connect 可能互斥（PICO 4 Ultra / Space Pro 除外）；本项目的日常调试用 pico-cli/adb 即可。[O7][L11]

**本次只读检查**：2026-12-07 执行 `adb devices -l` 和 `pico-cli device list`，均未发现设备在线；未执行安装、重启、卸载或系统设置修改。[T5]

### 1.5 调试与日志

| 目的 | 命令/位置 | 来源 |
|---|---|---|
| 崩溃/异常 | `pico-cli app watch-crash <pkg> --start`；`pico-cli log -b crash -n 200` | [O6] |
| 实时日志 | `pico-cli app logcat <pkg>` 或 `pico-cli log`；原生 `adb logcat` | [O6] |
| 设备信息 | `pico-cli device info`、`device props`、`pico-cli shell "getprop ..."` | [O6] |
| 应用状态 | `pico-cli app info <pkg>`、`pico-cli app list` | [O6] |
| 截图/录屏 | `pico-cli capture screenshot -o ...`、`capture record -t 30 -o ...`；空间截图需 `--spatial --size` | [O6] |
| 性能 | `pico-cli perf record/query/inspect`；PDC 性能监控 | [O6][O7] |
| 场景/ECS | `pico-cli scene-inspector start/hierarchy/events` | [O6] |
| PDC 日志 | macOS：`~/Library/Application Support/PICO Developer Center/logs`；Streaming Service 另有目录 | [L11] |
| HMD 日志 | `adb shell setprop persist.log.tag D` 后 `adb pull data/logs`；PICO 4 Ultra / Space Pro 跳过 setprop | [L11] |
| 语义 UI 调试 | `pico-cli interact query --package <pkg>`；需要应用提供语义节点 | [O6] |

注意：`pico-cli app launch` 只等待进程创建，不保证 UI 已就绪；UI 自动化前要自行轮询。[O6]

---

## 2. 平台能力与边界

### 2.1 空间容器模型：WindowContainer 与 Stage

- 空间应用由 **SpatialApplication** 启动，`mainApp(SpatialAppScope)` 是入口；所有空间容器在 `mainApp` 中声明。[L6]
- **WindowContainer**：有明确空间边界的容器，超出边界的内容会被裁剪；分 **Planar**（2D 为主，适合传统 Android/Compose）和 **Volumetric**（可容纳更大 3D 内容）。[O2][L4]
- **Stage**：无明确边界，适合大场景/沉浸式 3D；打开 Stage 会进入 Full Space。[O2][L4]
- 默认容器：启动时自动打开，在 `AndroidManifest.xml` 里用 `pico.spatial.windowcontainer.*` 配置，并在 `DefaultWindowContainer {}` 中声明内容。[O3][L3]
- 非默认容器：在 `mainApp` 的 DSL 中声明，通常还要在 Manifest 注册 Activity；**不会自动打开**，要显式 `openWindowContainer(id, tag, bundle)`。[O3][L3][L2]
- 一个应用可以打开多个 WindowContainer；同一 `id` + `tag` 为复用模式（把已有窗口带到前台），`tag == null` 为新建模式。[L2]
- 关闭：`closeWindowContainer()` 关当前，`closeWindowContainer(id)` 关同名全部，`closeWindowContainer(id, tag)` 关指定实例。[L2]

### 2.2 Shared Space 与 Full Space

| 空间状态 | 定义 | 关键行为 | 来源 |
|---|---|---|---|
| Shared Space | 空间可被多个应用同时使用，支持多应用协作与多窗口 | 只支持 Planar/Volumetric WindowContainer；普通 Android 应用只能运行在此状态 | [O2][L4][L9] |
| Full Space | 空间由单个应用独占 | 打开 Stage 时进入；其他应用窗口被隐藏到后台；同一应用可同时放一个 Stage 和多个 WindowContainer | [O2][L4] |

- 状态切换由容器决定：打开 WindowContainer 仍是 Shared；打开 Stage 切到 Full；关闭 Stage 回到 Shared。[O2][L4]
- Full Space 的沉浸风格支持 Mixed / Progressive / Full（Stage 的 `style` / `immersion` 参数）；Shared Space 保持对现实环境或虚拟环境的可见性。[O2][L9]
- 设计含义：**任何会打开 Stage 或系统全屏应用的操作，都可能把别的应用的窗口隐藏**；这是系统级空间状态，不是普通窗口的 Z-order 问题。[O2]

### 2.3 WindowContainer 生命周期与状态

官方定义（本地 SDK 6.3 文档）：[L1]

| 事件 | 含义 |
|---|---|
| `ON_CREATE` | 容器已创建但不可见；首次打开触发，重开不会重复 |
| `ON_START` | 容器已启动、对用户可见，但未必进入可交互前台 |
| `ON_RESUME` | 进入前台，可交互 |
| `ON_PAUSE` | 仍可见但失去焦点；最小化/关闭前触发 |
| `ON_STOP` | 完全不可见；最小化/关闭时触发 |
| `ON_DESTROY` | 容器即将销毁；关闭时触发 |

典型序列：[L1]

```text
启动：CREATE → START → RESUME
最小化：PAUSE → STOP
从后台重新打开：START → RESUME
关闭：PAUSE → STOP → DESTROY
```

状态 API：`isFocused`（有焦点）、`isOnstage`（完整在视口内且未被遮挡）、`isSighted`（任意部分进入视口）。事件包括 `ON_FOCUSED/ON_UNFOCUSED`、`ON_STAGED/ON_UNSTAGED`、`ON_SIGHTED/ON_UNSIGHTED`。[L1]

### 2.4 多窗口、常驻与置顶

- **多窗口：支持。** 应用可声明并打开一个或多个 WindowContainer；默认容器 + 非默认容器可以同时存在。[O2][O3][L2]
- **常驻/置顶：官方属性表没有提供普通应用的“always on top / keep visible / persistent”属性。** Planar/Volumetric 的属性集中在 id、form、size、resize、worldScale、captionbar、materialbackground、volumealignment 等；没有“保持在其他应用之上”的开关。[L3]
- 容器可见性由系统空间/焦点管理：最小化 → `ON_STOP`；被其他容器遮挡 → `ON_UNSTAGED`；完全离开视口 → `ON_UNSIGHTED`。[L1]
- **结论：普通第三方 Spatial 应用不能依赖窗口常驻或置顶。** 是否有系统签名/企业白名单例外，公开文档未说明：**未确认**。需要“一直可见”的产品，应改用系统通知/前台服务/重新拉起，而不是和窗口管理器对抗。[L3][L1][T1][未确认]

### 2.5 通知、角标、前台服务与后台限制

**本地 Android 通知**（本项目当前用法）：

- 需要 `POST_NOTIFICATIONS` 运行时权限（Android 13+；本项目 target/compile 35），以及 `NotificationChannel`。[P3][O20]
- 通知渠道的重要性由应用设置；`IMPORTANCE_HIGH` 只表达应用意图，最终是否显示横幅/提示由系统 UI 决定。[O20][T3]
- 本项目实测：应用在后台时 `NotificationManager` 能成功发出通知，`dumpsys notification` 能看到标题/正文；但 PICO 系统只短暂显示 `SystemUITipArea`（约 6 秒），之后没有稳定横幅；设备休眠时截图全黑，无法把“横幅”当作可靠交互。[T3]
- **PICO 对本地 Android 通知的横幅/角标展示策略没有查到公开开发者文档：未确认。** 不要假设 `IMPORTANCE_HIGH` 一定弹 heads-up。[T3][未确认]

**PICO Push Pack**（官方云端推送）：

- 从云端向设备推送“通知”或“消息”；通知显示在系统通知中心，点击可打开 App/跳转页面/打开网页。[O16]
- 需要：在 PICO 开发者平台为目标应用启用 Push 服务、接入 Platform Service SDK、获取 Push Token、服务端调用 REST API；测试阶段每个应用每天最多向 1000 台设备推送测试通知。[O16]
- 通知结构支持 `notification_heads_up`：`0` 不弹横幅、`1` 始终弹、`2` 应用在前台时不弹。[O17]
- 如果产品需要“服务端主动推送 + 可控横幅”，Push Pack 是官方路径；本项目当前的本地通知不是 Push Pack，不能直接使用这个字段。[O16][O17][P5]

**角标**：

- PICO 应用图标设计规范明确建议避免在图标上叠加角标/横幅，且禁止覆盖图标顶部；分层图标上架时需要 1024×1024 的背景层+主体层（最多三层）。[O18]
- **系统级应用角标（badge）能力没有查到公开开发者文档：未确认。** 本项目用的是应用内自绘未读角标，不是系统角标。[P5][未确认]

**前台服务与后台限制**：

- Android 前台服务需要 `FOREGROUND_SERVICE`（以及类型权限，本项目为 `FOREGROUND_SERVICE_DATA_SYNC`），并调用 `startForeground`；Android 15 对 FGS 类型/启动时机有额外限制。[P3][O20]
- 本项目实测：切到全屏视频/串流后，没有 FGS 时进程会被杀（`running:false`）；加上 `PetForegroundService` 后进程与 SSE 能存活，但 WindowContainer 仍然不可见（窗口是 `v=false`，不是进程问题）。[T1][P5]
- **FGS 保的是进程，不是窗口。** 需要可见性时用通知/重新打开容器，而不是指望 FGS 让窗口常驻。[T1][L1]
- PICO 对普通后台进程的回收策略没有公开的逐条文档：**未确认**；以实测和 Android 15 后台限制为准，设计上假设“后台可能被杀”。[T1][O20][未确认]

---

## 3. 打包与签名

### 3.1 Debug 与 Release

| 项 | Debug | Release（本项目现状） |
|---|---|---|
| 签名 | Android 默认 debug keystore | `app/build.gradle.kts` 没有 signingConfig；产物无有效发布签名 |
| 调试 | debuggable；可直接 `adb install` | 不应带调试钩子；需显式配置 release keystore |
| 混淆/压缩 | 默认不启用（本项目） | `isMinifyEnabled=false`（本项目）；可按需开启 |
| 用途 | 开发、联调、内部分发 | 商店/企业分发；必须签名且证书一致 |
| 来源 | [P1][O21] | [P1][O10][O11] |

当前项目的 release 只有 buildType，没有 `signingConfigs`；如果直接 `assembleRelease`，得到的是未签名/不可直接安装的包。正式分发前必须补齐 release 签名配置。[P1]

### 3.2 Keystore、签名一致性与平台签名

- PICO 要求所有发布版本必须签名；Android 用数字证书验证开发者身份。[O11]
- **同一应用的所有后续版本必须使用同一证书签名**；更换签名需联系 PICO 支持。上传时 PICO 会检查包名、版本号递增、签名一致。[O10][O11]
- 上传后 PICO 会对应用做**平台签名**，仅用于平台分发标识；开发者仍需提供自己的发布签名。[O11]
- 不要使用 `android:sharedUserId`（可能数据泄露）；PICO 商店上架前会检查。[O11]
- 建议：release keystore 离线/密钥管理保存，CI 只注入加密后的 keystore 与口令；不要提交到仓库。[O11][O21]

### 3.3 SDK 版本、minSdk/targetSdk 与 arm64

- PICO Spatial SDK 6.3.4 对应 PICO OS 6 **v6.3**；运行时版本必须 ≥ SDK 版本；高版本 SDK 构建的 APK 不能跑在低版本 OS。[L5]
- 本项目 `compileSdk=35, minSdk=35, targetSdk=35`；这是 PICO Spatial 6.3/Android 15 的基线。[P1][L8]
- 商店上传的通用规则（官方上传页）：
  - 自 2025-10-20 起，首次提交和更新都必须为 **64 位**；本项目 `abiFilters arm64-v8a`。[O10][P1]
  - 上传 APK ≤ 3GB；包名、签名一致；非首次上传 versionCode 必须高于所有渠道已存在版本。[O10]
  - 消费者商店选设备时，若包含 PICO 4/Neo3，`minSdkVersion` 必须为 29；若仅 PICO 4 Ultra，则 ≤34。企业商店对 PICO 4E/Neo3 Pro/Neo3 Eye 也有 minSdk=29 的规则。[O10]
- **注意（重要）**：上述 minSdk 规则是商店上传页面对设备选择的通用规则；本项目当前 `minSdk=35`，按该规则既不是 PICO 4/Neo3 所需的 29，也不是“仅 Ultra”所需的 ≤34。本项目/官方 6.3 开发基线是 PICO OS 6 v6.3/API 35，这是否走不同的设备/渠道准入规则，必须在 PICO 开发者平台上架后台核对：**未确认**。在确认前，不要把“这个 debug APK 能装到开发机”等同于“这个 APK 能满足商店设备/minSdk 规则”。[O10][L5][P1][未确认]
- PXRC 还要求 `targetSdkVersion >= 23`（本项目 35 满足）；消费者商店只支持 64 位。[O14][P1]

---

## 4. 分发三条路

### 4.1 总览

| 维度 | pico-cli / ADB 本地安装 | PICO 商店（消费者/企业商店） | 企业设备管理 / 企业商店定向 |
|---|---|---|---|
| 前置资质 | 头显开发者模式 + USB 调试；USB 或同 Wi-Fi | 开发者账号 + 组织 + 主体资质；企业开发者另需对公验证 | 企业开发者组织 + 企业设备；Business Manager 企业账号 |
| 账号/实名 | 不需要 PICO 商店账号；仅设备 ADB | 需要；中国大陆手机号注册，个人/企业主体资质；中国大陆应用信息需真实主体、统一社会信用代码、中文隐私政策 | 企业主体资质 + 对公验证；企业邮箱账号；具体合同/开通以商务为准 |
| 审核 | 无商店审核 | 5–7 个工作日（组织资质约 1 个工作日） | 走企业商店/应用提交流程，通常同 5–7 个工作日；企业侧部署由管理员操作 |
| 签名 | Debug/Release 均可，APK 必须签名 | 发布版必须用 release 证书；同应用证书一致；PICO 平台签名 | 同商店；企业渠道同样要求签名一致 |
| 安装体验 | `adb install -r` / `pico-cli app install -r`；未上架应用可能在“未知来源”里显示为 Android 图标 | 用户在 PICO 商店购买/下载；测试渠道用户可在资源库看到测试版 | 企业设备通过 Business Manager 批量导入/配置/内容部署；可自定义主界面 |
| 私有分发 | 可以（逐台/本地，无中心管理） | 消费者商店正式应用是公开的；测试渠道仅测试用户；企业商店面向企业用户 | 可以（企业受控设备/内容部署）；具体白名单/可见性以企业平台为准 |
| 来源 | [O5][O6][L12] | [O8][O9][O10][O11][O13][O14] | [O8][O15][O13] |

### 4.2 pico-cli / ADB 直接分发

**适合**：开发联调、内部验收、单台/少量设备、无商店审核的私有测试。

- 前置：开发者模式 + USB 调试；USB 直连或同一 Wi-Fi；APK 已签名。官方 quickstart 的部署命令是 `pico-cli device connect <ip>:5555` → `device list/info` → `app install <apk>` → `app launch <pkg>` → `watch-crash`。[O5]
- 安装：`pico-cli app install ./app/build/outputs/apk/debug/app-debug.apk -r`，或原生 `adb install -r ...`。[O6]
- 安装侧体验：未在 PICO 商店上架的 APK 安装后，可能在资源库的 **Unknown Source / 未知来源** 里显示为 Android 图标 + 包名；前提是 Manifest 保留 `android.intent.category.LAUNCHER`。[L12]
- 账号/实名/审核：不需要商店账号、实名或审核；没有中心化分发/自动更新。[O5][L12]
- 私有性：可以私有（只在目标设备上），但每台设备要单独安装/授权；不是企业级 MDM。[O5][L12]
- 签名：debug 签名可用于本地安装；若要长期覆盖升级，保持同一证书（debug 或 release）更稳妥。[O11][O21]

### 4.3 PICO 商店上架

**渠道**：PICO 消费者商店（中国大陆/非中国大陆）、PICO 企业商店（中国大陆/非中国大陆）、测试渠道 Alpha/Beta/Release Candidate。[O8]

**前置资质与账号**：

- 注册 PICO 开发者账号；中国大陆目前仅支持手机号注册。[O13]
- 创建组织；个人开发者做主体资质认证；企业开发者做主体资质 + 对公验证（对公认证用于商业化行为）。组织资质审核约 **1 个工作日**。[O13][O12]
- 创建应用：应用名称查重；未正确注册的应用无法在 PICO 设备上调试/安装（官方原文）。[O12]
- 中国大陆商店应用信息需包含真实主体信息、统一社会信用代码（如有）、中文隐私政策等。[O19]

**上传与审核**：

1. 上传构建到目标渠道；APK ≤3GB；包名一致；签名一致；versionCode 递增；64 位；选择支持设备和应用类型。[O10]
2. 编辑应用信息、版本介绍、特性、OBB/资源文件；应用加固可选（开启后不可改）。[O10]
3. 创建正式应用提交版本；填写测试账号、审核备注、审核附件；提交审核。[O9]
4. PICO 在 **5–7 个工作日**内完成审核；期间可能邮件通知；可在提交界面看状态。[O9]
5. 审核通过后按发布类型上线：
   - 企业商店首次发布只能选“审核通过后，尽快发布”。
   - 中国大陆消费者商店首次发布的定期发布只能选周四（UTC+8）10:00；PICO 商店每周四为标准发布日。[O9]
6. 测试渠道 Alpha/Beta/RC 可邀请测试用户；测试用户可在头显资源库查看/更新测试版本。[O8]

**PXRC 审核**：应用信息、应用内容、应用功能三类；功能审核按每个上传版本进行，结束后给审核报告；不满足标准会被拒绝。常见硬性项包括 64 位、安装/图标/无崩溃、性能帧率、系统功能、权限最小化、targetSdk≥23、安全区、设备输入、手势/MR（若支持）、IAP 必须走 PICO 内购、不得依赖 Firebase/OneSignal 等第三方服务导致中断。[O14]

**签名**：发布版必须签名；所有更新证书一致；PICO 上传后做平台签名；不要 `sharedUserId`。[O11][O10]

**安装侧体验**：用户通过 PICO 商店/账号购买或下载；正式应用公开可见；测试渠道仅测试用户可见；企业商店面向企业用户。[O8][O9]

**私有分发**：

- 消费者商店的“正式应用”按定义是公开上架的，不适合私有。[O9]
- 测试渠道是受限测试用户，不是长期私有分发。[O8]
- 企业商店 + 企业设备管理是官方的企业/受控分发路径（见 4.4）。[O8][O15]
- 消费者商店是否支持“不公开/Unlisted 私有上架”：**未确认**，公开文档未说明。[未确认]

### 4.4 企业/内部定向分发

**官方组成**：

- PICO 企业商店渠道：面向企业用户分发应用；分中国大陆/非中国大陆两个渠道。[O8]
- PICO 企业设备管理平台（Business Manager）：批量设备导入、设备状态/远程操作、设备配置、内容部署、主界面设置、应用/文件/大空间地图内容管理、团队/角色/权限、用户日志。[O15]

**前置资质与账号**：

- 企业开发者账号 + 组织 + 主体资质 + 对公验证（官方账号文档）。[O13]
- 企业设备（上传页列出的企业商店支持设备：PICO 4 Ultra E、PICO 4E、PICO Neo3、Neo3 Eye、Neo3 Pro、Neo2、Neo2 Lite 等）。[O10]
- Business Manager 使用企业邮箱注册的 PICO 账号/企业组织；具体开通、合同、设备批量导入流程以 PICO 企业服务为准。[O15][未确认]

**审核/签名/安装**：

- 应用走企业商店渠道的应用提交流程；通用审核周期 5–7 个工作日；企业商店首次发布只能“尽快发布”。[O8][O9]
- 签名要求与商店一致：release 签名、同应用证书一致、64 位、平台签名。[O10][O11]
- 安装侧：企业设备通过 Business Manager 批量导入/配置，内容部署到设备或设备组；可自定义主界面；可远程管理。具体用户是否需要企业账号、设备白名单/同组织限制，公开页未逐条说明：**未确认**。[O15][未确认]

**私有分发**：

- 可以做到企业受控分发：企业商店面向企业用户，Business Manager 支持内容部署/设备组，不进入消费者商店公开列表。[O8][O15]
- 具体“私有/不公开”的可见性范围、企业商店审核细则、设备白名单机制需要企业服务/商务确认：**未确认**。[未确认]

---

## 5. 本项目踩过的坑 → 平台机制

| 现象 | 平台机制/成因 | 官方推荐/本项目做法 | 来源 |
|---|---|---|---|
| 切到别的应用后宠物窗口消失 | WindowContainer 最小化触发 `ON_PAUSE → ON_STOP`，窗口完全不可见；系统空间/焦点管理，不是应用主动隐藏；没有普通应用置顶/常驻属性 | 接受窗口生命周期；用系统通知/FGS/重新打开容器，不尝试保窗口常驻 | [L1][L3][T1] |
| 切到 TikTok/串流全屏后进程也没了 | 后台进程被系统回收；无 FGS 时更明显；FGS 可保进程但不保窗口 | 加 `PetForegroundService`（dataSync）保 SSE/进程；窗口不可见是预期；通知/点击回宠物 | [T1][P5][O20] |
| 串流/全屏应用抢占空间，宠物被隐藏 | 打开 Stage/全屏应用会进入 Full Space，系统把其他应用窗口隐藏到后台 | 不在全屏时和系统争窗口；用系统通知承载提醒；用户点通知回宠物 | [O2][L4][T2] |
| 系统通知没有稳定横幅 | 本地 Android 通知最终呈现由 PICO 系统 UI 决定；公开文档没有本地通知 heads-up 策略；实测只有短暂 `SystemUITipArea` | 不依赖横幅；用通知中心 + 应用内气泡；需要云端推送时用 Push Pack 的 `notification_heads_up` | [T3][O16][O17][未确认] |
| SSE 在设备上连不上 | 设备上的 `127.0.0.1` 是头显自身，不是 Mac；需要 `adb reverse tcp:8787 tcp:8787` 或局域网 IP；token 要匹配 | 开发期用 `adb reverse`；发布版用 HTTPS/公网服务；token 不写日志，使用短寿命凭证 | [T4][P5][建议] |
| 应用在资源库不显示 | 未上架 APK 可能显示在 Unknown Source；Manifest 缺少 LAUNCHER 或第三方 SDK 篡改 | 保留 MAIN/LAUNCHER；上架走正式渠道；安装后用 `app list`/资源库确认 | [L12][O6] |
| 后台被系统杀掉/SSE 断开 | Android 后台限制 + PICO 进程管理；无 FGS 更易被杀；PICO 具体回收策略未公开 | FGS + 重连 + 持久化；不要依赖长连接永远存活；通知驱动 | [T1][O20][未确认] |

### 5.1 关键实测记录（摘要）

- **T1 窗口/进程**：2026-12-06，切到 TikTok 全屏后，无 FGS 时 `pico-cli app info` 显示 `running:false`，SSE 订阅为 0；加 `PetForegroundService` 后进程与 SSE 保持，但窗口容器 `v=false`，窗口仍不可见。结论：FGS 保进程，不保窗口。[T1]
- **T2 串流/全屏**：PICO Connect/串流桌面/全屏视频占用空间时，宠物 WindowContainer 退到不可见；系统通知仍能发出。结论：Full Space/系统全屏会隐藏其他应用窗口。[T2][O2]
- **T3 通知**：后台收到真实微信消息时，`dumpsys notification` 能看到 `微信 · N 条新消息`；PICO `SystemUITipArea` 仅短暂可见（一次约 02:42:27–02:42:33），之后没有稳定横幅；设备休眠后截图全黑。结论：本地通知存在，但横幅不可依赖。[T3]
- **T4 SSE**：开发期用 `adb reverse tcp:8787 tcp:8787` 把 Mac 的通知桥接到头显；应用连接 `127.0.0.1:8787`，token 通过 query 传入；`/health` 可看 subscribers/last_rec_id。结论：这是项目链路，不是 PICO 平台内置能力。[T4][P5]
- **T5 只读检查**：2026-12-07 `adb devices -l` 与 `pico-cli device list` 无设备在线；未安装、未重启、未改设置。[T5]

---

## 6. 长期开发建议清单

> 以下是工程建议（非平台承诺）；涉及平台约束的条目已标注来源。

1. **锁定版本矩阵**：SDK BOM 6.3.4 + Plugin/Editor/Emulator 6.3.x + PICO OS 6 v6.3 + API 35；升级时同时验证运行时兼容（高 SDK 不能跑低 OS）。[L5][L7]
2. **证书保管**：release keystore 离线/密钥管理，CI 注入；同一应用所有版本同一证书；备份证书与口令；不要把 keystore 提交仓库。[O11][O21]
3. **CI**：每次提交跑 `assembleDebug`、`testDebugUnitTest`、静态检查；产物记录 SHA-256、versionCode、SDK/AGP/Kotlin 版本；用 pico-cli 做设备冒烟（install/launch/watch-crash/capture）。[P1][O6]
4. **灰度**：先用测试渠道 Alpha/Beta/RC 或企业设备组，再上消费者商店；商店审核按版本进行，准备好回滚版本与 versionCode 递增。[O8][O9][O10]
5. **崩溃与日志**：`pico-cli app watch-crash` + `logcat` + PDC 日志；上线前定义日志脱敏（token、账号、消息内容）；不要把敏感信息写入 logcat。[O6][L11]
6. **推送策略**：需要服务端主动通知时用 Push Pack（Push Token + REST + `notification_heads_up`）；本地通知只作为前台/即时提醒，不保证横幅。[O16][O17]
7. **后台策略**：接受“窗口会隐藏、进程可能被杀”；用 FGS 保必要的同步/长连接，用通知/点击重新打开容器；不要设计“永久置顶窗口”。[L1][L3][T1][O20]
8. **空间状态测试**：至少覆盖 Shared Space、Full Space（Stage/全屏串流）、Home/最小化/重新打开、窗口被遮挡/离开视口；用 `isFocused/isOnstage/isSighted` 做状态驱动，而不是假设窗口一直可见。[L1][O2]
9. **合规与隐私**：中国大陆上架准备真实主体信息/统一社会信用代码/中文隐私政策；权限最小化；不要 `sharedUserId`；IAP 走 PICO 内购；不要依赖 Firebase/OneSignal 等第三方服务导致功能中断（PXRC）。[O14][O19][O11]
10. **可复用调试脚本**：把 `device connect`、`adb reverse`、`app install/launch/watch-crash`、`capture`、`log`、`dumpsys` 封装到 `scripts/`；脚本只操作本项目包名，不对其他应用做 force-stop/卸载/系统设置修改。[O6][建议]
11. **图标/品牌**：PICO 应用图标建议分层（1024×1024 背景+主体，最多三层），避免角标覆盖顶部；系统角标能力未确认，未读状态优先应用内展示。[O18][未确认]
    - 本项目现状：launcher 图标是 adaptive icon（`ic_launcher_bubble` + 红色“1”角标），不是商店要求的分层 1024 图标；上架前需要补分层资源，且官方规范不建议角标覆盖顶部。[P3][O18]
12. **版本发布纪律**：包名、签名、versionCode 三者保持一致；每次更新写 release note；提前预留 5–7 个工作日审核 + PXRC 修复时间。[O9][O10][O14]

---

## 7. 来源与未确认项

### 7.1 官方在线文档

- [O1] PICO Spatial SDK 文档入口：https://developer-cn.picoxr.com/document/spatial-sdk/
- [O2] 了解空间容器 & 空间状态：https://developer-cn.picoxr.com/document/spatial-sdk/learn-about-spatial-containers-and-space-states/
- [O3] 声明 WindowContainer：https://developer-cn.picoxr.com/document/spatial-sdk/register-window-containers/
- [O4] 准备开发环境：https://developer-cn.picoxr.com/document/spatial-sdk/set-up-development-environment/
- [O5] PICO CLI 创建第一个 Spatial 应用（含设备/Wi-Fi 步骤）：https://developer-cn.picoxr.com/document/pico-cli/quickstart-spatial/
- [O6] PICO CLI 命令参考：https://developer-cn.picoxr.com/document/pico-cli/command-reference/
- [O7] PICO 开发者中心（PDC）概览：https://developer-cn.picoxr.com/document/unreal/pdc-tool/
- [O8] 分发渠道类型：https://developer-cn.picoxr.com/document/distribute/channel-types/
- [O9] 发布正式应用（审核 5–7 工作日、发布类型/时间）：https://developer-cn.picoxr.com/document/distribute/formal-app/
- [O10] 上传版本（64 位、≤3GB、包名/签名/versionCode、minSdk 规则）：https://developer-cn.picoxr.com/document/distribute/upload-a-build/
- [O11] 关于应用签名（签名一致、平台签名、sharedUserId）：https://developer-cn.picoxr.com/document/distribute/sign-your-app/
- [O12] 应用分发概览：https://developer-cn.picoxr.com/document/distribute/app-distribution-overview/
- [O13] 创建开发者账号、组织和应用（个人/企业资质、对公验证）：https://developer-cn.picoxr.com/document/unity/create-a-developer-account-organization-and-app/
- [O14] PICO XR 检查（PXRC）：https://developer-cn.picoxr.com/document/distribute/app-review-overview/
- [O15] PICO 企业设备管理平台（Business Manager）：https://business.picoxr.com/software/business-manager
- [O16] 使用 Push Pack 推送通知/消息：https://developer-cn.picoxr.com/document/platform_service/push-notifications-or-messages-using-the-sdk/
- [O17] Push Pack 服务端 API（notification_heads_up 0/1/2）：https://developer-cn.picoxr.com/reference/platform_service_server/latest/push-notifications-or-massages/
- [O18] PICO 应用图标与分层设计：https://developer-cn.picoxr.com/document/spatial-design/app-icon/
- [O19] PICO 开发者平台使用条款（中国大陆真实主体/信用代码/隐私政策）：https://developer-cn.picoxr.com/terms/
- [O20] Android 通知/前台服务：https://developer.android.com/develop/ui/views/notifications/notification-permission ；https://developer.android.com/develop/background-work/services/fgs ；https://developer.android.com/develop/background-work/services/fgs/service-types
- [O21] Android 应用签名：https://developer.android.com/studio/publish/app-signing

### 7.2 本地 PICO Spatial SDK 6.3 文档

路径根：`<PICO_HOME>/6.3/agent-vault/spatial/documentation/`

- [L1] `spatial-sdk_spatial-container_manage-windowcontainers_manage-the-lifecycle-and-state-of-a-windowcontainer.md`（容器生命周期/状态）
- [L2] `spatial-sdk_spatial-container_manage-windowcontainers_open-or-close-a-windowcontainer.md`（打开/关闭/tag/reuse）
- [L3] `spatial-sdk_spatial-container_manage-windowcontainers_declare-a-windowcontainer.md`（属性表/默认与非默认）
- [L4] `spatial-sdk_spatial-container_understand-spatial-containers-&-space-state.md`（容器/空间状态）
- [L5] `spatial-sdk_quickstart_create-and-run-a-spatial-project.md`（SDK 版本/兼容性/API 35）
- [L6] `spatial-sdk_project-structure-and-dependency-configuration.md`（SpatialApplication/mainApp/依赖）
- [L7] `spatial-sdk_release-notes.md`（6.3.4 release notes）
- [L8] `spatial-sdk_quickstart_set-up-the-development-environment.md`（Android Studio/API 35/macOS 要求）
- [L9] `spatial-design_space-status.md`（Shared/Full Space 设计）
- [L11] `unity-getting-started_developer-tools_pico-developer-center_pico-developer-center-quickstart.md`（PDC/开发者模式/日志路径）
- [L12] `unity-pico-xr_faqs_why-don't-the-apps-installed-on-the-device-appear-in-the-library's-app-list.md`（Unknown Source/LAUNCHER）

### 7.3 本项目代码/配置

- [P1] `app/build.gradle.kts`：applicationId `com.ericshpy.maogepao`，compile/min/target 35，arm64-v8a，release 无 signingConfig。
- [P2] `gradle/libs.versions.toml`：Spatial BOM 6.3.4，AGP 8.13.2，Kotlin 2.1.20。
- [P3] `app/src/main/AndroidManifest.xml`：label 冒泡、bubble 图标、WindowContainer metadata、FGS、POST_NOTIFICATIONS/INTERNET 权限。
- [P5] `NotificationRepository.kt` / `SpatialApplication.kt` / `PetForegroundService.kt` / `SystemNotificationPublisher.kt`：SSE、FGS、通知、可见性。
- [实测] 本机构建使用 `JAVA_HOME=/opt/homebrew/opt/openjdk@21/...`。

### 7.4 实测记录

- [T1] 2026-12-06：切全屏视频后无 FGS 进程被杀；加 FGS 后进程/SSE 存活，窗口 `v=false`。
- [T2] 2026-12-06：PICO Connect/串流桌面/全屏视频占用空间时，宠物窗口不可见；系统通知仍可发出。
- [T3] 2026-12-06：后台真实微信消息 → `dumpsys notification` 有通知；`SystemUITipArea` 约 6 秒后消失；休眠截图全黑。
- [T4] 2026-12-06：`adb reverse tcp:8787 tcp:8787` + 本地桥接 `/health` 验证 SSE；token query。
- [T5] 2026-12-07：`adb devices -l` / `pico-cli device list` 无设备；只读检查，未安装/重启/改设置。

### 7.5 未确认清单

- hdc 是否可用于 PICO OS 6 调试：[未确认]（官方文档只写 ADB/PDC）。
- 普通第三方应用是否存在窗口置顶/常驻/白名单例外：[未确认]。
- PICO 本地 Android 通知的 heads-up/角标展示策略：[未确认]（Push Pack 有 `notification_heads_up`，本地通知没有对应公开字段）。
- 消费者商店是否支持不公开/Unlisted 私有上架：[未确认]。
- PICO 企业商店/企业设备管理的具体开通、设备白名单、应用可见性、审核 SLA：[未确认]（官方只说明企业商店/内容部署能力）。
- PICO Spatial 应用在商店的可用设备与 minSdk 例外：[未确认]（上传页通用规则与 Spatial 6.3/API 35 的交叉需后台核对）。
- PICO OS 对后台进程的逐条回收策略：[未确认]（以 Android 15 限制和实测为准）。
- PICO Connect/全屏视频内部是否使用 Stage/Full Space：[未确认]（只确认“其他应用窗口被隐藏”的现象）。
- PICO Store 对 Spatial 应用的专门审核细则/周期：[未确认]（通用正式应用审核为 5–7 个工作日）。

---

## 8. 一页速查

```text
开发：PICO OS 6 v6.3 + Spatial SDK 6.3.4 + API 35 + arm64
构建：./gradlew :app:assembleDebug
连接：开发者模式 + USB调试 → USB 或 pico-cli device connect <ip>:5555
调试：pico-cli app install/launch/watch-crash、log、capture、perf、scene-inspector
空间：WindowContainer（默认自动开/非默认显式开）；Stage → Full Space
窗口：最小化 PAUSE→STOP；关闭 DESTROY；无常驻/置顶属性
后台：FGS 保进程不保窗口；通知/重新打开容器
通知：本地 NotificationManager（横幅不可依赖）；云端用 Push Pack（heads_up 0/1/2）
签名：release 必须签名；同应用证书一致；PICO 平台签名；当前项目只有 debug
商店：账号+组织+资质（企业加对公）→ 上传 → 5–7 工作日审核 → 发布
企业：企业商店 + Business Manager 设备/内容部署
sideload：pico-cli app install -r（无商店审核；Unknown Source）
```

> 维护建议：每次 PICO 大版本升级，先核对本手册第 1、2、4 节的版本/渠道规则；官方页面与本地 SDK 文档不一致时，以项目实际 SDK 版本对应的官方页面为准，并在文档中更新来源与日期。
