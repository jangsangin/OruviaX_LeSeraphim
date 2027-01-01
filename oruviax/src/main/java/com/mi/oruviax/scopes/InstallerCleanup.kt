package com.mi.oruviax.scopes

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.content.res.TypedArray
import android.graphics.drawable.ColorDrawable
import android.provider.Settings
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import com.mi.oruviax.launcher.icons.field
import com.mi.oruviax.launcher.icons.method
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData
import java.io.FileDescriptor
import java.lang.reflect.Method
import java.net.InetSocketAddress
import java.net.UnknownHostException
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

// This fork binds the install page and the verifier in AppDetailOptions.kt. Upstream's rules and lookups for
// them stay here unchanged and unused, so that its next version still merges. R8 drops them from the APK.
private const val INSTALLER_TAG = "OruviaX-Installer"
internal const val SCAN_CONTENT_LAYOUT_CLASS = "com.oplus.appdetail.modelv2.guide.view.ScanContentFrameLayout"
internal const val ROUND_LINEAR_LAYOUT_CLASS = "com.oplus.appdetail.base.view.RoundLinearLayout"

internal object InstallerCleanupRules {
    fun maySkip(childrenMode: Boolean, minorsMode: Boolean): Boolean = !childrenMode && !minorsMode

    fun legacyFile(scheme: String?, enabled: Boolean): Boolean = enabled && scheme == "file"

    fun noticeCaller(stack: List<StackTraceElement>, factory: Pair<String, String>): Boolean =
        stack.any { it.className == factory.first && it.methodName == factory.second }

    fun routeCaller(stack: List<StackTraceElement>, factory: Pair<String, String>): Boolean =
        stack.firstOrNull { it.className.startsWith(Hosts.AppDetail + ".") }
            ?.let { it.className to it.methodName } == factory
}

internal object StdspInstallRules {
    fun mayAllow(
        enabled: Boolean,
        host: String?,
        action: String?,
        verificationId: Int,
        hasData: Boolean,
    ): Boolean = enabled && host == Hosts.Stdsp &&
        action == "android.intent.action.PACKAGE_NEEDS_VERIFICATION" &&
        verificationId >= 0 && hasData
}

internal object NativeInstallerThemeRules {
    data class ColorValue(
        val type: Int,
        val data: Int,
        val cookie: Int,
        val id: Int,
        val configurations: Int,
        val density: Int,
    )

    data class Slots(
        val stride: Int,
        val type: Int,
        val data: Int,
        val cookie: Int,
        val id: Int,
        val configurations: Int,
        val density: Int,
    ) {
        fun valid(): Boolean {
            val fields = listOf(type, data, cookie, id, configurations, density)
            return stride in 6..16 && fields.distinct().size == fields.size && fields.all { it in 0 until stride }
        }
    }

    const val PACKAGE = Hosts.PackageInstaller
    val colors = mapOf(
        "primaryColor" to "primary",
        "onPrimaryColor" to "on_primary",
        "onSurfaceColor" to "on_surface",
        "onSurfaceVariantColor" to "on_surface_variant",
        "outlineVariantColor" to "outline_variant",
        "surfaceContainerHighColor" to "surface_container_high",
    )

    fun replacement(packageName: String, name: String, night: Boolean, enabled: Boolean): String? {
        if (!enabled || !night) return null
        val role = when (packageName) {
            PACKAGE -> colors[name]
            "android" -> colors.values.firstOrNull { name == "system_${it}_light" }
            else -> null
        } ?: return null
        return "system_${role}_dark"
    }

    fun rewriteColors(data: IntArray, length: Int, slots: Slots, resolve: (Int) -> ColorValue?): Int {
        if (!slots.valid() || length < 0 || length > data.size / slots.stride) return 0
        var changed = 0
        repeat(length) { index ->
            val offset = index * slots.stride
            if (data[offset + slots.type] !in 28..31) return@repeat
            val source = data[offset + slots.id]
            if (source == 0) return@repeat
            val color = resolve(source) ?: return@repeat
            if (color.type !in 28..31 || color.id == 0 || color.id == source) return@repeat
            data[offset + slots.type] = color.type
            data[offset + slots.data] = color.data
            data[offset + slots.cookie] = color.cookie
            data[offset + slots.id] = color.id
            data[offset + slots.configurations] = data[offset + slots.configurations] or color.configurations
            data[offset + slots.density] = color.density
            changed++
        }
        return changed
    }
}

