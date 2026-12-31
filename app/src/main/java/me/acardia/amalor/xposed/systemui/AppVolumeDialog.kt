package me.acardia.amalor.xposed.systemui

import android.app.Dialog
import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.*
import me.acardia.amalor.xposed.HotReload
import kotlin.math.roundToInt

internal class AppVolumeDialog(private val runtime: NativeFeatures) {
    private var dialog: Dialog? = null
    val showing get() = dialog?.isShowing == true

    init { HotReload.onRetire { dialog?.dismiss() } }

    fun open(sidebar: Dialog, mixer: Any): Boolean = runCatching {
        val context = sidebar.context
        if (showing) return true
        val repo = AospVolumeGraph.field(mixer, "mMultiMediaRepository")
        val rows = repo.javaClass.getMethod("getMultiMediaRows")
        fun active() = (rows.invoke(repo) as List<*>).filterNotNull()
        val apps = active()
        if (apps.isEmpty()) return false
        val adjust = repo.javaClass.methods.single { it.name == "multiMediaProgressChange" }
        val audio = requireNotNull(context.getSystemService(AudioManager::class.java))
        val keyguard = requireNotNull(context.getSystemService(KeyguardManager::class.java))
        val stream = AudioManager.STREAM_MUSIC
        val res = context.resources
        val config = Configuration(res.configuration)
        val dark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        fun color(day: Int, night: Int) = context.getColor(if (dark) night else day)
        val primary = color(android.R.color.system_primary_light, android.R.color.system_primary_dark)
        val track = color(android.R.color.system_secondary_container_light, android.R.color.system_secondary_container_dark)
        val surface = color(android.R.color.system_surface_container_high_light, android.R.color.system_surface_container_high_dark)
        val foregroundColor = color(android.R.color.system_on_surface_light, android.R.color.system_on_surface_dark)
        fun dp(n: Int) = (n * res.displayMetrics.density).roundToInt()
        val popup = Dialog(context)
        popup.requestWindowFeature(Window.FEATURE_NO_TITLE)
        popup.setCanceledOnTouchOutside(true)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(18), dp(24), dp(8))
            background = GradientDrawable().apply { setColor(surface); cornerRadius = dp(28).toFloat() }
        }
        fun label(value: CharSequence, size: Float) = TextView(context).apply {
            setTextColor(foregroundColor)
            setText(value)
            textSize = size
            gravity = Gravity.CENTER_VERTICAL
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val zh = res.configuration.locales[0].language == "zh"
        val title = if (zh) "应用音量" else "App volume"
        popup.setTitle(title)
        card.addView(label(title, 22f).apply { isAccessibilityHeading = true }, -1, dp(40))
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        card.addView(ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(list)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        fun row(name: CharSequence, icon: android.graphics.drawable.Drawable?, limit: Int, level: Int,
                change: (Int) -> Unit): Slider {
            val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            header.addView(ImageView(context).apply { setImageDrawable(icon) }, dp(22), dp(22))
            header.addView(label(name, 15f).apply { setPaddingRelative(dp(10), 0, 0, 0) },
                LinearLayout.LayoutParams(0, -1, 1f))
            val number = label("", 13f)
            header.addView(number)
            list.addView(header, -1, dp(32))
            val slider = Slider(context, primary, track).apply {
                contentDescription = name
                max = limit
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                        number.text = "${(100f * value / limit).roundToInt()}%"
                        if (user) runCatching { change(value) }.onFailure {
                            runtime.error("Volume adjustment failed", it)
                            popup.dismiss()
                        }
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
                number.text = "0%"
                progress = level
            }
            list.addView(slider, -1, dp(48))
            return slider
        }
        val note = res.getIdentifier("ic_music_note", "drawable", "com.android.systemui")
        val media = row(if (zh) "媒体音量" else "Media volume", context.getDrawable(note)?.mutate()?.apply {
            setTint(primary)
        }, audio.getStreamMaxVolume(stream), audio.getStreamVolume(stream)) {
            audio.setStreamVolume(stream, it, 0)
        }
        media.min = audio.getStreamMinVolume(stream)
        for (app in apps) {
            val pkg = app.javaClass.getMethod("getMediaPackageName").invoke(app) as String
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            // The repository uses the OEM slider's maximum to normalize progress before saving it.
            val source = app.javaClass.getMethod("getSlider").invoke(app) as AbsSeekBar
            val limit = source.max.also { require(it > 0) }
            val gain = Settings.Global.getFloat(context.contentResolver, "${pkg}_volume", 1f)
            row(info.loadLabel(context.packageManager), info.loadIcon(context.packageManager),
                limit, (gain * limit).roundToInt()) {
                if (app in active()) adjust.invoke(repo, source, it, app)
            }
        }
        card.addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
            text = if (zh) "完成" else "Done"
            setTextColor(primary)
            setOnClickListener { popup.dismiss() }
        }, LinearLayout.LayoutParams(-2, dp(48)).apply { gravity = Gravity.END })
        popup.setContentView(card)
        requireNotNull(popup.window).apply {
            setType(requireNotNull(sidebar.window).attributes.type)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(.42f)
            setWindowAnimations(android.R.style.Animation_Dialog)
            setLayout(minOf(dp(384), dp(res.configuration.screenWidthDp - 32)),
                minOf(dp(114 + 80 * (apps.size + 1)), dp(res.configuration.screenHeightDp - 24)))
        }
        // Hardware keys still change the media stream. Close if a playback session disappears.
        val sync = object : Runnable {
            override fun run() {
                if (!popup.isShowing) return
                runCatching {
                    if (keyguard.isKeyguardLocked || config.orientation != res.configuration.orientation ||
                        config.uiMode != res.configuration.uiMode || active() != apps) popup.dismiss()
                    else {
                        if (!media.isPressed) media.progress = audio.getStreamVolume(stream)
                        card.postDelayed(this, 200)
                    }
                }.onFailure { popup.dismiss() }
            }
        }
        popup.setOnDismissListener {
            card.removeCallbacks(sync)
            if (dialog === popup) dialog = null
        }
        popup.show()
        dialog = popup
        card.postDelayed(sync, 200)
        true
    }.getOrElse {
        runtime.error("App volume dialog unavailable", it.cause ?: it)
        false
    }

    // Keep framework touch, keyboard, RTL and accessibility handling; draw a split Material track.
    private class Slider(context: Context, val primary: Int, val track: Int) : SeekBar(context) {
        private val dp = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        init {
            thumb = null
            background = null
            setPadding((3 * dp).roundToInt(), 0, (3 * dp).roundToInt(), 0)
        }

        override fun onDraw(canvas: Canvas) {
            val mid = height / 2f
            val x = paddingLeft + (width - paddingLeft - paddingRight) *
                ((progress - min).toFloat() / (max - min).coerceAtLeast(1))
            canvas.save()
            if (layoutDirection == View.LAYOUT_DIRECTION_RTL) canvas.scale(-1f, 1f, width / 2f, mid)
            fun segment(left: Float, right: Float, color: Int) {
                if (right <= left) return
                paint.color = color
                canvas.drawRoundRect(left, mid - 8 * dp, right, mid + 8 * dp, 8 * dp, 8 * dp, paint)
            }
            segment(0f, x - 6 * dp, primary)
            segment(x + 6 * dp, width.toFloat(), track)
            paint.color = primary
            if (x < width - 16 * dp) canvas.drawCircle(width - 8 * dp, mid, 2 * dp, paint)
            val half = when {
                isPressed -> dp
                isFocused -> 3 * dp
                else -> 2 * dp
            }
            canvas.drawRoundRect(x - half, mid - 22 * dp, x + half, mid + 22 * dp, half, half, paint)
            canvas.restore()
        }
    }
}
