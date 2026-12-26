# 架构与维护指南

本文档记录「墨笺」在保持**单 Activity、纯 Android Framework、零第三方依赖、直接 `javac` 构建**前提下的代码边界、存储格式与扩展约定。

## 设计目标

1. **行为优先**：重构不改变现有用户可见交互、视觉与数据含义。
2. **清晰边界**：界面只调用 `Store` 门面与 `domain` 纯逻辑；JSON 字段、迁移和 SharedPreferences key 集中在 `data` 层。
3. **可演进存储**：任何写入磁盘的结构都有明确版本号、单向迁移步骤和旧数据 fixture 测试。
4. **零依赖安全网**：核心规则与编解码可用普通 `javac`/`java` 运行测试，不引入 JUnit、AndroidX 或外部 JSON 库。

## 分层

```text
src/com/mojian/writer/
├── MainActivity.java          # 单 Activity：路由、主题/转场、备份选择器
├── model/                     # 纯数据实体与稳定常量
│   ├── Book.java              # 作品、章节、大纲、设定、版本；内置类型 GENRES
│   ├── Chapter.java           # 章节与字数缓存
│   ├── OutlineScene.java
│   ├── SettingItem.java
│   ├── BookVersion.java
│   └── MotionFeature.java     # 动效编号与持久化 key 的唯一来源
├── domain/                    # 纯 Java 业务规则，无 Android / JSON 依赖
│   ├── ShelfQuery.java        # 书架筛选与排序
│   ├── EditHistory.java       # 撤销/重做合并窗口与 100 步上限
│   ├── WritingSession.java    # 每日目标、跨午夜计数
│   ├── ManuscriptFormatter.java
│   ├── TextSearch.java        # 查找/替换、大小写不敏感搜索、摘要
│   ├── ProofreadChunker.java  # 校对分段（精确分区，映射回整章偏移）
│   ├── ProofreadMatcher.java  # 原文片段 → UTF-16 偏移（精确/忽略空白/模糊）与编辑平移
│   └── ProofreadPrompts.java  # 校对提示词与上下文拼装
├── data/
│   ├── Store.java             # 应用状态门面：CRUD、统计查询、偏好代理
│   ├── SettingsRepository.java# SharedPreferences 读取、写入与默认值
│   ├── PreferenceKeys.java    # 稳定的偏好文件名与 key 契约
│   ├── SettingsSnapshot.java  # 备份与偏好之间的值对象
│   ├── SettingLimits.java     # 偏好范围常量
│   ├── ExportRepository.java  # MediaStore / 文件导出与备份发现
│   ├── ai/                    # 大模型接入（纯 Java，JVM 可测）
│   │   ├── AiHttpClient.java      # HttpURLConnection、超时、取消
│   │   ├── AiJsonCodec.java       # OpenAI 兼容 / Anthropic / Gemini 编解码与容错解析
│   │   ├── AiProofreader.java     # 分段调度、兼容回退、测试连接、模型列表
│   │   ├── AiPresets.java         # 服务商预设模板
│   │   ├── AiException.java
│   │   └── AiSettingsStore.java   # 模型配置私有偏好（不进入备份）
│   └── storage/               # 格式、迁移与原子文件 IO
│       ├── StorageSchema.java # 版本号与字段名常量
│       ├── SchemaMigrator.java# 有序迁移管线；拒绝未来版本
│       ├── LibraryJsonCodec.java
│       ├── StatsJsonCodec.java
│       ├── BackupJsonCodec.java
│       └── AtomicFiles.java   # 临时文件 + 原子替换 + .bak
└── ui/                        # 程序化构建的界面与可复用组件
    ├── Widgets.java           # 卡片、按钮、输入框、弹窗、分类图标/配色
    ├── ChoiceGroup.java       # 单选标签网格/行，供新建/编辑作品复用
    ├── Ui.java                # dp/sp、Drawable、时间/文件大小/数字格式
    ├── ProofreadUnderlineSpan.java  # 校对高亮 Span
    ├── ProofreadPanel.java          # 校对底部面板
    ├── AiSettingsPanel.java         # 模型配置表单（设置页 / 编辑器弹窗复用）
    ├── Theme.java / Motion.java / Typography.java
    ├── CoverView.java / RingProgressView.java / LinearProgressView.java / BarChartView.java
    └── HomeScreen / BookScreen / WorkbenchScreen / EditorScreen / StatsScreen / SettingsScreen
```

### 边界约定

