package com.mi.oruviax.diagnostics

import com.mi.oruviax.BuildConfig
import com.mi.oruviax.scopes.APP_GROUP
import com.mi.oruviax.scopes.InstallerConfig
import com.mi.oruviax.scopes.Option
import com.mi.oruviax.scopes.WalletArtwork
import com.mi.oruviax.ui.AppLanguage
import com.mi.oruviax.ui.systemui.HIDE_EMERGENCY
import com.mi.oruviax.ui.systemui.KEEP_TOUCH
import java.io.InputStream
import kotlinx.serialization.json.*

/** Old backups are patches. Missing keys in a different product do not express a reset. */
internal data class TransferPlan(
    val groups: ConfigGroups,
    val legacy: Boolean = false,
    val language: AppLanguage? = null,
) {
    val count: Int get() = groups.values.sumOf { it.size } + if (language != null) 1 else 0
}

internal class NoMatchingSettings : Exception()

internal object TransferCodec {
    const val MAX_BYTES = 1_048_576
    private const val VERSION = 1
    private const val APP = "onextbox_prefs"
    private const val FEATURES = "lsp_features"
    private val legacyApps = setOf("com.mi.onextbox", "com.mi.fluidbox")

    // Apply the same device-only policy to native files and translated snapshots.
    // Neither a local image reference nor a previous confirmation travels with a file.
    private val deviceOnly = setOf(
        Option.OtaArtwork, Option.ShowMonitor, Option.PermissionClear, Option.Density, Option.DensityValue,
        Option.DensityKeep, Option.SkipSpecialRiskConfirm, Option.PermissionUnlockRestricted,
        Option.PermissionNoMalicious, Option.HideRoot, Option.HideBootloader, Option.LocalUpdate,
        Option.GameBlockRoot, Option.SystemBlockRoot, Option.ScreenCapture, Option.AppDetailSkipScan,
        Option.StdspAllowInstall, Option.Vip, Option.TranslationRestrictedPages, Option.TranslationBlacklist,
        Option.Countdown, Option.EsimRegion, Option.EsimCount, Option.EsimOverride,
    ).mapTo(mutableSetOf()) { it.key } + setOf(
        WalletArtwork.PREVIOUS, HIDE_EMERGENCY, KEEP_TOUCH, InstallerConfig.KEY_REMOVE_DEFAULT_POLICY,
        "systemui_block_hearing_safety_warning",
    )

    fun portable(group: String, key: String) = group != APP_GROUP ||
        (key !in deviceOnly && !WalletArtwork.owns(key) &&
            !key.startsWith("corepatch_") && !key.startsWith("network_identity_"))

    private fun typed(value: Any) = buildJsonObject {
        val type = when (value) {
            is Boolean -> "boolean"
            is Int -> "int"
            is Long -> "long"
            is Float -> "float"
            is String -> "string"
            is Set<*> -> "string_set"
            else -> error("Unsupported value")
        }
        put("type", type)
        put("value", when (value) {
            is Set<*> -> JsonArray(value.map { it as String }.sorted().map { JsonPrimitive(it) })
            is Boolean -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value)
            else -> JsonPrimitive(value as String)
        })
    }

    private fun decodeValue(entry: JsonObject): Any {
        val raw = entry.getValue("value")
        val type = entry.getValue("type").jsonPrimitive.also { require(it.isString) }.content
        if (type == "string_set") {
            val list = raw.jsonArray
            require(list.size <= 4096)
            return list.mapTo(sortedSetOf()) { it.jsonPrimitive.also { p -> require(p.isString) }.content }
        }
        val item = raw.jsonPrimitive
        require(item.isString == (type == "string"))
        return when (type) {
            "boolean" -> item.boolean
            "int" -> item.content.toInt()
            "long" -> item.content.toLong()
            "float" -> item.float.also { require(it.isFinite()) }
            "string" -> item.content
            else -> error("Invalid preference type")
        }
    }

    private fun unpack(items: JsonObject): ConfigValues {
        require(items.size <= 2048)
        return items.mapValues { (key, item) ->
            require(key.isNotBlank() && key.length <= 256)
            decodeValue(item.jsonObject)
        }
    }

    fun encode(plan: TransferPlan): ByteArray = buildJsonObject {
        put("version", VERSION)
        put("packageName", BuildConfig.APPLICATION_ID)
        put("appVersionName", BuildConfig.VERSION_NAME)
        put("exportedAt", System.currentTimeMillis())
        if (plan.legacy) put("merge", true)
        plan.language?.let { put("language", it.tag) }
        put("preferences", buildJsonObject {
            for ((group, values) in plan.groups) put(group, buildJsonObject {
                for ((key, value) in values) if (portable(group, key)) put(key, typed(value))
            })
        })
    }.toString().encodeToByteArray().also { require(it.size <= MAX_BYTES) }

    fun read(stream: InputStream): TransferPlan {
        val bytes = stream.readNBytes(MAX_BYTES + 1)
        require(bytes.size in 1..MAX_BYTES)
        val text = bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
        val root = Json.parseToJsonElement(text).jsonObject
        require(root["version"] == JsonPrimitive(VERSION))
        val owner = root.getValue("packageName").jsonPrimitive.content
        val prefs = root.getValue("preferences").jsonObject
        val legacy = owner in legacyApps
        require(legacy || owner == BuildConfig.APPLICATION_ID)
        val groups = linkedMapOf<String, ConfigValues>()
        val language: String?
        if (legacy) {
            val local = prefs[APP]?.let { unpack(it.jsonObject) }.orEmpty()
            language = local["app_language"] as? String
            if (local.isNotEmpty()) groups.putAll(LocalSettings.convert(local))
            prefs[FEATURES]?.let { groups.putAll(LegacyFeatures.convert(unpack(it.jsonObject))) }
        } else {
            language = root["language"]?.jsonPrimitive?.content
            for (group in configGroups + LocalSettings.groups) {
                val source = prefs[group]?.jsonObject ?: continue
                val raw = unpack(source)
                val normalized = if (group in configGroups) ConfigValuesPolicy.capture(group, raw)
                    else LocalSettings.capture(group, raw)
                // A group from a future release with only unknown keys cannot reset this version.
                if (source.isEmpty() || normalized.isNotEmpty()) groups[group] = normalized
            }
        }
        val merge = legacy || root["merge"] == JsonPrimitive(true)
        val supported = buildMap {
            for ((group, values) in groups) {
                val allowed = values.filterKeys { portable(group, it) }
                if (allowed.isNotEmpty() || values.isEmpty() && !merge) put(group, allowed)
            }
        }
        val plan = TransferPlan(supported, merge, AppLanguage.entries.firstOrNull { it.tag == language })
        if (plan.count == 0 && (plan.legacy || supported.isEmpty())) throw NoMatchingSettings()
        return plan
    }
}
