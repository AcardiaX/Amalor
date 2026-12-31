package me.acardia.amalor.xposed.theme

import android.content.Context
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import me.acardia.amalor.AppThemeTarget
import me.acardia.amalor.NetworkTypeOptions
import me.acardia.amalor.xposed.CachedBooleanPreferences
import java.lang.reflect.Modifier

/** Keep the app-defined drawable/theme when its COUI overlay would otherwise tint it. */
class AppThemeOverlayHook(private val module: XposedModule, private val loader: ClassLoader, private val target: AppThemeTarget) {
    private val flags = CachedBooleanPreferences(module.getRemotePreferences(NetworkTypeOptions.GROUP))

    fun install() {
        // SecurityPermission 17.02.003 made COUIThemeOverlay.isRejectTheme static.
        val type = try {
            loader.loadClass(target.className)
        } catch (missing: ClassNotFoundException) {
            if (target != AppThemeTarget.PERMISSIONS) throw missing
            loader.loadClass("ix")
        }
        val staticGate = type.name == "ix"
        val reject = type.getDeclaredMethod(if (staticGate) "e" else target.methodName, Context::class.java)
            .apply { isAccessible = true }
        check(reject.returnType == Boolean::class.javaPrimitiveType && Modifier.isStatic(reject.modifiers) == staticGate)
        val callers = if (staticGate) listOf(
            loader.loadClass("j12").getDeclaredMethod("a", Context::class.java, android.widget.ImageView::class.java,
                Boolean::class.javaPrimitiveType, Int::class.javaPrimitiveType),
            loader.loadClass("com.coui.appcompat.card.COUICardEntrancePreference").getDeclaredMethod("v", loader.loadClass("rl1"))
        ) else listOfNotNull(runCatching {
            loader.loadClass(target.callerClass).getDeclaredMethod(target.callerMethod, Context::class.java)
        }.getOrNull())
        module.hook(reject).setId("amalor-app-theme:${target.packageName}")
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                if (flags.get(target.preferenceKey)) true else chain.proceed()
            }
        // Both icon tinting and theme-style resolution call this gate, including private callers.
        type.declaredMethods.filter { !Modifier.isAbstract(it.modifiers) && !Modifier.isNative(it.modifiers) }
            .forEach { module.deoptimize(it) }
        callers.forEach { module.deoptimize(it) }
    }
}
