package ir.mmd.dodota.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.GitHubUpdateHelper
import ir.mmd.dodota.util.GitHubUpdateResult
import ir.mmd.dodota.util.NotificationHelper
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return when (val outcome = UpdateCheckCoordinator.runSilentBackgroundCheck(context, notifyUser = true)) {
            UpdateCheckCoordinator.Outcome.SUCCESS -> Result.success()
            UpdateCheckCoordinator.Outcome.RATE_LIMITED -> Result.success()
            UpdateCheckCoordinator.Outcome.RETRY -> Result.retry()
        }
    }

    companion object {
        private const val TAG = "UpdateCheckWorker"
        const val WORK_NAME = "dodota_periodic_update_check_work"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val updateRequest = PeriodicWorkRequestBuilder<UpdateCheckWorker>(4, TimeUnit.DAYS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                updateRequest
            )
            Log.d(TAG, "Scheduled periodic update check every 4 days")
        }
    }
}

object UpdateCheckCoordinator {
    private const val TAG = "UpdateCheckCoordinator"

    enum class Outcome {
        SUCCESS,
        RATE_LIMITED,
        RETRY
    }

    suspend fun runSilentBackgroundCheck(context: Context, notifyUser: Boolean): Outcome {
        return try {
            val appContext = context.applicationContext
            val prefsRepo = UserPreferencesRepository(appContext)
            val prefs = prefsRepo.userPreferencesFlow.first()
            val repoSlug = GitHubUpdateHelper.effectiveRepoSlug(prefs.githubRepoSlug)
            val now = System.currentTimeMillis()

            when (val result = GitHubUpdateHelper.checkForUpdates(appContext, repoSlug)) {
                is GitHubUpdateResult.UpdateAvailable -> {
                    val rel = result.release
                    prefsRepo.updateLastUpdateCheck(now, rel.cleanVersion)
                    prefsRepo.savePendingUpdate(
                        versionTag = rel.versionTag,
                        versionName = rel.cleanVersion,
                        versionCode = rel.versionCode,
                        title = rel.title,
                        notes = rel.notes,
                        publishedDate = rel.publishedPersianDate,
                        releasePageUrl = rel.releasePageUrl,
                        apkUrl = rel.apkDownloadUrl.orEmpty(),
                        apkFileName = rel.apkFileName.orEmpty(),
                        apkSizeBytes = rel.apkSizeBytes
                    )

                    if (notifyUser &&
                        AlarmHelper.isNotificationPermissionGranted(appContext) &&
                        prefs.lastNotifiedUpdateVersion != rel.cleanVersion
                    ) {
                        val updatedPrefs = prefs.copy(
                            pendingUpdateVersionTag = rel.versionTag,
                            pendingUpdateVersionName = rel.cleanVersion,
                            pendingUpdateVersionCode = rel.versionCode
                        )
                        if (GitHubUpdateHelper.shouldShowAutoUpdatePrompt(updatedPrefs, now)) {
                            NotificationHelper.showUpdateAvailableNotification(
                                context = appContext,
                                versionTag = rel.versionTag,
                                notes = rel.notes
                            )
                            prefsRepo.markUpdateNotified(rel.cleanVersion)
                        }
                    }
                    Outcome.SUCCESS
                }

                is GitHubUpdateResult.UpToDate -> {
                    prefsRepo.updateLastUpdateCheck(now, result.release.cleanVersion)
                    prefsRepo.clearPendingUpdate()
                    Outcome.SUCCESS
                }

                is GitHubUpdateResult.TagOnlyInfo -> {
                    prefsRepo.updateLastUpdateCheck(now, GitHubUpdateHelper.cleanVersionName(result.latestTag))
                    Outcome.SUCCESS
                }

                is GitHubUpdateResult.NoReleaseYet -> {
                    prefsRepo.updateLastUpdateCheck(now, "")
                    Outcome.SUCCESS
                }

                is GitHubUpdateResult.Error -> {
                    if (result.isRateLimit) {
                        Log.i(TAG, "Silent update check hit GitHub rate limit (403/429); ignoring quietly.")
                        Outcome.RATE_LIMITED
                    } else if (result.isNetworkError) {
                        Log.i(TAG, "Silent update check skipped due to network unavailability.")
                        Outcome.RETRY
                    } else {
                        Log.w(TAG, "Silent update check returned error: ${result.message}")
                        Outcome.SUCCESS
                    }
                }

                GitHubUpdateResult.Idle, GitHubUpdateResult.Loading -> Outcome.SUCCESS
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected exception during silent update check", e)
            Outcome.RETRY
        }
    }
}
