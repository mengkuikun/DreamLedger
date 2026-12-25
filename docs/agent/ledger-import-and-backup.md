# 账单导入、资产口径、WebDAV 与诊断日志专题规范

> 仅在修改微信/支付宝账单导入、账户余额同步、Room 迁移、WebDAV 云备份、DeepLink 或诊断日志时阅读。

## 1. 微信 / 支付宝账单导入与资产余额口径

- **零重型依赖解析**（`ExternalBillImporter.kt`）：
  - 支持微信支付 `.xlsx`（2025 年 7 月起官方格式，纯 Kotlin `ZipInputStream` + `SAXParserFactory`）及旧版 `.csv`，以及支付宝新旧两版 `.csv`（UTF-8 BOM / UTF-8 / GB18030 自动探测 + RFC 4180 解析，禁止 `split(",")` 和 Apache POI）。
  - 采用语义表头扫描（禁止写死跳过行数），兼容 Excel 序列号日期，交易单号按文本规范化防科学计数法。
- **去重与收支口径**：
  - 精确去重：以 `source:orderId` 写入 `transactions.externalTxKey` 唯一索引（`insertIgnore` 防止并发/重复入库）；无单号时按分钟哈希兜底并在预览标「疑似重复」供用户手动切换。
  - 中性流转与退款：剔除「不计收支」及余额宝/零钱通/提现/充值/花呗信用卡还款等内部流转；跳过交易关闭与全额退款；对微信内联 `已退款(￥XX)` 与支付宝独立退款行自动冲减原支出净额。
  - 分类优先级：**用户学习商户规则（`merchant_rules`）> 支付宝官方 `交易分类` 映射 > 关键词/自定义分类 > 兜底「其他」（标 `needsCategoryReview`）**。
- **平台语境账户映射（防错配）**：
  - 使用 `ExternalBillImporter.resolvePaymentAccount`，微信语境下 `零钱` / `零钱通` / `亲属卡` 必须映射至**微信钱包**（绝不可落入 `NaturalLanguageBillParser` 的「现金」别名组）；支付宝语境下 `账户余额` / `余额宝` 映射至**支付宝**；银行卡按银行品牌精确匹配，避免无关银行卡错扣其他银行账户。
- **资产余额同步开关与批次撤销（Room v3）**：
  - 导入预览页提供 **「同步更新账户余额」开关（默认关闭）**：导入历史账单默认仅入账统计、不改动当前真实资产余额；开启时才执行 `applyBalanceImpact`。
  - `ImportBatchEntity.affectsBalance`（`MIGRATION_2_3` 新增，旧 v2 批次默认 `1`）记录该批次是否改动过余额；`undoImportBatch` 仅在 `affectsBalance == true` 时回滚余额，否则只删除该批流水。

## 2. 外部协议（DeepLink）与权限边界

- `dreamledger://add` 协议（`DreamDeepLinkParser.kt`）默认拉起 `RecordEditorSheet` 预填供用户确认，不绕过校验直接落库。
- 严禁未经用户要求引入通知监听（`NotificationListenerService`）或无障碍服务（`AccessibilityService`）权限。

## 3. WebDAV 云备份与本地安全

- **网络栈**：`WebDavClient.kt` 统一使用 **OkHttp 5** 发送标准 RFC 4918 请求（`PROPFIND`/`MKCOL`/`PUT`/`GET`），支持缺失远端目录逐级自动 `MKCOL`、`20s` 连接超时与 `Accept-Encoding: identity`。
- **凭据加密与恢复保护**：WebDAV 密码经 `KeystoreCrypto`（Android Keystore AES-256-GCM）加密存入 DataStore，严禁明文存储；云端/本地恢复前必先校验 JSON Schema 并本地写入 `pre_restore_safety.json` 回滚快照，再在 `database.withTransaction` 中原子覆盖。
- **诊断日志脱敏**：`DreamLogger` 环形落盘至 `filesDir/logs/`（2×512 KB），自动脱敏 `Authorization` / `password` / `token` 等敏感字段，默认不记录个人账单金额与备注；`app/proguard-rules.pro` 须保留 `SourceFile,LineNumberTable` 保证 Release 崩溃栈可读。
