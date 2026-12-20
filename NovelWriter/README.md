# 墨笺 · Material Design 3 小说码字工具（Android）

「墨笺」是一款面向中文小说创作者的本地优先码字 App。它采用 **Material Design 3** 的视觉语言与自适应布局：大屏横屏使用导航栏 + 双栏工作区，窄屏手机使用底部导航 + 单栏布局；从书架、章节管理、沉浸式码字，到每日目标与写作统计，形成完整闭环。

应用使用纯 Android Framework（Java）实现，**不依赖第三方库、不需要联网权限**，所有作品与统计均保存在本机。

当前版本：**1.1.0**（`versionCode 2`） · [更新记录](CHANGELOG.md)

| 书架（浅色） | 作品与章节 | 编辑器 |
| --- | --- | --- |
| ![书架](docs/screenshots/home-light.png) | ![作品](docs/screenshots/book-light.png) | ![编辑器](docs/screenshots/editor-light.png) |

| 创作统计 | 设置 | 深色主题 |
| --- | --- | --- |
| ![统计](docs/screenshots/stats-light.png) | ![设置](docs/screenshots/settings-light.png) | ![深色](docs/screenshots/home-dark.png) |

## 功能

### 书架
- 示例小说与用户作品统一展示，支持按书名、类型、简介和章节标题搜索。
- 「继续创作」卡片自动定位最近编辑的作品与章节。
- 今日字数、连续创作天数、本周总字数实时概览。
- 新建作品：书名、类型（都市 / 悬疑 / 科幻 / 奇幻 / 言情 / 治愈）、一句话简介；创建后自动生成第一章并进入编辑器。
- 作品卡片支持重命名、删除（带二次确认）。

### 作品与章节管理
- 作品信息卡：程序化生成的书封、类型、简介、总字数、最近更新时间。
- 章节列表：摘要、字数、更新时间；支持新建、重命名、上移 / 下移、删除章节。
- 支持编辑作品信息（书名 / 类型 / 简介）、导出整本 TXT。
- 空书架与空章节均有引导式空状态。

### 码字编辑器
- 章节标题与正文分开编辑；标题修改实时同步到顶栏与侧边目录。
- 实时字数统计（非空白 Unicode 码点）与预计阅读时间。
- 800ms 防抖自动保存；关闭自动保存时支持手动保存，返回 / 切后台仍会落盘。
- 撤销 / 重做：按 700ms 输入节奏自动合并为一步，最多保留 100 步。
- 专注模式：隐藏顶栏、底栏与目录，只保留正文、悬浮退出按钮和字数胶囊。
- 排版设置底部面板：字号 14–28 sp、行距 1.2–2.2、纸张风格（跟随主题 / 羊皮纸 / 护眼绿）。
- 大屏显示章节目录侧栏；窄屏通过顶栏目录按钮打开章节底部面板。
- 导出当前章节 TXT、重命名章节、删除章节。
- 写作时自动将新增字数计入当天统计。

### 创作统计
- 今日目标环形进度（86% 等实时计算）、连续创作天数、总字数、章节数。
- 近 7 天柱状图：每日字数、目标参考、今日高亮。
- 作品进度列表：按字数比例展示各作品进度，可点击进入作品。
- 写作洞察：近 7 天日均、本周最高、本周创作天数、当前连续创作。

### 设置
- 主题模式：跟随系统 / 浅色 / 深色，带图标、动态当前状态说明与平滑切换动效。
- 编辑器默认字号、默认纸张、每日目标字数（500–5000，步进 100）。
- 自动保存开关（自绘 Material 3 Switch，带平滑动画）。
- 导出全部作品、载入示例作品、清空作品与统计（均带确认）。
- 关于卡片与本地隐私说明。

### 导出
- 导出文件为 UTF-8 纯文本 `.txt`。
- Android 10+（API 29+）通过 `MediaStore.Downloads` 写入 `下载/墨笺/`，无需存储权限。
- Android 9（API 28）降级写入应用专属文档目录。

## Material Design 3 设计要点
- 自定义 Material 3 配色系统（浅色 / 深色两套完整语义色 token）。
- 自适应导航：宽度 ≥ 600dp 使用 Navigation Rail；窄屏使用 Navigation Bar。
- 24–28dp 大圆角卡片、FAB、底部面板（带拖拽把手与圆角）、确认对话框、Snackbar。
- 分段控制器（Segmented Control）：选中胶囊滑动、文字与图标颜色渐变、按压缩放与圆角涟漪反馈；环形进度、柱状图、线性进度、自绘封面与开关。
- 中文字体层级：界面使用无衬线体，标题与正文使用衬线体，营造纸书阅读感。
- 编辑器提供三种纸张色调，并同步更新状态栏、侧栏与图标颜色。

### 主题模式切换动效

| 浅色主题 | 深色主题 |
| --- | --- |
| ![主题模式浅色](docs/screenshots/theme-control-light.png) | ![主题模式深色](docs/screenshots/theme-control-dark.png) |

- 点击「跟随系统」「浅色」「深色」时，选中胶囊沿分段轨道平滑滑动，文字与图标颜色同步过渡；按下时有轻微缩放、圆角涟漪和触觉反馈。
- 若目标配色与当前配色不同，先让胶囊开始滑动，再用当前界面快照与新主题做约 300ms 的整屏交叉淡入，避免背景颜色硬切。
- 若目标配色与当前配色一致（例如系统本身为浅色时从「浅色」切到「跟随系统」），只播放胶囊动画并更新说明文字，不重建页面，因此不会出现无意义的闪动。
- 副标题会实时说明当前模式，例如「跟随系统 · 当前为浅色」「始终使用深色外观」。
- 同一套分段控件也用于「默认纸张」与编辑器排版面板。

