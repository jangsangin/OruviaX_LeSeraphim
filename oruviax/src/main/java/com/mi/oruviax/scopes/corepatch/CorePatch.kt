package com.mi.oruviax.scopes.corepatch

import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.graphics.Point
import android.os.Build
import android.util.Log
import com.mi.oruviax.scopes.AppHost
import com.mi.oruviax.scopes.BOOL
import com.mi.oruviax.scopes.INT
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.TEXT
import com.mi.oruviax.scopes.UNIT
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.security.cert.Certificate
import java.util.Arrays

private const val COREPATCH_TAG = "OruviaX-CorePatch"
private const val INSTALL_DISABLE_VERIFICATION = 0x00080000
private const val FALLBACK_SIGNATURE =
    "308203c6308202aea003020102021426d148b7c65944abcf3a683b4c3dd3b139c4ec85300d06092a864886f70d01010b05003074310b3009060355040613025553311330110603550408130a43616c69666f726e6961311630140603550407130d4d6f756e7461696e205669657731143012060355040a130b476f6f676c6520496e632e3110300e060355040b1307416e64726f69643110300e06035504031307416e64726f6964301e170d3139303130323138353233385a170d3439303130323138353233385a3074310b3009060355040613025553311330110603550408130a43616c69666f726e6961311630140603550407130d4d6f756e7461696e205669657731143012060355040a130b476f6f676c6520496e632e3110300e060355040b1307416e64726f69643110300e06035504031307416e64726f696430820122300d06092a864886f70d01010105000382010f003082010a028201010087fcde48d9beaeba37b733a397ae586fb42b6c3f4ce758dc3ef1327754a049b58f738664ece587994f1c6362f98c9be5fe82c72177260c390781f74a10a8a6f05a6b5ca0c7c5826e15526d8d7f0e74f2170064896b0cf32634a388e1a975ed6bab10744d9b371cba85069834bf098f1de0205cdee8e715759d302a64d248067a15b9beea11b61305e367ac71b1a898bf2eec7342109c9c5813a579d8a1b3e6a3fe290ea82e27fdba748a663f73cca5807cff1e4ad6f3ccca7c02945926a47279d1159599d4ecf01c9d0b62e385c6320a7a1e4ddc9833f237e814b34024b9ad108a5b00786ea15593a50ca7987cbbdc203c096eed5ff4bf8a63d27d33ecc963990203010001a350304e300c0603551d13040530030101ff301d0603551d0e04160414a361efb002034d596c3a60ad7b0332012a16aee3301f0603551d23041830168014a361efb002034d596c3a60ad7b0332012a16aee3300d06092a864886f70d01010b0500038201010022ccb684a7a8706f3ee7c81d6750fd662bf39f84805862040b625ddf378eeefae5a4f1f283deea61a3c7f8e7963fd745415153a531912b82b596e7409287ba26fb80cedba18f22ae3d987466e1fdd88e440402b2ea2819db5392cadee501350e81b8791675ea1a2ed7ef7696dff273f13fb742bb9625fa12ce9c2cb0b7b3d94b21792f1252b1d9e4f7012cb341b62ff556e6864b40927e942065d8f0f51273fcda979b8832dd5562c79acf719de6be5aee2a85f89265b071bf38339e2d31041bc501d5e0c034ab1cd9c64353b10ee70b49274093d13f733eb9d3543140814c72f8e003f301c7a00b1872cc008ad55e26df2e8f07441002c4bcb7dc746745f0db"

internal data class CorePatchBootConfig(
    val downgrade: Boolean = false,
    val bypassMinSdk: Boolean = false,
    val bypassVerification: Boolean = false,
    val bypassResourceArsc: Boolean = false,
    val bypassDigest: Boolean = false,
    val bypassExactSigMatch: Boolean = false,
    val usePreviousSignatures: Boolean = false,
    val allowHiddenApisForSystemApps: Boolean = false,
    val bypassSharedUser: Boolean = false,
    val disableVerificationAgent: Boolean = false,
    val bypassBlock: Boolean = false,
) {
    val effectivePrevSig: Boolean get() = usePreviousSignatures && bypassDigest && bypassVerification
    val effectiveSharedUser: Boolean get() = bypassSharedUser && bypassDigest

    val anyActive: Boolean
        get() = downgrade || bypassMinSdk || bypassVerification || bypassResourceArsc ||
            bypassDigest || bypassExactSigMatch || effectivePrevSig || allowHiddenApisForSystemApps ||
            effectiveSharedUser || disableVerificationAgent || bypassBlock
}

