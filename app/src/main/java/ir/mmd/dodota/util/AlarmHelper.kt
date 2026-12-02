package ir.mmd.dodota.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.os.UserManagerCompat
import ir.mmd.dodota.MainActivity
import ir.mmd.dodota.R
import ir.mmd.dodota.data.local.DodotaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

sealed interface AlarmScheduleResult {
    data object Success : AlarmScheduleResult
    data object ExactAlarmPermissionMissing : AlarmScheduleResult
    data class Error(val reason: String, val throwable: Throwable? = null) : AlarmScheduleResult
}

data class TriggerEvaluation(
    val triggerMillis: Long,
    val isInPast: Boolean
)

object AlarmHelper {

    private const val TAG = "AlarmHelper"
    const val ACTION_REMINDER_ALARM = "ir.mmd.dodota.ACTION_REMINDER_ALARM"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
    const val EXTRA_REMINDER_DESC = "extra_reminder_desc"

    // Deduplication cache to avoid firing the same reminder twice within 45 seconds
    private val recentlyTriggeredMap = ConcurrentHashMap<Long, Long>()

    fun markReminderTriggered(reminderId: Long): Boolean {
        val now = System.currentTimeMillis()
        val last = recentlyTriggeredMap[reminderId]
        if (last != null && (now - last) < 45_000L) {
            return false
        }
        recentlyTriggeredMap[reminderId] = now
        return true
    }

