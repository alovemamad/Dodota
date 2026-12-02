package ir.mmd.dodota

import android.app.Application
import android.util.Log
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.NotificationHelper
import ir.mmd.dodota.util.ReminderAlarmReceiver
import ir.mmd.dodota.worker.NightlyBackupWorker
import ir.mmd.dodota.worker.UpdateCheckWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DodotaApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createNotificationChannels(this)
        ReminderAlarmReceiver.ensureAlarmChannel(this)
        AlarmHelper.rescheduleAllActiveReminders(this)
        appScope.launch {
            try {
                NightlyBackupWorker.schedule(this@DodotaApplication)
            } catch (t: Throwable) {
                Log.e("DodotaApplication", "Failed scheduling NightlyBackupWorker on startup", t)
            }
            try {
                UpdateCheckWorker.schedule(this@DodotaApplication)
            } catch (t: Throwable) {
                Log.e("DodotaApplication", "Failed scheduling UpdateCheckWorker on startup", t)
            }
        }
    }
}
