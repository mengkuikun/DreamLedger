# DreamLedger（夢账）会话交接单（HANDOFF）

> **维护规则**：本文件是跨会话接力的**精简快照（永远覆写，不无限追加）**。新对话启动时请先阅读 [`AGENTS.md`](AGENTS.md) 与本文件，再按需查阅 [`docs/agent/`](docs/agent/) 专题文档。

---

## 1. 当前代码与发布基线

- **仓库**：`mengkuikun/DreamLedger`（**Public 公开仓库**，开源协议 **Apache-2.0**，见 [`LICENSE`](LICENSE)）
- **分支与同步状态**：`main` 与 `origin/main` 完全同步（含 `v1.0.0-beta.5` 发版提交与 Tag）
- **最新已发布版本**：`v1.0.0-beta.5`（`versionCode = 5`，`versionName = "1.0.0-beta.5"`，GitHub Pre-release）
  - Release 页：`https://github.com/mengkuikun/DreamLedger/releases/tag/v1.0.0-beta.5`
  - 附件：`DreamLedger-v1.0.0-beta.5-release.apk` + `SHA256SUMS.txt`（由 GitHub Actions 自动完成单测、`lintDebug`、`REQUIRE_RELEASE_SIGNING=true` 与 `apksigner` 永久证书指纹强比对后自动上传）
- **自动化验证基线**：22 个测试套件 **85 / 85** JVM 单测与端到端回归通过；`lintDebug` **0 错误**；Debug & Release R8 **0 编译警告**。

---

## 2. 已完成的核心架构与关键状态

- **导航与转场**：官方 `miuix-nav-android:0.9.4`（`NavDisplay` + `rememberNavSystemCornerRadius()`），零闪屏预测性返回，支持「整页滑出揭开 / 缩放悬浮预览 / 关闭」三档；编译目标 **JDK 21**。
- **外观、主题工作室与关于页头卡**：
  - [`ThemeSubScreen.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/ThemeSubScreen.kt) 含独立「跟随系统/浅色/深色」、完整 Miuix 0.9.4 Monet 参数（开关、预设/OkHsv 强调色、9 种 `ThemePaletteStyle`、`SPEC_2021`/`SPEC_2025`）及实时联动配色与三档液态玻璃底栏的微型手机预览。
  - [`AboutBrandHeroCard`](app/src/main/java/com/dreamledger/app/ui/screens/settings/SettingsSubScreens.kt) 已升级为真实矢量图标、极光渐变与磨砂银币星芒背景、点图标果冻彩蛋（4 条轮播标语）、一键复制版本与设备诊断信息胶囊，以及 1:1 对齐 Miuix 原生 `PressFeedbackType.Tilt` 的对角支点 3D 按压物理（`±8°` / `12x` 焦距 / `spring(0.6f, 400f)`，滑动超 `touchSlop` 自动释放）。
- **视觉、隐私与双模式 3D 堆叠资产卡包**：
  - 低饱和 Monet 联动 Tonal 顶部卡片 + `PressFeedbackType.Tilt / Sink`、月度预算进度条、账单长按「再来一笔/删除」。
  - 资产页卡包（[`WalletCardDeck.kt`](app/src/main/java/com/dreamledger/app/ui/screens/assets/WalletCardDeck.kt) + [`WalletDeckPhysics.kt`](app/src/main/java/com/dreamledger/app/ui/screens/assets/WalletDeckPhysics.kt)）已基于官方 Compose `VerticalPager` / `HorizontalPager` 重构为**上下（默认）/ 左右一键持久化切换的双模式 3D 高弧循环堆叠翻卡**：保留最多 3 层背卡（同屏 4 张）、高弧跃出后定点 `zIndex` 交接回落尾部、限速阻尼（`VelocityCappedTargetedFlingBehavior` `550dp/s` 上限 + `frictionMultiplier = 24f` + `spring(0.86f, 125f)`）杜绝快滑动画消失与筛选切换回弹，配套 `WalletDeckPhysicsTest` 覆盖 1/2/3/4/5+ 张卡像素连续性回归。
  - 根级 [`LocalPrivacyMaskEnabled`](app/src/main/java/com/dreamledger/app/ui/util/DreamPrivacyMask.kt) 消除切页闪现，全面覆盖账单长按快捷弹窗、统计页总金额/日均月均/Vico Y 轴刻度/甜甜圈中心/分类明细、转账源账户余额及导入历史记录；选文件后的待导入核对预览默认可见并在汇总栏右侧配有独立小眼睛可一键临时遮罩。
- **新手引导与设置页稳定性修复**：
  - [`MainActivity.kt`](app/src/main/java/com/dreamledger/app/MainActivity.kt) + [`DreamAppShell.kt`](app/src/main/java/com/dreamledger/app/ui/DreamAppShell.kt) 通过 `initialValue = null` + `preferencesLoaded` 门控彻底消除冷启动首帧因 DataStore 未就绪导致的新手引导一闪而过。
  - [`SettingsScreen.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/SettingsScreen.kt) 修复使用引导完成后每次进入设置页反复自动滚动到数据备份区的遗留问题（`try/finally` 消费滚动信号 + 按更新横幅显隐动态计算 `dataSectionIndex`），重播引导时经 `OnboardingAnchorRegistry.remove(...)` 清理跨页旧锚点，并统一为日志导出与外部账单 SAF 读写补齐 `runCatching` + `flush()` 容错。
