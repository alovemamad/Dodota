package ir.mmd.dodota.ui.screens.onboarding

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.AccountEntity
import ir.mmd.dodota.data.model.AccountType
import ir.mmd.dodota.data.model.AppCurrency
import ir.mmd.dodota.data.model.AppThemeMode
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.DodotaTextField
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.PersianAmountInput
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.util.SecurityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OnboardingScreen(
    repository: DodotaRepository,
    preferencesRepo: UserPreferencesRepository,
    onFinished: () -> Unit
) {
    var step by remember { mutableIntStateOf(1) } // Steps 1 to 5
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    // State collected across steps
    var selectedCurrency by remember { mutableStateOf(AppCurrency.TOMAN) }
    var useEnglishDigits by remember { mutableStateOf(false) }
    var selectedTheme by remember { mutableStateOf(AppThemeMode.VIP_RED) }
    var accountName by remember { mutableStateOf(context.getString(R.string.onboarding_default_acc_name)) }
    var selectedAccountType by remember { mutableStateOf(AccountType.BANK_CARD) }
    var initialBalanceText by remember { mutableStateOf("") }
    var enableAppLock by remember { mutableStateOf(false) }
    var pinText by remember { mutableStateOf("") }
    var confirmPinText by remember { mutableStateOf("") }
    var generatedRecoveryCode by remember { mutableStateOf(SecurityHelper.generateRecoveryCode()) }
    var enableBiometric by remember { mutableStateOf(false) }
    var enableWeeklyBackup by remember { mutableStateOf(true) }

    // Keep global digit language in sync immediately when user changes currency or digit language
    LaunchedEffect(selectedCurrency) {
        useEnglishDigits = selectedCurrency.isEnglishDigits
        PersianNumberFormatter.globalUseEnglishDigits = selectedCurrency.isEnglishDigits
        preferencesRepo.setCurrency(selectedCurrency)
    }

    val updateDigitLanguage: (Boolean) -> Unit = { english ->
        useEnglishDigits = english
        PersianNumberFormatter.globalUseEnglishDigits = english
        selectedCurrency = when {
            english && (selectedCurrency == AppCurrency.TOMAN || selectedCurrency == AppCurrency.TOMAN_ENGLISH) -> AppCurrency.TOMAN_ENGLISH
            english && (selectedCurrency == AppCurrency.RIAL || selectedCurrency == AppCurrency.RIAL_ENGLISH) -> AppCurrency.RIAL_ENGLISH
            !english && (selectedCurrency == AppCurrency.TOMAN || selectedCurrency == AppCurrency.TOMAN_ENGLISH) -> AppCurrency.TOMAN
            else -> AppCurrency.RIAL
        }
    }

    val completeFast = {
        coroutineScope.launch {
            PersianNumberFormatter.globalUseEnglishDigits = selectedCurrency.isEnglishDigits
            preferencesRepo.setCurrency(selectedCurrency)
            preferencesRepo.setThemeMode(selectedTheme)
            val balance = PersianNumberFormatter.parseAmount(initialBalanceText)
            repository.insertAccount(
                AccountEntity(
                    name = accountName.ifBlank { context.getString(R.string.onboarding_default_acc_name) },
                    type = selectedAccountType,
                    balance = balance,
                    bankName = context.getString(R.string.onboarding_default_bank_name)
                )
            )
            preferencesRepo.setOnboardingCompleted(true)
            onFinished()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = glassPageContainerColor(),
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header with Skip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.onboarding_step_progress,
                        PersianNumberFormatter.formatDigits(step, useEnglishDigits),
                        PersianNumberFormatter.formatDigits(5, useEnglishDigits)
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { completeFast() }) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            }

            // Top Progress Indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                (1..5).forEach { i ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(6.dp)
                            .weight(1f)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (i <= step) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                    )
                }
            }

            // Step Content Animated
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    fadeIn() + slideInHorizontally { width -> if (targetState > initialState) width else -width } togetherWith
                            fadeOut() + slideOutHorizontally { width -> if (targetState > initialState) -width else width }
                },
                label = "onboarding_step"
            ) { currentStep ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (currentStep) {
                        1 -> {
                            // Step 1: Welcome, Digit Language & Currency
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.dodota_app_icon_v2),
                                    contentDescription = stringResource(R.string.app_name),
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.onboarding_welcome_title),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.onboarding_welcome_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(20.dp))

                            GlassCard(
                                shape = RoundedCornerShape(22.dp),
                                elevation = 8.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = stringResource(R.string.onboarding_digit_lang_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CurrencyOptionCard(
                                            title = stringResource(R.string.onboarding_digit_fa),
                                            subtitle = stringResource(R.string.onboarding_digit_fa_sub),
                                            isSelected = !useEnglishDigits,
                                            onClick = { updateDigitLanguage(false) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        CurrencyOptionCard(
                                            title = stringResource(R.string.onboarding_digit_en),
                                            subtitle = stringResource(R.string.onboarding_digit_en_sub),
                                            isSelected = useEnglishDigits,
                                            onClick = { updateDigitLanguage(true) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = stringResource(R.string.onboarding_currency_prompt),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CurrencyOptionCard(
                                                title = stringResource(R.string.onboarding_curr_toman),
                                                subtitle = stringResource(R.string.onboarding_curr_toman_sub),
                                                isSelected = selectedCurrency == AppCurrency.TOMAN,
                                                onClick = { selectedCurrency = AppCurrency.TOMAN },
                                                modifier = Modifier.weight(1f)
                                            )
                                            CurrencyOptionCard(
                                                title = stringResource(R.string.onboarding_curr_rial),
                                                subtitle = stringResource(R.string.onboarding_curr_rial_sub),
                                                isSelected = selectedCurrency == AppCurrency.RIAL,
                                                onClick = { selectedCurrency = AppCurrency.RIAL },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CurrencyOptionCard(
                                                title = stringResource(R.string.onboarding_curr_toman_en),
                                                subtitle = stringResource(R.string.onboarding_curr_toman_en_sub),
                                                isSelected = selectedCurrency == AppCurrency.TOMAN_ENGLISH,
                                                onClick = { selectedCurrency = AppCurrency.TOMAN_ENGLISH },
                                                modifier = Modifier.weight(1f)
                                            )
                                            CurrencyOptionCard(
                                                title = stringResource(R.string.onboarding_curr_rial_en),
                                                subtitle = stringResource(R.string.onboarding_curr_rial_en_sub),
                                                isSelected = selectedCurrency == AppCurrency.RIAL_ENGLISH,
                                                onClick = { selectedCurrency = AppCurrency.RIAL_ENGLISH },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Step 2: First Account & Initial Balance
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.onboarding_acc_step_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.onboarding_acc_step_desc),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(20.dp))

                            GlassCard(
                                shape = RoundedCornerShape(22.dp),
                                elevation = 8.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    DodotaTextField(
                                        value = accountName,
                                        onValueChange = { accountName = it },
                                        label = stringResource(R.string.onboarding_acc_name_label),
                                        placeholder = stringResource(R.string.onboarding_acc_name_placeholder),
                                        leadingIcon = Icons.Default.CreditCard,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    PersianAmountInput(
                                        value = initialBalanceText,
                                        onValueChange = { initialBalanceText = it },
                                        currency = selectedCurrency,
                                        label = stringResource(R.string.onboarding_acc_balance_label),
                                        leadingIcon = Icons.Default.AccountBalanceWallet
                                    )
                                }
                            }
                        }

                        3 -> {
                            // Step 3: Security & PIN
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.onboarding_sec_step_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.onboarding_sec_step_desc),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(20.dp))

                            GlassCard(
                                shape = RoundedCornerShape(20.dp),
                                elevation = 8.dp,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { enableAppLock = !enableAppLock }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.onboarding_sec_toggle_title),
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = stringResource(R.string.onboarding_sec_toggle_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                    Switch(
                                        checked = enableAppLock,
                                        onCheckedChange = { enableAppLock = it }
                                    )
                                }
                            }

                            if (enableAppLock) {
                                Spacer(modifier = Modifier.height(16.dp))
                                GlassCard(
                                    shape = RoundedCornerShape(20.dp),
                                    elevation = 6.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        DodotaTextField(
                                            value = pinText,
                                            onValueChange = {
                                                val norm = PersianNumberFormatter.toEnglishDigits(it).filter { c -> c.isDigit() }
                                                if (norm.length <= 6) pinText = norm
                                            },
                                            label = stringResource(
                                                R.string.onboarding_pin_label,
                                                PersianNumberFormatter.formatDigits("4", useEnglishDigits),
                                                PersianNumberFormatter.formatDigits("6", useEnglishDigits)
                                            ),
                                            leadingIcon = Icons.Default.Lock,
                                            visualTransformation = PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        DodotaTextField(
                                            value = confirmPinText,
                                            onValueChange = {
                                                val norm = PersianNumberFormatter.toEnglishDigits(it).filter { c -> c.isDigit() }
                                                if (norm.length <= 6) confirmPinText = norm
                                            },
                                            label = stringResource(R.string.onboarding_pin_confirm_label),
                                            leadingIcon = Icons.Default.VerifiedUser,
                                            visualTransformation = PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        4 -> {
                            // Step 4: Recovery Code
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.onboarding_recovery_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.onboarding_recovery_desc),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(24.dp))

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                shadowElevation = 6.dp,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = generatedRecoveryCode,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 2.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString(generatedRecoveryCode))
                                            Toast.makeText(context, context.getString(R.string.onboarding_recovery_copied), Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.onboarding_recovery_copy_btn))
                                    }
                                }
                            }
                        }

                        5 -> {
                            // Step 5: Optional Features & Finish
                            Text(
                                text = stringResource(R.string.onboarding_extras_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.onboarding_extras_desc),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(20.dp))

                            FeatureToggleCard(
                                icon = Icons.Default.Fingerprint,
                                title = stringResource(R.string.onboarding_bio_title),
                                description = stringResource(R.string.onboarding_bio_desc),
                                isChecked = enableBiometric,
                                onCheckedChange = { enableBiometric = it }
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            FeatureToggleCard(
                                icon = Icons.Default.Backup,
                                title = stringResource(R.string.onboarding_backup_title),
                                description = stringResource(R.string.onboarding_backup_desc),
                                isChecked = enableWeeklyBackup,
                                onCheckedChange = { enableWeeklyBackup = it }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Navigation Buttons (Next / Skip / Finish)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 1) {
                    TextButton(
                        onClick = { step -= 1 },
                        modifier = Modifier.testTag("onboarding_prev_button")
                    ) {
                        Text(stringResource(R.string.common_previous))
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Button(
                    onClick = {
                        if (step == 3 && enableAppLock) {
                            if (pinText.length < 4) {
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        R.string.onboarding_err_pin_short,
                                        PersianNumberFormatter.formatDigits("4", useEnglishDigits)
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            if (pinText != confirmPinText) {
                                Toast.makeText(context, context.getString(R.string.onboarding_err_pin_mismatch), Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                        }

                        if (step < 5) {
                            step += 1
                        } else {
                            // Finish Onboarding
                            coroutineScope.launch {
                                PersianNumberFormatter.globalUseEnglishDigits = selectedCurrency.isEnglishDigits
                                preferencesRepo.setCurrency(selectedCurrency)
                                preferencesRepo.setThemeMode(selectedTheme)

                                val balance = PersianNumberFormatter.parseAmount(initialBalanceText)
                                repository.insertAccount(
                                    AccountEntity(
                                        name = accountName.ifBlank { context.getString(R.string.onboarding_default_acc_name) },
                                        type = selectedAccountType,
                                        balance = balance,
                                        bankName = context.getString(R.string.onboarding_default_bank_name)
                                    )
                                )

                                if (enableAppLock && pinText.isNotEmpty()) {
                                    val pinHash = withContext(Dispatchers.Default) {
                                        SecurityHelper.hashPin(pinText)
                                    }
                                    val recoveryHash = withContext(Dispatchers.Default) {
                                        SecurityHelper.hashRecoveryCode(generatedRecoveryCode)
                                    }
                                    preferencesRepo.setAppLock(
                                        enabled = true,
                                        pinHash = pinHash,
                                        recoveryCode = recoveryHash,
                                        biometric = enableBiometric
                                    )
                                } else {
                                    val recoveryHash = withContext(Dispatchers.Default) {
                                        SecurityHelper.hashRecoveryCode(generatedRecoveryCode)
                                    }
                                    preferencesRepo.setAppLock(
                                        enabled = false,
                                        pinHash = "",
                                        recoveryCode = recoveryHash,
                                        biometric = false
                                    )
                                }

                                preferencesRepo.setAutoBackupEnabled(enableWeeklyBackup)
                                preferencesRepo.setOnboardingCompleted(true)
                                onFinished()
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("onboarding_next_button")
                ) {
                    Text(if (step == 5) stringResource(R.string.onboarding_finish_btn) else stringResource(R.string.common_next))
                }
            }
        }
    }
}

@Composable
fun CurrencyOptionCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 6.dp else 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun FeatureToggleCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
        onClick = { onCheckedChange(!isChecked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(checked = isChecked, onCheckedChange = onCheckedChange)
        }
    }
}
