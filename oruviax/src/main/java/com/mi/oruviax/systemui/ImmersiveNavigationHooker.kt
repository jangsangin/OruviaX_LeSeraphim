package com.mi.oruviax.systemui

import android.animation.ValueAnimator
import android.content.res.AssetManager
import android.content.res.ColorStateList
import android.content.res.Resources
import android.content.res.TypedArray
import android.graphics.Canvas
import android.graphics.Paint
import android.util.SparseArray
import android.util.TypedValue
import android.view.View
import android.view.animation.AnimationUtils
import android.view.inspector.WindowInspector
import com.mi.oruviax.systemui.compat.HookConfigSnapshot
import com.mi.oruviax.systemui.compat.HotReloadLifecycle
import com.mi.oruviax.systemui.compat.ModernHookRegistry
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.util.WeakHashMap

// Gesture navigation insets, handle dimensions, and system colors.
internal object ImmersiveNavigationHooker {
    private data class ResourceName(val packageName: String, val type: String, val name: String)
    private val resourceIds = WeakHashMap<AssetManager, SparseArray<ResourceName>>()
    private val navigationModeIds = WeakHashMap<AssetManager, Int>()
    private val targetResources = buildList<ResourceName> {
        fun addTargets(packageName: String, type: String, vararg names: String) {
            names.forEach { add(ResourceName(packageName, type, it)) }
        }
        addTargets("android", "dimen", "navigation_bar_frame_height", "navigation_bar_height",
            "navigation_bar_height_landscape", "navigation_bar_width", "navigation_bar_gesture_height")
        addTargets("com.android.systemui", "dimen", "navigation_home_handle_width",
            *ImmersiveNavigationRules.Geometry.entries.map { it.resource }.toTypedArray())
        addTargets("oplus", "dimen", "navigation_gesture_view_width", "navigation_gesture_view_landscape_width")
        addTargets("android", "bool", "config_navBarNeedsScrim", "config_attachNavBarToAppDuringTransition",
            "config_navBarTapThrough")
        addTargets("com.android.systemui", "color", "navigation_bar_home_handle_dark_color_faded",
            "navigation_bar_home_handle_light_color_faded")
    }
    private val dimensionMethods = setOf("getDimension", "getDimensionPixelSize", "getDimensionPixelOffset")
    private val colorMethods = setOf("getColor", "getColorStateList")
    private const val OPLUS_HANDLE = "com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle"
    private val handleClasses = listOf(
        OPLUS_HANDLE,
        "com.android.systemui.navigationbar.gestural.NavigationHandle",
    )

    fun hookSystemUi(loader: ClassLoader) {
        val immersive = LspConfig.KEY_IMMERSIVE_NAVIGATION
        val dimensions = LspConfig.KEY_NAVIGATION_HANDLE_CUSTOM_LENGTH
        val autoHide = LspConfig.KEY_NAVIGATION_HANDLE_AUTO_HIDE
        val dimensionKeys = setOf(immersive, dimensions, LspConfig.KEY_NAVIGATION_HANDLE_LENGTH_DP) +
            ImmersiveNavigationRules.Geometry.entries.map { it.key }
        SystemUiHookActivation.installReversible("navigation:dimensions", dimensionKeys,
            ::requiresCustomDimensions, ::isLegacyResourceTarget) {
            installHooks("dimen")
        }
        SystemUiHookActivation.installReversible("navigation:booleans", setOf(immersive),
            LspConfig::isImmersiveNavigationEnabledXposed, ::isLegacyResourceTarget) { installHooks("bool") }
        val handle by lazy {
            runCatching { IdleHandle(HostClassLookup.load(OPLUS_HANDLE, loader)) }
                .onFailure { HookLog.w("ImmersiveNavigation", "Using native handle color transitions", it) }
                .getOrNull()
        }
        // Older hosts expose only the two faded colors. On newer hosts the handle caches
        // those resources at construction, so read its live idle state instead.
        SystemUiHookActivation.installReversible("navigation:colors", setOf(autoHide),
            { LspConfig.isNavigationHandleAutoHideEnabledXposed() && handle == null }, ::isLegacyResourceTarget) {
            installHooks("color")
        }
        SystemUiHookActivation.installReversible("navigation:fade", setOf(autoHide),
            enabled = { LspConfig.isNavigationHandleAutoHideEnabledXposed() && handle != null }) { late ->
            handle?.install(late)
        }
        SystemUiHookActivation.installReversible("navigation:opacity",
            setOf(dimensions, LspConfig.KEY_NAVIGATION_HANDLE_OPACITY),
            enabled = { LspConfig.isNavigationHandleCustomLengthEnabledXposed() &&
                LspConfig.getNavigationHandleOpacityXposed() in 0 until ImmersiveNavigationRules.MAX_OPACITY_PERCENT },
            legacyTarget = { it.name == "onDraw" && it.declaringClass.name in handleClasses }) {
            installOpacityHooks(loader)
        }
    }

