@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package me.acardia.amalor.ui.settings

import android.content.ComponentName
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.acardia.amalor.AppThemeMode
import me.acardia.amalor.AppThemeSettings
import me.acardia.amalor.BuildConfig
import me.acardia.amalor.R
import me.acardia.amalor.ui.about.SupportDevelopmentSheet
import me.acardia.amalor.ui.component.BaseWidget
import me.acardia.amalor.ui.component.SegmentedColumn
import me.acardia.amalor.ui.component.SwitchWidget

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    outerPadding: PaddingValues = PaddingValues(0.dp),
    settings: AppThemeSettings,
    onOpenThemeSettings: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val topAppBarState = androidx.compose.material3.rememberTopAppBarState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(topAppBarState)
    var showSupportSheet by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings), modifier = Modifier.padding(start = 12.dp)) },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding + outerPadding,
            overscrollEffect = null,
        ) {
            item {
                SegmentedColumn(title = stringResource(R.string.settings_personalization)) {
                    item { shape ->
                        BaseWidget(
                            title = stringResource(R.string.settings_theme_settings),
                            description = settings.mode.displayName(),
                            icon = painterResource(R.drawable.ic_theme_setting),
                            shape = shape,
                            onClick = onOpenThemeSettings,
                        )
                    }
                    item { shape ->
                        HideLauncherIconSetting(shape)
                    }
                }
            }
            item {
                SegmentedColumn(title = stringResource(R.string.config_other)) {
                    item { shape ->
                        BaseWidget(
                            title = stringResource(R.string.about_support_development),
                            description = stringResource(R.string.about_support_development_desc),
                            icon = painterResource(R.drawable.ic_donate),
                            shape = shape,
                            onClick = { showSupportSheet = true },
                        )
                    }
                    item { shape ->
                        BaseWidget(
                            title = stringResource(R.string.settings_about_amalor),
                            description = stringResource(R.string.settings_app_version, BuildConfig.VERSION_NAME),
                            iconVector = Icons.Rounded.Info,
                            icon = painterResource(R.drawable.ic_about),
                            shape = shape,
                            onClick = onOpenAbout,
                        )
                    }
                }
            }
        }
    }
    if (showSupportSheet) SupportDevelopmentSheet(onDismiss = { showSupportSheet = false })
}

@Composable
private fun HideLauncherIconSetting(shape: androidx.compose.ui.graphics.Shape) {
    val context = LocalContext.current
    val packageManager = context.packageManager
    val launcherAlias = remember(context) {
        ComponentName(context.packageName, "${context.packageName}.LauncherAlias")
    }
    var isIconHidden by remember(launcherAlias) {
        mutableStateOf(packageManager.getComponentEnabledSetting(launcherAlias) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }
    SwitchWidget(
        title = stringResource(R.string.settings_hide_launcher_icon),
        description = stringResource(R.string.settings_hide_launcher_icon_desc),
        icon = painterResource(R.drawable.ic_hide_icon),
        shape = shape,
        centerContent = true,
        checked = isIconHidden,
        onCheckedChange = { hideIcon ->
            val state = if (hideIcon) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            runCatching { packageManager.setComponentEnabledSetting(launcherAlias, state, PackageManager.DONT_KILL_APP) }
                .onSuccess { isIconHidden = hideIcon }
                .onFailure { Toast.makeText(context, R.string.settings_hide_launcher_icon_failed, Toast.LENGTH_SHORT).show() }
        },
    )
}

@Composable
private fun AppThemeMode.displayName(): String = stringResource(
    when (this) {
        AppThemeMode.SYSTEM -> R.string.theme_mode_system
        AppThemeMode.LIGHT -> R.string.theme_mode_light
        AppThemeMode.DARK -> R.string.theme_mode_dark
    },
)
