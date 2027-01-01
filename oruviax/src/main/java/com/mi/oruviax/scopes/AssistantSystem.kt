package com.mi.oruviax.scopes

import android.app.ActivityManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import com.mi.oruviax.launcher.icons.methodsNamed

private const val VOICE = "com.android.server.voiceinteraction."
private const val VOICE_SERVICE = VOICE + "VoiceInteractionManagerService"
private const val VOICE_STUB = "$VOICE_SERVICE\$VoiceInteractionManagerServiceStub"
private const val CONTEXTUAL_SERVICE = "com.android.server.contextualsearch.ContextualSearchManagerService"
private const val PACKAGES = "com.android.server.pm."
private val shutdownStyles = setOf("oplus.software.long_press_powerkey_shutdown", "oplus.software.short_press_powerkey_shutdown")

internal fun AppHost.assistantSystem() {
    val power = Option.AssistantNativePower
    val circle = Option.AssistantNativeCircle
    val host = SharedHost(this)
    group("assistant power key", power) { AssistantPowerKey(this, host).install() }
    group("assistant session recovery", power, circle) { AssistantSessions(this).install(host, require(VOICE_STUB)) }
    group("assistant contextual search", circle) {
        contextualSearch(host)
        ensureContextualSearch()
    }
    group("hotword permissions", Option.AssistantOkGoogle) { hotwordPermissions(SharedHost(this)) }
}

private inline fun <T> asSystem(block: () -> T): T {
    val identity = Binder.clearCallingIdentity()
    return try { block() } finally { Binder.restoreCallingIdentity(identity) }
}

private fun AppHost.contextualSearch(host: SharedHost) {
    val circle = Option.AssistantNativeCircle
    // Answered in the service too, because the Google app itself asks for it.
    host.withContextualSearch("android.app.ApplicationPackageManager", PACKAGES + "PackageManagerService",
        PACKAGES + "PackageManagerService\$IPackageManagerImpl", PACKAGES + "ComputerEngine")
    host.bind("contextual search service start") {
        val name = HostReflect.getStaticIntField(require("com.android.internal.R\$string"), "config_defaultContextualSearchPackageName")
        host.named("com.android.server.SystemServer", "deviceHasConfigString", circle) { call ->
            if (call.args.getOrNull(1) == name) true else call.proceed()
        }
    }
    fun trusted(): Boolean {
        val uid = Binder.getCallingUid()
        return uid == Process.SYSTEM_UID || runCatching {
            Hosts.Ui in checkNotNull(contextOf(null)).packageManager.getPackagesForUid(uid).orEmpty()
        }.getOrDefault(false)
    }
    val service = require(CONTEXTUAL_SERVICE)
    for (owner in listOf(service) + service.declaredClasses) {
        for (method in owner.methodsNamed("getContextualSearchPackageName")) host.guarded(method, circle) { Hosts.GoogleApp }
        for (method in owner.methodsNamed("enforcePermission")) host.guarded(method, circle) { call -> if (trusted()) null else call.proceed() }
        for (method in owner.methodsNamed("startContextualSearch")) host.guarded(method, circle) { call ->
            if (trusted()) asSystem { call.proceed() } else call.proceed()
        }
    }
}

/**
 * The system starts this service only while it boots, and only when it is configured then. An option turned on later,
 * as by an imported backup, would stay without it until the next restart, and the gesture would open the plain assistant.
 */
private fun AppHost.ensureContextualSearch() {
    fun running() = Class.forName("android.os.ServiceManager").getMethod("getService", TEXT).invoke(null, "contextual_search") != null
    Thread({
        bind("contextual search service check") {
            val booted = Class.forName("android.os.SystemProperties").getMethod("get", TEXT)
            var left = 150
            while (booted.invoke(null, "sys.boot_completed") != "1" && left-- > 0) Thread.sleep(2_000)
            check(left > 0) { "The system did not finish its start" }
            Handler(Looper.getMainLooper()).post {
                bind("contextual search service late start") {
                    if (running()) return@bind note("contextual search service is running")
                    if (!enabled(Option.AssistantNativeCircle)) return@bind
                    val manager = require("com.android.server.SystemServiceManager")
                    val services = HostReflect.callStaticMethod(require("com.android.server.LocalServices"), "getService", manager)
                    HostReflect.callMethod(services, "startService", CONTEXTUAL_SERVICE)
                    note("contextual search service started late: ${running()}")
                }
            }
        }
    }, "OruviaX contextual search").apply { isDaemon = true }.start()
}

