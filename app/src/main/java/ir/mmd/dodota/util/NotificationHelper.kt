package ir.mmd.dodota.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.mmd.dodota.MainActivity
import ir.mmd.dodota.R

object NotificationHelper {

    private const val TAG = "NotificationHelper"
    private const val CHANNEL_ID = "dodota_reminders_channel"

    private const val UPDATE_CHANNEL_ID = "dodota_updates_channel"
    const val ACTION_OPEN_UPDATE = "ir.mmd.dodota.ACTION_OPEN_UPDATE"
    const val UPDATE_AVAILABLE_NOTIF_ID = 884411
    const val UPDATE_INSTALL_NOTIF_ID = 884412

    fun createNotificationChannels(context: Context) {
        createNotificationChannel(context)
        createUpdateChannel(context)
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_reminders_channel_name),
                importance
            ).apply {
                description = context.getString(R.string.notif_reminders_channel_desc)
                enableVibration(true)
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun createUpdateChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                UPDATE_CHANNEL_ID,
                context.getString(R.string.notif_updates_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_updates_channel_desc)
            }
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showFinancialNotification(
        context: Context,
        notificationId: Int,
        title: String,
        message: String
    ) {
        createNotificationChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (e: Exception) {
            Log.w(TAG, "Failed displaying financial notification $notificationId", e)
        }
    }

    fun showUpdateAvailableNotification(
        context: Context,
        versionTag: String,
        notes: String
    ) {
        if (!AlarmHelper.isNotificationPermissionGranted(context)) return
        createUpdateChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_UPDATE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_AVAILABLE_NOTIF_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = if (notes.isNotBlank()) {
            context.getString(
                R.string.notif_update_available_body_with_notes,
                versionTag,
                notes.take(120)
            )
        } else {
            context.getString(R.string.notif_update_available_body, versionTag)
        }

        val builder = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_update_available_title))
            .setContentText(context.getString(R.string.notif_update_available_short, versionTag))
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        try {
            NotificationManagerCompat.from(context).notify(UPDATE_AVAILABLE_NOTIF_ID, builder.build())
        } catch (e: Exception) {
            Log.w(TAG, "Failed showing update available notification", e)
        }
    }

    fun showInstallReadyNotification(
        context: Context,
        fileName: String,
        installIntent: Intent
    ) {
        if (!AlarmHelper.isNotificationPermissionGranted(context)) return
        createUpdateChannel(context)

        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_INSTALL_NOTIF_ID,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_install_ready_title))
            .setContentText(context.getString(R.string.notif_install_ready_text, fileName))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        try {
            NotificationManagerCompat.from(context).notify(UPDATE_INSTALL_NOTIF_ID, builder.build())
        } catch (e: Exception) {
            Log.w(TAG, "Failed showing APK install-ready notification", e)
        }
    }
}
