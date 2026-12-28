# 夢账（DreamLedger）

> [!NOTE]
> **当前处于公开 Beta 测试阶段（`v1.0.0-beta.3`）**：核心账务、余额一致性与备份回滚已通过全量自动化回归测试，但仍处于持续打磨期。日常使用建议定期通过「本地 JSON」或「WebDAV 云备份」留存副本，欢迎通过 Issues 反馈体验建议或问题。

一款基于原生 Android（Kotlin + Jetpack Compose）构建的现代个人记账应用，融合 **KernelSU × Miuix** 的澎湃极简卡片美学与 **Kyant0 真·液态玻璃**分体悬浮底栏，面向 **120Hz / 144Hz 高刷设备**深度优化。

## 核心亮点

- **KernelSU × Miuix 原生质感界面**
  - 以 `miuix` 为唯一主题与组件底座，浅色模式采用柔灰画布托起纯白 G2 超椭圆卡片，深色模式采用 AMOLED 纯黑底 + 深灰卡片，支持 **跟随系统 / 浅色 / 深色 / Monet 动态取色**。
  - 首页与资产页配备正统 KernelSU / HyperOS 低饱和 Monet 联动柔光状态主卡（`PressFeedbackType.Tilt` 3D 按压、顶部镜面高光细边与右下角低透明水印）与可点击跳转统计的双列指标卡（`PressFeedbackType.Sink`），支持动效年月胶囊切换与全页面 **KernelSU 同源列表触顶/触底轻震**（独立开关控制）。
  - 资产页升级为 **循环弧线翻卡堆（Circular Arc Flip Deck）**：固定舞台零嵌套滚动冲突，支持上下滑动正弦弧无限循环翻卡、常驻焦点卡快捷操作与最近 3 笔流水、分类筛选胶囊、账户 `OkHsvColorPicker` 自由调色，以及右上角一键切换「卡包 ↔ 分组列表」。
- **Kyant0 真·液态玻璃分体悬浮底栏**
  - 基于 `Kyant0/AndroidLiquidGlass`（`io.github.kyant0:backdrop`）打造左右材质同源的分体悬浮 Dock：左侧为 4-Tab（账单 / 统计 / 资产 / 设置）液态玻璃滑动胶囊，支持**整栏拖拽、快甩惯性过冲、左右完全对称的刹车果冻回弹与真实透镜折射/色散**；右侧为同源圆形液态玻璃「`+` 记一笔」按钮（**单点精准记账 / 长按口语极速记账**）。
  - 严格控制玻璃实例预算，支持三级优雅降级：**Android 13+（API 33+）完整 AGSL 透镜折射 / Android 12（API 31–32）模糊毛玻璃 / Android 8–11（API 26–30）高光半透明磨砂**。
  - 设置页提供完全独立的双通道触感开关：**「底栏与控件触感」** 与 **「列表触顶/触底轻震」**，并将「主题与外观」「关于夢账」「更新日志时间线」「第三方开源库致谢」升级为原生 `miuix-nav` 二级页面，内置零依赖 6 步 **聚光灯使用引导**（支持随时重看）与 **App 内检查更新及 SHA-256 强校验直装**（支持稳定版 / Beta 测试版通道切换，关闭自动检查即零联网）。
- **120Hz / 144Hz 高刷优先性能体系**
  - 启动主动匹配当前物理分辨率下的最高刷新率 `Display.Mode`（支持 90 / 120 / 144Hz+）。
  - 底栏拖拽、卡包切卡与聚光灯引导均在 `graphicsLayer` 阶段零重组运行；数据库、分组统计、账单解析与 WebDAV 请求全异步离主线程。
  - 设置页内置可选 **实时 FPS / P95 帧耗时监测浮标（FPS HUD）** 与 **本地环形崩溃/诊断日志**（自动脱敏凭据，支持应用内查看、复制与 SAF 导出 `.log`）。
