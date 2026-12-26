# 墨笺 · NovelWriter

> 本地优先的中文小说码字 Android 应用，采用 Material Design 3，内置 AI 校对与大模型自由接入。

![Android](https://img.shields.io/badge/Android-API%2028%2B-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-8-ED8B00?logo=openjdk&logoColor=white)
![Material Design 3](https://img.shields.io/badge/Material%20Design-3-6750A4)
![Version](https://img.shields.io/badge/version-1.6.0-blue)

「墨笺」面向中文小说创作者，使用纯 Android Framework（Java）实现，**不依赖第三方库**。作品、章节、大纲、设定、统计与历史版本均保存在本机；只有在用户主动使用 AI 校对、测试连接或拉取模型列表时，才会连接用户自行配置的大模型接口。

**下载安装包**：[NovelWriter v1.6.0 APK](NovelWriter/releases/NovelWriter-v1.6.0.apk)

## 界面预览（竖屏）

| 书架（浅色） | 作品与章节 | 编辑器 |
| --- | --- | --- |
| <img src="NovelWriter/docs/screenshots/home-light.png" width="240" alt="书架"> | <img src="NovelWriter/docs/screenshots/book-light.png" width="240" alt="作品与章节"> | <img src="NovelWriter/docs/screenshots/editor-light.png" width="240" alt="编辑器"> |

| 创作统计 | 设置 | 深色主题 |
| --- | --- | --- |
| <img src="NovelWriter/docs/screenshots/stats-light.png" width="240" alt="创作统计"> | <img src="NovelWriter/docs/screenshots/settings-light.png" width="240" alt="设置"> | <img src="NovelWriter/docs/screenshots/home-dark.png" width="240" alt="深色主题"> |

| AI 校对 | AI 模型设置 | 主题模式 |
| --- | --- | --- |
| <img src="NovelWriter/docs/screenshots/ai-proofread.png" width="240" alt="AI 校对"> | <img src="NovelWriter/docs/screenshots/ai-settings.png" width="240" alt="AI 模型设置"> | <img src="NovelWriter/docs/screenshots/theme-control-light.png" width="240" alt="主题模式"> |

## 核心特性

- **书架与作品管理**：按书名、类型、简介、章节标题和正文全文搜索；支持排序、筛选、新建、重命名、删除与整本 TXT 导出。
- **书内创作工作台**：每本书独立拥有大纲场景、设定素材（人物 / 地点 / 世界观 / 素材）与章节历史版本。
- **沉浸式码字编辑器**：实时字数统计、800ms 防抖自动保存、撤销 / 重做、查找替换、专注模式、一键排版与纸书阅读预览。
- **创作统计**：今日目标进度、连续创作天数、近 7 天柱状图与写作洞察。
- **AI 校对**：支持整章或选中片段校对，错别字 / 病句分类、正文高亮定位、逐条忽略或精确替换，并纳入撤销历史。
- **多模型自由接入**：支持 OpenAI 兼容协议（DeepSeek、Kimi、通义千问、智谱、OpenAI、OpenRouter、Ollama、LM Studio 等）、Anthropic Claude 原生协议与 Google Gemini 原生协议。
- **长文与容错**：自动分段校对；模型仅返回原文片段，由本地确定性匹配器解析精确偏移；兼容推理模型参数回退、网络重试与取消。
- **小说语境增强**：自动带入本书设定素材中的人名、地名与专有名词，减少虚构名词误报。
- **本地优先与隐私**：作品数据使用原子文件写入与 schema 迁移；API Key 仅保存在应用私有偏好中，不写入 JSON 备份。

## 技术栈

- **平台**：Android，`minSdk 28` / `targetSdk 34`
- **语言**：Java 8
- **UI**：Material Design 3 设计语言，单 Activity，程序化构建界面与自绘组件
- **依赖**：零第三方库；仅使用 Android Framework、`org.json` 与 `HttpURLConnection`
- **构建**：`aapt` + `javac` + D8 + `apksigner`
- **测试**：纯 JVM 回归测试，覆盖存储迁移、领域逻辑与 AI 校对端到端流程

## 项目结构

```text
.
├── README.md                    # 仓库总览
└── NovelWriter/                 # Android 应用工程
    ├── AndroidManifest.xml
    ├── build.sh                 # 构建签名 APK
    ├── test.sh                  # 运行 JVM 测试
    ├── releases/                # 已签名安装包（v1.6.0）
    ├── src/                     # 源码：model / domain / data / ui
    ├── res/                     # 资源与图标
    ├── tests/                   # 纯 JVM 测试
    ├── docs/                    # 架构文档与截图
    ├── README.md                # 完整功能说明
    └── CHANGELOG.md             # 更新记录
```

## 快速开始

### 运行测试

```bash
cd NovelWriter
./test.sh
```

### 构建 APK

构建脚本默认使用 `~/.local/share/arlinux/android-sdk`，也可以通过 `ARLINUX_ANDROID_SDK` 指定 Android SDK 数据目录：

```bash
cd NovelWriter
ARLINUX_ANDROID_SDK=/path/to/android-sdk ./build.sh
```

构建完成后，签名 APK 位于 `NovelWriter/build/app.apk`。

也可以直接下载仓库中已构建好的安装包：[NovelWriter-v1.6.0.apk](NovelWriter/releases/NovelWriter-v1.6.0.apk)。

## 文档

- [完整功能说明](NovelWriter/README.md)
- [架构与维护指南](NovelWriter/docs/ARCHITECTURE.md)
- [更新记录](NovelWriter/CHANGELOG.md)

## 说明

AI 校对结果仅供参考，请仔细核对并人工确认后再修改正文。

## 许可证

本项目原创代码与文档采用 [MIT License](LICENSE) 开源。

部分界面图标路径参考自 Google Material Icons，相关图标素材依据 Apache License 2.0 授权；完整第三方许可文本见 [THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES)。
