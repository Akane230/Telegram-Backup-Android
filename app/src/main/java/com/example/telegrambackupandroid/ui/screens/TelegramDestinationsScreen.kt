package com.example.telegrambackupandroid.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestinationDraft
import com.example.telegrambackupandroid.telegram.TelegramDestinationsState
import com.example.telegrambackupandroid.ui.components.Caption
import com.example.telegrambackupandroid.ui.components.GroupRow
import com.example.telegrambackupandroid.ui.components.NeonButton
import com.example.telegrambackupandroid.ui.components.NeonTextField
import com.example.telegrambackupandroid.ui.components.Panel
import com.example.telegrambackupandroid.ui.components.RaisedAction
import com.example.telegrambackupandroid.ui.components.ScreenTitle
import com.example.telegrambackupandroid.ui.theme.NeonMono
import java.util.UUID

@Composable
internal fun TelegramDestinationsScreen(
    state: TelegramDestinationsState,
    onRetry: () -> Unit,
    onSave: (TelegramDestinationDraft, (Int?) -> Unit) -> Unit
) {
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    LaunchedEffect(editorId) {
        if (editorId != null) scroll.animateScrollTo(scroll.maxValue)
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        ScreenTitle(stringResource(R.string.telegram_destinations)) {
            if (state is TelegramDestinationsState.Ready) {
                RaisedAction(Icons.Filled.Add, R.string.telegram_destination_add,
                    { editorId = UUID.randomUUID().toString() }, true)
            }
        }
        when (state) {
            TelegramDestinationsState.Loading -> Caption(stringResource(R.string.telegram_destinations_loading))
            TelegramDestinationsState.Unavailable -> {
                Text(stringResource(R.string.telegram_destinations_unavailable), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.telegram_destinations_retry)) }
            }
            is TelegramDestinationsState.Ready -> {
                if (state.items.isEmpty() && editorId == null) Caption(stringResource(R.string.telegram_destinations_hint))
                Column {
                    state.items.forEachIndexed { index, destination ->
                        GroupRow(index == 0, index == state.items.lastIndex, onClick = { editorId = destination.id }) {
                            Column(Modifier.weight(1f)) {
                                Text(destination.name, style = MaterialTheme.typography.titleMedium)
                                Text(destination.chatId.toString(), style = NeonMono, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Filled.Edit, stringResource(R.string.telegram_destination_edit),
                                tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                editorId?.let { id ->
                    key(id) {
                        DestinationEditor(id, state.items.find { it.id == id }, { editorId = null }, onSave)
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationEditor(
    id: String,
    initial: TelegramDestination?,
    onDismiss: () -> Unit,
    onSave: (TelegramDestinationDraft, (Int?) -> Unit) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var chatId by rememberSaveable { mutableStateOf(initial?.chatId?.toString().orEmpty()) }
    // Keep credentials out of saved instance state and never populate the field with the saved token.
    var token by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }

    BackHandler { if (!saving) onDismiss() }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (initial == null) stringResource(R.string.telegram_destination_add)
                else stringResource(R.string.edit_named, initial.name),
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onDismiss, enabled = !saving) {
                Icon(Icons.Filled.Close, stringResource(android.R.string.cancel))
            }
        }
        NeonTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.file_rule_destination)) },
            enabled = !saving,
            singleLine = true
        )
        NeonTextField(
            value = chatId,
            textStyle = NeonMono,
            onValueChange = { chatId = it },
            label = { Text(stringResource(R.string.telegram_destination_chat)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            enabled = !saving,
            singleLine = true
        )
        NeonTextField(
            value = token,
            textStyle = NeonMono,
            onValueChange = { token = it },
            label = { Text(stringResource(R.string.telegram_destination_token)) },
            supportingText = {
                Text(
                    stringResource(
                        if (initial == null) R.string.telegram_destination_token_hint
                        else R.string.telegram_destination_keep_token
                    )
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(),
            enabled = !saving,
            singleLine = true
        )
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        NeonButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = !saving && name.isNotBlank() && chatId.isNotBlank() &&
                (initial != null || token.isNotBlank()),
            onClick = {
                saving = true
                error = null
                onSave(TelegramDestinationDraft(id, name, chatId, token)) { failure ->
                    saving = false
                    error = failure
                    if (failure == null) {
                        token = ""
                        onDismiss()
                    }
                }
            }
        ) { Text(stringResource(R.string.telegram_destination_save)) }
    }
}
