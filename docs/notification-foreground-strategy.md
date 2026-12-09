# 通知到达时如何触达用户：窗口置前、触达通道与 PICO OS 6 能力查证

> 原目标：把应用 / 宠物窗口提到前台；2026-12-09 增补“手柄震动 / TTS / 通知 / 快捷入口 / 空间音频”触达通道调研（第 9 节）。

> 项目：`psp-notification-pet`（PICO Spatial 应用「冒泡」，包名 `com.ericshpy.maogepao`）
> 目标平台：PICO OS 6 / PICO Spatial SDK BOM 6.3.4 / compileSdk、minSdk、targetSdk 均为 35
> 编写日期：2026-12-08
> 范围：只查文档与 SDK 静态实现，不改业务代码，不连接设备。
>
> 标注约定：
> - **【文档明确】**：PICO 官方文档或 Android 官方文档有直接文字。
> - **【文档暗示】**：由官方文档的组合、平台基线或 SDK 实现可以推出，但没有一句原文直接承诺。
> - **【未确认】**：没有找到公开依据，或只在旧设备/企业设备/其他 OS 版本上有依据，必须真机验证或向 PICO 确认。
> - **【SDK 实现证据】**：对本地 PICO Spatial SDK 6.3.4 AAR 做 `javap` 静态检查得到的实现事实，不是公开 API 承诺。

---

## 0. 一句话结论

**在 PICO OS 6 的公开 SDK 与文档范围内，没有找到「普通第三方应用在后台、窗口不可见时，无需用户操作就能自动把自己的 WindowContainer 提到前台」的可靠 API。**

`openWindowContainer()` / `SpatialNavigator.openWindowContainer()` 最终是 **启动该容器绑定的 Activity**，因此受 Android 后台 Activity 启动（BAL）限制；前台服务只保进程，不保窗口，也不能绕过 BAL。唯一一条“非 Activity”的公开可见性路径是 `minimizeWindowContainer` / `restoreWindowContainer`（内部调用 `BaseAppContainer.setVisible`），但它**要求当前应用已有 Stage 打开**；当前项目只有 Shared Space 的 WindowContainer，没有 Stage，而且为了用它而打开 Stage 会切 Full Space、把用户当前应用挤掉，所以同样不适用。可稳定工作的路径只有：

1. **用户点击系统通知 / 通知按钮**：系统发送 `PendingIntent`，属于 BAL 豁免，可直达 `LaunchActivity` 或 WindowContainer；
2. **应用仍有可见窗口时**（例如 Shared Space 中宠物窗口还可见，只是没有焦点）：此时直接 `openWindowContainer` / `startActivity` 有机会被放行，属于“尽力而为”；
3. **PICO Push Pack 的 `notification_heads_up=1`**：官方文档写明“始终弹出”横幅，但它仍然只是通知横幅，不会自动打开宠物窗口；
4. 企业设备 / 系统应用 / 预装特权路径可以做到更多，但不适用于当前消费者应用。

因此，产品上应把「通知到达 → 自动把宠物窗口顶到用户眼前」改成 **「通知横幅/通知中心提醒 → 用户点击 → 宠物窗口出现」**；如果一定要自动顶窗，只能在“应用仍有可见窗口”的场景做 best-effort，不能作为平台承诺。如果目标改为“通知到来时一定触达人”，请看第 9 节：**没有任何单一通道能保证 100% 触达**；可行方向是“高优先级通知 + 提示音 + 手柄震动 + 通知 action/应用图标”的多通道冗余，且手柄震动/TTS 的后台可用性必须真机验证。

### 0.1 六个问题的结论速查

| # | 问题 | 结论 | 证据等级 |
|---|---|---|---|
| 1 | WindowContainer 打开/激活/置顶/层级 API，能否后台触发 | 有 `openWindowContainer`（Activity 启动）；同 id + 非空 tag 可复用带回前台；`minimize/restoreWindowContainer` 是非 Activity 的可见性开关，但仅 Stage 打开时可用；没有公开 `bringToFront`/`requestFocus`/`setVisible`/always-on-top | API：【文档明确】；非 Activity 路径：【SDK 实现证据】；后台限制：【文档暗示】；PICO 豁免：【未确认】 |
| 2 | 后台启动 Activity / 打开窗口的限制，FGS 能做什么 | BAL 限制；FGS 保进程不保窗口、不绕过 BAL；`dataSync` 在 target 35 有 6 小时/24 小时限制 | Android：【文档明确】；PICO 具体策略：【未确认】 |
| 3 | Shared Space 与 Full Space 的可见性差异 | Shared 多应用共存；Full 由单应用独占，其他应用窗口被隐藏到后台 | 【文档明确】 |
| 4 | 是否有 overlay / 悬浮窗 / 常驻窗口能力 | PICO Spatial SDK 无公开 API；`SYSTEM_ALERT_WINDOW` 在 OS 6 未确认；企业旧设备有 ALERT_WINDOW/保活/全局对话框 API | PICO SDK：【文档明确】无公开 API；OS 6 overlay：【未确认】 |
| 5 | heads-up / `notification_heads_up` / 角标能否稳定 | 本地通知横幅不保证；Push Pack `heads_up=1` 官方写明“始终弹出”；系统角标未确认 | Push Pack：【文档明确】；本地横幅：Android【文档明确】不保证、PICO 策略【未确认】；角标：【未确认】 |
| 6 | 平台推荐的通知类应用做法 | 通知中心 + 用户点击直达 + deep link；FGS 只承载持续任务；不要后台自动抢焦点 | 【文档明确】+【文档暗示】 |

### 0.2 2026-12-09 补充调研的增量结论

- **`restoreWindowContainer` / `minimizeWindowContainer` 确实不是 Activity 启动**，而是调用 `BaseAppContainer.setVisible(true/false)`；但它们要求“当前应用已有 Stage 打开”，当前项目没有 Stage，因此不可用。为了用它们去打开 Stage 会切 Full Space，反而更糟。详见 3.7.1。
- **没有公开的 z-order / `bringToFront` / `activate` / `requestFocus` / `setVisible` API**；`openWindowContainer` 的“复用带回前台”本质上仍是 `startActivity`，仍受 BAL 限制。详见 3.7.2。
- **其他应用 Full Space 时，没有公开 API 能让普通第三方窗口覆盖上去**；官方可见层是系统 UI/通知。正确做法是通知提醒 + 用户点击回来。详见 3.7.4。
- **Push Pack / Platform Service 文档没有看到 `6.3.x` 版本选择，也没有声明 PICO OS 6 支持**；`USE_FULL_SCREEN_INTENT`、`START_ACTIVITIES_FROM_BACKGROUND`、`SYSTEM_ALERT_WINDOW` 在 OS 6 的授予/生效均未确认。详见 3.5.2、3.7.5。
- **企业版有全局对话框/ALERT_WINDOW/保活 API**，但仅面向 PICO Neo3 Pro / PICO 4E / PICO G3 / PICO 4 Ultra E 等企业设备，不是当前消费者 OS 6 应用可用的路径。详见 3.4、方案 I。
- **触达通道（手柄震动、TTS、通知声音、快捷入口、空间音频提示）见第 9 节**：结论是没有单一通道能保证 100% 触达，推荐“通知 + 提示音 + 手柄震动 + 可点击入口”的多通道冗余；手柄震动/TTS 的后台可用性需真机验证。
- **PICO 官方开发栈版本/支持范围见附录 11**：PICO OS 6 仅 Space Pro/Emulator；Spatial SDK 6.3.4 是正式路径；Unity 6.2.0 / Unreal 6.3.1 是 OS 6 开发者体验版；OS 5 的 Unity/Unreal Integration SDK 明确不覆盖 OS 6；Native OpenXR 3.0.0 的 OS 6 支持未确认。

---

## 1. 查证范围与方法

| 项 | 内容 |
|---|---|
| 本地 SDK 文档快照 | `<PICO_HOME>/6.3/agent-vault/spatial/documentation/` |
| 本地 SDK API 参考 | `<PICO_HOME>/6.3/agent-vault/spatial/api-reference/` |
| SDK 实现静态检查 | 对 Gradle 缓存中的 `com.pico.spatial.ui:platform:6.3.4`、`com.pico.spatial.core:core:6.3.4`、`com.pico.spatial.ui:foundation:6.3.4` 做 `javap`，查看 `openWindowContainer` 的调用链 |
| 官方在线文档 | PICO 开发者平台 Spatial SDK、Spatial Design、Platform Services、Push Pack、企业服务文档；Android Developers 后台限制/通知文档 |
| 项目现状 | `AndroidManifest.xml`、`SpatialApplication.kt`、`SystemNotificationPublisher.kt`、`PetForegroundService.kt`、`LaunchActivity.kt`、`Main.kt`、`AppVisibility.kt` |
| 设备 | **未连接设备**；本文所有“验证方法”都是后续真机验证步骤，不是已执行结果 |
| 代码 | **未修改任何业务代码** |

---

## 2. 关键机制：为什么“自动顶窗”不是一个普通 API 调用

### 2.1 WindowContainer 本质上是 Activity 承载的

PICO 文档明确：每个空间容器（Container）对应一个 `Activity`，通常运行在不同 task 中；默认容器启动时由系统先打开容器，再启动绑定的 `Activity`。[L6][L8]

这意味着：

- 打开一个 WindowContainer，不是“在系统窗口管理器里把一个 Surface 提到最上层”，而是 **启动一个 Activity**；
- Android 对“后台应用启动 Activity”有系统级限制（BAL）；PICO OS 作为 Android 定制系统，**默认继承这套限制**（【文档暗示】；PICO 是否做了 OEM 豁免未确认）；
- 因此 `openWindowContainer` 的可行性，首先取决于 **调用时应用是否处于允许启动 Activity 的状态**，而不是 API 是否可调用。

### 2.2 `openWindowContainer` 的真实调用链（SDK 静态检查）

公开文档给出两种写法：[O3][L1]

```kotlin
// 方式一：Context 扩展
context.openWindowContainer(id = "PetWindow", tag = "pet", bundle = null)

// 方式二：SpatialNavigator
val navigator = LocalSpatialNavigator.current
navigator.openWindowContainer(id = "PetWindow", tag = "pet", bundle = null)
```

对 6.3.4 AAR 的静态检查显示：

```text
SpatialNavigator.openWindowContainer
  → SpatialNavigatorKt.openWindowContainer(Context, id, tag, bundle)
  → SUISpatialContainerManager.openWindowContainerWithStubActivity(...)
  → SpatialContainerManager.openWindowContainer(Context, name, tag, bundle)
  → Intent(context, activityClass)
  → SpatialContainerApis.openSpatialContainer(context, intent, properties, tag)
  → com.spatial.app.SpatialContainerManager.openSpatialContainer(...)
       （非 Spatial 平台回退路径：context.startActivity(intent)）
```

`openWindowContainer` 的两个重载最终都会构造 `Intent(context, activityClass)` 并走 Activity 启动路径；在公开调用链上没有看到“应用在前台”的判断，也没有系统级置顶 IPC。也就是说：

- **代码层面可以从 Service / Application Context 调用**（SDK 会补 `FLAG_ACTIVITY_NEW_TASK` 等 flag）；
- **系统层面是否放行，取决于 BAL**；
- 被拦截时不一定抛异常，可能只是 `startActivity` 无效，Logcat 出现 `Background activity launch blocked!` 一类记录。

### 2.3 Android BAL：targetSdk 35 的硬限制

> 以下按 Android API 35 基线讨论；PICO OS 6 是 Android 定制系统，可能做 OEM 调整。没有 PICO 文档明确说明的 OEM 差异，均按“未确认”处理，需真机验证。

Android 官方文档明确：[A1]

> 当不在前台、没有可见 Activity 的应用，或从其他应用收到 `PendingIntent` 的应用尝试启动新 Activity 时，会发生后台 Activity 启动（BAL）。

允许 BAL 的例外包括：

- 应用有**可见窗口**（例如前台 Activity）；
- 应用是当前输入法；
- Activity 由**系统发送的 `PendingIntent`** 启动（例如用户点按通知）；
- 应用具有用户授予的 `SYSTEM_ALERT_WINDOW` 权限；Android 15 起，**非可见窗口不再算作 BAL 例外**，FGS 的 SAW 例外还要求有**可见的叠加窗口**（见 A2/A3）；
- 应用拥有 `START_ACTIVITIES_FROM_BACKGROUND` 特权权限；
- 应用由拥有 BAL 权限的服务绑定；
- 启动由设备 Launcher 发起；
- 启动来自必须常驻的系统核心部分。

Android 15 还增加了两条对本项目很关键的限制：[A3]

- **默认阻止 `PendingIntent` 创建者授予 BAL 权限**；targetSdk 35 的应用需要用 `ActivityOptions.setPendingIntentCreatorBackgroundActivityStartMode(...)` 显式选择启用；
- **非可见窗口不再纳入 BAL 例外考虑**。也就是说，一个被最小化、被隐藏的窗口不能拿来“证明应用有可见窗口”。

### 2.4 前台服务（FGS）：保进程，不保窗口，也不保 BAL

Android 文档把 FGS 定位为“后台执行用户可感知的长时间任务”，要求常驻通知，但 **不是** 用来在后台弹 Activity 的机制。[A1][A2]

对本项目的具体含义：

- `PetForegroundService`（`dataSync`）可以降低进程被回收的概率，让 SSE 继续跑；[P4]
- 它 **不会** 让 WindowContainer 保持可见；
- 它 **不会** 让后台 `startActivity` / `openWindowContainer` 变成合法；
- targetSdk 35 下，`dataSync` 类型 FGS 还有 **24 小时内累计 6 小时** 的超时限制，超时后系统调用 `Service.onTimeout()`，服务不再被视为前台；如果应用不停止，系统会抛远程异常。[A3][A9]

> 结论：FGS 可以用于“保 SSE / 保通知发布器”，但不能作为“保宠物窗口始终可见”的方案。

### 2.5 Shared Space 与 Full Space：窗口可见性由空间状态决定

PICO 文档明确：[O2][L3]

| 空间状态 | 行为 |
|---|---|
| Shared Space | 一个空间可被多个应用同时占用，支持多应用协作与内容融合；仅支持 Planar / Volumetric WindowContainer |
| Full Space | 单个应用独占空间；当应用打开 Stage 时进入 Full Space，**其他应用的窗口会被隐藏到后台**；关闭 Stage 后回到 Shared Space |

补充事实：

- 打开 Planar / Volumetric WindowContainer 时，空间保持 Shared Space；[O2]
- 打开 Stage 时切换到 Full Space，当前应用独占，其他应用窗口隐藏；[O2]
- PICO 设计文档还写到：进入沉浸空间时系统会隐藏其他应用内容，**当前应用可以选择让自己的窗口保持可见**，从 Shared Space 延续到沉浸空间。[L5] 但这是设计指导，公开 API 中没有找到“跨应用保持可见”的开关，**未确认**。

对本项目：

- 用户只是打开另一个普通 2D 应用（仍 Shared Space）时，宠物窗口有机会继续可见；
- 用户打开串流/全屏视频/沉浸式 Stage 时，系统进入 Full Space，宠物窗口被隐藏；
- 用户在 Shared Space 中手动最小化宠物窗口时，宠物窗口进入 `ON_PAUSE → ON_STOP`，也不可见。[L2]

### 2.6 通知的两条线：本地 NotificationManager 与 PICO Push Pack

| 维度 | 本地 Android 通知（当前项目） | PICO Push Pack |
|---|---|---|
| 发起方 | 应用进程内 `NotificationManager.notify()` | 应用服务端调用 PICO REST API，系统下发 |
| 通知中心 | 可用 | 可用 |
| 点击打开应用 | `PendingIntent` 直达 Activity | `open_type=1/3/4` + `open_action`，系统处理 |
| 强制横幅 | 无公开字段；`IMPORTANCE_HIGH` 只是应用意图，系统不保证 | `notification_heads_up`：`0` 不弹、`1` 始终弹、`2` 前台不弹 |
| 角标 | Android `setNumber()` / `setShowBadge()`，Launcher 是否支持未确认 | 文档未提供角标字段 |
| 适用性 | 当前项目已在用 | 需要启用 Push 服务、接入 Platform Service SDK、注册 Push Token、服务端调用 REST；OS 6 兼容性未确认 |

---

## 3. 逐题回答

### 3.1 WindowContainer 的打开、激活、置顶、层级相关 API，能否从后台触发？

#### 3.1.1 有哪些公开 API

| API | 作用 | 证据 |
|---|---|---|
| `Context.openWindowContainer(id, tag, bundle)` | 打开 WindowContainer | 【文档明确】[O3][L1] |
| `SpatialNavigator.openWindowContainer(id, tag, bundle)` | 同上 | 【文档明确】[O3][L7] |
| `SpatialNavigator.closeWindowContainer()` / `closeWindowContainer(id, tag)` | 关闭当前 / 指定容器 | 【文档明确】[L7] |
| `SpatialNavigator.minimizeWindowContainer()` / `minimizeWindowContainer(id, tag)` | 最小化；**仅在已有 Stage 打开时可用**；SDK 内部是 `BaseAppContainer.setVisible(false)`，不是启动 Activity | 【文档明确】[L7] +【SDK 实现证据】 |
| `SpatialNavigator.restoreWindowContainer()` / `restoreWindowContainer(id, tag)` | 恢复；**仅在已有 Stage 打开时可用**；SDK 内部是 `BaseAppContainer.setVisible(true)`，不是启动 Activity | 【文档明确】[L7] +【SDK 实现证据】 |
| `SpatialNavigator.openStage()` / `closeStage()` | 打开/关闭 Stage，会切换 Full Space | 【文档明确】[L7] |
| `isFocused` / `isOnstage` / `isSighted` | 只读状态 | 【文档明确】[L2] |
| `context.getSelfSpaceState()` | 读取当前 Shared / Full Space | 【文档明确】[L4] |

