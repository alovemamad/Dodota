package ir.mmd.dodota.ui.screens.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.mmd.dodota.BuildConfig
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.AppCurrency
import ir.mmd.dodota.data.model.AppFontFamilyOption
import ir.mmd.dodota.data.model.AppFontSizePreset
import ir.mmd.dodota.data.model.AppDesignMode
import ir.mmd.dodota.data.model.AppThemeMode
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.ui.components.BatteryOptimizationGuideDialog
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.UpdateDialog
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.DodotaDesignPicker
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassAppearanceSection
import ir.mmd.dodota.ui.glass.GlassBadge
import ir.mmd.dodota.ui.glass.GlassChip
import ir.mmd.dodota.ui.glass.GlassGroup
import ir.mmd.dodota.ui.glass.GlassLargeTitle
import ir.mmd.dodota.ui.glass.GlassLookSection
import ir.mmd.dodota.ui.glass.GlassPageBar
import ir.mmd.dodota.ui.glass.GlassRow
import ir.mmd.dodota.ui.glass.GlassSectionHeader
import ir.mmd.dodota.ui.glass.GlassSwitchRow
import ir.mmd.dodota.ui.glass.IosColors
import ir.mmd.dodota.ui.glass.LocalGlassBackdrop
import ir.mmd.dodota.ui.glass.glassBottomExtraPadding
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.ui.theme.getDodotaFontFamily
import ir.mmd.dodota.util.AlarmSoundManager
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    userPreferences: UserPreferences,
    preferencesRepo: UserPreferencesRepository,
    onNavigateToSecurity: () -> Unit,
    onNavigateToBackup: () -> Unit,
    onNavigateToTrash: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showThemeModeDialog by remember { mutableStateOf(false) }
    var showTypographyDialog by remember { mutableStateOf(false) }
    var showGithubUpdateDialog by remember { mutableStateOf(false) }
    var showSnoozeDurationDialog by remember { mutableStateOf(false) }
    var showRingDurationDialog by remember { mutableStateOf(false) }
    var showBatteryGuideDialog by remember { mutableStateOf(false) }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            val uriStr = pickedUri?.toString().orEmpty()
            val title = try {
                if (pickedUri != null) {
                    RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.settings_picked_ringtone_fallback)
                } else {
                    context.getString(R.string.settings_default_ringtone)
                }
            } catch (e: Exception) {
                Log.w("SettingsScreen", "Failed resolving ringtone title", e)
                context.getString(R.string.settings_picked_ringtone_fallback)
            }
            coroutineScope.launch {
                preferencesRepo.setAlarmRingtone(uriStr, title)
                Toast.makeText(context, context.getString(R.string.settings_ringtone_saved_toast), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchAlarmRingtonePicker() {
        try {
            val currentUri = userPreferences.alarmRingtoneUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(R.string.settings_ringtone_picker_title))
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
            }
            ringtonePickerLauncher.launch(pickerIntent)
        } catch (e: Exception) {
            Log.e("SettingsScreen", "Failed opening ringtone picker", e)
            Toast.makeText(context, context.getString(R.string.settings_ringtone_picker_err), Toast.LENGTH_SHORT).show()
        }
    }

    val fontPercent = (userPreferences.fontScale * 100f).roundToInt()
    val resolvedRingtoneTitle = userPreferences.alarmRingtoneTitle.ifBlank {
        stringResource(R.string.settings_default_ringtone)
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val glassExtraBottom = glassBottomExtraPadding()
    val effectiveBottomInset = if (glassExtraBottom > 0.dp) glassExtraBottom + navBottom else 0.dp

    if (Glass.active) {
        val c = Glass.colors
        val updateSubtitle = if (userPreferences.lastUpdateCheckMillis > 0L) {
            PersianNumberFormatter.formatDigits(
                stringResource(
                    R.string.settings_update_ver_checked,
                    BuildConfig.VERSION_NAME,
                    PersianDateHelper.formatToPersianDate(userPreferences.lastUpdateCheckMillis)
                ),
                userPreferences.currency
            )
        } else {
            PersianNumberFormatter.formatDigits(
                stringResource(R.string.settings_update_ver_check, BuildConfig.VERSION_NAME),
                userPreferences.currency
            )
        }
        Scaffold(
            containerColor = glassPageContainerColor(),
            contentColor = glassPageContentColor(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(glassPageContainerColor()),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp + effectiveBottomInset),
            ) {
                item {
                    if (onBack != null) {
                        GlassPageBar(stringResource(R.string.settings_title_glass), onBack = onBack)
                    } else {
                        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                            GlassLargeTitle(
                                text = stringResource(R.string.settings_title_glass),
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                    }
                }

                item {
                    DodotaDesignPicker(
                        selected = userPreferences.designMode,
                        onSelect = { mode ->
                            coroutineScope.launch {
                                preferencesRepo.setDesignMode(mode)
                            }
                        }
                    )
                }

                item {
                    GlassAppearanceSection(
                        prefs = userPreferences.glassPrefs,
                        onUpdatePrefs = { transform ->
                            coroutineScope.launch {
                                preferencesRepo.updateGlassPrefs(transform)
                            }
                        }
                    )
                }

                item {
                    GlassLookSection(
                        prefs = userPreferences.glassPrefs,
                        onUpdatePrefs = { transform ->
                            coroutineScope.launch {
                                preferencesRepo.updateGlassPrefs(transform)
                            }
                        }
                    )
                }

                item {
                    GlassSectionHeader(stringResource(R.string.settings_sec_finance_text))
                    GlassGroup(inset = 58.dp) {
                        GlassRow(
                            title = stringResource(R.string.settings_font_title),
                            value = stringResource(
                                R.string.settings_font_value,
                                stringResource(userPreferences.fontFamily.titleRes),
                                PersianNumberFormatter.formatDigits(fontPercent, userPreferences.currency)
                            ),
                            leading = {
                                GlassBadge(IosColors.indigo(c.dark), icon = Icons.Outlined.FontDownload)
                            },
                            chevron = true,
                            onClick = { showTypographyDialog = true },
                            modifier = Modifier.testTag("settings_typography_card")
                        )
                        GlassRow(
                            title = stringResource(R.string.settings_currency_title),
                            value = stringResource(userPreferences.currency.titleRes),
                            leading = {
                                GlassBadge(IosColors.green(c.dark), icon = Icons.Outlined.Payments)
                            },
                            chevron = true,
                            onClick = { showCurrencyDialog = true },
                            modifier = Modifier.testTag("settings_currency_card")
                        )
                    }
                }

                item {
                    GlassSectionHeader(stringResource(R.string.settings_sec_security_smart))
                    GlassGroup(inset = 58.dp) {
                        GlassRow(
                            title = stringResource(R.string.settings_lock_bio_title),
                            value = if (userPreferences.isPinEnabled) stringResource(R.string.settings_status_on) else stringResource(R.string.settings_status_off),
                            leading = {
                                GlassBadge(IosColors.orange(c.dark), icon = Icons.Outlined.Lock)
                            },
                            chevron = true,
                            onClick = onNavigateToSecurity,
                            modifier = Modifier.testTag("settings_security_card")
                        )
                        GlassSwitchRow(
                            title = stringResource(R.string.settings_chichi_title),
                            subtitle = stringResource(R.string.settings_chichi_sub_glass),
                            checked = userPreferences.isChichiPlusEnabled,
                            onCheckedChange = { isChecked ->
                                coroutineScope.launch {
                                    preferencesRepo.setChichiPlusEnabled(isChecked)
                                }
                            },
                            leading = {
                                GlassBadge(IosColors.purple(c.dark), icon = Icons.Outlined.DateRange)
                            },
                            modifier = Modifier.testTag("settings_chichi_plus_switch")
                        )
                    }
                }

                item {
                    GlassSectionHeader(stringResource(R.string.settings_sec_alarms))
                    GlassGroup(inset = 58.dp) {
                        GlassRow(
                            title = stringResource(R.string.settings_ringtone_title),
                            value = resolvedRingtoneTitle,
                            leading = {
                                GlassBadge(IosColors.pink(c.dark), icon = Icons.Outlined.MusicNote)
                            },
                            chevron = true,
                            onClick = { launchAlarmRingtonePicker() },
                            modifier = Modifier.testTag("settings_alarm_ringtone_card")
                        )
                        GlassSwitchRow(
                            title = stringResource(R.string.settings_vibrate_title),
                            subtitle = stringResource(R.string.settings_vibrate_sub),
                            checked = userPreferences.alarmVibrateEnabled,
                            onCheckedChange = { isChecked ->
                                coroutineScope.launch {
                                    preferencesRepo.setAlarmVibrateEnabled(isChecked)
                                }
                            },
                            leading = {
                                GlassBadge(IosColors.orange(c.dark), icon = Icons.Outlined.Vibration)
                            },
                            modifier = Modifier.testTag("settings_alarm_vibrate_switch")
                        )
                        GlassRow(
                            title = stringResource(R.string.settings_snooze_title),
                            value = stringResource(
                                R.string.settings_snooze_val,
                                PersianNumberFormatter.formatDigits(userPreferences.alarmSnoozeMinutes, userPreferences.currency)
                            ),
                            leading = {
                                GlassBadge(IosColors.indigo(c.dark), icon = Icons.Outlined.Snooze)
                            },
                            chevron = true,
                            onClick = { showSnoozeDurationDialog = true },
                            modifier = Modifier.testTag("settings_alarm_snooze_card")
                        )
                        GlassRow(
                            title = stringResource(R.string.settings_ring_duration_title),
                            value = stringResource(
                                R.string.settings_ring_duration_val,
                                PersianNumberFormatter.formatDigits(userPreferences.alarmRingDurationSeconds, userPreferences.currency)
                            ),
                            leading = {
                                GlassBadge(IosColors.teal(c.dark), icon = Icons.Outlined.Timer)
                            },
                            chevron = true,
                            onClick = { showRingDurationDialog = true },
                            modifier = Modifier.testTag("settings_alarm_duration_card")
                        )
                        GlassRow(
                            title = stringResource(R.string.settings_alarm_test_title),
                            subtitle = stringResource(R.string.settings_alarm_test_sub),
                            leading = {
                                GlassBadge(IosColors.green(c.dark), icon = Icons.Outlined.NotificationsActive)
                            },
                            chevron = true,
                            onClick = {
                                AlarmSoundManager.startAlarmService(
                                    context = context,
                                    reminderId = 0L,
                                    notifId = 998899,
                                    title = context.getString(R.string.settings_alarm_test_notif_title),
                                    desc = context.getString(R.string.settings_alarm_test_notif_desc),
                                    isTestPreview = true
                                )
                            },
                            modifier = Modifier.testTag("settings_alarm_test_card")
                        )
                        GlassRow(
                            title = stringResource(R.string.settings_battery_guide_title),
                            subtitle = stringResource(R.string.settings_battery_guide_sub),
                            leading = {
                                GlassBadge(IosColors.yellow(c.dark), icon = Icons.Outlined.BatteryChargingFull)
                            },
                            chevron = true,
                            onClick = { showBatteryGuideDialog = true },
                            modifier = Modifier.testTag("settings_alarm_battery_guide_card")
                        )
                    }
                }

                item {
                    GlassSectionHeader(stringResource(R.string.settings_sec_data))
                    GlassGroup(inset = 58.dp) {
                        GlassRow(
                            title = stringResource(R.string.settings_backup_title),
                            leading = {
                                GlassBadge(IosColors.blue(c.dark), icon = Icons.Outlined.Backup)
                            },
                            chevron = true,
                            onClick = onNavigateToBackup,
                            modifier = Modifier.testTag("settings_backup_card")
                        )
                        GlassRow(
                            title = stringResource(R.string.settings_trash_title),
                            leading = {
                                GlassBadge(IosColors.red(c.dark), icon = Icons.Outlined.Delete)
                            },
                            chevron = true,
                            onClick = onNavigateToTrash,
                            modifier = Modifier.testTag("settings_trash_card")
                        )
                    }
                }

                item {
                    GlassSectionHeader(stringResource(R.string.settings_sec_about_update))
                    GlassGroup(inset = 58.dp) {
                        GlassRow(
                            title = stringResource(R.string.settings_check_update_title),
                            subtitle = updateSubtitle,
                            leading = {
                                GlassBadge(IosColors.teal(c.dark), icon = Icons.Outlined.SystemUpdate)
                            },
                            chevron = true,
                            onClick = { showGithubUpdateDialog = true },
                            modifier = Modifier.testTag("settings_github_update_card")
                        )
                        GlassRow(
                            title = stringResource(R.string.settings_about_title),
                            value = PersianNumberFormatter.formatDigits(
                                stringResource(R.string.settings_version_short, BuildConfig.VERSION_NAME),
                                userPreferences.currency
                            ),
                            leading = {
                                GlassBadge(IosColors.gray(c.dark), icon = Icons.Outlined.Info)
                            },
                            chevron = true,
                            onClick = onNavigateToAbout,
                            modifier = Modifier.testTag("settings_about_card")
                        )
                    }
                }
            }
        }
    } else {
    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.settings_title_classic),
                onBackClick = onBack
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Design Mode Picker (Classic vs Liquid Glass)
            item {
                DodotaDesignPicker(
                    selected = userPreferences.designMode,
                    onSelect = { mode ->
                        coroutineScope.launch {
                            preferencesRepo.setDesignMode(mode)
                        }
                    }
                )
            }

            // General & Appearance Settings Section
            item {
                Text(
                    text = stringResource(R.string.settings_sec_general_classic),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.Palette,
                    title = stringResource(R.string.settings_theme_title),
                    subtitle = stringResource(userPreferences.themeMode.titleRes),
                    onClick = { showThemeModeDialog = true },
                    testTag = "settings_theme_card"
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.FontDownload,
                    title = stringResource(R.string.settings_font_title),
                    subtitle = stringResource(
                        R.string.settings_font_value,
                        stringResource(userPreferences.fontFamily.titleRes),
                        PersianNumberFormatter.formatDigits(fontPercent, userPreferences.currency)
                    ),
                    onClick = { showTypographyDialog = true },
                    testTag = "settings_typography_card"
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.Payments,
                    title = stringResource(R.string.settings_currency_title),
                    subtitle = stringResource(userPreferences.currency.titleRes),
                    onClick = { showCurrencyDialog = true },
                    testTag = "settings_currency_card"
                )
            }

            // Security & Privacy Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_sec_security_classic),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.Lock,
                    title = stringResource(R.string.settings_lock_bio_title),
                    subtitle = if (userPreferences.isPinEnabled) stringResource(R.string.settings_status_on) else stringResource(R.string.settings_status_off),
                    onClick = onNavigateToSecurity,
                    testTag = "settings_security_card"
                )
            }

            // Chichi Plus Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.settings_chichi_header_classic),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_badge_new),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            item {
                SettingsSwitchCard(
                    icon = Icons.Outlined.DateRange,
                    title = stringResource(R.string.settings_chichi_title),
                    subtitle = stringResource(R.string.settings_chichi_sub_classic),
                    checked = userPreferences.isChichiPlusEnabled,
                    onCheckedChange = { isChecked ->
                        coroutineScope.launch {
                            preferencesRepo.setChichiPlusEnabled(isChecked)
                        }
                    },
                    testTag = "settings_chichi_plus_switch"
                )
            }

            // Alarm & Reminder Settings Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_sec_alarms),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.MusicNote,
                    title = stringResource(R.string.settings_ringtone_title),
                    subtitle = resolvedRingtoneTitle,
                    onClick = { launchAlarmRingtonePicker() },
                    testTag = "settings_alarm_ringtone_card"
                )
            }

            item {
                SettingsSwitchCard(
                    icon = Icons.Outlined.Vibration,
                    title = stringResource(R.string.settings_vibrate_title),
                    subtitle = stringResource(R.string.settings_vibrate_sub),
                    checked = userPreferences.alarmVibrateEnabled,
                    onCheckedChange = { isChecked ->
                        coroutineScope.launch {
                            preferencesRepo.setAlarmVibrateEnabled(isChecked)
                        }
                    },
                    testTag = "settings_alarm_vibrate_switch"
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.Snooze,
                    title = stringResource(R.string.settings_snooze_title),
                    subtitle = stringResource(
                        R.string.settings_snooze_val,
                        PersianNumberFormatter.formatDigits(userPreferences.alarmSnoozeMinutes, userPreferences.currency)
                    ),
                    onClick = { showSnoozeDurationDialog = true },
                    testTag = "settings_alarm_snooze_card"
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.Timer,
                    title = stringResource(R.string.settings_ring_duration_title),
                    subtitle = stringResource(
                        R.string.settings_ring_duration_val,
                        PersianNumberFormatter.formatDigits(userPreferences.alarmRingDurationSeconds, userPreferences.currency)
                    ),
                    onClick = { showRingDurationDialog = true },
                    testTag = "settings_alarm_duration_card"
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.NotificationsActive,
                    title = stringResource(R.string.settings_alarm_test_title),
                    subtitle = stringResource(R.string.settings_alarm_test_sub),
                    onClick = {
                        AlarmSoundManager.startAlarmService(
                            context = context,
                            reminderId = 0L,
                            notifId = 998899,
                            title = context.getString(R.string.settings_alarm_test_notif_title),
                            desc = context.getString(R.string.settings_alarm_test_notif_desc),
                            isTestPreview = true
                        )
                    },
                    testTag = "settings_alarm_test_card"
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.BatteryChargingFull,
                    title = stringResource(R.string.settings_battery_guide_title),
                    subtitle = stringResource(R.string.settings_battery_guide_sub),
                    onClick = { showBatteryGuideDialog = true },
                    testTag = "settings_alarm_battery_guide_card"
                )
            }

            // Data & Storage Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_sec_data),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.Backup,
                    title = stringResource(R.string.settings_backup_title),
                    subtitle = "",
                    onClick = onNavigateToBackup,
                    testTag = "settings_backup_card"
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.Delete,
                    title = stringResource(R.string.settings_trash_title),
                    subtitle = "",
                    onClick = onNavigateToTrash,
                    testTag = "settings_trash_card"
                )
            }

            // Support & Updates & About Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_sec_about_update),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item {
                val updateSubtitle = if (userPreferences.lastUpdateCheckMillis > 0L) {
                    PersianNumberFormatter.formatDigits(
                        stringResource(
                            R.string.settings_update_ver_checked_classic,
                            BuildConfig.VERSION_NAME,
                            PersianDateHelper.formatToPersianDate(userPreferences.lastUpdateCheckMillis)
                        ),
                        userPreferences.currency
                    )
                } else {
                    PersianNumberFormatter.formatDigits(
                        stringResource(R.string.settings_update_ver_check_classic, BuildConfig.VERSION_NAME),
                        userPreferences.currency
                    )
                }
                SettingsItemCard(
                    icon = Icons.Outlined.SystemUpdate,
                    title = stringResource(R.string.settings_check_update_title),
                    subtitle = updateSubtitle,
                    onClick = { showGithubUpdateDialog = true },
                    testTag = "settings_github_update_card"
                )
            }

            item {
                SettingsItemCard(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.settings_about_title),
                    subtitle = PersianNumberFormatter.formatDigits(
                        stringResource(R.string.settings_version_short, BuildConfig.VERSION_NAME),
                        userPreferences.currency
                    ),
                    onClick = onNavigateToAbout,
                    testTag = "settings_about_card"
                )
            }
        }
    }
    }

    if (showGithubUpdateDialog) {
        UpdateDialog(
            userPreferences = userPreferences,
            preferencesRepo = preferencesRepo,
            initialRelease = null,
            onDismissLater = { version ->
                coroutineScope.launch {
                    preferencesRepo.dismissUpdateForCooldown(version)
                }
                showGithubUpdateDialog = false
            },
            onDismiss = { showGithubUpdateDialog = false }
        )
    }

    if (showTypographyDialog) {
        TypographyCustomizationDialog(
            userPreferences = userPreferences,
            onSelectFontFamily = { font ->
                coroutineScope.launch {
                    preferencesRepo.setFontFamily(font)
                }
            },
            onChangeFontScale = { scale ->
                coroutineScope.launch {
                    preferencesRepo.setFontScale(scale)
                }
            },
            onDismiss = { showTypographyDialog = false }
        )
    }

    if (showCurrencyDialog) {
        DodotaAlertDialog(
            onDismissRequest = { showCurrencyDialog = false },
            title = { Text(stringResource(R.string.settings_currency_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppCurrency.values().forEach { curr ->
                        val isSelected = userPreferences.currency == curr
                        val sampleText = PersianNumberFormatter.formatCurrency(2500000L, curr)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    coroutineScope.launch {
                                        PersianNumberFormatter.globalUseEnglishDigits = curr.isEnglishDigits
                                        preferencesRepo.setCurrency(curr)
                                        showCurrencyDialog = false
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        coroutineScope.launch {
                                            PersianNumberFormatter.globalUseEnglishDigits = curr.isEnglishDigits
                                            preferencesRepo.setCurrency(curr)
                                            showCurrencyDialog = false
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(curr.titleRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_currency_sample, sampleText),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCurrencyDialog = false }) {
                    Text(stringResource(R.string.common_close))
                }
            }
        )
    }

    if (showThemeModeDialog) {
        DodotaAlertDialog(
            onDismissRequest = { showThemeModeDialog = false },
            title = { Text(stringResource(R.string.settings_theme_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppThemeMode.values().forEach { mode ->
                        val isSelected = userPreferences.themeMode == mode
                        val accentBorderColor = when (mode) {
                            AppThemeMode.VIP_RED -> Color(0xFFFF1E42)
                            AppThemeMode.LIGHT -> Color(0xFFF59E0B)
                            AppThemeMode.DARK -> Color(0xFF38BDF8)
                            AppThemeMode.SYSTEM -> Color(0xFF0EA5E9)
                            AppThemeMode.BLUBANK -> Color(0xFF3B82F6)
                            AppThemeMode.EMERALD -> Color(0xFF10B981)
                            AppThemeMode.SUNSET -> Color(0xFFC084FC)
                            AppThemeMode.GOLD -> Color(0xFFF59E0B)
                            AppThemeMode.PURPLE -> Color(0xFFA855F7)
                            AppThemeMode.BLACK -> Color(0xFF38BDF8)
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (isSelected) BorderStroke(1.5.dp, accentBorderColor) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    coroutineScope.launch {
                                        preferencesRepo.setThemeMode(mode)
                                        showThemeModeDialog = false
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ThemeModePreviewCircle(mode = mode)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(mode.titleRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val sub = stringResource(mode.subtitleRes)
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = dodotaMutedTextColor()
                                        )
                                    }
                                }
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        coroutineScope.launch {
                                            preferencesRepo.setThemeMode(mode)
                                            showThemeModeDialog = false
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeModeDialog = false }) {
                    Text(stringResource(R.string.common_close))
                }
            }
        )
    }

    if (showSnoozeDurationDialog) {
        val snoozeOptions = listOf(5, 10, 15, 30)
        DodotaAlertDialog(
            onDismissRequest = { showSnoozeDurationDialog = false },
            title = { Text(stringResource(R.string.settings_snooze_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snoozeOptions.forEach { mins ->
                        val isSelected = userPreferences.alarmSnoozeMinutes == mins
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    coroutineScope.launch {
                                        preferencesRepo.setAlarmSnoozeMinutes(mins)
                                        showSnoozeDurationDialog = false
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        coroutineScope.launch {
                                            preferencesRepo.setAlarmSnoozeMinutes(mins)
                                            showSnoozeDurationDialog = false
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(
                                        R.string.settings_snooze_val,
                                        PersianNumberFormatter.formatDigits(mins, userPreferences.currency)
                                    ),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSnoozeDurationDialog = false }) {
                    Text(stringResource(R.string.common_close))
                }
            }
        )
    }

    if (showRingDurationDialog) {
        val durationOptions = listOf(30, 60, 120)
        DodotaAlertDialog(
            onDismissRequest = { showRingDurationDialog = false },
            title = { Text(stringResource(R.string.settings_ring_duration_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    durationOptions.forEach { secs ->
                        val isSelected = userPreferences.alarmRingDurationSeconds == secs
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    coroutineScope.launch {
                                        preferencesRepo.setAlarmRingDurationSeconds(secs)
                                        showRingDurationDialog = false
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        coroutineScope.launch {
                                            preferencesRepo.setAlarmRingDurationSeconds(secs)
                                            showRingDurationDialog = false
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(
                                        R.string.settings_ring_duration_val,
                                        PersianNumberFormatter.formatDigits(secs, userPreferences.currency)
                                    ),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRingDurationDialog = false }) {
                    Text(stringResource(R.string.common_close))
                }
            }
        )
    }

    if (showBatteryGuideDialog) {
        BatteryOptimizationGuideDialog(
            onDismiss = { showBatteryGuideDialog = false }
        )
    }
}

@Composable
private fun TypographyCustomizationDialog(
    userPreferences: UserPreferences,
    onSelectFontFamily: (AppFontFamilyOption) -> Unit,
    onChangeFontScale: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var activeFont by remember(userPreferences.fontFamily) { mutableStateOf(userPreferences.fontFamily) }
    var activeScale by remember(userPreferences.fontScale) { mutableStateOf(userPreferences.fontScale) }
    val currentScale = activeScale
    val currentPercent = (currentScale * 100f).roundToInt()
    val currentFont = activeFont
    val previewFontFamily = getDodotaFontFamily(currentFont)

    ir.mmd.dodota.ui.glass.RegisterModalBlur()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(
            LocalGlassBackdrop provides null,
            LocalContentColor provides (if (Glass.active) Glass.colors.label else MaterialTheme.colorScheme.onSurface)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (Glass.active) Glass.colors.dim else Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
        GlassCard(
            shape = RoundedCornerShape(28.dp),
            elevation = 10.dp,
            isHighlighted = true,
            isPopup = true,
            modifier = Modifier
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.TextFields,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_font_dialog_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = stringResource(R.string.settings_font_dialog_sub),
                                style = MaterialTheme.typography.labelSmall,
                                color = dodotaMutedTextColor()
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Live Preview Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (Glass.active) Glass.colors.solidCell.copy(alpha = 0.9f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_font_preview_title),
                                fontFamily = previewFontFamily,
                                fontSize = (12f * currentScale).sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "${stringResource(currentFont.titleRes)} • ${PersianNumberFormatter.formatDigits(currentPercent, userPreferences.currency)}٪",
                                    fontFamily = previewFontFamily,
                                    fontSize = (11f * currentScale).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_font_preview_sample_title),
                                    fontFamily = previewFontFamily,
                                    fontSize = (15f * currentScale).sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = PersianNumberFormatter.formatDigits(
                                        stringResource(
                                            R.string.settings_font_preview_sample_sub,
                                            PersianNumberFormatter.formatDigits(25, userPreferences.currency),
                                            PersianNumberFormatter.formatDigits(1404, userPreferences.currency)
                                        ),
                                        userPreferences.currency
                                    ),
                                    fontFamily = previewFontFamily,
                                    fontSize = (12f * currentScale).sp,
                                    color = dodotaMutedTextColor()
                                )
                            }
                            Text(
                                text = "+ ${PersianNumberFormatter.formatCurrency(18500000L, userPreferences.currency)}",
                                fontFamily = previewFontFamily,
                                fontSize = (14f * currentScale).sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = IncomeGreen
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Scrollable Body: Font Size Controls + Font Family List
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Font Size Section
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_font_size_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${PersianNumberFormatter.formatDigits(currentPercent, userPreferences.currency)}٪",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (currentPercent != 100) {
                                        TextButton(
                                            onClick = {
                                                activeScale = 1.0f
                                                onChangeFontScale(1.0f)
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Text(stringResource(R.string.settings_font_reset), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Slider with - / + buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        val newScale = (activeScale - 0.04f).coerceIn(0.80f, 1.35f)
                                        activeScale = newScale
                                        onChangeFontScale(newScale)
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("font_scale_decrease_button")
                                 ) {
                                     Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.settings_font_smaller_cd), modifier = Modifier.size(18.dp))
                                 }

                                 Slider(
                                     value = activeScale,
                                     onValueChange = {
                                         activeScale = it
                                         onChangeFontScale(it)
                                     },
                                     valueRange = 0.80f..1.35f,
                                     steps = 10,
                                     modifier = Modifier
                                         .weight(1f)
                                         .testTag("font_scale_slider")
                                 )

                                 FilledTonalIconButton(
                                     onClick = {
                                         val newScale = (activeScale + 0.04f).coerceIn(0.80f, 1.35f)
                                         activeScale = newScale
                                         onChangeFontScale(newScale)
                                     },
                                     modifier = Modifier
                                         .size(36.dp)
                                         .testTag("font_scale_increase_button")
                                 ) {
                                     Icon(Icons.Default.Add, contentDescription = stringResource(R.string.settings_font_larger_cd), modifier = Modifier.size(18.dp))
                                 }
                             }

                             // Quick Presets Row
                             Row(
                                 modifier = Modifier
                                     .fillMaxWidth()
                                     .horizontalScroll(rememberScrollState()),
                                 horizontalArrangement = Arrangement.spacedBy(6.dp)
                             ) {
                                 AppFontSizePreset.entries.forEach { preset ->
                                     val isPresetSelected = kotlin.math.abs(activeScale - preset.scale) < 0.03f
                                     if (Glass.active) {
                                         GlassChip(
                                             label = stringResource(preset.titleRes),
                                             selected = isPresetSelected,
                                             onClick = {
                                                 activeScale = preset.scale
                                                 onChangeFontScale(preset.scale)
                                             }
                                         )
                                     } else {
                                         FilterChip(
                                             selected = isPresetSelected,
                                             onClick = {
                                                 activeScale = preset.scale
                                                 onChangeFontScale(preset.scale)
                                             },
                                             label = {
                                                 Text(
                                                     text = stringResource(preset.titleRes),
                                                     style = MaterialTheme.typography.labelSmall,
                                                     fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Normal
                                                 )
                                             }
                                         )
                                     }
                                 }
                             }
                         }
                     }

                     // 2. Font Family List Section
                     Text(
                         text = PersianNumberFormatter.formatDigits(
                             stringResource(
                                 R.string.settings_font_list_header,
                                 PersianNumberFormatter.formatDigits(AppFontFamilyOption.entries.size, userPreferences.currency)
                             ),
                             userPreferences.currency
                         ),
                         style = MaterialTheme.typography.bodyMedium,
                         fontWeight = FontWeight.ExtraBold,
                         color = MaterialTheme.colorScheme.primary
                     )

                     AppFontFamilyOption.entries.forEach { fontOption ->
                         val isSelected = currentFont == fontOption
                         val optionFontFamily = getDodotaFontFamily(fontOption)

                         Surface(
                             shape = RoundedCornerShape(16.dp),
                             color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                             else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                             border = BorderStroke(
                                 width = if (isSelected) 1.5.dp else 1.dp,
                                 color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                             ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    activeFont = fontOption
                                    onSelectFontFamily(fontOption)
                                }
                                .testTag("font_option_${fontOption.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Font badge icon
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_font_badge_letter),
                                        fontFamily = optionFontFamily,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.primary
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = stringResource(fontOption.titleRes),
                                            fontFamily = optionFontFamily,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        ) {
                                            Text(
                                                text = stringResource(fontOption.badgeRes),
                                                fontFamily = optionFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(fontOption.subtitleRes),
                                        fontFamily = optionFontFamily,
                                        fontSize = 12.sp,
                                        color = dodotaMutedTextColor()
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.settings_font_digit_sample,
                                            PersianNumberFormatter.formatCurrency(12450000L, userPreferences.currency)
                                        ),
                                        fontFamily = optionFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                                    )
                                }

                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        activeFont = fontOption
                                        onSelectFontFamily(fontOption)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_font_apply_btn), fontWeight = FontWeight.Bold)
                }
            }
        }
        }
        }
    }
}

