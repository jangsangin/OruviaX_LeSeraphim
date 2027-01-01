package com.mi.oruviax.scopes

import android.content.ComponentName
import android.content.Context
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.IInterface
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import android.provider.Settings
import com.mi.oruviax.launcher.icons.methodsNamed
import com.mi.oruviax.seraphim.compat.ModernReflect
import java.lang.reflect.Method
import java.lang.reflect.Proxy

private const val CALLBACK = "com.android.internal.app.IVoiceInteractionSessionShowCallback"
private const val SHOW_TIMEOUT = 5_000L
private const val BIND_TIMEOUT = 2_000L

/** The Google app sometimes keeps its session but never shows it. One attempt is made with a new connection.
 * The selected assistant and the Google app itself stay as they are. Everything here runs on the main thread. */
internal class AssistantSessions(private val app: AppHost) {
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val replaying = ThreadLocal<Boolean>()
    private var pending: Attempt? = null

    fun install(host: SharedHost, stub: Class<*>) {
        val switches = arrayOf(Option.AssistantPower, Option.AssistantCircle)
        val show = stub.methodsNamed("showSessionForActiveService").filter { it.parameterCount == 5 }
        check(show.isNotEmpty())
        for (method in show) host.guarded(method, *switches) { call ->
            val attempt = if (replaying.get() == true) null else runCatching { prepare(call.thisObject, method, call.args.toTypedArray()) }
                .onFailure { app.note("assistant session left to the system", it) }.getOrNull()
            if (attempt == null) return@guarded call.proceed()
            handler.post { arm(attempt) }
            val shown = try { call.proceed(attempt.args) } catch (failure: Throwable) {
                handler.post { cancel(attempt) }
                throw failure
            }
            if (shown != true) attempt.answer(false)
            shown
        }
        host.named("com.android.server.voiceinteraction.VoiceInteractionManagerServiceImpl", "showSessionLocked", *switches) { call ->
            host.bind("assistant corner session") { renewCorner(call.thisObject, call.args.firstOrNull() as? Bundle) }
            call.proceed()
        }
        host.bind("assistant session end") {
            host.named(stub.name, "hideCurrentSession", *switches) { call -> handler.post { cancel(pending) }; call.proceed() }
            for (name in listOf("hideSessionFromSession", "finish")) host.named(stub.name, name, *switches) { call ->
                val token = call.args.firstOrNull()
                if (token != null && token == activeToken(call.thisObject)) handler.post { cancel(pending) }
                call.proceed()
            }
        }
    }

    private fun read(owner: Any?, name: String): Any? = owner?.let { runCatching { ModernReflect.getObjectField(it, name) }.getOrNull() }
    private fun component(stub: Any?) = read(read(stub, "mImpl"), "mComponent") as? ComponentName
    private fun activeToken(stub: Any?) = stub?.let { synchronized(it) { read(read(read(it, "mImpl"), "mActiveSession"), "mToken") } }
    private fun wanted(source: Int) = source == FROM_POWER && app.enabled(Option.AssistantPower) ||
        source == FROM_CORNER && app.enabled(Option.AssistantCircle)

    private fun prepare(stub: Any?, method: Method, args: Array<Any?>): Attempt? {
        handler.post { cancel(pending) }
        val bundle = args[0] as? Bundle
        // A caller that waits for the result itself keeps its own callback.
        if (stub == null || bundle == null || args[3] != null || !wanted(bundle.getInt(INVOKE, 0))) return null
        val service = component(stub)?.takeIf { it.packageName == Hosts.Google } ?: return null
        val user = read(stub, "mCurUser") as? Int ?: return null
        return Attempt(stub, method, args, service, user, 0)
    }

    private fun renewCorner(impl: Any?, bundle: Bundle?) {
        if (bundle?.getInt(INVOKE, 0) != FROM_CORNER || !wanted(FROM_CORNER)) return
        if ((read(impl, "mComponent") as? ComponentName)?.packageName != Hosts.Google) return
        val stub = read(impl, "mServiceStub") ?: return
        synchronized(stub) {
            val token = read(read(impl, "mActiveSession"), "mToken") as? IBinder ?: return
            ModernReflect.callMethod(impl, "finishLocked", token, false)
        }
    }

    private fun arm(attempt: Attempt) {
        cancel(pending)
        if (attempt.done) return
        pending = attempt
        handler.postDelayed(attempt.timeout, SHOW_TIMEOUT)
    }

