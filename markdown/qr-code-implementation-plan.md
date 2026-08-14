# 二维码生成与扫描实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在现有 Android 工具箱中交付本地二维码生成、相机扫描、PNG 保存、系统分享、复制和安全 HTTP/HTTPS 打开能力。

**Architecture:** 使用 ZXing Core 作为纯本地二维码编解码核心，CameraX 负责生命周期安全的预览与图像分析；ViewModel 只管理业务状态，Compose 页面通过可注入系统动作边界处理权限、剪贴板、文档、分享和外部链接。继续沿用单一 `ToolRegistry`、现有侧边栏外壳和深色青绿色设计系统。

**Tech Stack:** Kotlin 2.3.21、Android Gradle Plugin 9.1.0、Jetpack Compose、CameraX 1.6.1、ZXing Core 3.5.4、Coroutines 1.10.2、JUnit 4、Compose UI Test、API 26–36。

## Global Constraints

- 所有行为必须符合 `markdown/qr-code-design.md`；视觉目标为 `markdown/assets/qr-design-option-1.png`。
- 输入上限按 Unicode code point 计算，固定 2,000；空字符串无效，纯空白有效。
- 二维码固定 UTF-8、黑白、白色静区、纠错等级 M；不得加入样式配置。
- 只有完整有效的 HTTP/HTTPS URI 可打开；扫描结果不得自动执行。
- 相机权限仅在点击开始扫描后请求；生成页始终可用。
- 不持久化输入、结果或历史，不记录敏感内容，不增加网络权限或存储权限。
- 保存走 `CreateDocument("image/png")`；分享走缓存文件、`FileProvider` 和只读 `content://` URI。
- 新增用户文案全部放入 `strings.xml`，入口仍只在 `DefaultToolRegistry` 注册一次。
- 每项任务测试先行，完成后单独提交并接受代码审查；不得顺带实现相册、历史或收藏。

---

## 文件结构

- `feature/qr/domain/QrModels.kt`：纯业务请求、结果、错误与安全链接模型。
- `feature/qr/domain/QrProcessor.kt`：处理器接口与 ZXing 实现。
- `feature/qr/QrToolUiState.kt`：页面状态、页签、生成/扫描状态和 action。
- `feature/qr/QrToolViewModel.kt`：状态变更、并发、取消和首结果锁定。
- `feature/qr/QrToolScreen.kt`：生成/扫描页面和结果卡片。
- `feature/qr/QrToolRoute.kt`：ViewModel、系统动作与页面接线。
- `feature/qr/QrScannerView.kt`：CameraX 预览、分析、解绑和帧关闭。
- `feature/qr/QrImageExporter.kt`：PNG 渲染、文档写入与分享缓存。
- `feature/qr/QrSystemActions.kt`：剪贴板、权限、设置、分享和安全链接 Intent 边界。

### Task 1: 二维码核心、依赖与安全链接

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/domain/QrModels.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/domain/QrProcessor.kt`
- Test: `app/src/test/java/com/mine/toolbox/feature/qr/domain/QrProcessorTest.kt`

**Interfaces:**
- Produces: `QrProcessor.generate(QrGenerateRequest): QrResult<QrMatrix>`、`decode(QrLuminanceFrame): QrResult<QrDecoded>`、`safeHttpUri(String): URI?`。
- `QrMatrix` 包含 `size` 与不可变模块数据；不得把 Android `Bitmap` 放入 domain。

- [ ] **Step 1: 添加失败测试**

```kotlin
@Test fun unicode_round_trips() = runTest {
    val text = "工具箱 😀\nhttps://example.com/a?q=1"
    val matrix = processor.generate(QrGenerateRequest(text)).getOrThrow()
    assertEquals(text, independentDecode(matrix))
}

@Test fun counts_code_points_at_boundary() = runTest {
    assertTrue(processor.generate(QrGenerateRequest("a".repeat(2000))) is QrResult.Success)
    assertEquals(QrError.INPUT_TOO_LONG,
        (processor.generate(QrGenerateRequest("😀".repeat(2001))) as QrResult.Failure).error)
    assertEquals(QrError.ENCODING_FAILED,
        (processor.generate(QrGenerateRequest("😀".repeat(2000))) as QrResult.Failure).error)
}

