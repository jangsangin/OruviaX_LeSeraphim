package com.mi.oruviax.scopes

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.diagnostics.DiagnosticData
import io.github.libxposed.api.XposedInterface
import org.lsposed.hiddenapibypass.HiddenApiBypass
import org.luckypray.dexkit.result.MethodData
import java.io.FileDescriptor
import java.lang.reflect.Method
import java.net.InetSocketAddress
import java.net.UnknownHostException

private const val DETAIL = Hosts.AppDetail + "."
private const val GUIDE = DETAIL + "modelv2.guide.view."
private const val REPOSITORY = DETAIL + "modelv2.parsing.reository." // the app's own spelling
private const val JUMP = DETAIL + "model.guide.repository.ExtJumpParam"
private const val SECURITY = "com.heytap.cdo.security.domain."

/** Checks made for a child are never skipped. */
private fun adult(context: Context?) = context != null && runCatching {
    val resolver = context.contentResolver
    Settings.Global.getInt(resolver, "children_mode_on", 0) != 1 &&
        !(Settings.Secure.getInt(resolver, "minors_mode", 0) == 1 && Settings.Secure.getInt(resolver, "minors_mode_enabled", 0) == 1)
}.getOrDefault(false)

private fun current() = contextOf(null)

/** True when the nearest frame of the app itself is [factory]. */
internal fun calledDirectlyBy(stack: List<StackTraceElement>, factory: Pair<String, String>) =
    stack.firstOrNull { it.className.startsWith(DETAIL) }?.let { it.className to it.methodName } == factory

internal fun AppHost.appDetailOptions() {
    group("install page promotion cards", Option.AppDetailRemoveAds) { promotionCards() }
    group("install page recommendations", Option.AppDetailRemoveAds) { installRecommendations() }
    group("install page network", Option.AppDetailBlockNetwork) { blockNetwork() }
    group("install page preload", Option.AppDetailBlockNetwork) { skipPreload() }
    group("install page scan", Option.AppDetailSkipScan) { skipScan() }
    group("install page collection notice", Option.AppDetailHideCollectionNotice) { hideNotice() }
}

/** Two levels of callers, because the install page is compiled ahead of time and inlines small methods. */
private fun AppHost.revisit(data: MethodData) = symbols.remember("callers of ${data.descriptor}") {
    val direct = data.callers
    (direct + direct.flatMap { it.callers }).filter { it.isMethod }.distinctBy { it.descriptor }
}.forEach { caller -> runCatching { reflect(caller) }.getOrNull()?.let(::deoptimize) }

private fun AppHost.bindAll(data: List<MethodData>): List<Method> = data.map(::reflect).also { data.forEach { entry -> revisit(entry) } }

private fun isPromotion(view: View) = view.id != View.NO_ID && runCatching {
    view.resources.getResourcePackageName(view.id) == Hosts.AppDetail &&
        view.resources.getResourceEntryName(view.id) in setOf("install_done_suggest_B", "layout_no_recommend")
}.getOrDefault(false)

private fun hidePromotions(view: View) {
    if (isPromotion(view)) view.visibility = View.GONE
    else if (view is ViewGroup) for (index in 0 until view.childCount) view.getChildAt(index)?.let(::hidePromotions)
}

private fun AppHost.promotionCards() {
    val option = Option.AppDetailRemoveAds
    guarded(View::class.java.getDeclaredMethod("setVisibility", INT), option) { call ->
        if (isPromotion(call.thisObject as View)) call.proceed(arrayOf(View.GONE)) else call.proceed()
    }
    after(Activity::class.java.getDeclaredMethod("onResume")) { call, _ ->
        if (enabled(option)) (call.thisObject as? Activity)?.window?.decorView?.let(::hidePromotions)
    }
}

