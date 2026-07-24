# mine-toolbox

mine-toolbox 是一款本地优先的个人 Android 工具箱。当前工程包含统一功能注册框架、可配置侧边栏，以及首个完整工具“文本处理”。

文本处理提供 25 项离线能力，覆盖 Base64、URL、Hex、HTML、Unicode、四种哈希、JSON、JWT、时间戳、大小写、按行去重/排序和受资源上限保护的正则测试。输入和结果不会上传、写入文件或记录到日志；JWT 只解析、不验证签名。

## 文档

- [产品文档索引](markdown/README.md)
- [文本处理设计](markdown/text-processing-design.md)
- [文本处理实施计划](markdown/text-processing-implementation-plan.md)
- [发布设计 QA](markdown/design-qa.md)
- [侧边栏与统一功能框架](markdown/sidebar-feature-framework.md)

最终发布结论、测试数量、APK 摘要和设备验收记录以
[发布设计 QA](markdown/design-qa.md) 为准。

## 实机画面

![文本处理实现](markdown/assets/text-processing-implementation.png)

![文本处理归一化比较](markdown/assets/text-processing-comparison.png)
