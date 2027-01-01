package com.mi.oruviax.scopes

import android.annotation.SuppressLint
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import com.mi.oruviax.launcher.icons.slot
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.roundToInt

/** Rebinding a recycled holder can change its native padding or avatar independently. */
internal class AccountDimension {
    private var original = 0
    private var applied: Int? = null

    fun resolve(current: Int, percent: Int, minimum: Int = 0): Int {
        if (current != applied) original = current
        if (percent == 100 || original < 0) {
            applied = null
            return original
        }
        return (original * (percent.coerceIn(60, 150) / 100.0)).roundToInt().coerceAtLeast(minimum)
            .also { applied = it }
    }
}

private class AccountLabel(text: TextView) {
    private val ref = WeakReference(text)
    private var original = text.textSize
    private var unit = text.textSizeUnit
    private var applied: Float? = null

    fun resize(percent: Int) {
        val text = ref.get() ?: return
        if (text.textSize != applied || text.textSizeUnit != unit) {
            original = text.textSize
            unit = text.textSizeUnit
        }
        val px = original * (percent / 100f)
        if (text.textSize != px) text.setTextSize(unit, TypedValue.deriveDimension(unit, px, text.resources.displayMetrics))
        applied = if (percent == 100) null else text.textSize
    }
}

private class AvatarBox(view: View) {
    private val ref = WeakReference(view)
    private val width = AccountDimension()
    private val height = AccountDimension()

    fun resize(percent: Int) {
        val view = ref.get() ?: return
        val params = view.layoutParams ?: return
        val w = width.resolve(params.width, percent)
        val h = height.resolve(params.height, percent)
        if (w != params.width || h != params.height) {
            params.width = w
            params.height = h
            view.layoutParams = params
        }
    }
}

private class CardLayout(avatar: View, frame: View?, labels: List<TextView>) {
    private val boxes = listOfNotNull(avatar, frame).map(::AvatarBox)
    private val text = labels.map(::AccountLabel)
    private val minimum = AccountDimension()
    private val top = AccountDimension()
    private val bottom = AccountDimension()

    fun resize(card: View, percent: Int) {
        val touch = (48 * card.resources.displayMetrics.density).roundToInt()
        val height = minimum.resolve(card.minimumHeight, percent, touch)
        if (height != card.minimumHeight) card.minimumHeight = height
        val start = top.resolve(card.paddingTop, percent)
        val end = bottom.resolve(card.paddingBottom, percent)
        if (start != card.paddingTop || end != card.paddingBottom) {
            card.setPaddingRelative(card.paddingStart, start, card.paddingEnd, end)
        }
        boxes.forEach { it.resize(percent) }
        text.forEach { it.resize(percent) }
    }
}

@SuppressLint("DiscouragedApi")
private fun View.settingChild(name: String): View? {
    val id = resources.getIdentifier(name, "id", Hosts.Settings)
    return if (id == 0) null else findViewById(id)
}

private fun cardOf(root: View) = root.settingChild("user_center_preference") ?: root.takeIf {
    it.javaClass.name == "com.coui.appcompat.cardlist.COUICardListSelectedItemLayout"
}

internal class SettingsCardSizer(private val host: AppHost) {
    private val cards = WeakHashMap<View, CardLayout>()
    private val scale get() = if (host.enabled(Option.ResizeAccount)) host.prefs[Option.AccountPercent].coerceIn(60, 150) else 100

    fun install() {
        val user = SETTINGS_HOME + "user."
        host.bind("Settings account card binding") {
            val holder = host.require("androidx.preference.PreferenceViewHolder")
            val bind = host.exact(user + "UserCenterPreference", "onBindViewHolder", UNIT, holder)
            val item = holder.slot("itemView")
            val pref = host.require("androidx.preference.Preference")
            val key = pref.getMethod("getKey")
            val parent = pref.getMethod("getParent")
            fun onHome(row: Any): Boolean {
                if ((key.invoke(row) as? String) !in accountRows) return false
                var current = row
                repeat(8) {
                    current = parent.invoke(current) ?: return false
                    if (key.invoke(current) == SETTINGS_ACCOUNT) return true
                }
                return false
            }
            host.around(bind) { call ->
                if (scale == 100 && cards.isEmpty()) return@around call.proceed()
                val root = item.get(call.getArg(0)) as? View ?: return@around call.proceed()
                host.bind("Settings card recycle") {
                    cardOf(root)?.let { card -> cards.remove(card)?.resize(card, 100) }
                }
                val result = call.proceed()
                host.bind("Settings card size") {
                    if (scale != 100 && call.thisObject?.let(::onHome) == true) track(root)
                }
                result
            }
        }
        // Recent Settings builds place the preference inside a separate scrolling mask.
        val outer = host.type(user + "UserCenterAccountRowOuterLayout") ?: return
        val offset = outer.declares("applyCollapseOffsetToLayout", UNIT) ?: return
        val layout = outer.declares("onLayout", UNIT, BOOL, INT, INT, INT, INT) ?: return
        host.after(layout) { call, _ ->
            if (call.getArg(0) == true && scale != 100) {
                val view = call.thisObject as? View ?: return@after
                if (cardOf(view)?.let(cards::containsKey) == true) offset.invoke(view)
            }
        }
    }

    fun track(root: View) {
        val card = cardOf(root) ?: return
        val percent = scale
        if (percent == 100) {
            cards.remove(card)?.resize(card, 100)
            return
        }
        val state = cards.getOrPut(card) {
            val icon = card.findViewById<View>(android.R.id.icon)
            val avatar = icon ?: card.settingChild("iv_avatar_bg") ?: return
            val params = avatar.layoutParams ?: return
            if (params.width <= 0 || params.height <= 0) return
            val frame = if (icon == null) (avatar.parent as? View)?.takeUnless { it === card } else null
            val labels = if (icon == null) listOf(card.settingChild("tv_title"), card.settingChild("tv_content"))
                else listOf(card.findViewById<View>(android.R.id.title), card.findViewById<View>(android.R.id.summary))
            CardLayout(avatar, frame, labels.filterIsInstance<TextView>())
        }
        state.resize(card, percent)
    }

    fun refresh() {
        cards.keys.toList().forEach { card ->
            host.bind("Settings card refresh") {
                cards[card]?.resize(card, scale)
                if (scale == 100) cards.remove(card)
            }
        }
    }
}
