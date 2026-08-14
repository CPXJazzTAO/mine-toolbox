# mine-toolbox

mine-toolbox 是一款本地优先的个人 Android 工具箱。当前工程包含统一功能注册框架、可配置侧边栏，以及首个完整工具“文本处理”。

二维码工具现已接入同一功能框架：支持本地文本/链接生成、1024×1024 PNG 保存、只读系统分享、相机扫描、结果复制，以及仅对完整 HTTP/HTTPS 地址开放的安全跳转。二维码正文、扫描结果和历史不会上传或持久化；相机权限只在用户点击“开始扫描”后申请。

文本处理提供 25 项离线能力，覆盖 Base64、URL、Hex、HTML、Unicode、四种哈希、JSON、JWT、时间戳、大小写、按行去重/排序和受资源上限保护的正则测试。输入和结果不会上传、写入文件或记录到日志；JWT 只解析、不验证签名。

## 文档

- [产品文档索引](markdown/README.md)
- [文本处理设计](markdown/text-processing-design.md)
- [文本处理实施计划](markdown/text-processing-implementation-plan.md)
- [二维码产品设计](markdown/qr-code-design.md)
- [二维码实施计划](markdown/qr-code-implementation-plan.md)
- [发布设计 QA](markdown/design-qa.md)
- [侧边栏与统一功能框架](markdown/sidebar-feature-framework.md)

最终发布结论、测试数量、APK 摘要和设备验收记录以
[发布设计 QA](markdown/design-qa.md) 为准。

## 实机画面

![文本处理实现](markdown/assets/text-processing-implementation.png)

![文本处理归一化比较](markdown/assets/text-processing-comparison.png)

![二维码真实 Android 实现](markdown/assets/qr-code-implementation.png)

![二维码参考设计与实现比较](markdown/assets/qr-code-comparison.png)

下一阶段将继续按路线图完善文件快传、HTTP 请求测试和本地优先的 AI 备忘录，不在二维码首版中加入历史、收藏、相册识别或云同步。

当前二维码自动化门禁已在最高可用的 API 34 模拟器全绿；最终发布状态仍为条件通过，等待 API 36 设备与带物理摄像头的 Android 设备完成实扫复核。
