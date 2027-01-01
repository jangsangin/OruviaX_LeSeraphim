package com.mi.oruviax.scopes

internal object InstallerRoutingPolicy {
    const val APK_TYPE = "application/vnd.android.package-archive"
    const val VIEW = "android.intent.action.VIEW"
    const val INSTALL = "android.intent.action.INSTALL_PACKAGE"
    const val DELETE = "android.intent.action.DELETE"
    const val UNINSTALL = "android.intent.action.UNINSTALL_PACKAGE"
    const val CONFIRM_INSTALL = "android.content.pm.action.CONFIRM_INSTALL"
    private val actions = setOf(VIEW, INSTALL, DELETE, UNINSTALL, CONFIRM_INSTALL)
    private val packagePattern = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")
    private val numberedApk = Regex(".*\\.apk\\.\\d+$", RegexOption.IGNORE_CASE)

    fun isUninstall(action: String?) = action == DELETE || action == UNINSTALL

    fun validPackage(value: String) = value.isEmpty() ||
        (value.length <= 8192 && value.matches(packagePattern))

    fun isArchiveName(name: String?): Boolean {
        val path = name.orEmpty().substringBefore('?').substringBefore('#')
        return listOf(".apk", ".apks", ".xapk", ".apkm").any { path.endsWith(it, ignoreCase = true) } ||
            numberedApk.matches(path)
    }

    fun shouldRedirect(
        action: String?,
        type: String?,
        uri: String?,
        componentPackage: String?,
        uninstallEnabled: Boolean,
        sessionEnabled: Boolean,
        systemInstaller: String = "",
        interceptSystem: Boolean = false,
        displayName: String? = null,
    ): Boolean {
        if (action !in actions) return false
        if (componentPackage != null &&
            (!interceptSystem || systemInstaller.isBlank() || componentPackage != systemInstaller)
        ) return false
        if (isUninstall(action)) return uninstallEnabled && uri?.startsWith("package:") == true
        if (action == CONFIRM_INSTALL) return sessionEnabled
        if (action == INSTALL) return true
        if (uri != null && !uri.startsWith("file://") && !uri.startsWith("content://")) return false
        return type == APK_TYPE || isArchiveName(uri) ||
            (uri?.startsWith("content://") == true && isArchiveName(displayName))
    }
}

internal data class InstallerConfig(
    val enabled: Boolean = false,
    val targetPackage: String = "",
    val uninstall: Boolean = false,
    val session: Boolean = false,
    val interceptSystem: Boolean = false,
    val systemPackage: String = "",
    val removeDefaultPolicy: Boolean = false,
) {
    val valid: Boolean
        get() = InstallerRoutingPolicy.validPackage(targetPackage.trim()) &&
            InstallerRoutingPolicy.validPackage(systemPackage.trim())

    fun normalized(): InstallerConfig {
        val cleanTarget = targetPackage.trim().takeIf(InstallerRoutingPolicy::validPackage).orEmpty()
        val cleanSystem = systemPackage.trim().takeIf(InstallerRoutingPolicy::validPackage).orEmpty()
        return copy(targetPackage = cleanTarget, systemPackage = cleanSystem)
    }

    fun values(): Map<String, Any> = linkedMapOf(
        KEY_ENABLED to enabled,
        KEY_PACKAGE to targetPackage,
        KEY_UNINSTALL to uninstall,
        KEY_SESSION to session,
        KEY_INTERCEPT_SYSTEM to interceptSystem,
        KEY_SYSTEM_PACKAGE to systemPackage,
        KEY_REMOVE_DEFAULT_POLICY to removeDefaultPolicy,
    )

    companion object {
        const val KEY_ENABLED = "installer_enabled"
        const val KEY_PACKAGE = "installer_package"
        const val KEY_UNINSTALL = "installer_uninstall"
        const val KEY_SESSION = "installer_session"
        const val KEY_INTERCEPT_SYSTEM = "installer_intercept_system"
        const val KEY_SYSTEM_PACKAGE = "installer_system_package"
        const val KEY_REMOVE_DEFAULT_POLICY = "installer_remove_default_policy"

        private val booleanKeys = setOf(
            KEY_ENABLED,
            KEY_UNINSTALL,
            KEY_SESSION,
            KEY_INTERCEPT_SYSTEM,
            KEY_REMOVE_DEFAULT_POLICY,
        )
        private val stringKeys = setOf(KEY_PACKAGE, KEY_SYSTEM_PACKAGE)
        /** What this fork and ONextBox called the same settings. Read only while the current name is absent. */
        val former = mapOf(
            KEY_PACKAGE to "installer_selected_package",
            KEY_UNINSTALL to "installer_intercept_uninstall",
            KEY_SESSION to "installer_intercept_session_install",
            KEY_REMOVE_DEFAULT_POLICY to "installer_remove_default_app_policy",
        )
        val keys: Set<String> = booleanKeys + stringKeys + former.values

        fun owns(key: String): Boolean = key in keys

        fun accepts(key: String, value: Any?): Boolean = when (former.entries.find { it.value == key }?.key ?: key) {
            in booleanKeys -> value is Boolean
            in stringKeys -> value is String && InstallerRoutingPolicy.validPackage(value)
            else -> false
        }

        fun fromValues(values: Map<String, *>) = read(values + former.filter { (now, old) -> now !in values && old in values }
            .mapValues { (_, old) -> values[old] })

        private fun read(raw: Map<String, *>) = InstallerConfig(
            enabled = raw[KEY_ENABLED] == true,
            targetPackage = (raw[KEY_PACKAGE] as? String).orEmpty(),
            uninstall = raw[KEY_UNINSTALL] == true,
            session = raw[KEY_SESSION] == true,
            interceptSystem = raw[KEY_INTERCEPT_SYSTEM] == true,
            systemPackage = (raw[KEY_SYSTEM_PACKAGE] as? String).orEmpty(),
            removeDefaultPolicy = raw[KEY_REMOVE_DEFAULT_POLICY] == true,
        ).normalized()
    }
}
