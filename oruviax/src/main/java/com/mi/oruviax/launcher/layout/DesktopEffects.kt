package com.mi.oruviax.launcher.layout

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.SurfaceControl
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.launcher.tryDeoptimize
import java.lang.reflect.Method
import java.lang.reflect.Modifier

private const val FEATURES = "com.android.common.util.AppFeatureUtils"
private const val LEVEL = "com.coui.appcompat.uiutil.AnimLevel"
private data class Policy(val at: Long, val animation: Boolean, val material: Boolean)

private class SystemEffects(private val host: LayoutHost) {
    @Volatile private var last: Policy? = null
    private val current by lazy { host.require("android.app.ActivityThread").method("currentApplication") }

    fun permits(material: Boolean = false, supplied: Context? = null): Boolean {
        if (!host.settings.forceBlur) return false
        val time = SystemClock.uptimeMillis()
        val policy = last?.takeIf { time - it.at in 0L..100L } ?: runCatching {
            val context = supplied ?: host.activity ?: current?.invoke(null) as? Context ?: return false
            val resolver = context.contentResolver
            val enabled = Settings.Global.getInt(resolver, "low_power", 0) == 0 &&
                Settings.System.getInt(resolver, "super_powersave_mode_state", 0) == 0 &&
                Settings.Global.getInt(resolver, "disable_window_blurs", 0) == 0
            val motion = Settings.System.getInt(resolver, "animationBlurrySwitch", -1)
            Policy(time, enabled && (motion == -1 || motion == 1),
                enabled && Settings.System.getInt(resolver, "system_material_blur_enable", 0) == 1)
        }.getOrElse { Policy(time, false, false) }.also { last = it }
        return if (material) policy.material else policy.animation
    }
}

private val blurControllers = setOf("pf8", "bh8", "ih8")

private data class Platform(val unavailable: Method, val motion: Method, val capable: Method, val level: Method)

private fun LayoutHost.platform(): Platform {
    val owner = blurControllers.asSequence().mapNotNull(::type).singleOrNull {
        it.method("d", Context::class.java)?.returnType == INT && it.method("n", Context::class.java)?.returnType == BOOL &&
            it.method("f", Context::class.java)?.returnType == INT && it.method("h", INT)?.returnType == BOOL
    }
    if (owner != null) {
        return Platform(owner.getDeclaredMethod("j", Context::class.java), owner.getDeclaredMethod("k", Context::class.java),
            owner.getDeclaredMethod("l"), owner.getDeclaredMethod("h", INT))
    }
    val name = symbols.find("Fail to getGaussianLevel, ").single {
        it.paramTypeNames == listOf(Context::class.java.name) && it.returnTypeName == "int"
    }.className
    val candidates = symbols.dex.findMethod { matcher { declaredClass = name; returnType = "boolean" } }
    val popup = HOME + "popup.PopupBlurView"
    val unavailable = symbols.dex.findMethod { matcher { declaredClass = popup } }.filter { it.isConstructor }
        .flatMap { it.invokes }.distinctBy { it.descriptor }.single {
            it.className == name && it.returnTypeName == "boolean" && it.paramTypeNames == listOf(Context::class.java.name)
        }
    val motion = candidates.single { method ->
        method.paramTypeNames == listOf(Context::class.java.name) && method.invokes.any {
            it.name == "isSupportDynamicBlur" || it.name == "access\$getMSysAnimBlurSwitchEnable\$cp"
        }
    }
    val tier = candidates.single { it.paramTypeNames == listOf("int") }
    val capable = motion.invokes.distinctBy { it.descriptor }.single { method ->
        method.className == name && method.returnTypeName == "boolean" && method.paramCount == 0 &&
            method.invokes.none { it.name == "isAnimationLevelDisable" } &&
            (method.invokes.any { it.descriptor == tier.descriptor } || motion.invokes.any { it.name == "isSupportDynamicBlur" })
    }
    return Platform(unavailable.getMethodInstance(loader), motion.getMethodInstance(loader),
        capable.getMethodInstance(loader), tier.getMethodInstance(loader))
}