internal object InstallerNetworkAccess {
    private val operations = setOf(
        "connect", "read", "readv", "write", "writev", "sendto", "recvfrom",
        "sendmsg", "recvmsg", "sendfile", "android_getaddrinfo",
    )
    private val required = setOf("connect", "read", "write", "android_getaddrinfo")

    fun targets(loader: ClassLoader): List<Method> {
        val type = loader.loadClass("libcore.io.Linux")
        val methods = type.declaredMethods.filter { method ->
            !method.isBridge && method.name in operations &&
                (method.name == "android_getaddrinfo" ||
                    method.parameterTypes.firstOrNull() == FileDescriptor::class.java)
        }
        require(methods.map { it.name }.containsAll(required)) {
            "Missing network operations: ${methods.map { it.name }.distinct()}"
        }
        return methods
    }

    fun check(operation: String, descriptor: FileDescriptor?, blocked: Boolean) {
        if (!blocked) return
        if (operation == "android_getaddrinfo") {
            throw UnknownHostException("Installer networking is disabled")
        }
        if (descriptor != null && isInternetSocket(descriptor)) {
            throw ErrnoException(operation, OsConstants.EACCES)
        }
    }

    fun isInternetSocket(descriptor: FileDescriptor): Boolean =
        runCatching {
            OsConstants.S_ISSOCK(Os.fstat(descriptor).st_mode) &&
                Os.getsockname(descriptor) is InetSocketAddress
        }.getOrDefault(false)
}

internal object InstallerPromotionCards {
    private val cardIds = setOf("install_done_suggest_B", "layout_no_recommend")

    fun matches(view: View): Boolean = view.id != View.NO_ID && runCatching {
        view.resources.getResourcePackageName(view.id) == Hosts.AppDetail &&
            view.resources.getResourceEntryName(view.id) in cardIds
    }.getOrDefault(false)

    fun hide(root: View): Int {
        var hidden = 0
        val pending = ArrayDeque<View>()
        pending.addLast(root)
        while (pending.isNotEmpty()) {
            val view = pending.removeFirst()
            if (matches(view)) {
                if (view.visibility != View.GONE) {
                    view.visibility = View.GONE
                    hidden++
                }
            } else if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    view.getChildAt(index)?.let(pending::addLast)
                }
            }
        }
        return hidden
    }
}

internal object InstallerScanCardHider {
    fun hide(root: View): Int {
        var hidden = 0
        val pending = ArrayDeque<View>()
        pending.addLast(root)
        while (pending.isNotEmpty()) {
            val view = pending.removeFirst()
            if (view is ViewGroup && view.javaClass.name == SCAN_CONTENT_LAYOUT_CLASS) {
                view.removeAllViews()
                view.visibility = View.GONE
                hidden++
            } else if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    view.getChildAt(index)?.let(pending::addLast)
                }
            }
        }
        return hidden
    }
}

internal sealed class ScanCardTarget {
    data class Method(val method: MethodData) : ScanCardTarget()
    data class FragmentCreateView(val method: MethodData) : ScanCardTarget()
}

private val currentApplicationMethod: Method? by lazy {
    runCatching {
        Class.forName("android.app.ActivityThread").getDeclaredMethod("currentApplication").apply {
            isAccessible = true
        }
    }.getOrNull()
}

private fun installerAppContext(): Context? =
    runCatching { currentApplicationMethod?.invoke(null) as? Context }.getOrNull()

private fun installerMaySkip(context: Context? = installerAppContext()): Boolean =
    context != null && runCatching {
        InstallerCleanupRules.maySkip(
            childrenMode = Settings.Global.getInt(context.contentResolver, "children_mode_on", 0) == 1,
            minorsMode = Settings.Secure.getInt(context.contentResolver, "minors_mode", 0) == 1 &&
                Settings.Secure.getInt(context.contentResolver, "minors_mode_enabled", 0) == 1,
        )
    }.getOrDefault(false)