#### 3.1.2 有没有“置顶 / 层级”API

**没有找到普通应用可用的置顶 / Z-order / always-on-top / persistent 公开 API。**

具体证据：

- 官方 WindowContainer 声明属性表只包含 id、form、size、resize、worldScale、captionbar、materialbackground、volumealignment 等；没有“保持在其他应用之上”或“常驻”属性。[O4]
- `SpatialNavigator` 没有 `bringToFront()` / `moveToFront()`；唯一接近“带到前台”的行为是 **复用打开**：同一个 `id` + 非空 `tag` 再次调用 `openWindowContainer` 时，会把原窗口带到前台。[O3][L1]
- SDK 内部确实存在一个 `WindowPriority` 枚举（`None / P0 / P1 / P2`），`SpatialWindowProperties` 也有 `priority` 字段；但它是 **容器内部 Spatial UI 弹窗/对话框的层级**，不是系统级应用窗口 Z-order。`WindowContainerProperties` 没有 priority 字段，公开 API 参考也没有对应方法。[SDK 实现证据]
- `Subwindow`、`TabBar`、`Toolbar`、`Augment` 都是 WindowContainer 内部/附属组件，不是跨应用悬浮层。[L10]
- **例外：`minimizeWindowContainer` / `restoreWindowContainer` 是容器对象上的可见性开关，不是 Activity 启动。** 对 6.3.4 AAR 的静态检查显示，它们最终调用 `BaseAppContainer.setVisible(false/true)`，而不是 `startActivity`；因此不受 BAL 的直接约束。但它们都先检查“当前应用是否有 Stage 打开”，没有 Stage 会抛 `IllegalStateException("There is no stage open")`。[L7] +【SDK 实现证据】

#### 3.1.3 能否从后台触发

**代码可以调用，系统未必放行。**

- `openWindowContainer` 不检查调用方是否前台；从 `Service` 或 `Application Context` 调用可以编译、可以执行。[SDK 实现证据]
- 但它最终是 Activity 启动；应用在后台且没有可见窗口时，被 BAL 拦截。
- 如果应用还有可见窗口（Shared Space 中宠物窗口可见但无焦点），有机会被放行；这是 Android BAL 的“可见窗口”例外，但 PICO 是否把 WindowContainer 计入该例外，**未确认**。
- 同一个 `id` + 非空 `tag` 的复用打开，是官方文档明确的“bring original window to the foreground”行为；这是最接近“置顶”的公开能力。[O3][L1]
- **注意：复用模式仍然是 Activity 启动。** SDK 实现里 `openWindowContainer` 无论是否复用都会构造 `Intent(context, activityClass)` 并走 `startActivity`；不要误以为“窗口已存在”就能绕过 BAL。详见 3.7.1。

#### 3.1.4 结论

| 问题 | 结论 | 证据等级 |
|---|---|---|
| 有 `openWindowContainer` | 有 | 【文档明确】 |
| 有独立 `bringToFront` / `moveToFront` | 没有 | 【文档明确】（API 列表中没有） |
| 有 always-on-top / persistent 属性 | 没有公开属性 | 【文档明确】列出的属性中没有；【未确认】是否存在未公开能力 |
| 能从后台调用 | 代码可以，系统按 BAL 决定 | 【SDK 实现证据】+【文档暗示】 |
| 复用打开能带回前台 | 能（同 id + 非空 tag） | 【文档明确】 |

---

### 3.2 应用在后台时启动 Activity / 打开窗口是否被系统限制？前台服务能做什么、不能做什么？

#### 3.2.1 限制

**【文档明确】** Android 10 起限制后台 Activity 启动；targetSdk 35 更严格：[A1][A3]

- 后台应用没有可见窗口时，`startActivity` 会被拦截；
- 拦截通常不抛异常，Logcat 里出现 `Background activity launch blocked!`；
- Android 15 起，**非可见窗口不再算作 BAL 例外**；
- Android 15 起，targetSdk 35 的 `PendingIntent` 创建者默认不授予 BAL 权限，需要显式 opt-in。

#### 3.2.2 FGS 能做什么

- 保进程、保 SSE、保通知发布器；
- 显示低优先级常驻通知，让用户知道应用在后台运行；
- 在 Android 15 之前，某些场景下 FGS 可以让进程更不容易被杀。

#### 3.2.3 FGS 不能做什么

- **不能保窗口可见**；窗口可见性由 PICO 空间/容器生命周期管理；[L2][T1]
- **不能绕过 BAL**；FGS 不在 BAL 例外列表中；[A1]
- **不能无限期运行**：targetSdk 35 的 `dataSync` FGS 有 24 小时累计 6 小时限制；[A3][A9]
- **不能从 `BOOT_COMPLETED` 启动 `dataSync` FGS**（Android 15 限制）；[A3]
- **不能替代通知点击**：用户点通知是系统 PendingIntent，属于 BAL 例外；FGS 不是。

#### 3.2.4 本项目现状

- `PetForegroundService` 使用 `dataSync` 类型，`START_STICKY`；[P4]
- `SpatialApplication` 在应用启动和 Activity 回到前台时尝试启动 FGS；[P2]
- 已有实测：切到全屏视频/串流后，无 FGS 时进程被杀；有 FGS 时进程/SSE 存活，但窗口仍不可见（`v=false`）。[T1]

> 结论：当前 FGS 是“保连接”的正确做法，但它解决不了“把宠物窗口提到前台”。而且 targetSdk 35 的 6 小时限制意味着它也不是长期保活的最终方案。

---

### 3.3 Shared Space 与 Full Space 下窗口可见性的差异，其他应用全屏时本应用窗口会怎样？

#### 3.3.1 文档明确的行为

- Shared Space：多应用可同时占用空间，支持多窗口；打开 Planar/Volumetric WindowContainer 不会切走 Shared Space。[O2][L3]
- Full Space：单个应用独占；打开 Stage 时进入 Full Space；**其他应用窗口被隐藏到后台**；关闭 Stage 后回到 Shared Space。[O2][L3]
- Full Space 中，独占应用可以同时放一个 Stage 和多个 WindowContainer；其他应用不能。[O2]

#### 3.3.2 其他应用全屏时，本应用窗口会怎样

- 如果其他应用打开的是 **Stage / 沉浸式全屏应用**：系统进入 Full Space，本应用窗口被隐藏到后台；[O2][L3]
- 如果其他应用只是打开一个普通 2D WindowContainer（仍 Shared Space）：本应用窗口有机会继续可见；[O2]（【文档暗示】具体取决于窗口位置、遮挡和系统策略）
- 如果用户手动最小化本应用窗口：`ON_PAUSE → ON_STOP`，窗口完全不可见。[L2]
- 如果本应用窗口被其他容器完全遮挡：`ON_UNSTAGED`；完全离开视口：`ON_UNSIGHTED`。[L2]

#### 3.3.3 设计文档里的“可以保持当前应用窗口可见”

本地设计文档写到：进入沉浸空间时，系统会隐藏其他应用内容；**你可以选择保持当前应用的窗口可见**，使其从 Shared Space 延续到沉浸空间。[L5]

这句话的边界：

- 它说的是 **当前应用自己的窗口**，不是“把别的应用窗口拉进 Full Space”；
- 没有找到对应的公开 API（例如 `keepWindowVisibleInFullSpace()`）；
- 因此不能把它理解为“第三方宠物应用可以在别人 Full Space 时保持可见”。

---

### 3.4 是否存在 overlay、悬浮窗、常驻窗口之类的平台能力？

#### 3.4.1 PICO Spatial SDK

- **没有公开的 overlay / 悬浮窗 / 常驻窗口 API。**
- `WindowPriority` 是容器内部弹窗层级，不是系统级悬浮层。[SDK 实现证据]
- `Subwindow` / `TabBar` / `Toolbar` / `Augment` 都依附于 WindowContainer，不是跨应用覆盖层。[L10]
- 没有 `alwaysOnTop` / `keepVisible` / `persistent` 属性。[O4]

#### 3.4.2 Android 标准能力

Android 提供 `SYSTEM_ALERT_WINDOW` + `TYPE_APPLICATION_OVERLAY` 悬浮窗，但：

- 需要用户在系统设置中授予“显示在其他应用上层”；
- Android 15 起，FGS/BAL 的 SAW 例外还要求**当前有可见的叠加窗口**；[A3]
- PICO OS 6 是否支持把 `TYPE_APPLICATION_OVERLAY` 渲染到 VR 空间/全屏应用之上，**没有公开文档：未确认**；
- PICO 企业设备（PICO 4E 等）有 `SYS_OPS_PERMISSION_ALERT_WINDOW` 企业 API，可以授予 ALERT_WINDOW 权限，但这是旧企业设备/企业服务，不等于 OS 6 消费者应用可用。[O14]

#### 3.4.3 其他“浮动”能力

| 能力 | 结论 | 证据 |
|---|---|---|
| Android PiP（画中画） | PICO OS 6 空间应用是否有 PiP，未确认；WindowContainer 不是普通 Activity 视频，不能直接套 PiP | 【未确认】 |
| Android Bubbles（气泡） | PICO OS 6 是否支持通知气泡，未确认；没有公开文档 | 【未确认】 |
| 系统 UI 覆盖层 | PICO Unreal SDK 文档提到系统 UI 可以作为覆盖层显示在应用之上；这是系统 UI 能力，不是第三方自定义悬浮窗 | 【文档暗示】[O13] |
| 企业全局对话框 | 文档列出 `showGlobalMessageDialog` / `showGlobalTipsDialog` / `showGlobalDialogByType` 等“global dialog”API；从命名看是系统级全局对话框。属于 PICO 企业 SDK（TobService），适用 PICO Neo3 Pro / PICO 4E / PICO G3 / PICO 4 Ultra E 等企业设备，PUI5.x，不是 PICO OS 6 消费者应用 | 【文档明确】API 存在；具体覆盖层行为【文档暗示】[O16] |
| 企业保活 / 启动 Activity | `pbsAppKeepAlive`、`pbsStartActivity`、开机自启 Service 等，仅企业设备 | 【文档明确】[O14] |

#### 3.4.4 结论

- **普通第三方应用没有可靠的系统级悬浮窗/常驻窗口能力。**
- **没有 system-managed persistent window 的公开 API**：系统 UI 覆盖层是 PICO 系统自己的；企业版可以通过自定义主界面/设备管理/保活 API 做受控部署，但不是普通消费者应用可用的接口。
- **最接近 system-level overlay 的公开能力是 PICO 企业 SDK 的“全局对话框”**（`showGlobalMessageDialog` / `showGlobalDialogByType` 等），但它只面向企业设备（PICO Neo3 Pro / PICO 4E / PICO G3 / PICO 4 Ultra E 等，PUI5.x），不是 PICO OS 6 消费者应用；从 API 命名看是消息/状态类对话框，是否支持自定义宠物内容/动画未确认。[O16]
- `SYSTEM_ALERT_WINDOW` 是唯一可考虑的 Android 标准路径，但在 PICO OS 6 上属于高风险原型，必须真机验证权限页、渲染层和 BAL 豁免是否成立。
- 不要把它作为产品主路径。

---

### 3.5 系统通知的 heads-up / `notification_heads_up` 能否稳定强制展示？角标能力？

#### 3.5.1 本地 Android 通知

【文档明确】Android 通知的提醒行为不保证：[A6][A7]

- `NotificationChannel.IMPORTANCE_HIGH` + `NotificationCompat.PRIORITY_HIGH` 只是表达“希望高优先级”；
- 系统可能根据用户设置、勿扰、渠道设置、系统 UI 策略调整；
- 官方原文类似：“虽然你必须设置重要程度或优先级，但系统不保证提醒行为。系统可能会根据其他因素进行调整，并且用户始终可以自定义渠道的重要程度。”[A6]

本项目已有实测：[T3]

- 后台收到真实微信消息时，`dumpsys notification` 能看到通知；
- PICO `SystemUITipArea` 只短暂显示（约 6 秒），之后没有稳定横幅；
- 设备休眠时截图全黑，无法把横幅当作可靠交互。

> 结论：**本地通知不能稳定强制 heads-up。** 可以继续用高重要性渠道提高概率，但产品不能承诺“必弹横幅”。

#### 3.5.2 PICO Push Pack

【文档明确】Push Pack 的 `notification_heads_up`：[O7][O8]

| 值 | 行为 |
|---|---|
| `0` | 不弹出横幅 |
| `1` | 始终弹出横幅 |
| `2` | 应用在前台时不弹出 |

这是目前查到的 PICO 官方文档中唯一写明“始终弹出横幅”的能力。但注意：

- **命名与版本**：PICO 文档称 “Push Pack / Push 服务”；客户端通过 PICO Platform Service SDK 接入。Spatial SDK 指南有明确的 `6.3.x` 版本选择，但 Push Pack / Platform Service 文档没有看到 `6.3.x` 版本选择器，也没有声明 PICO OS 6 支持。[O7][O9]
- 它是 **云端推送**，不是本地 `NotificationManager`；
- 需要启用 Push 服务、接入 Platform Service SDK、获取 Push Token、服务端调用 REST；
- 测试阶段每个应用每天最多向 1000 台设备推送测试通知；[O7]
- Platform Service SDK 接入文档列出的设备是 PICO Neo3 / PICO 4 / PICO 4 Ultra，**没有列 PICO OS 6 / Space Pro**；OS 6 兼容性 **未确认**；[O9][O11]
- 即使横幅稳定，它仍然只是通知，不会自动打开宠物窗口。

#### 3.5.3 角标

【未确认】PICO OS 6 没有公开的系统角标（badge）开发者 API。

- Android 侧可以调用 `NotificationCompat.Builder.setNumber(count)` + `NotificationChannel.setShowBadge(true)`；是否显示取决于 Launcher/系统 UI。[A8]
- PICO 应用图标设计规范明确建议避免在图标上叠加角标/横幅，且禁止覆盖图标顶部；这说明官方设计上不鼓励依赖角标。[O6]
- PICO Push API 文档没有角标字段。[O8]
- 本项目当前用应用内自绘未读角标，不是系统角标。[P3]

> 结论：角标只能做 best-effort，不能作为核心提醒手段；需要在真机上确认 PICO Launcher 是否展示 `setNumber()`。

#### 3.5.4 全屏 Intent（补充）

Android 提供 `setFullScreenIntent()`：[A6][A4]

- 设备锁屏时：显示全屏 Activity，覆盖锁屏；
- 设备解锁时：通知以展开形式显示，不会全屏；
- Android 14 起，`USE_FULL_SCREEN_INTENT` 默认只授予提供通话/闹钟功能的应用；其他应用可能被撤权；[A4][A10]
- PICO OS 6 的锁屏/全屏行为 **未确认**，且商店审核存在滥用风险。

> 结论：这不是“通知到达自动开宠物窗口”的可靠方案；只在闹钟/通话类场景考虑。

---

### 3.6 平台推荐的通知类应用做法

综合 Android 与 PICO 文档，推荐顺序是：

1. **标准通知**：重要消息发高重要性通知，进入通知中心；不要假设一定弹横幅。[A6]
2. **通知点击直达**：通知的 `contentIntent` 直接指向 Activity（`PendingIntent.getActivity`），不要经过 Service/BroadcastReceiver 中转；Android 12+ 会阻止通知 trampoline。[A5]
3. **通知操作按钮**：提供“显示宠物”“查看历史”等操作，仍然是用户主动触发，BAL 豁免。[A6]
4. **需要强横幅时用 Push Pack**：`notification_heads_up=1`，但只在确有强提醒需求时使用，避免打扰。[O7][O8]
5. **FGS 只用于持续任务**：如保持 SSE/同步；用低优先级常驻通知告知用户；不要用 FGS 试图保窗口。[A1][A2]
6. **尊重空间状态**：Shared Space 多任务共存；不要为了让自己可见而强行打开 Stage/Full Space，把用户当前应用挤掉。[O2]
7. **把宠物放进通知本身（产品折中）**：如果核心诉求是“通知来了宠物要出现”，可以让通知横幅/通知中心直接承载宠物形象（本地通知尝试 `setLargeIcon` / `BigPictureStyle`；Push 通知是否支持配图未确认），点击后再打开完整宠物窗口。这样不依赖后台顶窗，也不违反 BAL。[A6] +【未确认：PICO 对自定义通知样式的支持】
8. **不要滥用**：全屏 Intent、悬浮窗、后台自启动、频繁高优先级通知都有审核和用户体验风险。

---

### 3.7 补充调研（2026-12-09）：窗口已存在时，不启动 Activity 的可见性 / 层级路径

> 背景：已实测确认，用户打开其他应用（尤其 PICO Connect 串流、全屏沉浸应用）后，宠物窗口在后台；通知到达时无法自动显示。且已排除“AppVisibility 判断导致 auto-open 从未触发”这一条；即便触发，`startActivity` 也受 BAL 限制。本节专门找“不启动 Activity 也能让已有窗口重新可见/置顶”的路径。

#### 3.7.1 公开 API 里的非 Activity 路径只有 `minimizeWindowContainer` / `restoreWindowContainer`

对 6.3.4 AAR 的静态检查显示：

