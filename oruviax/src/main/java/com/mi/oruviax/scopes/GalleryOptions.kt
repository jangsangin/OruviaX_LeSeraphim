package com.mi.oruviax.scopes

import android.content.res.Resources
import android.os.CountDownTimer
import android.widget.Button
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

private const val RETOUCH = "feature_is_support_ai_retouch"
private const val STORAGE = "com.oplus.gallery.framework.abilities.config.storage.OtherSystemStorage"
// R8 renames the storage class in each gallery build: 17.31.12 and the one on ColorOS 17.0.2.301.
private val storageOwners = setOf(STORAGE, "com.oplus.aiunit.vision.u620", "com.oplus.aiunit.vision.r520")

/** What each option answers to the gallery's own "is this supported" questions. Verified against gallery 17.24.79. */
internal val galleryGates: Map<Option, Map<String, Boolean>> = mapOf(
    Option.GalleryRetouch to mapOf(RETOUCH to true),
    Option.GalleryCreationTab to mapOf("feature_is_creation_tab_enabled" to true),
    Option.GalleryGradientBlur to mapOf("feature_is_gradient_blur_supported" to true),
    Option.GalleryGradientStroke to mapOf("feature_is_gradient_stroke_supported" to true),
    Option.GalleryBeverageSticker to mapOf("feature_is_support_beverage_sticker" to true),
    Option.GalleryBlur to mapOf("feature_is_support_blurring" to true),
    Option.GalleryCaption to mapOf("feature_is_support_caption" to true),
    Option.GalleryCollageLive to mapOf("feature_is_support_collage_live_photo" to true),
    Option.GalleryCollageLiveSticker to mapOf("feature_is_support_collage_live_sticker" to true),
    Option.GalleryCollageMultilayer to mapOf("feature_is_support_collage_multilayer_sticker" to true),
    Option.GalleryCollagePopout to mapOf("feature_is_support_collage_popout" to true),
    Option.GalleryCollageDirection to mapOf("feature_is_support_collage_popout_direction" to true),
    Option.GalleryCollageVideo to mapOf("feature_is_support_collage_video_sticker" to true),
    Option.GalleryLiveSticker to mapOf("feature_is_support_live_sticker" to true),
    Option.GalleryPalette to mapOf("feature_is_support_color_palette" to true),
    Option.GalleryProjectSave to mapOf("feature_is_support_project_save" to true),
    Option.GallerySidePane to mapOf("feature_is_support_side_pane" to true),
    Option.GalleryLightTheme to mapOf("feature_is_support_photo_page_light_theme" to true),
    Option.GalleryThumbLine to mapOf("feature_is_support_photo_thumb_line" to true),
    Option.GalleryMultiView to mapOf("feature_is_support_timeline_page_multi_view_switch" to true),
    Option.GalleryVideoWallpaper to mapOf("feature_is_support_video_wallpaper" to true),
    Option.GalleryPlaybackSpeed to mapOf("feature_support_playback_speed" to true),
    Option.GalleryGif to mapOf("feature_is_support_gif_synthesis" to true),
    Option.GalleryLiveCreation to mapOf("feature_is_support_live_creation" to true),
    Option.GalleryLiveEdit to mapOf("feature_is_support_live_content_edit" to true),
    Option.GalleryLiveSlow to mapOf("feature_is_support_live_photo_slow_motion" to true),
    Option.GalleryLive4k to mapOf("feature_is_support_olive_4k_edit" to true),
    Option.GalleryLiveCover to mapOf("feature_is_support_olive_cover_frame_enhancer" to true),
    Option.GalleryLiveDuration to mapOf("feature_is_support_olive_export_dynamic_duration" to true),
    Option.GalleryVideoToLive to mapOf("feature_is_support_video_extract_olive" to true),
    Option.GalleryRawEdit to mapOf("feature_is_support_raw_edit" to true),
    Option.GalleryLiveHeif to mapOf("feature_is_support_olive_heif" to true),
    Option.GalleryAiEliminate to mapOf("feature_is_support_ai_eliminate" to true, "feature_is_device_support_ai_eliminate" to true),
    Option.GalleryAiEliminateLocal to mapOf("feature_is_support_ai_eliminate_local" to true),
    Option.GalleryAiMatting to mapOf("feature_is_support_ai_matting" to true),
    Option.GalleryAiDeblur to mapOf("feature_is_support_ai_deblur" to true),
    Option.GalleryAiDereflection to mapOf("feature_is_support_ai_dereflection" to true),
    Option.GalleryAiLighting to mapOf("feature_is_support_ai_lighting" to true),
    Option.GalleryAiLightingLocal to mapOf("feature_is_support_ai_lighting_local" to true),
    Option.GalleryAiBestTake to mapOf("feature_is_support_ai_best_take" to true),
    Option.GalleryAiComposition to mapOf("feature_is_support_ai_composition" to true),
    Option.GalleryAiQuality to mapOf("feature_is_support_image_quality_enhance" to true),
    Option.GalleryAiIdPhoto to mapOf("feature_is_support_ai_id_photo" to true),
    Option.GalleryPortraitBlur to mapOf("feature_is_support_portraitblur" to true),
    Option.GalleryAiRealmeEliminate to mapOf("feature_is_support_ai_eliminate_rm" to true),
    Option.GalleryAiRealmeDeblur to mapOf("feature_is_support_rm_ai_deblur" to true),
)