    /**
     * Returns all runtime permissions required on startup for Notifications/Reminders & Backup.
     */
    fun getRequiredStartupPermissions(): List<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list
    }

    fun isNotificationPermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isBackupPermissionGranted(context: Context): Boolean = true

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            return nm?.canUseFullScreenIntent() ?: true
        }
        return true
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
            return pm.isIgnoringBatteryOptimizations(context.packageName)
        }
        return true
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed opening exact alarm settings; falling back to app notification settings", e)
                openAppNotificationSettings(context)
            }
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                    data = Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                return
            } catch (e: Exception) {
                Log.w(TAG, "Failed opening full-screen intent settings", e)
            }
        }
        openAppNotificationSettings(context)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Failed opening battery optimization list; falling back to app details", e)
            openAppDetailsSettings(context)
        }
    }

    fun openOemAutoStartSettings(context: Context): Boolean {
        val candidates = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.letv.android.letvsafe", "com.letv.android.letvsafe.AutobootManageActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")
        )
        val pm = context.packageManager
        for (component in candidates) {
            try {
                val intent = Intent().apply {
                    this.component = component
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                if (pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (e: Exception) {
                Log.d(TAG, "OEM autostart intent unavailable for ${component.packageName}", e)
            }
        }
        openAppDetailsSettings(context)
        return false
    }

    fun openAppDetailsSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed opening app details settings", e)
        }
    }

    fun openAppNotificationSettings(context: Context) {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed opening notification settings", e)
        }
    }

    /**
     * Evaluates the target trigger timestamp without silently forcing a past time into 5 seconds.
     * Callers inspect `isInPast` and ask the user whether to ring immediately or adjust the time.
     */
    fun evaluateTriggerTime(
        dueDateMillis: Long,
        offsetDays: Int,
        hour: Int,
        minute: Int
    ): TriggerEvaluation {
        val now = System.currentTimeMillis()

        val withOffsetCal = Calendar.getInstance().apply {
            timeInMillis = dueDateMillis
            add(Calendar.DAY_OF_YEAR, -offsetDays)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (withOffsetCal.timeInMillis > now) {
            return TriggerEvaluation(triggerMillis = withOffsetCal.timeInMillis, isInPast = false)
        }

        // If offsetDays > 0 pushed it into the past while exact dueDate is still in the future
        if (offsetDays > 0) {
            val exactDueCal = Calendar.getInstance().apply {
                timeInMillis = dueDateMillis
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (exactDueCal.timeInMillis > now) {
                return TriggerEvaluation(triggerMillis = exactDueCal.timeInMillis, isInPast = false)
            }
        }

        return TriggerEvaluation(triggerMillis = withOffsetCal.timeInMillis, isInPast = true)
    }

    fun computeSmartTriggerMillis(
        dueDateMillis: Long,
        offsetDays: Int,
        hour: Int,
        minute: Int
    ): Long {
        val evaluation = evaluateTriggerTime(dueDateMillis, offsetDays, hour, minute)
        return if (evaluation.isInPast) System.currentTimeMillis() + 3_000L else evaluation.triggerMillis
    }

    /**
     * Schedules an exact alarm that fires even if the app is closed or device is in Doze mode.
     * Note: On Samsung/Pixel/Android 12+, `setAlarmClock` displays an alarm clock icon in the status bar.
     */
    fun scheduleExactAlarm(
        context: Context,
        reminderId: Long,
        title: String,
        description: String,
        triggerAtMillis: Long,
        isFromBoot: Boolean = false
    ): AlarmScheduleResult {
        val now = System.currentTimeMillis()
        if (isFromBoot && triggerAtMillis <= now) {
            return AlarmScheduleResult.Error("Past reminder skipped during boot reschedule")
        }

        val effectiveTriggerMillis = if (triggerAtMillis <= now) {
            now + 3_000L
        } else {
            triggerAtMillis
        }

        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return AlarmScheduleResult.Error("AlarmManager unavailable")

        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_REMINDER_ALARM
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_REMINDER_TITLE, title)
            putExtra(EXTRA_REMINDER_DESC, description)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hasExactPermission = canScheduleExactAlarms(appContext)
        return try {
            if (!hasExactPermission) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTriggerMillis, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, effectiveTriggerMillis, pendingIntent)
                }
                return AlarmScheduleResult.ExactAlarmPermissionMissing
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val showIntent = Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val showPendingIntent = PendingIntent.getActivity(
                    appContext,
                    reminderId.toInt(),
                    showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val alarmClockInfo = AlarmManager.AlarmClockInfo(effectiveTriggerMillis, showPendingIntent)
                alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, effectiveTriggerMillis, pendingIntent)
            }
            AlarmScheduleResult.Success
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm permission denied for reminder $reminderId", se)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTriggerMillis, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, effectiveTriggerMillis, pendingIntent)
                }
            } catch (fallbackEx: Exception) {
                Log.e(TAG, "Inexact alarm fallback failed for reminder $reminderId", fallbackEx)
            }
            AlarmScheduleResult.ExactAlarmPermissionMissing
        } catch (e: Exception) {
            Log.e(TAG, "Failed scheduling alarm for reminder $reminderId", e)
            AlarmScheduleResult.Error(e.message ?: appContext.getString(R.string.alarm_error_generic), e)
        }
    }

    fun cancelAlarm(context: Context, reminderId: Long) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_REMINDER_ALARM
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Failed cancelling alarm $reminderId", e)
        }
    }

    suspend fun rescheduleAllActiveRemindersSuspend(context: Context) {
        val appContext = context.applicationContext
        if (!UserManagerCompat.isUserUnlocked(appContext)) {
            Log.i(TAG, "User credential-encrypted storage locked; skipping reminder reschedule until unlock")
            return
        }
        try {
            val db = DodotaDatabase.getDatabase(appContext)
            if (DodotaDatabase.migrationErrorState.value != null) {
                Log.w(TAG, "Skipping reminder reschedule because database migration failed safely")
                return
            }
            val activeReminders = db.reminderDao().getAllRemindersSync().filter { !it.isCompleted && it.isEnabled }
            val now = System.currentTimeMillis()
            for (reminder in activeReminders) {
                val effectiveTrigger = reminder.snoozedUntilMillis ?: reminder.dueDateTimeMillis
                if (effectiveTrigger > now) {
                    scheduleExactAlarm(
                        context = appContext,
                        reminderId = reminder.id,
                        title = reminder.title,
                        description = reminder.description.ifEmpty {
                            appContext.getString(R.string.alarm_reschedule_fallback_desc)
                        },
                        triggerAtMillis = effectiveTrigger,
                        isFromBoot = true
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed rescheduling active reminders", e)
        }
    }

    /**
     * Re-schedules all active future reminders from Room database on app launch or boot.
     */
    fun rescheduleAllActiveReminders(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            rescheduleAllActiveRemindersSuspend(appContext)
        }
    }
}
