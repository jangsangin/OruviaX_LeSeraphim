package com.mi.oruviax.scopes

import android.view.View
import android.view.inputmethod.EditorInfo
import com.mi.oruviax.launcher.icons.slot
import com.mi.oruviax.scopes.Option.*
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.WeakHashMap
import kotlin.math.min

internal fun AppHost.keyboardMaterialApps() {
    val apply = KeyboardMaterial.application(symbols)
    val candidates = KeyboardMaterial.gate(apply)
    if (candidates.isNotEmpty()) {
        val gate = candidates.single()
        callers(gate, depth = 2)
        guarded(reflect(gate), KeyboardMaterialUnlock) { call ->
            if (KeyboardMaterial.packageName((call.getArg(0) as? EditorInfo)?.packageName)) true else call.proceed()
        }
        return
    }
    // Older builds inline the check in the blur application method.
    val list = KeyboardMaterial.legacyList(apply)
    val allowed = list.getFieldInstance(loader).apply { isAccessible = true }.get(null) as ArrayList<*>
    check(KeyboardMaterial.isMaterialList(allowed))
    val readers = list.readers.filter { it.isMethod }
    check(readers.any { it.descriptor == apply.descriptor })
    readers.forEach { deoptimize(reflect(it)); callers(it, depth = 2) }
    around(ArrayList::class.java.getDeclaredMethod("contains", Any::class.java)) { call ->
        if (call.thisObject === allowed && enabled(KeyboardMaterialUnlock) && KeyboardMaterial.packageName(call.getArg(0))) true
        else call.proceed()
    }
}

internal fun AppHost.keyboardMainBlur() {
    val container = KeyboardLayout.container(symbols)
    val parent = require(container.className)
    val delegate = parent.declaredFields.single { field ->
        !Modifier.isStatic(field.modifiers) && field.type.declaredConstructors.any {
            it.parameterTypes.contentEquals(arrayOf(parent))
        } && KeyboardMaterial.mainPasses(symbols, field.type.name).isNotEmpty()
    }.apply { isAccessible = true }
    val passes = KeyboardMaterial.mainPasses(symbols, delegate.type.name)
    val manager = passes.flatMap { it.usingFields }.map { it.field }.distinctBy { it.descriptor }
        .filter { !Modifier.isStatic(it.modifiers) && it.className == delegate.type.name }
        .map { it.getFieldInstance(loader).apply { isAccessible = true } }
    val layout = parent.getDeclaredMethod("getKeyboardLayout").apply { isAccessible = true }
    installKeyboardBlur(parent, delegate, passes.map(::reflect), manager, { owner ->
        val view = manager.firstNotNullOfOrNull { it.get(owner)?.takeIf(parent::isInstance) as? View }
        view?.let { layout.invoke(it) as? View ?: it }
    })
}

internal fun AppHost.keyboardPanelBlur() {
    val panel = require(KeyboardMaterial.PANEL)
    val view = panel.slot("a")
    check(View::class.java.isAssignableFrom(view.type))
    val passes = listOfNotNull(panel.declares("b", UNIT), panel.declares("a", UNIT, View::class.java))
    installKeyboardBlur(null, null, passes, listOf(panel.slot("b"))) { view.get(it) as? View }
}

private fun AppHost.installKeyboardBlur(parent: Class<*>?, delegate: Field?, passes: List<Method>,
                                        fields: List<Field>, target: (Any) -> View?) {
    val managerType = require(KeyboardMaterial.MANAGER)
    val radius = runCatching { managerType.getMethod("setBlurRadius", INT) }.getOrNull()
    val corner = runCatching { managerType.getMethod("setCornerRadius", FLOAT, FLOAT, FLOAT, FLOAT) }.getOrNull()
    val refresh = passes.filter { it.parameterCount == 0 }
    check(refresh.isNotEmpty())
    val owners = WeakHashMap<Any, Boolean>()
    fun apply(owner: Any) {
        val manager = fields.firstNotNullOfOrNull { field -> field.get(owner)?.takeIf(managerType::isInstance) } ?: return
        val view = target(owner) ?: return
        owners[owner] = true
        val current = prefs
        if (current.on(KeyboardBlurRadius)) radius?.invoke(manager, current[KeyboardBlurRadiusValue])
        if (current.on(KeyboardBlurCorner) && view.width > 0 && view.height > 0) {
            val r = min(view.width, view.height) * current[KeyboardBlurCornerValue] / 200f
            corner?.invoke(manager, r, r, r, r)
        }
    }
    passes.forEach { method ->
        after(method) { call, _ -> call.thisObject?.let(::apply) }
        bind("keyboard blur callers") { callers(symbols.data(method)) }
    }
    keyboardRefresh(*keyboardBlur, KeyboardBlurRadiusValue, KeyboardBlurCornerValue, KeyboardBlurOpacityValue) {
        val views = keyboardViews { view -> parent?.isInstance(view) ?: view.javaClass.name.startsWith(KEYBOARD) }
        views.forEach { view ->
            val field = delegate ?: view.javaClass.declaredFields.firstOrNull { it.type == refresh.first().declaringClass }
            field?.apply { isAccessible = true }?.get(view)?.let { owners[it] = true }
        }
        owners.keys.toList().forEach { owner ->
            if (target(owner)?.isAttachedToWindow == true) refresh.forEach { method ->
                bind("keyboard material refresh ${method.name}") { method.invoke(owner) }
            }
        }
    }
}
