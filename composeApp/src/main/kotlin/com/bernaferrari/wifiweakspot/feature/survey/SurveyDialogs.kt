package com.bernaferrari.wifiweakspot.feature.survey

import com.bernaferrari.wifiweakspot.core.i18n.strings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
internal fun SurveyNameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable(current) { mutableStateOf(current) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(strings.common.rename) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text(strings.common.nameLabel) }, placeholder = { Text(strings.survey.namePlaceholder) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) { Text(strings.common.save) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.common.cancel) } })
}

