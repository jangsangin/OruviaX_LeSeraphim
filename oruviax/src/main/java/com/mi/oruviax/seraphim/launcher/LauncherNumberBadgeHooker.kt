package com.mi.oruviax.seraphim.launcher

import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.SeraphimHost
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.scopes.HostReflect
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Number badges for every app (ColorOS 17), matching BadgeAll v1.3.
 *
 * Stock only shows number badges for apps that report a count themselves and are on the supported list.
 * - com.oplus.notificationmanager: NotificationBackend.isNumBadgeSupportForPackage → true, so the
 *   badge settings no longer treat apps as "unsupported" in number mode.
 * - com.android.launcher (OplusDotInfo, not obfuscated): in number mode, fall back to the notification
 *   count when the app reported no number.
 * The hooks are there only while the switch is on.
 */
internal object LauncherNumberBadgeHooker {
    private const val TAG = "LauncherNumberBadge"
    private const val BACKEND = "com.oplus.notificationmanager.NotificationBackend"
    private const val QUERY = "isNumBadgeSupportForPackage"
    private const val FRAMEWORK_QUERY =
        "Landroid/app/OplusNotificationManager;->isNumbadgeSupport(Ljava/lang/String;I)Z"
    private const val FRAMEWORK_NOTIFICATION_MANAGER = "android.app.OplusNotificationManager"

    fun followNotificationManager(app: SeraphimHost) = app.group("Number badges", SeraphimKeys.AllNumberBadge) {
        notificationTargets(loader, app.sourceApk).forEach { around(it) { true } }
        // BadgeAll v1.3: the framework query the backend asks is not obfuscated, so hook it as well.
        // Independent of the backend lookup above; either one alone lifts the "unsupported" state.
        runCatching {
            val methods = Class.forName(FRAMEWORK_NOTIFICATION_MANAGER, false, loader).methodsNamed("isNumbadgeSupport")
                .filter { it.returnType == Boolean::class.javaPrimitiveType }
            methods.forEach { around(it) { true } }
            HookLog.i(TAG, "[notificationmanager] isNumbadgeSupport hooked x${methods.size}")
        }.onFailure { HookLog.w(TAG, "[notificationmanager] OplusNotificationManager.isNumbadgeSupport unavailable", it) }
    }

    private fun notificationTargets(loader: ClassLoader, apkPath: String): List<Method> {
        val named = HostReflect.findClassIfExists(BACKEND, loader)?.declaredMethods.orEmpty().filter {
            it.name == QUERY && it.returnType == Boolean::class.javaPrimitiveType
        }
        if (named.isNotEmpty()) return named

        // 17.100.022 obfuscates the backend and reverses the uid/package parameters.
        // Resolve only its read path, leaving the service and configuration writers untouched.
        val target = scanApk(apkPath) { dex ->
            val reader = dex.findMethod {
                matcher {
                    usingStrings("isNumSupportForPackageConfig: use default config for pkg=")
                    paramCount = 2
                    returnType = "boolean"
                }
            }.single { candidate ->
                !Modifier.isStatic(candidate.modifiers) &&
                    isBackendReader(candidate.paramTypeNames, candidate.invokes.map { it.descriptor })
            }
            reader.getMethodInstance(loader)
        }
        return listOf(target)
    }

    internal fun isBackendReader(parameters: List<String>, calls: List<String>): Boolean =
        (parameters == listOf("int", "java.lang.String") || parameters == listOf("java.lang.String", "int")) &&
            FRAMEWORK_QUERY in calls

    fun followLauncher(app: SeraphimHost) = app.group("Launcher number badges", SeraphimKeys.AllNumberBadge) {
        // Older launchers: FeatureOption.isAllSupportNumBadge(), only when the class still exists (BadgeAll v1.3).
        runCatching {
            val option = type("com.android.common.config.FeatureOption") ?: return@runCatching
            val methods = option.methodsNamed("isAllSupportNumBadge").filter { it.parameterCount == 0 }
            methods.forEach { around(it) { true } }
            HookLog.i(TAG, "[launcher] (legacy) isAllSupportNumBadge hooked x${methods.size}")
        }.onFailure { HookLog.w(TAG, "[launcher] legacy FeatureOption hook failed", it) }
        runCatching { launcherCounts() }
            .onFailure { HookLog.w(TAG, "Launcher number badge hook unavailable", it) }
    }

    private fun FeatureHost.launcherCounts() {
        val info = require("com.android.launcher3.dot.OplusDotInfo")
        val fakeField = info.slot("mIsFakeNumberBadge")
        val showNumber = info.getMethod("showBadgeNumber")
        val totalCount = info.getMethod("getTotalCount")
        fun numberMode(dot: Any) = showNumber.invoke(dot) == true
        fun total(dot: Any) = totalCount.invoke(dot) as? Int ?: 0
        fun getters(name: String) = info.methodsNamed(name).filter { it.parameterCount == 0 }

        // Use the instance flag only (not the overseas build flag) so the count-from-notifications path runs.
        for (method in getters("isFakeNumberBadge")) around(method) { call ->
            call.thisObject?.let(fakeField::getBoolean) ?: call.proceed()
        }
        // Number mode but the app reported 0 → show the notification count.
        for (method in getters("getNumberCount")) around(method) { call ->
            val result = call.proceed()
            val dot = call.thisObject
            if (dot == null || (result as? Int ?: 0) > 0) return@around result
            runCatching { if (numberMode(dot)) total(dot).takeIf { it > 0 } else null }.getOrNull() ?: result
        }
        for (method in getters("canShowBadgeNumber")) around(method) { call ->
            val result = call.proceed()
            val dot = call.thisObject
            if (dot == null || result != false) return@around result
            if (runCatching { numberMode(dot) && total(dot) > 0 }.getOrDefault(false)) true else result
        }
    }
}
