package com.mi.oruviax.launcher.recents

import android.content.res.Configuration
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.PathShape
import android.view.View
import android.widget.TextView
import com.mi.oruviax.launcher.tryDeoptimize
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.WeakHashMap
import kotlin.math.roundToInt

private const val LAUNCHER = "com.android.launcher"
private val clickType = View.OnClickListener::class.java
private val floatType = Float::class.javaPrimitiveType!!

private class ClassicButton(button: TextView) {
    private val width = button.layoutParams.width
    private val height = button.layoutParams.height
    private val minWidth = button.minimumWidth
    private val minHeight = button.minimumHeight
    private val description = button.contentDescription
    private var label = button.text
    private val size: Int
    private val icon: Drawable

    init {
        val res = button.resources
        val id = sequenceOf("oplus_recent_clear_all_btn_width", "clean_memory_button_height")
            .map { res.getIdentifier(it, "dimen", LAUNCHER) }.first { it != 0 }
        size = res.getDimensionPixelSize(id)
        require(size > 0)
        val drawable = res.getIdentifier("oplus_recent_clear_all", "drawable", LAUNCHER)
        icon = drawable.takeIf { it != 0 }?.let { button.context.getDrawable(it)?.mutate() }
            ?: cross(button)
        val w = icon.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(size) ?: size
        val h = icon.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(size) ?: size
        val x = (size - w) / 2
        val y = (size - h) / 2
        icon.setBounds(x, y, x + w, y + h)
    }

    fun bind(button: TextView) {
        if (button.text.isNotEmpty()) {
            label = button.text
            if (button.contentDescription.isNullOrEmpty()) button.contentDescription = label
            button.text = ""
        }
        if (button.minimumWidth != size) button.minimumWidth = size
        if (button.minimumHeight != size) button.minimumHeight = size
        if (button.layoutParams.width != size || button.layoutParams.height != size) {
            button.layoutParams = button.layoutParams.apply { width = size; height = size }
        }
    }

    fun attach(button: TextView) {
        // PressFeedbackButton suppresses the source drawable during entry. Its own
        // overlay follows the exact view transform without changing that animation flag.
        button.overlay.add(icon)
        bind(button)
    }

    fun restore(button: TextView) {
        button.overlay.remove(icon)
        button.minimumWidth = minWidth
        button.minimumHeight = minHeight
        button.layoutParams = button.layoutParams.apply { width = this@ClassicButton.width; height = this@ClassicButton.height }
        if (button.text.isEmpty()) button.text = label
        if (button.contentDescription == label) button.contentDescription = description
    }

    // Newer launchers no longer ship the old cross drawable.
    private fun cross(button: TextView): Drawable {
        val stroke = Path().apply { addRoundRect(7.5f, 0f, 9.5f, 17f, .33f, .33f, Path.Direction.CW) }
        val path = Path().apply {
            addPath(stroke, Matrix().apply { setRotate(45f, 8.5f, 8.5f) })
            addPath(stroke, Matrix().apply { setRotate(-45f, 8.5f, 8.5f) })
        }
        val side = (16 * button.resources.displayMetrics.density).roundToInt()
        return ShapeDrawable(PathShape(path, 17f, 17f)).apply {
            intrinsicWidth = side
            intrinsicHeight = side
            paint.isAntiAlias = true
            paint.color = button.currentTextColor
        }
    }
}

private class HiddenButton(button: TextView) {
    var visibility = button.visibility
    var clickable = button.isClickable
    var longClickable = button.isLongClickable
}