/** What the two settings of the selected assistant must say, as the system's own role observer writes them. */
internal data class AssistantState(val assistant: String, val service: String)

private class AssistantPowerKey(private val app: AppHost, private val host: SharedHost) {
    private val power = Option.AssistantNativePower
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var observers: List<ContentObserver> = emptyList()
    @Volatile private var voice: Any? = null
    private var lastChoice: Boolean? = null

    fun install() {
        host.withoutBreeno(power)
        // Its own host: the same method may already answer for Breeno.
        SharedHost(app).apply {
            bind("international shutdown features") {
                for (owner in listOfNotNull(type("com.oplus.content.OplusFeatureConfigManager"),
                    type("com.android.server.content.OplusFeatureConfigManagerService"))) for (method in owner.methodsNamed("hasFeature", "hasFeatureMap"))
                    if (method.returnType == BOOL && method.parameterTypes.firstOrNull() == TEXT) guarded(method, power) { call ->
                        if (app.enabled(Option.AssistantPowerChord) && call.getArg(0) in shutdownStyles) false else call.proceed()
                    }
            }
        }
        host.bind("international shutdown style") {
            host.named("com.android.server.policy.StrategyShutdown", "refreshShutdownStyle", power) { call ->
                val source = call.thisObject
                if (source != null && app.enabled(Option.AssistantPowerChord))
                    for (name in listOf("mShutdownByPowerEnabled", "mShutDownByLongPressPowerEnabled")) HostReflect.setObjectField(source, name, false)
                call.proceed()
            }
        }
        host.bind("assistant long press") {
            val policy = "com.android.server.policy.PhoneWindowManagerExtImpl"
            val start = app.require(policy).methodsNamed("startSpeech").single {
                it.parameterTypes.contentEquals(arrayOf(INT, INT, java.lang.Long.TYPE))
            }
            host.guarded(start, power) { call ->
                call.thisObject?.let { owner -> contextOf(owner)?.let { select(owner, it) } }
                call.proceed()
            }
            host.named(policy, "isSpeechDisabled", power) { call ->
                contextOf(call.thisObject)?.let { !AssistantChoice.power(it) } ?: call.proceed()
            }
            host.named(policy, "registerSettingsForOplusLocked", power) { call ->
                call.proceed().also {
                    val owner = call.thisObject
                    val context = contextOf(owner)
                    if (owner != null && context != null) host.bind("assistant power setting") { follow(owner, context); select(owner, context) }
                }
            }
        }
        host.bind("assistant role") { watchRole() }
    }

    /** The stock handler reads these fields and starts the selected assistant with type 6 by itself. */
    @Suppress("UNCHECKED_CAST")
    private fun select(owner: Any, context: Context) = host.bind("assistant power configuration") {
        HostReflect.setObjectField(owner, "mSpeechAsssistForBreeno", false)
        HostReflect.setObjectField(owner, "mhasGoogleAssistant", AssistantChoice.selected(context))
        val user = HostReflect.getObjectField(owner, "mCurrentUserId") as? Int ?: 0
        (HostReflect.getObjectField(owner, "mSpeechEnabledMap") as? MutableMap<Any?, Any?>)?.set(user, AssistantChoice.international(context))
    }

