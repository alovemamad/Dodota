package ir.mmd.dodota.data.preferences

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import ir.mmd.dodota.data.model.AppCurrency
import ir.mmd.dodota.data.model.AppDesignMode
import ir.mmd.dodota.data.model.AppFontFamilyOption
import ir.mmd.dodota.data.model.AppThemeMode
import ir.mmd.dodota.data.model.GlassAppearanceMode
import ir.mmd.dodota.data.model.GlassMaterial
import ir.mmd.dodota.data.model.GlassPrefs
import ir.mmd.dodota.data.model.GlassTint
import ir.mmd.dodota.data.model.GlassWallpaper
import ir.mmd.dodota.ui.widget.WidgetUpdater
import ir.mmd.dodota.util.SecurityHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.userDataStore: DataStore<Preferences> by preferencesDataStore(name = "dodota_user_prefs")

data class UserPreferences(
    val currency: AppCurrency = AppCurrency.TOMAN,
    val themeMode: AppThemeMode = AppThemeMode.VIP_RED,
    val fontFamily: AppFontFamilyOption = AppFontFamilyOption.VAZIRMATN,
    val fontScale: Float = 1.0f,
    val isAppLockEnabled: Boolean = false,
    val pinHash: String = "",
    val recoveryCode: String = "",
    val isBiometricEnabled: Boolean = false,
    val autoLockTimeoutMinutes: Int = 1,
    val pinFailedAttempts: Int = 0,
    val pinLockoutUntilMillis: Long = 0L,
    val isAutoBackupEnabled: Boolean = true,
    val lastBackupMillis: Long = 0L,
    val isOnboardingCompleted: Boolean = false,
    val isBalanceHidden: Boolean = false,
    val isChichiPlusEnabled: Boolean = false,
    val githubRepoSlug: String = "",
    val lastUpdateCheckMillis: Long = 0L,
    val latestKnownVersion: String = "",
    val pendingUpdateVersionTag: String = "",
    val pendingUpdateVersionName: String = "",
    val pendingUpdateVersionCode: Int = 0,
    val pendingUpdateTitle: String = "",
    val pendingUpdateNotes: String = "",
    val pendingUpdatePublishedDate: String = "",
    val pendingUpdateReleaseUrl: String = "",
    val pendingUpdateApkUrl: String = "",
    val pendingUpdateApkFileName: String = "",
    val pendingUpdateApkSizeBytes: Long = 0L,
    val dismissedUpdateVersion: String = "",
    val dismissedUpdateAtMillis: Long = 0L,
    val lastNotifiedUpdateVersion: String = "",
    val activeUpdateDownloadId: Long = -1L,
    val activeUpdateDownloadFileName: String = "",
    val activeUpdateDownloadVersion: String = "",
    val designMode: AppDesignMode = AppDesignMode.CLASSIC,
    val glassPrefs: GlassPrefs = GlassPrefs(),
    val alarmRingtoneUri: String = "",
    val alarmRingtoneTitle: String = "",
    val alarmVibrateEnabled: Boolean = true,
    val alarmSnoozeMinutes: Int = 10,
    val alarmRingDurationSeconds: Int = 60,
    val alarmChannelVersion: Int = 4
) {
    val isPinEnabled: Boolean get() = isAppLockEnabled && pinHash.isNotBlank()
    val colorTheme: AppThemeMode get() = themeMode
}

class UserPreferencesRepository(private val context: Context) {

    companion object {
        private const val TAG = "UserPrefsRepo"
        const val PIN_LOCKOUT_THRESHOLD = 5
        private const val PIN_LOCKOUT_BASE_MS = 30_000L
        private const val PIN_LOCKOUT_MAX_MS = 900_000L
    }

    private val dataStore = context.userDataStore