@Test fun only_complete_http_links_are_openable() {
    assertEquals("https", processor.safeHttpUri("https://例子.测试/a")?.scheme)
    listOf("example.com", "javascript:alert(1)", "https://ok.example\ntext", "tel:1")
        .forEach { assertNull(processor.safeHttpUri(it)) }
}
```

- [ ] **Step 2: 运行红灯**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*QrProcessorTest" --no-daemon --max-workers=1`

Expected: FAIL，二维码类型和处理器尚不存在。

- [ ] **Step 3: 加入稳定依赖**

在版本目录加入 ZXing `3.5.4`；CameraX 留到 Task 4。`app` 只加入 `com.google.zxing:core`。实现类型化 `QrResult`/`QrError`、2,000 code-point 校验、ZXing `QRCodeWriter` 和只接受 QR_CODE 的 `QRCodeReader`。编码 hints 固定为 UTF-8、M、margin 4。

- [ ] **Step 4: 实现严格 URI 判断与资源边界**

使用 `java.net.URI` 整体解析；拒绝控制字符、空 host、userinfo 欺骗和非 HTTP(S) scheme。生成和解码运行在调用者提供的后台上下文并在行/像素转换循环中定期 `ensureActive()`。

- [ ] **Step 5: 运行绿灯与全量 domain 回归**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*QrProcessorTest" --tests "*text.domain*" --no-daemon --max-workers=1`

Expected: PASS；现有文本处理无回归。

- [ ] **Step 6: 提交**

```text
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/java/com/mine/toolbox/feature/qr/domain app/src/test/java/com/mine/toolbox/feature/qr/domain
git commit -m "feat: add local QR processing core"
```

### Task 2: ViewModel 状态、取消与首结果锁定

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/QrToolUiState.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/QrToolViewModel.kt`
- Test: `app/src/test/java/com/mine/toolbox/feature/qr/QrToolViewModelTest.kt`

**Interfaces:**
- Consumes: `QrProcessor`。
- Produces: `StateFlow<QrToolUiState>`；方法 `selectTab`、`updateInput`、`generate`、`startScan`、`onPermissionResult`、`onCameraReady`、`onScanResult`、`continueScanning`、`onCameraError`、`cancelWork`。

- [ ] **Step 1: 写状态机红灯测试**

```kotlin
@Test fun input_change_invalidates_old_result() = runTest {
    viewModel.updateInput("old")
    viewModel.generate()
    viewModel.updateInput("new")
    processor.complete("old")
    assertNull(viewModel.uiState.value.generated)
}

@Test fun scanner_accepts_only_first_result_until_continue() {
    viewModel.onScanResult("first")
    viewModel.onScanResult("second")
    assertEquals("first", viewModel.uiState.value.scanResult?.text)
    viewModel.continueScanning()
    assertEquals(ScanState.SCANNING, viewModel.uiState.value.scanState)
}
```

- [ ] **Step 2: 运行红灯**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*QrToolViewModelTest" --no-daemon --max-workers=1`

Expected: FAIL，状态和 ViewModel 尚不存在。

- [ ] **Step 3: 实现最小状态机**

使用 `MutableStateFlow`、一个生成 `Job` 和递增 token。输入变化取消生成、清除错误并把旧结果标为不可导出；切回生成页立即要求 UI 停止相机；扫描只从 `SCANNING` 接受一次结果。权限状态不写入 SavedState。

- [ ] **Step 4: 覆盖取消和异常**

测试真实取消、2,001 字符不调用处理器、生成异常保留输入、普通拒绝与永久拒绝、相机错误可重试、离页 `cancelWork()` 不再发布。

- [ ] **Step 5: 运行绿灯并提交**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*QrToolViewModelTest" --no-daemon --max-workers=1`