private fun AppHost.installRecommendations() {
    val option = Option.AppDetailRemoveAds
    bind("finish page recommendations") {
        val dispatch = symbols.find("preCache noExist, request server data").single { it.returnTypeName == "void" }
        check(dispatch.className.startsWith(DETAIL + "model.finish."))
        val methods = checkNotNull(symbols.dex.getClassData(dispatch.className)).methods.filter { it.isMethod }
        val request = methods.single { it.returnTypeName == "java.lang.Object" && it.paramCount == 2 &&
            it.paramTypeNames[0] == dispatch.paramTypeNames[0] }
        val preload = symbols.find("preLoadInstallFinishRecommend failed, installId empty").single {
            it.className == dispatch.className && it.returnTypeName == "void" && it.paramTypeNames == listOf(JUMP)
        }
        val complete = methods.single { it.returnTypeName == "void" && it.paramCount == 2 &&
            it.paramTypeNames[0] == "com.heytap.cdo.card.domain.dto.ViewLayerWrapDto" }
        val (first, second, third) = bindAll(listOf(request, preload, complete))
        constant(first, option, null)
        constant(second, option, null)
        guarded(third, option) { call -> call.proceed(call.args.toTypedArray().also { it[0] = null }) }
    }
    bind("cancel page recommendations") {
        val switches = listOf("show_cancel_recommend_switch", "cancel_recommend_switch").map { text ->
            symbols.find(text).single { it.returnTypeName == "boolean" && it.paramCount == 0 && text in it.usingStrings }
        }
        bindAll(switches).forEach { constant(it, option, false) }
    }
    bind("risk page advertisement") {
        constant(exact(SECURITY + "open.RiskFineResultDto", "getResourceDto", require(SECURITY + "watch.ResourceDto")), option, null)
    }
}

private val socketCalls = setOf("connect", "read", "readv", "write", "writev", "sendto", "recvfrom", "sendmsg", "recvmsg", "sendfile")
private const val RESOLVE = "android_getaddrinfo"

internal fun isInternetSocket(descriptor: FileDescriptor) = runCatching {
    OsConstants.S_ISSOCK(Os.fstat(descriptor).st_mode) && Os.getsockname(descriptor) is InetSocketAddress
}.getOrDefault(false)

private fun AppHost.blockNetwork() {
    val owner = require("libcore.io.Linux")
    fun select(methods: List<Method>) = methods.filter {
        it.name == RESOLVE || it.name in socketCalls && it.parameterTypes.firstOrNull() == FileDescriptor::class.java
    }
    val required = setOf("connect", "read", "write", RESOLVE)
    fun complete(methods: List<Method>) = methods.map { it.name }.containsAll(required)
    val targets = select(owner.declaredMethods.toList()).takeIf(::complete)
        ?: select(HiddenApiBypass.getDeclaredMethods(owner).filterIsInstance<Method>())
    check(complete(targets))
    // The usual protective mode answers a thrown error with the original call. Here the error is the answer.
    for (target in targets) api.hook(target).setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH).intercept { call ->
        if (enabled(Option.AppDetailBlockNetwork) && !DiagnosticData.paused) {
            if (target.name == RESOLVE) throw UnknownHostException("Installer networking is disabled")
            val descriptor = call.args.firstOrNull() as? FileDescriptor
            if (descriptor != null && isInternetSocket(descriptor)) throw ErrnoException(target.name, OsConstants.EACCES)
        }
        call.proceed()
    }.also { DiagnosticData.installed(target) }
}

private fun AppHost.skipPreload() {
    val option = Option.AppDetailBlockNetwork
    val config = SECURITY + "expgray.ConfigResult"
    val request = symbols.find("preload requests timeout (5000ms)").single {
        it.className == REPOSITORY + "PreloadGuideRepository" && it.returnTypeName == "java.lang.Object"
    }
    val answer = request.invokes.distinctBy { it.descriptor }.single {
        it.isConstructor && it.paramCount == 3 && it.paramTypeNames[1] == config && it.paramTypeNames[2] == TEXT.name
    }.getConstructorInstance(loader).apply { isAccessible = true }
    guarded(reflect(request), option) { call -> if (adult(current())) answer.newInstance(null, null, "") else call.proceed() }
    revisit(request)
}

