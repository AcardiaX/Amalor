package me.acardia.amalor.xposed.systemui

import android.app.Dialog
import android.app.KeyguardManager
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import me.acardia.amalor.NativeFeatureOptions
import me.acardia.amalor.xposed.HotReload
import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Proxy
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** Ported from ONextBox AospVolumeHooker and callback bridge (GPL-3.0). */
internal class AospVolumeHook(private val runtime: NativeFeatures) {
    private val bypass = ThreadLocal.withInitial { false }
    private val loader = runtime.loader
    private val resourcesByName = mutableMapOf<String, Int>()
    private val motion = AospVolumeMotionHook(runtime)
    private val sessions = IdentityHashMap<Any, Session>()
    private var showPanel: java.lang.reflect.Method? = null
    private val appDialog = AppVolumeDialog(runtime)
    private val appVolumeTag = "amalor:app-volume"

    fun install() {
        val type = runtime.type("com.oplus.systemui.dagger.DaggerOplusReferenceGlobalRootComponent\$OplusReferenceSysUIComponentImpl")
        val method = type.getDeclaredMethod("volumeDialog").apply { isAccessible = true }
        val plugin = runtime.type("com.android.systemui.volume.dialog.VolumeDialogPlugin")
        val init = plugin.getDeclaredMethod("init", Int::class.javaPrimitiveType, runtime.type("com.android.systemui.plugins.VolumeDialog\$Callback"))
        val destroy = plugin.getDeclaredMethod("destroy")
        val destroyNative = runtime.module.getInvoker(destroy).setType(XposedInterface.Invoker.Type.ORIGIN)
        fun bind(native: Any, host: Any): Session = Session(native, host, { destroyNative.invoke(native) }) {
            bypass.set(true)
            try { requireNotNull(method.invoke(host)) } finally { bypass.remove() }
        }.also { session ->
            if (runtime.enabled(NativeFeatureOptions.VOLUME_PANEL)) session.installIsolatedScope()
            synchronized(sessions) { sessions[native] = session }
        }
        // Keep a host-owned plugin in Dagger. Only the current generation owns its callbacks.
        runtime.hook("volume:plugin-init", init) { chain ->
            val session = synchronized(sessions) { sessions[chain.thisObject] } ?: return@hook chain.proceed()
            session.start(chain.args.toTypedArray()) { chain.proceed() }
            null
        }
        runtime.hook("volume:plugin-destroy", destroy) { chain ->
            val session = synchronized(sessions) { sessions.remove(chain.thisObject) } ?: return@hook chain.proceed()
            session.close()
            null
        }
        HotReload.save("volume.sessions") { synchronized(sessions) { sessions.values.map { it.snapshot() }.toTypedArray() } }
        HotReload.onRetire { synchronized(sessions) { sessions.values.toList().also { sessions.clear() } }.forEach { it.close() } }
        installCallbacks()
        runCatching { installAppVolume() }
            .onFailure { runtime.error("App volume bridge unavailable", it) }
        runCatching { installMorePanel() }
            .onFailure { runtime.error("Native volume details binding unavailable", it.cause ?: it) }
        runCatching { installVolumeSurface() }
            .onFailure { runtime.error("Native volume surface binding unavailable", it) }
        runCatching { motion.install() }
            .onFailure { runtime.error("Native volume expressive motion unavailable", it) }
        runtime.hook("volume:factory", method) { chain ->
            if (bypass.get() == true || !runtime.enabled(NativeFeatureOptions.VOLUME_PANEL)) chain.proceed()
            else {
                val host = requireNotNull(chain.thisObject)
                val replacement = runCatching {
                    AospVolumeGraph.create(host).also { bind(it, host) }
                }.getOrElse { runtime.info("Native volume unavailable; retaining stock: $it"); null }
                replacement ?: chain.proceed()
            }
        }
        (HotReload.previous("volume.sessions") as? Array<*>)?.filterIsInstance<Array<*>>()?.forEach { record ->
            val (native, host, args) = record
            if (native != null && host != null) {
                bind(native, host).mixer = record.getOrNull(3)
                if (args is Array<*>) init.invoke(native, *args)
            }
        }
    }

    private fun resource(resources: Resources, type: String, name: String): Int =
        resourcesByName.getOrPut("$type/$name") {
            // SystemUI builds with the same version number can have different resource indices.
            resources.getIdentifier(name, type, "com.android.systemui").also {
                check(it != 0) { "Missing SystemUI $type/$name" }
            }
        }