    /** ColorOS' power key page writes one setting and the international route reads the other. Keep both alike. */
    @Synchronized private fun follow(owner: Any, context: Context) {
        if (observers.isNotEmpty()) return
        val resolver = context.contentResolver
        fun observer(change: () -> Unit) = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = host.bind("assistant power setting change", change)
        }
        val domestic = observer { fromDomestic(owner, context) }
        val international = observer { fromInternational(owner, context) }
        observers = listOf(domestic, international)
        resolver.registerContentObserver(Settings.System.getUriFor(AssistantChoice.DOMESTIC), false, domestic)
        resolver.registerContentObserver(Settings.Secure.getUriFor(AssistantChoice.INTERNATIONAL), false, international)
        lastChoice = AssistantChoice.domestic(context) != 0
        if (AssistantChoice.international(context) == -1) fromDomestic(owner, context) else fromInternational(owner, context)
    }

    private fun fromDomestic(owner: Any, context: Context) {
        if (!app.enabled(power)) return
        val on = AssistantChoice.domestic(context) != 0
        val before = lastChoice
        lastChoice = on
        val wanted = if (on) 0 else 1
        if (AssistantChoice.international(context) != wanted)
            Settings.Secure.putInt(context.contentResolver, AssistantChoice.INTERNATIONAL, wanted)
        select(owner, context)
        if (on && before == false) {
            repair(context, currentUser())
            voice?.let { HostReflect.callMethod(it, "switchImplementationIfNeeded", true) }
        }
    }

    private fun fromInternational(owner: Any, context: Context) {
        val value = AssistantChoice.international(context)
        if (!app.enabled(power) || value == -1) return
        val wanted = if (value == 1) 0 else 1
        if (AssistantChoice.domestic(context) != wanted)
            Settings.System.putInt(context.contentResolver, AssistantChoice.DOMESTIC, wanted)
        select(owner, context)
    }

    /** ColorOS clears the selected assistant during start. Its role is still right, so the settings are rebuilt from it. */
    private fun watchRole() {
        fun restore(source: Any?, user: Any?) {
            val context = contextOf(source) ?: return
            val id = userId(user) ?: currentUser()
            repair(context, id)
            for (delay in longArrayOf(1_000, 5_000, 15_000, 30_000)) handler.postDelayed({ repair(context, id) }, delay)
        }
        host.named(VOICE_STUB, "systemRunning", power) { call ->
            call.proceed().also {
                voice = call.thisObject
                host.bind("assistant at start") { restore(call.thisObject, null) }
            }
        }
        host.bind("assistant after unlock") {
            host.named(VOICE_SERVICE, "onUserUnlocking", power) { call ->
                call.proceed().also { host.bind("assistant for a user") { restore(call.thisObject, call.args.firstOrNull()) } }
            }
        }
        host.bind("assistant role change") {
            host.named("$VOICE_STUB\$RoleObserver", "onRoleHoldersChanged", power) { call ->
                call.proceed().also {
                    if (call.args.firstOrNull() == RoleManager.ROLE_ASSISTANT)
                        host.bind("assistant for a role") { restore(call.thisObject, call.args.getOrNull(1)) }
                }
            }
        }
    }

    private fun currentUser() = runCatching {
        ActivityManager::class.java.getDeclaredMethod("getCurrentUser").apply { isAccessible = true }.invoke(null) as Int
    }.getOrDefault(Process.myUid() / 100_000)

    private fun userId(value: Any?): Int? = value?.let { source ->
        fun read(owner: Any, name: String) = runCatching { owner.javaClass.getMethod(name).invoke(owner) }.getOrNull()
        (read(source, "getUserIdentifier") ?: read(source, "getIdentifier")
            ?: read(source, "getUserHandle")?.let { read(it, "getIdentifier") }) as? Int
    }

    private fun repair(context: Context, user: Int) = host.bind("assistant role repair") {
        if (!app.enabled(power)) return@bind
        asSystem {
            val handle = UserHandle::class.java.getMethod("of", INT).invoke(null, user)
            val userContext = Context::class.java.getMethod("createContextAsUser", UserHandle::class.java, INT).invoke(context, handle, 0) as Context
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles == null || !roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) return@bind
            val holders = RoleManager::class.java.getMethod("getRoleHoldersAsUser", TEXT, UserHandle::class.java)
                .invoke(roles, RoleManager.ROLE_ASSISTANT, handle) as List<*>
            val wanted = when (val holder = holders.firstOrNull() as? String) {
                null -> AssistantState("", "")
                else -> stateOf(userContext.packageManager, holder) ?: return@bind
            }
            val resolver = userContext.contentResolver
            var changed = false
            for ((key, value) in listOf(AssistantChoice.ASSISTANT to wanted.assistant, AssistantChoice.SERVICE to wanted.service))
                if (Settings.Secure.getString(resolver, key).orEmpty() != value) changed = Settings.Secure.putString(resolver, key, value) || changed
            if (changed) app.note("assistant restored for user $user: ${wanted.assistant}")
        }
    }

    private fun stateOf(packages: PackageManager, holder: String): AssistantState? {
        val boot = PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE
        val info = Class.forName("android.service.voice.VoiceInteractionServiceInfo")
        for (entry in packages.queryIntentServices(Intent("android.service.voice.VoiceInteractionService").setPackage(holder),
            PackageManager.GET_META_DATA or boot)) {
            val service = entry.serviceInfo ?: continue
            if (service.permission != android.Manifest.permission.BIND_VOICE_INTERACTION) continue
            val parsed = info.getConstructor(PackageManager::class.java, ServiceInfo::class.java).newInstance(packages, service)
            if (info.getMethod("getSupportsAssist").invoke(parsed) != true) continue
            // Without a recognition service the system clears the choice, because binding it loops at start.
            val name = if (info.getMethod("getRecognitionService").invoke(parsed) == null) ""
            else ComponentName(service.packageName, service.name).flattenToShortString()
            return AssistantState(name, name)
        }
        return packages.queryIntentActivities(Intent(Intent.ACTION_ASSIST).setPackage(holder), PackageManager.MATCH_DEFAULT_ONLY or boot)
            .firstOrNull()?.activityInfo?.let { AssistantState(ComponentName(it.packageName, it.name).flattenToShortString(), "") }
    }
}