private val gateOwners: Map<String, List<Pair<Option, Boolean>>> = buildMap<String, MutableList<Pair<Option, Boolean>>> {
    for ((option, gates) in galleryGates) for ((key, value) in gates) getOrPut(key) { mutableListOf() } += option to value
}

/** Null means run the gallery's own check, also when the switch of a known question is off. */
internal fun galleryAnswer(key: String?, enabled: (Option) -> Boolean): Boolean? =
    gateOwners[key]?.firstOrNull { enabled(it.first) }?.second

internal fun AppHost.galleryOptions() {
    val gated = galleryGates.keys.toTypedArray()
    group("gallery feature checks", *gated) { galleryChecks() }
    group("gallery AI retouch support", Option.GalleryRetouch) { galleryRetouch() }
    // Compiled callers may hold an inlined check. Only the ones an enabled option needs are revisited.
    for ((option, gates) in galleryGates) if (option != Option.GalleryRetouch)
        group("gallery callers of ${option.key}", option) { galleryCallers(gates.keys).forEach(::deoptimize) }
    group("gallery delete countdown", Option.GalleryCountdown) { galleryCountdown() }
}

private fun booleanResult(name: String) = name == "boolean" || name == "java.lang.Boolean" || name == "java.lang.Object"

private fun AppHost.storageCheck(): MethodData = symbols.find(RETOUCH).single {
    it.isMethod && it.className in storageOwners && booleanResult(it.returnTypeName) && it.paramCount in 1..2 &&
        !Modifier.isStatic(it.modifiers) && (it.paramCount == 1 || it.paramTypeNames[1] == "boolean")
}

/** (key, default) readers beside the storage class. The same class has contains(key), which is not a value read. */
internal fun galleryKeyReader(returnType: String, args: List<String>) = returnType == "boolean" &&
    (args == listOf("int", TEXT.name, "boolean") || args == listOf(TEXT.name, "boolean", "boolean"))

private fun isReader(data: MethodData) = data.isMethod && Modifier.isStatic(data.modifiers) &&
    galleryKeyReader(data.returnTypeName, data.paramTypeNames)

private fun AppHost.stringReaders(): List<MethodData> = symbols.remember("gallery string readers") {
    val facade = symbols.dex.findMethod {
        matcher { usingStrings("feature_is_support_ai_matting"); paramTypes(); returnType = "java.lang.Object" }
    }.flatMap { it.invokes }.filter(::isReader).distinctBy { it.descriptor }.single()
    // Some pages skip Kotlin's default-argument wrapper and call the reader under it.
    (listOf(facade) + facade.invokes.filter { it.className == facade.className && isReader(it) }).distinctBy { it.descriptor }
}

