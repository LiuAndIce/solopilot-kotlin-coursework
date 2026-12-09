# SpeakMate AI：外语口语陪练与情景对话

[在线口语练习](https://solopilot.qirin.love/) · [网站使用与接口](docs/网站使用与接口.md) · [组员答辩导读](docs/答辩导读.md) · [发布版本](https://github.com/LiuAndIce/solopilot-kotlin-coursework/releases)

网页可直接练习：选择情景并允许麦克风，录一段英文，核对转写再发送。SenseVoiceSmall 识别录音，星辰 Xing4.1-Preview 根据对话追问；两个云模型在上线时均列为免费。点击「选择要复听的词」可查看 PocketSphinx 对原声音素的估计，并听本站 Flite 的美式英语示范。音素差异仅供复练，不是发音分数。以下 Android 构建说明仅供源码参考。

SpeakMate AI 是基于 Kotlin 的 AI 外语口语陪练与情景对话应用。用户可以选择机场、餐厅、求职等场景，与 AI 进行多轮角色扮演，录音后获得识别结果、语法纠错、表达改写和发音建议。网页端提供无需安装的浏览器练习模式，Android 端提供系统录音、语音合成与 Azure Speech 评测能力。

## 它具体要解决什么

它不是背单词工具，而是面向真实沟通场景的口语训练伙伴。用户先选择情景和角色，听 AI 示范，再用英文回答；系统保存对话历史，识别语音并给出语法、词汇、发音和更自然表达建议，帮助学习者反复练习。

## 项目能力

- 学习账户隔离：Android 使用应用私有目录保存账户；网页演示使用浏览器本地存储，并以盐值哈希校验密码。
- AI 情景对话：机场、餐厅、求职等多轮角色扮演；本地规则可直接演示，也可配置 HTTPS Chat Completions 兼容接口。
- 学习记录与报告：保存对话历史、练习任务、生词笔记和学习报告，便于答辩展示和复练。
- 口语纠错：系统朗读、浏览器/Android 语音输入、本地录音回放和常见语法纠错；可选 Azure Speech 逐词/音素评测。
- 隐私边界：网站在结束录音后把音频送至硅基流动转写，发送回答时才提交最近的对话，本站不持久保存原声。Android 可选评测另用 Azure。仓库不包含真实 API Key。

## 编译与运行

1. 使用 Android Studio 导入 `android` 目录，或在 Windows 中运行 `android\gradlew.bat assembleDebug`。
2. 安装 `android\app\build\outputs\apk\debug\app-debug.apk`。
3. 真机首次进入口语纠错时允许录音权限；需要系统语音输入/朗读时，设备应安装对应语言包。

源码构建需要 Android SDK 34、JDK 17 和 Gradle 8.7。当前打包电脑未配置 Android SDK，不能在本机重新构建；交付包内的 `SoloPilot-debug.apk` 可作为发布附件。没有连接真机，因此录音权限、系统语音包、Azure 返回和在线模型仍需现场验收。

## 文档与发布

- [组员答辩导读](docs/答辩导读.md)：五分钟演示、源码入口、常见追问和限制。
- [线上部署说明](docs/部署运维.md)：ECS SSH 恢复、浏览器练习页部署和回滚检查。
- [GitHub 仓库](https://github.com/LiuAndIce/solopilot-kotlin-coursework)：由 `LiuAndIce` 维护。

正式网站由服务器管理云服务凭证，访客无需提供密钥。自行构建 Android 客户端时需在应用设置中填写对应服务配置；请不要把密钥提交到代码仓库。
