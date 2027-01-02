package com.mi.oruviax.seraphim.launcher

import android.content.Context
import android.content.DialogInterface
import android.view.View
import android.widget.TextView
import android.widget.Toast
import com.mi.oruviax.scopes.HostReflect
import com.mi.oruviax.seraphim.FeatureHost
import com.mi.oruviax.seraphim.HookLog
import com.mi.oruviax.seraphim.SeraphimHost
import com.mi.oruviax.seraphim.SeraphimKeys
import com.mi.oruviax.seraphim.launcher.LauncherFolderAdd.id
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.stream.Stream

/**
 * "Remove" in the long-press menu of a folder, below the stock "Ungroup". It takes the folder and its icons off the
 * home screen the way stock removes a widget stack. No app is uninstalled. Only with an app drawer, because without
 * one the icons are the only way to the apps.
 */
internal object LauncherFolderDelete {
    private const val TAG = "LauncherFolderDelete"
    private const val LAUNCHER = "com.android.launcher.Launcher"
    private const val POPUP = "com.android.launcher3.popup."
    private const val ACTIONS = POPUP + "OplusBaseSystemShortcut"
    private const val FOLDER_INFO = "com.android.launcher3.model.data.FolderInfo"
    private const val ITEM_INFO = "com.android.launcher3.model.data.ItemInfo"
    private const val FOLDER = 3
    private const val HOME = -100
    private const val DOCK = -101
    private const val RESIZE_FRAME = 1 shl 25

    fun follow(app: SeraphimHost) = app.group("Folder removal", SeraphimKeys.FolderDelete) { install() }

    private fun FeatureHost.install() {
        val launcher = loader.loadClass(LAUNCHER)
        val remove = removal(launcher, HostReflect.findClass(ITEM_INFO, loader))
        val mode = LauncherModeApi(loader)
        val drawer = mode.drawer
        val current = mode.instance
        val actions = loader.loadClass(ACTIONS)
        // Reading statics may initialize launcher context. Wait for the first actual menu.
        val factory by lazy {
            runCatching { factory(HostReflect.findClass(POPUP + "SystemShortcut\$Factory", loader), actions) }
                .onFailure { HookLog.w(TAG, "Menu entry unavailable", it) }.getOrNull()
        }
        together {
            around(loader.loadClass("$ACTIONS\$FolderDisband").getDeclaredMethod("onClick", View::class.java)) { call ->
                val action = checkNotNull(call.thisObject)
                if (!isOurs(action)) return@around call.proceed()
                // Never fall back to the stock click here, that one is "Ungroup".
                runCatching { ask(action, remove) }.onFailure { HookLog.w(TAG, "Folder not removed", it) }
                null
            }
            val supported = launcher.getDeclaredMethod("getSupportedShortcuts")
            around(supported) { call ->
                val original = call.proceed()
                if (original !is Stream<*>) return@around original
                val inDrawerMode = runCatching { drawer.invoke(current.invoke(null)) == true }
                    .onFailure { HookLog.w(TAG, "Launcher mode unknown", it) }.getOrDefault(false)
                val entry = (if (inDrawerMode) factory else null) ?: return@around original
                Stream.concat(original, Stream.of(entry))
            }
            deoptimize(supported)
            for (name in listOf("model.ShortcutDataBuilder", "presenter.Launcher3PopupPresenter")) {
                HostReflect.findClassIfExists(POPUP + name, loader)?.declaredMethods
                    ?.filter { it.name in listOf("collectDefaultSystemShortcuts", "buildPopupData", "showForLauncherIcon") && !it.isBridge }
                    ?.forEach(::deoptimize)
            }
        }
    }

    /** The launcher's own "remove this item": r8 renames it, its parameters stay. A twin without a result is not it. */
    internal fun removal(launcher: Class<*>, info: Class<*>): Method {
        val flag = Boolean::class.javaPrimitiveType!!
        val text = String::class.java
        val shape = arrayOf(View::class.java, info, Runnable::class.java, text, text, flag, flag, flag)
        return launcher.declaredMethods.single {
            it.returnType == flag && !Modifier.isStatic(it.modifiers) && it.parameterTypes.contentEquals(shape)
        }.apply { isAccessible = true }
    }

    /** Makes a second "Ungroup" entry, which brings its colour and conditions, with the icon and text of "Remove". */
    private fun factory(type: Class<*>, actions: Class<*>): Any {
        val stock = checkNotNull(actions.getDeclaredField("FOLDER_DISBAND").apply { isAccessible = true }.get(null))
        val create = type.declaredMethods.single { it.name == "getShortcut" }
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { self, method, args ->
            when (method.name) {
                "getShortcut" -> runCatching {
                    if (!removable(args[1])) return@runCatching null
                    val context = args[0] as Context
                    create.invoke(stock, *args)?.also { entry ->
                        HostReflect.setIntField(entry, "mIconResId", context.id("launcher_system_shortcut_ic_delete", "drawable"))
                        val label = context.id("remove_action", "string")
                        HostReflect.setIntField(entry, "mAccessibilityActionId", label)
                        HostReflect.setIntField(entry, "mLabelResId", label)
                    }
                }.onFailure { HookLog.w(TAG, "Menu entry not made", it) }.getOrNull()
                "equals" -> self === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(self)
                "toString" -> TAG
                else -> null
            }
        }
    }