    // This exact TypedArray overload identifies the previous combined resource group.
    // Resources.getDimensionPixelSize alone is also used by the launcher radius feature.

    fun isLegacyResourceTarget(target: Executable) =
        target.declaringClass == TypedArray::class.java && target.name == "getLayoutDimension" &&
            target.parameterTypes.contentEquals(arrayOf(Int::class.javaPrimitiveType, String::class.java))

    fun hookSystemServer() {
        val immersive = LspConfig.KEY_IMMERSIVE_NAVIGATION
        // Previous C17 servers attached all three families together. Replay that
        // exact set during handoff, then drop any family the host no longer uses.
        SystemUiHookActivation.installReversible("navigation:server-insets", setOf(immersive),
            LspConfig::isImmersiveNavigationEnabledXposed, ::isLegacyResourceTarget,
        ) {
            installHooks("dimen", migrateServerHooks = true)
            installHooks("bool", migrateServerHooks = true)
        }
        SystemUiHookActivation.installReversible("navigation:server-colors",
            setOf(immersive, LspConfig.KEY_NAVIGATION_HANDLE_AUTO_HIDE),
            enabled = { LspConfig.isImmersiveNavigationEnabledXposed() &&
                LspConfig.isNavigationHandleAutoHideEnabledXposed() },
            legacyTarget = ::isLegacyResourceTarget,
        ) { installHooks("color", migrateServerHooks = true) }
    }

    private class HandlePaint(type: Class<*>) {
        private val paintField = type.getDeclaredField("mPaint").apply {
            require(this.type == Paint::class.java)
            isAccessible = true
        }
        private val draw = type.getDeclaredMethod("onDraw", Canvas::class.java)

        fun install(key: String, enabled: () -> Boolean, alpha: (View, Int) -> Int) {
            ModernHookRegistry.installFast(
                key = "navigation-handle:$key:${draw.toGenericString()}",
                executable = draw,
                hooker = XposedInterface.Hooker { chain ->
                    val view = chain.thisObject as? View ?: return@Hooker chain.proceed()
                    if (!enabled() || !gestureNavigation(view.resources)) return@Hooker chain.proceed()
                    val paint = paintField.get(view) as? Paint ?: return@Hooker chain.proceed()
                    paint.drawHandle({ alpha(view, it) }) { chain.proceed() }
                },
            )
        }
    }

    private class IdleHandle(private val type: Class<*>) {
        private val renderer = HandlePaint(type)
        private val idle = type.getDeclaredField("mLastFadedColorState").apply {
            require(this.type == Boolean::class.javaPrimitiveType)
            isAccessible = true
        }
        private val pressing = type.fields.firstOrNull {
            it.name == "longPressAnimProgress" && it.type == Float::class.javaPrimitiveType
        }
        private val split = type.fields.firstOrNull {
            it.name == "isInSplitScreenMode" && it.type == Boolean::class.javaPrimitiveType
        }
        private val splitColor = type.declaredMethods.firstOrNull {
            it.name == "isSplitScreenSetColor" && it.parameterCount == 0 && it.returnType == Boolean::class.javaPrimitiveType
        }?.apply { isAccessible = true }

        fun install(late: Boolean) {
            val fades = WeakHashMap<View, NavigationHandleFade>()
            renderer.install("fade", LspConfig::isNavigationHandleAutoHideEnabledXposed) { view, alpha ->
                val hide = idle.getBoolean(view) && (pressing?.getFloat(view) ?: 0f) <= 0f &&
                    !(split?.getBoolean(view) == true && view.isAttachedToWindow && splitColor?.invoke(view) == true)
                val fade = fades.getOrPut(view) { NavigationHandleFade() }
                val scale = if (ValueAnimator.areAnimatorsEnabled()) ValueAnimator.getDurationScale() else 0f
                val result = fade.alpha(hide, alpha, AnimationUtils.currentAnimationTimeMillis(), scale)
                if (fade.running) view.postInvalidateOnAnimation()
                result
            }
            HotReloadLifecycle.register("navigation:fade:views", detach = {
                fades.keys.forEach { it.postInvalidateOnAnimation() }
                fades.clear()
            })
            // A stationary handle may not get another draw until the next touch.
            if (late || HotReloadLifecycle.isStaging) HotReloadLifecycle.afterCommit {
                WindowInspector.getGlobalWindowViews().forEach { root ->
                    val id = root.resources.getIdentifier("home_handle", "id", "com.android.systemui")
                    if (id != 0) root.findViewById<View>(id)?.takeIf(type::isInstance)?.postInvalidateOnAnimation()
                }
            }
        }
    }

