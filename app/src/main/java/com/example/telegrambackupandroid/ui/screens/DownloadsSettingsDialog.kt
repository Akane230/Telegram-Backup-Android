package com.example.telegrambackupandroid.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import com.example.telegrambackupandroid.ui.components.NeonAlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.telegrambackupandroid.R
import com.example.telegrambackupandroid.source.DownloadsMode
import com.example.telegrambackupandroid.source.DownloadsSource

@Composable
internal fun DownloadsSettingsDialog(
    initial: DownloadsMode?,
    onDismiss: () -> Unit,
    onSave: (DownloadsMode, (Int?) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val source = remember { DownloadsSource() }
    var hasPermission by remember { mutableStateOf(source.hasPermission()) }
    var mode by rememberSaveable { mutableStateOf(initial ?: DownloadsMode.NEW_ONLY) }
    var saving by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    val permissionSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        hasPermission = source.hasPermission()
        error = if (hasPermission) null else R.string.downloads_permission_declined
    }

    NeonAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(stringResource(if (initial == null) R.string.downloads_add else R.string.downloads_settings))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!hasPermission) {
                    Text(stringResource(R.string.downloads_permission_explanation))
                } else {
                    Column(Modifier.selectableGroup()) {
                        DownloadsMode.entries.forEach { option ->
                            Row(
                                modifier = Modifier.fillMaxWidth().selectable(
                                    selected = mode == option,
                                    role = Role.RadioButton,
                                    enabled = !saving,
                                    onClick = { mode = option }
                                ).padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = mode == option, onClick = null, enabled = !saving)
                                Column {
                                    Text(stringResource(option.label), style = MaterialTheme.typography.titleSmall)
                                    val description = if (option == DownloadsMode.NEW_ONLY) R.string.downloads_new_hint
                                        else R.string.downloads_include_hint
                                    Text(stringResource(description), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
                if (saving) Text(stringResource(R.string.downloads_saving))
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (hasPermission) {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        if (!source.hasPermission()) {
                            hasPermission = false
                            error = R.string.downloads_permission_declined
                        } else {
                            saving = true
                            error = null
                            onSave(mode) { failure ->
                                saving = false
                                error = failure
                                if (failure == null) onDismiss()
                            }
                        }
                    }
                ) { Text(stringResource(if (initial == null) R.string.downloads_add else R.string.downloads_save)) }
            } else {
                TextButton(onClick = {
                    error = null
                    try {
                        permissionSettings.launch(
                            Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.fromParts("package", context.packageName, null)
                            )
                        )
                    } catch (_: ActivityNotFoundException) {
                        try {
                            permissionSettings.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                        } catch (_: ActivityNotFoundException) {
                            error = R.string.downloads_open_settings_error
                        }
                    }
                }) { Text(stringResource(R.string.downloads_open_settings)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

internal val DownloadsMode.label: Int
    get() = when (this) {
        DownloadsMode.NEW_ONLY -> R.string.downloads_new_only
        DownloadsMode.INCLUDE_EXISTING -> R.string.downloads_include_existing
    }