    private object PreferencesKeys {
        val CURRENCY = stringPreferencesKey("app_currency")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val FONT_FAMILY = stringPreferencesKey("app_font_family")
        val FONT_SCALE = floatPreferencesKey("app_font_scale")
        val IS_APP_LOCK_ENABLED = booleanPreferencesKey("is_app_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val RECOVERY_CODE = stringPreferencesKey("recovery_code")
        val IS_BIOMETRIC_ENABLED = booleanPreferencesKey("is_biometric_enabled")
        val AUTO_LOCK_TIMEOUT_MINUTES = intPreferencesKey("auto_lock_timeout_minutes")
        val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val PIN_LOCKOUT_UNTIL_MILLIS = longPreferencesKey("pin_lockout_until_millis")
        val IS_WEEKLY_BACKUP_ENABLED = booleanPreferencesKey("is_weekly_backup_enabled")
        val LAST_BACKUP_MILLIS = longPreferencesKey("last_backup_millis")
        val IS_ONBOARDING_COMPLETED = booleanPreferencesKey("is_onboarding_completed")
        val IS_BALANCE_HIDDEN = booleanPreferencesKey("is_balance_hidden")
        val IS_CHICHI_PLUS_ENABLED = booleanPreferencesKey("is_chichi_plus_enabled")
        val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
        val LAST_UPDATE_CHECK_MILLIS = longPreferencesKey("last_update_check_millis")
        val LATEST_KNOWN_VERSION = stringPreferencesKey("latest_known_version")
        val PENDING_UPDATE_TAG = stringPreferencesKey("pending_update_tag")
        val PENDING_UPDATE_VERSION = stringPreferencesKey("pending_update_version")
        val PENDING_UPDATE_VERSION_CODE = intPreferencesKey("pending_update_version_code")
        val PENDING_UPDATE_TITLE = stringPreferencesKey("pending_update_title")
        val PENDING_UPDATE_NOTES = stringPreferencesKey("pending_update_notes")
        val PENDING_UPDATE_PUBLISHED_DATE = stringPreferencesKey("pending_update_published_date")
        val PENDING_UPDATE_RELEASE_URL = stringPreferencesKey("pending_update_release_url")
        val PENDING_UPDATE_APK_URL = stringPreferencesKey("pending_update_apk_url")
        val PENDING_UPDATE_APK_FILE_NAME = stringPreferencesKey("pending_update_apk_file_name")
        val PENDING_UPDATE_APK_SIZE = longPreferencesKey("pending_update_apk_size")
        val DISMISSED_UPDATE_VERSION = stringPreferencesKey("dismissed_update_version")
        val DISMISSED_UPDATE_AT_MILLIS = longPreferencesKey("dismissed_update_at_millis")
        val LAST_NOTIFIED_UPDATE_VERSION = stringPreferencesKey("last_notified_update_version")
        val ACTIVE_UPDATE_DOWNLOAD_ID = longPreferencesKey("active_update_download_id")
        val ACTIVE_UPDATE_DOWNLOAD_FILE = stringPreferencesKey("active_update_download_file")
        val ACTIVE_UPDATE_DOWNLOAD_VERSION = stringPreferencesKey("active_update_download_version")
        val DESIGN_MODE = stringPreferencesKey("app_design_mode")
        val GLASS_MATERIAL = stringPreferencesKey("glass_material")
        val GLASS_APPEARANCE = stringPreferencesKey("glass_appearance")
        val GLASS_WALLPAPER = stringPreferencesKey("glass_wallpaper")
        val GLASS_TINT = stringPreferencesKey("glass_tint")
        val GLASS_LISTS = booleanPreferencesKey("glass_lists")
        val GLASS_SHRINK_TAB_BAR = booleanPreferencesKey("glass_shrink_tab_bar")
        val GLASS_MOTION_HIGHLIGHTS = booleanPreferencesKey("glass_motion_highlights")
        val GLASS_REDUCE_TRANSPARENCY = booleanPreferencesKey("glass_reduce_transparency")
        val GLASS_HOME_GAUGES = booleanPreferencesKey("glass_home_gauges")
        val GLASS_HOME_SPARKLINES = booleanPreferencesKey("glass_home_sparklines")
        val GLASS_HOME_ACCOUNTS_STRIP = booleanPreferencesKey("glass_home_accounts_strip")
        val GLASS_HOME_TOOLS_GRID = booleanPreferencesKey("glass_home_tools_grid")
        val ALARM_RINGTONE_URI = stringPreferencesKey("alarm_ringtone_uri")
        val ALARM_RINGTONE_TITLE = stringPreferencesKey("alarm_ringtone_title")
        val ALARM_VIBRATE_ENABLED = booleanPreferencesKey("alarm_vibrate_enabled")
        val ALARM_SNOOZE_MINUTES = intPreferencesKey("alarm_snooze_minutes")
        val ALARM_RING_DURATION_SECONDS = intPreferencesKey("alarm_ring_duration_seconds")
        val ALARM_CHANNEL_VERSION = intPreferencesKey("alarm_channel_version")
    }