```text
SpatialNavigator.restoreWindowContainer()
  → SpatialContainerManager.restoreWindowContainerById(containerId)
  → SpatialContainerApis.restoreSpatialContainer(containerId)
  → SpatialContainer.getContainerInstance$spatialsdk_core_core()
  → BaseAppContainer.setVisible(true)

SpatialNavigator.minimizeWindowContainer()
  → SpatialContainerManager.minimizeWindowContainerById(containerId)
  → SpatialContainerApis.minimizeSpatialContainer(containerId)
  → BaseAppContainer.setVisible(false)
```

关键事实：

- 这条路径**不是 `startActivity`**，因此不会触发 Android 的 BAL 检查；它操作的是已经存在的容器实例（container-level visibility toggle）。但 `BaseAppContainer.setVisible` 是 PICO 系统侧对象，系统服务是否另有“调用方必须前台/不能在别人 Full Space 中显示”的策略，**未确认**。【SDK 实现证据】+【未确认】
- 但所有公开的 `minimize/restoreWindowContainer` 方法都会先检查“当前应用是否有 Stage 打开”；没有 Stage 时抛 `IllegalStateException("There is no stage open")`。【文档明确】[L7] +【SDK 实现证据】
- 它只在当前应用自己的 `SpatialContainerManager.getContainers()` 里按 `id/tag` 查找容器，不能操作其他应用的窗口。【SDK 实现证据】
- 因此：**当前项目只有 Shared Space 的 WindowContainer，没有 Stage，`restoreWindowContainer` 不可用。** 如果为了用它而打开一个 Stage，会切到 Full Space，反而把用户当前应用（PICO Connect/全屏应用）挤到后台；而且 `openStage` 本身也是 Activity 启动，后台调用仍受 BAL 限制。**不划算，不能解决目标场景。**

#### 3.7.2 没有公开的 z-order / bringToFront / activate / requestFocus / setVisible

| 期望能力 | 公开 API 现状 | 证据 |
|---|---|---|
| z-order / 层级调整 | 没有公开 API | 【文档明确】（API 参考中没有） |
| `bringToFront` / `moveToFront` | 没有；只有 `openWindowContainer` 同 id + 非空 tag 的“复用打开”会带回前台 | 【文档明确】[O3][L7] |
| `activate` / `requestFocus` | 没有；`isFocused` 只读 | 【文档明确】[L2] |
| `setVisible` / `show` / `hide` | 没有公开方法；唯一接近的是 Stage-only 的 `restoreWindowContainer` | 【文档明确】[L7] |
| always-on-top / persistent | 没有公开属性 | 【文档明确】[O4] |
| `WindowPriority` | SDK 内部枚举，服务容器内部 Spatial UI 弹窗层级，不是应用窗口 Z-order | 【SDK 实现证据】 |
| `WindowContainerProxy` / `OrderedFocusWindowContainer` | SDK 内部焦点顺序代理，没有公开方法 | 【SDK 实现证据】 |

补充：`SpatialContainerParamsUpdater` 只能改标题栏、材质背景、Volume 底板、resize restriction，不能改“窗口是否可见/是否置顶”。[L7]

> 以上以本地 PICO Spatial SDK 6.3.4 的公开 API 参考为准；PICO 后续版本如果新增 `bringToFront` / `requestFocus` / `setVisible`，需要重新核对 release notes 和 API 参考。[L9]

#### 3.7.3 内部 `BaseAppContainer.setVisible` 是否可绕过 Stage 检查？

- `SpatialContainer.getContainerInstance$spatialsdk_core_core()` 在字节码中返回 `com.spatial.app.BaseAppContainer`，该类是 PICO 系统侧类，不在公开 API 参考中，也不在普通应用编译类路径里。【SDK 实现证据】
- 理论上可以用反射拿到该对象并调用 `setVisible(true)`，跳过 `restoreWindowContainer` 的 Stage 检查；但这是：
  - **非公开 API**，没有文档、没有兼容性承诺；
  - 可能被 R8/隐藏 API 限制/系统权限校验拦截；
  - 可能只对“当前应用自己的容器”生效；在别的应用 Full Space 时，系统可能仍隐藏你的窗口；
  - 可能破坏容器状态机（`isFocused/isOnstage` 与实际不一致）。
- 另外，SDK 内部还有一个 `SpatialContainerApis.setStageOpenChecker$spatialsdk_core_core(Function0<Boolean>)`；理论上把它设成 `{ true }` 可以绕过 `restoreSpatialContainer` 的 Stage 检查。但它同样是内部 API（名字带 `$spatialsdk_core_core`，不在公开 API 参考中），会篡改 SDK 对 Stage 状态的判断，绝不能用于生产。【SDK 实现证据】+【未确认】
- 结论：**只能作为 throwaway 调试实验，不能作为产品方案。**【未确认】

**3.7.3.1 路径对比小结**

| 路径 | 是否启动 Activity | 是否受 BAL 直接约束 | 当前项目可用性 |
|---|---|---|---|
| `openWindowContainer(id, tag)` 复用带回前台 | 是 | 是 | 后台且无可见窗口时不可用；用户点击/可见窗口时可尝试 |
| `restoreWindowContainer(id, tag)` | 否（`setVisible(true)`） | 否（不是 Activity 启动） | **不可用**：当前应用没有 Stage；需要 Stage 才不抛异常 |
| 反射 `BaseAppContainer.setVisible(true)` | 否 | 否 | **不建议**：隐藏 API、无兼容性承诺、Full Space 下大概率无效 |
| z-order / bringToFront / requestFocus | —— | —— | **没有公开 API** |
| 系统级 overlay / always-on-top | —— | —— | **没有 PICO 公开 API**；Android SAW 在 OS 6 未确认 |

#### 3.7.4 Full Space（其他应用全屏）时，窗口恢复的官方建议做法

- PICO 文档明确：其他应用打开 Stage 进入 Full Space 时，本应用窗口被系统隐藏到后台；没有公开 API 可以让普通第三方应用把自己的窗口强行叠加到别人的 Full Space 之上。[O2][L3]
- PICO 设计文档给的方向是：进入/退出沉浸空间要有清晰的用户预期；不要在用户沉浸时强行抢焦点。[L5]
- PICO Unreal SDK 文档提到“允许系统 UI 作为覆盖层显示在应用之上”；这意味着 **系统通知/系统 UI** 是跨 Full Space 的官方可见层，而不是第三方自定义窗口。[O13]
- 结合 PICO 文档，可落地的推荐做法是（属于工程建议，不是 PICO 逐字承诺）：
  1. 用系统通知/通知中心（或 Push Pack `heads_up=1`）提醒用户；
  2. 用户点击通知/操作按钮（系统 PendingIntent，BAL 豁免）；
  3. 系统把本应用带回前台，用户主动离开当前 Full Space 应用；
  4. 本应用在 `onNewIntent` / `ON_START` 后显示宠物/历史窗口。
- **不要**为了“保住宠物”去打开自己的 Stage 或试图覆盖别人的 Full Space；这既没有公开 API，也会破坏用户当前体验。
- 边界情况：如果本应用之前打开过 Stage，`isStageOpen` 可能仍为 true；此时在其他应用 Full Space 下调用 `restoreWindowContainer` 会发生什么（被忽略、抢回前台、还是破坏空间状态），**未确认**。不要把它当作可用方案，最多做一次性真机实验。

#### 3.7.5 Android 侧特殊权限在 PICO OS 6 的授予 / 生效判断

| 机制 | Android 定义 | PICO OS 6 公开依据 | 初步判断 | 最小验证 |
|---|---|---|---|---|
| `USE_FULL_SCREEN_INTENT` | normal 权限；Android 14 起默认只授予通话/闹钟类应用；可用 `NotificationManager.canUseFullScreenIntent()` 检查 | 没有 PICO 专属文档；PICO OS 6 是否有对应特殊权限设置页未确认 | **未确认**；即使有权限，解锁状态也只显示展开通知，不会全屏 | `adb shell cmd appops get com.ericshpy.maogepao android:use_full_screen_intent`（op 名以设备为准）；代码里检查 `canUseFullScreenIntent()`；锁屏/解锁分别实测 |
| `setFullScreenIntent()` | 通知机制；锁屏显示全屏 Activity，解锁显示展开通知 | 没有 PICO 专属文档；VR 设备是否有“锁屏”语义未确认 | **未确认**；不能作为普通消息自动开窗的可靠路径 | 发送 FSI 通知，分别在锁屏/解锁/Full Space 下截图；看是否出现全屏 Activity |
| `START_ACTIVITIES_FROM_BACKGROUND` | signature/privileged 权限；普通第三方应用拿不到 | 没有 PICO OS 6 授予普通应用的文档 | **不可用**（普通应用） | 执行 `adb shell pm list permissions -g -d`，在输出中查找 `START_ACTIVITIES_FROM_BACKGROUND`；`adb shell pm grant ...` 预期失败 |
| `SYSTEM_ALERT_WINDOW` | 特殊 app-op；用户需在设置中授予“显示在其他应用上层” | 没有 PICO OS 6 公开文档；企业旧设备有 `SYS_OPS_PERMISSION_ALERT_WINDOW` | **未确认**；OS 6 是否可授权/是否渲染 overlay 未知 | `adb shell appops get com.ericshpy.maogepao SYSTEM_ALERT_WINDOW`；`Settings.canDrawOverlays`；`adb shell cmd package resolve-activity --brief -a android.settings.action.MANAGE_OVERLAY_PERMISSION`；1×1 overlay 实测 |
| `POST_NOTIFICATIONS` | Android 13+ 运行时权限 | 项目已声明并在设备上工作 | **可用**（项目实测） | 执行 `adb shell dumpsys package com.ericshpy.maogepao`，在输出中查找 `POST_NOTIFICATIONS`；通知实测 |

> 说明：PICO OS 6 是 Android 定制系统，但以上权限的“系统设置页是否存在、是否允许普通应用申请、是否真的渲染”都没有公开文档；必须在 OS 6 真机上验证，不能仅凭 Android 文档假定。

#### 3.7.6 最小验证方法（后续真机）

**验证 A：没有 Stage 时 `restoreWindowContainer` 的行为**

```bash
# 在应用的 Service/Activity 中调用：
# navigator.restoreWindowContainer(PET_WINDOW_ID, "pet")
adb logcat | grep -iE "There is no stage open|restoreSpatialContainer"
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity|com.ericshpy.maogepao"
```

预期：抛 `IllegalStateException("There is no stage open")`，窗口不恢复；确认当前项目不可用。

**验证 B：有 Stage 时 `restoreWindowContainer` 是否是非 Activity 路径**

```bash
# 先在应用内打开一个 Stage（前台操作），最小化宠物窗口，
# 再由 Service/Compose 调用 restoreWindowContainer(PET_WINDOW_ID, "pet")
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity"
adb logcat | grep -iE "Background activity launch|restoreSpatialContainer|setVisible"
```

预期：顶部 Activity 不变；窗口通过 `setVisible(true)` 恢复；如果顶部 Activity 变化，说明仍走了 Activity 启动路径。

**验证 C：内部 `setVisible` 反射（仅调试，不建议生产）**

```kotlin
// 仅用于 throwaway 调试，不要提交业务代码
val manager = Class.forName("com.pico.spatial.core.container.SpatialContainerManager")
val getContainers = manager.getMethod("getContainers\$spatialsdk_core_core")
val containers = getContainers.invoke(manager.getField("INSTANCE").get(null)) as Map<*, *>
// 找到 WindowContainer 后：
// container.getContainerInstance$spatialsdk_core_core().setVisible(true)
```

如果反射抛 `NoSuchMethodException` / `IllegalAccessException`，或调用后窗口仍不可见，说明该路径不可用；不要继续投入。

**验证 D：Full Space 下通知横幅**

```bash
# 打开 PICO Connect/串流/全屏应用，使其处于 Full Space
# 发送本地高优先级通知或 Push Pack heads_up=1
adb shell dumpsys notification --noredact | grep -A30 com.ericshpy.maogepao
adb shell dumpsys activity service com.android.systemui/.dump.SystemUIAuxiliaryDumpService
```

记录横幅是否出现、持续时长、点击后是否把本应用带回前台。

---

## 4. 可行方案清单

### 4.1 总表

| 编号 | 方案 | 代码可行性 | 需要权限 / Manifest | 被系统拦截风险 | 推荐度 |
|---|---|---|---|---|---|
| A | 通知点击直达 Activity / WindowContainer | 高 | `POST_NOTIFICATIONS`；通知渠道 | 低；必须用户点击；不要用 Service/Receiver 中转 | ★★★★★ |
| B | 应用仍有可见窗口时自动置前 | 中高 | 无新增 | 中；窗口不可见/Full Space 时会被 BAL 拦截 | ★★★★ |
| C | 本地高优先级通知（当前方案） | 高 | `POST_NOTIFICATIONS`；通知渠道 | 横幅不保证；通知中心可靠 | ★★★★ |
| D | Push Pack + `notification_heads_up=1` | 中 | Push 服务、Platform Service SDK、Push Token、服务端 REST | 中；OS 6 兼容性未确认；仍不自动开窗 | ★★★ |
| E | FGS 保进程 / SSE（当前方案） | 高 | `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC` | 低；但 6 小时/24 小时限制；不保窗口 | ★★★★ |
| F | Full-screen Intent | 高（代码） | `USE_FULL_SCREEN_INTENT` + 用户特殊授权 | 高；仅锁屏全屏；Android 14 限制；PICO 未确认 | ★ |
| G | `SYSTEM_ALERT_WINDOW` 悬浮窗 | 中（代码） | `SYSTEM_ALERT_WINDOW` + 用户授权 | 很高；PICO OS 6 是否支持未确认 | ★ |
| H | Platform Service `launchApp` | 中 | `platform-service-social`、`pvr.app.id`、应用注册 | 高；OS 6 兼容性和后台行为未确认 | ★★ |
| I | 企业设备 API（`pbsStartActivity` / `pbsAppKeepAlive` / 全局对话框） | 中（仅企业） | 企业 SDK / TobService / 企业分发 | 不适用于消费者 OS 6 | ★（仅企业） |
| J | 系统应用 / 预装 / `START_ACTIVITIES_FROM_BACKGROUND` | 低（普通应用不可得） | 平台签名 / 预装 / 白名单 | 不可行 | ☆ |
| K | PiP / Bubbles | 低 | 对应 Android 能力 | 未确认；空间应用大概率不支持 | ☆ |
| L | 产品设计：让宠物留在 Shared Space 可见 | 无需新 API | 无 | 用户最小化/Full Space 时仍会隐藏 | ★★★ |
| M | `restoreWindowContainer` 非 Activity 可见性开关 | 中（仅 Stage 打开时） | 无新增 | 不是 BAL，但当前应用无 Stage；打开 Stage 会切 Full Space | ★（当前不适用） |
| N | 反射内部 `BaseAppContainer.setVisible` | 低（隐藏 API） | 无（但需要系统类可达） | 未公开、可能被隐藏 API/系统策略拦截；Full Space 下大概率无效 | ☆ |

---

### 方案 A：通知点击直达 Activity / WindowContainer（首选）

**结论**：最可靠、最符合平台设计的“把宠物窗口带到用户眼前”的方式；前提是用户点击通知。

**代码可行性**

- 高。通知的 `contentIntent` 用 `PendingIntent.getActivity(...)` 直接指向 `LaunchActivity`；通知 action 也指向 Activity。
- 项目已有实现：`SystemNotificationPublisher.activityPendingIntent()` 使用 `Intent(appContext, LaunchActivity::class.java)` + `FLAG_ACTIVITY_NEW_TASK | CLEAR_TOP | SINGLE_TOP`。[P3][P5]
- 如果应用进程还活着，`LaunchActivity.onNewIntent()` 可以拿到 `EXTRA_OPEN_HISTORY`，并可通过 `openWindowContainer` 显示宠物/历史窗口。[P5]
- 不要用 `PendingIntent.getService()` / `getBroadcast()` 再在 Service/Receiver 里 `startActivity()`；Android 12+ 会把它判定为通知 trampoline 并拦截。[A5]

**权限 / Manifest**

- `android.permission.POST_NOTIFICATIONS`（已有）。[P1]
- 通知渠道（已有 `IMPORTANCE_HIGH`）。[P3]
- 不需要 `SYSTEM_ALERT_WINDOW`、不需要 `START_ACTIVITIES_FROM_BACKGROUND`。

**被系统拦截风险**

- 低。用户点击通知时，系统发送 PendingIntent，属于 BAL 例外。[A1]
- 仍需注意：
  - 用户拒绝通知权限或关闭渠道 → 通知不出现；
  - 通知被用户划掉 → 没有点击入口；
  - Android 15 targetSdk 35 对 PendingIntent 创建者有默认限制；建议在创建 PendingIntent 时使用 `ActivityOptions.setPendingIntentCreatorBackgroundActivityStartMode(MODE_BACKGROUND_ACTIVITY_START_ALLOWED)` 做加固（系统作为发送方通常已有权限，但显式 opt-in 更稳）。[A3]
  - 如果点击后只是 `LaunchActivity` 的 `onNewIntent`，要确保窗口确实被带回前台；必要时在 `onNewIntent` 中调用 `openWindowContainer`，并验证。不要依赖 `ActivityManager.moveTaskToFront`：它同样受后台启动/任务前置限制，不是稳定绕过手段。

**验证方法**