```text
git add app/src/main/java/com/mine/toolbox/feature/qr/QrToolUiState.kt app/src/main/java/com/mine/toolbox/feature/qr/QrToolViewModel.kt app/src/test/java/com/mine/toolbox/feature/qr/QrToolViewModelTest.kt
git commit -m "feat: add QR tool state machine"
```

### Task 3: 生成页、PNG 导出与系统动作

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/QrImageExporter.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/QrSystemActions.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/QrToolScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/xml/qr_share_paths.xml`
- Test: `app/src/test/java/com/mine/toolbox/feature/qr/QrImageExporterTest.kt`
- Test: `app/src/androidTest/java/com/mine/toolbox/feature/qr/QrGenerateScreenTest.kt`

**Interfaces:**
- Consumes: `QrToolUiState` 和 `QrToolAction`。
- Produces: `QrImageExporter.writePng(matrix, OutputStream)`、`createShareFile(Context, matrix): Uri`；`QrToolScreen(state, onAction, scannerContent)`。

- [ ] **Step 1: 写 PNG 与 Compose 红灯测试**

```kotlin
@Test fun png_is_square_opaque_and_decodable() {
    exporter.writePng(matrix, output)
    val bitmap = BitmapFactory.decodeByteArray(output.toByteArray(), 0, output.size())
    assertEquals(bitmap.width, bitmap.height)
    assertEquals(Color.WHITE, bitmap.getPixel(0, 0))
}

@Test fun generate_actions_follow_current_result() {
    composeRule.setContent { QrToolScreen(successState, actions::add) }
    composeRule.onNodeWithText("复制原文").assertIsEnabled()
    composeRule.onNodeWithText("保存图片").performClick()
    assertTrue(actions.contains(QrToolAction.SaveImage))
}
```

- [ ] **Step 2: 验证红灯**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*QrImageExporterTest" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.qr.QrGenerateScreenTest --no-daemon --max-workers=1`

- [ ] **Step 3: 实现视觉目标和导出器**

按选定方案实现页头、页签、输入卡、主按钮、白色二维码预览和三项操作。PNG 固定 1024×1024、ARGB_8888、不透明白底；写流失败时返回类型化失败并关闭流。

- [ ] **Step 4: 配置 FileProvider 与系统动作边界**

Manifest 添加非导出的 `FileProvider`，只暴露 `cache-path/qr-share/`。系统动作封装剪贴板、`CreateDocument("image/png")`、`ACTION_SEND` + `FLAG_GRANT_READ_URI_PERMISSION` 和 `ACTION_VIEW`。测试 Intent MIME、URI scheme 和 flags，不调用真实外部应用。

- [ ] **Step 5: 响应式与无障碍测试**

覆盖 390×844、844×390、200% 字体、软键盘、安全区、页签 selectableGroup、48dp 触摸区、字符数、超限错误、内容修改后禁用旧导出。

- [ ] **Step 6: 运行绿灯并提交**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*QrImageExporterTest" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.qr.QrGenerateScreenTest --no-daemon --max-workers=1`

```text
git add app/src/main/java/com/mine/toolbox/feature/qr/QrImageExporter.kt app/src/main/java/com/mine/toolbox/feature/qr/QrSystemActions.kt app/src/main/java/com/mine/toolbox/feature/qr/QrToolScreen.kt app/src/main/res app/src/test/java/com/mine/toolbox/feature/qr/QrImageExporterTest.kt app/src/androidTest/java/com/mine/toolbox/feature/qr/QrGenerateScreenTest.kt
git commit -m "feat: build QR generation and export UI"
```

