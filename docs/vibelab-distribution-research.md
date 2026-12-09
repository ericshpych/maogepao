# Vibe Lab 发布可行性调研

> 项目：`psp-notification-pet`（应用名「冒泡」）  
> 包名：`com.ericshpy.maogepao`  
> 调研日期：2026-12-08  
> 结论先行：**Vibe Lab 与本项目的应用形态匹配，技术上可以发布；但它不是“上传 APK 即可”的渠道，而是“GitHub 源码 + 云端构建 + 人工审核”的轻量空间作品社区。当前仓库的新包名尚未提交，且应用依赖外部 macOS 通知桥接服务，这两点是发布前必须先解决的问题。**

## 证据等级说明

| 标记 | 含义 |
|---|---|
| **【官方明确】** | PICO 官方文档、官网、官方博客的原文或可直接推导的明确规则 |
| **【推测】** | 基于官方信息的合理推断，官方没有直接把话说死 |
| **【未确认】** | 没有找到官方依据，或官方不同页面表述不一致，发布前需要向平台确认 |
| **【本地检查】** | 对本项目代码、构建配置、Git 状态的直接检查结果 |

---

## 0. 一页结论

| 问题 | 结论 | 证据等级 |
|---|---|---|
| Vibe Lab 是什么 | PICO 官方面向 AI / Vibe Coding 创作者的空间作品社区与分发阵地，用户在 PICO 头显里发现和体验作品 | 【官方明确】 |
| 面向谁 | AI/vibe-coding 创作者、个人开发者、小型实验性空间作品；不要求先做成完整商业产品 | 【官方明确】 |
| 官方入口 | 创作者中心 `developer-cn.picoxr.com/vibelab/`；发布指南与提交要求见文末链接 | 【官方明确】 |
| 支持 Android Spatial | 支持，且是官方明确可直接给用户体验的两类之一（Android Spatial / Unity） | 【官方明确】 |
| 支持 Unity | 支持，但必须先转换为可云端构建的 Android Gradle 工程 | 【官方明确】 |
| 支持 UE / Godot / 其他 | 可以填表，但**不支持用户在 Vibe Lab 直接体验**，只能引导用户去 GitHub 获取安装包 | 【官方明确】 |
| 支持 Web / WebXR | 技术栈选项中没有 Web/WebXR；官方未说明可直接体验，实际基本不可用 | 【官方明确】+【推测】 |
| 用户怎么装 | 用户不需要侧载；在头显内的 Vibe Lab 中查看并体验，由平台负责交付 | 【官方明确】 |
| 是否接受 APK 直传 | **不接受**，只接受 GitHub 仓库地址 + 完整 40 位 Commit ID | 【官方明确】 |
| 谁签名 | 平台统一签名；开发者不得把 keystore/密码放进仓库 | 【官方明确】 |
| 审核时长 | 官方宣传“作品 24 小时内与用户见面”；发布指南未写 SLA | 【官方明确】+【未确认】 |
| 费用 | 未找到发布收费说明；开发者账号免费注册；Vibe Lab 本身未见付费/收款能力 | 【官方明确】+【推测】 |
| 变现 | 官方口径是“在 Vibe Lab 被看见，在 PICO Store 变现” | 【官方明确】 |
| 本项目能不能发 | 能，属于 Android Spatial；本地 `assembleRelease` 已通过 | 【本地检查】 |
| 本项目当前最大阻塞 | 当前 HEAD 还是旧包名 `com.pico.notificationpet`，新包名代码尚未提交/推送 | 【本地检查】 |
| 用户覆盖 | PICO OS 6 仅支持 PICO Space Pro；Vibe Lab 用户端实际覆盖很可能仅限 Space Pro | 【官方明确】+【推测】 |
| 替代方案 | 直接 APK 链接、SideQuest、PICO Store/抢先体验/测试渠道 | 见第 6 节 |

---

## 1. Vibe Lab 是什么

### 1.1 官方定位

PICO 官方对 Vibe Lab 的定义有两处关键原文：