@Composable
private fun ThemeModePreviewCircle(mode: AppThemeMode) {
    when (mode) {
        AppThemeMode.LIGHT -> {
            // Day (Light): Bright white circle with golden sun icon
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFFFFF))
                    .border(1.5.dp, Color(0xFFF59E0B), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WbSunny,
                    contentDescription = null,
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AppThemeMode.DARK -> {
            // Night (Dark): Deep midnight slate circle with crescent moon icon
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0F172A))
                    .border(1.5.dp, Color(0xFF38BDF8), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DarkMode,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        AppThemeMode.SYSTEM -> {
            // Auto (System Day/Night): Diagonal half-Day (bright white/gold) & half-Night (deep dark/blue) circle
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Right/Top half: Bright Day White
                    drawArc(
                        color = Color(0xFFFFFFFF),
                        startAngle = -45f,
                        sweepAngle = 180f,
                        useCenter = true
                    )
                    // Left/Bottom half: Deep Night Navy
                    drawArc(
                        color = Color(0xFF0F172A),
                        startAngle = 135f,
                        sweepAngle = 180f,
                        useCenter = true
                    )
                    // Small sun dot on Day half
                    drawCircle(
                        color = Color(0xFFF59E0B),
                        radius = size.minDimension * 0.14f,
                        center = androidx.compose.ui.geometry.Offset(
                            x = size.width * 0.66f,
                            y = size.height * 0.34f
                        )
                    )
                    // Small moon dot on Night half
                    drawCircle(
                        color = Color(0xFF38BDF8),
                        radius = size.minDimension * 0.14f,
                        center = androidx.compose.ui.geometry.Offset(
                            x = size.width * 0.34f,
                            y = size.height * 0.66f
                        )
                    )
                }
            }
        }

        AppThemeMode.SUNSET -> {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF9333EA), Color(0xFFF97316))
                        )
                    )
                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            )
        }

        AppThemeMode.BLACK -> {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF000000))
                    .border(1.5.dp, Color(0xFF71717A), CircleShape)
            )
        }

        else -> {
            val previewColor = when (mode) {
                AppThemeMode.VIP_RED -> Color(0xFFFF1E42)
                AppThemeMode.BLUBANK -> Color(0xFF3B82F6)
                AppThemeMode.EMERALD -> Color(0xFF10B981)
                AppThemeMode.GOLD -> Color(0xFFF59E0B)
                AppThemeMode.PURPLE -> Color(0xFFA855F7)
                else -> Color(0xFF3B82F6)
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(previewColor)
                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            )
        }
    }
}

@Composable
fun SettingsItemCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it },
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            )
                        )
                    )
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = dodotaMutedTextColor()
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsSwitchCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it },
        onClick = { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            )
                        )
                    )
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = dodotaMutedTextColor()
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (Glass.active) {
                ir.mmd.dodota.ui.glass.GlassSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.testTag(if (testTag != null) "${testTag}_switch" else "settings_switch")
                )
            } else {
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.testTag(if (testTag != null) "${testTag}_switch" else "settings_switch")
                )
            }
        }
    }
}



