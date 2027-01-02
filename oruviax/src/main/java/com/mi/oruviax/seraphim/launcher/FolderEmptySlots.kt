package com.mi.oruviax.seraphim.launcher

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.HookLog

/**
 * The last cell of a closed folder holds up to four small icons. With fewer, stock fills the places left over with a
 * grey square (bf_holder_drawable). Each preview gets a transparent square of the same size instead of that drawable,
 * and not null, because the launcher's icon change and resize animations draw it without asking.
 */
internal object FolderEmptySlots {
    private const val TAG = "FolderEmptySlots"
    private const val PREVIEWS = "com.android.launcher3.folder.big.BigFolderPreviewItemManager"

    /** One for all folders, as stock does with the grey one. */
    @Volatile private var blank: Bitmap? = null

    fun install(host: FeatureHost) {
        val previews = host.loader.loadClass(PREVIEWS)
        val holder = previews.slot("mHolderDrawable")
        val drawable = holder.type.getConstructor(Bitmap::class.java)
        for (create in previews.declaredConstructors) host.after(create) { call, _ ->
            val owner = call.thisObject ?: return@after
            val square = holder.get(owner) as? Drawable ?: return@after
            val bounds = square.bounds
            val size = maxOf(1, bounds.width())
            val empty = blank?.takeIf { it.width == size && !it.isRecycled }
                ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { blank = it }
            holder.set(owner, (drawable.newInstance(empty) as Drawable).also { it.bounds = bounds })
        }
        HookLog.i(TAG, "Empty places in a folder's last cell stay empty")
    }
}