## 项目结构

```text
NovelWriter/
├── AndroidManifest.xml       # 应用清单：包名、版本、入口 Activity
├── build.sh                  # 一键编译、D8、签名、验证并清理中间文件
├── README.md                 # 项目说明与构建文档
├── CHANGELOG.md              # 版本更新记录
├── .gitattributes            # 文本换行与二进制文件约定
├── .gitignore                # 构建产物、IDE、签名与日志忽略规则
├── docs/
│   └── screenshots/          # 实际运行截图（含主题控件特写）
├── res/
│   ├── drawable/             # 自绘矢量图标与启动图标前景
│   ├── mipmap-anydpi-v26/    # 自适应启动图标
│   └── values/               # 应用名、主题基础色
└── src/com/mojian/writer/
    ├── MainActivity.java     # 单 Activity 路由、自适应壳层、主题转场、Snackbar
    ├── data/Store.java       # JSON 本地持久化、示例数据、统计、导出、偏好设置
    ├── model/
    │   ├── Book.java         # 作品与章节集合
    │   └── Chapter.java      # 章节与字数统计
    └── ui/
        ├── Theme.java        # Material 3 浅色 / 深色语义色
        ├── Ui.java           # dp / 字体 / 圆角 / Ripple / 时间格式等工具
        ├── Widgets.java      # 卡片、按钮、输入框、对话框、底部面板、FAB
        ├── CoverView.java    # 程序化书封
        ├── RingProgressView.java
        ├── LinearProgressView.java
        ├── BarChartView.java
        ├── SegmentedView.java    # 带滑动胶囊与颜色过渡的分段控件
        ├── MaterialSwitch.java
        ├── HomeScreen.java
        ├── BookScreen.java
        ├── EditorScreen.java
        ├── StatsScreen.java
        └── SettingsScreen.java
```

## 构建与运行

环境：ARLinux Android 开发工具链（`aapt`、`javac`、`d8/r8.jar`、`apksigner`、`android.jar`）。

```bash
cd NovelWriter
./build.sh
# 或直接构建并交给 ARLinux 启动：
./build.sh --run
```

默认 SDK 路径为 `$HOME/.local/share/arlinux/android-sdk`，可通过环境变量覆盖：

```bash
ARLINUX_ANDROID_SDK=/path/to/android-sdk ./build.sh
```

构建产物：`NovelWriter/build/app.apk`。脚本会在构建成功后自动清理类文件、dex、未签名 APK 等中间产物，因此 `build/` 目录中只保留最终 APK。

### 安装

将 `NovelWriter/build/app.apk` 传到手机安装即可。当前版本使用与上一版相同的调试签名，可直接覆盖安装并保留本地作品。

在 ARLinux 运行时中启动已构建的 APK：

```bash
arlinux-app --apk "$PWD/build/app.apk"
```

> 说明：`build.sh` 使用环境自带的调试密钥（`debug.p12`）签名，仅用于本地测试；正式发布请替换为你自己的受保护签名密钥。

## 技术参数
- 语言：Java 8 源码兼容（D8 生成 dex）
- 编译 / 目标 SDK：API 34
- 最低 SDK：API 28（Android 9）
- 依赖：仅 Android Framework，无 AndroidX / 第三方依赖
- 本地数据：`files/library.json`、`files/stats.json`、`SharedPreferences("mojian_prefs")`
- 权限：无网络权限、无存储权限（API 29+ 使用 MediaStore）

## 验证记录
在 ARLinux 宿主 Android 运行时（API 34，`densityDpi=240`；横屏 2400×1080 与竖屏 1080×2400）中实际构建、安装启动并交互验证：
- 书架、作品详情、章节列表、编辑器、统计、设置页面渲染与自适应双栏 / 导航栏布局。
- 主题模式分段控件：胶囊滑动、文字 / 图标颜色过渡、动态状态说明、深浅主题整屏交叉淡入、连续快速切换与「跟随系统 / 浅色」同配色不重建逻辑。
- 新建作品并自动创建第一章、新建 / 切换章节、修改标题、正文输入、字数实时更新、自动保存、撤销 / 重做。
- 排版面板字号 / 行距 / 羊皮纸切换、专注模式、浅色 / 深色 / 跟随系统主题。
- 导出整本 TXT 并确认文件生成在 `下载/墨笺/`。
- 载入示例作品、清空作品与统计、空状态展示。
- 通过临时窄屏构建验证了 390dp 宽度下底部导航、单栏书架、统计卡片、设置、作品详情、编辑器与章节目录面板的紧凑布局；并额外验证了 320dp 极窄宽度下主题分段控件的图标与文字不会截断。

## 已知限制与后续方向
- 当前为纯本地单机应用，不含账号、云同步与多端协作。
- 正文使用随内容增长的 `EditText`，普通章节足够流畅；若需支持数万字单章，可进一步改为分页 / 分段虚拟化编辑。
- 导出格式为 TXT；可扩展 DOCX、EPUB、Markdown 与系统分享。
- 示例小说正文为演示用途原创文本，可在「设置 → 载入示例作品」中重新载入。
- 界面图标路径参考 Google Material Icons（Apache License 2.0），其余界面与示例内容均为本项目自绘 / 原创。
