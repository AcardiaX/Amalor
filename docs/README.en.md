<div align="center">

# Amalor

### A Modern Xposed module for customizing the ColorOS 17 interface and improving system interactions

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](../LICENSE)
[![Latest stable release](https://img.shields.io/github/v/release/AcardiaX/Amalor?label=Stable%20release)](https://github.com/AcardiaX/Amalor/releases/latest)

[简体中文](README.md) | **English**

</div>

> [!NOTE]
> We recommend using Amalor with Material You for ColorOS (MYFC).

## 🧩 Scopes and features

Amalor requires Android 17 (API 37) or later and a framework that supports [Modern Xposed API 102](https://github.com/libxposed/api/releases/tag/102.0.0). Enable Amalor in the framework and select the scopes you need.

| Scope | Package name | Features |
| --- | --- | --- |
| System framework | `android` | Hold the volume keys to skip tracks with the screen off |
| System UI | `com.android.systemui` | Customize notifications, Quick Settings, and the status bar, with some AOSP-style features |
| System launcher | `com.android.launcher` | Choose the home page, color notification badges from app icons, and use predictive back animations when returning home |
| Wallpapers and personalization | `com.oplus.uxdesign` | Use ColorSpec 2025 for static wallpaper colors |
| Settings | `com.android.settings` | Let the app keep its own icons and colors by disabling the system theme override |
| Permission manager | `com.oplus.securitypermission` | Let the app keep its own icons and colors by disabling the system theme override |
| WeType | `com.tencent.wetype` | Use the system font for the keyboard |

After selecting the System framework scope for the first time, reboot the device. Then open **Configuration → System framework** in Amalor and enable **Skip tracks with the screen off**.

Frameworks that support hot reload can reload the module when you update the APK. Restart affected scopes when upgrading from a version without hot reload or after changing settings that only take effect at startup.

## 📦 Building

### Environment

| Item | Version |
| --- | --- |
| JDK | 25 |
| Gradle Wrapper | 9.9.2 |
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.4.21 |
| Compile SDK | 37.2 |
| minSdk / targetSdk | 37 / 37 |

Miuix Navigation uses a stable release from Maven Central. Builds do not require GitHub Packages credentials.

**Windows / PowerShell:**

```powershell
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleRelease --no-daemon
```

Use `./gradlew` on Linux / macOS. The default version name is set by `VERSION_NAME` in `gradle.properties`, and the version code comes from the Git commit count. Pass `-PVERSION_NAME=1.2.0` to override the version name for a build.

APKs are written to `app/build/outputs/apk/debug/` or `app/build/outputs/apk/release/`, named `Amalor_v<versionName>_<versionCode>-<variant>.apk`.

Configure release signing in `keystore.properties` at the project root:

```properties
storeFile=release.jks
storePassword=<password>
keyAlias=<alias>
keyPassword=<password>
```

Git ignores this configuration file and keystores ending in `.jks` or `.keystore`. If the signing configuration is incomplete, release builds use the debug key.

## 🤝 Acknowledgements

Thanks to the authors and contributors of these projects. Amalor uses their code or draws on their implementations:

- [IntentX](https://github.com/wxxsfxyzm/IntentX)
- [ONextBox](https://github.com/MiToverG422/ONextBox)
- [InstallerX Revived](https://github.com/wxxsfxyzm/InstallerX-Revived)
- [KernelSU](https://github.com/tiann/KernelSU)
- [Miuix](https://github.com/compose-miuix-ui/miuix)
- [OOS-AOSP-Panels](https://github.com/onichan0923/OOS-AOSP-Panels)
- [VolumeKeyTrackControlModule](https://github.com/Hepolise/VolumeKeyTrackControlModule)

## ⚖️ License

Amalor is licensed under [GPL-3.0](../LICENSE). Third-party code, icons, and fonts retain their respective copyrights and licenses.