- **界面层**不直接读写 JSON 或 `SharedPreferences`。需要数据时调用 `Store`，需要纯计算时调用 `domain`。
- **`Store`** 保留原有公开 API，内部把持久化委托给 codec、把偏好委托给 `SettingsRepository`、把导出/备份文件操作委托给 `ExportRepository`。这样后续拆分或替换实现不会波及所有屏幕。
- **`domain`** 不 import `android.*` 或 `org.json`，因此可以在普通 JVM 上做完整回归测试。
- **可复用 UI** 优先放进 `Widgets`、`ChoiceGroup`、`Ui`，避免各屏幕复制样式与格式代码。

## 存储格式与版本

### `library.json`

| 版本 | 形态 | 说明 |
| --- | --- | --- |
| schema 1（历史） | `{"books":[...]}`，无版本字段 | 旧版本直接写出的文件 |
| schema 2（当前） | `{"schemaVersion":2,"books":[...]}` | 仅增加显式版本戳，所有旧字段与默认值保持不变 |

- 读取旧文件时，`SchemaMigrator` 将缺失的 `schemaVersion` 视为 1，并迁移到 2；`LibraryJsonCodec` 保留原有字段缺失时的默认规则。迁移在内存中完成，下一次正常保存时写回 schema 2。
- 新文件仍保留顶层 `books` 字段，因此旧版本 App 即使忽略未知的 `schemaVersion` 也能读取作品数据。
- 遇到高于当前版本的 `schemaVersion` 会明确失败，`Store` 随后回退到 `.bak`，避免旧程序静默覆盖新数据。
- 写入继续使用 `AtomicFiles.writeText`：同目录 `.tmp` 写完并 `fsync`，旧文件改名为 `.bak`，再原子替换主文件。

### `stats.json`

- 为保持与既有文件及旧读取器兼容，当前仍采用扁平结构：`{"yyyy-MM-dd": 字数}`（stats schema 1）。
- 没有把版本号塞进扁平对象（否则旧解析器会把元数据误当成写作日期）。
- 若未来必须改变 stats 结构，必须先引入显式 envelope（如 `{"schemaVersion":2,"dailyWords":{...}}`）、在 `StatsJsonCodec` 中同时读取旧扁平格式和新格式，并加入旧 fixture 测试后才能写入新格式。

### 备份 JSON

| 备份版本 | 形态 | 兼容策略 |
| --- | --- | --- |
| version 1（历史） | `format`、`version:1`、`books`、`stats`、`settings`、`lastBook`、`lastChapter` | 当前版本继续导入 |
| version 2（当前） | 在上述字段基础上增加 `schemaVersion:2`、`statsSchemaVersion:1`，`version` 写为 2 | 保留原顶层布局，旧读取器忽略未知字段仍可解析 |

- `BackupJsonCodec.decode(raw, fallback)` 先完整解析、校验、迁移，再交给 `Store` 替换内存状态，避免半途失败破坏当前数据。
- 缺失的偏好字段沿用当前用户偏好（`fallback`），不会被硬编码默认值覆盖；数值范围仍按 `SettingLimits` 收敛。
- 备份文件读取统一限制 20 MB。

### SharedPreferences

- 所有 key 集中在 `SettingsRepository`，名称与历史版本保持一致。
- 细粒度动效 key 由 `MotionFeature.PREF_KEYS` 统一定义，`Motion.FEATURE_*` 常量是其别名；`DomainBehaviorTest` 锁定 9 个 key 的名称与顺序，防止无意破坏已保存偏好。

## AI 校对与大模型接入

### 边界与依赖

- `data/ai/` 与 `domain/Proofread*` **不依赖 Android SDK**（仅使用 `org.json` 与 JDK 网络 API），因此 `AiProofreadTest` 可以在普通 JVM 上用本地 `HttpServer` 做端到端测试；`AiSettingsStore` 是唯一依赖 Android `SharedPreferences` 的类。
- `EditorScreen` 只负责会话状态（当前建议、页签、选中项、高亮、撤销）与线程调度；界面展示由 `ProofreadPanel` 承担，模型配置表单由 `AiSettingsPanel` 承担（设置页 `PAGE_AI` 与编辑器全屏弹窗复用同一实现）。
- `Store` 暴露 AI 配置门面（`getAiProfiles / getActiveAiProfile / saveAiProfile / setActiveAiProfile / deleteAiProfile / isAiConservative / getAiExtraPrompt / isAiReady`），界面不直接触碰 `SharedPreferences`。

### 三种协议

| 协议 | 默认地址推导 | 鉴权 | 请求体 | 响应文本提取 |
| --- | --- | --- | --- | --- |
| OpenAI 兼容 | `…/v1` → `…/v1/chat/completions` | `Authorization: Bearer` | `messages` + `max_tokens` + `temperature` | `choices[0].message.content`（兼容数组分段与 `text`） |
| Anthropic | 根地址 → `/v1/messages` | `x-api-key` + `anthropic-version` | `system` + `messages` + `max_tokens` | `content[]` 中 `type=text` 的块（跳过 thinking） |
| Google Gemini | `/v1beta` → `/models/{model}:generateContent` | `x-goog-api-key`（或 `?key=`） | `systemInstruction` + `contents` + `generationConfig` | `candidates[0].content.parts[]`（跳过 `thought`） |

