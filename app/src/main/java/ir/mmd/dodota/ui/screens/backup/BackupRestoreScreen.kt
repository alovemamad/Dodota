package ir.mmd.dodota.ui.screens.backup

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.compose.ui.res.stringResource
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.data.repository.BackupRepository
import ir.mmd.dodota.ui.components.DodotaTextField
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.FeatureToggleCard
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.worker.NightlyBackupWorker
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun BackupRestoreScreen(
    backupRepository: BackupRepository,
    userPreferences: UserPreferences,
    preferencesRepo: UserPreferencesRepository,
    onBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    var restoreJsonText by remember { mutableStateOf("") }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf<File?>(null) }
    var showRestoreConfirmDialog by remember { mutableStateOf<File?>(null) }
    var backupFiles by remember { mutableStateOf(backupRepository.listBackupFiles()) }
    var lastSavedFile by remember { mutableStateOf<File?>(null) }

    fun refreshFileList() {
        backupFiles = backupRepository.listBackupFiles()
    }

    // System file picker to pick JSON backup (OpenDocument allows picking any file format across phone storage)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            coroutineScope.launch {
                try {
                    val content = context.contentResolver.openInputStream(it)?.bufferedReader()?.use { reader ->
                        reader.readText()
                    } ?: ""
                    val result = backupRepository.restoreFromJson(content)
                    result.onSuccess { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        refreshFileList()
                    }.onFailure { err ->
                        Log.e("BackupRestoreScreen", "JSON restore failed", err)
                        Toast.makeText(context, context.getString(R.string.backup_restore_err_toast, err.message ?: ""), Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Log.e("BackupRestoreScreen", "Failed reading backup file URI", e)
                    Toast.makeText(context, context.getString(R.string.backup_read_err_toast, e.message ?: ""), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.backup_title),
                onBackClick = onBack
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Security Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.backup_privacy_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.backup_privacy_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }

            // Automatic Nightly Backup with WorkManager
            item {
                FeatureToggleCard(
                    icon = Icons.Default.Backup,
                    title = stringResource(R.string.backup_auto_title),
                    description = if (userPreferences.lastBackupMillis > 0)
                        stringResource(R.string.backup_auto_last, PersianDateHelper.formatToPersianDate(userPreferences.lastBackupMillis))
                    else stringResource(
                        R.string.backup_auto_default,
                        PersianNumberFormatter.formatDigits(3, userPreferences.currency)
                    ),
                    isChecked = userPreferences.isAutoBackupEnabled,
                    onCheckedChange = { enabled ->
                        coroutineScope.launch {
                            preferencesRepo.setAutoBackupEnabled(enabled)
                            if (enabled) {
                                NightlyBackupWorker.schedule(context)
                                Toast.makeText(context, context.getString(R.string.backup_auto_enabled_toast), Toast.LENGTH_SHORT).show()
                            } else {
                                NightlyBackupWorker.cancel(context)
                                Toast.makeText(context, context.getString(R.string.backup_auto_disabled_toast), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }

            // Export to File Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.backup_export_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.backup_export_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    try {
                                        val file = backupRepository.saveBackupToFile()
                                        lastSavedFile = file
                                        refreshFileList()
                                        preferencesRepo.updateLastBackupTime(System.currentTimeMillis())
                                        Toast.makeText(context, context.getString(R.string.backup_saved_toast, file.name), Toast.LENGTH_LONG).show()
                                    } catch (e: Exception) {
                                        Log.e("BackupRestoreScreen", "Manual backup creation failed", e)
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.backup_create_err_toast, e.localizedMessage ?: context.getString(R.string.common_unknown)),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.backup_create_btn))
                        }

                        if (lastSavedFile != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FilledTonalButton(
                                onClick = {
                                    lastSavedFile?.let { file ->
                                        shareBackupFileSafely(context, file)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.backup_share_last_btn))
                            }
                        }
                    }
                }
            }

            // Restore from File Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.backup_restore_card_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.backup_restore_card_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    filePickerLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.backup_pick_file_btn))
                            }

                            OutlinedButton(
                                onClick = { showRestoreDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.backup_paste_text_btn))
                            }
                        }
                    }
                }
            }

            // Existing Backup Files in MyFinanceBackup folder
            item {
                Text(
                    text = stringResource(
                        R.string.backup_files_header,
                        PersianNumberFormatter.formatDigits(backupFiles.size, userPreferences.currency)
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (backupFiles.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.backup_files_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(backupFiles) { file ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = PersianNumberFormatter.formatDigits(file.name, userPreferences.currency),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val sizeKbNum = PersianNumberFormatter.formatDigits(
                                    (file.length() / 1024.0).let { String.format(java.util.Locale.US, "%.1f", it) },
                                    userPreferences.currency
                                )
                                val sizeKb = stringResource(R.string.backup_file_size_kb, sizeKbNum)
                                Text(
                                    text = stringResource(
                                        R.string.backup_file_meta,
                                        PersianDateHelper.formatToPersianDate(file.lastModified()),
                                        sizeKb
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { shareBackupFileSafely(context, file) }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.common_share), tint = MaterialTheme.colorScheme.primary)
                                }

                                IconButton(
                                    onClick = { showRestoreConfirmDialog = file }
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = stringResource(R.string.common_restore), tint = MaterialTheme.colorScheme.primary)
                                }

                                IconButton(
                                    onClick = { showDeleteConfirmDialog = file }
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.common_delete), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirm Restore Dialog
    showRestoreConfirmDialog?.let { file ->
        AlertDialog(
            onDismissRequest = { showRestoreConfirmDialog = null },
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = {
                Text(stringResource(R.string.backup_restore_confirm_desc, file.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val result = backupRepository.restoreFromFile(file)
                            result.onSuccess { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                showRestoreConfirmDialog = null
                                refreshFileList()
                            }.onFailure { err ->
                                Toast.makeText(context, context.getString(R.string.backup_restore_err_toast, err.message ?: ""), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.backup_restore_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmDialog = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Confirm Delete Dialog
    showDeleteConfirmDialog?.let { file ->
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = null },
            title = { Text(stringResource(R.string.backup_delete_confirm_title)) },
            text = {
                Text(stringResource(R.string.backup_delete_confirm_desc, file.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            backupRepository.deleteBackupFile(file)
                            showDeleteConfirmDialog = null
                            refreshFileList()
                            Toast.makeText(context, context.getString(R.string.backup_file_deleted_toast), Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // Paste text JSON restore dialog
    if (showRestoreDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text(stringResource(R.string.backup_paste_dialog_title)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.backup_paste_dialog_prompt),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    DodotaTextField(
                        value = restoreJsonText,
                        onValueChange = { restoreJsonText = it },
                        label = stringResource(R.string.backup_paste_field_label),
                        leadingIcon = Icons.Default.ContentPaste,
                        singleLine = false,
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val result = backupRepository.restoreFromJson(restoreJsonText)
                            result.onSuccess { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                showRestoreDialog = false
                                restoreJsonText = ""
                                refreshFileList()
                            }.onFailure { err ->
                                Toast.makeText(context, context.getString(R.string.backup_restore_err_toast, err.message ?: ""), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.backup_paste_start_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

private fun shareBackupFileSafely(context: android.content.Context, file: File) {
    try {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.backup_share_subject))
            putExtra(Intent.EXTRA_TEXT, context.getString(R.string.backup_share_text, file.name))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, context.getString(R.string.backup_share_chooser)).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    } catch (e: Exception) {
        Log.e("BackupRestoreScreen", "Failed sharing backup file ${file.absolutePath}", e)
        Toast.makeText(context, context.getString(R.string.backup_share_err_toast, e.localizedMessage ?: ""), Toast.LENGTH_SHORT).show()
    }
}

