# 扩展版文本处理与侧边栏动效实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在现有统一功能注册框架中交付纯本地扩展版文本处理工具，并让侧边栏在重复点击当前入口或切换入口时平滑展开、收起。

**Architecture:** 使用纯 Kotlin `TextProcessor` 和稳定 `TextOperation` 模型隔离所有转换逻辑，`TextToolViewModel` 负责校验、取消和最新结果优先，Compose 页面只渲染状态。侧边栏点击语义收敛到 `ToolboxViewModel.select`，动画只消费现有 `railExpanded` 状态，避免 UI 与导航各自维护状态。

**Tech Stack:** Kotlin 2.3.21、Java 17、Jetpack Compose Material 3、AndroidX ViewModel、Kotlin Coroutines 1.10.2、kotlinx-serialization-json、JUnit 4、Compose UI Test、Android API 26–36。

## Global Constraints

- `compileSdk`/`targetSdk` 保持 36，`minSdk` 保持 26。
- 所有转换均在本地完成，不访问网络、不写临时文件、不申请新权限。
- 输入与结果不得写入日志、分析服务或崩溃报告。
- 输入上限固定为 2 MiB UTF-8；超限时保留原文并拒绝执行。
- JWT 只解析，不验证签名；界面必须始终显示未验证警告。
- MD5 和 SHA-1 必须说明只用于兼容或校验，不用于密码安全。
- 文本功能只在 `DefaultToolRegistry` 注册一次。
- 用户可见文案全部放入 `strings.xml`。
- 每项任务遵循测试先行；每个任务通过独立评审后再进入下一项。

## 文件结构

| 路径 | 职责 |
| --- | --- |
| `feature/text/domain/TextOperation.kt` | 稳定操作 ID、分类、选项和错误类型 |
| `feature/text/domain/TextProcessor.kt` | 纯 Kotlin 处理器接口、请求和结果 |
| `feature/text/domain/EncodingProcessors.kt` | Base64、URL、Hex、HTML、Unicode |
| `feature/text/domain/HashProcessors.kt` | MD5、SHA-1、SHA-256、SHA-512 |
| `feature/text/domain/StructuredProcessors.kt` | JSON、JWT、时间戳 |
| `feature/text/domain/TextProcessors.kt` | 大小写、去重、排序、正则 |
| `feature/text/domain/DefaultTextProcessor.kt` | 操作 ID 到处理器的唯一分派 |
| `feature/text/TextToolUiState.kt` | 页面状态与用户选项 |
| `feature/text/TextToolViewModel.kt` | 校验、后台执行、取消和状态恢复 |
| `feature/text/TextToolScreen.kt` | 自适应文本工具页面 |
| `feature/text/TextToolRoute.kt` | ViewModel 创建和页面绑定 |

---

### Task 1: 建立操作契约及编码、哈希处理器

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/text/domain/TextOperation.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/text/domain/TextProcessor.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/text/domain/EncodingProcessors.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/text/domain/HashProcessors.kt`
- Test: `app/src/test/java/com/mine/toolbox/feature/text/domain/EncodingProcessorsTest.kt`
- Test: `app/src/test/java/com/mine/toolbox/feature/text/domain/HashProcessorsTest.kt`

**Interfaces:**
- Produces: `TextCategory`、`TextOperation`、`TextRequest`、`TextResult`、`TextError`、`TextProcessor.process(request)`.
- Later tasks consume stable operation IDs such as `base64_encode`, `sha256`, `json_pretty`, and `regex_match`.

- [ ] **Step 1: Write failing contract and encoding tests**

```kotlin
class EncodingProcessorsTest {
    @Test fun `base64 round trips unicode`() {
        val encoded = processor.process(TextRequest(TextOperation.BASE64_ENCODE, "你好"))
        assertEquals(TextResult.Success("5L2g5aW9"), encoded)
        assertEquals(
            TextResult.Success("你好"),
            processor.process(TextRequest(TextOperation.BASE64_DECODE, "5L2g5aW9")),
        )
    }

    @Test fun `invalid hex is typed failure`() {
        assertEquals(
            TextResult.Failure(TextError.INVALID_HEX),
            processor.process(TextRequest(TextOperation.HEX_DECODE, "ABC")),
        )
    }
}
```

- [ ] **Step 2: Run encoding tests and confirm missing types**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.EncodingProcessorsTest"`

Expected: `FAILED` with unresolved `TextOperation` or `DefaultTextProcessor`.

