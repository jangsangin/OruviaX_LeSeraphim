import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.variant.BuildConfigField
import com.android.build.api.variant.ScopedArtifacts
import com.android.tools.r8.Diagnostic
import com.android.tools.r8.DiagnosticsHandler
import com.android.tools.r8.diagnostic.MissingDefinitionInfo
import com.android.tools.r8.diagnostic.MissingDefinitionsDiagnostic
import com.android.tools.r8.origin.Origin
import com.android.tools.r8.tracereferences.TraceReferences
import com.android.tools.r8.tracereferences.TraceReferencesCommand
import com.android.tools.r8.utils.StringDiagnostic
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.Properties
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Keep ONextBox's release series and Git numbering across the branch split.
val versionBase = "17.0.0"
fun gitOutput(vararg args: String): String = providers.exec {
    workingDir(rootProject.projectDir)
    commandLine("git", *args)
}.standardOutput.asText.get().trim()

check(gitOutput("rev-parse", "--is-shallow-repository") == "false") {
    "OruviaX versioning requires a complete Git history. Fetch the remaining commits before building."
}
val commitCount = gitOutput("rev-list", "--count", "HEAD").toInt()
require(commitCount in 1..9_999) { "The fourth version segment must fit in four digits." }
val buildChannel = providers.gradleProperty("ORUVIAX_BUILD_CHANNEL")
    .orElse(providers.gradleProperty("ONEXTBOX_BUILD_CHANNEL"))
    .orElse("release").get().trim().lowercase()
val versionChannel = when (buildChannel) {
    "release" -> "Release"
    "pre-release", "prerelease" -> "Pre-Release"
    "ci" -> "CI"
    else -> error("ORUVIAX_BUILD_CHANNEL must be release, pre-release or ci.")
}
val ciSuffix = "-CI-${gitOutput("rev-parse", "--short=8", "HEAD")}"
val baseVersionName = "$versionBase.$commitCount"
val androidVersionCode = 10_000 + commitCount

// Preserve ONextBox's reproducible packaging override. A plain sync, lint or
// unit test run must not change BuildConfig just because the clock advanced.
val packagingRequested = gradle.startParameter.taskNames.any {
    val task = it.substringAfterLast(':').lowercase()
    task == "build" || listOf("assemble", "bundle", "package", "install", "connected").any(task::startsWith)
}
val buildTimestamp = providers.gradleProperty("ORUVIAX_BUILD_TIMESTAMP")
    .orElse(providers.gradleProperty("ONEXTBOX_BUILD_TIMESTAMP")).orNull?.let {
    it.toLongOrNull()?.takeIf { millis -> millis > 0 }
        ?: error("ORUVIAX_BUILD_TIMESTAMP must be a positive epoch time in milliseconds")
} ?: if (packagingRequested) System.currentTimeMillis() else 0L
val buildTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC+8'", Locale.ROOT)
    .withZone(ZoneId.of("Asia/Shanghai")).format(Instant.ofEpochMilli(buildTimestamp))

// Signing values can come from Gradle properties, environment variables or a local properties file.
val localSigning = Properties().apply {
    val source = rootProject.file("signing.properties")
    if (source.isFile) source.inputStream().use { load(it) }
}
fun signingValue(key: String): String? = (providers.gradleProperty(key).orNull
    ?: providers.environmentVariable(key).orNull ?: localSigning.getProperty(key))?.takeIf { it.isNotBlank() }

val releaseStore = signingValue("ORUVIAX_RELEASE_STORE_FILE")?.let { rootProject.file(it) }
val releasePassword = signingValue("ORUVIAX_RELEASE_STORE_PASSWORD")
val releaseAlias = signingValue("ORUVIAX_RELEASE_KEY_ALIAS")
val releaseKeyPassword = signingValue("ORUVIAX_RELEASE_KEY_PASSWORD")
val hasReleaseKey = releaseStore?.isFile == true && releasePassword != null &&
    releaseAlias != null && releaseKeyPassword != null
