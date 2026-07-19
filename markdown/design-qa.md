# 首页设计 QA

## 验收基线

- 参考图：`markdown/assets/home-screen-dark-ai-first.png`（852 × 1846，对应 390 × 844 基准画布）。
- 已人工检查参考图与 `markdown/visual-design.md`，实现采用相同的信息顺序、深海军蓝背景、青绿主操作、本地绿色状态、72dp 输入框和三列五工具网格。
- 实现图标全部来自 AndroidX Material Icons Extended：AutoAwesome、ChatBubble、ArrowUpward、Description、Send、Code、QrCode、EventNote、Settings、Lock。

## 设备检查

- ADB 可执行且 daemon 能启动，但 `adb devices -l` 未发现在线设备。
- 本机仅有 `Pixel_7` AVD，系统镜像为 API 34；未安装 API 36 系统镜像。
- API 34 AVD 分别以 fast boot 和 `-no-snapshot` 冷启动；两次均未完成 ADB 注册，无法安装 APK、设置 390 × 844、截图或执行旋转/Activity 重建冒烟。
- 因没有设备截图，不能对裁切、实际字体度量和系统栏环境作通过声明。

## 未完成的阻塞项

- 在 API 36 真机或模拟器安装 Debug APK。
- 以 390 × 844 初始状态截图并和参考图逐项比较。
- 验证启动、输入、五个入口、旋转或 Activity 重建不崩溃。

final result: blocked
