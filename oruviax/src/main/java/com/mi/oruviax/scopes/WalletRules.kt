package com.mi.oruviax.scopes

import java.security.MessageDigest

/** Pure presentation rules. Unknown channel types and menu entries remain native. */
internal object WalletRules {
    val promotions = setOf(
        "BANNER", "WEALTH", "LOAN", "WELFARE", "PROMOTION", "RECOMMEND", "MALL_SKU_ALBUM",
        "FOOD_REBATE", "NOVICE_EXCLUSIVE", "NOVICE_EXCLUSIVE_2", "INSTALLMENT_MALL", "ALIGN_PIC_ALBUM",
        "TOP_PICTURE", "PIC_ALBUM", "DOUBLE_BOARD", "THREE_BOARD", "FOUR_BOARD", "THREE_CARD_NO_BORDER",
        "LEFT_PIC_RIGHT_DOUBLE", "PIC_CARD", "GRAPHICS_BOARD", "SCROLL_VIEW",
    )

    fun isPromotionHolder(name: String) = name.startsWith("com.finshell.advertisement.") &&
        name.endsWith("ViewHolder") || name.startsWith("com.finshell.quickcardpkg.view.list.viewhold.QcpShortVideo")

    // A row without specific child IDs is a dedicated promotional or toolbar layout.
    data class Layout(val option: Option, val children: List<String> = emptyList())

    val layouts = buildMap<String, Layout> {
        fun rows(option: Option, vararg names: String, children: List<String> = emptyList()) {
            names.forEach { put(it, Layout(option, children)) }
        }
        rows(Option.WalletHome, "layout_sun_shine", "layout_operate_sun_shine_item")
        rows(Option.WalletMarketing, "qcp_layout_anim_float_ad")
        rows(Option.WalletSwipeAds, "layout_operate_sun_shine_consume", "layout_consume_recommend_business_view")
        rows(Option.WalletSwipeAds, "activity_nfc_open_success", "layout_pay_attach_result",
            children = listOf("layout_operate_banner", "layout_operate_sunshine"))
        rows(Option.WalletSwipeAds, "activity_consume_complete", children = listOf("banner_image"))
        rows(Option.WalletSwipeShortcuts, "layout_nfc_consume", children = listOf("layout_operate"))
        rows(Option.WalletToolbar, "consume_appbar_with_divider_layout")
        rows(Option.WalletToolbar, "fragment_dcp_main_page", "fragment_quick_card_pkg",
            children = listOf("appBarLayout", "app_bar_bg", "app_bar_center_clickable_view"))
        rows(Option.WalletFeed, "qcp_item_ad_ranking", "quick_card_item_ad_operation_view",
            "qcp_layou_app_activation_ad_horizontal", "qcp_layou_app_activation_ad_vertical",
            "qcp_layou_syn_big_text_down_ad", "qcp_layou_syn_big_text_up_ad", "qcp_layou_syn_small_ad",
            "qcp_layout_short_video_big_card", "qcp_layout_short_video_big_mul_card", "qcp_layout_short_video_small_card")
    }
    val presentation = (layouts.values.map { it.option }.toSet() + Option.WalletFeedback).toTypedArray()
}

internal object WalletDisplayId {
    private val valid = Regex("[0-9a-f]{64}")
    private val numbers = Regex("[\\p{N}\\s*•·-]{4,}")
    private val whitespace = Regex("\\s+")
    private val generic = listOf("交通卡", "公交卡", "地铁卡", "门禁卡", "校园卡", "车钥匙", "银行卡", "会员卡",
        "借记卡", "信用卡", "储蓄卡", "通行卡", "智能卡", "乘车卡", "饭卡", "钥匙", "交通联合")
    private val publicNames = listOf("中国银行", "中国工商银行", "中国建设银行", "中国农业银行", "中国邮政储蓄银行",
        "交通银行", "招商银行", "浦发银行", "民生银行", "中信银行", "兴业银行", "平安银行", "广发银行",
        "光大银行", "华夏银行", "上海交通卡", "北京市政交通一卡通", "京津冀互联互通卡", "深圳通", "岭南通",
        "长安通", "武汉通", "金陵通", "天府通", "甬城通", "羊城通", "琴岛通")
    fun valid(value: String?) = value != null && valid.matches(value)

    // Never retain a nickname, account suffix, card credential or the database row number.
    fun title(value: String): String {
        val text = whitespace.replace(numbers.replace(value.take(80), " "), " ").trim()
        publicNames.firstOrNull(text::contains)?.let { return it }
        return generic.firstOrNull(text::contains).orEmpty()
    }

    fun group(type: String, category: String, label: String): String? {
        if (type.isBlank() && category.isBlank()) return null
        return digest(type.trim(), category.trim(), numbers.replace(label.take(80), " ").trim())
    }

    fun member(group: String, localRow: Long?): String? =
        localRow?.takeIf { it > 0 }?.let { digest(group, it.toString()) }

    fun assigned(group: String, member: String?, first: String?, multiple: Boolean): String? = when {
        member == null && multiple -> null
        member == null || first == null || first == member -> group
        else -> member
    }

    private fun digest(vararg parts: String): String {
        val data = parts.joinToString("") { "${it.length}:$it" }.toByteArray(Charsets.UTF_8)
        val hash = MessageDigest.getInstance("SHA-256").digest(data)
        val hex = "0123456789abcdef"
        return buildString(64) {
            for (byte in hash) {
                append(hex[(byte.toInt() ushr 4) and 15])
                append(hex[byte.toInt() and 15])
            }
        }
    }
}