- [ ] **Step 3: Implement the shared contract**

```kotlin
enum class TextCategory { ENCODING, HASH, STRUCTURED, TEXT }

enum class TextOperation(val id: String, val category: TextCategory) {
    BASE64_ENCODE("base64_encode", TextCategory.ENCODING),
    BASE64_DECODE("base64_decode", TextCategory.ENCODING),
    URL_ENCODE("url_encode", TextCategory.ENCODING),
    URL_DECODE("url_decode", TextCategory.ENCODING),
    HEX_ENCODE("hex_encode", TextCategory.ENCODING),
    HEX_DECODE("hex_decode", TextCategory.ENCODING),
    HTML_ESCAPE("html_escape", TextCategory.ENCODING),
    HTML_UNESCAPE("html_unescape", TextCategory.ENCODING),
    UNICODE_ESCAPE("unicode_escape", TextCategory.ENCODING),
    UNICODE_UNESCAPE("unicode_unescape", TextCategory.ENCODING),
    MD5("md5", TextCategory.HASH),
    SHA1("sha1", TextCategory.HASH),
    SHA256("sha256", TextCategory.HASH),
    SHA512("sha512", TextCategory.HASH),
    JSON_PRETTY("json_pretty", TextCategory.STRUCTURED),
    JSON_MINIFY("json_minify", TextCategory.STRUCTURED),
    JWT_DECODE("jwt_decode", TextCategory.STRUCTURED),
    TIMESTAMP_TO_DATE("timestamp_to_date", TextCategory.STRUCTURED),
    DATE_TO_TIMESTAMP("date_to_timestamp", TextCategory.STRUCTURED),
    UPPERCASE("uppercase", TextCategory.TEXT),
    LOWERCASE("lowercase", TextCategory.TEXT),
    CAPITALIZE("capitalize", TextCategory.TEXT),
    UNIQUE_LINES("unique_lines", TextCategory.TEXT),
    SORT_LINES("sort_lines", TextCategory.TEXT),
    REGEX_MATCH("regex_match", TextCategory.TEXT),
}

data class TextOptions(
    val ignoreCase: Boolean = false,
    val multiline: Boolean = false,
    val descending: Boolean = false,
    val caseSensitive: Boolean = false,
    val timezoneId: String? = null,
    val regexPattern: String = "",
)
data class TextRequest(val operation: TextOperation, val input: String, val options: TextOptions = TextOptions())
sealed interface TextResult {
    data class Success(val output: String, val metadata: Map<String, String> = emptyMap()) : TextResult
    data class Failure(val error: TextError, val detail: String? = null) : TextResult
}
enum class TextError { INVALID_BASE64, INVALID_URL, INVALID_HEX, INVALID_UNICODE, INVALID_JSON, INVALID_JWT, INVALID_TIMESTAMP, INVALID_DATE, INVALID_REGEX, INPUT_TOO_LARGE, UNKNOWN }
fun interface TextProcessor { fun process(request: TextRequest): TextResult }
```

- [ ] **Step 4: Implement encoding processors and dispatcher**

Implement UTF-8 conversions with `java.util.Base64`, `URLEncoder`/`URLDecoder`, explicit hex pairs, ordered HTML entity replacement, and Unicode code-point iteration. `DefaultTextProcessor` owns the only `when (request.operation)` dispatch and converts unexpected exceptions to `TextError.UNKNOWN`.

- [ ] **Step 5: Add fixed hash vector tests**

```kotlin
@Test fun `hashes utf8 bytes with lowercase hex`() {
    assertOutput(TextOperation.MD5, "abc", "900150983cd24fb0d6963f7d28e17f72")
    assertOutput(TextOperation.SHA1, "abc", "a9993e364706816aba3e25717850c26c9cd0d89d")
    assertOutput(TextOperation.SHA256, "abc", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    assertOutput(TextOperation.SHA512, "abc", "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f")
}
```

- [ ] **Step 6: Implement hashes and run Task 1 tests**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.*ProcessorsTest"`

Expected: `BUILD SUCCESSFUL`; Unicode round trips, invalid inputs, HTML order and all four fixed vectors pass.

- [ ] **Step 7: Commit**

```powershell
git add app/src/main/java/com/mine/toolbox/feature/text/domain app/src/test/java/com/mine/toolbox/feature/text/domain
git commit -m "feat: add local text encoding and hash processors"
```

---

