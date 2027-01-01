package com.mi.oruviax.scopes

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import com.highcapable.yukihookapi.hook.factory.preferences
import com.mi.oruviax.BuildConfig
import com.mi.oruviax.access.activation
import com.mi.oruviax.diagnostics.DiagnosticData
import java.io.FileNotFoundException

internal object WalletCardCatalog {
    const val PREFIX = "wallet_art_card_"
    const val SEEN = "cardSeen"
    const val ENTER = "enterSwipe"
    const val LEAVE = "leaveSwipe"
    const val AUTHORITY = BuildConfig.APPLICATION_ID + ".walletartwork"
    val uri: Uri = Uri.Builder().scheme("content").authority(AUTHORITY).build()

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("wallet_card_catalog", Context.MODE_PRIVATE)

    // Bag models lack an anonymous row handle. Once two indistinguishable cards are known,
    // keep separate swipe images and leave ambiguous bag thumbnails untouched.
    @Synchronized fun seen(context: Context, group: String?, data: Bundle?): Bundle? {
        if (group == null || !WalletDisplayId.valid(group) || data == null) return null
        val member = data.getString("member")
        if (member != null && !WalletDisplayId.valid(member)) return null
        val store = prefs(context)
        val aliases = context.getSharedPreferences("wallet_display_aliases", Context.MODE_PRIVATE)
        val first = aliases.getString(group, null)
        val id = WalletDisplayId.assigned(group, member, first, aliases.getBoolean("multi.$group", false))
            ?: return Bundle().apply { putBoolean("multi", true) }
        if (!store.contains(id) && store.all.size >= 256) return null
        if (member != null && first == null) aliases.edit().putString(group, member).apply()
        if (id != group && !aliases.getBoolean("multi.$group", false))
            aliases.edit().putBoolean("multi.$group", true).apply()
        val name = WalletDisplayId.title(data.getString("label").orEmpty()).ifBlank { "#${id.take(6)}" }
        if (store.getString(id, null) != name) store.edit().putString(id, name).apply()
        return Bundle().apply {
            putString("id", id)
            putBoolean("multi", aliases.getBoolean("multi.$group", false))
        }
    }
}

/** Wallet may report presentation tokens and read only the images currently assigned to them. */
class WalletArtworkProvider : ContentProvider() {
    private val leases by lazy { WalletNfcLeases(checkNotNull(context).applicationContext) }

    override fun onCreate() = true

    private fun wallet(): Context {
        val app = checkNotNull(context).applicationContext
        if (callingPackage != Hosts.Wallet ||
            app.packageManager.getPackageUid(Hosts.Wallet, 0) != Binder.getCallingUid()) throw SecurityException()
        return app
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val app = wallet()
        val identity = Binder.clearCallingIdentity()
        try {
            if (method == WalletCardCatalog.LEAVE) {
                leases.release(extras?.getBinder("session") ?: return null)
                return Bundle.EMPTY
            }
            if (!app.activation.completed || DiagnosticData.paused) return null
            if (method == WalletCardCatalog.SEEN) return WalletCardCatalog.seen(app, arg, extras)
            if (method != WalletCardCatalog.ENTER || arg != null) return null
            val token = extras?.getBinder("session") ?: return null
            return if (leases.acquire(token)) Bundle.EMPTY else null
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val app = wallet()
        if (mode != "r" || uri.scheme != "content" || uri.authority != WalletCardCatalog.AUTHORITY ||
            uri.query != null || uri.fragment != null) throw SecurityException()
        val id = uri.pathSegments.singleOrNull() ?: throw FileNotFoundException()
        if (uri != WalletCardCatalog.uri.buildUpon().appendPath(id).build()) throw FileNotFoundException()
        val identity = Binder.clearCallingIdentity()
        try {
            if (!app.activation.completed || DiagnosticData.paused) throw FileNotFoundException()
            val file = runCatching { WalletArtwork.file(app, id) }.getOrNull() ?: throw FileNotFoundException()
            val expected = app.filesDir.canonicalFile.resolve(file.relativeTo(app.filesDir))
            if (!file.isFile || file.canonicalFile != expected) throw FileNotFoundException()
            val current = app.preferences(APP_GROUP).all()
            if (current.none { (key, value) ->
                    WalletArtwork.owns(key) && OtaArtwork.parse(value)?.id == id
                }) throw FileNotFoundException()
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    override fun getType(uri: Uri): String = "image/*"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
}
