<div align="center">

# 夢账 · DreamLedger

**原生 Android 个人记账应用 · 澎湃极简美学 · 真·液态玻璃悬浮底栏 · 120Hz / 144Hz 满帧优先 · 本地离线零遥测**

[![License](https://img.shields.io/badge/License-Apache--2.0-0D84FF?style=for-the-badge)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-34C759?style=for-the-badge)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=for-the-badge)](gradle/libs.versions.toml)
[![Releases](https://img.shields.io/github/v/release/mengkuikun/DreamLedger?include_prereleases&label=Latest%20Build&color=FF6B35&style=for-the-badge)](https://github.com/mengkuikun/DreamLedger/releases)

<br />

<a href="https://github.com/mengkuikun/DreamLedger/releases">
  <img src="https://img.shields.io/badge/下载最新版本_APK-GitHub_Releases-0D84FF?style=for-the-badge&logo=android&logoColor=white" alt="下载最新版本 APK" />
</a>
&nbsp;
<a href="https://github.com/mengkuikun/DreamLedger/issues/new/choose">
  <img src="https://img.shields.io/badge/反馈问题_&_建议-GitHub_Issues-222222?style=for-the-badge&logo=github&logoColor=white" alt="反馈问题与建议" />
</a>

</div>

---

> [!NOTE]
> **当前最新稳定版：`v1.0.0`**：已完成全套账务余额一致性、备份原子安全快照回滚与 93 项自动化回归验证。建议日常通过「本地 JSON」或「WebDAV 云备份」定期留存副本，欢迎通过 [GitHub Issues](https://github.com/mengkuikun/DreamLedger/issues/new/choose) 反馈建议。

## 界面预览

<table>
  <tr>
    <td align="center" width="20%">
      <img src="docs/screenshots/01-ledger.png" alt="账单首页与液态玻璃底栏" /><br />
      <sub><b>账单首页</b></sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/02-assets-deck.png" alt="资产循环弧线翻卡堆" /><br />
      <sub><b>资产翻卡堆</b></sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/03-stats.png" alt="收支趋势与分类统计" /><br />
      <sub><b>收支统计</b></sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/04-spoken-bill.png" alt="长按口语极速记账" /><br />
      <sub><b>口语极速记账</b></sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/05-theme-studio.png" alt="Monet 主题工作室与液态玻璃材质" /><br />
      <sub><b>主题工作室</b></sub>
    </td>
  </tr>
</table>

---

## 本地离线与隐私保护

夢账坚持 **Local-First（本地优先）** 架构，你的每一笔个人账务都完全由你自己掌控：

- **纯本地离线存储**：全部账户、分类、账单与预算均存储在设备本地 Room SQLite 数据库，无后台云账号绑定、无广告、无第三方埋点与统计 SDK。
- **默认零联网**：除你**主动**配置 WebDAV 云同步，或**主动**点击检查更新 / 开启自动检查更新提醒外，应用不会发起任何网络请求；默认关闭自动更新即完全零联网。
- **凭据硬件级加密**：WebDAV 应用专用密码经 **Android Keystore AES-256-GCM** 加密存储；本地诊断日志自动脱敏所有凭据、授权头、预算与账单金额。
- **微信 / 支付宝账单纯本地解析**：官方 `.xlsx` / `.csv` 账单文件 100% 在设备离线解析，绝不上传任何服务器。
- **全局隐私遮罩**：首页一键切换「隐私隐藏眼」，即时同步遮罩账单列表、预算余额、长按快捷弹窗、统计图表与明细、资产卡包与历史导入记录，杜绝切页短暂闪现。
- **不可破坏的数据防线**：所有本地与云端恢复均强制执行「恢复前对比预览 → 异常/重复 ID/损坏转账拦截 → 临时文件 `fsync` 原子安全快照（失败即中止）→ 事务落库笔数核对」；清空账本（含零流水非零余额）前同样自动留存安全快照，设置页常驻一键回滚入口。

---

## 核心功能一览

| 模块 | 亮点特性 |
| :--- | :--- |
| **原生澎湃质感与 Monet 工作室** | 以 `Miuix 0.9.4` 为唯一设计底座，支持跟随系统 / 浅色 / 深色（AMOLED 纯黑）与完整 Monet 动态配色（9 种色彩风格、OkHsv 自定义强调色、实时缩略预览）；采用 `miuix-nav` 原生预测性返回与独立双通道触感开关。 |
| **真·液态玻璃分体悬浮底栏** | 基于 `Kyant0/AndroidLiquidGlass` 打造 4-Tab 折射胶囊 + 同源圆形 `+` 按钮，支持整栏拖拽、甩手惯性、左右对称果冻回弹；Android 13+ 完整 AGSL 透镜折射，Android 8–12 自动分级优雅降级。 |
| **记账、计算器与口语极速批量记账** | 单点 `+` 打开内置金融计算器精准记账（支持 `28.5+12` 边算边记）；**长按 `+`** 唤起离线口语批量解析，一句话连续记多笔，支持中文数字与万/千单位、跨日与省月日期继承、量词过滤、整单实付按比例分摊、15 家银行匹配与 `dreamledger://add` DeepLink。 |
| **微信 / 支付宝离线账单导入** | 零重型依赖纯 Kotlin 解析微信 `.xlsx`（2025.07+ 新格式）/ `.csv` 与支付宝新旧 `.csv`（UTF-8 / GB18030 自动探测）；支持交易单号精确去重、手记疑似重复核对、单笔跳过、30 天同文件退款保护、仅学分类不绑账户的商户规则、默认保护历史资产余额与一键整批撤销。 |
| **双模式 3D 资产卡包 & Vico 3 统计** | 资产页支持「上下 / 左右」一键切换双模式 3D 高弧堆叠翻卡与分组列表双视图、自由卡面调色与高频重组隔离；统计页提供按月折线面积图、按年柱状图、含未分类闭环的分类环形占比与进行中周期精准日/月均。 |
| **WebDAV 云同步 & 应用内安全更新** | 基于 OkHttp 5 实现标准 RFC 4918 WebDAV（支持坚果云、InfiniCLOUD、Nextcloud / NAS 与自动递归建目录）；内置三档应用内检查更新（关闭 / 红点横幅 / 启动弹窗，支持 `ETag` 304 与 `releases.atom` 限流兜底）、稳定/测试通道切换与 **Fail-Closed APK SHA-256 强校验直装**。 |
| **120Hz / 144Hz 高刷优先** | 启动自动匹配最高物理刷新率 `Display.Mode`；核心动画与手势在 `graphicsLayer` 零重组执行；内置可选实时 FPS / P95 帧耗时浮标与脱敏诊断日志。 |

---

## 下载与无缝升级说明

1. 前往 **[GitHub Releases](https://github.com/mengkuikun/DreamLedger/releases)** 下载最新版 `DreamLedger-v*-release.apk`（约 `2.4 MB`，经 R8 Full Mode 深度优化）。
2. 所有正式与公测 Release 均由 GitHub Actions 自动使用同一套永久发布证书签名，并通过 `apksigner` 强制校验指纹一致，**支持直接覆盖升级，保留全部本地账本数据**：
   - **正式签名证书 SHA-256**：`5F:CB:4B:09:A5:01:25:7F:A7:89:67:76:6F:B7:AC:47:77:70:DA:9D:23:80:39:E6:D8:87:6B:95:55:6B:2F:23`
3. 安装后可在 App 内「设置 → 关于夢账」手动检查更新，或按需开启「接收测试版更新（Beta / RC）」。

---

## 技术栈

| 分类 | 选用库与工具 |
| :--- | :--- |
| 语言与 UI | Kotlin `2.4.21` · Jetpack Compose（BOM `2026.12.00`） |
| 设计系统与导航 | `top.yukonga.miuix.kmp:miuix-{ui,preference,squircle,nav}-android:0.9.4` |
| 液态玻璃 & 圆角 | `io.github.kyant0:backdrop-android:2.0.2` · `io.github.kyant0:shapes-android:1.2.1` |
| 图标与图表 | `com.composables:icons-lucide-android:2.2.1` · `com.patrykandpatrick.vico:compose:3.4.0` |
| 网络与安全 | `com.squareup.okhttp3:okhttp:5.5.1` · Android Keystore AES-256-GCM |
| 持久化与注入 | AndroidX Room `2.8.5`（Schema v3 无损迁移） · DataStore `1.3.0` · Hilt `2.61` · `kotlinx.serialization` |
| 构建与发布 | AGP `9.5.3` · Gradle `9.6.0` · KSP2 `2.3.16` · ProfileInstaller `1.4.1` · R8 Full Mode · GitHub Actions |

---

## 从源码构建与测试

环境要求：**JDK 21+**，Android SDK（`compileSdk 37.2`，`minSdk 26`，`targetSdk 36`）。

```bash
# 运行全部 JVM 单元测试与端到端回归测试
./gradlew testDebugUnitTest --console=plain

# 运行 Android Lint 静态检查
./gradlew lintDebug --console=plain

# 构建 Debug APK
./gradlew assembleDebug --console=plain

# 构建 Release R8 优化 APK（未配置签名环境变量时自动回退本地 debug 签名）
./gradlew assembleRelease --console=plain
```

> 如需本地启用正式签名，可通过环境变量配置 `SIGNING_KEYSTORE_PATH`、`SIGNING_KEYSTORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD`（严禁将密钥文件提交入库）。

---

## 开源协议与文档

本项目基于 **[Apache License 2.0](LICENSE)** 开源协议发布。

- 版本变更记录：[`CHANGELOG.md`](CHANGELOG.md)
- AI Agent 协作与工程红线规范：[`AGENTS.md`](AGENTS.md) · [`docs/agent/`](docs/agent/)
