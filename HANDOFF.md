# DreamLedger（夢账）会话交接单（HANDOFF）

> **维护规则**：本文件是跨会话接力的**精简快照（永远覆写，不无限追加）**。新对话启动时请先阅读 [`AGENTS.md`](AGENTS.md) 与本文件，再按需查阅 [`docs/agent/`](docs/agent/) 专题文档。

---

## 1. 当前代码与发布基线

- **仓库**：`mengkuikun/DreamLedger`（**Public 公开仓库**，开源协议 **Apache-2.0**，见 [`LICENSE`](LICENSE)）
- **分支与最新功能提交**：`main` @ `fe6098b`（紧随 `HANDOFF.md` 同步提交，与 `origin/main` 完全同步）
- **最新已发布版本**：`v1.0.0-beta.4`（`versionCode = 4`，`versionName = "1.0.0-beta.4"`，GitHub Pre-release）
  - Release 页：`https://github.com/mengkuikun/DreamLedger/releases/tag/v1.0.0-beta.4`
  - 附件：`DreamLedger-v1.0.0-beta.4-release.apk`（`2.4M`，SHA-256 `545d7ca92091b41d066397836eda4fca5b1d3e53fd1a51a798f89c05fdc87cb4`）+ `SHA256SUMS.txt`
  - 已通过 GitHub Actions **5 分 27 秒**热缓存单机流水线：全量单测 + `lintDebug` + `REQUIRE_RELEASE_SIGNING=true` + `apksigner` 与永久签名证书 SHA-256 强比对全绿。
- **自动化验证基线**：22 个测试套件 **85 / 85** JVM 单测与端到端回归通过；`lintDebug` **0 错误 0 警告**；Debug & Release R8 **0 编译警告**。

---

## 2. 已完成的核心架构与关键状态

- **导航与转场**：官方 `miuix-nav-android:0.9.4`（`NavDisplay` + `rememberNavSystemCornerRadius()`），零闪屏预测性返回，支持「整页滑出揭开 / 缩放悬浮预览 / 关闭」三档；编译目标 **JDK 21**。
- **外观与主题工作室**：[`ThemeSubScreen.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/ThemeSubScreen.kt) 含独立「跟随系统/浅色/深色」、完整 Miuix 0.9.4 Monet 参数（开关、预设/OkHsv 强调色、9 种 `ThemePaletteStyle`、`SPEC_2021`/`SPEC_2025`）及实时联动配色与三档液态玻璃底栏的微型手机预览。
- **视觉、隐私与资产卡包**：
  - 低饱和 Monet 联动 Tonal 顶部卡片 + `PressFeedbackType.Tilt / Sink`、月度预算进度条、账单长按「再来一笔/删除」；资产页为原创圆弧循环翻牌卡包（[`WalletCardDeck.kt`](app/src/main/java/com/dreamledger/app/ui/screens/assets/WalletCardDeck.kt)）与分组列表双视图。
  - 根级 [`LocalPrivacyMaskEnabled`](app/src/main/java/com/dreamledger/app/ui/util/DreamPrivacyMask.kt) 消除切页闪现，全面覆盖账单长按快捷弹窗、统计页总金额/日均月均/Vico Y 轴刻度（遮罩为 `••` 且保留趋势形态）/甜甜圈中心/分类明细、转账源账户余额及导入历史记录；选文件后的待导入核对预览默认保持可见便于核对，并在汇总栏右侧配有独立小眼睛可一键临时遮罩。
- **App 内检查更新与 Fail-Closed SHA-256 强校验直装**：
  - [`AppUpdateRepository.kt`](app/src/main/java/com/dreamledger/app/data/update/AppUpdateRepository.kt) + [`SemVer.kt`](app/src/main/java/com/dreamledger/app/domain/util/SemVer.kt) + [`ApkInstaller.kt`](app/src/main/java/com/dreamledger/app/data/update/ApkInstaller.kt) + [`AppUpdateDialog.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/AppUpdateDialog.kt)。
  - 支持 `ETag` 304 省配额、HTTP 403/429 自动降级 `releases.atom` SAX 零配额兜底、独立「启动时自动检查更新」（关闭即零联网）与「接收测试版更新（Beta / RC）」开关、流式下载进度条与 `FileProvider` 系统安装器拉起。
  - **Fail-Closed 强校验**：无法获取官方预期 SHA-256 摘要或摘要不匹配时立即清理临时文件并中止自动安装，缓存复用与安装权限引导均严格校验 `sha256Verified == true`。
