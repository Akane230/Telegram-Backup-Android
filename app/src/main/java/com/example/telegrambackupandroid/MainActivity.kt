package com.example.telegrambackupandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.ui.theme.TelegramBackupAndroidTheme

class MainActivity : ComponentActivity() {
    private val backupFolders by viewModels<BackupFolders>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TelegramBackupAndroidTheme { BackupHome(backupFolders) } }
    }

    override fun onResume() {
        super.onResume()
        backupFolders.refresh()
    }
}

@Composable
private fun BackupHome(backupFolders: BackupFolders) {
    val folders by backupFolders.folders.collectAsState()
    val error by backupFolders.error.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(backupFolders::add)
    }

    BackupHomeScreen(
        folders = folders,
        error = error?.let { stringResource(it) },
        onAddFolder = { picker.launch(null) },
        onRemoveFolder = { backupFolders.remove(it.uri) }
    )
}

@Composable
private fun BackupHomeScreen(
    folders: List<BackupFolder>?,
    error: String?,
    onAddFolder: () -> Unit,
    onRemoveFolder: (BackupFolder) -> Unit
) {
    Scaffold(modifier = Modifier.fillMaxSize()) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Telegram Backup", style = MaterialTheme.typography.headlineLarge)
                    Text("Choose what to back up from this phone.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Backup not active", style = MaterialTheme.typography.titleMedium)
                        Text("Telegram uploads aren’t connected yet. No files will be sent.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Folders", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).padding(end = 8.dp))
                    Button(onClick = onAddFolder) { Text("Add folder") }
                }
            }
            if (error != null) {
                item { Text(error, color = MaterialTheme.colorScheme.error) }
            }
            if (folders == null) {
                item { Text(stringResource(R.string.loading_folders)) }
            } else if (folders.isEmpty()) {
                item {
                    Text("No folders added. Pick a folder to get started.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(folders.orEmpty(), key = { it.uri.toString() }) { folder ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                        if (!folder.accessible) {
                            Text(
                                stringResource(R.string.folder_unavailable),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        TextButton(onClick = { onRemoveFolder(folder) }) {
                            Text(stringResource(R.string.remove_folder))
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BackupHomePreview() {
    TelegramBackupAndroidTheme { BackupHomeScreen(emptyList(), null, {}, {}) }
}

