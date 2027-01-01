package com.mi.oruviax.scopes

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.launcher.icons.field
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.roundToInt

/** Only the presentation model's display fields participate. Hash local rows before any IPC. */
private data class DisplayCard(val group: String, val member: String?, val title: String)

private class WalletCardReader(owner: Class<*>, swipe: Boolean) {
    private fun property(owner: Class<*>, swipe: Boolean, field: String, name: String): (Any) -> String {
        if (swipe) {
            val getter = owner.getMethod(name)
            return { getter.invoke(it) as? String ?: "" }
        }
        val slot = owner.getField(field)
        return { slot.get(it) as? String ?: "" }
    }
    private val type = property(owner, swipe, "cardType", "getCardType")
    private val category = property(owner, swipe, "bizId", "getBizId")
    private val title = property(owner, swipe, "nameText", "getDisplayName")
    private val row = if (!swipe) null else runCatching { owner.getMethod("getId") }.getOrNull()
        ?.takeIf { it.returnType == Long::class.javaObjectType || it.returnType == Long::class.javaPrimitiveType }

    fun card(value: Any?): DisplayCard? {
        value ?: return null
        val label = title(value)
        val group = WalletDisplayId.group(type(value), category(value), label) ?: return null
        return DisplayCard(group, WalletDisplayId.member(group, row?.invoke(value) as? Long), WalletDisplayId.title(label))
    }
}

/** All registration, preference reads and image decoding run off the wallet's UI thread. */
internal class WalletImages(private val host: AppHost) {
    private val worker = walletWorker()
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { host.api.getRemotePreferences(APP_GROUP) }
    private val bindings = WeakHashMap<ImageView, WeakReference<Binding>>()
    private val known = mutableMapOf<DisplayCard, String>()
    private val ambiguous = hashSetOf<String>()
    private val bitmaps = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val corners by lazy { WalletCorners(host.type(WalletImageTargets.CIRCLE)) }
    private val refresh = Runnable {
        bindings.values.mapNotNull { it.get() }.forEach { it.update() }
    }

    fun install() {
        host.onConfigChange { _, _ -> if (!main.hasCallbacks(refresh)) main.post(refresh) }
        host.bind("wallet bag image") {
            val model = host.require(WalletImageTargets.MODEL)
            val reader = WalletCardReader(model, false)
            val holder = host.require(WalletImageTargets.HOLDER)
            val circle = host.require(WalletImageTargets.CIRCLE)
            val image = holder.declaredFields.single { it.type == circle }.apply { isAccessible = true }
            val bind = WalletMethodBindings.method(holder, "b0", "a0", holder, model, BOOL, INT, TEXT)
            host.after(bind) { call, _ -> attach(image.get(call.getArg(0)), reader, call.getArg(1)) }
        }
        val card = host.require(WalletImageTargets.CARD)
        val reader = WalletCardReader(card, true)
        host.bind("wallet swipe frame") {
            val face = checkNotNull(host.require(WalletImageTargets.FRAME).field("mCardImage"))
            host.after(host.exact(WalletImageTargets.FRAME, "onBindCommonData", UNIT, card, INT)) { call, _ ->
                attach(face.get(call.thisObject), reader, call.getArg(0))
            }
        }
        host.bind("wallet quick card creation") {
            host.after(host.exact(WalletImageTargets.QUICK, "createCustomCardView", View::class.java,
                FrameLayout::class.java, card)) { call, result -> attach(result, reader, call.getArg(1)) }
        }
        host.bind("wallet quick card update") {
            host.after(host.exact(WalletImageTargets.QUICK, "updateNfcCardViewData", BOOL, View::class.java, card)) { call, result ->
                if (result == true) attach(call.getArg(0), reader, call.getArg(1))
            }
        }
        host.bind("wallet dragonfly") {
            host.after(host.exact(WalletImageTargets.DRAGONFLY, "T", UNIT,
                host.require(WalletImageTargets.CIRCLE), card)) { call, _ ->
                attach(call.getArg(0), reader, call.getArg(1))
            }
        }
    }

    private fun attach(target: Any?, reader: WalletCardReader, value: Any?) {
        if (target !is ImageView) return
        val card = runCatching { reader.card(value) }.getOrNull()
        val existing = bindings[target]?.get()
        if (existing != null) existing.bind(card)
        else if (card != null) {
            val binding = Binding(target)
            bindings[target] = WeakReference(binding)
            target.addOnAttachStateChangeListener(binding)
            target.addOnLayoutChangeListener(binding)
            binding.bind(card)
        }
    }

