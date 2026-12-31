package com.mi.oruviax

import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mi.oruviax.ui.*
import com.mi.oruviax.ui.update.UpdateSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ONextBoxLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val deskFile = "test_onextbox_layout"
    private val appearanceFile = "test_onextbox_appearance"
    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun back() = rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @Before fun openCatalogue() {
        val activity = rule.activity
        val updates by activity.viewModels<UpdateSession>()
        val store = AppearanceStore(activity.getSharedPreferences(appearanceFile, 0))
        val storage = DeskStorage(activity, deskFile, preview = true)
        storage.save(DeskLayout.initial(4, storage.tiles.map { it.name }))
        rule.runOnUiThread {
            activity.setContent {
                CompositionLocalProvider(LocalDeskStorage provides storage) {
                    OruviaX(activity.window, updates, store)
                }
            }
        }
        val title = activity.getString(R.string.tab_features)
        rule.onNode(hasContentDescription(title) or (hasText(title) and isSelectable())).performClick()
        node("deskPlate-Desktop").assertIsDisplayed()
    }

    @After fun cleanup() {
        rule.activity.deleteSharedPreferences(deskFile)
        rule.activity.deleteSharedPreferences(appearanceFile)
    }

    private fun captureTitle(name: String) {
        if (androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("titleShots") != "1") return
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        rule.activity.testArtifact("title-$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun compactTitleKeepsSearchAndBrushAccessibleAcrossNavigation() {
        val editor = node("mainFeatureSearch")
        val tool = node("deskStyleButton")
        val title = rule.activity.getString(R.string.tab_features)
        fun search() = editor.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        fun heading() = rule.onAllNodesWithText(title, useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.single { !it.isEmpty && it.bottom <= search().top }
        val expanded = search()
        val large = heading()
        val brush = tool.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(brush.center.x > expanded.center.x && brush.bottom <= large.top)
        captureTitle("expanded")
        node("deskSurface").performTouchInput {
            down(center)
            moveBy(Offset(0f, -height * .07f), 70)
            moveBy(Offset(0f, -height * .18f), 130)
            advanceEventTime(250)
            up()
        }
        val pinned = search()
        val small = heading()
        assertTrue(small.height < large.height && small.right < brush.left)
        assertEquals(large.left, small.left, 1f)
        assertEquals(brush.center.y, small.center.y, 1.5f)
        assertEquals(brush, tool.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        assertEquals(expanded.top - with(rule.density) { 116.dp.roundToPx() - 52.dp.roundToPx() }, pinned.top, 1f)
        captureTitle("pinned")
        tool.performTouchInput { click() }
        node("deskPreview").assertIsDisplayed()
        back()
        assertEquals(pinned, search())
        editor.performTouchInput { click() }
        tool.assertDoesNotExist()
        assertEquals(pinned.top - pinned.height, search().top, 1f)
        captureTitle("editing")
        rule.onNodeWithText(rule.activity.getString(android.R.string.cancel), useUnmergedTree = true)
            .performTouchInput { click() }
        assertEquals(pinned, search())
        assertEquals(small, heading())
        tool.assertIsDisplayed()
        // The full-screen desk includes the fixed controls. Start on the
        // scrolling rows, below the search field.
        node("deskSurface").performTouchInput {
            swipe(Offset(center.x, pinned.bottom + 100f), Offset(center.x, height * .82f), 420L)
        }
        assertEquals(expanded, search())
        assertEquals(large, heading())
    }

    @Test fun everyIconOpensItsOwnWindowAndReturnsToItsCell() {
        val tiles = FeatureTile.previews
        assertEquals(38, tiles.size)
        assertEquals(ONextBoxFeature.entries, tiles.map { it.feature })
        assertEquals(tiles.size, tiles.map { it.destination }.distinct().size)
        for (old in FeatureTile.shortcuts) node("mainFeature-${old.name}").assertDoesNotExist()
        for (tile in tiles) {
            val plate = node("deskPlate-${tile.name}").scrollAboveBar(rule).assertIsDisplayed()
            val start = plate.fetchSemanticsNode().boundsInRoot.center
            plate.performTouchInput { click() }
            val panel = node("featurePreview-${tile.name}")
            panel.assertIsDisplayed()
            when {
                tile.feature == ONextBoxFeature.Desktop -> node("launcherIcons").assertIsDisplayed()
                tile.feature?.hasSettings() == true || tile.feature == ONextBoxFeature.SystemUi -> assertTrue(panel.onChildren().fetchSemanticsNodes().isNotEmpty())
                else -> panel.onChildren().assertCountEquals(0)
            }
            back()
            panel.assertDoesNotExist()
            assertEquals(tile.name, start, plate.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center)
        }
    }

    @Test fun retiredTileAndPageAreAbsentFromTheGridAndSearch() {
        assertTrue(FeatureTile.entries.none { it.name == "NotiPanel" })
        assertTrue(com.mi.oruviax.ui.navigation.Page.entries.none { it.name == "PreviewNotiPanel" })
        node("deskPlate-NotiPanel").assertDoesNotExist()
        rule.onNode(hasSetTextAction(), true).performClick().performTextInput("NotiPanel")
        node("mainFeature-NotiPanel").assertDoesNotExist()
    }

    @Test fun shortcutMenuAndSearchUseTheSamePreview() {
        node("deskPlate-Desktop").performTouchInput { longClick() }
        rule.waitUntil(2500) { node("deskOpen").isDisplayed() }
        node("deskInfo").assertDoesNotExist()
        node("deskOpen").performTouchInput { click() }
        node("featurePreview-Desktop").assertIsDisplayed()
        node("launcherIcons").assertIsDisplayed()
        node("launcherMotion").assertDoesNotExist()
        back()
        val camera = rule.activity.getString(ONextBoxFeature.Camera.title)
        rule.onNode(hasSetTextAction(), true).performClick().performTextInput(camera)
        node("mainFeature-Camera").performTouchInput { click() }
        node("featurePreview-Camera").assertIsDisplayed()
        back()
        node("mainFeature-Camera").assertIsDisplayed()
    }

    @Test fun previewEditsKeepTheOriginalFolder() {
        val old = DeskStorage(rule.activity, deskFile)
        val preview = DeskStorage(rule.activity, deskFile, preview = true)
        val oldIds = old.tiles.map { it.name }
        val ids = preview.tiles.map { it.name }
        val folder = DeskLayout(4, listOf(DeskItem("folder:1", 0, 0, 2, 2, members = oldIds)))
        old.save(folder)
        val moved = DeskLayout.initial(4, ids.reversed())
        preview.save(moved)
        assertEquals(folder, old.load(4, oldIds))
        assertEquals(moved, preview.load(4, ids))
    }
}
