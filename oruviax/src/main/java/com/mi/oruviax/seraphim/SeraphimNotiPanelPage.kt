package com.mi.oruviax.seraphim

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mi.oruviax.R
import com.mi.oruviax.seraphim.notipanel.A11yService
import com.mi.oruviax.seraphim.notipanel.NotiListenerService
import com.mi.oruviax.seraphim.notipanel.OverlayService
import com.mi.oruviax.seraphim.notipanel.PermissionFixer
import com.mi.oruviax.seraphim.notipanel.Prefs
import com.mi.oruviax.ui.FeatureDropdown
import com.mi.oruviax.ui.FeatureSwitch
import com.mi.oruviax.ui.LauncherSlider
import com.mi.oruviax.ui.PageColumn
import com.mi.oruviax.ui.SearchAnchor
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.UiKit

/** What the system currently allows the panel to do. Read again on every return to the page. */
private data class PanelAccess(
    val overlay: Boolean, val listener: Boolean, val accessibility: Boolean, val home: String,
) {
    companion object {
        fun read(context: Context) = PanelAccess(Settings.canDrawOverlays(context),
            NotiListenerService.hasAccess(context), A11yService.isEnabledInSettings(context), A11yService.status(context))
    }
}

/** Settings of the floating notification panel. The panel is part of this app, so nothing goes through the framework. */
@Composable
internal fun SeraphimNotiPanelPage(kit: UiKit, back: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { Prefs.get(context) }
    val main = remember { Handler(Looper.getMainLooper()) }
    var access by remember { mutableStateOf(PanelAccess.read(context)) }
    var rooted by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(Prefs.enabled(context) && access.overlay) }
    var buttonMode by remember { mutableStateOf(Prefs.buttonMode(context)) }
    var notiOnly by remember { mutableStateOf(Prefs.showNotiOnly(context)) }
    var liveBlur by remember { mutableStateOf(Prefs.sysBlur(context)) }
    var captureBlur by remember { mutableStateOf(Prefs.panelShot(context) && !liveBlur) }

    fun toast(text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun open(action: String, uri: Uri? = null) {
        runCatching { context.startActivity(Intent(action, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    fun refresh() {
        access = PanelAccess.read(context)
        enabled = Prefs.enabled(context) && access.overlay
        if (enabled) OverlayService.start(context) else if (OverlayService.instance != null) OverlayService.stop(context)
        PermissionFixer.checkRoot { root -> main.post { rooted = root } }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    // Only one of the two may be on. Both keys change in one write, so the panel never sees them together.
    fun blur(live: Boolean, capture: Boolean) {
        liveBlur = live
        captureBlur = capture
        prefs.edit().putBoolean(Prefs.KEY_SYS_BLUR, live).putBoolean(Prefs.KEY_PANEL_SHOT, capture).apply()
    }

    @Composable fun permission(title: Int, summary: Int?, state: Int, click: () -> Unit) = SearchAnchor(title) {
        kit.Item(stringResource(title), summary = listOfNotNull(stringResource(state),
            summary?.let { stringResource(it) }).joinToString(" · "), onClick = click, trailing = { kit.Chevron() })
    }

    kit.Frame(stringResource(R.string.np_app_name), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(null, listOf<Slot>({
                kit.FeatureSwitch(R.string.np_set_enable, enabled, stringResource(R.string.np_footer_howto)) { on ->
                    if (on && !Settings.canDrawOverlays(context)) toast(R.string.np_toast_need_overlay)
                    else {
                        enabled = on
                        prefs.edit().putBoolean(Prefs.KEY_ENABLED, on).apply()
                        if (on) OverlayService.start(context) else OverlayService.stop(context)
                    }
                }
            }, {
                kit.Item(stringResource(R.string.np_set_show5), summary = stringResource(R.string.np_set_show5_sub),
                    onClick = { OverlayService.instance?.testShow() ?: toast(R.string.np_toast_enable_first) },
                    trailing = { kit.Chevron() })
            }))

            kit.Group(stringResource(R.string.np_sec_perm), buildList<Slot> {
                fun allowed(value: Boolean) = if (value) R.string.np_allowed else R.string.np_need_allow
                add { permission(R.string.np_perm_overlay, null, allowed(access.overlay)) {
                    open(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null))
                } }
                add { permission(R.string.np_perm_listener, null, allowed(access.listener)) {
                    open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                } }
                add { permission(R.string.np_perm_a11y, R.string.np_perm_a11y_sub,
                    if (access.accessibility) R.string.np_state_on else R.string.np_state_off) {
                    open(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                } }
                if (rooted) add {
                    kit.Item(stringResource(R.string.np_perm_fix), summary = stringResource(R.string.np_perm_fix_sub),
                        onClick = {
                            toast(R.string.np_toast_fixing)
                            PermissionFixer.restore(context) { done -> main.post {
                                toast(if (done) R.string.np_toast_fix_ok else R.string.np_toast_fix_fail)
                                refresh()
                            } }
                        }, trailing = { kit.Chevron() })
                }
            })

            kit.Group(stringResource(R.string.np_sec_look), listOf<Slot>({
                kit.FeatureDropdown(R.string.np_sec_look,
                    listOf(stringResource(R.string.np_mode_bar), stringResource(R.string.np_mode_button)),
                    if (buttonMode) 1 else 0, true,
                    stringResource(if (buttonMode) R.string.np_mode_button_info else R.string.np_mode_bar_info)) {
                    buttonMode = it == 1
                    prefs.edit().putBoolean(Prefs.KEY_BUTTON_MODE, buttonMode).apply()
                }
            }, { PanelSwitch(kit, R.string.np_set_left, null, Prefs.KEY_SIDE_LEFT, Prefs.sideLeft(context), !buttonMode) }))

            kit.Group(stringResource(R.string.np_sec_display), listOf<Slot>({
                kit.FeatureDropdown(R.string.np_sec_display,
                    listOf(stringResource(R.string.np_show_always), stringResource(R.string.np_show_noti_only)),
                    if (notiOnly) 1 else 0, true, stringResource(R.string.np_footer_noti_only)) {
                    notiOnly = it == 1
                    prefs.edit().putBoolean(Prefs.KEY_SHOW_NOTI_ONLY, notiOnly).apply()
                }
            }))

            kit.Group(stringResource(R.string.np_sec_sidebar), listOf<Slot>(
                { PanelSwitch(kit, R.string.np_auto_tone, R.string.np_auto_tone_sub, Prefs.KEY_AUTO_TONE, Prefs.autoTone(context)) },
                { PanelSlider(kit, R.string.np_opacity, null, Prefs.KEY_OPACITY, 50..100, 100, Prefs.opacity(context)) },
                { PanelSlider(kit, R.string.np_position, R.string.np_position_sub, Prefs.KEY_BAR_POS, 5..95, 73, Prefs.barPos(context)) },
                { PanelSlider(kit, R.string.np_length, R.string.np_length_sub, Prefs.KEY_BAR_LEN, 3..30, 10, Prefs.barLen(context)) },
                { PanelSlider(kit, R.string.np_thickness, null, Prefs.KEY_BAR_W, 2..14, 5, Prefs.barW(context), "dp") },
            ))

            kit.Group(stringResource(R.string.np_sec_panel), listOf<Slot>(
                { PanelSwitch(kit, R.string.np_stack, R.string.np_stack_sub, Prefs.KEY_STACK, Prefs.stackOn(context)) },
                { PanelSwitch(kit, R.string.np_hide_ongoing, R.string.np_hide_ongoing_sub, Prefs.KEY_HIDE_ONGOING, Prefs.hideOngoing(context)) },
            ))

            kit.Group(stringResource(R.string.np_sec_blur), listOf<Slot>(
                { kit.FeatureSwitch(R.string.np_sys_blur, liveBlur, stringResource(R.string.np_sys_blur_sub)) {
                    blur(live = it, capture = captureBlur && !it)
                } },
                { kit.FeatureSwitch(R.string.np_panel_shot, captureBlur, stringResource(R.string.np_panel_shot_sub)) {
                    blur(live = liveBlur && !it, capture = it)
                } },
                { PanelSlider(kit, R.string.np_card_dark, R.string.np_card_dark_sub, Prefs.KEY_CARD, 0..100, 0, Prefs.cardDark(context)) },
                { PanelSlider(kit, R.string.np_panel_blur, null, Prefs.KEY_BLUR, 0..150, 80, Prefs.blur(context), "") },
                { PanelSlider(kit, R.string.np_panel_clear, R.string.np_panel_clear_sub, Prefs.KEY_CLEAR, 0..100, 45, Prefs.panelClear(context)) },
            ))

            val blurWorks = context.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
            kit.Group(stringResource(R.string.np_sec_status), listOf<Slot>({
                kit.Item(stringResource(if (blurWorks) R.string.np_blur_ok else R.string.np_blur_off), summary = access.home)
            }))
        }
    }
}

@Composable
private fun PanelSwitch(kit: UiKit, title: Int, summary: Int?, key: String, saved: Boolean, enabled: Boolean = true) {
    val context = LocalContext.current
    var checked by remember(key) { mutableStateOf(saved) }
    kit.FeatureSwitch(title, checked, summary?.let { stringResource(it) }, enabled) {
        checked = it
        Prefs.get(context).edit().putBoolean(key, it).apply()
    }
}

@Composable
private fun PanelSlider(
    kit: UiKit, title: Int, summary: Int?, key: String, range: IntRange, default: Int, saved: Int, unit: String = "%",
) {
    val context = LocalContext.current
    var value by remember(key) { mutableStateOf(saved.coerceIn(range)) }
    LauncherSlider(kit, title, value, range, default, enabled = true, suffix = unit,
        formattedTitle = summary?.let { stringResource(title) + " · " + stringResource(it) }) {
        value = it
        Prefs.get(context).edit().putInt(key, it).apply()
    }
}
