# DreamLedger（夢账）会话交接单（HANDOFF）

> **维护规则**：本文件是跨会话接力的**精简快照（永远覆写，不无限追加）**。新对话启动时请先阅读 [`AGENTS.md`](AGENTS.md) 与本文件，再按需查阅 [`docs/agent/`](docs/agent/) 专题文档。

---

## 1. 当前代码与发布基线

- **仓库**：`mengkuikun/DreamLedger`（当前为 Private，开源协议 **Apache-2.0**，见 [`LICENSE`](LICENSE)）
- **分支与最新提交**：`main` @ `a8d6c5a`（与 `origin/main` 完全同步）
- **最新已发布版本**：`v1.0.0-beta.2`（`versionCode = 2`，`versionName = "1.0.0-beta.2"`，GitHub Pre-release）
  - Release 页：`https://github.com/mengkuikun/DreamLedger/releases/tag/v1.0.0-beta.2`
  - 附件：`DreamLedger-v1.0.0-beta.2-release.apk`（`2.4M`）+ `SHA256SUMS.txt`
- **自动化验证基线**：16 个测试套件 **57 / 57** JVM 单测与端到端仿真通过；`lintDebug` **0 错误 0 警告**；Release R8 **0 编译警告**。

---

## 2. 已完成的核心架构与关键状态

- **导航与转场**：官方 `miuix-nav-android:0.9.4`（`NavDisplay` + `rememberNavSystemCornerRadius()`），零闪屏预测性返回，支持「整页滑出揭开 / 缩放悬浮预览 / 关闭」三档；编译目标 **JDK 21**。
- **外观与主题工作室**：[`ThemeSubScreen.kt`](app/src/main/java/com/dreamledger/app/ui/screens/settings/ThemeSubScreen.kt) 含独立「跟随系统/浅色/深色」、完整 Miuix 0.9.4 Monet 参数（开关、预设/OkHsv 强调色、9 种 `ThemePaletteStyle`、`SPEC_2021`/`SPEC_2025`）及实时联动配色与三档液态玻璃底栏的微型手机预览。
- **视觉与资产卡包**：低饱和 Monet 联动 Tonal 顶部卡片 + `PressFeedbackType.Tilt / Sink`、月度预算进度条、全局隐私遮罩、账单长按「再来一笔/删除」；资产页为原创圆弧循环翻牌卡包（[`WalletCardDeck.kt`](app/src/main/java/com/dreamledger/app/ui/screens/assets/WalletCardDeck.kt)）与分组列表双视图。
- **设置体系与引导**：
  - 全设置体系采用 **27 枚零重复** `24dp` 高对比 `onBackground` 圆润实心矢量（26 枚 Material Symbols Rounded + `ic_pref_github.xml`，见 `res/drawable/ic_pref_*.xml`）。
  - 更新日志默认全收起 + 手风琴互斥展开；更新日志与开源致谢卡片统一使用 Miuix `Card(pressFeedbackType = PressFeedbackType.Sink, showIndication = false)` 消除按压黑框。
  - 6 步聚光灯引导：第 5 步临时预览圆弧卡包，第 6 步精准框选顶部 2 项防截断。
- **账务、首装与备份**：
  - 首装为干净空白账本（5 个 `¥0.00` 账户 + 16 分类）；设置页提供独立批次 `dream_demo_seed_v1` 的「加载/撤回演示数据」，按分精确回滚不污染真实账单。
  - [`BackupManager.kt`](app/src/main/java/com/dreamledger/app/data/backup/BackupManager.kt) 为 **Schema v2**（含账户、分类、账单、导入批次、商户规则、月度预算与货币符号，100% 兼容 v1），本地 JSON 与 WebDAV（Keystore AES-256-GCM 加密）共用。