val isGithubBuild = providers.environmentVariable("GITHUB_ACTIONS").orNull == "true"
val ciTestSigning = buildChannel == "ci" &&
    providers.gradleProperty("ORUVIAX_CI_SIGN_RELEASE_WITH_DEBUG").orNull == "true"
check(hasReleaseKey || listOf(releaseStore, releasePassword, releaseAlias, releaseKeyPassword).all { it == null }) {
    "Incomplete OruviaX signing settings or missing keystore"
}

// Isolated donor bytecode links to SystemUI's Compose runtime, never the module's Compose.
val c16Smali = configurations.create("c16Smali")
dependencies { c16Smali("org.smali:smali:2.5.2") }
val c16Assets = layout.buildDirectory.dir("generated/c16StackedSignal/assets")
val assembleC16StackedSignal = tasks.register<JavaExec>("assembleC16StackedSignal") {
    classpath = c16Smali
    mainClass.set("org.jf.smali.Main")
    inputs.dir("src/c16StackedSignal")
    outputs.file(c16Assets.map { it.file("c16-stacked-signal.dex") })
    doFirst {
        val output = c16Assets.get().file("c16-stacked-signal.dex").asFile
        output.parentFile.mkdirs()
        args = listOf("assemble", file("src/c16StackedSignal").absolutePath, "-o", output.absolutePath)
    }
}
tasks.named("preBuild").configure { dependsOn(assembleC16StackedSignal) }

android {
    sourceSets.getByName("main").assets.directories.add(c16Assets.get().asFile.path)
    namespace = "com.mi.oruviax"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    // Smart search indexes every supported language offline, including those
    // absent from the device's preferred locales at install time.
    bundle {
        language { enableSplit = false }
    }

    defaultConfig {
        applicationId = "com.mi.oruviax"
        minSdk = 35
        targetSdk = 37
        versionCode = androidVersionCode
        versionName = if (buildChannel == "ci") "$baseVersionName$ciSuffix" else baseVersionName
        buildConfigField("String", "VERSION_CHANNEL", "\"$versionChannel\"")
        buildConfigField("String", "APP_VERSION_CODE_LABEL", "\"EX01\"")
        buildConfigField("String", "APP_BUILD_TIME", "\"$buildTime\"")
        buildConfigField("long", "APP_BUILD_TIMESTAMP", "${buildTimestamp}L")
        buildConfigField("String", "YUKIHOOK_VERSION", "\"${libs.versions.yukihook.get()}\"")
        buildConfigField("String", "LIBXPOSED_API_VERSION", "\"${libs.versions.libxposed.get()}\"")
        buildConfigField("String", "MATERIAL3", "\"${libs.versions.material3Expressive.get()}\"")
        testInstrumentationRunner = "com.mi.oruviax.OruviaTestRunner"
    }

    val externalSigning = if (hasReleaseKey) signingConfigs.create("oruviaxRelease") {
        storeFile = releaseStore
        storePassword = releasePassword
        keyAlias = releaseAlias
        keyPassword = releaseKeyPassword
    } else null
    buildTypes {
        getByName("debug") {
            isDefault = false
            if (isGithubBuild) {
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
                if (externalSigning != null) signingConfig = externalSigning
            }
        }
        create("debugSlim") {
            initWith(getByName("release"))
            isDefault = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            isDebuggable = false
            isProfileable = true
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "debug-slim.pro")
            testProguardFile("debug-slim-tests.pro")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = externalSigning ?: if (ciTestSigning) signingConfigs.getByName("debug") else null
        }
    }
    // Android has a single instrumentation target per application module.
    // Only opt back into debug when reproducing a debugger-specific problem.
    testBuildType = providers.gradleProperty("oruviax.testBuildType").orElse("debugSlim").get()

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

tasks.matching { it.name == "validateSigningRelease" || it.name == "packageRelease" || it.name == "signReleaseBundle" }
    .configureEach {
        doFirst {
            check(hasReleaseKey || ciTestSigning) {
                "Configure the OruviaX release signing properties as described in the README."
            }
        }
    }

