package com.mi.oruviax.diagnostics

import java.io.File
import com.mi.oruviax.seraphim.SERAPHIM_GROUP
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.long
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal data class ConfigSnapshot(val id: Long, val values: ConfigGroups?, val backup: Boolean)

internal object ConfigCodec {
    fun encode(values: ConfigValues, redact: Boolean = false): JsonObject = buildJsonObject {
        for ((key, value) in values) put(key, when (value) {
            is Boolean -> JsonPrimitive(value)
            is Int -> JsonPrimitive(value)
            is Float -> JsonPrimitive(value)
            is Long -> JsonPrimitive(value)
            is String -> JsonPrimitive(if (redact) "[REDACTED]" else value)
            is Set<*> -> if (redact) JsonPrimitive("[REDACTED]") else JsonArray(value.map { JsonPrimitive(it as String) })
            else -> error("Unsupported configuration value")
        })
    }

    fun decode(group: String, source: JsonObject): ConfigValues {
        val raw = source.mapValues { (key, value) ->
            when (value) {
                is JsonArray -> value.map { it.jsonPrimitive.apply { require(isString) }.content }.toSet()
                is JsonPrimitive -> when {
                    value.isString -> value.content
                    group == com.mi.oruviax.scopes.APP_GROUP &&
                        com.mi.oruviax.ui.systemui.UiCatalog.fields[key]?.kind == com.mi.oruviax.ui.systemui.UiKind.Color -> value.long
                    else -> value.booleanOrNull ?: value.content.toIntOrNull() ?: value.float
                }
                else -> error("Invalid configuration value")
            }
        }
        return ConfigValuesPolicy.capture(group, raw).also { require(it.keys == source.keys) }
    }

    fun document(groups: ConfigGroups, backup: Boolean, redact: Boolean = false) = buildJsonObject {
        put("schema", 1)
        put("backup", backup)
        put("groups", buildJsonObject {
            for (group in configGroups) put(group, encode(groups.getValue(group), redact))
        })
    }.toString()

    fun parse(id: Long, text: String): ConfigSnapshot {
        val payload = Json.parseToJsonElement(text).jsonObject
        require(payload.getValue("schema").jsonPrimitive.int == 1)
        val groups = payload.getValue("groups").jsonObject
        // A snapshot saved before this fork's group existed simply has none of its settings.
        require(groups.keys == configGroups.toSet() || groups.keys == configGroups.toSet() - SERAPHIM_GROUP)
        return ConfigSnapshot(id, configGroups.associateWith { groups[it]?.let { saved -> decode(it, saved.jsonObject) }.orEmpty() },
            payload.getValue("backup").jsonPrimitive.boolean)
    }
}

internal class ConfigArchive(private val directory: File) {
    private fun ids() = directory.listFiles().orEmpty().mapNotNull {
        if (it.extension == "json" && it.isFile) it.nameWithoutExtension.toLongOrNull() else null
    }.sortedDescending()

    private fun file(id: Long) = File(directory, "$id.json")

    fun list(): List<ConfigSnapshot> = ids().map { id ->
        runCatching { ConfigCodec.parse(id, file(id).readText()) }
            .getOrElse { ConfigSnapshot(id, null, false) }
    }

    fun save(values: ConfigGroups, backup: Boolean) {
        check(directory.isDirectory || directory.mkdirs())
        val id = maxOf(System.currentTimeMillis(), (ids().firstOrNull() ?: 0L) + 1)
        val pending = File.createTempFile("save-", ".tmp", directory)
        try {
            pending.outputStream().use { stream ->
                stream.write(ConfigCodec.document(values, backup).toByteArray())
                stream.fd.sync()
            }
            check(ConfigCodec.parse(id, pending.readText()).values == values)
            check(pending.renameTo(file(id)))
        } finally {
            if (pending.exists()) pending.delete()
        }
        ids().drop(10).forEach { file(it).delete() }
    }

    fun delete(id: Long) {
        check(id in ids() && file(id).delete())
    }
}
