package com.mi.oruviax.scopes

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import android.util.Pair
import com.mi.oruviax.diagnostics.FeatureProbe
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal object AthenaPolicyRules {
    const val ATHENA_PACKAGE = Hosts.SharedPower
    const val MIN_C17_VERSION_CODE = 700L
    const val CONFIG_FILE = "sys_athena_config_list.xml"
    const val SWIPE_UP_CLEAR_POLICY = "swipeup_forcestop_clear"
    const val KEEP_REASON_VPN = 36
    const val KEEP_REASON_FOREGROUND_SERVICE = 41

    private val swipeUpClearConfigRegex = Regex(
        """<clear_config\b[^>]*>(?:(?!</clear_config>)[\s\S])*?""" +
            """<cc_name>\s*$SWIPE_UP_CLEAR_POLICY\s*</cc_name>""" +
            """(?:(?!</clear_config>)[\s\S])*?</clear_config>""",
    )

    fun isProtectedKeepReason(reason: Int): Boolean =
        reason == KEEP_REASON_VPN || reason == KEEP_REASON_FOREGROUND_SERVICE

    fun isSupportedVersion(versionCode: Long): Boolean = versionCode >= MIN_C17_VERSION_CODE

    fun patchSwipeUpProtection(xml: String): String? {
        val clearConfigMatch = swipeUpClearConfigRegex.find(xml) ?: return null
        var clearConfig = clearConfigMatch.value
        clearConfig = forceBooleanTagTrue(clearConfig, "cc_skip_vpn") ?: return null
        clearConfig = forceBooleanTagTrue(clearConfig, "cc_skip_foreground_service") ?: return null
        return xml.replaceRange(clearConfigMatch.range, clearConfig)
    }

    private fun forceBooleanTagTrue(xml: String, tagName: String): String? {
        val tagRegex = Regex(
            """(<${Regex.escape(tagName)}>\s*)[^<]*(\s*</${Regex.escape(tagName)}>)""",
        )
        if (!tagRegex.containsMatchIn(xml)) return null
        return tagRegex.replace(xml) { match ->
            "${match.groupValues[1]}true${match.groupValues[2]}"
        }
    }
}

private const val ATHENA_TAG = "OruviaX-Athena"
private const val ATHENA_PARSER_CLASS = "com.oplus.athena.common.parser.a"
private const val ATHENA_CONFIG_HOLDER_CLASS = "com.oplus.athena.common.parser.athena.q"
private const val ATHENA_CLEAR_POLICY_CLASS = "u0.a"
private const val ATHENA_SWIPE_UP_ACTION_CLASS = "com.oplus.athena.systemservice.action.prockill.clear.v"
private const val ATHENA_DYNAMIC_FILTER_CLASS = "com.oplus.athena.systemservice.action.prockill.clear.i"
private const val ATHENA_PROC_DETAIL_CLASS = "com.oplus.app.athena.ProcDetailInfo"

private val athenaBoundLoaders = ConcurrentHashMap.newKeySet<Int>()
private val athenaLoggedBridge = AtomicBoolean()
private val athenaLoggedXml = AtomicBoolean()
private val athenaLoggedRuntime = AtomicBoolean()
private val athenaLoggedKillGuard = AtomicBoolean()
private val athenaLoggedFailure = AtomicBoolean()

@Volatile
private var athenaVerifiedVersion: Boolean? = null

internal fun AppHost.athenaSystem() = group("Athena system swipe-up protection", Option.AthenaSwipeUp) {
    installAthenaLoaderBridge()
    installAthenaTargets(loader)
}

internal fun AppHost.athenaApp() = group("Athena swipe-up protection", Option.AthenaSwipeUp) {
    installAthenaTargets(loader)
}

private fun AppHost.installAthenaLoaderBridge() {
    val activityThread = type("android.app.ActivityThread") ?: return
    val candidates = activityThread.declaredMethods.filter { method ->
        !method.isBridge &&
            method.name in setOf("getPackageInfoNoCheck", "getPackageInfo") &&
            method.parameterTypes.any { ApplicationInfo::class.java.isAssignableFrom(it) }
    }
    for (candidate in candidates) {
        after(candidate) { call, result ->
            val info = call.args.filterIsInstance<ApplicationInfo>().firstOrNull() ?: return@after
            if (info.packageName != AthenaPolicyRules.ATHENA_PACKAGE) return@after
            val athenaLoader = resolveLoadedApkClassLoader(result) ?: return@after
            if (athenaLoggedBridge.compareAndSet(false, true)) {
                Log.i(ATHENA_TAG, "Resolved Athena package class loader in system process")
            }
            FeatureProbe.record(Option.AthenaSwipeUp.key) {
                installAthenaTargets(athenaLoader)
            }
        }
    }
}