private fun AppHost.skipScan() {
    val option = Option.AppDetailSkipScan
    bind("scan card") {
        val card = symbols.remember("install page scan card") {
            symbols.dex.findMethod { matcher { declaredClass = GUIDE + "ScanContentFrameLayout"; returnType = "void"; paramTypes() } }
                .filter { method -> method.invokes.any { it.isConstructor && it.className.startsWith(GUIDE) &&
                    require(it.className).let { view -> view.superclass?.name == DETAIL + "base.view.RoundLinearLayout" &&
                        view.declaredMethods.isEmpty() } } }
        }.single()
        guarded(reflect(card), option) { call ->
            val view = call.thisObject as View
            if (!adult(view.context)) call.proceed() else {
                view.visibility = View.GONE
                null
            }
        }
        revisit(card)
    }
    bind("scan route") {
        val factory = symbols.remember("install page guide factory") {
            symbols.dex.findMethod { matcher { returnType = "androidx.fragment.app.Fragment"; paramTypes(JUMP) } }
                .filter { method -> method.usingFields.any { it.field.getFieldInstance(loader).name == "NoScanningGuide" } }
        }.single()
        val market = symbols.remember("install page market check") {
            factory.invokes.distinctBy { it.descriptor }.filter { method ->
                method.returnTypeName == "boolean" && method.paramTypeNames == listOf(Context::class.java.name) &&
                    method.invokes.any { it.className == PackageManager::class.java.name && it.methodName == "getPackageInfo" }
            }
        }.single()
        val (check, owner) = bindAll(listOf(market, factory))
        val caller = owner.declaringClass.name to owner.name
        guarded(check, option) { call ->
            if (adult(call.getArg(0) as? Context) && calledDirectlyBy(Thread.currentThread().stackTrace.toList(), caller)) false
            else call.proceed()
        }
        deoptimize(owner)
    }
    bind("plain guide page") {
        val guide = SECURITY + "safeguide.GuideConfig"
        for ((target, plain) in listOf(exact(guide, "getGuidePageType", INT) to 0, exact(guide, "getShieldWarning", TEXT) to "0"))
            guarded(target, option) { call -> if (adult(current())) plain else call.proceed() }
    }
}

private fun AppHost.hideNotice() {
    val factory = symbols.find("parsingResult", "statMap", "parseExtParam").single {
        it.paramCount == 5 && it.paramTypeNames.last() == "boolean" && it.className.startsWith(REPOSITORY)
    }
    val allowed = symbols.remember("install page notice allow list") {
        factory.invokes.distinctBy { it.descriptor }.filter {
            it.className == DETAIL + "model.entrance.ChannelWhiteListHelper" && it.returnTypeName == "boolean" &&
                it.paramTypeNames == listOf(TEXT.name)
        }
    }.single()
    val (check, owner) = bindAll(listOf(allowed, factory))
    guarded(check, Option.AppDetailHideCollectionNotice) { call ->
        if (adult(current()) && Thread.currentThread().stackTrace.any { it.className == owner.declaringClass.name && it.methodName == owner.name }) true
        else call.proceed()
    }
    deoptimize(owner)
}

/** Only a complete request of the package manager is answered. */
internal fun mayRelease(action: String?, id: Int, hasData: Boolean) =
    action == "android.intent.action.PACKAGE_NEEDS_VERIFICATION" && id >= 0 && hasData

internal fun AppHost.verifierOptions() = group("installation verification", Option.StdspAllowInstall) {
    val target = exact("com.oplus.cloud.cloudscan.stdspcore.PackageVerifyReceiver", "handleNeedsVerification", UNIT,
        Context::class.java, Intent::class.java, java.lang.Long.TYPE)
    val release = PackageManager::class.java.getMethod("verifyPendingInstall", INT, INT)
    guarded(target, Option.StdspAllowInstall) { call ->
        val context = call.getArg(0) as? Context
        val intent = call.getArg(1) as? Intent
        val id = intent?.getIntExtra("android.content.pm.extra.VERIFICATION_ID", -1) ?: -1
        val released = context != null && mayRelease(intent?.action, id, intent?.data != null) && adult(context) &&
            runCatching { release.invoke(context.packageManager, id, PackageManager.VERIFICATION_ALLOW) }
                .onFailure { note("verification kept", it) }.isSuccess
        if (released) {
            note("installation verification released")
            null
        } else call.proceed()
    }
    deoptimize(target)
}
