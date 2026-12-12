package ir.mmd.dodota.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.DodotaTextField
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.FeatureToggleCard
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.util.SecurityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SecuritySettingsScreen(
    userPreferences: UserPreferences,
    preferencesRepo: UserPreferencesRepository,
    onBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    var showSetPinDialog by remember { mutableStateOf(false) }
    var generatedRecoveryCode by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.sec_title),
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
            item {
                FeatureToggleCard(
                    icon = Icons.Default.Lock,
                    title = stringResource(R.string.sec_enable_pin_title),
                    description = if (userPreferences.isPinEnabled) {
                        stringResource(
                            R.string.sec_pin_active_desc,
                            PersianNumberFormatter.formatDigits(4, userPreferences.currency),
                            PersianNumberFormatter.formatDigits(6, userPreferences.currency)
                        )
                    } else {
                        stringResource(R.string.sec_pin_inactive_desc)
                    },
                    isChecked = userPreferences.isPinEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            showSetPinDialog = true
                        } else {
                            coroutineScope.launch {
                                preferencesRepo.disablePin()
                                Toast.makeText(context, context.getString(R.string.sec_pin_disabled_toast), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }

            if (userPreferences.isPinEnabled) {
                item {
                    FeatureToggleCard(
                        icon = Icons.Default.Fingerprint,
                        title = stringResource(R.string.sec_bio_title),
                        description = stringResource(R.string.sec_bio_desc),
                        isChecked = userPreferences.isBiometricEnabled,
                        onCheckedChange = { enabled ->
                            coroutineScope.launch {
                                preferencesRepo.setBiometricEnabled(enabled)
                            }
                        }
                    )
                }

                item {
                    GlassCard(
                        shape = RoundedCornerShape(18.dp),
                        elevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.sec_manage_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.sec_manage_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = dodotaMutedTextColor()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showSetPinDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("security_change_pin_button")
                                ) {
                                    Text(stringResource(R.string.sec_change_pin_btn))
                                }

                                OutlinedButton(
                                    onClick = {
                                        val newCode = SecurityHelper.generateRecoveryCode()
                                        coroutineScope.launch {
                                            val hashed = withContext(Dispatchers.Default) {
                                                SecurityHelper.hashRecoveryCode(newCode)
                                            }
                                            preferencesRepo.updateRecoveryCode(hashed)
                                            generatedRecoveryCode = newCode
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("security_regenerate_recovery_button")
                                ) {
                                    Text(stringResource(R.string.sec_new_recovery_btn))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSetPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        var confirmPinInput by remember { mutableStateOf("") }
        var isSaving by remember { mutableStateOf(false) }

        DodotaAlertDialog(
            onDismissRequest = { if (!isSaving) showSetPinDialog = false },
            title = {
                Text(
                    stringResource(
                        R.string.sec_dialog_set_pin_title,
                        PersianNumberFormatter.formatDigits(4, userPreferences.currency),
                        PersianNumberFormatter.formatDigits(6, userPreferences.currency)
                    ),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DodotaTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6) pinInput = PersianNumberFormatter.toEnglishDigits(it).filter { c -> c.isDigit() } },
                        label = stringResource(R.string.sec_pin_new_label),
                        leadingIcon = Icons.Default.Lock,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    DodotaTextField(
                        value = confirmPinInput,
                        onValueChange = { if (it.length <= 6) confirmPinInput = PersianNumberFormatter.toEnglishDigits(it).filter { c -> c.isDigit() } },
                        label = stringResource(R.string.sec_pin_confirm_label),
                        leadingIcon = Icons.Default.VpnKey,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    onClick = {
                        if (pinInput.length < 4) {
                            Toast.makeText(
                                context,
                                context.getString(
                                    R.string.sec_err_pin_short,
                                    PersianNumberFormatter.formatDigits(4, userPreferences.currency)
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        if (pinInput != confirmPinInput) {
                            Toast.makeText(context, context.getString(R.string.sec_err_pin_mismatch), Toast.LENGTH_SHORT).show()
                            return@Button
                        }

                        val recoveryCode = SecurityHelper.generateRecoveryCode()
                        isSaving = true
                        coroutineScope.launch {
                            withContext(Dispatchers.Default) {
                                preferencesRepo.setPin(pinInput, recoveryCode)
                            }
                            generatedRecoveryCode = recoveryCode
                            isSaving = false
                            showSetPinDialog = false
                        }
                    }
                ) {
                    Text(stringResource(R.string.sec_confirm_pin_btn))
                }
            },
            dismissButton = {
                TextButton(enabled = !isSaving, onClick = { showSetPinDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (generatedRecoveryCode != null) {
        DodotaAlertDialog(
            onDismissRequest = { generatedRecoveryCode = null },
            title = { Text(stringResource(R.string.sec_recovery_dialog_title)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.sec_recovery_dialog_desc),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = generatedRecoveryCode!!,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (Glass.active) Glass.colors.tint else MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = android.content.ClipData.newPlainText("Recovery Code", generatedRecoveryCode)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, context.getString(R.string.sec_recovery_copied_toast), Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.sec_recovery_copy_btn))
                    }
                }
            },
            confirmButton = {
                Button(onClick = { generatedRecoveryCode = null }) {
                    Text(stringResource(R.string.sec_recovery_done_btn))
                }
            }
        )
    }
}
