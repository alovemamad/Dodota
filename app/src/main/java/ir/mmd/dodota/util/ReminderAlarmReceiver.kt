package ir.mmd.dodota.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.mmd.dodota.MainActivity
import ir.mmd.dodota.R
import ir.mmd.dodota.data.local.DodotaDatabase
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.ui.alarm.AlarmLockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val reminderId = intent.getLongExtra(AlarmHelper.EXTRA_REMINDER_ID, 0L)
        val rawNotifId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            if (reminderId > 0L) reminderId.toInt() else DEFAULT_ALARM_NOTIF_ID
        )
        val notifId = (rawNotifId and 0x0FFFFFFF).coerceAtLeast(1)
        val title = intent.getStringExtra(AlarmHelper.EXTRA_REMINDER_TITLE)
            ?: context.getString(R.string.alarm_default_title)
        val desc = intent.getStringExtra(AlarmHelper.EXTRA_REMINDER_DESC)
            ?: context.getString(R.string.alarm_default_desc)

        when (action) {
            ACTION_DISMISS_ALARM -> {
                val pendingResult = goAsync()
                AlarmSoundManager.stopAlarm(context, notifId, clearSnoozeForReminderId = reminderId)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (reminderId > 0L && androidx.core.os.UserManagerCompat.isUserUnlocked(context.applicationContext)) {
                            DodotaDatabase.getDatabase(context.applicationContext)
                                .reminderDao()
                                .updateSnoozeTime(reminderId, null)
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed clearing snooze time on dismiss", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_SNOOZE_ALARM -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = runCatching {
                            UserPreferencesRepository(context.applicationContext).userPreferencesFlow.first()
                        }.getOrNull()
                        val snoozeMins = (prefs?.alarmSnoozeMinutes ?: 10).coerceIn(1, 60)
                        AlarmSoundManager.snoozeAlarm(
                            context = context.applicationContext,
                            reminderId = reminderId,
                            title = title,
                            desc = desc,
                            notifId = notifId,
                            minutes = snoozeMins
                        )
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed handling snooze action", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            else -> {
                if (AlarmHelper.markReminderTriggered(reminderId)) {
                    AlarmSoundManager.startAlarmService(
                        context = context,
                        reminderId = reminderId,
                        notifId = notifId,
                        title = title,
                        desc = desc
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "ReminderAlarmReceiver"
        const val ALARM_CHANNEL_BASE = "dodota_alarm_high_priority_channel_v"
        const val ALARM_CHANNEL_ID = "${ALARM_CHANNEL_BASE}4"
        const val ACTION_DISMISS_ALARM = "ir.mmd.dodota.ACTION_DISMISS_ALARM"
        const val ACTION_SNOOZE_ALARM = "ir.mmd.dodota.ACTION_SNOOZE_ALARM"
        const val ACTION_OPEN_ALARM = "ir.mmd.dodota.ACTION_OPEN_ALARM"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val DEFAULT_ALARM_NOTIF_ID = 998877

        fun alarmChannelId(version: Int = 4): String = "$ALARM_CHANNEL_BASE${version.coerceAtLeast(4)}"

        fun ensureAlarmChannel(
            context: Context,
            channelVersion: Int = 4,
            vibrateEnabled: Boolean = true
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channelId = alarmChannelId(channelVersion)
                val channel = NotificationChannel(
                    channelId,
                    context.getString(R.string.alarm_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.alarm_channel_desc)
                    enableVibration(vibrateEnabled)
                    if (vibrateEnabled) {
                        vibrationPattern = longArrayOf(0, 600, 250, 600, 250, 600)
                    }
                    // Audio is managed exclusively by AlarmRingService via MediaPlayer to avoid echo & allow instant stop
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.createNotificationChannel(channel)
            }
        }

        fun buildAlarmNotification(
            context: Context,
            reminderId: Long = 0L,
            notifId: Int,
            title: String,
            message: String,
            channelVersion: Int = 4,
            snoozeMinutes: Int = 10,
            vibrateEnabled: Boolean = true,
            includeFullScreenIntent: Boolean = true
        ): Notification {
            ensureAlarmChannel(context, channelVersion = channelVersion, vibrateEnabled = vibrateEnabled)
            val safeNotifId = (notifId and 0x0FFFFFFF).coerceAtLeast(1)
            val effectiveReminderId = if (reminderId > 0L) reminderId else safeNotifId.toLong()
            val channelId = alarmChannelId(channelVersion)

            val dismissIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                action = ACTION_DISMISS_ALARM
                putExtra(EXTRA_NOTIFICATION_ID, safeNotifId)
                putExtra(AlarmHelper.EXTRA_REMINDER_ID, reminderId)
            }
            val dismissPendingIntent = PendingIntent.getBroadcast(
                context,
                safeNotifId * 4 + 1,
                dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val snoozeIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                action = ACTION_SNOOZE_ALARM
                putExtra(EXTRA_NOTIFICATION_ID, safeNotifId)
                putExtra(AlarmHelper.EXTRA_REMINDER_ID, reminderId)
                putExtra(AlarmHelper.EXTRA_REMINDER_TITLE, title)
                putExtra(AlarmHelper.EXTRA_REMINDER_DESC, message)
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                context,
                safeNotifId * 4 + 2,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_ALARM
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_NOTIFICATION_ID, safeNotifId)
                putExtra(AlarmHelper.EXTRA_REMINDER_ID, effectiveReminderId)
                putExtra(AlarmHelper.EXTRA_REMINDER_TITLE, title)
                putExtra(AlarmHelper.EXTRA_REMINDER_DESC, message)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                safeNotifId * 4 + 3,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val snoozeLabel = context.getString(
                R.string.alarm_action_snooze_minutes,
                PersianNumberFormatter.formatDigits(snoozeMinutes)
            )

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setContentIntent(contentPendingIntent)
                .setDeleteIntent(dismissPendingIntent)
                .setAutoCancel(false)
                .addAction(
                    R.drawable.ic_alarm_off,
                    context.getString(R.string.alarm_action_stop),
                    dismissPendingIntent
                )
                .addAction(
                    R.drawable.ic_snooze,
                    snoozeLabel,
                    snoozePendingIntent
                )

            if (vibrateEnabled) {
                builder.setVibrate(longArrayOf(0, 600, 250, 600, 250, 600))
            }

            if (includeFullScreenIntent && AlarmHelper.canUseFullScreenIntent(context)) {
                val lockIntent = Intent(context, AlarmLockActivity::class.java).apply {
                    action = ACTION_OPEN_ALARM
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_NOTIFICATION_ID, safeNotifId)
                    putExtra(AlarmHelper.EXTRA_REMINDER_ID, effectiveReminderId)
                    putExtra(AlarmHelper.EXTRA_REMINDER_TITLE, title)
                    putExtra(AlarmHelper.EXTRA_REMINDER_DESC, message)
                }
                val fullScreenPendingIntent = PendingIntent.getActivity(
                    context,
                    safeNotifId * 4,
                    lockIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.setFullScreenIntent(fullScreenPendingIntent, true)
            }

            return builder.build()
        }

        fun showAlarmNotification(
            context: Context,
            reminderId: Long = 0L,
            notifId: Int,
            title: String,
            message: String,
            includeFullScreenIntent: Boolean = true
        ) {
            val safeNotifId = (notifId and 0x0FFFFFFF).coerceAtLeast(1)
            val notification = buildAlarmNotification(
                context = context,
                reminderId = reminderId,
                notifId = safeNotifId,
                title = title,
                message = message,
                includeFullScreenIntent = includeFullScreenIntent
            )
            try {
                NotificationManagerCompat.from(context).notify(safeNotifId, notification)
            } catch (e: Exception) {
                Log.w(TAG, "Failed posting alarm notification", e)
            }
        }
    }
}
