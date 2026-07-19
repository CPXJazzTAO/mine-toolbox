# 开发环境

## 技术基线

| 项目 | 选择 | 说明 |
| --- | --- | --- |
| 客户端语言 | Kotlin 2.3.21 | 全部新代码使用 Kotlin |
| 界面框架 | Jetpack Compose + Material 3 | 单 Activity、声明式界面 |
| Android Gradle Plugin | 9.1 | 使用稳定版 9.x 工具链 |
| Gradle Wrapper | 9.3.1 | 与 AGP 9.1 的最低兼容版本一致 |
| CI JDK | Temurin 17 | GitHub Actions 的可复现构建基线 |
| 本机构建 JDK | JetBrains Runtime 21 | 使用 Android Studio 随附运行时完成本机验证 |
| `compileSdk` | 36 | 使用本机已安装的 Android 16 SDK |
| `targetSdk` | 36 | 首版采用 Android 16 运行行为 |
| `minSdk` | 26 | 支持 Android 8.0 及以上设备 |
| Compose BOM | 2025.12.00 | 使用兼容 Android 16 编译基线的稳定版 |
| 构建脚本 | Kotlin DSL | 使用 `build.gradle.kts` 与版本目录 |

`compileSdk` 与 `targetSdk` 均固定为 Android 16，避免首版依赖预览 SDK。

## 开发工具

- Android Studio Panda 3（2025.3.3 Patch 1）或更高版本；本机随附 JetBrains Runtime 21。
- Android SDK Platform 36。
- Android SDK Build-Tools 36.x 最新补丁版。
- Android Emulator，并准备 API 26、API 36 两个测试镜像。
- Git 作为版本管理工具。

## 当前机器实际环境

- Android Studio：`F:\Android\Android Studio`（Panda 3 / 2025.3.3 Patch 1）。
- Android SDK：`F:\Android\Sdk`。
- Android Studio Runtime：`F:\Android\Android Studio\jbr`（JetBrains Runtime 21.0.10）。
- Android Emulator：36.6.11。
- Platform-Tools：37.0.0。
- Android SDK Platform：36。
- Android Build-Tools：36.0.0。
- API 36 系统镜像：`system-images;android-36;default;x86_64`。
- 验证 AVD：`MineToolbox_API36`，数据目录 `F:\Android\avd`。
- AVD 运行参数：无快照、无音频、无启动动画、SwiftShader、2 GB 内存、端口 5556。
- 验证结果：2026-07-19 已在该 API 36 AVD 完成启动、首页视觉、旋转/重建及自动化冒烟验证；详情见 `design-qa.md`。

F 盘最初因空间不足无法创建模拟器用户分区；释放空间后完成创建与验证。API 36 模拟器需要额外约 7.4 GB 可用空间，建议长期保留至少 8 GB 空闲。

## 工程约定

- 应用 ID 暂定为 `com.mine.toolbox`。
- 根项目名使用 `MineToolbox`。
- 首阶段只创建 `app` 应用模块；功能稳定后再按边界拆分模块。
- 所有依赖版本集中在 `gradle/libs.versions.toml`。
- 使用 AGP 9.1 内置 Kotlin，不应用已废弃的 `org.jetbrains.kotlin.android` 插件。
- 不在仓库中提交 `local.properties`、签名文件、API Key、服务器令牌或真实服务地址。
- 本地密钥使用安卓系统安全存储；调试日志同样禁止输出敏感值。
- 源码与测试使用 UTF-8；用户界面默认中文，文案集中管理。

## 本地环境检查

GitHub Actions 固定使用 Temurin 17。本机使用 Android Studio 随附的 JBR 21；执行命令前临时设置以下环境变量，不创建或提交 `local.properties`：

```powershell
$env:JAVA_HOME = 'F:\Android\Android Studio\jbr'
$env:ANDROID_HOME = 'F:\Android\Sdk'
$env:ANDROID_SDK_ROOT = 'F:\Android\Sdk'
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:Path"
```

然后确认以下结果：

```powershell
java -version
```

预期：本机输出 JetBrains Runtime 21；CI 输出 Temurin 17。

```powershell
.\gradlew.bat --version
```

预期：输出 Gradle 9.3.1；本机 JVM 为 21。

```powershell
.\gradlew.bat :app:testDebugUnitTest lintDebug :app:assembleDebug
```

预期：构建、单元测试和静态检查全部成功。

## 模拟器与真机矩阵

| 环境 | 用途 |
| --- | --- |
| API 26 模拟器 | 验证最低支持版本 |
| API 36 模拟器 | 验证目标系统行为与权限流程 |
| 一台安卓真机 | 验证通知、震动、相机、局域网与后台行为 |

强提醒、设备重启恢复和局域网文件快传不能只依赖模拟器验收，必须在真机验证。

## 依赖升级规则

1. 依赖升级通过版本目录单点修改。
2. Kotlin 与 Compose Compiler 插件保持相同版本。
3. 升级 AGP 时同时核对 Gradle 与 JDK 兼容矩阵。
4. 升级 `targetSdk` 前单独检查通知、精确提醒、后台任务、文件与相机权限的行为变化。
5. 每次升级后执行构建、单元测试、静态检查和 API 26/API 36 冒烟测试。

## 官方依据

- Android 16 使用 `compileSdk`/`targetSdk` 36：[Android 16 SDK 设置](https://developer.android.com/about/versions/16/setup-sdk)
- AGP 9.1 最低需要 Gradle 9.3.1：[AGP 兼容表](https://developer.android.com/build/releases/about-agp)
- Compose 2025 年 12 月稳定版使用 BOM 2025.12.00：[Compose 2025 年 12 月发布说明](https://developer.android.com/blog/posts/whats-new-in-the-jetpack-compose-december-release)
- AGP 9 默认启用内置 Kotlin，不再应用 `org.jetbrains.kotlin.android`：[迁移到内置 Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)
