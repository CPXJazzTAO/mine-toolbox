# 开发环境

## 技术基线

| 项目 | 选择 | 说明 |
| --- | --- | --- |
| 客户端语言 | Kotlin 2.3.21 | 全部新代码使用 Kotlin |
| 界面框架 | Jetpack Compose + Material 3 | 单 Activity、声明式界面 |
| Android Gradle Plugin | 9.2 | 使用稳定版 9.x 工具链 |
| Gradle Wrapper | 9.4.1 | 与 AGP 9.2 的最低兼容版本一致 |
| JDK | 17 | 构建与 CI 使用同一主版本 |
| `compileSdk` | 37 | 满足当前 Compose 依赖的编译要求 |
| `targetSdk` | 36 | 首版采用 Android 16 运行行为 |
| `minSdk` | 26 | 支持 Android 8.0 及以上设备 |
| Compose BOM | 2026.06.00 | 统一 Compose 组件版本 |
| 构建脚本 | Kotlin DSL | 使用 `build.gradle.kts` 与版本目录 |

`compileSdk` 高于 `targetSdk` 是有意选择：项目可以编译当前 Compose 依赖，同时首版仍按 Android 16 行为完成适配与测试。

## 开发工具

- Android Studio Panda 3（2025.3.3 Patch 1）或更高版本。
- Android SDK Platform 37 与 Platform 36。
- Android SDK Build-Tools 36.x 最新补丁版。
- Android Emulator，并准备 API 26、API 36 两个测试镜像。
- Git 作为版本管理工具。

## 工程约定

- 应用 ID 暂定为 `com.mine.toolbox`。
- 根项目名使用 `MineToolbox`。
- 首阶段只创建 `app` 应用模块；功能稳定后再按边界拆分模块。
- 所有依赖版本集中在 `gradle/libs.versions.toml`。
- 使用 AGP 9.2 内置 Kotlin，不应用已废弃的 `org.jetbrains.kotlin.android` 插件。
- 不在仓库中提交 `local.properties`、签名文件、API Key、服务器令牌或真实服务地址。
- 本地密钥使用安卓系统安全存储；调试日志同样禁止输出敏感值。
- 源码与测试使用 UTF-8；用户界面默认中文，文案集中管理。

## 本地环境检查

在开始开发前，应确认以下结果：

```powershell
java -version
```

预期：输出 JDK 17。

```powershell
.\gradlew.bat --version
```

预期：输出 Gradle 9.4.1，JVM 为 17。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest lintDebug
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
- AGP 9.2 最低需要 Gradle 9.4.1，API 37 最低需要 Android Studio Panda 3 与 AGP 9.1.1：[AGP 兼容表](https://developer.android.com/build/releases/about-agp)
- Compose Compiler 插件与 Kotlin 版本一致，Compose BOM 当前示例为 2026.06.00：[Compose 编译器与依赖设置](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler)
- AGP 9 默认启用内置 Kotlin，不再应用 `org.jetbrains.kotlin.android`：[迁移到内置 Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)
