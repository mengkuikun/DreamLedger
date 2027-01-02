# DreamLedger（夢账）会话交接单（HANDOFF）

> **维护规则**：本文件是跨会话接力的**精简快照（永远覆写，不无限追加）**。新对话启动时请先阅读 [`AGENTS.md`](AGENTS.md) 与本文件，再按需查阅 [`docs/agent/`](docs/agent/) 专题文档。

---

## 1. 当前代码与发布基线

- **仓库**：`mengkuikun/DreamLedger`（**Public 公开仓库**，开源协议 **Apache-2.0**，见 [`LICENSE`](LICENSE)）
- **分支与同步状态**：`main` 与 `origin/main` 同步（含 `v1.1.0-beta.1` 发版提交与预发行 Tag）
- **最新预发行版本**：`v1.1.0-beta.1`（`versionCode = 7`，`versionName = "1.1.0-beta.1"`，GitHub Pre-release）
  - Release 页：`https://github.com/mengkuikun/DreamLedger/releases/tag/v1.1.0-beta.1`
  - 附件：`DreamLedger-v1.1.0-beta.1-release.apk` + `SHA256SUMS.txt`（由 GitHub Actions 自动完成单测、`lintDebug`、`REQUIRE_RELEASE_SIGNING=true` 与 `apksigner` 永久证书指纹强比对后自动上传）
- **最新正式稳定版本**：`v1.0.0`（`versionCode = 6`，`versionName = "1.0.0"`）
- **数据库与备份基线**：Room **v4**（`MIGRATION_1_2`、`MIGRATION_2_3`、`MIGRATION_3_4`，导出 Schema `{1,2,3,4}.json`）；JSON/WebDAV 备份支持 Schema **v1 / v2 / v3** 智能兼容（无卡券时仍输出 v2 兼容 `v1.0.0`，含卡券时输出 v3 防止旧版静默丢券）。

---

## 2. 本轮（v1.0.0 → v1.1.0-beta.1）已完成的核心功能

- **团购卡券夹（Room v4 无损升级）与口语囤券**：
  - 数据层：新增 `AccountType.PREPAID("卡券储值")`、`VoucherEntity`（`vouchers` 表）、`VoucherDao`、`MIGRATION_3_4` + [`4.json`](app/schemas/com.dreamledger.app.data.local.DreamDatabase/4.json)，以及纯 Kotlin 事务协调器 [`VoucherCoordinator`](app/src/main/java/com/dreamledger/app/data/repository/VoucherRepository.kt)（囤券转账、按次/自定义核销计支出、退券回款含手续费拆分、过期作废、未核销无损撤销），并防误删关联卡券的账户。
  - 界面层：资产页顶栏新增紧凑「卡券」入口，经 `miuix-nav` 进入 [`VouchersSubScreen.kt`](app/src/main/java/com/dreamledger/app/ui/screens/assets/VouchersSubScreen.kt)（汇总卡、待核销/已结束分组、新建/核销/退券/过期/撤销全套交互，全面接入 `LocalPrivacyMaskEnabled`、`tnum`、`rememberTextFieldState()`）。
  - 口语囤券：[`NaturalLanguageBillParser.kt`](app/src/main/java/com/dreamledger/app/domain/util/NaturalLanguageBillParser.kt) 新增显式囤券/次卡识别（`囤券/囤了/放卡券/待核销/N次卡`，自动避开 `PREPAID` 账户遮蔽且不误伤即买即用消费）；[`QuickNaturalBillSheet.kt`](app/src/main/java/com/dreamledger/app/ui/screens/editor/QuickNaturalBillSheet.kt) 每笔支出支持一键切换「转囤券 / 囤入卡券」，[`RecordEditorViewModel.saveNaturalBatch`](app/src/main/java/com/dreamledger/app/ui/screens/editor/RecordEditorViewModel.kt) 自动分流保存普通账单与团购卡券。
- **账单、统计与系统快捷入口增强**：
  - 账单页（[`LedgerScreen.kt`](app/src/main/java/com/dreamledger/app/ui/screens/ledger/LedgerScreen.kt) / [`LedgerViewModel.kt`](app/src/main/java/com/dreamledger/app/ui/screens/ledger/LedgerViewModel.kt)）新增跨全历史月份与收支类型搜索筛选，以及带倒计时与平滑进度条的 **4 秒无损撤销删除横幅**。
  - 统计页（[`StatsScreen.kt`](app/src/main/java/com/dreamledger/app/ui/screens/stats/StatsScreen.kt) / [`StatsCategoryDetailSubScreen.kt`](app/src/main/java/com/dreamledger/app/ui/screens/stats/StatsCategoryDetailSubScreen.kt)）新增分类流水二级明细页、大额异常波动检测与「原比例 / 平缓缩放（`ln(1 + yuan/10)`）」切换，以及 Vico 3 `DefaultCartesianMarker` 交互式滑动浮标。
  - 新增桌面长按静态快捷方式（[`shortcuts.xml`](app/src/main/res/xml/shortcuts.xml)：记一笔 / 口语记账 / 快速转账）及 `DreamDeepLinkParser` 联动。