internal object CorePatchRules {
    val allOptions = listOf(
        Option.CorePatchDowngrade,
        Option.CorePatchMinSdk,
        Option.CorePatchVerification,
        Option.CorePatchResourceArsc,
        Option.CorePatchDigest,
        Option.CorePatchExactSig,
        Option.CorePatchPrevSig,
        Option.CorePatchHiddenApi,
        Option.CorePatchSharedUser,
        Option.CorePatchDisableVerify,
        Option.CorePatchBypassBlock,
    )

    fun active(option: Option, enabled: (Option) -> Boolean): Boolean = when (option) {
        Option.CorePatchSharedUser -> enabled(Option.CorePatchDigest) && enabled(Option.CorePatchSharedUser)
        Option.CorePatchPrevSig -> enabled(Option.CorePatchDigest) && enabled(Option.CorePatchVerification) &&
            enabled(Option.CorePatchPrevSig)
        else -> enabled(option)
    }

    fun capture(enabled: (Option) -> Boolean): CorePatchBootConfig = CorePatchBootConfig(
        downgrade = active(Option.CorePatchDowngrade, enabled),
        bypassMinSdk = active(Option.CorePatchMinSdk, enabled),
        bypassVerification = active(Option.CorePatchVerification, enabled),
        bypassResourceArsc = active(Option.CorePatchResourceArsc, enabled),
        bypassDigest = active(Option.CorePatchDigest, enabled),
        bypassExactSigMatch = active(Option.CorePatchExactSig, enabled),
        usePreviousSignatures = active(Option.CorePatchPrevSig, enabled),
        allowHiddenApisForSystemApps = active(Option.CorePatchHiddenApi, enabled),
        bypassSharedUser = active(Option.CorePatchSharedUser, enabled),
        disableVerificationAgent = active(Option.CorePatchDisableVerify, enabled),
        bypassBlock = active(Option.CorePatchBypassBlock, enabled),
    )
}

@Volatile
private var bootCorePatchInstalled = false

/** Boot-only system_server package verification overrides. Installs zero hooks when inactive. */
internal fun AppHost.corePatchSystem() {
    if (bootCorePatchInstalled) return
    val cfg = CorePatchRules.capture { enabled(it) }
    if (!cfg.anyActive) return
    bootCorePatchInstalled = true
    val activeOptions = CorePatchRules.allOptions.filter { CorePatchRules.active(it, ::enabled) }.toTypedArray()
    bindFeature("corepatch", *activeOptions) {
        if (cfg.bypassVerification) {
            bind("corepatch:apk-signature-verifier") { installApkSignatureVerifier(cfg) }
            bind("corepatch:apk-signing-block") { installApkSigningBlockUtils() }
            bind("corepatch:message-digest") { installMessageDigest() }
            bind("corepatch:scan-package-utils") { installScanPackageUtils() }
        }
        if (cfg.bypassVerification || cfg.bypassDigest) {
            bind("corepatch:strict-jar-verifier") { installStrictJarVerifier(cfg) }
        }
        if (cfg.bypassVerification || cfg.downgrade || cfg.bypassDigest) {
            bind("corepatch:pms-utils") { installPackageManagerServiceUtils(cfg) }
        }
        if (cfg.bypassDigest) {
            bind("corepatch:keyset-manager") { installKeySetManagerService() }
            bind("corepatch:reconcile-utils") { installReconcilePackageUtils(cfg) }
        }
        if (cfg.bypassDigest || cfg.bypassExactSigMatch) {
            bind("corepatch:signing-details") { installSigningDetails(cfg) }
        }
        if (cfg.effectivePrevSig) {
            bind("corepatch:install-package-helper") { installInstallPackageHelper() }
        }
        if (cfg.effectiveSharedUser) {
            bind("corepatch:shared-user-setting") { installSharedUserSetting() }
        }
        if (cfg.bypassMinSdk) {
            bind("corepatch:min-sdk") { installFrameworkParsingPackageUtils() }
        }
        if (cfg.bypassResourceArsc) {
            bind("corepatch:asset-manager") { installAssetManager() }
        }
        if (cfg.allowHiddenApisForSystemApps) {
            bind("corepatch:application-info") { installApplicationInfo() }
        }
        if (cfg.disableVerificationAgent) {
            bind("corepatch:verifying-session") { installVerifyingSession() }
        }
        if (cfg.bypassBlock) {
            bind("corepatch:nt-config-block") { installNtConfigBlock() }
        }
        Log.i(COREPATCH_TAG, "CorePatch boot hooks installed")
    }
}

