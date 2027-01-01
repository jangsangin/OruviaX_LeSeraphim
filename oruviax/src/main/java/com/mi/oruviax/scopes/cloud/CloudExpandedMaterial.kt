package com.mi.oruviax.scopes.cloud

import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import com.mi.oruviax.seraphim.compat.ModernReflect as Reflect
import com.mi.oruviax.scopes.SharedHost
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Changes native material inputs; ViewRootManager still owns blur, corners and animation. */
internal class CloudExpandedMaterial(
    private val host: SharedHost,
    private val enabled: () -> Boolean,
    private val logged: (String, String) -> Unit,
    private val report: (String, Throwable) -> Unit,
) {
    private val scope = CloudExpandedScope()
    private val backgrounds = WeakHashMap<View, WeakReference<Drawable>>()

    fun install(loader: ClassLoader) = runCatching {
        val cards = CloudPluginLayout.CARD_PACKAGE
        val root = Reflect.findClass("com.oplus.view.ViewRootManager", loader)
        val overlay = Reflect.findClassIfExists("$cards.CardGradientOverlayView", loader)
        val (layout, builder) = CloudPluginLayout.resolve(View::class.java, root, overlay) {
            Reflect.findClassIfExists(it, loader)
        }
        val separateOverlay = builder.parameterCount == 3
        val gradient = Reflect.findClass(layout.gradientClass(separateOverlay), loader)
        require(Drawable::class.java.isAssignableFrom(gradient))
        // The merged plugin constructs its gradient in a factory. Only the oldest layout
        // needs a constructor hook. Resolve every required member before hooking framework code.
        val gradientTarget = if (separateOverlay) gradient.getDeclaredMethod("draw", Canvas::class.java)
        else gradient.declaredConstructors.single {
            it.parameterCount == 4 && it.parameterTypes.take(3).all { type -> type == Int::class.javaPrimitiveType }
        }
        val blurModeField = Reflect.findClass(layout.blurOwner(separateOverlay), loader)
            .getDeclaredField("a").apply { isAccessible = true }
        val params = Reflect.findClass("com.oplus.graphics.OplusBlurParam", loader)
            .getDeclaredMethod("setMaterialParams", Int::class.javaPrimitiveType,
                FloatArray::class.java, FloatArray::class.java)
        host.around(params) { chain ->
            val style = scope.current
            val blend = chain.getArg(1) as? FloatArray
            val mix = chain.getArg(2) as? FloatArray
            if (!CloudExpandedRules.shouldReplaceParams(style != null, chain.getArg(0) as Int,
                    blend?.size, mix?.size)) return@around chain.proceed()
            val args = chain.args.toTypedArray()
            // The overlay does not change card_background_blend_color_old. Retain it on
            // legacy blur devices while replacing the shared mix color in both branches.
            if (style?.modernBlur == true) args[1] = CloudExpandedRules.rgba(
                CloudExpandedRules.BLEND_COLOR)
            args[2] = CloudExpandedRules.rgba(CloudExpandedRules.MIX_COLOR)
            val result = chain.proceed(args)
            logged("expanded:params:${style?.modernBlur}",
                "Expanded native material uses Pui color inputs; modernBlur=${style?.modernBlur}")
            result
        }
        host.api.deoptimize(params)

        if (separateOverlay) {
            host.around(gradientTarget) { chain ->
                var owner = (chain.thisObject as Drawable).callback
                while (owner is Drawable) owner = owner.callback
                if (owner is View && (overlay?.isInstance(owner) == true || isBackgroundHost(owner, layout)) && enabled()) {
                    logged("expanded:overlay", "Expanded card gradient omitted over notification material")
                    null
                } else chain.proceed()
            }
        } else host.around(gradientTarget) { chain ->
            if (scope.current == null) return@around chain.proceed()
            val args = chain.args.toTypedArray()
            repeat(3) { args[it] = CloudExpandedRules.GRADIENT_COLOR }
            chain.proceed(args)
        }

        host.around(builder) { chain ->
            val view = chain.getArg(0) as? View
            val use = enabled() && view != null && isBackgroundHost(view, layout)
            val style = if (use) runCatching {
                val blurMode = blurModeField.get(null)!!
                CloudExpandedScope.Style(Reflect.callMethod(blurMode, "getValue") == true)
            }.onFailure { report("Cannot select native expanded blur branch", it) }.getOrNull() else null
            // A nested, non-target initialization shadows the outer scope. Always restore
            // the scope in finally, including when the native builder throws.
            val result = scope.duringBuild(style) { chain.proceed() }
            if (view != null) {
                if (style == null) backgrounds.remove(view) else runCatching {
                    val background = view.background ?: return@runCatching
                    // Native no-blur drawables retain their shape, outline and smooth weight.
                    if (background is GradientDrawable) {
                        val owned = background.mutate() as GradientDrawable
                        owned.setColor(CloudExpandedRules.NO_BLUR_COLOR)
                        view.background = owned
                    }
                    backgrounds[view] = WeakReference(view.background!!)
                    logged("expanded:background:${view.javaClass.name}",
                        "Expanded background remains native: ${view.background?.javaClass?.simpleName}; capsule excluded")
                }.onFailure { report("Cannot retain expanded native background", it) }
            }
            result
        }
        host.api.deoptimize(builder)
        for ((className, methods) in listOf(
            "$cards.CardBackgroundView" to listOf("onAttachedToWindow", "onConfigurationChanged"),
            "$cards.InstantContainer" to listOf(layout.instantBind),
            layout.layoutListener to listOf("onLayoutChange"),
        )) runCatching {
            Reflect.findClass(className, loader).declaredMethods.filter { it.name in methods }
                .forEach { host.api.deoptimize(it) }
        }.onFailure { report("Expanded native caller unavailable: $className", it) }
        logged("expanded:installed", "Native expanded Pui material hooks installed via ${builder.declaringClass.name}.${builder.name}")
        layout
    }.onFailure { report("Expanded native material hook unavailable", it) }

    /** InstantContainer's template root can itself carry the native outer blur background. */
    fun retainBackground(view: View): Boolean {
        if (!enabled()) return false
        val native = backgrounds[view]?.get() ?: return false
        if (view.background !== native) view.background = native
        return true
    }

    private fun isBackgroundHost(view: View, layout: CloudPluginLayout): Boolean {
        if (CloudExpandedRules.isBackgroundHost(view.javaClass.name, false)) return true
        var parent = view.parent as? View
        while (parent != null) {
            if (parent.javaClass.name == "${CloudRules.PLUGIN_PACKAGE}.seedling.card.ui.view.InstantContainer") {
                // In the merged plugin g holds the outgoing view during a card switch.
                return runCatching {
                    val current = if (layout.merged) Reflect.callMethod(parent, "getInstantView")
                        else Reflect.getObjectField(parent, "g")
                    current === view
                }.getOrDefault(false)
            }
            parent = parent.parent as? View
        }
        return false
    }
}
