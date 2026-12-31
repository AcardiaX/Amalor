@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package me.acardia.amalor.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.acardia.amalor.AppThemeMode
import me.acardia.amalor.AppThemeSettings
import me.acardia.amalor.R
import me.acardia.amalor.ui.component.SwitchWidget
import me.acardia.amalor.ui.component.SegmentedColumn
import me.acardia.amalor.ui.component.SettingMenuItem
import me.acardia.amalor.ui.config.ConfigBackButton
import me.acardia.amalor.ui.theme.PaletteStyle

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ThemeSettingsScreen(
    settings: AppThemeSettings,
    onSettingsChange: (AppThemeSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            LargeFlexibleTopAppBar(
                windowInsets = TopAppBarDefaults.windowInsets.add(WindowInsets(left = 12.dp)),
                title = { Text(stringResource(R.string.settings_theme_settings)) },
                navigationIcon = { ConfigBackButton(onBack) },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            SegmentedColumn(
                title = stringResource(R.string.settings_configuration),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            ) {
                item { shape ->
                    SettingMenuItem(
                        title = stringResource(R.string.settings_theme_mode),
                        description = settings.mode.displayName(),
                        iconRes = when (settings.mode) {
                            AppThemeMode.LIGHT -> R.drawable.ic_system_mode_light
                            AppThemeMode.DARK -> R.drawable.ic_system_mode_dark
                            AppThemeMode.SYSTEM -> R.drawable.ic_system_mode_auto
                        },
                        values = AppThemeMode.entries.map { it.displayName() },
                        selected = settings.mode.ordinal,
                        shape = shape,
                    ) { onSettingsChange(settings.copy(mode = AppThemeMode.entries[it])) }
                }
                item { shape ->
                    SwitchWidget(
                        title = stringResource(R.string.settings_dynamic_color),
                        description = stringResource(R.string.settings_dynamic_color_desc),
                        iconVector = Icons.Rounded.InvertColors,
                        shape = shape,
                        checked = settings.useDynamicColor,
                        onCheckedChange = { onSettingsChange(settings.copy(useDynamicColor = it)) },
                    )
                }
                item(animatedVisibility = !settings.useDynamicColor) { shape ->
                    ThemeColorPicker(settings, shape) { onSettingsChange(settings.copy(seed = it)) }
                }
                item { shape ->
                    SettingMenuItem(
                        title = stringResource(R.string.settings_palette_style),
                        description = settings.paletteStyle.displayName,
                        iconRes = R.drawable.ic_palette_style,
                        values = PaletteStyle.entries.map { it.displayName },
                        selected = settings.paletteStyle.ordinal,
                        shape = shape,
                    ) { onSettingsChange(settings.copy(paletteStyle = PaletteStyle.entries[it])) }
                }
                item { shape ->
                    val specs = settings.paletteStyle.supportedSpecs
                    SettingMenuItem(
                        title = stringResource(R.string.settings_color_spec),
                        description = settings.paletteStyle.effectiveSpec(settings.colorSpec).displayName,
                        iconRes = R.drawable.ic_color_spec,
                        values = specs.map { it.displayName },
                        selected = specs.indexOf(settings.paletteStyle.effectiveSpec(settings.colorSpec)).coerceAtLeast(0),
                        shape = shape,
                        enabled = specs.size > 1,
                        disabledDescription = when {
                            specs.size > 1 -> null
                            settings.paletteStyle == PaletteStyle.Cmf -> stringResource(R.string.theme_settings_color_spec_only_2026)
                            else -> stringResource(R.string.theme_settings_color_spec_only_2021)
                        },
                    ) { onSettingsChange(settings.copy(colorSpec = specs[it])) }
                }
            }
        }
    }
}

@Composable
private fun AppThemeMode.displayName(): String = stringResource(
    when (this) {
        AppThemeMode.SYSTEM -> R.string.theme_mode_system
        AppThemeMode.LIGHT -> R.string.theme_mode_light
        AppThemeMode.DARK -> R.string.theme_mode_dark
    },
)
