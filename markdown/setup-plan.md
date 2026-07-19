# 安卓项目基础环境与可运行骨架实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 建立一个可构建、可测试、可扩展的安卓本地优先工具箱基础工程，并交付可运行的首页骨架与模式状态。

**Architecture:** 使用单 Activity、Jetpack Compose 和按功能分包的单模块结构。业务状态通过接口与实现分离，首阶段只实现本地模式状态，不提前引入数据库、网络、AI 或同步依赖。

**Tech Stack:** Kotlin 2.3.21、Jetpack Compose、Material 3、AGP 9.1、Gradle 9.3.1、JDK 17、JUnit 4。

## Global Constraints

- 应用 ID：`com.mine.toolbox`。
- 根项目名：`MineToolbox`。
- `minSdk = 26`、`targetSdk = 36`、`compileSdk = 36`。
- Compose BOM：`2025.12.00`。
- 所有依赖版本集中在 `gradle/libs.versions.toml`。
- 使用 AGP 9.1 内置 Kotlin，不应用 `org.jetbrains.kotlin.android` 插件。
- 首阶段只创建 `app` 模块，不加入数据库、AI、同步和文件传输实现。
- 不提交密钥、令牌、签名文件、`local.properties` 或真实服务器地址。
- 每个任务必须通过对应测试与 `lintDebug` 后提交。

---

## 预期文件结构

```text
MineToolbox/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/mine/toolbox/
│       │   │   ├── MainActivity.kt
│       │   │   ├── ToolboxApplication.kt
│       │   │   ├── core/model/RunMode.kt
│       │   │   ├── core/mode/ModeRepository.kt
│       │   │   ├── core/mode/InMemoryModeRepository.kt
│       │   │   ├── feature/home/HomeScreen.kt
│       │   │   ├── feature/home/HomeUiState.kt
│       │   │   ├── feature/home/HomeViewModel.kt
│       │   │   └── ui/theme/ToolboxTheme.kt
│       │   └── res/values/strings.xml
│       ├── test/java/com/mine/toolbox/
│       │   ├── core/mode/InMemoryModeRepositoryTest.kt
│       │   └── feature/home/HomeViewModelTest.kt
│       └── androidTest/java/com/mine/toolbox/feature/home/HomeScreenTest.kt
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/libs.versions.toml
├── gradle/wrapper/gradle-wrapper.properties
├── gradlew
├── gradlew.bat
└── .gitignore
```

## Task 1：建立可构建的 Compose 应用

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/libs.versions.toml`
- Create: `gradle/wrapper/gradle-wrapper.properties`
- Create: `gradlew`
- Create: `gradlew.bat`
- Create: `.gitignore`
- Create: `app/build.gradle.kts`
- Create: `app/proguard-rules.pro`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/mine/toolbox/ToolboxApplication.kt`
- Create: `app/src/main/java/com/mine/toolbox/MainActivity.kt`
- Create: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: JDK 17、Android SDK 36、Gradle 9.3.1。
- Produces: 可安装的 `app-debug.apk` 与 `ToolboxApplication` 进程入口。

- [ ] **Step 1: 创建版本目录和根构建配置**

`gradle/libs.versions.toml` 的核心内容：

