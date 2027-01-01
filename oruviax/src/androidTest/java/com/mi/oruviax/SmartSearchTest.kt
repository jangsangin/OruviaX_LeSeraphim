package com.mi.oruviax

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.ui.*
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.update.UpdateSession
import java.util.Locale
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmartSearchTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val desk = "test_smart_search_desk"
    private val settings = "test_smart_search_style"
    private fun node(tag: String) = rule.onNodeWithTag(tag, true)
    private fun field() = rule.onNode(hasSetTextAction(), true)
    private fun result(id: Int) = node("smartFeature-$id")
    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @After fun cleanup() {
        rule.activity.deleteSharedPreferences(desk)
        rule.activity.deleteSharedPreferences(settings)
    }

    private fun open(style: UiStyle, focusSearch: Boolean = true) {
        val activity = rule.activity
        val updates by activity.viewModels<UpdateSession>()
        val store = AppearanceStore(activity.getSharedPreferences(settings, 0))
        store.save(Appearance(style = style))
        val storage = DeskStorage(activity, desk, preview = true)
        rule.runOnUiThread {
            activity.setContent {
                CompositionLocalProvider(LocalDeskStorage provides storage) {
                    OruviaX(activity.window, updates, store)
                }
            }
        }
        val label = activity.getString(R.string.tab_features)
        rule.onNode(hasContentDescription(label) or (hasText(label) and isSelectable())).performClick()
        if (focusSearch) field().performClick()
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("exportShots") != "1") return
        val image = rule.onRoot().captureToImage().asAndroidBitmap()
        rule.activity.testArtifact("$name.png").outputStream().use {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun materialDeskOpensTileAndKeepsSearchVisibleOnScroll() {
        open(UiStyle.MD3E, focusSearch = false)
        node("deskPlate-Camera").assertIsDisplayed().performTouchInput { click() }
        node("featurePreview-Camera").assertIsDisplayed()
        back()
        node("deskPlate-Camera").assertIsDisplayed()
        capture("material-desk")
        node("deskSurface").performTouchInput { swipeUp() }
        node("mainFeatureSearch").assertIsDisplayed()
        field().performClick()
        search("去广告", R.string.weather_remove_ads)
        back()
        node("deskSurface").assertIsDisplayed()
    }

    private fun search(query: String, id: Int) {
        field().performTextReplacement(query)
        rule.waitUntil(8000) { result(id).isDisplayed() }
        result(id).assert(hasText(rule.activity.getString(id)) or hasAnyDescendant(hasText(rule.activity.getString(id))))
    }

    private fun checkStyle(style: UiStyle) {
        open(style)
        search("去广告", R.string.weather_remove_ads)
        val normal = node("mainFeature-ThemeStore").assertIsDisplayed()
        result(R.string.theme_store_ads_title).assertDoesNotExist()
        result(R.string.browser_remove_ads_title).assertExists()
        val smartRows = rule.onAllNodes(SemanticsMatcher("smart search rows") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("smartFeature-") == true
        }, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(smartRows.size >= 2)
        val header = rule.onNodeWithText(rule.activity.getString(R.string.feature_smart_search, smartRows.size), true)
        header.assertIsDisplayed()
        assertTrue(normal.fetchSemanticsNode().boundsInRoot.bottom <= header.fetchSemanticsNode().boundsInRoot.top)
        assertTrue(header.fetchSemanticsNode().boundsInRoot.bottom <= result(R.string.weather_remove_ads).fetchSemanticsNode().boundsInRoot.top)
        capture("smart-search-$style")
        search("hide PiP in screenshots", R.string.hide_screenshot_floating_title)
        result(R.string.hide_screenshot_floating_title).performClick()
        node("featurePreview-Screenshot").assertIsDisplayed()
        node("searchAnchor-${R.string.hide_screenshot_floating_title}").assertIsDisplayed()
        back()
        field().assertTextEquals("hide PiP in screenshots")
        search("missing folder animation", R.string.launcher_folder_dissolve)
        result(R.string.launcher_folder_dissolve).performClick()
        rule.waitUntil(5000) { node("searchAnchor-${R.string.launcher_folder_dissolve}").isDisplayed() }
        back()
        field().assertTextEquals("missing folder animation")
        search("icons per row", R.string.launcher_custom_grid_columns)
        result(R.string.launcher_custom_grid_columns).performClick()
        rule.waitUntil(5000) {
            node("searchAnchor-${R.string.launcher_custom_grid_columns}").isDisplayed() ||
                node("searchAnchor-${R.string.launcher_custom_grid_title}").isDisplayed()
        }
        back()
        field().performTextReplacement("zzzzzzzzzz")
        rule.waitUntil(3000) { rule.onNodeWithText(rule.activity.getString(R.string.feature_search_empty)).isDisplayed() }
        result(R.string.launcher_folder_dissolve).assertDoesNotExist()
        assertEquals(
            listOf("icons per row", "missing folder animation", "hide PiP in screenshots"),
            DeskStorage(rule.activity, desk, preview = true).searchHistory,
        )
    }

    @Test fun couiResults() = checkStyle(UiStyle.COUI)
    @Test fun oruviaResults() = checkStyle(UiStyle.ORUVIA)
    @Test fun materialResults() = checkStyle(UiStyle.MD3E)

    private fun settingsSections(style: UiStyle) {
        open(style)
        field().performTextReplacement(rule.activity.getString(ONextBoxFeature.Settings.title))
        val entry = node("mainFeature-Settings")
        rule.waitUntil(5000) { entry.isDisplayed() }
        entry.performClick()
        val menu = node("settings-SettingsAppearance")
        rule.waitUntil(5000) { menu.isDisplayed() }
        capture("settings-$style")
        for (category in settingsCategories) {
            node("settings-${category.page.name}").performScrollTo().performClick()
            val title = category.groups.first().items.first().title
            val first = rule.onNodeWithText(rule.activity.getString(title), useUnmergedTree = true)
            rule.waitUntil(5000) { first.isDisplayed() }
            if (category.page == Page.SettingsAppearance) capture("settings-display-$style")
            back()
            rule.waitUntil(5000) { menu.isDisplayed() }
        }
        back()
        search("account scale", R.string.settings_account_size_percent)
        result(R.string.settings_account_size_percent).performClick()
        rule.waitUntil(5000) { node("searchAnchor-${R.string.settings_account_size_title}").isDisplayed() }
    }

    @Test fun settingsCoui() = settingsSections(UiStyle.COUI)
    @Test fun settingsOruvia() = settingsSections(UiStyle.ORUVIA)
    @Test fun settingsMaterial() = settingsSections(UiStyle.MD3E)

    private fun openAppCustomizations(style: UiStyle) {
        open(style)
        for ((query, title) in listOf(
            "result channels" to R.string.browser_replace_top_channel_title,
            "temporary nfc" to R.string.wallet_nfc,
            "wallet artwork" to R.string.wallet_art,
            "key font scale" to R.string.keyboard_key_font_scale_title,
        )) {
            search(query, title)
            result(title).performClick()
            rule.waitUntil(6000) { node("searchAnchor-$title").isDisplayed() }
            back()
            rule.waitUntil(5000) { field().isDisplayed() }
        }
    }

    @Test fun appCustomizationsCoui() = openAppCustomizations(UiStyle.COUI)
    @Test fun appCustomizationsOruvia() = openAppCustomizations(UiStyle.ORUVIA)
    @Test fun appCustomizationsMaterial() = openAppCustomizations(UiStyle.MD3E)

    @Test fun openEsimDiagnosticsFromSearch() {
        open(UiStyle.ORUVIA)
        search("EID", R.string.feature_group_esim_diagnostics)
        result(R.string.feature_group_esim_diagnostics).performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.feature_esim_diagnostics_refresh_title), true)
            .performScrollTo().assertIsDisplayed()
        back()
        field().assertTextEquals("EID")
    }

    @Test fun localizedCatalogueAndFallbackChains() {
        val rows = scopedSearchTargets() + launcherSmartTargets + com.mi.oruviax.seraphim.seraphimSearchTargets
        assertEquals(rows.size, smartTargetsByTitle.size)
        assertFalse(Page.LauncherMotion.available)
        assertFalse(Page.SideKey.available)
        assertTrue(rows.all { it.page.available })
        assertNull(searchTarget(R.string.launcher_ios_motion_title))
        assertNull(searchTarget(R.string.launcher_ios_shape_group))
        assertNull(searchTarget(R.string.side_key_title))
        assertEquals(featureOptionTitles().values.flatten().map { it.first }.toSet(), scopedSearchTerms.keys)
        for (target in rows) {
            assertTrue(target.aliases.isNotBlank())
            val visited = mutableSetOf<Int>()
            var row = target
            while (row.parent != null) {
                assertTrue("Cyclic search target $target", visited.add(row.title))
                row = smartTargetsByTitle.getValue(checkNotNull(row.parent))
                assertEquals(target.page, row.page)
            }
        }
        val index = SmartSearchIndex(rule.activity)
        val missing = mutableListOf<String>()
        val start = System.nanoTime()
        for (lang in AppLanguage.entries.filterNot { it == AppLanguage.System }) {
            val config = Configuration().apply { setLocale(Locale.forLanguageTag(lang.tag)) }
            val resources = rule.activity.createConfigurationContext(config).resources
            assertTrue(resources.getString(R.string.feature_smart_search, 3).contains("3"))
            for (row in rows) {
                val text = resources.getString(row.title)
                if (index.search(text).none { it.title == row.title }) missing.add("${lang.tag} $text")
            }
        }
        val elapsed = (System.nanoTime() - start) / 1000000
        InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
            putString(android.app.Instrumentation.REPORT_KEY_STREAMRESULT,
                "\n${rows.size} targets, all supported locales in $elapsed ms\n")
        })
        assertTrue("Missing titles $missing", missing.isEmpty())
    }

    @Test fun spokenQueriesSynonymsSpellingAndRanking() {
        val index = SmartSearchIndex(rule.activity)
        val cases = mapOf(
            "主题商店老是弹广告" to R.string.theme_store_ads_title,
            "右上角手机壳" to R.string.theme_store_ads_title,
            "天气去广告" to R.string.weather_remove_ads,
            "weather ads" to R.string.weather_remove_ads,
            "天气老是跳转浏览器" to R.string.weather_block_browser,
            "截图不要截到画中画" to R.string.hide_screenshot_floating_title,
            "桌面图标那个小公文包" to R.string.launcher_hide_work_badge,
            "电池实际容量怎么算" to R.string.battery_show_calculated_health_title,
            "不想收到系统更新" to R.string.ota_block_system_title,
            "桌面文件夹散开没动画" to R.string.launcher_folder_dissolve,
            "隱藏分身角標" to R.string.launcher_hide_clone_badge,
            "briefcaes" to R.string.launcher_hide_work_badge,
            "實際容量" to R.string.battery_show_calculated_health_title,
            "esim diagnostics" to R.string.feature_group_esim_diagnostics,
            "gongwenbao" to R.string.launcher_hide_work_badge,
            "jszmbj" to R.string.feature_launcher_layout_unlock_title,
            "com.coloros.weather2" to ONextBoxFeature.Weather.title,
            "calculated capacity" to R.string.battery_show_calculated_health_title,
            "chup man hinh" to ONextBoxFeature.Screenshot.title,
        )
        val failures = cases.mapNotNull { (phrase, id) ->
            val result = index.search(phrase)
            if (result.firstOrNull()?.title == id) null else "$phrase => ${result.take(3).map { rule.activity.getString(it.title) }}"
        }
        assertTrue("Wrong top result $failures", failures.isEmpty())
        for (query in listOf("remove ads", "remove advertisements", "开屏广告", "quang cao", "広告", "광고", "реклама")) {
            val ads = index.search(query).map { it.title }
            assertTrue(query, ads.containsAll(listOf(R.string.theme_store_ads_title, R.string.weather_remove_ads)))
        }
        assertEquals(listOf(R.string.weather_block_browser), index.search("weather browser").map { it.title })
        assertTrue(index.search("weather humidity").isEmpty())
        assertEquals(3, index.search("隐藏角标").count { it.title in listOf(
            R.string.launcher_hide_work_badge, R.string.launcher_hide_clone_badge, R.string.launcher_hide_shortcut_badge,
        ) })
        for (phrase in listOf("", "  ", "?", "12345678901234567890", "notipanel", "z".repeat(500)))
            assertTrue(phrase, index.search(phrase).isEmpty())
    }
}
