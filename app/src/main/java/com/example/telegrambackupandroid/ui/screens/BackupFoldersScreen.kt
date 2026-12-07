package com.example.telegrambackupandroid.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.source.BackupFolder
import com.example.telegrambackupandroid.ui.components.NeonButton

@Composable
internal fun BackupFoldersScreen(
    folders: List<BackupFolder>?,
    error: String?,
    onAddFolder: () -> Unit,
    onRemoveFolder: (BackupFolder) -> Unit,
    onEditRules: (BackupFolder) -> Unit,
    onPreview: (BackupFolder) -> Unit,
    onConfigureDownloads: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) {
                NeonButton(onClick = onAddFolder) { Text(stringResource(R.string.add_folder)) }
            }
        }
        if (error != null) {
            item { Text(error, color = MaterialTheme.colorScheme.error) }
        }
        if (folders == null) {
            item { Text(stringResource(R.string.loading_folders)) }
        } else if (folders.isEmpty()) {
            item {
                Text(stringResource(R.string.folders_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (folders != null && folders.none { it.downloads != null }) {
            item {
                TextButton(onClick = onConfigureDownloads) {
                    Text(stringResource(R.string.downloads_add))
                }
            }
        }
        items(folders.orEmpty(), key = { it.uri.toString() }) { folder ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(folder.name, style = MaterialTheme.typography.titleMedium)
                    folder.downloads?.let { Text(stringResource(it.mode.label)) }
                    if (!folder.accessible) {
                        Text(
                            stringResource(
                                if (folder.downloads == null) R.string.folder_unavailable
                                else R.string.downloads_unavailable
                            ),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (folder.downloads != null) {
                        TextButton(onClick = onConfigureDownloads) {
                            Text(stringResource(R.string.downloads_settings))
                        }
                    }
                    TextButton(onClick = { onEditRules(folder) }) {
                        Text(stringResource(R.string.file_type_rules))
                    }
                    TextButton(onClick = { onPreview(folder) }) {
                        Text(stringResource(R.string.backup_preview))
                    }
                    TextButton(onClick = { onRemoveFolder(folder) }) {
                        Text(stringResource(R.string.remove_folder))
                    }
                }
            }
        }
    }
}