    val userPreferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                Log.w(TAG, "Failed reading preferences DataStore; emitting defaults", exception)
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            val currencyStr = preferences[PreferencesKeys.CURRENCY] ?: AppCurrency.TOMAN.name
            val themeStr = preferences[PreferencesKeys.THEME_MODE] ?: AppThemeMode.VIP_RED.name
            val fontStr = preferences[PreferencesKeys.FONT_FAMILY] ?: AppFontFamilyOption.VAZIRMATN.name
            val fontScale = (preferences[PreferencesKeys.FONT_SCALE] ?: 1.0f).coerceIn(0.80f, 1.35f)
            val currency = try {
                AppCurrency.valueOf(currencyStr)
            } catch (e: Exception) {
                Log.w(TAG, "Unknown currency '$currencyStr'; falling back to TOMAN", e)
                AppCurrency.TOMAN
            }
            val theme = try {
                when (themeStr) {
                    "GREEN" -> AppThemeMode.EMERALD
                    "BLUE" -> AppThemeMode.BLUBANK
                    else -> AppThemeMode.valueOf(themeStr)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unknown theme '$themeStr'; falling back to VIP_RED", e)
                AppThemeMode.VIP_RED
            }
            val fontFamily = try {
                AppFontFamilyOption.valueOf(fontStr)
            } catch (e: Exception) {
                Log.w(TAG, "Unknown font '$fontStr'; falling back to VAZIRMATN", e)
                AppFontFamilyOption.VAZIRMATN
            }

            val designModeStr = preferences[PreferencesKeys.DESIGN_MODE] ?: AppDesignMode.CLASSIC.name
            val designMode = try {
                AppDesignMode.valueOf(designModeStr)
            } catch (e: Exception) {
                Log.w(TAG, "Unknown designMode '$designModeStr'; falling back to CLASSIC", e)
                AppDesignMode.CLASSIC
            }
            val glassMaterial = try {
                GlassMaterial.valueOf(preferences[PreferencesKeys.GLASS_MATERIAL] ?: GlassMaterial.Clear.name)
            } catch (e: Exception) {
                Log.w(TAG, "Unknown glass material; falling back to Clear", e)
                GlassMaterial.Clear
            }
            val glassAppearance = try {
                GlassAppearanceMode.valueOf(preferences[PreferencesKeys.GLASS_APPEARANCE] ?: GlassAppearanceMode.Automatic.name)
            } catch (e: Exception) {
                Log.w(TAG, "Unknown glass appearance; falling back to Automatic", e)
                GlassAppearanceMode.Automatic
            }
            val glassWallpaper = try {
                GlassWallpaper.valueOf(preferences[PreferencesKeys.GLASS_WALLPAPER] ?: GlassWallpaper.Live.name)
            } catch (e: Exception) {
                Log.w(TAG, "Unknown glass wallpaper; falling back to Live", e)
                GlassWallpaper.Live
            }
            val glassTint = try {
                GlassTint.valueOf(preferences[PreferencesKeys.GLASS_TINT] ?: GlassTint.Blue.name)
            } catch (e: Exception) {
                Log.w(TAG, "Unknown glass tint; falling back to Blue", e)
                GlassTint.Blue
            }

            val glassPrefs = GlassPrefs(
                material = glassMaterial,
                appearance = glassAppearance,
                wallpaper = glassWallpaper,
                tint = glassTint,
                glassLists = preferences[PreferencesKeys.GLASS_LISTS] ?: true,
                shrinkTabBar = preferences[PreferencesKeys.GLASS_SHRINK_TAB_BAR] ?: true,
                motionHighlights = preferences[PreferencesKeys.GLASS_MOTION_HIGHLIGHTS] ?: false,
                reduceTransparency = preferences[PreferencesKeys.GLASS_REDUCE_TRANSPARENCY] ?: false,
                homeGauges = preferences[PreferencesKeys.GLASS_HOME_GAUGES] ?: true,
                homeSparklines = preferences[PreferencesKeys.GLASS_HOME_SPARKLINES] ?: true,
                homeAccountsStrip = preferences[PreferencesKeys.GLASS_HOME_ACCOUNTS_STRIP] ?: true,
                homeToolsGrid = preferences[PreferencesKeys.GLASS_HOME_TOOLS_GRID] ?: true
            )

            UserPreferences(
                currency = currency,
                themeMode = theme,
                fontFamily = fontFamily,
                fontScale = fontScale,
                isAppLockEnabled = preferences[PreferencesKeys.IS_APP_LOCK_ENABLED] ?: false,
                pinHash = preferences[PreferencesKeys.PIN_HASH] ?: "",
                recoveryCode = preferences[PreferencesKeys.RECOVERY_CODE] ?: "",
                isBiometricEnabled = preferences[PreferencesKeys.IS_BIOMETRIC_ENABLED] ?: false,
                autoLockTimeoutMinutes = preferences[PreferencesKeys.AUTO_LOCK_TIMEOUT_MINUTES] ?: 1,
                pinFailedAttempts = preferences[PreferencesKeys.PIN_FAILED_ATTEMPTS] ?: 0,
                pinLockoutUntilMillis = preferences[PreferencesKeys.PIN_LOCKOUT_UNTIL_MILLIS] ?: 0L,
                isAutoBackupEnabled = preferences[PreferencesKeys.IS_WEEKLY_BACKUP_ENABLED] ?: true,
                lastBackupMillis = preferences[PreferencesKeys.LAST_BACKUP_MILLIS] ?: 0L,
                isOnboardingCompleted = preferences[PreferencesKeys.IS_ONBOARDING_COMPLETED] ?: false,
                isBalanceHidden = preferences[PreferencesKeys.IS_BALANCE_HIDDEN] ?: false,
                isChichiPlusEnabled = preferences[PreferencesKeys.IS_CHICHI_PLUS_ENABLED] ?: false,
                githubRepoSlug = preferences[PreferencesKeys.GITHUB_REPO_SLUG] ?: "",
                lastUpdateCheckMillis = preferences[PreferencesKeys.LAST_UPDATE_CHECK_MILLIS] ?: 0L,
                latestKnownVersion = preferences[PreferencesKeys.LATEST_KNOWN_VERSION] ?: "",
                pendingUpdateVersionTag = preferences[PreferencesKeys.PENDING_UPDATE_TAG] ?: "",
                pendingUpdateVersionName = preferences[PreferencesKeys.PENDING_UPDATE_VERSION] ?: "",
                pendingUpdateVersionCode = preferences[PreferencesKeys.PENDING_UPDATE_VERSION_CODE] ?: 0,
                pendingUpdateTitle = preferences[PreferencesKeys.PENDING_UPDATE_TITLE] ?: "",
                pendingUpdateNotes = preferences[PreferencesKeys.PENDING_UPDATE_NOTES] ?: "",
                pendingUpdatePublishedDate = preferences[PreferencesKeys.PENDING_UPDATE_PUBLISHED_DATE] ?: "",
                pendingUpdateReleaseUrl = preferences[PreferencesKeys.PENDING_UPDATE_RELEASE_URL] ?: "",
                pendingUpdateApkUrl = preferences[PreferencesKeys.PENDING_UPDATE_APK_URL] ?: "",
                pendingUpdateApkFileName = preferences[PreferencesKeys.PENDING_UPDATE_APK_FILE_NAME] ?: "",
                pendingUpdateApkSizeBytes = preferences[PreferencesKeys.PENDING_UPDATE_APK_SIZE] ?: 0L,
                dismissedUpdateVersion = preferences[PreferencesKeys.DISMISSED_UPDATE_VERSION] ?: "",
                dismissedUpdateAtMillis = preferences[PreferencesKeys.DISMISSED_UPDATE_AT_MILLIS] ?: 0L,
                lastNotifiedUpdateVersion = preferences[PreferencesKeys.LAST_NOTIFIED_UPDATE_VERSION] ?: "",
                activeUpdateDownloadId = preferences[PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_ID] ?: -1L,
                activeUpdateDownloadFileName = preferences[PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_FILE] ?: "",
                activeUpdateDownloadVersion = preferences[PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_VERSION] ?: "",
                designMode = designMode,
                glassPrefs = glassPrefs,
                alarmRingtoneUri = preferences[PreferencesKeys.ALARM_RINGTONE_URI] ?: "",
                alarmRingtoneTitle = preferences[PreferencesKeys.ALARM_RINGTONE_TITLE]
                    ?: context.getString(ir.mmd.dodota.R.string.settings_default_ringtone),
                alarmVibrateEnabled = preferences[PreferencesKeys.ALARM_VIBRATE_ENABLED] ?: true,
                alarmSnoozeMinutes = (preferences[PreferencesKeys.ALARM_SNOOZE_MINUTES] ?: 10).coerceIn(1, 60),
                alarmRingDurationSeconds = (preferences[PreferencesKeys.ALARM_RING_DURATION_SECONDS] ?: 60).coerceIn(10, 300),
                alarmChannelVersion = preferences[PreferencesKeys.ALARM_CHANNEL_VERSION] ?: 4
            )
        }
        .distinctUntilChanged()

