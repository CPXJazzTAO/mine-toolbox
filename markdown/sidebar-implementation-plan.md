# 侧边栏与统一功能框架实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为安卓个人工具箱实现 B3 可展开常驻侧边栏、类型化功能注册表，以及可显示、隐藏和排序的本地常用功能设置。

**Architecture:** 使用 `ToolFeature` 与 `ToolRegistry` 作为内置功能唯一真源，`FavoriteToolsRepository` 仅持久化有序功能 ID。`ToolboxViewModel` 组合注册表与配置流并管理当前功能、侧边栏和返回历史，`ToolboxShell` 统一渲染侧边栏与主内容；各功能内容不感知导航外壳。

**Tech Stack:** Kotlin 2.3.21、Jetpack Compose、Material 3、AndroidX ViewModel、SavedStateHandle、SharedPreferences、Kotlin Coroutines/Flow、JUnit 4、Compose UI Test、API 36。

## Global Constraints

- 保持单 `app` 模块、AGP 9.1.0、Gradle 9.3.1、JDK 17、`compileSdk`/`targetSdk` 36、`minSdk` 26。
- 延续 `markdown/visual-design.md` 的深色青绿色令牌、圆角和字体层级。
- 只展示应用内置功能，不启动外部 App。
- 首页和设置固定，不能隐藏或排序；至少保留一个常用功能。
- 新增功能只注册一次，不得在首页、侧边栏和设置页重复维护元数据或点击分支。
- 本轮只实现框架与占位内容，不实现文本、文件、HTTP、二维码、AI 和提醒业务。
- 所有用户可见文案放在 `strings.xml`；持久化只使用稳定功能 ID。
- 每项任务必须先观察测试失败，再实现最小代码并获得通过结果。

## 文件结构

| 路径 | 职责 |
| --- | --- |
| `core/tool/ToolFeature.kt` | 功能定义、分类和稳定 ID 契约 |
| `core/tool/ToolRegistry.kt` | 唯一功能注册中心与 ID 校验 |
| `core/tool/DefaultToolRegistry.kt` | 首版五项内置功能注册清单 |
| `core/favorites/FavoriteToolsRepository.kt` | 常用功能配置接口 |
| `core/favorites/InMemoryFavoriteToolsRepository.kt` | 单元测试与预览实现 |
| `core/favorites/SharedPreferencesFavoriteToolsRepository.kt` | 生产持久化实现 |
| `feature/shell/ToolboxUiState.kt` | 外壳纯 UI 状态 |
| `feature/shell/ToolboxViewModel.kt` | 注册表、配置、选择与返回历史编排 |
| `feature/shell/ToolboxShell.kt` | 自适应侧边栏和主内容框架 |
| `feature/settings/FavoriteToolsScreen.kt` | 显示、隐藏、拖动排序界面 |
| `feature/placeholder/PlaceholderToolScreen.kt` | 未实现工具的统一占位页 |

---

### Task 1: 建立类型化功能注册表

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/core/tool/ToolFeature.kt`
- Create: `app/src/main/java/com/mine/toolbox/core/tool/ToolRegistry.kt`
- Create: `app/src/test/java/com/mine/toolbox/core/tool/ToolRegistryTest.kt`

**Interfaces:**
- Produces: `ToolFeature(id, titleRes, iconKey, category, defaultVisible, content)`；`ToolRegistry.all`；`ToolRegistry.find(id)`。
- `content` 是功能唯一注册项的一部分，保证外壳不维护第二份 ID 到页面的映射。

- [ ] **Step 1: 写注册表失败测试**

```kotlin
class ToolRegistryTest {
    private fun feature(id: String, visible: Boolean = true) = ToolFeature(
        id = id,
        titleRes = 1,
        iconKey = ToolIconKey.TEXT,
        category = ToolCategory.GENERAL,
        defaultVisible = visible,
        content = {},
    )

