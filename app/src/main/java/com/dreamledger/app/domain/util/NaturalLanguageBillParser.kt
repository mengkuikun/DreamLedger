package com.dreamledger.app.domain.util

import androidx.compose.runtime.Immutable
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@Immutable
data class ParsedNaturalBill(
    val id: String,
    val type: TransactionType,
    val amountCents: Long,
    val categoryId: Long?,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorArgb: Long,
    val accountId: Long,
    val accountName: String,
    val targetAccountId: Long? = null,
    val targetAccountName: String? = null,
    val note: String,
    val occurredAt: Long,
    val rawSegment: String,
    val accountWarning: String? = null,
    val saveAsVoucher: Boolean = false,
    val voucherCount: Int = 1
)

@Immutable
data class NaturalLanguageParseResult(
    val bills: List<ParsedNaturalBill> = emptyList(),
    val errorMessage: String? = null,
    val warningMessage: String? = null
)

/**
 * Offline, zero-latency Chinese natural-language bill parser inspired by
 * mengkuikun/AstrBot-BlogWriter (`parse_bill` + `parse_bills_batch`), adapted for
 * DreamLedger's exact integer-cents accounting, custom Room categories, bank-brand-aware
 * multi-account resolution (with missing-account warnings), Chinese numeral / 万-千 amounts,
 * and semantic note cleaning.
 */
object NaturalLanguageBillParser {

    private const val MAX_CENTS = 999_999_999_99L

    private val FULL_DATE_RE = Regex("""(\d{4})[年.\-/](\d{1,2})[月.\-/](\d{1,2})[日号]?""")
    private val SHORT_YEAR_CN_DATE_RE = Regex("""(?<!\d)(\d{2})年(\d{1,2})月(\d{1,2})[日号]?""")
    private val SHORT_YEAR_SEP_DATE_RE = Regex("""(?<!\d)(\d{2})[.\-/](\d{1,2})[.\-/](\d{1,2})(?!\d)""")
    private val REL_YEAR_DATE_RE = Regex("""(前年|去年|今年|明年)\s*(\d{1,2})月(\d{1,2})[日号]?""")
    private val MONTH_DAY_RE = Regex("""(\d{1,2})月(\d{1,2})[日号]?""")
    private val HEAD_DOT_DATE_RE = Regex("""^\s*(\d{1,2})[.\-/](\d{1,2})(?:\s+|$)""")
    private val DAY_ONLY_DATE_RE = Regex("""(?<![0-9A-Za-z.月])(\d{1,2})[日号](?!\d|[线楼门室座电车口厅栋排电池])""")
    private val RELATIVE_DATE_RE = Regex("""(大前天|前天|昨天|今天|今日|当天|后天|明天)""")
    private val WEEKDAY_RE = Regex("""(上)?(?:周|星期|礼拜)([一二三四五六日天])""")

    private val TIME_RE = Regex(
        """(凌晨|早上|上午|中午|午后|下午|傍晚|晚上|夜里)?\s*(\d{1,2})[点时](?:\s*(\d{1,2})\s*分?|\s*(半))?""" +
            """|\s*(\d{1,2})\s*[:：]\s*(\d{2})\s*分?"""
    )

    private const val STRICT_MEASURE_UNITS =
        "年月日号点时分秒斤两克瓶杯份个件套双支张本箱袋碗客串根颗粒朵只头匹次趟回宿周岁人位名折楼层期米厘毫公升吨"
    private const val MEASURE_UNIT_BODY =
        """(?:[$STRICT_MEASURE_UNITS]|晚(?![餐饭上])|盒(?!饭)|包(?!子)|条(?!件)|天(?![猫气])|(?:kg|mg|ml|km|cm|mm|g|l|m)(?![A-Za-z]))"""
    private val TRAILING_MEASURE_UNIT_RE = Regex(
        """^\s*$MEASURE_UNIT_BODY""",
        RegexOption.IGNORE_CASE
    )

    // Arabic amount with explicit scale or currency unit (e.g. "1.2万", "2千", "28.5元", "¥35", "35块5")
    private val ARABIC_SCALED_OR_UNIT_RE = Regex(
        """(?<![0-9A-Za-z.])[¥￥]?\s*(\d+(?:\.\d{1,4})?)\s*(?:(万|w|W|千|k|K|百)(?:\s*(?:块钱|元钱|块|元))?|(?:块钱|元钱|块|元)(?:\s*(\d))?)"""
    )
    // Explicit currency prefix without suffix unit (e.g. "¥20", "￥199.5")
    private val ARABIC_PREFIX_CURRENCY_RE = Regex(
        """(?<![0-9A-Za-z.])[¥￥]\s*(\d+(?:\.\d{1,2})?)(?![0-9A-Za-z.])"""
    )
    // Bare Arabic amount (negative lookahead skips date/time/quantity measure units like "2件", "12月", "3盒牛奶"
    // while keeping inline comma-free pairs like "午餐30晚餐45", "打车15盒饭25", "豆浆5包子8")
    private val ARABIC_BARE_RE = Regex(
        """(?<![0-9A-Za-z.])(\d+(?:\.\d{1,2})?)(?!\s*(?:[0-9A-Za-z.%]|$MEASURE_UNIT_BODY))""",
        RegexOption.IGNORE_CASE
    )
    // Spoken Chinese numeral amount (must contain a scale or currency anchor: 万/千/百/十/块/元)
    private val CHINESE_AMOUNT_RE = Regex(
        """([零〇一二两三四五六七八九十百千万点]+)(?:\s*(?:块钱|元钱|块|元)(?:\s*([零〇一二两三四五六七八九半]))?)?"""
    )
    private val SEGMENT_SPLIT_RE = Regex("""[，。,；;、\n]+""")

    // General semantic clause classifiers for discounts, actual-paid overrides, and summary totals
    private val DISCOUNT_CLAUSE_RE = Regex(
        """(?:碰一下立减|碰一碰立减|碰一下优惠|碰一碰优惠|碰一下减|碰一碰减|立减金|刷卡金|支付立减|随机立减|随机减|首单立减|百亿补贴|国家补贴|政府补贴|国补|消费券|神券|满减|立减|优惠|减免|抵扣|券减|用券减|领券减|红包抵扣|积分抵扣|淘金币抵扣|京豆抵扣|折扣减|会员折扣|减了|少了|省了|优惠券|代金券|折扣券)"""
    )
    private val DISCOUNT_NON_STANDALONE_VERB_RE = Regex(
        """(?:买了|吃了|喝了|打车|花了|支出|消费|转账|发了|收到|返现|报销|退款|囤|放进?团购?卡券|存入?团购?卡券|进卡券|入卡券|待核销|次卡|团购券)"""
    )
    private val VOUCHER_HOARD_INTENT_RE = Regex(
        """(?:囤券|囤了一?张|囤了张|囤了|囤一张|囤个|囤的|囤(?=\d|[一二两三四五六七八九十]|[\u4e00-\u9fa5]{1,8}(?:券|卡))|放进?(?:团购)?卡券|存入?(?:团购)?卡券|进(?:团购)?卡券|入(?:团购)?卡券|记到?(?:团购)?卡券|待核销|\d+\s*次卡|[一二两三四五六七八九十]+\s*次卡|团购次卡)"""
    )
    private val VOUCHER_COUNT_ARABIC_RE = Regex("""(?<!\d)(\d{1,2})\s*(?:次卡|次|张(?![A-Za-z0-9]))""")
    private val VOUCHER_COUNT_CN_RE = Regex("""([一二两三四五六七八九十]{1,3})\s*(?:次卡|次|张(?![A-Za-z0-9]))""")
    private val VOUCHER_HOARD_STRIP_PHRASES = listOf(
        "放进团购卡券", "存入团购卡券", "放团购卡券", "存团购卡券", "进团购卡券", "入团购卡券", "记到团购卡券", "记团购卡券",
        "放进卡券", "存入卡券", "放卡券", "存卡券", "进卡券", "入卡券", "记到卡券", "记卡券",
        "囤了一张", "囤一张", "囤了张", "囤了个", "囤了", "囤个", "囤的", "囤券", "待核销"
    ).sortedByDescending { it.length }
    private val ACTUAL_PAY_CLAUSE_RE = Regex(
        """(?:实付|实际支付|实际付款|实际消费|实际扣款|折后|到手|最终付|实扣|实花|应付|实收|实际到账)"""
    )
    private val TOTAL_SUMMARY_PREFIX_RE = Regex(
        """^(?:一共|总共|合计|总计|共计|总计消费|合计消费|一共花了|总共花了|共花了|共消费|总消费|加起来|共付|一共付|总共付|共)\s*(?:花了|花费|消费|支出|付了|支付|计)?"""
    )

