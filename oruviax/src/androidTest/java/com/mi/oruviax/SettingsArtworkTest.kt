package com.mi.oruviax

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mi.oruviax.scopes.OtaArtwork
import com.mi.oruviax.scopes.OtaCrop
import com.mi.oruviax.ui.ArtworkDraft
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsArtworkTest {
    @Test fun rotationRetainsDraftAndDismissOnlyDeletesStagedImage() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val original = OtaArtwork(UUID.randomUUID().toString())
        val temp = File.createTempFile("ota-", ".image", ctx.cacheDir)
        val crop = OtaCrop(.13f, .77f, 2.7f)
        try {
            val draft = ArtworkDraft(original, temp, initialCrop = crop)
            val values = draft.snapshot()
            draft.dispose(recreating = true)
            assertTrue(temp.isFile)
            val restored = checkNotNull(ArtworkDraft.restore(ctx.cacheDir, values))
            assertEquals(crop, restored.crop)
            assertEquals(original, restored.original)
            assertEquals(temp, restored.temp)
            assertNull(restored.image)
            restored.dispose(recreating = false)
            assertFalse(temp.exists())
            val existing = ArtworkDraft(original, null, initialCrop = crop)
            val recrop = checkNotNull(ArtworkDraft.restore(ctx.cacheDir, existing.snapshot()))
            assertNull(recrop.temp)
            assertEquals(crop, recrop.crop)
            val unsafe = values.toMutableList().apply { set(1, "../ota-other.image") }
            assertNull(ArtworkDraft.restore(ctx.cacheDir, unsafe))
        } finally { temp.delete() }
    }

    @Test fun privateArtworkCanBeCroppedAndReadButNotOverwrittenThroughProvider() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        fun uri(id: String) = Uri.Builder().scheme("content").authority(ctx.packageName + ".otaartwork").appendPath(id).build()
        val source = OtaArtwork(UUID.randomUUID().toString())
        val file = OtaArtwork.file(ctx, source.id)
        file.parentFile?.mkdirs()
        try {
            file.outputStream().use { stream ->
                assertTrue(Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
            val temp = OtaArtwork.stage(ctx, uri(source.id))
            try {
                assertEquals(80, OtaArtwork.preview(temp).intrinsicWidth)
                val saved = OtaArtwork.store(ctx, temp, OtaCrop(.3f, .8f, 2f))
                try {
                    val image = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ctx.contentResolver, uri(saved.id)))
                    assertEquals(40, image.intrinsicHeight)
                    assertEquals(saved, OtaArtwork.parse(saved.encode()))
                    assertTrue(runCatching { ctx.contentResolver.openFileDescriptor(uri(saved.id), "rw")?.close() }.isFailure)
                    assertEquals(80, saved.load(ctx).intrinsicWidth)
                } finally { OtaArtwork.file(ctx, saved.id).delete() }
            } finally { temp.delete() }
        } finally { file.delete() }
    }
}