1. 应用退到后台/最小化，触发一条真实通知。
2. 用控制器/手势点击通知主体和“查看历史”按钮。
3. 检查：
   - `adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity|com.ericshpy.maogepao"`
   - `adb shell dumpsys window windows | grep -E "mCurrentFocus|mFocusedApp|com.ericshpy.maogepao"`
   - `adb logcat -s ActivityTaskManager | grep -i "background activity launch"`（应无 blocked）
   - `adb logcat | grep -i "Indirect notification activity start"`（应无 trampoline）
4. 截图/录屏确认宠物窗口可见、可交互。
5. 冷启动/热启动各测一次：进程被杀时点击通知应冷启动 `LaunchActivity`；进程存活时应走 `onNewIntent`。

**证据**：[A1][A3][A5][P3][P5]

---

### 方案 B：应用仍有可见窗口时自动置前（best-effort）

**结论**：如果通知到达时宠物窗口还在用户视野里（例如 Shared Space 中与另一个 2D 应用共存，只是没有焦点），可以尝试自动把宠物窗口带回前台；如果窗口已最小化或处于 Full Space，则不要尝试，直接走通知。

**代码可行性**

- 中高。需要一个“应用是否仍有可见窗口”的判断：
  - 现有 `AppVisibility` 用 Activity 的 `onActivityStarted/Stopped` 计数；窗口可见但无焦点时通常仍处于 started 状态，可作为近似判断。[P7]
  - 更精确的是在 Compose 内容里监听 `LocalSpatialContainerStateManager.current.isSighted / isOnstage`，把状态写到共享对象；但 Service 不能直接读 Compose State，需要桥接。[L2]
  - 也可以先调用 `context.getSelfSpaceState()`；如果是 `SpaceState.FULL_SPACE`，直接放弃自动置前（后台调用时该值的可靠性需实测）。[L4]
- 自动置前调用：
  - 对独立宠物浮窗：`context.openWindowContainer(PET_WINDOW_ID, "pet")`（同 id + 非空 tag 复用并带回前台）。[O3][L1]
  - 对默认宠物窗口：更稳妥的是 `startActivity(Intent(context, LaunchActivity::class.java).addFlags(NEW_TASK|SINGLE_TOP|CLEAR_TOP))`；默认容器是否支持用 `openWindowContainer` 复用一个已存在实例，**未确认**。
  - **不要用 `restoreWindowContainer` 作为替代**：它虽然是非 Activity 的 `setVisible(true)`，但要求当前应用有 Stage 打开；当前项目没有 Stage，会抛 `IllegalStateException("There is no stage open")`。详见 3.7。
- 如果判断为不可见，不要调用；直接发通知，等待用户点击。

**权限 / Manifest**

- 无新增权限。
- 如果从 Service 调用 `startActivity`，Intent 必须有 `FLAG_ACTIVITY_NEW_TASK`。

**被系统拦截风险**

- 中。取决于“可见窗口”是否被系统认可：
  - Android BAL 例外包含“应用有可见窗口”；[A1]
  - Android 15 起，非可见窗口不算；[A3]
  - PICO 是否把 WindowContainer 的可见状态计入 Android 的 visible window，**未确认**；需要真机验证。
- 如果窗口被其他应用完全遮挡（`isOnstage=false` 但 `isSighted=true`），是否算“可见”可能取决于系统；不要把它当作必然成功。
- Full Space 下其他应用窗口被隐藏，必然没有可见窗口，必然被拦截。

**验证方法**

1. Shared Space：打开宠物 + 另一个普通 2D 应用，让宠物仍在视野内但无焦点；触发通知；观察宠物是否自动到前台。
2. 最小化宠物；触发通知；预期被拦截，Logcat 出现 `Background activity launch blocked!`。
3. 打开一个 Stage/串流全屏应用；触发通知；预期被拦截。
4. 记录 `isFocused / isOnstage / isSighted` 与 `getSelfSpaceState()` 的前后变化。
5. 对比“自动置前成功”和“被拦截”两组日志，确定产品可用边界。

**证据**：[A1][A3][L2][L4][O3][P7]

---

### 方案 C：本地高优先级通知（当前方案，横幅 best-effort）

**结论**：通知中心是可靠的提醒载体；横幅不保证。当前代码已经走在正确方向上，但产品文案不能承诺“必弹横幅”。

**代码可行性**

- 高。当前 `SystemNotificationPublisher` 已经使用：[P3]
  - `NotificationChannel.IMPORTANCE_HIGH`
  - `NotificationCompat.PRIORITY_HIGH`
  - `CATEGORY_MESSAGE`
  - `setGroup` / `setOnlyAlertOnce`
  - `contentIntent` + “查看历史” action
- 可改进（不在本次改代码范围）：
  - `setNumber(totalCount)` 让支持角标的 Launcher 显示数字；
  - 为不同来源建立不同渠道，让用户可单独控制；
  - 避免高频更新触发重复打扰；`setOnlyAlertOnce` 只对同一通知 ID 生效。

**权限 / Manifest**

- `POST_NOTIFICATIONS`（已有）。[P1]
- 通知渠道（已有）。
- 不需要 FGS 权限；通知本身不依赖 FGS。

**被系统拦截风险**

- 通知发布本身风险低；横幅展示风险高：
  - Android 官方明确不保证提醒行为；[A6][A7]
  - PICO 本地通知的 heads-up 策略没有公开文档；[T3]
  - 实测只有约 6 秒 `SystemUITipArea`，之后没有稳定横幅。[T3]
- 用户关闭渠道/勿扰/休眠时，通知可能不提醒。

**验证方法**

1. 后台状态下连续发 10 条通知，记录每条横幅出现时间/持续时长/是否可见。
2. 分别在亮屏、休眠、勿扰、应用前台/后台/Full Space 下测试。
3. `adb shell dumpsys notification --noredact | grep -A20 com.ericshpy.maogepao` 确认通知存在。
4. 截图对比通知中心与横幅；如果横幅不稳定，产品文案改为“通知中心提醒”。

**证据**：[A6][A7][P3][T3]

---

### 方案 D：Push Pack + `notification_heads_up=1`（需要服务端与平台服务集成）

**结论**：如果产品必须有稳定横幅，这是 PICO 官方唯一写明“始终弹出”的能力；但它仍然只是通知，不会自动打开宠物窗口。

**代码可行性**

- 中。需要：
  1. 在 PICO 开发者平台为目标应用启用 Push 服务；[O7]
  2. 接入 PICO Platform Service SDK 的 `platform-service-push`；[O9]
  3. 声明 `PushMessageService` 子类及 `${applicationId}.action.PPS_MESSAGE_EVENT` receiver（如果使用“消息”类型）；[O7]
  4. 调用 `PPSPushClient.register(appKey, callback)` 获取 Push Token；[O7]
  5. 服务端用 Push Token 调用 REST API，设置 `push_type=1`、`notification.notification_heads_up=1`、`open_type`、`open_action`。[O7][O8]
- 通知点击由系统处理，`open_type=1` 打开首页，`open_type=3` 跳转应用内页面，`open_type=4` 自定义跳转；`open_action` 可传 deep link/schema。[O8]

**权限 / Manifest**

- Platform Service SDK 依赖：`com.pico.pps:platform-service-push`（以及通用 `PPSSdkCore.init`）。[O9]
- `<meta-data android:name="pvr.app.id" android:value="..."/>`。[O9]
- 如果使用消息推送：`<receiver android:name="...PushMessageService" android:exported="true">` + `<intent-filter><action android:name="${applicationId}.action.PPS_MESSAGE_EVENT"/></intent-filter>`。[O7]
- 需要 PICO 开发者平台启用 Push 服务、获取 App Key/App Secret；服务端保存 Push Token。

**被系统拦截风险**

- 中：
  - `notification_heads_up=1` 文档写“始终弹出”，但仍可能受用户勿扰/系统设置影响；需实测。
  - **Platform Service SDK 接入文档只列 PICO Neo3 / PICO 4 / PICO 4 Ultra，没有列 PICO OS 6 / Space Pro**；OS 6 是否支持 Push Pack 和 `platform-service-push`，**未确认**，需要向 PICO 确认或在 OS 6 设备上做最小验证。[O9][O11]
  - 测试阶段 1000 台/天限制；正式推送需要应用上线/权限。[O7]
  - 仍需用户点击才会打开宠物窗口；不会自动顶窗。

**验证方法**

1. 在开发者平台启用 Push，拿到 App Key/Secret，集成 SDK，注册得到 Push Token。
2. 服务端分别发送 `notification_heads_up=0/1/2` 的测试推送。
3. 在应用前台/后台/Full Space/休眠下截图，记录横幅是否出现、持续时长、点击后是否打开正确页面。
4. `adb shell dumpsys notification --noredact` 检查系统通知记录。
5. 如果 OS 6 上 SDK 初始化失败或收不到 Token，记录错误码，向 PICO 提工单确认 OS 6 支持情况。

**证据**：[O7][O8][O9][O11]

---

### 方案 E：FGS 保进程 / SSE（当前方案）

**结论**：保留。它解决“后台进程被杀导致 SSE 断”，不解决“窗口可见”。

**代码可行性**

- 高。项目已有 `PetForegroundService`，使用 `dataSync` 类型。[P4]
- `SpatialApplication` 在启动和 Activity 回到前台时补启动 FGS。[P2]

**权限 / Manifest**

- `android.permission.FOREGROUND_SERVICE`（已有）。[P1]
- `android.permission.FOREGROUND_SERVICE_DATA_SYNC`（已有）。[P1]
- `android:foregroundServiceType="dataSync"`（已有）。[P1]
- 常驻通知渠道（已有 `IMPORTANCE_LOW`）。[P4]

**被系统拦截风险**

- 启动时机风险：Android 12+ 后台启动 FGS 有限制；项目通过在 Activity 可见时启动/重试来规避。[A2][P2]
- 时长风险：targetSdk 35 的 `dataSync` FGS 24 小时内累计 6 小时；超时后必须停止，否则系统抛异常。[A3][A9]
- `BOOT_COMPLETED` 不能启动 `dataSync` FGS（Android 15）。[A3]
- 不保窗口；Full Space 下窗口仍然不可见。

**验证方法**

1. `adb shell dumpsys activity services com.ericshpy.maogepao | grep -E "ServiceRecord|isForeground|foregroundServiceType"`。
2. `adb shell dumpsys activity processes | grep -A5 com.ericshpy.maogepao` 看进程 importance。
3. 用 `adb shell am compat enable FGS_INTRODUCE_TIME_LIMITS com.ericshpy.maogepao` 和 `adb shell device_config put activity_manager data_sync_fgs_timeout_duration <ms>` 缩短超时，验证 `Service.onTimeout()` 行为。
4. 切 Full Space/串流，确认进程存活但窗口不可见（预期）。

**证据**：[A2][A3][A9][P1][P2][P4][T1]

---

### 方案 F：Full-screen Intent（高风险，不建议作为主路径）

**结论**：代码上可以做，但 Android 只在锁屏时全屏；解锁时只是展开通知；Android 14 起对非通话/闹钟应用限制；PICO 行为未确认，商店审核有风险。

**代码可行性**

- 高（代码层面）：
  ```kotlin
  val fullScreenIntent = Intent(context, LaunchActivity::class.java)
  val fullScreenPendingIntent = PendingIntent.getActivity(
      context, 0, fullScreenIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
  )
  builder.setFullScreenIntent(fullScreenPendingIntent, true)
  ```
- 需要检查 `NotificationManager.canUseFullScreenIntent()`（Android 14+）。[A4]

**权限 / Manifest**

- `<uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT" />`
- Android 14+ 可能需要用户通过 `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` 授予特殊权限。[A4]
- PICO OS 6 是否有对应设置页：**未确认**。

**被系统拦截风险**

- 高：
  - 锁屏才全屏；解锁状态只是通知展开；[A6]
  - Android 14 起默认只授予通话/闹钟类应用，其他应用可能被撤权；[A4][A10]
  - PICO OS 6 的锁屏/全屏语义不明确；
  - 商店审核可能视为滥用高优先级通知。
- 不能保证“用户正在别的应用里”时自动全屏。

**验证方法**

1. 检查 `NotificationManager.canUseFullScreenIntent()`。
2. 分别测试锁屏/解锁、应用前台/后台/Full Space。
3. 记录是否出现全屏 Activity；如果只在锁屏出现，说明它不能解决主场景。
4. 检查 Logcat 是否有权限拒绝/通知被降级。

**证据**：[A4][A6][A10]

---

### 方案 G：`SYSTEM_ALERT_WINDOW` 悬浮窗（未确认，需原型验证）

**结论**：Android 标准悬浮窗理论上是“跨应用可见”的唯一普通应用路径，但 PICO OS 6 是否支持渲染、是否可授权、是否算 BAL 例外，全部未确认。高风险，不建议作为主方案。

**代码可行性**

- 中：
  - 声明 `SYSTEM_ALERT_WINDOW`；
  - `Settings.canDrawOverlays(context)` 检查；
  - `Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))` 引导授权；
  - `WindowManager.addView(view, WindowManager.LayoutParams(TYPE_APPLICATION_OVERLAY, ...))`。
- 但在 VR 空间 compositor 中，`TYPE_APPLICATION_OVERLAY` 可能不显示，或只显示在 2D 兼容层；需要真机验证。

**权限 / Manifest**

- `<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />`
- 用户必须在系统设置中授予“显示在其他应用上层”；部分系统没有该设置页。
- Android 15 起，FGS/BAL 的 SAW 例外要求当前有可见的叠加窗口。[A3]

**被系统拦截风险**

- 很高：
  - PICO OS 6 没有公开的 overlay 文档；
  - PICO 企业设备有 `SYS_OPS_PERMISSION_ALERT_WINDOW` 企业 API，但不能外推到 OS 6 消费者设备；[O14]
  - 悬浮窗可能被 PICO 系统 UI 忽略/裁剪；
  - 商店审核、隐私和用户体验风险高；
  - 如果用户不授权，方案完全失效。

**验证方法**

1. `adb shell appops get com.ericshpy.maogepao SYSTEM_ALERT_WINDOW`；`Settings.canDrawOverlays` 返回 true/false。
2. 尝试打开 `ACTION_MANAGE_OVERLAY_PERMISSION` 设置页；如果页面不存在或无法授权，直接判定不可用。
3. 添加一个 1×1 的测试 overlay，在 Shared Space / Full Space / 其他应用前台分别截图，确认是否可见。
4. 在 overlay 可见时，从后台尝试 `startActivity`，看是否触发 BAL 豁免；检查 Logcat。
5. 如果 overlay 不渲染或权限不可授予，放弃该方案。

**证据**：[A3][O14] + 【未确认】

---

### 方案 H：PICO Platform Service `launchApp`（OS 6 兼容性未确认）

**结论**：PICO 有 `ApplicationService.launchApp` / Kotlin `launchApp` 可以通过包名启动应用；如果它由 PICO 系统服务执行，理论上可能绕过应用自身的 BAL。但文档没有说明后台调用行为，且 Platform Service SDK 文档没有列 OS 6。

**代码可行性**

- 中：
  ```kotlin
  // 需要先初始化 PicoSocialClient（文档要求在 Launch Activity 启动时 init）
  // LaunchAppOptions 的具体构造方式以接入的 PPS SDK 版本为准
  val options = LaunchAppOptions(
      targetPackageName = "com.ericshpy.maogepao",
      targetAppId = null,
      deepLinkMessage = null,
  )
  PicoSocialClient.getSocialClient(activity).launchApp(options)
  ```
- `PicoSocialClient.init(activity)` 要求传入 Activity；如果应用在后台，Activity 已 stop，但对象可能仍可用；后台调用是否有效 **未确认**。[O10]
- 如果调用自身包名，可能把应用带回前台；也可能只是打开 Launcher 首页/无操作，需要实测。

**权限 / Manifest**

- 依赖 `com.pico.pps:platform-service-social`（以及 `PPSSdkCore.init`）。[O9]
- `<meta-data android:name="pvr.app.id" android:value="..."/>`。[O9]
- 需要在 PICO 开发者平台注册应用、配置 App ID；社交互动服务可能需要额外启用/审核。

**被系统拦截风险**

- 高：
  - Platform Service SDK 接入文档的设备列表只有 Neo3 / PICO 4 / PICO 4 Ultra，没有 OS 6 / Space Pro；[O9][O11]
  - `launchApp` 文档没有说明后台调用、被启动应用的前台状态、BAL 行为；
  - 可能需要 Activity 处于前台/可见；
  - 如果包名不被识别，可能打开商店详情页；
  - 审核/平台服务开通风险。

**验证方法**

1. 在独立分支/样例中集成 `platform-service-social`，确认 OS 6 上 SDK 能初始化。
2. 在 `LaunchActivity` 初始化 `PicoSocialClient`。
3. 应用退到后台，从 Service 调用 `launchApp(self)`；记录返回的 `Task<String>` 错误信息和 `dumpsys activity activities` 顶部 Activity。
4. 对比“前台调用”和“后台调用”的结果；如果后台无效，方案不可用。
5. 向 PICO 提工单确认 OS 6 是否支持 Platform Service SDK / `launchApp`。

**证据**：[O9][O10][O11] + 【未确认】

---

### 方案 I：企业设备 API（仅企业设备，不适用于当前消费者 OS 6）

**结论**：PICO 企业服务提供 `pbsStartActivity`、`pbsAppKeepAlive`、`keepAliveBackground`、开机自启 Service、`pbsRequestSystemPermissionAsync(SYS_OPS_PERMISSION_ALERT_WINDOW)` 等能力；但适用设备是 PICO 4E、Neo3 企业版、G3、Neo3 Pro 等，不是 PICO OS 6 / Space Pro。[O14]

**代码可行性**

