package com.bernaferrari.wifiweakspot.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.bernaferrari.wifiweakspot.core.designsystem.ColorStyle
import com.bernaferrari.wifiweakspot.core.i18n.strings

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorStylePicker(selected: ColorStyle, onSelect: (ColorStyle) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ColorStyle.entries.forEach { style ->
            Row(
                Modifier.clip(MaterialTheme.shapes.small)
                    .selectable(style == selected, role = Role.RadioButton, onClick = { onSelect(style) })
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = style == selected, onClick = null)
                Text(style.label(strings.settings), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
