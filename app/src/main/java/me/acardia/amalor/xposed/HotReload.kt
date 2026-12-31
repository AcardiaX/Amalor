package me.acardia.amalor.xposed

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Callable
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Consumer

/** Per module classloader. Only host/framework values from save() cross generations. */
internal object HotReload {
    private val cleanups = mutableListOf<Runnable>()
    private val idle = mutableListOf<() -> Boolean>()
    private val writers = mutableMapOf<String, () -> Any?>()
    private var saved: Map<*, *> = emptyMap<Any, Any>()
    @Volatile var retired = false
        private set
    var restoring = false
        private set
    private var installError: Throwable? = null

    @JvmStatic fun installFailed(error: Throwable) { if (restoring && installError == null) installError = error }

    @JvmStatic @Synchronized fun onRetire(action: Runnable) { cleanups.add(action) }
    @JvmStatic @Synchronized fun listen(prefs: SharedPreferences, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onRetire { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    @Synchronized fun whenIdle(check: () -> Boolean) { idle.add(check) }
    @Synchronized fun save(key: String, capture: () -> Any?) { writers[key] = capture }
    fun previous(key: String): Any? = saved[key]

    /** For host objects, reflected methods and platform weak references, never module bindings. */
    fun <K, V> hostMap(key: String, map: MutableMap<K, V>) {
        @Suppress("UNCHECKED_CAST")
        (previous(key) as? Map<K, V>)?.let { map.putAll(it) }
        save(key) { synchronized(map) { HashMap(map) } }
    }

    @JvmStatic @Synchronized fun prepare(accept: Consumer<HashMap<String, Any?>>): Boolean {
        if (retired || idle.any { !it() }) return false
        val state = HashMap<String, Any?>()
        writers.forEach { (key, capture) -> state[key] = capture() }
        accept.accept(state) // Let the framework validate the handoff before releasing anything.
        retired = true
        var failure: RuntimeException? = null
        cleanups.asReversed().forEach { cleanup ->
            runCatching(cleanup::run).onFailure {
                if (failure == null) failure = IllegalStateException("Could not release module callbacks; restart this scope", it)
                else failure?.addSuppressed(it)
            }
        }
        cleanups.clear()
        writers.clear()
        idle.clear()
        failure?.let { throw it }
        return true
    }

    @JvmStatic fun restore(state: Map<*, *>, install: Runnable) {
        restoring = true
        saved = state
        try {
            install.run()
            installError?.let { throw IllegalStateException("Module hooks could not be restored", it) }
        } finally { saved = emptyMap<Any, Any>(); restoring = false; installError = null }
    }

    // The framework can dispatch on a worker; View listeners and Choreographer belong to main.
    @JvmStatic fun <T> onMain(action: Callable<T>): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return action.call()
        val started = AtomicBoolean()
        val task = FutureTask { check(started.compareAndSet(false, true)); action.call() }
        val handler = Handler(Looper.getMainLooper())
        check(handler.post(task))
        return try { task.get(4, TimeUnit.SECONDS) } catch (e: TimeoutException) {
            if (started.compareAndSet(false, true)) { handler.removeCallbacks(task); throw e }
            task.get() // Never report a rejection while teardown is already running.
        }
    }
}