- **桌面图标**：在原彩色图标上补齐了 Android 13+ `<monochrome>` 单色层（彩色默认图标按用户意愿暂保持原样）。
- **永久 Release 签名与 CI**：
  - GitHub Secrets 已配齐：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`；工作流 [`.github/workflows/android-ci-release.yml`](.github/workflows/android-ci-release.yml) 已验证成功签名并自动清理临时文件。
  - 公开证书 SHA-256 指纹：`5F:CB:4B:09:A5:01:25:7F:A7:89:67:76:6F:B7:AC:47:77:70:DA:9D:23:80:39:E6:D8:87:6B:95:55:6B:2F:23`。

---

## 3. 版本号递增与发版规范（正式版沿用）

严格遵循 **SemVer 2.0.0（`MAJOR.MINOR.PATCH`）** + **Android `versionCode` 严格递增**：

| 变更级别 | `versionName` 示例 | `versionCode` | 适用场景 |
| :--- | :--- | :--- | :--- |
| **预发行测试版** | `1.0.0-beta.2` → `1.0.0-rc.1` | 每次发包严格 `+1` | 正式版前的公开测试 / 候选版（GitHub 自动标 Pre-release） |
| **正式首版** | `1.0.0` | `3`（接续 `beta.2` 的 `2`） | 首个面向长期日常使用的稳定正式版 |
| **PATCH（修订版）** | `1.0.0` → `1.0.1` | 严格 `+1` | 纯 Bug 修复、崩溃修补、小样式/文案优化（无大新功能） |
| **MINOR（次版本）** | `1.0.1` → `1.1.0` | 严格 `+1` | 向下兼容的新功能上线（如检查更新、周期记账、小组件等），`PATCH` 归零 |
| **MAJOR（主版本）** | `1.x.x` → `2.0.0` | 严格 `+1` | 架构级大重构、颠覆性 UI 改版或重大数据模型演进，`MINOR`/`PATCH` 归零 |

- **发版三同步铁律**：每次发版前必须同步更新 `app/build.gradle.kts`（`versionCode` / `versionName`）、根目录 `CHANGELOG.md` 与 App 内 `ChangelogRegistry.kt`；Git Tag 必须严格等于 `v${versionName}`（如 `v1.0.0`），确保后续「App 内检查更新」SemVer 对比 100% 准确。
- **正式版更新日志归并规范**：内测期保留 `mvp`/`beta` 记录方便自测；**发布 `v1.0.0` 正式版时，将 App 内 `ChangelogRegistry.kt` 与 `CHANGELOG.md` 中的内测修补流水账归并清理为一条面向用户的精炼 `v1.0.0` 正式版发布说明**，此后 App 内更新日志只展示正式版（`1.0.0`、`1.0.1`、`1.1.0`...），`beta`/`rc` 仅留存在 GitHub Pre-release 页面。

---

## 4. 用户偏好与协作约定（新对话务必延续）

1. **先分析给方案、再自检、确认后动手**：需求不明确或涉及架构/体验取舍时主动询问，绝不盲猜乱改。
2. **未获明确授权绝不推送/发版**：默认只保存在本地，审阅 `feat` 信息确认后再 `git push` 或打 Tag。
3. **审美红线**：设置页图标坚持 Style A（`24dp` 圆润实心 + `onBackground`，全页零重复、相邻零撞脸）；卡片点击用 Miuix `PressFeedbackType.Sink / Tilt` + `showIndication = false` 杜绝生硬矩形黑框；界面文案不暴露第三方项目名（如 `KernelSU`，仅开源致谢页保留）。
4. **交付习惯**：修改代码并验证后，附带可点击 `file://` Release / Debug APK 下载链接与验证指标。

---

## 5. 下一阶段更新方向备忘（按需由用户挑选排期）

### A. 正式版发布与工程质量
1. **`v1.0.0` 正式版定版**：真机充分使用 `beta.2` 无问题后，按规范升级至 `1.0.0`（`versionCode = 3`），决定是否公开仓库并发布正式版。
2. **App 内检查更新**：基于现有 `OkHttp 5` + `kotlinx.serialization` 查询 GitHub Releases API，按 SemVer 对比版本号（可选接收预发行版、展示日志与 SHA-256；支持轻量跳转下载或应用内直装）。*前提：仓库公开或提供公开清单 URL。*
3. **CI 提速（绝不删审核，反而更严）**：不删任何测试与检查！仅消除两台机器重复冷编译——Tag 发版改为单机按序跑 `testDebugUnitTest + lintDebug + assembleRelease`（顺带把 `lintDebug` 纳入云端强制门禁）并开启 Gradle 构建缓存，耗时可从 ~14 分钟压至 ~5–6 分钟。

### B. 记账效率与财务能力
4. **删除撤销条（Miuix `SnackbarHost`）**：删除账单后底部浮现 3 秒「已删除 · 撤销」轻提示条，防误删更顺手。
5. **周期记账 / 固定收支模板**：房租、会员订阅、月薪等支持定期模板一键记账或提醒。
6. **分分类预算与多维筛选导出**：在月度总预算基础上扩展单分类预算；账单页支持按账户/分类/金额/日期区间组合筛选与导出标准 CSV。
7. **多账本（长期 v1.2+）**：日常、旅行、装修等独立账本隔离统计。

### C. 系统融合与视觉质感
8. **桌面快捷方式 & 小组件（App Shortcuts / Glance Widget）**：长按图标直达精记/口语记账/转账；桌面卡片直显本月支出与预算进度。
9. **生物识别应用锁（BiometricPrompt）**：指纹/面容解锁进入账本，配合隐私遮罩完善安全闭环。
10. **HyperOS 折叠大标题 & 微缩趋势线**：启用 Miuix 原生 `TopAppBar` + `MiuixScrollBehavior` 滚动折叠大标题；可选在首页主卡内嵌 Vico 3 无轴微缩消费曲线（Sparkline）。
11. **品牌桌面图标升级 / 多图标切换（`<activity-alias>`）**：目前彩色图标按要求保持原样，后续有需要再排期。

---

## 6. 关键代码入口速查

- 外壳与 `miuix-nav` 路由：`app/src/main/java/com/dreamledger/app/ui/DreamAppShell.kt`
- 液态玻璃底栏与物理引擎：`app/src/main/java/com/dreamledger/app/ui/components/glass/`
- 资产圆弧卡包：`app/src/main/java/com/dreamledger/app/ui/screens/assets/WalletCardDeck.kt`
- 设置与二级页（主题/关于/日志/致谢）：`app/src/main/java/com/dreamledger/app/ui/screens/settings/`
- 聚光灯引导：`app/src/main/java/com/dreamledger/app/ui/components/onboarding/SpotlightOnboardingOverlay.kt`
- 演示数据与备份：`data/local/DatabaseSeeder.kt`、`data/backup/BackupManager.kt`
- CI 与自动签名发版：`.github/workflows/android-ci-release.yml`
