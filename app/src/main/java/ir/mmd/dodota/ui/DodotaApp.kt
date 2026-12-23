package ir.mmd.dodota.ui

import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.data.repository.BackupRepository
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassSearchState
import ir.mmd.dodota.ui.glass.GlassTabBar
import ir.mmd.dodota.ui.glass.GlassTabBarHeight
import ir.mmd.dodota.ui.glass.GlassTabBarMargin
import ir.mmd.dodota.ui.glass.GlassTopEdge
import ir.mmd.dodota.ui.glass.GlassWallpaperLayer
import ir.mmd.dodota.ui.glass.LocalGlassBackdrop
import ir.mmd.dodota.ui.glass.LocalGlassBottomPadding
import ir.mmd.dodota.ui.glass.LocalGlassSearch
import ir.mmd.dodota.ui.glass.LocalGlassTilt
import ir.mmd.dodota.ui.glass.LocalModalBlurController
import ir.mmd.dodota.ui.glass.ModalBlurController
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.glass.rememberGlassChrome
import ir.mmd.dodota.ui.glass.rememberGlassTilt
import ir.mmd.dodota.ui.navigation.BottomNavItem
import ir.mmd.dodota.ui.navigation.Screen
import ir.mmd.dodota.ui.screens.accounts.AccountDetailScreen
import ir.mmd.dodota.ui.screens.accounts.AccountsScreen
import ir.mmd.dodota.ui.screens.accounts.CardsManagerScreen
import ir.mmd.dodota.ui.screens.accounts.scan.CardScanScreen
import ir.mmd.dodota.ui.screens.accounts.scan.ScannedCard
import ir.mmd.dodota.ui.screens.assets.AssetsScreen
import ir.mmd.dodota.ui.screens.auth.LockScreen
import ir.mmd.dodota.ui.screens.auth.RecoveryScreen
import ir.mmd.dodota.ui.screens.backup.BackupRestoreScreen
import ir.mmd.dodota.ui.screens.budgets.BudgetsScreen
import ir.mmd.dodota.ui.screens.calendar.FinancialCalendarScreen
import ir.mmd.dodota.ui.screens.checklist.ChecklistsScreen
import ir.mmd.dodota.ui.screens.chichi.ChandRoozScreen
import ir.mmd.dodota.ui.screens.debts.ChecksScreen
import ir.mmd.dodota.ui.screens.debts.DebtDetailScreen
import ir.mmd.dodota.ui.screens.debts.DebtsScreen
import ir.mmd.dodota.ui.screens.goals.GoalsScreen
import ir.mmd.dodota.ui.screens.home.HomeScreen
import ir.mmd.dodota.ui.screens.installments.InstallmentDetailScreen
import ir.mmd.dodota.ui.screens.installments.InstallmentsScreen
import ir.mmd.dodota.ui.screens.onboarding.OnboardingScreen
import ir.mmd.dodota.ui.screens.reminders.RemindersScreen
import ir.mmd.dodota.ui.screens.reports.ReportsScreen
import ir.mmd.dodota.ui.screens.settings.AboutScreen
import ir.mmd.dodota.ui.screens.settings.SecuritySettingsScreen
import ir.mmd.dodota.ui.screens.settings.SettingsScreen
import ir.mmd.dodota.ui.screens.splash.SplashScreen
import ir.mmd.dodota.ui.screens.tools.BahesabScreen
import ir.mmd.dodota.ui.screens.transactions.AddEditTransactionScreen
import ir.mmd.dodota.ui.screens.transactions.TransactionsScreen
import ir.mmd.dodota.ui.screens.trash.TrashScreen
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.mmd.dodota.ui.components.BatteryOptimizationGuideDialog
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.UpdateDialog
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.ui.theme.LocalDodotaGlassStyle
import ir.mmd.dodota.ui.widget.WidgetNavigation
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.AlarmSoundManager
import ir.mmd.dodota.util.GitHubUpdateHelper
import ir.mmd.dodota.util.GitHubUpdateHelper.toPendingReleaseInfo
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.util.ReminderAlarmReceiver
import ir.mmd.dodota.worker.UpdateCheckCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BOTTOM_BAR_ROUTES = setOf(
    Screen.Home.route,
    Screen.Transactions.route,
    Screen.Reports.route,
    Screen.Debts.route,
    Screen.Settings.route
)

private val AUTH_OR_SPLASH_ROUTES = setOf(
    Screen.Splash.route,
    Screen.Onboarding.route,
    Screen.Lock.route,
    Screen.Recovery.route,
    Screen.CardScan.route
)

