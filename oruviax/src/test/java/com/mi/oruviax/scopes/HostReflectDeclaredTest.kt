package com.mi.oruviax.scopes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HostReflectDeclaredTest {
    open class Parent {
        fun inherited(): String = "parent"
    }

    class Child : Parent() {
        private fun declared(): String = "child"
    }

    @Test
    fun findsAndOpensDeclaredMethod() {
        val method = HostReflect.findDeclaredMethodExact(Child::class.java, "declared")
        assertEquals("child", method.invoke(Child()))
    }

    @Test
    fun doesNotSilentlyFallBackToParent() {
        assertThrows(NoSuchMethodException::class.java) {
            HostReflect.findDeclaredMethodExact(Child::class.java, "inherited")
        }
    }
}