### Task 2: 实现 JSON、JWT、时间戳、文本整理和正则

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/com/mine/toolbox/feature/text/domain/StructuredProcessors.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/text/domain/TextProcessors.kt`
- Modify: `app/src/main/java/com/mine/toolbox/feature/text/domain/DefaultTextProcessor.kt`
- Test: `app/src/test/java/com/mine/toolbox/feature/text/domain/StructuredProcessorsTest.kt`
- Test: `app/src/test/java/com/mine/toolbox/feature/text/domain/TextProcessorsTest.kt`

**Interfaces:**
- Consumes: Task 1 `TextRequest` and `TextResult`.
- Produces: complete `DefaultTextProcessor` for every `TextOperation`.

- [ ] **Step 1: Add failing JSON/JWT tests**

```kotlin
@Test fun `jwt exposes payload but never claims verification`() {
    val result = processor.process(TextRequest(TextOperation.JWT_DECODE, token)) as TextResult.Success
    assertTrue(result.output.contains("\"sub\": \"123\""))
    assertEquals("false", result.metadata["signatureVerified"])
}

@Test fun `invalid json returns typed failure`() {
    assertEquals(
        TextError.INVALID_JSON,
        (processor.process(TextRequest(TextOperation.JSON_PRETTY, "{]")) as TextResult.Failure).error,
    )
}
```

- [ ] **Step 2: Run tests and confirm failure**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.StructuredProcessorsTest"`

Expected: `FAILED` because structured operations are not implemented.

- [ ] **Step 3: Add JSON runtime dependency**

```toml
[versions]
serialization-json = "1.9.0"

[libraries]
serialization-json = { module = "org.jetbrains.kotlinx:kotlinx-serialization-json", version.ref = "serialization-json" }
```

```kotlin
implementation(libs.serialization.json)
```

- [ ] **Step 4: Implement structured processors**

Use `Json { prettyPrint = true; prettyPrintIndent = "  " }` for formatting and a compact `Json` instance for minification. Decode JWT segments with `Base64.getUrlDecoder()`, require exactly three segments, format Header and Payload independently, add `signatureVerified=false`, and convert numeric `exp`/`iat`/`nbf` metadata with `Instant`. Convert 10-digit timestamps as seconds and 13-digit timestamps as milliseconds; date input uses ISO `yyyy-MM-dd HH:mm:ss` plus explicit or device `ZoneId`.

- [ ] **Step 5: Add failing text and regex tests**

```kotlin
@Test fun `unique lines preserve first occurrence`() =
    assertOutput(TextOperation.UNIQUE_LINES, "b\na\nb", "b\na")

@Test fun `regex reports ranges and captures`() {
    val request = TextRequest(
        TextOperation.REGEX_MATCH,
        "abc-12 xyz-34",
        TextOptions(regexPattern = """([a-z]+)-(\d+)"""),
    )
    val result = processor.process(request) as TextResult.Success
    assertTrue(result.output.contains("0..5"))
    assertTrue(result.output.contains("abc"))
    assertTrue(result.output.contains("12"))
}
```

- [ ] **Step 6: Implement text and regex processors**

Use `Locale.ROOT` for case conversion, `LinkedHashSet` for stable deduplication, comparator options for ascending/descending and case sensitivity, and Kotlin `Regex` with `IGNORE_CASE`/`MULTILINE`. Regex output lists match index, half-open range, full value and numbered capture groups; no match returns `Success` with `matchCount=0`; `PatternSyntaxException` maps to `INVALID_REGEX`.

- [ ] **Step 7: Run complete domain suite**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.*"`

Expected: `BUILD SUCCESSFUL`; all operations have success, Unicode, empty and invalid cases.

- [ ] **Step 8: Commit**

```powershell
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/java/com/mine/toolbox/feature/text/domain app/src/test/java/com/mine/toolbox/feature/text/domain
git commit -m "feat: complete structured and regex text processors"
```

---

### Task 3: 实现可取消的文本工具状态与 ViewModel

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/text/TextToolUiState.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/text/TextToolViewModel.kt`
- Test: `app/src/test/java/com/mine/toolbox/feature/text/TextToolViewModelTest.kt`

**Interfaces:**
- Consumes: `TextProcessor.process(TextRequest)`.
- Produces: `TextToolViewModel.uiState` and intent methods `selectCategory`、`selectOperation`、`updateInput`、`updateOptions`、`execute`、`useResultAsInput`、`clearInput`、`clearResult`.

- [ ] **Step 1: Write failing state and cancellation tests**

```kotlin
@Test fun `input over two mib is rejected without processor call`() = runTest {
    val input = "中".repeat(699_051)
    viewModel.updateInput(input)
    viewModel.execute()
    advanceUntilIdle()
    assertEquals(TextError.INPUT_TOO_LARGE, viewModel.uiState.value.error)
    assertEquals(0, processor.calls)
    assertEquals(input, viewModel.uiState.value.input)
}

