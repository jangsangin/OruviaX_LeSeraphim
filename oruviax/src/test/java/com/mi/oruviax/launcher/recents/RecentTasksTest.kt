package com.mi.oruviax.launcher.recents

import org.junit.Assert.*
import org.junit.Test

class RecentTasksTest {
    open class Task(open val packageName: String?)
    private class Broken : Task(null) {
        override val packageName: String? get() = error("recycled task")
    }
    private open class PairCard(val first: Task?, val second: Task?)
    private class Split(first: Task, second: Task) : PairCard(first, second)
    private val filter = RecentTaskPresentation(Task::class.java)
    private val hidden = setOf("org.demo.hidden")
    private val visibleTask = Task("org.demo.visible")
    private val hiddenTask = Task(hidden.single())

    @Test fun filterKeepsCacheOrderingUnknownRowsAndDuplicates() {
        val unknown = Any()
        val broken = Broken()
        val plain = PairCard(visibleTask, null)
        val original = arrayListOf(plain, unknown, hiddenTask, broken, null, plain, visibleTask)
        val copy = filter.filter(original, hidden)
        assertTrue(copy is ArrayList<*>)
        assertEquals(listOf(plain, unknown, broken, null, plain, visibleTask), copy)
        assertEquals(7, original.size)
        assertSame(hiddenTask, original[2])
        assertSame(original, filter.filter(original, emptySet()))
        assertSame(copy, filter.filter(copy, hidden))
    }

    @Test fun splitAndTemporaryCardsCheckBothMembersByExactPackage() {
        val visible = Task(hidden.single() + ".suffix")
        val input = listOf(Split(visibleTask, hiddenTask), Split(hiddenTask, visibleTask), visible)
        assertEquals(listOf(visible), filter.filter(input, hidden))
        assertTrue(filter.hiddenTask(hiddenTask, hidden))
        assertFalse(filter.hiddenTask(visible, hidden))
        assertFalse(filter.hiddenTask(null, hidden))
        assertFalse(filter.hiddenTask(Broken(), hidden))
    }

    open class ListBase {
        open fun copy(input: ArrayList<Task>) = input
        open fun panorama(): List<Task> = emptyList()
    }
    class Full : ListBase() {
        override fun copy(input: ArrayList<Task>) = input
        override fun panorama(): List<Task> = emptyList()
        fun unrelated(): List<Task> = emptyList()
    }
    class Minimal : ListBase() {
        override fun copy(input: ArrayList<Task>) = input
    }
    class Other : ListBase() {
        fun cache(input: ArrayList<Task>) = input
    }

    @Test fun multipleConcreteTaskListsAreResolvedSeparately() {
        fun names(owner: Class<*>) = recentTaskCopies(ListBase::class.java, owner).map { it.name }.toSet()
        assertEquals(setOf("copy", "panorama"), names(Full::class.java))
        assertEquals(setOf("copy"), names(Minimal::class.java))
        assertTrue(names(Other::class.java).isEmpty())
        assertTrue(names(ListBase::class.java).isEmpty())
    }

    class Old {
        fun W2(tasks: Array<Task>) = tasks.isNotEmpty()
    }
    class Modern {
        fun W2(tasks: Array<Task>) { fail("Void overload must not handle ${tasks.size} tasks") }
        fun X2(tasks: Array<Task>) = tasks.isNotEmpty()
    }
    class Unknown {
        fun W2(tasks: Array<Task>) = tasks.isNotEmpty()
        fun X2(tasks: Array<Task>) = tasks.isNotEmpty()
    }

    @Test fun runningGateRejectsVoidAndAmbiguousVariants() {
        val array = Array<Task>::class.java
        assertEquals("W2", recentStubGate(Old::class.java, array)?.name)
        assertEquals("X2", recentStubGate(Modern::class.java, array)?.name)
        assertNull(recentStubGate(Unknown::class.java, array))
        assertNull(recentStubGate(Modern::class.java, Array<String>::class.java))
    }

    object Flags {
        @JvmStatic fun isSupportAutoFocusToNextPageInOverviewState() = true
        @JvmStatic fun isSupportAutoFocusToNextPageInOverviewState(enabled: Boolean) = enabled
        @JvmStatic fun f1(enabled: Boolean) = enabled
        @JvmStatic fun f1() = true
        @JvmStatic fun f1(other: Int) = other == 0
        @JvmStatic fun b1(enabled: Boolean) = enabled
        @JvmStatic fun U0(enabled: Boolean) = enabled
        @JvmStatic fun U0() = true
    }

    @Test fun focusUsesOnlyTheCorrectFeatureOverloads() {
        val flags = Flags::class.java
        assertEquals(setOf(0, 1), recentFocusGates(flags).map { it.parameterCount }.toSet())
        for (name in listOf("f1", "b1", "U0")) {
            assertEquals(flags.getDeclaredMethod(name, java.lang.Boolean.TYPE), recentFocusGates(flags, name).single())
        }
        assertTrue(recentFocusGates(flags, "unknown").isEmpty())
    }

    @Test fun pressRespectsTwoDimensionalSlop() {
        val press = RecentIconPress(30f, 50f, 5)
        assertTrue(press.withinSlop(27f, 54f))
        assertFalse(press.withinSlop(34f, 54f))
        assertFalse(press.withinSlop(Float.NaN, 50f))
    }
}
