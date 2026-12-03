package ir.mmd.dodota.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.annotation.Keep
import androidx.core.content.FileProvider
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import ir.mmd.dodota.BuildConfig
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@Keep
@JsonClass(generateAdapter = true)
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @Json(name = "browser_download_url")
    val browserDownloadUrl: String = "",
    @Json(name = "content_type")
    val contentType: String = ""
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "tag_name")
    val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @Json(name = "published_at")
    val publishedAt: String? = null,
    @Json(name = "html_url")
    val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubTagDto(
    val name: String = ""
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubRepoDto(
    @Json(name = "full_name")
    val fullName: String = "",
    @Json(name = "html_url")
    val htmlUrl: String = "",
    @Json(name = "default_branch")
    val defaultBranch: String = "main"
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunDto(
    val id: Long = 0L,
    val name: String? = null,
    @Json(name = "html_url")
    val htmlUrl: String = "",
    @Json(name = "run_number")
    val runNumber: Int = 0,
    @Json(name = "created_at")
    val createdAt: String? = null
)

@Keep
@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunsDto(
    @Json(name = "workflow_runs")
    val workflowRuns: List<GitHubWorkflowRunDto> = emptyList()
)

@Keep
@JsonClass(generateAdapter = true)
data class LatestUpdateManifestDto(
    val versionCode: Int = 0,
    val versionName: String = "",
    val tagName: String = "",
    val apkFileName: String = "",
    val apkSizeBytes: Long = 0L,
    val releaseNotes: String = ""
)

interface GitHubApiService {
    @GET("repos/{owner}/{repo}/releases/latest")
    suspend fun getLatestRelease(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): Response<GitHubReleaseDto>

    @GET("repos/{owner}/{repo}/releases")
    suspend fun getReleases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 5
    ): Response<List<GitHubReleaseDto>>

    @GET("repos/{owner}/{repo}/tags")
    suspend fun getTags(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 3
    ): Response<List<GitHubTagDto>>

    @GET("repos/{owner}/{repo}")
    suspend fun getRepoInfo(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): Response<GitHubRepoDto>

    @GET("repos/{owner}/{repo}/actions/runs")
    suspend fun getSuccessfulRuns(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("status") status: String = "success",
        @Query("per_page") perPage: Int = 1
    ): Response<GitHubWorkflowRunsDto>

    @GET
    suspend fun downloadLatestManifest(@Url url: String): Response<LatestUpdateManifestDto>
}

data class GitHubReleaseInfo(
    val repoSlug: String,
    val versionTag: String,
    val cleanVersion: String,
    val versionCode: Int = 0,
    val title: String,
    val notes: String,
    val publishedPersianDate: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long
)

sealed interface ApkInstallResult {
    data object Launched : ApkInstallResult
    data object NeedsUnknownSourcesPermission : ApkInstallResult
    data object FileNotReady : ApkInstallResult
    data class Error(val message: String) : ApkInstallResult
}

sealed interface GitHubUpdateResult {
    data object Idle : GitHubUpdateResult
    data object Loading : GitHubUpdateResult
    data class UpdateAvailable(val release: GitHubReleaseInfo) : GitHubUpdateResult
    data class UpToDate(val release: GitHubReleaseInfo) : GitHubUpdateResult
    data class TagOnlyInfo(
        val repoSlug: String,
        val latestTag: String,
        val isNewer: Boolean,
        val releasesPageUrl: String,
        val actionsUrl: String
    ) : GitHubUpdateResult
    data class NoReleaseYet(
        val repoSlug: String,
        val latestRunNumber: Int?,
        val latestRunDatePersian: String?,
        val latestRunUrl: String?,
        val releasesPageUrl: String,
        val actionsUrl: String
    ) : GitHubUpdateResult
    data class Error(
        val message: String,
        val isRateLimit: Boolean = false,
        val isNetworkError: Boolean = false
    ) : GitHubUpdateResult
}

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(
        val downloadId: Long,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : ApkDownloadState
    data class Completed(val fileName: String) : ApkDownloadState
    data class Failed(val message: String) : ApkDownloadState
}

object GitHubUpdateHelper {

    private const val TAG = "GitHubUpdateHelper"
    const val PROJECT_GITHUB_REPO = "alovemamad/Dodota"
    val UPDATE_INTERVAL_MILLIS: Long = TimeUnit.DAYS.toMillis(4)

    private val moshi: Moshi by lazy {
        Moshi.Builder().build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .cache(null)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Accept", "application/vnd.github+json")
                    .header("Cache-Control", "no-cache, no-store, max-age=0")
                    .header("Pragma", "no-cache")
                    .header("User-Agent", "Dodota-Android/${BuildConfig.VERSION_NAME}")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    private val rawAssetHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .cache(null)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Cache-Control", "no-cache, no-store, max-age=0")
                    .header("Pragma", "no-cache")
                    .header("User-Agent", "Dodota-Android/${BuildConfig.VERSION_NAME}")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    private val apiService: GitHubApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubApiService::class.java)
    }

    private val manifestService: GitHubApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://github.com/")
            .client(rawAssetHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubApiService::class.java)
    }

    fun effectiveRepoSlug(savedSlug: String = ""): String {
        val cleanedSaved = normalizeRepoSlug(savedSlug)
        if (!cleanedSaved.isNullOrBlank()) return cleanedSaved
        val cleanedDefault = normalizeRepoSlug(BuildConfig.DEFAULT_GITHUB_REPO)
        if (!cleanedDefault.isNullOrBlank()) return cleanedDefault
        return PROJECT_GITHUB_REPO
    }

    fun normalizeRepoSlug(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        val withoutProtocol = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("github.com/")
            .trim('/')

        val segments = withoutProtocol.split("/").filter { it.isNotBlank() }
        if (segments.size < 2) return null

        val owner = segments[0].trim()
        val repo = segments[1].trim().removeSuffix(".git")
        val validRegex = Regex("^[A-Za-z0-9_.-]+$")
        if (!validRegex.matches(owner) || !validRegex.matches(repo)) return null

        return "$owner/$repo"
    }

    fun cleanVersionName(tagOrVersion: String): String {
        return tagOrVersion.trim().removePrefix("v").removePrefix("V")
    }

    fun compareSemanticVersions(remoteVersion: String, currentVersion: String): Int {
        val remoteParts = extractVersionSegments(remoteVersion)
        val currentParts = extractVersionSegments(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    private fun extractVersionSegments(version: String): List<Int> {
        val cleaned = cleanVersionName(version)
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').map { segment ->
            segment.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun extractVersionCodeFromBody(body: String?): Int {
        if (body.isNullOrBlank()) return 0
        val regex = Regex("""(?:versionCode|کد\s*نسخه)\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
        val match = regex.find(body) ?: return 0
        return match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
    }

    fun isRemoteUpdateNewer(
        remoteVersionName: String,
        remoteVersionCode: Int,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean {
        if (remoteVersionCode > 0) {
            if (remoteVersionCode > currentVersionCode) return true
            if (remoteVersionCode < currentVersionCode) return false
        }
        return compareSemanticVersions(remoteVersionName, currentVersionName) > 0
    }

    fun shouldAutoCheckOnLaunch(lastCheckMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (lastCheckMillis <= 0L) return true
        return (nowMillis - lastCheckMillis) >= UPDATE_INTERVAL_MILLIS
    }

    fun shouldShowAutoUpdatePrompt(prefs: UserPreferences, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (prefs.pendingUpdateVersionName.isBlank()) return false
        if (!isRemoteUpdateNewer(prefs.pendingUpdateVersionName, prefs.pendingUpdateVersionCode)) {
            return false
        }
        val dismissedVersion = prefs.dismissedUpdateVersion
        if (dismissedVersion.isBlank()) return true
        if (compareSemanticVersions(prefs.pendingUpdateVersionName, dismissedVersion) > 0) {
            return true
        }
        return (nowMillis - prefs.dismissedUpdateAtMillis) >= UPDATE_INTERVAL_MILLIS
    }

    fun UserPreferences.toPendingReleaseInfo(): GitHubReleaseInfo? {
        if (pendingUpdateVersionName.isBlank()) return null
        return GitHubReleaseInfo(
            repoSlug = effectiveRepoSlug(githubRepoSlug),
            versionTag = pendingUpdateVersionTag.ifBlank { "v$pendingUpdateVersionName" },
            cleanVersion = pendingUpdateVersionName,
            versionCode = pendingUpdateVersionCode,
            title = pendingUpdateTitle.ifBlank { pendingUpdateVersionTag.ifBlank { pendingUpdateVersionName } },
            notes = pendingUpdateNotes,
            publishedPersianDate = pendingUpdatePublishedDate,
            releasePageUrl = pendingUpdateReleaseUrl.ifBlank { "https://github.com/${effectiveRepoSlug(githubRepoSlug)}/releases" },
            apkDownloadUrl = pendingUpdateApkUrl.takeIf { it.isNotBlank() },
            apkFileName = pendingUpdateApkFileName.takeIf { it.isNotBlank() },
            apkSizeBytes = pendingUpdateApkSizeBytes
        )
    }

    fun formatIsoDateToPersian(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return ""
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = parser.parse(isoTimestamp) ?: return ""
            PersianDateHelper.formatToPersianDate(date.time)
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing ISO date '$isoTimestamp'", e)
            ""
        }
    }

    fun formatFileSizeMb(context: Context, bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return context.getString(R.string.update_size_mb, String.format(Locale.US, "%.1f", mb))
    }

    suspend fun checkForUpdates(
        context: Context,
        rawSlug: String = effectiveRepoSlug()
    ): GitHubUpdateResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val normalized = normalizeRepoSlug(rawSlug) ?: PROJECT_GITHUB_REPO
        val parts = normalized.split("/")
        val owner = parts[0]
        val repo = parts[1]
        val releasesUrl = "https://github.com/$normalized/releases"
        val actionsUrl = "https://github.com/$normalized/actions"

        try {
            suspend fun tryDirectManifestFallback(): GitHubUpdateResult? {
                return try {
                    val manifestUrl = "https://github.com/$normalized/releases/latest/download/latest.json"
                    val resp = manifestService.downloadLatestManifest(manifestUrl)
                    val dto = if (resp.isSuccessful) resp.body() else null
                    if (dto != null && (dto.versionName.isNotBlank() || dto.tagName.isNotBlank())) {
                        val tag = dto.tagName.ifBlank { "v${cleanVersionName(dto.versionName)}" }
                        val cleanVer = cleanVersionName(dto.versionName.ifBlank { tag })
                        val apkName = dto.apkFileName.ifBlank { "Dodota-v$cleanVer-release.apk" }
                        val apkUrl = "https://github.com/$normalized/releases/download/$tag/$apkName"
                        val info = GitHubReleaseInfo(
                            repoSlug = normalized,
                            versionTag = tag,
                            cleanVersion = cleanVer,
                            versionCode = dto.versionCode,
                            title = "Release $tag",
                            notes = dto.releaseNotes.trim(),
                            publishedPersianDate = "",
                            releasePageUrl = "$releasesUrl/tag/$tag",
                            apkDownloadUrl = apkUrl,
                            apkFileName = apkName,
                            apkSizeBytes = dto.apkSizeBytes
                        )
                        if (isRemoteUpdateNewer(cleanVer, dto.versionCode)) {
                            GitHubUpdateResult.UpdateAvailable(info)
                        } else {
                            GitHubUpdateResult.UpToDate(info)
                        }
                    } else {
                        null
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Direct latest.json fallback failed for $normalized", e)
                    null
                }
            }

            val releasesResponse = apiService.getReleases(owner, repo, perPage = 30)
            val releaseDto: GitHubReleaseDto? = when {
                releasesResponse.isSuccessful -> {
                    val candidates = releasesResponse.body().orEmpty().filter { !it.draft && it.tagName.isNotBlank() }
                    val stable = candidates.filter { !it.prerelease }
                    val pool = stable.ifEmpty { candidates }
                    val bestFromList = pool.maxWithOrNull { a, b ->
                        val cmp = compareSemanticVersions(a.tagName, b.tagName)
                        if (cmp != 0) return@maxWithOrNull cmp
                        val aCode = extractVersionCodeFromBody(a.body)
                        val bCode = extractVersionCodeFromBody(b.body)
                        if (aCode != bCode) return@maxWithOrNull aCode.compareTo(bCode)
                        val aHasApk = a.assets.any { it.name.endsWith(".apk", ignoreCase = true) }
                        val bHasApk = b.assets.any { it.name.endsWith(".apk", ignoreCase = true) }
                        if (aHasApk != bHasApk) return@maxWithOrNull aHasApk.compareTo(bHasApk)
                        (a.publishedAt ?: "").compareTo(b.publishedAt ?: "")
                    }
                    bestFromList ?: run {
                        val latestResp = apiService.getLatestRelease(owner, repo)
                        if (latestResp.isSuccessful) latestResp.body() else null
                    }
                }
                releasesResponse.code() == 403 || releasesResponse.code() == 429 -> {
                    tryDirectManifestFallback()?.let { return@withContext it }
                    return@withContext GitHubUpdateResult.Error(
                        message = appContext.getString(R.string.update_err_rate_limit),
                        isRateLimit = true
                    )
                }
                else -> {
                    val latestResponse = apiService.getLatestRelease(owner, repo)
                    when {
                        latestResponse.isSuccessful -> latestResponse.body()
                        latestResponse.code() == 403 || latestResponse.code() == 429 -> {
                            tryDirectManifestFallback()?.let { return@withContext it }
                            return@withContext GitHubUpdateResult.Error(
                                message = appContext.getString(R.string.update_err_rate_limit),
                                isRateLimit = true
                            )
                        }
                        latestResponse.code() == 404 -> null
                        else -> {
                            tryDirectManifestFallback()?.let { return@withContext it }
                            return@withContext GitHubUpdateResult.Error(
                                message = appContext.getString(
                                    R.string.update_err_github_code,
                                    PersianNumberFormatter.formatDigits(latestResponse.code())
                                )
                            )
                        }
                    }
                }
            }

            if (releaseDto != null && releaseDto.tagName.isNotBlank()) {
                val apkAsset = releaseDto.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) && it.name.contains("release", ignoreCase = true)
                } ?: releaseDto.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true)
                }

                // Try fetching latest.json manifest attached to the release for authoritative versionCode & metadata
                val manifestAsset = releaseDto.assets.firstOrNull {
                    it.name.equals("latest.json", ignoreCase = true)
                }
                val manifestDto: LatestUpdateManifestDto? = if (manifestAsset?.browserDownloadUrl?.isNotBlank() == true) {
                    try {
                        val resp = manifestService.downloadLatestManifest(manifestAsset.browserDownloadUrl)
                        if (resp.isSuccessful) resp.body() else null
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed fetching latest.json manifest; falling back to release metadata", e)
                        null
                    }
                } else null

                val remoteVersionCode = manifestDto?.versionCode?.takeIf { it > 0 }
                    ?: extractVersionCodeFromBody(releaseDto.body)
                val cleanRemote = cleanVersionName(
                    manifestDto?.versionName?.takeIf { it.isNotBlank() } ?: releaseDto.tagName
                )
                val resolvedTag = manifestDto?.tagName?.takeIf { it.isNotBlank() } ?: releaseDto.tagName
                val rawBody = releaseDto.body?.trim().orEmpty()
                    .lines()
                    .filterNot { it.trim().startsWith("Build metadata: versionCode=", ignoreCase = true) }
                    .joinToString("\n")
                    .trim()
                val effectiveNotes = rawBody.ifBlank { manifestDto?.releaseNotes?.trim().orEmpty() }

                val info = GitHubReleaseInfo(
                    repoSlug = normalized,
                    versionTag = resolvedTag,
                    cleanVersion = cleanRemote,
                    versionCode = remoteVersionCode,
                    title = releaseDto.name?.takeIf { it.isNotBlank() } ?: resolvedTag,
                    notes = effectiveNotes,
                    publishedPersianDate = formatIsoDateToPersian(releaseDto.publishedAt),
                    releasePageUrl = releaseDto.htmlUrl.ifBlank { releasesUrl },
                    apkDownloadUrl = apkAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
                    apkFileName = apkAsset?.name?.takeIf { it.isNotBlank() } ?: manifestDto?.apkFileName?.takeIf { it.isNotBlank() },
                    apkSizeBytes = (apkAsset?.size ?: 0L).takeIf { it > 0L } ?: (manifestDto?.apkSizeBytes ?: 0L)
                )

                val isNewer = isRemoteUpdateNewer(
                    remoteVersionName = cleanRemote,
                    remoteVersionCode = remoteVersionCode
                )
                return@withContext if (isNewer) {
                    GitHubUpdateResult.UpdateAvailable(info)
                } else {
                    GitHubUpdateResult.UpToDate(info)
                }
            }

            val repoResp = apiService.getRepoInfo(owner, repo)
            if (repoResp.code() == 403 || repoResp.code() == 429) {
                return@withContext GitHubUpdateResult.Error(
                    message = appContext.getString(R.string.update_err_rate_limit),
                    isRateLimit = true
                )
            }
            if (repoResp.code() == 404) {
                return@withContext GitHubUpdateResult.Error(
                    appContext.getString(R.string.update_err_repo_unavailable, normalized)
                )
            }
            if (!repoResp.isSuccessful) {
                return@withContext GitHubUpdateResult.Error(
                    appContext.getString(
                        R.string.update_err_repo_code,
                        PersianNumberFormatter.formatDigits(repoResp.code())
                    )
                )
            }

            val tagsResp = apiService.getTags(owner, repo, perPage = 20)
            val latestTag = if (tagsResp.isSuccessful) {
                tagsResp.body().orEmpty()
                    .map { it.name }
                    .filter { it.isNotBlank() }
                    .maxWithOrNull { a, b -> compareSemanticVersions(a, b) }
            } else null
            if (!latestTag.isNullOrBlank()) {
                val isNewer = compareSemanticVersions(latestTag, BuildConfig.VERSION_NAME) > 0
                return@withContext GitHubUpdateResult.TagOnlyInfo(
                    repoSlug = normalized,
                    latestTag = latestTag,
                    isNewer = isNewer,
                    releasesPageUrl = releasesUrl,
                    actionsUrl = actionsUrl
                )
            }

            val runsResp = apiService.getSuccessfulRuns(owner, repo)
            val latestRun = if (runsResp.isSuccessful) runsResp.body()?.workflowRuns?.firstOrNull() else null
            GitHubUpdateResult.NoReleaseYet(
                repoSlug = normalized,
                latestRunNumber = latestRun?.runNumber,
                latestRunDatePersian = formatIsoDateToPersian(latestRun?.createdAt),
                latestRunUrl = latestRun?.htmlUrl,
                releasesPageUrl = releasesUrl,
                actionsUrl = actionsUrl
            )
        } catch (e: IOException) {
            Log.w(TAG, "Network I/O error checking GitHub updates for $normalized", e)
            GitHubUpdateResult.Error(
                message = appContext.getString(R.string.err_no_internet),
                isNetworkError = true
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error checking GitHub updates for $normalized", e)
            GitHubUpdateResult.Error(
                appContext.getString(
                    R.string.err_unexpected_try_again,
                    e.localizedMessage ?: appContext.getString(R.string.update_err_unknown)
                )
            )
        }
    }

    fun startDirectApkDownload(
        context: Context,
        downloadUrl: String,
        versionTag: String,
        preferredFileName: String?
    ): Pair<Long, String>? {
        return try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return null
            val safeVersion = cleanVersionName(versionTag).replace(Regex("[^A-Za-z0-9._-]"), "_")
            val fileName = preferredFileName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?: "Dodota-v$safeVersion.apk"

            val externalDownloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (externalDownloadDir != null) {
                if (!externalDownloadDir.exists()) externalDownloadDir.mkdirs()
                val existingTarget = File(externalDownloadDir, fileName)
                if (existingTarget.exists()) {
                    existingTarget.delete()
                }
            }

            val request = DownloadManager.Request(Uri.parse(downloadUrl)).apply {
                setTitle(context.getString(R.string.update_download_title, versionTag))
                setDescription(context.getString(R.string.update_download_desc))
                addRequestHeader("User-Agent", "Dodota-Android/${BuildConfig.VERSION_NAME}")
                addRequestHeader("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setMimeType("application/vnd.android.package-archive")
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                if (externalDownloadDir != null) {
                    setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                } else {
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
            }
            val downloadId = dm.enqueue(request)
            downloadId to fileName
        } catch (e: Exception) {
            Log.e(TAG, "Failed enqueueing APK download from $downloadUrl", e)
            null
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                context.packageManager.canRequestPackageInstalls()
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query canRequestPackageInstalls", e)
                false
            }
        } else {
            true
        }
    }

    fun openUnknownAppSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            } catch (e: Exception) {
                Log.w(TAG, "Failed opening unknown app sources settings", e)
            }
        }
        AlarmHelper.openAppDetailsSettings(context)
    }

    fun resolveDownloadedApkUri(context: Context, downloadId: Long, fileName: String?): Uri? {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

        if (!fileName.isNullOrBlank()) {
            val externalFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
            if (externalFile.exists() && externalFile.isFile && externalFile.length() > 0L) {
                return try {
                    FileProvider.getUriForFile(context, "${context.packageName}.provider", externalFile)
                } catch (e: Exception) {
                    Log.w(TAG, "FileProvider failed for external files APK ${externalFile.absolutePath}", e)
                    null
                }
            }
        }

        if (dm != null && downloadId > 0L) {
            try {
                dm.query(DownloadManager.Query().setFilterById(downloadId))?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        if (status == DownloadManager.STATUS_SUCCESSFUL) {
                            val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                            val localUriStr = if (localUriIdx >= 0) cursor.getString(localUriIdx) else null
                            if (!localUriStr.isNullOrBlank()) {
                                val parsed = Uri.parse(localUriStr)
                                if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                                    val file = File(parsed.path!!)
                                    if (file.exists() && file.length() > 0L) {
                                        try {
                                            return FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.provider",
                                                file
                                            )
                                        } catch (e: Exception) {
                                            Log.w(TAG, "FileProvider failed for localUri ${file.absolutePath}; falling back to DownloadManager URI", e)
                                        }
                                    }
                                }
                            }
                            return dm.getUriForDownloadedFile(downloadId)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed querying DownloadManager for downloadId=$downloadId", e)
            }
        }
        return null
    }

    fun buildInstallApkIntent(context: Context, downloadId: Long, fileName: String?): Intent? {
        val uri = resolveDownloadedApkUri(context, downloadId, fileName) ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun installDownloadedApk(
        context: Context,
        downloadId: Long,
        fileName: String?
    ): ApkInstallResult {
        if (!canRequestPackageInstalls(context)) {
            return ApkInstallResult.NeedsUnknownSourcesPermission
        }
        val installIntent = buildInstallApkIntent(context, downloadId, fileName)
            ?: return ApkInstallResult.FileNotReady
        return try {
            context.startActivity(installIntent)
            ApkInstallResult.Launched
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting APK package installer", e)
            ApkInstallResult.Error(
                e.localizedMessage ?: context.getString(R.string.update_err_installer_launch)
            )
        }
    }

    fun observeDownloadProgress(
        context: Context,
        downloadId: Long,
        fileName: String
    ): Flow<ApkDownloadState> = flow {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (dm == null) {
            emit(ApkDownloadState.Failed(context.getString(R.string.update_err_download_manager)))
            return@flow
        }

        val query = DownloadManager.Query().setFilterById(downloadId)
        while (true) {
            val cursor = dm.query(query)
            if (cursor == null || !cursor.moveToFirst()) {
                cursor?.close()
                emit(ApkDownloadState.Failed(context.getString(R.string.update_err_download_cancelled)))
                return@flow
            }

            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            cursor.close()

            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    emit(ApkDownloadState.Completed(fileName))
                    return@flow
                }
                DownloadManager.STATUS_FAILED -> {
                    emit(ApkDownloadState.Failed(context.getString(R.string.update_err_download_failed)))
                    return@flow
                }
                else -> {
                    val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                    emit(ApkDownloadState.Downloading(downloadId, percent, downloaded, total))
                }
            }
            delay(350)
        }
    }.flowOn(Dispatchers.IO)

    fun openSystemDownloads(context: Context) {
        try {
            val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Failed opening system Downloads screen", e)
            Toast.makeText(
                context,
                context.getString(R.string.update_open_downloads_hint),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun openUrlInBrowser(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Failed opening browser for $url", e)
            Toast.makeText(
                context,
                context.getString(R.string.update_no_browser_found),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