    private val TYPE_PREFIXES = mapOf(
        "支出" to TransactionType.EXPENSE,
        "消费" to TransactionType.EXPENSE,
        "花费" to TransactionType.EXPENSE,
        "收入" to TransactionType.INCOME,
        "进账" to TransactionType.INCOME,
        "转账" to TransactionType.TRANSFER,
        "还款" to TransactionType.EXPENSE
    )

    private val INCOME_KEYWORDS = listOf(
        "工资", "薪资", "发薪", "奖金", "绩效", "年终奖", "分红", "理财收益", "利息",
        "兼职", "外快", "稿费", "报销", "退款", "返现", "收款", "到账", "入账",
        "收红包", "红包收入", "礼金", "收入", "进账", "赚了", "领了", "发了", "收到", "卖了", "闲鱼卖"
    )
    private val OUTGOING_SEND_OR_SPEND_RE = Regex(
        """(?:给.{0,10}发了|发红包|发了.{0,8}红包|花了|付了|买了)"""
    )

    private val TRANSFER_PATTERNS = listOf(
        Regex("""从(.+?)转(?:账|入|到|给)?(.+)"""),
        Regex("""(.+?)转(?:账|入|到|给)?(.+)""")
    )

    private val CATEGORY_KEYWORDS: Map<String, List<String>> = mapOf(
        "餐饮" to listOf(
            "早餐", "早饭", "午餐", "午饭", "中饭", "晚餐", "晚饭", "夜宵", "宵夜",
            "吃饭", "聚餐", "外卖", "美团", "饿了么", "火锅", "烧烤", "拉面", "牛肉面",
            "麻辣烫", "饺子", "包子", "肉包", "鸡公煲", "快餐", "炒菜", "麦当劳", "肯德基", "汉堡", "披萨",
            "食堂", "餐厅", "饭店", "盒饭", "盖浇饭", "米线", "粉", "粥", "寿司", "烤肉", "买菜", "水果"
        ),
        "饮品" to listOf(
            "咖啡", "拿铁", "美式", "瑞幸", "星巴克", "奶茶", "霸王茶姬", "喜茶", "奈雪",
            "蜜雪冰城", "绿茶", "红茶", "果茶", "饮料", "可乐", "矿泉水", "鲜榨", "果汁", "下午茶", "酸奶"
        ),
        "交通" to listOf(
            "地铁", "公交", "打车", "滴滴", "高德打车", "网约车", "出租车", "高铁", "火车",
            "动车", "机票", "飞机", "加油", "油费", "充电", "停车", "过路费", "单车", "共享单车", "通勤", "车费"
        ),
        "购物" to listOf(
            "淘宝", "京东", "拼多多", "网购", "衣服", "外套", "卫衣", "裤子", "鞋", "包",
            "数码", "耳机", "手机", "键盘", "鼠标", "护肤", "化妆品", "口红", "商场", "逛街", "买衣服"
        ),
        "日用" to listOf(
            "超市", "便利店", "日用品", "纸巾", "洗发水", "沐浴露", "牙膏", "洗衣液",
            "垃圾袋", "水杯", "生活用品", "家居", "百货", "快递", "运费", "理发", "剪头"
        ),
        "娱乐" to listOf(
            "电影", "影院", "游戏", "充值", "Steam", "Switch", "门票", "KTV", "剧本杀",
            "密室", "旅游", "景点", "演唱会", "音乐节", "会员", "腾讯视频", "B站", "网易云", "QQ音乐",
            "健身", "网吧", "网咖", "桌游", "台球", "棋牌"
        ),
        "住房" to listOf(
            "房租", "租房", "物业", "水费", "电费", "燃气", "宽带", "网费", "话费", "流量", "水电", "房贷", "暖气"
        ),
        "医疗" to listOf(
            "医院", "挂号", "看病", "买药", "药店", "体检", "牙科", "洁牙", "诊所", "疫苗", "医疗", "保健"
        ),
        "学习" to listOf(
            "买书", "书籍", "课程", "网课", "培训", "考试", "报名费", "学费", "文具",
            "笔记本", "云服务", "服务器", "域名", "订阅", "ChatGPT", "Claude", "会员续费"
        ),
        "工资" to listOf("工资", "薪资", "发薪", "底薪", "月薪"),
        "奖金" to listOf("奖金", "绩效", "年终奖", "补贴", "津贴", "报销"),
        "理财" to listOf("理财", "利息", "分红", "基金", "股票", "收益", "余额宝"),
        "兼职" to listOf("兼职", "外快", "私活", "稿费", "副业", "闲鱼"),
        "红包" to listOf("红包", "礼金", "压岁钱", "转账收款", "AA收款")
    )

    private data class BankBrand(
        val displayLabel: String,
        val aliases: List<String>
    )

    private val BANK_BRANDS: List<BankBrand> = listOf(
        BankBrand("招行", listOf("招商储蓄卡", "招商银行", "招商卡", "招商", "招行")),
        BankBrand("农行", listOf("农业银行", "农行卡", "农行", "农业")),
        BankBrand("工行", listOf("工商银行", "工行卡", "工行", "工商")),
        BankBrand("建行", listOf("建设银行", "建行卡", "建行", "建设")),
        BankBrand("中行", listOf("中国银行", "中行卡", "中行")),
        BankBrand("交行", listOf("交通银行", "交行卡", "交行")),
        BankBrand("邮储", listOf("邮储银行", "邮政储蓄", "邮储", "邮政")),
        BankBrand("平安", listOf("平安银行", "平安卡")),
        BankBrand("中信", listOf("中信银行", "中信卡")),
        BankBrand("民生", listOf("民生银行", "民生卡")),
        BankBrand("浦发", listOf("浦发银行", "浦发")),
        BankBrand("光大", listOf("光大银行", "光大")),
        BankBrand("兴业", listOf("兴业银行", "兴业")),
        BankBrand("广发", listOf("广发银行", "广发")),
        BankBrand("华夏", listOf("华夏银行", "华夏"))
    )

    private val GENERIC_ACCOUNT_ALIASES: List<Pair<List<String>, AccountType?>> = listOf(
        listOf("微信钱包", "微信零钱", "微信支付", "微信", "wx", "wechat") to AccountType.EWALLET,
        listOf("支付宝", "余额宝", "zfb", "alipay") to AccountType.EWALLET,
        listOf("信用账户", "信用卡", "花呗", "白条", "京东白条", "微信分付", "分付", "抖音月付") to AccountType.CREDIT,
        listOf("银行卡", "储蓄卡", "工资卡", "借记卡") to AccountType.BANK,
        listOf("现金", "兜里") to AccountType.CASH
    )

    private val FILLER_PHRASES = listOf(
        "花了", "花费", "支出", "消费", "付款", "支付", "扣款", "扣了", "付了",
        "发了", "收到", "领了", "赚了", "到账", "入账", "报销了", "退款了",
        "买了", "买个", "买杯", "买瓶", "吃了", "吃个", "喝了", "喝杯",
        "交了", "充了", "续了", "还了", "给了", "用了", "使用", "通过", "刷了",
        "转了", "转账", "转入", "转到", "转给", "打到", "存到", "存入", "充入", "补记", "补发",
        "昨天的", "今天的", "前天的", "大前天的", "块钱", "元钱"
    ).sortedByDescending { it.length }

    private data class AmountExtraction(
        val cents: Long,
        val range: IntRange
    )

    private data class AccountResolution(
        val account: AccountModel,
        val matchedToken: String?,
        val warning: String?
    )

    private data class ClauseDraft(
        var bill: ParsedNaturalBill,
        val originalCents: Long,
        var discountCents: Long = 0L,
        var actualPayCents: Long? = null,
        var hasExplicitAccount: Boolean = false,
        val discountTags: MutableList<Pair<String, Long>> = mutableListOf()
    )