    private fun installVolumeSurface() {
        val binder = runtime.type("com.android.systemui.volume.dialog.ui.binder.VolumeDialogViewBinder")
        val bind = binder.getDeclaredMethod("bind", runtime.type("kotlinx.coroutines.CoroutineScope"),
            Dialog::class.java, Boolean::class.javaPrimitiveType)
        runtime.hook("volume:sidebar-surface", bind) { chain ->
            if (runtime.enabled(NativeFeatureOptions.VOLUME_PANEL) && showPanel != null) runCatching {
                addAppVolumeButton(chain.getArg(1) as Dialog)
            }.onFailure { runtime.error("App volume button unavailable", it) }
            // Main.immediate may start the visibility spring inside bind(), so register first.
            // The boolean is isVolumeDialogVertical. The horizontal dialog has different constraints.
            if (runtime.enabled(NativeFeatureOptions.VOLUME_PANEL) && chain.getArg(2) == true) runCatching {
                val dialog = chain.getArg(1) as Dialog
                val resources = dialog.context.resources
                val root = requireNotNull(dialog.findViewById<View>(resource(resources, "id", "volume_dialog")))
                val background = requireNotNull(dialog.findViewById<View>(resource(resources, "id", "volume_dialog_background")))
                motion.bind(root, background)
            }.onFailure { runtime.error("Native volume surface binding failed", it) }
            chain.proceed()
        }
        runtime.module.deoptimize(bind)
        val caller = runtime.type("com.android.systemui.volume.dialog.VolumeDialog\$onCreate\$1\$invokeSuspend\$\$inlined\$coroutineScopeTraced\$1")
        runtime.module.deoptimize(caller.getDeclaredMethod("invokeSuspend", Any::class.java))
    }

    // Game Assistant calls this API on a binder thread. Only create the OEM mixer on demand.
    private fun installAppVolume() {
        val api = try { runtime.type("com.oplus.systemui.volume.manager.VolumeSupplyExportApi") }
            catch (_: ClassNotFoundException) { return }
        val show = try { api.getDeclaredMethod("showVolumePanel", Int::class.javaPrimitiveType) }
            catch (_: NoSuchMethodException) { return }
        val impl = runtime.type("com.oplus.systemui.volume.OplusVolumeDialogImpl")
        val display = impl.declaredMethods.single {
            it.name == "showH" && it.parameterCount == 3 && it.parameterTypes[0] == Int::class.javaPrimitiveType &&
                it.parameterTypes[1] == Boolean::class.javaPrimitiveType && Runnable::class.java.isAssignableFrom(it.parameterTypes[2])
        }
        // Old OEM repositories can still receive keys after destroy(). Gate by the active
        // AOSP session, not the identity of the most recently created mixer.
        runtime.hook("volume:mixer-display", display) { chain ->
            if (chain.getArg(2) == null && synchronized(sessions) { sessions.values.any { it.nativeActive() } })
                null else chain.proceed()
        }
        runtime.module.deoptimize(display)
        val callbacks = runtime.type("com.oplus.systemui.volume.repository.OplusVolumeRepository\$mControllerCallbackH\$1")
        callbacks.declaredMethods.filter { it.name == "onShowRequested" || it.name == "onVolumeKeyStateChange" }
            .forEach { runtime.module.deoptimize(it) }
        // Keep delivering state updates, but do not open a sidebar on top of the expanded mixer.
        val showing = impl.getDeclaredMethod("isShowing").apply { isAccessible = true }
        val mixerView = runtime.field(impl, "mOplusVolumeDialogView")
        val dismissing = mixerView.type.getDeclaredMethod("isDismissing").apply { isAccessible = true }
        val producer = runtime.type("com.android.systemui.volume.dialog.domain.interactor.VolumeDialogCallbacksInteractor\$VolumeDialogEventModelProducer")
        val request = producer.getDeclaredMethod("onShowRequested", Int::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType, Int::class.javaPrimitiveType)
        runtime.hook("volume:mixer-expanded", request) { chain ->
            if (appDialog.showing) return@hook null
            val mixer = synchronized(sessions) { sessions.values.singleOrNull()?.mixer }
            if (mixer != null && showing.invoke(mixer) == true && dismissing.invoke(mixerView.get(mixer)) != true)
                null else chain.proceed()
        }
        runtime.module.deoptimize(request)
        runtime.hook("volume:external-panel", show) { chain ->
            if (chain.getArg(0) in listOf(0, 1) && runtime.enabled(NativeFeatureOptions.VOLUME_PANEL)) {
                runCatching {
                    HotReload.onMain {
                        synchronized(sessions) { sessions.values.singleOrNull() }?.prepareMixer()
                    }
                }.onFailure { runtime.error("App volume initialization failed", it.cause ?: it) }
            }
            chain.proceed()
        }
        runtime.module.deoptimize(show)
        // The window accepts touches only on views registered by the AOSP binders.
        val model = runtime.type("com.android.systemui.volume.dialog.ui.viewmodel.VolumeDialogViewModel")
        val bounds = model.getDeclaredMethod("addTouchableBounds", Array<View>::class.java,
            runtime.type("kotlin.coroutines.Continuation"))
        runtime.hook("volume:mixer-bounds", bounds) { chain ->
            val views = chain.getArg(0) as Array<*>
            val more = views.singleOrNull() as? ImageButton ?: return@hook chain.proceed()
            if (more.id != resource(more.resources, "id", "volume_dialog_settings")) return@hook chain.proceed()
            val button = (more.parent as? LinearLayout)?.findViewWithTag<View>(appVolumeTag)
                ?: return@hook chain.proceed()
            chain.proceed(arrayOf(arrayOf<View>(more, button), chain.getArg(1)))
        }
        runtime.module.deoptimize(runtime.type("com.android.systemui.volume.dialog.settings.ui.binder.VolumeDialogSettingsButtonViewBinder\$bind\$1")
            .getDeclaredMethod("invokeSuspend", Any::class.java))
        showPanel = show
    }

