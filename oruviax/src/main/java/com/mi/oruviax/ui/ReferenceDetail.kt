package com.mi.oruviax.ui

import com.mi.oruviax.BuildConfig
import com.mi.oruviax.R

// Resolved by Gradle for this APK. A source credit or a local module may have no published version.
private val referenceVersions by lazy {
    BuildConfig.REFERENCE_VERSIONS.splitToSequence('|').associate {
        it.substringBefore('=') to it.substringAfter('=')
    }
}

internal data class ReferenceDetail(
    val identifier: String,
    val version: String? = referenceVersions[identifier],
    val revision: String? = null,
    val source: String? = null,
    val licenseAsset: String? = null,
) {
    val isModule get() = identifier.startsWith(':')
    val isArtifact get() = !isModule && ':' in identifier
    val coordinates get() = if (isArtifact && version != null) "$identifier:$version" else identifier
}

internal enum class ReferenceLicense(
    val code: String,
    val title: String,
    val asset: String,
) {
    Apache("Apache-2.0", "Apache License 2.0", "third_party/material-color-utilities/LICENSE"),
    Agpl("AGPL-3.0", "GNU Affero General Public License v3.0", "licenses/OruviaX-AGPL-3.0.txt"),
    Gpl("GPL-3.0", "GNU General Public License v3.0", "licenses/ONextBox-GPL-3.0.txt"),
    Gpl2("GPL-2.0", "GNU General Public License v2.0", "licenses/GPL-2.0.txt"),
    Lgpl("LGPL-3.0", "GNU Lesser General Public License v3.0", "licenses/LGPL-3.0.txt"),
    CcBy("CC-BY-4.0", "Creative Commons Attribution 4.0 International", "third_party/discord-twemoji/LICENSE-GRAPHICS"),
    Mit("MIT", "MIT License", "third_party/tyme4j/LICENSE"),
    Bsd("BSD-3-Clause", "BSD 3-Clause License", "licenses/R8-LICENSE.txt"),
    Epl("EPL-1.0", "Eclipse Public License 1.0", "licenses/JUnit-EPL-1.0.txt");

    val url get() = "https://spdx.org/licenses/$code.html"
}

// Only the current catalogue has detail pages. A historical credit is never reinterpreted here.
internal val ProjectReference.licenses: List<ReferenceLicense>
    get() = when (credit) {
        R.string.credit_coui_open -> listOf(ReferenceLicense.Agpl)
        R.string.onextbox_reference_luckytool_summary,
        R.string.onextbox_reference_inxlocker_summary -> listOf(ReferenceLicense.Gpl)
        R.string.credit_corepatch -> listOf(ReferenceLicense.Gpl2)
        // Both texts are declared by the DexKit 2.3.0 POM.
        R.string.onextbox_reference_dexkit_summary -> listOf(ReferenceLicense.Lgpl, ReferenceLicense.Apache)
        R.string.credit_tyme,
        R.string.onextbox_reference_browser_purify_summary -> listOf(ReferenceLicense.Mit)
        R.string.credit_twemoji -> listOf(ReferenceLicense.CcBy)
        R.string.credit_r8 -> listOf(ReferenceLicense.Bsd)
        R.string.credit_junit -> listOf(ReferenceLicense.Epl)
        R.string.credit_androidx, R.string.credit_google, R.string.credit_highcapable, R.string.credit_libxposed,
        R.string.credit_jetbrains, R.string.credit_kyant, R.string.credit_gradle, R.string.credit_ksp,
        R.string.credit_lsposed, R.string.credit_jspecify,
        R.string.onextbox_reference_nrfr_summary -> listOf(ReferenceLicense.Apache)
        else -> emptyList()
    }
