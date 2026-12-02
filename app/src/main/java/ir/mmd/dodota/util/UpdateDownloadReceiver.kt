package ir.mmd.dodota.util

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class UpdateDownloadReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (completedId <= 0L) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefsRepo = UserPreferencesRepository(appContext)
                val prefs = prefsRepo.userPreferencesFlow.first()
                if (prefs.activeUpdateDownloadId != completedId) {
                    return@launch
                }

                val fileName = prefs.activeUpdateDownloadFileName.ifBlank { "Dodota-update.apk" }
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return@launch
                var downloadSucceeded = false
                dm.query(DownloadManager.Query().setFilterById(completedId))?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        downloadSucceeded = status == DownloadManager.STATUS_SUCCESSFUL
                    }
                }

                prefsRepo.clearActiveUpdateDownload()

                if (!downloadSucceeded) {
                    Log.w(TAG, "Update download $completedId finished without STATUS_SUCCESSFUL")
                    return@launch
                }

                val canInstall = GitHubUpdateHelper.canRequestPackageInstalls(appContext)
                val installIntent = GitHubUpdateHelper.buildInstallApkIntent(appContext, completedId, fileName)

                if (canInstall && installIntent != null) {
                    NotificationHelper.showInstallReadyNotification(appContext, fileName, installIntent)
                    try {
                        appContext.startActivity(installIntent)
                    } catch (e: Exception) {
                        Log.i(TAG, "Background Activity launch blocked; install notification posted instead", e)
                    }
                } else {
                    val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${appContext.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    NotificationHelper.showInstallReadyNotification(appContext, fileName, settingsIntent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling ACTION_DOWNLOAD_COMPLETE for id=$completedId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "UpdateDownloadReceiver"
    }
}
