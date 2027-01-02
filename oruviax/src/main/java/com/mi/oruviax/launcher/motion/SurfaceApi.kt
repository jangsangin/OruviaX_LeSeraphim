package com.mi.oruviax.launcher.motion

import android.app.ActivityManager
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.view.SurfaceControl
import com.mi.oruviax.launcher.icons.*
import com.mi.oruviax.launcher.layout.*
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier

internal typealias Tx = SurfaceControl.Transaction
private val box = RectF::class.java
private val layer = SurfaceControl::class.java
private val matrix = Matrix::class.java

internal class UpdatePath(val owner: Class<*>, val transform: Field, val screen: Field, val icons: List<Field>) {
    val widget = owner.field("\$isWidget")
    val rotated = owner.field("\$needsRotation")
    val floating = owner.field("\$isFloatingWindowOpenScene", "\$isFlexibleWindow")

    fun isWidget(listener: Any) = widget?.get(listener) == true

    fun excluded(listener: Any, allowWidgets: Boolean) =
        (!allowWidgets && isWidget(listener)) || rotated?.get(listener) == true || floating?.get(listener) == true

    fun icon(listener: Any): Anchor? {
        val display = screen.get(listener) as? RectF ?: return null
        for (field in icons) {
            val rect = field.get(listener) as? RectF ?: continue
            if (rect.isEmpty || rect.width() >= display.width() * .95f || rect.height() >= display.height() * .95f ||
                !rect.centerX().isFinite() || !rect.centerY().isFinite()) continue
            return Anchor(rect.centerX(), rect.centerY(), rect.width(), rect.height())
        }
        return null
    }
}

/** Fields used together must belong to the same signature family. An optional missing route
 * (for example client home on older launchers) does not disable the other routes. */
internal class SurfaceApi(private val host: MotionHost) {
    private val creator = ANIM + "engine.creator."
    private val updates = arrayOf(box, FLOAT, FLOAT, FLOAT, FLOAT, FLOAT)
    private val starts = listOf(
        HELPER + "\$startAppLaunchWindowAnim\$" to "10",
        HELPER + "\$startAppCloseWindowAnim\$" to "11",
        creator + "SwipeToHomeAnimCreator\$Companion\$buildSpringAnimation\$" to "7",
        creator + "SwipeBreakLaunchAnimCreator\$Companion\$buildBreakOpenAnimation\$" to "3",
        creator + "SwipeToClientHomeAnimCreator\$Companion\$buildSpringAnimation\$" to "3"
    )
    private val implementations by lazy {
        host.symbols.dex.findMethod {
            matcher { name = "onUpdate"; paramTypes(*updates.map { it.name }.toTypedArray()); returnType = "void" }
        }.map { it.className }
    }
    val paths = starts.mapNotNull { (prefix, index) ->
        val name = prefix.substringAfterLast('.')
        val exact = if (host.direct) host.type(prefix + index)?.takeIf { it.method("onUpdate", *updates) != null } else null
        val owner = exact ?: runCatching {
            host.require(implementations.single { it.substringAfterLast('.').startsWith(name) })
        }.getOrNull() ?: return@mapNotNull null
        val helper = owner.field("\$rectTransformHelper", "\$transformHelper") ?: return@mapNotNull null
        val screen = owner.field("\$screenRectF", "\$curDisplayWindowRectF")?.takeIf { it.type == box } ?: return@mapNotNull null
        val icons = listOf("\$targetRect", "\$targetRectF", "\$iconRect", "\$iconRectF", "\$startRect")
            .mapNotNull { owner.field(it)?.takeIf { f -> f.type == box } }
        UpdatePath(owner, helper, screen, icons)
    }.also { check(it.isNotEmpty()) }

    private val listener = paths.first().owner.interfaces.single { it.method("onUpdate", *updates) != null }
    val register = host.spring.function(listener, result = VOID)
    val transform = paths.first().transform.type
    val kind = transform.unique(host.animationType)
    val frame = transform.declaredMethods.single {
        val p = it.parameterTypes
        !Modifier.isStatic(it.modifiers) && p.size == 9 && p[1].isArray && p[2] == INT &&
            p[5] == box && p[6] == BOOL && p[7] == box && p[8] == p[1].componentType && it.returnType == VOID
    }
    val viewport = transform.function(result = Rect::class.java)
    val crop = transform.typed(Rect::class.java, "mWindowCrop", "mClipRect", "mCropRect", "c")
    val affine = transform.unique(matrix)
    val params = frame.parameterTypes[0]
    val rotation = params.field("needsRotation", "mNeedsRotation")?.takeIf { it.type == BOOL }
        ?: if (params.name == host.names?.params) params.typed(BOOL, "K") else {
            val flags = host.symbols.data(frame).usingFields.map { it.field }.distinctBy { it.descriptor }
                .filter { it.typeName == "boolean" && it.className == params.name }
            val flag = flags.singleOrNull() ?: flags.single { it.name == "J" && flags.none { f -> f.name == "K" } }
            flag.getFieldInstance(host.loader).apply { isAccessible = true }
        }
    val angle = params.field("rotate", "mRotate", "k")?.takeIf { it.type == FLOAT }
    val origin = params.typed(FLOAT, "originHeight", "mOriginHeight", "d")
    val alpha = params.typed(FLOAT, "alpha", "mAlpha", "b")
    val radius = params.typed(FLOAT, "radius", "mRadius", "j")
    val transaction = frame.parameterTypes[3]
    val tx = transaction.unique(Tx::class.java)
    val history = frame.parameterTypes[4]
    private val target = frame.parameterTypes[8]
    val match = transform.function(INT, target, result = BOOL)
    val leash = target.typed(layer, "leash", "mLeash", "d")
    val window = target.declaredFields.single { it.type.name == "android.app.WindowConfiguration" }
        .apply { isAccessible = true }
    val mode = window.type.getMethod("getWindowingMode")
    val task = target.unique(ActivityManager.RunningTaskInfo::class.java)
    val properties = transaction.declaredMethods.single { !Modifier.isStatic(it.modifiers) &&
        it.parameterTypes.singleOrNull() == layer && it.returnType != VOID }.returnType
    val surface = properties.unique(layer)
    val holder = properties.unique(transaction)
    val setMatrix = properties.function(matrix, result = properties)
    val setAlpha = listOf("setAlpha", "b").firstNotNullOf { properties.method(it, FLOAT)?.takeIf { m -> m.returnType == properties } }
    val rounding = properties.declaredMethods.filter { method ->
        (method.name in listOf("d", "setCornerRadius") && method.returnType == properties &&
            method.parameterTypes.singleOrNull() == FLOAT) ||
            (method.returnType == VOID && method.parameterTypes.contentEquals(arrayOf(FLOAT, FLOAT, INT))) ||
            (method.returnType == VOID && method.parameterTypes.contentEquals(arrayOf(FLOAT, FLOAT)))
    }