### Task 4: CameraX 扫描管线

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/QrScannerView.kt`
- Test: `app/src/test/java/com/mine/toolbox/feature/qr/QrFrameConverterTest.kt`
- Test: `app/src/androidTest/java/com/mine/toolbox/feature/qr/QrScannerLifecycleTest.kt`

**Interfaces:**
- Produces: `QrScannerView(active, onReady, onResult, onError)`；内部 `QrFrameConverter` 正确处理 Y 平面 rowStride、pixelStride 和 rotation。

- [ ] **Step 1: 写帧转换和生命周期红灯测试**

```kotlin
@Test fun extracts_luma_with_row_padding() {
    val frame = converter.convert(width = 2, height = 2, rowStride = 4,
        bytes = byteArrayOf(1, 2, 9, 9, 3, 4, 9, 9))
    assertArrayEquals(byteArrayOf(1, 2, 3, 4), frame.luminance)
}
```

设备测试以可注入 `CameraBinder` 证明 `active=false`、页签切换和 composition dispose 都调用 `unbind`，每个假 `ImageProxy` 在成功、无结果和异常路径恰好关闭一次。

- [ ] **Step 2: 运行红灯**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*QrFrameConverterTest" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.qr.QrScannerLifecycleTest --no-daemon --max-workers=1`

- [ ] **Step 3: 加入 CameraX 1.6.1**

加入 `camera-core`、`camera-camera2`、`camera-lifecycle`、`camera-view`。Manifest 仅添加 `android.permission.CAMERA`，并声明相机 feature 为 `required="false"`，保证无相机设备仍可生成。

- [ ] **Step 4: 实现扫描器**

使用 `PreviewView`、`ProcessCameraProvider`、后置摄像头和 `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST`。分析线程串行；成功后原子锁阻止重复回调。`DisposableEffect` 和 lifecycle stop 都解绑；错误不打印二维码内容。

- [ ] **Step 5: 运行绿灯并提交**

Run: 同 Step 2；Expected: PASS。

```text
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/java/com/mine/toolbox/feature/qr/QrScannerView.kt app/src/test/java/com/mine/toolbox/feature/qr/QrFrameConverterTest.kt app/src/androidTest/java/com/mine/toolbox/feature/qr/QrScannerLifecycleTest.kt
git commit -m "feat: add lifecycle-safe QR scanner"
```

### Task 5: 权限、扫描结果与完整 Route

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/qr/QrToolRoute.kt`
- Modify: `app/src/main/java/com/mine/toolbox/feature/qr/QrToolScreen.kt`
- Test: `app/src/androidTest/java/com/mine/toolbox/feature/qr/QrPermissionFlowTest.kt`
- Test: `app/src/androidTest/java/com/mine/toolbox/feature/qr/QrSystemActionsTest.kt`

**Interfaces:**
- Route 创建 ViewModel，注册权限与创建文档 launcher，注入 Scanner、Exporter 和 SystemActions；dispose 调用 `cancelWork()` 并停止相机。

- [ ] **Step 1: 写权限与结果交互红灯**

测试进入扫描页不请求权限；点击开始才请求；普通拒绝显示重新授权；永久拒绝显示系统设置；授权恢复启动 scanner。普通文本无打开按钮，HTTP(S) 有打开按钮，危险 scheme 无打开按钮。

- [ ] **Step 2: 运行红灯**

Run: `.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.qr.QrPermissionFlowTest,com.mine.toolbox.feature.qr.QrSystemActionsTest --no-daemon --max-workers=1`

- [ ] **Step 3: 实现 Activity Result 接线**

权限结果结合 `shouldShowRequestPermissionRationale` 和“曾请求”内存标记分类。永久拒绝按钮打开 `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`。创建文档成功后写入当前结果；取消选择不显示错误。

- [ ] **Step 4: 实现扫描结果卡片与真实系统契约测试**

结果卡提供复制、条件式打开和继续扫描。设备测试验证剪贴板、只读分享 URI、PNG 可解码、ACTION_VIEW 仅 HTTP(S)，并确保 Intent 无二维码日志输出。

- [ ] **Step 5: 运行绿灯并提交**

Run: 同 Step 2；Expected: PASS。

```text
git add app/src/main/java/com/mine/toolbox/feature/qr/QrToolRoute.kt app/src/main/java/com/mine/toolbox/feature/qr/QrToolScreen.kt app/src/androidTest/java/com/mine/toolbox/feature/qr
git commit -m "feat: complete QR permission and result flows"
```

### Task 6: 注册表集成与 Shell 回归

**Files:**
- Modify: `app/src/main/java/com/mine/toolbox/core/tool/DefaultToolRegistry.kt`
- Modify: `app/src/test/java/com/mine/toolbox/core/tool/ToolRegistryTest.kt`
- Modify: `app/src/androidTest/java/com/mine/toolbox/ToolboxNavigationTest.kt`
- Modify: `app/src/androidTest/java/com/mine/toolbox/feature/shell/ToolboxShellTest.kt`

**Interfaces:**
- `qr` 的唯一内容入口变为 `QrToolRoute()`；ID、标题、图标、分类和默认可见值保持不变。

- [ ] **Step 1: 写集成红灯测试**

```kotlin
@Test fun qr_destination_renders_real_tool() {
    composeRule.onNodeWithTag("toolbox-navigation-qr").performClick()
    composeRule.onNodeWithTag("qr-tool-screen").assertIsDisplayed()
    composeRule.onNodeWithText("功能开发中").assertDoesNotExist()
}
```

- [ ] **Step 2: 运行红灯**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*ToolRegistryTest" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.ToolboxNavigationTest --no-daemon --max-workers=1`

