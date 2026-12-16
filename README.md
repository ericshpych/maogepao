# 冒泡 · PICO 通知宠物

一个跑在 PICO OS 6 上的空间宠物，把 macOS 通知中心的飞书 / 微信 / Trae 通知变成宠物气泡、提示音和本地历史。

- PICO 端：Kotlin + Compose Spatial，应用 ID `io.github.ericshpych.maogepao`（Kotlin 命名空间仍为 `com.ericshpy.maogepao`）
- Mac 端：“冒泡 Bridge”应用（由 `notification-bridge` 打包），只读 macOS 通知数据库并通过本地 SSE 推送，不经过云
- 没有启动 bridge 时，应用会展示 3 条明确标注的本地演示消息，方便先看效果；演示不写入真实历史

## 跑起来

### 环境要求

- Mac 需单独安装已验收的冒泡 Bridge；按对应 Bridge 版本的系统要求安装，首次使用需在 macOS 系统设置明确授权
- PICO OS 6.3+ 头显；应用按 Spatial SDK 6.3.4、compileSdk/minSdk/targetSdk 35 构建
- Android SDK / JDK 17；项目自带 Gradle Wrapper
- Mac 与头显在同一 Wi-Fi；USB 调试是开发者可选项

### 1. 启动 Mac 端

从该版本的发布材料获取单独分发的 Mac 安装包，把“冒泡 Bridge”拖进“应用程序”后打开。头显 APK 不包含 Mac 安装包：

1. 首次打开会生成 Token，并自动启动本地服务（端口 8787）。
2. 到“系统设置 > 隐私与安全性 > 完全磁盘访问权限”，添加并打开 `MaoPaoBridge.app`；回到应用点“重新检测”。
3. 状态变成“服务运行中”后，应用会显示 Mac 的局域网 IP、端口和 Token，点“复制连接串”可直接粘贴到头显。
4. 点窗口左上角 X 只会隐藏窗口，桥接继续运行；真正退出要用菜单栏“冒泡”图标 → “退出冒泡 Bridge”。

开发调试时也可以直接运行源码：

```bash
cd ../notification-bridge
python3 notification_bridge.py --host 0.0.0.0 --token 'my-local-token'
```

- `--host 0.0.0.0` 表示监听局域网；`--token` 换成你自己的随机长字符串，必须和头显端一致。
- 首次运行如果报 `unable to open database file`，到“系统设置 > 隐私与安全性 > 完全磁盘访问权限”给终端/Python 授权；macOS 询问本地网络访问时选允许。

### 2. 构建并安装 PICO 端

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n io.github.ericshpych.maogepao/com.ericshpy.maogepao.platform.LaunchActivity
```

### 3. 头显端填写

- Wi-Fi：主机填 Mac 应用里显示的局域网 IP，端口填 `8787`，Token 与应用里显示的一致。
- USB：先在 Mac 执行

  ```bash
  adb reverse tcp:8787 tcp:8787
  ```

  然后主机填 `127.0.0.1`，端口 `8787`，Token 同上。

- 打开方式：长按宠物，或点左上角“演示模式/未连接 · 接入真实通知”，按三步引导填写并保存。
- 连接成功后左上角提示消失，演示消息停止，真实通知进入气泡和本地历史。

### 常见问题

- **连不上**：bridge 没启动、IP/端口填错、Mac 防火墙、访客 Wi-Fi 隔离、Token 不一致（HTTP 401）、USB 没执行 `adb reverse`。
- **没声音**：系统通知音量过低或为 0、静音/勿扰；历史窗口右上角的提示音开关；应用内提示音走通知音量，不跟随媒体音量。
- **窗口被遮挡**：宠物在 Shared Space 中被其他窗口或全屏应用挡住时，点系统通知或把宠物窗口拉回。应用不承诺自动弹出，通知点击是可靠入口。
- **一直演示 / 演示不消失**：演示只在没有 bridge、且本地历史为空时出现；配置并连接后会停止；已有真实历史不会重复演示。
- **bridge 权限错误**：检查完全磁盘访问权限和本地网络权限；token 不要提交到仓库。

## 隐私

- bridge 只读 macOS 通知数据库，只过滤飞书/微信/Trae；不写系统库，不访问外部网络。
- 通知通过本机或局域网 SSE 传输，由 token 保护；应用不上传云端、不需要账号、无统计 SDK。
- 通知历史只保存在头显本地；演示消息不写入历史。

## VibeLab

免费发布，无付费功能。应用本体不包含 bridge，用户需要自己准备一台 Mac 运行桥接服务。