    private fun cancel(attempt: Attempt?) {
        attempt ?: return
        attempt.done = true
        handler.removeCallbacks(attempt.timeout)
        if (pending === attempt) pending = null
    }

    private fun finish(attempt: Attempt, shown: Boolean) {
        if (attempt.done) return
        val current = pending === attempt
        cancel(attempt)
        when {
            !current -> Unit
            shown -> if (attempt.retry > 0) app.note("assistant session recovered")
            attempt.retry == 0 -> recover(attempt)
            else -> app.note("assistant did not show after a new connection")
        }
    }

    private fun selected(attempt: Attempt) = runCatching {
        synchronized(attempt.stub) {
            val context = read(read(attempt.stub, "mImpl"), "mContext") as Context
            val chosen = ModernReflect.callStaticMethod(Settings.Secure::class.java, "getStringForUser",
                context.contentResolver, AssistantChoice.SERVICE, attempt.user) as? String
            wanted(attempt.source) && read(attempt.stub, "mCurUser") == attempt.user && component(attempt.stub) == attempt.service &&
                chosen?.let(ComponentName::unflattenFromString) == attempt.service && read(attempt.stub, "mTemporarilyDisabled") != true
        }
    }.getOrDefault(false)

    private fun recover(attempt: Attempt) {
        if (!selected(attempt)) return
        pending = attempt
        app.note("assistant did not answer, connecting again")
        asCaller { synchronized(attempt.stub) { ModernReflect.callMethod(attempt.stub, "switchImplementationIfNeeded", true) } }
            .onFailure { app.note("assistant connection failed", it); pending = null }
            .onSuccess { retry(attempt, SystemClock.uptimeMillis() + BIND_TIMEOUT) }
    }

    private fun retry(attempt: Attempt, deadline: Long) {
        if (pending !== attempt) return
        pending = null
        if (!selected(attempt)) return
        if (synchronized(attempt.stub) { read(read(attempt.stub, "mImpl"), "mService") } == null) {
            if (SystemClock.uptimeMillis() >= deadline) return app.note("assistant did not connect in time")
            pending = attempt
            handler.postDelayed({ retry(attempt, deadline) }, 100)
            return
        }
        val args = attempt.args.copyOf()
        args[0] = Bundle(args[0] as Bundle).apply { putLong("invocation_time_ms", SystemClock.elapsedRealtime()) }
        val next = Attempt(attempt.stub, attempt.method, args, attempt.service, attempt.user, 1)
        arm(next)
        replaying.during(true) { asCaller { next.method.apply { isAccessible = true }.invoke(next.stub, *next.args) } }
            .onSuccess { if (it != true) next.answer(false) }
            .onFailure { app.note("assistant retry failed", it); cancel(next) }
    }

    private fun <T> asCaller(block: () -> T): Result<T> {
        val identity = Binder.clearCallingIdentity()
        return try { runCatching(block) } finally { Binder.restoreCallingIdentity(identity) }
    }

    private inner class Attempt(val stub: Any, val method: Method, request: Array<Any?>, val service: ComponentName, val user: Int, val retry: Int) {
        val source = (request[0] as Bundle).getInt(INVOKE, 0)
        var done = false
        val timeout = Runnable { finish(this, false) }
        fun answer(shown: Boolean) { handler.post { finish(this, shown) } }
        val args: Array<Any?> = request.copyOf().also {
            it[0] = Bundle(request[0] as Bundle)
            it[3] = callback(method.parameterTypes[3], ::answer)
        }
    }

    private fun callback(type: Class<*>, answer: (Boolean) -> Unit): Any {
        val stub = Class.forName("$CALLBACK\$Stub", false, type.classLoader)
        fun code(name: String) = stub.getDeclaredField("TRANSACTION_$name").apply { isAccessible = true }.getInt(null)
        val shown = code("onShown")
        val failed = code("onFailed")
        val binder = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code != shown && code != failed) return super.onTransact(code, data, reply, flags)
                data.enforceInterface(CALLBACK)
                answer(code == shown)
                return true
            }
        }
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            when (method.name) {
                "asBinder" -> binder
                "onShown" -> answer(true)
                "onFailed" -> answer(false)
                "toString" -> "OruviaX assistant callback"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.firstOrNull()
                else -> null
            }
        }.also { binder.attachInterface(it as IInterface, CALLBACK) }
    }
}
