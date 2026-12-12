package ir.mmd.dodota.ui.screens.auth

import android.util.Log
import android.widget.Toast
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.LocalGlassBackdrop
import ir.mmd.dodota.ui.glass.LocalGlassTilt
import ir.mmd.dodota.ui.glass.glassChrome
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.util.SecurityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LockScreen(
    userPreferences: UserPreferences,
    preferencesRepo: UserPreferencesRepository,
    onUnlocked: () -> Unit,
    onNavigateToRecovery: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isUnlocked by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val remainingLockoutMs = (userPreferences.pinLockoutUntilMillis - nowMillis).coerceIn(0L, 900_000L)
    val isLockedOut = remainingLockoutMs > 0L
    val remainingLockoutSeconds = ((remainingLockoutMs + 999L) / 1000L).toInt()

    LaunchedEffect(userPreferences.pinLockoutUntilMillis) {
        while (System.currentTimeMillis() < userPreferences.pinLockoutUntilMillis) {
            nowMillis = System.currentTimeMillis()
            delay(500L)
        }
        nowMillis = System.currentTimeMillis()
    }

    fun handleSuccessfulBiometric() {
        if (isUnlocked) return
        isUnlocked = true
        coroutineScope.launch {
            preferencesRepo.resetFailedPinAttempts()
            onUnlocked()
        }
    }

    // Trigger biometric prompt on launch if enabled
    LaunchedEffect(userPreferences.isBiometricEnabled) {
        if (userPreferences.isBiometricEnabled && context is FragmentActivity && !isUnlocked) {
            try {
                val executor = ContextCompat.getMainExecutor(context)
                val biometricPrompt = BiometricPrompt(
                    context,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            super.onAuthenticationSucceeded(result)
                            handleSuccessfulBiometric()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            super.onAuthenticationError(errorCode, errString)
                            Log.d("LockScreen", "Biometric auth dismissed/error ($errorCode): $errString")
                        }
                    }
                )

                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(context.getString(R.string.lock_bio_title))
                    .setSubtitle(context.getString(R.string.lock_bio_subtitle))
                    .setNegativeButtonText(context.getString(R.string.lock_bio_negative))
                    .setConfirmationRequired(false)
                    .build()

                biometricPrompt.authenticate(promptInfo)
            } catch (e: Exception) {
                Log.w("LockScreen", "Biometric prompt failed on startup", e)
            }
        }
    }

    fun handleDigitPress(digit: String) {
        if (isUnlocked || isLockedOut) return
        if (enteredPin.length < 6) {
            val newPin = enteredPin + digit
            enteredPin = newPin
            isError = false

            if (newPin.length >= 4) {
                coroutineScope.launch {
                    val verified = withContext(Dispatchers.Default) {
                        SecurityHelper.verifyPin(newPin, userPreferences.pinHash)
                    }
                    if (verified) {
                        if (!isUnlocked) {
                            isUnlocked = true
                            if (SecurityHelper.needsPinRehash(userPreferences.pinHash)) {
                                val upgradedHash = withContext(Dispatchers.Default) {
                                    SecurityHelper.hashPin(newPin)
                                }
                                preferencesRepo.updatePin(upgradedHash)
                            }
                            preferencesRepo.resetFailedPinAttempts()
                            onUnlocked()
                        }
                    } else if (newPin.length == 6 && !isUnlocked && enteredPin == newPin) {
                        isError = true
                        enteredPin = ""
                        val lockoutUntil = preferencesRepo.recordFailedPinAttempt()
                        nowMillis = System.currentTimeMillis()
                        if (lockoutUntil > nowMillis) {
                            val secs = ((lockoutUntil - nowMillis + 999L) / 1000L).toInt()
                            Toast.makeText(
                                context,
                                context.getString(
                                    R.string.lock_too_many_attempts_toast,
                                    PersianNumberFormatter.formatDigits(secs, userPreferences.currency)
                                ),
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(context, context.getString(R.string.lock_wrong_pin_toast), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    fun handleBackspace() {
        if (isLockedOut || isUnlocked) return
        if (enteredPin.isNotEmpty()) {
            enteredPin = enteredPin.dropLast(1)
            isError = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = glassPageContainerColor(),
        contentColor = glassPageContentColor()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // Header Lock Icon & Text
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val lockBackdrop = LocalGlassBackdrop.current
                val lockTilt = LocalGlassTilt.current
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .then(
                            if (Glass.active) {
                                Modifier.glassChrome(Glass.colors, CircleShape, backdrop = lockBackdrop, tilt = lockTilt)
                            } else {
                                Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (Glass.active) Glass.colors.tint else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.lock_enter_pin_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        isLockedOut -> stringResource(
                            R.string.lock_lockout_banner,
                            PersianNumberFormatter.formatDigits(remainingLockoutSeconds, userPreferences.currency)
                        )
                        isError -> stringResource(R.string.lock_pin_wrong_inline)
                        else -> stringResource(R.string.lock_subtitle_safe)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLockedOut || isError) MaterialTheme.colorScheme.error else dodotaMutedTextColor(),
                    modifier = Modifier.testTag(if (isLockedOut) "lock_lockout_banner" else "lock_pin_error_text")
                )

                Spacer(modifier = Modifier.height(24.dp))

                // PIN Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    val dotCount = maxOf(4, enteredPin.length).coerceAtMost(6)
                    (0 until dotCount).forEach { index ->
                        val isFilled = index < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isError || isLockedOut -> MaterialTheme.colorScheme.error
                                        isFilled -> MaterialTheme.colorScheme.primary
                                        else -> if (Glass.active) Glass.colors.fill else MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                        )
                    }
                }
            }

            // Numeric Keypad (Left-To-Right with English digits)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val keypadRows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("BIO", "0", "DEL")
                    )

                    keypadRows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(0.85f),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            row.forEach { key ->
                                when (key) {
                                    "DEL" -> {
                                        IconButton(
                                            onClick = { handleBackspace() },
                                            enabled = !isLockedOut,
                                            modifier = Modifier
                                                .size(68.dp)
                                                .testTag("lock_backspace_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = stringResource(R.string.lock_backspace_cd),
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    "BIO" -> {
                                        if (userPreferences.isBiometricEnabled) {
                                            IconButton(
                                                onClick = {
                                                    if (!isUnlocked && context is FragmentActivity) {
                                                        try {
                                                            val executor = ContextCompat.getMainExecutor(context)
                                                            val biometricPrompt = BiometricPrompt(
                                                                context,
                                                                executor,
                                                                object : BiometricPrompt.AuthenticationCallback() {
                                                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                                                        super.onAuthenticationSucceeded(result)
                                                                        handleSuccessfulBiometric()
                                                                    }
                                                                }
                                                            )
                                                            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                                                                .setTitle(context.getString(R.string.lock_bio_title))
                                                                .setNegativeButtonText(context.getString(R.string.lock_bio_negative))
                                                                .build()
                                                            biometricPrompt.authenticate(promptInfo)
                                                        } catch (e: Exception) {
                                                            Log.w("LockScreen", "Manual biometric trigger failed", e)
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(68.dp)
                                                    .testTag("lock_biometric_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Fingerprint,
                                                    contentDescription = stringResource(R.string.lock_biometric_cd),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.size(68.dp))
                                        }
                                    }
                                    else -> {
                                        KeypadButton(
                                            text = key,
                                            enabled = !isLockedOut,
                                            onClick = { handleDigitPress(key) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Forgot PIN / Recovery Button
            TextButton(
                onClick = onNavigateToRecovery,
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .testTag("lock_recovery_button")
            ) {
                Text(
                    text = stringResource(R.string.lock_forgot_pin),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun KeypadButton(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    if (Glass.active) {
        val c = Glass.colors
        val backdrop = LocalGlassBackdrop.current
        val tilt = LocalGlassTilt.current
        Box(
            modifier = Modifier
                .size(68.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .glassChrome(c, CircleShape, backdrop = backdrop, tilt = tilt)
                .clickable(enabled = enabled) { onClick() }
                .testTag("lock_keypad_button_$text"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = c.label
            )
        }
        return
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier
            .size(68.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled) { onClick() }
            .testTag("lock_keypad_button_$text")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
