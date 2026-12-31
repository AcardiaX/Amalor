package me.acardia.amalor.xposed.framework

import android.content.ComponentName
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.PowerManager
import android.os.UserHandle
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.telecom.TelecomManager
import android.util.Log
import android.view.KeyEvent
import android.view.ViewConfiguration
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import me.acardia.amalor.NativeFeatureOptions
import me.acardia.amalor.NetworkTypeOptions
import me.acardia.amalor.xposed.CachedBooleanPreferences
import me.acardia.amalor.xposed.HookLog
import me.acardia.amalor.xposed.HotReload
import java.util.function.BooleanSupplier

/** Screen-off skip gesture inspired by Hepolise/VolumeKeyTrackControlModule (GPL-3.0). */
class ScreenOffVolumeTrackHook(private val module: XposedModule, loader: ClassLoader) {
    private val policy = loader.loadClass("com.android.server.policy.PhoneWindowManager")
    private val intercept = policy.getDeclaredMethod("interceptKeyBeforeQueueing", KeyEvent::class.java, Int::class.javaPrimitiveType)
    private val contextField = policy.getDeclaredField("mContext").apply { isAccessible = true }
    private val handlerField = policy.getDeclaredField("mHandler").apply { isAccessible = true }
    private val booted = policy.getDeclaredField("mSystemBooted").apply { isAccessible = true }
    private val legacy = loader.loadClass("android.media.session.MediaSessionLegacyHelper")
    private val getHelper = legacy.getMethod("getHelper", Context::class.java)
    private val sendVolume = legacy.getMethod("sendVolumeKeyEvent", KeyEvent::class.java, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
    private val sessionsForUser = MediaSessionManager::class.java.getMethod("getActiveSessionsForUser", ComponentName::class.java, UserHandle::class.java)
    private val currentUser = UserHandle::class.java.getField("CURRENT").get(null) as UserHandle
    private val flags = CachedBooleanPreferences(module.getRemotePreferences(NetworkTypeOptions.GROUP))
    private val gesture = VolumeTrackGesture<Press>()
    private val route = ThreadLocal<Route?>()
    private var inFlight = 0
    private var reported = false

    private class Route(val event: KeyEvent) {
        var stream: Int? = null
    }

    private class Press(val context: Context, val handler: Handler, val helper: Any, val down: KeyEvent,
        val player: MediaController, val wakeLock: PowerManager.WakeLock) {
        lateinit var timer: Runnable
        var stream = AudioManager.USE_DEFAULT_STREAM_TYPE
        fun stopTimer() {
            handler.removeCallbacks(timer)
            synchronized(wakeLock) { if (wakeLock.isHeld) wakeLock.release() }
        }
    }

    fun install() {
        check(intercept.returnType == Int::class.javaPrimitiveType && sendVolume.returnType == Void.TYPE)
        module.hook(sendVolume).setId("amalor-volume-tracks:defer-volume").setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
            val current = route.get()
            if (current == null || current.event !== chain.getArg(0) || chain.getArg(2) != true) chain.proceed()
            else { current.stream = chain.getArg(1) as Int; null }
        }
        module.hook(intercept).setId("amalor-volume-tracks:policy").setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept { chain ->
            val event = chain.getArg(0) as KeyEvent
            val code = event.keyCode
            if ((code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN && code != KeyEvent.KEYCODE_POWER) ||
                event.flags and KeyEvent.FLAG_FROM_SYSTEM == 0 || (chain.getArg(1) as Int) and FLAG_INJECTED != 0 ||
                (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP)) return@intercept chain.proceed()
            val entered = synchronized(this) {
                if (HotReload.retired || (gesture.idle && !enabled())) false else { inFlight++; true }
            }
            if (!entered) return@intercept chain.proceed()
            try { onKey(chain, event) } finally { synchronized(this) { inFlight-- } }
        }
        module.deoptimize(intercept) // sendVolumeKeyEvent can be inlined in the policy.
    }

    /** Do not retire between an owned DOWN and UP, or while an input callback is deciding ownership. */
    @Synchronized fun prepareReload(save: BooleanSupplier): Boolean =
        inFlight == 0 && gesture.pending == null && save.asBoolean