- [ ] **Step 3: 替换占位入口并补 shell 行为**

验证重复点击当前二维码入口展开/收栏、展开态切换工具后收栏、返回键优先收栏、隐藏当前二维码返回首页、Activity 重建恢复二维码目的地但不持久化输入。

- [ ] **Step 4: 运行 shell 与注册表全量测试并提交**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*ToolRegistryTest" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.ToolboxNavigationTest,com.mine.toolbox.feature.shell.ToolboxShellTest --no-daemon --max-workers=1`

```text
git add app/src/main/java/com/mine/toolbox/core/tool/DefaultToolRegistry.kt app/src/test/java/com/mine/toolbox/core/tool/ToolRegistryTest.kt app/src/androidTest/java/com/mine/toolbox
git commit -m "feat: register the QR code tool"
```

### Task 7: 最终设备、视觉与发布文档

**Files:**
- Modify: `markdown/design-qa.md`
- Modify: `markdown/README.md`
- Modify: `README.md`
- Create: `markdown/assets/qr-code-implementation.png`
- Create: `markdown/assets/qr-code-comparison.png`

- [ ] **Step 1: 跑完整新鲜门禁**

Run:

```text
.\gradlew.bat :app:testDebugUnitTest lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --rerun-tasks --no-daemon --max-workers=1
```

Expected: BUILD SUCCESSFUL；记录精确 JVM/设备数量、Lint errors/warnings、APK bytes 和 SHA-256。

- [ ] **Step 2: 安装最终 APK 并做真实验收**

在 API 36 设备上验证：未开始扫描不弹权限；拒绝/重新授权/永久拒绝设置恢复；真实相机或可审计 CameraX 输入扫码；成功暂停、继续扫描、复制和 HTTP(S) 打开；2,000 边界；保存 PNG 并重新扫码；分享 Intent；旋转、切后台、离页相机释放；日志无敏感内容和崩溃。

- [ ] **Step 3: 做响应式与侧栏验收**

验证 390×844、844×390、200% 字体、软键盘、700dp 侧栏 220ms/遮罩 180ms 动画，二维码保持正方形且操作可达。

- [ ] **Step 4: 截图并进行同画布视觉比较**

保存真实生成页为 `qr-code-implementation.png`；将 `qr-design-option-1.png` 与真实截图归一化到同一 390×844 状态，生成 `qr-code-comparison.png` 并人工检查。发现 P0/P1/P2 必须先修复和重跑。

- [ ] **Step 5: 更新文档并提交**

`design-qa.md` 只有在全部门禁和视觉检查通过时写 `final result: passed`。`markdown/README.md` 登记新资产，根 README 更新当前能力与下一阶段。

```text
git add README.md markdown
git commit -m "docs: verify QR code tool release"
```

- [ ] **Step 6: 请求最终代码审查**

审查范围从计划前基线到最终 HEAD，逐项核对设计、安全、权限、生命周期、文件 URI、测试证据和视觉比较。Critical/Important 清零后才进入分支完成流程。