- **“PICO 面向 AI / Vibe Coding 创作者打造的作品分发与个人成长官方阵地。”**  
  来源：[PICO 分发页](https://developer-cn.picoxr.com/distribute/)
- **“Vibe Lab 是 PICO 头显里的空间作品社区：创作者在这里发布可体验的空间作品，用户在头显里发现和体验这些创意。作品不必先成为完整的商业产品，一个规模不大、但创意成立的作品，通过内容审核，就可以在这里发布。”**  
  来源：[PICO 官方博客：从安装、开发、调试到分发至 Vibe Lab](https://developer-cn.picoxr.com/blog/vibelab-ai-workflow/)

因此它更接近“PICO 官方的空间作品社区 / 轻量发布渠道”，而不是传统意义上的商业应用商店。

### 1.2 与 PICO Store 的区别

| 维度 | Vibe Lab | PICO Store |
|---|---|---|
| 定位 | AI/vibe-coding 创作者社区，轻量作品、快速曝光 | 商业应用商店，完整商业发行 |
| 审核 | 云端构建校验 + 人工审核，官方宣传 24 小时内上架 | 官方文档写 5～7 个工作日 |
| 组织认证 | 官方明确“无需组织认证即可提交” | 需要创建组织并录入主体资质，个人/企业均有资质审核 |
| 交付方式 | GitHub 源码 + Commit ID，平台构建并统一签名 | 开发者上传 APK/AAB 等包体 |
| 变现 | 官方把变现指向 PICO Store | 付费下载、IAP、DLC、订阅等 |
| 用户入口 | 头显内的 Vibe Lab | PICO Store |
| 设备覆盖 | 空间作品依赖 PICO OS 6，实际主要是 Space Pro | 覆盖 PICO 4 / 4 Ultra / Space Pro 等多代设备 |

来源：  
[Vibe Lab 分发页](https://developer-cn.picoxr.com/distribute/)、[PICO 应用分发概览](https://developer-cn.picoxr.com/document/distribute/app-distribution-overview/)、[Vibe Lab 发布指南](https://developer-cn.picoxr.com/document/distribute/upload-to-vibelab/)

### 1.3 面向的设备与用户群

**官方明确：**

- PICO OS 6 仅能在 **PICO Space Pro** 和新的 PICO 模拟器上运行；旧款 PICO 设备和旧版模拟器只能运行 PICO OS 5。  
  来源：[PICO Space Pro & PICO OS 6 常见问题](https://developer-cn.picoxr.com/document/discover/faqs-for-project-swan-and-pico-os-6/)
- PICO Spatial 应用是运行在 PICO OS 6 上的空间应用形态。  
  来源：[Spatial SDK 文档](https://developer-cn.picoxr.com/document/spatial-sdk/)
- Vibe Lab 的作品在 PICO 头显内的 Vibe Lab 中体验。  
  来源：[Vibe Lab 官方博客](https://developer-cn.picoxr.com/blog/vibelab-ai-workflow/)

**推测：**

- Vibe Lab 用户端当前实际覆盖的主要是 **PICO Space Pro** 用户；官方没有单独发布“Vibe Lab 支持机型清单”，所以不能把“仅 Space Pro”写成绝对规则，但项目所用的 PICO Spatial/OS 6 能力决定了它只能在 Space Pro（或模拟器）上运行。
- 这意味着 Vibe Lab 的潜在用户规模远小于 PICO Store；如果目标是让大量 PICO 4/4 Ultra 用户安装，Vibe Lab 本身解决不了设备代际问题。

### 1.4 官方入口

| 入口 | 地址 |
|---|---|
| Vibe Lab 创作者中心（中文） | https://developer-cn.picoxr.com/vibelab/ |
| 我的作品 / 发布表单 | https://developer-cn.picoxr.com/vibelab/myapp |
| Vibe Lab 发布指南（中国大陆） | https://developer-cn.picoxr.com/document/distribute/upload-to-vibelab/ |
| Android Spatial / Unity 提交要求 | https://developer-cn.picoxr.com/document/distribute/pico-vibelab-requirements/ |
| Vibe Lab 分发介绍页 | https://developer-cn.picoxr.com/distribute/ |
| 官方发布流程博客 | https://developer-cn.picoxr.com/blog/vibelab-ai-workflow/ |
| 国际站发布指南 | https://developer.picoxr.com/document/distribute/upload-to-vibelab/ |
| PICO CLI 命令参考（含 Release CLI） | https://developer-cn.picoxr.com/document/pico-cli/command-reference/ |

---

## 2. 支持哪些应用形态

### 2.1 官方技术栈选项

发布表单中的“技术栈”是单选，官方选项为：

- Android Spatial
- Unity
- UE
- Godot
- 其他（手动输入，不超过 10 个字符）

官方对“能否直接体验”的说明非常关键：

| 技术栈 | 官方是否支持打包校验 | 用户能否在 Vibe Lab 直接体验 | 说明 |
|---|---|---|---|
| **Android Spatial** | 支持 | **能** | 平台拉取 GitHub 源码，执行云端打包校验，通过后可直接给用户体验 |
| **Unity** | 支持（需先转换） | **能** | 必须先把 Unity 工程导出为 Android Gradle 工程，并预编译 IL2CPP；平台只构建 launcher 模块 |
| **UE / Godot / 其他** | 不适用 | **不能** | 官方建议把安装包获取方式上传到 GitHub，让用户自行下载安装 |
| **Web / WebXR / WebSpatial** | 未列为技术栈 | 未说明 | 技术栈列表没有 Web；按“其他”处理也无法直接体验，实际基本不可用 |

来源：[Android Spatial 与 Unity 应用的提交要求](https://developer-cn.picoxr.com/document/distribute/pico-vibelab-requirements/)、[Vibe Lab 发布指南](https://developer-cn.picoxr.com/document/distribute/upload-to-vibelab/)

### 2.2 本项目属于哪一类

**本项目是 Android Spatial。** 依据：

- `app/build.gradle.kts` 使用 `com.pico.spatial` BOM 6.3.4，依赖 `spatial.core`、`spatial.ui.*`。
- `AndroidManifest.xml` 声明了 `pico.spatial.windowcontainer.*` 元数据。
- `Main.kt` 使用 `DefaultWindowContainer`、`WindowContainer`、`Form.Planar`。
- `PetScreen.kt` 使用 `Augment` + `NormalizedPoint3D`，把气泡锚定在窗口视图内。

因此它不是普通 2D Android APK，而是标准的 PICO Spatial 空间窗口应用。

### 2.3 “view-anchored 空间窗口”能不能发

**官方明确：**

- Vibe Lab 的“Android Spatial”支持 PICO Spatial 应用；官方文档中没有看到“必须是全空间/3D 场景”的限制。
- 发布表单的“特性标签”里有一项 **“不支持上述特性”**，说明平台允许不具备手势/眼动/体感/MR 等能力的作品发布。
- 官方对作品的定位是“规模不大、但创意成立”，没有要求必须是完整商业产品。

**推测：**

- 本项目的 Planar WindowContainer + 窗口内锚定气泡，属于 Android Spatial 的常见形态，按官方要求应可提交云端构建。
- 但 Vibe Lab 的推荐/榜单可能更偏好强空间交互作品；窗口型应用可以获得在架，但不一定有曝光优势。这一点官方没有承诺，标记为【未确认】。

**结论：** 形态不是阻塞项，不需要为了 Vibe Lab 改成全空间 3D 应用。

---

## 3. 用户端怎么装到头显

### 3.1 官方路径：在头显内的 Vibe Lab 体验

官方原文：

- “其他用户可以在 Vibe Lab 中查看和体验您的作品。”
- “Vibe Lab 是 PICO 头显里的空间作品社区：创作者在这里发布可体验的空间作品，用户在头显里发现和体验这些创意。”

因此标准路径是：

1. 开发者在网页创作者中心提交作品；
2. 平台构建、签名、审核、上架；
3. 用户在 PICO 头显里打开 Vibe Lab，浏览并体验作品；
4. 用户不需要自己找 APK、不需要侧载、不需要连电脑。

**注意：** 官方没有公布“Vibe Lab 在头显里的具体菜单路径/应用名称”。可能是预装应用、系统页面或商店内专区，具体入口标记为【未确认】。

### 3.2 有没有网页链接、扫码、场景码

| 方式 | 是否有官方依据 | 结论 |
|---|---|---|
| PICO Store（应用商店） | 有，但 Vibe Lab 与 PICO Store 是两个分发阵地 | Vibe Lab 作品不走 PICO Store 下载；用户在 Vibe Lab 内体验 |
| 侧载 APK | 官方 Vibe Lab 流程不需要，也不接受 APK 直传 | 不适用 |
| 网页链接打开 | 未找到 Vibe Lab 作品的公开 Web 详情页 | 【未确认】，大概率没有 |
| 扫码安装 | 未找到官方说明 | 【未确认】，不要假设可用 |
| 场景码 | 未找到 PICO Vibe Lab 的“场景码”机制 | 【未确认】，不要假设可用 |

**结论：** 如果你需要“发一个链接/二维码，用户扫码就能装”的体验，Vibe Lab 目前不是这种产品；应该走第 6 节的直接 APK 或 SideQuest 方案。

### 3.3 各渠道安装方式对比

| 渠道 | 用户操作 | 是否需要开发者模式 | 是否需要电脑 | 更新方式 |
|---|---|---|---|---|
| Vibe Lab | 头显内 Vibe Lab 浏览/打开 | 不需要 | 不需要 | 平台版本更新 |
| PICO Store | 头显内商店下载 | 不需要 | 不需要 | 商店更新 |
| SideQuest | 桌面端或头显内 SideQuest 安装 | 通常需要 | 桌面端需要 | SideQuest 重新安装/更新 |
| 直接 APK | 浏览器/文件管理器/adb 安装 | 通常需要 | 可选 | 手动重新安装 |

---

## 4. 发布流程与门槛

### 4.1 全流程

| 步骤 | 要做什么 | 关键点 |
|---|---|---|
| 1. 账号 | 注册 PICO 开发者账号，登录创作者中心 | 官方明确“无需组织认证即可提交”；开发者账号免费注册 |
| 2. 代码仓库 | 准备 GitHub 仓库，项目根目录就是仓库根目录 | 一个仓库只放一个应用；只接受完整 40 位 Commit ID |
| 3. 私有仓库 | 如仓库私有，配置 Deploy Key | 平台提供公钥，添加到 GitHub 仓库 Deploy keys |
| 4. 发布表单 | 填作品信息、技术栈、分类、特性标签、AI IDE/模型等 | 所有必填字段按规则填完才能提交 |
| 5. 素材 | 上传海报、截图、可选图标/视频 | 规格见 4.2 |
| 6. 提交审核 | Android Spatial 先走云端打包校验，再进入人工审核 | 打包失败会给出错误日志，可复制给 AI Agent 分析；拒绝后可查看原因并重新提交 |
| 7. 上架 | 审核结果通过创作者平台站内信通知，通过后进入“在架”状态 | 官方宣传 24 小时内与用户见面 |
| 8. 更新 | 提交新 Commit + 新版本名称 | 仓库地址/Commit 至少一项变化，且版本名称不同 |

来源：[Vibe Lab 发布指南](https://developer-cn.picoxr.com/document/distribute/upload-to-vibelab/)

### 4.2 必填素材与字段

| 物料/字段 | 必填 | 官方规格/规则 |
|---|---|---|
| 作品名称 | 是 | ≤50 字符 |
| 一句话简介 | 是 | ≤80 字符 |
| 应用简介 | 是 | ≤1000 字符；支持 Markdown 的标题、加粗、列表、链接、代码块 |
| 内容标签 | 多选 | 最多 10 个；可用默认分类或自定义（每个 ≤10 字符） |
| 作品图标 | 否 | jpg/jpeg，≤4MB，1024×1024 |
| 宣传海报 | 是 | jpg/jpeg，≤5MB，16:9，2560×1440 |
| 详情页视频 | 否 | 最多 3 个；mp4，≤500MB，1080p/1440p；封面 2560×1440 |
| 详情页截图 | 是 | 1～7 张；jpg/jpeg/png，单张 ≤5MB，16:9，2560×1440 |
| 技术栈 | 是 | Android Spatial / Unity / UE / Godot / 其他 |
| 内容分类 | 是 | 应用 / 游戏 |
| 特性标签 | 是 | 至少 1 项；包含“不支持上述特性” |
| 版本名称 | 是 | ≤50 字符，例如 V1.0.0 |
| 版本说明 | 是 | ≤1000 字符 |
| AI IDE / 创作工具 | 是 | Claude Code / Codex CLI / Cursor / Trae CLI / GitHub Copilot / 其他 |
| 主要 AI 模型 | 是 | 支持模糊搜索，可选已有模型或自定义 |
| 队友 | 否 | 最多 3 个，每个 ≤10 字符 |

### 4.3 审核、费用、内容与实名

| 问题 | 结论 | 证据等级 |
|---|---|---|
| 审核时长 | 官方宣传“24 小时内与用户见面”；发布指南未写 SLA | 【官方明确】+【未确认】 |
| 是否收费 | 未找到 Vibe Lab 发布收费说明；开发者账号免费注册；Vibe Lab 表单没有价格/收款字段 | 【官方明确】+【推测】 |
| 能否在 Vibe Lab 收费 | 未找到付费下载/IAP 能力；官方把变现指向 PICO Store | 【官方明确】+【推测】 |
| 是否需要组织认证 | 不需要；官方明确“无需组织认证即可提交” | 【官方明确】 |
| 是否需要个人实名 | Vibe Lab 文档只要求 PICO 开发者账号；个人实名要求未单独说明 | 【未确认】 |
| 内容审核 | 作品需经人工审核；用户举报可导致下架 | 【官方明确】 |
| 具体内容红线 | Vibe Lab 文档没有单独列出内容准则；PICO 商店有《中国大陆应用内容准则》《应用信息审核标准》 | 【推测】Vibe Lab 很可能沿用 PICO 内容审核口径 |
| 登录账号 | 发布指南写“PICO 账号”，官方博客写“豆包账号登录一次” | 【未确认】两处表述不一致，以实际登录页为准 |
| 发布地区 | 中国大陆版创作者平台目标地区固定为中国大陆 | 【官方明确】 |

**关键提醒：**

- Vibe Lab 的“简单”主要体现在**不需要组织认证、审核快、材料少**；但**源码必须能通过云端构建**，这比直接传 APK 更容易卡住。
- 不接受 APK/AAB/Split APK；平台统一签名。
- 私有仓库需要 Deploy Key；公开仓库也需要完整 Commit ID。
- 仓库里不能有 `local.properties`、keystore、token 等敏感信息。
- 如果用 PICO Release CLI 而不是网页表单发布，官方更新说明提到需要填写正整数 App ID；网页表单没有这个字段，推测由平台分配或网页流程自动处理，标记【未确认】。  
  来源：[PICO CLI 更新说明](https://developer-cn.picoxr.com/document/pico-cli/release-notes/)
- 官方 CLI 更新说明提到 Release 支持 CN 和 ROW 两个地区；本文以中国大陆版发布指南为主，海外发布规则需另查国际站。

---

## 5. 与本项目 APK 的匹配度

### 5.1 项目现状

| 项 | 当前值 | 来源 |
|---|---|---|
| 包名 / applicationId | `com.ericshpy.maogepao` | `app/build.gradle.kts` |
| namespace | `com.ericshpy.maogepao` | 同上 |
| minSdk / targetSdk / compileSdk | 35 / 35 / 35 | 同上 |
| versionCode / versionName | 1 / 1.0 | 同上 |
| ABI | 仅 `arm64-v8a` | 同上 |
| AGP | 8.13.2 | `gradle/libs.versions.toml` |
| Gradle Wrapper | 8.13 | `gradle/wrapper/gradle-wrapper.properties` |
| Java/Kotlin target | 11 | `app/build.gradle.kts` |
| 应用形态 | Android Spatial（PICO Spatial SDK 6.3.4） | 依赖与 Manifest |
| 窗口形态 | Planar WindowContainer + 窗口内 Augment 锚定 | `Main.kt` / `PetScreen.kt` |
| Release 签名 | 未配置签名 | `app/build.gradle.kts` |
| Git remote | `git@github.com:ericshpych/maogepao.git` | `git remote -v` |
| 当前 HEAD | `850abf0`，仍是旧包名 `com.pico.notificationpet` | `git show HEAD:app/build.gradle.kts` |
| 工作区 | 有未提交改动：旧包名源码删除、新包名源码未跟踪 | `git status` |

### 5.2 逐条对照 Vibe Lab 要求

| Vibe Lab 要求 | 本项目 | 判定 |
|---|---|---|
| 提交完整 Android Gradle 工程，工程根目录 = 仓库根目录 | 项目根目录即仓库根目录，`:app` 单模块 | 通过 |
| 工程内只有一个 Application module | 只有 `:app` | 通过 |
| 产物为 APK，不支持 AAB/Split APK | `assembleRelease` 产出单个 APK | 通过 |
| Gradle wrapper 8.13 | 8.13 | 通过 |
| AGP 8.13.x | 8.13.2 | 通过 |
| compileSdk / targetSdk 35 或 36 | 35 / 35 | 通过 |
| minSdk ≤35 | 35 | 通过 |
| 云端 JDK 17；工程 Java/Kotlin 目标 ≤17 | 目标 11 | 通过 |
| 不在 `gradle.properties` 指定 `org.gradle.java.home` | 未指定 | 通过 |
| 提交 `gradlew`、`gradlew.bat`、`gradle/wrapper/`（含 jar） | 仓库中存在 | 通过 |
| 仅工程含 C/C++ 源码时才需要 NDK/CMake | 无 C/C++ 源码 | 不适用 |
| 依赖可从公开 Maven 拉取，不用 mavenLocal | Google、Maven Central、`artifact.bytedance.com` | 通过 |
| 构建不调用 Node 等外部工具 | 纯 Gradle/Kotlin 构建 | 通过 |
| 不提交 `local.properties` | `.gitignore` 已忽略 | 通过（本地文件存在，未跟踪） |
| 不提交密钥/token | `.gitignore` 忽略 keystore，仓库未见密钥 | 通过（需复核 git 历史） |
| 不配置 release 签名；平台统一签名 | 当前无 signingConfig | 通过 |
| 包名不能是模板默认值，且不能与其他应用重复 | `com.ericshpy.maogepao`，非模板名 | 基本通过；唯一性需平台校验【未确认】 |
| 提交完整 40 位 Commit ID | 当前 HEAD 是旧包名，新代码未提交 | **阻塞** |
| 工程根目录能产出唯一 release APK | 本地 `./gradlew assembleRelease` 成功 | 通过 |
| 素材物料 | 尚未按 Vibe Lab 规格准备 | 待办 |
| 用户端设备 | PICO OS 6 → Space Pro；旧设备 OS 5 不能运行本项目 | 匹配但受众窄 |

### 5.3 本地构建验证

本次调研实际执行了：

```bash
cd psp-notification-pet
./gradlew assembleRelease --no-daemon --console=plain
```

结果：

- `BUILD SUCCESSFUL in 47s`
- 产物：`app/build/outputs/apk/release/app-release-unsigned.apk`
- 大小约 27MB
- 未签名（符合 Vibe Lab 由平台统一签名的要求）

这说明项目的构建配置与 Vibe Lab 的 Android Spatial 硬性要求基本对齐；但这只是**本地构建**，不等于云端构建一定通过。Vibe Lab 云端使用 JDK 17，本项目 target 11，理论上兼容；最终以平台构建结果为准。

### 5.4 需要改包名/签名/Manifest 吗

#### 包名

- **不需要为 Vibe Lab 改包名。**
- 当前 `com.ericshpy.maogepao` 不是模板默认值，适合作为正式包名。
- 但：**当前 Git HEAD 仍是旧包名 `com.pico.notificationpet`**。如果现在直接拿 HEAD 的 Commit ID 去提交，平台构建的是旧代码，和当前工作区不一致。必须先提交并推送新包名代码，再取新的完整 Commit ID。
- 首次提交前定好包名，之后不要再改；改了会被平台视为另一个应用，已安装用户收不到更新。

#### 签名

- **Vibe Lab 不需要开发者自己签名**，平台统一签名。
- 不要在仓库中放 keystore、签名密码；当前项目没有 release signing，符合要求。
- 如果同时要做“直接 APK 链接”分发，则需要自己的 release keystore；这与 Vibe Lab 的平台签名不是同一套。后续从 Vibe Lab 切换到自签名直发，已安装用户可能需要卸载重装（签名不一致）。此为技术常识推断，标记【推测】。

#### Manifest

- 官方 Vibe Lab 文档没有要求修改 Manifest。
- 现有的 `pico.spatial.windowcontainer.*`、`LaunchActivity`、`PetForegroundService` 应保留。
- 需要留意审核可能问询的点：
  - `android:usesCleartextTraffic="true"`：本项目用于访问本地 macOS 通知桥接的 HTTP/SSE 接口；如无明文 HTTP 需求可评估移除，但目前是功能所需。
  - `POST_NOTIFICATIONS` / `FOREGROUND_SERVICE_DATA_SYNC`：用于通知演示与前台服务，准备一句审核说明即可。
- 这些都不是 Vibe Lab 的硬性拒绝项，标记【推测】。

### 5.5 产品层面的关键风险：外部 macOS 桥接

本地代码检查发现：

- `NotificationRepository` 通过 `http://<host>:<port>/events` 订阅 SSE。
- 默认地址是 `127.0.0.1:8787`，并支持自定义 host/port/token。
- 在头显上，`127.0.0.1` 指向头显自身，不是用户的 Mac；实际使用需要把 host 改成 Mac 的局域网 IP。
- 应用本身没有演示模式/内置样例数据。

这意味着：

- 对 Vibe Lab 上的普通用户来说，如果没有在 Mac 上运行配套的通知桥接服务，应用会显示“未连接”，核心体验不完整。
- 上架描述必须明确写出“需要配合 macOS 通知桥接服务使用”，否则用户会认为应用不可用。
- 这也是审核可能追问的点：网络权限、明文 HTTP、本地 token、前台服务用途。

**结论：** Vibe Lab 的“发布”不是阻塞，但“发布后用户能否直接用”是产品准备度问题。若要面向公众发布，建议先补一个无需桥接的演示模式，或在详情页写清楚前置条件；这属于代码/产品改动，本次调研不执行。

### 5.6 需要额外准备的材料

按官方规格，至少需要：

- 宣传海报：2560×1440，16:9，jpg/jpeg，≤5MB
- 详情页截图：1～7 张，2560×1440，16:9，jpg/jpeg/png，单张 ≤5MB
- 作品名称（≤50 字符）
- 一句话简介（≤80 字符）
- 应用简介（≤1000 字符，Markdown）
- 内容标签（最多 10 个）
- 内容分类（应用/游戏）
- 特性标签（至少 1 项；本项目可考虑“不支持上述特性”或按实际能力选择）
- 版本名称/版本说明
- AI IDE / 创作工具、主要 AI 模型（必填，会展示给用户）
- 可选：1024×1024 图标、最多 3 个详情页视频

不需要为 Vibe Lab 额外做 PICO Store 要求的分层图标（那是 PICO Store 的应用信息审核标准）。

---

## 6. 如果 Vibe Lab 不合适：替代分发方式对比

### 6.1 总览

| 方案 | 审核/门槛 | 用户安装 | 设备覆盖 | 更新 | 费用 | 适合场景 |
|---|---|---|---|---|---|---|
| **Vibe Lab** | 云端构建 + 人工审核；无需组织认证；官方宣传 24h | 头显内 Vibe Lab | 主要是 Space Pro / OS 6 | 提交新 Commit + 新版本 | 未见发布收费 | 官方渠道、公开曝光、轻量作品 |
| **SideQuest** | 创建 listing；按 SideQuest 规则；门槛低于官方商店 | 桌面端或头显内 SideQuest | 官方称支持 Pico 家族；Space Pro 未确认 | 重新上传/版本码 | 免费 | 独立开发者、测试分发、社区曝光 |
| **直接 APK 链接** | 无平台审核；自己承担签名/托管/安全 | 浏览器/文件管理器/adb | 任何支持该 APK 的设备 | 手动重新安装 | 免费（托管成本） | 小范围测试、内部用户、快速验证 |
| **PICO Store** | 组织/资质审核；5～7 个工作日；APK 上传 | PICO Store | PICO 4 / 4 Ultra / Space Pro 等多代 | 商店版本审核 | 免费/可付费 | 面向大众的商业发行 |
| **PICO 抢先体验专区** | 官方抢先体验流程；免费 | PICO Store 专区 | 较广 | 官方流程 | 免费 | 正式上架前收集反馈 |
| **PICO 测试渠道** | 开发者后台邀请测试用户 | 资源库/测试渠道 | 较广 | 官方流程 | 免费 | 小范围封闭测试 |

### 6.2 直接 APK 链接（最适合小范围测试）

**做法：**

1. 生成自己的 release keystore（不要提交到仓库）。
2. 配置 release signing，构建签名 APK。
3. 把 APK 放到 GitHub Releases、对象存储或自己的下载页。
4. 用户开启 PICO 开发者模式，允许未知来源，使用文件管理器或 `adb install` 安装。PICO 通用路径是“设置 > 通用 > 关于本机 > 连续点击软件版本号 > 开发者”，Space Pro 上的实际路径以系统为准。
5. 更新时重新下载安装；版本号递增。

**优点：**

- 没有平台审核，立等可取。
- 完全控制包名、签名、版本和分发范围。
- 适合给少量测试用户、同事、评审看。

**缺点：**

- 用户需要开发者模式/电脑，门槛高。
- 没有商店曝光，信任度低。
- 更新、崩溃反馈、兼容性都要自己处理。
- 签名密钥丢失会导致无法覆盖安装。

**对本项目：** 当前 `assembleRelease` 产物是 unsigned；直接分发前必须补自己的 signingConfig。通常无法复用 Vibe Lab 的平台签名（平台托管签名，开发者不掌握 keystore），此点为【推测】。

### 6.3 SideQuest（可作为社区分发备选）

**官方信息：**

- SideQuest 官方兼容性说明称支持 Meta Quest 系列，同时“也支持兼容 Pico 和其他一体机的 VR 游戏”。  
  来源：[SideQuest 官网](https://sidequestvr.com/)
- SideQuest 提供桌面端（Windows/macOS/Linux）和头显内应用；桌面端可安装 APK/OBB。  
  来源：[SideQuest 安装页](https://sidequestvr.com/setup-howto)
- 开发者可通过 App Studio 创建 listing，填写标题、简介、描述、版本码、支持设备、许可证等。  
  来源：[SideQuest Listing Guide](https://sidequestvr.com/listing-guide)

**判断：**

- SideQuest 对 Pico 家族有支持，但公开资料没有明确写 **PICO Space Pro / PICO OS 6**。
- PICO Spatial 窗口应用是标准 Android APK，理论上可以侧载；但 SideQuest 的设备识别、启动方式、空间窗口兼容性需要真机验证。
- 标记【未确认】：Space Pro 是否被 SideQuest 识别、是否能正常启动本项目，未验证。

**适合：** 如果你想要一个“比直接发 APK 更有发现性、但比 PICO Store 更轻”的渠道，可以先在 SideQuest 建 listing；如果 Space Pro 不支持，再退回直接 APK。

### 6.4 PICO Store / 抢先体验 / 测试渠道

- **PICO Store**：官方商业发行，审核 5～7 个工作日，需要组织/资质；覆盖设备最广，可付费。  
  来源：[应用分发概览](https://developer-cn.picoxr.com/document/distribute/app-distribution-overview/)
- **抢先体验专区**：PICO 商店内的独立专区，免费下载抢先体验版，上架流程更轻；但仍是 PICO Store 体系。该介绍是 PICO 官方旧文，具体规则可能已变化，使用前需复核。  
  来源：[PICO 抢先体验专区](https://developer.picoxr.com/zh/blog/PICOLab/)
- **测试渠道**：开发者后台邀请测试用户，用户在资源库查看已订阅测试版本；适合封闭测试。  
  来源：[测试应用](https://developer-cn.picoxr.com/document/distribute/use-the-testing-channel/)

如果目标是“让更多 PICO 4/4 Ultra 用户用到”，这些官方渠道比 Vibe Lab 更合适；如果目标是“先不上 PICO 商店、快速发个空间作品”，Vibe Lab 更合适。

### 6.5 选择建议

| 你的目标 | 建议 |
|---|---|
| 公开上架、让 Space Pro 用户在头显里发现 | **Vibe Lab** |
| 只给少量测试用户/同事安装 | **直接 APK + adb/文件管理器** |
| 想覆盖 PICO 4/4 Ultra 等更多设备 | **PICO Store** 或重新适配 OS 5；Vibe Lab 不够 |
| 想要社区曝光但不想走 PICO 审核 | **SideQuest**（先验证 Space Pro 兼容性） |
| 正式上架前收集反馈 | **PICO 抢先体验专区 / 测试渠道** |

---

## 7. 建议的落地路径

### 路径 A：走 Vibe Lab 公开发布

1. **先提交代码**：把当前工作区的新包名 `com.ericshpy.maogepao` 源码、删除旧 `com.pico.notificationpet` 源码、更新 `app/build.gradle.kts`，提交并推送到 GitHub。
2. **确认仓库可见性**：公开仓库直接填地址；私有仓库按平台提示配置 Deploy Key。
3. **复跑构建**：在干净工作区执行 `./gradlew assembleRelease`，确认仍能产出唯一 release APK。
4. **检查仓库卫生**：确认没有 `local.properties`、keystore、token、`build/` 产物、`screenshots/`、`skin-*.zip` 等本地文件。
5. **准备素材**：海报 2560×1440、1～7 张 2560×1440 截图、名称/简介/描述/标签/版本说明、AI IDE/模型。
6. **填写发布表单**：技术栈选 Android Spatial；分类按实际选“应用”；特性标签按实际能力选；描述里写清楚“需要 macOS 通知桥接服务”。
7. **提交审核**：先看云端构建日志；构建通过后进入人工审核。
8. **上架后验证**：在 Space Pro 的 Vibe Lab 中搜索作品，确认能打开、窗口正常、通知桥接说明清楚。
9. **后续更新**：每次提交新 Commit + 新版本名称，重新走构建/审核。

### 路径 B：先给少量测试用户

1. 生成自己的 release keystore（本地保存，不进仓库）。
2. 配置 signingConfig，构建签名 APK。
3. 上传到 GitHub Releases/对象存储，发链接/二维码。
4. 给用户一份“开启开发者模式 + 安装 APK + 配置桥接地址”的说明。
5. 收集反馈后再决定是否走 Vibe Lab。

这条路比 Vibe Lab 快，但没有官方曝光，且用户门槛高。

### 路径 C：SideQuest 备选

1. 先在一台 Space Pro 上验证 SideQuest 能否识别设备、安装并启动本项目。
2. 如果能，创建 SideQuest listing，填写支持设备、简介、截图、版本码。
3. 如果不能，放弃 SideQuest，回到路径 A 或 B。

---

## 8. 未确认清单（发布前建议向平台确认）

1. Vibe Lab 在头显内的具体入口（预装应用/系统页面/商店专区）和最低系统版本。
2. Vibe Lab 是否支持网页链接、扫码、场景码等站外拉起方式。
3. Vibe Lab 是否完全免费、是否允许付费内容或后续变现。
4. 个人开发者是否需要额外实名认证（官方只说无需组织认证）。
5. Vibe Lab 是否有独立内容准则，还是完全沿用 PICO Store 的《中国大陆应用内容准则》。
6. 普通 Android APK（非 PICO Spatial）能否按“Android Spatial”提交。
7. Web/WebXR/WebSpatial 作品能否以“其他”类型提交并被用户直接体验。
8. SideQuest 是否正式支持 PICO Space Pro / PICO OS 6。
9. `com.ericshpy.maogepao` 在 PICO 体系内是否唯一。
10. 云端构建对 JDK 17、AGP 8.13.2、Gradle 8.13 的实际兼容结果（本地通过不等于云端通过）。
11. Vibe Lab 平台签名是否长期托管；后续转自签名分发是否需要用户卸载重装。
12. 审核对 `usesCleartextTraffic=true`、前台服务、本地 token 的接受程度。
13. Vibe Lab 审核是否要求隐私政策、权限说明或未成年人保护材料（发布指南未列这些字段）。

---

## 9. 官方链接汇总

### Vibe Lab

- [Vibe Lab 创作者中心](https://developer-cn.picoxr.com/vibelab/)
- [Vibe Lab 我的作品](https://developer-cn.picoxr.com/vibelab/myapp)
- [Vibe Lab 平台作品发布指南（中国大陆）](https://developer-cn.picoxr.com/document/distribute/upload-to-vibelab/)
- [Android Spatial 与 Unity 应用的提交要求](https://developer-cn.picoxr.com/document/distribute/pico-vibelab-requirements/)
- [Vibe Lab 分发介绍页](https://developer-cn.picoxr.com/distribute/)
- [官方博客：从安装、开发、调试到分发至 Vibe Lab](https://developer-cn.picoxr.com/blog/vibelab-ai-workflow/)
- [国际站 Vibe Lab 发布指南](https://developer.picoxr.com/document/distribute/upload-to-vibelab/)

### PICO 平台与设备

- [PICO Space Pro & PICO OS 6 常见问题](https://developer-cn.picoxr.com/document/discover/faqs-for-project-swan-and-pico-os-6/)
- [PICO Spatial SDK 文档](https://developer-cn.picoxr.com/document/spatial-sdk/)
- [PICO 应用分发概览](https://developer-cn.picoxr.com/document/distribute/app-distribution-overview/)
- [PICO 应用信息审核标准](https://developer-cn.picoxr.com/document/distribute/app-information-review/)
- [中国大陆应用内容准则](https://developer-cn.picoxr.com/document/distribute/content-review-for-mainland-china/)
- [PICO 抢先体验专区介绍](https://developer.picoxr.com/zh/blog/PICOLab/)
- [PICO 测试应用](https://developer-cn.picoxr.com/document/distribute/use-the-testing-channel/)
- [PICO CLI 命令参考](https://developer-cn.picoxr.com/document/pico-cli/command-reference/)

### 侧载与第三方分发

- [SideQuest 官网](https://sidequestvr.com/)
- [SideQuest 安装说明](https://sidequestvr.com/setup-howto)
- [SideQuest Listing Guide](https://sidequestvr.com/listing-guide)
- [PICO 开发者模式配置（通用文档）](https://developer-cn.picoxr.com/document/unity/set-up-the-development-environment/)

---

## 10. 关键原文摘录

> “Vibe Lab 是 PICO 头显里的空间作品社区：创作者在这里发布可体验的空间作品，用户在头显里发现和体验这些创意。作品不必先成为完整的商业产品，一个规模不大、但创意成立的作品，通过内容审核，就可以在这里发布。”  
> —— [PICO 官方博客](https://developer-cn.picoxr.com/blog/vibelab-ai-workflow/)

> “Android Spatial：支持打包校验，作品可直接提供给用户体验。”  
> “UE、Godot、其他：不支持 Vibe Lab 用户直接体验，建议将安装包获取方式上传至 GitHub。”  
> —— [Vibe Lab 发布指南](https://developer-cn.picoxr.com/document/distribute/upload-to-vibelab/)

> “不接受直接上传 APK。”  
> “APK 由 PICO Vibe Lab 创作者平台统一签名，keystore、签名密码不得进入仓库。”  
> —— [Android Spatial 与 Unity 应用的提交要求](https://developer-cn.picoxr.com/document/distribute/pico-vibelab-requirements/)

> “无需组织认证即可提交，审核快速，作品 24 小时内与用户见面。”  
> —— [PICO 分发页](https://developer-cn.picoxr.com/distribute/)

> “PICO OS 6 仅能在 PICO Space Pro 和新的 PICO 模拟器上运行。旧款 PICO 设备和旧版 PICO 模拟器只能运行 PICO OS 5。”  
> —— [PICO Space Pro & PICO OS 6 常见问题](https://developer-cn.picoxr.com/document/discover/faqs-for-project-swan-and-pico-os-6/)
