package com.mi.oruviax.seraphim.addon

import android.content.Context
import com.mi.oruviax.R
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.Options
import com.mi.oruviax.scopes.esim.EsimDiagnosticsSnapshot
import com.mi.oruviax.scopes.esim.RegionalAppPackages

/** The cards of the app's eSIM diagnostics page: title and text. */
internal fun esimRows(context: Context, snapshot: EsimDiagnosticsSnapshot?, options: Options): List<Pair<String, String>> {
    fun s(id: Int) = context.getString(id)
    val googleEsim = RegionalAppPackages.googleEsim(context)
    val unknown = s(R.string.feature_esim_diag_unknown)
    val on = s(R.string.feature_esim_diag_on)
    val off = s(R.string.feature_esim_diag_off)
    val normal = s(R.string.feature_esim_diag_normal)
    fun text(value: String?) = value?.takeIf { it.isNotBlank() } ?: unknown
    fun state(value: Boolean?) = when (value) { true -> on; false -> off; null -> unknown }
    fun support(value: Boolean?) = when (value) { true -> s(R.string.feature_esim_diag_yes); false -> s(R.string.feature_esim_diag_no); null -> unknown }
    val rows = mutableListOf<Pair<String, String>>()
    if (snapshot == null || !snapshot.hookReady) {
        rows += Pair(s(R.string.feature_esim_diagnostics_waiting_title), s(R.string.feature_esim_diagnostics_waiting_summary))
    } else {
        val power = when (snapshot.powerState) { "on" -> on; "off" -> off; else -> unknown }
        val memory = "NV ${snapshot.freeNonVolatileMemory?.toString() ?: unknown} · V ${snapshot.freeVolatileMemory?.toString() ?: unknown}"
        rows += Pair(s(R.string.feature_esim_diagnostics_euicc_title),
            if (googleEsim) context.getString(R.string.esim_google_euicc_summary, text(snapshot.eidMasked), text(snapshot.firmwareVersion), support(snapshot.mepSupported))
            else context.getString(R.string.feature_esim_diagnostics_euicc_summary, power, text(snapshot.eidMasked), text(snapshot.firmwareVersion),
                text(snapshot.ppVersion), text(snapshot.svn), support(snapshot.mepSupported), memory))
        rows += Pair(s(R.string.feature_esim_diagnostics_profiles_title),
            if (googleEsim) context.getString(R.string.esim_google_profiles_summary, snapshot.profileCount?.toString() ?: unknown,
                snapshot.enabledProfileCount?.toString() ?: unknown)
            else context.getString(R.string.feature_esim_diagnostics_profiles_summary, snapshot.profileCount?.toString() ?: unknown,
                snapshot.operationalProfileCount?.toString() ?: unknown, snapshot.enabledProfileCount?.toString() ?: unknown,
                snapshot.profileLimit?.toString() ?: unknown, if (options.on(Option.EsimCount)) on else off))
        snapshot.profiles.forEachIndexed { index, profile ->
            val type = when (profile.profileClass) {
                0 -> s(R.string.feature_esim_diag_profile_test)
                1 -> s(R.string.feature_esim_diag_profile_provisioning)
                2 -> s(R.string.feature_esim_diag_profile_operational)
                else -> unknown
            }
            // Formatted here instead of getString(id, args): lint matched the next call's arguments to this
            // string (StringFormatMatches) and failed the build.
            val title = String.format(s(R.string.feature_esim_diagnostics_profile_item_title), index + 1)
            rows += Pair(title,
                context.getString(R.string.feature_esim_diagnostics_profile_item_summary, text(profile.displayName),
                    text(profile.serviceProviderName), text(profile.iccidMasked), if (profile.enabled) on else off, type,
                    profile.portIndex?.toString() ?: unknown))
        }
        val binding = snapshot.bindingResult.takeIf { it.isNotBlank() }
            ?.let { if (it == "9000") normal else context.getString(R.string.feature_esim_diag_abnormal_code, it) } ?: unknown
        rows += Pair(s(R.string.feature_esim_diagnostics_environment_title),
            if (googleEsim) context.getString(R.string.esim_google_environment_summary, state(snapshot.networkAvailable),
                text(snapshot.networkCountries), state(snapshot.locationEnabled))
            else context.getString(R.string.feature_esim_diagnostics_environment_summary, state(snapshot.networkAvailable),
                text(snapshot.networkCountries), state(snapshot.locationEnabled), binding, text(snapshot.smdpAddress)))
        val download = when (val code = snapshot.lastDownloadResult) {
            null -> s(R.string.feature_esim_diag_not_recorded)
            0 -> normal
            -1 -> s(R.string.feature_esim_diag_result_invalid_code)
            1020 -> s(R.string.feature_esim_diag_result_no_network)
            1021 -> s(R.string.feature_esim_diag_result_unknown_smdp)
            1022 -> s(R.string.feature_esim_diag_result_domestic_profile_abroad)
            1023 -> s(R.string.feature_esim_diag_result_location_permission)
            1024 -> s(R.string.feature_esim_diag_result_location_unknown)
            1025 -> s(R.string.feature_esim_diag_result_location_off)
            1026 -> s(R.string.feature_esim_diag_result_profile_limit)
            1027 -> s(R.string.feature_esim_diag_result_profile_query)
            1028 -> s(R.string.feature_esim_diag_result_euicc_open)
            1030 -> s(R.string.feature_esim_diag_result_country_check)
            1031 -> s(R.string.feature_esim_diag_result_binding)
            else -> context.getString(R.string.feature_esim_diag_result_code, code)
        }
        rows += Pair(s(R.string.feature_esim_diagnostics_module_title),
            context.getString(R.string.feature_esim_diagnostics_module_summary,
                if (options.on(Option.EsimRegion)) on else off,
                if (options.on(Option.EsimConfirmation)) on else off, download))
    }
    return rows
}