- **账务一致性、口语解析与备份安全**：
  - [`LedgerRepository.kt`](app/src/main/java/com/dreamledger/app/data/repository/LedgerRepository.kt) 统一 `importBatchId` + `affectsBalance` 余额判定：关闭「同步更新账户余额」导入的历史流水，在单笔编辑、改金额、换账户、单笔删除与整批撤销时均严格不动真实账户余额。
  - [`NaturalLanguageBillParser.kt`](app/src/main/java/com/dreamledger/app/domain/util/NaturalLanguageBillParser.kt) 支持显式跨日与省月日期继承（`12月25日...，26日/26号...`）、中英文量词过滤、单笔优惠/实付归并、多笔合计后整单实付/优惠按原价 `BigDecimal` 精确整数分比例分摊与顶部微调提醒。
  - [`BackupManager.kt`](app/src/main/java/com/dreamledger/app/data/backup/BackupManager.kt)（Schema v2，向下兼容 v1）+ [`BackupRestoreDialog.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/BackupRestoreDialog.kt)：恢复前对比预览、重复账户/分类/流水非零 ID 拦截、未知类型与异常转账拦截、临时文件 `fsync` 强制原子安全快照（失败即中止）与 Room 事务内落库笔数回查；清空有流水账本前自动留存安全快照防误清（空账本再清不覆盖旧快照），设置页「回滚最近安全快照」弹窗内置「删除此安全快照」清理入口。
- **全量 `TextFieldState` 迁移与键盘防压扁**：
  - 全项目全部 11 处 `TextField` 均已采用 `TextField(state = rememberTextFieldState())` + `InputTransformation.maxLengthTrim` 单向同步，彻底根治拼音组合态光标跳至词首；[`QuickNaturalBillSheet.kt`](app/src/main/java/com/dreamledger/app/ui/screens/editor/QuickNaturalBillSheet.kt) 预览区已改弹性高度保护底部 46dp 按钮。
- **开源门面与社区规范**：
  - [`README.md`](README.md) 含徽章、下载/反馈醒目按钮、5 张脱敏演示真机带机壳与标题截图（`docs/screenshots/01..05.png`）、本地离线零遥测隐私说明、永久签名指纹与构建指南；已配齐 `.github/ISSUE_TEMPLATE/{bug_report,feature_request,config}.yml`（含隐私自查确认）。
- **永久 Release 签名与 CI 硬保护**：
  - GitHub Secrets 已配齐：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`；工作流 [`.github/workflows/android-ci-release.yml`](.github/workflows/android-ci-release.yml) 强制 `REQUIRE_RELEASE_SIGNING=true`、缺失任何 Secret 或 `apksigner` 证书指纹不匹配均立即终止发版。
  - 永久签名证书 SHA-256 指纹：`5F:CB:4B:09:A5:01:25:7F:A7:89:67:76:6F:B7:AC:47:77:70:DA:9D:23:80:39:E6:D8:87:6B:95:55:6B:2F:23`。

---

## 3. 版本号递增与发版规范（正式版沿用）

严格遵循 **SemVer 2.0.0（`MAJOR.MINOR.PATCH`）** + **Android `versionCode` 严格递增**：

| 变更级别 | `versionName` 示例 | `versionCode` | 适用场景 |
| :--- | :--- | :--- | :--- |
| **预发行测试版** | `1.0.0-beta.4` → `1.0.0-rc.1` | 每次发包严格 `+1` | 正式版前的公开测试 / 候选版（GitHub 自动标 Pre-release） |
| **正式首版** | `1.0.0` | `5`（接续 `beta.4` 的 `4`） | 首个面向长期日常使用的稳定正式版 |
| **PATCH（修订版）** | `1.0.0` → `1.0.1` | 严格 `+1` | 纯 Bug 修复、崩溃修补、小样式/文案优化（无大新功能） |
| **MINOR（次版本）** | `1.0.1` → `1.1.0` | 严格 `+1` | 向下兼容的新功能上线（如周期记账、小组件等），`PATCH` 归零 |
| **MAJOR（主版本）** | `1.x.x` → `2.0.0` | 严格 `+1` | 架构级大重构、颠覆性 UI 改版或重大数据模型演进，`MINOR`/`PATCH` 归零 |

- **发版三同步铁律**：每次发版前必须同步更新 `app/build.gradle.kts`（`versionCode` / `versionName`）、根目录 `CHANGELOG.md` 与 App 内 `ChangelogRegistry.kt`（单测 `ChangelogRegistryTest` 已自动强校验版本号同步）；Git Tag 必须严格等于 `v${versionName}`（如 `v1.0.0`）。
- **正式版更新日志归并规范**：内测期保留 `mvp`/`beta` 记录方便自测；**发布 `v1.0.0` 正式版时，将 App 内 `ChangelogRegistry.kt` 与 `CHANGELOG.md` 中的内测修补流水账归并清理为一条面向用户的精炼 `v1.0.0` 正式版发布说明**，此后 App 内更新日志只展示正式版（`1.0.0`、`1.0.1`、`1.1.0`...），`beta`/`rc` 仅留存在 GitHub Pre-release 页面。

---

## 4. 用户偏好与协作约定（新对话务必延续）

1. **先分析给方案、再自检、确认后动手**：需求不明确或涉及架构/体验取舍时主动询问，绝不盲猜乱改；对外部审查意见须结合真实源码与产品逻辑甄别，不机械照搬。
2. **未获明确授权绝不推送/发版**：默认只保存在本地，审阅 `feat` 信息确认后再 `git push` 或打 Tag。
3. **审美红线**：设置页图标坚持 Style A（`24dp` 圆润实心 + `onBackground`，全页零重复、相邻零撞脸）；弹窗按钮遵循 Miuix 简洁双按钮结构（不堆多余关闭胶囊）；卡片点击用 Miuix `PressFeedbackType.Sink / Tilt` + `showIndication = false` 杜绝生硬矩形黑框；界面文案不暴露第三方项目名（如 `KernelSU`，仅开源致谢页保留）；README 截图每张正下方配独立加粗页面名。
4. **交付习惯**：修改代码并验证后，附带可点击 `file://` Release / Debug APK 下载链接与验证指标。

---

## 5. 下一阶段更新方向备忘（按需由用户挑选排期）

### A. 正式版发布与收尾
1. **`v1.0.0` 正式版定版**：真机用 `beta.3` 通过 App 内更新覆盖升级到 `beta.4`，跑完 5 组实测清单（口语解析、隐私遮罩、历史导入余额、备份恢复与快照、WebDAV）无问题后，升级至 `1.0.0`（`versionCode = 5`），按规范归并更新日志并打 `v1.0.0` Tag 发布首个正式版。

### B. 记账效率与财务能力
2. **删除撤销条（Miuix `SnackbarHost`）**：删除账单后底部浮现 3 秒「已删除 · 撤销」轻提示条，防误删更顺手。
3. **周期记账 / 固定收支模板**：房租、会员订阅、月薪等支持定期模板一键记账或提醒。
4. **分分类预算与多维筛选导出**：在月度总预算基础上扩展单分类预算；账单页支持按账户/分类/金额/日期区间组合筛选与导出标准 CSV。
5. **多账本（长期 v1.2+）**：日常、旅行、装修等独立账本隔离统计。

### C. 系统融合与视觉质感
6. **桌面快捷方式 & 小组件（App Shortcuts / Glance Widget）**：长按图标直达精记/口语记账/转账；桌面卡片直显本月支出与预算进度。
7. **生物识别应用锁（BiometricPrompt）**：指纹/面容解锁进入账本，配合全局隐私遮罩完善安全闭环。
8. **HyperOS 折叠大标题 & 微缩趋势线**：启用 Miuix 原生 `TopAppBar` + `MiuixScrollBehavior` 滚动折叠大标题；可选在首页主卡内嵌 Vico 3 无轴微缩消费曲线（Sparkline）。
9. **品牌桌面图标升级 / 多图标切换（`<activity-alias>`）**：目前彩色图标按要求保持原样，后续有需要再排期。

---

## 6. 关键代码入口速查

- 外壳、隐私分发与 `miuix-nav` 路由：`app/src/main/java/com/dreamledger/app/ui/DreamAppShell.kt`、`ui/util/DreamPrivacyMask.kt`
- 液态玻璃底栏与物理引擎：`app/src/main/java/com/dreamledger/app/ui/components/glass/`
- 资产圆弧卡包：`app/src/main/java/com/dreamledger/app/ui/screens/assets/WalletCardDeck.kt`
- 记账与口语解析：`ui/screens/editor/`、`domain/util/NaturalLanguageBillParser.kt`
- 设置与二级页（主题/关于/日志/致谢/更新/恢复弹窗）：`app/src/main/java/com/dreamledger/app/ui/screens/settings/`
- 应用内更新与安装：`data/update/{AppUpdateRepository,AppUpdateModels,ApkInstaller}.kt`、`domain/util/SemVer.kt`
- 演示数据、余额同步与备份：`data/repository/LedgerRepository.kt`、`data/local/DatabaseSeeder.kt`、`data/backup/BackupManager.kt`
- CI 与强制验签发版：`.github/workflows/android-ci-release.yml`
