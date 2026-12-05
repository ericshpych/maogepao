# 绵绵 | Trae 导入素材

这是圆润版宠物的矢量重绘，不是插件，也不是 Lottie 动画。

- SVG 均为透明底，尺寸 240 × 240，viewBox 相同；用于 80 dp 画布，不要裁切后重新对齐。轮廓距四边至少约 24 像素（8 dp）。颜色按 sRGB 配色，无外投影、背景或外链资源。
- 由下到上：body.svg → tuft.svg → blush.svg → eyes_open.svg（或 eyes_closed.svg）→ mouth.svg。睁闭眼二选一；tuft.svg 为蓝色额前软卷，可独立回弹。preview_open.svg / preview_closed.svg 是合成对照，不与拆分图层叠加。
- svg/ 为矢量源；png_3x/ 为同版透明 PNG。两种任选一种，不要一起叠。
- 建议所有图层共享中心锚点 (120, 120)，整体移动或压缩时同步变形。眨眼只换眼睛；转向时蓝色软卷可稍滞后。通知侧卡、状态灯和未读数由插件独立渲染，不作为宠物贴图的一部分。
