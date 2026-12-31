package com.mi.oruviax.seraphim.launcher

import android.content.Context
import com.mi.oruviax.seraphim.compat.ModernReflect
import java.lang.reflect.Modifier

internal object LauncherDynamicTargets {
    fun assets(loader: ClassLoader) = LauncherDexResolver.type(loader, "category-assets") { dex ->
        dex.findMethod {
            matcher { usingStrings("launcher_initAssetData"); paramTypes(Context::class.java.name); returnType = "void" }
        }.single { it.isConstructor }.className
    }

    fun updateAssets(loader: ClassLoader) = LauncherDexResolver.method(loader, "category-assets-update") { dex ->
        dex.findMethod {
            matcher { declaredClass = assets(loader).name; usingStrings(""); paramTypes("java.util.ArrayList"); returnType = "void" }
        }.single { !Modifier.isStatic(it.modifiers) }
    }

    fun executor(loader: ClassLoader): java.lang.reflect.Field {
        val legacy = ModernReflect.findClassIfExists("ej.a", loader)?.declaredFields?.singleOrNull {
            it.name == "a" && Modifier.isStatic(it.modifiers) &&
                java.util.concurrent.ExecutorService::class.java.isAssignableFrom(it.type)
        }
        if (legacy != null) return legacy.apply { isAccessible = true }
        return LauncherDexResolver.field(loader, "category-executor-v2") { dex ->
            val initializer = dex.findMethod {
                matcher { usingStrings("THREAD_POOL_EXECUTOR"); name = "<clinit>" }
            }.single { it.className.indexOf('.') < 0 }
            val executors = initializer.usingFields.map { it.field }.distinctBy { it.descriptor }.filter {
                it.className == initializer.className && Modifier.isStatic(it.modifiers) &&
                    java.util.concurrent.ExecutorService::class.java.isAssignableFrom(it.getFieldInstance(loader).type)
            }
            executors.singleOrNull { it.typeName == "com.oplus.dispatch.OCDExecutorService" } ?: executors.single()
        }
    }
}