kotlin {
    compilerOptions.jvmTarget.set(JvmTarget.JVM_21)
}

// The test APK shares the app's Compose, AndroidX and Kotlin runtime. R8 sees
// the app first, so trace what the runner and tests call before shrinking it.
abstract class TraceTestApi : DefaultTask() {
    @get:Classpath abstract val appJars: ListProperty<RegularFile>
    @get:Classpath abstract val appDirs: ListProperty<Directory>
    @get:Classpath abstract val testJars: ListProperty<RegularFile>
    @get:Classpath abstract val testDirs: ListProperty<Directory>
    @get:Classpath abstract val boot: ListProperty<RegularFile>
    @get:OutputFile abstract val rules: RegularFileProperty

    // TraceReferences groups unrelated misses into one diagnostic. Only omit a symbol
    // when every reference comes from its known optional test-library callers.
    private class TestApiDiagnostics : DiagnosticsHandler {
        private val activityStarts = listOf(
            "android.app.Activity, android.content.Intent, int",
            "android.app.Activity, android.content.Intent, int, android.os.Bundle",
            "android.app.Activity, android.content.Intent, int, android.os.Bundle, android.os.UserHandle",
            "android.app.Fragment, android.content.Intent, int, android.os.Bundle",
            "java.lang.String, android.content.Intent, int, android.os.Bundle",
        ).map { tail ->
            "android.app.Instrumentation\$ActivityResult androidx.test.internal.runner.hidden." +
                "ExposedInstrumentationApi.execStartActivity(android.content.Context, android.os.IBinder, android.os.IBinder, $tail)"
        }

        private fun warningFor(missing: MissingDefinitionInfo): String? {
            val symbol = when {
                missing.isMissingClass -> missing.asMissingClass().classReference.typeName
                missing.isMissingMethod -> missing.asMissingMethod().methodReference.toSourceString()
                else -> return missing.diagnosticMessage
            }
            val optionalCallers = when (symbol) {
                "android.test.AndroidTestCase", "android.test.InstrumentationTestCase",
                "void android.test.AndroidTestCase.setContext(android.content.Context)",
                "void android.test.InstrumentationTestCase.injectInstrumentation(android.app.Instrumentation)" ->
                    setOf("androidx.test.internal.runner.junit3.AndroidTestResult")
                in activityStarts -> setOf("androidx.test.runner.MonitoringInstrumentation")
                "java.beans.BeanInfo", "java.beans.IntrospectionException", "java.beans.Introspector",
                "java.beans.PropertyDescriptor[] java.beans.BeanInfo.getPropertyDescriptors()",
                "java.beans.BeanInfo java.beans.Introspector.getBeanInfo(java.lang.Class, java.lang.Class)" ->
                    setOf("org.hamcrest.beans.PropertyUtil")
                "java.beans.PropertyDescriptor",
                "java.lang.String java.beans.PropertyDescriptor.getDisplayName()",
                "java.lang.String java.beans.PropertyDescriptor.getName()",
                "java.lang.reflect.Method java.beans.PropertyDescriptor.getReadMethod()" ->
                    setOf(
                        "org.hamcrest.beans.PropertyUtil", "org.hamcrest.beans.HasProperty",
                        "org.hamcrest.beans.HasPropertyWithValue", "org.hamcrest.beans.HasPropertyWithValue\$2",
                        "org.hamcrest.beans.SamePropertyValuesAs", "org.hamcrest.beans.SamePropertyValuesAs\$PropertyMatcher",
                    )
                "javax.lang.model.element.Modifier" -> setOf(
                    "com.google.errorprone.annotations.IncompatibleModifiers",
                    "com.google.errorprone.annotations.RequiredModifiers",
                )
                else -> return missing.diagnosticMessage
            }
            val contexts = missing.referencedFromContexts
            if (contexts.isEmpty()) return missing.diagnosticMessage
            val callers = contexts.map { context ->
                when {
                    context.isMethodContext -> context.asMethodContext().methodReference.holderClass.typeName
                    context.isFieldContext -> context.asFieldContext().fieldReference.holderClass.typeName
                    context.isClassContext -> context.asClassContext().classReference.typeName
                    else -> return missing.diagnosticMessage
                }
            }.toSet()
            val unexpected = callers - optionalCallers
            if (unexpected.isEmpty()) return null
            // R8 may show just one library caller followed by "and N other contexts".
            return "${missing.diagnosticMessage} [unexpected callers: ${unexpected.joinToString()}]"
        }