@SuppressLint("PrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi", "DiscouragedPrivateApi")
private fun AppHost.installApkSignatureVerifier(cfg: CorePatchBootConfig) {
    val verifier = require("android.util.apk.ApkSignatureVerifier")
    val signingDetails = require("android.content.pm.SigningDetails")
    val signingDetailsCtor = signingDetails.declaredConstructors.first { ctor ->
        ctor.parameterCount == 2 &&
            ctor.parameterTypes[0].componentType == Signature::class.java &&
            ctor.parameterTypes[1] == INT
    }.apply { isAccessible = true }

    val parserException = require("android.content.pm.PackageParser\$PackageParserException")
    val errorField = parserException.getDeclaredField("error").apply { isAccessible = true }

    val strictJarFile = require("android.util.jar.StrictJarFile")
    val strictJarFileCtor = strictJarFile.getDeclaredConstructor(TEXT, BOOL, BOOL).apply { isAccessible = true }
    val findEntry = strictJarFile.declaredMethods.first {
        it.name == "findEntry" && it.parameterCount == 1 && it.parameterTypes[0] == TEXT
    }.apply { isAccessible = true }
    val closeJar = strictJarFile.getDeclaredMethod("close").apply { isAccessible = true }
    val convertToSignatures = verifier.declaredMethods.first {
        it.name == "convertToSignatures" && it.parameterCount == 1
    }.apply { isAccessible = true }

    val parseResult = type("android.content.pm.parsing.result.ParseResult")
    val parseResultIsError = parseResult?.getMethod("isError")
    val parseResultGetErrorCode = parseResult?.getMethod("getErrorCode")
    val parseResultGetResult = parseResult?.getMethod("getResult")
    val withDigests = type("android.util.apk.ApkSignatureVerifier\$SigningDetailsWithDigests")
    val withDigestsCtor = withDigests?.getDeclaredConstructor(signingDetails, Map::class.java)
        ?.apply { isAccessible = true }

    verifier.declaredMethods.filter { it.name == "verifyV1Signature" }.forEach { method ->
        val apkPathIndex = method.parameterTypes.indexOf(TEXT)
        if (apkPathIndex < 0) return@forEach
        around(method) { call ->
            var thrown: Throwable? = null
            var result: Any? = null
            try {
                result = call.proceed()
            } catch (error: Throwable) {
                thrown = error
            }
            var parseError: Int? = null
            if (thrown == null && parseResult != null && method.returnType == parseResult && result != null) {
                if (parseResultIsError?.invoke(result) == true) {
                    parseError = parseResultGetErrorCode?.invoke(result) as? Int
                }
            }
            if (thrown == null && parseError == null) return@around result

            var signaturesBefore: Any? = null
            if (cfg.effectivePrevSig) {
                runCatching {
                    val activityThread = require("android.app.ActivityThread")
                    val app = activityThread.getDeclaredMethod("currentApplication").invoke(null) as? Application
                    val pm = app?.packageManager
                    val apkPath = call.args[apkPathIndex] as? String
                    if (pm != null && apkPath != null) {
                        val archive = pm.getPackageArchiveInfo(apkPath, 0)
                        if (archive != null) {
                            val installed = pm.getPackageInfo(
                                archive.packageName,
                                PackageManager.GET_SIGNING_CERTIFICATES,
                            )
                            signaturesBefore = installed.signingInfo?.signingCertificateHistory
                        }
                    }
                }
            }
            if (signaturesBefore == null && cfg.bypassDigest) {
                runCatching {
                    val jar = strictJarFileCtor.newInstance(call.args[apkPathIndex], true, false)
                    try {
                        val manifest = findEntry.invoke(jar, "AndroidManifest.xml")
                        val loadCerts = verifier.declaredMethods.first {
                            it.name == "loadCertificates" && it.parameterCount == if (parseError == null) 2 else 3
                        }.apply { isAccessible = true }
                        val certs = if (parseError == null) {
                            loadCerts.invoke(null, jar, manifest)
                        } else {
                            val res = requireNotNull(loadCerts.invoke(null, call.args[0], jar, manifest))
                            parseResultGetResult?.invoke(res)
                        }
                        signaturesBefore = convertToSignatures.invoke(null, certs)
                    } finally {
                        runCatching { closeJar.invoke(jar) }
                    }
                }
            }

            var replacement: Any = signingDetailsCtor.newInstance(
                signaturesBefore ?: arrayOf(Signature(FALLBACK_SIGNATURE)),
                1,
            )
            if (withDigestsCtor != null) {
                replacement = withDigestsCtor.newInstance(replacement, null)
            }
            if (thrown != null) {
                val cause = thrown.cause
                val isNoCerts = (thrown.javaClass == parserException && errorField.getInt(thrown) == -103) ||
                    (cause?.javaClass == parserException && errorField.getInt(cause) == -103)
                if (isNoCerts) return@around replacement
                throw thrown
            }
            if (parseError == -103) {
                val input = call.args[0]!!
                input.javaClass.getMethod("reset").invoke(input)
                return@around input.javaClass.getMethod("success", Any::class.java).invoke(input, replacement)
            }
            result
        }
    }

    val minScheme = verifier.getDeclaredMethod("getMinimumSignatureSchemeVersionForTargetSdk", INT)
    around(minScheme) { 0 }
}

