<div align="center">

# Amalor

### 面向 ColorOS 17 的现代 Xposed 模块，提供界面定制和交互增强

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](../LICENSE)
[![最新稳定版](https://img.shields.io/github/v/release/AcardiaX/Amalor?label=%E7%A8%B3%E5%AE%9A%E7%89%88)](https://github.com/AcardiaX/Amalor/releases/latest)

**简体中文** | [English](README.en.md)

</div>

> [!NOTE]
> 推荐与 Material You for ColorOS（MYFC）搭配使用。

## 🧩 作用域与功能

| 作用域 | 包名 | 功能 |
| --- | --- | --- |
| 系统框架 | `android` | 息屏时长按音量键切歌 |
| 系统界面 | `com.android.systemui` | 定制通知、控制中心和状态栏，提供部分 AOSP 风格功能 |
| 系统桌面 | `com.android.launcher` | 自定义主屏、通知角标取色、返回桌面的预测性动画 |
| 壁纸与个性化 | `com.oplus.uxdesign` | 静态壁纸取色可使用 ColorSpec 2025 |
| 设置 | `com.android.settings` | 可关闭系统主题覆盖，保留应用原有图标与配色 |
| 权限管理 | `com.oplus.securitypermission` | 可关闭系统主题覆盖，保留应用原有图标与配色 |
| 微信输入法 | `com.tencent.wetype` | 键盘字体跟随系统 |

## 📦 构建

### 环境

| 项目 | 版本 |
| --- | --- |
| JDK | 25 |
| Gradle Wrapper | 9.9.2 |
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.4.21 |
| Compile SDK | 37.2 |
| minSdk / targetSdk | 37 / 37 |

Miuix Navigation 使用 Maven Central 的正式版，构建无需 GitHub Packages 凭据。

**Windows / PowerShell：**

```powershell
.\gradlew.bat :app:assembleDebug --no-daemon
.\gradlew.bat :app:assembleRelease --no-daemon
```

Linux / macOS 使用 `./gradlew`。默认版本名由 `gradle.properties` 中的 `VERSION_NAME` 指定，版本代码来自 Git 提交数量；构建时可通过 `-PVERSION_NAME=1.2.0` 覆盖版本名。

安装包输出到 `app/build/outputs/apk/debug/` 或 `app/build/outputs/apk/release/`，文件名为 `Amalor_v<versionName>_<versionCode>-<variant>.apk`。

正式签名在项目根目录的 `keystore.properties` 中配置：

```properties
storeFile=release.jks
storePassword=<密码>
keyAlias=<别名>
keyPassword=<密码>
```

Git 已忽略该配置文件及 `.jks`、`.keystore` 密钥库。签名配置不完整时，Release 构建使用调试签名。

## 🤝 致谢

感谢以下项目的作者与贡献者。Amalor 使用了它们的代码，或参考了其实现：

- [IntentX](https://github.com/wxxsfxyzm/IntentX)
- [ONextBox](https://github.com/MiToverG422/ONextBox)
- [InstallerX Revived](https://github.com/wxxsfxyzm/InstallerX-Revived)
- [KernelSU](https://github.com/tiann/KernelSU)
- [Miuix](https://github.com/compose-miuix-ui/miuix)
- [OOS-AOSP-Panels](https://github.com/onichan0923/OOS-AOSP-Panels)
- [VolumeKeyTrackControlModule](https://github.com/Hepolise/VolumeKeyTrackControlModule)

## ⚖️ 许可证

Amalor 采用 [GPL-3.0](../LICENSE) 许可证。第三方代码、图标与字体保留各自的版权及许可证。
