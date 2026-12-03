package ir.mmd.dodota.ui.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.mmd.dodota.MainActivity
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.theme.DodotaTheme
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.AlarmSoundManager
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.util.ReminderAlarmReceiver

class AlarmLockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onCreate(savedInstanceState)

        val preferencesRepo = UserPreferencesRepository(applicationContext)

        val fallbackReminderId = intent?.getLongExtra(AlarmHelper.EXTRA_REMINDER_ID, 0L) ?: 0L
        val fallbackNotifId = intent?.getIntExtra(
            ReminderAlarmReceiver.EXTRA_NOTIFICATION_ID,
            ReminderAlarmReceiver.DEFAULT_ALARM_NOTIF_ID
        ) ?: ReminderAlarmReceiver.DEFAULT_ALARM_NOTIF_ID
        val fallbackTitle = intent?.getStringExtra(AlarmHelper.EXTRA_REMINDER_TITLE)
            ?: getString(R.string.alarm_default_title)
        val fallbackDesc = intent?.getStringExtra(AlarmHelper.EXTRA_REMINDER_DESC) ?: ""

        setContent {
            val userPreferences by preferencesRepo.userPreferencesFlow.collectAsStateWithLifecycle(
                initialValue = UserPreferences()
            )
            val activeAlarm by AlarmSoundManager.activeAlarmState.collectAsStateWithLifecycle()

            LaunchedEffect(activeAlarm) {
                if (activeAlarm == null && AlarmSoundManager.activeAlarmState.value == null && fallbackReminderId == 0L) {
                    finish()
                }
            }

            val displayTitle = activeAlarm?.title ?: fallbackTitle
            val displayDesc = activeAlarm?.desc ?: fallbackDesc
            val reminderId = activeAlarm?.reminderId ?: fallbackReminderId
            val notifId = activeAlarm?.notifId ?: fallbackNotifId
            val snoozeMinutes = userPreferences.alarmSnoozeMinutes

            DodotaTheme(userPreferences = userPreferences) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (Glass.active) {
                                Brush.verticalGradient(
                                    listOf(
                                        Glass.colors.page,
                                        Glass.colors.dim
                                    )
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                                    )
                                )
                            }
                        )
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(
                        shape = RoundedCornerShape(28.dp),
                        isHighlighted = true,
                        isPopup = true,
                        elevation = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.errorContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = stringResource(R.string.alarm_lock_icon_cd),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(40.dp)
                                )
                            }

                            Text(
                                text = stringResource(R.string.alarm_lock_badge),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (displayDesc.isNotBlank()) {
                                Text(
                                    text = displayDesc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = dodotaMutedTextColor()
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Button(
                                onClick = {
                                    AlarmSoundManager.stopAlarm(
                                        context = this@AlarmLockActivity,
                                        notifId = notifId,
                                        clearSnoozeForReminderId = reminderId
                                    )
                                    finish()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("lock_alarm_dismiss_button")
                            ) {
                                Icon(Icons.Default.AlarmOff, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.alarm_action_stop), fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    AlarmSoundManager.snoozeAlarm(
                                        context = this@AlarmLockActivity,
                                        reminderId = reminderId,
                                        title = displayTitle,
                                        desc = displayDesc,
                                        notifId = notifId,
                                        minutes = snoozeMinutes
                                    )
                                    finish()
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("lock_alarm_snooze_button")
                            ) {
                                Icon(Icons.Default.Snooze, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    stringResource(
                                        R.string.alarm_action_snooze_minutes,
                                        PersianNumberFormatter.formatDigits(
                                            snoozeMinutes,
                                            userPreferences.currency
                                        )
                                    ),
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            TextButton(
                                onClick = {
                                    openMainAppAndDismiss(reminderId, notifId, displayTitle, displayDesc)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("lock_alarm_open_app_button")
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.alarm_lock_open_app))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openMainAppAndDismiss(reminderId: Long, notifId: Int, title: String, desc: String) {
        val launchMain = {
            val intent = Intent(this, MainActivity::class.java).apply {
                action = ReminderAlarmReceiver.ACTION_OPEN_ALARM
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(ReminderAlarmReceiver.EXTRA_NOTIFICATION_ID, notifId)
                putExtra(AlarmHelper.EXTRA_REMINDER_ID, reminderId)
                putExtra(AlarmHelper.EXTRA_REMINDER_TITLE, title)
                putExtra(AlarmHelper.EXTRA_REMINDER_DESC, desc)
            }
            startActivity(intent)
            finish()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (km != null && km.isKeyguardLocked) {
                    km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                        override fun onDismissSucceeded() {
                            launchMain()
                        }

                        override fun onDismissCancelled() {
                            launchMain()
                        }

                        override fun onDismissError() {
                            launchMain()
                        }
                    })
                    return
                }
            } catch (e: Exception) {
                Log.w("AlarmLockActivity", "Keyguard dismiss request failed", e)
            }
        }
        launchMain()
    }
}