internal data class PackageInstallerNativeTargets(
    val firewall: Method,
    val init: Method,
    val entries: Method,
    val pia: Method,
    val legacy: Method,
    val staged: Method,
)

internal object InstallerDexResolver {
    fun resolvePackageInstallerNative(dex: DexKitBridge, loader: ClassLoader): PackageInstallerNativeTargets {
        val entries = dex.findMethod {
            matcher {
                declaredClass = "com.android.packageinstaller.InstallStart"
                name = "onCreate"
                paramTypes("android.os.Bundle")
            }
        }.single()
        val init = entries.invokes.single { call ->
            call.returnTypeName == "void" &&
                call.paramTypeNames.singleOrNull() in setOf(
                    "android.content.Context",
                    "android.content.ContextWrapper",
                ) &&
                call.invokes.any { it.methodName == "isClosedSuperFirewall" }
        }
        val firewall = init.invokes.single {
            it.className == "android.content.pm.OplusPackageManager" &&
                it.methodName == "isClosedSuperFirewall" &&
                it.returnTypeName == "boolean" &&
                it.paramCount == 0
        }
        val pia = dex.findMethod {
            matcher {
                usingStrings("Use PIA V2")
                returnType = "boolean"
                paramTypes("android.content.Context")
            }
        }.single()
        require(pia.className.startsWith("com.android.packageinstaller."))
        val legacy = dex.findMethod {
            matcher {
                declaredClass = entries.className
                returnType = "void"
                paramTypes("boolean", "android.content.Intent")
            }
        }.single()
        val staged = dex.findMethod {
            matcher {
                declaredClass = "com.android.packageinstaller.DeleteStagedFileOnResult"
                name = "onCreate"
                paramTypes("android.os.Bundle")
            }
        }.single()
        return PackageInstallerNativeTargets(
            firewall = firewall.getMethodInstance(loader).apply { isAccessible = true },
            init = init.getMethodInstance(loader).apply { isAccessible = true },
            entries = entries.getMethodInstance(loader).apply { isAccessible = true },
            pia = pia.getMethodInstance(loader).apply { isAccessible = true },
            legacy = legacy.getMethodInstance(loader).apply { isAccessible = true },
            staged = staged.getMethodInstance(loader).apply { isAccessible = true },
        )
    }

    fun resolveFastPrepare(dex: DexKitBridge, loader: ClassLoader): Pair<Method, Method?> {
        // Newer builds run network preloads inside PreloadGuideRepository$request$timedOut$1.
        val timedOut = dex.findMethod {
            matcher {
                declaredClass = "com.oplus.appdetail.modelv2.parsing.reository.PreloadGuideRepository\$request\$timedOut\$1"
                name = "invokeSuspend"
                paramTypes("java.lang.Object")
            }
        }.singleOrNull()
        if (timedOut != null) {
            return timedOut.getMethodInstance(loader).apply { isAccessible = true } to null
        }
        val request = dex.findMethod {
            matcher {
                usingStrings("preload requests timeout (5000ms)")
                returnType = "java.lang.Object"
            }
        }.single { it.className.startsWith("com.oplus.appdetail.modelv2.parsing.") }
        val resultCtor = request.invokes.distinctBy { it.descriptor }.single {
            it.isConstructor && it.paramCount == 3 &&
                it.paramTypeNames[1] == "com.heytap.cdo.security.domain.expgray.ConfigResult" &&
                it.paramTypeNames[2] == "java.lang.String"
        }
        val toStringMethod = dex.getClassData(resultCtor.className)!!.methods.single {
            it.isMethod && it.methodName == "toString" && it.paramCount == 0
        }
        return request.getMethodInstance(loader).apply { isAccessible = true } to
            toStringMethod.getMethodInstance(loader).apply { isAccessible = true }
    }

