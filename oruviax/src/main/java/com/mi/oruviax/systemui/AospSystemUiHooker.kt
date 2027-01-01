package com.mi.oruviax.systemui

import android.os.Build

internal object AospSystemUiHooker {
    fun hook(loader: ClassLoader) {
        if (Build.VERSION.SDK_INT < 37) return
        // A disabled switch can still have a previously registered native ripple controller.
        AospChargingHooker.hook(loader)
    }
}