    /** Native curved mesh warp when available on the device compositor. */
    val warpEffect: Method? = Tx::class.java
        .method("setWarpEffect", layer, BOOL, FloatArray::class.java)
        ?.takeIf { !Modifier.isStatic(it.modifiers) }

    /** Projective 4x4 matrix used as fallback and cleared alongside warp resets. */
    val perspective: Method? = host.type("com.oplus.wrapper.view.SurfaceControl\$Transaction")
        ?.method("setTransformationMatrix4x4", Tx::class.java, layer, FloatArray::class.java)
        ?.takeIf { Modifier.isStatic(it.modifiers) }
    val directPerspective: Method? = Tx::class.java
        .method("setTransformationMatrix4x4", layer, FloatArray::class.java)
        ?.takeIf { !Modifier.isStatic(it.modifiers) }

    val supportsDeform get() = warpEffect != null || perspective != null || directPerspective != null

    private val applierType = runCatching {
        params.declaredFields.map { it.type }.firstOrNull { candidate ->
            !candidate.isPrimitive && candidate.declaredMethods.any { m ->
                !Modifier.isStatic(m.modifiers) &&
                    m.parameterTypes.contentEquals(arrayOf(transaction, INT, java.lang.Long.TYPE))
            }
        }
    }.getOrNull()

    /** The home screen's own surface, kept by the applier. */
    val applierSurface: Field? = applierType?.declaredFields?.singleOrNull {
        it.type == layer && !Modifier.isStatic(it.modifiers)
    }?.apply { isAccessible = true }

    /** Deferred surface transaction applier hooks to neutralize stale queued frames on commit. */
    val applierMethods: List<Method> = runCatching {
        if (applierType == null) return@runCatching emptyList()
        applierType.declaredMethods.filter { m ->
            (!Modifier.isStatic(m.modifiers) &&
                m.parameterTypes.contentEquals(arrayOf(transaction, INT, java.lang.Long.TYPE))) ||
                (Modifier.isStatic(m.modifiers) && m.parameterTypes.contentEquals(arrayOf(transaction)))
        }
    }.getOrDefault(emptyList())

    val wallpaperAnimation: Method? = runCatching {
        host.type(HOME + "uioverrides.states.OplusDepthController")
            ?.method("startWallpaperAnimation", BOOL, String::class.java, Bundle::class.java)
    }.getOrNull()

    private val equivalent = layer.method("isSameSurface", layer)
    val width = layer.method("getWidth")
    val height = layer.method("getHeight")

    fun same(a: SurfaceControl, b: SurfaceControl) = a === b || a.isValid && b.isValid &&
        runCatching { equivalent?.invoke(a, b) == true }.getOrDefault(false)

    fun transaction(value: Any?): Tx? = value?.let { tx.get(it) as? Tx }

    fun writeWarp(tx: Tx, sc: SurfaceControl, enable: Boolean, params: FloatArray) {
        warpEffect?.invoke(tx, sc, enable, params)
    }

    fun writePerspective(tx: Tx, sc: SurfaceControl, matrix4x4: FloatArray) {
        val wrapper = perspective
        if (wrapper != null) wrapper.invoke(null, tx, sc, matrix4x4)
        else directPerspective?.invoke(tx, sc, matrix4x4)
    }

    class Icon(val update: Method, val affine: Field, val crop: Field)
    fun icon(): Icon {
        val types = listOf(params, BOOL, box, layer, transaction)
        val direct = host.names?.let { host.type(it.icon) }?.declaredMethods?.singleOrNull {
            it.parameterCount == 8 && it.parameterTypes.take(5) == types && it.parameterTypes[6] == matrix
        }
        val method = direct ?: host.symbols.find("Icon params: x: ").single {
            it.paramCount == 8 && it.paramTypeNames.take(5) == types.map { type -> type.name } && it.paramTypeNames[6] == matrix.name
        }.getMethodInstance(host.loader)
        return Icon(method, method.declaringClass.unique(matrix), method.declaringClass.unique(Rect::class.java))
    }

    fun dispatch(): Method {
        val suffix = listOf(params.name, box.name, Runnable::class.java.name, "kotlin.jvm.functions.Function2")
        host.names?.let { host.type(it.dispatch) }?.declaredMethods?.singleOrNull {
            it.parameterCount == 6 && it.parameterTypes.drop(2).map { type -> type.name } == suffix
        }?.let { return it }
        return host.symbols.dex.findMethod { matcher { paramCount = 6; returnType = "void" } }
            .single { it.paramTypeNames.drop(2) == suffix }.getMethodInstance(host.loader)
    }
}