private fun AppHost.installApkSigningBlockUtils() {
    val utils = require("android.util.apk.ApkSigningBlockUtils")
    val parseVerity = utils.declaredMethods.first { it.name == "parseVerityDigestAndVerifySourceLength" }
    around(parseVerity) { call -> (call.args[0] as ByteArray).copyOfRange(0, 32) }
    val verifyIntegrity = utils.declaredMethods.first { it.name == "verifyIntegrityForVerityBasedAlgorithm" }
    around(verifyIntegrity) { null }
}

private fun AppHost.installMessageDigest() {
    val digest = require("java.security.MessageDigest")
    val isEqual = digest.getDeclaredMethod("isEqual", ByteArray::class.java, ByteArray::class.java)
    around(isEqual) { call ->
        val fromApk = Thread.currentThread().stackTrace.any {
            it.className.startsWith("android.util.apk.") || it.className.startsWith("android.util.jar.")
        }
        if (fromApk) true else call.proceed()
    }
}

private fun AppHost.installScanPackageUtils() {
    val scanUtils = require("com.android.server.pm.ScanPackageUtils")
    val assertMin = scanUtils.declaredMethods.first { it.name == "assertMinSignatureSchemeIsValid" }
    around(assertMin) { null }
}

@SuppressLint("PrivateApi", "DiscouragedPrivateApi")
private fun AppHost.installStrictJarVerifier(cfg: CorePatchBootConfig) {
    val verifier = require("android.util.jar.StrictJarVerifier")
    if (cfg.bypassVerification) {
        val verifyDigest = verifier.declaredMethods.first {
            it.name == "verifyMessageDigest" && it.returnType == BOOL
        }
        around(verifyDigest) { true }

        val verify = verifier.declaredMethods.first { it.name == "verify" && it.returnType == BOOL }
        around(verify) { true }

        val ctor = verifier.declaredConstructors.first()
        val rollbackField = verifier.declaredFields.first {
            it.name == "signatureSchemeRollbackProtectionsEnforced"
        }.apply { isAccessible = true }
        after(ctor) { call, _ ->
            rollbackField.set(call.thisObject, false)
        }
    }
    if (cfg.bypassDigest && !cfg.effectivePrevSig) {
        val pkcs7 = require("sun.security.pkcs.PKCS7")
        val pkcs7Ctor = pkcs7.declaredConstructors.first {
            it.parameterCount == 1 && it.parameterTypes[0] == ByteArray::class.java
        }.apply { isAccessible = true }
        val getSignerInfos = pkcs7.getDeclaredMethod("getSignerInfos").apply { isAccessible = true }
        val signerInfo = require("sun.security.pkcs.SignerInfo")
        val getChain = signerInfo.getDeclaredMethod("getCertificateChain", pkcs7).apply { isAccessible = true }
        val verifyBytes = verifier.getDeclaredMethod("verifyBytes", ByteArray::class.java, ByteArray::class.java)
        around(verifyBytes) { call ->
            runCatching { call.proceed() }
            val block = pkcs7Ctor.newInstance(call.args[0])
            val signers = getSignerInfos.invoke(block) as? Array<*>
            if (signers.isNullOrEmpty()) return@around null
            val certs = getChain.invoke(signers[0], block)
            (certs as? Collection<*>)?.map { it as Certificate }?.toTypedArray() ?: certs
        }
    }
}

