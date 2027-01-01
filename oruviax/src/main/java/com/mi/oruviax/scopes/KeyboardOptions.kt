package com.mi.oruviax.scopes

import android.os.Handler
import android.os.Looper
import android.view.View
import com.mi.oruviax.diagnostics.DiagnosticData
import com.mi.oruviax.scopes.Option.*
import com.mi.oruviax.systemui.SystemUiWindowViews

internal val keyboardShape = arrayOf(KeyboardMonet, KeyboardKeyCorner, KeyboardKeyNoOutline, KeyboardKeyNoShadow)
internal val keyboardBackground = keyboardShape + KeyboardKeyAlpha
internal val keyboardText = arrayOf(KeyboardKeyFontScale, KeyboardHideT9Marks, KeyboardHideQwertyMarks, KeyboardCenterMarks)
internal val keyboardTools = arrayOf(KeyboardMonet, KeyboardToolbarIconAlpha, KeyboardToolbarBgAlpha,
    KeyboardToolbarOutline, KeyboardToolbarNoShadow)
internal val keyboardBlur = arrayOf(KeyboardBlurRadius, KeyboardBlurCorner, KeyboardBlurOpacity, KeyboardMonet)

internal fun AppHost.keyboardOptions() {
    if (name != Hosts.Keyboard) return
    group("keyboard material applications", KeyboardMaterialUnlock) { keyboardMaterialApps() }
    group("keyboard lift", KeyboardBottomLiftFix) { keyboardLift() }
    group("keyboard navigation button", KeyboardHideDismiss) { keyboardDismissButton() }
    group("keyboard flag panel", KeyboardFlagEmoji) { keyboardFlags() }
    group("keyboard theme", KeyboardMonet, KeyboardBlurOpacity) { keyboardTheme() }
    group("keyboard container material", *keyboardBlur) { keyboardMainBlur() }
    group("keyboard panel material", *keyboardBlur) { keyboardPanelBlur() }
    group("keyboard tools", *keyboardTools) { keyboardToolbar() }
    group("keyboard key backgrounds", *keyboardBackground) { keyboardKeyBackground() }
    group("keyboard key edges", *keyboardShape) { keyboardEdges() }
    group("keyboard ambient shadow", KeyboardMonet, KeyboardKeyNoShadow) { keyboardAmbientShadow() }
    group("keyboard key labels", *keyboardText) { keyboardLabels() }
    group("keyboard renderer cache", *keyboardBackground, *keyboardText) { keyboardRefreshKeys() }
}

// Called once per installed group. Preference notifications can arrive off the UI thread.
// A single posted refresh also covers newly enabled features on an already visible keyboard.
internal fun AppHost.keyboardRefresh(vararg options: Option, action: () -> Unit) {
    val main = Handler(Looper.getMainLooper())
    val task = Runnable {
        if (!DiagnosticData.paused) bind("keyboard view refresh ${options.first()}") { action() }
    }
    onConfigChange { previous, current ->
        if (options.any { previous[it] != current[it] }) {
            main.removeCallbacks(task)
            main.post(task)
        }
    }
    main.post(task)
}

internal fun AppHost.keyboardViews(matches: (View) -> Boolean) =
    SystemUiWindowViews.find(loader) { it.context.packageName == Hosts.Keyboard && matches(it) }