    private fun addAppVolumeButton(dialog: Dialog) {
        val context = dialog.context
        val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return
        if (keyguard.isKeyguardLocked || Settings.System.getInt(context.contentResolver, "multi_app_volume_switch", 0) != 1) return
        val res = context.resources
        val more = dialog.findViewById<ImageButton>(resource(res, "id", "volume_dialog_settings")) ?: return
        val buttons = more.parent as? LinearLayout ?: return
        if (buttons.findViewWithTag<View>(appVolumeTag) != null) return
        val visibility = AospVolumeGraph.field(dialog, "visibilityInteractor")
        val dismiss = visibility.javaClass.getMethod("dismissDialog", Int::class.javaPrimitiveType)
        val button = ImageButton(context).apply {
            tag = appVolumeTag
            background = more.background?.constantState?.newDrawable(res, context.theme)?.mutate()
            setPadding(more.paddingLeft, more.paddingTop, more.paddingRight, more.paddingBottom)
            scaleType = more.scaleType
            imageTintList = more.imageTintList
            setImageResource(resource(res, "drawable", "ic_music_note"))
            contentDescription = context.getString(resource(res, "string", "volume_adjust_for_app"))
            fun open(retry: Boolean) {
                if (HotReload.retired || keyguard.isKeyguardLocked || !dialog.isShowing) return
                runCatching {
                    val session = synchronized(sessions) { sessions.values.singleOrNull() }
                    session?.prepareMixer()
                    if (session?.mixer?.let { appDialog.open(dialog, it) } == true) {
                        dismiss.invoke(visibility, 1)
                        return@runCatching
                    }
                    // On cold start the repository populates playback rows on its worker thread.
                    if (retry && session?.mixer != null) {
                        postDelayed({ open(false) }, 180)
                        return@runCatching
                    }
                    val result = showPanel?.invoke(null, 1) ?: return@runCatching
                    if (result.javaClass.getMethod("getSuccess").invoke(result) == true) dismiss.invoke(visibility, 1)
                }.onFailure { runtime.error("App volume panel failed", it.cause ?: it) }
            }
            setOnClickListener { open(true) }
        }
        buttons.addView(button, buttons.indexOfChild(more), LinearLayout.LayoutParams(more.layoutParams))
    }