    private fun key(resolver: ContentResolver, card: DisplayCard): String? {
        if (card.member == null && card.group in ambiguous) return null
        known[card]?.let { return it }
        val data = Bundle().apply {
            putString("label", card.title)
            if (card.member != null) putString("member", card.member)
        }
        val result = resolver.call(WalletCardCatalog.uri, WalletCardCatalog.SEEN, card.group, data) ?: return null
        if (result.getBoolean("multi") && ambiguous.add(card.group)) main.post(refresh)
        val id = result.getString("id")?.takeIf(WalletDisplayId::valid) ?: return null
        val preference = WalletCardCatalog.PREFIX + id
        if (known.size < 512) known[card] = preference
        return preference
    }

    private fun image(resolver: ContentResolver, id: String): Bitmap {
        bitmaps.get(id)?.let { return it }
        val uri = WalletCardCatalog.uri.buildUpon().appendPath(id).build()
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val size = info.size
            require(size.width.toLong() * size.height in 1..80_000_000L)
            val scale = minOf(1f, 1280f / maxOf(size.width, size.height))
            decoder.setTargetSize((size.width * scale).roundToInt().coerceAtLeast(1),
                (size.height * scale).roundToInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }.also { bitmaps.put(id, it) }
    }

    private inner class Binding(private val view: ImageView) : View.OnAttachStateChangeListener,
        View.OnLayoutChangeListener {
        private var card: DisplayCard? = null
        private var art: OtaArtwork? = null
        private var layer: WalletLayer? = null
        @Volatile private var revision = 0

        fun bind(next: DisplayCard?) {
            if (next != card) {
                clear()
                card = next
            }
            update()
        }

        private fun clear() {
            revision++
            layer?.let(view.overlay::remove)
            layer = null
            art = null
        }

        fun update() {
            val display = card ?: return
            if (!view.isAttachedToWindow) return
            val version = ++revision
            val resolver = view.context.applicationContext.contentResolver
            val previous = art
            worker.execute {
                if (revision != version) return@execute
                val next = runCatching {
                    if (DiagnosticData.paused) null else key(resolver, display)?.let { OtaArtwork.parse(prefs.getString(it, null)) }
                }.getOrNull()
                if (previous == next || version != revision) return@execute
                val bitmap = next?.let { runCatching { image(resolver, it.id) }.getOrNull() }
                main.post {
                    if (version != revision || !view.isAttachedToWindow) return@post
                    clear()
                    if (next == null || bitmap == null || DiagnosticData.paused) return@post
                    art = next
                    layer = WalletLayer(view, bitmap, next.crop, corners).also {
                        it.setBounds(0, 0, view.width, view.height)
                        view.overlay.add(it)
                    }
                }
            }
        }

        override fun onViewAttachedToWindow(v: View) = update()
        override fun onViewDetachedFromWindow(v: View) = clear()
        override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
            layer?.setBounds(0, 0, r - l, b - t)
        }
    }
}

private class WalletCorners(private val owner: Class<*>?) {
    private val type = owner?.field("p")
    private val pixels = owner?.field("q")
    private val clip = listOf("z1" to "N", "v1" to "L").firstNotNullOfOrNull { (test, name) ->
        val method = owner?.declares(test, BOOL) ?: return@firstNotNullOfOrNull null
        val radius = owner.field(name)?.takeIf { it.type == FLOAT } ?: return@firstNotNullOfOrNull null
        method to radius
    }
    fun radius(view: View): Float {
        if (owner?.isInstance(view) != true) return 0f
        return runCatching {
            if (clip != null && clip.first.invoke(view) == true) clip.second.getFloat(view)
            else if (type?.getInt(view) == 576) pixels?.getInt(view)?.toFloat() ?: 0f
            else 0f
        }.getOrDefault(0f)
    }
}

private class WalletLayer(
    private val view: View, private val bitmap: Bitmap, private val crop: OtaCrop, private val corners: WalletCorners,
) : Drawable() {
    private val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).also { it.shader = shader }
    private val outline = Outline()
    private var radius = 0f

    override fun onBoundsChange(bounds: Rect) {
        val scale = maxOf(bounds.width().toFloat() / bitmap.width, bounds.height().toFloat() / bitmap.height) * crop.zoom
        shader.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate((bounds.width() - bitmap.width * scale) * crop.x, (bounds.height() - bitmap.height * scale) * crop.y)
        })
        outline.setEmpty()
        try {
            view.outlineProvider?.getOutline(view, outline)
        } catch (_: RuntimeException) {
            outline.setEmpty()
        }
        radius = maxOf(0f, outline.radius, corners.radius(view))
    }

    override fun draw(canvas: Canvas) {
        if (!DiagnosticData.paused)
            canvas.drawRoundRect(0f, 0f, bounds.width().toFloat(), bounds.height().toFloat(), radius, radius, paint)
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
    @Deprecated("Deprecated in Android") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