    fun resolveScanCard(dex: DexKitBridge): ScanCardTarget {
        val scanClass = requireNotNull(dex.getClassData(SCAN_CONTENT_LAYOUT_CLASS))
        fun isRoundCard(className: String, requireEmptyFields: Boolean): Boolean {
            if (!className.startsWith("com.oplus.appdetail.modelv2.guide.view.")) return false
            val data = dex.getClassData(className) ?: return false
            return data.superClass?.name == ROUND_LINEAR_LAYOUT_CLASS &&
                data.methods.none { it.isMethod } &&
                (!requireEmptyFields || data.fields.isEmpty())
        }
        val cardField = scanClass.fields.singleOrNull { isRoundCard(it.typeName, requireEmptyFields = true) }
            ?: scanClass.fields.firstOrNull { isRoundCard(it.typeName, requireEmptyFields = false) }
        fun touchesCard(method: MethodData): Boolean =
            (cardField != null && method.usingFields.any {
                it.field.className == cardField.className && it.field.name == cardField.name
            }) || method.invokes.any { call ->
                call.isConstructor && isRoundCard(call.className, requireEmptyFields = true)
            }

        val zeroArgVoid = scanClass.methods.filter { it.isMethod && it.returnTypeName == "void" && it.paramCount == 0 }
        val legacy = zeroArgVoid.singleOrNull(::touchesCard) ?: zeroArgVoid.singleOrNull { method ->
            method.invokes.any { call -> call.isConstructor && isRoundCard(call.className, requireEmptyFields = false) }
        }
        if (legacy != null) return ScanCardTarget.Method(legacy)

        val inlined = dex.findMethod {
            matcher {
                returnType = "android.view.View"
                paramTypes("android.view.LayoutInflater", "android.view.ViewGroup", "android.os.Bundle")
            }
        }.single(::touchesCard)
        return ScanCardTarget.FragmentCreateView(inlined)
    }

    fun resolveCollectionNotice(dex: DexKitBridge, loader: ClassLoader): Pair<MethodData, MethodData> {
        val legacyFactory = dex.findMethod {
            matcher { usingStrings("parsingResult", "statMap", "parseExtParam") }
        }.singleOrNull {
            it.paramCount == 5 && it.paramTypeNames.last() == "boolean" &&
                it.className.startsWith("com.oplus.appdetail.modelv2.parsing.reository.")
        }
        if (legacyFactory != null) {
            val allowed = legacyFactory.invokes.distinctBy { it.descriptor }.single {
                it.className == "com.oplus.appdetail.model.entrance.ChannelWhiteListHelper" &&
                    it.returnTypeName == "boolean" && it.paramTypeNames == listOf("java.lang.String")
            }
            return allowed to legacyFactory
        }
        val allowed = dex.findMethod {
            matcher {
                usingStrings("ChannelWhiteListHelper", "channelStatusMap[")
                returnType = "boolean"
                paramTypes("java.lang.String")
            }
        }.single()
        val modernFactory = dex.findMethod {
            matcher { usingStrings("statMap", "pkgParsingResult ") }
        }.single {
            it.className.startsWith("com.oplus.appdetail.modelv2.parsing.") &&
                it.invokes.any { call -> call.descriptor == allowed.descriptor }
        }
        return allowed to modernFactory
    }

    fun resolveRoute(dex: DexKitBridge, loader: ClassLoader): Pair<MethodData, MethodData> {
        val legacyFactory = dex.findMethod {
            matcher {
                returnType = "androidx.fragment.app.Fragment"
                paramTypes("com.oplus.appdetail.model.guide.repository.ExtJumpParam")
            }
        }.singleOrNull { method ->
            method.usingFields.any { runCatching { it.field.getFieldInstance(loader).name == "NoScanningGuide" }.getOrDefault(false) }
        }
        val factory = legacyFactory ?: dex.findMethod {
            matcher {
                declaredClass = "com.oplus.appdetail.model.guide.ui.InstallGuideActivity"
                returnType = "void"
            }
        }.single { method ->
            method.usingFields.any { runCatching { it.field.getFieldInstance(loader).name == "NoScanningGuide" }.getOrDefault(false) }
        }
        val market = factory.invokes.distinctBy { it.descriptor }.single {
            it.returnTypeName == "boolean" && it.paramTypeNames == listOf("android.content.Context") &&
                it.invokes.any { call ->
                    call.className == "android.content.pm.PackageManager" && call.methodName == "getPackageInfo"
                }
        }
        return market to factory
    }