    private fun installCallbacks() {
        val callbacks = runtime.type("com.android.systemui.plugins.VolumeDialogController\$Callbacks")
        val state = runtime.type("com.android.systemui.plugins.VolumeDialogController\$State")
        val producer = runtime.type("com.android.systemui.volume.dialog.domain.interactor.VolumeDialogCallbacksInteractor\$VolumeDialogEventModelProducer")
        val update = producer.getMethod("onStateChanged", state)
        val bridges = volumeStateBridgeCallbacks(callbacks, producer, state)
        if (bridges.isEmpty()) return
        val dispatcher = runtime.type("com.android.systemui.volume.VolumeDialogControllerImpl\$C")
        val callbackMap = dispatcher.getDeclaredField("mCallbackMap").apply { isAccessible = true }
        val copy = state.getMethod("copy")
        val failed = AtomicBoolean()
        for (bridge in bridges) {
            val dispatch = dispatcher.getDeclaredMethod(bridge.name, *bridge.parameterTypes)
            runtime.hook("volume:state:$dispatch", dispatch) { chain ->
                val result = chain.proceed()
                runCatching {
                    val listeners = callbackMap.get(chain.thisObject) as Map<*, *>
                    val source = chain.getArg(0)
                    if (source != null) {
                        val targets = listeners.entries.filter { producer.isInstance(it.key) }
                        if (targets.isNotEmpty()) {
                            val snapshot = copy.invoke(source)
                            targets.forEach { entry ->
                                val target = entry.key
                                val handler = entry.value as Handler
                                handler.post {
                                    if (listeners[target] === handler) runCatching { update.invoke(target, snapshot) }
                                        .onFailure { if (failed.compareAndSet(false, true)) runtime.info("Native volume state delivery failed: $it") }
                                }
                            }
                        }
                    }
                }.onFailure { if (failed.compareAndSet(false, true)) runtime.info("Native volume state delivery failed: $it") }
                result
            }
        }
    }

    private fun installMorePanel() {
        val state = runtime.type("com.android.systemui.volume.panel.domain.interactor.VolumePanelGlobalStateInteractor")
        // Older firmware has no SceneContainer gate and already opens the normal panel.
        val deviceEntry = try { runtime.field(state, "deviceEntryInteractor") }
            catch (_: NoSuchFieldException) { return }
        val isEntered = deviceEntry.type.getMethod("isDeviceEntered")
        val getValue = isEntered.returnType.getMethod("getValue")
        val repository = runtime.field(state, "repository")
        val function = runtime.type("kotlin.jvm.functions.Function1")
        val update = repository.type.getMethod("updateVolumePanelState", function)
        val copy = runtime.type("com.android.systemui.volume.panel.shared.model.VolumePanelGlobalState")
            .getMethod("copy", Boolean::class.javaPrimitiveType)
        val show = Proxy.newProxyInstance(loader, arrayOf(function)) { proxy, method, args ->
            when (method.name) {
                "invoke" -> copy.invoke(args?.get(0), true)
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.getOrNull(0)
                else -> "Amalor volume panel visibility update"
            }
        }
        val listener = runtime.type("com.android.systemui.volume.dialog.settings.ui.binder.VolumeDialogSettingsButtonViewBinder\$bind\$4")
        val binder = runtime.field(listener, "this\$0")
        val model = runtime.field(binder.type, "viewModel")
        val settings = runtime.field(model.type, "interactor")
        val panel = runtime.field(settings.type, "volumePanelGlobalStateInteractor")
        val click = listener.getDeclaredMethod("onClick", View::class.java)
        runtime.hook("volume:more-panel", click) { chain ->
            chain.proceed().also {
                if (!runtime.enabled(NativeFeatureOptions.VOLUME_PANEL)) return@also
                if (synchronized(sessions) { sessions.isEmpty() }) return@also
                val view = chain.getArg(0) as View
                val keyguard = view.context.getSystemService(KeyguardManager::class.java) ?: return@also
                if (keyguard.isKeyguardLocked || keyguard.isDeviceLocked) return@also
                runCatching {
                    val buttonModel = model.get(binder.get(chain.thisObject))
                    val interactor = panel.get(settings.get(buttonModel))
                    val entered = isEntered.invoke(deviceEntry.get(interactor))
                    // The ColorOS shade can leave the AOSP scene unset even after unlock.
                    // Publish the same request; VolumeNavigator still handles keyguard and the dialog lifecycle.
                    if (getValue.invoke(entered) == false) update.invoke(repository.get(interactor), show)
                }.onFailure { runtime.error("Native volume details could not open", it.cause ?: it) }
            }
        }
        runtime.module.deoptimize(click)
    }

