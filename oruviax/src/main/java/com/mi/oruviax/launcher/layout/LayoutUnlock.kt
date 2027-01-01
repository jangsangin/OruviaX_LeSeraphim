package com.mi.oruviax.launcher.layout

import android.content.Context
import android.provider.Settings
import com.mi.oruviax.launcher.RootSetting
import com.mi.oruviax.launcher.confirmedSettingFlag
import com.mi.oruviax.launcher.decodeSettingFlag

/** The unlock switch belongs to the OS. Never replay a cached value on app/launcher startup. */
internal object LayoutUnlock {
    private const val KEY = "useOldLayout"
    private const val GET = "/system/bin/settings get global $KEY"
    private const val PUT = "/system/bin/settings put global $KEY"

    private val setting = RootSetting<Boolean>(
        read = { decodeSettingFlag(Settings.Global.getString(it.contentResolver, KEY)) },
        script = { requested ->
            when (requested) {
                null -> GET
                true -> "$PUT 1 && $GET"
                false -> "$PUT 3 && $GET"
            }
        },
        result = { raw, requested -> confirmedSettingFlag(raw, requested, off = "3") },
    )

    suspend fun access(context: Context, requested: Boolean? = null) = setting.access(context, requested)
}