- **App 内检查更新（3 档模式 + 清理机制 + Fail-Closed SHA-256 强校验）**：
  - [`AppUpdateRepository.kt`](app/src/main/java/com/dreamledger/app/data/update/AppUpdateRepository.kt) + [`SemVer.kt`](app/src/main/java/com/dreamledger/app/domain/util/SemVer.kt) + [`ApkInstaller.kt`](app/src/main/java/com/dreamledger/app/data/update/ApkInstaller.kt) + [`AppUpdateDialog.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/AppUpdateDialog.kt)。
  - 自动检查更新升级为 3 档 `AutoUpdateCheckMode`（**关闭[默认]** / **仅底栏红点与设置横幅提示** / **启动弹窗提醒**），CI 发版自动提取 `CHANGELOG.md` 写入 Release 正文，对话框优先展示人话更新日志并固定安装权限引导卡，安装器缓存自带过期/取消清理；Fail-Closed SHA-256 强校验与 `ETag` 304 / `releases.atom` 零配额兜底全量生效。
- **账务一致性、口语解析与备份安全**：
  - [`LedgerRepository.kt`](app/src/main/java/com/dreamledger/app/data/repository/LedgerRepository.kt) 统一 `importBatchId` + `affectsBalance` 余额判定：关闭「同步更新账户余额」导入的历史流水，在单笔编辑、改金额、换账户、单笔删除与整批撤销时均严格不动真实账户余额。
  - [`NaturalLanguageBillParser.kt`](app/src/main/java/com/dreamledger/app/domain/util/NaturalLanguageBillParser.kt) 支持显式跨日与省月日期继承（`12月25日...，26日/26号...`）、中英文量词过滤、单笔优惠/实付归并、多笔合计后整单实付/优惠按原价 `BigDecimal` 精确整数分比例分摊与顶部微调提醒。
  - [`BackupManager.kt`](app/src/main/java/com/dreamledger/app/data/backup/BackupManager.kt)（Schema v2，向下兼容 v1）+ [`BackupRestoreDialog.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/BackupRestoreDialog.kt)：恢复前对比预览、重复 ID/未知类型/异常转账拦截、`fsync` 原子安全快照与落库笔数回查；清空有流水账本前自动留存安全快照，回滚弹窗内置「删除此安全快照」清理入口。