private fun AppHost.installPackageManagerServiceUtils(cfg: CorePatchBootConfig) {
    val utils = require("com.android.server.pm.PackageManagerServiceUtils")
    if (cfg.bypassVerification) {
        val verifySignatures = utils.declaredMethods.first {
            it.name == "verifySignatures" && it.returnType == BOOL
        }
        deoptimize(verifySignatures)
        around(verifySignatures) { false }
    }
    if (cfg.downgrade) {
        utils.declaredMethods.filter {
            !it.isBridge && it.name == "checkDowngrade" && it.returnType == UNIT &&
                it.parameterTypes.lastOrNull()?.name == "android.content.pm.PackageInfoLite"
        }.forEach { method ->
            around(method) { null }
        }
    }
    if (cfg.bypassDigest) {
        val canJoin = utils.declaredMethods.firstOrNull { it.name == "canJoinSharedUserId" }
        if (canJoin != null) deoptimize(canJoin)
    }
}

private fun AppHost.installKeySetManagerService() {
    val keySet = require("com.android.server.pm.KeySetManagerService")
    val shouldBypass = ThreadLocal<Boolean>()
    val shouldCheck = keySet.declaredMethods.first {
        it.name == "shouldCheckUpgradeKeySetLocked" && it.returnType == BOOL
    }
    around(shouldCheck) { call ->
        val inInstall = Arrays.stream(Thread.currentThread().stackTrace).anyMatch { frame ->
            frame.methodName == "preparePackage" ||
                frame.methodName == "reconcileInstallPackages" ||
                frame.methodName == "preparePackageLI" ||
                frame.methodName == "installPackageLI"
        }
        if (inInstall) {
            shouldBypass.set(true)
            true
        } else {
            shouldBypass.set(false)
            call.proceed()
        }
    }
    val checkUpgrade = keySet.declaredMethods.first {
        it.name == "checkUpgradeKeySetLocked" && it.returnType == BOOL
    }
    around(checkUpgrade) { call ->
        if (shouldBypass.get() == true) true else call.proceed()
    }
}

private fun AppHost.installReconcilePackageUtils(cfg: CorePatchBootConfig) {
    val reconcile = require("com.android.server.pm.ReconcilePackageUtils")
    val reconcilePackages = reconcile.declaredMethods.first { it.name == "reconcilePackages" }
    deoptimize(reconcilePackages)
    if (cfg.effectiveSharedUser) {
        reconcile.declaredFields.firstOrNull { it.name == "ALLOW_NON_PRELOADS_SYSTEM_SHAREDUIDS" }?.let { field ->
            UnsafeStaticBoolean.set(field, true)
        }
    }
}

