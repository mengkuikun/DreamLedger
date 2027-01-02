# 夢账（DreamLedger）AGENTS.md

原生 Android 个人记账 App（Kotlin + Jetpack Compose + Miuix 0.9.4 + Kyant0 Liquid Glass 2.0.2 + Room 2.8.5 v4 + Hilt + Vico 3 + OkHttp 5），核心目标是 **120Hz/144Hz 满帧流畅** 与 **零差错个人账务**。

---

## 1. 最高优先级红线（绝不违反）

1. **严禁未经授权推送/写入 GitHub**：未收到用户明确推送指令前，禁止 `git push`、`gh pr create`、`gh release create` 或任何远端写操作；所有改动默认仅留本地。
2. **有歧义或高风险变更必先询问**：涉及需求不明、账务口径取舍、数据库表结构变更、新增敏感权限或大范围重构时，先停下给出 2–3 个清晰方案与推荐项，等用户拍板再写代码。
3. **禁止凭记忆臆造第三方库 API**：`miuix`、`backdrop-android`、`shapes-android`、`Vico 3`、`Lucide` 均高频演进；调用陌生组件前必须先核对现有代码或 `javap` 查 `~/.gradle/caches` 下的真实 AAR/JAR 签名（例：Miuix `OverlayBottomSheet.insideMargin` 是 `DpSize` 而非 `PaddingValues`）。
4. **敏感配置与个人数据严禁入库**：禁止提交 `local.properties`、`*.jks`/`*.keystore`、WebDAV 密码、API Key 或个人账单文件。

---

## 2. 常用构建与验证命令

```bash
# 全部 JVM 单元测试（修改业务逻辑后必跑）
./gradlew testDebugUnitTest --rerun-tasks --console=plain

# 仅跑单个测试类（快速迭代）
./gradlew testDebugUnitTest --tests "com.dreamledger.app.data.importer.ExternalBillImporterTest"

# Debug 构建（日常交付必跑）
./gradlew assembleDebug --console=plain

# Release R8 混淆构建（改动依赖、proguard、serialization、资源或出真机包时必跑）
./gradlew assembleRelease --console=plain
```

