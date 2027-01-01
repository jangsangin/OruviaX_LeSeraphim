package com.mi.oruviax.scopes

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.seraphim.compat.ModernReflect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.WeakHashMap

private const val GOOGLE_ENTRY = "com.oplus.settings.feature.homepage.controller.GooglePreferenceController"
private const val UPDATE_CARD = "com.oplus.settings.widget.preference.AboutDeviceOtaUpdatePreference"

/** Entries and cards of the system Settings app. */
internal fun AppHost.settingsPages() {
    group("settings google entry", Option.SettingsGoogle) {
        guarded(exact(GOOGLE_ENTRY, "getAvailabilityStatus", INT), Option.SettingsGoogle) { 0 }
    }
    if (enabled(Option.SettingsUpdateCard) || prefs[TextOption.UpdatePicture].isNotEmpty()) updateCard()
}

// The picture needs no switch of its own, so this is not a group.
private val cards = WeakHashMap<AppHost, UpdateCard>()
private fun AppHost.updateCard() {
    if (this in cards) return
    bindFeature("settings update card", Option.SettingsUpdateCard) { cards[this] = UpdateCard(this).also { it.install() } }
}

private class UpdateCard(private val host: AppHost) {
    private val roots = WeakHashMap<ViewGroup, Unit>()
    private val main = Handler(Looper.getMainLooper())
    // A picture never changes under its name, and the card is bound again on every visit.
    private var decoded: Pair<String, Drawable.ConstantState>? = null

    fun install() {
        val binds = host.require(UPDATE_CARD).methodsNamed("onBindViewHolder")
        check(binds.isNotEmpty())
        for (method in binds) host.around(method) { call ->
            val root = runCatching { ModernReflect.getObjectField(call.getArg(0), "itemView") as? ViewGroup }.getOrNull()
            // The system must find its own views as it left them.
            root?.let(::clear)
            call.proceed().also { root?.let(::decorate) }
        }
        host.onConfigChange { old, now ->
            if (old[TextOption.UpdatePicture] != now[TextOption.UpdatePicture] ||
                old[Option.SettingsUpdateCard] != now[Option.SettingsUpdateCard])
                main.post { roots.keys.filter { it.isAttachedToWindow }.forEach(::decorate) }
        }
        host.note("settings update card")
    }

    private fun card(root: ViewGroup) = (0 until root.childCount).map(root::getChildAt)
        .filterIsInstance<ViewGroup>().firstOrNull { it.javaClass.name.contains("COUICardView") }

    private fun clear(root: ViewGroup) {
        val card = card(root) ?: return
        (0 until card.childCount).map(card::getChildAt).filterIsInstance<Layer>().forEach {
            it.restore()
            card.removeView(it)
        }
    }

    private fun decorate(root: ViewGroup) {
        roots[root] = Unit
        host.bind("update card picture") {
            clear(root)
            val picture = CardPicture.parse(host.prefs[TextOption.UpdatePicture])
            val hide = host.enabled(Option.SettingsUpdateCard)
            if (picture == null && !hide) return@bind
            val card = card(root) ?: return@bind host.note("update card not found in ${root.javaClass.name}")
            val layer = Layer(root.context, picture)
            if (picture != null) layer.clip(card)
            if (hide) (0 until root.childCount).map(root::getChildAt).filter { it !== card }.forEach(layer::hide)
            card.addView(layer, ViewGroup.LayoutParams(-1, -1))
        }
    }

    private inner class Layer(context: Context, private val picture: CardPicture?) : CardPictureView(context) {
        private val hidden = mutableListOf<Triple<View, Float, Int>>()
        private var clipped: ViewGroup? = null
        private var job: Job? = null

        fun hide(view: View) {
            hidden += Triple(view, view.alpha, view.importantForAccessibility)
            view.alpha = 0f
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }

        fun clip(card: ViewGroup) {
            if (card.clipToOutline) return
            clipped = card
            card.clipToOutline = true
        }

        fun restore() {
            job?.cancel()
            animate().cancel()
            setImageDrawable(null)
            clipped?.clipToOutline = false
            clipped = null
            for ((view, alpha, accessibility) in hidden) {
                view.alpha = alpha
                view.importantForAccessibility = accessibility
            }
            hidden.clear()
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            val wanted = picture ?: return
            if (drawable != null || job?.isActive == true) return
            crop = wanted.crop
            decoded?.takeIf { it.first == wanted.id }?.let { return setImageDrawable(it.second.newDrawable()) }
            val started = SystemClock.uptimeMillis()
            job = CoroutineScope(Dispatchers.Main.immediate).launch {
                try {
                    val image = withContext(Dispatchers.IO) {
                        CardPicture.decode(ImageDecoder.createSource(context.contentResolver, CardPicture.uri(wanted.id)), 1440)
                    }
                    // An animated picture has no state to share.
                    image.constantState?.let { decoded = wanted.id to it }
                    host.note("update card picture decoded in ${SystemClock.uptimeMillis() - started} ms")
                    if (!isAttachedToWindow) return@launch
                    alpha = 0f
                    setImageDrawable(image)
                    animate().alpha(1f).setDuration(150L).start()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (failure: Exception) {
                    host.note("update card picture could not be loaded", failure)
                }
            }
        }

        override fun onDetachedFromWindow() {
            job?.cancel()
            job = null
            super.onDetachedFromWindow()
        }
    }
}
