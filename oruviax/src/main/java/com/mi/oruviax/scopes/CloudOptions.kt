package com.mi.oruviax.scopes

import android.os.Handler
import android.os.Looper
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.scopes.cloud.CloudMaterial
import java.util.concurrent.atomic.AtomicBoolean

private const val BAR = "com.android.systemui.statusbar.pipeline.shared."
private const val VISIBLE = 0

internal fun AppHost.cloudOptions() {
    group("Fluid Cloud material", Option.CloudMaterial) {
        val material = CloudMaterial(SharedHost(this)).also { it.install() }
        onOptionChange(Option.CloudMaterial) { on -> if (!on) Handler(Looper.getMainLooper()).post { material.release() } }
    }
    group("Fluid Cloud on overview", Option.CloudRecents) { cloudOnOverview() }
}

/** The overview hides the capsule together with the notification icons. Every other reason to hide it stays. */
internal fun keepsCapsule(chipsAllowed: Boolean, miniShowing: Boolean, privacyIcon: Boolean, iconsAllowed: Boolean) =
    chipsAllowed && !miniShowing && !privacyIcon && !iconsAllowed

private fun AppHost.cloudOnOverview() {
    val model = require(BAR + "ui.model.VisibilityModel")
    val visibility = model.slot("visibility").also { check(it.type == INT) }
    val animate = model.slot("shouldAnimateChange").also { check(it.type == BOOL) }
    val create = model.getConstructor(INT, BOOL)
    val icons = require(BAR + "domain.model.StatusBarDisableFlagsVisibilityModel").slot("areNotificationIconsAllowed")
    val combine = require("com.oplus.systemui.statusbar.pipeline.shared.ui.viewmodel." +
        "OplusHomeStatusBarViewModelImpl\$isSeedlingContainerVisible\$1")
    val target = combine.declaredMethods.single { it.name == "invoke" && it.parameterCount == 6 && !it.isBridge && it.returnType == Any::class.java }
    val healthy = AtomicBoolean(true)
    guarded(target, Option.CloudRecents) { call ->
        // Inputs: visibility, chips allowed, mini capsule, disable flags, privacy icon.
        val input = if (!healthy.get()) null else runCatching {
            val current = checkNotNull(call.getArg(0))
            val keep = keepsCapsule(call.getArg(1) as Boolean, call.getArg(2) as Boolean, call.getArg(4) as Boolean, icons.getBoolean(call.getArg(3)))
            if (!keep || visibility.getInt(current) == VISIBLE) null
            else call.args.toTypedArray().also { it[0] = create.newInstance(VISIBLE, animate.getBoolean(current)) }
        }.onFailure { if (healthy.compareAndSet(true, false)) note("capsule input changed, stock behaviour kept", it) }.getOrNull()
        if (input == null) call.proceed() else call.proceed(input)
    }
    combine.declaredMethods.filter { it.name == "invokeSuspend" }.forEach(::deoptimize)
}
