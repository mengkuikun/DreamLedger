package com.dreamledger.app.ui.theme

import androidx.annotation.DrawableRes
import com.composables.icons.lucide.R as LucideR

/**
 * Central registry mapping persisted category & account icon keys to Lucide vector drawables.
 * Using explicit R.drawable references lets R8 shrinkResources discard unused Lucide icons.
 */
object CategoryIconRegistry {

    @DrawableRes
    fun resolve(iconKey: String): Int = when (iconKey) {
        "utensils" -> LucideR.drawable.lucide_ic_utensils
        "car" -> LucideR.drawable.lucide_ic_car
        "shopping_bag" -> LucideR.drawable.lucide_ic_shopping_bag
        "package" -> LucideR.drawable.lucide_ic_package
        "gamepad" -> LucideR.drawable.lucide_ic_gamepad_2
        "house" -> LucideR.drawable.lucide_ic_house
        "heart_pulse" -> LucideR.drawable.lucide_ic_heart_pulse
        "book_open" -> LucideR.drawable.lucide_ic_book_open
        "coffee" -> LucideR.drawable.lucide_ic_coffee
        "ellipsis" -> LucideR.drawable.lucide_ic_ellipsis
        "briefcase" -> LucideR.drawable.lucide_ic_briefcase
        "award" -> LucideR.drawable.lucide_ic_award
        "trending_up" -> LucideR.drawable.lucide_ic_trending_up
        "laptop" -> LucideR.drawable.lucide_ic_laptop
        "gift" -> LucideR.drawable.lucide_ic_gift
        "coins" -> LucideR.drawable.lucide_ic_coins
        "wallet" -> LucideR.drawable.lucide_ic_wallet
        "smartphone" -> LucideR.drawable.lucide_ic_smartphone
        "landmark" -> LucideR.drawable.lucide_ic_landmark
        "banknote" -> LucideR.drawable.lucide_ic_banknote
        "credit_card" -> LucideR.drawable.lucide_ic_credit_card
        "sparkles" -> LucideR.drawable.lucide_ic_sparkles
        "tags" -> LucideR.drawable.lucide_ic_tags
        "ticket" -> LucideR.drawable.lucide_ic_ticket
        else -> LucideR.drawable.lucide_ic_receipt_text
    }

    val selectableCategoryIcons: List<Pair<String, String>> = listOf(
        "utensils" to "餐饮",
        "coffee" to "饮品",
        "car" to "出行",
        "shopping_bag" to "购物",
        "house" to "居家",
        "gamepad" to "娱乐",
        "heart_pulse" to "医疗",
        "book_open" to "学习",
        "package" to "日用",
        "briefcase" to "工作",
        "trending_up" to "理财",
        "gift" to "礼物",
        "laptop" to "数码",
        "sparkles" to "灵感",
        "coins" to "其他"
    )

    val selectableAccountIcons: List<Pair<String, String>> = listOf(
        "wallet" to "钱包",
        "smartphone" to "电子",
        "landmark" to "银行",
        "credit_card" to "信用",
        "banknote" to "现金",
        "ticket" to "卡券",
        "coins" to "理财"
    )

    val selectableAccentColors: List<Long> = listOf(
        0xFF0D84FFL,
        0xFF18A058L,
        0xFFFF6B4AL,
        0xFF5B6CF9L,
        0xFFEC4899L,
        0xFFF59E0BL,
        0xFF14B8A6L,
        0xFF8B5CF6L,
        0xFFE5484DL,
        0xFF64748BL
    )
}