- **口语记账精度、安全快照与更新下载加固**：
  - 口语解析新增两位数年份（`26年12月31日`）、相对年份（`去年`）、跨年首周智能回溯、全渠道结构化优惠立减标签（农行立减金、支付宝碰一下立减、满减、国补、云闪付立减等）与「给他人发红包/转账」支出防误判。
  - 安全快照（[`BackupManager.kt`](app/src/main/java/com/dreamledger/app/data/backup/BackupManager.kt) / [`BackupRestoreDialog.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/BackupRestoreDialog.kt)）实现空账本跳过覆写、可逆回滚互换、空快照强制二次确认与旧版 0 笔快照红字警示。
  - 更新下载（[`AppUpdateRepository.kt`](app/src/main/java/com/dreamledger/app/data/update/AppUpdateRepository.kt)）改用 HTTP/1.1 + 分阶段超时（15s/25s）+ 断连清理重试与清晰中文错误文案。

---

## 3. 版本号递增与发版规范

严格遵循 **SemVer 2.0.0（`MAJOR.MINOR.PATCH`）** + **Android `versionCode` 严格递增**：

- **发版三同步铁律**：每次发版必须同步更新 `app/build.gradle.kts`（`versionCode` / `versionName`）、根目录 `CHANGELOG.md` 与 App 内 `ChangelogRegistry.kt`（单测 `ChangelogRegistryTest` 自动强校验版本号一致）；Git Tag 严格等于 `v${versionName}`。
- **从 `v1.1.0-beta.1` 升正式版 `v1.1.0` 时**：实测 1–2 天收口微调后，将 `versionCode` 升为 `8`、`versionName` 升为 `"1.1.0"`，并将 `CHANGELOG.md` 与 `ChangelogRegistry.kt` 中的 `v1.1.0-beta.*` 合并为一条面向用户的正式 `v1.1.0` 更新说明。
- **永久签名证书 SHA-256 指纹**：`5F:CB:4B:09:A5:01:25:7F:A7:89:67:76:6F:B7:AC:47:77:70:DA:9D:23:80:39:E6:D8:87:6B:95:55:6B:2F:23`（GitHub Secrets 已配齐，CI 强制验签）。

---

## 4. 用户偏好与协作约定（新对话务必延续）

1. **先分析给方案、再自检、确认后动手**：需求不明确或涉及架构/体验/账务口径取舍时先给 2–3 个清晰方案与推荐项，确认后再写代码。
2. **未获明确授权绝不推送/发版**：默认只保存在本地，审阅 commit 信息与发布策略后再 `git push` 或打 Tag。
3. **隐私红线**：UI 示例、占位提示、文档与单测一律使用通用中性词汇，绝不写入用户的真实店名、地点或个人称呼。
4. **审美红线**：设置页图标坚持 Style A（`24dp` 圆润实心 + `onBackground`）；弹窗坚持 Miuix 简洁双按钮结构；卡片点击用 Miuix `PressFeedbackType.Sink / Tilt` + `showIndication = false`；界面文案不暴露第三方项目名（仅开源致谢页保留）。

---

## 5. 下一阶段更新方向备忘（按需由用户挑选排期）

1. **`v1.1.0` 正式版收口**：收集 `v1.1.0-beta.1` 真机使用反馈（团购卡券夹排序/过期提醒、口语囤券句式补充等），归并更新日志后正式发布 `v1.1.0`。
2. **生物识别应用锁（`BiometricPrompt`）**：指纹/面容解锁进入账本，配合全局隐私遮罩完善安全闭环。
3. **周期记账 / 固定收支模板**：房租、会员订阅、月薪等定期模板一键记账或提醒。
4. **关于页品牌头卡（`AboutBrandHeroCard`）背景二次打磨**：保留现有 3D 按压物理与彩蛋，重做背景材质与构图。
5. **桌面小组件（Glance Widget）与分分类预算 / CSV 导出**：桌面卡片直显本月支出与预算进度；账单页扩展多维条件筛选导出标准 CSV。
6. **账务对账进阶（后续版本按需）**：跨批次独立退款事件表、手记与导入单号持久关联、逐月生效独立预算、商户分类规则管理入口、多账本隔离。

---

## 6. 关键代码入口速查

- 外壳、隐私分发与 `miuix-nav` 路由：`app/src/main/java/com/dreamledger/app/ui/DreamAppShell.kt`、`ui/util/DreamPrivacyMask.kt`
- 液态玻璃底栏与物理引擎：`app/src/main/java/com/dreamledger/app/ui/components/glass/`
- 资产 3D 堆叠卡包与团购卡券夹：`app/src/main/java/com/dreamledger/app/ui/screens/assets/{WalletCardDeck,WalletDeckPhysics,VouchersSubScreen,VouchersViewModel}.kt`
- 记账与口语解析：`ui/screens/editor/`、`domain/util/NaturalLanguageBillParser.kt`
- 账单搜索、撤销与统计明细：`ui/screens/ledger/`、`ui/screens/stats/{StatsScreen,StatsCategoryDetailSubScreen}.kt`
- 数据、卡券事务与智能备份：`data/local/DreamDatabase.kt`、`data/repository/{LedgerRepository,VoucherRepository}.kt`、`data/backup/BackupManager.kt`
- 应用内更新与强制验签 CI：`data/update/AppUpdateRepository.kt`、`.github/workflows/android-ci-release.yml`