- 仅企业 SDK / TobService 环境可用。
- `pbsStartActivity` 可以由企业服务启动指定 Activity；`pbsAppKeepAlive` 提升进程优先级；`SYS_OPS_PERMISSION_ALERT_WINDOW` 授予 ALERT_WINDOW 权限。[O14]
- `showGlobalMessageDialog` / `showGlobalTipsDialog` / `showGlobalDialogByType` 等可以弹出系统级全局对话框（最接近 overlay），但仍只是消息/状态类对话框；是否支持自定义内容/动画未确认，也不是任意常驻窗口。[O16]

**权限 / Manifest**

- 企业 SDK / `ToBServiceHelper` / `IToBServiceProxy`。
- 企业分发、设备管理平台、设备白名单/权限。
- 不是普通应用商店可用的权限。

**被系统拦截风险**

- 不适用于当前消费者 OS 6 项目；OS 6 兼容性未确认。
- 企业设备型号/系统版本限制明确写在文档中。[O14]

**验证方法**

- 仅在企业设备上验证；当前项目不适用。
- 如未来走企业渠道，用 `pbsGetCurrentLauncher`、`pbsStartActivity`、`pbsAppKeepAlive` 做最小验证。
- 如验证“全局对话框”能否作为系统级提示：在企业设备上调用 `showGlobalMessageDialog` / `showGlobalDialogByType`，让另一个应用处于前台，截图确认是否覆盖；记录设备型号、PUI 版本、TobService 版本。

**证据**：[O14]

---

### 方案 J：系统应用 / 预装 / `START_ACTIVITIES_FROM_BACKGROUND`（普通应用不可行）

**结论**：`START_ACTIVITIES_FROM_BACKGROUND` 是特权权限，普通第三方应用拿不到；需要平台签名、预装或系统白名单。这不是当前项目可走的产品路径。

**代码可行性**

- 低（普通应用不可得）。
- 如果成为系统应用/预装应用，可能可以持有该权限；但涉及 PICO 合作、平台签名、预装审核，不是应用内代码能解决的。

**权限 / Manifest**

- `android.permission.START_ACTIVITIES_FROM_BACKGROUND`（signature/privileged）。
- 或设备所有者/资料所有者等企业角色。

**被系统拦截风险**

- 普通应用声明也拿不到；会被系统拒绝。
- 商店审核不接受“要求系统特权”的普通应用。

**验证方法**

- 仅在系统签名/预装环境中验证；当前项目不适用。

**证据**：[A1]

---

### 方案 K：PiP / Bubbles（未确认，不建议）

**结论**：Android 的 PiP/Bubbles 可以浮在其他应用上，但 PICO OS 6 空间应用没有公开支持文档；WindowContainer 能否进入 PiP、是否会被空间合成器渲染，均未确认；Bubbles 依赖系统通知 UI。两者都不建议作为主方案。

**代码可行性**

- 低：需要 Activity 进入 PiP；PICO 空间容器是否支持 `enterPictureInPictureMode()` 未确认。
- Bubbles 需要通知渠道、用户授权和系统支持；PICO 未确认。

**权限 / Manifest**

- PiP：`android:supportsPictureInPicture="true"`、`android:resizeableActivity="true"`。
- Bubbles：通知渠道 + 用户允许气泡。

**被系统拦截风险**

- 高：PICO OS 6 可能根本不渲染 PiP/Bubbles；没有文档依据。

**验证方法**

- 在真机上做最小 Activity 的 PiP/Bubbles 测试；如果系统不支持，放弃。

**证据**：Android 通用能力 + 【未确认】

---

### 方案 L：产品设计——让宠物留在 Shared Space 可见（无需新 API）

**结论**：这是最现实的“宠物一直在”方案：只要用户不最小化宠物窗口，且当前其他应用仍在 Shared Space，宠物窗口可以和别的 2D 应用共存。它不是“后台自动顶窗”，但能减少“通知来了窗口在后台”的概率。

**代码可行性**

- 无需新 API。现有默认 WindowContainer 已经支持多窗口共存。[O2]
- 可以做产品引导：告诉用户“把宠物留在空间里，不要最小化”；在宠物窗口被最小化时，用通知提醒用户点开。
- 不要主动打开 Stage/Full Space 来“保住”宠物，因为那会把用户当前应用挤掉。

**权限 / Manifest**

- 无新增。

**被系统拦截风险**

- 用户最小化 → 窗口隐藏；
- 其他应用进入 Full Space → 宠物隐藏；
- 用户关闭窗口 → `ON_DESTROY`；
- 系统回收进程 → 需要 FGS/重连。

**验证方法**

1. 打开宠物 + 另一个普通 2D 应用（Shared Space），确认两个窗口同时可见。
2. 打开 Stage/串流/全屏视频，确认宠物被隐藏。
3. 最小化宠物，确认 `ON_PAUSE → ON_STOP`，通知仍能发出。
4. 记录不同场景下的用户路径，决定产品文案。

**证据**：[O2][L2][L3][L5]

---

### 方案 M：`restoreWindowContainer` 非 Activity 可见性开关（Stage-only，当前不适用）

**结论**：这是公开 API 里唯一不启动 Activity、只切换已有容器可见性的路径；但它要求当前应用已有 Stage 打开。当前项目没有 Stage，因此不可用；为了用它而打开 Stage 会切 Full Space，反而把用户当前应用挤掉。

**代码可行性**

- 中。调用：
  ```kotlin
  // 必须在容器内容里获取 navigator（LocalSpatialNavigator.current）
  val navigator = LocalSpatialNavigator.current
  // 仅在应用已有 Stage 打开时可用；否则抛 IllegalStateException("There is no stage open")
  navigator.restoreWindowContainer(PET_WINDOW_ID, "pet")
  // 反向：navigator.minimizeWindowContainer(PET_WINDOW_ID, "pet")
  // 公开文档只展示 SpatialNavigator 版本；SDK 字节码里还有 Context 版本，
  // 但 Service/Application Context 调用是否受支持、是否仍要求 Stage，以实际 SDK 为准。
  ```
- SDK 实现：`restoreWindowContainer` → `BaseAppContainer.setVisible(true)`；`minimize` → `setVisible(false)`；不经过 `startActivity`。[L7] +【SDK 实现证据】

**权限 / Manifest**

- 无新增权限；不需要 `SYSTEM_ALERT_WINDOW`、不需要 `START_ACTIVITIES_FROM_BACKGROUND`。
- 需要应用自己已经打开一个 Stage（`openStage`），而 `openStage` 本身是 Activity 启动并切 Full Space。

**被系统拦截风险**

- 不走 BAL，但受 PICO 系统空间策略约束：
  - 没有 Stage → 直接 `IllegalStateException`；
  - 其他应用 Full Space 时调用 → 是否被系统忽略/覆盖，**未确认**；
  - 如果本应用曾打开 Stage、`isStageOpen` 仍为 true，行为也**未确认**。
- 打开 Stage 会让本应用进入 Full Space，隐藏其他应用窗口；这与“不打扰用户当前应用”的目标冲突。

**验证方法**

```bash
# 无 Stage 调用 restore，预期异常
adb logcat | grep -iE "There is no stage open|restoreSpatialContainer"
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity|com.ericshpy.maogepao"

# 有 Stage 时调用 restore，检查顶部 Activity 是否不变
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity"
adb logcat | grep -iE "Background activity launch|restoreSpatialContainer|setVisible"
```

**证据**：[L7][L12] +【SDK 实现证据】

---

### 方案 N：反射内部 `BaseAppContainer.setVisible`（隐藏 API，不推荐）

**结论**：技术上可以尝试用反射跳过 Stage 检查，直接调用系统容器对象的 `setVisible(true)`；但这不是公开 API，没有兼容性承诺，可能被隐藏 API/系统策略拦截，Full Space 下大概率无效。**不能作为产品方案。**

**代码可行性**

- 低。示意（仅 throwaway 调试）：
  ```kotlin
  val managerClass = Class.forName("com.pico.spatial.core.container.SpatialContainerManager")
  val instance = managerClass.getField("INSTANCE").get(null)
  val getContainers = managerClass.getMethod("getContainers\$spatialsdk_core_core")
  val containers = getContainers.invoke(instance) as Map<*, *>
  // 找到目标 WindowContainer 后，反射调用其 containerInstance.setVisible(true)
  ```
- `BaseAppContainer` 是 PICO 系统侧类，不在公开 API 参考中，也不在普通应用编译类路径。[L12]

**权限 / Manifest**

- 无新增权限；但需要能访问到系统侧类/对象，可能受 hidden API 限制。

**被系统拦截风险**

- 很高：
  - 非公开 API，随时可能变化/被移除；
  - 可能被 hidden API  enforcement、R8、系统权限校验拦截；
  - 只可能影响本应用自己的容器；其他应用 Full Space 时可能被系统忽略；
  - 可能破坏 `isFocused/isOnstage` 状态机。

**验证方法**

- 仅在 throwaway 调试包中尝试；捕获 `NoSuchMethodException` / `IllegalAccessException` / `InvocationTargetException`；
- `adb logcat | grep -iE "hidden api|setVisible|SpatialContainer"`；
- 在 Shared Space / 其他应用 Full Space 下分别截图；
- 如果窗口仍不可见或日志出现 hidden API 警告，放弃。

**证据**：[L12] +【SDK 实现证据】+【未确认】

---

## 5. 推荐组合

### 5.1 当前版本可落地（不改平台假设）

1. **保留方案 E**：`PetForegroundService` 保 SSE/进程，但接受 6 小时/24 小时限制，准备重连。
2. **保留方案 C**：本地高重要性通知 + 通知中心；“查看历史” action 指向 Activity。
3. **实施方案 A**：确保所有通知点击都直接 `PendingIntent.getActivity` 到 `LaunchActivity`，不要经过 Service/Receiver；在 `LaunchActivity.onNewIntent` 中把宠物/历史窗口带回前台。
4. **实施方案 B（可选）**：只在 `AppVisibility` 认为窗口仍可见时尝试自动 `openWindowContainer`；不可见时直接发通知，不尝试。
5. **实施方案 L**：产品引导用户把宠物留在 Shared Space；不要主动开 Stage。
6. **不要采用方案 M/N**：`restoreWindowContainer` 需要 Stage，当前项目没有；为了用它打开 Stage 会把用户当前应用挤掉。反射 `BaseAppContainer.setVisible` 不是公开 API，不能作为产品方案。
7. **Full Space 场景（PICO Connect/串流/全屏应用）**：承认系统已隐藏本应用窗口，不做自动顶窗；用系统通知/横幅让用户点击回来。官方没有让普通第三方窗口覆盖别人 Full Space 的公开能力。详见 3.7.4。

### 5.2 需要平台确认 / 下一阶段

1. **方案 D**：如果“稳定横幅”是硬需求，向 PICO 确认 OS 6 是否支持 Push Pack / Platform Service SDK；在 OS 6 真机上做最小 Push 验证。
2. **方案 H**：如果希望“系统帮忙拉起应用”，验证 `launchApp` 在 OS 6 后台是否可用；不可用就不要依赖。
3. **方案 G**：只有在产品能接受高风险、且真机验证 overlay 可见/可授权时，才考虑；否则放弃。
4. **方案 M**：向 PICO 确认 `restoreWindowContainer` 在“其他应用处于 Full Space”时是否有任何效果；按当前文档与实现，预期无效或不适用。

### 5.3 不建议做

- 方案 F（Full-screen Intent）作为普通消息提醒；
- 方案 G（悬浮窗）作为主路径；
- 方案 J（系统特权）作为产品需求；
- 方案 K（PiP/Bubbles）在没有 PICO 文档支持前投入；
- 任何“后台静默自动抢焦点”的设计。

### 5.4 决策树

```text
通知到达
├─ 应用有可见窗口?（Shared Space 中宠物仍可见）
│   ├─ 是 → 尝试 openWindowContainer/startActivity（方案 B，best-effort）
│   └─ 否 → 发通知（方案 C）
│           ├─ 需要强横幅? → Push Pack heads_up=1（方案 D，需确认 OS 6）
│           └─ 用户点击通知/按钮 → LaunchActivity（方案 A，可靠）
└─ 其他应用处于 Full Space? → 本应用窗口已被系统隐藏，只能走通知/点击（方案 A/C/D）
```

---

## 6. 验证手册（后续真机使用，本次未执行）

### 6.1 窗口/Activity 状态

```bash
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity|com.ericshpy.maogepao"
adb shell dumpsys window windows | grep -E "mCurrentFocus|mFocusedApp|com.ericshpy.maogepao"
adb shell dumpsys activity processes | grep -A8 com.ericshpy.maogepao
```

关键 Logcat：

```bash
adb logcat -s ActivityTaskManager | grep -iE "background activity launch|blocked"
adb logcat | grep -iE "Indirect notification activity start|trampoline"
```

### 6.2 通知

```bash
adb shell dumpsys notification --noredact | grep -A30 com.ericshpy.maogepao
adb shell dumpsys activity service com.android.systemui/.dump.SystemUIAuxiliaryDumpService
```

- 检查通知是否存在、渠道重要性、横幅是否出现；
- 点击通知后检查顶部 Activity；
- 记录 `SystemUITipArea` 出现时长，判断横幅是否可依赖。

### 6.3 FGS

```bash
adb shell dumpsys activity services com.ericshpy.maogepao | grep -E "ServiceRecord|isForeground|foregroundServiceType|startRequested"
```

Android 15 `dataSync` 超时测试：

```bash
adb shell am compat enable FGS_INTRODUCE_TIME_LIMITS com.ericshpy.maogepao
adb shell device_config put activity_manager data_sync_fgs_timeout_duration 60000
```

### 6.4 空间状态

在 Compose 内容中记录：

```kotlin
val context = LocalContext.current
val spaceState = context.getSelfSpaceState()
val focused by LocalSpatialContainerStateManager.current.isFocused
val onstage by LocalSpatialContainerStateManager.current.isOnstage
val sighted by LocalSpatialContainerStateManager.current.isSighted
```

对应日志与窗口前后状态对比，判断“可见窗口”是否成立。

### 6.5 Push Pack（如果进入验证）

1. 开发者平台启用 Push，获取 App Key/Secret；
2. 集成 `platform-service-push`，注册 Push Token；
3. 服务端发送 `notification_heads_up=0/1/2`；
4. 前台/后台/Full Space/休眠分别截图；
5. 记录 OS 6 上 SDK 初始化错误码（如有）。

### 6.6 Overlay（如果进入高风险原型）

```bash
adb shell appops get com.ericshpy.maogepao SYSTEM_ALERT_WINDOW
adb shell am start -a android.settings.action.MANAGE_OVERLAY_PERMISSION -d package:com.ericshpy.maogepao
adb shell dumpsys window windows | grep -iE "overlay|TYPE_APPLICATION_OVERLAY"
```

如果设置页不存在、权限无法授予、或 overlay 在 VR 空间不可见，直接判定不可用。

---

## 7. 未确认项与需要 PICO 确认的问题

以下问题公开文档没有给出确定答案，建议在真机/工单中确认：

1. PICO OS 6 是否对普通第三方应用开放 `SYSTEM_ALERT_WINDOW` / `TYPE_APPLICATION_OVERLAY`？overlay 是否会渲染在 VR 空间或 Full Space 应用之上？
2. PICO OS 6 是否对 BAL 有 OEM 豁免（例如 FGS、SpatialStubActivity、系统白名单）？还是完全沿用 Android 15 的限制？
3. PICO 是否把 WindowContainer 的 `isSighted` / `isOnstage` 计入 Android BAL 的“可见窗口”例外？
4. 本地 Android 通知在 PICO OS 6 的 heads-up 策略是什么？是否有稳定的横幅/提示区域？是否受勿扰、休眠、渠道重要性影响？
5. PICO OS 6 是否支持系统角标（badge）？`setNumber()` 是否会被 Launcher 展示？
6. Push Pack / Platform Service SDK 是否支持 PICO OS 6 / Space Pro？`notification_heads_up=1` 在 OS 6 上是否仍“始终弹出”？
7. `ApplicationService.launchApp` / Kotlin `launchApp` 能否从后台调用？是否会受 BAL 限制？是否支持 OS 6？
8. `openWindowContainer` 对默认容器（`NotificationPetWindow`）的复用语义：同 id + 非空 tag 是否会带回已有默认窗口，还是会创建新实例？
9. PICO OS 6 对 `dataSync` FGS 的实际回收策略是否与 Android 15 的 6 小时/24 小时一致？是否有企业/白名单例外？
10. PICO 商店审核对 Full-screen Intent、悬浮窗、频繁高优先级通知的态度和硬性规则。
11. `restoreWindowContainer` / `minimizeWindowContainer` 在 Stage 打开时是否完全走 `BaseAppContainer.setVisible`（非 Activity）；在其他应用 Full Space 时调用是否会被系统忽略或覆盖；如果本应用曾打开 Stage、`isStageOpen` 仍为 true，是否会出现跨 Full Space 的窗口恢复。
12. 通过反射调用内部 `BaseAppContainer.setVisible(true)` 是否可行；是否受 hidden API / 系统权限 / R8 限制；在 Full Space 下是否有任何效果。
13. PICO OS 6 是否支持 Platform Service / Push Pack 的当前版本；`notification_heads_up=1` 在 OS 6 的 Full Space 场景是否仍“始终弹出”。
14. PICO 是否有针对“用户处于其他应用 Full Space 时如何提醒/恢复本应用”的官方开发指南或推荐模式；目前只找到空间状态与设计原则，没有逐条通知应用指南。

