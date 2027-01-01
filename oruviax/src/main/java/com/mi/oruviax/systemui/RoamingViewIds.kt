package com.mi.oruviax.systemui

import java.lang.ref.WeakReference

/** The same numbers can identify unrelated mobile views after a SystemUI update. */
internal class RoamingViewIds {
    class Entry(assets: Any, private val text: Int, val space: Int, val group: Int) {
        val source = WeakReference(assets)
        fun matches(id: Int) = text != 0 && text == id
    }

    @Volatile private var cached: Entry? = null

    // TextView.onDraw is a hot path. Keep name lookups off subsequent draws.
    inline fun forAssets(assets: Any, resolve: (String) -> Int): Entry {
        cached?.let { if (it.source.get() === assets) return it }
        return Entry(assets, resolve("mobile_roaming_text"), resolve("mobile_roaming_space"), resolve("mobile_group"))
            .also { cached = it }
    }
}
