package com.example.telegrambackupandroid.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.telegrambackupandroid.ui.components.NeonAlertDialog
import com.example.telegrambackupandroid.ui.components.NeonButton
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.example.telegrambackupandroid.ui.components.NeonChoiceChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.example.telegrambackupandroid.ui.components.NeonTextField
import com.example.telegrambackupandroid.ui.theme.NeonMono
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.backup.FileType
import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.backup.parseExtensions
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.telegram.findDestination
import com.example.telegrambackupandroid.telegram.TelegramDestination
import java.util.UUID

@Composable
internal fun FileTypeRulesScreen(
    folder: BackupFolder,
    destinations: List<TelegramDestination>,
    onBack: () -> Unit,
    onSave: (FileTypeRule, (Boolean) -> Unit) -> Unit,
    onRemove: (FileTypeRule, (Boolean) -> Unit) -> Unit
) {
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var removeFailed by rememberSaveable { mutableStateOf(false) }

    Scaffold(modifier = Modifier.fillMaxSize()) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back_to_folders)) }
                Text(stringResource(R.string.file_type_rules), style = MaterialTheme.typography.headlineMedium)
                Text(folder.name, style = MaterialTheme.typography.titleMedium)
            }
            item {
                Text(
                    stringResource(R.string.file_rule_precedence),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                NeonButton(onClick = { editorId = UUID.randomUUID().toString() }) {
                    Text(stringResource(R.string.file_rule_add))
                }
            }
            if (removeFailed) {
                item {
                    Text(stringResource(R.string.file_rule_remove_error), color = MaterialTheme.colorScheme.error)
                }
            }
            if (folder.rules.isEmpty()) {
                item { Text(stringResource(R.string.file_rules_empty)) }
            }
            items(folder.rules, key = { it.id }) { rule ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(rule.matcherLabel(), style = MaterialTheme.typography.titleMedium)
                        val configured = rule.findDestination(destinations)
                        val label = rule.destination
                        when {
                            label == null -> Text(stringResource(R.string.file_rule_skip))
                            configured != null -> Text(stringResource(R.string.file_rule_send_to, configured.name))
                            else -> Text(
                                stringResource(R.string.telegram_destination_missing, label),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { editorId = rule.id }) {
                                Text(stringResource(R.string.file_rule_edit))
                            }
                            TextButton(onClick = { onRemove(rule) { removeFailed = !it } }) {
                                Text(stringResource(R.string.file_rule_remove))
                            }
                        }
                    }
                }
            }
        }
    }

    editorId?.let { id ->
        key(id) {
            FileTypeRuleEditor(
                id = id,
                initial = folder.rules.firstOrNull { it.id == id },
                destinations = destinations,
                onDismiss = { editorId = null },
                onSave = onSave
            )
        }
    }
}

@Composable
private fun FileTypeRuleEditor(
    id: String,
    initial: FileTypeRule?,
    destinations: List<TelegramDestination>,
    onDismiss: () -> Unit,
    onSave: (FileTypeRule, (Boolean) -> Unit) -> Unit
) {
    var type by rememberSaveable { mutableStateOf(initial?.type ?: FileType.IMAGES) }
    var extensions by rememberSaveable {
        mutableStateOf(initial?.extensions.orEmpty().joinToString(", ") { ".$it" })
    }
    var send by rememberSaveable { mutableStateOf(initial?.destination != null) }
    var destinationId by rememberSaveable { mutableStateOf(initial?.destinationId) }
    var showTypes by remember { mutableStateOf(false) }
    var showDestinations by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by rememberSaveable { mutableStateOf(false) }
    val parsedExtensions = if (type == FileType.EXTENSIONS) parseExtensions(extensions) else emptyList()
    val selectedDestination = destinations.firstOrNull { it.id == destinationId }

    NeonAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(stringResource(if (initial == null) R.string.file_rule_add else R.string.file_rule_edit))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.file_rule_file_type))
                Box {
                    OutlinedButton(onClick = { showTypes = true }, enabled = !saving) {
                        Text(stringResource(type.label))
                    }
                    DropdownMenu(expanded = showTypes, onDismissRequest = { showTypes = false }) {
                        FileType.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.label)) },
                                onClick = {
                                    type = option
                                    showTypes = false
                                }
                            )
                        }
                    }
                }
                if (type == FileType.EXTENSIONS) {
                    NeonTextField(
                        value = extensions,
                        textStyle = NeonMono,
                        onValueChange = { extensions = it },
                        label = { Text(stringResource(R.string.file_rule_extensions)) },
                        supportingText = { Text(stringResource(R.string.file_rule_extension_example)) },
                        isError = extensions.isNotBlank() && parsedExtensions == null,
                        singleLine = true,
                        enabled = !saving
                    )
                }
                Text(stringResource(R.string.file_rule_action))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonChoiceChip(
                        selected = !send,
                        onClick = { send = false },
                        label = { Text(stringResource(R.string.file_rule_skip)) },
                        enabled = !saving
                    )
                    NeonChoiceChip(
                        selected = send,
                        onClick = { send = true },
                        label = { Text(stringResource(R.string.file_rule_send)) },
                        enabled = !saving
                    )
                }
                if (send) {
                    Box {
                        OutlinedButton(
                            onClick = { showDestinations = true },
                            enabled = destinations.isNotEmpty() && !saving
                        ) {
                            Text(selectedDestination?.name ?: stringResource(R.string.telegram_destination_choose))
                        }
                        DropdownMenu(expanded = showDestinations, onDismissRequest = { showDestinations = false }) {
                            destinations.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.name) },
                                    onClick = {
                                        destinationId = option.id
                                        showDestinations = false
                                    }
                                )
                            }
                        }
                    }
                    if (destinations.isEmpty()) {
                        Text(stringResource(R.string.telegram_destination_create_first))
                    } else if (selectedDestination == null && initial?.destination != null) {
                        Text(stringResource(R.string.telegram_destination_missing, initial.destination))
                    }
                }
                if (saveFailed) {
                    Text(stringResource(R.string.file_rule_save_error), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && parsedExtensions != null && (!send || selectedDestination != null),
                onClick = {
                    saving = true
                    saveFailed = false
                    val destination = selectedDestination.takeIf { send }
                    val rule = FileTypeRule(id, type, parsedExtensions.orEmpty(), destination?.name, destination?.id)
                    onSave(rule) { saved ->
                        saving = false
                        if (saved) onDismiss() else saveFailed = true
                    }
                }
            ) { Text(stringResource(R.string.file_rule_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

@Composable
internal fun FileTypeRule.matcherLabel(): String =
    if (type == FileType.EXTENSIONS) extensions.joinToString(", ") { ".$it" }
    else stringResource(type.label)

private val FileType.label: Int
    get() = when (this) {
        FileType.IMAGES -> R.string.file_rule_images
        FileType.AUDIO -> R.string.file_rule_audio
        FileType.VIDEO -> R.string.file_rule_video
        FileType.EXTENSIONS -> R.string.file_rule_extensions
    }
