# 一人星球 SoloPilot

[线上项目页](https://solopilot.qirin.love/) · [组员答辩导读](docs/答辩导读.md) · [v1.0.0 发布页](https://github.com/LiuAndIce/solopilot-kotlin-coursework/releases/tag/v1.0.0)

SoloPilot 是基于 Kotlin 的 AI 个人助理与一人公司创业助手 Android 应用。域名用于托管项目介绍和 APK 下载，应用主体在 Android 设备本地运行。

## 项目能力

- 本地工作室账户隔离：注册、登录、资料和目标保存于应用私有目录。
- 经营助理：本地规则回复；可选配置 HTTPS Chat Completions 兼容接口，默认不联网。
- 资料库、任务和经营日报：关键词检索会话相关资料，生成任务和文稿草稿。
- 客户声训：系统朗读、语音输入、本地录音回放和首音观察；可选 Azure Speech 逐词/音素评测。
- 隐私边界：仓库不包含真实 API Key；录音只有在主动评测时才上传给 Azure。

## 编译与运行

1. 使用 Android Studio 导入 `android` 目录，或在 Windows 中运行 `android\gradlew.bat assembleDebug`。
2. 安装 `android\app\build\outputs\apk\debug\app-debug.apk`。
3. 真机首次进入声训台时允许录音权限；需要系统语音输入/朗读时，设备应安装对应语言包。

源码构建需要 Android SDK 34、JDK 17 和 Gradle 8.7。当前打包电脑未配置 Android SDK，不能在本机重新构建；交付包内的 `SoloPilot-debug.apk` 可作为发布附件。没有连接真机，因此录音权限、系统语音包、Azure 返回和在线模型仍需现场验收。

## 文档与发布

- [组员答辩导读](docs/答辩导读.md)：五分钟演示、源码入口、常见追问和限制。
- [线上部署说明](docs/部署运维.md)：ECS SSH 恢复、静态项目页部署和回滚检查。
- [GitHub 仓库](https://github.com/LiuAndIce/solopilot-kotlin-coursework)：由 `LiuAndIce` 维护。

当前没有写入任何 API Key，也没有默认联网。在线对话和逐词/逐音素评测都必须由用户在应用设置中主动填写 HTTPS 服务配置；请不要把密钥提交到代码仓库。