    private fun onKey(chain: XposedInterface.Chain, event: KeyEvent): Any? {
        val key = VolumeTrackGesture.Key(event.deviceId, event.keyCode, event.downTime)
        val down = event.action == KeyEvent.ACTION_DOWN
        val first = down && !event.isCanceled && event.repeatCount == 0
        val canBegin: Boolean
        val hold = synchronized(this) {
            gesture.observe(key, down && !event.isCanceled, first)?.target?.stopTimer()
            canBegin = first && gesture.canBegin(key)
            gesture.pending?.takeIf { it.key == key }
        }
        if (event.keyCode == KeyEvent.KEYCODE_POWER || (hold == null && !canBegin)) return chain.proceed()
        val press = hold?.target ?: runCatching { candidate(chain.thisObject, event) }.onFailure(::report).getOrNull()
            ?: return chain.proceed()

        // Let policy see the real key edges for ringing, wake and system shortcuts. Defer only
        // its music-volume dispatch, or its pass-to-user bit when keyguard receives input in doze.
        val request = Route(event)
        val previous = route.get()
        route.set(request)
        val result = try { chain.proceed() as Int } finally { if (previous == null) route.remove() else route.set(previous) }
        val routed = request.stream != null || result and PASS_TO_USER != 0
        if (hold == null) {
            if (!routed) return result
            press.stream = request.stream ?: AudioManager.USE_DEFAULT_STREAM_TYPE
            if (!runCatching { start(key, press) }.onFailure(::report).getOrDefault(false)) {
                if (request.stream != null) sendVolume.invoke(press.helper, event, press.stream, true)
                return result
            }
        } else if (!down || event.isCanceled || !routed) {
            val action = synchronized(this) { gesture.end(hold, event.eventTime, event.isCanceled || !routed) }
            try {
                when (action) {
                    VolumeTrackGesture.Action.Volume -> {
                        runCatching {
                            try { sendVolume.invoke(press.helper, press.down, press.stream, true) }
                            finally { sendVolume.invoke(press.helper, event, press.stream, true) }
                        }.onFailure(::report)
                    }
                    VolumeTrackGesture.Action.Skip -> skip(press)
                    VolumeTrackGesture.Action.None -> Unit
                }
            } finally { press.stopTimer() }
        }
        return result and PASS_TO_USER.inv()
    }

    private fun candidate(owner: Any?, event: KeyEvent): Press? {
        if (!enabled() || !booted.getBoolean(owner) || event.device?.isExternal != false) return null
        val context = contextField.get(owner) as? Context ?: return null
        val handler = handlerField.get(owner) as? Handler ?: return null
        val controller = playing(context, event.keyCode) ?: return null
        val power = context.getSystemService(PowerManager::class.java) ?: return null
        return Press(context, handler, getHelper.invoke(null, context) ?: return null, KeyEvent(event), controller,
            power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Amalor:VolumeTrack"))
    }

    @Synchronized private fun start(key: VolumeTrackGesture.Key, press: Press): Boolean {
        val timeout = ViewConfiguration.getLongPressTimeout().toLong()
        val hold = gesture.begin(key, key.downTime + timeout, press) ?: return false
        press.timer = Runnable {
            synchronized(this) {
                if (gesture.timeout(hold) != VolumeTrackGesture.Action.Skip) return@Runnable
                inFlight++
            }
            try {
                try { skip(press) } finally { press.stopTimer() }
            } catch (error: Exception) {
                report(error)
            } finally {
                synchronized(this) { inFlight-- }
            }
        }
        try {
            press.wakeLock.setReferenceCounted(false)
            press.wakeLock.acquire(timeout + 1000L) // Cover CPU sleep only until the deadline.
            if (press.handler.postAtTime(press.timer, hold.deadline)) return true
        } catch (error: RuntimeException) { report(error) }
        gesture.end(hold, key.downTime, canceled = true)
        press.stopTimer()
        return false
    }

    private fun enabled() = flags.get(NativeFeatureOptions.SCREEN_OFF_VOLUME_TRACKS)

    private fun playing(context: Context, code: Int): MediaController? {
        val power = context.getSystemService(PowerManager::class.java) ?: return null
        if (power.isInteractive) {
            val displays = context.getSystemService(DisplayManager::class.java)?.displays ?: return null
            if (!VolumeTrackGesture.screenOff(true, displays.size, displays.singleOrNull()?.state)) return null
        }
        if (!VolumeTrackGesture.mediaMode(context.getSystemService(AudioManager::class.java)?.mode,
                context.getSystemService(TelecomManager::class.java)?.isInCall == true)) return null
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
        @Suppress("UNCHECKED_CAST") val sessions = sessionsForUser.invoke(manager, null, currentUser) as List<MediaController>
        val required = VolumeTrackGesture.skipAction(code)
        for (session in sessions) {
            val state = session.playbackState ?: continue
            if (state.state == PlaybackState.STATE_PLAYING) return session.takeIf { state.actions and required != 0L }
        }
        return null
    }

    private fun skip(press: Press) {
        runCatching {
            val code = press.down.keyCode
            if (!enabled() || playing(press.context, code)?.sessionToken != press.player.sessionToken) return
            if (VolumeTrackGesture.skipAction(code) == PlaybackState.ACTION_SKIP_TO_NEXT) press.player.transportControls.skipToNext()
            else press.player.transportControls.skipToPrevious()
            press.context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK),
            )
            HookLog.write(module, Log.DEBUG, "Amalor", "Requested screen-off track change: ${KeyEvent.keyCodeToString(code)}")
        }.onFailure(::report)
    }

    @Synchronized private fun report(error: Throwable) {
        if (!reported) {
            reported = true
            runCatching { HookLog.write(module, Log.WARN, "Amalor", "Screen-off volume key control unavailable", error) }
        }
    }

    private companion object {
        const val PASS_TO_USER = 1 // WindowManagerPolicy.ACTION_PASS_TO_USER
        const val FLAG_INJECTED = 0x01000000 // WindowManagerPolicyConstants.FLAG_INJECTED
    }
}