---

## 8. 官方链接与本地来源

### 8.1 PICO 官方在线文档

- [O1] PICO Spatial SDK 文档入口：https://developer-cn.picoxr.com/document/spatial-sdk/
- [O2] 了解空间容器 & 空间状态：https://developer-cn.picoxr.com/document/spatial-sdk/learn-about-spatial-containers-and-space-states/
- [O3] 打开或关闭 WindowContainer：https://developer-cn.picoxr.com/document/spatial-sdk/open-or-close-window-containers/
- [O4] 声明 WindowContainer：https://developer-cn.picoxr.com/document/spatial-sdk/register-window-containers/
- [O5] 窗口设计指南：https://developer-cn.picoxr.com/document/spatial-design/window/
- [O6] 应用图标与分层设计：https://developer-cn.picoxr.com/document/spatial-design/app-icon/
- [O7] 使用 SDK 的 Push Pack 推送通知/消息：https://developer-cn.picoxr.com/document/platform_service/push-notifications-or-messages-using-the-sdk/
- [O8] Push Pack 服务端 API（`notification_heads_up` 0/1/2）：https://developer-cn.picoxr.com/reference/platform_service_server/latest/push-notifications-or-massages/
- [O9] 接入 PICO Platform Service SDK：https://developer-cn.picoxr.com/document/platform_service/integrate-the-pico-platform-service-sdk/
- [O10] 社交互动 API（`launchApp`）：https://developer-cn.picoxr.com/reference/platform_service/latest/social-interaction-api/
- [O11] PICO Space Pro & PICO OS 6 FAQ：https://developer.picoxr.com/document/discover/faqs-for-project-swan-and-pico-os-6/
- [O12] Multitasking vs. Fully Immersive：https://developer.picoxr.com/document/web/introduce-multitasking/
- [O13] PICO Unreal XR 插件（系统 UI 覆盖层相关能力）：https://developer-cn.picoxr.com/document/pico-unreal-pico-xr-guide/
- [O14] PICO 企业应用接口（`pbsStartActivity`、`pbsAppKeepAlive`、`SYS_OPS_PERMISSION_ALERT_WINDOW`）：https://business.picoxr.com/cn/doc/EnterpriseAPI-App
- [O15] PICO Spatial SDK API 参考：https://developer-cn.picoxr.com/spatial-api/index.html
- [O16] PICO 企业服务 EnterpriseAPI-Intro（全局对话框、适用企业设备、TobService 版本）：https://business.picoxr.com/us/doc/EnterpriseAPI-Intro
- [O17] 手柄振动反馈：https://developer-cn.picoxr.com/document/spatial-sdk/controller-haptic-feedback/
- [O18] 手柄追踪（ControllerTrackingProvider，仅 Full Space）：https://developer-cn.picoxr.com/document/spatial-sdk/controller-tracking/
- [O19] 空间音频概览（系统通知音推荐 Android MediaPlayer/SoundPool）：https://developer-cn.picoxr.com/document/spatial-sdk/spatial-audio-overview/
- [O20] PICO 开发资源总览（各 SDK 支持范围）：https://developer-cn.picoxr.com/document/discover/pico-sdks/
- [O21] 创建并运行 PICO Spatial 项目（推荐 6.3.4、6.3.x 只支持 OS 6 v6.3）：https://developer-cn.picoxr.com/document/spatial-sdk/create-your-first-spatial-app/
- [O22] PICO Unity SDK 介绍（OS 6、三种模式）：https://developer-cn.picoxr.com/document/pico-unity-quickstart/about-the-pico-unity-sdk/
- [O23] PICO Unity 资源页（Unity 6.2.0 / Integration SDK 3.4.0）：https://developer-cn.picoxr.com/resources/?platform=unity
- [O24] PICO Unreal SDK 介绍（OS 6、PICOOpenXR/PICOSpatial 插件）：https://developer-cn.picoxr.com/document/pico-unreal-quickstart/about-the-pico-unreal-sdk/
- [O25] PICO Unreal SDK 6.3.1 更新说明：https://developer-cn.picoxr.com/document/pico-unreal-release-notes/
- [O26] PICO OpenXR SDK 介绍（Native）：https://developer-cn.picoxr.com/document/native/openxr-mobile-sdk-overview/
- [O27] PICO OpenXR SDK 更新说明（3.0.0，系统 5.13.0+）：https://developer-cn.picoxr.com/document/native/release-notes/
- [O28] PICO OS 6 Web 平台/三种 Web Runtime：https://developer-cn.picoxr.com/document/web/web-platform/
- [O29] PICO WebXR 快速概览：https://developer-cn.picoxr.com/document/web/webxr/
- [O30] WebSpatial 官网：https://webspatial.dev/ ；PICO WebSpatial 文档：https://developer-cn.picoxr.com/document/web/webspatial

### 8.2 Android 官方文档

- [A1] 后台 Activity 启动限制：https://developer.android.com/guide/components/activities/background-starts?hl=zh-cn
- [A2] 从后台启动前台服务的限制：https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start?hl=zh-cn
- [A3] Android 15 行为变更（BAL、FGS、`dataSync` 超时）：https://developer.android.com/about/versions/15/behavior-changes-15?hl=zh-cn
- [A4] Android 14 行为变更（全屏 Intent 限制）：https://developer.android.com/about/versions/14/behavior-changes-14?hl=zh-cn
- [A5] Android 12 通知 trampoline 限制：https://developer.android.com/about/versions/12/behavior-changes-12?hl=zh-cn#notification-trampolines
- [A6] 构建通知（优先级、全屏 Intent）：https://developer.android.com/develop/ui/views/notifications/build-notification?hl=zh-cn
- [A7] 通知渠道与重要性：https://developer.android.com/develop/ui/views/notifications/channels?hl=zh-cn
- [A8] 通知角标：https://developer.android.com/develop/ui/views/notifications/badges?hl=zh-cn
- [A9] 前台服务类型（`dataSync`）：https://developer.android.com/develop/background-work/services/fgs/service-types?hl=zh-cn
- [A10] 全屏 Intent 限制（AOSP）：https://source.android.com/docs/core/permissions/fsi-limits?hl=zh-cn
- [A11] Android `TextToSpeech`：https://developer.android.com/reference/android/speech/tts/TextToSpeech
- [A12] Android 音频焦点：https://developer.android.com/media/optimize/audio-focus
- [A13] Android 通知渠道/声音：https://developer.android.com/develop/ui/views/notifications/channels
- [A14] Android `TileService`：https://developer.android.com/reference/android/service/quicksettings/TileService
- [A15] Android App Widgets：https://developer.android.com/develop/ui/views/appwidgets/overview
- [A16] Android `VIBRATE` 权限：https://developer.android.com/reference/android/Manifest.permission#VIBRATE

### 8.3 本地 PICO Spatial SDK 6.3 文档

路径根：`<PICO_HOME>/6.3/agent-vault/spatial/documentation/`

- [L1] `spatial-sdk_spatial-container_manage-windowcontainers_open-or-close-a-windowcontainer.md`（打开/关闭、tag/reuse）
- [L2] `spatial-sdk_spatial-container_manage-windowcontainers_manage-the-lifecycle-and-state-of-a-windowcontainer.md`（生命周期、`isFocused/isOnstage/isSighted`）
- [L3] `spatial-sdk_spatial-container_understand-spatial-containers-&-space-state.md`（Shared/Full Space）
- [L4] `spatial-sdk_spatial-container_manage-an-app's-space-state.md`（`getSelfSpaceState()` / `enforceSelfFullSpace()`）
- [L5] `spatial-design_space-status.md`（空间状态设计指导）
- [L6] `spatial-sdk_spatial-container_about-the-default-spatial-container-and-default-activity.md`（容器与 Activity 关系）
- [L7] `../api-reference/com.pico.spatial.ui.platform.containers.md`（`SpatialNavigator` API）
- [L8] `spatial-sdk_port-android-apps.md`（每个容器对应 Activity、不同 task）
- [L9] `spatial-sdk_known-issues.md`、`spatial-sdk_release-notes.md`（已知问题/版本变更）
- [L10] `spatial-ui_spatial-window-related_subwindow.md`、`spatial-ui_spatial-window-related_tabbar.md`、`spatial-ui_spatial-window-related_toolbar.md`、`spatial-ui_spatial-window-related_augment.md`、`spatial-sdk_content-layout-and-presentation_add-spatial-effects-to-2d-content_spatial-components.md`（容器内部/附属组件）
- [L11] `../api-reference/com.pico.spatial.core.container.md`（`SpatialContainer` / `SpatialContainerState` / `SpatialContainerStateEvent` 公开成员）
- [L12] SDK 实现证据：对 `com.pico.spatial.ui:platform:6.3.4` 和 `com.pico.spatial.core:core:6.3.4` AAR 的 `javap` 静态检查，重点类：`SpatialNavigatorKt`、`DefaultSpatialNavigator`、`SUISpatialContainerManager`、`SpatialContainerManager`、`SpatialContainerApis`、`SpatialContainer`、`WindowContainer`、`SpatialWindowProperties`
- [L13] `spatial-sdk_interaction_controller-haptic-feedback.md`（手柄震动 API、参数、限制）
- [L14] PICO OS 6 模拟器 `system.img` 静态字符串检查（Android TTS 框架、`com.svox.pico` 线索；不能证明设备可用）
- [L15] `spatial-sdk_tracking_controller-tracking.md`（`ControllerTrackingProvider` 仅 Full Space）
- [L16] `spatial-design_input-and-interaction_system-commands-system-gestures.md`（系统手势/系统功能）
- [L17] `spatial-sdk_audio_spatial-audio-overview.md`（系统通知音推荐 Android MediaPlayer/SoundPool；空间音频需要 Entity/Container）
- [L18] `spatial-design_foundation_sound.md`（General notification 建议 2–3.5 秒）

### 8.4 本项目代码与既有实测

- [P1] `app/src/main/AndroidManifest.xml`：`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_DATA_SYNC`、默认 WindowContainer metadata、`PetForegroundService`。
- [P2] `app/src/main/java/com/ericshpy/maogepao/platform/SpatialApplication.kt`：Activity 生命周期、FGS 启动、通知发布。
- [P3] `app/src/main/java/com/ericshpy/maogepao/platform/SystemNotificationPublisher.kt`：通知渠道、`PendingIntent`、action。
- [P4] `app/src/main/java/com/ericshpy/maogepao/platform/PetForegroundService.kt`：`dataSync` FGS。
- [P5] `app/src/main/java/com/ericshpy/maogepao/platform/LaunchActivity.kt`：`onNewIntent` / `EXTRA_OPEN_HISTORY`。
- [P6] `app/src/main/java/com/ericshpy/maogepao/Main.kt`：默认宠物窗口、历史窗口。
- [P7] `app/src/main/java/com/ericshpy/maogepao/platform/AppVisibility.kt`：前台/可见性近似判断。
- [P8] `docs/pico-platform-guide.md`：PICO 平台、分发、通知、FGS 的既有查证与实测记录。
- [T1] 2026-12-06：切全屏视频后无 FGS 进程被杀；加 FGS 后进程/SSE 存活，窗口 `v=false`。
- [T2] 2026-12-06：PICO Connect/串流桌面/全屏视频占用空间时，宠物窗口不可见；系统通知仍能发出。
- [T3] 2026-12-06：后台真实微信消息 → `dumpsys notification` 有通知；`SystemUITipArea` 约 6 秒后消失；休眠截图全黑。
- [T6] 2026-12-09：复看既有截图 `screenshots/system-notification-test.png`，未看到可辨认的稳定横幅/通知卡片，与 [T3] 的“短暂 tip area”一致；不是新设备实测。

---

## 9. 触达通道补充调研（2026-12-09）：通知到来时如何“一定触达人”

> 目标变化：不再强求自动把宠物窗口顶到前台，而是评估“通知到来时如何让用户一定感知到”。结论先说：**没有任何单一通道能保证 100% 触达**；用户可能关闭通知、静音、勿扰、放下手柄、关闭系统震动、没有 TTS 引擎。可行方向是“通知 + 声音 + 震动 + 可点击入口”的多通道冗余，并接受每一层都可能被用户设置削弱。

### 9.1 结论速查

| 通道 | 公开可用 | 权限 / 声明 | 后台可用 | 主要风险 | 推荐度 |
|---|---|---|---|---|---|
| 手柄震动（Controller haptics） | 公开 API（Compose）；实现类字节码 public 但未文档化 | 未找到权限要求；依赖系统“手柄震动”开关 | **未确认**：实现无前台检查，但系统可能忽略后台事件 | 手柄未连接/休眠、系统震动关闭、后台被忽略 | ★★★★（需实测） |
| 语音播报（Android TTS） | Android 标准 API；PICO 是否有可用引擎/语音包未确认 | 无危险权限；可能需要网络/语音数据；音频焦点 | 理论可用（FGS 满足 Android 15 音频焦点条件） | 无引擎、初始化失败、打断空间音频、路由不可控 | ★★ |
| 高优先级通知 / heads-up | 公开 | `POST_NOTIFICATIONS`；通知渠道 | 可用 | 横幅不保证；PICO 实测仅短暂 `SystemUITipArea` | ★★★★ |
| `setFullScreenIntent` | Android 公开；PICO 行为未确认 | `USE_FULL_SCREEN_INTENT` + 特殊授权 | 锁屏时才全屏 | Android 14 限制、PICO 无锁屏语义、审核风险 | ★ |
| 通知声音 / 震动 | 公开 | `VIBRATE`（震动时）；通知渠道 | 可用 | PICO 可能不播放/不震动；用户可关 | ★★★ |
| 音频提示音（SoundPool/MediaPlayer） | 公开；PICO 文档明确推荐用于系统通知音 | 无危险权限；建议音频焦点 | 可用（FGS 保进程） | 打断/压低空间音频；用户静音 | ★★★★ |
| 空间音频方向性提示 | SDK 公开，但需要 Entity/Container | 无新增 | **基本不可用**：需要前台场景/容器 | 后台无法绑定场景；`SpatialAudioEffectPlayer` 需要 View | ★★ |
| 快捷唤起：应用图标 / 通知 action | 公开 | 无新增 | 不适用（用户操作） | 需要用户先回到桌面/通知中心 | ★★★ |
| 控制器全局按键 / 系统快捷面板 / Widget | 未找到公开 API | —— | —— | 系统保留/未开放；不要承诺 | ☆ |
| 注视提示（Eye tracking） | SDK 公开，但需要可见内容与权限 | 眼动追踪权限 | 不可用（后台无可见内容） | 只适合窗口可见时增强 | ★ |
| 企业全局对话框 | 企业 SDK 公开 | 企业设备/TobService | 未确认 | 仅旧企业设备，不适用 OS 6 消费者 | ★（仅企业） |

### 9.2 手柄震动（Controller haptics）

**是否公开可用**

- **文档化公开 API**：`SpatialHandControllerHaptic.feedback(type, handController)`；在 Compose 里通过 `LocalHandControllerHaptic.current` 获取；或用 `Modifier.controllerHapticFeedback()` 给单个组件加反馈。文档要求这些用法在 `PicoTheme` 作用域内。[L13][L7]
- **实现类**：`SpatialHandControllerHapticImpl` 在字节码中是 `public` 类、public 无参构造，`feedback()` 直接调用 `com.pico.controller.PxrControllerInterface.setVCMotorEvent(hand, level, frequency, duration)`；它不是 API 参考里的文档化入口，属于“可用但未文档化”。【SDK 实现证据】
- 因此有两条路：
  1. **推荐**：在 Composable 里拿 `LocalHandControllerHaptic.current`，保存到共享对象，通知到达时调用 `feedback()`；如果窗口/Compose 被销毁，实例可能失效；
  2. **实验**：在 Service 里直接 `SpatialHandControllerHapticImpl().feedback(...)`，绕过 Compose，生命周期更独立；但它不是文档化入口，是否能穿透后台/其他应用前台必须实测。

**参数与限制**

- `HandControllerHapticType(level, frequency, duration)`：
  - `level` 0–255；
  - `frequency` 40–500 Hz；
  - `duration` 0–1000 ms；
  - 预置：`Press(240,127,15)`、`Hover(38,177,5)`、`Step(51,65,10)`、`None`。[L13]
- 文档明确：**“Controller haptic feedback only takes effect when the interaction method is controller interaction.”** 如果用户正在用手势/眼手交互，手柄震动可能不生效。[L13]
- 实现里会检查 `PxrControllerInterface.getSystemVibrationEnable() == 1`；如果系统“手柄震动/系统震动”被关闭，调用是 no-op。【SDK 实现证据】

**后台是否可用**

- **未确认**。文档没有说后台可用；实现里也没有检查应用前台/焦点，但 `PxrControllerInterface` 是系统侧接口，可能自己忽略非前台事件。
- 最可能的情况：**应用仍持有输入焦点/窗口可见时有效；切到其他应用后无效或概率性有效**。必须实测。
- 如果后台有效，这是最“私密”的触达通道：不打扰旁人、不依赖屏幕/音频、用户戴着头显就能感知。

**需要权限 / 声明**

- 文档没有要求任何权限；也没有要求 `VIBRATE`（`VIBRATE` 是 Android `Vibrator` 的权限，PICO 手柄接口文档未声明需要它；如果系统实现有额外要求，以实测为准）。
- 依赖系统设置：手柄震动开启；手柄连接/唤醒；应用没有被系统冻结。

**被系统限制的风险**

