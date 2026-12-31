package me.acardia.amalor

import android.os.Bundle
import android.os.SystemClock
import android.app.Activity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import me.acardia.amalor.ui.theme.PaletteStyle
import me.acardia.amalor.ui.theme.LocalAmalorDarkTheme
import me.acardia.amalor.ui.theme.ThemeColorSpec
import me.acardia.amalor.ui.theme.ThemeSeed
import me.acardia.amalor.ui.theme.rememberThemeScheme
import kotlinx.coroutines.launch
import io.github.libxposed.service.XposedService

enum class AppThemeMode { SYSTEM, LIGHT, DARK }

data class AppThemeSettings(
    val mode: AppThemeMode = AppThemeMode.SYSTEM,
    val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    val colorSpec: ThemeColorSpec = ThemeColorSpec.SPEC_2025,
    val useDynamicColor: Boolean = true,
    val seed: ThemeSeed = ThemeSeed.PURPLE,
)

class MainActivity : ComponentActivity(), XposedServiceStateListener {
    private var xposedService by mutableStateOf<XposedService?>(null)
    private var themeReady = false

    override fun onStart() {
        super.onStart()
        AmalorApplication.addServiceStateListener(this, notifyImmediately = true)
    }

    override fun onStop() {
        AmalorApplication.removeServiceStateListener(this)
        super.onStop()
    }

    override fun onServiceStateChanged(service: XposedService?) {
        xposedService = service
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartedAt = SystemClock.uptimeMillis()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition {
            !themeReady || SystemClock.uptimeMillis() - splashStartedAt < 500L
        }
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val loadedSettings by remember(context) { context.amalorThemeSettings }.collectAsState(initial = null)
            val themeSettings = loadedSettings ?: return@setContent
            val scope = rememberCoroutineScope()
            AmalorTheme(themeSettings, onReady = { themeReady = true }) {
                 AmalorApp(themeSettings, xposedService) { newSettings ->
                    scope.launch { context.saveAmalorThemeSettings(newSettings) }
                }
            }
        }
    }
}

@Composable
private fun AmalorTheme(
    settings: AppThemeSettings,
    onReady: () -> Unit,
    content: @Composable () -> Unit
) {
    val view = LocalView.current

    val darkTheme = when (settings.mode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val keyColor = if (settings.useDynamicColor) colorResource(android.R.color.system_accent1_500) else settings.seed.color
    val appliedColorScheme = rememberThemeScheme(keyColor, darkTheme, settings.paletteStyle, settings.colorSpec) ?: return
    SideEffect { onReady() }

    // Set status bar appearance
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    // Apply Material 3 Expressive theme with expressive motion
    MaterialExpressiveTheme(
        colorScheme = appliedColorScheme,
        motionScheme = MotionScheme.expressive(),
    ) {
        CompositionLocalProvider(LocalAmalorDarkTheme provides darkTheme, content = content)
    }
}