    private inner class Session(private val native: Any, private val host: Any,
        private val destroyNative: () -> Unit, private val stockFactory: () -> Any) {
        private val dialogType = runtime.type("com.android.systemui.plugins.VolumeDialog")
        private val main = Handler(Looper.getMainLooper())
        private var stock: Any? = null
        var mixer: Any? = null
        private var failed = false
        private var destroyed = false
        private var initArgs: Array<out Any?>? = null
        private var ownedScope: Any? = null
        private var originalScope: Any? = null

        // Reuse the host-owned mixer: init registers controller callbacks that OEM destroy
        // does not unregister. Registering them again duplicates every hardware key event.
        fun snapshot() = arrayOf(native, host, initArgs, mixer)

        fun start(args: Array<out Any?>, startNative: () -> Unit) {
            if (destroyed || initArgs != null) return
            initArgs = args
            if (ownedScope == null) startStock() else try { startNative() } catch (error: Exception) { fallback(error) }
        }

        private fun startStock() {
            stock = mixer ?: createStock()
            mixer = null
        }

        fun nativeActive() = ownedScope != null && !failed && !destroyed

        fun prepareMixer() {
            if (destroyed || failed || stock != null || mixer != null || initArgs == null) return
            mixer = createStock()
        }

        private fun createStock(): Any {
            val dialog = stockFactory()
            try {
                dialogType.methods.single { it.name == "init" }.invoke(dialog, *requireNotNull(initArgs))
                return dialog
            } catch (error: Exception) {
                runCatching { dialogType.getMethod("destroy").invoke(dialog) }
                throw error
            }
        }

        fun close() {
            destroyed = true
            main.removeCallbacksAndMessages(null)
            try {
                if (stock != null) dialogType.getMethod("destroy").invoke(stock)
                else if (initArgs != null) destroyNative()
            } finally {
                try { if (!HotReload.retired) mixer?.let { dialogType.getMethod("destroy").invoke(it) } }
                finally { mixer = null; cancelScope() }
            }
        }

        private fun fallback(error: Throwable) {
            if (Looper.myLooper() != Looper.getMainLooper()) { main.post { fallback(error) }; return }
            if (failed || destroyed) return
            failed = true
            runtime.info("Native volume failed; restoring stock: $error")
            runCatching { destroyNative() }
            cancelScope()
            runCatching(::startStock).onFailure { runtime.info("Stock volume restoration failed: $it") }
        }

        fun installIsolatedScope() {
            val scopeType = runtime.type("kotlinx.coroutines.CoroutineScope")
            val contextType = runtime.type("kotlin.coroutines.CoroutineContext")
            val functionType = runtime.type("kotlin.jvm.functions.Function2")
            val original = AospVolumeGraph.field(native, "applicationCoroutineScope")
            originalScope = original
            val originalContext = scopeType.getMethod("getCoroutineContext").invoke(original)
            val callback = Proxy.newProxyInstance(loader, arrayOf(functionType)) { proxy, method, args ->
                when (method.name) {
                    "invoke" -> {
                        (args?.getOrNull(1) as? Throwable)?.let { main.post { fallback(it) } }
                        runtime.type("kotlin.Unit").getField("INSTANCE").get(null)
                    }
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.getOrNull(0)
                    else -> "Amalor Volume Exception Handler"
                }
            }
            val handler = runtime.type("kotlinx.coroutines.CoroutineExceptionHandlerKt")
                .getMethod("CoroutineExceptionHandler", functionType).invoke(null, callback)
            val job = runtime.type("kotlinx.coroutines.SupervisorKt")
                .getMethod("SupervisorJob", runtime.type("kotlinx.coroutines.Job")).invoke(null, null)
            val plus = contextType.getMethod("plus", contextType)
            val context = plus.invoke(plus.invoke(originalContext, job), handler)
            ownedScope = runtime.type("kotlinx.coroutines.CoroutineScopeKt").getMethod("CoroutineScope", contextType).invoke(null, context)
            native.javaClass.getDeclaredField("applicationCoroutineScope").apply { isAccessible = true }.set(native, ownedScope)
        }

        private fun cancelScope() {
            ownedScope?.let {
                runCatching {
                    runtime.type("kotlinx.coroutines.CoroutineScopeKt")
                        .getMethod("cancel", runtime.type("kotlinx.coroutines.CoroutineScope"), java.util.concurrent.CancellationException::class.java)
                        .invoke(null, it, null)
                }
                native.javaClass.getDeclaredField("applicationCoroutineScope").apply { isAccessible = true }.set(native, originalScope)
            }
            ownedScope = null
        }
    }
}

/** ColorOS dispatches stream changes to OEM overloads whose default is a no-op for the AOSP producer. */
internal fun volumeStateBridgeCallbacks(callbacks: Class<*>, producer: Class<*>, state: Class<*>) =
    callbacks.declaredMethods.filter { method ->
        val params = method.parameterTypes
        method.name == "onStateChanged" && method.isDefault && method.returnType == Void.TYPE &&
            (params.size == 2 || params.size == 3 && params[2] == Boolean::class.javaPrimitiveType) &&
            params[0] == state && params[1] == Int::class.javaPrimitiveType &&
            producer.getMethod(method.name, *params).declaringClass == callbacks
    }
