package com.mi.oruviax

import android.view.KeyEvent
import android.window.SplashScreenView
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.core.view.allViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.ui.*
import com.mi.oruviax.ui.donation.DonationContent
import com.mi.oruviax.ui.donation.DonationPage
import com.mi.oruviax.ui.donation.DonationRecord
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.navigation.Pages
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AboutPagesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun open(name: String) {
        rule.onNodeWithTag("mainPages").performTouchInput { swipeLeft() }
        rule.onNodeWithText("组件展示").assertDoesNotExist()
        rule.onNode(hasText(name) and hasClickAction()).scrollAboveBar(rule).performClick()
    }

    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @Test fun holidaysAndSeasonsOpensBelowDisplayAndReturnsToSettings() {
        val display = rule.activity.getString(R.string.display_theme)
        val holidays = rule.activity.getString(R.string.holidays_and_seasons)
        open(rule.activity.getString(R.string.app_settings))
        val appearance = rule.onNodeWithText(display).assertIsDisplayed().assertHasClickAction()
        val entry = rule.onNodeWithText(holidays).assertIsDisplayed().assertHasClickAction()
        check(entry.fetchSemanticsNode().positionInRoot.y > appearance.fetchSemanticsNode().positionInRoot.y)
        for (label in listOf("Oruvia UI", rule.activity.getString(R.string.coui_label), "MD3E")) {
            rule.onNodeWithText(label).assertDoesNotExist()
        }
        entry.performClick()
        rule.onNodeWithText(holidays).assertIsDisplayed()
        appearance.assertDoesNotExist()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.back)).performClick()
        entry.assertIsDisplayed()
        appearance.performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.ui_style)).assertIsDisplayed()
    }

    @Test fun aboutKeepsItsCollapsedHeaderAcrossTabsRecreationAndDetailReturn() {
        val pager = rule.onNodeWithTag("mainPages")
        pager.performTouchInput { swipeLeft() }
        val page = rule.onNodeWithTag("main-About").assertIsDisplayed()
        val settings = rule.onNodeWithText(rule.activity.getString(R.string.app_settings))
        fun settingsY() = settings.fetchSemanticsNode().positionInRoot.y
        val expanded = settingsY()
        val density = page.fetchSemanticsNode().layoutInfo.density.density
        page.performTouchInput { swipeUp() }
        val collapsed = settingsY()
        check(expanded - collapsed > 55f * density)
        pager.performTouchInput { swipeRight() }
        rule.onNodeWithTag("main-Home").assertIsDisplayed()
        pager.performTouchInput { swipeLeft() }
        assertEquals(collapsed, settingsY(), 2f)
        rule.activityRule.scenario.recreate()
        rule.onNodeWithTag("main-About").assertIsDisplayed()
        assertEquals(collapsed, settingsY(), 2f)
        settings.performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.setting_app_language)).assertIsDisplayed()
        rule.onNodeWithText(rule.activity.getString(R.string.display_theme)).assertIsDisplayed()
        back()
        assertEquals(collapsed, settingsY(), 2f)
        // Start in the list. The fixed status/title area intercepts touches above it.
        page.performTouchInput { swipeDown(startY = height * .30f) }
        assertEquals(expanded, settingsY(), 2f)
    }

    private fun showAbout(style: UiStyle, links: UriHandler? = null, clipboard: Clipboard? = null) {
        rule.runOnUiThread {
            rule.activity.setContent {
                val kit = style.kit
                CompositionLocalProvider(
                    LocalAppearance provides Appearance(style = style),
                    LocalUriHandler provides (links ?: LocalUriHandler.current),
                    LocalClipboard provides (clipboard ?: LocalClipboard.current),
                ) {
                    kit.Theme(dark = style == UiStyle.COUI, accent = Accent.Default) {
                        CompositionLocalProvider(LocalPalette provides kit.palette) {
                            kit.Pages(Page.AppSettings) { page, navigate, pop ->
                                when (page) {
                                    Page.Contributors -> ContributorsPage(kit, pop)
                                    Page.ChannelsAndGroups -> ChannelsAndGroupsPage(kit, pop)
                                    Page.Donation -> DonationPage(kit, pop)
                                    Page.References -> ReferencesPage(kit, navigate, pop)
                                    Page.Agreements -> AgreementsPage(kit, pop)
                                    Page.ONextBoxSnapshot -> ONextBoxSnapshotPage(kit, pop)
                                    else -> kit.Frame("关于", null, {}, {}) { padding ->
                                        kit.PageColumn(padding) { AboutContent(kit, navigate) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun versionPressIncludesBothMarginsAndStillTogglesDetailsOnFiveTaps() {
        rule.waitUntil(5000) {
            rule.runOnUiThread { rule.activity.window.decorView.allViews.none { it is SplashScreenView } }
        }
        val label = rule.activity.getString(R.string.about_version, BuildConfig.VERSION_NAME)
        check(BuildConfig.APP_BUILD_TIMESTAMP > 0L)
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC+8'", Locale.ROOT)
            .withZone(ZoneId.of("Asia/Shanghai")).format(Instant.ofEpochMilli(BuildConfig.APP_BUILD_TIMESTAMP))
        val details = listOf(
            "${rule.activity.getString(R.string.info_version)}: ${BuildConfig.VERSION_NAME} (${BuildConfig.APP_VERSION_CODE_LABEL})",
            "${rule.activity.getString(R.string.build_type)}: ${BuildConfig.BUILD_TYPE}",
            "${rule.activity.getString(R.string.info_package_name)}: ${rule.activity.packageName}",
            "${rule.activity.getString(R.string.about_detail_build_time)}: $time",
            "${rule.activity.getString(R.string.about_detail_build_timestamp)}: ${BuildConfig.APP_BUILD_TIMESTAMP}",
            "YukiHookAPI: ${BuildConfig.YUKIHOOK_VERSION}",
            "libxposed API: ${BuildConfig.LIBXPOSED_API_VERSION}",
        )
        for (style in UiStyle.entries) {
            showAbout(style)
            val version = rule.onNodeWithText(label).assertIsDisplayed().assertHasClickAction()
            val layouts = mutableListOf<TextLayoutResult>()
            version.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { check(it(layouts)) }
            val node = version.fetchSemanticsNode()
            val margin = with(node.layoutInfo.density) { 8.dp.roundToPx() }
            assertEquals(layouts.single().size.width + 2 * margin, node.size.width)
            assertEquals(layouts.single().size.height, node.size.height)
            fun tapEdge(right: Boolean) = version.performTouchInput {
                advanceEventTime(100)
                click(center.copy(x = if (right) width - margin / 2f else margin / 2f))
            }
            repeat(4) { tapEdge(it % 2 == 0) }
            details.forEach { rule.onNodeWithText(it).assertDoesNotExist() }
            tapEdge(false)
            val rows = details.map { rule.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
            check(rows.zipWithNext().all { (above, below) -> above.bottom <= below.top })
            repeat(5) { tapEdge(true) }
            details.forEach { rule.onNodeWithText(it).assertDoesNotExist() }
        }
    }

    @Test fun channelsOpenFromAboutSurviveRecreationAndReturnToTheSameTab() {
        val title = rule.activity.getString(R.string.about_channels_and_groups)
        open(title)
        rule.onNodeWithText("Telegram Chat").assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Telegram News").assertIsDisplayed()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.back)).performClick()
        rule.onNodeWithTag("main-About").assertIsDisplayed()
        rule.onNodeWithText(title).assertHasClickAction()
        rule.onNodeWithText("Telegram Chat").assertDoesNotExist()
    }

    @Test fun bothStylesKeepTheProjectAndCommunityLinksSeparate() {
        val opened = mutableListOf<String>()
        val links = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        }
        val resources = rule.activity.resources
        fun row(id: Int) = rule.onNode(hasText(resources.getString(id)) and hasClickAction())
        val targets = listOf(R.string.about_news, R.string.about_ci, R.string.about_chat)
        for (style in UiStyle.entries) {
            opened.clear()
            showAbout(style, links)
            targets.forEach { row(it).assertDoesNotExist() }
            val author = row(R.string.about_author_name)
            author.performScrollTo().performClick()
            val repository = row(R.string.about_repository)
            val channels = row(R.string.about_channels_and_groups)
            repository.performScrollTo().performClick()
            channels.performScrollTo()
            val positions = listOf(author, channels, row(R.string.about_contributors), row(R.string.about_credits), repository)
                .map { it.fetchSemanticsNode().positionInRoot.y }
            check(positions.zipWithNext().all { (before, after) -> before < after })
            channels.performClick()
            repository.assertDoesNotExist()
            targets.forEach { id ->
                val entry = row(id).performScrollTo().assertIsDisplayed()
                val pixels = entry.captureToImage().toPixelMap()
                check((0 until pixels.width / 4).any { x ->
                    pixels[x, pixels.height / 2].let { it.blue > .75f && it.red < .3f && it.green > .5f }
                }) { "$style: missing blue Telegram logo for ${resources.getString(id)}" }
                entry.performClick()
            }
            back()
            row(R.string.about_contributors).performScrollTo().performClick()
            rule.onNodeWithText("Rove24").performScrollTo().performClick()
            back()
            rule.runOnIdle {
                assertEquals(listOf(
                    "https://github.com/MiToverG422", "https://github.com/MiToverG422/OruviaX",
                    "https://t.me/ONextBox", "https://t.me/ONextBox_CI", "https://t.me/ONextBox_Chat",
                    "https://github.com/Rove24",
                ), opened)
            }
        }
    }

    @Test fun bothStylesShowTheGreetingBelowGitHubAndOnlyContinueOpensDonation() {
        rule.waitUntil(5000) {
            rule.runOnUiThread { rule.activity.window.decorView.allViews.none { it is SplashScreenView } }
        }
        fun text(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        for (style in UiStyle.entries) {
            showAbout(style)
            val donate = text(R.string.about_donate_title).performScrollTo()
            check(donate.getUnclippedBoundsInRoot().top >=
                text(R.string.about_repository).getUnclippedBoundsInRoot().bottom)
            donate.performClick()
            text(R.string.about_donation_greeting_title).assertIsDisplayed()
            text(R.string.about_donation_greeting_body).assertExists()
            rule.onNodeWithTag("donationFireworks", useUnmergedTree = true).assertExists()
            rule.onNodeWithTag("donationRefresh").assertDoesNotExist()
            text(R.string.about_donation_keep_money).performClick()
            text(R.string.about_donation_greeting_title).assertDoesNotExist()
            rule.onNodeWithTag("donationRefresh").assertDoesNotExist()
            donate.performClick()
            text(R.string.about_donation_greeting_title).assertIsDisplayed()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            text(R.string.about_donation_greeting_title).assertDoesNotExist()
            rule.onNodeWithTag("donationRefresh").assertDoesNotExist()
            donate.performClick()
            text(R.string.about_donation_continue).performClick()
            text(R.string.about_donation_greeting_title).assertDoesNotExist()
            rule.onNodeWithTag("donationRefresh").assertExists()
            rule.onNodeWithContentDescription(rule.activity.getString(R.string.about_donation_wechat_code))
                .assertIsDisplayed()
            text(R.string.about_donation_wechat_note).assertIsDisplayed()
            text(R.string.about_donation_instructions).performScrollTo().assertIsDisplayed()
            text(R.string.about_donation_sort_amount_desc).assertExists()
            for (label in listOf(
                R.string.about_donation_sort_amount_asc, R.string.about_donation_sort_time_desc,
                R.string.about_donation_sort_time_asc, R.string.about_donation_sort_amount_desc,
            )) {
                text(R.string.about_donation_sort).performScrollTo().performClick()
                text(label).performClick()
                text(label).assertIsDisplayed()
            }
            back()
            donate.assertHasClickAction()
            text(R.string.about_donation_greeting_title).assertDoesNotExist()
        }
    }

    @Test fun donationReturnsToAboutAndKeepsSortAcrossRecreation() {
        fun text(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        open(rule.activity.getString(R.string.about_donate_title))
        text(R.string.about_donation_continue).performClick()
        text(R.string.about_donation_sort).performScrollTo().performClick()
        text(R.string.about_donation_sort_amount_asc).performClick()
        rule.activityRule.scenario.recreate()
        text(R.string.about_donation_sort_amount_asc).performScrollTo().assertIsDisplayed()
        rule.waitUntil(25_000) {
            rule.onAllNodes(hasTestTag("donationRefresh") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("donationRefresh").performClick()
        text(R.string.about_donation_sort_amount_asc).assertExists()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.back)).performClick()
        rule.onNodeWithTag("main-About").assertIsDisplayed()
        text(R.string.about_donate_title).assertHasClickAction()
        text(R.string.about_donation_greeting_title).assertDoesNotExist()
    }

    @Test fun donationShowsCompleteCachedRecordsAndDistinguishesLoadingEmptyAndFailed() {
        val record = DonationRecord("Test supporter", 2000, LocalDate.of(2026, 10, 20))
        val records = mutableStateOf<List<DonationRecord>?>(null)
        val failed = mutableStateOf(false)
        fun message(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        rule.runOnUiThread {
            rule.activity.setContent {
                val kit = UiStyle.COUI.kit
                kit.Theme(dark = false, accent = Accent.Default) {
                    kit.Frame("Test", {}, {}, {}) { padding ->
                        kit.PageColumn(padding) { DonationContent(kit, records.value, failed.value) }
                    }
                }
            }
        }
        message(R.string.about_donation_leaderboard_loading).assertExists()
        rule.runOnIdle { failed.value = true }
        message(R.string.about_donation_leaderboard_load_failed).assertExists()
        rule.runOnIdle {
            failed.value = false
            records.value = emptyList()
        }
        message(R.string.about_donation_leaderboard_empty).assertExists()
        rule.runOnIdle {
            records.value = listOf(record)
            failed.value = true
        }
        message(R.string.about_donation_leaderboard_cached).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(record.name).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("20 CNY").assertIsDisplayed()
        rule.onNodeWithText("2026/10/20").assertIsDisplayed()
    }

    private fun assertCouiOpenCredit() {
        val frameworks = projectReferences.single { it.title == R.string.project_references_ui }
        val first = frameworks.items.first()
        assertEquals("COUI-OPEN", rule.activity.getString(first.name))
        assertEquals("https://github.com/MiToverG422/COUI-OPEN-17", first.url)
        rule.onNodeWithText("COUI-OPEN").assertIsDisplayed().assertHasClickAction()
            .assert(hasText("MiToverG422 · AGPL-3.0"))
    }

    @Test fun materialUsesTheSameReferenceGroupsAndContributorLinks() {
        showAbout(UiStyle.MD3E)
        rule.onNodeWithText("贡献人员").performScrollTo().performClick()
        rule.onNodeWithText("xiefei-github").performScrollTo().assertHasClickAction()
        back()
        rule.onNodeWithText("协议与引用内容").performScrollTo().performClick()
        rule.onNodeWithText("协议与声明").assertHasClickAction()
        assertCouiOpenCredit()
        rule.onNodeWithText("ONextBox 协议与引用内容快照").performClick()
        rule.onNodeWithText("激活协议与声明").assertIsDisplayed()
        rule.onNodeWithText("部分功能参考").assertExists()
        back()
        rule.onNodeWithText("部分功能参考").assertDoesNotExist()
        rule.onNodeWithText("Twemoji").performScrollTo().assertIsDisplayed().assertHasClickAction()
    }

    @Test fun contributorsAreAttributedAndReachableFromAbout() {
        open("贡献人员")
        rule.onNodeWithText("ONextBox 贡献人员").assertIsDisplayed()
        val people = listOf("Colorlaris", "Rove24", "zopulus", "ConcerroX", "fishcpy", "HeheJuice", "xiefei-github")
        people.forEach { name ->
            rule.onNodeWithText(name).performScrollTo().assertHasClickAction()
            rule.onNodeWithText("GitHub@$name", substring = true).assertExists()
        }
        back()
        rule.onNodeWithTag("main-About").assertIsDisplayed()
    }

    @Test fun referencesSeparateCurrentCreditsFromTheSavedONextBoxPage() {
        open("协议与引用内容")
        assertCouiOpenCredit()
        val snapshot = rule.onNodeWithText("ONextBox 协议与引用内容快照")
        val agreementY = rule.onNodeWithText("协议与声明").fetchSemanticsNode().positionInRoot.y
        check(snapshot.fetchSemanticsNode().positionInRoot.y > agreementY)
        snapshot.performClick()
        rule.onNodeWithText("使用条款与高风险功能声明").performClick()
        val terms = rule.onNodeWithText("ONextBox 提供系统自定义", substring = true)
        terms.assertExists()
        rule.activityRule.scenario.recreate()
        terms.assertExists()
        rule.onNodeWithText("隐私与数据处理说明").performScrollTo().performClick()
        terms.assertDoesNotExist()
        val privacy = rule.onNodeWithText("ONextBox 会在本地读取", substring = true)
        privacy.assertExists()
        rule.onNodeWithText("隐私与数据处理说明").performScrollTo().performClick()
        privacy.assertDoesNotExist()
        back()
        rule.onNodeWithText("功能与资源引用").assertExists()
        rule.onNodeWithText("部分功能参考").assertDoesNotExist()
        rule.onNodeWithText("协议与声明").performClick()
        rule.onNodeWithText("协议与声明").assertIsDisplayed()
        rule.onNodeWithText("Jetpack Compose").assertDoesNotExist()
        rule.onNodeWithText(rule.activity.getString(R.string.agreement_lead)).assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText(rule.activity.getString(R.string.agreement_rights)).performScrollTo().assertIsDisplayed()
        back()
        val references = projectReferences.flatMap { it.items }
        assertEquals(44, references.size)
        assertEquals(references.size, references.map { checkNotNull(it.detail).identifier }.distinct().size)
        check(onextboxReferences.flatMap { it.items }.all { it.detail == null })
        (references.flatMap { it.licenses }.map { it.asset } + references.mapNotNull { it.detail?.licenseAsset })
            .distinct().forEach { asset ->
                rule.activity.assets.open(asset).bufferedReader().use { check(it.readText().isNotBlank()) }
            }
        val features = projectReferences.single { it.title == R.string.project_references_features }
        assertEquals(
            listOf(
                R.string.onextbox_reference_luckytool_title,
                R.string.onextbox_reference_inxlocker_title,
                R.string.onextbox_reference_corepatch_title,
                R.string.onextbox_reference_nrfr_title,
                R.string.onextbox_reference_browser_purify_title,
            ),
            features.items.take(5).map { it.name },
        )
        assertEquals("https://github.com/luckyzyx/LuckyTool", features.items.first().url)
        check(references.none { it.name == R.string.onextbox_reference_oshin_title })
        assertEquals(references.size, references.map { it.name }.distinct().size)
        assertEquals(references.size, references.map { it.url }.distinct().size)
        val modules = projectReferences.single { it.title == R.string.agreement_group_module }
        assertEquals(listOf("https://github.com/HighCapable/YukiHook", "https://github.com/libxposed/api",
            "https://github.com/libxposed/service", "https://github.com/LuckyPray/DexKit"), modules.items.map { it.url })
        references.forEach { item ->
            check(item.url.startsWith("https://"))
            check(!item.url.contains("ONextBox", ignoreCase = true))
            val credit = rule.activity.getString(item.credit)
            assertEquals(2, credit.split(" · ").size)
            val detail = checkNotNull(item.detail)
            if (detail.isArtifact) check(!detail.version.isNullOrBlank()) { detail.identifier }
            assertEquals(credit.substringAfter(" · ").replace("CC BY 4.0", "CC-BY-4.0"), item.licenses.first().code)
            rule.onNodeWithText(rule.activity.getString(item.name)).assertHasClickAction().assert(hasText(credit))
        }
        rule.onNodeWithText("Twemoji").performScrollTo().assertIsDisplayed().assert(hasText("© Twitter, Inc. · CC BY 4.0"))
        rule.onNodeWithText("Compose UI Test").performScrollTo().assertIsDisplayed()
        back()
        rule.onNodeWithTag("main-About").assertIsDisplayed()
    }

    private fun openReference(name: String) {
        val row = rule.onNode(hasText(name) and hasClickAction()).performScrollTo()
        // Scrolling up can place the target behind the translucent toolbar. Centre it first.
        val page = row.onAncestors().filterToOne(hasScrollAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val offset = row.fetchSemanticsNode().boundsInRoot.center.y - page.fetchSemanticsNode().boundsInRoot.center.y
        if (offset != 0f) page.performSemanticsAction(SemanticsActions.ScrollBy) { check(it(0f, offset)) }
        row.assertIsDisplayed().performClick()
    }

    private fun assertLuckyToolOverview() {
        rule.onNodeWithTag("referenceOverview", useUnmergedTree = true)
            .assertIsDisplayed().assertTextEquals("LuckyTool")
    }

    private fun assertComposeReference() {
        // Match the resolved UI version, which can change independently of the Compose BOM.
        val coordinates = Regex("""androidx\.compose\.ui:ui:\d+\.\d+\.\d+""")
        val versioned = SemanticsMatcher("Versioned Jetpack Compose UI coordinates") { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { coordinates.containsMatchIn(it.text) }
        }
        rule.onNodeWithTag("referenceCoordinates", useUnmergedTree = true).performScrollTo()
            .assertIsDisplayed().assert(versioned or hasAnyDescendant(versioned))
    }

    @Test fun referenceDetailsAndOfflineLicenseOpenBeforeExternalLinksInEveryStyle() {
        val opened = mutableListOf<String>()
        val links = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        }
        val writes = mutableListOf<String>()
        val clipboard = object : Clipboard {
            override suspend fun getClipEntry(): ClipEntry? = error("Unexpected clipboard read")
            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                writes += checkNotNull(clipEntry).clipData.getItemAt(0).text.toString()
            }
        }
        val gpl = hasText("GNU GENERAL PUBLIC LICENSE", substring = true)
        val loaded = hasTestTag("referenceLicenseBody") and (gpl or hasAnyDescendant(gpl))
        for (style in UiStyle.entries) {
            showAbout(style, links, clipboard)
            openReference(rule.activity.getString(R.string.about_credits))
            openReference("LuckyTool")
            assertLuckyToolOverview()
            rule.activity.accessShot("reference-" + style.name)
            rule.onNodeWithTag("referenceLicense").performScrollTo().performClick()
            rule.waitUntil(5_000) {
                rule.onAllNodes(loaded, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNode(loaded, useUnmergedTree = true).assertIsDisplayed()
            if (style == UiStyle.COUI) rule.activity.accessShot("reference-license-" + style.name)
            back()
            rule.onNodeWithTag("referenceLicenseBody", useUnmergedTree = true).assertDoesNotExist()
            rule.onNodeWithTag("referenceOverview", useUnmergedTree = true).performScrollTo()
            assertLuckyToolOverview()
            rule.runOnIdle { assertEquals(emptyList<String>(), opened) }
            rule.onNodeWithTag("referenceWebsite").performScrollTo().performClick()
            rule.runOnIdle { assertEquals(listOf("https://github.com/luckyzyx/LuckyTool"), opened) }
            back()
            rule.onNodeWithText("LuckyTool").assertIsDisplayed()
            openReference("Jetpack Compose")
            assertComposeReference()
            rule.activity.accessShot("reference-compose-" + style.name)
            val row = rule.onNodeWithTag("referenceCoordinates")
            val prompt = rule.onNodeWithText(rule.activity.getString(
                R.string.home_copy_title, rule.activity.getString(R.string.reference_artifact)))
            row.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
                .performTouchInput { click() }
            prompt.assertDoesNotExist()
            row.performTouchInput { longClick() }
            prompt.assertIsDisplayed()
            rule.onNodeWithText(rule.activity.getString(R.string.cancel)).assertIsDisplayed().performClick()
            prompt.assertDoesNotExist()
            rule.runOnIdle { check(writes.isEmpty()) }
            val coordinates = row.fetchSemanticsNode().config[SemanticsProperties.Text].last().text
            row.performSemanticsAction(SemanticsActions.OnLongClick)
            rule.onNodeWithText(rule.activity.getString(R.string.home_copy_action)).performClick()
            prompt.assertDoesNotExist()
            rule.runOnIdle {
                assertEquals(listOf(coordinates), writes)
                writes.clear()
            }
            rule.onNodeWithTag("referenceSource").performScrollTo().performClick()
            back()
            val material = rule.activity.getString(R.string.project_name_material)
            openReference(material)
            rule.onNodeWithTag("referenceOverview", useUnmergedTree = true)
                .assertIsDisplayed().assertTextEquals(material)
            rule.activity.accessShot("reference-material-" + style.name)
            back()
            back()
            rule.runOnIdle {
                assertEquals(listOf("https://github.com/luckyzyx/LuckyTool",
                    "https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/ui/"), opened)
                opened.clear()
            }
        }
    }

    @Test fun referenceSelectionSurvivesRecreationAndChangesAfterReturningToList() {
        open(rule.activity.getString(R.string.about_credits))
        openReference("LuckyTool")
        assertLuckyToolOverview()
        rule.activityRule.scenario.recreate()
        assertLuckyToolOverview()
        back()
        rule.onNodeWithTag("referenceOverview", useUnmergedTree = true).assertDoesNotExist()
        openReference("Jetpack Compose")
        assertComposeReference()
        back()
        rule.onNodeWithText(rule.activity.getString(R.string.onextbox_snapshot_entry)).assertExists()
    }

    @Test fun agreementIsOneScrollableDocumentWithAuthorAndVerifiedLinksInEveryStyle() {
        val opened = mutableListOf<String>()
        val links = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        }
        fun row(id: Int) = rule.onNodeWithText(rule.activity.getString(id))
        val timestamp = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT)
        assertEquals(AGREEMENT_UPDATED_AT, timestamp.format(java.time.LocalDateTime.parse(AGREEMENT_UPDATED_AT, timestamp)))
        val updated = rule.activity.getString(R.string.agreement_updated, AGREEMENT_UPDATED_AT)
        for (style in UiStyle.entries) {
            showAbout(style, links)
            row(R.string.about_credits).performScrollTo().performClick()
            row(R.string.about_agreements).performClick()
            rule.onNodeWithTag("projectAgreement").assertIsDisplayed()
            rule.onNodeWithText(updated).assertIsDisplayed()
            row(R.string.agreement_accept).assertDoesNotExist()
            rule.activity.accessShot("agreement-" + style.name)
            val parts = listOf(R.string.agreement_lead, R.string.agreement_access, R.string.agreement_risk,
                R.string.agreement_local, R.string.agreement_storage, R.string.agreement_network,
                R.string.agreement_rights)
            parts.forEach { check(rule.activity.getString(it).trimEnd().last() !in "。.") }
            val positions = parts.map { row(it).fetchSemanticsNode().positionInRoot.y }
            check(positions.zipWithNext().all { (a, b) -> a < b })
            rule.onNodeWithText("MiToverG · GitHub @MiToverG422").performScrollTo().assertIsDisplayed()
            row(R.string.agreement_source).performScrollTo().performClick()
            row(R.string.agreement_license).performScrollTo().performClick()
            rule.runOnIdle {
                assertEquals(listOf(ProjectLinks.GITHUB, AGPL_URL), opened)
                opened.clear()
            }
            back()
            row(R.string.onextbox_snapshot_entry).assertExists()
        }
    }

    @Test fun bothKitsShowOriginalAgreementBodiesAndOpenOnlyTheSelectedLink() {
        val resources = rule.activity.resources
        val opened = mutableListOf<String>()
        val links = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        }
        assertEquals(listOf(6, 6, 10, 5), onextboxReferences.map { it.items.size })
        for (style in UiStyle.entries) {
            rule.runOnUiThread {
                rule.activity.setContent {
                    val kit = style.kit
                    CompositionLocalProvider(
                        LocalAppearance provides Appearance(style = style), LocalUriHandler provides links,
                    ) {
                        kit.Theme(dark = style == UiStyle.COUI, accent = Accent.Default) {
                            CompositionLocalProvider(LocalPalette provides kit.palette) {
                                ONextBoxSnapshotPage(kit) {}
                            }
                        }
                    }
                }
            }
            rule.onNodeWithText("ONextBox 协议与引用内容快照").assertDoesNotExist()
            rule.onNodeWithText("功能与资源引用").assertDoesNotExist()
            for (agreement in ONextBoxAgreement.entries) {
                val row = rule.onNodeWithText(resources.getString(agreement.title))
                row.performScrollTo().assert(hasText(resources.getString(agreement.summary))).performClick()
                val text = resources.openRawResource(agreement.body).bufferedReader().use { it.readText().trim() }
                rule.onNodeWithText(text).assertExists()
                row.performClick()
                rule.onNodeWithText(text).assertDoesNotExist()
            }
            opened.clear()
            for (group in onextboxReferences) {
                rule.onNodeWithText(resources.getString(group.title)).assertExists()
                for (item in group.items) {
                    rule.onNodeWithText(resources.getString(item.name)).performScrollTo()
                        .assert(hasText(resources.getString(item.credit))).performClick()
                }
            }
            rule.runOnIdle { assertEquals(onextboxReferences.flatMap { it.items }.map { it.url }, opened) }
        }
    }
}
