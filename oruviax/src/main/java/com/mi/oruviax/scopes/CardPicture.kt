package com.mi.oruviax.scopes

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.view.View
import android.widget.ImageView
import com.mi.oruviax.BuildConfig
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import kotlin.math.roundToInt

private const val MAX_BYTES = 24 * 1024 * 1024
private const val MAX_PIXELS = 80_000_000L
private val formats = setOf("image/jpeg", "image/png", "image/gif", "image/webp", "image/heif", "image/heic", "image/avif")

/** Which part of a picture is seen: the position of its spare edges (0 to 1) and how much it is enlarged. */
internal data class PictureCrop(val x: Float = .5f, val y: Float = .5f, val zoom: Float = 1f)

/** The user's picture on the update card of "About device". The app keeps the file, the setting names it. */
internal data class CardPicture(val id: String, val crop: PictureCrop) {
    fun encode() = listOf(id, crop.x, crop.y, crop.zoom).joinToString("|")

    companion object {
        private val name = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        fun parse(value: String): CardPicture? {
            val parts = value.split('|')
            if (parts.size != 4 || !name.matches(parts[0])) return null
            val (x, y, zoom) = parts.drop(1).map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null }
            return CardPicture(parts[0], PictureCrop(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), zoom.coerceIn(1f, 4f)))
        }

        private fun folder(context: Context) = File(context.filesDir, "card-picture")

        fun file(context: Context, id: String): File {
            require(name.matches(id))
            return File(folder(context), id)
        }

        fun uri(id: String): Uri = Uri.Builder().scheme("content").authority(BuildConfig.APPLICATION_ID + ".cardpicture")
            .appendPath(id).build()

        /** A checked copy of a picked picture, which the caller deletes. */
        fun receive(context: Context, uri: Uri): File {
            val copy = File.createTempFile("card-", ".image", context.cacheDir)
            try {
                requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    copy.outputStream().use { output ->
                        val buffer = ByteArray(32768)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_BYTES)
                            output.write(buffer, 0, count)
                        }
                    }
                }
                decode(ImageDecoder.createSource(copy), 512)
                return copy
            } catch (failure: Exception) {
                copy.delete()
                throw failure
            }
        }

        fun decode(source: ImageDecoder.Source, edge: Int): Drawable = ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
            val size = info.size
            require(info.mimeType in formats && size.width.toLong() * size.height in 1..MAX_PIXELS)
            val scale = minOf(1.0, edge.toDouble() / maxOf(size.width, size.height))
            decoder.setTargetSize(maxOf(1, (size.width * scale).roundToInt()), maxOf(1, (size.height * scale).roundToInt()))
        }

        /** The stored setting changes only later, so the file it still names stays until the next picture. */
        fun keep(context: Context, copy: File, crop: PictureCrop, current: String): CardPicture {
            val next = CardPicture(UUID.randomUUID().toString(), crop)
            val target = file(context, next.id)
            checkNotNull(target.parentFile).mkdirs()
            try { copy.copyTo(target) } catch (failure: Exception) {
                target.delete()
                throw failure
            }
            val named = setOf(next.id, parse(current)?.id)
            folder(context).listFiles()?.filter { it.name !in named }?.forEach(File::delete)
            return next
        }
    }
}

/** Hands the picture to the system Settings app, where the card is drawn. */
class CardPictureProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val app = requireNotNull(context)
        val caller = Binder.getCallingUid()
        if (caller != Process.myUid() && caller != app.packageManager.getPackageUid(Hosts.Settings, 0))
            throw SecurityException("This picture is only for the system settings")
        val id = uri.pathSegments.singleOrNull()
        if (mode != "r" || id == null) throw FileNotFoundException()
        return ParcelFileDescriptor.open(CardPicture.file(app, id), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?,
        sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String = "image/*"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
}

/** Fills its space with the chosen part of a picture. An animated one runs only while it is visible. */
internal open class CardPictureView(context: Context) : ImageView(context) {
    var crop = PictureCrop()
        set(value) {
            field = value
            fit()
        }

    init {
        scaleType = ScaleType.MATRIX
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun setImageDrawable(drawable: Drawable?) {
        (this.drawable as? Animatable)?.stop()
        super.setImageDrawable(drawable)
        fit()
        if (isAttachedToWindow && isShown && windowVisibility == VISIBLE) (drawable as? Animatable)?.start()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    fun displayScale(zoom: Float): Float {
        val picture = drawable ?: return 0f
        if (picture.intrinsicWidth <= 0 || picture.intrinsicHeight <= 0) return 0f
        return maxOf(width.toFloat() / picture.intrinsicWidth, height.toFloat() / picture.intrinsicHeight) * zoom
    }

    private fun fit() {
        val picture = drawable ?: return
        if (width == 0 || height == 0) return
        val scale = displayScale(crop.zoom)
        imageMatrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - picture.intrinsicWidth * scale) * crop.x, (height - picture.intrinsicHeight * scale) * crop.y)
        }
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        val animation = drawable as? Animatable ?: return
        if (isVisible && isAttachedToWindow) animation.start() else animation.stop()
    }

    override fun onDetachedFromWindow() {
        (drawable as? Animatable)?.stop()
        super.onDetachedFromWindow()
    }
}