    fun resolvePlain(dex: DexKitBridge): List<MethodData> =
        listOf("getGuidePageType" to "int", "getShieldWarning" to "java.lang.String").map { (name, type) ->
            dex.findMethod {
                matcher {
                    declaredClass = "com.heytap.cdo.security.domain.safeguide.GuideConfig"
                    this.name = name
                    returnType = type
                    paramTypes()
                }
            }.single()
        }

    data class RecommendTargets(
        val skipReturnNull: List<MethodData>,
        val clearFirstArg: List<MethodData>,
    )

    fun resolveRecommend(dex: DexKitBridge): RecommendTargets {
        val legacyDispatch = dex.findMethod {
            matcher {
                usingStrings("preCache noExist, request server data")
                returnType = "void"
            }
        }.singleOrNull { it.className.startsWith("com.oplus.appdetail.model.finish.") }
        if (legacyDispatch != null) {
            val methods = dex.getClassData(legacyDispatch.className)!!.methods
            val request = methods.single {
                it.isMethod && it.returnTypeName == "java.lang.Object" &&
                    it.paramCount == 2 && it.paramTypeNames[0] == legacyDispatch.paramTypeNames[0]
            }
            val preload = dex.findMethod {
                matcher {
                    declaredClass = legacyDispatch.className
                    usingStrings("preLoadInstallFinishRecommend failed, installId empty")
                    returnType = "void"
                    paramTypes("com.oplus.appdetail.model.guide.repository.ExtJumpParam")
                }
            }.single()
            val complete = methods.single {
                it.isMethod && it.returnTypeName == "void" && it.paramCount == 2 &&
                    it.paramTypeNames[0] == "com.heytap.cdo.card.domain.dto.ViewLayerWrapDto"
            }
            return RecommendTargets(listOf(request, preload), listOf(complete))
        }
        val deferred = dex.findMethod {
            matcher {
                usingStrings("preCache noExist, request server data")
                name = "invokeSuspend"
                paramTypes("java.lang.Object")
            }
        }.single()
        val cacheWriter = dex.findMethod {
            matcher {
                usingStrings("cacheData cacheId = ")
                returnType = "void"
            }
        }.singleOrNull { method ->
            method.paramTypeNames.contains("com.heytap.cdo.card.domain.dto.ViewLayerWrapDto")
        }
        return RecommendTargets(
            skipReturnNull = listOfNotNull(deferred, cacheWriter),
            clearFirstArg = emptyList(),
        )
    }

    data class CancelTargets(
        val legacyZeroArg: List<MethodData>,
        val modernBoolGetter: MethodData?,
        val modernStringGetter: MethodData?,
    )

    fun resolveCancel(dex: DexKitBridge): CancelTargets {
        val keys = listOf("show_cancel_recommend_switch", "cancel_recommend_switch")
        val legacy = keys.mapNotNull { text ->
            dex.findMethod { matcher { usingStrings(text); returnType = "boolean"; paramTypes() } }
                .singleOrNull { text in it.usingStrings }
        }
        if (legacy.size == 2) return CancelTargets(legacy, null, null)
        val boolCaller = dex.findMethod { matcher { usingStrings("cancel_recommend_switch") } }
            .firstOrNull { method ->
                method.invokes.any {
                    it.returnTypeName == "boolean" &&
                        it.paramTypeNames == listOf("android.content.Context", "java.lang.String", "boolean")
                }
            }
        val boolGetter = boolCaller?.invokes?.distinctBy { it.descriptor }?.firstOrNull {
            it.returnTypeName == "boolean" &&
                it.paramTypeNames == listOf("android.content.Context", "java.lang.String", "boolean")
        }
        val stringCaller = dex.findMethod { matcher { usingStrings("show_cancel_recommend_switch") } }
            .firstOrNull { method ->
                method.invokes.any {
                    it.returnTypeName == "java.lang.String" &&
                        it.paramTypeNames == listOf("android.content.Context", "java.lang.String", "java.lang.String")
                }
            }
        val stringGetter = stringCaller?.invokes?.distinctBy { it.descriptor }?.firstOrNull {
            it.returnTypeName == "java.lang.String" &&
                it.paramTypeNames == listOf("android.content.Context", "java.lang.String", "java.lang.String")
        }
        return CancelTargets(emptyList(), boolGetter, stringGetter)
    }