@Test fun `latest execution wins`() = runTest {
    processor.enqueue("first", delayMs = 100)
    processor.enqueue("second", delayMs = 1)
    viewModel.updateInput("one"); viewModel.execute()
    viewModel.updateInput("two"); viewModel.execute()
    advanceUntilIdle()
    assertEquals("second", viewModel.uiState.value.output)
}
```

- [ ] **Step 2: Run tests and confirm missing ViewModel**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.TextToolViewModelTest"`

Expected: `FAILED` with unresolved `TextToolViewModel`.

- [ ] **Step 3: Implement UI state**

```kotlin
enum class ProcessingState { IDLE, PROCESSING, SUCCESS, ERROR }
data class TextToolUiState(
    val category: TextCategory = TextCategory.ENCODING,
    val operation: TextOperation = TextOperation.BASE64_ENCODE,
    val input: String = "",
    val options: TextOptions = TextOptions(),
    val processingState: ProcessingState = ProcessingState.IDLE,
    val output: String = "",
    val metadata: Map<String, String> = emptyMap(),
    val error: TextError? = null,
    val errorDetail: String? = null,
)
```

- [ ] **Step 4: Implement ViewModel with latest-job cancellation**

Keep one `processingJob`; cancel it before each execution and when operation changes. Check `input.toByteArray(Charsets.UTF_8).size <= 2 * 1024 * 1024`, then call the processor on an injected `CoroutineDispatcher`. Only the active request token may publish a result. Save category, operation and input through `SavedStateHandle`; do not save output when its UTF-8 size exceeds 64 KiB.

- [ ] **Step 5: Run ViewModel tests**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.TextToolViewModelTest"`

Expected: `BUILD SUCCESSFUL`; size, restoration, cancellation, errors, clearing and result-as-input pass.

- [ ] **Step 6: Commit**

```powershell
git add app/src/main/java/com/mine/toolbox/feature/text app/src/test/java/com/mine/toolbox/feature/text
git commit -m "feat: add cancellable text tool state"
```

---

### Task 4: 构建自适应文本处理页面

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/text/TextToolScreen.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/text/TextToolRoute.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/androidTest/java/com/mine/toolbox/feature/text/TextToolScreenTest.kt`

**Interfaces:**
- Consumes: `TextToolUiState` and a single `onAction(TextToolAction)` callback.
- Produces: `TextToolRoute()` used by the registry.

- [ ] **Step 1: Write failing screen flow test**

```kotlin
@Test fun base64_flow_keeps_input_and_exposes_result_actions() {
    composeRule.setContent { testTextToolScreen() }
    composeRule.onNodeWithTag("text-input").performTextInput("hello")
    composeRule.onNodeWithText("执行").performClick()
    composeRule.onNodeWithText("aGVsbG8=").assertIsDisplayed()
    composeRule.onNodeWithText("作为新输入").performClick()
    composeRule.onNodeWithTag("text-input").assertTextContains("aGVsbG8=")
}
```

- [ ] **Step 2: Run test and confirm missing screen**

Run: `.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.text.TextToolScreenTest`

Expected: `FAILED` because `TextToolScreen` is missing.

- [ ] **Step 3: Implement the screen skeleton**

Use `Scaffold` + `LazyColumn` below 600 dp and a two-pane `Row` at 600 dp or wider. Render four category tabs, current operation chips, an `OutlinedTextField` input, operation-specific controls, execute button, selectable result field, copy/result-as-input/clear actions, progress indicator, and inline typed error. Add stable tags: `text-category-*`, `text-operation-*`, `text-input`, `text-execute`, `text-output`.

- [ ] **Step 4: Implement operation-specific controls and safety copy**

Regex renders pattern plus ignore-case/multiline switches; sort renders descending/case-sensitive controls; date conversion renders timezone; JWT always renders the unverified-signature warning; MD5/SHA-1 render compatibility-only copy. Copy uses `LocalClipboardManager` and a Snackbar without logging content.

- [ ] **Step 5: Add responsive, accessibility and error tests**

Test all four categories, 200% font scale, landscape two-pane layout, keyboard scrolling, disabled execution, invalid JSON, JWT warning, regex controls, copy semantics and result-as-input.

- [ ] **Step 6: Run screen tests**

Run: `.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.text.TextToolScreenTest`

Expected: `BUILD SUCCESSFUL`; no clipped controls at portrait/landscape API 36.

- [ ] **Step 7: Commit**

```powershell
git add app/src/main/java/com/mine/toolbox/feature/text app/src/main/res/values/strings.xml app/src/androidTest/java/com/mine/toolbox/feature/text
git commit -m "feat: add adaptive text processing screen"
```

---

### Task 5: 接入统一注册表

**Files:**
- Modify: `app/src/main/java/com/mine/toolbox/core/tool/DefaultToolRegistry.kt`
- Test: `app/src/test/java/com/mine/toolbox/core/tool/ToolRegistryTest.kt`
- Test: `app/src/androidTest/java/com/mine/toolbox/ToolboxNavigationTest.kt`

**Interfaces:**
- Consumes: `TextToolRoute()`.
- Produces: the existing `text` registry entry with real content; all other tools remain placeholders.

- [ ] **Step 1: Add failing registry assertion**

Add a route tag assertion proving the `text` feature content renders `text-tool-screen`, while `transfer`, `http`, `qr`, and `memo` still render their placeholder.

- [ ] **Step 2: Run registry/navigation tests and confirm failure**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.core.tool.ToolRegistryTest" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.ToolboxNavigationTest`

