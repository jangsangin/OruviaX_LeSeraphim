package com.mi.oruviax.scopes.cloud

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.View
import com.mi.oruviax.seraphim.compat.ModernReflect as Reflect
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.SharedHost
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

internal fun animationPolicy(loader: ClassLoader): java.lang.reflect.Method {
    val scrim = Reflect.findClass("com.oplusos.systemui.common.util.ScrimUtil", loader)
    return try {
        scrim.getDeclaredMethod("isBPAnimLevel", Boolean::class.javaPrimitiveType)
    } catch (_: NoSuchMethodException) {
        scrim.getDeclaredMethod("isBPAnimLevel")
    }.apply { isAccessible = true }
}

/** Gives Fluid Cloud cards the notification material while native layout, controls and transitions stay. */
internal class CloudMaterial(private val host: SharedHost) {
    private val installed = ConcurrentHashMap.newKeySet<ClassLoader>()
    private val diagnosed = ConcurrentHashMap.newKeySet<String>()
    private val applied = ConcurrentHashMap.newKeySet<String>()
    private val material = CloudNotificationMaterial(host, ::diagnose)
    private val expandedMaterial = CloudExpandedMaterial(host, ::enabled, ::logged, ::diagnose)
    private val flashlight = CloudFlashlight(material::flashlightMix)
    private val templates = CopyOnWriteArrayList<CloudTemplates>()

    fun install() {
        val loader = host.loader
        watchPluginFactory(loader)
        installNormalNotificationAod(loader)
        installPanelMaterial(loader)
        installFlashlightMaterial(loader)
    }

    /** The option was switched off: hand every view its own background again. */
    fun release() {
        for (part in listOf({ flashlight.releaseAll() }, { templates.forEach { it.restore() } }, { material.releaseAll() }))
            runCatching(part).onFailure { diagnose("Cannot restore a native background", it) }
    }

    private fun watchPluginFactory(loader: ClassLoader) {
        runCatching {
            val factory = Reflect.findClass("com.android.systemui.shared.plugins.PluginInstance\$PluginFactory", loader)
            for (name in listOf("createClassLoader", "createPluginContext")) host.after(factory.getDeclaredMethod(name)) { chain, result ->
                val info = Reflect.getObjectField(requireNotNull(chain.thisObject), "pluginAppInfo") as? ApplicationInfo
                if (info?.packageName == CloudRules.PLUGIN_PACKAGE)
                    ((result as? ClassLoader) ?: (result as? Context)?.classLoader)?.let(::installPlugin)
            }
        }.onFailure { diagnose("Cannot observe the plugin", it) }
    }

    private fun installNormalNotificationAod(loader: ClassLoader) = runCatching {
        val scope = CloudAodColorScope()
        val color = Reflect.findClass("com.oplus.systemui.notification.aod.notification.NormalBgAodColor", loader)
        val wrapper = Reflect.findClass("com.oplus.systemui.notification.aod.notification.NormalBgAodWrapper", loader)
        val background = Reflect.findClass("com.oplus.systemui.notification.aod.notification.NotificationAodBackgroundChanger", loader)
        val row = Reflect.findClass("com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", loader)
        val update = wrapper.getDeclaredMethod("updateColor", color, Float::class.javaPrimitiveType)
        val getColor = color.getDeclaredMethod("getColor", Float::class.javaPrimitiveType)
        val getStart = color.getDeclaredMethod("getStart")
        val constants = Reflect.findClass("com.oplus.systemui.notification.aod.notification.AodBgConstants", loader)
        val empty = constants.getDeclaredMethod("getEMPTY").invoke(constants.getField("INSTANCE").get(null))
        val changeBackground = background.getDeclaredMethod("changeAodViewColor", row, Float::class.javaPrimitiveType)
        host.around(getColor) { chain ->
            // Returning the captured recipe also retains shader parameters without running
            // the native dark-color interpolation. CustomRowBgAodWrapper is outside this scope.
            if (scope.preservesColor(chain.thisObject)) getStart.invoke(chain.thisObject) else chain.proceed()
        }
        host.around(changeBackground) { chain ->
            if (!scope.preservesBackground()) return@around chain.proceed()
            // Native zero-progress cleanup clears normal, overlay and animated group masks.
            // This method handles backgrounds only; text/effect progress remains unchanged.
            val args = chain.args.toTypedArray()
            args[1] = 0f
            chain.proceed(args)
        }
        host.around(update) { chain ->
            // Keep the real fraction for setAodState, dirty tracking and native stack caches.
            // EMPTY is used when no supported native renderer exists; retain its AOD fallback.
            val nativeColor = chain.getArg(0)
            val activeColor = if (enabled() && getStart.invoke(nativeColor) !== empty) nativeColor else null
            scope.duringUpdate(activeColor) { chain.proceed() }
        }
        host.api.deoptimize(getColor)
        host.api.deoptimize(changeBackground)
        wrapper.declaredMethods.filter { it.name == "updateColor" }.forEach {
            host.api.deoptimize(it)
        }
        val changer = Reflect.findClass("com.oplus.systemui.notification.aod.notification.NotificationDetailColorChanger", loader)
        changer.declaredMethods.filter { it.name in listOf("changeAodColor", "changeAodViewColor") }.forEach {
            host.api.deoptimize(it)
        }
        logged("normal:aod", "Ordinary notification AOD preserves awake background colors with native content/effect fading")
    }.onFailure { diagnose("Ordinary notification AOD material hook unavailable", it) }

