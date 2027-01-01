package com.mi.oruviax.seraphim.glass

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mi.oruviax.R
import com.mi.oruviax.scopes.Hosts
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.SystemUiRestart
import com.mi.oruviax.seraphim.rememberSeraphimRows
import com.mi.oruviax.seraphim.seraphimStore
import com.mi.oruviax.ui.DialogSpec
import com.mi.oruviax.ui.LauncherSlider
import com.mi.oruviax.ui.LocalPalette
import com.mi.oruviax.ui.PageColumn
import com.mi.oruviax.ui.Slot
import com.mi.oruviax.ui.UiKit
import com.mi.oruviax.ui.navigation.Page
import dev.glass.soundbar.PanelSettings

/** Draws any [ColorGlassPages] page. The rows appear once the master switch is on. */
@Composable
internal fun SeraphimGlassPage(kit: UiKit, mode: GlassPage, open: (Page) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val store = context.seraphimStore
    val host = rememberSeraphimRows(kit, Hosts.Ui)
    val state = host.state
    val settings = remember(state.values) { PanelSettings.fromPreferences(state.values) }
    // The activity context follows the app language and night mode.
    val rows = remember(mode, settings, LocalConfiguration.current) { ColorGlassPages(context, settings).rows(mode) }
    val editable = state.editable(Hosts.Ui)
    var confirming by remember(mode) { mutableStateOf<GlassRow.Action?>(null) }
    var typing by remember(mode) { mutableStateOf<GlassRow.TextInput?>(null) }
    var colouring by remember(mode) { mutableStateOf<GlassRow.Color?>(null) }
    // Only the values that differ are written. A default is removed, not stored.
    fun save(next: PanelSettings) = store.put(PanelSettings.changes(settings, next))
    val sendTest = rememberHeadsUpTest()

    @Composable fun Row(row: GlassRow) = when (row) {
        is GlassRow.Section -> Unit
        is GlassRow.Toggle -> {
            val page = row.page
            if (page == null) kit.SwitchItem(row.title, row.checked, row.summary.ifEmpty { null }, editable) { save(row.update(it)) }
            else kit.Item(row.title, summary = row.summary.ifEmpty { null }, onClick = { open(page.route) },
                trailing = { kit.Toggle(row.checked, editable) { save(row.update(it)) } })
        }
        is GlassRow.Slider -> {
            val defaultLabel = stringResource(R.string.cg_default)
            LauncherSlider(kit, R.string.cg_parameters, row.value, row.range, row.default,
                enabled = editable && row.enabled, suffix = row.unit,
                formattedTitle = if (row.summary.isEmpty()) row.title else "${row.title} · ${row.summary}",
                format = { value ->
                    when {
                        row.zeroIsDefault && value == 0 -> defaultLabel
                        row.divisor > 1 -> "%.2f".format(value / row.divisor.toFloat()) + row.unit
                        else -> "$value${row.unit}"
                    }
                }) { save(row.update(if (it == row.default) row.reset else it)) }
        }
        is GlassRow.Choice -> kit.Dropdown(row.title, row.labels, row.selected, editable) { save(row.update(it)) }
        is GlassRow.Color -> kit.Item(row.title,
            summary = row.color?.let { "#%08X".format(it) } ?: stringResource(R.string.cg_default), enabled = editable,
            onClick = { colouring = row }, trailing = { row.color?.let {
                Box(Modifier.size(24.dp).clip(CircleShape).background(Color(it)))
            } })
        is GlassRow.Page -> kit.Item(row.title, summary = row.summary.ifEmpty { null },
            onClick = { open(row.mode.route) }, trailing = { kit.Chevron() })
        is GlassRow.Action -> kit.Item(row.title, enabled = editable,
            onClick = { if (row.confirm == null) save(row.update()) else confirming = row })
        is GlassRow.TextInput -> kit.Item(row.title, enabled = editable, onClick = { typing = row },
            trailing = { kit.Chevron() })
        is GlassRow.HeadsUpTest -> kit.Item(row.title, onClick = sendTest)
    }

    kit.Frame(stringResource(ColorGlassPages.title(mode)), back, action = { SystemUiRestart(kit, state) }, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            if (mode == GlassPage.SoftLightGlass || !state[SeraphimKeys.Glass]) kit.Group(null, listOf<Slot>({
                host.Switch(SeraphimKeys.Glass, R.string.soft_light_glass_title, R.string.soft_light_glass_summary)
            }))
            if (state[SeraphimKeys.Glass]) {
                val groups = rows.fold(mutableListOf(null as String? to mutableListOf<GlassRow>())) { all, row ->
                    if (row is GlassRow.Section) all += row.title to mutableListOf() else all.last().second += row
                    all
                }.filter { it.second.isNotEmpty() }
                for ((title, content) in groups) kit.Group(title, content.map<GlassRow, Slot> { row -> { Row(row) } })
            }
        }
    }

    val action = confirming
    kit.Dialog(if (action == null) null else DialogSpec(action.title, stringResource(android.R.string.ok),
        dismiss = { confirming = null }, summary = action.confirm, cancel = stringResource(android.R.string.cancel),
        confirm = { confirming = null; save(action.update()) }))

    val input = rememberTextFieldState()
    val naming = typing
    LaunchedEffect(naming) { if (naming != null) input.clearText() }
    kit.Dialog(if (naming == null) null else DialogSpec(naming.title, stringResource(android.R.string.ok),
        dismiss = { typing = null }, cancel = stringResource(android.R.string.cancel),
        confirm = {
            val name = input.text.toString().trim()
            if (name.isNotEmpty()) {
                typing = null
                save(naming.update(name))
            }
        }, content = {
            TextField(input, Modifier.fillMaxWidth(), label = { Text(naming.hint) }, lineLimits = TextFieldLineLimits.SingleLine)
        }))

    ColourDialog(kit, colouring, dismiss = { colouring = null }) { row, colour -> save(row.update(colour)) }
}