Expected: `FAILED` because `text` still uses `PlaceholderToolScreen`.

- [ ] **Step 3: Replace only the text content registration**

```kotlin
ToolFeature(
    id = "text",
    titleRes = R.string.tool_text,
    iconKey = ToolIconKey.TEXT,
    category = ToolCategory.GENERAL,
    defaultVisible = true,
    content = { TextToolRoute() },
)
```

Keep the existing helper for the other four placeholder tools.

- [ ] **Step 4: Run registry and navigation tests**

Expected: `BUILD SUCCESSFUL`; homepage, sidebar and settings still derive text metadata from the registry.

- [ ] **Step 5: Commit**

```powershell
git add app/src/main/java/com/mine/toolbox/core/tool/DefaultToolRegistry.kt app/src/test/java/com/mine/toolbox/core/tool/ToolRegistryTest.kt app/src/androidTest/java/com/mine/toolbox/ToolboxNavigationTest.kt
git commit -m "feat: register real text processing tool"
```

---

### Task 6: 实现侧边栏选择语义与平滑动效

**Files:**
- Modify: `app/src/main/java/com/mine/toolbox/feature/shell/ToolboxViewModel.kt`
- Modify: `app/src/main/java/com/mine/toolbox/feature/shell/ToolboxShell.kt`
- Modify: `app/src/test/java/com/mine/toolbox/feature/shell/ToolboxViewModelTest.kt`
- Modify: `app/src/androidTest/java/com/mine/toolbox/feature/shell/ToolboxShellTest.kt`
- Modify: `app/src/androidTest/java/com/mine/toolbox/ToolboxNavigationTest.kt`

**Interfaces:**
- Consumes: existing `select(destination)` and `railExpanded`.
- Produces: selected-entry toggle, switch-and-collapse, 220 ms rail animation and 180 ms compact scrim fade.

- [ ] **Step 1: Add failing ViewModel interaction tests**

```kotlin
@Test fun `selecting current destination toggles rail`() {
    viewModel.select(ToolboxDestination.Home)
    assertTrue(viewModel.uiState.value.railExpanded)
    viewModel.select(ToolboxDestination.Home)
    assertFalse(viewModel.uiState.value.railExpanded)
}

@Test fun `selecting another destination while expanded collapses rail`() {
    viewModel.toggleRail()
    viewModel.select(ToolboxDestination.Tool("text"))
    assertEquals(ToolboxDestination.Tool("text"), viewModel.uiState.value.destination)
    assertFalse(viewModel.uiState.value.railExpanded)
}
```

- [ ] **Step 2: Run tests and confirm current no-op behavior fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.shell.ToolboxViewModelTest"`

Expected: `FAILED`; current `select` returns when destination is unchanged.

- [ ] **Step 3: Implement one state transition**

Inside the existing lock: if normalized destination equals current, toggle `railExpanded`; otherwise push history, select destination, and set `railExpanded=false`. Keep `toggleRail()` and `handleBack()` unchanged.

- [ ] **Step 4: Add failing animation device tests**