```toml
[versions]
agp = "9.1.0"
kotlin = "2.3.21"
compose-bom = "2025.12.00"
activity-compose = "1.13.0"
lifecycle = "2.10.0"
junit = "4.13.2"
androidx-junit = "1.3.0"
espresso = "3.7.0"

[libraries]
compose-bom = { module = "androidx.compose:compose-bom", version.ref = "compose-bom" }
compose-material3 = { module = "androidx.compose.material3:material3" }
compose-ui-tooling-preview = { module = "androidx.compose.ui:ui-tooling-preview" }
compose-ui-tooling = { module = "androidx.compose.ui:ui-tooling" }
compose-ui-test-junit4 = { module = "androidx.compose.ui:ui-test-junit4" }
compose-ui-test-manifest = { module = "androidx.compose.ui:ui-test-manifest" }
activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activity-compose" }
lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
junit = { module = "junit:junit", version.ref = "junit" }
androidx-junit = { module = "androidx.test.ext:junit", version.ref = "androidx-junit" }
espresso-core = { module = "androidx.test.espresso:espresso-core", version.ref = "espresso" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

根 `build.gradle.kts` 只声明 Android Application 与 Compose Compiler 两个插件并使用 `apply false`；`settings.gradle.kts` 将项目命名为 `MineToolbox`，声明 `google()`、`mavenCentral()` 和 `gradlePluginPortal()`，并包含 `:app`。

- [ ] **Step 2: 创建应用模块**

`app/build.gradle.kts` 必须设置：

```kotlin
android {
    namespace = "com.mine.toolbox"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mine.toolbox"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
```

依赖必须通过版本目录引入 Compose BOM、Material 3、Activity Compose、ViewModel Compose、预览、JUnit 与 Compose UI 测试。

- [ ] **Step 3: 创建最小应用入口**

`ToolboxApplication` 继承 `Application`。`MainActivity` 继承 `ComponentActivity`，在 `onCreate` 中使用 `setContent { Text(stringResource(R.string.app_name)) }`。清单注册 Application、Activity 和启动 Intent；`strings.xml` 将应用名定义为“Mine Toolbox”。

- [ ] **Step 4: 验证构建**

Run:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest lintDebug
```

Expected: `BUILD SUCCESSFUL`，生成 `app/build/outputs/apk/debug/app-debug.apk`。

- [ ] **Step 5: 提交**

```powershell
git add .gitignore settings.gradle.kts build.gradle.kts gradle.properties gradle app
git commit -m "build: bootstrap Android Compose application"
```

## Task 2：定义运行模式领域边界

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/core/model/RunMode.kt`
- Create: `app/src/main/java/com/mine/toolbox/core/mode/ModeRepository.kt`
- Create: `app/src/main/java/com/mine/toolbox/core/mode/InMemoryModeRepository.kt`
- Create: `app/src/test/java/com/mine/toolbox/core/mode/InMemoryModeRepositoryTest.kt`

**Interfaces:**
- Consumes: Kotlin Coroutines `StateFlow`，通过 Kotlin 标准协程依赖提供。
- Produces: `enum class RunMode`、`ModeRepository.mode: StateFlow<RunMode>`、`suspend fun setMode(mode: RunMode)`。

- [ ] **Step 1: 编写失败的仓库测试**

```kotlin
class InMemoryModeRepositoryTest {
    @Test fun defaultsToLocalAndCanSwitchToCloud() = runTest {
        val repository = InMemoryModeRepository()
        assertEquals(RunMode.LOCAL, repository.mode.value)
        repository.setMode(RunMode.CLOUD)
        assertEquals(RunMode.CLOUD, repository.mode.value)
    }
}
```

在版本目录加入 `kotlinx-coroutines-core` 与 `kotlinx-coroutines-test` 1.10.2，并分别用于主代码和单元测试：

```toml
[versions]
coroutines = "1.10.2"

[libraries]
coroutines-core = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-core", version.ref = "coroutines" }
coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
```

- [ ] **Step 2: 运行测试并确认失败**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*.InMemoryModeRepositoryTest"
```

Expected: FAIL，原因是 `RunMode` 或 `InMemoryModeRepository` 尚不存在。

- [ ] **Step 3: 实现最小领域接口**

```kotlin
enum class RunMode { LOCAL, CLOUD }

interface ModeRepository {
    val mode: StateFlow<RunMode>
    suspend fun setMode(mode: RunMode)
}

class InMemoryModeRepository : ModeRepository {
    private val mutableMode = MutableStateFlow(RunMode.LOCAL)
    override val mode: StateFlow<RunMode> = mutableMode.asStateFlow()
    override suspend fun setMode(mode: RunMode) { mutableMode.value = mode }
}
```

- [ ] **Step 4: 验证测试和静态检查**

```powershell
.\gradlew.bat :app:testDebugUnitTest lintDebug
```

Expected: `BUILD SUCCESSFUL`，测试 1 项通过。

- [ ] **Step 5: 提交**

```powershell
git add gradle/libs.versions.toml app
git commit -m "feat: define local and cloud run modes"
```

## Task 3：建立首页状态与工具注册骨架

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/home/HomeUiState.kt`
- Create: `app/src/main/java/com/mine/toolbox/feature/home/HomeViewModel.kt`
- Create: `app/src/test/java/com/mine/toolbox/feature/home/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: `ModeRepository.mode`。
- Produces: `ToolEntry(id: String, title: String)`、`HomeUiState(mode: RunMode, tools: List<ToolEntry>)`、`HomeViewModel.uiState: StateFlow<HomeUiState>`。

- [ ] **Step 1: 编写失败的 ViewModel 测试**

```kotlin
class HomeViewModelTest {
    @Test fun exposesLocalModeAndFirstReleaseTools() = runTest {
        val viewModel = HomeViewModel(InMemoryModeRepository(), backgroundScope)
        assertEquals(RunMode.LOCAL, viewModel.uiState.value.mode)
        assertEquals(
            listOf("text", "transfer", "http", "qr", "memo"),
            viewModel.uiState.value.tools.map(ToolEntry::id),
        )
    }
}
```

- [ ] **Step 2: 运行测试并确认失败**

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*.HomeViewModelTest"
```

Expected: FAIL，原因是首页类型尚不存在。

- [ ] **Step 3: 实现首页状态**

创建不可变数据类，并在 `HomeViewModel` 中将 `ModeRepository.mode` 映射为 `StateFlow<HomeUiState>`：

```kotlin
data class ToolEntry(val id: String, val title: String)

data class HomeUiState(
    val mode: RunMode = RunMode.LOCAL,
    val tools: List<ToolEntry> = emptyList(),
)

class HomeViewModel(
    repository: ModeRepository,
    scope: CoroutineScope,
) {
    private val tools = listOf(
        ToolEntry("text", "文本处理"),
        ToolEntry("transfer", "文件快传"),
        ToolEntry("http", "HTTP 测试"),
        ToolEntry("qr", "二维码"),
        ToolEntry("memo", "AI 备忘录"),
    )

    val uiState: StateFlow<HomeUiState> = repository.mode
        .map { HomeUiState(mode = it, tools = tools) }
        .stateIn(scope, SharingStarted.Eagerly, HomeUiState(tools = tools))
}
```

- [ ] **Step 4: 验证测试和静态检查**

```powershell
.\gradlew.bat :app:testDebugUnitTest lintDebug
```

Expected: `BUILD SUCCESSFUL`，运行模式与首页测试全部通过。

- [ ] **Step 5: 提交**

```powershell
git add app
git commit -m "feat: add toolbox home state"
```

## Task 4：首页可运行界面与冒烟测试

**Files:**
- Create: `app/src/main/java/com/mine/toolbox/feature/home/HomeScreen.kt`
- Create: `app/src/main/java/com/mine/toolbox/ui/theme/ToolboxTheme.kt`
- Modify: `app/src/main/java/com/mine/toolbox/MainActivity.kt`
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/res/values/strings.xml`
- Create: `app/src/androidTest/java/com/mine/toolbox/feature/home/HomeScreenTest.kt`

**Interfaces:**
- Consumes: `HomeUiState` 与 `ToolEntry`。
- Produces: `HomeScreen(state: HomeUiState, memoText: String, onMemoTextChange: (String) -> Unit, onMemoSubmit: () -> Unit, onToolClick: (String) -> Unit, onSettingsClick: () -> Unit)`。

- [ ] **Step 1: 编写失败的 Compose 测试**

```kotlin
@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun showsLocalModeAndEveryTool() {
        composeRule.setContent {
            HomeScreen(
                state = HomeUiState(
                    mode = RunMode.LOCAL,
                    tools = listOf(ToolEntry("text", "文本处理"), ToolEntry("memo", "AI 备忘录")),
                ),
                memoText = "",
                onMemoTextChange = {},
                onMemoSubmit = {},
                onToolClick = {},
                onSettingsClick = {},
            )
        }
        composeRule.onNodeWithText("本地模式").assertIsDisplayed()
        composeRule.onNodeWithText("文本处理").assertIsDisplayed()
        composeRule.onNodeWithText("AI 备忘录").assertIsDisplayed()
    }
}
```

- [ ] **Step 2: 运行测试并确认失败**

```powershell
.\gradlew.bat :app:compileDebugAndroidTestKotlin
```

Expected: FAIL，原因是 `HomeScreen` 尚不存在。

- [ ] **Step 3: 实现最小首页**

严格按 `markdown/visual-design.md` 和 `markdown/assets/home-screen-dark-ai-first.png` 实现。`HomeScreen` 使用可滚动 `Scaffold`，依次展示标题“个人工具箱”、本地模式、AI 备忘录输入、安全说明和三列工具网格。使用文档指定的深色、青绿与本地状态颜色；图标来自 AndroidX Material Icons Extended，不得使用 Emoji、自绘 SVG 或文本符号。空输入禁用提交，工具与设置通过回调响应。`ToolboxTheme` 定义文档中的颜色令牌并以深色为默认视觉基准。`MainActivity` 创建内存模式仓库与首页 ViewModel，收集 `uiState`，并持有当前备忘录输入状态；本任务不调用 AI、不导航到新页面。

在版本目录和应用模块加入 `androidx.compose.material:material-icons-extended`，版本由 Compose BOM 管理。

- [ ] **Step 4: 运行完整验证**

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest lintDebug
```

Expected: `BUILD SUCCESSFUL`；本地模式、AI 输入、空输入禁用提交、五个工具入口与点击回调测试通过。

- [ ] **Step 5: 真机冒烟检查**

在 API 36 真机或模拟器安装 Debug APK，以 390 × 844 截图并与 `markdown/assets/home-screen-dark-ai-first.png` 比较；确认应用可启动、首页显示 AI 输入与五个工具入口、旋转或重建 Activity 后不崩溃。将比较结论写入 `markdown/design-qa.md`；只有 `final result: passed` 才能完成任务。

- [ ] **Step 6: 提交**

```powershell
git add app
git commit -m "feat: add runnable toolbox home shell"
```

## Task 5：建立持续验证入口

**Files:**
- Create: `.github/workflows/android.yml`
- Modify: `markdown/environment.md`
- Modify: `markdown/README.md`

**Interfaces:**
- Consumes: Gradle Wrapper、JDK 17 和现有测试任务。
- Produces: 每次推送与拉取请求执行 `testDebugUnitTest`、`lintDebug`、`assembleDebug` 的 CI。

- [ ] **Step 1: 创建 CI 工作流**

```yaml
name: Android CI
on:
  push:
  pull_request:
jobs:
  verify:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"
          cache: gradle
      - uses: gradle/actions/setup-gradle@v4
      - run: ./gradlew :app:testDebugUnitTest lintDebug :app:assembleDebug
```

- [ ] **Step 2: 本地复现 CI**

```powershell
.\gradlew.bat :app:testDebugUnitTest lintDebug :app:assembleDebug
```

Expected: `BUILD SUCCESSFUL`。

- [ ] **Step 3: 更新文档状态**

在 `markdown/README.md` 将当前重点更新为下一阶段；在 `markdown/environment.md` 记录实际安装的 Android Studio、SDK Build-Tools 和首个通过验证的设备信息。必须使用真实检测值，不记录假设值。

- [ ] **Step 4: 提交**

```powershell
git add .github markdown
git commit -m "ci: verify Android build and tests"
```

## 完成检查

- [ ] `git status --short` 无未提交文件。
- [ ] `:app:assembleDebug`、`:app:testDebugUnitTest`、`lintDebug` 全部通过。
- [ ] API 36 冒烟测试通过。
- [ ] 环境文档中的实际设备与工具版本已经补全。
- [ ] 仓库中不存在 API Key、令牌、签名文件或 `local.properties`。
