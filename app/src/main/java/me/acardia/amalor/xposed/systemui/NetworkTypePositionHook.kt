package me.acardia.amalor.xposed.systemui

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import me.acardia.amalor.xposed.HotReload
import java.util.WeakHashMap

/** BigType placement adapted from ONextBox LargeNetworkPositionHooker (GPL-3.0). */
internal class NetworkTypePositionHook(private val r: NativeFeatures) {
    private val originalLayouts = WeakHashMap<ViewGroup, IntArray>()

    fun install() {
        val prefix = "com.oplus.systemui.statusbar.pipeline.mobile.ui.view."
        for (name in listOf("BigTypeStatusBarMobileViewBinder", "BigTypeStatusBarMobileViewBinderLegacy")) {
            val type = r.type(prefix + name)
            val inflate = type.getDeclaredMethod("fromContext", Context::class.java)
            r.hook("network-position:$name", inflate) { chain ->
                chain.proceed().also { root -> if (root is ViewGroup) positionView(root) }
            }
            r.module.deoptimize(inflate)
        }
        r.type("com.oplus.systemui.statusbar.pipeline.OplusMobileSignalExImpl").declaredMethods
            .filter { it.name == "inflateMobileView" }.forEach { r.module.deoptimize(it) }
        HotReload.save("networkPosition.views") { originalLayouts.keys.toTypedArray() }
        HotReload.onRetire { originalLayouts.forEach { (root, original) -> positionView(root, original) } }
        (HotReload.previous("networkPosition.views") as? Array<*>)?.filterIsInstance<ViewGroup>()?.forEach { positionView(it) }
        installStacked()
    }

    @SuppressLint("DiscouragedApi")
    private fun positionView(root: ViewGroup, restore: IntArray? = null) {
        fun find(name: String) = root.findViewById<View>(root.resources.getIdentifier(name, "id", "com.android.systemui"))
        val text = find("mobile_type_text")
        if (text == null) {
            // Legacy keeps the label and data arrows together in a LinearLayout.
            val group = find("mobile_type_alone")?.parent as? LinearLayout ?: return
            val signal = find("mobile_combo_real") ?: return
            val parent = group.parent as? LinearLayout ?: return
            if (signal.parent !== parent) return
            val from = parent.indexOfChild(group)
            val signalIndex = parent.indexOfChild(signal)
            val rtl = root.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            if (restore == null && (from < signalIndex) == !rtl) return
            if (restore == null) originalLayouts.putIfAbsent(root, intArrayOf(from))
            val params = group.layoutParams
            parent.removeView(group)
            val to = restore?.first() ?: (parent.indexOfChild(signal) + if (rtl) 1 else 0)
            parent.addView(group, to.coerceIn(0, parent.childCount), params)
            return
        }

        // The C17 inner ConstraintLayout is explicitly LTR, including on RTL devices.
        val roaming = find("mobile_roaming_text") ?: return
        val signal = find("mobile_signal_data_outer") ?: return
        if (text.parent !== signal.parent || text.parent !== roaming.parent) return
        val views = listOf(roaming, text, signal)
        val paramsClass = text.layoutParams.javaClass
        if (!views.all { paramsClass.isInstance(it.layoutParams) }) return
        val edges = listOf("startToStart", "startToEnd", "endToStart", "endToEnd").map(paramsClass::getField)
        val before = IntArray(12) { edges[it % 4].getInt(views[it / 4].layoutParams) }
        val after = restore ?: intArrayOf(
            0, -1, text.id, -1,
            -1, roaming.id, signal.id, -1,
            -1, text.id, -1, 0,
        )
        if (before.contentEquals(after)) return
        fun apply(values: IntArray) = views.forEachIndexed { i, view ->
            val params = view.layoutParams
            edges.forEachIndexed { j, field -> field.setInt(params, values[i * 4 + j]) }
            view.layoutParams = params // Resolve start/end constraints even on an already attached view.
        }
        try { apply(after) } catch (error: ReflectiveOperationException) { apply(before); throw error }
        if (restore == null) originalLayouts.putIfAbsent(root, before)
    }