private fun AppHost.installAthenaTargets(targetLoader: ClassLoader) {
    val loaderId = System.identityHashCode(targetLoader)
    if (!athenaBoundLoaders.add(loaderId)) return
    val runtimeOk = installAthenaRuntimePolicy(targetLoader)
    val guardOk = installAthenaSwipeUpKillGuard(targetLoader)
    val parserOk = installAthenaParser(targetLoader)
    if (!runtimeOk && !guardOk && !parserOk) {
        athenaBoundLoaders.remove(loaderId)
    }
}

private fun AppHost.installAthenaRuntimePolicy(targetLoader: ClassLoader): Boolean {
    val holder = loadIn(targetLoader, ATHENA_CONFIG_HOLDER_CLASS) ?: return false
    val policy = loadIn(holder.classLoader ?: targetLoader, ATHENA_CLEAR_POLICY_CLASS) ?: return false
    val nameField = policy.field("a")?.takeIf { it.type == TEXT } ?: return false
    val skipVpnField = policy.field("z")?.takeIf { it.type == BOOL || it.type == java.lang.Boolean::class.java } ?: return false
    val skipFgsField = policy.field("E")?.takeIf { it.type == BOOL || it.type == java.lang.Boolean::class.java } ?: return false

    fun applyPolicy(instance: Any?) {
        if (instance == null || !enabled(Option.AthenaSwipeUp)) return
        val policyName = runCatching { nameField.get(instance) as? String }.getOrNull()
        if (policyName != AthenaPolicyRules.SWIPE_UP_CLEAR_POLICY) return
        val ok = runCatching {
            skipVpnField.set(instance, true)
            skipFgsField.set(instance, true)
            true
        }.getOrDefault(false)
        if (ok && athenaLoggedRuntime.compareAndSet(false, true)) {
            Log.i(ATHENA_TAG, "Applied swipe-up background protection to live clear policy")
        }
    }

    val setMethod = holder.declaredMethods.firstOrNull {
        !it.isBridge && it.name == "setClearConfig" && it.parameterTypes.contentEquals(arrayOf(policy))
    }
    val getMethod = holder.declaredMethods.firstOrNull {
        !it.isBridge && it.name == "getClearConfig" &&
            it.parameterTypes.contentEquals(arrayOf(TEXT)) && policy.isAssignableFrom(it.returnType)
    }
    var count = 0
    if (setMethod != null) {
        around(setMethod) { call ->
            applyPolicy(call.args.firstOrNull())
            call.proceed()
        }
        count++
    }
    if (getMethod != null) {
        after(getMethod) { _, result -> applyPolicy(result) }
        count++
    }
    return count > 0
}

