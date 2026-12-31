package com.mi.oruviax.seraphim.refresh

import com.mi.oruviax.seraphim.compat.HookConfigSnapshot

/** Hook side of the two refresh-rate switches. The 165 Hz one builds on the menu unlock and turns it on. */
internal object RefreshRateSettings {
    const val UNLOCK = "settings_unlock_refresh_rate"
    const val UNLOCK_165 = "refresh_165_idle_downshift_enabled"

    fun unlocked() = HookConfigSnapshot.boolean(UNLOCK, false) == true
    fun active165() = unlocked() && HookConfigSnapshot.boolean(UNLOCK_165, false) == true
}
