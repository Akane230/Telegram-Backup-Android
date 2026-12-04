package com.example.telegrambackupandroid

import android.content.Intent
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.ui.theme.TelegramBackupAndroidTheme

private data class BackupFolder(val id: String, val name: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TelegramBackupAndroidTheme { BackupHome() } }
    }
}

@Composable
private fun BackupHome() {
    val context = LocalContext.current
    val resolver = context.contentResolver
    fun readFolders(): List<BackupFolder> =
        resolver.persistedUriPermissions.filter { it.isReadPermission }.map { permission ->
            val uri = permission.uri
            val fallback = runCatching {
                DocumentsContract.getTreeDocumentId(uri).substringAfter(':').substringAfterLast('/')
            }.getOrNull().orEmpty().ifBlank { "Selected folder" }
            val name = runCatching {
                val document = DocumentsContract.buildDocumentUriUsingTree(
                    uri, DocumentsContract.getTreeDocumentId(uri)
                )
                resolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
            BackupFolder(uri.toString(), name)
        }.sortedBy { it.name.lowercase() }

    var folders by remember { mutableStateOf(readFolders()) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            error = try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                folders = readFolders()
                null
            } catch (_: SecurityException) {
                "Couldn’t save access to this folder. Choose a different folder."
            }
        }
    }

    BackupHomeScreen(folders, error) { picker.launch(null) }
}

@Composable
private fun BackupHomeScreen(
    folders: List<BackupFolder>,
    error: String?,
    onAddFolder: () -> Unit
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
            if (folders.isEmpty()) {
                item {
                    Text("No folders added. Pick a folder to get started.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(folders, key = { it.id }) { folder ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                        Text("No backup rules yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BackupHomePreview() {
    TelegramBackupAndroidTheme { BackupHomeScreen(emptyList(), null) {} }
}