internal fun LayoutHost.installEffects() {
    val policy = SystemEffects(this)
    bind("platform blur") {
        val param = require("com.oplus.graphics.OplusBlurParam")
        require("com.oplus.graphics.OplusBlurManager").getDeclaredMethod("setBackgroundBlurRadius",
            SurfaceControl.Transaction::class.java, SurfaceControl::class.java, INT, param)
        val platform = platform()
        check(listOf(platform.unavailable, platform.motion, platform.capable, platform.level).all {
            it.returnType == BOOL && Modifier.isStatic(it.modifiers)
        })
        val change = ScopedCall()
        val flags = mutableMapOf(platform.unavailable to false, platform.motion to true, platform.capable to true)
        val features = type(FEATURES)
        for (name in listOf("isSupportDynamicBlur", "getAllowLauncherBlur", "isAllAppsDisableBlur",
            "isRecentsDisableBlur", "isSpringLoadedDisableBlur", "isStartAppDisableBlur",
            "isToggleBarDisableBlur", "isPagePreviewDisableBlur", "isIconBlurDisabled", "isLowGaussianBlur")) {
            features?.method(name)?.takeIf { it.returnType == BOOL }?.let {
                flags[it] = name == "isSupportDynamicBlur" || name == "getAllowLauncherBlur"
            }
        }
        for ((method, value) in flags) around(method) { call ->
            val context = if (method.parameterCount == 1) call.getArg(0) as? Context else null
            if (policy.permits(supplied = context)) value else call.proceed()
        }
        around(platform.level) { call -> if (change.inside) call.getArg(0) == 1 else call.proceed() }
        val queries = type(MATERIAL + "BlurUtils")?.methodsNamed("isMaterialBlurJumpSupported",
            "isSupportDrawerBlur", "isSupportDrawerBtnBlur").orEmpty().filter { it.parameterCount == 0 && it.returnType == BOOL }
        for (query in queries) around(query) { call ->
            if (policy.permits(material = true)) change.run(call) else call.proceed()
        }
        deopt(HOME + "popup.PopupBlurView", "onAttachedToWindow", "init", "updateBlur")
        deopt(MATERIAL + "OplusBlurProperties\$Companion", "isSupportNewBlur", "isSupportBlur")
        if (platform.level.declaringClass.name !in blurControllers) {
            symbols.callers(*(flags.keys + queries + platform.level).toTypedArray()).forEach(api::tryDeoptimize)
        }
    }
    bind("menu material") {
        val anim = require(LEVEL)
        val fast = sequenceOf("j31", "l31", "v31").mapNotNull { type(it)?.method("f", BOOL, anim) }
            .singleOrNull { it.returnType == Void.TYPE && !Modifier.isStatic(it.modifiers) }
        val (build, tier, tooLow) = if (fast != null) {
            val (owner, name) = when (fast.declaringClass.name) {
                "v31" -> "cm9" to "e"
                "l31" -> "km9" to "h"
                else -> "kz0" to "b"
            }
            Triple(fast, require(owner).getDeclaredMethod(name, anim), require("com.coui.appcompat.a").getDeclaredMethod("h"))
        } else {
            val target = symbols.find("Machines below V do not support setting blurred backgrounds").single {
                it.paramTypeNames == listOf("boolean", LEVEL)
            }
            val gate = target.invokes.distinctBy { it.descriptor }.single {
                it.paramTypeNames == listOf(LEVEL) && it.returnTypeName == "boolean"
            }
            val related = target.invokes.map { it.className } + "com.coui.appcompat.COUIMaterialStateManager"
            val state = symbols.find("getAnimLevelVersion e: ").single { it.className in related }
            val filter = state.callers.single { it.className == state.className && it.paramCount == 0 && it.returnTypeName == "boolean" }
            Triple(target.getMethodInstance(loader), gate.getMethodInstance(loader), filter.getMethodInstance(loader))
        }
        check(listOf(tier, tooLow).all { Modifier.isStatic(it.modifiers) && it.returnType == BOOL })
        val building = ScopedCall()
        api.tryDeoptimize(build)
        around(build) { if (settings.forceBlur) building.run(it) else it.proceed() }
        around(tier) { if (building.inside) true else it.proceed() }
        // Let COUI register its own observers. Its power, theme and material switches remain authoritative.
        around(tooLow) { if (settings.forceBlur) false else it.proceed() }
    }
}
