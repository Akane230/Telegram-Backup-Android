package com.example.telegrambackupandroid.ui.screens

import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Surface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import com.example.telegrambackupandroid.ui.components.insetFace
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.backup.FileType
import com.example.telegrambackupandroid.backup.FileTypeRule
import com.example.telegrambackupandroid.backup.parseExtensions
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.telegram.findDestination
import com.example.telegrambackupandroid.ui.components.Caption
import com.example.telegrambackupandroid.ui.components.GroupRow
import com.example.telegrambackupandroid.ui.components.NeonButton
import com.example.telegrambackupandroid.ui.components.NeonRaisedIcon
import com.example.telegrambackupandroid.ui.components.NeonStatusChip
import com.example.telegrambackupandroid.ui.components.NeonTextField
import com.example.telegrambackupandroid.ui.components.Panel
import com.example.telegrambackupandroid.ui.components.RaisedAction
import com.example.telegrambackupandroid.ui.components.ScreenTitle
import com.example.telegrambackupandroid.ui.components.Segments
import com.example.telegrambackupandroid.ui.components.StatusTone
import com.example.telegrambackupandroid.ui.theme.NeonMono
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

    val scroll = rememberScrollState()
    LaunchedEffect(editorId) {
        if (editorId != null) scroll.animateScrollTo(scroll.maxValue)
    }
    Scaffold { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).imePadding().verticalScroll(scroll).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            ScreenTitle(stringResource(R.string.file_type_rules), back = onBack) {
                RaisedAction(Icons.Filled.Add, R.string.file_rule_add, { editorId = UUID.randomUUID().toString() })
            }
            Column {
                Text(stringResource(R.string.matching), style = MaterialTheme.typography.titleSmall)
                Caption(stringResource(R.string.file_rule_precedence))
            }
            if (removeFailed) Text(stringResource(R.string.file_rule_remove_error), color = MaterialTheme.colorScheme.error)
            if (folder.rules.isEmpty()) Caption(stringResource(R.string.file_rules_empty))
            Column {
                folder.rules.forEachIndexed { index, rule ->
                    GroupRow(index == 0, index == folder.rules.lastIndex, onClick = { editorId = rule.id }) {
                        NeonRaisedIcon(44.dp) {
                            Icon(Icons.Filled.Edit, stringResource(R.string.file_rule_edit), Modifier.size(20.dp))
                        }
                        val target = rule.findDestination(destinations)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.numbered_rule, index + 1, rule.matcherLabel()),
                                style = MaterialTheme.typography.titleSmall)
                            Caption(target?.name ?: rule.destination ?: stringResource(R.string.file_rule_skip))
                        }
                        when {
                            rule.destination == null -> NeonStatusChip(stringResource(R.string.file_rule_skip),
                                StatusTone.NEUTRAL, iconOverride = Icons.Filled.SkipNext)
                            target != null -> NeonStatusChip(stringResource(R.string.file_rule_send),
                                StatusTone.SUCCESS, iconOverride = Icons.AutoMirrored.Filled.Send)
                            else -> NeonStatusChip(stringResource(R.string.needs_link),
                                StatusTone.WARNING, iconOverride = Icons.Filled.LinkOff)
                        }
                    }
                }
            }
            editorId?.let { id ->
                key(id) {
                    val initial = folder.rules.find { it.id == id }
                    FileTypeRuleEditor(id, initial, destinations, { editorId = null }, onSave)
                    if (initial != null) {
                        TextButton(onClick = {
                            onRemove(initial) { removed ->
                                removeFailed = !removed
                                if (removed) editorId = null
                            }
                        }) { Text(stringResource(R.string.file_rule_remove), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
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

    BackHandler { if (!saving) onDismiss() }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !saving) { showTypes = true }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(type.label), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.file_rule_file_type))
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
            IconButton(onClick = onDismiss, enabled = !saving) {
                Icon(Icons.Filled.Close, stringResource(android.R.string.cancel))
            }
        }
        if (type == FileType.EXTENSIONS) {
            NeonTextField(
                value = extensions,
                textStyle = NeonMono,
                onValueChange = { extensions = it },
                label = { Text(stringResource(R.string.extension_list)) },
                isError = extensions.isNotBlank() && parsedExtensions == null,
                singleLine = true,
                enabled = !saving
            )
        }
        if (type == FileType.EXTENSIONS && extensions.isNotBlank() && parsedExtensions == null) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Error, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.invalid_extension), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Segments(
            listOf(R.string.file_rule_skip to Icons.Filled.SkipNext, R.string.file_rule_send to Icons.AutoMirrored.Filled.Send),
            if (send) 1 else 0, !saving
        ) { send = it == 1 }
        if (send) {
            Box {
                Row(
                    Modifier.fillMaxWidth().insetFace(16.dp)
                        .clickable(enabled = destinations.isNotEmpty() && !saving) { showDestinations = true }
                        .heightIn(min = 48.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(selectedDestination?.name ?: stringResource(R.string.telegram_destination_choose),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.destination_label))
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
        NeonButton(
            modifier = Modifier.fillMaxWidth(),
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
    }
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
