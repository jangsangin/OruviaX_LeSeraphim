package com.mi.oruviax.scopes

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import com.mi.oruviax.launcher.icons.method
import java.util.WeakHashMap

private const val FACE = REALME + "feature.face."
private const val FRAGMENT = FACE + "FaceSettings\$FaceSettingsFragment"
private const val ENROLL = FACE + "FaceEnrollNewActivity"
private const val SUPPORT = FACE + "multiple.MultiFaceUtil"
private const val ALTERNATE = FACE + "FaceUtils"
private val faceControllers = setOf(
    FACE + "FaceSettingsKeyguardUnlockController",
    FACE + "FaceSettingsAppLockPreferenceController",
    FACE + "FaceSettingsAppHiddenPreferenceController",
    FACE + "FaceSettingsPrivateSafePreferenceController",
)

// Use the nearest Settings caller. In particular, a UI frame farther up the stack
// must not change the result for a nested template deletion or biometric check.
internal fun faceLayoutCaller(stack: Array<StackTraceElement>): Boolean {
    val caller = stack.firstOrNull {
        it.className.startsWith(REALME) &&
            !(it.className == SUPPORT && it.methodName == "isSupportMultipleFaces") &&
            !(it.className == ALTERNATE && it.methodName == "isSupportAlternateFace")
    } ?: return false
    val owner = caller.className.substringBeforeLast('$', caller.className)
    return caller.className == FRAGMENT || owner == FRAGMENT ||
        caller.className in faceControllers || owner in faceControllers ||
        (caller.className == ENROLL && caller.methodName == "updateView")
}

/** The OEM picks different preference keys when constructing its controllers.
 * Releasing a page, not toggling a switch halfway through it, permits changing its layout. */
internal class RealmeFacePages {
    private val pages = WeakHashMap<Any, Boolean>()

    @Synchronized fun enter(owner: Any, selected: () -> Boolean) {
        if (owner !in pages) pages[owner] = pages.values.firstOrNull() ?: selected()
    }

    @Synchronized fun leave(owner: Any) { pages.remove(owner) }
    @Synchronized fun multiple(selected: () -> Boolean = { false }) = pages.values.firstOrNull() ?: selected()
}

internal fun AppHost.installRealmeFaces() {
    val fragment = require(FRAGMENT)
    val multiple = exact(SUPPORT, "isSupportMultipleFaces", BOOL)
    val alternate = exact(ALTERNATE, "isSupportAlternateFace", BOOL)
    val lowMemory = multiple.declaringClass.declares("is4GMemorySize", BOOL)
    val create = listOfNotNull(fragment.declares("onCreate", UNIT, Bundle::class.java),
        fragment.declares("onCreatePreferences", UNIT, Bundle::class.java, TEXT),
        fragment.method("createPreferenceControllers", Context::class.java)?.takeIf { it.declaringClass == fragment })
    check(create.isNotEmpty())
    val destroy = checkNotNull(fragment.declares("onDestroy", UNIT))
    val getApp = type(REALME + "SettingsApplicationEx")?.method("getAppContext")
    val getContext = fragment.method("getContext")
    val getScreen = fragment.method("getPreferenceScreen")
    val find = require("androidx.preference.PreferenceGroup").getMethod("findPreference", CharSequence::class.java)
    val pages = RealmeFacePages()

    fun supports(owner: Any?, supplied: Any?): Boolean {
        val context = supplied as? Context ?: owner?.let { getContext?.invoke(it) as? Context }
            ?: getApp?.invoke(null) as? Context ?: return false
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_FACE) && lowMemory?.invoke(null) != true
    }

    // Indexing, controller construction and asynchronous refresh may run outside
    // the fragment lifetime or off the main thread. Pin only a live page's choice.
    fun selected(owner: Any? = null, supplied: Any? = null) =
        enabled(Option.MultipleFaces) && runCatching { supports(owner, supplied) }.getOrDefault(false)
    fun multipleLayout() = pages.multiple { selected() } && faceLayoutCaller(Throwable().stackTrace)
    around(multiple) { call -> if (multipleLayout()) true else call.proceed() }
    around(alternate) { call -> if (multipleLayout()) false else call.proceed() }
    around(destroy) { call ->
        try { call.proceed() } finally { call.thisObject?.let(pages::leave) }
    }
    check(installed(multiple, alternate, destroy))
    for (method in create) around(method) { call ->
        val owner = call.thisObject ?: return@around call.proceed()
        pages.enter(owner) { selected(owner, call.getArg(0)) }
        try {
            call.proceed()
        } catch (failure: Throwable) {
            pages.leave(owner)
            throw failure
        }
    }
    // A previously opened single-face page must keep its existing controller keys.
    for (name in listOf("onStart", "onResume", "onPause")) fragment.declares(name, UNIT)?.let { event ->
        around(event) { call ->
            call.thisObject?.let { owner ->
                pages.enter(owner) {
                    runCatching {
                        val screen = getScreen?.invoke(owner) ?: return@runCatching selected(owner)
                        find.invoke(screen, "multiple_face_usage_category") != null && supports(owner, null)
                    }.getOrDefault(false)
                }
            }
            call.proceed()
        }
    }
    deoptimize(multiple)
    deoptimize(alternate)
    deopt(ENROLL, "updateView")
    for (name in faceControllers + FRAGMENT) bind("face layout callers $name") {
        val owner = type(name) ?: return@bind
        for (caller in listOf(owner) + owner.declaredClasses) {
            caller.declaredMethods.forEach(::deoptimize)
            caller.declaredConstructors.forEach { constructor ->
                bind("face layout $constructor") { api.deoptimize(constructor) }
            }
        }
    }
}
