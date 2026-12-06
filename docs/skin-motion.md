# 四套皮肤动效说明

四套宠物共用一套时间语言：呼吸、眨眼、通知反应和状态动作使用同一组节拍与幅度上限；性格只改变动作的轴、形状和落点，不靠加大幅度或加快循环来区分。

## 1. 统一时间语言

| 层级 | 触发 | 时长 / 节拍 | 曲线 | 幅度上限 |
| --- | --- | --- | --- | --- |
| 呼吸 | 常驻 | 4.2s / 周期 | FastOutSlowInEasing，反向循环 | 缩放 ±1.8% |
| 随机眨眼 | 随机 | 闭 90ms + 开 150ms；间隔 4.2–7.6s | FastOutLinearIn → FastOutSlowIn | 仅眼层 |
| 性格待机 | 随机 | 动作 0.9–2.7s；间隔 9–16s | FastOutSlowIn / LinearOutSlowIn + spring(0.55–0.70) | 单轴位移 ≤1.2dp / 旋转 ≤1.2° / 挤压 ≤5.5% |
| 通知反应 | 新通知 pulse | 总 480–700ms：0–110ms 预备，110–370ms 动作，370–700ms 回稳 | FastOutLinearIn → FastOutSlowIn / spring | 位移 ≤3.5dp（叠加漂浮后总位移 ≤4dp）/ 旋转 ≤2.4° / 挤压 ≤9% |
| 串流中 | Connected | 900ms 进入并保持 | FastOutSlowIn | 倾斜 ≤1.0° / 抬升 ≤0.5dp |
| 连接中 | Connecting | 900ms 进入；状态灯 2.6s 慢脉冲 | FastOutSlowIn | 串流基础 ×1.25；状态 alpha 0.62–0.90 |
| 未读 | unreadCount 增加 | 180ms 侧倾 + 260ms 保持 + spring 回 | FastOutSlowIn / spring | 倾斜 ≤1.2°；徽章 0.85 → 1.10 → 1.0 |
| 点击 | Tap | 90 / 110ms + spring | FastOutSlowIn / spring | 旋转 ≤2° |
| 闲置淡化 | 3 分钟无交互 | 2.2s | tween | alpha 0.7 |

最终位移、旋转、挤压在渲染层再次 clamp，四套共用同一组上限。状态动作是持续姿态，不是循环闪烁；未读侧倾只触发一次，徽章常驻到已读。

## 2. 四套性格

| 皮肤 | 待机小动作 | 通知反应 | 串流中 / 连接中 | 未读 |
| --- | --- | --- | --- | --- |
| 七七 | 铃铛/头部轻晃：±1.2° 衰减摆 + 0.8dp 侧移，偶发停顿 | 铃铛式三段摆：+2.4° → −1.7° → +0.8° 后 spring 回正；2.0dp 抬升 + 开心眼；不做大跳 | 1.0° 向状态灯侧倾听；连接中 1.25° + 琥珀灯 | 1.2° 侧倾 + 徽章轻弹 |
| 绵绵 | 软塌挤压：5.5% 下压 + 0.3dp 抬升，spring 回弹；无侧移 | 先压 9% 再轻微拉伸（−8%），2.0dp 抬升，慢回弹 | 0.5° 侧倾；连接中 0.625° | 0.6° 侧倾 + 徽章轻弹 |
| 飘飘 | 漂浮：4.2s 慢浮 0.4–1.2dp + 0.8° 摆 + 1.2dp 横漂；额外漂移间隔 9–16s | 上浮 3.5dp + 1.4dp 横漂 + 1.5° 摆，约 0.66s 缓慢回落；不挤压 | 0.8° 倾听；连接中 1.0° | 0.5° 侧倾 + 徽章轻弹 |
| 饭团 | 圆滚弹动：1.0° 滚 + 0.8dp 小弹 + 3.5% 挤压 | 先压 8%，3.5dp 弹起 + 二次小弹（−0.8dp）+ 1.8° 滚，spring 回稳 | 0.8° 侧倾；连接中 1.0° | 0.8° 侧倾 + 徽章轻弹 |

## 3. 实现与性能

- 动效配置集中在 `PetMotion.kt`：`PetMotionTiming` 统一节拍/上限，`PetMotionProfile` 保存四套性格参数。
- `SkinPet.kt` 使用 Compose `Animatable` / `rememberInfiniteTransition`；只改变 `graphicsLayer` 的 scale / rotation / translation，不逐帧解码大图，也不每帧重组静态图层。
- 待机、通知、点击、串流/连接、未读各有独立动画通道，避免一个动作启动时取消另一个循环；叠加后统一 clamp。
- 眨眼与性格动作是低频随机循环（4.2–7.6s / 9–16s），状态灯只在连接中做 2.6s 的慢脉冲，没有高频闪烁。
- 旧的按皮肤 `animation` manifest 配置已移除，四套只保留这一套时间语言；另外三套的静态 PNG/SVG 未改。

## 4. 预览

- [动效 GIF](../screenshots/skins/motion-preview.gif)
- [动效 MP4](../screenshots/skins/motion-preview.mp4)
- [通知反应海报](../screenshots/skins/motion-preview-poster.png)
- [关键帧对照](../screenshots/skins/motion-keyframes.png)

预览为离屏渲染：四套同框、同一时间轴（0s 串流待机 → 3.2s 通知 → 5.6s 连接中 → 回稳），把 9–16s 的性格动作压缩到前段展示。真机录屏、触控手感和最终像素等设备开机后再确认。

## 5. 饭团定稿与清理

- 饭团最终形象只有一条代码路径：`OnigiriSkin.kt` + `assets/skins/onigiri/manifest.json`；没有旧 PNG/SVG 图层。
- 旧版饭团预览截图已清理；保留 `onigiri-final-240.png` 作为定稿单张，`onigiri-gpt-ref.png` / `onigiri-highlight-issue.png` 作为用户提供的参考与问题记录。
- 四套定稿静态对比见 [four-up-comparison.png](../screenshots/skins/four-up-comparison.png)。