    fun resolveRiskAd(dex: DexKitBridge): MethodData = dex.findMethod {
        matcher {
            declaredClass = "com.heytap.cdo.security.domain.open.RiskFineResultDto"
            name = "getResourceDto"
            returnType = "com.heytap.cdo.security.domain.watch.ResourceDto"
            paramTypes()
        }
    }.single()
}

internal fun AppHost.packageInstallerOptions() = group("native package installer", Option.InstallerNativeUi) {
    val targets = InstallerDexResolver.resolvePackageInstallerNative(symbols.dex, loader)
    guarded(targets.firewall, Option.InstallerNativeUi) { call ->
        if (installerMaySkip()) true else call.proceed()
    }
    guarded(targets.pia, Option.InstallerNativeUi) { call ->
        val scheme = (call.args.firstOrNull() as? Activity)?.intent?.data?.scheme
        if (InstallerCleanupRules.legacyFile(scheme, true) && installerMaySkip()) false else call.proceed()
    }
    val legacyActivity = require("com.android.packageinstaller.PackageInstallerActivity")
    val setClass = Intent::class.java.getDeclaredMethod("setClass", Context::class.java, Class::class.java)
    guarded(setClass, Option.InstallerNativeUi) { call ->
        val cls = call.args.getOrNull(1) as? Class<*>
        if (installerMaySkip() && cls?.name == "com.android.packageinstaller.oplus.OPlusPackageInstallerActivity") {
            val args = call.args.toTypedArray()
            args[1] = legacyActivity
            call.proceed(args)
        } else {
            call.proceed()
        }
    }
    listOf(targets.init, targets.entries, targets.legacy, targets.staged).forEach(::deoptimize)
    installNativeInstallerNightTheme()
}

private val nativeThemeMappings = WeakHashMap<Resources, Map<Int, Int>>()
private val nativeThemeMatched = ConcurrentHashMap.newKeySet<String>()