private fun AppHost.installSigningDetails(cfg: CorePatchBootConfig) {
    val signingDetails = require("android.content.pm.SigningDetails")
    if (cfg.bypassDigest) {
        val checkCap = signingDetails.getDeclaredMethod("checkCapability", signingDetails, INT)
        around(checkCap) { call ->
            if ((call.args[1] as Int) and (4 or 16) == 0) true else call.proceed()
        }
        val checkRecover = signingDetails.getDeclaredMethod("checkCapabilityRecover", signingDetails, INT)
        around(checkRecover) { call ->
            if ((call.args[1] as Int) and (4 or 16) == 0) true else call.proceed()
        }
        if (cfg.effectiveSharedUser) {
            val hasAncestor = signingDetails.getDeclaredMethod("hasCommonAncestor", signingDetails)
            around(hasAncestor) { call ->
                val fromVerify = Arrays.stream(Thread.currentThread().stackTrace)
                    .anyMatch { it.methodName == "verifySignatures" }
                if (fromVerify) true else call.proceed()
            }
        }
    }
    if (cfg.bypassExactSigMatch) {
        val exactMatch = signingDetails.getDeclaredMethod("signaturesMatchExactly", signingDetails)
        around(exactMatch) { true }
    }
}

private fun AppHost.installInstallPackageHelper() {
    val helperClass = require("com.android.server.pm.InstallPackageHelper")
    val doesMatch = helperClass.declaredMethods.first { it.name == "doesSignatureMatchForPermissions" }
    val originInvoker = api.getInvoker(doesMatch).setType(XposedInterface.Invoker.Type.ORIGIN)
    val parsedPkgClass = doesMatch.parameterTypes[1]
    val getPackageName = parsedPkgClass.methods.first {
        it.name == "getPackageName" && it.parameterCount == 0
    }.apply { isAccessible = true }

    val lookup: ((Any, String) -> Any?)? = runCatching {
        val pmField = helperClass.getDeclaredField("mPm").apply { isAccessible = true }
        val snapshotMethod = pmField.type.declaredMethods.first {
            it.name == "snapshotComputer" && it.parameterCount == 0
        }.apply { isAccessible = true }
        val getStateMethod = snapshotMethod.returnType.declaredMethods.first {
            it.name == "getPackageStateInternal" && it.parameterTypes.contentEquals(arrayOf(TEXT))
        }.apply { isAccessible = true }
        val getPkgMethod = getStateMethod.returnType.methods.first {
            it.name == "getAndroidPackage" && it.parameterCount == 0
        }.apply { isAccessible = true }
        val resolve: (Any, String) -> Any? = { helper, pkgName ->
            runCatching {
                val computer = snapshotMethod.invoke(pmField.get(helper))
                getStateMethod.invoke(computer, pkgName)?.let { getPkgMethod.invoke(it) }
            }.getOrNull()
        }
        resolve
    }.getOrNull()

    around(doesMatch) { call ->
        val original = call.proceed()
        if (original != false) return@around original
        val parsed = call.args[1] ?: return@around original
        val pkgName = getPackageName.invoke(parsed) as? String ?: return@around original
        val sourcePkg = call.args[0] as? String ?: return@around original
        if (pkgName == sourcePkg) return@around true
        val helper = call.thisObject ?: return@around original
        val oldPkg = lookup?.invoke(helper, pkgName) ?: return@around original
        if (!parsedPkgClass.isInstance(oldPkg)) return@around original
        val matches = runCatching {
            originInvoker.invoke(helper, sourcePkg, oldPkg, call.args[2]) as? Boolean == true
        }.getOrDefault(false)
        if (matches) true else original
    }
}