    fun parseBatch(
        input: String,
        accounts: List<AccountModel>,
        categories: List<CategoryModel>,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): NaturalLanguageParseResult {
        val raw = input.trim()
        if (raw.isEmpty()) {
            return NaturalLanguageParseResult(emptyList(), null)
        }
        if (accounts.isEmpty()) {
            return NaturalLanguageParseResult(emptyList(), "请先创建至少一个账户")
        }

        val strippedForCheck = stripDateAndTime(raw)
        if (extractAllAmounts(strippedForCheck).isEmpty()) {
            return NaturalLanguageParseResult(
                bills = emptyList(),
                errorMessage = "未检测到金额，例如：中午微信牛肉面28.5、发工资1.2万到招行"
            )
        }

        val today = now.toLocalDate()
        val segments = splitIntoSegments(raw)
        val drafts = ArrayList<ClauseDraft>(segments.size)
        val warnings = ArrayList<String>()
        var runningDate: LocalDate? = null
        var runningDateStartIndex = 0
        var pendingOrderScopeStart: Int? = null
        var pendingOrderScopeEnd = 0
        var lastWholeOrderWarningIndex: Int? = null

        segments.forEachIndexed { idx, segment ->
            val previousRunningDate = runningDate
            val explicitDate = parseExplicitDate(segment, today, referenceDate = previousRunningDate)
            if (explicitDate != null) {
                runningDate = explicitDate
                runningDateStartIndex = drafts.size
                pendingOrderScopeStart = null
            }
            val inheritedDate = explicitDate ?: runningDate
            val cleanForClause = stripDateAndTime(segment, stripDayOnly = previousRunningDate != null).trim()
            val clauseAmount = extractBestAmount(cleanForClause)?.cents

            // 1. Standalone summary total clause (e.g. "共50", "合计50元", "一共花了88")
            if (drafts.isNotEmpty() && clauseAmount != null && isStandaloneTotalClause(cleanForClause, accounts)) {
                val scopeStart = if (drafts.size - runningDateStartIndex >= 2) runningDateStartIndex else 0
                val groupDrafts = drafts.subList(scopeStart, drafts.size)
                val groupSum = groupDrafts.sumOf { resolveEffectiveAmount(it) }
                propagateAccountToGroup(matchAccountExactOrAlias(cleanForClause, accounts), groupDrafts)
                if (groupSum != clauseAmount) {
                    warnings.add(
                        "输入合计 ${MoneyFormatter.formatCents(clauseAmount)} 与明细小计 ${MoneyFormatter.formatCents(groupSum)} 不一致，请核对"
                    )
                }
                if (groupDrafts.size >= 2) {
                    pendingOrderScopeStart = scopeStart
                    pendingOrderScopeEnd = drafts.size
                    lastWholeOrderWarningIndex = null
                }
                return@forEachIndexed
            }

            // 2. Standalone discount clause (e.g. "优惠5元", "农行卡立减金减了1.88", "支付宝碰一下立减1.5")
            if (drafts.isNotEmpty() && clauseAmount != null && isDiscountClause(cleanForClause, accounts)) {
                val discountLabel = extractDiscountLabel(cleanForClause)
                val orderStart = pendingOrderScopeStart
                if (orderStart != null && pendingOrderScopeEnd == drafts.size && pendingOrderScopeEnd - orderStart >= 2) {
                    val groupDrafts = drafts.subList(orderStart, pendingOrderScopeEnd)
                    val baseSum = groupDrafts.sumOf { resolveEffectiveAmount(it) }
                    if (clauseAmount in 1L until baseSum) {
                        val targetTotal = baseSum - clauseAmount
                        allocateWholeOrderAmount(groupDrafts, targetTotal)
                        val msg = "已按整单$discountLabel ${MoneyFormatter.formatCents(clauseAmount)}（实付 ${MoneyFormatter.formatCents(targetTotal)}）按比例分摊到 ${groupDrafts.size} 笔，点击单笔可微调"
                        lastWholeOrderWarningIndex?.let { idxWarn ->
                            warnings[idxWarn] = msg
                        } ?: run {
                            warnings.add(msg)
                            lastWholeOrderWarningIndex = warnings.lastIndex
                        }
                    } else {
                        warnings.add("整单优惠金额不小于明细小计，暂保留原价请核对")
                    }
                } else {
                    val target = drafts.last()
                    target.discountCents += clauseAmount
                    target.discountTags.add(discountLabel to clauseAmount)
                    if (!target.hasExplicitAccount && target.bill.type != TransactionType.TRANSFER) {
                        val discountAccount = matchAccountExactOrAlias(cleanForClause, accounts)
                        if (discountAccount != null) {
                            target.bill = target.bill.copy(
                                accountId = discountAccount.id,
                                accountName = discountAccount.name,
                                accountWarning = null
                            )
                            target.hasExplicitAccount = true
                        }
                    }
                }
                return@forEachIndexed
            }

            // 3. Standalone actual-paid clause (e.g. "实付20元", "微信实付30元")
            if (drafts.isNotEmpty() && clauseAmount != null && isActualPayClause(cleanForClause)) {
                val explicitOrderStart = pendingOrderScopeStart
                val hasExplicitMultiSummary = explicitOrderStart != null &&
                    pendingOrderScopeEnd == drafts.size &&
                    pendingOrderScopeEnd - explicitOrderStart >= 2
                val implicitScopeStart = if (drafts.size - runningDateStartIndex >= 2) runningDateStartIndex else 0
                val hasImplicitGroup = drafts.size - implicitScopeStart >= 2
                val implicitOriginalSum = if (hasImplicitGroup) {
                    drafts.subList(implicitScopeStart, drafts.size).sumOf { it.originalCents }
                } else {
                    0L
                }
                val isImplicitMultiOrderPay = !hasExplicitMultiSummary &&
                    hasImplicitGroup &&
                    clauseAmount > drafts.last().originalCents &&
                    clauseAmount <= implicitOriginalSum

                if (hasExplicitMultiSummary || isImplicitMultiOrderPay) {
                    val scopeStart = if (hasExplicitMultiSummary) explicitOrderStart else implicitScopeStart
                    val groupDrafts = drafts.subList(scopeStart, drafts.size)
                    propagateAccountToGroup(matchAccountExactOrAlias(cleanForClause, accounts), groupDrafts)
                    val originalSum = groupDrafts.sumOf { it.originalCents }
                    if (clauseAmount == originalSum) {
                        groupDrafts.forEach { d ->
                            d.actualPayCents = null
                            d.discountCents = 0L
                        }
                        lastWholeOrderWarningIndex?.let { idxWarn ->
                            if (idxWarn in warnings.indices) warnings.removeAt(idxWarn)
                        }
                    } else {
                        allocateWholeOrderAmount(groupDrafts, clauseAmount)
                        val msg = if (clauseAmount < originalSum) {
                            "已按整单实付 ${MoneyFormatter.formatCents(clauseAmount)}（较明细优惠 ${MoneyFormatter.formatCents(originalSum - clauseAmount)}）按比例分摊到 ${groupDrafts.size} 笔，点击单笔可微调"
                        } else {
                            "整单实付 ${MoneyFormatter.formatCents(clauseAmount)} 高于明细小计 ${MoneyFormatter.formatCents(originalSum)}，已按比例分摊到 ${groupDrafts.size} 笔，请核对"
                        }
                        lastWholeOrderWarningIndex?.let { idxWarn ->
                            warnings[idxWarn] = msg
                        } ?: run {
                            warnings.add(msg)
                            lastWholeOrderWarningIndex = warnings.lastIndex
                        }
                    }
                    pendingOrderScopeStart = null
                    lastWholeOrderWarningIndex = null
                } else {
                    val target = drafts.last()
                    target.actualPayCents = clauseAmount
                    val payAccount = matchAccountExactOrAlias(cleanForClause, accounts)
                    if (payAccount != null && target.bill.type != TransactionType.TRANSFER) {
                        target.bill = target.bill.copy(
                            accountId = payAccount.id,
                            accountName = payAccount.name,
                            accountWarning = null
                        )
                        target.hasExplicitAccount = true
                    }
                }
                return@forEachIndexed
            }

            // 3.5 Standalone trailing voucher hoarding clause (e.g. "买火锅团购券88，放卡券" or "，待核销")
            if (drafts.isNotEmpty() && clauseAmount == null && VOUCHER_HOARD_INTENT_RE.containsMatchIn(cleanForClause)) {
                val target = drafts.last()
                if (target.bill.type == TransactionType.EXPENSE) {
                    val parsedCount = extractVoucherCount(cleanForClause)
                    val resolvedCount = if (parsedCount > 1) parsedCount else target.bill.voucherCount
                    target.bill = target.bill.copy(
                        saveAsVoucher = true,
                        voucherCount = resolvedCount
                    )
                }
                return@forEachIndexed
            }

            // 4. Normal standalone transaction segment
            pendingOrderScopeStart = null
            lastWholeOrderWarningIndex = null
            val parsed = parseSingle(
                rawInput = segment,
                accounts = accounts,
                categories = categories,
                now = now,
                zoneId = zoneId,
                index = idx,
                inheritedDate = inheritedDate
            )
            if (parsed != null) {
                val hasAcc = matchAccountExactOrAlias(segment, accounts) != null
                drafts.add(
                    ClauseDraft(
                        bill = parsed,
                        originalCents = parsed.amountCents,
                        hasExplicitAccount = hasAcc
                    )
                )
            }
        }

        val results = drafts.mapIndexed { finalIdx, draft ->
            val finalCents = resolveEffectiveAmount(draft)
            var extraWarning: String? = null
            if (draft.actualPayCents != null && draft.discountCents > 0L) {
                val expected = draft.originalCents - draft.discountCents
                if (expected != draft.actualPayCents) {
                    extraWarning = "原价减优惠(${MoneyFormatter.formatCents(expected.coerceAtLeast(0L))})与实付不一致，已按实付入账"
                    warnings.add(extraWarning)
                }
            } else if (draft.actualPayCents == null && draft.discountCents >= draft.originalCents && draft.discountCents > 0L) {
                extraWarning = "优惠金额不小于原价，暂保留原价请核对"
                warnings.add(extraWarning)
            }

            val mergedWarning = listOfNotNull(draft.bill.accountWarning, extraWarning)
                .joinToString("；")
                .ifBlank { null }

            val finalNote = if (finalCents < draft.originalCents && draft.discountTags.isNotEmpty()) {
                val tagText = draft.discountTags.joinToString("、") { (label, cents) ->
                    "$label -${MoneyFormatter.formatCompactCents(cents)}"
                }
                if (draft.bill.note.isBlank()) {
                    tagText
                } else {
                    "${draft.bill.note}（$tagText）"
                }.take(80)
            } else {
                draft.bill.note
            }

            draft.bill.copy(
                id = "${finalIdx}_${draft.bill.occurredAt}_${finalCents}",
                amountCents = finalCents,
                note = finalNote,
                accountWarning = mergedWarning
            )
        }

        return if (results.isEmpty()) {
            NaturalLanguageParseResult(emptyList(), "未能拆分出有效账单，试试用逗号分隔多笔消费")
        } else {
            NaturalLanguageParseResult(
                bills = results,
                errorMessage = null,
                warningMessage = warnings.distinct().joinToString("；").ifBlank { null }
            )
        }
    }