- Base URL 容错：自动补全协议（本机 / 内网地址缺省用 `http://`，其余 `https://`）、兼容用户直接粘贴完整 `/chat/completions` 地址、自动拼接 `/models` 列表地址。
- 兼容回退：若 400 错误提示不支持 `temperature` 或 `max_tokens`，自动改用去掉 temperature / `max_completion_tokens` 的请求体重试；网络错误、5xx、408 或模型文本格式异常时自动重试一次。
- 错误可读性：将 HTTP 状态码映射为中文说明，并保留服务端 `message` 与网关 `gateway_hint`。

### 提示词与原文定位

- 提示词要求模型只返回 `{"issues":[{"type","original","suggestion","reason","tag"}]}`，`original` 必须逐字复制原文片段，**不要求模型计算字符下标**（模型下标不可靠）。
- `ProofreadChunker` 按换行优先、句末标点次之的边界把整章或选区切成不超过 2400 字的连续分段，保证每段偏移能直接映射回整章。
- `ProofreadMatcher` 对模型返回的每条 `original` 依次尝试：精确匹配 → 去除空白后的匹配（回映到原文偏移）→ 保守模糊匹配（≤15% 字符差异，仅在长句且锚点命中时）；短片段优先占位，重叠的宽泛建议被丢弃，最终断言 `original == text.substring(start, end)`。
- 应用某条建议后，其余建议按编辑区间平移并重新校验原文；手动编辑 / 撤销重做后由 `reconcileProofAfterManualEdit` 重定位或移除失效建议，避免错位替换。

### 隐私与数据

- API Key 存于独立 `mojian_ai_prefs`，**不写入** `SettingsSnapshot` 与 JSON 备份。
- 只有主动触发校对、测试连接或拉取模型列表时才发起网络请求；取消校对会立即 `disconnect()` 并递增运行代号，过期回调不会写入界面。
- 校对文本只发送给用户配置的接口地址；`AndroidManifest.xml` 仅新增 `INTERNET` 权限与 `usesCleartextTraffic`（供本地 / 内网模型服务使用）。

## 迁移开发流程

修改任何持久化结构时按以下顺序操作：

1. 在 `StorageSchema` 增加新版本号（保持旧常量不变）。
2. 在 `SchemaMigrator` 增加从上一版本到新版本的单向步骤，不要原地修改旧步骤。
3. 在 `tests/fixtures/` 保留旧版本真实样例（不要用新代码重新生成旧 fixture）。
4. 在 `StorageMigrationTest` 中断言：旧 fixture 能读取、字段不丢失、迁移后版本正确、往返一致、未来版本被拒绝。
5. 运行 `./test.sh` 与 `./build.sh`。

## 测试与构建

```bash
cd NovelWriter
./test.sh     # 零依赖 JVM 安全网：domain 规则 + 存储迁移/fixture + 原子文件
./build.sh    # aapt + javac + D8 + apksigner，输出 build/app.apk
```

- `tests/support/org/json/` 是仅用于 JVM 测试的极简 `org.json` 兼容实现，不会被 `build.sh` 打包进 APK；APK 始终使用 Android Framework 自带的 `org.json`。
- 测试覆盖：`Chapter`/`Book` 基础规则、书架筛选排序、撤销重做窗口、跨午夜写作会话、一键排版、查找替换、动效 key 契约，以及 library v1 / stats v1 / backup v1 旧数据 fixture 迁移和往返。
- `AiProofreadTest` 覆盖：三种协议端点推导、请求体与请求头、响应文本提取、容错 JSON 解析、精确 / 忽略空白 / 模糊偏移匹配、编辑后偏移平移与重定位、分段精确分区、配置序列化往返、备份不含密钥字段，以及用本地 `HttpServer` 模拟 OpenAI 兼容 / Anthropic / Gemini 服务端的端到端校对（多分段、401、参数回退、模型列表）。

## 后续扩展建议

- 新存储字段：先判断是否真的需要持久化；需要则按上面的迁移流程处理。
- 新编辑器逻辑：先抽到 `domain` 并写测试，再在 `EditorScreen` 中接线，避免继续把规则堆进 1800 行界面类。
- 新表单选项：优先使用 `ChoiceGroup` / `Widgets` / `Ui` 的现有入口，保持视觉 token 一致。
- 新导出格式：在 `ExportRepository` 增加输出入口，文本组装仍留在纯 Java 方法中便于测试。
