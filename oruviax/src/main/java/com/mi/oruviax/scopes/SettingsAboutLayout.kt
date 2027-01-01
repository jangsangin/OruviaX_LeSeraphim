package com.mi.oruviax.scopes

import android.content.res.Configuration
import android.content.res.Resources
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import java.util.WeakHashMap
import org.xmlpull.v1.XmlPullParser

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
private class LayoutProfile(val configuration: Configuration, val modern: Boolean)
private val profiles = WeakHashMap<Resources, LayoutProfile>()

// Resource IDs can survive a layout change. Inspect the two selected XML variants once
// per configuration, including when the hardware rows bind before either square card.
internal fun Resources.modernAboutLayout(): Boolean = synchronized(profiles) {
    profiles[this]?.takeIf { it.configuration == configuration }?.let { return it.modern }
    val modern = runCatching {
        val arrow = aboutId("device_storage_jump")
        arrow != 0 && hasStorageRow(arrow) && hasNameDivider()
    }.getOrDefault(false)
    profiles[this] = LayoutProfile(Configuration(configuration), modern)
    modern
}

internal fun isStorageRow(arrow: Int, ids: Set<Int>) =
    arrow != 0 && arrow in ids && android.R.id.title in ids && android.R.id.summary in ids

private fun Resources.hasStorageRow(arrow: Int): Boolean {
    val layout = aboutId("device_info_square_item_grid_preference", "layout")
    if (layout == 0) return false
    getLayout(layout).use { xml ->
        val ids = mutableSetOf<Int>()
        var horizontal = false
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG) continue
            if (xml.depth == 2) {
                ids.clear()
                horizontal = xml.name == "LinearLayout" &&
                    xml.getAttributeIntValue(ANDROID_NS, "orientation", 0) == LinearLayout.HORIZONTAL
            } else if (horizontal && xml.depth == 3) {
                ids += xml.getAttributeResourceValue(ANDROID_NS, "id", View.NO_ID)
                if (isStorageRow(arrow, ids)) return true
            }
        }
    }
    return false
}

private fun Resources.hasNameDivider(): Boolean {
    val layout = aboutId("device_name_square_item_grid_preference", "layout")
    if (layout == 0) return false
    getLayout(layout).use { xml ->
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.START_TAG && xml.depth == 2 && xml.name == "View" &&
                xml.getAttributeResourceValue(ANDROID_NS, "id", View.NO_ID) == View.NO_ID &&
                xml.getAttributeIntValue(ANDROID_NS, "layout_width", 0) == MATCH_PARENT
            ) return true
        }
    }
    return false
}