private class ClearPanel(
    private val getButton: Method,
    private val forceVisibility: Method?,
    private val initial: RecentSettings,
    private val settings: () -> RecentSettings,
) {
    private val hidden = WeakHashMap<TextView, HiddenButton>()
    private val classic = WeakHashMap<TextView, ClassicButton>()
    private var changing = false

    fun suppressVisibility(target: Any?, visibility: Int): Boolean {
        if (changing || target !is TextView || !settings().hideClear) return false
        val state = hidden[target] ?: return false
        state.visibility = visibility
        return visibility == View.VISIBLE
    }

    fun sync(panel: Any?, event: String) {
        if (changing) return
        val button = getButton.invoke(panel) as? TextView ?: return
        if (button.layoutParams == null) return
        val controls = settings()
        val hide = initial.hideClear && controls.hideClear
        val old = initial.oldClear && controls.oldClear && !controls.hideClear
        changing = true
        try {
            if (!old || event == "onConfigurationChanged") classic.remove(button)?.restore(button)
            val state = hidden[button]
            if (state != null) {
                if (event == "setViewClickable" || event == "setOnClearClickListener") {
                    state.clickable = button.isClickable
                    if (event == "setViewClickable") state.longClickable = button.isLongClickable
                }
                if (event == "setAlpha") {
                    state.visibility = if ((panel as View).alpha > 0f) View.VISIBLE else View.INVISIBLE
                }
            }
            if (hide) {
                if (state == null) hidden[button] = HiddenButton(button)
                if (button.visibility == View.VISIBLE) forceVisibility!!.invoke(button, View.INVISIBLE)
                button.isClickable = false
                button.isLongClickable = false
            } else if (state != null) {
                forceVisibility!!.invoke(button, state.visibility)
                button.isClickable = state.clickable
                button.isLongClickable = state.longClickable
                hidden.remove(button)
            }
            if (old) {
                val active = classic[button]
                if (active == null) {
                    val style = ClassicButton(button)
                    classic[button] = style
                    style.attach(button)
                } else active.bind(button)
            }
        } catch (error: Throwable) {
            classic.remove(button)?.restore(button)
            hidden.remove(button)?.let {
                button.isClickable = it.clickable
                button.isLongClickable = it.longClickable
                forceVisibility?.invoke(button, it.visibility)
            }
            throw error
        } finally {
            changing = false
        }
    }
}

internal fun RecentPanelHooks.installClearButton(
    panel: Class<*>,
    initial: RecentSettings,
    settings: () -> RecentSettings,
) {
    val getButton = panel.getDeclaredMethod("getClearPressButton")
    require(View::class.java.isAssignableFrom(getButton.returnType))
    val button = panel.classLoader!!.loadClass("$LAUNCHER.views.PressFeedbackButton").asSubclass(TextView::class.java)
    val force = if (initial.hideClear) button.getDeclaredMethod("setVisibilityByForce", Int::class.javaPrimitiveType) else null
    val controls = ClearPanel(getButton, force, initial, settings)
    val instanceClick = panel.declaredMethods.singleOrNull {
        !Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE &&
            it.parameterTypes.contentEquals(arrayOf(clickType, View::class.java))
    }
    val events = mutableListOf(
        panel.getDeclaredMethod("onFinishInflate"),
        panel.getDeclaredMethod("onConfigurationChanged", Configuration::class.java),
        panel.getDeclaredMethod("setAlpha", floatType),
        panel.getDeclaredMethod("setOnClearClickListener", clickType),
    )
    if (initial.oldClear) {
        val resize = if (instanceClick != null) "v" else "y"
        panel.declaredMethods.singleOrNull {
            it.name == resize && it.returnType == Void.TYPE && it.parameterCount == 0
        }?.let(events::add)
    }
    if (force != null) {
        // Do not zero the panel's alpha argument. It also enables the adjacent storage action.
        events += panel.getDeclaredMethod("setViewClickable", floatType)
        listOf(force, button.getDeclaredMethod("setVisibility", Int::class.javaPrimitiveType)).forEach { method ->
            hook(method) { chain ->
                if (controls.suppressVisibility(chain.thisObject, chain.getArg(0) as Int)) {
                    chain.proceed(arrayOf(View.INVISIBLE))
                } else chain.proceed()
            }
        }
        // Legacy m() invokes performClick even for a disabled button. In 17.6.3 m()
        // serves a different purpose; only the dedicated click bridge should be blocked.
        val clicks = if (instanceClick != null) listOf(instanceClick) else listOf(
            panel.getDeclaredMethod("b", panel, clickType, View::class.java).also { require(Modifier.isStatic(it.modifiers)) },
            panel.getDeclaredMethod("m"),
        )
        clicks.forEach { method ->
            require(method.returnType == Void.TYPE)
            hook(method) { chain -> if (settings().hideClear) null else chain.proceed() }
        }
        val click = sequenceOf("qc7", "xd7", "md7").firstNotNullOfOrNull { name ->
            runCatching {
                val bridge = panel.classLoader!!.loadClass(name).asSubclass(clickType)
                if (bridge.declaredFields.any { it.type == panel }) bridge.getDeclaredMethod("onClick", View::class.java)
                else null
            }.getOrNull()
        }
        if (click != null) api.tryDeoptimize(click)
    }
    events.forEach { method ->
        after(method) { chain, _ -> controls.sync(chain.thisObject, method.name) }
    }
}