private fun AppHost.installNativeInstallerNightTheme() {
    fun nightEnabled(resources: Resources) =
        enabled(Option.InstallerNativeUi) &&
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun mapping(resources: Resources): Map<Int, Int> = synchronized(nativeThemeMappings) {
        nativeThemeMappings.getOrPut(resources) {
            buildMap {
                NativeInstallerThemeRules.colors.forEach { (alias, role) ->
                    listOf(NativeInstallerThemeRules.PACKAGE to alias, "android" to "system_${role}_light")
                        .forEach { (owner, name) ->
                            val replacement = NativeInstallerThemeRules.replacement(owner, name, night = true, enabled = true)
                            val target = replacement?.let { resources.getIdentifier(it, "color", "android") } ?: 0
                            val source = resources.getIdentifier(name, "color", owner)
                            if (source != 0 && target != 0) put(source, target)
                        }
                }
            }
        }
    }

    fun replacement(resources: Resources, id: Int): Int {
        if (id == 0 || !nightEnabled(resources)) return 0
        return mapping(resources)[id] ?: 0
    }

    Resources::class.java.declaredMethods.filter {
        !it.isBridge &&
            it.name in setOf("getColor", "getColorStateList", "getDrawable", "getDrawableForDensity", "getValue", "getValueForDensity") &&
            it.parameterTypes.firstOrNull() == INT
    }.forEach { method ->
        around(method) { call ->
            val target = runCatching {
                if (method.name.startsWith("getValue") && call.args.lastOrNull() == false) 0
                else replacement(call.thisObject as Resources, call.args.first() as Int)
            }.getOrDefault(0)
            if (target == 0) call.proceed() else {
                val args = call.args.toTypedArray()
                args[0] = target
                call.proceed(args)
            }
        }
    }

    TypedArray::class.java.declaredMethods.filter {
        !it.isBridge &&
            it.name in setOf("getColor", "getColorStateList", "getDrawable", "getDrawableForDensity") &&
            it.parameterTypes.firstOrNull() == INT
    }.forEach { method ->
        around(method) { call ->
            val original = call.proceed()
            runCatching {
                val array = call.thisObject as TypedArray
                val id = array.getResourceId(call.args.first() as Int, 0)
                val target = replacement(array.resources, id)
                if (target == 0) original else when (method.name) {
                    "getColorStateList" -> array.resources.getColorStateList(target, null)
                    "getDrawable", "getDrawableForDensity" -> ColorDrawable(array.resources.getColor(target, null))
                    else -> array.resources.getColor(target, null)
                }
            }.getOrDefault(original)
        }
    }

    bind("native installer theme resolveAttribute") {
        val resolveAttribute = Resources.Theme::class.java.getDeclaredMethod(
            "resolveAttribute",
            INT,
            TypedValue::class.java,
            BOOL,
        )
        around(resolveAttribute) { call ->
            val result = call.proceed()
            if (result == true && call.args.getOrNull(2) == true) {
                try {
                    val resources = (call.thisObject as Resources.Theme).resources
                    val value = call.args[1] as TypedValue
                    val target = replacement(resources, value.resourceId)
                    if (target != 0 && value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) {
                        val configs = value.changingConfigurations
                        resources.getValue(target, value, true)
                        value.changingConfigurations = value.changingConfigurations or configs
                    }
                } catch (_: Throwable) {
                }
            }
            result
        }
    }

    bind("native installer styled arrays") {
        val styledData = TypedArray::class.java.field("mData") ?: return@bind
        val nativeConfigs = ActivityInfo::class.java.method("activityInfoConfigJavaToNative", INT) ?: return@bind
        fun staticInt(name: String) = TypedArray::class.java.getDeclaredField(name).apply { isAccessible = true }.getInt(null)
        val slots = NativeInstallerThemeRules.Slots(
            staticInt("STYLE_NUM_ENTRIES"),
            staticInt("STYLE_TYPE"),
            staticInt("STYLE_DATA"),
            staticInt("STYLE_ASSET_COOKIE"),
            staticInt("STYLE_RESOURCE_ID"),
            staticInt("STYLE_CHANGING_CONFIGURATIONS"),
            staticInt("STYLE_DENSITY"),
        ).also { check(it.valid()) }

        val owners = listOfNotNull(
            Resources::class.java,
            Resources.Theme::class.java,
            type("android.content.res.ResourcesImpl\$ThemeImpl"),
        )
        for (owner in owners) {
            owner.declaredMethods.filter {
                !it.isBridge && it.returnType == TypedArray::class.java &&
                    it.name in setOf("obtainAttributes", "obtainStyledAttributes", "resolveAttributes")
            }.forEach { method ->
                after(method) { _, result ->
                    val array = result as? TypedArray ?: return@after
                    val resources = array.resources
                    if (!nightEnabled(resources)) return@after
                    val entries = mapping(resources)
                    if (entries.isEmpty()) return@after
                    val data = styledData.get(array) as? IntArray ?: return@after
                    val count = NativeInstallerThemeRules.rewriteColors(data, array.length(), slots) { source ->
                        entries[source]?.let { target ->
                            val value = TypedValue()
                            resources.getValue(target, value, true)
                            NativeInstallerThemeRules.ColorValue(
                                value.type,
                                value.data,
                                value.assetCookie,
                                target,
                                nativeConfigs.invoke(null, value.changingConfigurations) as Int,
                                value.density,
                            )
                        }
                    }
                    if (count != 0 && nativeThemeMatched.add("styled-array")) {
                        Log.i(INSTALLER_TAG, "Applied native installer night styled colors")
                    }
                }
            }
        }
    }
}
