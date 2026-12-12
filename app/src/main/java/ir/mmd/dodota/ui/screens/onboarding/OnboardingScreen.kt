package ir.mmd.dodota.ui.screens.onboarding

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import ir.mmd.dodota.data.model.AppDesignMode
import ir.mmd.dodota.data.model.AppThemeMode
import ir.mmd.dodota.data.model.GlassAppearanceMode
import ir.mmd.dodota.data.model.GlassMaterial
import ir.mmd.dodota.data.model.GlassTint
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.DodotaTextField
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.PersianAmountInput
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.DodotaDesignPicker
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassChoices
import ir.mmd.dodota.ui.glass.GlassSwitch
import ir.mmd.dodota.ui.glass.IosColors
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.util.SecurityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    repository: DodotaRepository,
    preferencesRepo: UserPreferencesRepository,
    userPreferences: UserPreferences,
    onFinished: () -> Unit
) {
    val totalSteps = 6
    var step by remember { mutableIntStateOf(1) } // Steps 1 to 6
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    // State collected across steps
    var selectedDesignMode by remember(userPreferences.designMode) { mutableStateOf(userPreferences.designMode) }
    var selectedTheme by remember(userPreferences.themeMode) { mutableStateOf(userPreferences.themeMode) }
    var selectedCurrency by remember { mutableStateOf(AppCurrency.TOMAN) }
    var useEnglishDigits by remember { mutableStateOf(false) }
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
            preferencesRepo.setDesignMode(selectedDesignMode)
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
        contentColor = glassPageContentColor(),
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
                        PersianNumberFormatter.formatDigits(totalSteps, useEnglishDigits)
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = { completeFast() },
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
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
                (1..totalSteps).forEach { i ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(6.dp)
                            .weight(1f)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (i <= step) MaterialTheme.colorScheme.primary
                                else if (Glass.active) Glass.colors.fill else MaterialTheme.colorScheme.surfaceVariant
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
                            // Step 1: Welcome + Design Mode & Theme Selection
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.dodota_app_icon_v2),
                                    contentDescription = stringResource(R.string.app_name),
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.onboarding_welcome_title),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.onboarding_theme_step_desc),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = dodotaMutedTextColor()
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            DodotaDesignPicker(
                                selected = selectedDesignMode,
                                onSelect = { mode ->
                                    selectedDesignMode = mode
                                    coroutineScope.launch {
                                        preferencesRepo.setDesignMode(mode)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            if (selectedDesignMode == AppDesignMode.CLASSIC) {
                                GlassCard(
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.onboarding_theme_classic_colors),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        FlowRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .selectableGroup(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            AppThemeMode.entries.forEach { mode ->
                                                val selected = selectedTheme == mode
                                                val swatchBrush = when (mode) {
                                                    AppThemeMode.LIGHT -> Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFDE68A)))
                                                    AppThemeMode.DARK -> Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B)))
                                                    AppThemeMode.SYSTEM -> Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFF0F172A)))
                                                    AppThemeMode.VIP_RED -> Brush.linearGradient(listOf(Color(0xFFFF1E42), Color(0xFF881337)))
                                                    AppThemeMode.BLUBANK -> Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8)))
                                                    AppThemeMode.EMERALD -> Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF065F46)))
                                                    AppThemeMode.SUNSET -> Brush.linearGradient(listOf(Color(0xFF9333EA), Color(0xFFF97316)))
                                                    AppThemeMode.GOLD -> Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFF92400E)))
                                                    AppThemeMode.PURPLE -> Brush.linearGradient(listOf(Color(0xFFA855F7), Color(0xFF581C87)))
                                                    AppThemeMode.BLACK -> Brush.linearGradient(listOf(Color(0xFF09090B), Color(0xFF27272A)))
                                                }
                                                val modeTitle = stringResource(mode.titleRes)
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                        )
                                                        .border(
                                                            width = if (selected) 1.5.dp else 0.75.dp,
                                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                                                            shape = RoundedCornerShape(14.dp)
                                                        )
                                                        .selectable(
                                                            selected = selected,
                                                            role = Role.RadioButton,
                                                            onClick = {
                                                                selectedTheme = mode
                                                                coroutineScope.launch {
                                                                    preferencesRepo.setThemeMode(mode)
                                                                }
                                                            }
                                                        )
                                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                                        .testTag("onboarding_classic_theme_${mode.name.lowercase()}"),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(20.dp)
                                                            .clip(CircleShape)
                                                            .background(swatchBrush)
                                                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (selected) {
                                                            Icon(
                                                                imageVector = Icons.Default.Check,
                                                                contentDescription = null,
                                                                tint = if (mode == AppThemeMode.LIGHT) Color.Black else Color.White,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = modeTitle,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                val prefs = userPreferences.glassPrefs
                                val isDark = Glass.colors.dark
                                GlassCard(
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.glass_appearance_header),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        GlassChoices(
                                            options = listOf(
                                                GlassAppearanceMode.Automatic to stringResource(R.string.glass_appearance_auto),
                                                GlassAppearanceMode.Light to stringResource(R.string.glass_appearance_light),
                                                GlassAppearanceMode.Dark to stringResource(R.string.glass_appearance_dark)
                                            ),
                                            selected = prefs.appearance,
                                            onSelected = { appMode ->
                                                coroutineScope.launch {
                                                    preferencesRepo.updateGlassPrefs { it.copy(appearance = appMode) }
                                                }
                                            }
                                        )

                                        Text(
                                            text = stringResource(R.string.glass_material_header),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        GlassChoices(
                                            options = listOf(
                                                GlassMaterial.Clear to stringResource(R.string.glass_material_clear),
                                                GlassMaterial.Tinted to stringResource(R.string.glass_material_tinted)
                                            ),
                                            selected = prefs.material,
                                            onSelected = { mat ->
                                                coroutineScope.launch {
                                                    preferencesRepo.updateGlassPrefs { it.copy(material = mat) }
                                                }
                                            }
                                        )

                                        Text(
                                            text = stringResource(R.string.glass_accent_label),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        FlowRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .selectableGroup(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            GlassTint.entries.forEach { tint ->
                                                val color = IosColors.tint(tint, isDark)
                                                val on = prefs.tint == tint
                                                val label = stringResource(tint.titleRes)
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .then(if (on) Modifier.border(2.5.dp, color, CircleShape) else Modifier)
                                                        .padding(4.dp)
                                                        .clip(CircleShape)
                                                        .background(color)
                                                        .semantics { contentDescription = label }
                                                        .selectable(
                                                            selected = on,
                                                            role = Role.RadioButton,
                                                            onClick = {
                                                                coroutineScope.launch {
                                                                    preferencesRepo.updateGlassPrefs { it.copy(tint = tint) }
                                                                }
                                                            }
                                                        )
                                                        .testTag("onboarding_glass_tint_${tint.name.lowercase()}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Step 2: Digit Language & Currency
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(52.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.onboarding_lang_currency_title),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.onboarding_lang_currency_desc),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = dodotaMutedTextColor()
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

                        3 -> {
                            // Step 3: First Account & Initial Balance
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
                                color = dodotaMutedTextColor()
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

                        4 -> {
                            // Step 4: Security & PIN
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
                                color = dodotaMutedTextColor()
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
                                            color = dodotaMutedTextColor()
                                        )
                                    }
                                    if (Glass.active) {
                                        GlassSwitch(
                                            checked = enableAppLock,
                                            onCheckedChange = { enableAppLock = it }
                                        )
                                    } else {
                                        Switch(
                                            checked = enableAppLock,
                                            onCheckedChange = { enableAppLock = it }
                                        )
                                    }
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

                        5 -> {
                            // Step 5: Recovery Code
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
                                color = dodotaMutedTextColor()
                            )
                            Spacer(modifier = Modifier.height(24.dp))

                            GlassCard(
                                shape = RoundedCornerShape(20.dp),
                                elevation = 6.dp,
                                isHighlighted = true,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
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

                        6 -> {
                            // Step 6: Optional Features & Finish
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
                                color = dodotaMutedTextColor()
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
                        if (step == 4 && enableAppLock) {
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

                        if (step < totalSteps) {
                            step += 1
                        } else {
                            // Finish Onboarding
                            coroutineScope.launch {
                                PersianNumberFormatter.globalUseEnglishDigits = selectedCurrency.isEnglishDigits
                                preferencesRepo.setDesignMode(selectedDesignMode)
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
                    Text(if (step == totalSteps) stringResource(R.string.onboarding_finish_btn) else stringResource(R.string.common_next))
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
    GlassCard(
        shape = RoundedCornerShape(18.dp),
        elevation = if (isSelected) 6.dp else 2.dp,
        isHighlighted = isSelected,
        onClick = onClick,
        modifier = modifier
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
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = dodotaMutedTextColor(),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun FeatureToggleCard(
    icon: ImageVector,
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
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = dodotaMutedTextColor())
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (Glass.active) {
                GlassSwitch(checked = isChecked, onCheckedChange = onCheckedChange)
            } else {
                Switch(checked = isChecked, onCheckedChange = onCheckedChange)
            }
        }
    }
}
