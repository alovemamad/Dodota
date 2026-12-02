package ir.mmd.dodota.util

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.ServiceCompat
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AlarmRingService : Service() {

    companion object {
        private const val TAG = "AlarmRingService"
        const val ACTION_START = "ir.mmd.dodota.service.ACTION_START_ALARM"
        const val ACTION_STOP = "ir.mmd.dodota.service.ACTION_STOP_ALARM"
        const val EXTRA_IS_TEST_PREVIEW = "extra_is_test_preview"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var playbackJob: Job? = null
    private var currentNotifId: Int = ReminderAlarmReceiver.DEFAULT_ALARM_NOTIF_ID

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val reminderId = intent?.getLongExtra(AlarmHelper.EXTRA_REMINDER_ID, 0L) ?: 0L
        val rawNotifId = intent?.getIntExtra(
            ReminderAlarmReceiver.EXTRA_NOTIFICATION_ID,
            ReminderAlarmReceiver.DEFAULT_ALARM_NOTIF_ID
        ) ?: ReminderAlarmReceiver.DEFAULT_ALARM_NOTIF_ID
        val safeNotifId = (rawNotifId and 0x0FFFFFFF).coerceAtLeast(1)
        currentNotifId = safeNotifId

        val title = intent?.getStringExtra(AlarmHelper.EXTRA_REMINDER_TITLE)
            ?: getString(R.string.alarm_default_title)
        val desc = intent?.getStringExtra(AlarmHelper.EXTRA_REMINDER_DESC)
            ?: getString(R.string.alarm_default_desc)
        val isTestPreview = intent?.getBooleanExtra(EXTRA_IS_TEST_PREVIEW, false) ?: false

        // Must enter foreground synchronously before any async DataStore read
        ReminderAlarmReceiver.ensureAlarmChannel(this)
        val initialNotification = ReminderAlarmReceiver.buildAlarmNotification(
            context = this,
            reminderId = reminderId,
            notifId = safeNotifId,
            title = title,
            message = desc,
            channelVersion = 4,
            snoozeMinutes = 10,
            vibrateEnabled = true,
            includeFullScreenIntent = !isTestPreview
        )
        ServiceCompat.startForeground(
            this,
            safeNotifId,
            initialNotification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
        )

        AlarmSoundManager.updateActiveState(
            ActiveAlarmInfo(
                reminderId = reminderId,
                notifId = safeNotifId,
                title = title,
                desc = desc,
                isTestPreview = isTestPreview
            )
        )

        playbackJob?.cancel()
        playbackJob = serviceScope.launch {
            val prefs = try {
                UserPreferencesRepository(applicationContext).userPreferencesFlow.first()
            } catch (e: Exception) {
                Log.w(TAG, "Failed loading user preferences for alarm playback; using defaults", e)
                UserPreferences()
            }

            acquireWakeLock((prefs.alarmRingDurationSeconds + 15) * 1000L)

            // Update foreground notification with exact user preferences & channel version
            ReminderAlarmReceiver.ensureAlarmChannel(
                context = this@AlarmRingService,
                channelVersion = prefs.alarmChannelVersion,
                vibrateEnabled = prefs.alarmVibrateEnabled
            )
            val configuredNotif = ReminderAlarmReceiver.buildAlarmNotification(
                context = this@AlarmRingService,
                reminderId = reminderId,
                notifId = safeNotifId,
                title = title,
                message = desc,
                channelVersion = prefs.alarmChannelVersion,
                snoozeMinutes = prefs.alarmSnoozeMinutes,
                vibrateEnabled = prefs.alarmVibrateEnabled,
                includeFullScreenIntent = !isTestPreview
            )
            try {
                ServiceCompat.startForeground(
                    this@AlarmRingService,
                    safeNotifId,
                    configuredNotif,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    } else {
                        0
                    }
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed updating foreground alarm notification", e)
            }

            startLoopingMediaPlayer(prefs.alarmRingtoneUri)
            if (prefs.alarmVibrateEnabled) {
                startVibration()
            } else {
                stopVibration()
            }

            val ringDurationMs = prefs.alarmRingDurationSeconds.coerceIn(10, 300) * 1000L
            delay(ringDurationMs)
            stopSelfCleanly()
        }

        return START_NOT_STICKY
    }

    private fun startLoopingMediaPlayer(preferredUriString: String) {
        stopMediaPlayer()

        val candidates = buildList {
            if (preferredUriString.isNotBlank()) {
                runCatching { Uri.parse(preferredUriString) }.getOrNull()?.let { add(it) }
            }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let { add(it) }
            add(Settings.System.DEFAULT_ALARM_ALERT_URI)
        }.distinct()

        for (uri in candidates) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(applicationContext, uri)
                    isLooping = true
                    setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                        true
                    }
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (e: Exception) {
                Log.w(TAG, "Failed starting alarm MediaPlayer with URI: $uri", e)
            }
        }
    }

    private fun startVibration() {
        stopVibration()
        try {
            val pattern = longArrayOf(0, 800, 400, 800, 400)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val v = vm?.defaultVibrator
                vibrator = v
                v?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator = v
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(pattern, 0)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed starting alarm vibration", e)
        }
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        releaseWakeLock()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dodota:alarm_ring_wakelock").apply {
                setReferenceCounted(false)
                acquire(timeoutMs.coerceIn(15_000L, 360_000L))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed acquiring alarm wake lock", e)
        }
    }

    private fun stopMediaPlayer() {
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed stopping MediaPlayer", e)
        } finally {
            mediaPlayer = null
        }
    }

    private fun stopVibration() {
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Failed stopping Vibrator", e)
        } finally {
            vibrator = null
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed releasing wake lock", e)
        } finally {
            wakeLock = null
        }
    }

    private fun stopSelfCleanly() {
        playbackJob?.cancel()
        stopMediaPlayer()
        stopVibration()
        releaseWakeLock()
        AlarmSoundManager.updateActiveState(null)
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
            Log.w(TAG, "Failed stopping foreground state", e)
        }
        stopSelf()
    }

    override fun onDestroy() {
        playbackJob?.cancel()
        stopMediaPlayer()
        stopVibration()
        releaseWakeLock()
        AlarmSoundManager.updateActiveState(null)
        serviceScope.cancel()
        super.onDestroy()
    }
}