private fun AppHost.installSharedUserSetting() {
    val sharedUser = require("com.android.server.pm.SharedUserSetting")
    val uidFlagsField = sharedUser.getDeclaredField("uidFlags").apply { isAccessible = true }
    val packagesField = sharedUser.declaredFields.first {
        it.name == "packages" || it.name == "mPackages"
    }.apply { isAccessible = true }

    val pkgSigs = require("com.android.server.pm.PackageSignatures")
    val signingDetailsField = pkgSigs.getDeclaredField("mSigningDetails").apply { isAccessible = true }
    val signingDetails = signingDetailsField.type
    val checkCapability = signingDetails.getDeclaredMethod("checkCapability", signingDetails, INT)
    val originCheck = api.getInvoker(checkCapability).setType(XposedInterface.Invoker.Type.ORIGIN)
    val mergeLineage = signingDetails.getDeclaredMethod("mergeLineageWith", signingDetails, INT)

    fun storage(watched: Any): Any {
        val f = watched.javaClass.declaredFields.firstOrNull { it.name == "mStorage" }
        f?.isAccessible = true
        return f?.get(watched) ?: watched
    }

    fun readDetails(owner: Any): Any? {
        val f = runCatching { owner.javaClass.getDeclaredField("signatures") }.getOrNull()
            ?: owner.javaClass.superclass?.let { runCatching { it.getDeclaredField("signatures") }.getOrNull() }
            ?: return null
        f.isAccessible = true
        val sig = f.get(owner) ?: return null
        return sig.javaClass.getDeclaredField("mSigningDetails").apply { isAccessible = true }.get(sig)
    }

    fun writeDetails(owner: Any, value: Any?) {
        val f = runCatching { owner.javaClass.getDeclaredField("signatures") }.getOrNull()
            ?: owner.javaClass.superclass?.let { runCatching { it.getDeclaredField("signatures") }.getOrNull() }
            ?: return
        f.isAccessible = true
        val sig = f.get(owner) ?: return
        sig.javaClass.getDeclaredField("mSigningDetails").apply { isAccessible = true }.set(sig, value)
    }

    fun reconcileSharedSignatures(self: Any, targetPkg: Any, isRemove: Boolean) {
        if ((uidFlagsField.get(self) as Int) and ApplicationInfo.FLAG_SYSTEM != 0) return
        val sharedSig = readDetails(self) ?: return
        val set = storage(packagesField.get(self) ?: return)
        val valueAt = set.javaClass.declaredMethods.first { it.name == "valueAt" }
        val size = set.javaClass.declaredMethods.first { it.name == "size" }.invoke(set) as Int
        if (size == 0) return
        var touched = false
        var merged: Any? = null
        for (i in 0 until size) {
            var pkg = valueAt.invoke(set, i) ?: continue
            if (pkg == targetPkg) {
                touched = true
                if (isRemove) continue else pkg = targetPkg
            }
            val pkgSig = readDetails(pkg) ?: continue
            val b1 = originCheck.invoke(pkgSig, sharedSig, 0) as Boolean
            val b2 = originCheck.invoke(sharedSig, pkgSig, 0) as Boolean
            if (b1 || b2) return
            merged = if (merged == null) pkgSig else mergeLineage.invoke(merged, pkgSig, 2)
        }
        if (touched && merged != null) writeDetails(self, merged)
    }

    val removePkg = sharedUser.declaredMethods.first { it.name == "removePackage" }
    around(removePkg) { call ->
        val self = call.thisObject
        val arg = call.args.firstOrNull()
        if (self != null && arg != null) runCatching { reconcileSharedSignatures(self, arg, isRemove = true) }
        call.proceed()
    }
    val addPkg = sharedUser.declaredMethods.first { it.name == "addPackage" }
    around(addPkg) { call ->
        val self = call.thisObject
        val arg = call.args.firstOrNull()
        if (self != null && arg != null) runCatching { reconcileSharedSignatures(self, arg, isRemove = false) }
        call.proceed()
    }
}

private fun AppHost.installFrameworkParsingPackageUtils() {
    listOf(
        "android.content.pm.PackageParser",
        "android.content.pm.parsing.ParsingPackageUtils",
        "android.content.pm.parsing.FrameworkParsingPackageUtils",
    ).mapNotNull(::type).flatMap { clazz ->
        clazz.declaredMethods.filter {
            !it.isBridge && it.name == "computeMinSdkVersion" &&
                it.parameterTypes.take(3) == listOf(INT, TEXT, INT)
        }
    }.forEach { method ->
        around(method) { call ->
            val minVers = call.args[0] as Int
            val minCode = call.args[1] as String?
            val platformSdk = call.args[2] as Int
            if (minCode == null && minVers > platformSdk) {
                val args = call.args.toTypedArray()
                args[0] = platformSdk
                call.proceed(args)
            } else {
                call.proceed()
            }
        }
    }
}

