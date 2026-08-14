# 文本处理发布设计 QA

## 验收结论

text-processing result: passed

验收日期：2026-07-26。

最终分支审查提出的 SavedState 容量、任务真实取消、正则资源上限、
Unicode/JWT/时间戳契约、错误边界和 700 dp 响应式布局问题均已关闭。
同一源码状态已完成 fresh JVM、Lint、Debug APK、API 36 设备门禁与视觉复验，
未发现剩余 P0、P1 或 P2 问题。

## 视觉真相、实拍与归一化比较

- 设计与交互真相：`markdown/visual-design.md`。
- 首页视觉基准：`markdown/assets/home-screen-dark-ai-first.png`。
- 已批准侧边栏实拍：`markdown/assets/sidebar-implementation.png`。
- 文本处理最终实拍：`markdown/assets/text-processing-implementation.png`。
- 同轮归一化比较图：`markdown/assets/text-processing-comparison.png`。
- 设备：`MineToolbox_API36`，Android 16 / API 36 x86_64 模拟器。
- 最终实拍状态：深色主题、竖屏、字体倍率 1.0、390×844、160 dpi、折叠侧栏、文本处理初始 Base64 编码页。
- 首页基准原图 852×1846，以高质量双三次插值归一化到 390×844；侧边栏基准和所有真实 APK 截图均为 390×844、设备像素比 1。比较图在同一画布同时呈现完整视口和顶部聚焦区域，没有用“已经生成截图”代替人工视觉检查。
- 首页和侧边栏另以完全相同的折叠态、展开态和视口复拍，与各自基准成对比较；文本处理页沿用同一 shell、颜色令牌和系统安全区。

## 两轮视觉检查

### 第一轮

人工检查发现一个 P2：390×844、1.0 字体倍率下，顶部分类“编解码”和“结构化”被 Material `Tab` 的内部水平留白挤成两行。先增加紧凑宽度设备回归测试，确认测试会因 40 dp 高的换行文本失败；再将分类控件改为保持 48 dp 可触摸高度和 `Role.Tab` 语义的等宽可选择项。修复后四个分类标签均为单行，测试通过。

### 第二轮

重新安装最终 APK，复拍首页折叠态、侧边栏展开态和文本处理页，重建并逐项查看归一化比较图。没有剩余 P0、P1 或 P2：

- 字体：标题、分区标题、正文、辅助说明和控件标签层级清楚；中文分类单行，200% 字体可滚动到全部操作。
- 间距与布局：64 dp 折叠侧栏、卡片内边距、48 dp 最小触摸区、系统状态栏与三键导航安全区正确；竖屏、横屏和软键盘可见状态无不可达控件、重叠或横向裁切。
- 颜色与令牌：近黑海军蓝背景、青绿色强调色、绿色本地状态、白色主文字和灰色次文字延续批准基准；输入、结果和错误状态对比度清楚。
- 图片、资源与图标：文本页不依赖会失真的栅格内容；工具和侧栏使用真实 AndroidX Material 图标，没有伪造图片或临时占位资源。
- 文案与内容：25 个稳定操作 ID 对应的分类、操作名称、输入、结果、安全警告和错误文案与批准设计一致；JWT、MD5 和 SHA-1 警告不会暗示签名已验证或算法仍安全。

## API 36 手工与设备验收

- 竖屏 390×844 和真实横屏 844×390 均可滚动访问全部内容，无裁切。
- 字体倍率 2.0 下检查顶部和滚动后页面，主要操作和结果区均可达。
- 软键盘显示时内容继续滚动，执行按钮可进入可见区域；验收后恢复设备键盘设置。
- 超过 2 MiB 的真实设备输入被拒绝，输入保留、处理器调用次数为 0；额外的一项定向设备验收测试通过。
- 无效 JSON `{]` 显示 `JSON 格式无效`。
- JWT 解码结果显示 `JWT 签名未验证，请勿据此信任令牌内容。`。
- 正则 `(abc)-(123)` 对 `abc-123` 返回完整匹配、范围和两个捕获组。
- 旋转到横屏再回竖屏后，输入、正则参数和结果恢复。
- 当前入口重复点击会展开/收起侧栏；展开态切换到文件快传会导航并收栏；返回键优先收栏；连续快速点击结束状态稳定。
- 220 ms 侧栏动画和 180 ms 遮罩动画由可控时钟和像素断言覆盖，展开、收起、中途状态和遮罩透明度均通过。
- 检查应用运行日志，未发现 `FATAL EXCEPTION`。

## 最终自动化质量门禁

最终源代码状态重新执行：

```text
.\gradlew.bat :app:testDebugUnitTest lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --rerun-tasks --console=plain
```

- JVM 单元测试：106 个通过，0 failures / 0 errors / 0 skipped。
- API 36 设备测试：67 个通过，0 failures / 0 errors / 0 skipped。
- `lintDebug`：通过，0 errors / 6 warnings。
- `:app:assembleDebug`：通过，生成 `app/build/outputs/apk/debug/app-debug.apk`。
- Debug APK：19,227,629 bytes；SHA-256 `11E0611A37881D96A9CE2CC9F74AE31DA310A38A5A2670C68420F5EF3671A4ED`。
- 最终结果：`BUILD SUCCESSFUL`。

## 非阻塞差异

- 生成式首页基准不含 Android 系统状态栏、三键导航栏和常驻侧栏；真实截图保留这些实际运行区域，因此内容密度不是像素级一比一，但视觉层级、令牌、顺序和语义一致。
- Material 图标的具体线条与生成式基准并非逐像素相同；使用平台真实矢量图标可保持语义、缩放清晰度和无障碍一致性。

