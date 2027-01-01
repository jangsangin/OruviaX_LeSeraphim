package com.mi.oruviax.scopes

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Animatable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.FrameLayout.LayoutParams as FrameParams
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams as LineParams
import android.widget.RelativeLayout
import android.widget.TextView
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.launcher.icons.methodsNamed
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val UPDATE = "com.oplus.settings.widget.preference.AboutDeviceOtaUpdatePreference"
private const val DEVICE_UTILS = "com.oplus.settings.utils.OplusDeviceInfoUtils"
private val brand = Regex("^(OPPO|OnePlus|realme|一加)\\s*", RegexOption.IGNORE_CASE)

internal fun aboutProductName(value: String) = value.trim().replace(brand, "").trim().ifBlank { value.trim() }

internal fun aboutProductLines(name: String, suffix: String?): Pair<String, String?> {
    val line = suffix?.trim()?.takeIf { it.isNotEmpty() && name.endsWith(it) && it != name }
    return if (line == null) name to null else name.removeSuffix(line).trim() to line
}

private class AboutOtaState : AboutRowState() {
    var refresh: (() -> Unit)? = null

    // Keep the original click handlers and asynchronously updated visibility intact.
    fun conceal(view: View) {
        val old = view.alpha
        val accessibility = view.importantForAccessibility
        remember {
            view.alpha = old
            view.importantForAccessibility = accessibility
        }
        view.alpha = 0f
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
}

internal class AboutOtaCard(private val host: AppHost) {
    private val roots = WeakHashMap<Any, WeakReference<ViewGroup>>()
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable {
        roots.values.toList().forEach { ref ->
            ref.get()?.let { root -> host.bind("About device refresh artwork") { render(root) } }
        }
    }

    fun install() {
        val preference = host.require(UPDATE)
        val bind = preference.methodsNamed("onBindViewHolder").single { it.parameterCount == 1 }
        val itemView = checkNotNull(bind.parameterTypes[0].field("itemView"))
        host.around(bind) { call ->
            val root = itemView.get(call.getArg(0)) as? ViewGroup ?: return@around call.proceed()
            host.bind("About device restore OTA") { clear(root) }
            val result = call.proceed()
            host.bind("About device OTA layout") {
                call.thisObject?.let { roots[it] = WeakReference(root) }
                render(root)
            }
            result
        }
        preference.methodsNamed("isSupportTopVideo", "isSupportEasterEggVideo")
            .filter { it.returnType == BOOL }.forEach { method ->
                host.constant(method, Option.AboutLayout, false)
            }
        preference.methodsNamed("updateFindNewer").filter { it.returnType == UNIT }.forEach { method ->
            host.after(method) { call, _ ->
                val root = roots[call.thisObject]?.get() ?: return@after
                (root.getTag(ABOUT_STATE) as? AboutOtaState)?.refresh?.invoke()
            }
        }
        host.onConfigChange { old, new ->
            if (old.artwork != new.artwork || old[Option.HideOtaInfo] != new[Option.HideOtaInfo] ||
                old[Option.AboutLayout] != new[Option.AboutLayout]) {
                handler.removeCallbacks(refresh)
                handler.post(refresh)
            }
        }
    }

    private fun clear(root: ViewGroup) {
        val previous = root.getTag(ABOUT_STATE) as? AboutOtaState ?: return
        root.setTag(ABOUT_STATE, null)
        previous.restore()
    }

