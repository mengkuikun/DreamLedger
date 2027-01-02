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
            version = "v1.1.0-beta.1",
            date = "2027-01-02",
            badge = "公测版",
            summary = "v1.1.0 首个公测预发行版：新增团购卡券夹（Room v4）与口语囤券、跨月搜索与分类明细、4 秒撤销进度条、桌面快捷方式、趋势图平缓缩放与交互浮标、多渠道优惠标签及安全快照与更新下载加固。",
            items = listOf(
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "团购卡券夹与口语囤券：资产页新增「卡券」入口，完整覆盖囤券、按次/自定义核销、退券含手续费、过期作废与未核销撤销；口语极速记账支持显式囤券/次卡识别及「转囤券 / 囤入卡券」一键切换。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "跨月搜索、分类流水明细与桌面快捷方式：账单页支持跨月及类型筛选搜索；统计页点击分类可下钻明细；长按桌面图标直达记一笔、口语记账或快速转账。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "趋势图平缓缩放与交互浮标：大额波动时可一键切换对数平缓缩放，并支持滑动浮标查看逐日/逐月精确收支。"
                ),
                ChangelogItem(
                    ChangelogChangeType.IMPROVED,
                    "口语跨年日期、多渠道优惠标签与 4 秒撤销进度条：新增 26年/去年/跨年回溯与农行立减金、支付宝碰一下立减、满减、国补等结构化优惠标注；删除账单提供 4 秒倒计时进度条无损撤销。"
                ),
                ChangelogItem(
                    ChangelogChangeType.FIXED,
                    "备份智能兼容与更新下载加固：备份升级 Schema v3（无卡券仍兼容 v1.0.0），安全快照防空账本误覆写且支持可逆回滚；更新下载切回 HTTP/1.1 分阶段超时重试并展示中文错误提示。"
                )
            )
        ),
        ChangelogRelease(
            version = "v1.0.0",
            date = "2026-12-31",
            badge = "首个正式版",
            summary = "「夢账（DreamLedger）」首个稳定正式版。原生澎湃设计语言、真·液态玻璃悬浮底栏、120Hz/144Hz 高刷优先、本地离线零遥测与完整个人账务安全闭环。",
            items = listOf(
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "原生澎湃界面与 Monet 主题工作室：支持跟随系统 / 浅色 / 深色纯黑、9 种 Monet 色彩风格、OkHsv 自定义强调色与实时缩略预览，配套原生预测性返回与独立双通道触感。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "真·液态玻璃分体悬浮底栏与双模式 3D 资产卡包：4-Tab 折射胶囊支持拖拽惯性与对称果冻物理；资产卡包支持「上下 / 左右」一键切换 3D 堆叠翻卡、120Hz 零多余重组与自由卡面调色。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "计算器精记与离线口语批量记账：点按「+」边算边记，长按「+」一句话连续记多笔，支持中文数字、跨日/省月日期继承、量词过滤、整单实付按比例分摊、自定义分类/币种与 dreamledger://add 外部协议。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "微信 / 支付宝纯本地账单导入：零依赖解析微信 .xlsx/.csv 与支付宝 .csv，支持单号精确去重、手记疑似去重、单笔跳过、30 天退款防误冲减、仅学分类的商户规则、默认保护历史余额与一键整批撤销。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "月度默认预算与 Vico 3 多维统计：提供月度预算进度条（历史月清晰展示当月结余）、账单搜索与长按快捷菜单、月/年趋势图与含「未分类」闭环的分类环形占比，进行中周期按已过天数/月数精确算均值。"
                ),
                ChangelogItem(
                    ChangelogChangeType.ADDED,
                    "多重离线数据安全防线：支持本地 JSON 与 Keystore 加密的 WebDAV 云备份，恢复与清空前强制原子落盘本地安全快照（覆盖零流水非零余额）并可随时一键回滚；内置全局隐私遮罩、新手引导与可撤回演示数据、默认零联网三档应用内更新及 SHA-256 强校验直装。"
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
