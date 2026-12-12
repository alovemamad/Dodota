package ir.mmd.dodota.ui.screens.auth

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.ui.components.DodotaTextField
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.util.SecurityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RecoveryScreen(
    userPreferences: UserPreferences,
    preferencesRepo: UserPreferencesRepository,
    onBack: () -> Unit,
    onRecovered: () -> Unit
) {
    var enteredCode by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.recovery_screen_title),
                onBackClick = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            GlassCard(
                shape = RoundedCornerShape(24.dp),
                elevation = 6.dp,
                isHighlighted = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.recovery_card_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.recovery_card_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = dodotaMutedTextColor(),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    DodotaTextField(
                        value = enteredCode,
                        onValueChange = { enteredCode = it.uppercase() },
                        label = stringResource(R.string.recovery_code_label),
                        leadingIcon = Icons.Default.Key,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recovery_code_input")
                    )
                }
            }

            Button(
                enabled = !isVerifying && enteredCode.isNotBlank(),
                onClick = {
                    val cleanEntered = enteredCode.trim().uppercase()
                    isVerifying = true
                    coroutineScope.launch {
                        val isValid = withContext(Dispatchers.Default) {
                            SecurityHelper.verifyRecoveryCode(cleanEntered, userPreferences.recoveryCode)
                        }
                        if (isValid) {
                            // Disable lock and clear failed attempts so user can access and set new PIN in Settings
                            preferencesRepo.setAppLock(
                                enabled = false,
                                pinHash = "",
                                recoveryCode = userPreferences.recoveryCode,
                                biometric = false
                            )
                            preferencesRepo.resetFailedPinAttempts()
                            Toast.makeText(context, context.getString(R.string.recovery_success_toast), Toast.LENGTH_SHORT).show()
                            onRecovered()
                        } else {
                            Toast.makeText(context, context.getString(R.string.recovery_invalid_toast), Toast.LENGTH_LONG).show()
                        }
                        isVerifying = false
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .testTag("recovery_confirm_button")
            ) {
                Text(stringResource(R.string.recovery_confirm_btn))
            }
        }
    }
}