    private fun render(root: ViewGroup) {
        clear(root)
        if (root.getTag(ABOUT_STATE) != null) return
        val config = host.prefs
        val custom = config.artwork
        val classic = config.on(Option.AboutLayout)
        val hide = config.on(Option.HideOtaInfo)
        if (!classic && !hide && custom == null) return
        val card = root.aboutChildren.filterIsInstance<ViewGroup>().firstOrNull { "COUICardView" in it.javaClass.name }
        val undo = AboutOtaState()
        try {
            when {
                card != null && classic -> classic(root, card, undo, custom, hide)
                card != null -> {
                    if (hide) root.aboutChildren.filterNot { it === card }.forEach(undo::conceal)
                    if (custom != null) {
                        val clip = card.clipToOutline
                        undo.remember { card.clipToOutline = clip }
                        card.clipToOutline = true
                        undo.insert(card, AboutImage(root.context, custom))
                    }
                }
                else -> {
                    val backdrop = root.aboutView("about_device_top_bg") as? ImageView ?: return
                    val box = backdrop.parent as? RelativeLayout ?: return
                    if (hide) box.aboutChildren.filterNot { it === backdrop }.forEach(undo::conceal)
                    if (custom != null) {
                        val image = AboutImage(root.context, custom)
                        val id = root.resources.aboutId("coui_round_corner_l", "dimen")
                        if (id != 0) {
                            val radius = root.resources.getDimension(id)
                            image.outlineProvider = object : ViewOutlineProvider() {
                                override fun getOutline(view: View, outline: Outline) {
                                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                                }
                            }
                            image.clipToOutline = true
                        }
                        undo.insert(box, image, box.indexOfChild(backdrop) + 1)
                    }
                }
            }
            root.setTag(ABOUT_STATE, undo)
        } catch (error: Throwable) {
            undo.restore()
            throw error
        }
    }

    private fun classic(root: ViewGroup, card: ViewGroup, undo: AboutOtaState, custom: OtaArtwork?, hide: Boolean) {
        val context = root.context
        val night = root.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        val ink = if (night) 0xfff0f2f4.toInt() else 0xff2e3235.toInt()
        val surface = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(-1, -1)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                if (night) intArrayOf(0xff4a3427.toInt(), 0xff252b2e.toInt())
                else intArrayOf(0xffefbe9e.toInt(), 0xffc3d4dc.toInt()))
        }
        surface.addView(AboutImage(context, custom, night))
        if (!hide) populate(surface, root, ink, undo)
        undo.saveBounds(root)
        val clip = card.clipToOutline
        undo.remember { card.clipToOutline = clip }
        card.clipToOutline = true
        root.aboutChildren.filterNot { it === card }.forEach(undo::conceal)
        card.aboutChildren.forEach(undo::conceal)
        undo.insert(card, surface)
        root.layoutParams?.let { p ->
            p.height = root.aboutDp(234)
            if (p is ViewGroup.MarginLayoutParams) {
                p.marginStart = root.aboutDp(16)
                p.marginEnd = root.aboutDp(16)
                p.topMargin = root.aboutDp(23)
                p.bottomMargin = root.aboutDp(16)
            }
            root.layoutParams = p
        }
    }

    private fun populate(surface: FrameLayout, root: ViewGroup, ink: Int, undo: AboutOtaState) {
        val context = root.context
        fun dp(value: Int) = root.aboutDp(value)
        val utils = host.type(DEVICE_UTILS)
        fun info(key: String): String? = runCatching {
            (utils?.method(key)?.invoke(null) as? String)?.trim()?.takeIf(String::isNotBlank)
        }.getOrNull()
        val name = aboutProductName(info("getOplusMarketName") ?: info("getDeviceModel") ?: Build.MODEL)
        val suffix = runCatching { utils?.method("extractLastChineseSubstring", TEXT)?.invoke(null, name) as? String }.getOrNull()
        val (model, edition) = aboutProductLines(name, suffix)
        fun label(value: String, size: Int, medium: Boolean = true) = TextView(context).apply {
            text = value
            setTextColor(ink)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, size.toFloat())
            includeFontPadding = false
            gravity = Gravity.CENTER
            if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        fun logo(drawable: String, fallback: String): View {
            val id = root.resources.aboutId(drawable, "drawable")
            return if (id == 0) label(fallback, 14) else ImageView(context).apply {
                setImageResource(id)
                setColorFilter(ink)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        }
        val top = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        surface.addView(logo("logo_view", Build.BRAND), FrameParams(dp(62), dp(14), top).apply { topMargin = dp(35) })
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(label(model, 34).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(30), 0, dp(30), 0)
        }, LineParams(-1, -2))
        if (edition != null) column.addView(label(edition, 16, false).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LineParams(-1, -2).apply { topMargin = dp(4) })
        surface.addView(column, FrameParams(-1, -2, top).apply { topMargin = dp(69) })

        val footer = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), 0)
        }
        footer.addView(logo("brand_logo", "ColorOS"), LineParams(dp(54), dp(15)))
        val version = label("", 14).apply {
            includeFontPadding = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        footer.addView(version, LineParams(-2, -2).apply { marginStart = dp(3); marginEnd = dp(4) })
        val arrow = logo("device_intent_ota", "›")
        footer.addView(arrow, LineParams(dp(15), dp(15)))
        val textId = root.resources.aboutId("new_version_text", "string")
        val badge = label(if (textId == 0) "" else context.getString(textId), 8)
        footer.addView(badge, LineParams(-2, -2).apply { marginStart = dp(8) })
        val dot = View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xffff5148.toInt()) }
        }
        footer.addView(dot, LineParams(dp(6), dp(6)).apply { marginStart = dp(3) })
        surface.addView(footer, FrameParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(30)
        })
        undo.refresh = {
            version.text = (root.aboutView("model_build_number") as? TextView)?.text?.toString()
                ?.trim()?.takeIf(String::isNotEmpty) ?: info("getOplusOSVersion").orEmpty()
            val available = root.aboutView("update_find")?.visibility == View.VISIBLE
            arrow.visibility = if (available) View.GONE else View.VISIBLE
            badge.visibility = if (available) View.VISIBLE else View.GONE
            dot.visibility = badge.visibility
        }
        undo.refresh?.invoke()
    }
}

