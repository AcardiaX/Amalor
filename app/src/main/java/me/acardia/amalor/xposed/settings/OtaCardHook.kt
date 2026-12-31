package me.acardia.amalor.xposed.settings

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MotionScheme
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.materialkolor.hct.Hct
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import me.acardia.amalor.NetworkTypeOptions
import me.acardia.amalor.OtaCardOptions
import me.acardia.amalor.xposed.HookLog
import me.acardia.amalor.xposed.HotReload
import me.acardia.amalor.xposed.ModuleFonts
import java.lang.ref.WeakReference
import java.util.WeakHashMap

object OtaCardHook {
    @JvmStatic fun install(module: XposedModule, loader: ClassLoader) {
        val pref = loader.loadClass("com.oplus.settings.widget.preference.AboutDeviceOtaUpdatePreference")
        fun field(name: String) = pref.getDeclaredField(name).apply { isAccessible = true }
        val card = field("mTopVideoCard")
        val logo = field("mAboutDeviceLogo")
        val version = field("mModelBuildNumber")
        val status = field("mUpdateTxt")
        val update = field("mUpdateFind")
        val changed = pref.getDeclaredMethod("updateFindNewer", Int::class.javaPrimitiveType)
        val bind = pref.getMethod("onBindViewHolder", loader.loadClass("androidx.preference.PreferenceViewHolder"))
        val egg = pref.getDeclaredMethod("showEasterEggVideo", Boolean::class.javaPrimitiveType)
        val prefs = module.getRemotePreferences(NetworkTypeOptions.GROUP)
        val artwork = WeakHashMap<Any, WeakReference<Artwork>>()
        HotReload.onRetire { artwork.values.toList().forEach { it.get()?.remove() } }
        module.hook(changed).setId("amalor-ota-card-update")
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                chain.proceed().also { artwork[chain.thisObject]?.get()?.syncUpdate() }
            }
        module.deoptimize(changed)
        module.hook(egg).setId("amalor-ota-card-egg")
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                chain.proceed().also {
                    artwork[chain.thisObject]?.get()?.visibility = if (chain.getArg(0) == true) View.INVISIBLE else View.VISIBLE
                }
            }
        module.deoptimize(egg)
        module.hook(bind).setId("amalor-ota-card-appearance")
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
                chain.proceed().also {
                    val owner = chain.thisObject ?: return@also
                    val host = card.get(owner) as? ViewGroup ?: return@also
                    val old = artwork[owner]?.get()
                    val enabled = prefs.getBoolean(OtaCardOptions.ENABLED, false)
                    if (enabled && old?.parent === host) return@also
                    old?.remove()
                    artwork.remove(owner)
                    if (!enabled) return@also
                    runCatching {
                        val art = Artwork(host.context, (logo.get(owner) as ImageView).parent as View,
                            version.get(owner) as TextView, status.get(owner) as TextView,
                            update.get(owner) as Button, ModuleFonts.googleRounded(module))
                        artwork[owner] = WeakReference(art)
                        // Leave both TextureViews attached: ColorOS needs a live Surface for long press.
                        host.addView(art, -1, -1)
                        art.bind()
                    }.onFailure {
                        artwork.remove(owner)?.get()?.remove()
                        HookLog.write(module, Log.ERROR, "Amalor", "OTA artwork unavailable", it)
                    }
                }
            }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    private class Artwork(context: Context, val branding: View, val version: TextView, val status: TextView,
                          val originalButton: Button, val font: Typeface) : FrameLayout(context) {
        private val oldBranding = branding.visibility
        private var oldStatus = status.visibility
        private var oldButton = originalButton.visibility
        private val dark = resources.configuration.isNightModeActive
        // Keep the greeting in the system hue. Give the illustration its own tonal range so
        // adjacent shapes stay distinct even on low-chroma wallpaper palettes.
        private val seed = Hct.fromInt(context.getColor(if (dark) android.R.color.system_primary_dark
            else android.R.color.system_primary_light))
        private fun tone(rotation: Int, chroma: Int, light: Int, night: Int) =
            Hct.from(((if (seed.chroma < 5) 320.0 else seed.hue) + rotation + 360) % 360,
                chroma.toDouble(), (if (dark) night else light).toDouble()).toInt()
        private val surface = tone(-12, 15, 95, 16)
        private val primary = tone(0, 55, 34, 85)
        private val onPrimary = tone(0, 38, 100, 20)
        private val ink = tone(0, 16, 27, 81)
        private val cookieFill = tone(-20, 61, 53, 68)
        private val cookieCenter = tone(-20, 22, 94, 26)
        private val secondary = tone(-135, 44, 74, 62)
        private val tertiary = tone(110, 62, 76, 82)
        private val accent = tone(52, 61, 66, 73)
        private val onAccent = tone(48, 60, 33, 32)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private fun shape(polygon: RoundedPolygon) = polygon.normalized().toPath()
        private val flower = shape(MaterialShapes.Flower)
        private val star = shape(MaterialShapes.SoftBurst)
        private val clover = shape(MaterialShapes.Clover4Leaf)
        private val cookie = shape(MaterialShapes.Cookie9Sided)
        private val spring = TargetBasedAnimation(MotionScheme.expressive().slowSpatialSpec<Float>(),
            Float.VectorConverter, 0f, 1f)
        private val reveal = FloatArray(4) { 1f }
        private var firstFrame = -1L
        private var settled = false

        private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
        private fun sp(value: Int) = (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
            value.toFloat(), resources.displayMetrics) + .5f).toInt()

        private fun deviceLine(): String {
            val model = runCatching {
                val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
                listOf("ro.vendor.oplus.market.name", "ro.product.marketname").firstNotNullOfOrNull {
                    (get.invoke(null, it) as String).trim().takeIf { name -> name.isNotEmpty() && name != "unknown" }
                }
            }.getOrNull() ?: Build.MODEL
            val release = Regex("""\d+\.\d+\.\d+(?:\.\d+)?""").find(Build.DISPLAY)?.value
                ?: version.text.toString().trim().removePrefix("ColorOS").trim()
            return "$model | ColorOS $release"
        }

        private val updateButton = Button(context).apply {
            isAllCaps = false
            typeface = font
            textSize = 14f
            letterSpacing = .1f / 14f
            setTextColor(onPrimary)
            setPadding(dp(20), 0, dp(20), 0)
            background = RippleDrawable(ColorStateList.valueOf((onPrimary and 0xffffff) or 0x1a000000),
                GradientDrawable().apply { setColor(primary); cornerRadius = dp(24).toFloat() }, null)
            stateListAnimator = null
            setOnClickListener { originalButton.performClick() }
            visibility = GONE
        }

        fun bind() {
            setWillNotDraw(false)
            isForceDarkAllowed = false
            val block = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(16), 0, dp(16), 0)
            }
            fun line(value: String, color: Int, min: Int, max: Int) = TextView(context).apply {
                text = value
                typeface = font
                textSize = max.toFloat()
                setTextColor(color)
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                setAutoSizeTextTypeUniformWithConfiguration(min, max, 1, TypedValue.COMPLEX_UNIT_SP)
            }
            // Auto-size needs a bounded line box before the first layout (displaySmall / bodyMedium).
            block.addView(line("Happy New Year", primary, 22, 36).apply { isAccessibilityHeading = true }, -1, sp(44))
            block.addView(line(deviceLine(), ink, 11, 14).apply { letterSpacing = .2f / 14f },
                LinearLayout.LayoutParams(-1, sp(20)).apply { topMargin = dp(8) })
            addView(block, LayoutParams(-1, -2, Gravity.CENTER))
            addView(updateButton, LayoutParams(-2, dp(48), Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM)
                .apply { bottomMargin = dp(32) })
            branding.visibility = INVISIBLE
            syncUpdate()
        }

        fun syncUpdate() {
            // ColorOS owns the update count and click listener, including asynchronous refreshes.
            oldButton = originalButton.visibility
            oldStatus = status.visibility
            originalButton.visibility = GONE
            status.visibility = GONE
            if (oldButton != VISIBLE) {
                updateButton.visibility = GONE
                return
            }
            updateButton.text = originalButton.text
            if (updateButton.visibility != VISIBLE) {
                updateButton.visibility = VISIBLE
                updateButton.alpha = 0f
                updateButton.translationY = dp(8).toFloat()
                updateButton.animate().alpha(1f).translationY(0f).setDuration(200).start()
            }
        }

        fun remove() {
            (parent as? ViewGroup)?.removeView(this)
            branding.visibility = oldBranding
            originalButton.visibility = oldButton
            status.visibility = oldStatus
        }

        private fun sampleMotion() {
            val now = android.os.SystemClock.uptimeMillis()
            if (firstFrame < 0L) firstFrame = now
            val scale = ValueAnimator.getDurationScale()
            val elapsed = if (scale > 0f) ((now - firstFrame) / scale).toLong() else Long.MAX_VALUE
            settled = elapsed >= 550 + spring.durationNanos / 1_000_000L
            for (i in reveal.indices) {
                reveal[i] = if (settled) 1f else
                    spring.getValueFromNanos((elapsed - 280 - i * 90L).coerceAtLeast(0) * 1_000_000L)
            }
            if (!settled) postInvalidateOnAnimation()
        }

        override fun onDraw(canvas: Canvas) {
            // RecyclerView can attach and detach a prefetched holder before its first frame.
            if (!settled) sampleMotion()
            val size = minOf(width, height).toFloat()
            // The host already clips all media to its device-specific rounded outline.
            canvas.drawColor(surface)
            fun stamp(path: Path, x: Float, y: Float, diameter: Float, angle: Float, color: Int, step: Int) {
                val progress = reveal[step]
                val scale = diameter * size * (.32f + .68f * progress)
                canvas.save()
                canvas.translate(x * width, y * height)
                canvas.rotate(angle + (1f - progress) * if (x < .5f) -72f else 72f)
                canvas.scale(scale, scale)
                canvas.translate(-.5f, -.5f)
                paint.color = color
                canvas.drawPath(path, paint)
                canvas.restore()
            }
            stamp(cookie, .115f, .085f, .43f, -14f, cookieFill, 0)
            stamp(clover, .115f, .085f, .135f, 12f, cookieCenter, 1)
            stamp(star, .85f, .145f, .19f, 10f, tertiary, 1)
            stamp(clover, .055f, .82f, .31f, 15f, secondary, 2)
            stamp(flower, .97f, .91f, .52f, 18f, accent, 2)
            stamp(star, .97f, .91f, .25f, -12f, onAccent, 3)
        }
    }
}
