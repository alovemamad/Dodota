package ir.mmd.dodota

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.mmd.dodota.data.local.DodotaDatabase
import ir.mmd.dodota.data.local.MigrationFailureInfo
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.preferences.UserPreferencesRepository
import ir.mmd.dodota.data.repository.BackupRepository
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.DodotaApp
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.theme.DodotaTheme
import ir.mmd.dodota.ui.widget.WidgetNavigation
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.AlarmSoundManager
import ir.mmd.dodota.util.AndroidAlarmScheduler
import ir.mmd.dodota.util.NotificationHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.util.ReminderAlarmReceiver
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {

    private lateinit var database: DodotaDatabase
    private lateinit var repository: DodotaRepository
    private lateinit var preferencesRepo: UserPreferencesRepository
    private lateinit var backupRepository: BackupRepository
    private val updatePromptRequestState = MutableStateFlow(false)
    private val widgetRouteState = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        super.onCreate(savedInstanceState)

        database = DodotaDatabase.getDatabase(applicationContext)
        repository = DodotaRepository(database, AndroidAlarmScheduler(applicationContext), applicationContext)
        preferencesRepo = UserPreferencesRepository(applicationContext)
        backupRepository = BackupRepository(applicationContext, database)

        handleAlarmIntent(intent)
        handleWidgetIntent(intent)

        window.decorView.layoutDirection = android.view.View.LAYOUT_DIRECTION_RTL
        val faLocale = java.util.Locale("fa", "IR")
        java.util.Locale.setDefault(faLocale)

        setContent {
            val userPreferences by preferencesRepo.userPreferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val migrationError by DodotaDatabase.migrationErrorState.collectAsStateWithLifecycle()
            val updatePromptRequested by updatePromptRequestState.collectAsStateWithLifecycle()
            val pendingWidgetRoute by widgetRouteState.collectAsStateWithLifecycle()
            PersianNumberFormatter.globalUseEnglishDigits = userPreferences.currency.isEnglishDigits

            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                DodotaTheme(userPreferences = userPreferences) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = glassPageContainerColor()
                    ) {
                        val activeMigrationError = migrationError
                        if (activeMigrationError != null) {
                            DatabaseMigrationRecoveryScreen(
                                info = activeMigrationError,
                                onExitApp = { finishAffinity() }
                            )
                        } else {
                            DodotaApp(
                                repository = repository,
                                preferencesRepo = preferencesRepo,
                                backupRepository = backupRepository,
                                userPreferences = userPreferences,
                                openUpdateFromNotification = updatePromptRequested,
                                onConsumeUpdateNotificationPrompt = { updatePromptRequestState.value = false },
                                pendingWidgetRoute = pendingWidgetRoute,
                                onConsumeWidgetRoute = { widgetRouteState.value = null }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlarmIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        if (intent == null || !intent.hasExtra(WidgetNavigation.EXTRA_WIDGET_ROUTE)) return
        val rawRoute = intent.getStringExtra(WidgetNavigation.EXTRA_WIDGET_ROUTE)
        intent.removeExtra(WidgetNavigation.EXTRA_WIDGET_ROUTE)
        if (!rawRoute.isNullOrBlank()) {
            widgetRouteState.value = WidgetNavigation.resolveValidRoute(rawRoute)
        }
    }

    private fun handleAlarmIntent(intent: Intent?) {
        if (intent == null) return
        val notifId = intent.getIntExtra(ReminderAlarmReceiver.EXTRA_NOTIFICATION_ID, 0)
        if (notifId != 0) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(notifId)
        }
        val reminderId = intent.getLongExtra(AlarmHelper.EXTRA_REMINDER_ID, 0L)
        if (reminderId > 0L && intent.action == ReminderAlarmReceiver.ACTION_OPEN_ALARM) {
            val title = intent.getStringExtra(AlarmHelper.EXTRA_REMINDER_TITLE)
                ?: getString(R.string.alarm_default_title)
            val desc = intent.getStringExtra(AlarmHelper.EXTRA_REMINDER_DESC) ?: ""
            // Show active alarm dialog without restarting audio if the ringtone was already stopped
            AlarmSoundManager.showAlarmDialogOnly(reminderId, notifId, title, desc)
        } else if (intent.action == NotificationHelper.ACTION_OPEN_UPDATE) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NotificationHelper.UPDATE_AVAILABLE_NOTIF_ID)
            updatePromptRequestState.value = true
        }
    }
}

@Composable
private fun DatabaseMigrationRecoveryScreen(
    info: MigrationFailureInfo,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = stringResource(R.string.migration_err_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                    text = stringResource(
                        R.string.migration_err_desc,
                        PersianNumberFormatter.formatDigits(info.fromVersion),
                        PersianNumberFormatter.formatDigits(info.toVersion)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = info.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                if (!info.backupPath.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.migration_backup_path_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = info.backupPath,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(info.backupPath))
                            Toast.makeText(
                                context,
                                context.getString(R.string.migration_backup_path_copied),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("migration_copy_backup_path_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.migration_copy_backup_path))
                    }
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = onExitApp,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("migration_exit_app_button")
                ) {
                    Icon(Icons.Default.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.common_exit_app), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
