package com.mi.oruviax.scopes.cloud

import android.os.Bundle
import android.view.View
import com.mi.oruviax.seraphim.compat.ModernReflect as Reflect
import com.mi.oruviax.scopes.SharedHost
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Uses the plugin's content-background controls, including embedded Seedling renderers. */
internal class CloudTemplates(
    private val host: SharedHost,
    private val loader: ClassLoader,
    private val layout: CloudPluginLayout,
    private val material: CloudNotificationMaterial,
    private val enabled: () -> Boolean,
    private val logged: (String, String) -> Unit,
    private val report: (String, Throwable) -> Unit,
) {
    private companion object {
        const val CONTENT = "disableContentBgColor"
        const val BACKGROUND = "disableBgColor"
    }

    private class State(val original: Bundle) {
        var applied = false
        var view: WeakReference<View>? = null
    }

    private val states = WeakHashMap<Any, State>()

    /** The wrapper keeps its flags even if the plugin never asks for another view. */
    fun restore() {
        states.entries.toList().forEach { (wrapper, state) ->
            if (state.applied) runCatching { writeConfig(wrapper, Bundle(state.original)) }
                .onFailure { report("Cannot restore native template background", it) }
        }
        states.clear()
    }

    private fun writeConfig(wrapper: Any, config: Bundle) {
        Reflect.callMethod(wrapper, layout.configMethod, config)
        if (wrapper.javaClass.name == layout.seedling) {
            Reflect.callMethod(wrapper, layout.backgroundFlag, config.getInt(CONTENT))
        } else {
            // Classic stores the Bundle but does not propagate disableBgColor to UIConfig.
            // Use the notification wrapper's native UIConfig transform for both templates.
            val type = Reflect.findClass(layout.transformClass, loader)
            val disabled = config.getBoolean(BACKGROUND)
            val transform = if (layout.merged) {
                Reflect.newInstance(type, 11.toByte()).also { Reflect.setObjectField(it, "d", disabled) }
            } else Reflect.newInstance(type, 10, disabled)
            Reflect.callMethod(Reflect.getObjectField(wrapper, "c"), if (layout.merged) "s" else "p", transform)
        }
    }

    fun install() {
        // Seedling configuration setters obtain their view through f() again. Never reenter configuration updates.
        val dispatching = ThreadLocal<Boolean>()
        fun expanded(wrapper: Any): Boolean = CloudRules.isExpandedTemplate(
            (Reflect.callMethod(wrapper, "d") as? Enum<*>)?.name,
        )
        fun state(wrapper: Any): State = states.getOrPut(wrapper) {
            val native = runCatching { Reflect.getObjectField(wrapper, "f") as? Bundle }.getOrNull()
            val ui = if (wrapper.javaClass.name == layout.seedling) null else runCatching {
                Reflect.callMethod(Reflect.getObjectField(Reflect.getObjectField(wrapper, "c")!!, "e"), "getValue")
            }.getOrNull()
            State(Bundle().apply {
                putInt(CONTENT, native?.getInt(CONTENT, 0) ?: 0)
                putBoolean(BACKGROUND, ui?.let { Reflect.getObjectField(it, layout.backgroundField) as? Boolean }
                    ?: native?.getBoolean(BACKGROUND, false) ?: false)
            })
        }
        fun unified(original: Bundle): Bundle = Bundle(original).apply {
            putInt(CONTENT, 1)
            putBoolean(BACKGROUND, true)
            // Keep native light flags intact: they also control the card's edge stroke.
        }
        fun remember(original: Bundle, incoming: Bundle) {
            if (incoming.containsKey(CONTENT)) original.putInt(CONTENT, incoming.getInt(CONTENT))
            if (incoming.containsKey(BACKGROUND)) original.putBoolean(BACKGROUND, incoming.getBoolean(BACKGROUND))
        }

        fun apply(wrapper: Any, view: View, cardContainer: Boolean = false) {
            if (dispatching.get() == true || (!cardContainer && !expanded(wrapper))) return
            val current = state(wrapper)
            val use = enabled() && material.available(view)
            if (current.applied == use && (!use || current.view?.get() === view)) return
            dispatching.set(true)
            try {
                val config = if (use) unified(current.original) else Bundle(current.original)
                writeConfig(wrapper, config)
                current.applied = use
                current.view = WeakReference(view)
                if (use) logged("content:${wrapper.javaClass.name}",
                    "Content-background override applied to ${wrapper.javaClass.simpleName}; native edge/light flags preserved")
            } finally {
                dispatching.remove()
            }
        }

        // The container path also covers built-in templates whose wrapper f() has been
        // inlined. Unlike enum size alone, these hosts definitively identify expanded cards.
        val cards = CloudPluginLayout.CARD_PACKAGE
        for (instant in listOf(false, true)) runCatching {
            val hostName = if (instant) "$cards.InstantContainer" else "$cards.CardView"
            val card = Reflect.findClass(hostName, loader)
            val method = when {
                !layout.merged -> card.declaredMethods.single { it.name == (if (instant) layout.instantBind else "h") }
                instant -> card.getDeclaredMethod(layout.instantBind)
                else -> card.getDeclaredMethod("f", Reflect.findClass(CloudPluginLayout.CARD_ITEM, loader))
            }
            val viewField = if (instant) "d" else "c"
            val repoField = if (instant) "e" else "d"
            host.around(method) { chain ->
                val result = chain.proceed()
                runCatching {
                    val container = requireNotNull(chain.thisObject)
                    val item = when {
                        !layout.merged -> Reflect.getObjectField(container, if (instant) "n" else "h")
                        instant -> Reflect.callMethod(container, "getUiState")
                        else -> chain.getArg(0)
                    } ?: return@runCatching
                    val view = Reflect.getObjectField(item, viewField) as? View ?: return@runCatching
                    val repo = Reflect.getObjectField(item, repoField) ?: return@runCatching
                    val interactor = Reflect.getObjectField(repo, "a") ?: return@runCatching
                    val wrapper = Reflect.callMethod(interactor, if (layout.merged) "D" else "F", view)
                        ?: return@runCatching
                    if (wrapper.javaClass.name !in layout.wrappers) return@runCatching
                    apply(wrapper, view, cardContainer = true)
                }.onFailure { report("Cannot configure expanded content host: $hostName", it) }
                result
            }
            host.api.deoptimize(method)
        }.onFailure { report("Expanded content host unavailable (instant=$instant)", it) }

        for (name in layout.wrappers) runCatching {
            val target = Reflect.findClass(name, loader)
            val seedling = name == layout.seedling
            val getView = target.getDeclaredMethod("f", Boolean::class.javaPrimitiveType)
            host.around(getView) { chain ->
                val result = chain.proceed()
                val view = result as? View ?: return@around result
                val wrapper = chain.thisObject ?: return@around result
                if (dispatching.get() == true) return@around result
                runCatching {
                    apply(wrapper, view)
                }.onFailure { report("Cannot update native template background: $name", it) }
                result
            }
            val update = target.getDeclaredMethod(layout.configMethod, Bundle::class.java)
            host.around(update) { chain ->
                val wrapper = chain.thisObject ?: return@around chain.proceed()
                if (dispatching.get() == true) return@around chain.proceed()
                val args = runCatching {
                    if (!expanded(wrapper)) return@runCatching null
                    val incoming = chain.getArg(0) as Bundle
                    remember(state(wrapper).original, incoming)
                    if (!enabled() || !material.ready()) return@runCatching null
                    state(wrapper).applied = true
                    chain.args.toTypedArray().also { it[0] = unified(incoming) }
                }.onFailure { report("Cannot preserve template background config: $name", it) }.getOrNull()
                if (args == null) chain.proceed() else chain.proceed(args)
            }
            target.declaredMethods.firstOrNull {
                it.name == layout.backgroundFlag && it.parameterTypes.contentEquals(arrayOf(Int::class.javaPrimitiveType))
            }?.let { method ->
                host.around(method) { chain ->
                    val wrapper = chain.thisObject ?: return@around chain.proceed()
                    if (dispatching.get() == true) return@around chain.proceed()
                    val args = runCatching {
                        if (!expanded(wrapper)) return@runCatching null
                        val original = state(wrapper).original
                        val incoming = chain.getArg(0) as Int
                        original.putInt(CONTENT, incoming)
                        if (!seedling) original.putBoolean(BACKGROUND, incoming != 0)
                        if (!enabled() || !material.ready()) return@runCatching null
                        state(wrapper).applied = true
                        chain.args.toTypedArray().also { it[0] = 1 }
                    }.onFailure { report("Cannot preserve template background flag: $name:${layout.backgroundFlag}", it) }.getOrNull()
                    if (args == null) chain.proceed() else chain.proceed(args)
                }
            }
            // The obfuscated wrappers inline these helpers in rendering/configuration callers.
            val callers = setOf("f", layout.configMethod, if (layout.merged) "I" else "J", layout.backgroundFlag)
            target.declaredMethods.filter { it.name in callers }.forEach {
                runCatching { host.api.deoptimize(it) }
            }
        }.onFailure { report("Native content-background hook unavailable: $name", it) }
    }
}
