package com.dreamledger.app.ui.screens.settings

import androidx.compose.runtime.Immutable

enum class ChangelogChangeType(val label: String) {
    ADDED("新增"),
    IMPROVED("优化"),
    FIXED("修复")
}

@Immutable
data class ChangelogItem(
    val type: ChangelogChangeType,
    val text: String
)

@Immutable
data class ChangelogRelease(
    val version: String,
    val date: String,
    val badge: String,
    val summary: String,
    val items: List<ChangelogItem>
)

@Immutable
data class OpenSourceLibraryCredit(
    val name: String,
    val version: String,
    val license: String,
    val description: String,
    val url: String
)

object ChangelogRegistry {

    val releases: List<ChangelogRelease> = listOf(
        ChangelogRelease(
            version = "v1.0.0-beta.5",
            date = "2026-12-29",
            badge = "当前版本",
            summary = "资产卡包双模式 3D 高弧循环堆叠翻卡、应用内更新三档提醒与缓存清理、关于页品牌头卡升级，以及冷启动引导闪现与设置页多项遗留修复。",
            items = listOf(
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "资产卡包支持「上下 / 左右」一键切换双模式 3D 高弧循环堆叠翻卡，保留最多 3 层卡背与限速阻尼防快滑丢动画，并修复切分类回弹与闪穿。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "应用内自动检查更新升级为「关闭（默认）/ 仅红点横幅 / 启动弹窗」三档模式；更新弹窗直显结构化人话更新日志、固定权限引导并自动清理残留 APK 缓存。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "升级「关于夢账」品牌头卡：真实矢量图标、极光银币背景、Miuix 对角 3D 按压反馈、点图标果冻彩蛋与一键复制版本诊断信息。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "修复冷启动首帧因偏好未加载完成导致「使用引导」一闪而过的问题。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "修复运行一次使用引导后每次进入设置页自动滑到数据备份区的问题，并补齐动态滚屏索引、重播锚点清理与日志/账单 SAF 读写容错。"
                )
            )
        ),
        ChangelogRelease(
            version = "v1.0.0-beta.4",
            date = "2026-12-28",
            badge = "预发行版",
            summary = "口语整单实付与省月日期修复、备份重复 ID/异常转账拦截、导入历史隐私遮罩、应用内更新 SHA-256 强校验闭环与开源文档完善。",
            items = listOf(
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "修复口语记账多笔合计后接整单实付算错金额的问题（如「咖啡15元，蛋糕20元，合计35元，微信实付30元」现精确按比例分摊至 30.00 元并提示可微调，不再误算为 45 元）。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "修复口语记账上文月份明确时的省月日期继承（如「12月25日午餐20，26日晚餐30」分别准确记入 25 日与 26 日，支持「日 / 号」）。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "加固备份恢复校验：提前拦截重复流水/账户/分类 ID 及异常转账（缺目标账户或转出转入相同），并在事务内回查实际落库笔数，杜绝静默覆盖少记。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "清空有流水的账本前自动留存安全快照防误清（空账本再清空不覆盖旧快照），并在「回滚最近安全快照」弹窗新增「删除此安全快照」入口。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "补齐账单导入历史批次记录的全局隐私遮罩；待导入核对预览默认保持金额可见便于核对，并在汇总栏新增独立小眼睛开关支持一键临时遮罩。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "加固应用内更新 SHA-256 强校验：无法获取官方预期摘要时自动中止安装并提示重试或前往发布页，缓存复用与安装授权引导均严格验证已通过校验。"
                )
            )
        ),
        ChangelogRelease(
            version = "v1.0.0-beta.3",
            date = "2026-12-27",
            badge = "预发行版",
            summary = "账务余额一致性与备份恢复安全加固、口语记账通用解析升级、全局隐私遮罩闭环、App 内检查更新直装与 CI 正式签名强保护。",
            items = listOf(
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "修复关闭「同步更新账户余额」导入历史流水后，单笔编辑、删除或换账户错误改动真实余额的问题，统一编辑、删除与整批撤销的余额口径。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "本地与 WebDAV 恢复全面升级为「对比预览 + 二次确认 + 异常/空账本拦截 + 强制原子安全快照（失败即中止）」，设置页新增可见的「回滚上次恢复前安全快照」入口；本地导出改为真实落盘后再提示成功。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "升级口语记账通用解析：支持显式跨日期流式继承（「昨天……，今天……」）、量词数字过滤（「2件衣服」不误拆）、优惠/实付归并以及合计短语过滤与金额不一致核对提醒。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "修复拼音输入法输入时光标跳到词首的问题（全应用输入框统一升级至 TextFieldState），并修复口语记账识别 3 条及以上且弹键盘时底部按钮被挤压裁切的问题。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "补齐全局隐私遮罩：覆盖账单长按快捷弹窗、统计页总金额、日/月均、趋势图 Y 轴刻度、甜甜圈中心、分类明细与转账源账户余额，并消除切页短暂闪现。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "新增 App 内检查更新（GitHub Releases + 限流自动降级兜底）、独立「启动时自动检查更新」与「接收测试版更新」开关，以及 APK 流式下载与 SHA-256 安装前强校验。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "优化云端 CI 提速并纳入 Android Lint 强制门禁；正式 Tag 发版强制校验签名 Secret 与 apksigner 永久证书 SHA-256，绝不回退测试签名。"
                )
            )
        ),
        ChangelogRelease(
            version = "v1.0.0-beta.2",
            date = "2026-12-27",
            badge = "预发行版",
            summary = "原生 Miuix 导航转场与预测性返回、完整 Monet 主题工作室、资产循环弧线翻卡堆、27 枚圆润实心设置图标与聚光灯引导。",
            items = listOf(
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "新增「主题与外观设置」二级页：实时手机缩略预览（同步展示配色与底栏材质变化）、独立跟随系统/浅色/深色切换、完整 Miuix Monet 动态配色引擎（Monet 开关、预设/自定义 OkHsv 强调色、9 种色彩风格、SPEC_2021 / SPEC_2025 色彩标准）。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "接入原生 Miuix NavDisplay 导航引擎：临界阻尼物理弹簧推拉、屏幕物理圆角裁切与零跳帧预测性返回，支持「整页滑出揭开」「缩放悬浮预览」「关闭预测性动画」三档可选；非首页 Tab 侧滑返回账单页。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "升级资产页为「循环弧线翻卡堆（Circular Arc Flip Deck）」：上/下滑沿顶部弧线无限循环翻卡，下方常驻实时联动该账户的快捷操作与最近 3 笔流水，支持分类筛选与一键切换分组列表。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "重构全 App 顶部状态卡片为低饱和 Monet 联动 Tonal 材质（3D Tilt 按压 + 镜面顶边 + 低透明水印）；新增月度预算胶囊进度条、全局隐私隐藏眼与账单单行长按快捷菜单。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "新增「关于夢账 / 更新日志 / 开源致谢」原生二级页与 6 步聚光灯引导（第 5 步卡包临时聚焦、第 6 步精准框选不截断与重看确认）；为设置体系补齐 27 枚零重复 Material Symbols Rounded 实心圆角图标，更新日志升级为默认收起手风琴与整卡弹性下沉反馈。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "首次安装改为干净空白账本（仅初始化 5 个零余额常用账户与 16 个分类）；设置页提供可一键「加载演示数据体验」与精确「撤回演示数据」功能，绝不污染真实账单与余额。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "本地 JSON 与 WebDAV 备份升级至 Schema v2（完整保留导入批次、商户分类规则、月度预算与货币符号，100% 向下兼容旧版 v1 备份）；新增 Android 13+ 单色桌面主题图标、Apache-2.0 协议与 GitHub Actions 永久签名自动发版支持。"
                )
            )
        ),
        ChangelogRelease(
            version = "v1.0.0-beta.1",
            date = "2026-12-25",
            badge = "预发行版",
            summary = "液态玻璃底栏物理引擎升级、双通道独立触感、口语多笔微调、微信/支付宝导入预览与 WebDAV 备份。",
            items = listOf(
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "修复完整液态玻璃模式下隐形采样层拦截触摸导致无法拖拽的缺陷，实现左右对称果冻形变与甩手惯性投射，统一左右底栏玻璃材质。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "新增双通道独立触感开关：「底栏与控件触感」与「列表触顶/触底轻震」互不干扰。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "升级离线口语极速记账引擎：支持中文数字与万/千单位、银行品牌匹配与未建账户提醒、语义备注清洗，修复多笔预览单点微调丢失同批其余账单的 Bug。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "新增微信 XLSX/CSV 与支付宝 CSV 零依赖导入预览、商户类目规则学习、默认关闭历史账单余额同步（可选开启）与 Room v3 整批精准撤销。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "基于 OkHttp 5 实现 RFC 4918 WebDAV 云端备份与自动递归建目录（Keystore AES-256-GCM 加密），并内置安全脱敏诊断日志。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "修复年度统计闪退、输入法弹出压扁弹窗按钮、备注光标滞留与清空账本残留导入记录等问题。"
                )
            )
        ),
        ChangelogRelease(
            version = "v1.0.0-mvp",
            date = "2026-12-23",
            badge = "首个里程碑",
            summary = "「夢账（DreamLedger）」原生 Android 记账应用首个完整 MVP。",
            items = listOf(
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "基于 Kotlin + Jetpack Compose + Miuix + Kyant0 Liquid Glass + Room + Hilt 构建原生 120/144Hz 高刷记账架构。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "实现账单流、Vico 3 月度/年度多维统计、资产账户管理、计算器表达式记账与 JSON 本地备份恢复。"
                )
            )
        )
    )

    val openSourceCredits: List<OpenSourceLibraryCredit> = listOf(
        OpenSourceLibraryCredit(
            name = "miuix",
            version = "0.9.4",
            license = "Apache-2.0",
            description = "compose-miuix-ui/miuix · HyperOS 风格 Jetpack Compose UI 组件库、Tilt/Sink 触感与 Monet 主题引擎。",
            url = "https://github.com/compose-miuix-ui/miuix"
        ),
        OpenSourceLibraryCredit(
            name = "AndroidLiquidGlass (Backdrop)",
            version = "2.0.2",
            license = "Apache-2.0",
            description = "Kyant0/AndroidLiquidGlass · 基于 RuntimeShader 与 RenderEffect 的真·液态玻璃折射、色散与模糊引擎。",
            url = "https://github.com/Kyant0/AndroidLiquidGlass"
        ),
        OpenSourceLibraryCredit(
            name = "Shapes",
            version = "1.2.1",
            license = "Apache-2.0",
            description = "Kyant0/Shapes · Capsule 继任库，提供 G2 连续曲率超椭圆平滑圆角。",
            url = "https://github.com/Kyant0/Shapes"
        ),
        OpenSourceLibraryCredit(
            name = "Lucide Icons",
            version = "2.2.1",
            license = "ISC",
            description = "lucide-icons/lucide · 统一极简线性矢量图标体系。",
            url = "https://github.com/lucide-icons/lucide"
        ),
        OpenSourceLibraryCredit(
            name = "Material Symbols Rounded",
            version = "Apache-2.0",
            license = "Apache-2.0",
            description = "google/material-design-icons · 设置与系统偏好页圆润实心矢量图标。",
            url = "https://github.com/google/material-design-icons"
        ),
        OpenSourceLibraryCredit(
            name = "Vico",
            version = "3.4.0",
            license = "Apache-2.0",
            description = "patrykandpatrick/vico · 原生 Compose 高性能折线图、柱状图与环形占比图。",
            url = "https://github.com/patrykandpatrick/vico"
        ),
        OpenSourceLibraryCredit(
            name = "OkHttp",
            version = "5.5.1",
            license = "Apache-2.0",
            description = "square/okhttp · 驱动 RFC 4918 WebDAV（PROPFIND / MKCOL / PUT / GET）云端备份同步。",
            url = "https://github.com/square/okhttp"
        ),
        OpenSourceLibraryCredit(
            name = "AndroidX Jetpack & Hilt",
            version = "Room 2.8.5 · Hilt 2.61",
            license = "Apache-2.0",
            description = "Room 离线持久化与无损迁移、DataStore 偏好设置、Hilt 依赖注入与 ProfileInstaller 启动加速。",
            url = "https://developer.android.com/jetpack"
        )
    )
}