private fun AppHost.galleryChecks() {
    val reached = ConcurrentHashMap.newKeySet<String>()
    fun answer(key: String?): Boolean? = galleryAnswer(key, ::enabled)?.also {
        if (reached.add(checkNotNull(key))) note("Native eligibility reached: $key=$it")
    }
    val data = storageCheck()
    val check = reflect(data)
    val node = check.parameterTypes[0]
    val getter = symbols.remember("gallery key getter") {
        data.invokes.filter { it.isMethod && it.paramCount == 0 && it.returnTypeName == TEXT.name && it.name != "toString" &&
            runCatching { require(it.className).isAssignableFrom(node) }.getOrDefault(false) }.distinctBy { it.descriptor }
    }.single().let(::reflect)
    around(check) { call ->
        answer(runCatching { getter.invoke(call.getArg(0)) as? String }.getOrNull()) ?: call.proceed()
    }
    check(installed(check))
    for (reader in stringReaders().map(::reflect)) {
        val index = reader.parameterTypes.indexOf(TEXT)
        around(reader) { call -> answer(call.getArg(index) as? String) ?: call.proceed() }
        check(installed(reader))
    }
    symbols.remember("gallery check callers") { data.callers.filter { it.isMethod }.distinctBy { it.descriptor } }
        .forEach { caller -> method(caller)?.let(::deoptimize) }
}

private fun AppHost.method(data: MethodData): Method? = runCatching { reflect(data) }.getOrNull()

private fun AppHost.galleryCallers(keys: Set<String>): List<Method> =
    symbols.remember("gallery callers " + keys.sorted().joinToString(",")) {
        stringReaders().flatMap { it.callers }.filter { it.isMethod && it.usingStrings.any(keys::contains) }.distinctBy { it.descriptor }
    }.mapNotNull(::method)

private fun AppHost.galleryRetouch() {
    fun supports(data: Collection<MethodData>) = data.filter {
        it.isMethod && it.paramCount == 0 && booleanResult(it.returnTypeName) && !Modifier.isAbstract(it.modifiers)
    }.distinctBy { it.descriptor }
    val data = symbols.remember("gallery retouch support") {
        supports(symbols.find("os.graphic.gallery.photoeditor.ai_retoucher")).ifEmpty {
            supports(symbols.find("[isSupportAiRetouch] unsupported, osVersion:").flatMap { log ->
                symbols.dex.getClassData(log.className)?.methods.orEmpty().filter { it.isConstructor }.flatMap { it.callers }
            })
        }
    }.single()
    guarded(reflect(data), Option.GalleryRetouch) { true }
    symbols.remember("gallery retouch callers") { data.callers.filter { it.isMethod }.distinctBy { it.descriptor } }
        .forEach { caller -> method(caller)?.let(::deoptimize) }
}

/** The confirmation stays. Only the wait before its button works is over at once. */
private fun AppHost.galleryCountdown() {
    val dialog = symbols.find("showActionDialog: center dialog is showing").single { it.returnTypeName == "void" }
    val timer = symbols.remember("gallery delete timer") {
        dialog.invokes.filter { it.isConstructor &&
            it.paramTypeNames == listOf(Button::class.java.name, TEXT.name, Resources::class.java.name) &&
            CountDownTimer::class.java.isAssignableFrom(require(it.className)) }.distinctBy { it.descriptor }
    }.single().let { require(it.className) }
    val finish = checkNotNull(timer.declares("onFinish", UNIT))
    guarded(CountDownTimer::class.java.getDeclaredMethod("start"), Option.GalleryCountdown) { call ->
        if (timer.isInstance(call.thisObject)) {
            finish.invoke(call.thisObject)
            call.thisObject
        } else call.proceed()
    }
    deoptimize(reflect(dialog))
}