@Composable
fun DodotaApp(
    repository: DodotaRepository,
    preferencesRepo: UserPreferencesRepository,
    backupRepository: BackupRepository,
    navController: NavHostController = rememberNavController(),
    userPreferences: UserPreferences = preferencesRepo.userPreferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences()).value,
    openUpdateFromNotification: Boolean = false,
    onConsumeUpdateNotificationPrompt: () -> Unit = {},
    pendingWidgetRoute: String? = null,
    onConsumeWidgetRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val accounts by repository.allAccounts.collectAsStateWithLifecycle(initialValue = emptyList())
    val transactions by repository.allTransactions.collectAsStateWithLifecycle(initialValue = emptyList())
    val categories by repository.allCategories.collectAsStateWithLifecycle(initialValue = emptyList())
    val debts by repository.allDebts.collectAsStateWithLifecycle(initialValue = emptyList())
    val installmentPlans by repository.allInstallmentPlans.collectAsStateWithLifecycle(initialValue = emptyList())
    val allInstallments by repository.allInstallments.collectAsStateWithLifecycle(initialValue = emptyList())
    val upcomingInstallments by repository.upcomingInstallments.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeReminders by repository.activeReminders.collectAsStateWithLifecycle(initialValue = emptyList())
    val goals by repository.allGoals.collectAsStateWithLifecycle(initialValue = emptyList())
    val assets by repository.allAssets.collectAsStateWithLifecycle(initialValue = emptyList())
    val netWorth by repository.netWorth.collectAsStateWithLifecycle(initialValue = 0L)
    val allBudgets by repository.allBudgets.collectAsStateWithLifecycle(initialValue = emptyList())
    val chandRoozRecords by repository.allChandRoozRecords.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeAlarm by AlarmSoundManager.activeAlarmState.collectAsStateWithLifecycle()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    var cardScanTarget by remember { mutableStateOf<String?>(null) }
    var pendingScannedCard by remember { mutableStateOf<ScannedCard?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val glassStyle = LocalDodotaGlassStyle.current
    val modalBlurController = remember { ModalBlurController() }
    val modalBlurRadius by animateDpAsState(
        targetValue = if (modalBlurController.isBlurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 18.dp else 0.dp,
        animationSpec = tween(durationMillis = 200),
        label = "modal_root_blur"
    )

    // ---------------------------------------------------------
    // 1. AUTOMATIC STARTUP PERMISSIONS REQUEST (Notifications, Reminders & Backup)
    // ---------------------------------------------------------
    var hasRequestedStartupPermissions by remember { mutableStateOf(false) }
    var hasRunStartupUpdateCheck by remember { mutableStateOf(false) }
    var sessionDismissedAutoUpdate by remember { mutableStateOf(false) }
    var showPermissionsGuideDialog by remember { mutableStateOf(false) }
    var showBatteryGuideDialog by remember { mutableStateOf(false) }

    val multiplePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val notifGranted = AlarmHelper.isNotificationPermissionGranted(context)
        val exactAlarmGranted = AlarmHelper.canScheduleExactAlarms(context)
        if (!notifGranted || !exactAlarmGranted) {
            showPermissionsGuideDialog = true
        }
    }

    LaunchedEffect(currentRoute) {
        if (!hasRequestedStartupPermissions && currentRoute == Screen.Home.route) {
            hasRequestedStartupPermissions = true
            val requiredPerms = AlarmHelper.getRequiredStartupPermissions()
            val missingPerms = requiredPerms.filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }
            if (missingPerms.isNotEmpty()) {
                try {
                    multiplePermissionsLauncher.launch(missingPerms.toTypedArray())
                } catch (e: Exception) {
                    Log.w("DodotaApp", "Failed launching startup permission request", e)
                    showPermissionsGuideDialog = true
                }
            } else if (!AlarmHelper.canScheduleExactAlarms(context) || !AlarmHelper.canUseFullScreenIntent(context)) {
                showPermissionsGuideDialog = true
            }
        }
    }

    // Clear stale pending update once app has been upgraded, and run silent launch check if >= 4 days passed
    LaunchedEffect(currentRoute, userPreferences.pendingUpdateVersionName, userPreferences.pendingUpdateVersionCode) {
        if (userPreferences.pendingUpdateVersionName.isNotBlank() &&
            !GitHubUpdateHelper.isRemoteUpdateNewer(
                userPreferences.pendingUpdateVersionName,
                userPreferences.pendingUpdateVersionCode
            )
        ) {
            withContext(Dispatchers.IO) {
                preferencesRepo.clearPendingUpdate()
            }
        }
    }

    LaunchedEffect(currentRoute) {
        if (!hasRunStartupUpdateCheck && currentRoute == Screen.Home.route) {
            hasRunStartupUpdateCheck = true
            if (GitHubUpdateHelper.shouldAutoCheckOnLaunch(userPreferences.lastUpdateCheckMillis)) {
                withContext(Dispatchers.IO) {
                    UpdateCheckCoordinator.runSilentBackgroundCheck(context, notifyUser = false)
                }
            }
        }
    }

    LaunchedEffect(pendingWidgetRoute, currentRoute) {
        val rawRoute = pendingWidgetRoute ?: return@LaunchedEffect
        if (currentRoute == null || currentRoute in AUTH_OR_SPLASH_ROUTES) return@LaunchedEffect
        onConsumeWidgetRoute()
        val targetRoute = WidgetNavigation.resolveValidRoute(rawRoute)
        navController.navigate(targetRoute) {
            popUpTo(Screen.Home.route) { inclusive = false }
            launchSingleTop = true
        }
    }

    // ---------------------------------------------------------
    // 2. SCHEDULE ALL ACTIVE REMINDERS WITH ALARM MANAGER
    // Single shared rescheduling implementation including snoozed alarms
    // ---------------------------------------------------------
    val reminderScheduleSignature = remember(activeReminders) {
        activeReminders.map { "${it.id}:${it.dueDateTimeMillis}:${it.snoozedUntilMillis}:${it.isEnabled}:${it.isCompleted}:${it.title}" }
    }
    LaunchedEffect(reminderScheduleSignature) {
        if (activeReminders.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            AlarmHelper.rescheduleAllActiveRemindersSuspend(context)
        }
    }

    CompositionLocalProvider(LocalModalBlurController provides modalBlurController) {
    if (showPermissionsGuideDialog) {
        val notifGranted = AlarmHelper.isNotificationPermissionGranted(context)
        val exactAlarmGranted = AlarmHelper.canScheduleExactAlarms(context)
        val fullScreenGranted = AlarmHelper.canUseFullScreenIntent(context)
        val backupGranted = AlarmHelper.isBackupPermissionGranted(context)

        DodotaAlertDialog(
            onDismissRequest = { showPermissionsGuideDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.perm_dialog_title), fontWeight = FontWeight.ExtraBold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.perm_dialog_intro),
                        style = MaterialTheme.typography.bodySmall
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (notifGranted) Icons.Default.CheckCircle else Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = if (notifGranted) IncomeGreen else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.perm_notif_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.perm_notif_desc), style = MaterialTheme.typography.labelSmall)
                            }
                            if (!notifGranted) {
                                TextButton(onClick = { AlarmHelper.openAppNotificationSettings(context) }) {
                                    Text(stringResource(R.string.common_enable_now))
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (exactAlarmGranted) Icons.Default.CheckCircle else Icons.Default.AlarmOn,
                                contentDescription = null,
                                tint = if (exactAlarmGranted) IncomeGreen else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.perm_exact_alarm_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.perm_exact_alarm_desc), style = MaterialTheme.typography.labelSmall)
                            }
                            if (!exactAlarmGranted) {
                                TextButton(onClick = { AlarmHelper.openExactAlarmSettings(context) }) {
                                    Text(stringResource(R.string.common_enable_now))
                                }
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (fullScreenGranted) Icons.Default.CheckCircle else Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (fullScreenGranted) IncomeGreen else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.perm_fullscreen_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.perm_fullscreen_desc), style = MaterialTheme.typography.labelSmall)
                                }
                                if (!fullScreenGranted) {
                                    TextButton(onClick = { AlarmHelper.openFullScreenIntentSettings(context) }) {
                                        Text(stringResource(R.string.common_enable_now))
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (backupGranted) Icons.Default.CheckCircle else Icons.Default.Backup,
                                contentDescription = null,
                                tint = if (backupGranted) IncomeGreen else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.perm_backup_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.perm_backup_desc), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    TextButton(
                        onClick = {
                            showPermissionsGuideDialog = false
                            showBatteryGuideDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_battery_guide_from_permissions")
                    ) {
                        Text(stringResource(R.string.perm_battery_guide_btn))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!notifGranted) {
                            val perms = AlarmHelper.getRequiredStartupPermissions()
                            if (perms.isNotEmpty()) {
                                try {
                                    multiplePermissionsLauncher.launch(perms.toTypedArray())
                                } catch (e: Exception) {
                                    Log.w("DodotaApp", "Permission launcher failed; opening app notification settings", e)
                                    AlarmHelper.openAppNotificationSettings(context)
                                }
                            }
                        } else if (!exactAlarmGranted) {
                            AlarmHelper.openExactAlarmSettings(context)
                        } else if (!fullScreenGranted) {
                            AlarmHelper.openFullScreenIntentSettings(context)
                        }
                        showPermissionsGuideDialog = false
                    },
                    modifier = Modifier.testTag("permissions_guide_confirm_button")
                ) {
                    Text(stringResource(R.string.perm_grant_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionsGuideDialog = false }) {
                    Text(stringResource(R.string.common_got_it))
                }
            }
        )
    }

    if (showBatteryGuideDialog) {
        BatteryOptimizationGuideDialog(
            onDismiss = { showBatteryGuideDialog = false }
        )
    }

    val canShowAutoUpdateDialog = currentRoute == Screen.Home.route &&
        activeAlarm == null &&
        !showPermissionsGuideDialog &&
        !showBatteryGuideDialog &&
        (openUpdateFromNotification ||
            (!sessionDismissedAutoUpdate && GitHubUpdateHelper.shouldShowAutoUpdatePrompt(userPreferences)))

    if (canShowAutoUpdateDialog) {
        val pendingRelease = userPreferences.toPendingReleaseInfo()
        UpdateDialog(
            userPreferences = userPreferences,
            preferencesRepo = preferencesRepo,
            initialRelease = pendingRelease,
            onDismissLater = { version ->
                sessionDismissedAutoUpdate = true
                onConsumeUpdateNotificationPrompt()
                coroutineScope.launch {
                    preferencesRepo.dismissUpdateForCooldown(version)
                }
            },
            onDismiss = {
                sessionDismissedAutoUpdate = true
                onConsumeUpdateNotificationPrompt()
            }
        )
    }

    // Active Reminder Alarm Full Dialog
    if (activeAlarm != null) {
        val currentAlarm = activeAlarm!!
        DodotaAlertDialog(
            onDismissRequest = { /* Require user to click Stop or Snooze */ },
            icon = {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.alarm_dialog_title),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = currentAlarm.title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (currentAlarm.desc.isNotBlank()) {
                        Text(
                            text = currentAlarm.desc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = dodotaMutedTextColor()
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.AlarmOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.alarm_dialog_ringing_status),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        AlarmSoundManager.stopAlarm(
                            context = context,
                            notifId = currentAlarm.notifId,
                            clearSnoozeForReminderId = currentAlarm.reminderId
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("stop_alarm_button")
                ) {
                    Icon(Icons.Default.AlarmOff, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.alarm_action_stop), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                val snoozeMin = userPreferences.alarmSnoozeMinutes.coerceIn(1, 60)
                OutlinedButton(
                    onClick = {
                        AlarmSoundManager.snoozeAlarm(
                            context = context,
                            reminderId = currentAlarm.reminderId,
                            title = currentAlarm.title,
                            desc = currentAlarm.desc,
                            notifId = currentAlarm.notifId,
                            minutes = snoozeMin
                        )
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (Glass.active) Glass.colors.label else MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (Glass.active) Glass.colors.separator else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("snooze_alarm_button")
                ) {
                    Icon(Icons.Default.Snooze, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            R.string.alarm_dialog_snooze_btn,
                            PersianNumberFormatter.formatDigits(snoozeMin, userPreferences.currency)
                        )
                    )
                }
            }
        )
    }

    val showBottomBar = currentRoute in BOTTOM_BAR_ROUTES
    val glassActive = Glass.active
    val glassPrefs = Glass.prefs
    val glassChrome = rememberGlassChrome()
    val glassTilt = rememberGlassTilt(enabled = glassActive && glassPrefs.motionHighlights && !glassPrefs.reduceTransparency)
    val glassSearch = remember { GlassSearchState() }
    var glassMini by remember { mutableStateOf(false) }

    LaunchedEffect(currentRoute) {
        glassMini = false
        if (currentRoute != Screen.Transactions.route && glassSearch.active) {
            glassSearch.close()
        }
    }

    BackHandler(enabled = glassActive && glassSearch.active) {
        glassSearch.close()
    }

    val glassScroll = remember(glassActive, glassPrefs.shrinkTabBar) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!glassActive || !glassPrefs.shrinkTabBar) return Offset.Zero
                if (available.y < -12f) {
                    glassMini = true
                } else if (available.y > 12f) {
                    glassMini = false
                }
                return Offset.Zero
            }
        }
    }

    val bottomBarExtraPad = if (glassActive && showBottomBar) GlassTabBarHeight + GlassTabBarMargin + 12.dp else 0.dp
    val layoutDir = LocalLayoutDirection.current

    CompositionLocalProvider(
        LocalGlassSearch provides glassSearch,
        LocalGlassBackdrop provides (if (glassActive) glassChrome.wall else null),
        LocalGlassTilt provides glassTilt,
        LocalGlassBottomPadding provides bottomBarExtraPad,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (modalBlurRadius > 0.dp) Modifier.blur(modalBlurRadius) else Modifier)
        ) {
            if (glassActive) {
                GlassWallpaperLayer(backdrop = glassChrome.wall, modifier = Modifier.fillMaxSize())
            }

            Scaffold(
                containerColor = glassPageContainerColor(),
                contentColor = glassPageContentColor(),
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!glassActive) {
                        AnimatedVisibility(
                            visible = showBottomBar,
                            enter = slideInVertically(
                                initialOffsetY = { it },
                                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                            ) + fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)),
                            exit = slideOutVertically(
                                targetOffsetY = { it },
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                            ) + fadeOut(animationSpec = tween(durationMillis = 150))
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .border(
                                        BorderStroke(1.dp, glassStyle.cardBorderColor),
                                        RoundedCornerShape(26.dp)
                                    ),
                                color = glassStyle.cardContainerColor,
                                tonalElevation = 0.dp,
                                shadowElevation = 8.dp
                            ) {
                                NavigationBar(
                                    containerColor = Color.Transparent,
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets(0, 0, 0, 0)
                                ) {
                                    BottomNavItem.entries.forEach { item ->
                                        val isSelected = currentRoute == item.route
                                        val iconScale by animateFloatAsState(
                                            targetValue = if (isSelected) 1.18f else 1.0f,
                                            animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                                            label = "nav_icon_scale"
                                        )
                                        NavigationBarItem(
                                            selected = isSelected,
                                            onClick = {
                                                if (currentRoute != item.route) {
                                                    navController.navigate(item.route) {
                                                        popUpTo(Screen.Home.route)
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = stringResource(item.titleRes),
                                                    modifier = Modifier.graphicsLayer {
                                                        scaleX = iconScale
                                                        scaleY = iconScale
                                                    }
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = stringResource(item.titleRes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primary,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { paddingValues ->
                val navPadding = if (glassActive && showBottomBar) {
                    PaddingValues(
                        top = paddingValues.calculateTopPadding(),
                        start = paddingValues.calculateStartPadding(layoutDir),
                        end = paddingValues.calculateEndPadding(layoutDir),
                        bottom = 0.dp
                    )
                } else {
                    paddingValues
                }
                NavHost(
                    navController = navController,
                    startDestination = Screen.Splash.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(navPadding)
                        .consumeWindowInsets(navPadding)
                        .imePadding()
                        .then(
                            if (glassActive) {
                                Modifier
                                    .nestedScroll(glassScroll)
                                    .layerBackdrop(glassChrome.page)
                            } else {
                                Modifier
                            }
                        ),
                    enterTransition = {
                        fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.97f, animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                    },
                    exitTransition = {
                        fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing))
                    },
                    popEnterTransition = {
                        fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.97f, animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                    },
                    popExitTransition = {
                        fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing))
                    }
                ) {
            composable(Screen.Splash.route) {
                SplashScreen(
                    userPreferences = userPreferences,
                    onNavigateToOnboarding = {
                        navController.navigate(Screen.Onboarding.route) {
                            popUpTo(Screen.Splash.route) { inclusive = true }
                        }
                    },
                    onNavigateToLock = {
                        navController.navigate(Screen.Lock.route) {
                            popUpTo(Screen.Splash.route) { inclusive = true }
                        }
                    },
                    onNavigateToMain = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Splash.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.Onboarding.route) {
                OnboardingScreen(
                    repository = repository,
                    preferencesRepo = preferencesRepo,
                    userPreferences = userPreferences,
                    onFinished = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Onboarding.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.Lock.route) {
                LockScreen(
                    userPreferences = userPreferences,
                    preferencesRepo = preferencesRepo,
                    onUnlocked = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Lock.route) { inclusive = true }
                        }
                    },
                    onNavigateToRecovery = {
                        navController.navigate(Screen.Recovery.route)
                    }
                )
            }

            composable(Screen.Recovery.route) {
                RecoveryScreen(
                    userPreferences = userPreferences,
                    preferencesRepo = preferencesRepo,
                    onRecovered = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Recovery.route) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            // Main Dashboard
            composable(Screen.Home.route) {
                HomeScreen(
                    userPreferences = userPreferences,
                    accounts = accounts,
                    allTransactions = transactions,
                    categories = categories,
                    upcomingInstallments = upcomingInstallments,
                    activeReminders = activeReminders,
                    netWorth = netWorth,
                    debts = debts,
                    installmentPlans = installmentPlans,
                    allInstallments = allInstallments,
                    allBudgets = allBudgets,
                    goals = goals,
                    assets = assets,
                    chandRoozRecords = chandRoozRecords,
                    onNavigateToAddTransaction = { type ->
                        navController.navigate(Screen.AddTransaction.createRoute(type))
                    },
                    onNavigateToAccounts = {
                        navController.navigate(Screen.Accounts.route)
                    },
                    onNavigateToCardsManager = {
                        navController.navigate(Screen.CardsManager.route)
                    },
                    onNavigateToInstallments = {
                        navController.navigate(Screen.Installments.route)
                    },
                    onNavigateToReminders = {
                        navController.navigate(Screen.Reminders.route)
                    },
                    onNavigateToBudgets = {
                        navController.navigate(Screen.Budgets.route)
                    },
                    onNavigateToGoals = {
                        navController.navigate(Screen.Goals.route)
                    },
                    onNavigateToAssets = {
                        navController.navigate(Screen.Assets.route)
                    },
                    onNavigateToCalendar = {
                        navController.navigate(Screen.FinancialCalendar.route)
                    },
                    onNavigateToChecklists = {
                        navController.navigate(Screen.Checklists.route)
                    },
                    onNavigateToChecks = {
                        navController.navigate(Screen.Checks.route)
                    },
                    onNavigateToBahesab = {
                        navController.navigate(Screen.Bahesab.route)
                    },
                    onNavigateToChandRooz = {
                        navController.navigate(Screen.ChandRooz.route)
                    },
                    onToggleBalanceVisibility = {
                        coroutineScope.launch {
                            preferencesRepo.setBalanceHidden(!userPreferences.isBalanceHidden)
                        }
                    }
                )
            }

            // Transactions Tab
            composable(Screen.Transactions.route) {
                TransactionsScreen(
                    userPreferences = userPreferences,
                    transactions = transactions,
                    accounts = accounts,
                    categories = categories,
                    onNavigateToAdd = { type ->
                        navController.navigate(Screen.AddTransaction.createRoute(type.name))
                    },
                    onNavigateToEdit = { txId ->
                        navController.navigate(Screen.EditTransaction.createRoute(txId))
                    },
                    onDeleteToTrash = { tx ->
                        coroutineScope.launch {
                            repository.moveToTrash(tx)
                        }
                    }
                )
            }

            // Add Transaction
            composable(
                route = Screen.AddTransaction.route,
                arguments = listOf(navArgument("type") {
                    type = NavType.StringType
                    defaultValue = "EXPENSE"
                })
            ) { backStackEntry ->
                val type = backStackEntry.arguments?.getString("type") ?: "EXPENSE"
                AddEditTransactionScreen(
                    transactionId = null,
                    initialTypeString = type,
                    repository = repository,
                    userPreferences = userPreferences,
                    accounts = accounts,
                    categories = categories,
                    allTransactions = transactions,
                    allBudgets = allBudgets,
                    onBack = { navController.popBackStack() }
                )
            }

            // Edit Transaction
            composable(
                route = Screen.EditTransaction.route,
                arguments = listOf(navArgument("transactionId") { type = NavType.LongType })
            ) { backStackEntry ->
                val txId = backStackEntry.arguments?.getLong("transactionId") ?: 0L
                AddEditTransactionScreen(
                    transactionId = txId,
                    initialTypeString = null,
                    repository = repository,
                    userPreferences = userPreferences,
                    accounts = accounts,
                    categories = categories,
                    allTransactions = transactions,
                    allBudgets = allBudgets,
                    onBack = { navController.popBackStack() }
                )
            }

            // Accounts
            composable(Screen.Accounts.route) {
                AccountsScreen(
                    accounts = accounts,
                    userPreferences = userPreferences,
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onNavigateToDetail = { accountId ->
                        navController.navigate(Screen.AccountDetail.createRoute(accountId))
                    },
                    onNavigateToCardsManager = {
                        navController.navigate(Screen.CardsManager.route)
                    },
                    onNavigateToCardScan = {
                        cardScanTarget = Screen.Accounts.route
                        navController.navigate(Screen.CardScan.route)
                    },
                    scannedCardPrefill = if (cardScanTarget == Screen.Accounts.route) pendingScannedCard else null,
                    onConsumeScannedCardPrefill = {
                        pendingScannedCard = null
                        if (cardScanTarget == Screen.Accounts.route) cardScanTarget = null
                    }
                )
            }

            // Cards Manager
            composable(Screen.CardsManager.route) {
                CardsManagerScreen(
                    accounts = accounts,
                    userPreferences = userPreferences,
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onNavigateToCardScan = {
                        cardScanTarget = Screen.CardsManager.route
                        navController.navigate(Screen.CardScan.route)
                    },
                    scannedCardPrefill = if (cardScanTarget == Screen.CardsManager.route) pendingScannedCard else null,
                    onConsumeScannedCardPrefill = {
                        pendingScannedCard = null
                        if (cardScanTarget == Screen.CardsManager.route) cardScanTarget = null
                    }
                )
            }

            // Offline Bank Card Scanner (transient in-memory handoff; no card data in route args)
            composable(Screen.CardScan.route) {
                CardScanScreen(
                    onScanComplete = { scanned ->
                        pendingScannedCard = scanned
                        navController.popBackStack()
                    },
                    onManualEntry = {
                        pendingScannedCard = ScannedCard()
                        navController.popBackStack()
                    },
                    onClose = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                route = Screen.AccountDetail.route,
                arguments = listOf(navArgument("accountId") { type = NavType.LongType })
            ) { backStackEntry ->
                val accountId = backStackEntry.arguments?.getLong("accountId") ?: 0L
                AccountDetailScreen(
                    accountId = accountId,
                    repository = repository,
                    userPreferences = userPreferences,
                    categories = categories,
                    onBack = { navController.popBackStack() },
                    onNavigateToEditTransaction = { txId ->
                        navController.navigate(Screen.EditTransaction.createRoute(txId))
                    }
                )
            }

            // Debts, Checks & Installments Hub
            composable(Screen.Debts.route) {
                DebtsScreen(
                    debts = debts,
                    userPreferences = userPreferences,
                    repository = repository,
                    accounts = accounts,
                    installmentPlans = installmentPlans,
                    allInstallments = allInstallments,
                    activeReminders = activeReminders,
                    onBack = if (currentRoute == Screen.Debts.route) null else ({ navController.popBackStack() }),
                    onNavigateToDetail = { debtId ->
                        navController.navigate(Screen.DebtDetail.createRoute(debtId))
                    },
                    onNavigateToInstallmentDetail = { planId ->
                        navController.navigate(Screen.InstallmentDetail.createRoute(planId))
                    }
                )
            }

            composable(Screen.Checks.route) {
                ChecksScreen(
                    debts = debts,
                    userPreferences = userPreferences,
                    repository = repository,
                    accounts = accounts,
                    activeReminders = activeReminders,
                    onBack = { navController.popBackStack() },
                    onNavigateToDetail = { debtId ->
                        navController.navigate(Screen.DebtDetail.createRoute(debtId))
                    }
                )
            }

            composable(
                route = Screen.DebtDetail.route,
                arguments = listOf(navArgument("debtId") { type = NavType.LongType })
            ) { backStackEntry ->
                val debtId = backStackEntry.arguments?.getLong("debtId") ?: 0L
                DebtDetailScreen(
                    debtId = debtId,
                    repository = repository,
                    userPreferences = userPreferences,
                    accounts = accounts,
                    onBack = { navController.popBackStack() }
                )
            }

            // Installments
            composable(Screen.Installments.route) {
                InstallmentsScreen(
                    plans = installmentPlans,
                    userPreferences = userPreferences,
                    repository = repository,
                    accounts = accounts,
                    onBack = { navController.popBackStack() },
                    onNavigateToDetail = { planId ->
                        navController.navigate(Screen.InstallmentDetail.createRoute(planId))
                    }
                )
            }

            composable(
                route = Screen.InstallmentDetail.route,
                arguments = listOf(navArgument("planId") { type = NavType.LongType })
            ) { backStackEntry ->
                val planId = backStackEntry.arguments?.getLong("planId") ?: 0L
                InstallmentDetailScreen(
                    planId = planId,
                    repository = repository,
                    userPreferences = userPreferences,
                    accounts = accounts,
                    onBack = { navController.popBackStack() }
                )
            }

            // Reports
            composable(Screen.Reports.route) {
                ReportsScreen(
                    transactions = transactions,
                    categories = categories,
                    userPreferences = userPreferences,
                    accounts = accounts,
                    onBack = null
                )
            }

            // Budgets
            composable(Screen.Budgets.route) {
                BudgetsScreen(
                    repository = repository,
                    categories = categories,
                    transactions = transactions,
                    userPreferences = userPreferences,
                    onBack = { navController.popBackStack() }
                )
            }

            // Goals
            composable(Screen.Goals.route) {
                GoalsScreen(
                    goals = goals,
                    accounts = accounts,
                    userPreferences = userPreferences,
                    repository = repository,
                    onBack = { navController.popBackStack() }
                )
            }

            // Assets
            composable(Screen.Assets.route) {
                AssetsScreen(
                    assets = assets,
                    netWorth = netWorth,
                    userPreferences = userPreferences,
                    repository = repository,
                    onBack = { navController.popBackStack() }
                )
            }

            // Financial Calendar
            composable(Screen.FinancialCalendar.route) {
                FinancialCalendarScreen(
                    transactions = transactions,
                    categories = categories,
                    userPreferences = userPreferences,
                    debts = debts,
                    installmentPlans = installmentPlans,
                    allInstallments = allInstallments,
                    accounts = accounts,
                    onBack = { navController.popBackStack() }
                )
            }

            // Reminders
            composable(Screen.Reminders.route) {
                RemindersScreen(
                    repository = repository,
                    userPreferences = userPreferences,
                    onBack = { navController.popBackStack() }
                )
            }

            // Checklists
            composable(Screen.Checklists.route) {
                ChecklistsScreen(
                    repository = repository,
                    userPreferences = userPreferences,
                    accounts = accounts,
                    categories = categories,
                    onBack = { navController.popBackStack() }
                )
            }

            // Bahesab (وام و سپرده)
            composable(Screen.Bahesab.route) {
                BahesabScreen(
                    userPreferences = userPreferences,
                    onBack = { navController.popBackStack() }
                )
            }

            // Chand Rooz (Chichi Plus)
            composable(Screen.ChandRooz.route) {
                ChandRoozScreen(
                    repository = repository,
                    userPreferences = userPreferences,
                    onBack = { navController.popBackStack() }
                )
            }

            // Backup & Restore
            composable(Screen.BackupRestore.route) {
                BackupRestoreScreen(
                    backupRepository = backupRepository,
                    userPreferences = userPreferences,
                    preferencesRepo = preferencesRepo,
                    onBack = { navController.popBackStack() }
                )
            }

            // Trash
            composable(Screen.Trash.route) {
                TrashScreen(
                    repository = repository,
                    userPreferences = userPreferences,
                    categories = categories,
                    onBack = { navController.popBackStack() }
                )
            }

            // Settings
            composable(Screen.Settings.route) {
                SettingsScreen(
                    userPreferences = userPreferences,
                    preferencesRepo = preferencesRepo,
                    onNavigateToSecurity = { navController.navigate(Screen.SecuritySettings.route) },
                    onNavigateToBackup = { navController.navigate(Screen.BackupRestore.route) },
                    onNavigateToTrash = { navController.navigate(Screen.Trash.route) },
                    onNavigateToAbout = { navController.navigate(Screen.About.route) },
                    onBack = null
                )
            }

            composable(Screen.SecuritySettings.route) {
                SecuritySettingsScreen(
                    userPreferences = userPreferences,
                    preferencesRepo = preferencesRepo,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.About.route) {
                AboutScreen(
                    onBack = { navController.popBackStack() }
                )
            }
        }
            }

            if (glassActive) {
                GlassTopEdge(
                    backdrop = glassChrome.combined,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }

            AnimatedVisibility(
                visible = glassActive && showBottomBar,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                ) + fadeOut(animationSpec = tween(durationMillis = 150)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val activeTab = BottomNavItem.entries.firstOrNull { it.route == currentRoute } ?: BottomNavItem.HOME
                GlassTabBar(
                    tabs = BottomNavItem.entries,
                    current = activeTab,
                    onSelect = { item ->
                        glassMini = false
                        if (glassSearch.active) glassSearch.close()
                        if (currentRoute != item.route) {
                            navController.navigate(item.route) {
                                popUpTo(Screen.Home.route)
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    backdrop = glassChrome.combined,
                    minimized = glassMini,
                    onExpand = { glassMini = false },
                    search = glassSearch,
                    onOpenSearch = {
                        glassMini = false
                        glassSearch.active = true
                        if (currentRoute != Screen.Transactions.route) {
                            navController.navigate(Screen.Transactions.route) {
                                popUpTo(Screen.Home.route)
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    tilt = glassTilt
                )
            }
        }
    }
    }
}
