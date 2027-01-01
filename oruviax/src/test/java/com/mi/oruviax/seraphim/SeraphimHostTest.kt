package com.mi.oruviax.seraphim

import android.content.SharedPreferences
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** The framework is replaced by a list of callbacks that runs them the way libxposed does. */
class SeraphimHostTest {
    private class Framework {
        val hooks = linkedMapOf<Executable, XposedInterface.Hooker>()
        var refuse: String? = null

        val api = fake(XposedInterface::class.java) { name, args ->
            check(name == "hook" || name == "log" || name == "deoptimize") { name }
            if (name != "hook") return@fake name == "deoptimize"
            val member = args[0] as Executable
            lateinit var builder: XposedInterface.HookBuilder
            builder = fake(XposedInterface.HookBuilder::class.java) { step, given ->
                if (step != "intercept") return@fake builder
                if (member.name == refuse) throw IllegalArgumentException(member.name)
                hooks[member] = given[0] as XposedInterface.Hooker
                fake(XposedInterface.HookHandle::class.java) { action, _ -> if (action == "unhook") hooks.remove(member); null }
            }
            builder
        }

        /** Runs the hook of a one-argument method that answers with its argument. */
        fun run(name: String, argument: Any?): Any? {
            val (member, hooker) = hooks.entries.single { it.key.name == name }.toPair()
            return hooker.intercept(fake(XposedInterface.Chain::class.java) { step, given ->
                when (step) {
                    "getExecutable" -> member
                    "getThisObject" -> this
                    "getArgs" -> listOf(argument)
                    "getArg" -> argument
                    "proceed" -> if (given.isEmpty()) argument else (given[0] as Array<*>).single()
                    else -> error(step)
                }
            })
        }
    }

    @Suppress("unused") private class Target {
        fun first(value: String) = value
        fun second(value: String) = value
    }

    private val first = Target::class.java.getDeclaredMethod("first", String::class.java)
    private val second = Target::class.java.getDeclaredMethod("second", String::class.java)
    private val framework = Framework()
    private val values = mutableMapOf<String, Any?>()
    private val file = fake(SharedPreferences::class.java) { name, _ -> if (name == "getAll") values.toMap() else null }
    @Before fun logToTheFramework() = HookLog.attach(framework.api)

    private fun app() = SeraphimHost(framework.api, javaClass.classLoader!!, "host", file, null)
    private fun feature() = FeatureHost(app(), "feature", late = false)

    @Test fun editedArgumentsReachTheOriginalAndItsAnswerCanBeReplaced() {
        val host = feature()
        host.around(first) { call -> call.proceedReplacing(0 to "${call.getArg(0)}!") }
        host.around(second) { call -> listOf(call.proceed()) }
        assertEquals("a!", framework.run("first", "a"))
        assertEquals(listOf("a"), framework.run("second", "a"))
    }

    @Test fun failingObserversLeaveTheCallAlone() {
        val host = feature()
        host.before(first) { error("before") }
        host.after(second) { _, result -> error("after $result") }
        assertEquals("a", framework.run("first", "a"))
        assertEquals("a", framework.run("second", "a"))
    }

    @Test fun closingRemovesHooksAndResourcesNewestFirstEvenIfOneFails() {
        val host = feature()
        val order = mutableListOf<String>()
        host.around(first) { "changed" }
        val kept = framework.hooks.getValue(first)
        host.own { order += "old" }
        host.own { order += "broken"; error("cleanup") }
        host.own { order += "new" }
        assertThrows(IllegalStateException::class.java) { host.close() }
        assertEquals(listOf("new", "broken", "old"), order)
        assertTrue(framework.hooks.isEmpty())
        // A call that was already on its way when the switch was turned off.
        framework.hooks[first] = kept
        assertEquals("a", framework.run("first", "a"))
        host.own { order += "late" }
        assertEquals("late", order.last())
    }

    @Test fun hooksThatBelongTogetherAreAllBoundOrNone() {
        val host = feature()
        var released = false
        host.around(first) { "kept" }
        framework.refuse = "second"
        assertThrows(IllegalArgumentException::class.java) {
            host.together {
                host.own { released = true }
                host.around(second) { "half" }
            }
        }
        assertTrue(released)
        assertEquals(setOf<Executable>(first), framework.hooks.keys)
    }

    @Test fun groupsNeedTheirSwitchAndLeaveNothingBehindWhenTheyFail() {
        val app = app()
        app.group("off", SeraphimKeys.FreeFolder) { around(first) { null } }
        assertTrue(framework.hooks.isEmpty())
        values[SeraphimKeys.FreeFolder.key] = true
        val later = app()
        later.group("on", SeraphimKeys.FreeFolder) { around(first) { null } }
        assertEquals(setOf<Executable>(first), framework.hooks.keys)
        later.group("needs both", SeraphimKeys.FreeFolder, SeraphimKeys.Library) { around(second) { null } }
        later.group("broken", SeraphimKeys.FreeFolder) { around(second) { null }; error("target changed") }
        assertEquals(setOf<Executable>(first), framework.hooks.keys)
    }
}

private fun <T> fake(type: Class<T>, answer: (String, Array<Any?>) -> Any?): T =
    type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args -> answer(method.name, args ?: emptyArray()) })!!