        override fun warning(diagnostic: Diagnostic) {
            if (diagnostic !is MissingDefinitionsDiagnostic) return super.warning(diagnostic)
            for (missing in diagnostic.missingDefinitions) {
                val message = warningFor(missing) ?: continue
                super.warning(StringDiagnostic(message, diagnostic.origin, diagnostic.position))
            }
        }
    }

    @TaskAction fun trace() {
        // Preserve the shared API names. Separate R8 invocations can otherwise
        // disagree on names of Kotlin DefaultImpls called by Compose test clocks.
        val args = mutableListOf("--keep-rules",
            "--map-diagnostics:MissingDefinitionsDiagnostic", "error", "warning")
        fun add(flag: String, file: File) {
            args.add(flag)
            args.add(file.absolutePath)
        }
        fun classes(flag: String, jars: ListProperty<RegularFile>, dirs: ListProperty<Directory>) {
            jars.get().forEach { add(flag, it.asFile) }
            dirs.get().map { it.asFile }.filter { it.isDirectory }.forEachIndexed { index, dir ->
                val jar = temporaryDir.resolve("$flag-$index.jar")
                JarOutputStream(jar.outputStream().buffered()).use { out ->
                    dir.walkTopDown().filter { it.extension == "class" }.forEach { file ->
                        out.putNextEntry(JarEntry(file.relativeTo(dir).invariantSeparatorsPath))
                        file.inputStream().use { it.copyTo(out) }
                        out.closeEntry()
                    }
                }
                add(flag, jar)
            }
        }
        boot.get().forEach { add("--lib", it.asFile) }
        classes("--target", appJars, appDirs)
        classes("--source", testJars, testDirs)
        add("--output", rules.get().asFile)
        val command = TraceReferencesCommand.parse(args.toTypedArray(), Origin.unknown(), TestApiDiagnostics())
        TraceReferences.run(command.build())
    }
}

androidComponents.onVariants(androidComponents.selector().withBuildType("debugSlim")) { variant ->
    val tests = variant.androidTest ?: return@onVariants
    val androidBoot = androidComponents.sdkComponents.bootClasspath
    val trace = tasks.register<TraceTestApi>("traceDebugSlimTestApi") {
        boot.set(androidBoot)
        rules.set(layout.buildDirectory.file("generated/debugSlim/test-api.pro"))
    }
    variant.artifacts.forScope(ScopedArtifacts.Scope.ALL).use(trace)
        .toGet(ScopedArtifact.CLASSES, TraceTestApi::appJars, TraceTestApi::appDirs)
    tests.artifacts.forScope(ScopedArtifacts.Scope.ALL).use(trace)
        .toGet(ScopedArtifact.CLASSES, TraceTestApi::testJars, TraceTestApi::testDirs)
    variant.proguardFiles.add(trace.flatMap { it.rules })
}

dependencies {
    implementation(libs.yukihook.core)
    implementation(libs.yukihook.runtime.libxposed)
    ksp(libs.yukihook.compiler)
    compileOnly(libs.libxposed.api)
    implementation(libs.libxposed.service)
    implementation(libs.dexkit)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.dynamicanimation)
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(project(":ui-foundation"))
    implementation(project(":coui-open-17"))
    implementation("io.github.kyant0:shapes:1.2.1")
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.tyme4j)
    implementation(libs.androidx.navigation.event)
    implementation(libs.androidx.lifecycle.compose)

    // AndroidJUnit4 and its host must agree on the runtime already supplied by the app.
    constraints {
        add("debugImplementation", "androidx.concurrent:concurrent-futures:1.2.0")
        add("debugSlimImplementation", "androidx.concurrent:concurrent-futures:1.2.0")
    }

    testImplementation(libs.junit)
    testImplementation(libs.libxposed.api)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