    private fun installPanelMaterial(loader: ClassLoader) {
        runCatching {
            val changer = Reflect.findClass("com.oplus.systemui.notification.aod.notification.NotificationDetailColorChanger", loader)
            val row = Reflect.findClass("com.oplus.systemui.statusbar.notification.customcard.OplusCustomRow", loader)
            val method = changer.getDeclaredMethod("changeAodCustomRowColor", row, Float::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            host.around(method) { chain ->
                val result = chain.proceed()
                runCatching {
                    val view = chain.getArg(0) as? View ?: return@runCatching
                    // Removal/idle callbacks may pass zero while the global AOD is still active.
                    val fraction = (chain.getArg(1) as? Number)?.toFloat()
                    if (material.updatePanelAod(view, fraction)) logged("panel:aod", "Fluid Cloud AOD preserves unified background colors with native content/effect fading")
                }
                    .onFailure { diagnose("Cannot synchronize Fluid Cloud AOD material", it) }
                result
            }
            changer.declaredMethods.filter { it.name == "changeAodCustomRowColor" }.forEach {
                host.api.deoptimize(it)
            }
            val transition = Reflect.findClass("com.oplus.systemui.notification.aod.notification.NotificationAodTransition", loader)
            transition.declaredMethods.filter { it.name in listOf("applyProgressToChildView", "onProgressChanged", "notifyDataChanged") }
                .forEach { host.api.deoptimize(it) }
        }.onFailure { diagnose("Fluid Cloud AOD transition hook unavailable", it) }
        // Expanded cards do not participate in ViewBlurManager's native row refresh list.
        // Propagate resource/motion changes and animated BP tint changes without rebuilding
        // the proxy or recalculating geometry on every frame.
        for ((className, methodName, geometry) in listOf(
            Triple("com.oplus.systemui.notification.blur.ViewBlurManager", "updateResource", true),
            Triple("com.oplus.systemui.notification.blur.ViewBlurManager", "updateRowsBlur", true),
            Triple("com.oplus.systemui.notification.color.MaterialColorManager", "setCurrentMaterialColor", false),
        )) runCatching {
            val target = Reflect.findClass(className, loader)
            target.declaredMethods.filter { it.name == methodName }.forEach { method ->
                host.around(method) { chain ->
                    val result = chain.proceed()
                    if (enabled()) {
                        if (geometry) material.invalidateStyle() else material.invalidateColors()
                    }
                    result
                }
                host.api.deoptimize(method)
            }
        }.onFailure { diagnose("Notification style refresh unavailable: $methodName", it) }
        // CUSTOM is the native notification row type used by Seedling/Fluid Cloud templates.
        for ((className, names) in listOf(
            "com.oplus.systemui.notification.blur.ViewBlurManager" to listOf("getMixConfig"),
            "com.oplus.systemui.notification.blur.NotificationPlatFormBlurParamsManager" to
                listOf("getGradientStrokeLineParams", "getInnerShadowParams"),
        )) runCatching {
            val target = Reflect.findClass(className, loader)
            val notification = Reflect.findClass("com.oplus.systemui.notification.blur.ViewBlurManager\$CardType", loader)
            for (name in names) {
                val method = target.declaredMethods.single { it.name == name && it.parameterCount == 2 }
                host.around(method) { chain ->
                    if (name == "getMixConfig") chain.thisObject?.let(material::observeManager)
                    val type = chain.getArg(0) as? Enum<*>
                    if (!CloudRules.shouldUseNotificationMaterial(enabled(), type?.name)) return@around chain.proceed()
                    val args = chain.args.toTypedArray()
                    args[0] = notification.getField(CloudRules.NOTIFICATION_CARD).get(null)
                    logged("panel", "Panel Fluid Cloud cards use ordinary notification material")
                    chain.proceed(args)
                }
            }
            // These small helpers can be inlined into native proxy creation/update.
            target.declaredMethods.filter { it.name in listOf("requireBlurProxyForView", "updatePlatformBlurParams") }
                .forEach { runCatching { host.api.deoptimize(it) } }
        }.onFailure { diagnose("Panel notification material hook unavailable: $className", it) }

        runCatching {
            val handler = Reflect.findClass("com.oplus.systemui.notification.row.NotificationBackgroundCustomRowHandler", loader)
            for (method in handler.declaredMethods.filter { it.name in setOf("getContentBgColor", "getGradientBgColors") }) {
                host.around(method) { chain ->
                    if (enabled() && material.ready()) null else chain.proceed()
                }
            }
            // Already bound rows may retain a parsed gradient across a module reload.
            handler.declaredMethods.singleOrNull { it.name == "applyGradientColorsWithFade" }?.let { fade ->
                host.around(fade) { chain ->
                    if (enabled() && material.ready()) null else chain.proceed()
                }
            }
            handler.declaredMethods.filter { it.name in listOf("parseData", "updateDrawableMetaColor", "needDrawBgColorByMetaBall") }
                .forEach { runCatching { host.api.deoptimize(it) } }
        }.onFailure { diagnose("Panel template tint hook unavailable", it) }

        runCatching {
            val manager = Reflect.findClass("com.oplus.systemui.notification.blur.ViewBlurManager", loader)
            val method = manager.getDeclaredMethod("customCardPlatformMixConfig")
            host.around(method) { chain ->
                // OplusCustomRow bypasses getMixConfig during every immersive update. Returning
                // the ordinary shader also prevents its legacy BlurMixMulti color interpolation
                // from writing the dark custom recipe back into the native proxy.
                val replacement = if (enabled()) runCatching {
                    material.panelMix(requireNotNull(chain.thisObject))
                }.onFailure { diagnose("Cannot replace immersive custom mix", it) }.getOrNull() else null
                replacement ?: chain.proceed()
            }
            val row = Reflect.findClass("com.oplus.systemui.statusbar.notification.customcard.OplusCustomRow", loader)
            val progress = row.getDeclaredMethod("setImmersiveProgress", Float::class.javaPrimitiveType)
            host.around(progress) { chain ->
                val result = chain.proceed()
                if (enabled()) runCatching {
                    val view = Reflect.getObjectField(requireNotNull(chain.thisObject), "mBackgroundNormal") as? View
                        ?: return@runCatching
                    if (!material.available(view)) return@runCatching
                    val extension = Reflect.callMethod(view, "getExt") ?: return@runCatching
                    val proxy = Reflect.callMethod(extension, "getViewBlurProxy") ?: return@runCatching
                    if (!material.isPanelMaterialActive(proxy)) return@runCatching
                    // Only remove the redundant solid immersive mask when a real notification
                    // renderer is active. Native fallback and parent/gesture alpha stay untouched.
                    val config = Reflect.callMethod(proxy, "getBlurConfig")
                    val ordinary = material.panelMix()
                    if (config != null && ordinary != null && Reflect.callMethod(config, "getPlatformMixConfig") != ordinary) {
                        Reflect.callMethod(config, "setPlatformMixConfig", ordinary)
                        Reflect.callMethod(proxy, "applyBlurConfig")
                    }
                    Reflect.callMethod(extension, "setTempDrawable", null)
                    (Reflect.callMethod(view, "getCustomBackground") as? Drawable)?.alpha = 255
                    logged("immersive", "Panel immersive updates preserve notification shader; extra dark mask removed")
                }.onFailure { diagnose("Cannot clear immersive custom mask", it) }
                result
            }
            host.api.deoptimize(progress)
        }.onFailure { diagnose("Immersive card material hook unavailable", it) }

        runCatching {
            val config = Reflect.findClass("com.oplusos.systemui.common.blurability.BlurConfig", loader)
            val custom = Reflect.findClass("com.oplus.systemui.notification.blur.ViewBlurManager\$CardType", loader)
                .getField(CloudRules.CUSTOM_CARD).get(null) as Enum<*>
            val setter = config.declaredMethods.single { it.name == "setPlatformMixConfig" && it.parameterCount == 1 }
            host.around(setter) { chain ->
                val replacement = if (enabled()) runCatching {
                    if (Reflect.callMethod(chain.thisObject, "getCardType") != custom.ordinal) null else material.panelMix()
                }.onFailure { diagnose("Cannot preserve ordinary notification mix", it) }.getOrNull() else null
                if (replacement == null) chain.proceed() else {
                    val args = chain.args.toTypedArray()
                    args[0] = replacement
                    chain.proceed(args)
                }
            }
            Reflect.findClass("com.oplus.systemui.notification.blur.ViewBlurManager", loader).declaredMethods
                .filter { it.name == "updatePlatformBlurParams" }
                .forEach { host.api.deoptimize(it) }
        }.onFailure { diagnose("Notification mix write protection unavailable", it) }

        runCatching {
            val gate = CloudPanelGate()
            val aodScope = CloudAodDrawScope()
            val extension = Reflect.findClass("com.oplus.systemui.statusbar.notification.row.NotificationBackgroundViewExtImp", loader)
            val row = Reflect.findClass("com.oplus.systemui.statusbar.notification.customcard.OplusCustomRow", loader)
            val draw = extension.getDeclaredMethod("draw", Canvas::class.java, Drawable::class.java)
            val policy = animationPolicy(loader)
            val aodMask = extension.getDeclaredMethod("getPanoramicAodDrawable")
            host.around(aodMask) { chain ->
                if (aodScope.hidesMask(chain.thisObject)) null else chain.proceed()
            }
            host.around(policy) { chain ->
                // Only the first dispatch check in this exact native draw chooses the CUSTOM
                // solid/MetaBall shortcut. Later animation, stacking and AOD checks remain native.
                if (gate.consumeCustomBackgroundBypass()) false else chain.proceed()
            }
            host.around(draw) { chain ->
                var extension: Any? = null
                var proxy: Any? = null
                val use = if (enabled()) runCatching {
                    val receiver = requireNotNull(chain.thisObject)
                    val view = Reflect.callMethod(receiver, "getBgView") as? View ?: return@runCatching false
                    if (!row.isInstance(view.parent) || !material.available(view)) return@runCatching false
                    val nativeProxy = Reflect.callMethod(receiver, "getViewBlurProxy") ?: return@runCatching false
                    if (!material.isPanelMaterialActive(nativeProxy)) return@runCatching false
                    material.preparePanel(view, nativeProxy)
                    extension = receiver
                    proxy = nativeProxy
                    true
                }.onFailure { diagnose("Cannot select panel notification draw path", it) }.getOrDefault(false) else false
                if (use) logged("draw", "Fluid Cloud panel background uses the ordinary notification draw path")
                val result = aodScope.duringDraw(if (use && material.hasPanelAodMaterial(requireNotNull(extension))) extension else null) {
                    gate.duringDraw(use) { chain.proceed() }
                }
                if (use) runCatching {
                    material.drawPanelColor(chain.getArg(0) as Canvas, requireNotNull(extension), requireNotNull(proxy))
                }.onFailure { diagnose("Cannot draw native notification material color", it) }
                result
            }
            host.api.deoptimize(draw)
            host.api.deoptimize(aodMask)
        }.onFailure { diagnose("Panel background dispatch hook unavailable", it) }
    }

    private fun installFlashlightMaterial(loader: ClassLoader) = runCatching {
        val target = Reflect.findClass("com.oplus.systemui.qs.detail.flashlight.FlashlightCardBgDrawableUtils", loader)
        val method = target.getDeclaredMethod("create", View::class.java)
        host.around(method) { chain ->
            val original = chain.proceed()
            val view = chain.getArg(0) as? View ?: return@around original
            if (!enabled()) {
                material.release(view)
                return@around original
            }
            runCatching {
                if (original is Drawable && material.available(view) &&
                    flashlight.apply(original, view.context)) {
                    logged("qs", "Flashlight native corner/launch chain retained; notification color inputs applied")
                }
            }.onFailure { diagnose("Cannot update control-center card", it) }
            // Returning a generic MaterialDrawable hides PathCornerDrawable from the
            // launch controller, causing its 53dp fallback radius and an end-frame snap.
            original
        }
        val caller = Reflect.findClass("com.oplus.systemui.qs.detail.flashlight.OplusQSFlashlightDetailView", loader)
        caller.declaredMethods.filter { it.name in listOf("inflateSecondaryLayout", "onConfigurationChanged") }
            .forEach { runCatching { host.api.deoptimize(it) } }
    }.onFailure { diagnose("Control-center flashlight material hook unavailable", it) }

    private fun installPlugin(loader: ClassLoader) {
        if (!installed.add(loader)) return
        // Do not clear native template layers if this plugin's replacement inputs failed.
        val layout = expandedMaterial.install(loader).getOrElse {
            installed.remove(loader)
            return
        }
        installTemplates(loader, layout)
        templates += CloudTemplates(host, loader, layout, material, ::enabled, ::logged, ::diagnose).also { it.install() }
    }

    private fun installTemplates(loader: ClassLoader, layout: CloudPluginLayout) {
        runCatching {
            val target = Reflect.findClassIfExists(CloudRules.SINGLE_BACKGROUND, loader)
                ?: Reflect.findClass("${CloudRules.PAGE_PACKAGE}.SingleCardPage\$bind\$1\$5\$4", loader)
            val method = target.getDeclaredMethod("invokeSuspend", Any::class.java)
            host.around(method) { chain ->
                val result = chain.proceed()
                runCatching {
                    val page = Reflect.getObjectField(requireNotNull(chain.thisObject), "this\$0")!!
                    clearTemplate(Reflect.getObjectField(page, "k") as View)
                }.onFailure { diagnose("Cannot clear single-card template background", it) }
                result
            }
        }.onFailure { diagnose("Single-card template hook unavailable", it) }
        runCatching {
            val target = Reflect.findClass(layout.miniBackground, loader)
            val method = target.declaredMethods.single { it.name == "a" && it.parameterCount == 2 }
            val branchField = if (layout.merged) "c" else "b"
            val pageField = if (layout.merged) "d" else "c"
            host.around(method) { chain ->
                val result = chain.proceed()
                runCatching {
                    val receiver = requireNotNull(chain.thisObject)
                    val branch = (Reflect.getObjectField(receiver, branchField) as Number).toInt()
                    if (CloudRules.shouldClearMiniBackground(enabled(), branch)) {
                        val page = Reflect.getObjectField(receiver, pageField)!!
                        clearTemplate(Reflect.getObjectField(page, "k") as View)
                    }
                }.onFailure { diagnose("Cannot clear mini-card template background", it) }
                result
            }
        }.onFailure { diagnose("Mini-card template hook unavailable", it) }
    }

    private fun clearTemplate(view: View) {
        if (expandedMaterial.retainBackground(view)) return
        if (enabled() && material.available(view)) material.clearTemplate(view)
    }

    private fun enabled() = host.app.enabled(Option.CloudMaterial)
    private fun logged(key: String, message: String) {
        if (applied.add(key)) host.app.note(message)
    }
    private fun diagnose(message: String, error: Throwable) {
        if (diagnosed.add(message)) host.app.note(message, error)
    }
}
