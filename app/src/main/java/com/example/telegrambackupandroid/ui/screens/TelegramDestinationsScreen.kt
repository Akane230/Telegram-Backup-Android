package com.example.telegrambackupandroid.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.example.telegrambackupandroid.ui.components.NeonAlertDialog
import com.example.telegrambackupandroid.ui.components.NeonButton
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.telegram.TelegramDestination
import com.example.telegrambackupandroid.telegram.TelegramDestinationDraft
import com.example.telegrambackupandroid.telegram.TelegramDestinationsState
import java.util.UUID

@Composable
internal fun TelegramDestinationsScreen(
    state: TelegramDestinationsState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSave: (TelegramDestinationDraft, (Int?) -> Unit) -> Unit
) {
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(modifier = Modifier.fillMaxSize()) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back_to_folders)) }
                Text(stringResource(R.string.telegram_destinations), style = MaterialTheme.typography.headlineMedium)
            }
            when (state) {
                TelegramDestinationsState.Loading -> item { Text(stringResource(R.string.telegram_destinations_loading)) }
                TelegramDestinationsState.Unavailable -> item {
                    Text(
                        stringResource(R.string.telegram_destinations_unavailable),
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.telegram_destinations_retry)) }
                }
                is TelegramDestinationsState.Ready -> {
                    item {
                        Text(stringResource(R.string.telegram_destinations_hint))
                        NeonButton(onClick = { editorId = UUID.randomUUID().toString() }) {
                            Text(stringResource(R.string.telegram_destination_add))
                        }
                    }
                    items(state.items, key = { it.id }) { destination ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text(destination.name, style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.telegram_destination_chat_value, destination.chatId.toString()))
                                TextButton(onClick = { editorId = destination.id }) {
                                    Text(stringResource(R.string.telegram_destination_edit))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state is TelegramDestinationsState.Ready) {
        editorId?.let { id ->
            key(id) {
                DestinationEditor(
                    id = id,
                    initial = state.items.firstOrNull { it.id == id },
                    onDismiss = { editorId = null },
                    onSave = onSave
                )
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

    NeonAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(stringResource(if (initial == null) R.string.telegram_destination_add else R.string.telegram_destination_edit))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
            }
        },
        confirmButton = {
            TextButton(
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
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}
