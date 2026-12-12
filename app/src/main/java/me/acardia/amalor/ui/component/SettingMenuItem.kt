package me.acardia.amalor.ui.component

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource

/** A setting row that opens the shared choice dialog and shows the current value as its summary. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingMenuItem(
    title: String,
    description: String,
    icon: ImageVector? = null,
    iconRes: Int? = null,
    values: List<String>,
    selected: Int,
    shape: Shape,
    enabled: Boolean = true,
    disabledDescription: String? = null,
    onSelected: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    BaseWidget(
        title = title,
        description = disabledDescription ?: description,
        icon = iconRes?.let { painterResource(it) },
        iconVector = icon,
        shape = shape,
        enabled = enabled,
        onClick = if (enabled) ({ expanded = true }) else null,
    )
    LaunchedEffect(enabled) { if (!enabled) expanded = false }
    if (expanded && enabled) SelectionDialog(
        title = title,
        values = values,
        selected = selected,
        onDismiss = { expanded = false },
        onSelect = onSelected,
    )
}