- **APK 输出**：`app/build/outputs/apk/debug/app-debug.apk`、`app/build/outputs/apk/release/app-release.apk`
- **Release 正式签名**：本地通过环境变量 `SIGNING_KEYSTORE_PATH`、`SIGNING_KEYSTORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD` 启用；GitHub Actions 自动读取 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`（同时兼容 `SIGNING_*` 前缀）并输出签名证书 SHA-256 指纹；未配置时自动回退 `debug` 签名，密钥严禁入库。
- **Room Schema 导出**：`app/schemas/com.dreamledger.app.data.local.DreamDatabase/{1,2,3,4}.json`（每次新增 `Migration` 必须与导出的最新 JSON 逐字段核对）

---

## 3. 核心代码地图

| 模块 | 路径（`app/src/main/java/com/dreamledger/app/` 下） | 职责 |
| --- | --- | --- |
| 应用入口与外壳 | `MainActivity.kt`, `ui/DreamAppShell.kt`, `ui/theme/DreamTheme.kt` | 单一 `MiuixTheme`、双通道触感、`layerBackdrop`、设置二级页、聚光灯引导、DeepLink |
| 液态玻璃底栏与引导 | `ui/components/glass/`, `ui/components/onboarding/` | 4-Tab 折射胶囊 + `+` 按钮、对称果冻物理、零开销聚光灯新手引导 |
| 四大主页面与卡包 | `ui/screens/{ledger,stats,assets,settings}/` | 账单（跨月搜索/4秒撤销/预算）、Vico 3 统计（缩放/浮标/分类明细）、资产卡包与团购卡券夹、设置二级页 |
| 记账与口语解析 | `ui/screens/editor/`, `domain/util/{NaturalLanguageBillParser,MonthlyBudgetCalculator}.kt` | 手动编辑器、长按 `+` 口语批量记账（含囤券/优惠标签/跨年日期）、计算器与月度预算精算 |
| 数据与持久化 | `data/local/{DreamDatabase,DatabaseSeeder}.kt`, `data/local/{entity,dao}/`, `data/repository/{LedgerRepository,VoucherRepository}.kt` | Room v4（`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`）、事务原子余额同步与卡券核销协调器 |
| 账单导入与云备份 | `data/importer/ExternalBillImporter.kt`, `data/backup/{WebDavClient,WebDavBackupRepository,BackupManager}.kt` | 微信 `.xlsx`/`.csv` & 支付宝 `.csv` 零依赖解析、OkHttp WebDAV、AES-GCM 加密与 Schema v2/v3 智能兼容备份 |
| 诊断、安全与 CI | `core/logging/DreamLogger.kt`, `core/security/KeystoreCrypto.kt`, `.github/workflows/android-ci-release.yml` | 环形脱敏日志、Keystore 加密、CI 单测与 `v*` 标签自动发布挂包 |

---

## 4. 本项目高频防雷清单（代码里看不出来的硬坑）

- **AGP 9 内置 Kotlin**：禁止再声明已废弃的 `org.jetbrains.kotlin.android` 插件；升级 Kotlin/AGP/KSP/Hilt/Compose/Miuix 前必须校验传递依赖兼容性。
- **单一 Miuix 主题**：禁止引入或混用 `androidx.compose.material3` 组件；金额统一等宽数字（`fontFeatureSettings = "tnum"`）。
- **金额与数据库底线**：所有金额必须用 **整数分（`Long` cents）** + `BigDecimal` 换算，严禁 `Float`/`Double`；所有写操作包进 `database.withTransaction`；改表结构必递增 `DreamDatabase` 版本并写显式 `Migration`，**严禁 `fallbackToDestructiveMigration()`**。
- **Compose `alpha(0f)` 触摸陷阱**：`Modifier.alpha(0f)` 仅隐藏绘制不禁用命中测试；任何用于 `layerBackdrop` 折射采样的隐形副本（如底栏 Layer B）**严禁挂 `.clickable`**，整栏手势必须挂在公共父容器上。
- **独立双通道触感与 Miuix 回弹**：`MiuixTheme` 已默认注入 `MiuixOverscrollFactory`，列表统一挂 `.dreamScrollEndHaptic()`（独立服从「列表触顶/触底轻震」开关，勿叠 `.overScrollVertical()`）；底栏 `remember` 手势回调内必须经 `rememberUpdatedState(LocalHapticFeedback.current)` 读取触感，防止捕获过期引用导致开关失效。
- **Miuix `TextField` 中文输入法光标防乱跳**：一律使用 Miuix `TextField(state = rememberTextFieldState())` + `InputTransformation` / `TextFieldLineLimits`，**严禁**使用旧式 `TextField(value = stateFlowValue, onValueChange = ...)` 双向回写异步 `StateFlow` 或在 `onValueChange` 里截断/过滤字符串（会与拼音输入法组合态冲突导致光标跳到词首）；与 `ViewModel` 同步时用 `snapshotFlow { state.text.toString() }.distinctUntilChanged()` 单向写入，外部重置时仅通过 `sessionToken` / `show` 变更调用 `setTextAndPlaceCursorAtEnd` 或 `clearText`。
- **Miuix `OverlayDialog` / `OverlayBottomSheet` 输入法防压扁**：凡包含 `TextField` 的弹窗或底部表单，必须用 `Column(Modifier.weight(1f, fill = false))`（表单加 `.verticalScroll(...)`，长预览列表 `LazyColumn` 同样加 `.weight(1f, fill = false)`）包裹上方弹性内容，并把底部操作按钮行固定在外部（`heightIn(min = 46.dp)`），防止 `adjustResize` 弹键盘或多条预览时压扁裁剪按钮。
- **Vico 3 图表防闪退**：同一位置切换不同 `CartesianLayer`（如月度折线 ↔ 年度柱状）必须用 `key(period)` 隔离 `CartesianChartHost`，且 `ViewModel` 须在单个 `flatMapLatest` 内原子发射周期与快照。
- **Android 16 WebDAV 网络栈坑**：必须用 **OkHttp** 发送 RFC 4918 方法（`PROPFIND`/`MKCOL`/`PUT`/`GET`）；严禁反射修改 `HttpURLConnection.method`（`HttpsURLConnectionImpl` 内部 `delegate` 不会生效导致 404）。
- **JVM 单测 XML 解析坑**：Android `XmlPullParserFactory.newInstance()` 在纯 JVM 单测未 Mock，解析 XLSX/WebDAV XML 统一使用标准 `javax.xml.parsers.SAXParserFactory`（并关闭 XXE）。
- **国产安卓跳广告无障碍工具误杀「跳过」按钮**：开启 GKD / 李跳跳 / 轻启动等全局跳开屏广告服务的手机，会在 App 冷启动或窗口切换后 ~500ms 内自动点击节点文本为「跳过」的可点击控件（已实测导致新装首次进入 [`SpotlightOnboardingOverlay`](app/src/main/java/com/dreamledger/app/ui/components/onboarding/SpotlightOnboardingOverlay.kt) 时右上角「跳过」被自动触发）。后续设计启动期弹窗/引导按钮时优先避免使用「跳过 / Skip」文案（如改用「退出引导 / 暂不查看」）。

---

## 5. 专题规范索引（按需读取，勿提前全量加载）

仅在修改对应子系统时再阅读以下文档：

- **修改悬浮底栏、液态玻璃光学/物理参数、高刷性能、焦点行为或图表时** → 读 [`docs/agent/liquid-glass-ui.md`](docs/agent/liquid-glass-ui.md)
- **修改微信/支付宝账单导入、资产余额同步、批次撤销、WebDAV 云备份、DeepLink 或日志脱敏时** → 读 [`docs/agent/ledger-import-and-backup.md`](docs/agent/ledger-import-and-backup.md)

---

## 6. 交付验证与维护约定

- **交付前必验证**：未跑完 `./gradlew testDebugUnitTest` + `./gradlew assembleDebug`（涉及依赖/混淆/资源/出包时加跑 `assembleRelease`）严禁宣称“已完成/已修复”；保持 0 编译警告、0 Lint 错误。
- **同步演进文档**：每当新增表迁移、踩到新的平台/库坑或变更核心交互时，顺手更新本文件或对应 `docs/agent/*.md`，防止规范过时。
- **长对话主动提醒与交接（防上下文腐化）**：虽然 Agent 看不到精确 token 百分比，但每当检测到**刚经历系统上下文压缩**、或**单会话已完成完整版本/大功能里程碑且轮数较长**时，须**主动提醒用户**说明当前对话已偏长，并询问是否要先覆写 [`HANDOFF.md`](HANDOFF.md) 推送至 GitHub 后开启新对话继续下一阶段。
- **Git 提交格式（仅在用户要求提交时使用）**：Conventional Commits（`feat:` / `fix:` / `perf:` / `refactor:` / `docs:` / `chore:`），正文简明列出原因、范围与验证结果。
