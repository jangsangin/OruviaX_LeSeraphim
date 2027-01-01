package com.mi.oruviax.ui

import androidx.annotation.StringRes
import com.mi.oruviax.R

internal data class ProjectReference(
    @StringRes val name: Int,
    @StringRes val credit: Int,
    val url: String,
    val detail: ReferenceDetail? = null,
)

internal data class ReferenceGroup(
    @StringRes val title: Int,
    val items: List<ProjectReference>,
)

private const val ANDROIDX = "https://developer.android.com/jetpack/androidx/releases/"

private const val ANDROIDX_SOURCE = "https://android.googlesource.com/platform/frameworks/support/+/androidx-main/"

internal val projectReferences: List<ReferenceGroup> = listOf(
    ReferenceGroup(
        R.string.project_references_ui,
        listOf(
            ProjectReference(
                R.string.project_name_coui_open, R.string.credit_coui_open,
                "https://github.com/MiToverG422/COUI-OPEN-17",
                ReferenceDetail(":coui-open-17"),
            ),
            ProjectReference(
                R.string.project_name_compose, R.string.credit_androidx,
                "https://developer.android.com/develop/ui/compose",
                ReferenceDetail("androidx.compose.ui:ui",
                    source = "${ANDROIDX_SOURCE}compose/ui/"),
            ),
            ProjectReference(
                R.string.project_name_material, R.string.credit_androidx,
                "${ANDROIDX}compose-material3",
                ReferenceDetail("androidx.compose.material3:material3",
                    source = "${ANDROIDX_SOURCE}compose/material3/"),
            ),
            ProjectReference(
                R.string.project_name_dynamic_animation, R.string.credit_androidx,
                "${ANDROIDX}dynamicanimation",
                ReferenceDetail("androidx.dynamicanimation:dynamicanimation",
                    source = "${ANDROIDX_SOURCE}dynamicanimation/"),
            ),
            ProjectReference(
                R.string.project_name_liquid_glass, R.string.credit_kyant,
                "https://github.com/Kyant0/AndroidLiquidGlass",
                ReferenceDetail("Kyant0/AndroidLiquidGlass",
                    version = "2.0.1", revision = "65ab177e90e5c1d8c62e70cf7755841982da65f6"),
            ),
            ProjectReference(
                R.string.project_name_shapes, R.string.credit_kyant,
                "https://github.com/Kyant0/Shapes",
                ReferenceDetail("io.github.kyant0:shapes"),
            ),
        ),
    ),
    ReferenceGroup(
        R.string.agreement_group_module,
        listOf(
            // The runtime, compiler and core come from the same YukiHook project.
            ProjectReference(
                R.string.project_name_yuki, R.string.credit_highcapable,
                "https://github.com/HighCapable/YukiHook",
                ReferenceDetail("com.highcapable.yukihookapi:yukihook-core"),
            ),
            ProjectReference(
                R.string.project_name_xposed_api, R.string.credit_libxposed,
                "https://github.com/libxposed/api",
                ReferenceDetail("io.github.libxposed:api"),
            ),
            ProjectReference(
                R.string.project_name_xposed_service, R.string.credit_libxposed,
                "https://github.com/libxposed/service",
                ReferenceDetail("io.github.libxposed:service"),
            ),
            ProjectReference(
                R.string.onextbox_reference_dexkit_title, R.string.onextbox_reference_dexkit_summary,
                "https://github.com/LuckyPray/DexKit",
                ReferenceDetail("org.luckypray:dexkit"),
            ),
        ),
    ),
    ReferenceGroup(
        R.string.project_references_features,
        listOf(
            ProjectReference(
                R.string.onextbox_reference_luckytool_title, R.string.onextbox_reference_luckytool_summary,
                "https://github.com/luckyzyx/LuckyTool",
                ReferenceDetail("luckyzyx/LuckyTool"),
            ),
            ProjectReference(
                R.string.onextbox_reference_inxlocker_title, R.string.onextbox_reference_inxlocker_summary,
                "https://github.com/Chimioo/InxLocker",
                ReferenceDetail("Chimioo/InxLocker"),
            ),
            ProjectReference(
                R.string.onextbox_reference_corepatch_title, R.string.credit_corepatch,
                "https://github.com/LSPosed/CorePatch",
                ReferenceDetail("LSPosed/CorePatch",
                    revision = "ddf87bb5fb2bb2eb962992103abf0b225952d738"),
            ),
            ProjectReference(
                R.string.onextbox_reference_nrfr_title, R.string.onextbox_reference_nrfr_summary,
                "https://github.com/Ackites/Nrfr",
                ReferenceDetail("Ackites/Nrfr"),
            ),
            ProjectReference(
                R.string.onextbox_reference_browser_purify_title, R.string.onextbox_reference_browser_purify_summary,
                "https://github.com/fentia/oppo-browser-purify",
                ReferenceDetail("fentia/oppo-browser-purify",
                    revision = "adb32d0aa7c7f34cbd030316258fb3828fb5be2b",
                    licenseAsset = "third_party/oppo-browser-purify/LICENSE"),
            ),
            ProjectReference(
                R.string.project_name_color_utilities, R.string.credit_google,
                "https://github.com/material-foundation/material-color-utilities",
                ReferenceDetail("material-foundation/material-color-utilities",
                    revision = "dd62982dfdefdfc9232ce8d76e122fb1c6d188ae"),
            ),
            ProjectReference(
                R.string.project_name_tyme, R.string.credit_tyme,
                "https://github.com/6tail/tyme4j",
                ReferenceDetail("cn.6tail:tyme4j"),
            ),
            ProjectReference(
                R.string.project_name_twemoji, R.string.credit_twemoji,
                "https://github.com/discord/twemoji",
                ReferenceDetail("discord/twemoji",
                    revision = "187e1b77ee80532eb584bcf62a2266942fa39cf9"),
            ),
            ProjectReference(
                R.string.project_name_material_icons, R.string.credit_google,
                "https://developer.android.com/reference/kotlin/androidx/compose/material/icons/Icons.Rounded",
                ReferenceDetail("MaterialIcons.Rounded",
                    version = "1.7.8", source = "https://github.com/google/material-design-icons"),
            ),
        ),
    ),
    ReferenceGroup(
        R.string.project_references_libraries,
        listOf(
            ProjectReference(
                R.string.project_name_activity, R.string.credit_androidx,
                "${ANDROIDX}activity",
                ReferenceDetail("androidx.activity:activity-compose",
                    source = "${ANDROIDX_SOURCE}activity/"),
            ),
            ProjectReference(
                R.string.project_name_lifecycle, R.string.credit_androidx,
                "${ANDROIDX}lifecycle",
                ReferenceDetail("androidx.lifecycle:lifecycle-runtime-compose",
                    source = "${ANDROIDX_SOURCE}lifecycle/"),
            ),
            ProjectReference(
                R.string.project_name_navigation, R.string.credit_androidx,
                "${ANDROIDX}navigation3",
                ReferenceDetail("androidx.navigation3:navigation3-runtime",
                    source = "${ANDROIDX_SOURCE}navigation3/"),
            ),
            ProjectReference(
                R.string.project_name_navigation_event, R.string.credit_androidx,
                "${ANDROIDX}navigationevent",
                ReferenceDetail("androidx.navigationevent:navigationevent-compose",
                    source = "${ANDROIDX_SOURCE}navigationevent/"),
            ),
            ProjectReference(
                R.string.project_name_serialization, R.string.credit_jetbrains,
                "https://github.com/Kotlin/kotlinx.serialization",
                ReferenceDetail("org.jetbrains.kotlinx:kotlinx-serialization-json"),
            ),
            ProjectReference(
                R.string.project_name_core, R.string.credit_androidx,
                "${ANDROIDX}core",
                ReferenceDetail("androidx.core:core-ktx",
                    source = "${ANDROIDX_SOURCE}core/"),
            ),
            ProjectReference(
                R.string.project_name_annotation, R.string.credit_androidx,
                "${ANDROIDX}annotation",
                ReferenceDetail("androidx.annotation:annotation",
                    source = "${ANDROIDX_SOURCE}annotation/"),
            ),
            ProjectReference(
                R.string.project_name_coroutines, R.string.credit_jetbrains,
                "https://github.com/Kotlin/kotlinx.coroutines",
                ReferenceDetail("org.jetbrains.kotlinx:kotlinx-coroutines-android"),
            ),
            ProjectReference(
                R.string.project_name_concurrent, R.string.credit_androidx,
                "${ANDROIDX}concurrent",
                ReferenceDetail("androidx.concurrent:concurrent-futures",
                    source = "${ANDROIDX_SOURCE}concurrent/"),
            ),
        ),
    ),
    ReferenceGroup(
        R.string.agreement_group_indirect,
        listOf(
            ProjectReference(
                R.string.project_name_androidx, R.string.credit_androidx,
                "https://developer.android.com/jetpack/androidx",
                ReferenceDetail("androidx",
                    source = ANDROIDX_SOURCE),
            ),
            ProjectReference(
                R.string.project_name_better_android, R.string.credit_highcapable,
                "https://github.com/BetterAndroid/BetterAndroid",
                ReferenceDetail("com.highcapable.betterandroid:ui-extension"),
            ),
            ProjectReference(
                R.string.project_name_kavaref, R.string.credit_highcapable,
                "https://github.com/HighCapable/KavaRef",
                ReferenceDetail("com.highcapable.kavaref:kavaref-core"),
            ),
            ProjectReference(
                R.string.project_name_hidden_api, R.string.credit_lsposed,
                "https://github.com/LSPosed/AndroidHiddenApiBypass",
                ReferenceDetail("org.lsposed.hiddenapibypass:hiddenapibypass"),
            ),
            ProjectReference(
                R.string.project_name_guava, R.string.credit_google,
                "https://github.com/google/guava",
                ReferenceDetail("com.google.guava:listenablefuture"),
            ),
            ProjectReference(
                R.string.project_name_annotations, R.string.credit_jetbrains,
                "https://github.com/JetBrains/java-annotations",
                ReferenceDetail("org.jetbrains:annotations"),
            ),
            ProjectReference(
                R.string.project_name_jspecify, R.string.credit_jspecify,
                "https://github.com/jspecify/jspecify",
                ReferenceDetail("org.jspecify:jspecify"),
            ),
            ProjectReference(
                R.string.project_name_compose_mp, R.string.credit_jetbrains,
                "https://github.com/JetBrains/compose-multiplatform",
                ReferenceDetail("org.jetbrains.compose.ui:ui"),
            ),
        ),
    ),
    ReferenceGroup(
        R.string.project_references_tools,
        listOf(
            ProjectReference(
                R.string.project_name_kotlin, R.string.credit_jetbrains,
                "https://kotlinlang.org/",
                ReferenceDetail("org.jetbrains.kotlin:kotlin-gradle-plugin",
                    source = "https://github.com/JetBrains/kotlin"),
            ),
            ProjectReference(
                R.string.project_name_gradle, R.string.credit_gradle,
                "https://gradle.org/",
                ReferenceDetail("gradle/gradle",
                    source = "https://github.com/gradle/gradle"),
            ),
            ProjectReference(
                R.string.project_name_agp, R.string.credit_androidx,
                "https://developer.android.com/build",
                ReferenceDetail("com.android.tools.build:gradle",
                    source = "https://android.googlesource.com/platform/tools/base/"),
            ),
            ProjectReference(
                R.string.project_name_ksp, R.string.credit_ksp,
                "https://github.com/google/ksp",
                ReferenceDetail("com.google.devtools.ksp:symbol-processing-gradle-plugin"),
            ),
            ProjectReference(
                R.string.project_name_r8, R.string.credit_r8,
                "https://r8.googlesource.com/r8/",
                ReferenceDetail("com.android.tools:r8"),
            ),
            ProjectReference(
                R.string.project_name_junit, R.string.credit_junit,
                "https://junit.org/junit4/",
                ReferenceDetail("junit:junit",
                    source = "https://github.com/junit-team/junit4"),
            ),
            ProjectReference(
                R.string.project_name_androidx_test, R.string.credit_androidx,
                "https://developer.android.com/training/testing/instrumented-tests/androidx-test-libraries/runner",
                ReferenceDetail("androidx.test:runner",
                    source = "https://github.com/android/android-test"),
            ),
            ProjectReference(
                R.string.project_name_compose_test, R.string.credit_androidx,
                "https://developer.android.com/develop/ui/compose/testing",
                ReferenceDetail("androidx.compose.ui:ui-test-junit4",
                    source = "${ANDROIDX_SOURCE}compose/ui/ui-test/"),
            ),
        ),
    ),
)