    private fun propagateAccountToGroup(account: AccountModel?, groupDrafts: List<ClauseDraft>) {
        if (account == null) return
        groupDrafts.forEach { d ->
            if (!d.hasExplicitAccount && d.bill.type != TransactionType.TRANSFER) {
                d.bill = d.bill.copy(
                    accountId = account.id,
                    accountName = account.name,
                    accountWarning = null
                )
            }
        }
    }

    /**
     * Proportionally allocates [targetTotalCents] across [groupDrafts] in exact integer cents
     * using each item's [ClauseDraft.originalCents] as weight, guaranteeing sum == [targetTotalCents].
     */
    private fun allocateWholeOrderAmount(groupDrafts: List<ClauseDraft>, targetTotalCents: Long) {
        if (groupDrafts.isEmpty() || targetTotalCents <= 0L) return
        val weights = groupDrafts.map { it.originalCents.coerceAtLeast(1L) }
        val weightSum = weights.sum()
        val ensurePositivePerItem = targetTotalCents >= groupDrafts.size
        var allocated = 0L
        groupDrafts.forEachIndexed { i, d ->
            val share = if (i == groupDrafts.lastIndex) {
                (targetTotalCents - allocated).coerceAtLeast(0L)
            } else {
                val remainingItemsAfter = (groupDrafts.size - 1 - i).toLong()
                val rawShare = BigDecimal.valueOf(targetTotalCents)
                    .multiply(BigDecimal.valueOf(weights[i]))
                    .divide(BigDecimal.valueOf(weightSum), 0, RoundingMode.HALF_UP)
                    .toLong()
                val minAllowed = if (ensurePositivePerItem) 1L else 0L
                val maxAllowed = (targetTotalCents - allocated - if (ensurePositivePerItem) remainingItemsAfter else 0L)
                    .coerceAtLeast(minAllowed)
                rawShare.coerceIn(minAllowed, maxAllowed)
            }
            allocated += share
            d.actualPayCents = share
            d.discountCents = 0L
        }
    }

    private fun resolveEffectiveAmount(draft: ClauseDraft): Long {
        draft.actualPayCents?.let { return it }
        if (draft.discountCents > 0L && draft.originalCents > draft.discountCents) {
            return draft.originalCents - draft.discountCents
        }
        return draft.originalCents
    }

    private fun isStandaloneTotalClause(cleanText: String, accounts: List<AccountModel>): Boolean {
        val trimmed = cleanText.trim()
        val prefixMatch = TOTAL_SUMMARY_PREFIX_RE.find(trimmed) ?: return false
        var remainder = trimmed.removeRange(prefixMatch.range)
        remainder = stripAmountsForSemanticCheck(remainder)
        remainder = stripAccountTokensForSemanticCheck(remainder, accounts)
        remainder = remainder
            .replace(Regex("""(?:元钱|块钱|元|块|人民币|钱|左右|整|吧|了|的|用|走|付|支付|花费|花了|消费|支出|\s|[，。,；;：:!！?？])"""), "")
        return remainder.isEmpty()
    }

    private fun isDiscountClause(cleanText: String, accounts: List<AccountModel>): Boolean {
        val trimmed = cleanText.trim()
        if (!DISCOUNT_CLAUSE_RE.containsMatchIn(trimmed)) return false
        if (DISCOUNT_NON_STANDALONE_VERB_RE.containsMatchIn(trimmed)) return false
        var stripped = stripAmountsForSemanticCheck(trimmed)
        stripped = stripAccountTokensForSemanticCheck(stripped, accounts)
        stripped = DISCOUNT_CLAUSE_RE.replace(stripped, " ")
        stripped = stripped.replace(
            Regex(
                """(?:碰一下|碰一碰|云闪付|银联|龙支付|掌银|翼支付|数字人民币|数币|支付宝|微信|美团|饿了么|淘宝|天猫|京东|拼多多|抖音|滴滴|高德|活动|平台|商家|银行|信用卡|储蓄卡|卡|积分|淘金币|京豆|红包|会员|但是|不过|然后|而且|其中|叠加|使用|用了|领了|领取|用|领|再|又|共|有|元钱|块钱|元|块|钱|了|的|\s|[，。,；;：:])"""
            ),
            ""
        )
        return stripped.length <= 3
    }

    private fun extractDiscountLabel(cleanText: String): String {
        val text = cleanText.trim()
        val matchedBank = BANK_BRANDS.firstOrNull { brand ->
            brand.aliases.any { text.contains(it, ignoreCase = true) }
        }?.displayLabel

        return when {
            text.contains("碰一下") || text.contains("碰一碰") -> {
                if (text.contains("支付宝", ignoreCase = true) || text.contains("zfb", ignoreCase = true)) {
                    "支付宝碰一下立减"
                } else {
                    "碰一下立减"
                }
            }
            matchedBank != null -> when {
                text.contains("立减金") -> "${matchedBank}立减金"
                text.contains("刷卡金") -> "${matchedBank}刷卡金"
                text.contains("满减") -> "${matchedBank}满减"
                text.contains("立减") -> "${matchedBank}立减"
                else -> "${matchedBank}优惠"
            }
            text.contains("微信", ignoreCase = true) -> when {
                text.contains("立减金") -> "微信立减金"
                text.contains("红包") -> "微信红包抵扣"
                text.contains("立减") -> "微信立减"
                else -> "微信优惠"
            }
            text.contains("支付宝", ignoreCase = true) -> when {
                text.contains("红包") -> "支付宝红包抵扣"
                text.contains("立减金") -> "支付宝立减金"
                text.contains("立减") -> "支付宝立减"
                else -> "支付宝优惠"
            }
            text.contains("云闪付") || text.contains("银联") -> "云闪付立减"
            text.contains("国补") || text.contains("国家补贴") || text.contains("政府补贴") -> "国补"
            text.contains("消费券") -> "消费券"
            text.contains("百亿补贴") -> "百亿补贴"
            text.contains("神券") -> when {
                text.contains("美团") -> "美团神券"
                text.contains("饿了么") -> "饿了么神券"
                else -> "平台神券"
            }
            text.contains("淘金币") -> "淘金币抵扣"
            text.contains("京豆") -> "京豆抵扣"
            text.contains("积分") -> "积分抵扣"
            text.contains("红包") -> "红包抵扣"
            text.contains("会员") -> "会员折扣"
            text.contains("立减金") -> "立减金"
            text.contains("刷卡金") -> "刷卡金"
            text.contains("随机立减") || text.contains("随机减") -> "随机立减"
            text.contains("满减") -> "满减"
            text.contains("代金券") -> "代金券"
            text.contains("折扣券") -> "折扣券"
            text.contains("优惠券") -> "优惠券"
            text.contains("立减") -> "立减"
            else -> "优惠"
        }
    }