private fun AppHost.installAssetManager() {
    val assetManager = require("android.content.res.AssetManager")
    val containsTable = assetManager.getDeclaredMethod("containsAllocatedTable")
    around(containsTable) { false }
}

private fun AppHost.installApplicationInfo() {
    val appInfo = require("android.content.pm.ApplicationInfo")
    val whitelisted = appInfo.getDeclaredMethod("isPackageWhitelistedForHiddenApis")
    around(whitelisted) { call ->
        val info = call.thisObject as ApplicationInfo
        val isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0 ||
            info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
        if (isSystem) true else call.proceed()
    }
}

private fun AppHost.installVerifyingSession() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    val session = require("com.android.server.pm.VerifyingSession")
    val flagsField = session.getDeclaredField("mInstallFlags").apply { isAccessible = true }
    val handleStart = session.declaredMethods.first { it.name == "handleStartVerify" }
    around(handleStart) { call ->
        call.thisObject?.let { target ->
            flagsField.setInt(target, flagsField.getInt(target) or INSTALL_DISABLE_VERIFICATION)
        }
        call.proceed()
    }
    val adbVerify = session.declaredMethods.first {
        it.name == "isAdbVerificationEnabled" && it.returnType == BOOL
    }
    around(adbVerify) { false }
}

private fun AppHost.installNtConfigBlock() {
    val ntConfig = type("com.nothing.server.ex.NtConfigListServiceImpl") ?: return
    ntConfig.declaredMethods.firstOrNull { it.name == "isInstallingAppForbidden" }?.let { around(it) { false } }
    ntConfig.declaredMethods.firstOrNull { it.name == "isStartingAppForbidden" }?.let { around(it) { false } }
}

@SuppressLint("DiscouragedPrivateApi", "SoonBlockedPrivateApi")
private object UnsafeStaticBoolean {
    private val unsafeClass = Class.forName("sun.misc.Unsafe")
    private val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
    private val getInt = unsafeClass.getMethod("getInt", Any::class.java, java.lang.Long.TYPE)
    private val putInt = unsafeClass.getMethod("putInt", Any::class.java, java.lang.Long.TYPE, INT)
    private val putBoolean = unsafeClass.getMethod("putBoolean", Any::class.java, java.lang.Long.TYPE, BOOL)
    private val objectFieldOffset = unsafeClass.getMethod("objectFieldOffset", Field::class.java)
    private val fieldOffsetSlot: Long by lazy { resolveFieldOffsetSlot() }

    fun set(field: Field, value: Boolean) {
        runCatching {
            field.isAccessible = true
            field.get(null)
        }
        val offset = (getInt.invoke(unsafe, field, fieldOffsetSlot) as Int).toLong()
        putBoolean.invoke(unsafe, field.declaringClass, offset, value)
    }

    private fun resolveFieldOffsetSlot(): Long {
        runCatching {
            val offsetField = Field::class.java.getDeclaredField("offset").apply { isAccessible = true }
            offsetField.getInt(offsetField)
            return objectFieldOffset.invoke(unsafe, offsetField) as Long
        }
        val probe = Point::class.java.getDeclaredField("x")
        probe.getInt(Point())
        val expected = (objectFieldOffset.invoke(unsafe, probe) as Long).toInt()
        for (offset in 8 until 256 step 4) {
            val candidate = offset.toLong()
            if (getInt.invoke(unsafe, probe, candidate) as Int != expected) continue
            val flipped = expected.inv()
            putInt.invoke(unsafe, probe, candidate, flipped)
            val observed = (objectFieldOffset.invoke(unsafe, probe) as Long).toInt()
            putInt.invoke(unsafe, probe, candidate, expected)
            if (observed == flipped) return candidate
        }
        throw NoSuchFieldException("Field.offset")
    }
}