- 系统震动关闭 → 完全无效；
- 手柄休眠/未连接 → 无效；
- 后台/其他应用前台 → 可能被忽略；
- 手势交互模式 → 文档说不生效；
- 过度震动 → 用户反感/耗电；建议单次短脉冲，不重复轰炸。

**最小验证方法**

1. 前台基线：在宠物窗口可见时，Compose 里调用 `LocalHandControllerHaptic.current.feedback(HandControllerHapticType.Press, HandController.Right)`，确认手柄震动。
2. 后台实验：在 debug Service 里 `SpatialHandControllerHapticImpl().feedback(Press, Right)`；把应用最小化/切到另一个应用，观察手柄是否震动。
3. 日志：`adb logcat -s SpatialHandControllerHaptic`（查看是否有异常/反馈日志）；PICO 没有公开的 adb 读取手柄震动的方法，必须手持手柄主观确认。
4. 记录不同场景：应用前台/后台、其他应用 2D 窗口、其他应用 Full Space、手柄震动开/关。

**证据**：[L13][L7] +【SDK 实现证据】+【未确认：后台可用性】

### 9.3 语音播报（Android TTS）

**是否公开可用**

- PICO Spatial SDK 没有专门的 TTS API；使用 Android 标准 `android.speech.tts.TextToSpeech`。[A11]
- PICO OS 6 是否有可用 TTS 引擎/中文语音包：**未确认**。本地 PICO OS 6 模拟器 `system.img` 中存在 Android TTS 框架类和 `com.svox.pico` 字符串（AOSP Pico TTS 包名线索），但这不能证明设备上有可用引擎或语音数据；必须用 `TextToSpeech.getEngines()` / `tts_default_synth` 验证。[L14]
- 如果设备没有 TTS 引擎，`TextToSpeech` 初始化会失败；需要降级到预录提示音。

**后台是否可用**

- 理论可用：`TextToSpeech` 可以用 Application Context 初始化，Service 里可以 `speak()`；进程由 `PetForegroundService` 保活。
- Android 15（target 35）规定：应用必须是顶部应用或正在运行前台服务，才能请求音频焦点。[A3] 本项目有 FGS，满足这一条；但仍可能被用户静音/勿扰/其他应用抢占。
- 建议请求 `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`，让空间音频“压低”而不是完全停止；PICO 空间音频混音器是否遵守 ducking，**未确认**。

**是否会打断空间音频 / 能否只走耳机**

- 会受影响：TTS 是系统音频输出，可能压低/打断当前空间音频；具体行为取决于 PICO 音频策略和音频焦点。
- 路由不可控：Android TTS 没有“只走耳机”的公开 API；`AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY` 可能优先走耳机/辅助音频，但不能保证；`setSpatializationBehavior(SPATIALIZATION_BEHAVIOR_NEVER)` 可以请求“不空间化”，PICO 是否支持未确认。
- 如果产品要求“只在耳机/空间音频通道播报”，需要真机验证；不能按 Android 文档假定。

**代码可行性（示意）**

```kotlin
// 示意：实际使用要处理初始化异步、失败重试和 release
lateinit var tts: TextToSpeech
tts = TextToSpeech(appContext) { status ->
    if (status == TextToSpeech.SUCCESS) {
        tts.setLanguage(Locale.CHINA)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setSpatializationBehavior(AudioAttributes.SPATIALIZATION_BEHAVIOR_NEVER)
                .build()
        )
        tts.speak("有新消息", TextToSpeech.QUEUE_FLUSH, null, "pet-alert")
    }
}
```

**需要权限 / 声明**

- 无危险权限；如果使用在线引擎可能需要 `INTERNET`（项目已有）。
- 不需要 `POST_NOTIFICATIONS`；但语音播报不等于通知，用户可能不知道来源。
- 建议声明/检查音频焦点；不要静默修改系统音量。

**被系统限制的风险**

- 无 TTS 引擎 / 中文语音包缺失 → 初始化失败；
- 音频焦点被拒 / 被其他应用抢占 → 不播或被打断；
- 勿扰/静音 → 用户听不到；
- 空间音频被压低/打断 → 影响当前应用体验；
- TTS 延迟高、语气机械 → 不适合高频通知。

**最小验证方法**

```bash
adb shell settings get secure tts_default_synth
adb shell settings get secure tts_default_rate
adb shell cmd package query-services -a android.intent.action.TTS_SERVICE  # 若子命令不支持，用 dumpsys package 兜底
adb shell dumpsys package | grep -iE "TTS_SERVICE|tts_default"
adb shell pm list packages | grep -iE "tts|speech"
adb logcat | grep -iE "TextToSpeech|TTS"
```

代码侧：初始化 `TextToSpeech`，检查 `onInit` 状态、`engines`、`isLanguageAvailable(Locale.CHINA)`；播放短句，检查 `UtteranceProgressListener.onDone/onError`；在空间音频播放时主观听是否 duck/中断；用 `adb shell dumpsys audio` 看音频焦点/播放器。

**证据**：[A11][A3][L14] +【未确认：PICO TTS 引擎/路由】

### 9.4 高优先级通知与 heads-up

**是否公开可用**

- 公开：`NotificationChannel.IMPORTANCE_HIGH`、`NotificationCompat.PRIORITY_HIGH`、`CATEGORY_MESSAGE`、`setContentIntent`、`setFullScreenIntent`。[A6][A7]
- 本项目当前渠道已是 `IMPORTANCE_HIGH`，通知有 `CATEGORY_MESSAGE`、`PRIORITY_HIGH`、`contentIntent` 和“查看历史” action。[P3]

**PICO OS 6 上的实际表现**

- 现有实测 [T3]：后台通知能进 `dumpsys notification`；PICO 只短暂显示 `SystemUITipArea`（约 6 秒），之后没有稳定横幅；休眠截图全黑。
- 复看既有截图 `screenshots/system-notification-test.png`：截图中没有可辨认的稳定横幅/通知卡片；与“只有短暂 tip area”一致。[T6]
- **横幅位置、持续时长、是否受 `CATEGORY_MESSAGE` 影响：PICO 没有公开文档，未确认。** Android 上 `CATEGORY_MESSAGE` 会影响排序/勿扰处理，PICO 是否据此改变横幅表现未知；需要在 OS 6 真机上复测并记录。
- **Push Pack 是另一条线**：PICO Push Pack 的 `notification_heads_up=1` 官方写明“始终弹出”，但它是云端推送、不是本地 `NotificationManager`；通知结构没有 sound/vibration 字段，只能依赖系统默认通知音/震动；Platform Service 文档未覆盖 6.3.x/OS 6，兼容性未确认。详见 3.5.2、方案 D。[O7][O8][O9]
- `setFullScreenIntent`：Android 文档说锁屏时显示全屏 Activity、解锁时只显示展开通知；Android 14 起 `USE_FULL_SCREEN_INTENT` 默认只授予通话/闹钟类应用。[A4][A6] PICO VR 是否有“锁屏”语义、是否授予该权限，**未确认**；不建议作为普通消息通道。

**后台是否可用**

- 通知发布本身后台可用；横幅展示不保证。
- 如果应用进程被杀，通知仍可留在通知中心；但后续 SSE/事件已断，通知内容可能过期。

**需要权限 / 声明**

- `POST_NOTIFICATIONS`（已有）。[P1]
- `setFullScreenIntent` 需要 `USE_FULL_SCREEN_INTENT`；Android 14+ 可能需要用户特殊授权。[A4]
- 通知声音需要渠道 `setSound`；震动需要 `VIBRATE` + 渠道 `enableVibration(true)`（当前渠道是 `enableVibration(false)`、`setSound(null,null)`，要新开渠道，不能改旧渠道行为）。[P3][A7]

**被系统限制的风险**

- 用户关闭渠道/通知权限 → 完全无效；
- 勿扰/静音 → 无声音/无横幅；
- PICO 系统 UI 只显示短暂 tip area → 用户可能错过；
- `setFullScreenIntent` 审核/权限风险；
- 高频高优先级通知 → 用户反感、渠道被降级。

**最小验证方法**

```bash
adb shell dumpsys notification --noredact | grep -A30 com.ericshpy.maogepao
adb shell dumpsys activity service com.android.systemui/.dump.SystemUIAuxiliaryDumpService
adb logcat -s NotificationService
```

连续发 10 条通知，分别在应用前台/后台/其他 2D 应用/Full Space/休眠下截图，记录：是否出现横幅、位置、持续时长、是否可点击、点击后是否回到宠物。对 `CATEGORY_MESSAGE`、`IMPORTANCE_HIGH`、`setFullScreenIntent` 分别做 A/B。

**证据**：[A4][A6][A7][P1][P3][T3][T6] +【未确认：PICO 横幅位置/时长】

### 9.5 快捷唤起（一按回到宠物）

| 入口 | 公开可用 | 说明 | 后台/全局 | 验证 |
|---|---|---|---|---|
| 应用图标 / Launcher | 可用 | Manifest 已有 `MAIN/LAUNCHER`；用户从应用库点图标打开 | 用户操作 | 点图标，确认打开宠物 |
| 通知 action | 可用（PICO 是否渲染 action 待确认） | 现有“查看历史” action 是 `PendingIntent.getActivity`；可加“显示宠物” action | 用户操作 | 发通知，展开/点 action，检查是否回到宠物 |
| 控制器全局按键 | **未找到公开 API** | `ControllerTrackingProvider` 的按键/摇杆回调**只在 Full Space 可用**；不能注册全局按键；系统 Home/Menu 保留 | 不可用 | 在 Shared Space/Full Space 分别注册 `ControllerActionListener`，看是否收到 A/B/X/Y；Shared Space 预期 `NOT_IN_FULL_SPACE` |
| 系统快捷面板 / 控制中心 | **未找到第三方 API** | PICO 设计文档只描述系统手势/系统功能；没有第三方快捷面板入口文档 | 不可用 | 尝试 Android `TileService`，看 PICO 系统 UI 是否展示；大概率不支持 |
| 桌面 Widget | **未找到公开 API** | PICO 设计指南提到的 weather widget 是系统能力；没有第三方 AppWidget/空间 Widget 文档 | 未确认 | 做一个最小 `AppWidgetProvider`，看 PICO Launcher 是否列出；预期不支持 |
| 企业自定义入口 | 企业可用 | 企业 SDK/设备管理可定制 Settings Tab、主界面、全局对话框 | 企业设备 | 仅企业设备验证 |

**被系统限制的风险**

- 应用图标/通知 action 都需要用户先回到 Launcher/通知中心，不是真正的“全局快捷键”；
- PICO 可能不渲染通知 action（现有“查看历史”是否显示未确认）；
- `ControllerTrackingProvider` 在 Shared Space 返回 `NOT_IN_FULL_SPACE`，拿不到按键；
- `TileService`/`AppWidgetProvider` 是 Android 标准能力，但 PICO OS 6 系统 UI/Launcher 是否支持未确认，大概率不支持；
- 企业自定义入口只对企业设备/企业分发有效。

**结论**：当前最可靠的“一按回到宠物”是 **通知 action / 应用图标**；控制器全局按键、系统快捷面板、桌面 Widget 都没有公开 API，不能作为产品承诺。如果宠物应用自己处于 Full Space，可以用 `ControllerTrackingProvider` 在自己的场景里做按键映射；但它不能在其他应用前台时全局监听。

**证据**：[L15][L16][P1][P3] +【未确认：TileService/Widget 在 PICO OS 6 的支持】

### 9.6 其他触达方式

#### 9.6.1 音频提示音（SoundPool / MediaPlayer）——推荐作为第二通道

- PICO 文档明确：**系统通知音**这类不需要空间处理的音频，使用 Android `MediaPlayer` 或 `SoundPool`；`SoundPool` 适合短音效。[L17]
- 可以在 `PetForegroundService` 里创建 `SoundPool`，通知到达时播放 2–3.5 秒的提示音；PICO 声音设计指南把“General notification”建议为 2–3.5 秒。[L18]
- 不需要危险权限；建议请求 `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`，避免完全打断空间音频；PICO 是否遵守 ducking 未确认。
- 可以做左右声像（`SoundPool.play` 的 left/right volume）做“方向感”，但不是头动追踪的真空间音频。
- 如果 TTS 引擎不可用，**预录短语音**（“微信有新消息”）用 `SoundPool`/`MediaPlayer` 播放，是更可控的替代；缺点是文案固定。
- 风险：用户静音/勿扰；空间音频被压低/打断；频繁播放扰民。

**最小验证**：Service 里 `SoundPool` 播放 1kHz/提示音；`adb shell dumpsys audio` 看播放器/焦点；在空间音频播放时主观确认 duck/打断；`adb logcat` 看 `AudioTrack`/`SoundPool` 错误。

#### 9.6.2 真空间音频方向性提示——后台基本不可用

- `ObjectAudioComponent` / `AmbientAudioComponent` / `SpatialAudioTrackExtension` 需要绑定 `Entity` / `Container`，属于前台空间场景能力。[L17]
- `SpatialSoundEffect` + `LocalAudioEffectPlayer` 是 Spatial UI 交互音效，实现类 `SpatialAudioEffectPlayerImpl` 构造需要 `android.view.View`，绑定到 View/窗口；它不是纯 Service API，后台是否仍能播放 **未确认**。【SDK 实现证据】
- 因此“从某个方向传来宠物叫声”的真空间音频提示，在应用后台/窗口不可见时没有公开可用路径；只能退化为普通立体声/单声道提示音。
- 如果窗口可见，`ChannelAudioComponent` 可用于“系统提示/通知提醒”，但仍需 Entity/Container。[L17]
- **验证**：在 Service/后台尝试创建 `Entity`/`AudioPlayerController`，预期失败或无场景；在窗口可见时用 `ChannelAudioComponent`/`ObjectAudioComponent` 播放，确认方向/距离感。不要为后台场景设计真空间音频提示。

#### 9.6.3 通知声音 / 震动

- `NotificationChannel.setSound(uri, audioAttributes)` + `enableVibration(true)` 可让系统通知自带声音/震动；不需要自己申请音频焦点（系统处理）。
- 但当前渠道 `pet_notifications` 已经创建为 `IMPORTANCE_HIGH`、`setSound(null,null)`、`enableVibration(false)`；Android 通知渠道创建后不能修改声音/震动行为，必须新建渠道 ID。[P3][A7]
- PICO 是否播放自定义通知音、是否震动控制器：**未确认**；Android `VibrationEffect` 通常走设备振动器，不一定走手柄。
- 验证：新建测试渠道，发通知，检查 `dumpsys notification` 的 sound/vibration 字段；主观听/感受；`adb shell dumpsys audio` 看是否有通知音频流。
- 注意：如果同时开启通知渠道声音和 `SoundPool` 提示音，会“双响”；二者选一，或让 SoundPool 只做更长的语音/音效。

#### 9.6.4 注视提示 / 眼动

- PICO 有眼动追踪能力，但需要权限，且通常要求应用在前台/有可见内容；后台无法用“注视”触达用户。
- 如果宠物窗口可见但用户没看，可以用 gaze/hover 高亮/微动效吸引注意；这不是后台通道，也不能保证触达。
- **验证**：只在窗口可见时测试 gaze/hover 高亮；确认眼动权限、延迟和误触；不要把它列为后台触达通道。
- 不建议为此申请眼动权限；成本/审核/隐私风险高。

#### 9.6.5 系统语音助手 / 通知朗读

- PICO OS 6 有系统语音助手（如豆包），但没有找到第三方应用“让助手播报一句话”的公开 API；不能作为通道。
- Android `NotificationListenerService`/无障碍服务理论上可以读通知或做 TTS，但需要特殊权限、审核/隐私风险高，且不能保证后台启动；不推荐。

**证据**：[L17][L18][P3][A7] +【未确认：PICO 通知音/震动、眼动后台】

### 9.7 推荐组合与验证顺序

**推荐组合（按触达强度）**

1. **高优先级通知 + 自定义提示音**：通知中心兜底，`SoundPool` 播放 2–3.5 秒提示音；用户可点击通知/“显示宠物” action 回到宠物。如果“必须看到横幅”是硬需求，唯一官方写明“始终弹出”的是 Push Pack 的 `notification_heads_up=1`，但需要服务端推送且 OS 6 兼容性未确认。
2. **手柄震动**：如果后台实测有效，作为第二通道；用 `Press`/自定义短脉冲（duration ≤ 100ms），只对重要消息触发，避免连续震动。
3. **TTS 语音播报**：如果设备有可用中文 TTS 引擎，作为第三通道；短句（“微信有新消息”），请求 `TRANSIENT_MAY_DUCK`，失败则静默降级到提示音。
4. **通知 action / 应用图标**：保证“一按回到宠物”；不要承诺控制器全局按键/Widget/快捷面板。
5. **FGS**：保进程和 SSE，让上述通道在后台还有机会执行；接受 target 35 的 `dataSync` 6 小时/24 小时限制。

**不要承诺“100% 触达”**

- 用户可以关闭通知、静音、勿扰、关闭手柄震动、放下手柄、没有 TTS 引擎；
- PICO 系统横幅本身不稳定；
- 因此产品文案应写成“重要消息会通过通知/声音/震动提醒”，而不是“一定弹出/一定震动”。
- 实现上要在应用启动/FGS 启动时**预热** TTS、SoundPool 和 haptic 实例，避免通知到达时才初始化导致延迟；同时设置失败降级（TTS → 提示音 → 仅通知）。

**验证顺序（真机）**

