package com.mi.oruviax.scopes

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import com.mi.oruviax.BuildConfig
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

internal data class OtaCrop(val x: Float = .5f, val y: Float = .5f, val zoom: Float = 1f) {
    fun transform(width: Int, height: Int, imageWidth: Int, imageHeight: Int,
                  focusX: Float, focusY: Float, dx: Float, dy: Float, factor: Float): OtaCrop {
        if (minOf(width, height, imageWidth, imageHeight) < 1 || !factor.isFinite()) return this
        val next = (zoom * factor).coerceIn(1f, 4f)
        val scale = maxOf(width.toFloat() / imageWidth, height.toFloat() / imageHeight)
        fun axis(value: Float, extent: Int, source: Int, focus: Float, pan: Float): Float {
            val overflow = source * scale * next - extent
            if (overflow < .01f) return .5f
            val offset = value * maxOf(0f, source * scale * zoom - extent)
            return (((offset + focus) * next / zoom - focus - pan) / overflow).coerceIn(0f, 1f)
        }
        return OtaCrop(axis(x, width, imageWidth, focusX, dx), axis(y, height, imageHeight, focusY, dy), next)
    }
}

internal data class OtaArtwork(val id: String, val crop: OtaCrop = OtaCrop()) {
    fun encode() = listOf(id, crop.x, crop.y, crop.zoom).joinToString("|")

    fun load(context: Context): Drawable {
        val source = if (context.packageName == BuildConfig.APPLICATION_ID) {
            ImageDecoder.createSource(file(context, id))
        } else {
            val uri = Uri.Builder().scheme("content").authority(BuildConfig.APPLICATION_ID + ".otaartwork")
                .appendPath(id).build()
            ImageDecoder.createSource(context.contentResolver, uri)
        }
        return decode(source, 1920)
    }

    companion object {
        internal val validId = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        fun parse(value: Any?): OtaArtwork? {
            val parts = (value as? String)?.takeIf { it.length <= 128 }?.split('|') ?: return null
            if (parts.size != 4 || !validId.matches(parts[0])) return null
            val coords = parts.drop(1).map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null }
            return OtaArtwork(parts[0], OtaCrop(coords[0].coerceIn(0f, 1f), coords[1].coerceIn(0f, 1f), coords[2].coerceIn(1f, 4f)))
        }

        fun file(context: Context, id: String): File {
            require(validId.matches(id))
            val current = File(File(context.filesDir, "ota-artwork"), id)
            // Pictures chosen before this fork took over upstream's editor stay in their first folder.
            val former = File(File(context.filesDir, "card-picture"), id)
            return if (!current.exists() && former.exists()) former else current
        }

        fun stage(context: Context, uri: Uri): File {
            require(uri.scheme == "content")
            val temp = File.createTempFile("ota-", ".image", context.cacheDir)
            try {
                checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(32768)
                        var remaining = 24 * 1024 * 1024
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            remaining -= n
                            require(remaining >= 0)
                            output.write(buffer, 0, n)
                        }
                    }
                }
                return temp
            } catch (error: Throwable) {
                temp.delete()
                throw error
            }
        }

        fun preview(file: File) = decode(ImageDecoder.createSource(file), 1080)

        private fun decode(source: ImageDecoder.Source, limit: Int) =
            ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                val size = info.size
                require(size.width.toLong() * size.height in 1L..80_000_000L)
                val ratio = minOf(1.0, limit.toDouble() / maxOf(size.width, size.height))
                decoder.setTargetSize(maxOf(1, (size.width * ratio).roundToInt()), maxOf(1, (size.height * ratio).roundToInt()))
            }

        fun store(context: Context, temp: File, crop: OtaCrop): OtaArtwork {
            val art = OtaArtwork(UUID.randomUUID().toString(), crop)
            val target = file(context, art.id)
            target.parentFile?.mkdirs()
            check(temp.renameTo(target))
            return art
        }
    }
}

/** The Settings process can only open individual, opaque artwork IDs for reading. */
class SettingsArtworkProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = checkNotNull(context)
        val uid = Binder.getCallingUid()
        if (mode != "r" || uid != Process.myUid() &&
            (callingPackage != Hosts.Settings || ctx.packageManager.getPackageUid(Hosts.Settings, 0) != uid))
            throw SecurityException()
        val image = OtaArtwork.file(ctx, uri.pathSegments.single())
        return ParcelFileDescriptor.open(image, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/*"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
}
