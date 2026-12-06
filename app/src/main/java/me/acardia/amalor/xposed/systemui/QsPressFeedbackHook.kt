package me.acardia.amalor.xposed.systemui

import android.view.MotionEvent
import android.view.View
import me.acardia.amalor.NativeFeatureOptions

/** Suppress ordinary QS press scaling at its owners, before any transform is written. */
internal class QsPressFeedbackHook(private val r: NativeFeatures, private val isTile: (View) -> Boolean) {
    fun install() {
        val slot = r.type("com.oplus.systemui.plugins.qs.customize.view.deformation.DeformationFrameLayout")
        val editing = r.field(slot, "isEditMode")
        val handler = slot.getDeclaredMethod("getRealPressFeedbackHandler")
        r.hook("qs-press:normal-slot-no-scale", handler) { chain ->
            if (r.enabled(NativeFeatureOptions.QS_TILE_NATIVE_APPEARANCE) && !editing.getBoolean(chain.thisObject)) null
            else chain.proceed()
        }
        r.module.deoptimize(handler)
        r.module.deoptimize(slot.getDeclaredMethod("dispatchTouchEvent", MotionEvent::class.java))

        // Legacy/highlight/detail tiles bind the same COUI helper without a deformation slot.
        val helper = r.type("com.coui.appcompat.pressfeedback.COUIPressFeedbackHelper")
        val target = r.field(helper, "mTarget")
        val resize = r.type("com.oplus.systemui.plugins.qs.customize.view.tile.OplusQSResizeableTileView")
        val resizeEditing = resize.getDeclaredMethod("isEditMode")
        fun normalTile(view: View): Boolean {
            if (!isTile(view)) return false
            var node: View? = view
            while (node != null) {
                if (slot.isInstance(node) && editing.getBoolean(node) ||
                    resize.isInstance(node) && resizeEditing.invoke(node) == true) return false
                node = node.parent as? View
            }
            return true
        }
        val animate = helper.getDeclaredMethod("executeFeedbackAnimator", Boolean::class.javaPrimitiveType)
        r.hook("qs-press:legacy-no-scale", animate) { chain ->
            val view = target.get(chain.thisObject) as? View
            if (r.enabled(NativeFeatureOptions.QS_TILE_NATIVE_APPEARANCE) && view != null && normalTile(view)) null
            else chain.proceed()
        }
        r.module.deoptimize(animate)
        val feedback = r.type("com.oplus.systemui.qs.base.tile.PressFeedbackHelper\$QsTilePressFeedback")
        r.module.deoptimize(feedback.getDeclaredMethod("onTouch", View::class.java, MotionEvent::class.java))
        r.module.deoptimize(feedback.getDeclaredMethod("reset"))
    }
}
