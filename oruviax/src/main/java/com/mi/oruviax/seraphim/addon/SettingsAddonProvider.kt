package com.mi.oruviax.seraphim.addon

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import android.util.Log
import com.mi.oruviax.R
import com.mi.oruviax.access.FrameworkState
import com.mi.oruviax.access.activation
import com.mi.oruviax.launcher.LauncherStatus
import com.mi.oruviax.launcher.launcherController
import com.mi.oruviax.launcher.rootSettings
import com.mi.oruviax.scopes.appSettingsStore
import com.mi.oruviax.seraphim.addon.SettingsAddonContract as C
import com.mi.oruviax.seraphim.seraphimStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Serves the add-on pages drawn inside the native Settings app; only Settings (and this app) may call it. */
class SettingsAddonProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val app = requireNotNull(context).applicationContext
        val uid = Binder.getCallingUid()
        if (uid != Process.myUid() && uid != app.packageManager.getPackageUid(C.SETTINGS_PACKAGE, 0))
            throw SecurityException("Only Settings may use the OruviaX add-on pages")
        val identity = Binder.clearCallingIdentity()
        try {
            // This is a binder thread. The stores live on the main thread, which stays free.
            return runBlocking {
                val ready = app.connectStores()
                when (method) {
                    C.METHOD_PAGE -> SettingsAddonPages.bundle(app, arg ?: C.PAGE_MAIN, ready)
                    C.METHOD_SET -> {
                        @Suppress("DEPRECATION")
                        change(app, arg ?: return@runBlocking null, extras?.get(C.VALUE))
                    }
                    C.METHOD_ACTION -> action(app, arg ?: return@runBlocking null)
                    else -> null
                }
            }
        } catch (error: Exception) {
            Log.w("SettingsAddon", "Provider $method($arg) failed", error)
            return result(false, null, refresh = true)
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    private suspend fun change(app: Context, key: String, value: Any?): Bundle {
        val before = SettingsAddonPages.page(app, key.substringBefore(SettingsAddonPages.SEPARATOR)) ?: return result(false, null, true)
        val edit = before.edits[key] ?: return result(false, null, refresh = true)
        val failures = app.failures()
        // A value the row doesn't offer is refused here, not only in the store.
        val message = withContext(Dispatchers.Main.immediate) { edit(value) }
        app.settle()
        val saved = message == null && app.failures() == failures
        val after = SettingsAddonPages.page(app, before.page)
        // Settings already shows the new value of this row. Ask it to redraw only if something else changed.
        val same = after != null && after.rows.map { it.withoutValue(key) } == before.rows.map { it.withoutValue(key) }
        return result(saved, message ?: if (saved) null else app.getString(R.string.launcher_sync_failed), refresh = !saved || !same)
    }

    private suspend fun action(app: Context, key: String): Bundle {
        val page = SettingsAddonPages.page(app, key.substringBefore(SettingsAddonPages.SEPARATOR))
        val run = page?.actions?.get(key) ?: return result(false, null, refresh = true)
        val failures = app.failures()
        val message = run()
        app.settle()
        return if (app.failures() == failures) result(true, message, refresh = true)
        else result(false, app.getString(R.string.launcher_sync_failed), refresh = true)
    }

    private fun result(ok: Boolean, message: String?, refresh: Boolean) = Bundle().apply {
        putBoolean(C.OK, ok)
        message?.let { putString(C.MESSAGE, it) }
        putBoolean(C.REFRESH, refresh)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = throw UnsupportedOperationException()
}

/** The row as it is before and after its own value changes. Colour and text rows show the value themselves. */
internal fun SettingsAddonRow.withoutValue(changed: String): SettingsAddonRow = when (this) {
    is SettingsAddonRow.Switch -> if (key == changed) copy(checked = false) else this
    is SettingsAddonRow.Choice -> if (key == changed) copy(selected = 0) else this
    is SettingsAddonRow.Slider -> if (key == changed) copy(value = 0) else this
    else -> this
}

private const val WAIT = 4_000L
// Settings waits for a page on its main thread, so a missing framework must not hold it for long.
private const val PAGE_WAIT = 1_500L

/**
 * Settings may have started this process for the call, so nothing is connected yet. Returns false
 * before the first setup in the app is finished: until then no setting may be changed.
 */
private suspend fun Context.connectStores(): Boolean = withContext(Dispatchers.Main.immediate) {
    val activation = activation
    if (!activation.completed) return@withContext false
    val access = activation.access
    if (!access.snapshot.value.ready) access.refreshAfterActivation()
    withTimeoutOrNull(PAGE_WAIT) { access.snapshot.first { it.framework is FrameworkState.Connected } }
    val apps = appSettingsStore
    val seraphim = seraphimStore
    val launcher = launcherController
    // Always, because the scope may have changed in LSPosed since the last page.
    apps.refresh()
    seraphim.refresh()
    if (!launcher.state.value.editable) launcher.refresh()
    settle(PAGE_WAIT)
    true
}

private suspend fun Context.settle(limit: Long = WAIT) {
    withTimeoutOrNull(limit) {
        appSettingsStore.state.first { it.loaded && !it.saving }
        seraphimStore.state.first { it.loaded && !it.saving }
        launcherController.state.first { it.status != LauncherStatus.Checking && it.status != LauncherStatus.Saving }
        rootSettings.left.state.first { !it.saving }
        rootSettings.layout.state.first { !it.saving }
        rootSettings.monitor.state.first { !it.saving }
    }
}

private fun Context.failures(): Int = appSettingsStore.state.value.failures + seraphimStore.state.value.failures +
    if (launcherController.state.value.status == LauncherStatus.Failed) 1 else 0
