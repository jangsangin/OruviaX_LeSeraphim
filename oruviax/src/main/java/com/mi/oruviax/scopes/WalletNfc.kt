package com.mi.oruviax.scopes

import android.app.Activity
import android.app.Application
import android.content.ContentProviderClient
import android.content.Context
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.UserManager
import com.highcapable.yukihookapi.hook.factory.preferences
import com.mi.oruviax.access.activation
import com.mi.oruviax.diagnostics.DiagnosticData
import java.util.IdentityHashMap
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal fun walletWorker() = ScheduledThreadPoolExecutor(1).apply {
    setKeepAliveTime(15, TimeUnit.SECONDS)
    allowCoreThreadTimeOut(true)
    removeOnCancelPolicy = true
}

/** The process-local lifecycle callback still releases a swipe when feature hooks are paused. */
internal class WalletSwipeSessions {
    private val sessions = IdentityHashMap<Activity, Swipe>()
    private val worker = walletWorker()

    fun install(host: AppHost) {
        val main = Handler(Looper.getMainLooper())
        host.onOptionChange(Option.WalletNfc) { enabled ->
            if (!enabled) main.post { sessions.keys.toList().forEach(::leave) }
        }
        host.after(host.exact(WALLET_SWIPE, "onResume", UNIT)) { call, _ ->
            val activity = call.thisObject as Activity
            if (host.enabled(Option.WalletNfc) && !activity.isFinishing && !activity.isDestroyed &&
                activity !in sessions) {
                val swipe = Swipe()
                activity.registerActivityLifecycleCallbacks(swipe)
                sessions[activity] = swipe
                val resolver = activity.applicationContext.contentResolver
                worker.execute {
                    try {
                        if (swipe.closed || DiagnosticData.paused || !host.enabled(Option.WalletNfc)) return@execute
                        val client = resolver.acquireContentProviderClient(WalletCardCatalog.uri) ?: return@execute
                        try {
                            if (client.call(WalletCardCatalog.ENTER, null, swipe.token) != null) swipe.client = client
                        } finally {
                            if (swipe.client == null) client.close()
                        }
                    } catch (failure: Exception) {
                        DiagnosticData.trace("Wallet", "NFC session unavailable (${failure.javaClass.simpleName})")
                        // A lost reply can still mean that the provider acquired this token.
                        swipe.releaseVia(resolver)
                    }
                }
            }
        }
    }

    private fun leave(activity: Activity) {
        val swipe = sessions.remove(activity) ?: return
        swipe.closed = true
        activity.unregisterActivityLifecycleCallbacks(swipe)
        val resolver = activity.applicationContext.contentResolver
        worker.execute {
            try {
                swipe.client?.use { it.call(WalletCardCatalog.LEAVE, null, swipe.token) }
            } catch (_: Exception) {
                swipe.releaseVia(resolver)
            } finally {
                swipe.client = null
            }
        }
    }

    private inner class Swipe : Application.ActivityLifecycleCallbacks {
        val token = Bundle().apply { putBinder("session", Binder()) }
        var client: ContentProviderClient? = null // only on worker
        @Volatile var closed = false
        fun releaseVia(resolver: android.content.ContentResolver) {
            try {
                resolver.call(WalletCardCatalog.uri, WalletCardCatalog.LEAVE, null, token)
            } catch (failure: Exception) {
                DiagnosticData.trace("Wallet", "NFC session ended without reply (${failure.javaClass.simpleName})")
            }
        }
        override fun onActivityStopped(activity: Activity) = leave(activity)
        override fun onActivityDestroyed(activity: Activity) = leave(activity)
        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    }
}

internal class WalletNfcState {
    private var active = false
    var changedHere = false
        private set

    /** Unknown states, pre-existing NFC and failed enables never acquire restoration rights. */
    fun reconcile(hasOwner: Boolean, status: () -> String?, change: (Boolean) -> Boolean) {
        if (hasOwner) {
            if (!active && !changedHere && status()?.trim().equals("Nfc is disabled", ignoreCase = true))
                changedHere = change(true)
            active = true
        } else {
            active = false
            if (changedHere && change(false)) changedHere = false
        }
    }
}

/** Only a verified wallet swipe can take a lease. All shell operations are fixed and serialized. */
internal class WalletNfcLeases(private val app: Context) {
    private val worker = walletWorker()
    private val owners = mutableMapOf<IBinder, IBinder.DeathRecipient>()
    private val state = WalletNfcState()

    private fun permitted(): Boolean = runCatching {
        val users = checkNotNull(app.getSystemService(UserManager::class.java))
        app.activation.completed && !DiagnosticData.paused && users.isUserForeground && !users.isProfile &&
            Option.WalletNfc.read(app.preferences(APP_GROUP).all()) == 1
    }.getOrDefault(false)

    @Synchronized fun acquire(token: IBinder): Boolean {
        if (token in owners) return true
        if (owners.size >= 8 || !token.isBinderAlive || !permitted()) return false
        val death = IBinder.DeathRecipient { release(token) }
        if (runCatching { token.linkToDeath(death, 0) }.isFailure) return false
        owners[token] = death
        if (owners.size == 1) worker.execute { reconcile() }
        return true
    }

    @Synchronized fun release(token: IBinder) {
        val death = owners.remove(token) ?: return
        try {
            token.unlinkToDeath(death, 0)
        } catch (_: NoSuchElementException) {
            // A concurrent binder death has already removed the link.
        }
        if (owners.isEmpty()) worker.execute { reconcile() }
    }

    @Synchronized private fun occupied() = owners.isNotEmpty()

    private fun reconcile(retry: Boolean = true) {
        val active = occupied()
        state.reconcile(active, { command("status") }) { on ->
            if (on) occupied() && permitted() && command("enable-nfc") != null
            else !occupied() && command("disable-nfc") != null
        }
        if (retry && !active && state.changedHere) worker.schedule({ reconcile(false) }, 1, TimeUnit.SECONDS)
    }

    private fun command(action: String): String? = runCatching {
        require(action == "status" || action == "enable-nfc" || action == "disable-nfc")
        val user = app.applicationInfo.uid / 100_000
        val script = "[ \"\$(/system/bin/id -u)\" = 0 ] && " +
            "[ \"\$(/system/bin/am get-current-user)\" = $user ] && /system/bin/cmd nfc $action"
        val process = ProcessBuilder("su", "-c", script).start()
        try {
            process.outputStream.close()
            if (process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0)
                process.inputStream.bufferedReader().use { it.readText().trim() } else null
        } finally {
            if (process.isAlive) process.destroyForcibly()
            process.inputStream.close()
            process.errorStream.close()
        }
    }.getOrNull()
}
