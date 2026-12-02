package ir.mmd.dodota

import com.squareup.moshi.Moshi
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.util.GitHubUpdateHelper
import ir.mmd.dodota.util.LatestUpdateManifestDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class PhaseBUpdateLogicTest {

    @Test
    fun versionComparison_respectsVersionCodeAndVersionName() {
        assertTrue(
            GitHubUpdateHelper.isRemoteUpdateNewer(
                remoteVersionName = "1.0.1",
                remoteVersionCode = 10002,
                currentVersionName = "1.0.1",
                currentVersionCode = 10001
            )
        )
        assertFalse(
            GitHubUpdateHelper.isRemoteUpdateNewer(
                remoteVersionName = "1.0.9",
                remoteVersionCode = 10000,
                currentVersionName = "1.0.1",
                currentVersionCode = 10001
            )
        )
        assertTrue(
            GitHubUpdateHelper.isRemoteUpdateNewer(
                remoteVersionName = "1.0.2",
                remoteVersionCode = 0,
                currentVersionName = "1.0.1",
                currentVersionCode = 10001
            )
        )
    }

    @Test
    fun extractVersionCodeFromBody_parsesMetadataLine() {
        val body = "تغییرات جدید\nBuild metadata: versionCode=10042\nموارد دیگر"
        assertEquals(10042, GitHubUpdateHelper.extractVersionCodeFromBody(body))
        assertEquals(0, GitHubUpdateHelper.extractVersionCodeFromBody("بدون کد نسخه"))
    }

    @Test
    fun fourDayCooldownAndAutoCheckInterval_behaveCorrectly() {
        val now = 2_000_000_000_000L
        val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)
        val fourDaysAgo = now - TimeUnit.DAYS.toMillis(4)

        assertTrue(GitHubUpdateHelper.shouldAutoCheckOnLaunch(0L, now))
        assertFalse(GitHubUpdateHelper.shouldAutoCheckOnLaunch(twoDaysAgo, now))
        assertTrue(GitHubUpdateHelper.shouldAutoCheckOnLaunch(fourDaysAgo, now))

        val basePrefs = UserPreferences(
            pendingUpdateVersionTag = "v9.9.9",
            pendingUpdateVersionName = "9.9.9",
            pendingUpdateVersionCode = 90909
        )
        assertTrue(GitHubUpdateHelper.shouldShowAutoUpdatePrompt(basePrefs, now))

        // Dismissed 2 days ago for same 9.9.9 -> stay hidden
        val dismissedRecently = basePrefs.copy(
            dismissedUpdateVersion = "9.9.9",
            dismissedUpdateAtMillis = twoDaysAgo
        )
        assertFalse(GitHubUpdateHelper.shouldShowAutoUpdatePrompt(dismissedRecently, now))

        // Dismissed 4 days ago for same 9.9.9 -> show again
        val cooldownExpired = dismissedRecently.copy(dismissedUpdateAtMillis = fourDaysAgo)
        assertTrue(GitHubUpdateHelper.shouldShowAutoUpdatePrompt(cooldownExpired, now))

        // Newer version 10.0.0 arrived within 2 days -> show immediately
        val newerVersionArrived = dismissedRecently.copy(
            pendingUpdateVersionTag = "v10.0.0",
            pendingUpdateVersionName = "10.0.0",
            pendingUpdateVersionCode = 100000
        )
        assertTrue(GitHubUpdateHelper.shouldShowAutoUpdatePrompt(newerVersionArrived, now))
    }

    @Test
    fun latestUpdateManifestDto_parsesViaMoshiCodegen() {
        val moshi = Moshi.Builder().build()
        val adapter = moshi.adapter(LatestUpdateManifestDto::class.java)
        val json = """
            {
              "versionCode": 10005,
              "versionName": "1.0.5",
              "tagName": "v1.0.5",
              "apkFileName": "Dodota-v1.0.5-release.apk",
              "apkSizeBytes": 14500000,
              "releaseNotes": "بهبود سرعت"
            }
        """.trimIndent()
        val dto = adapter.fromJson(json)
        assertNotNull(dto)
        assertEquals(10005, dto?.versionCode)
        assertEquals("1.0.5", dto?.versionName)
    }
}
