package com.mi.oruviax.launcher.pages

import android.content.Context
import android.provider.Settings
import com.mi.oruviax.launcher.RootSetting

internal enum class LeftScreen(val type: Int, val left: Int) {
    Shelf(1, 1), Disabled(0, 0), Default(2, 1);

    companion object {
        private const val TYPE = "assistant_screen_type"
        private const val LEFT = "assistant_screen_type_left_enable"

        internal fun decode(type: String?, left: String?, fromShell: Boolean = false): LeftScreen? {
            if (!fromShell && (type == "null" || left == "null")) return null
            if (type != "null" && type != "0" && type != "1" && type != "2") return null
            if (left != "null" && left != "0" && left != "1") return null
            return when {
                type == "0" || left == "0" -> Disabled
                type == "1" -> Shelf
                else -> Default
            }
        }

        // One shell, two fixed Secure keys. Remember a missing value as missing, not as a default.
        private fun script(choice: LeftScreen?) = """
            read_key() { /system/bin/settings --user "${'$'}user" get secure "${'$'}1"; }
            put_key() { /system/bin/settings --user "${'$'}user" put secure "${'$'}1" "${'$'}2"; }
            old_type=${'$'}(read_key $TYPE) || exit 1
            old_left=${'$'}(read_key $LEFT) || exit 1
            case "${'$'}old_type" in null|0|1|2) ;; *) exit 1;; esac
            case "${'$'}old_left" in null|0|1) ;; *) exit 1;; esac
        """.trimIndent() + "\n" + if (choice == null) {
            "printf '%s\\n%s\\n' \"${'$'}old_type\" \"${'$'}old_left\""
        } else """
            undo() {
                [ "${'$'}2" != "${'$'}3" ] && [ "${'$'}(read_key "${'$'}1")" = "${'$'}3" ] || return 0
                if [ "${'$'}2" = null ]; then
                    /system/bin/settings --user "${'$'}user" delete secure "${'$'}1" >/dev/null
                else
                    put_key "${'$'}1" "${'$'}2"
                fi
            }
            rollback() {
                undo $LEFT "${'$'}old_left" ${choice.left}
                undo $TYPE "${'$'}old_type" ${choice.type}
            }
            trap 'rollback; exit 1' HUP INT TERM
            if { [ "${'$'}old_type" = ${choice.type} ] || put_key $TYPE ${choice.type}; } &&
               { [ "${'$'}old_left" = ${choice.left} ] || put_key $LEFT ${choice.left}; } &&
               [ "${'$'}(read_key $TYPE)" = ${choice.type} ] && [ "${'$'}(read_key $LEFT)" = ${choice.left} ]; then
                trap - HUP INT TERM
                exit 0
            fi
            rollback
            exit 1
        """.trimIndent()

        private val setting = RootSetting<LeftScreen>(
            read = { context ->
                decode(
                    Settings.Secure.getString(context.contentResolver, TYPE),
                    Settings.Secure.getString(context.contentResolver, LEFT),
                )
            },
            script = ::script,
            result = { raw, choice ->
                // Writes return success only after both readbacks match in the same shell.
                if (choice != null) choice else {
                    val lines = raw.lines()
                    if (lines.size == 2) decode(lines[0], lines[1], fromShell = true) else null
                }
            },
        )

        suspend fun access(context: Context, choice: LeftScreen? = null) = setting.access(context, choice)
    }
}
