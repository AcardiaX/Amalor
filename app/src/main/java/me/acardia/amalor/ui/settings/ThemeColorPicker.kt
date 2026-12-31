package me.acardia.amalor.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.acardia.amalor.AppThemeSettings
import me.acardia.amalor.ui.theme.LocalAmalorDarkTheme
import me.acardia.amalor.ui.theme.ThemeSeed
import me.acardia.amalor.ui.theme.rememberThemeScheme

@Composable
internal fun ThemeColorPicker(settings: AppThemeSettings, shape: Shape, onSelect: (ThemeSeed) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceBright, shape)
            .selectableGroup().padding(8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        maxItemsInEachRow = 6,
    ) {
        ThemeSeed.entries.forEach { seed ->
            val selected = seed == settings.seed
            val scheme = rememberThemeScheme(seed.color, LocalAmalorDarkTheme.current, settings.paletteStyle, settings.colorSpec)
            val primary = scheme?.primary ?: seed.color
            Column(
                Modifier.width(80.dp).clip(MaterialTheme.shapes.medium)
                    .selectable(selected, role = Role.RadioButton) { onSelect(seed) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(64.dp).background(primary.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .padding(8.dp).drawBehind {
                            if (scheme != null) {
                                drawArc(scheme.primaryContainer, 180f, 180f, true)
                                drawArc(scheme.secondaryContainer, 0f, 90f, true)
                                drawArc(scheme.tertiaryContainer, 90f, 90f, true)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(26.dp).background(primary, CircleShape), contentAlignment = Alignment.Center) {
                        if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = scheme?.onPrimary ?: androidx.compose.ui.graphics.Color.White)
                    }
                }
                Text(
                    stringResource(seed.label), Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
