package ir.mmd.dodota.util

import android.content.Context

interface AlarmScheduler {
    fun cancelReminder(reminderId: Long)
    fun scheduleReminder(
        reminderId: Long,
        title: String,
        description: String,
        triggerAtMillis: Long
    ): AlarmScheduleResult
}

class AndroidAlarmScheduler(context: Context) : AlarmScheduler {
    private val appContext = context.applicationContext

    override fun cancelReminder(reminderId: Long) {
        AlarmHelper.cancelAlarm(appContext, reminderId)
    }

    override fun scheduleReminder(
        reminderId: Long,
        title: String,
        description: String,
        triggerAtMillis: Long
    ): AlarmScheduleResult {
        return AlarmHelper.scheduleExactAlarm(
            context = appContext,
            reminderId = reminderId,
            title = title,
            description = description,
            triggerAtMillis = triggerAtMillis
        )
    }
}