// Decode the selected image only for an attached holder. A recycled view cancels
// its load and animated drawable without keeping a Settings activity alive.
private class AboutImage(context: Context, private val item: OtaArtwork?, private val night: Boolean? = null) :
    ImageView(context) {
    private var pending: Job? = null
    private var crop: OtaCrop? = null

    init {
        layoutParams = ViewGroup.LayoutParams(-1, -1)
        scaleType = ScaleType.CENTER_CROP
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (drawable != null) {
            if (isShown) (drawable as? Animatable)?.start()
            return
        }
        pending = CoroutineScope(Dispatchers.Main.immediate).launch {
            val ctx = context.applicationContext
            val image = withContext(Dispatchers.IO) { runCatching { item?.load(ctx) }.getOrNull() }
            if (image != null) {
                crop = item?.crop
                scaleType = ScaleType.MATRIX
                setImageDrawable(image)
                fit()
                if (isShown) (image as? Animatable)?.start()
            } else if (night != null) {
                val fallback = withContext(Dispatchers.IO) { backgroundFor(ctx, night) }
                if (fallback != null) setImageBitmap(fallback)
            }
        }
    }

    override fun onDetachedFromWindow() {
        pending?.cancel()
        pending = null
        (drawable as? Animatable)?.stop()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        val animated = drawable as? Animatable ?: return
        if (isVisible && isAttachedToWindow) animated.start() else animated.stop()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    private fun fit() {
        val image = drawable ?: return
        val focus = crop ?: return
        val w = image.intrinsicWidth
        val h = image.intrinsicHeight
        if (width < 1 || height < 1 || w < 1 || h < 1) return
        val scale = maxOf(width.toFloat() / w, height.toFloat() / h) * focus.zoom
        imageMatrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - w * scale) * focus.x, (height - h * scale) * focus.y)
        }
    }

    companion object {
        private val backgrounds = mutableMapOf<Boolean, WeakReference<Bitmap>>()

        @Synchronized private fun backgroundFor(context: Context, night: Boolean): Bitmap? {
            backgrounds[night]?.get()?.let { return it }
            val file = if (night) "about_ota_dark.png" else "about_ota_light.webp"
            val bitmap = runCatching {
                context.createPackageContext(BuildConfig.APPLICATION_ID, 0)
                    .assets.open("settings_c15/$file").use { BitmapFactory.decodeStream(it) }
            }.getOrNull() ?: return null
            backgrounds[night] = WeakReference(bitmap)
            return bitmap
        }
    }
}