- **全量 `TextFieldState` 迁移与键盘防压扁**：全项目全部 11 处 `TextField` 均已采用 `rememberTextFieldState()` 单向同步彻底根治拼音光标跳首；弹窗/底部表单统一弹性滚动布局保护底部按钮。
- **永久 Release 签名与 CI 硬保护**：
  - GitHub Secrets 已配齐：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`；工作流 [`.github/workflows/android-ci-release.yml`](.github/workflows/android-ci-release.yml) 强制 `REQUIRE_RELEASE_SIGNING=true`、缺失任何 Secret 或 `apksigner` 证书指纹不匹配均立即终止发版。
  - 永久签名证书 SHA-256 指纹：`5F:CB:4B:09:A5:01:25:7F:A7:89:67:76:6F:B7:AC:47:77:70:DA:9D:23:80:39:E6:D8:87:6B:95:55:6B:2F:23`。

---

## 3. 版本号递增与发版规范（正式版沿用）

严格遵循 **SemVer 2.0.0（`MAJOR.MINOR.PATCH`）** + **Android `versionCode` 严格递增**：

| 变更级别 | `versionName` 示例 | `versionCode` | 适用场景 |
| :--- | :--- | :--- | :--- |
| **预发行测试版** | `1.0.0-beta.4` → `1.0.0-beta.5` / `1.0.0-rc.1` | 每次发包严格 `+1` | 正式版前的公开测试 / 候选版（GitHub 自动标 Pre-release） |
| **正式首版** | `1.0.0` | 严格接续上一版 `+1` | 首个面向长期日常使用的稳定正式版 |
| **PATCH（修订版）** | `1.0.0` → `1.0.1` | 严格 `+1` | 纯 Bug 修复、崩溃修补、小样式/文案优化（无大新功能） |
| **MINOR（次版本）** | `1.0.1` → `1.1.0` | 严格 `+1` | 向下兼容的新功能上线（如周期记账、小组件等），`PATCH` 归零 |
| **MAJOR（主版本）** | `1.x.x` → `2.0.0` | 严格 `+1` | 架构级大重构、颠覆性 UI 改版或重大数据模型演进，`MINOR`/`PATCH` 归零 |

- **发版三同步铁律**：每次发版前必须同步更新 `app/build.gradle.kts`（`versionCode` / `versionName`）、根目录 `CHANGELOG.md` 与 App 内 `ChangelogRegistry.kt`（单测 `ChangelogRegistryTest` 已自动强校验版本号同步）；Git Tag 必须严格等于 `v${versionName}`（如 `v1.0.0-beta.5` / `v1.0.0`）。
- **正式版更新日志归并规范**：内测期保留 `mvp`/`beta` 记录方便自测；**发布 `v1.0.0` 正式版时，将 App 内 `ChangelogRegistry.kt` 与 `CHANGELOG.md` 中的内测修补流水账归并清理为一条面向用户的精炼 `v1.0.0` 正式版发布说明**，此后 App 内更新日志只展示正式版（`1.0.0`、`1.0.1`、`1.1.0`...），`beta`/`rc` 仅留存在 GitHub Pre-release 页面。

---

## 4. 用户偏好与协作约定（新对话务必延续）

1. **先分析给方案、再自检、确认后动手**：需求不明确或涉及架构/体验取舍时主动询问，绝不盲猜乱改；对外部审查意见须结合真实源码与产品逻辑甄别，不机械照搬。
2. **未获明确授权绝不推送/发版**：默认只保存在本地，审阅 `feat` 信息确认后再 `git push` 或打 Tag。
3. **审美红线**：设置页图标坚持 Style A（`24dp` 圆润实心 + `onBackground`，全页零重复、相邻零撞脸）；弹窗按钮遵循 Miuix 简洁双按钮结构（不堆多余关闭胶囊）；卡片点击用 Miuix `PressFeedbackType.Sink / Tilt` + `showIndication = false` 杜绝生硬矩形黑框；界面文案不暴露第三方项目名（如 `KernelSU`，仅开源致谢页保留）；README 截图每张正下方配独立加粗页面名。
4. **交付习惯**：修改代码并验证后，附带可点击 `file://` Release / Debug APK 下载链接与验证指标。

---

## 5. 下一阶段更新方向备忘（按需由用户挑选排期）