1. 通知中心/横幅：确认基础通道存在（`dumpsys notification`）。
2. 通知声音：新建渠道 + `SoundPool`，确认音频输出与空间音频 ducking。
3. 手柄震动：前台基线 → 后台/其他应用前台 → Full Space。
4. TTS：`tts_default_synth` / `TextToSpeech.getEngines()` → 短句播报 → 空间音频同时播放。
5. 快捷入口：通知 action / 应用图标；TileService/Widget 仅做可行性实验。

**证据**：[L13][L17][L18][A3][A7][P3] +【未确认】若干

### 9.8 本节来源

- [L13] `spatial-sdk_interaction_controller-haptic-feedback.md`（手柄震动 API、参数、限制）
- [L14] PICO OS 6 模拟器 `system.img` 的静态字符串检查（Android TTS 框架、`com.svox.pico` 线索；不能证明设备可用）
- [L15] `spatial-sdk_tracking_controller-tracking.md`（ControllerTrackingProvider 仅 Full Space）
- [L16] `spatial-design_input-and-interaction_system-commands-system-gestures.md`（系统手势/系统功能）
- [L17] `spatial-sdk_audio_spatial-audio-overview.md`（系统通知音推荐 Android MediaPlayer/SoundPool；空间音频需要 Entity/Container）
- [L18] `spatial-design_foundation_sound.md`（General notification 建议 2–3.5 秒）
- [A11] Android `TextToSpeech`：https://developer.android.com/reference/android/speech/tts/TextToSpeech
- [A12] Android 音频焦点：https://developer.android.com/media/optimize/audio-focus
- [A13] Android 通知渠道/声音：https://developer.android.com/develop/ui/views/notifications/channels
- [A14] Android `TileService`：https://developer.android.com/reference/android/service/quicksettings/TileService
- [A15] Android App Widgets：https://developer.android.com/develop/ui/views/appwidgets/overview
- [A16] Android `VIBRATE` 权限：https://developer.android.com/reference/android/Manifest.permission#VIBRATE
- [O17] 手柄振动反馈：https://developer-cn.picoxr.com/document/spatial-sdk/controller-haptic-feedback/
- [O18] 手柄追踪：https://developer-cn.picoxr.com/document/spatial-sdk/controller-tracking/
- [O19] 空间音频概览：https://developer-cn.picoxr.com/document/spatial-sdk/spatial-audio-overview/
- 其余 [A3][A4][A6][A7] 见第 8.2 节。

---

## 10. 一页速查

```text
核心结论：没有普通第三方 API 能在后台、窗口不可见时自动把 WindowContainer 提到前台。
openWindowContainer = 启动容器绑定的 Activity → 受 Android BAL 限制。
restore/minimizeWindowContainer = 非 Activity 的 BaseAppContainer.setVisible，但仅 Stage 打开时可用；当前应用无 Stage，不可用。
唯一稳定路径：用户点通知/通知按钮 → 系统 PendingIntent → Activity（BAL 豁免）。
Full Space（其他应用全屏）下没有公开覆盖能力；官方路径是系统通知/用户点击回来。
可见窗口时：可以尝试 openWindowContainer/startActivity（best-effort，需真机验证）。
FGS：保进程/SSE，不保窗口，不绕过 BAL；dataSync 在 target 35 有 6 小时/24 小时限制。
Shared Space：多应用可共存，宠物有机会一直可见。
Full Space：其他应用窗口被系统隐藏，宠物必然进后台。
本地通知：通知中心可靠，横幅不保证（PICO 实测仅短暂 SystemUITipArea）。
Push Pack：`notification_heads_up=1` 官方写明“始终弹出”，但只是通知，不自动开窗；OS 6 兼容性未确认。
悬浮窗/常驻窗口：PICO Spatial SDK 无公开 API；SYSTEM_ALERT_WINDOW 在 OS 6 未确认，高风险。
企业设备：pbsStartActivity / pbsAppKeepAlive / ALERT_WINDOW 仅旧企业设备，不适用于当前消费者 OS 6。
触达：没有单一通道能保证 100%；推荐“高优先级通知 + 提示音（SoundPool）+ 手柄震动（若后台有效）+ 通知 action/应用图标”。
手柄震动：SpatialHandControllerHaptic；文档只保证控制器交互时生效；后台可用性未确认；系统震动开关必须开启。
TTS：Android TextToSpeech；PICO 是否有可用中文引擎/语音包未确认；FGS 满足 Android 15 音频焦点条件；可能打断/压低空间音频。
快捷入口：应用图标/通知 action 可用；控制器全局按键、系统快捷面板、桌面 Widget 没有公开 API。
推荐：通知点击直达 + 可见窗口 best-effort + 本地高优先级通知 + FGS 保连接 + 多通道提示 + 产品引导留在 Shared Space。
```

> 维护建议：PICO OS 6 仍在快速迭代。后续如果 PICO 发布“后台启动窗口”“系统悬浮窗”“应用保活”相关 API，或 Platform Service SDK 明确支持 OS 6，请重新核对本文第 3、4、7 节，并更新来源日期。

---

## 11. 附录：PICO 官方开发栈版本与支持范围（2026-12-09）

> 先给结论：**PICO OS 6 目前只支持 PICO Space Pro（以及 PICO Emulator）；PICO 4 / 4 Ultra / Neo3 等仍是 PICO OS 5。** OS 6 的原生主路径是 **PICO Spatial SDK 6.3.4**；Unity/Unreal 有 OS 6 SDK，但官方明确是“开发者体验开发版本，不作为正式版本发布”。OS 5 的 Unity/Unreal Integration SDK、Native PICO OpenXR SDK 不要当作 OS 6 SDK 使用。

### 11.1 总表

| 开发栈 | 最新版本 / 日期 | 目标系统 / 设备 | 官方状态 | 关键结论 |
|---|---|---|---|---|
| **PICO Spatial SDK** | **6.3.4**（2026-12-02） | PICO OS 6 v6.3；PICO Space Pro / Emulator | 正式推荐 | OS 6 空间应用主路径；Android/Kotlin + Compose/SpatialUI |
| **PICO Unity SDK（OS 6）** | **6.2.0**（2026-11-11） | PICO OS 6；Space Pro / Emulator | **开发者体验版，不作为正式版本发布** | 三种模式：PICO XR / PICO Spatial / Unity OpenXR |
| PICO Unity Integration SDK | 3.4.0（2026-05-25） | PICO OS 5（PICO 4 / 4 Ultra / Neo3 等） | 正式（OS 5） | **不支持 OS 6** |
| PICO Unity OpenXR SDK | 随 OS 5 版本 | PICO OS 5 | 正式（OS 5） | **不支持 OS 6** |
| **PICO Unreal SDK（OS 6）** | **6.3.1**（2026-12-02） | PICO OS 6；Space Pro / Emulator；UE 5.7/5.8 | **开发者体验版，不作为正式版本发布** | PICOOpenXR（沉浸）+ PICOSpatial（空间 UI） |
| PICO Unreal Integration SDK | 3.4.0（2026-02-27） | PICO OS 5（5.15.0+） | 正式（OS 5） | **不支持 OS 6** |
| PICO XR 插件（Unreal） | 自 6.1.4 起移除 | — | 已移除 | 用 PICOOpenXR，不要再用 PICO XR 插件 |
| **PICO OpenXR SDK（Native / C++）** | **3.0.0**（2025-04-22） | PICO OS 5.13.0+ | 正式（OS 5） | **OS 6 / Space Pro 原生支持未确认** |
| **WebXR** | OS 6 三种 Web Runtime | PICO OS 6 | 正式（Alpha 有已知问题） | Web App Runtime / PICO 浏览器 / WebView 都支持 |
| **WebSpatial** | 随 Web App Runtime | PICO OS 6 | 正式（PICO OS 6） | 目前只有 Web App Runtime 支持 WebSpatial API |

### 11.2 PICO Spatial SDK

- **最新版本**：官方推荐 **6.3.4**（2026-12-02 release notes）。[O21][L9]
- **支持系统/设备**：PICO OS 6 v6.3；PICO Space Pro / PICO Emulator。PICO Spatial Plugin 6.3.x 对应 OS 6 v6.3，**不支持 v6.2**。[O21]
- **是否只支持 Kotlin/Java + Compose**：
  - 【官方明确】SDK 基于 Android 体系，文档/示例以 **Kotlin + Jetpack Compose + SpatialUI** 为主；空间容器入口 `mainApp` / `DefaultWindowContainer` 是 Kotlin DSL。[O1][O21]
  - 【官方明确】已有 Android 应用（包括 Java/XML View 项目）可以移植；原有 Android View 可以通过 `ComposeView` 嵌入，空间部分用 Compose/SpatialUI。[L8]
  - 【未确认】纯 Java 直接编写 `mainApp` / 空间容器 DSL 是否有官方支持；目前公开示例都是 Kotlin。结论：**不是“只能 Kotlin/Compose 重写”，但空间 UI 的官方主路径是 Kotlin + Compose**。
- **本项目适配**：当前项目 `com.ericshpy.maogepao` 是 PICO OS 6 + Compose + Spatial SDK 6.3.4，选型正确；不要为了“新 SDK”切到 Unity/Unreal 体验版。

### 11.3 PICO Unity

- **OS 6：PICO Unity SDK 6.2.0**（2026-11-11）。[O22][O23]
  - 【官方明确】目标设备：PICO Emulator、Project Swan（Space Pro）；Unity 2022.3–Unity 6。
  - 【官方明确】**开发者体验开发版本，不作为正式版本发布**；量产/上架前要评估风险或等正式版。
  - 三种模式的分工：
    - **PICO XR 模式**：高性能沉浸式体验/游戏，复杂 3D、动画、物理、特效、自定义渲染管线、高级光照。
    - **PICO Spatial 模式**：以 UI 为主、嵌入简单 3D、跨应用协作、移动 App 移植到空间设备。
    - **Unity OpenXR 模式**：标准 OpenXR，跨平台优先、PICO 专属能力需求较少。
- **OS 5：PICO Unity Integration SDK 3.4.0**（2026-05-25）与 **PICO Unity OpenXR SDK**。[O20][O23]
  - 【官方明确】面向 PICO OS 5 设备（PICO 4 / 4 Ultra / Neo3 等），**不支持 OS 6 / Space Pro**。
  - PICO Unity 没有停止维护；OS 6 走 “PICO Unity SDK 6.2.0”，OS 5 走 “PICO Unity Integration SDK 3.4.0 / Unity OpenXR SDK”。不要把两者混用。

### 11.4 PICO Unreal

- **OS 6：PICO Unreal SDK 6.3.1**（2026-12-02）。[O24][O25]
  - 【官方明确】目标设备：PICO OS 6 / Space Pro / Emulator；UE 5.7、5.8。
  - 【官方明确】**开发者体验开发版本，不作为正式版本发布**。
  - 插件分工：
    - **PICOOpenXR**：通过 OpenXR 开发高性能沉浸式 XR 应用/游戏。
    - **PICOSpatial**：开发以 UI 为主、可跨应用协作的空间应用。
    - 其他：OnlineSubsystemPICO、PICOEnterprise、PicoSpatialAudio、IconConfigurator。
  - **重要**：自 **6.1.4** 起，PICO Unreal SDK 已取消对旧 **PICO XR 插件**的支持；OS 6 沉浸应用应使用 **PICOOpenXR**，不要再用 PICO XR 插件。[O24]
  - **结论**：PICO Unreal SDK 没有被官方停止维护；OS 6 有 6.3.1，仍在更新。停止的是旧 PICO XR 插件，不是整个 Unreal SDK；但 6.3.1 仍是开发者体验版，不是正式发布版。
- **OS 5：PICO Unreal Integration SDK 3.4.0**（2026-02-27，系统 5.15.0+）。[O20]
  - 【官方明确】面向 PICO OS 5，**不支持 OS 6 / Space Pro**。
  - PICO 另有 “PICO Unreal OpenXR Plugin”，官方标注实验阶段、不可用于正式线上应用；不要与 OS 6 的 PICOOpenXR 插件混淆。[O20]

### 11.5 原生 OpenXR / C++ SDK

- **PICO OpenXR SDK 3.0.0**（2025-04-22），支持 PICO 设备系统 **5.13.0 及以上**；C/C++ + OpenXR 1.1，包含 PICO Loader 与 PICO 专属扩展。[O26][O27]
- 【官方明确】自设备系统 5.9.0 起，可以使用 Khronos 官方 OpenXR-SDK（头文件 + 标准 Android Loader），PICO 不再单独维护一套 SDK。[O27]
- 【未确认】PICO OS 6 / Space Pro 的原生 OpenXR / C++ 支持：
  - PICO OpenXR SDK 文档没有声明 OS 6 / Space Pro；
  - PICO OS 6 的“兼容 OpenXR 应用”是运行时兼容/应用兼容层面的说法，不等于“原生 OS 6 Spatial 窗口/容器 API”；
  - 如果要做 OS 6 的 WindowContainer / 空间窗口，官方公开路径是 Spatial SDK / Unity OS6 / Unreal OS6，而不是 Native OpenXR。
- 结论：**Native OpenXR 目前按 OS 5 路径看待；OS 6 原生空间能力未确认，不建议作为当前项目路线。**

### 11.6 WebXR / WebSpatial

- **WebXR**：[O28][O29]
  - 【官方明确】PICO OS 6 有三种 Web Runtime：**Web App Runtime、PICO 浏览器、WebView**；三者都支持 WebXR。
  - 支持 WebXR Device API、Gamepads、Hand Input、Layers、AR/Passthrough、Plane Detection、Hit Test、Anchors 等。
  - OS 6 Alpha 已知限制：WebXR Session 可能同时显示网页窗口（待修复）；自然交互（眼手/transient-pointer）计划在正式 OTA 支持；WebGPU 暂不支持在 WebXR Session 内使用；Full Body Tracking 目前仅 PICO 4 Ultra 浏览器支持，OS 6 计划后续支持。
- **WebSpatial**：[O30]
  - 【官方明确】PICO OS 6 中只有 **Web App Runtime** 支持 WebSpatial API；PICO 浏览器 / WebView 目前不支持。
  - 官方定位是用 HTML/CSS/JS/React 开发 Spatial 应用；PICO 官方博客宣称可跨 PICO OS、VisionOS、Android XR，但具体跨平台细节需以 WebSpatial 官方文档为准（【未确认】范围）。
  - 对当前宠物应用：WebXR/WebSpatial 不是替代 PICO Spatial SDK 的路线；除非要做 Web 版/跨平台版本。

### 11.7 选型结论

1. **当前项目（PICO OS 6 / Space Pro / Compose / 宠物窗口）**：继续用 **PICO Spatial SDK 6.3.4**；这是正式推荐的 OS 6 空间应用 Android 原生路径（Unity/Unreal OS 6 仍是体验版）。
2. **需要 Unity 沉浸游戏/空间应用**：可评估 **PICO Unity SDK 6.2.0**，但它是开发者体验版、非正式发布；PICO XR 模式做沉浸，PICO Spatial 模式做窗口/UI。
3. **需要 Unreal**：可评估 **PICO Unreal SDK 6.3.1**，同样是开发者体验版；沉浸用 PICOOpenXR，空间 UI 用 PICOSpatial；旧 PICO XR 插件已移除。
4. **PICO 4 / 4 Ultra / Neo3（OS 5）**：用 Unity Integration SDK 3.4.0、Unreal Integration SDK 3.4.0、Native OpenXR SDK 3.0.0；**不要混用 OS 6 SDK**。
5. **Web 跨平台**：WebXR 在 OS 6 三套 Web Runtime 都可用；WebSpatial 仅 Web App Runtime；适合 Web 版/跨平台实验，不是当前原生宠物应用的主路径。
6. **Native OpenXR / C++**：OS 5 成熟路径；OS 6 原生空间窗口支持未确认，不作为当前项目路线。

### 11.8 附录来源

- [O20] PICO 开发资源总览：https://developer-cn.picoxr.com/document/discover/pico-sdks/
- [O21] 创建并运行 PICO Spatial 项目（6.3.4、6.3.x 对应 OS 6 v6.3）：https://developer-cn.picoxr.com/document/spatial-sdk/create-your-first-spatial-app/
- [O22] PICO Unity SDK 介绍（OS 6、三种模式）：https://developer-cn.picoxr.com/document/pico-unity-quickstart/about-the-pico-unity-sdk/
- [O23] PICO Unity 资源页（Unity 6.2.0 / Integration 3.4.0）：https://developer-cn.picoxr.com/resources/?platform=unity
- [O24] PICO Unreal SDK 介绍（OS 6、PICOOpenXR/PICOSpatial）：https://developer-cn.picoxr.com/document/pico-unreal-quickstart/about-the-pico-unreal-sdk/
- [O25] PICO Unreal SDK 6.3.1 更新说明：https://developer-cn.picoxr.com/document/pico-unreal-release-notes/
- [O26] PICO OpenXR SDK 介绍：https://developer-cn.picoxr.com/document/native/openxr-mobile-sdk-overview/
- [O27] PICO OpenXR SDK 更新说明（3.0.0，5.13.0+）：https://developer-cn.picoxr.com/document/native/release-notes/
- [O28] PICO OS 6 Web 平台/三种 Web Runtime：https://developer-cn.picoxr.com/document/web/web-platform/
- [O29] PICO WebXR 快速概览：https://developer-cn.picoxr.com/document/web/webxr/
- [O30] WebSpatial 官网：https://webspatial.dev/ ；PICO WebSpatial 文档：https://developer-cn.picoxr.com/document/web/webspatial
- [O11] PICO OS 6 仅支持 Space Pro / Emulator 的 FAQ：https://developer.picoxr.com/document/discover/faqs-for-project-swan-and-pico-os-6/
