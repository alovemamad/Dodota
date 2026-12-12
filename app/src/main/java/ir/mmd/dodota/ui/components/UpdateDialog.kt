package ir.mmd.dodota.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ir.mmd.dodota.BuildConfig
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.LocalGlassBackdrop
import ir.mmd.dodota.ui.glass.RegisterModalBlur
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.util.ApkDownloadState
import ir.mmd.dodota.util.ApkInstallResult
import ir.mmd.dodota.util.GitHubReleaseInfo
import ir.mmd.dodota.util.GitHubUpdateHelper
import ir.mmd.dodota.util.GitHubUpdateResult
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun UpdateDialog(
    userPreferences: UserPreferences,
    preferencesRepo: UserPreferencesRepository,
    initialRelease: GitHubReleaseInfo? = null,
    onDismissLater: ((versionName: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var updateState by remember(initialRelease) {
        mutableStateOf<GitHubUpdateResult>(
            if (initialRelease != null) GitHubUpdateResult.UpdateAvailable(initialRelease)
            else GitHubUpdateResult.Loading
        )
    }
    var downloadState by remember { mutableStateOf<ApkDownloadState>(ApkDownloadState.Idle) }
    var installResult by remember { mutableStateOf<ApkInstallResult?>(null) }
    var activeDownloadId by remember { mutableLongStateOf(-1L) }
    var activeFileName by remember { mutableStateOf<String?>(null) }
    var awaitingInstallPermission by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun attemptInstall(downloadId: Long, fileName: String?) {
        val result = GitHubUpdateHelper.installDownloadedApk(context, downloadId, fileName)
        installResult = result
        awaitingInstallPermission = result is ApkInstallResult.NeedsUnknownSourcesPermission
    }

    fun runManualCheck() {
        updateState = GitHubUpdateResult.Loading
        coroutineScope.launch {
            val slug = GitHubUpdateHelper.effectiveRepoSlug(userPreferences.githubRepoSlug)
            val result = GitHubUpdateHelper.checkForUpdates(context, slug)
            updateState = result
            val now = System.currentTimeMillis()
            when (result) {
                is GitHubUpdateResult.UpdateAvailable -> {
                    val rel = result.release
                    preferencesRepo.updateLastUpdateCheck(now, rel.cleanVersion)
                    preferencesRepo.savePendingUpdate(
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
                }
                is GitHubUpdateResult.UpToDate -> {
                    preferencesRepo.updateLastUpdateCheck(now, result.release.cleanVersion)
                    preferencesRepo.clearPendingUpdate()
                }
                is GitHubUpdateResult.TagOnlyInfo -> {
                    preferencesRepo.updateLastUpdateCheck(now, GitHubUpdateHelper.cleanVersionName(result.latestTag))
                }
                is GitHubUpdateResult.NoReleaseYet -> {
                    preferencesRepo.updateLastUpdateCheck(now, "")
                }
                else -> {}
            }
        }
    }

    fun startApkDownload(downloadUrl: String, versionTag: String, preferredFileName: String?) {
        val started = GitHubUpdateHelper.startDirectApkDownload(
            context = context,
            downloadUrl = downloadUrl,
            versionTag = versionTag,
            preferredFileName = preferredFileName
        )
        if (started == null) {
            GitHubUpdateHelper.openUrlInBrowser(context, downloadUrl)
            return
        }
        val (downloadId, fileName) = started
        activeDownloadId = downloadId
        activeFileName = fileName
        installResult = null

        coroutineScope.launch {
            preferencesRepo.setActiveUpdateDownload(downloadId, fileName, versionTag)
        }

        downloadJob?.cancel()
        downloadJob = coroutineScope.launch {
            GitHubUpdateHelper.observeDownloadProgress(context, downloadId, fileName).collect { state ->
                downloadState = state
                if (state is ApkDownloadState.Completed) {
                    preferencesRepo.clearActiveUpdateDownload()
                    attemptInstall(downloadId, state.fileName)
                }
            }
        }
    }

    // Resume automatic install launch once user grants "Install unknown apps" in Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingInstallPermission) {
                if (GitHubUpdateHelper.canRequestPackageInstalls(context)) {
                    awaitingInstallPermission = false
                    if (activeDownloadId > 0L || !activeFileName.isNullOrBlank()) {
                        attemptInstall(activeDownloadId, activeFileName)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(initialRelease) {
        if (initialRelease == null) {
            runManualCheck()
        }
    }

    val isGlass = Glass.active
    val accentColor = if (isGlass) MaterialTheme.colorScheme.primary else IncomeGreen

    RegisterModalBlur()

    Dialog(
        onDismissRequest = {
            val currentAvail = updateState as? GitHubUpdateResult.UpdateAvailable
            if (currentAvail != null && onDismissLater != null) {
                onDismissLater(currentAvail.release.cleanVersion)
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(
            LocalGlassBackdrop provides null,
            LocalContentColor provides (if (isGlass) Glass.colors.label else MaterialTheme.colorScheme.onSurface)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isGlass) Glass.colors.dim else Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
        GlassCard(
            shape = RoundedCornerShape(28.dp),
            elevation = 12.dp,
            isHighlighted = true,
            isPopup = true,
            modifier = Modifier
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(
                                    if (initialRelease != null) R.string.update_dialog_title_new
                                    else R.string.update_dialog_title_manual
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = stringResource(
                                    R.string.update_current_version_label,
                                    PersianNumberFormatter.formatDigits(
                                        BuildConfig.VERSION_NAME,
                                        userPreferences.currency
                                    )
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = dodotaMutedTextColor()
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            val currentAvail = updateState as? GitHubUpdateResult.UpdateAvailable
                            if (currentAvail != null && onDismissLater != null) {
                                onDismissLater(currentAvail.release.cleanVersion)
                            } else {
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("update_dialog_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close))
                    }
                }

                when (val result = updateState) {
                    GitHubUpdateResult.Idle, GitHubUpdateResult.Loading -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isGlass) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
                                Text(
                                    text = stringResource(R.string.update_checking_msg),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    is GitHubUpdateResult.UpdateAvailable -> {
                        val rel = result.release
                        val sizeStr = GitHubUpdateHelper.formatFileSizeMb(context, rel.apkSizeBytes)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = IncomeGreen.copy(alpha = if (isGlass) 0.14f else 0.10f),
                            border = BorderStroke(1.5.dp, IncomeGreen.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.NewReleases,
                                            contentDescription = null,
                                            tint = IncomeGreen,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.update_ready_badge_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = IncomeGreen
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = IncomeGreen
                                    ) {
                                        Text(
                                            text = PersianNumberFormatter.formatDigits(rel.versionTag, userPreferences.currency),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (rel.publishedPersianDate.isNotBlank()) {
                                        Text(
                                            text = stringResource(R.string.update_published_at, rel.publishedPersianDate),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (sizeStr.isNotBlank()) {
                                        Text(
                                            text = stringResource(
                                                R.string.update_size_label,
                                                PersianNumberFormatter.formatDigits(sizeStr, userPreferences.currency)
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (rel.notes.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isGlass) Glass.colors.solidCell.copy(alpha = 0.88f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = rel.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isGlass) Glass.colors.label else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 160.dp)
                                                .verticalScroll(rememberScrollState())
                                                .padding(10.dp)
                                        )
                                    }
                                }

                                when (val dl = downloadState) {
                                    ApkDownloadState.Idle -> {
                                        Text(
                                            text = stringResource(
                                                if (rel.apkDownloadUrl != null) R.string.update_direct_install_hint
                                                else R.string.update_browser_redirect_hint
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    if (onDismissLater != null) {
                                                        onDismissLater(rel.cleanVersion)
                                                    } else {
                                                        onDismiss()
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(0.8f)
                                                    .testTag("dismiss_update_button")
                                            ) {
                                                Text(stringResource(R.string.update_btn_later), fontWeight = FontWeight.SemiBold)
                                            }
                                            Button(
                                                onClick = {
                                                    val apkUrl = rel.apkDownloadUrl
                                                    if (apkUrl != null) {
                                                        startApkDownload(apkUrl, rel.versionTag, rel.apkFileName)
                                                    } else {
                                                        GitHubUpdateHelper.openUrlInBrowser(context, rel.releasePageUrl)
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1.3f)
                                                    .testTag("github_download_update_button")
                                            ) {
                                                Icon(
                                                    Icons.Default.Download,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(stringResource(R.string.update_btn_update_now), fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                        }
                                    }

                                    is ApkDownloadState.Downloading -> {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.update_downloading_title),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = IncomeGreen
                                                    )
                                                    Text(
                                                        text = stringResource(
                                                            R.string.update_percent_value,
                                                            PersianNumberFormatter.formatDigits(dl.progressPercent, userPreferences.currency)
                                                        ),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = IncomeGreen
                                                    )
                                                }
                                                LinearProgressIndicator(
                                                    progress = { (dl.progressPercent / 100f).coerceIn(0f, 1f) },
                                                    color = IncomeGreen,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(8.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                )
                                                if (dl.totalBytes > 0L) {
                                                    Text(
                                                        text = PersianNumberFormatter.formatDigits(
                                                            stringResource(
                                                                R.string.update_bytes_progress,
                                                                GitHubUpdateHelper.formatFileSizeMb(context, dl.downloadedBytes),
                                                                GitHubUpdateHelper.formatFileSizeMb(context, dl.totalBytes)
                                                            ),
                                                            userPreferences.currency
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = dodotaMutedTextColor()
                                                    )
                                                }
                                                TextButton(
                                                    onClick = { GitHubUpdateHelper.openUrlInBrowser(context, rel.apkDownloadUrl ?: rel.releasePageUrl) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text(stringResource(R.string.update_open_in_browser), style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }

                                    is ApkDownloadState.Completed -> {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.5f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.update_download_done_title),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = IncomeGreen
                                                )
                                                when (val res = installResult) {
                                                    ApkInstallResult.NeedsUnknownSourcesPermission -> {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Icon(
                                                                Icons.Default.Security,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                            Text(
                                                                text = stringResource(R.string.update_unknown_sources_hint),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        Button(
                                                            onClick = {
                                                                awaitingInstallPermission = true
                                                                GitHubUpdateHelper.openUnknownAppSourcesSettings(context)
                                                            },
                                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                                            shape = RoundedCornerShape(12.dp),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("unknown_sources_settings_button")
                                                        ) {
                                                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(stringResource(R.string.update_btn_unknown_sources), fontWeight = FontWeight.Bold)
                                                        }
                                                    }

                                                    is ApkInstallResult.Error, ApkInstallResult.FileNotReady -> {
                                                        Text(
                                                            text = (res as? ApkInstallResult.Error)?.message
                                                                ?: stringResource(R.string.update_file_not_ready_fallback),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                        Button(
                                                            onClick = { GitHubUpdateHelper.openSystemDownloads(context) },
                                                            shape = RoundedCornerShape(12.dp),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(stringResource(R.string.update_btn_open_downloads), fontWeight = FontWeight.Bold)
                                                        }
                                                    }

                                                    else -> {
                                                        Text(
                                                            text = stringResource(R.string.update_install_ready_hint, dl.fileName),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Button(
                                                            onClick = { attemptInstall(activeDownloadId, dl.fileName) },
                                                            colors = ButtonDefaults.buttonColors(containerColor = IncomeGreen),
                                                            shape = RoundedCornerShape(12.dp),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("install_apk_now_button")
                                                        ) {
                                                            Icon(Icons.Default.InstallMobile, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(stringResource(R.string.update_btn_install_now), fontWeight = FontWeight.Bold, color = Color.White)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    is ApkDownloadState.Failed -> {
                                        Text(
                                            text = dl.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { GitHubUpdateHelper.openUrlInBrowser(context, rel.apkDownloadUrl ?: rel.releasePageUrl) },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(stringResource(R.string.update_open_in_browser), style = MaterialTheme.typography.labelSmall)
                                            }
                                            Button(
                                                onClick = {
                                                    val apkUrl = rel.apkDownloadUrl
                                                    if (apkUrl != null) {
                                                        startApkDownload(apkUrl, rel.versionTag, rel.apkFileName)
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(stringResource(R.string.update_btn_retry), style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is GitHubUpdateResult.UpToDate -> {
                        val rel = result.release
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = IncomeGreen,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.update_uptodate_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = IncomeGreen
                                    )
                                }
                                Text(
                                    text = PersianNumberFormatter.formatDigits(
                                        if (rel.publishedPersianDate.isNotBlank()) {
                                            stringResource(
                                                R.string.update_latest_published_dated,
                                                rel.versionTag,
                                                rel.publishedPersianDate
                                            )
                                        } else {
                                            stringResource(R.string.update_latest_published, rel.versionTag)
                                        },
                                        userPreferences.currency
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is GitHubUpdateResult.TagOnlyInfo -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (result.isNewer) IncomeGreen.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, (if (result.isNewer) IncomeGreen else MaterialTheme.colorScheme.outline).copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val formattedTag = PersianNumberFormatter.formatDigits(result.latestTag, userPreferences.currency)
                                Text(
                                    text = stringResource(
                                        if (result.isNewer) R.string.update_tag_newer else R.string.update_tag_same,
                                        formattedTag
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (result.isNewer) {
                                    Text(
                                        text = stringResource(R.string.update_tag_howto),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = dodotaMutedTextColor()
                                    )
                                    Button(
                                        onClick = { GitHubUpdateHelper.openUrlInBrowser(context, result.releasesPageUrl) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.update_btn_open_release_page), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    is GitHubUpdateResult.NoReleaseYet -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isGlass) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.update_no_release_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val buildDetails = when {
                                    result.latestRunNumber != null && !result.latestRunDatePersian.isNullOrBlank() -> {
                                        stringResource(
                                            R.string.update_no_release_with_run_dated,
                                            PersianNumberFormatter.formatDigits(result.latestRunNumber, userPreferences.currency),
                                            result.latestRunDatePersian
                                        )
                                    }
                                    result.latestRunNumber != null -> {
                                        stringResource(
                                            R.string.update_no_release_with_run,
                                            PersianNumberFormatter.formatDigits(result.latestRunNumber, userPreferences.currency)
                                        )
                                    }
                                    else -> stringResource(R.string.update_no_release_plain)
                                }
                                Text(
                                    text = buildDetails,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is GitHubUpdateResult.Error -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = result.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (updateState !is GitHubUpdateResult.UpdateAvailable && updateState !is GitHubUpdateResult.Loading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.common_close))
                        }
                        Button(
                            onClick = { runManualCheck() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("github_check_updates_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.update_btn_recheck), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        }
        }
    }
}