    suspend fun setChichiPlusEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_CHICHI_PLUS_ENABLED] = enabled
        }
    }

    suspend fun setGithubRepoSlug(slug: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.GITHUB_REPO_SLUG] = slug.trim()
        }
    }

    suspend fun updateLastUpdateCheck(millis: Long, latestVersion: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_UPDATE_CHECK_MILLIS] = millis
            if (latestVersion.isNotBlank()) {
                preferences[PreferencesKeys.LATEST_KNOWN_VERSION] = latestVersion
            }
        }
    }

    suspend fun savePendingUpdate(
        versionTag: String,
        versionName: String,
        versionCode: Int,
        title: String,
        notes: String,
        publishedDate: String,
        releasePageUrl: String,
        apkUrl: String,
        apkFileName: String,
        apkSizeBytes: Long
    ) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PENDING_UPDATE_TAG] = versionTag
            preferences[PreferencesKeys.PENDING_UPDATE_VERSION] = versionName
            preferences[PreferencesKeys.PENDING_UPDATE_VERSION_CODE] = versionCode
            preferences[PreferencesKeys.PENDING_UPDATE_TITLE] = title
            preferences[PreferencesKeys.PENDING_UPDATE_NOTES] = notes
            preferences[PreferencesKeys.PENDING_UPDATE_PUBLISHED_DATE] = publishedDate
            preferences[PreferencesKeys.PENDING_UPDATE_RELEASE_URL] = releasePageUrl
            preferences[PreferencesKeys.PENDING_UPDATE_APK_URL] = apkUrl
            preferences[PreferencesKeys.PENDING_UPDATE_APK_FILE_NAME] = apkFileName
            preferences[PreferencesKeys.PENDING_UPDATE_APK_SIZE] = apkSizeBytes
        }
    }

    suspend fun clearPendingUpdate() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.PENDING_UPDATE_TAG)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_VERSION)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_VERSION_CODE)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_TITLE)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_NOTES)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_PUBLISHED_DATE)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_RELEASE_URL)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_APK_URL)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_APK_FILE_NAME)
            preferences.remove(PreferencesKeys.PENDING_UPDATE_APK_SIZE)
        }
    }

    suspend fun dismissUpdateForCooldown(versionName: String, nowMillis: Long = System.currentTimeMillis()) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISMISSED_UPDATE_VERSION] = versionName
            preferences[PreferencesKeys.DISMISSED_UPDATE_AT_MILLIS] = nowMillis
        }
    }

    suspend fun markUpdateNotified(versionName: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_NOTIFIED_UPDATE_VERSION] = versionName
        }
    }

    suspend fun setActiveUpdateDownload(downloadId: Long, fileName: String, versionTag: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_ID] = downloadId
            preferences[PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_FILE] = fileName
            preferences[PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_VERSION] = versionTag
        }
    }

    suspend fun clearActiveUpdateDownload() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_ID)
            preferences.remove(PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_FILE)
            preferences.remove(PreferencesKeys.ACTIVE_UPDATE_DOWNLOAD_VERSION)
        }
    }

    suspend fun setBalanceHidden(hidden: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_BALANCE_HIDDEN] = hidden
        }
    }

    suspend fun setCurrency(currency: AppCurrency) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CURRENCY] = currency.name
        }
        WidgetUpdater.refreshChecklistWidgets(context)
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_MODE] = themeMode.name
        }
    }

    suspend fun setFontFamily(fontFamily: AppFontFamilyOption) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FONT_FAMILY] = fontFamily.name
        }
    }

    suspend fun setFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.80f, 1.35f)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FONT_SCALE] = clamped
        }
    }

    suspend fun setColorTheme(colorTheme: AppThemeMode) {
        setThemeMode(colorTheme)
    }

    suspend fun setPin(pin: String, recoveryCode: String) {
        val hash = SecurityHelper.hashPin(pin)
        val storedRecovery = normalizeAndHashRecoveryCode(recoveryCode)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_APP_LOCK_ENABLED] = true
            preferences[PreferencesKeys.PIN_HASH] = hash
            if (storedRecovery.isNotEmpty()) {
                preferences[PreferencesKeys.RECOVERY_CODE] = storedRecovery
            }
            preferences[PreferencesKeys.PIN_FAILED_ATTEMPTS] = 0
            preferences[PreferencesKeys.PIN_LOCKOUT_UNTIL_MILLIS] = 0L
        }
        WidgetUpdater.refreshChecklistWidgets(context)
    }

    suspend fun disablePin() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_APP_LOCK_ENABLED] = false
            preferences[PreferencesKeys.PIN_HASH] = ""
            preferences[PreferencesKeys.IS_BIOMETRIC_ENABLED] = false
            preferences[PreferencesKeys.PIN_FAILED_ATTEMPTS] = 0
            preferences[PreferencesKeys.PIN_LOCKOUT_UNTIL_MILLIS] = 0L
        }
        WidgetUpdater.refreshChecklistWidgets(context)
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun setAppLock(enabled: Boolean, pinHash: String, recoveryCode: String, biometric: Boolean) {
        val storedRecovery = normalizeAndHashRecoveryCode(recoveryCode)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_APP_LOCK_ENABLED] = enabled
            preferences[PreferencesKeys.PIN_HASH] = pinHash
            if (storedRecovery.isNotEmpty()) {
                preferences[PreferencesKeys.RECOVERY_CODE] = storedRecovery
            }
            preferences[PreferencesKeys.IS_BIOMETRIC_ENABLED] = biometric
            preferences[PreferencesKeys.PIN_FAILED_ATTEMPTS] = 0
            preferences[PreferencesKeys.PIN_LOCKOUT_UNTIL_MILLIS] = 0L
        }
        WidgetUpdater.refreshChecklistWidgets(context)
    }

    suspend fun updateBiometric(enabled: Boolean) {
        setBiometricEnabled(enabled)
    }

    suspend fun updatePin(newPinHash: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PIN_HASH] = newPinHash
        }
    }

    suspend fun updateRecoveryCode(newCode: String) {
        val storedRecovery = normalizeAndHashRecoveryCode(newCode)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RECOVERY_CODE] = storedRecovery
        }
    }

    suspend fun recordFailedPinAttempt(): Long {
        var computedLockoutUntil = 0L
        dataStore.edit { preferences ->
            val attempts = (preferences[PreferencesKeys.PIN_FAILED_ATTEMPTS] ?: 0) + 1
            preferences[PreferencesKeys.PIN_FAILED_ATTEMPTS] = attempts
            if (attempts >= PIN_LOCKOUT_THRESHOLD) {
                val shift = (attempts - PIN_LOCKOUT_THRESHOLD).coerceIn(0, 5)
                val durationMs = (PIN_LOCKOUT_BASE_MS shl shift).coerceAtMost(PIN_LOCKOUT_MAX_MS)
                computedLockoutUntil = System.currentTimeMillis() + durationMs
                preferences[PreferencesKeys.PIN_LOCKOUT_UNTIL_MILLIS] = computedLockoutUntil
            }
        }
        return computedLockoutUntil
    }

    suspend fun resetFailedPinAttempts() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PIN_FAILED_ATTEMPTS] = 0
            preferences[PreferencesKeys.PIN_LOCKOUT_UNTIL_MILLIS] = 0L
        }
    }

    private fun normalizeAndHashRecoveryCode(recoveryCode: String): String {
        val trimmed = recoveryCode.trim()
        if (trimmed.isEmpty()) return ""
        return if (SecurityHelper.isRecoveryCodeHashed(trimmed)) {
            trimmed
        } else {
            SecurityHelper.hashRecoveryCode(trimmed)
        }
    }

    suspend fun setAutoLockTimeout(minutes: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_LOCK_TIMEOUT_MINUTES] = minutes
        }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_WEEKLY_BACKUP_ENABLED] = enabled
        }
    }

    suspend fun updateLastBackupTime(millis: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_BACKUP_MILLIS] = millis
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setDesignMode(mode: AppDesignMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DESIGN_MODE] = mode.name
        }
    }

    suspend fun setAlarmRingtone(uri: String, title: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALARM_RINGTONE_URI] = uri
            preferences[PreferencesKeys.ALARM_RINGTONE_TITLE] =
                title.ifBlank { context.getString(ir.mmd.dodota.R.string.settings_default_ringtone) }
            val currentVer = preferences[PreferencesKeys.ALARM_CHANNEL_VERSION] ?: 4
            preferences[PreferencesKeys.ALARM_CHANNEL_VERSION] = currentVer + 1
        }
    }

    suspend fun setAlarmVibrateEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALARM_VIBRATE_ENABLED] = enabled
            val currentVer = preferences[PreferencesKeys.ALARM_CHANNEL_VERSION] ?: 4
            preferences[PreferencesKeys.ALARM_CHANNEL_VERSION] = currentVer + 1
        }
    }

    suspend fun setAlarmSnoozeMinutes(minutes: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALARM_SNOOZE_MINUTES] = minutes.coerceIn(1, 60)
        }
    }

    suspend fun setAlarmRingDurationSeconds(seconds: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALARM_RING_DURATION_SECONDS] = seconds.coerceIn(10, 300)
        }
    }

    suspend fun bumpAlarmChannelVersion() {
        dataStore.edit { preferences ->
            val currentVer = preferences[PreferencesKeys.ALARM_CHANNEL_VERSION] ?: 4
            preferences[PreferencesKeys.ALARM_CHANNEL_VERSION] = currentVer + 1
        }
    }

    suspend fun updateGlassPrefs(transform: (GlassPrefs) -> GlassPrefs) {
        dataStore.edit { preferences ->
            val current = GlassPrefs(
                material = try {
                    GlassMaterial.valueOf(preferences[PreferencesKeys.GLASS_MATERIAL] ?: GlassMaterial.Clear.name)
                } catch (e: Exception) {
                    Log.w(TAG, "Unknown glass material in updateGlassPrefs", e)
                    GlassMaterial.Clear
                },
                appearance = try {
                    GlassAppearanceMode.valueOf(preferences[PreferencesKeys.GLASS_APPEARANCE] ?: GlassAppearanceMode.Automatic.name)
                } catch (e: Exception) {
                    Log.w(TAG, "Unknown glass appearance in updateGlassPrefs", e)
                    GlassAppearanceMode.Automatic
                },
                wallpaper = try {
                    GlassWallpaper.valueOf(preferences[PreferencesKeys.GLASS_WALLPAPER] ?: GlassWallpaper.Live.name)
                } catch (e: Exception) {
                    Log.w(TAG, "Unknown glass wallpaper in updateGlassPrefs", e)
                    GlassWallpaper.Live
                },
                tint = try {
                    GlassTint.valueOf(preferences[PreferencesKeys.GLASS_TINT] ?: GlassTint.Blue.name)
                } catch (e: Exception) {
                    Log.w(TAG, "Unknown glass tint in updateGlassPrefs", e)
                    GlassTint.Blue
                },
                glassLists = preferences[PreferencesKeys.GLASS_LISTS] ?: true,
                shrinkTabBar = preferences[PreferencesKeys.GLASS_SHRINK_TAB_BAR] ?: true,
                motionHighlights = preferences[PreferencesKeys.GLASS_MOTION_HIGHLIGHTS] ?: false,
                reduceTransparency = preferences[PreferencesKeys.GLASS_REDUCE_TRANSPARENCY] ?: false,
                homeGauges = preferences[PreferencesKeys.GLASS_HOME_GAUGES] ?: true,
                homeSparklines = preferences[PreferencesKeys.GLASS_HOME_SPARKLINES] ?: true,
                homeAccountsStrip = preferences[PreferencesKeys.GLASS_HOME_ACCOUNTS_STRIP] ?: true,
                homeToolsGrid = preferences[PreferencesKeys.GLASS_HOME_TOOLS_GRID] ?: true
            )
            val next = transform(current)
            preferences[PreferencesKeys.GLASS_MATERIAL] = next.material.name
            preferences[PreferencesKeys.GLASS_APPEARANCE] = next.appearance.name
            preferences[PreferencesKeys.GLASS_WALLPAPER] = next.wallpaper.name
            preferences[PreferencesKeys.GLASS_TINT] = next.tint.name
            preferences[PreferencesKeys.GLASS_LISTS] = next.glassLists
            preferences[PreferencesKeys.GLASS_SHRINK_TAB_BAR] = next.shrinkTabBar
            preferences[PreferencesKeys.GLASS_MOTION_HIGHLIGHTS] = next.motionHighlights
            preferences[PreferencesKeys.GLASS_REDUCE_TRANSPARENCY] = next.reduceTransparency
            preferences[PreferencesKeys.GLASS_HOME_GAUGES] = next.homeGauges
            preferences[PreferencesKeys.GLASS_HOME_SPARKLINES] = next.homeSparklines
            preferences[PreferencesKeys.GLASS_HOME_ACCOUNTS_STRIP] = next.homeAccountsStrip
            preferences[PreferencesKeys.GLASS_HOME_TOOLS_GRID] = next.homeToolsGrid
        }
    }

    suspend fun clearAllPreferences() {
        dataStore.edit { preferences ->
            preferences.clear()
        }
    }
}
