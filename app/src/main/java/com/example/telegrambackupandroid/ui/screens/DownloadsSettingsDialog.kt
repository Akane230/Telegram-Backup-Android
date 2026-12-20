package com.example.telegrambackupandroid.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.telegrambackupandroid.ui.components.Caption
import com.example.telegrambackupandroid.ui.components.NeonButton
import com.example.telegrambackupandroid.ui.components.NeonPanel
import com.example.telegrambackupandroid.ui.components.RaisedAction
import com.example.telegrambackupandroid.ui.components.ScreenTitle
import com.example.telegrambackupandroid.ui.components.insetFace

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadsSettingsDialog(
    initial: DownloadsMode?,
    onPickFolder: () -> Unit,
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

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !saving }
        ),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ScreenTitle(stringResource(if (initial == null) R.string.downloads_add else R.string.downloads_settings),
                stringResource(R.string.downloads_required)) {
                RaisedAction(Icons.Filled.Close, android.R.string.cancel, onDismiss, true, enabled = !saving)
            }
            if (!hasPermission) Caption(stringResource(R.string.downloads_permission_explanation))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DownloadsMode.entries.forEach { option ->
                    val selected = mode == option
                    val row: @Composable () -> Unit = {
                        Row(
                            Modifier.fillMaxWidth().selectable(selected, !saving, Role.RadioButton) { mode = option }.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(option.label), style = MaterialTheme.typography.titleSmall)
                                Caption(stringResource(if (option == DownloadsMode.NEW_ONLY) R.string.downloads_new_hint
                                    else R.string.downloads_include_hint))
                            }
                            RadioButton(selected, onClick = null, enabled = !saving)
                        }
                    }
                    if (selected) {
                        Surface(Modifier.insetFace(16.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary), content = row)
                    } else NeonPanel(radius = 16.dp, content = row)
                }
            }
            if (saving) Text(stringResource(R.string.downloads_saving))
            error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (hasPermission) {
                NeonButton(modifier = Modifier.fillMaxWidth(),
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
                NeonButton(modifier = Modifier.fillMaxWidth(), onClick = {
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
            if (initial == null) {
                RaisedAction(null, R.string.use_folder_picker, onPickFolder,
                    modifier = Modifier.fillMaxWidth(), enabled = !saving)
            }
        }
    }
}

internal val DownloadsMode.label: Int
    get() = when (this) {
        DownloadsMode.NEW_ONLY -> R.string.downloads_new_only
        DownloadsMode.INCLUDE_EXISTING -> R.string.downloads_include_existing
    }
