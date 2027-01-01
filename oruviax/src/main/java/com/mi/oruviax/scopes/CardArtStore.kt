package com.mi.oruviax.scopes

import android.content.Context
import java.io.File
import java.util.UUID

/** Only opaque card identifiers cross the preference bridge. Names stay on this device. */
internal object WalletArtwork {
    const val PREVIOUS = "wallet_card_artwork"
    val cardId = Regex("[a-f0-9]{64}")

    fun key(id: String): String {
        require(cardId.matches(id))
        return WalletCardCatalog.PREFIX + id
    }

    fun owns(key: String) = key.startsWith(WalletCardCatalog.PREFIX) &&
        cardId.matches(key.removePrefix(WalletCardCatalog.PREFIX))

    fun read(raw: Map<String, *>): Map<String, OtaArtwork> = buildMap {
        raw.forEach { (name, value) ->
            if (name == PREVIOUS || owns(name)) OtaArtwork.parse(value)?.let { put(name, it) }
        }
    }

    fun file(context: Context, id: String): File {
        require(OtaArtwork.validId.matches(id))
        return File(File(context.filesDir, "wallet-artwork"), id)
    }

    fun store(context: Context, temp: File, crop: OtaCrop): OtaArtwork {
        val art = OtaArtwork(UUID.randomUUID().toString(), crop)
        val target = file(context, art.id)
        target.parentFile?.mkdirs()
        check(temp.renameTo(target))
        return art
    }
}