    private fun isActualPayClause(cleanText: String): Boolean {
        val trimmed = cleanText.trim()
        if (!ACTUAL_PAY_CLAUSE_RE.containsMatchIn(trimmed)) return false
        val stripped = stripAmountsForSemanticCheck(ACTUAL_PAY_CLAUSE_RE.replace(trimmed, " "))
            .replace(Regex("""(?:微信钱包|微信支付|微信|支付宝|招行|银行卡|花呗|信用卡|现金|最后|最终|总共|一共|共|用|走|通过|刷|元钱|块钱|元|块|钱|了|的|\s|[，。,；;：:])"""), "")
        return stripped.length <= 3
    }

    private fun stripAmountsForSemanticCheck(text: String): String {
        var s = ARABIC_SCALED_OR_UNIT_RE.replace(text, " ")
        s = ARABIC_PREFIX_CURRENCY_RE.replace(s, " ")
        for (chAmt in findChineseAmountMatches(s).asReversed()) {
            s = s.replaceRange(chAmt.range, " ")
        }
        return ARABIC_BARE_RE.replace(s, " ")
    }

    private fun stripAccountTokensForSemanticCheck(text: String, accounts: List<AccountModel>): String {
        var s = text
        accounts.forEach { if (it.name.isNotBlank()) s = s.replace(it.name, " ", ignoreCase = true) }
        BANK_BRANDS.forEach { b -> b.aliases.forEach { s = s.replace(it, " ", ignoreCase = true) } }
        GENERIC_ACCOUNT_ALIASES.forEach { (aliases, _) -> aliases.forEach { s = s.replace(it, " ", ignoreCase = true) } }
        return s
    }

    private fun splitIntoSegments(text: String): List<String> {
        val primaryParts = text.split(SEGMENT_SPLIT_RE).map { it.trim() }.filter { it.isNotEmpty() }
        val expanded = ArrayList<String>()
        for (part in primaryParts) {
            val cleanPart = stripDateAndTime(part)
            val amounts = extractAllAmounts(cleanPart)
            if (amounts.size <= 1) {
                expanded.add(part)
            } else {
                // Split inline multi-amount phrases such as "午餐30晚餐45打车12" or "打车25元优惠5元实付20元"
                val dateTimeRanges = findDateTimeRanges(part)
                val rawMatches = extractAllAmounts(part).filter { amt ->
                    dateTimeRanges.none { dt -> amt.range.first <= dt.last && amt.range.last >= dt.first }
                }
                if (rawMatches.size <= 1) {
                    expanded.add(part)
                } else {
                    var lastEnd = 0
                    rawMatches.forEachIndexed { idx, m ->
                        val seg = if (idx == rawMatches.lastIndex) {
                            part.substring(lastEnd).trim(' ', '，', ',', '。')
                        } else {
                            part.substring(lastEnd, m.range.last + 1).trim(' ', '，', ',', '。')
                        }
                        if (seg.isNotEmpty()) expanded.add(seg)
                        lastEnd = m.range.last + 1
                    }
                }
            }
        }
        return expanded
    }

    private fun findDateTimeRanges(text: String): List<IntRange> {
        val ranges = ArrayList<IntRange>()
        listOf(
            FULL_DATE_RE,
            SHORT_YEAR_CN_DATE_RE,
            SHORT_YEAR_SEP_DATE_RE,
            REL_YEAR_DATE_RE,
            MONTH_DAY_RE,
            HEAD_DOT_DATE_RE,
            TIME_RE
        ).forEach { re ->
            re.findAll(text).forEach { ranges.add(it.range) }
        }
        return ranges
    }

