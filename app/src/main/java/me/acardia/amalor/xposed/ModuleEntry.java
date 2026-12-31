package me.acardia.amalor.xposed;

import android.app.Application;
import android.app.Instrumentation;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;
import me.acardia.amalor.xposed.systemui.NetworkTypeHook;
import me.acardia.amalor.xposed.systemui.PackageUpdateHook;
import me.acardia.amalor.xposed.systemui.OplusHorizontalBatteryHook;
import me.acardia.amalor.xposed.systemui.ClipBrightnessHook;
import me.acardia.amalor.xposed.systemui.TileAnimationHook;
import me.acardia.amalor.xposed.systemui.NativeFeatureHooks;
import me.acardia.amalor.xposed.systemui.StatusBarMarginHook;
import me.acardia.amalor.WeTypeOptions;
import me.acardia.amalor.WallpaperColorOptions;
import me.acardia.amalor.AppThemeTarget;
import me.acardia.amalor.xposed.theme.AppThemeOverlayHook;
import me.acardia.amalor.xposed.settings.OtaCardHook;
import me.acardia.amalor.NativeFeatureOptions;
import me.acardia.amalor.NetworkTypeOptions;
import me.acardia.amalor.xposed.wetype.WeTypeFontHook;
import me.acardia.amalor.xposed.uxdesign.WallpaperColorHook;
import me.acardia.amalor.xposed.framework.ScreenOffVolumeTrackHook;

