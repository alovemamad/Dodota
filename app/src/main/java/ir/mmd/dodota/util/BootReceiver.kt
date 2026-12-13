package ir.mmd.dodota.util

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import ir.mmd.dodota.ui.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action in SUPPORTED_ACTIONS) {
            Log.i(TAG, "Rescheduling active reminders due to broadcast: $action")
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val appContext = context.applicationContext ?: context
                    AlarmHelper.rescheduleAllActiveRemindersSuspend(appContext)
                    if (action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
                        WidgetUpdater.refreshAllWidgets(appContext)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error rescheduling active reminders for action $action", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