### A. 近期遗留打磨与发版（优先备忘，勿忘）
1. **关于页品牌头卡（`AboutBrandHeroCard`）视觉背景二次打磨**：保留当前已对齐 Miuix `PressFeedbackType.Tilt` 的 3D 按压手感与点图标彩蛋，下版本重新设计卡片背景构图与材质（用户反馈当前磨砂银币背景仍较一般）。
2. **可选微调 · 引导弹窗防跳广告工具误杀**：真机日志实锤，手机开启 GKD / 李跳跳等全局跳开屏广告无障碍服务时，会在首次启动约 570ms 后自动点击 [`SpotlightOnboardingOverlay.kt`](app/src/main/java/com/dreamledger/app/ui/components/onboarding/SpotlightOnboardingOverlay.kt) 右上角「跳过」按钮导致引导被关闭（非 App 本身 Bug，当前按用户意见暂不动，后续若想兼顾跳广告用户可将文案改为「退出引导」或「暂不查看」）。
3. **真机覆盖验证后切 `v1.0.0` 正式版（`versionCode = 6`）**：用 `beta.4` 通过 App 内更新直接升级到 `beta.5`，确认三档更新提醒、双模式 3D 卡包、冷启动引导与设置页修复均无异常后，按规范归并更新日志并发布首个正式版 `v1.0.0`。

### B. 记账效率与财务能力
5. **删除撤销条（Miuix `SnackbarHost`）**：删除账单后底部浮现 3 秒「已删除 · 撤销」轻提示条，防误删更顺手。
6. **周期记账 / 固定收支模板**：房租、会员订阅、月薪等支持定期模板一键记账或提醒。
7. **分分类预算与多维筛选导出**：在月度总预算基础上扩展单分类预算；账单页支持按账户/分类/金额/日期区间组合筛选与导出标准 CSV。
8. **多账本（长期 v1.2+）**：日常、旅行、装修等独立账本隔离统计。
9. **账务对账进阶能力（需 Room v4 迁移，v1.1+ 按需排期）**：
   - **跨批次独立退款事件**：新增独立退款事件表，记录退款标识、原单引用、到账时间与金额，支持跨月账单导入时回写原单净消费（消费归属原消费月，现金流按到账日）与多次部分退款，撤原单前检查依赖。
   - **手记与导入单号持久关联**：为无外部单号的手记建立独立单号关联表，跳过/关联后再次重导同一账单文件可直接精确识别，撤销批次只解绑关联不动原手记。
   - **逐月生效独立预算**：按「仅所选月 / 从所选月起」保存预算覆盖记录，修改新月份默认预算时历史已结月份保持原值不变。
   - **商户分类规则管理入口**：设置页提供只读/编辑/删除已学习商户规则的轻量管理列表。

### C. 系统融合与视觉质感
10. **桌面快捷方式 & 小组件（App Shortcuts / Glance Widget）**：长按图标直达精记/口语记账/转账；桌面卡片直显本月支出与预算进度。
11. **生物识别应用锁（BiometricPrompt）**：指纹/面容解锁进入账本，配合全局隐私遮罩完善安全闭环。
12. **HyperOS 折叠大标题 & 微缩趋势线**：启用 Miuix 原生 `TopAppBar` + `MiuixScrollBehavior` 滚动折叠大标题；可选在首页主卡内嵌 Vico 3 无轴微缩消费曲线（Sparkline）。
13. **品牌桌面图标升级 / 多图标切换（`<activity-alias>`）**：目前彩色图标按要求保持原样，后续有需要再排期。

---

## 6. 关键代码入口速查

- 外壳、隐私分发与 `miuix-nav` 路由：`app/src/main/java/com/dreamledger/app/ui/DreamAppShell.kt`、`ui/util/DreamPrivacyMask.kt`
- 液态玻璃底栏与物理引擎：`app/src/main/java/com/dreamledger/app/ui/components/glass/`
- 资产双模式 3D 堆叠卡包：`app/src/main/java/com/dreamledger/app/ui/screens/assets/{WalletCardDeck,WalletDeckPhysics}.kt`
- 记账与口语解析：`ui/screens/editor/`、`domain/util/NaturalLanguageBillParser.kt`
- 设置与二级页（主题/关于/日志/致谢/更新/恢复弹窗）：`app/src/main/java/com/dreamledger/app/ui/screens/settings/`
- 应用内更新与安装：`data/update/{AppUpdateRepository,AppUpdateModels,ApkInstaller}.kt`、`domain/util/SemVer.kt`
- 演示数据、余额同步与备份：`data/repository/LedgerRepository.kt`、`data/local/DatabaseSeeder.kt`、`data/backup/BackupManager.kt`
- CI 与强制验签发版：`.github/workflows/android-ci-release.yml`
