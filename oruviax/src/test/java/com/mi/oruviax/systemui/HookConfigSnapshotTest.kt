package com.mi.oruviax.systemui

import com.mi.oruviax.systemui.compat.HookConfigSnapshot
import com.mi.oruviax.systemui.compat.MODERN_PREFERENCES_READY_KEY
import org.junit.Assert.*
import org.junit.Test

class HookConfigSnapshotTest {
    @Test fun repeatedPublicationsKeepIdentityAndNeverExposeMutableProviderData() {
        val snapshot = HookConfigSnapshot
        val pending = mapOf(MODERN_PREFERENCES_READY_KEY to false)
        try {
            val apps = mutableSetOf("example.one")
            val source = mutableMapOf<String, Any>("apps" to apps, "clock" to true)
            snapshot.publish(source)
            val first = snapshot.identity
            assertNotNull(first)
            snapshot.publish(source.toMap())
            assertSame(first, snapshot.identity)
            apps.add("example.two")
            source.remove("clock")
            assertEquals(setOf("example.one"), snapshot.stringSet("apps", emptySet()))
            assertEquals(true, snapshot.boolean("clock", false))
            snapshot.publish(source)
            assertNotSame(first, snapshot.identity)
            assertEquals(apps, snapshot.stringSet("apps", emptySet()))
            assertEquals(false, snapshot.boolean("clock", false))
            snapshot.publish(pending)
            assertFalse(snapshot.isAvailable)
            snapshot.publish(emptyMap<String, Any>(), cleared = true)
            assertTrue(snapshot.isAvailable)
            assertFalse(snapshot.contains("apps"))
        } finally {
            snapshot.publish(pending)
        }
    }
}