// Both dependency verification and the About screen use the variant's selected versions.
// This walks the resolution graph without opening artifacts or resolving test APKs on release builds.
fun resolvedComponents(root: org.gradle.api.artifacts.result.ResolvedComponentResult): Set<org.gradle.api.artifacts.component.ComponentIdentifier> {
    val visited = mutableSetOf<org.gradle.api.artifacts.component.ComponentIdentifier>()
    fun visit(node: org.gradle.api.artifacts.result.ResolvedComponentResult) {
        if (!visited.add(node.id)) return
        node.dependencies.filterIsInstance<org.gradle.api.artifacts.result.ResolvedDependencyResult>()
            .forEach { visit(it.selected) }
    }
    visit(root)
    return visited
}

androidComponents.onVariants { variant ->
    val tools = mapOf(
        "gradle/gradle" to gradle.gradleVersion,
        "com.android.tools.build:gradle" to libs.versions.agp.get(),
        "com.android.tools:r8" to com.android.tools.r8.Version.getVersionString().substringBefore(' '),
        "com.google.devtools.ksp:symbol-processing-gradle-plugin" to libs.versions.ksp.get(),
        "org.jetbrains.kotlin:kotlin-gradle-plugin" to libs.versions.kotlin.get(),
        "io.github.libxposed:api" to libs.versions.libxposed.get(),
        "junit:junit" to libs.versions.junit.get(),
        "androidx.test:runner" to libs.androidx.test.runner.get().version!!,
    )
    val versions = variant.runtimeConfiguration.incoming.resolutionResult.rootComponent.map { root ->
        val modules = resolvedComponents(root)
            .filterIsInstance<org.gradle.api.artifacts.component.ModuleComponentIdentifier>()
            .associate { "${it.group}:${it.module}" to it.version }.toMutableMap()
        // Both the UI and its test library are aligned by the same Compose BOM.
        modules["androidx.compose.ui:ui"]?.let { modules["androidx.compose.ui:ui-test-junit4"] = it }
        modules.putAll(tools)
        val text = modules.toSortedMap().entries.joinToString("|") { (id, version) -> "$id=$version" }
        BuildConfigField("String", '"' + text + '"', "Resolved dependencies for the reference details page")
    }
    checkNotNull(variant.buildConfigFields).put("REFERENCE_VERSIONS", versions)
}

// All variants must use our Android components without a second UI toolkit on the classpath.
val verifyCouiOpen17 = tasks.register("verifyCouiOpen17") {
    group = "verification"
    val classpaths = listOf("debug", "debugSlim", "release").associateWith { variant ->
        configurations.getByName("${variant}RuntimeClasspath").incoming.resolutionResult.rootComponent
    }
    doLast {
        val expected = setOf(":coui-open-17", ":ui-foundation")
        classpaths.forEach { (variant, root) ->
            val visited = resolvedComponents(root.get())
            for (id in visited) {
                if (id is org.gradle.api.artifacts.component.ModuleComponentIdentifier) {
                    check(!id.group.split('.').any { it.equals("coui", ignoreCase = true) } &&
                        !id.module.startsWith("coui-", ignoreCase = true)) {
                        "$variant contains an external COUI dependency $id"
                    }
                }
                if (id is org.gradle.api.artifacts.component.ProjectComponentIdentifier) {
                    check(!id.projectPath.startsWith(":coui-") || id.projectPath == ":coui-open-17") {
                        "$variant contains a legacy project: $id"
                    }
                }
            }
            val projects = visited.filterIsInstance<org.gradle.api.artifacts.component.ProjectComponentIdentifier>()
                .map { it.projectPath }.toSet()
            check(projects.containsAll(expected)) { "$variant missing: ${expected - projects}" }
            logger.lifecycle("$variant uses the local COUI-OPEN 17 modules")
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyCouiOpen17) }
tasks.named("check") { dependsOn(verifyCouiOpen17) }
