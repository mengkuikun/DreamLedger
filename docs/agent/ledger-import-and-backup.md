# 账单导入、资产口径、WebDAV 与诊断日志专题规范

> 仅在修改微信/支付宝账单导入、账户余额同步、Room 迁移、WebDAV 云备份、DeepLink 或诊断日志时阅读。

## 1. 微信 / 支付宝账单导入与资产余额口径

- **零重型依赖解析**（`ExternalBillImporter.kt`）：
  - 支持微信支付 `.xlsx`（2025 年 7 月起官方格式，纯 Kotlin `ZipInputStream` + `SAXParserFactory`）及旧版 `.csv`，以及支付宝新旧两版 `.csv`（UTF-8 BOM / UTF-8 / GB18030 自动探测 + RFC 4180 解析，禁止 `split(",")` 和 Apache POI）。
  - 采用语义表头扫描（禁止写死跳过行数），兼容 Excel 序列号日期，交易单号按文本规范化防科学计数法。
- **去重与收支口径**：
  - 精确去重：以 `source:orderId` 写入 `transactions.externalTxKey` 唯一索引（`insertIgnore` 防止并发/重复入库）；对有单号但未命中同单号的记录，也会对照库中无单号的普通手记（排除转账与演示批次）按 ±1 分钟+同金额+同方向标为 `SUSPECTED_DUPLICATE` 供用户核对放行；导入预览支持对任意单笔切换「不导入」。
  - 中性流转与退款：剔除「不计收支」及余额宝/零钱通/提现/充值/花呗信用卡还款等内部流转；跳过交易关闭与全额退款；对微信内联 `已退款(￥XX)` 与支付宝独立退款行自动冲减原支出净额（弱匹配严格限制 0–30 自然日且多候选不按行序猜测，已含内联退款的原单不再二次冲减，未匹配退款绝不泄漏为普通收入）。
  - 分类优先级：**用户学习商户规则（`merchant_rules`，仅保存分类 `accountId = null`，不覆盖账单明确支付方式）> 支付宝官方 `交易分类` 映射 > 关键词/自定义分类 > 兜底「其他」（标 `needsCategoryReview`）**。
- **平台语境账户映射（防错配）**：
  - 使用 `ExternalBillImporter.resolvePaymentAccount`，微信语境下 `零钱` / `零钱通` / `亲属卡` 必须映射至**微信钱包**（绝不可落入 `NaturalLanguageBillParser` 的「现金」别名组）；支付宝语境下 `账户余额` / `余额宝` 映射至**支付宝**；银行卡按银行品牌精确匹配，避免无关银行卡错扣其他银行账户；历史旧规则残留的 `accountId` 仅在账单未注明支付方式时作兜底。
- **资产余额同步开关与批次撤销（Room v3）**：
  - 导入预览页提供 **「同步更新账户余额」开关（默认关闭）**：导入历史账单默认仅入账统计、不改动当前真实资产余额；开启时才执行 `applyBalanceImpact`。
  - `ImportBatchEntity.affectsBalance`（`MIGRATION_2_3` 新增，旧 v2 批次默认 `1`）记录该批次是否改动过余额；`LedgerTransactionCoordinator.shouldAffectBalance(importBatchId)` 为单笔编辑、换账户、改金额、单笔删除与整批撤销的唯一真相源——仅导入流水在任何单笔/整批操作下均绝不改动真实余额，普通记账、转账与演示数据（`dream_demo_seed_v1`）均正常同步余额。
  - 清空账本预检（`LedgerSummarySnapshot.hasDataToClear`）覆盖流水笔数、任一非零账户余额（含负债与不计净资产账户）及残留导入批次；真全空时跳过清空以保护已有安全快照，非空时强制先原子落盘快照（失败中止）。

## 2. 外部协议（DeepLink）与权限边界

- `dreamledger://add` 协议（`DreamDeepLinkParser.kt`）默认拉起 `RecordEditorSheet` 预填供用户确认，不绕过校验直接落库。
- `REQUEST_INSTALL_PACKAGES` 与仅暴露 `cacheDir/updates/` 的 `FileProvider` 仅用于 App 内检查更新（`data/update/`）完成 SHA-256 强校验后拉起系统安装器。
- 严禁未经用户要求引入通知监听（`NotificationListenerService`）或无障碍服务（`AccessibilityService`）权限。

## 3. WebDAV 云备份、本地恢复安全与诊断日志

- **网络栈**：`WebDavClient.kt` 统一使用 **OkHttp 5** 发送标准 RFC 4918 请求（`PROPFIND`/`MKCOL`/`PUT`/`GET`），支持缺失远端目录逐级自动 `MKCOL`、`20s` 连接超时与 `Accept-Encoding: identity`。
- **凭据加密与恢复保护**：WebDAV 密码经 `KeystoreCrypto`（Android Keystore AES-256-GCM）加密存入 DataStore，严禁明文存储；本地与 WebDAV 恢复统一经 `BackupValidator.inspectForRestore` 展示对比预览（账户/分类/流水数、最新日期、预计跳过数）并拦截空账户/空分类或引用全断裂备份；覆盖前强制通过临时文件 + `fsync` + 回读校验写入 `filesDir/backups/pre_restore_safety.json` 安全快照，**快照写入失败立即中止恢复绝不触碰数据库**；设置页提供可见的安全快照回滚入口；本地导出须在目标 `OutputStream` 写入并关闭成功后才提示成功。
- **App 内更新与 CI 签名保护**：`AppUpdateRepository` 使用 OkHttp 5 + `ETag`（304 零配额）请求 GitHub Releases API，遇 HTTP 403/429 自动降级 `SAXParserFactory` 解析 `releases.atom`；冷启动静默检查受「启动时自动检查更新」独立开关控制（关闭即零联网）；CI Tag 发版启用 `REQUIRE_RELEASE_SIGNING=true` 与 `apksigner verify` 证书 SHA-256 强比对，禁止静默回退 Debug 签名。
- **诊断日志脱敏**：`DreamLogger` 环形落盘至 `filesDir/logs/`（2×512 KB），自动脱敏 `Authorization` / `password` / `token` 等敏感字段，默认不记录个人账单金额与备注；`app/proguard-rules.pro` 须保留 `SourceFile,LineNumberTable` 与 `data.backup.**` / `data.update.**` 序列化器保证 Release 运行与崩溃栈可读。
