package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Test

class HostReflectTest {
    @Test
    fun resolvesPrivateInheritedMethodAndPrimitiveParameter() {
        val fixture = ChildFixture()

        val result = HostReflect.callMethod(fixture, "combine", 7, "Hz")

        assertEquals("7Hz", result)
    }

    @Test
    fun resolvesMostSpecificOverload() {
        val fixture = ChildFixture()

        val result = HostReflect.callMethod(fixture, "describe", "OruviaX")

        assertEquals("string:OruviaX", result)
    }

    @Test
    fun readsAndWritesInheritedPrivateField() {
        val fixture = ChildFixture()

        HostReflect.setObjectField(fixture, "value", "changed")

        assertEquals("changed", HostReflect.getObjectField(fixture, "value"))
    }

    @Test fun cachedCandidatesKeepNullPrimitiveAndStaticDispatchSemantics() {
        val fixture = Overloads()
        repeat(50) {
            assertEquals("text", HostReflect.callMethod(fixture, "pick", "value"))
            assertEquals("number", HostReflect.callMethod(fixture, "pick", 4))
            assertEquals("object", HostReflect.callMethod(fixture, "pick", Any()))
            assertEquals("static", HostReflect.callStaticMethod(Overloads::class.java, "staticOnly", "value"))
            assertEquals("nullable", HostReflect.callMethod(fixture, "nullable", null))
            org.junit.Assert.assertThrows(NoSuchMethodException::class.java) {
                HostReflect.callMethod(fixture, "primitive", null)
            }
            org.junit.Assert.assertThrows(NoSuchMethodException::class.java) {
                HostReflect.callStaticMethod(Overloads::class.java, "pick", "value")
            }
        }
    }

    @Test fun constructorResolutionRetainsSpecificOverloads() {
        assertEquals("string", (HostReflect.newInstance(Constructed::class.java, "value") as Constructed).selected)
        assertEquals("number", (HostReflect.newInstance(Constructed::class.java, 1) as Constructed).selected)
    }

    @Suppress("UNUSED_PARAMETER")
    private class Overloads {
        fun pick(value: String) = "text"
        fun pick(value: Int) = "number"
        fun pick(value: Any) = "object"
        fun primitive(value: Int) = "int"
        fun nullable(value: String?) = "nullable"
        companion object { @JvmStatic fun staticOnly(value: String) = "static" }
    }
    @Suppress("UNUSED_PARAMETER")
    private class Constructed {
        val selected: String
        constructor(value: String) { selected = "string" }
        constructor(value: Int) { selected = "number" }
    }

    private open class ParentFixture {
        @Suppress("unused")
        private var value: String = "initial"

        @Suppress("unused")
        private fun combine(number: Int, suffix: String): String = "$number$suffix"

        @Suppress("unused")
        fun describe(value: Any): String = "any:$value"

        @Suppress("unused")
        fun describe(value: String): String = "string:$value"
    }

    private class ChildFixture : ParentFixture()
}