    private fun installOpacityHooks(classLoader: ClassLoader) {
        for (className in handleClasses) {
            runCatching {
                HandlePaint(HostClassLookup.load(className, classLoader)).install(
                    "opacity", LspConfig::isNavigationHandleCustomLengthEnabledXposed,
                ) { _, alpha -> ImmersiveNavigationRules.handleAlpha(alpha, LspConfig.getNavigationHandleOpacityXposed()) }
            }.onFailure { HookLog.w("ImmersiveNavigation", "Handle opacity hook unavailable: $className", it) }
        }
    }

    private fun installHooks(only: String? = null, migrateServerHooks: Boolean = false) {
        fun install(key: String, executable: Executable, hooker: XposedInterface.Hooker) {
            if (migrateServerHooks) ModernHookRegistry.installFastMigrating(key, executable, 0, hooker)
            else ModernHookRegistry.installFast(key, executable, hooker)
        }
        Resources::class.java.declaredMethods.filter { method ->
            method.parameterTypes.firstOrNull() == Int::class.javaPrimitiveType && when {
                method.name in colorMethods -> method.parameterTypes.size == 1 ||
                    method.parameterTypes.contentEquals(arrayOf(Int::class.javaPrimitiveType, Resources.Theme::class.java))
                else -> method.parameterTypes.size == 1 && (method.name in dimensionMethods || method.name == "getBoolean")
            }
        }.forEach { method ->
            val type = when (method.name) {
                in colorMethods -> "color"
                "getBoolean" -> "bool"
                else -> "dimen"
            }
            if (only != null && type != only) return@forEach
            install(
                key = "immersive-navigation:resources:${method.toGenericString()}",
                executable = method,
                hooker = XposedInterface.Hooker { chain ->
                    val result = chain.proceed()
                    if (!needsLookup(type)) return@Hooker result
                    val resources = chain.thisObject as? Resources ?: return@Hooker result
                    val id = chain.getArg(0) as? Int ?: return@Hooker result
                    replacement(type, method.name, resources, id) ?: result
                },
            )
        }
        // Handle dimensions and colors from the system theme.
        TypedArray::class.java.declaredMethods.filter { method ->
            method.name in dimensionMethods || method.name == "getLayoutDimension" || method.name in colorMethods
        }.filter { method ->
            method.parameterTypes.firstOrNull() == Int::class.javaPrimitiveType &&
                (method.name in colorMethods || method.parameterTypes.size == 2)
        }.forEach { method ->
            val type = if (method.name in colorMethods) "color" else "dimen"
            if (only != null && type != only) return@forEach
            install(
                key = "immersive-navigation:typed-array:${method.toGenericString()}",
                executable = method,
                hooker = XposedInterface.Hooker { chain ->
                    val result = chain.proceed()
                    if (!needsLookup(type)) return@Hooker result
                    val values = chain.thisObject as? TypedArray ?: return@Hooker result
                    val index = chain.getArg(0) as? Int ?: return@Hooker result
                    val id = values.getResourceId(index, 0)
                    replacement(type, method.name, values.resources, id) ?: result
                },
            )
        }
        HookLog.i("ImmersiveNavigation", "Navigation resource hooks installed")
    }

    private fun needsLookup(type: String): Boolean = when (type) {
        "color" -> LspConfig.isNavigationHandleAutoHideEnabledXposed()
        "bool" -> LspConfig.isImmersiveNavigationEnabledXposed()
        else -> dimensionsEnabled()
    }

    private fun dimensionsEnabled() = LspConfig.isImmersiveNavigationEnabledXposed() ||
        LspConfig.isNavigationHandleCustomLengthEnabledXposed()

    // Evaluate on preference changes only. A custom color/opacity by itself should
    // never install resource hooks for every dimension lookup in SystemUI.
    private fun requiresCustomDimensions(): Boolean {
        if (LspConfig.isImmersiveNavigationEnabledXposed()) return true
        if (!LspConfig.isNavigationHandleCustomLengthEnabledXposed()) return false
        if (LspConfig.getNavigationHandleLengthDpXposed() != ImmersiveNavigationRules.SYSTEM_DEFAULT) return true
        return ImmersiveNavigationRules.Geometry.entries.any {
            (HookConfigSnapshot.int(it.key, -1) ?: -1) >= 0
        }
    }