    private fun parseSingle(
        rawInput: String,
        accounts: List<AccountModel>,
        categories: List<CategoryModel>,
        now: LocalDateTime,
        zoneId: ZoneId,
        index: Int,
        inheritedDate: LocalDate? = null
    ): ParsedNaturalBill? {
        var working = rawInput.trim()
        if (working.isEmpty()) return null

        var explicitType: TransactionType? = null
        var explicitCategory: CategoryModel? = null

        val firstSplit = working.split(Regex("""\s+"""), limit = 2)
        if (firstSplit.size == 2) {
            val head = firstSplit[0]
            TYPE_PREFIXES[head]?.let {
                explicitType = it
                working = firstSplit[1].trim()
            } ?: categories.firstOrNull { it.name == head }?.let {
                explicitCategory = it
                explicitType = it.type
                working = firstSplit[1].trim()
            }
        }

        val explicitDate = parseExplicitDate(working, now.toLocalDate(), referenceDate = inheritedDate)
        val finalDate = explicitDate ?: inheritedDate ?: now.toLocalDate()
        val parsedTime = parseTime(working) ?: now.toLocalTime()
        val occurredAt = LocalDateTime.of(finalDate, parsedTime).atZone(zoneId).toInstant().toEpochMilli()

        val stripDayOnly = inheritedDate != null
        val textForAmount = stripDateAndTime(working, stripDayOnly = stripDayOnly)
        val amountExtraction = extractBestAmount(textForAmount) ?: return null
        val amountCents = amountExtraction.cents

        // Check for inter-account transfer syntax (e.g., "招行转微信500")
        val transferAccounts = detectTransferAccounts(textForAmount, accounts)
        val isTransfer = explicitType == TransactionType.TRANSFER ||
            (explicitType == null && transferAccounts != null)

        val resolvedType = when {
            isTransfer && accounts.size >= 2 -> TransactionType.TRANSFER
            explicitType != null && explicitType != TransactionType.TRANSFER -> explicitType
            INCOME_KEYWORDS.any { kw ->
                working.contains(kw) && (kw != "发了" || !OUTGOING_SEND_OR_SPEND_RE.containsMatchIn(working))
            } -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        val isVoucherHoard = resolvedType == TransactionType.EXPENSE &&
            VOUCHER_HOARD_INTENT_RE.containsMatchIn(textForAmount)
        val voucherCount = if (isVoucherHoard) extractVoucherCount(textForAmount) else 1

        val fromResolution: AccountResolution
        val targetAccount: AccountModel?
        if (resolvedType == TransactionType.TRANSFER) {
            val pair = transferAccounts ?: (accounts[0] to accounts[1])
            fromResolution = AccountResolution(pair.first, null, null)
            targetAccount = pair.second
        } else {
            val candidateAccounts = if (isVoucherHoard) {
                accounts.filter { it.type != AccountType.PREPAID }.ifEmpty { accounts }
            } else {
                accounts
            }
            fromResolution = detectSingleAccountWithWarning(working, candidateAccounts)
            targetAccount = null
        }

        val resolvedCategory = if (resolvedType == TransactionType.TRANSFER) {
            null
        } else {
            explicitCategory?.takeIf { it.type == resolvedType }
                ?: detectCategory(working, resolvedType, categories)
        }

        val cleanNote = extractCleanNote(
            raw = working,
            matchedAccounts = listOfNotNull(fromResolution.account, targetAccount),
            mentionedAccountToken = fromResolution.matchedToken,
            matchedCategoryName = resolvedCategory?.name,
            type = resolvedType,
            stripDayOnly = stripDayOnly,
            isVoucherHoard = isVoucherHoard
        )

        return ParsedNaturalBill(
            id = "${index}_${occurredAt}_${amountCents}",
            type = resolvedType,
            amountCents = amountCents,
            categoryId = resolvedCategory?.id,
            categoryName = when (resolvedType) {
                TransactionType.TRANSFER -> "账户转账"
                else -> resolvedCategory?.name ?: "其他"
            },
            categoryIconKey = when (resolvedType) {
                TransactionType.TRANSFER -> "arrow_left_right"
                else -> resolvedCategory?.iconKey ?: "ellipsis"
            },
            categoryColorArgb = when (resolvedType) {
                TransactionType.TRANSFER -> 0xFF0D84FFL
                else -> resolvedCategory?.colorArgb ?: 0xFF64748BL
            },
            accountId = fromResolution.account.id,
            accountName = fromResolution.account.name,
            targetAccountId = targetAccount?.id,
            targetAccountName = targetAccount?.name,
            note = cleanNote,
            occurredAt = occurredAt,
            rawSegment = rawInput,
            accountWarning = fromResolution.warning,
            saveAsVoucher = isVoucherHoard,
            voucherCount = voucherCount
        )
    }

    private fun extractVoucherCount(text: String): Int {
        VOUCHER_COUNT_ARABIC_RE.find(text)?.let { m ->
            val count = m.groupValues[1].toIntOrNull()
            if (count != null && count in 1..99) return count
        }
        VOUCHER_COUNT_CN_RE.find(text)?.let { m ->
            val count = parseChineseNumberToYuan(m.groupValues[1])?.toInt()
            if (count != null && count in 1..99) return count
        }
        return 1
    }

    private fun extractBestAmount(text: String): AmountExtraction? {
        // Priority 1: Explicit unit/scale Arabic number ("1.2万", "28.5元", "35块5")
        ARABIC_SCALED_OR_UNIT_RE.find(text)?.let { m ->
            parseArabicMatch(m)?.let { return AmountExtraction(it, m.range) }
        }
        // Priority 2: Explicit currency prefix ("¥18", "￥199.5")
        ARABIC_PREFIX_CURRENCY_RE.find(text)?.let { m ->
            parsePositiveCents(m.groupValues[1])?.let { return AmountExtraction(it, m.range) }
        }
        // Priority 3: Spoken Chinese numeral ("一万二", "三十五块五", "五百", "八块五")
        findChineseAmountMatches(text).firstOrNull()?.let { return it }
        // Priority 4: Bare Arabic number ("牛肉面28.5", "12000") excluding quantity measure units
        ARABIC_BARE_RE.find(text)?.let { m ->
            parsePositiveCents(m.groupValues[1])?.let { return AmountExtraction(it, m.range) }
        }
        return null
    }

    private fun extractAllAmounts(text: String): List<AmountExtraction> {
        val found = ArrayList<AmountExtraction>()
        fun overlaps(r: IntRange): Boolean = found.any { r.first <= it.range.last && r.last >= it.range.first }

        ARABIC_SCALED_OR_UNIT_RE.findAll(text).forEach { m ->
            val cents = parseArabicMatch(m)
            if (cents != null && !overlaps(m.range)) {
                found.add(AmountExtraction(cents, m.range))
            }
        }
        ARABIC_PREFIX_CURRENCY_RE.findAll(text).forEach { m ->
            val cents = parsePositiveCents(m.groupValues[1])
            if (cents != null && !overlaps(m.range)) {
                found.add(AmountExtraction(cents, m.range))
            }
        }
        findChineseAmountMatches(text).forEach { ext ->
            if (!overlaps(ext.range)) {
                found.add(ext)
            }
        }
        ARABIC_BARE_RE.findAll(text).forEach { m ->
            val cents = parsePositiveCents(m.groupValues[1])
            if (cents != null && !overlaps(m.range)) {
                found.add(AmountExtraction(cents, m.range))
            }
        }
        return found.sortedBy { it.range.first }
    }

    private fun parseArabicMatch(m: MatchResult): Long? {
        val baseStr = m.groupValues[1]
        val scale = m.groupValues[2]
        val trailingDime = m.groupValues[3]
        val base = baseStr.toBigDecimalOrNull()?.abs() ?: return null
        if (base <= BigDecimal.ZERO) return null

        val multiplier = when (scale.lowercase()) {
            "万", "w" -> BigDecimal(10_000)
            "千", "k" -> BigDecimal(1_000)
            "百" -> BigDecimal(100)
            else -> BigDecimal.ONE
        }
        var yuan = base.multiply(multiplier)
        if (scale.isEmpty() && trailingDime.isNotEmpty() && !baseStr.contains('.')) {
            val dime = trailingDime.toBigDecimalOrNull()
            if (dime != null) {
                yuan = yuan.add(dime.divide(BigDecimal(10)))
            }
        }
        val cents = yuan.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
        val longVal = runCatching { cents.longValueExact() }.getOrNull() ?: return null
        return if (longVal in 1L..MAX_CENTS) longVal else null
    }

    private fun findChineseAmountMatches(text: String): List<AmountExtraction> {
        val list = ArrayList<AmountExtraction>()
        CHINESE_AMOUNT_RE.findAll(text).forEach { m ->
            val rawMatch = m.value
            val numBody = m.groupValues[1]
            val trailingJiao = m.groupValues[2]
            val hasCurrencyUnit = rawMatch.contains('块') || rawMatch.contains('元')
            val hasScaleUnit = numBody.any { it in "十百千万" }
            // Avoid matching casual single-digit words like "一碗面" or "两个人"
            if (!hasCurrencyUnit && !hasScaleUnit) return@forEach
            // Skip Chinese quantity numerals followed directly by a measure unit (e.g. "十二件衣服", "十双鞋")
            if (!hasCurrencyUnit && m.range.last + 1 < text.length) {
                val trailing = text.substring(m.range.last + 1)
                if (TRAILING_MEASURE_UNIT_RE.containsMatchIn(trailing)) return@forEach
            }
            val yuan = parseChineseNumberToYuan(numBody, trailingJiao) ?: return@forEach
            val cents = yuan.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
            val longVal = runCatching { cents.longValueExact() }.getOrNull() ?: return@forEach
            if (longVal in 1L..MAX_CENTS) {
                list.add(AmountExtraction(longVal, m.range))
            }
        }
        return list
    }

    /**
     * Parses spoken Chinese numbers including colloquial shorthand like "一万二" (12000),
     * "两千五" (2500), "三百八" (380), "三十五块五" (35.5), "八块半" (8.5).
     */
    internal fun parseChineseNumberToYuan(body: String, trailingJiao: String = ""): BigDecimal? {
        if (body.isEmpty()) return null
        val digitMap = mapOf(
            '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2,
            '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
        )
        val parts = body.split('点', limit = 2)
        val intPart = parts[0]
        val fracPart = parts.getOrNull(1).orEmpty()

        var total = 0L
        var section = 0L
        var currentDigit = -1L
        var lastUnit = 0L

        for (ch in intPart) {
            val d = digitMap[ch]
            if (d != null) {
                currentDigit = d.toLong()
                continue
            }
            val unit = when (ch) {
                '十' -> 10L
                '百' -> 100L
                '千' -> 1000L
                '万' -> 10000L
                else -> return null
            }
            if (unit == 10000L) {
                if (currentDigit >= 0L) {
                    section += currentDigit
                    currentDigit = -1L
                }
                if (section == 0L) section = 1L
                total += section * 10000L
                section = 0L
                lastUnit = 10000L
            } else {
                val factor = when {
                    currentDigit >= 0L -> currentDigit
                    unit == 10L -> 1L // "十五" -> 15
                    else -> return null
                }
                section += factor * unit
                currentDigit = -1L
                lastUnit = unit
            }
        }
        if (currentDigit >= 0L) {
            // Colloquial shorthand: "一万二" -> 12000, "两千五" -> 2500, "三百八" -> 380
            val trailingMultiplier = if (intPart.length >= 2 && lastUnit >= 100L && !intPart.contains('零') && !intPart.contains('〇')) {
                lastUnit / 10L
            } else {
                1L
            }
            section += currentDigit * trailingMultiplier
        }
        total += section

        var result = BigDecimal.valueOf(total)
        if (fracPart.isNotEmpty()) {
            val fracDigits = StringBuilder()
            for (ch in fracPart) {
                val d = digitMap[ch] ?: return null
                fracDigits.append(d)
            }
            result = result.add(BigDecimal("0.$fracDigits"))
        } else if (trailingJiao.isNotEmpty()) {
            val jiao = if (trailingJiao == "半") 5 else (digitMap[trailingJiao[0]] ?: return null)
            result = result.add(BigDecimal.valueOf(jiao.toLong()).divide(BigDecimal(10)))
        }
        return if (result > BigDecimal.ZERO) result else null
    }

    private fun parsePositiveCents(numberStr: String): Long? {
        val bd = numberStr.trim().toBigDecimalOrNull() ?: return null
        val absBd = bd.abs()
        if (absBd <= BigDecimal.ZERO) return null
        val cents = absBd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
        val longVal = runCatching { cents.longValueExact() }.getOrNull() ?: return null
        return if (longVal in 1L..MAX_CENTS) longVal else null
    }

    /**
     * Parses an explicit date phrase from [text], returning `null` when no date is mentioned.
     * Crucially distinguishes explicit "今天/今日/当天" (returns [today]) from omitted dates (`null`)
     * so cross-day batches like "昨天吃饭一百二，今天早餐八块五" resolve each segment accurately.
     */
    internal fun parseExplicitDate(
        text: String,
        today: LocalDate,
        referenceDate: LocalDate? = null
    ): LocalDate? {
        FULL_DATE_RE.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null) {
                runCatching { return LocalDate.of(y, mo, d) }
            }
        }
        SHORT_YEAR_CN_DATE_RE.find(text)?.let { m ->
            val shortYear = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (shortYear != null && mo != null && d != null) {
                val fullYear = (today.year / 100) * 100 + shortYear
                runCatching { return LocalDate.of(fullYear, mo, d) }
            }
        }
        SHORT_YEAR_SEP_DATE_RE.find(text)?.let { m ->
            val shortYear = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (shortYear != null && mo != null && d != null && mo in 1..12 && d in 1..31) {
                val fullYear = (today.year / 100) * 100 + shortYear
                runCatching { return LocalDate.of(fullYear, mo, d) }
            }
        }
        REL_YEAR_DATE_RE.find(text)?.let { m ->
            val yearOffset = when (m.groupValues[1]) {
                "前年" -> -2
                "去年" -> -1
                "明年" -> 1
                else -> 0
            }
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (mo != null && d != null) {
                runCatching { return LocalDate.of(today.year + yearOffset, mo, d) }
            }
        }
        MONTH_DAY_RE.find(text)?.let { m ->
            val mo = m.groupValues[1].toIntOrNull()
            val d = m.groupValues[2].toIntOrNull()
            if (mo != null && d != null) {
                resolveMonthDayWithoutYear(mo, d, today)?.let { return it }
            }
        }
        HEAD_DOT_DATE_RE.find(text)?.let { m ->
            val mo = m.groupValues[1].toIntOrNull()
            val d = m.groupValues[2].toIntOrNull()
            if (mo != null && d != null && mo in 1..12 && d in 1..31) {
                resolveMonthDayWithoutYear(mo, d, today)?.let { return it }
            }
        }
        if (referenceDate != null) {
            DAY_ONLY_DATE_RE.find(text)?.let { m ->
                val d = m.groupValues[1].toIntOrNull()
                if (d != null && d in 1..31) {
                    runCatching { return LocalDate.of(referenceDate.year, referenceDate.monthValue, d) }
                }
            }
        }
        RELATIVE_DATE_RE.find(text)?.let { m ->
            return when (m.groupValues[1]) {
                "大前天" -> today.minusDays(3)
                "前天" -> today.minusDays(2)
                "昨天" -> today.minusDays(1)
                "今天", "今日", "当天" -> today
                "明天" -> today.plusDays(1)
                "后天" -> today.plusDays(2)
                else -> null
            }
        }
        WEEKDAY_RE.find(text)?.let { m ->
            val isLastWeek = m.groupValues[1] == "上"
            val targetDow = when (m.groupValues[2]) {
                "一" -> DayOfWeek.MONDAY
                "二" -> DayOfWeek.TUESDAY
                "三" -> DayOfWeek.WEDNESDAY
                "四" -> DayOfWeek.THURSDAY
                "五" -> DayOfWeek.FRIDAY
                "六" -> DayOfWeek.SATURDAY
                else -> DayOfWeek.SUNDAY
            }
            val startOfThisWeek = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val candidate = startOfThisWeek.plusDays((targetDow.value - 1).toLong())
            return if (isLastWeek) candidate.minusWeeks(1) else candidate
        }
        return null
    }

    /**
     * Resolves a year-less date such as "12月31日" relative to [today].
     * When the current-year candidate lies more than 7 days in the future (e.g., recording
     * "12月31日" on Jan 1 of the next year), rolls back one year to avoid silently filing
     * yesterday's bills a year into the future.
     */
    private fun resolveMonthDayWithoutYear(month: Int, day: Int, today: LocalDate): LocalDate? {
        val thisYearCandidate = runCatching { LocalDate.of(today.year, month, day) }.getOrNull()
        if (thisYearCandidate != null) {
            return if (thisYearCandidate.isAfter(today.plusDays(7))) {
                runCatching { LocalDate.of(today.year - 1, month, day) }.getOrDefault(thisYearCandidate)
            } else {
                thisYearCandidate
            }
        }
        // Handle Feb 29 when current year is non-leap but previous year was leap
        return runCatching { LocalDate.of(today.year - 1, month, day) }.getOrNull()
    }

    internal fun parseDate(text: String, today: LocalDate): LocalDate =
        parseExplicitDate(text, today) ?: today

    internal fun parseTime(text: String): LocalTime? {
        val m = TIME_RE.find(text) ?: return inferPeriodDefaultTime(text)
        val colonHour = m.groupValues[5]
        return if (colonHour.isNotEmpty()) {
            val h = colonHour.toIntOrNull() ?: return null
            val min = m.groupValues[6].toIntOrNull() ?: return null
            if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
        } else {
            var h = m.groupValues[2].toIntOrNull() ?: return null
            val min = when {
                m.groupValues[4] == "半" -> 30
                m.groupValues[3].isNotEmpty() -> m.groupValues[3].toIntOrNull() ?: 0
                else -> 0
            }
            val tag = m.groupValues[1]
            if (h < 12 && tag in listOf("午后", "下午", "傍晚", "晚上", "夜里")) {
                h += 12
            } else if (h == 12 && tag in listOf("凌晨", "早上", "上午")) {
                h = 0
            }
            if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
        }
    }

    private fun inferPeriodDefaultTime(text: String): LocalTime? = when {
        text.contains("早上") || text.contains("早餐") || text.contains("早饭") -> LocalTime.of(8, 30)
        text.contains("中午") || text.contains("午餐") || text.contains("午饭") -> LocalTime.of(12, 15)
        text.contains("下午") || text.contains("下午茶") -> LocalTime.of(15, 0)
        text.contains("晚上") || text.contains("晚餐") || text.contains("晚饭") -> LocalTime.of(19, 0)
        text.contains("夜宵") || text.contains("宵夜") -> LocalTime.of(22, 0)
        else -> null
    }

    private fun stripDate(text: String, stripDayOnly: Boolean = false): String {
        var t = text
        t = FULL_DATE_RE.replace(t, " ")
        t = SHORT_YEAR_CN_DATE_RE.replace(t, " ")
        t = SHORT_YEAR_SEP_DATE_RE.replace(t, " ")
        t = REL_YEAR_DATE_RE.replace(t, " ")
        t = MONTH_DAY_RE.replace(t, " ")
        t = HEAD_DOT_DATE_RE.replace(t, " ")
        if (stripDayOnly) {
            t = DAY_ONLY_DATE_RE.replace(t, " ")
        }
        t = RELATIVE_DATE_RE.replace(t, " ")
        t = WEEKDAY_RE.replace(t, " ")
        return t
    }

    private fun stripDateAndTime(text: String, stripDayOnly: Boolean = false): String {
        return TIME_RE.replace(stripDate(text, stripDayOnly = stripDayOnly), " ")
    }

    private fun detectTransferAccounts(
        text: String,
        accounts: List<AccountModel>
    ): Pair<AccountModel, AccountModel>? {
        if (accounts.size < 2) return null
        for (pattern in TRANSFER_PATTERNS) {
            val m = pattern.find(text) ?: continue
            val leftPart = m.groupValues[1]
            val rightPart = m.groupValues[2]
            val from = matchAccountExactOrAlias(leftPart, accounts)
            val to = matchAccountExactOrAlias(rightPart, accounts)
            if (from != null && to != null && from.id != to.id) {
                return from to to
            }
        }
        return null
    }

    private fun detectSingleAccountWithWarning(
        text: String,
        accounts: List<AccountModel>
    ): AccountResolution {
        val lower = text.lowercase()

        // 1. Direct match against user's actual Room account names (longest name first)
        accounts.sortedByDescending { it.name.length }.firstOrNull { acc ->
            acc.name.isNotBlank() && lower.contains(acc.name.lowercase())
        }?.let { return AccountResolution(it, it.name, null) }

        // 2. Specific bank brand matching (prevents silent wrong-bank assignment!)
        val bankAccounts = accounts.filter { it.type == AccountType.BANK }
        for (brand in BANK_BRANDS) {
            val hitAlias = brand.aliases.firstOrNull { lower.contains(it.lowercase()) } ?: continue
            val matchedBank = bankAccounts.firstOrNull { acc ->
                brand.aliases.any { alias -> acc.name.lowercase().contains(alias.lowercase()) }
            }
            if (matchedBank != null) {
                return AccountResolution(matchedBank, hitAlias, null)
            }
            val fallback = bankAccounts.firstOrNull() ?: accounts.first()
            return AccountResolution(
                account = fallback,
                matchedToken = hitAlias,
                warning = "未建「${brand.displayLabel}」账户，暂选 ${fallback.name}（点击可修改）"
            )
        }

        // 3. Generic wallet / credit / bank / cash aliases
        for ((aliases, preferredType) in GENERIC_ACCOUNT_ALIASES) {
            val hitAlias = aliases.firstOrNull { lower.contains(it.lowercase()) } ?: continue
            val byAliasName = accounts.firstOrNull { acc ->
                aliases.any { alias -> acc.name.lowercase().contains(alias.lowercase()) }
            }
            if (byAliasName != null) {
                return AccountResolution(byAliasName, hitAlias, null)
            }
            if (preferredType != null) {
                accounts.firstOrNull { it.type == preferredType }?.let {
                    return AccountResolution(it, hitAlias, null)
                }
            }
        }

        return AccountResolution(accounts.first(), null, null)
    }

    internal fun detectSingleAccount(text: String, accounts: List<AccountModel>): AccountModel =
        matchAccountExactOrAlias(text, accounts) ?: accounts.first()

    internal fun matchAccountExactOrAlias(text: String, accounts: List<AccountModel>): AccountModel? {
        val lower = text.lowercase()
        // 1. Direct match against user's actual Room account names
        accounts.sortedByDescending { it.name.length }.firstOrNull { acc ->
            acc.name.isNotBlank() && lower.contains(acc.name.lowercase())
        }?.let { return it }

        // 2. Specific bank brand match
        val bankAccounts = accounts.filter { it.type == AccountType.BANK }
        for (brand in BANK_BRANDS) {
            if (brand.aliases.any { lower.contains(it.lowercase()) }) {
                bankAccounts.firstOrNull { acc ->
                    brand.aliases.any { alias -> acc.name.lowercase().contains(alias.lowercase()) }
                }?.let { return it }
                return bankAccounts.firstOrNull()
            }
        }

        // 3. Generic aliases
        for ((aliases, preferredType) in GENERIC_ACCOUNT_ALIASES) {
            if (aliases.any { lower.contains(it.lowercase()) }) {
                accounts.firstOrNull { acc ->
                    aliases.any { alias -> acc.name.lowercase().contains(alias.lowercase()) }
                }?.let { return it }
                if (preferredType != null) {
                    accounts.firstOrNull { it.type == preferredType }?.let { return it }
                }
            }
        }
        return null
    }

    internal fun detectCategory(
        text: String,
        type: TransactionType,
        categories: List<CategoryModel>
    ): CategoryModel? {
        val scoped = categories.filter { it.type == type }
        if (scoped.isEmpty()) return null

        // 1. Direct match against category names (supports user custom categories!)
        scoped.sortedByDescending { it.name.length }.forEach { cat ->
            if (text.contains(cat.name)) return cat
        }

        // 2. Keyword dictionary match
        for ((catName, keywords) in CATEGORY_KEYWORDS) {
            if (keywords.any { text.contains(it, ignoreCase = true) }) {
                scoped.firstOrNull { it.name == catName }?.let { return it }
            }
        }

        // 3. Smart Chinese suffix heuristics
        val chineseWords = Regex("""[\u4e00-\u9fa5]{2,6}""").findAll(text).map { it.value }.toList()
        for (word in chineseWords) {
            val inferredName = when {
                word.endsWith("茶") || word.endsWith("咖") || word.endsWith("奶") || word.endsWith("汁") || word.endsWith("酒") ->
                    if (word !in setOf("薪水", "潜水")) "饮品" else null
                word.endsWith("面") || word.endsWith("粉") || word.endsWith("饭") || word.endsWith("餐") || word.endsWith("肉") || word.endsWith("粥") ->
                    "餐饮"
                word.endsWith("车") || word.endsWith("票") ->
                    if (word !in setOf("门票", "发票", "彩票")) "交通" else null
                word.endsWith("药") -> "医疗"
                else -> null
            }
            if (inferredName != null) {
                scoped.firstOrNull { it.name == inferredName }?.let { return it }
            }
        }

        return scoped.firstOrNull { it.name == "其他" } ?: scoped.first()
    }

    private fun extractCleanNote(
        raw: String,
        matchedAccounts: List<AccountModel>,
        mentionedAccountToken: String?,
        matchedCategoryName: String?,
        type: TransactionType,
        stripDayOnly: Boolean = false,
        isVoucherHoard: Boolean = false
    ): String {
        var cleaned = stripDateAndTime(raw, stripDayOnly = stripDayOnly)

        // 1. Remove extracted amounts (Arabic scaled/unit, currency-prefixed, Chinese numerals, bare Arabic)
        cleaned = ARABIC_SCALED_OR_UNIT_RE.replace(cleaned, " ")
        cleaned = ARABIC_PREFIX_CURRENCY_RE.replace(cleaned, " ")
        for (chAmt in findChineseAmountMatches(cleaned).asReversed()) {
            cleaned = cleaned.replaceRange(chAmt.range, " ")
        }
        cleaned = ARABIC_BARE_RE.replace(cleaned, " ")

        // 2. Remove preposition + account phrases (e.g. "到农行", "用微信", "从招行", "刷花呗")
        val accountTokens = LinkedHashSet<String>()
        matchedAccounts.forEach { if (it.name.isNotBlank()) accountTokens.add(it.name) }
        if (!mentionedAccountToken.isNullOrBlank()) accountTokens.add(mentionedAccountToken)
        BANK_BRANDS.forEach { b -> accountTokens.addAll(b.aliases) }
        GENERIC_ACCOUNT_ALIASES.forEach { (aliases, _) -> accountTokens.addAll(aliases) }
        val sortedAccountTokens = accountTokens.sortedByDescending { it.length }

        for (token in sortedAccountTokens) {
            if (!cleaned.contains(token, ignoreCase = true)) continue
            val escaped = Regex.escape(token)
            val withPrep = Regex("""(?:打到|转到|转入|存到|存入|充到|充入|到|进|入|用|从|通过|刷|走)(?:我的)?$escaped""", RegexOption.IGNORE_CASE)
            cleaned = withPrep.replace(cleaned, " ")
            cleaned = cleaned.replace(token, " ", ignoreCase = true)
        }

        // 3. Remove spoken action filler verbs & particles
        if (isVoucherHoard) {
            for (phrase in VOUCHER_HOARD_STRIP_PHRASES) {
                cleaned = cleaned.replace(phrase, " ")
            }
        }
        for (filler in FILLER_PHRASES) {
            cleaned = cleaned.replace(filler, " ")
        }

        cleaned = cleaned
            .replace(Regex("""[，。,；;：:、!！?？]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // 4. Trim residual standalone leading/trailing prepositions & Chinese particles
        val trimChars = if (isVoucherHoard) {
            setOf('的', '了', '到', '给', '用', '从', '在', '去', '把', '买', '吃', '喝', '发', '囤', '块', '元', '钱', ' ')
        } else {
            setOf('的', '了', '到', '给', '用', '从', '在', '去', '把', '买', '吃', '喝', '发', '块', '元', '钱', ' ')
        }
        while (cleaned.isNotEmpty() && cleaned.first() in trimChars) {
            cleaned = cleaned.drop(1)
        }
        while (cleaned.isNotEmpty() && cleaned.last() in trimChars) {
            cleaned = cleaned.dropLast(1)
        }
        // Collapse stray single-character particles left between spaces (e.g. "的 工资" -> "工资")
        cleaned = cleaned
            .split(Regex("""\s+"""))
            .filter { token -> token.isNotEmpty() && !(token.length == 1 && token[0] in trimChars) }
            .joinToString(" ")
            .trim()

        if (type == TransactionType.TRANSFER && (cleaned == "转" || cleaned == "账")) {
            return ""
        }
        // If remaining note duplicates the category label itself (e.g. category="工资", note="工资"), leave note clean/blank
        if (cleaned.isEmpty() || cleaned == matchedCategoryName) {
            return ""
        }
        return cleaned.take(40)
    }
}