    @Test fun `duplicate ids are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            ToolRegistry(listOf(feature("text"), feature("text")))
        }
    }

    @Test fun `find returns registered feature`() {
        val text = feature("text")
        assertSame(text, ToolRegistry(listOf(text)).find("text"))
        assertNull(ToolRegistry(listOf(text)).find("missing"))
    }
}
```

- [ ] **Step 2: 运行测试并确认因类型不存在而失败**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.core.tool.ToolRegistryTest"`

Expected: `FAILED`，包含 `Unresolved reference 'ToolFeature'` 或等价编译错误。

- [ ] **Step 3: 实现最小注册契约**

```kotlin
enum class ToolCategory { GENERAL, NETWORK, AI }
enum class ToolIconKey { TEXT, TRANSFER, HTTP, QR, MEMO }

data class ToolFeature(
    val id: String,
    @param:androidx.annotation.StringRes val titleRes: Int,
    val iconKey: ToolIconKey,
    val category: ToolCategory,
    val defaultVisible: Boolean,
    val content: @androidx.compose.runtime.Composable () -> Unit,
) {
    init { require(id.matches(Regex("[a-z][a-z0-9_-]*"))) }
}

class ToolRegistry(features: List<ToolFeature>) {
    val all = features.toList()
    init { require(all.map { it.id }.distinct().size == all.size) }
    fun find(id: String): ToolFeature? = all.firstOrNull { it.id == id }
}
```

- [ ] **Step 4: 运行注册表测试**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.core.tool.ToolRegistryTest"`

Expected: `BUILD SUCCESSFUL`，测试全部通过。

- [ ] **Step 5: 提交**

```powershell
git add app/src/main/java/com/mine/toolbox/core/tool app/src/test/java/com/mine/toolbox/core/tool
git commit -m "feat: add typed tool registry"
```

---

### Task 2: 实现常用功能配置合并与本地持久化

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/core/favorites/FavoriteToolsRepository.kt`
- Create: `app/src/main/java/com/mine/toolbox/core/favorites/InMemoryFavoriteToolsRepository.kt`
- Create: `app/src/main/java/com/mine/toolbox/core/favorites/SharedPreferencesFavoriteToolsRepository.kt`
- Create: `app/src/test/java/com/mine/toolbox/core/favorites/FavoriteToolOrderTest.kt`
- Create: `app/src/androidTest/java/com/mine/toolbox/core/favorites/SharedPreferencesFavoriteToolsRepositoryTest.kt`

**Interfaces:**
- Consumes: `ToolRegistry.all`、`ToolFeature.defaultVisible`。
- Produces: `FavoriteToolsRepository.visibleIds: StateFlow<List<String>>`、`setVisible(id, visible)`、`move(fromIndex, toIndex)`；纯函数 `resolveVisibleIds(savedIds, registry)`。

- [ ] **Step 1: 写配置合并失败测试**

```kotlin
@Test fun `invalid ids are removed and new defaults append`() {
    val registryIds = listOf("text", "http", "qr")
    val defaults = setOf("text", "http", "qr")
    assertEquals(
        listOf("http", "text", "qr"),
        resolveVisibleIds(listOf("missing", "http", "text"), registryIds, defaults),
    )
}

@Test fun `at least one favorite remains`() = runTest {
    val repository = InMemoryFavoriteToolsRepository(listOf("text"))
    repository.setVisible("text", false)
    assertEquals(listOf("text"), repository.visibleIds.value)
}
```

- [ ] **Step 2: 运行测试并确认失败**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.core.favorites.*"`

Expected: `FAILED`，缺少仓库与合并函数。

- [ ] **Step 3: 实现纯合并规则和内存仓库**

```kotlin
fun resolveVisibleIds(
    savedIds: List<String>,
    registryIds: List<String>,
    defaultVisibleIds: Set<String>,
): List<String> {
    val validSaved = savedIds.distinct().filter { it in registryIds }
    val newDefaults = registryIds.filter { it in defaultVisibleIds && it !in validSaved }
    return (validSaved + newDefaults).ifEmpty { registryIds.take(1) }
}

interface FavoriteToolsRepository {
    val visibleIds: StateFlow<List<String>>
    suspend fun setVisible(id: String, visible: Boolean)
    suspend fun move(fromIndex: Int, toIndex: Int)
}
```

`InMemoryFavoriteToolsRepository` 使用 `MutableStateFlow`，隐藏最后一项时保持原值；`move` 对越界索引不修改状态。

- [ ] **Step 4: 实现 SharedPreferences 适配器及设备测试**

使用名称 `favorite_tools` 的私有首选项和键 `visible_ids_v1`，以 JSON 字符串数组保存有序 ID。设备测试写入 `listOf("qr", "text")`，重新创建仓库后断言顺序仍为 `qr,text`；测试结束清空该首选项。

- [ ] **Step 5: 运行单元与设备测试**

Run: `./gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest`

Expected: `BUILD SUCCESSFUL`；配置合并、至少保留一项及重建恢复通过。

- [ ] **Step 6: 提交**

```powershell
git add app/src/main/java/com/mine/toolbox/core/favorites app/src/test/java/com/mine/toolbox/core/favorites app/src/androidTest/java/com/mine/toolbox/core/favorites
git commit -m "feat: persist favorite tool order"
```

---

### Task 3: 建立外壳状态与返回历史

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/shell/ToolboxDestination.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/shell/ToolboxUiState.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/shell/ToolboxViewModel.kt`
- Create: `app/src/test/java/com/mine/toolbox/feature/shell/ToolboxViewModelTest.kt`

**Interfaces:**
- Consumes: `ToolRegistry`、`FavoriteToolsRepository.visibleIds`、`SavedStateHandle`。
- Produces: `uiState: StateFlow<ToolboxUiState>`、`select(destination)`、`toggleRail()`、`setToolVisible(id, visible)`、`moveTool(from, to)`、`handleBack(): Boolean`。

- [ ] **Step 1: 写状态转移失败测试**

```kotlin
@Test fun `hiding selected tool returns home`() = runTest {
    val favorites = InMemoryFavoriteToolsRepository(listOf("text", "qr"))
    val vm = toolboxViewModel(favorites, backgroundScope)
    vm.select(ToolboxDestination.Tool("qr"))
    vm.setToolVisible("qr", false)
    advanceUntilIdle()
    assertEquals(ToolboxDestination.Home, vm.uiState.value.destination)
}

@Test fun `back collapses rail before navigating`() {
    val vm = toolboxViewModel()
    vm.select(ToolboxDestination.Tool("text"))
    vm.toggleRail()
    assertTrue(vm.handleBack())
    assertFalse(vm.uiState.value.railExpanded)
    assertEquals(ToolboxDestination.Tool("text"), vm.uiState.value.destination)
}
```

- [ ] **Step 2: 运行测试并确认失败**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.shell.ToolboxViewModelTest"`

Expected: `FAILED`，缺少外壳类型。

- [ ] **Step 3: 实现状态模型**

```kotlin
sealed interface ToolboxDestination {
    data object Home : ToolboxDestination
    data object Settings : ToolboxDestination
    data class Tool(val id: String) : ToolboxDestination
}

data class ToolboxUiState(
    val destination: ToolboxDestination = ToolboxDestination.Home,
    val railExpanded: Boolean = false,
    val visibleTools: List<ToolFeature> = emptyList(),
)
```

`ToolboxViewModel` 将目的地和展开状态写入 `SavedStateHandle`；选择新目的地前把旧目的地压入内存历史。`handleBack()` 顺序固定为：收起侧栏、弹出历史、返回首页、返回 `false` 交给系统。

- [ ] **Step 4: 运行外壳测试**

Run: `./gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.shell.ToolboxViewModelTest"`

Expected: `BUILD SUCCESSFUL`；隐藏、选择、返回与保存状态测试通过。

- [ ] **Step 5: 提交**

```powershell
git add app/src/main/java/com/mine/toolbox/feature/shell app/src/test/java/com/mine/toolbox/feature/shell
git commit -m "feat: add toolbox shell state"
```

---

### Task 4: 实现 B3 自适应侧边栏与注册内容入口

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/core/tool/DefaultToolRegistry.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/shell/ToolboxShell.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/placeholder/PlaceholderToolScreen.kt`
- Modify: `app/src/main/java/com/mine/toolbox/feature/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/mine/toolbox/feature/home/HomeUiState.kt`
- Modify: `app/src/main/java/com/mine/toolbox/feature/home/HomeViewModel.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Create: `app/src/androidTest/java/com/mine/toolbox/feature/shell/ToolboxShellTest.kt`

**Interfaces:**
- Consumes: `ToolboxUiState` 与单一 `onAction(ToolboxAction)` 回调。
- Produces: `ToolboxShell`；`DefaultToolRegistry.create()`；注册项自带的 `ToolFeature.content`。

- [ ] **Step 1: 写侧边栏失败设备测试**

```kotlin
@Test fun rail_selects_tool_and_keeps_navigation_visible() {
    composeRule.setContent { testShell() }
    composeRule.onNodeWithContentDescription("展开侧边栏").performClick()
    composeRule.onNodeWithText("文本处理").performClick()
    composeRule.onNodeWithText("文本处理功能即将开放").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("收起侧边栏").assertIsDisplayed()
}
```

- [ ] **Step 2: 运行测试并确认失败**

Run: `./gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.shell.ToolboxShellTest`

Expected: `FAILED`，缺少 `ToolboxShell` 或目标语义节点。

- [ ] **Step 3: 注册首版五项功能**

`DefaultToolRegistry` 使用稳定 ID：`text`、`transfer`、`http`、`qr`、`memo`。名称全部引用 `strings.xml`，默认全部显示；每个注册项的 `content` 调用统一 `PlaceholderToolScreen`。删除 `HomeViewModel` 中的硬编码 `ToolEntry` 列表，首页工具网格改为接收注册表解析后的 `ToolFeature`。

- [ ] **Step 4: 实现自适应 `ToolboxShell`**

使用 `BoxWithConstraints`：宽度小于 `600.dp` 时折叠宽度 `64.dp`，展开层覆盖主内容并带遮罩；宽度至少 `600.dp` 时展开宽度 `240.dp`，与主内容 `Row` 并列。首页固定顶部，设置固定底部，中间可见工具使用 `LazyColumn`。入口最小高度 `48.dp`，折叠图标提供中文 `contentDescription`。

- [ ] **Step 5: 通过注册项渲染内容**

```kotlin
val selectedFeature = state.destination
    .let { it as? ToolboxDestination.Tool }
    ?.let { registry.find(it.id) }

if (selectedFeature == null) {
    HomeScreen(/* existing state and callbacks */)
} else {
    selectedFeature.content()
}
```

外壳只从注册表解析一次；侧边栏和设置不得编写 ID 到页面的 `when`。后续功能实现只替换对应注册项的 `content`，其余层不修改。

- [ ] **Step 6: 运行设备测试与现有测试**

Run: `./gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest`

Expected: `BUILD SUCCESSFUL`；原首页测试及新外壳测试全部通过。

- [ ] **Step 7: 提交**

```powershell
git add app/src/main/java/com/mine/toolbox/core/tool app/src/main/java/com/mine/toolbox/feature app/src/main/res/values/strings.xml app/src/androidTest/java/com/mine/toolbox/feature/shell
git commit -m "feat: add adaptive toolbox sidebar"
```

---

### Task 5: 实现常用功能管理和长按拖动排序

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/settings/FavoriteToolsScreen.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/settings/ReorderableToolRow.kt`
- Create: `app/src/androidTest/java/com/mine/toolbox/feature/settings/FavoriteToolsScreenTest.kt`

**Interfaces:**
- Consumes: 注册表全量功能、`visibleIds`、`onVisibilityChange(id, visible)`、`onMove(from, to)`。
- Produces: 设置页常用功能管理 UI；长按拖动和无障碍上移/下移动作。

- [ ] **Step 1: 写设置失败设备测试**

```kotlin
@Test fun hiding_currently_visible_tool_updates_callback() {
    var changed: Pair<String, Boolean>? = null
    composeRule.setContent {
        FavoriteToolsScreen(
            tools = testTools,
            visibleIds = listOf("text", "qr"),
            onVisibilityChange = { id, visible -> changed = id to visible },
            onMove = { _, _ -> },
        )
    }
    composeRule.onNodeWithText("二维码").performClick()
    composeRule.onNodeWithText("在侧边栏显示二维码").performClick()
    assertEquals("qr" to false, changed)
}
```

- [ ] **Step 2: 运行测试并确认失败**

Run: `./gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.feature.settings.FavoriteToolsScreenTest`

Expected: `FAILED`，缺少设置页面。

- [ ] **Step 3: 实现显示与隐藏列表**

每行显示统一图标、完整名称、显示开关和拖动手柄。只剩一个可见功能时禁用其关闭操作并显示说明。点击行本身不切换工具，避免误操作；仅开关改变可见状态。

- [ ] **Step 4: 实现长按拖动和无障碍排序**

`ReorderableToolRow` 使用 `pointerInput` + `detectDragGesturesAfterLongPress` 累计垂直位移；跨过一半行高时调用一次 `onMove(currentIndex, targetIndex)` 并重置累计量。语义中同时提供“上移”和“下移”自定义操作，使无法拖动的用户也能完成排序。

- [ ] **Step 5: 增加排序、最少一项和无障碍测试**

测试 `onMove(1, 0)` 后显示顺序更新；最后一项开关禁用；拖动手柄存在“上移/下移”语义。不得仅依赖截图验收。

- [ ] **Step 6: 运行设置与完整设备测试**

Run: `./gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest`

Expected: `BUILD SUCCESSFUL`；新增和既有测试全部通过。

- [ ] **Step 7: 提交**

```powershell
git add app/src/main/java/com/mine/toolbox/feature/settings app/src/androidTest/java/com/mine/toolbox/feature/settings
git commit -m "feat: manage favorite sidebar tools"
```

---

### Task 6: 集成 Activity、返回键、持久化与视觉验收

**Files:**
- Modify: `app/src/main/java/com/mine/toolbox/MainActivity.kt`
- Modify: `app/src/main/java/com/mine/toolbox/ToolboxApplication.kt`
- Modify: `app/src/androidTest/java/com/mine/toolbox/MainActivityThemeTest.kt`
- Create: `app/src/androidTest/java/com/mine/toolbox/ToolboxNavigationTest.kt`
- Modify: `markdown/design-qa.md`
- Modify: `markdown/README.md`
- Create: `markdown/assets/sidebar-implementation.png`

**Interfaces:**
- Consumes: Tasks 1–5 的注册表、仓库、ViewModel、Shell 和设置页。
- Produces: 可安装、可恢复、可验证的完整侧边栏框架。

- [ ] **Step 1: 写端到端导航失败测试**

测试流程：启动 Activity；展开侧边栏；进入二维码；打开设置；隐藏二维码；确认返回首页且二维码入口消失；重新创建 Activity；确认配置保持；按返回键时先收起展开栏。

- [ ] **Step 2: 运行端到端测试并确认失败**

Run: `./gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.ToolboxNavigationTest`

Expected: `FAILED`，Activity 尚未接入完整外壳与持久化仓库。

- [ ] **Step 3: 集成生产依赖**

`ToolboxApplication` 创建 `DefaultToolRegistry` 与 `SharedPreferencesFavoriteToolsRepository`。`MainActivity` 使用 AndroidX `viewModels` 或 Compose `viewModel(factory=...)` 获取 `ToolboxViewModel`，通过 `BackHandler(enabled = viewModel.canHandleBack)` 调用 `handleBack()`，并以单一 `ToolboxShell` 替换直接渲染 `HomeScreen` 的结构。

- [ ] **Step 4: 验证恢复和返回键**

Run: `./gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.mine.toolbox.ToolboxNavigationTest`

Expected: `BUILD SUCCESSFUL`；完整流程通过。

- [ ] **Step 5: 运行完整质量门禁**

Run: `./gradlew.bat :app:testDebugUnitTest lintDebug :app:assembleDebug :app:connectedDebugAndroidTest`

Expected: `BUILD SUCCESSFUL`，单元与设备测试 0 失败，Lint 0 错误，生成 `app/build/outputs/apk/debug/app-debug.apk`。

- [ ] **Step 6: API 36 视觉与设备验收**

在 `MineToolbox_API36` 上使用 390×844 竖屏和横屏验证：折叠宽度、展开覆盖、当前项高亮、设置排序、大字体、旋转恢复和返回键。保存真实截图为 `markdown/assets/sidebar-implementation.png`，在同一次视觉比较中对照 `markdown/visual-design.md` 的颜色和组件规则。

- [ ] **Step 7: 更新文档**

在 `markdown/design-qa.md` 记录测试数量、设备、视口、可见差异、修复记录和 `final result: passed`；在 `markdown/README.md` 索引新截图并把当前重点更新为首个真实工具功能。

- [ ] **Step 8: 提交并推送**

```powershell
git add app markdown
git commit -m "feat: integrate configurable toolbox sidebar"
git push origin main
```

---

## 最终检查

- [ ] `ToolRegistry` 是功能元数据唯一真源。
- [ ] 首页、侧边栏和设置没有重复的功能名称、图标或点击分支。
- [ ] B3 折叠/展开、自适应布局和返回键符合规格。
- [ ] 显示、隐藏、排序与重启恢复通过真实设备测试。
- [ ] 无效 ID、新默认功能、损坏配置和至少一项规则有测试覆盖。
- [ ] 无障碍名称、48dp 触摸区域和无障碍排序操作通过检查。
- [ ] 完整 Gradle 质量门禁和 API 36 视觉验收通过。
- [ ] `/markdown` 文档、截图和真实实现一致。
