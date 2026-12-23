# 夢账（DreamLedger）

一款基于原生 Android（Kotlin + Jetpack Compose）构建的现代个人记账应用，融合 **KernelSU × Miuix** 的澎湃极简卡片美学与 **Kyant0 真·液态玻璃**分体悬浮底栏，面向 **120Hz / 144Hz 高刷设备**深度优化。

## 核心亮点

- **KernelSU × Miuix 原生质感界面**
  - 以 `miuix` 为唯一主题与组件底座，浅色模式采用柔灰画布托起纯白 G2 超椭圆卡片，深色模式采用 AMOLED 纯黑底 + 深灰卡片，支持 **跟随系统 / 浅色 / 深色 / Monet 动态取色**。
  - 首页与资产页配备 KernelSU 标志性顶部渐变状态主卡（Hero Card）与双列指标卡，设置页完整采用 Miuix Preference 交互规范。
- **Kyant0 真·液态玻璃分体悬浮底栏**
  - 基于 `Kyant0/AndroidLiquidGlass`（`io.github.kyant0:backdrop`）打造分体悬浮 Dock：左侧为 4-Tab（账单 / 统计 / 资产 / 设置）液态玻璃滑动胶囊，支持点击弹簧切换与手指拖拽果冻形变（`smoothstep` 拉伸 + 触感反馈）；右侧为独立圆形液态玻璃「`+` 记一笔」按钮。
  - 严格控制同屏仅 2 个玻璃实例，支持三级优雅降级：**Android 13+（API 33+）完整 AGSL 透镜折射 / Android 12（API 31–32）模糊毛玻璃 / Android 8–11（API 26–30）高光半透明磨砂**。
- **120Hz / 144Hz 高刷优先性能体系**
  - 启动主动匹配当前物理分辨率下的最高刷新率 `Display.Mode`（支持 90/120/144Hz+）。
  - 底栏动画全程在 `graphicsLayer` 阶段读取，零额外 Compose 重组；数据库、分组统计与图表事务全异步离主线程。
  - 设置页内置可选 **实时 FPS / P95 帧耗时监测浮标（FPS HUD）**，便于真机直接验收流畅度。
- **完整记账与资产闭环**
  - **首页账单**：月度切换、关键字搜索、本月结余与收支概览、按日分组流水卡片。
  - **极速记一笔**：支持支出 / 收入 / 账户间转账，内置记账计算器键盘（支持 `28.5+12` 边算边记），全程使用整数分（`Long`）精确记账与 Room `@Transaction` 原子余额同步。
  - **统计分析**：基于 **Vico 3** 实现按月每日折线面积图、按年各月柱状图、分类中空环形占比图与排行进度条。
  - **多账户与资产**：管理电子钱包、储蓄卡、现金与信用负债账户，支持净资产核算与一键转账。
  - **本地备份**：支持基于 SAF 的无损 JSON 全量导出与导入恢复。

## 技术栈

| 分类 | 选用库 |
| :--- | :--- |
| 语言与 UI | Kotlin `2.4.21` · Jetpack Compose（BOM `2026.12.00`） |
| 设计系统 | `top.yukonga.miuix.kmp:miuix-{ui,preference,squircle}-android:0.9.4` |
| 液态玻璃 & 平滑圆角 | `io.github.kyant0:backdrop-android:2.0.2` · `io.github.kyant0:shapes-android:1.2.1` |
| 图标与图表 | `com.composables:icons-lucide-android:2.2.1` · `com.patrykandpatrick.vico:compose:3.4.0` |
| 持久化与注入 | AndroidX Room `2.8.5` · DataStore `1.3.0` · Hilt `2.61` · `kotlinx.serialization` |
| 构建与优化 | AGP `9.5.3` · Gradle `9.6.0` · KSP2 `2.3.16` · ProfileInstaller `1.4.1` · R8 Full Mode |

## 构建方式

要求：JDK 17+，Android SDK（`compileSdk 37.2`，`minSdk 26`，`targetSdk 36`）。

```bash
# 运行 JVM 单元测试
./gradlew testDebugUnitTest

# 构建 Debug APK
./gradlew assembleDebug

# 构建 Release R8 优化 APK（推荐用于真机高刷实测，体积约 1.8 MB）
./gradlew assembleRelease
```
