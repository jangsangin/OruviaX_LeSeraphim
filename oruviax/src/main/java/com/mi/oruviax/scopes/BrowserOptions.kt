package com.mi.oruviax.scopes

import android.content.Context

internal fun AppHost.browserOptions() {
    for (flag in browserFlags) group("browser " + flag.key, flag.option) {
        val target = symbols.browserFlagTarget(flag.key)
        constant(reflect(target), flag.option, flag.value)
        callers(target)
    }
    group("browser splash SDK", Option.BrowserRemoveAds) {
        val sdk = "com.bytedance.sdk.openadsdk."
        val init = require(sdk + "TTAdSdk").getDeclaredMethod("init", Context::class.java, require(sdk + "TTAdConfig"))
        check(init.returnType == BOOL || init.returnType == UNIT)
        constant(init, Option.BrowserRemoveAds, if (init.returnType == BOOL) true else null)
    }
    browserTabs()
    browserSearch()
    browserViews()
}