/** Xposed entry point: dispatch by target package, keep feature state in its own hook. */
public final class ModuleEntry extends XposedModule {
    private static final String SYSTEM_FRAMEWORK = "system";
    private final Map<String, ClassLoader> targets = new HashMap<>();
    private volatile boolean systemServer;
    private ScreenOffVolumeTrackHook volumeTracks;
    private boolean launcherBootstrapHooked;
    private boolean launcherApplicationCreated;
    private boolean launcherInstalled;
    private me.acardia.amalor.xposed.launcher.LauncherIconHooks launcherIcons;
    private me.acardia.amalor.xposed.launcher.LauncherHomePredictionHook launcherHomePrediction;
    private final NetworkTypeHook networkType = new NetworkTypeHook(this);
    private boolean packageUpdateInstalled;
    private boolean oplusBatteryInstalled;
    private boolean clipBrightnessInstalled;
    private boolean tileAnimationInstalled;
    private boolean statusBarMarginInstalled;
    private NativeFeatureHooks nativeFeatures;
    private WeTypeFontHook weTypeFont;
    private boolean weTypeFontInstalled;
    private WallpaperColorHook wallpaperColors;
    private boolean wallpaperColorsInstalled;
    private AppThemeOverlayHook appTheme;
    private boolean appThemeInstalled;
    private boolean otaCardInstalled;

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        if (systemServer) return;
        if ("com.android.systemui".equals(param.getPackageName())) install(param.getDefaultClassLoader());
        if (WeTypeOptions.PACKAGE_NAME.equals(param.getPackageName()) && param.isFirstPackage()) installWeType();
    }

    @Override
    public synchronized void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (systemServer) return;
        String pkg = param.getPackageName();
        if (!param.isFirstPackage() && !"com.android.systemui".equals(pkg)) return;
        if ("com.android.launcher".equals(pkg) && !pkg.equals(Application.getProcessName())) return;
        dispatch(pkg, param.getClassLoader(), false);
    }

    private void dispatch(String pkg, ClassLoader loader, boolean reload) {
        if ("com.android.launcher".equals(pkg)) {
            if (reload) { launcherApplicationCreated = true; installLauncher(loader); }
            else deferLauncherInstall();
        } else if ("com.android.systemui".equals(pkg)) install(loader);
        else if ("com.oplus.games".equals(pkg)) installGameVolume(loader);
        else if (WeTypeOptions.PACKAGE_NAME.equals(pkg)) installWeType();
        else if (WallpaperColorOptions.PACKAGE_NAME.equals(pkg)) installWallpaperColors(loader);
        else {
            AppThemeTarget target = AppThemeTarget.forPackage(pkg);
            if (target == null) return;
            installAppTheme(loader, target);
        }
        targets.put(pkg, loader);
    }

    private void installGameVolume(ClassLoader loader) {
        try {
            HookLog.initialize(this);
            Class<?> feature = loader.loadClass("business.module.volume.GameVolumeUiFeature");
            Method enabled = feature.getDeclaredMethod("isFeatureEnabled", String.class);
            if (enabled.getReturnType() != boolean.class) return;
            var preferences = getRemotePreferences(NetworkTypeOptions.GROUP);
            hook(enabled).setId("amalor-game-volume-sidebar")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> preferences.getBoolean(NativeFeatureOptions.VOLUME_PANEL, false)
                            ? Boolean.FALSE : chain.proceed());
            deoptimize(enabled);
            deoptimize(feature.getDeclaredMethod("isNewGameVolumeBarEnabled", String.class));
            HookLog.write(this, Log.INFO, "Amalor", "Installed Game Assistant volume sidebar hook");
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            // Earlier versions already leave volume key handling to SystemUI.
        } catch (Throwable error) {
            HookLog.write(this, Log.ERROR, "Amalor", "Game Assistant volume hook unavailable", error);
            HotReload.installFailed(error);
        }
    }

    @Override public synchronized void onSystemServerStarting(SystemServerStartingParam param) {
        if (!systemServer) installSystemFramework(param.getClassLoader());
    }

    private void installSystemFramework(ClassLoader loader) {
        systemServer = true;
        targets.put(SYSTEM_FRAMEWORK, loader);
        try {
            HookLog.initialize(this);
            volumeTracks = new ScreenOffVolumeTrackHook(this, loader);
            volumeTracks.install();
            HookLog.write(this, Log.INFO, "Amalor", "Installed screen-off volume key policy");
        } catch (Throwable error) {
            log(Log.ERROR, "Amalor", "Screen-off volume key hook unavailable", error);
            HotReload.installFailed(error);
        }
    }

    @Override public boolean onHotReloading(HotReloadingParam param) {
        return HotReload.onMain(() -> {
            synchronized (this) {
                if (targets.isEmpty() || (targets.containsKey("com.android.launcher") && !launcherApplicationCreated)) return false;
                BooleanSupplier save = () -> HotReload.prepare(state -> param.setSavedInstanceState(
                        new Object[]{systemServer ? SYSTEM_FRAMEWORK : Application.getProcessName(), new HashMap<>(targets), state}));
                return volumeTracks == null ? save.getAsBoolean() : volumeTracks.prepareReload(save);
            }
        });
    }

    @Override public void onHotReloaded(HotReloadedParam param) {
        Object[] record = (Object[]) param.getSavedInstanceState();
        String target = param.isSystemServer() ? SYSTEM_FRAMEWORK : param.getProcessName();
        if (record == null || record.length != 3 || !target.equals(record[0]) || !(record[1] instanceof Map<?, ?> routes) ||
                routes.containsKey(SYSTEM_FRAMEWORK) != param.isSystemServer() ||
                (param.isSystemServer() && (routes.size() != 1 || !(routes.get(SYSTEM_FRAMEWORK) instanceof ClassLoader))))
            throw new IllegalStateException("Invalid Amalor reload target");
        HotReload.onMain(() -> {
            synchronized (this) {
                // Cold-start callbacks are not replayed. Use the host loaders (including AppComponentFactory's).
                param.getOldHookHandles().forEach(XposedInterface.HookHandle::unhook);
                HotReload.restore((Map<?, ?>) record[2], () -> {
                    if (param.isSystemServer()) installSystemFramework((ClassLoader) routes.get(SYSTEM_FRAMEWORK));
                    else routes.forEach((pkg, loader) -> dispatch((String) pkg, (ClassLoader) loader, true));
                });
                Log.i("Amalor", "Hot reload completed: " + param.getProcessName());
            }
            return null;
        });
    }

    private synchronized void installAppTheme(ClassLoader loader, AppThemeTarget target) {
        if (loader == null) return;
        if (!appThemeInstalled) {
            try {
                HookLog.initialize(this);
                if (appTheme == null) appTheme = new AppThemeOverlayHook(this, loader, target);
                appTheme.install();
                appThemeInstalled = true;
                HookLog.write(this, Log.INFO, "Amalor", "Installed app-defined theme hook: " + target.getPackageName());
            } catch (Throwable error) {
                HookLog.write(this, Log.ERROR, "Amalor", "App-defined theme hook unavailable: " + target.getPackageName(), error);
                HotReload.installFailed(error);
            }
        }
        if (target == AppThemeTarget.SETTINGS && !otaCardInstalled) {
            try {
                OtaCardHook.install(this, loader);
                otaCardInstalled = true;
                HookLog.write(this, Log.INFO, "Amalor", "Installed Settings OTA card appearance hook");
            } catch (Throwable error) {
                HookLog.write(this, Log.ERROR, "Amalor", "Settings OTA card appearance hook unavailable", error);
                HotReload.installFailed(error);
            }
        }
    }

    private synchronized void installWallpaperColors(ClassLoader loader) {
        if (wallpaperColorsInstalled || loader == null) return;
        try {
            HookLog.initialize(this);
            if (wallpaperColors == null) wallpaperColors = new WallpaperColorHook(this, loader);
            wallpaperColors.install();
            wallpaperColorsInstalled = true;
            HookLog.write(this, Log.INFO, "Amalor", "Installed COUI wallpaper ColorSpec 2025 XML hook");
        } catch (Throwable error) {
            HookLog.write(this, Log.ERROR, "Amalor", "COUI wallpaper ColorSpec 2025 XML hook unavailable", error);
            HotReload.installFailed(error);
        }
    }

    private synchronized void installWeType() {
        if (weTypeFontInstalled) return;
        try {
            HookLog.initialize(this);
            if (weTypeFont == null) weTypeFont = new WeTypeFontHook(this);
            weTypeFont.install();
            weTypeFontInstalled = true;
            HookLog.write(this, Log.INFO, "Amalor", "Installed WeType keyboard system font hook");
        } catch (Throwable error) {
            HookLog.write(this, Log.ERROR, "Amalor", "WeType keyboard system font hook unavailable", error);
            HotReload.installFailed(error);
        }
    }

    private synchronized void deferLauncherInstall() {
        if (launcherBootstrapHooked || launcherApplicationCreated) return;
        try {
            HookLog.initialize(this);
            Method create = Instrumentation.class.getDeclaredMethod("callApplicationOnCreate", Application.class);
            // PackageReady only guarantees a classloader: the Application does not exist yet.
            // Wait for the launcher's own context/provider initialization before resolving its UI classes.
            hook(create).setId("amalor-launcher:application-created")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                        Object result = chain.proceed();
                        Application app = (Application) chain.getArg(0);
                        if (app != null && "com.android.launcher".equals(app.getPackageName())) {
                            onLauncherApplicationCreated(app);
                        }
                        return result;
                    });
            launcherBootstrapHooked = true;
            try {
                ClassLoader boot = Application.class.getClassLoader();
                Class<?> thread = Class.forName("android.app.ActivityThread", false, boot);
                Class<?> data = Class.forName("android.app.ActivityThread$AppBindData", false, boot);
                deoptimize(thread.getDeclaredMethod("handleBindApplication", data));
            } catch (ReflectiveOperationException error) {
                HookLog.write(this, Log.ERROR, "Amalor", "Launcher Application caller deoptimization unavailable", error);
            }
        } catch (Throwable error) {
            HookLog.write(this, Log.ERROR, "Amalor", "Launcher Application startup hook unavailable", error);
        }
    }

    private synchronized void onLauncherApplicationCreated(Application app) {
        if (launcherApplicationCreated) return;
        launcherApplicationCreated = true;
        targets.put("com.android.launcher", app.getClassLoader());
        installLauncher(app.getClassLoader());
    }

    private synchronized void installLauncher(ClassLoader loader) {
        if (loader == null) return;
        if (!launcherInstalled) try {
            HookLog.initialize(this);
            me.acardia.amalor.xposed.launcher.WorkspaceLandingHook.install(this, loader);
            launcherInstalled = true;
            HookLog.write(this, Log.INFO, "Amalor", "installed launcher landing page hook");
        } catch (Throwable error) {
            HookLog.write(this, Log.ERROR, "Amalor", "launcher landing page hook failed", error);
            HotReload.installFailed(error);
        }
        try {
            if (launcherIcons == null) launcherIcons = new me.acardia.amalor.xposed.launcher.LauncherIconHooks(this, loader);
            launcherIcons.install();
        } catch (Throwable error) {
            HookLog.write(this, Log.ERROR, "Amalor", "launcher icon hooks unavailable", error);
            HotReload.installFailed(error);
        }
        try {
            if (launcherHomePrediction == null) launcherHomePrediction = new me.acardia.amalor.xposed.launcher.LauncherHomePredictionHook(this, loader);
            launcherHomePrediction.install();
        } catch (Throwable error) {
            HookLog.write(this, Log.ERROR, "Amalor", "launcher predictive back hook unavailable", error);
            HotReload.installFailed(error);
        }
    }

    private synchronized void install(ClassLoader loader) {
        if (loader == null) return;
        try { HookLog.initialize(this); } catch (Throwable ignored) { }
        // Native feature flags are cached at class initialization, before other UI hooks resolve them.
        networkType.install(loader);
        try {
            if (nativeFeatures == null) nativeFeatures = new NativeFeatureHooks(this, loader);
            nativeFeatures.install();
        } catch (Throwable error) {
            HookLog.write(this, Log.ERROR, "Amalor", "native feature settings unavailable", error);
            HotReload.installFailed(error);
        }
        if (!packageUpdateInstalled) {
            try {
                PackageUpdateHook.install(this, loader);
                packageUpdateInstalled = true;
                HookLog.write(this, Log.INFO, "Amalor", "installed package update appearance hook");
            } catch (Throwable error) {
                HookLog.write(this, Log.ERROR, "Amalor", "package update appearance hook failed", error);
                HotReload.installFailed(error);
            }
        }
        if (!statusBarMarginInstalled) {
            try {
                StatusBarMarginHook.install(this, loader);
                statusBarMarginInstalled = true;
                HookLog.write(this, Log.INFO, "Amalor", "installed status-bar side margin hook");
            } catch (Throwable error) {
                HookLog.write(this, Log.ERROR, "Amalor", "status-bar side margin hook failed", error);
                HotReload.installFailed(error);
            }
        }
        if (!clipBrightnessInstalled) {
            try {
                ClipBrightnessHook.install(this, loader);
                clipBrightnessInstalled = true;
            } catch (Throwable error) {
                HookLog.write(this, Log.ERROR, "Amalor", "ClipBrightnessView hook failed", error);
                HotReload.installFailed(error);
            }
        }
        if (!tileAnimationInstalled) {
            try {
                TileAnimationHook.install(this, loader);
                tileAnimationInstalled = true;
            } catch (Throwable error) {
                HookLog.write(this, Log.ERROR, "Amalor", "tile animation hook failed", error);
                HotReload.installFailed(error);
            }
        }
        if (!oplusBatteryInstalled) {
            try {
                OplusHorizontalBatteryHook.install(this, loader);
                oplusBatteryInstalled = true;
                HookLog.write(this, Log.INFO, "Amalor", "installed Oplus horizontal battery body fill hook");
            } catch (Throwable error) {
                HookLog.write(this, Log.ERROR, "Amalor", "Oplus horizontal battery body fill hook failed", error);
                HotReload.installFailed(error);
            }
        }
    }
}
