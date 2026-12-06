package me.acardia.amalor.xposed.framework

import android.media.AudioManager
import android.media.session.PlaybackState
import android.view.Display
import android.view.KeyEvent

/** InputReader and the policy Handler can race on UP and the long-press deadline. */
internal class VolumeTrackGesture<T> {
    data class Key(val device: Int, val code: Int, val downTime: Long)
    class Hold<T>(val key: Key, val deadline: Long, val target: T) {
        internal var longPress = false
    }
    enum class Action { None, Volume, Skip }

    private val buttons = mutableMapOf<Pair<Int, Int>, Long>()
    var pending: Hold<T>? = null
        private set
    val idle get() = pending == null && buttons.isEmpty()

    /** Return a displaced hold so its timer can be removed. Repeats and stale UPs do not open a new gesture. */
    fun observe(key: Key, down: Boolean, first: Boolean): Hold<T>? {
        val button = key.device to key.code
        if (!down) buttons.remove(button, key.downTime)
        if (!first) return null
        buttons[button] = key.downTime
        return pending?.takeIf { it.key != key }?.also { pending = null }
    }

    fun canBegin(key: Key) = pending == null && buttons.size == 1 && buttons[key.device to key.code] == key.downTime

    fun begin(key: Key, deadline: Long, target: T): Hold<T>? {
        // Policy may have handed a chord or cancellation back to the system while resolving the player.
        if (!canBegin(key)) return null
        return Hold(key, deadline, target).also { pending = it }
    }

    fun timeout(hold: Hold<T>): Action {
        if (pending !== hold || hold.longPress || buttons[hold.key.device to hold.key.code] != hold.key.downTime) return Action.None
        hold.longPress = true
        return Action.Skip
    }

    fun end(hold: Hold<T>, eventTime: Long, canceled: Boolean): Action {
        if (pending !== hold) return Action.None
        pending = null
        return when {
            canceled || hold.longPress -> Action.None
            eventTime >= hold.deadline -> Action.Skip // UP arrived before a delayed Handler callback.
            else -> Action.Volume
        }
    }

    companion object {
        fun screenOff(interactive: Boolean, displays: Int, state: Int?) = !interactive ||
            (displays == 1 && (state == Display.STATE_OFF || state == Display.STATE_DOZE || state == Display.STATE_DOZE_SUSPEND))

        fun mediaMode(mode: Int?, inCall: Boolean) = mode == AudioManager.MODE_NORMAL && !inCall

        fun skipAction(keyCode: Int): Long = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> PlaybackState.ACTION_SKIP_TO_NEXT
            KeyEvent.KEYCODE_VOLUME_UP -> PlaybackState.ACTION_SKIP_TO_PREVIOUS
            else -> 0L
        }
    }
}
