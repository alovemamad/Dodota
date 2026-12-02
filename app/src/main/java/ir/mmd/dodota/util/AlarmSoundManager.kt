package ir.mmd.dodota.util

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import ir.mmd.dodota.R
import ir.mmd.dodota.data.local.DodotaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ActiveAlarmInfo(
    val reminderId: Long,
    val notifId: Int,
    val title: String,
    val desc: String,
    val triggerTimeMillis: Long = System.currentTimeMillis(),
    val isTestPreview: Boolean = false
)

object AlarmSoundManager {

    private const val TAG = "AlarmSoundManager"

    private val _activeAlarmState = MutableStateFlow<ActiveAlarmInfo?>(null)
    val activeAlarmState: StateFlow<ActiveAlarmInfo?> = _activeAlarmState.asStateFlow()

    internal fun updateActiveState(info: ActiveAlarmInfo?) {
        _activeAlarmState.value = info
    }

    /**
     * Populates active alarm dialog state without starting or restarting audio playback.
     */
    fun showAlarmDialogOnly(
        reminderId: Long,
        notifId: Int,
        title: String,
        desc: String
    ) {
        if (_activeAlarmState.value == null) {
            _activeAlarmState.value = ActiveAlarmInfo(
                reminderId = reminderId,
                notifId = notifId,
                title = title,
                desc = desc
            )
        }
    }

    fun startAlarm(
        context: Context,
        reminderId: Long,
        notifId: Int,
        title: String,
        desc: String,
        isTestPreview: Boolean = false
    ) {
        startAlarmService(context, reminderId, notifId, title, desc, isTestPreview)
    }

    /**
     * Starts foreground AlarmRingService with looping alarm audio and vibration.
     */
    fun startAlarmService(
        context: Context,
        reminderId: Long,
        notifId: Int,
        title: String,
        desc: String,
        isTestPreview: Boolean = false
    ) {
        val appContext = context.applicationContext
        val safeNotifId = (notifId and 0x0FFFFFFF).coerceAtLeast(1)

        _activeAlarmState.value = ActiveAlarmInfo(
            reminderId = reminderId,
            notifId = safeNotifId,
            title = title,
            desc = desc,
            isTestPreview = isTestPreview
        )

        val serviceIntent = Intent(appContext, AlarmRingService::class.java).apply {
            action = AlarmRingService.ACTION_START
            putExtra(AlarmHelper.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderAlarmReceiver.EXTRA_NOTIFICATION_ID, safeNotifId)
            putExtra(AlarmHelper.EXTRA_REMINDER_TITLE, title)
            putExtra(AlarmHelper.EXTRA_REMINDER_DESC, desc)
            putExtra(AlarmRingService.EXTRA_IS_TEST_PREVIEW, isTestPreview)
        }

        try {
            ContextCompat.startForegroundService(appContext, serviceIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Could not start AlarmRingService; falling back to notification only", e)
            ReminderAlarmReceiver.showAlarmNotification(
                context = appContext,
                reminderId = reminderId,
                notifId = safeNotifId,
                title = title,
                message = desc,
                includeFullScreenIntent = !isTestPreview
            )
        }
    }

    /**
     * Stops AlarmRingService, cancels notification, clears active alarm UI state, and clears snooze.
     */
    fun stopAlarm(context: Context, notifId: Int? = null, clearSnoozeForReminderId: Long? = null) {
        val appContext = context.applicationContext
        val current = _activeAlarmState.value

        try {
            appContext.stopService(Intent(appContext, AlarmRingService::class.java))
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping AlarmRingService", e)
        }

        try {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val targetNotifId = notifId?.takeIf { it != 0 } ?: current?.notifId ?: 0
            if (targetNotifId != 0) {
                nm.cancel(targetNotifId)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed cancelling alarm notification", e)
        }

        val reminderIdToClear = clearSnoozeForReminderId ?: current?.reminderId
        if (reminderIdToClear != null && reminderIdToClear > 0L) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    DodotaDatabase.getDatabase(appContext)
                        .reminderDao()
                        .updateSnoozeTime(reminderIdToClear, null)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed clearing snooze timestamp for reminder $reminderIdToClear", e)
                }
            }
        }

        _activeAlarmState.value = null
    }

    /**
     * Stops current alarm sound, persists snooze time in Room, and reschedules exact alarm.
     */
    fun snoozeAlarm(
        context: Context,
        reminderId: Long,
        title: String,
        desc: String,
        notifId: Int? = null,
        minutes: Int = 10
    ) {
        val appContext = context.applicationContext
        val safeMinutes = minutes.coerceIn(1, 60)
        stopAlarm(appContext, notifId, clearSnoozeForReminderId = null)

        val triggerTime = System.currentTimeMillis() + (safeMinutes * 60 * 1000L)
        val validReminderId = if (reminderId > 0L) reminderId else System.currentTimeMillis()

        if (reminderId > 0L) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    DodotaDatabase.getDatabase(appContext)
                        .reminderDao()
                        .updateSnoozeTime(reminderId, triggerTime)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed persisting snooze timestamp for reminder $reminderId", e)
                }
            }
        }

        AlarmHelper.scheduleExactAlarm(
            context = appContext,
            reminderId = validReminderId,
            title = title,
            description = desc,
            triggerAtMillis = triggerTime
        )

        try {
            val msg = appContext.getString(
                R.string.alarm_snoozed_toast,
                PersianNumberFormatter.formatDigits(safeMinutes)
            )
            Toast.makeText(appContext, msg, Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Log.d(TAG, "Toast skipped in background", e)
        }
    }
}