    /** Not the folder of hidden apps, nor the store's folders of suggested apps, which stock cleans up separately. */
    private fun removable(info: Any?) = info != null && info.javaClass.name == FOLDER_INFO &&
        HostReflect.getIntField(info, "itemType") == FOLDER && HostReflect.getIntField(info, "mRecommendId") <= 0 &&
        HostReflect.getIntField(info, "container").let { it == HOME || it == DOCK }

    private fun isOurs(action: Any) = HostReflect.getIntField(action, "mLabelResId") ==
        (HostReflect.getObjectField(action, "mTarget") as Context).id("remove_action", "string")

    /** The same steps and the same kind of question as stock "Ungroup", with the texts of removing icons. */
    private fun ask(action: Any, remove: Method) {
        val launcher = HostReflect.getObjectField(action, "mTarget") as Context
        val info = checkNotNull(HostReflect.getObjectField(action, "mItemInfo"))
        if (LauncherFolderAdd.layoutLocked(launcher)) {
            Toast.makeText(launcher, launcher.id("launcher_locked_toast_new", "string"), Toast.LENGTH_SHORT).show()
            return
        }
        val loader = launcher.javaClass.classLoader
        HostReflect.callStaticMethod(HostReflect.findClass(POPUP + "PopupMenuManager", loader), "closeOpenContainer", launcher, 90, true)
        closeResizeFrame(launcher)

        val contents = (HostReflect.getObjectField(info, "contents") as List<*>).filterNotNull()
        val message = if (contents.any { HostReflect.getIntField(it, "itemType") in SHORTCUTS })
            "delet_multi_apps_and_deep_shortcuts_alert_popup_message" else "delet_alert_popup_message"
        val popup = HostReflect.findClass(POPUP + "OplusAlertPopup", loader)
        val answer = DialogInterface.OnClickListener { dialog, button ->
            if (button != DialogInterface.BUTTON_POSITIVE) dialog.dismiss()
            else runCatching { delete(launcher, info, remove) }.onFailure { HookLog.w(TAG, "Folder not removed", it) }
        }
        // The last number is Kotlin's mask of defaults: the button colour, as stock passes it.
        HostReflect.callStaticMethod(popup, "createMultiMessageDialog\$default", HostReflect.newInstance(popup, launcher),
            launcher.getString(launcher.id("delet_one_alert_popup_title", "string"), nameOf(launcher, info)),
            launcher.resources.getQuantityString(launcher.id(message, "plurals"), contents.size, contents.size),
            arrayOf(launcher.getString(launcher.id("remove_action", "string")), launcher.getString(launcher.id("alert_hide_cancel", "string"))),
            null, answer, null, 64)
    }

    /** Pinned shortcuts. Unlike apps they are not in the drawer. */
    private val SHORTCUTS = setOf(1, 6)

    private fun closeResizeFrame(launcher: Context) {
        val views = HostReflect.findClass("com.android.launcher3.AbstractFloatingView", launcher.javaClass.classLoader)
        HostReflect.callStaticMethod(views, "closeOpenViews", RESIZE_FRAME, launcher, true)
    }

    private fun iconOf(launcher: Context, info: Any): View? {
        val helper = HostReflect.findClass("com.android.launcher3.WorkspaceHelper", launcher.javaClass.classLoader)
        val icon = HostReflect.callStaticMethod(helper, "getHomescreenIconByItemId",
            HostReflect.callMethod(launcher, "getWorkspace"), HostReflect.getIntField(info, "id")) as? View
        return icon?.takeIf { removable(it.tag) }
    }

    /** What the home screen shows: stock keeps the names of its own folders as marks. */
    private fun nameOf(launcher: Context, info: Any): String {
        val shown = runCatching { (HostReflect.getObjectField(checkNotNull(iconOf(launcher, info)), "mFolderName") as TextView).text }
        return (shown.getOrNull()?.takeIf { it.isNotBlank() } ?: HostReflect.getObjectField(info, "title"))?.toString().orEmpty()
    }

    private fun delete(launcher: Context, asked: Any, remove: Method) {
        val icon = iconOf(launcher, asked) ?: return HookLog.w(TAG, "The folder is gone already")
        // The home screen may have been loaded again while the question was open.
        val info = icon.tag
        val count = (HostReflect.getObjectField(info, "contents") as List<*>).size
        val docked = HostReflect.getIntField(info, "container") == DOCK
        closeResizeFrame(launcher)
        if (docked) HostReflect.callStaticMethod(
            HostReflect.findClass(POPUP + "PopupBlurHelper", launcher.javaClass.classLoader), "executePopupDeferredImmediately", launcher)
        // From the database too, close the gap as the arrangement asks for it, and fade out first.
        remove.invoke(launcher, icon, info, Runnable {
            runCatching {
                // Stock leaves folders out when it updates the dock.
                if (docked) HostReflect.callMethod(HostReflect.callMethod(launcher, "getHotseat"), "onRemoveItem", info)
                HostReflect.callMethod(HostReflect.callMethod(launcher, "getWorkspace"), "stripEmptyScreens")
                HostReflect.callMethod(HostReflect.callMethod(launcher, "getDragController"), "updateHasFinishAutoReorder")
            }.onFailure { HookLog.w(TAG, "Page not tidied up", it) }
            HookLog.i(TAG, "Removed a folder with $count icons, dock=$docked")
        }, TAG, null, true, true, true)
    }
}