Use `composeRule.mainClock.autoAdvance = false`; click the current entry, advance 110 ms and assert rail width is strictly between 64 dp and 240 dp, then advance to completion and assert 240 dp. Repeat for expanded switching to another tool and assert destination changes immediately while width animates toward 64 dp.

- [ ] **Step 5: Implement animations**

Use `animateDpAsState(targetValue = if (expanded) 240.dp else 64.dp, tween(220, easing = FastOutSlowInEasing))`; use `AnimatedVisibility` or alpha/clip animation for labels; animate compact scrim alpha with `tween(180)`. Let the Compose animation runtime respect the system animator-duration scale, and add a zero-scale device test that expects an immediate final state. Do not create a second remembered expanded flag.

- [ ] **Step 6: Run shell and end-to-end navigation tests**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.shell.ToolboxViewModelTest" :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.shell.ToolboxShellTest,com.mine.toolbox.ToolboxNavigationTest`

Expected: `BUILD SUCCESSFUL`; current-click toggle, switch-and-collapse, rapid click, scrim and Back behavior pass.

- [ ] **Step 7: Commit**

```powershell
git add app/src/main/java/com/mine/toolbox/feature/shell app/src/test/java/com/mine/toolbox/feature/shell app/src/androidTest/java/com/mine/toolbox/feature/shell app/src/androidTest/java/com/mine/toolbox/ToolboxNavigationTest.kt
git commit -m "feat: animate contextual toolbox sidebar"
```

---

### Task 7: 完整验证、视觉验收与文档收尾

**Files:**
- Modify: `markdown/design-qa.md`
- Modify: `markdown/README.md`
- Modify: `markdown/text-processing-design.md` only if implementation reveals an approved factual correction
- Create: `markdown/assets/text-processing-implementation.png`

**Interfaces:**
- Consumes: Tasks 1–6 complete application.
- Produces: verified Debug APK, API 36 screenshot and exact QA record.

- [ ] **Step 1: Run complete quality gate**

Run:

```powershell
$env:JAVA_HOME='F:\Android\Android Studio\jbr'
$env:ANDROID_HOME='F:\Android\Sdk'
$env:ANDROID_SDK_ROOT='F:\Android\Sdk'
$env:ANDROID_AVD_HOME='F:\Android\avd'
.\gradlew.bat :app:testDebugUnitTest lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --rerun-tasks --console=plain
```

Expected: `BUILD SUCCESSFUL`; all unit/device tests pass, Lint has 0 errors, and `app/build/outputs/apk/debug/app-debug.apk` exists.

- [ ] **Step 2: Perform API 36 device acceptance**

Verify portrait 390×844, landscape, 200% font scale, keyboard visible, 2 MiB rejection, invalid JSON, JWT warning, regex captures, rotation restoration, repeated-current-entry expansion, expanded destination switch, rapid taps and Back behavior.

- [ ] **Step 3: Capture and compare the real implementation**

Save `markdown/assets/text-processing-implementation.png`. Compare it in the same visual review against `markdown/visual-design.md` and the existing sidebar screenshot; correct broken padding, clipping, typography, contrast, insets or animation discontinuity before continuing.

- [ ] **Step 4: Update documentation**

Add the screenshot to `markdown/README.md`; record exact test counts, device, viewport, animation checks, warnings and `final result: passed` in `markdown/design-qa.md`; change current focus to the next approved tool only after this feature passes.

- [ ] **Step 5: Re-run affected checks after visual fixes**

Run the full quality gate from Step 1 again.

Expected: fresh `BUILD SUCCESSFUL` on the final source state.

- [ ] **Step 6: Commit**

```powershell
git add app markdown gradle
git commit -m "test: verify extended text processing release"
```

## 最终检查

- [ ] 25 个稳定操作 ID 均有实现和测试。
- [ ] Base64、URL、Hex、HTML、Unicode、四种哈希、JSON、JWT、时间戳、大小写、去重、排序和正则全部离线运行。
- [ ] JWT、MD5 和 SHA-1 安全说明可见且不会产生误导性结论。
- [ ] 2 MiB 输入限制、任务取消和最新结果优先有确定性测试。
- [ ] 文本工具只在统一注册表注册一次。
- [ ] 当前入口重复点击、展开态切换入口、快速点击和返回键状态一致。
- [ ] 220 ms 侧栏和 180 ms 遮罩动画通过可控时钟测试。
- [ ] 完整质量门禁、API 36 视觉验收、文档和截图一致。