    private fun installStacked() {
        val layout = "androidx.compose.foundation.layout."
        val policy = r.type(layout + "RowMeasurePolicy")
        val arrangement = r.type(layout + "Arrangement")
        val horizontal = r.type(layout + "Arrangement\$Horizontal")
        val vertical = r.type("androidx.compose.ui.Alignment\$Vertical")
        val alignment = r.type("androidx.compose.ui.Alignment").getField("Companion").get(null)
        val bottom = alignment.javaClass.getMethod("getBottom").invoke(alignment)
        // A zero-gap Start row has the same geometry but is distinct from the stock measure policy.
        // Only host objects enter the Compose tree and survive a module hot reload.
        val leftPolicy = HotReload.previous("networkPosition.policy")?.takeIf(policy::isInstance) ?: run {
            val start = arrangement.getMethod("spacedBy-0680j_4", Float::class.javaPrimitiveType)
                .invoke(arrangement.getField("INSTANCE").get(null), 0f)
            policy.getDeclaredConstructor(horizontal, vertical).newInstance(start, bottom)
        }
        val scope = r.type("androidx.compose.ui.layout.MeasureScope")
        val positions = policy.getDeclaredMethod("populateMainAxisPositions", Int::class.javaPrimitiveType, IntArray::class.java,
            IntArray::class.java, scope)
        r.hook("network-position:place-children", positions) { chain ->
            chain.proceed().also { if (chain.thisObject === leftPolicy)
                placeTypeOnLeft(chain.getArg(1) as IntArray, chain.getArg(2) as IntArray) }
        }
        val pending = ThreadLocal<Any?>()
        val model = r.type("com.android.systemui.statusbar.pipeline.ui.viewmodel.OplusStackedMobileIconViewModel")
        val label = model.getMethod("getNetworkTypeTextInfo")
        val rowPolicy = r.type(layout + "RowKt").getDeclaredMethod("rowMeasurePolicy", horizontal, vertical,
            r.type("androidx.compose.runtime.Composer"), Int::class.javaPrimitiveType)
        r.hook("network-position:outer-row", rowPolicy) { chain ->
            val original = chain.proceed()
            val vm = pending.get() ?: return@hook original
            pending.remove() // Nested rows lay out glyphs and signal bars normally.
            if (label.invoke(vm) != null) leftPolicy else original
        }
        val strategy = r.type("com.android.systemui.statusbar.pipeline.shared.ui.composable.BigTypeStackedMobileIconLayoutStrategy")
        val content = strategy.declaredMethods.single { it.name == "StackedMobileIcon" && it.parameterCount == 8 && it.parameterTypes[1] == model }
        r.hook("network-position:stacked", content) { chain ->
            val previous = pending.get()
            pending.set(chain.getArg(1))
            try { chain.proceed() } finally { if (previous == null) pending.remove() else pending.set(previous) }
        }
        HotReload.save("networkPosition.policy") { leftPolicy }
        listOf(content, rowPolicy, positions).forEach { r.module.deoptimize(it) }
        r.type(layout + "RowColumnMeasurePolicyKt").declaredMethods.filter { it.name == "measure" }.forEach { r.module.deoptimize(it) }
    }

    companion object {
        /** Keep the optional roaming item, measured widths, native gap and row extent. */
        fun placeTypeOnLeft(widths: IntArray, positions: IntArray) {
            if (widths.size !in 2..3 || positions.size != widths.size) return
            val type = widths.lastIndex
            val signal = type - 1
            if (positions[type] <= positions[signal] || widths[type] == 0 || widths[signal] == 0) return
            val left = positions[signal]
            positions[signal] = positions[type] + widths[type] - widths[signal]
            positions[type] = left
        }
    }
}