/** Hue, saturation, brightness and opacity. "Default" gives the colour back to the system. */
@Composable
private fun ColourDialog(kit: UiKit, row: GlassRow.Color?, dismiss: () -> Unit, pick: (GlassRow.Color, Int?) -> Unit) {
    var hue by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(0f) }
    var brightness by remember { mutableFloatStateOf(1f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(row) {
        val start = (row ?: return@LaunchedEffect).color ?: 0xffffffff.toInt()
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) }
        hue = hsv[0] / 360f
        saturation = hsv[1]
        brightness = hsv[2]
        opacity = (start ushr 24) / 255f
    }
    fun colour() = android.graphics.Color.HSVToColor((opacity * 255f + 0.5f).toInt(),
        floatArrayOf(hue * 360f, saturation, brightness))
    kit.Dialog(if (row == null) null else DialogSpec(row.title, stringResource(android.R.string.ok), dismiss = dismiss,
        cancel = stringResource(R.string.cg_default), decline = { dismiss(); pick(row, null) },
        confirm = { dismiss(); pick(row, colour()) }, content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(colour())))
                Text("#%08X".format(colour()), color = LocalPalette.current.secondary)
                Part(kit, R.string.seraphim_colour_hue, hue) { hue = it }
                Part(kit, R.string.seraphim_colour_saturation, saturation) { saturation = it }
                Part(kit, R.string.seraphim_colour_brightness, brightness) { brightness = it }
                Part(kit, R.string.cg_opacity, opacity) { opacity = it }
            }
        }))
}

@Composable
private fun Part(kit: UiKit, label: Int, value: Float, change: (Float) -> Unit) = Column {
    Text(stringResource(label), color = LocalPalette.current.secondary)
    kit.Slider(value, true, Modifier.fillMaxWidth(), change)
}

@Composable
private fun rememberHeadsUpTest(): () -> Unit {
    val context = LocalContext.current
    fun denied() = Toast.makeText(context, R.string.cg_heads_up_test_denied, Toast.LENGTH_LONG).show()
    fun send() { if (!sendHeadsUpTest(context)) denied() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) send() else denied() }
    return {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) send()
        else permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

private const val TEST_CHANNEL = "soundbar_heads_up_test"
private const val TEST_ID = 0x4347

/** False when notifications of this app are blocked. */
internal fun sendHeadsUpTest(context: Context): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return false
    manager.createNotificationChannel(NotificationChannel(TEST_CHANNEL,
        context.getString(R.string.cg_heads_up_test_channel), NotificationManager.IMPORTANCE_HIGH))
    manager.notify(TEST_ID, Notification.Builder(context, TEST_CHANNEL)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(context.getString(R.string.cg_heads_up_test_title))
        .setContentText(context.getString(R.string.cg_heads_up_test_body))
        .setContentIntent(PendingIntent.getActivity(context, TEST_ID, Intent(), PendingIntent.FLAG_IMMUTABLE))
        .setAutoCancel(true).build())
    return true
}