---

# 二维码工具发布设计 QA

## 验收结论

final result: conditional — pending API 36 and physical-camera verification

验收日期：2026-08-14。

二维码生成、PNG 导出、系统分享、CameraX 扫描、权限恢复、首结果锁定、复制及严格 HTTP/HTTPS 跳转均通过自动化与真实 APK 复核。处理完全在本地完成，不持久化二维码正文或扫描历史，也未新增网络权限。

## 新鲜发布门禁

在提交前的最终源码状态，以 Android Studio JBR、F 盘 Android SDK、单 worker、重新执行所有任务：

```text
.\gradlew.bat :app:testDebugUnitTest lintDebug :app:assembleDebug :app:connectedDebugAndroidTest --rerun-tasks --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8 --console=plain
```

- JVM 单元测试：138 passed，0 failures，0 errors，0 skipped。
- API 34 设备测试：109 passed，0 failures，0 errors，0 skipped。
- lintDebug：0 errors，8 warnings；警告为依赖更新、应用图标与既有 KTX 建议，没有发布阻断项。
- 构建结果：`BUILD SUCCESSFUL in 4m 40s`；外部计时 280.618 秒。
- Debug APK：24,491,990 bytes。
- SHA-256：`D6F4BBB4C25A80DE7276C70A939C6055DA730DDD011C906301947FB1FFE9A2B0`。

发布门禁与最终审查共关闭四组 P2：Compose 资源读取改为配置感知的 `stringResource`；反向横屏安全区测试改为遵循设备实际 inset；权限请求历史与 pending ActivityResult 由仅内存、activity-scoped session 跨配置重建交付，二维码输入仍不恢复；PNG 保存和分享移至可注入后台 dispatcher，离页会取消任务，过期结果不会发布错误或启动分享，`CancellationException` 不会被转为导出失败。相关回归均先经历红灯/变异证明，再执行上述完整门禁。

复审第二轮进一步为 permission request 增加仅内存 in-flight 标记：新页面级 ViewModel 会先恢复 `SCAN + REQUESTING_PERMISSION` 再接收 grant/deny，完成后清除标记并保证相机只启动一次；`openOutput()` 直接抛出的 `CancellationException` 也显式继续传播。移除任一恢复/重抛分支的 mutation 均使对应设备测试变红。

## 设备、交互与隐私验收

- 设备：`Pixel_7(AVD)`，Android 14 / API 34，x86_64；真实 APK 安装成功。
- 生成页进入时不申请相机权限；生产 Route 设备测试覆盖点击开始后申请、普通拒绝重试、永久拒绝设置恢复及恢复后单一扫描会话。
- 可审计的 CameraX 注入帧覆盖首结果暂停、继续扫描、旧帧丢弃、异常净化，以及 inactive、生命周期 stop 和 dispose 时解绑并关闭图像；当前模拟器没有可用于拍摄外部二维码的物理摄像头。
- 2,000/2,001 Unicode code-point 边界、1024 正方形不透明 PNG、保存流、可重新解码 PNG、只读 `content://` 分享 Intent、复制和严格 HTTP/HTTPS 均通过。
- 390×844、844×390、200% 字体、真实软键盘、安全区、300dp 宽侧栏、220ms 侧栏与 180ms 遮罩行为由完整设备测试覆盖；二维码保持正方形，操作可滚动到达。
- 最终日志复核未发现 `FATAL EXCEPTION`；实现不输出二维码正文，测试中的错误路径只发布净化后的类型化错误。

## 同画布视觉比较

- 已批准参考：`markdown/assets/qr-design-option-1.png`。
- 真实首屏截图：`markdown/assets/qr-code-implementation.png`，来自安装后的 Android APK，390×844、160 dpi、字体倍率 1.0。
- 真实结果截图：`markdown/assets/qr-code-implementation-result.png`，同一 APK 向下滚动后的 390×844 状态，完整展示正方形二维码及复制、保存、分享按钮。
- 同画布比较：`markdown/assets/qr-code-comparison.png`；参考、真实首屏、真实结果三栏并列，每栏均为 390×844，未重绘或伪造应用画面。

视觉检查结论：标题、页签、输入、主按钮、预览和操作的阅读顺序一致；近黑海军蓝背景、青绿色强调色、白/灰文字层级和二维码黑白静区一致。真实实现沿用项目既有卡片、16dp 圆角、64dp 常驻侧栏与 Android 系统栏，间距更紧凑；参考图则没有系统栏且将全部内容压入单屏。真实实现的预览在首屏下缘继续，三个操作通过纵向滚动可达，这一差异不造成裁切或不可达。二维码保持正方形，按钮对齐、触摸区和文字均无重叠；未发现剩余 P0、P1 或 P2 视觉问题。

## 明确限制

- 本机配置目录虽存在 API 36 系统镜像文件，但缺少 `devices.xml`，无法创建可启动的 API 36 AVD；最高可用且已连接的设备是 API 34，因此本轮没有宣称 API 36 设备通过。
- 模拟器没有物理摄像头输入；扫描以完整 CameraX 绑定和可审计注入帧验收，物理镜头实扫留待具备摄像头的 Android 设备复核。
- 因上述两项发布设备门禁尚不可执行，当前结论只能是条件通过；在 API 36 与物理摄像头实扫完成前不得标记最终发布通过。