    private fun replacement(type: String, method: String, resources: Resources, id: Int): Any? {
        val name = resourceName(resources, id) ?: return null
        if (name.type != type) return null
        return when (type) {
            "color" -> replacementColor(method, resources, name)
            "bool" -> if (ImmersiveNavigationRules.isBoolean(name.packageName, name.name)) {
                ImmersiveNavigationRules.boolean(name.packageName, name.name, gestureNavigation(resources))
            } else null
            else -> replacementDimension(method, resources, name)
        }
    }

    private fun replacementColor(method: String, resources: Resources, name: ResourceName): Any? {
        if (!ImmersiveNavigationRules.isFadedHandleColor(name.packageName, name.name)) return null
        val color = ImmersiveNavigationRules.fadedHandleColor(
            name.packageName, name.name,
            gestureNavigation = gestureNavigation(resources),
            autoHideEnabled = LspConfig.isNavigationHandleAutoHideEnabledXposed(),
        ) ?: return null
        return if (method == "getColorStateList") ColorStateList.valueOf(color) else color
    }

    private fun resourceName(resources: Resources, id: Int): ResourceName? {
        if (id == 0) return null
        val assets = resources.assets
        synchronized(resourceIds) { resourceIds[assets] }?.let { return it[id] }
        // IDs vary between ROMs. Resolve only the named navigation resources in each asset set.
        val targets = SparseArray<ResourceName>(targetResources.size)
        for (target in targetResources) {
            val targetId = runCatching { resources.getIdentifier(target.name, target.type, target.packageName) }
                .getOrDefault(0)
            if (targetId != 0) targets.put(targetId, target)
        }
        return synchronized(resourceIds) { resourceIds.getOrPut(assets) { targets } }[id]
    }

    private fun gestureNavigation(resources: Resources): Boolean {
        // The ID is stable within an asset set, but the value changes with the
        // user's navigation mode. Do not look up the name from onDraw each frame.
        val assets = resources.assets
        val id = synchronized(navigationModeIds) { navigationModeIds[assets] } ?: run {
            val resolved = resources.getIdentifier("config_navBarInteractionMode", "integer", "android")
            synchronized(navigationModeIds) { navigationModeIds[assets] = resolved }
            resolved
        }
        return id != 0 && runCatching { resources.getInteger(id) == 2 }.getOrDefault(false)
    }

    private fun replacementDimension(method: String, resources: Resources, name: ResourceName): Any? {
        if (!ImmersiveNavigationRules.isDimension(name.packageName, name.name)) return null
        if (!gestureNavigation(resources)) return null
        val immersiveEnabled = LspConfig.isImmersiveNavigationEnabledXposed()
        val customLengthEnabled = LspConfig.isNavigationHandleCustomLengthEnabledXposed()
        if (name.packageName == "android" && name.name == "navigation_bar_frame_height") {
            if (!immersiveEnabled) return null
            val id = resources.getIdentifier("navigation_bar_frame_height_gestural", "dimen", "android")
            if (id == 0) return null
            return when (method) {
                "getDimension" -> resources.getDimension(id)
                "getDimensionPixelOffset" -> resources.getDimensionPixelOffset(id)
                else -> resources.getDimensionPixelSize(id)
            }
        }
        val dimension = ImmersiveNavigationRules.dimension(
            name.packageName,
            name.name,
            resources.configuration.smallestScreenWidthDp,
            gestureNavigation = true,
            immersiveEnabled = immersiveEnabled,
            customLengthEnabled = customLengthEnabled,
            lengthDp = if (customLengthEnabled) LspConfig.getNavigationHandleLengthDpXposed()
                else ImmersiveNavigationRules.DEFAULT_LENGTH_DP,
            geometryDp = { HookConfigSnapshot.int(it.key, ImmersiveNavigationRules.SYSTEM_DEFAULT)
                ?: ImmersiveNavigationRules.SYSTEM_DEFAULT },
        ) ?: return null
        return dimensionResult(method, dimension, resources)
    }

    private fun dimensionResult(
        method: String,
        dimension: ImmersiveNavigationRules.Dimension,
        resources: Resources,
    ): Any {
        val pixels = TypedValue.applyDimension(
            if (dimension.inPixels) TypedValue.COMPLEX_UNIT_PX else TypedValue.COMPLEX_UNIT_DIP,
            dimension.value,
            resources.displayMetrics,
        )
        return when (method) {
            "getDimension" -> pixels
            "getDimensionPixelOffset" -> pixels.toInt()
            else -> if (pixels == 0f) 0 else (pixels + 0.5f).toInt().coerceAtLeast(1)
        }
    }
}