private fun AppHost.installAthenaSwipeUpKillGuard(targetLoader: ClassLoader): Boolean {
    val action = loadIn(targetLoader, ATHENA_SWIPE_UP_ACTION_CLASS) ?: return false
    val actualLoader = action.classLoader ?: targetLoader
    val filter = loadIn(actualLoader, ATHENA_DYNAMIC_FILTER_CLASS) ?: return false
    val procDetail = loadIn(actualLoader, ATHENA_PROC_DETAIL_CLASS) ?: return false

    val killDecision = action.declaredMethods.firstOrNull { method ->
        !method.isBridge && method.name == "I0" &&
            method.parameterCount == 5 && method.returnType == UNIT &&
            filter.isAssignableFrom(method.parameterTypes[1]) &&
            procDetail.isAssignableFrom(method.parameterTypes[4])
    } ?: return false
    val dynamicReason = filter.declaredMethods.firstOrNull { method ->
        !method.isBridge && method.name == "x" &&
            method.parameterCount == 3 &&
            Collection::class.java.isAssignableFrom(method.parameterTypes[0]) &&
            procDetail.isAssignableFrom(method.parameterTypes[1]) &&
            method.parameterTypes[2] == BOOL &&
            method.returnType == INT
    }?.apply { isAccessible = true } ?: return false

    val pkgField = procDetail.field("pkgName")
    val reasons = listOf(AthenaPolicyRules.KEEP_REASON_VPN, AthenaPolicyRules.KEEP_REASON_FOREGROUND_SERVICE)

    guarded(killDecision, Option.AthenaSwipeUp) { call ->
        val dynamicFilter = call.args.getOrNull(1) ?: return@guarded call.proceed()
        val detail = call.args.getOrNull(4) ?: return@guarded call.proceed()
        val keepReason = runCatching {
            (dynamicReason.invoke(dynamicFilter, reasons, detail, true) as? Number)?.toInt() ?: -1
        }.onFailure {
            if (athenaLoggedFailure.compareAndSet(false, true)) {
                Log.w(ATHENA_TAG, "Unable to query Athena keep reason", it)
            }
        }.getOrDefault(-1)
        if (!AthenaPolicyRules.isProtectedKeepReason(keepReason)) return@guarded call.proceed()
        if (athenaLoggedKillGuard.compareAndSet(false, true)) {
            val pkg = runCatching { pkgField?.get(detail) as? String }.getOrNull() ?: "unknown"
            Log.i(ATHENA_TAG, "Protected $pkg from swipe-up kill (reason=$keepReason)")
        }
        null
    }
    return true
}

private fun AppHost.installAthenaParser(targetLoader: ClassLoader): Boolean {
    val parser = loadIn(targetLoader, ATHENA_PARSER_CLASS) ?: return false
    val method = parser.declaredMethods.firstOrNull {
        !it.isBridge && it.name == "getXmlString" &&
            it.parameterCount == 0 && Pair::class.java.isAssignableFrom(it.returnType)
    } ?: return false
    val fileField = parser.field("mLocalFileName")
    val contextField = parser.field("mContext")

    guarded(method, Option.AthenaSwipeUp) { call ->
        val original = call.proceed()
        val receiver = call.thisObject ?: return@guarded original
        val context = readAthenaContext(receiver, contextField)
        if (context != null && !verifyAthenaVersion(context)) return@guarded original
        val fileName = runCatching { fileField?.get(receiver) as? String }.getOrNull()
        if (fileName != AthenaPolicyRules.CONFIG_FILE) return@guarded original
        val pair = original as? Pair<*, *> ?: return@guarded original
        val xml = pair.first as? String ?: return@guarded original
        val patched = AthenaPolicyRules.patchSwipeUpProtection(xml) ?: return@guarded original
        if (athenaLoggedXml.compareAndSet(false, true)) {
            Log.i(ATHENA_TAG, "Applied swipe-up VPN and foreground-service XML policy flags")
        }
        Pair.create(patched, pair.second)
    }
    return true
}

private fun verifyAthenaVersion(context: Context): Boolean {
    athenaVerifiedVersion?.let { return it }
    val versionCode = runCatching {
        context.packageManager.getPackageInfo(AthenaPolicyRules.ATHENA_PACKAGE, 0).longVersionCode
    }.getOrNull() ?: return true
    return AthenaPolicyRules.isSupportedVersion(versionCode).also { athenaVerifiedVersion = it }
}

private fun readAthenaContext(instance: Any, primaryField: java.lang.reflect.Field?): Context? {
    runCatching { primaryField?.get(instance) as? Context }.getOrNull()?.let { return it }
    var owner: Class<*>? = instance.javaClass
    while (owner != null && owner != Any::class.java) {
        val candidate = owner.declaredFields.firstOrNull { Context::class.java.isAssignableFrom(it.type) }
        if (candidate != null) {
            return runCatching {
                candidate.isAccessible = true
                candidate.get(instance) as? Context
            }.getOrNull()
        }
        owner = owner.superclass
    }
    return null
}

private fun resolveLoadedApkClassLoader(loadedApk: Any?): ClassLoader? {
    loadedApk ?: return null
    loadedApk.javaClass.method("getClassLoader")?.let { getter ->
        runCatching { getter.invoke(loadedApk) as? ClassLoader }.getOrNull()?.let { return it }
    }
    return runCatching { loadedApk.javaClass.field("mClassLoader")?.get(loadedApk) as? ClassLoader }.getOrNull()
}

private fun loadIn(loader: ClassLoader, name: String): Class<*>? =
    runCatching { loader.loadClass(name) }.getOrNull()
