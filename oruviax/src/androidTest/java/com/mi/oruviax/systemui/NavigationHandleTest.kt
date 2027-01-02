package com.mi.oruviax.systemui

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dalvik.system.PathClassLoader
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationHandleTest {
    @Test fun installedHandleExposesTheNativeIdleSignalAndPaint() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getApplicationInfo("com.android.systemui",
            PackageManager.ApplicationInfoFlags.of(PackageManager.GET_SHARED_LIBRARY_FILES.toLong()))
        val paths = listOf(info.sourceDir) + info.splitSourceDirs.orEmpty() + info.sharedLibraryFiles.orEmpty()
        val loader = PathClassLoader(paths.joinToString(File.pathSeparator), ClassLoader.getSystemClassLoader())
        val type = loader.loadClass("com.oplus.systemui.navigationbar.gesture.sidegesture.OplusNavigationHandle")
        assertTrue(View::class.java.isAssignableFrom(type))
        assertEquals(Paint::class.java, type.getDeclaredField("mPaint").type)
        assertEquals(Boolean::class.javaPrimitiveType, type.getDeclaredField("mLastFadedColorState").type)
        assertEquals(Void.TYPE, type.getDeclaredMethod("onDraw", Canvas::class.java).returnType)
    }

    @Test fun renderedHandleDisappearsAndReturnsAtCustomOpacityWithoutChangingHostPaint() {
        val bitmap = Bitmap.createBitmap(120, 12, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val fade = NavigationHandleFade()
        fun frame(idle: Boolean, time: Long, native: Int): Int {
            bitmap.eraseColor(Color.TRANSPARENT)
            paint.color = Color.argb(native, 255, 255, 255)
            paint.drawHandle({ fade.alpha(idle, it, time, 1f) }) {
                paint.drawHandle({ ImmersiveNavigationRules.handleAlpha(it, 50) }) {
                    canvas.drawRoundRect(0f, 0f, 120f, 12f, 6f, 6f, paint)
                }
            }
            assertEquals(native, paint.alpha)
            return Color.alpha(bitmap.getPixel(60, 6))
        }
        assertEquals(115, frame(false, 0, 230))
        assertEquals(115, frame(true, 2000, 230))
        assertEquals(58, frame(true, 2150, 168))
        assertEquals(0, frame(true, 2300, 168))
        assertTrue((0 until bitmap.width).all { x ->
            (0 until bitmap.height).all { y -> Color.alpha(bitmap.getPixel(x, y)) == 0 }
        })
        assertEquals(0, frame(false, 3000, 168))
        assertTrue(frame(false, 3080, 230) in 1..114)
        assertEquals(115, frame(false, 3160, 230))
    }
}
