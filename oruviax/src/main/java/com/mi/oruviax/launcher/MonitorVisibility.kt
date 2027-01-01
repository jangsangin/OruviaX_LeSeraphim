package com.mi.oruviax.launcher

import android.content.Context
import android.provider.Settings

/** This key only exposes the developer preference. Its own switch is managed by Settings. */
internal object MonitorVisibility {
    private const val KEY = "system_opt_enable"
    private const val SETTINGS = "/system/bin/settings --user \$user"
    private const val GET = "$SETTINGS get secure $KEY"

    private val setting = RootSetting<Boolean>(
        read = { decodeSettingFlag(Settings.Secure.getString(it.contentResolver, KEY)) },
        script = { requested ->
            when (requested) {
                null -> GET
                true -> "$SETTINGS put secure $KEY 1 && $GET"
                false -> "$SETTINGS delete secure $KEY >/dev/null && $GET"
            }
        },
        result = { raw, requested -> confirmedSettingFlag(raw, requested, off = "null") },
    )

    suspend fun access(context: Context, requested: Boolean? = null) = setting.access(context, requested)
}