// Ok Google

/** MANAGE_ASSISTANT_AUDIO is not in the list, so the Google app still can't change other apps' audio. */
internal val hotwordGrants = setOf("MANAGE_VOICE_KEYPHRASES", "MANAGE_SOUND_TRIGGER", "CAPTURE_AUDIO_HOTWORD", "MANAGE_HOTWORD_DETECTION")
    .mapTo(HashSet()) { "android.permission.$it" }

/** Answers the checks only. No permission is stored, so nothing stays behind when the option is off. */
private fun AppHost.hotwordPermissions(host: SharedHost) {
    val owner = PACKAGES + "permission.PermissionManagerService"
    val targets = listOf(owner, owner + "Impl", "$owner\$PermissionCheckerService").mapNotNull(::type)
        .flatMap { it.methodsNamed("checkPermission", "checkUidPermission") }.filter { it.returnType == INT && TEXT in it.parameterTypes }
    check(targets.isNotEmpty())
    val google = java.util.concurrent.ConcurrentHashMap<Int, Boolean>()
    var told = false
    fun isGoogle(value: Any?): Boolean = when (value) {
        null -> false
        is String -> value == Hosts.GoogleApp
        is Int -> value > 0 && (google[value] ?: contextOf(null)?.let { context ->
            val names = asSystem { context.packageManager.getPackagesForUid(value) }
            (names?.contains(Hosts.GoogleApp) == true).also { google[value] = it }
        } ?: false)
        else -> runCatching { value.javaClass.getMethod("getPackageName").invoke(value) == Hosts.GoogleApp }.getOrDefault(false)
    }
    for (method in targets) {
        val texts = method.parameterTypes.indices.filter { method.parameterTypes[it] == TEXT }
        host.guarded(method, Option.AssistantOkGoogle) { call ->
            if (texts.none { call.getArg(it) in hotwordGrants } || !call.args.any(::isGoogle)) call.proceed() else {
                if (!told) { told = true; note("hotword checks allowed for the Google app") }
                PackageManager.PERMISSION_GRANTED
            }
        }
    }
}

/** The Google app offers the hotword only when it finds itself installed as a system app. Only that question is answered. */
internal fun AppHost.hotwordApp() = group("hotword system app", Option.AssistantOkGoogle) {
    val system = android.content.pm.ApplicationInfo.FLAG_SYSTEM
    val targets = require("android.app.ApplicationPackageManager").methodsNamed("getApplicationInfo", "getPackageInfo")
        .filter { it.parameterTypes.firstOrNull() == TEXT }
    check(targets.isNotEmpty())
    for (method in targets) guarded(method, Option.AssistantOkGoogle) { call ->
        call.proceed().also { result ->
            if (call.getArg(0) == Hosts.GoogleApp) when (result) {
                is android.content.pm.ApplicationInfo -> result.flags = result.flags or system
                is android.content.pm.PackageInfo -> result.applicationInfo?.let { it.flags = it.flags or system }
            }
        }
    }
}
