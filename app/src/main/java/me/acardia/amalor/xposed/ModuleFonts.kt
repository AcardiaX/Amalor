package me.acardia.amalor.xposed

import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import io.github.libxposed.api.XposedModule
import java.io.IOException
import java.nio.ByteBuffer
import java.util.zip.ZipFile

object ModuleFonts {
    private var rounded: Typeface? = null

    // Read the module APK directly: Settings and SystemUI have their own AssetManagers.
    @JvmStatic @Synchronized @Throws(IOException::class)
    fun googleRounded(module: XposedModule): Typeface {
        rounded?.let { return it }
        val bytes = ZipFile(module.moduleApplicationInfo.sourceDir).use { apk ->
            val entry = apk.getEntry("assets/fonts/GoogleSansRounded-Bold.ttf")
                ?: throw IOException("Missing bundled Google Sans Rounded font")
            apk.getInputStream(entry).use { it.readBytes() }
        }
        val font = Font.Builder(ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); flip() }).build()
        return Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build())
            .setStyle(font.style).setSystemFallback("sans-serif").build().also { rounded = it }
    }
}
