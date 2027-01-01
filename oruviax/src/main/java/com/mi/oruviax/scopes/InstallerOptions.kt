package com.mi.oruviax.scopes

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.launcher.icons.slot

internal const val APK_TYPE = "application/vnd.android.package-archive"

internal object InstallerRoute {
    private const val INSTALL = "android.intent.action.INSTALL_PACKAGE"
    private const val CONFIRM = "android.content.pm.action.CONFIRM_INSTALL"
    private val removals = setOf(Intent.ACTION_DELETE, "android.intent.action.UNINSTALL_PACKAGE")
    private val archives = Regex(".*\\.(apk|apks|xapk|apkm|apk\\.\\d+)", RegexOption.IGNORE_CASE)
    /** What ColorOS and Google name the stock installer, for senders that address it directly. */
    val system = setOf("com.android.packageinstaller", "com.google.android.packageinstaller")

    fun isArchive(name: String?) = archives.matches(name.orEmpty().substringBefore('?').substringBefore('#'))

    fun accepts(action: String?, type: String?, uri: String?, component: String?, config: InstallerConfig, name: String? = null): Boolean {
        if (component != null && (!config.interceptSystem || component !in system && component != config.systemPackage)) return false
        return when (action) {
            in removals -> config.uninstall && uri?.startsWith("package:") == true
            CONFIRM -> config.session
            INSTALL -> true
            Intent.ACTION_VIEW -> {
                val content = uri?.startsWith("content://") == true
                if (uri != null && !content && !uri.startsWith("file://")) false
                else type == APK_TYPE || isArchive(uri) || content && isArchive(name)
            }
            else -> false
        }
    }

    /** Null keeps the original request. [context] is given only inside the calling app. */
    fun redirect(original: Intent, resolved: String?, context: Context?, config: InstallerConfig): Intent? {
        val target = config.targetPackage
        val component = original.component?.packageName
        if (!config.enabled || target.isEmpty() || component == target || original.`package` == target) return null
        fun accepts(name: String? = null) =
            accepts(original.action, original.type ?: resolved, original.dataString, component, config, name)
        if (!accepts()) {
            // A provider is asked for the file name only in the calling app, never under the system's activity lock.
            val uri = original.data?.takeIf { it.scheme == "content" && original.action == Intent.ACTION_VIEW }
            if (context == null || uri == null || component != null && component !in system && component != config.systemPackage) return null
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst() && it.columnCount > 0) it.getString(0) else null
                }
            }.getOrNull()
            if (!accepts(name)) return null
        }
        return Intent(original).apply {
            selector = null
            setComponent(null)
            `package` = target
            if (type == null && resolved != null) setDataAndType(data, resolved)
            if (action == INSTALL) action = Intent.ACTION_VIEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (action !in removals) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

internal fun AppHost.installerRouting() {
    // The file manager options redirect requests in the same method.
    val host = SharedHost(this)
    group("installer routing", Option.InstallerRedirect) {
        val starter = require("com.android.server.wm.ActivityStarter")
        val request = starter.slot("mRequest")
        host.guarded(checkNotNull(starter.declares("execute", INT)), Option.InstallerRedirect) { call ->
            runCatching {
                val current = checkNotNull(request.get(call.thisObject))
                fun slot(name: String) = current.javaClass.slot(name)
                val intent = slot("intent")
                val type = slot("resolvedType")
                val next = (intent.get(current) as? Intent)?.let {
                    InstallerRoute.redirect(it, type.get(current) as? String, null, prefs.installer)
                }
                if (next != null) {
                    // The caller and its file permissions stay. Only the receiver is looked up again.
                    val cleared = listOf("activityInfo", "resolveInfo", "intentGrants").map(::slot)
                    intent.set(current, next)
                    type.set(current, next.type)
                    cleared.forEach { it.set(current, null) }
                    note("${next.action} sent to ${next.`package`}")
                }
            }.onFailure { note("installer request left unchanged", it) }
            call.proceed()
        }
    }
    group("default installer policy", Option.InstallerRedirect) {
        val targets = require("com.android.server.pm.OplusDefaultAppPolicyManager").methodsNamed("isDefaultAppEnabled")
            .filter { it.returnType == BOOL }
        check(targets.isNotEmpty())
        for (target in targets) guarded(target, Option.InstallerRedirect) { call ->
            if (prefs.installer.removeDefaultPolicy) false else call.proceed()
        }
    }
}

/** In each app of the scope: here a content file can be asked for its name before the request leaves. */
internal fun AppHost.installerCalls() = group("installer requests", Option.InstallerRedirect) {
    val targets = Instrumentation::class.java.methodsNamed("execStartActivity").filter { Intent::class.java in it.parameterTypes }
    for (target in targets) {
        val index = target.parameterTypes.indexOf(Intent::class.java)
        guarded(target, Option.InstallerRedirect) { call ->
            val next = runCatching {
                (call.getArg(index) as? Intent)?.let { InstallerRoute.redirect(it, null, call.args.firstOrNull() as? Context, prefs.installer) }
            }.getOrNull()
            if (next == null) call.proceed() else call.proceed(call.args.toTypedArray().also { it[index] = next })
        }
    }
}
