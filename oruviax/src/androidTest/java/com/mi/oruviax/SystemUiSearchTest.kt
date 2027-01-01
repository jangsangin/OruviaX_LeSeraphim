package com.mi.oruviax

import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.ui.AppLanguage
import com.mi.oruviax.ui.SmartSearchIndex
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.systemui.SystemUiSearch
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SystemUiSearchTest {
    @Test fun localizedSizesAndSharedLabelsResolveToTheirOwnPages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val index = SmartSearchIndex(context)
        assertNull(SystemUiSearch.literal(context.resources, ""))
        assertNull(SystemUiSearch.literal(context.resources, "  "))
        val tiles = SystemUiSearch.variants.filter { it.titleArg != null }
        assertEquals(11, tiles.size)
        for (lang in AppLanguage.entries.filterNot { it == AppLanguage.System }) {
            val config = Configuration().apply { setLocale(Locale.forLanguageTag(lang.tag)) }
            val res = context.createConfigurationContext(config).resources
            for (tile in tiles) {
                val label = tile.label(res)
                assertTrue(label, label.contains(checkNotNull(tile.titleArg)))
                assertEquals(label, tile, SystemUiSearch.literal(res, label))
                assertTrue(label, tile in index.search(label))
            }
        }
        val examples = listOf(
            "侧边音量百分比颜色" to Page.SuSideVolumePercentageSettings,
            "brightness percentage color" to Page.SuPercentageSettings,
            "clock seconds" to Page.SuClock,
            "流体云黑名单" to Page.SuFluidCloud,
            "实时功耗" to Page.SuStatusBarPower,
        )
        for ((query, page) in examples) assertTrue(query, index.search(query).any { it.page == page })
    }
}