- **完整记账、口语解析、账单导入与云同步闭环**
  - **首页账单与记账**：月度切换、关键字搜索、月度预算胶囊进度条（含剩余日均可用）、全局零闪现金额隐私遮罩、账单单行长按快捷菜单（「再来一笔」/「删除」）、支出/收入/转账编辑与记账计算器键盘（支持 `28.5+12` 边算边记），全程使用整数分（`Long`）精确记账与 Room `@Transaction` 原子余额同步。
  - **长按 `+` 离线口语极速记账**：纯本地零延迟解析一句话连续多笔消费（如 `昨天 午餐32，拿铁18，打车15`、`打车25元，优惠5元，实付20元`、`昨天吃饭一百二，今天早餐八块五`），支持中文数字与万/千单位、跨日流式继承、量词过滤、优惠实付归并、合计核对提醒、15 家银行品牌匹配、未建账户提醒、多笔预览原地微调与一键批量入账；同时支持 `dreamledger://add` 外部快捷记账协议。
  - **微信 / 支付宝官方账单离线导入与交互预览**：零重型依赖纯 Kotlin 解析微信 `.xlsx`（2025 年 7 月起新格式）/ 旧版 `.csv` 与支付宝新旧版 `.csv`（UTF-8 / GB18030 自动探测）；支持交易单号唯一去重、中性流转过滤、部分退款冲减原支出、单行修改分类与商户规则自动学习、**「同步更新账户余额」开关（默认关闭且单笔删改/整批撤销均严守余额口径）** 及 **一键整批撤销**。
  - **统计分析与资产管理**：基于 **Vico 3** 实现按月折线面积图、按年柱状图与分类环形占比；支持多账户循环翻卡堆与分组列表双视图、随时校准真实余额与账户间转账。
  - **本地与 WebDAV 云备份**：支持 SAF 本地 JSON（Schema v2，向下兼容 v1）全量导出与恢复；内置基于 **OkHttp 5** 的标准 RFC 4918 WebDAV 云同步（支持坚果云、InfiniCLOUD、Nextcloud/NAS 与远端缺失目录自动逐级 `MKCOL` 创建），密码经 **Android Keystore AES-256-GCM** 加密存储；本地与云端恢复统一配备**恢复前对比预览、异常/空账本拦截、强制原子安全快照（失败即中止）与设置页可见一键回滚入口**。

## 技术栈

| 分类 | 选用库 |
| :--- | :--- |
| 语言与 UI | Kotlin `2.4.21` · Jetpack Compose（BOM `2026.12.00`） |
| 设计系统 | `top.yukonga.miuix.kmp:miuix-{ui,preference,squircle,nav}-android:0.9.4` |
| 液态玻璃 & 平滑圆角 | `io.github.kyant0:backdrop-android:2.0.2` · `io.github.kyant0:shapes-android:1.2.1` |
| 图标与图表 | `com.composables:icons-lucide-android:2.2.1` · `com.patrykandpatrick.vico:compose:3.4.0` |
| 网络与安全 | `com.squareup.okhttp3:okhttp:5.5.1` · Android Keystore AES-256-GCM |
| 持久化与注入 | AndroidX Room `2.8.5`（Schema v3 无损迁移） · DataStore `1.3.0` · Hilt `2.61` · `kotlinx.serialization` |
| 构建与发布 | AGP `9.5.3` · Gradle `9.6.0` · KSP2 `2.3.16` · ProfileInstaller `1.4.1` · R8 Full Mode · GitHub Actions CI/Release |

## 构建与测试

要求：JDK 21+，Android SDK（`compileSdk 37.2`，`minSdk 26`，`targetSdk 36`）。

```bash
# 运行全部 JVM 单元测试与端到端仿真（22 个测试套件共 80 项）
./gradlew testDebugUnitTest

# 运行 Android Lint 静态检查
./gradlew lintDebug

# 构建 Debug APK
./gradlew assembleDebug

# 构建 Release R8 优化 APK（推荐用于真机高刷实测，体积约 2.4 MB）
./gradlew assembleRelease
```

## 开源协议

本项目基于 **[Apache License 2.0](LICENSE)** 开源协议发布。

> 变更记录请见 [`CHANGELOG.md`](CHANGELOG.md)；AI Agent 协作与防坑规范请见 [`AGENTS.md`](AGENTS.md) 及 [`docs/agent/`](docs/agent/) 按需专题文档。
