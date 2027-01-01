package com.mi.oruviax.diagnostics

import com.mi.oruviax.scopes.Option
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal class BackupUnreadable(cause: Throwable? = null) : Exception(cause)

/** The settings file ONextBox exports. Most names are the same here. Unknown or unusable entries are left out one by one. */
internal object ONextBoxBackup {
    const val MAX_BYTES = 4 * 1024 * 1024

    /** These name things outside the file: a picture in ONextBox's own folder and the density of one session. */
    private val left = setOf(Option.OtaArtwork.key, Option.Density.key, Option.DensityValue.key, Option.DensityKeep.key)

    fun read(text: String): ConfigGroups {
        val stored = try {
            Json.parseToJsonElement(text).jsonObject.getValue("preferences").jsonObject.getValue("lsp_features").jsonObject
        } catch (failure: Exception) { throw BackupUnreadable(failure) }
        val values = buildMap {
            for ((key, entry) in stored) value(entry)?.let { value ->
                // The present names win over the ones ONextBox used before.
                for (name in LegacyFeatures.aliases[key] ?: listOf(key)) if (name == key || name !in stored) put(name, value)
            }
        } - left
        return configGroups.associateWith { group ->
            values.entries.fold(sortedMapOf<String, Any>()) { accepted, (key, value) ->
                // A group ignores the names it does not know and refuses a wrong value.
                accepted += runCatching { ConfigValuesPolicy.capture(group, mapOf(key to value)) }.getOrDefault(emptyMap())
                accepted
            }
        }.also { if (it.values.all(Map<*, *>::isEmpty)) throw BackupUnreadable() }
    }

    private fun value(entry: JsonElement): Any? = runCatching {
        val fields = entry as JsonObject
        val value = fields.getValue("value")
        when (fields.getValue("type").jsonPrimitive.content) {
            "boolean" -> value.jsonPrimitive.booleanOrNull
            "int" -> value.jsonPrimitive.intOrNull
            "float" -> value.jsonPrimitive.floatOrNull
            "string" -> value.jsonPrimitive.contentOrNull
            "string_set", "stringSet", "set" -> (value as JsonArray).map { it.jsonPrimitive.content }.toSet()
            else -> null
        }
    }.getOrNull()
}
