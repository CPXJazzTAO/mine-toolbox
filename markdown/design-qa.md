# 首页与侧边栏设计 QA

## 验收结果

final result: passed

验收日期：2026-07-20。

## 对照材料与环境

- 视觉参考：`markdown/assets/home-screen-dark-ai-first.png`。
- 首页既有实拍：`markdown/assets/home-screen-implementation.png`。
- 侧边栏最终实拍：`markdown/assets/sidebar-implementation.png`。
- 设备：`MineToolbox_API36`，Android 16 / API 36 x86_64 模拟器。
- 竖屏视口：390 × 844，160 dpi；横屏视口：844 × 390。
- 字体倍率：1.0× 基准与 1.5× 大字体。
- 最终截图为真实 APK 的紧凑竖屏展开态，SHA-256 为 `7E339A641D411EBB2814DB990DE63CB3D5E554C2FE9B13FB5FD20174D71F0010`。

## 同轮视觉比较

`home-screen-dark-ai-first.png` 与 `sidebar-implementation.png` 已作为同一次视觉比较的两个输入检查，不以“已生成截图”代替 QA。可见结果如下：

- 近黑海军蓝背景、青绿色主操作、绿色本地状态、白色主文字和灰色次文字关系延续参考图。
- 首页仍保持标题、本地模式、AI 入口、安全说明和五工具网格的原始顺序；侧边栏集成没有重排或重做首页。
- 五项工具的名称、顺序和语义图标与参考图一致，注册表仍是唯一元数据来源。
- 最终截图展示 B3 紧凑展开态：240px 侧栏覆盖主内容，右侧使用遮罩；首页高亮，设置固定底部。折叠态实测宽 64px。
- 参考图没有侧边栏和安卓系统栏，最终截图包含真实状态栏、三键导航栏、侧边栏与遮罩；这是验收状态差异，不是首页视觉回归。
- 展开态遮罩会按规格压暗并遮住大部分首页，折叠态另行实拍检查了完整首页，信息层级、颜色和间距未发生意外变化。
- Material Icons 的线条与生成式参考图不是像素级一致，但语义、主色与尺寸层级一致。
- 真实 390 × 844 触摸布局比生成式参考图更紧凑；48dp 触摸区、系统安全区和滚动可达性优先，未出现横向滚动或卡片套卡片。

## 视觉发现与修复记录

1. 初次侧栏实拍发现 edge-to-edge 下展开按钮进入状态栏、设置入口进入三键导航栏。根因为侧栏满高容器未消费系统 Insets；增加完整 `safeDrawing`，并用 Activity 边界设备测试锁定顶部、底部及反向横屏左侧安全区。
2. 设置页初次实拍发现名称与图标使用默认黑色，且首行进入状态栏。根因为背景 Modifier 不提供 Material content color，列表也未消费安全区；名称显式使用 `TextPrimary`，图标和说明使用 `TextSecondary`，设置页消费 `safeDrawing`。
3. 横屏设置页复拍发现右侧拖动柄进入横向三键导航栏；将设置页从仅垂直安全区改为完整 `safeDrawing`，横屏右边界设备测试由失败转为通过。
4. 真实 shell `KEYCODE_BACK` 在“二维码已选中且侧栏展开”时曾直接退出 Activity。日志确认 Compose BackHandler 未随状态重组；将 `StateFlow.value` 的 observable 读取移到 BackHandler 之前后，真实设备按键先收栏，端到端回归通过。
5. 1.5× 字体下工具名称会按空间正常换行；首页可纵向滚动，滚动后五项工具均可达，无横向裁切，因此无需缩小字体或改变首页布局。
6. 保存失败 Snackbar 原先直接贴近 edge-to-edge 窗口底部；SnackbarHost 现在消费完整 `safeDrawing`。API 36 真实 MainActivity 边界测试验证其整体底边位于系统导航区之上。

## 自动化与设备验证

- `4faf460` 持久化修复门禁基准：30 个单元测试、31 个 API 36 设备测试通过，均 0 failures / 0 errors / 0 skipped。
- 最终复审修复后 `:app:testDebugUnitTest`：31 个单元测试通过，0 failures，0 errors，0 skipped。
- 最终复审修复后 `:app:connectedDebugAndroidTest`：32 个 API 36 设备测试通过，0 failures，0 errors，0 skipped。
- `lintDebug`：通过，0 errors。
- `:app:assembleDebug`：通过，生成 `app/build/outputs/apk/debug/app-debug.apk`。
- 端到端流程：展开侧栏、进入二维码、Activity 重建后保持二维码与展开态、收栏、真实系统返回键收栏、进入设置、无障碍上移文件快传、隐藏二维码后自动返回首页、再次重建后顺序与隐藏配置保持，全部通过。
- 紧凑竖屏：64px 折叠、240px 覆盖展开、遮罩、当前项高亮、完整系统安全区通过。
- 横屏：240px 展开栏与主内容并列、无遮罩、选中态和旋转恢复通过；设置操作避开右侧系统导航栏，侧栏在反向横屏避开左侧系统安全区。
- 大字体：1.5× 顶部和滚动后实拍检查通过，主要操作和五项工具均可访问。
- 应用错误日志检查：未发现 `FATAL EXCEPTION`。

## 剩余非阻塞差异

- 最终截图刻意选择展开覆盖态以展示侧边栏，不能单独展示完整首页；折叠态和大字体态已在同一轮设备验收中单独检查。
- 真实工具内容仍是统一“即将开放”占位页，这是当前框架任务边界；下一阶段实现首个真实工具功能。
