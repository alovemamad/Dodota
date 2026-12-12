package ir.mmd.dodota.ui.screens.reminders

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ir.mmd.dodota.data.model.ReminderEntity
import ir.mmd.dodota.data.model.ReminderTargetType
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.*
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.theme.IncomeGreen
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import ir.mmd.dodota.R
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.AlarmScheduleResult
import ir.mmd.dodota.util.AlarmSoundManager
import ir.mmd.dodota.util.DodotaPrintBuilders
import ir.mmd.dodota.util.DodotaPrintHelper
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun RemindersScreen(
    repository: DodotaRepository,
    userPreferences: UserPreferences,
    onBack: () -> Unit
) {
    val remindersFlow = remember { repository.allReminders }
    val reminders by remindersFlow.collectAsState(initial = emptyList())
    val activeAlarm by AlarmSoundManager.activeAlarmState.collectAsState()
    var selectedTypeFilter by remember { mutableStateOf<ReminderTargetType?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var reminderToEdit by remember { mutableStateOf<ReminderEntity?>(null) }
    var reminderToDelete by remember { mutableStateOf<ReminderEntity?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }
    var showExactAlarmDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val filteredReminders = remember(reminders, selectedTypeFilter) {
        if (selectedTypeFilter == null) reminders
        else reminders.filter { it.targetType == selectedTypeFilter }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, context.getString(R.string.reminders_notif_perm_toast), Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                try {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } catch (e: Exception) {
                    Log.w("RemindersScreen", "Failed launching POST_NOTIFICATIONS permission prompt", e)
                }
            }
        }
    }

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.reminders_screen_title),
                onBackClick = onBack,
                actions = {
                    DodotaPrintIconButton(
                        onClick = { showPrintDialog = true },
                        testTag = "reminders_print_button"
                    )
                }
            )
        },
        floatingActionButton = {
            DodotaFloatingAddButton(
                onClick = { showAddDialog = true },
                contentDescription = stringResource(R.string.reminders_add_cd)
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active Ringing Alarm Quick-Dismiss Banner
            if (activeAlarm != null) {
                item {
                    if (Glass.active) {
                        GlassCard(
                            shape = RoundedCornerShape(16.dp),
                            borderColor = MaterialTheme.colorScheme.error,
                            isHighlighted = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("active_alarm_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.reminders_ringing_title),
                                        fontWeight = FontWeight.Bold,
                                        color = Glass.colors.label
                                    )
                                    Text(
                                        activeAlarm!!.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Glass.colors.label2,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        AlarmSoundManager.stopAlarm(
                                            context = context,
                                            notifId = activeAlarm?.notifId,
                                            clearSnoozeForReminderId = activeAlarm?.reminderId
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier.testTag("banner_stop_alarm_button")
                                ) {
                                    Icon(Icons.Default.AlarmOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.reminders_stop_alarm))
                                }
                            }
                        }
                    } else {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("active_alarm_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.reminders_ringing_title),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        activeAlarm!!.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { AlarmSoundManager.stopAlarm(context, activeAlarm?.notifId) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier.testTag("banner_stop_alarm_button")
                                ) {
                                    Icon(Icons.Default.AlarmOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.reminders_stop_alarm))
                                }
                            }
                        }
                    }
                }
            }

            // Collapsible Category Filter for Reminders
            item {
                DodotaExpandableSelector(
                    label = stringResource(R.string.reminders_filter_label),
                    selectedTitle = selectedTypeFilter?.let { stringResource(it.titleRes) } ?: stringResource(R.string.reminders_filter_all_long),
                    selectedSubtitle = stringResource(
                        R.string.reminders_count,
                        PersianNumberFormatter.formatDigits(filteredReminders.size, userPreferences.currency)
                    ),
                    leadingIcon = {
                        Icon(
                            Icons.Default.FilterList,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                ) { closeSelector ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedTypeFilter == null) MaterialTheme.colorScheme.primaryContainer
                        else if (Glass.active) Glass.colors.fill2
                        else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedTypeFilter = null
                                closeSelector()
                            }
                    ) {
                        Text(stringResource(R.string.reminders_filter_all), modifier = Modifier.padding(10.dp), fontWeight = FontWeight.Bold)
                    }
                    ReminderTargetType.values().filter { it != ReminderTargetType.RECURRING }.forEach { type ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selectedTypeFilter == type) MaterialTheme.colorScheme.primaryContainer
                            else if (Glass.active) Glass.colors.fill2
                            else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedTypeFilter = type
                                    closeSelector()
                                }
                        ) {
                            Text(stringResource(type.titleRes), modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }

            if (filteredReminders.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.reminders_empty_title),
                        description = "",
                        icon = Icons.Outlined.Notifications
                    )
                }
            } else {
                items(filteredReminders, key = { it.id }) { reminder ->
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        elevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = stringResource(reminder.targetType.titleRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = IncomeGreen.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = if (reminder.reminderOffsetDays == 0) stringResource(R.string.reminders_same_day)
                                            else stringResource(
                                                R.string.reminders_days_before,
                                                PersianNumberFormatter.formatDigits(reminder.reminderOffsetDays, userPreferences.currency)
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = IncomeGreen,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = reminder.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (reminder.description.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = reminder.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = dodotaMutedTextColor()
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                val cal = Calendar.getInstance().apply { timeInMillis = reminder.dueDateTimeMillis }
                                val timeStr = PersianNumberFormatter.formatDigits(
                                    String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)),
                                    userPreferences.currency
                                )
                                Text(
                                    text = stringResource(
                                        R.string.reminders_alarm_time,
                                        PersianDateHelper.formatToPersianDate(reminder.dueDateTimeMillis),
                                        timeStr
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!reminder.isCompleted) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                repository.updateReminder(reminder.copy(isCompleted = true))
                                                AlarmHelper.cancelAlarm(context, reminder.id)
                                                Toast.makeText(context, context.getString(R.string.reminders_completed_toast), Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = stringResource(R.string.common_complete), tint = IncomeGreen, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }

                                IconButton(
                                    onClick = { reminderToEdit = reminder },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.common_edit), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }

                                IconButton(
                                    onClick = { reminderToDelete = reminder },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.common_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddReminderDialog(
            onDismiss = { showAddDialog = false },
            onSave = { title, desc, targetType, triggerDateMillis, offsetDays ->
                coroutineScope.launch {
                    val id = repository.insertReminder(
                        ReminderEntity(
                            title = title,
                            description = desc,
                            targetType = targetType,
                            dueDateTimeMillis = triggerDateMillis,
                            reminderOffsetDays = offsetDays,
                            isEnabled = true
                        )
                    )
                    val scheduleResult = AlarmHelper.scheduleExactAlarm(
                        context = context,
                        reminderId = id,
                        title = title,
                        description = desc.ifEmpty { context.getString(R.string.reminders_due_fallback_desc, context.getString(targetType.titleRes)) },
                        triggerAtMillis = triggerDateMillis
                    )
                    when (scheduleResult) {
                        is AlarmScheduleResult.Success -> {
                            Toast.makeText(context, context.getString(R.string.reminders_saved_toast), Toast.LENGTH_SHORT).show()
                        }
                        is AlarmScheduleResult.ExactAlarmPermissionMissing -> {
                            showExactAlarmDialog = true
                            Toast.makeText(context, context.getString(R.string.reminders_saved_exact_missing_toast), Toast.LENGTH_LONG).show()
                        }
                        is AlarmScheduleResult.Error -> {
                            Log.e("RemindersScreen", "Alarm schedule failed: ${scheduleResult.reason}", scheduleResult.throwable)
                            Toast.makeText(context, context.getString(R.string.reminders_saved_alarm_err_toast), Toast.LENGTH_SHORT).show()
                        }
                    }
                    showAddDialog = false
                }
            }
        )
    }

    reminderToEdit?.let { rem ->
        EditReminderDialog(
            reminder = rem,
            onDismiss = { reminderToEdit = null },
            onSave = { title, desc, targetType, triggerDateMillis, offsetDays ->
                coroutineScope.launch {
                    val updated = rem.copy(
                        title = title,
                        description = desc,
                        targetType = targetType,
                        dueDateTimeMillis = triggerDateMillis,
                        reminderOffsetDays = offsetDays,
                        snoozedUntilMillis = null
                    )
                    repository.updateReminder(updated)
                    AlarmHelper.cancelAlarm(context, rem.id)
                    val scheduleResult = AlarmHelper.scheduleExactAlarm(
                        context = context,
                        reminderId = rem.id,
                        title = title,
                        description = desc.ifEmpty { context.getString(R.string.reminders_due_fallback_desc, context.getString(targetType.titleRes)) },
                        triggerAtMillis = triggerDateMillis
                    )
                    when (scheduleResult) {
                        is AlarmScheduleResult.Success -> {
                            Toast.makeText(context, context.getString(R.string.reminders_updated_toast), Toast.LENGTH_SHORT).show()
                        }
                        is AlarmScheduleResult.ExactAlarmPermissionMissing -> {
                            showExactAlarmDialog = true
                        }
                        is AlarmScheduleResult.Error -> {
                            Log.e("RemindersScreen", "Alarm reschedule failed: ${scheduleResult.reason}", scheduleResult.throwable)
                            Toast.makeText(context, context.getString(R.string.reminders_reschedule_err_toast), Toast.LENGTH_SHORT).show()
                        }
                    }
                    reminderToEdit = null
                }
            }
        )
    }

    if (showExactAlarmDialog) {
        ExactAlarmPermissionDialog(
            onOpenSettings = { AlarmHelper.openExactAlarmSettings(context) },
            onDismiss = { showExactAlarmDialog = false }
        )
    }

    reminderToDelete?.let { rem ->
        DodotaAlertDialog(
            onDismissRequest = { reminderToDelete = null },
            title = { Text(stringResource(R.string.reminders_delete_title)) },
            text = { Text(stringResource(R.string.reminders_delete_confirm, rem.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            AlarmHelper.cancelAlarm(context, rem.id)
                            repository.deleteReminder(rem)
                            Toast.makeText(context, context.getString(R.string.reminders_deleted_toast), Toast.LENGTH_SHORT).show()
                            reminderToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { reminderToDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showPrintDialog) {
        DodotaPrintDialog(
            sectionTitle = selectedTypeFilter?.let { stringResource(R.string.reminders_print_title_filtered, stringResource(it.titleRes)) }
                ?: stringResource(R.string.reminders_print_title_all),
            userPreferences = userPreferences,
            supportsDateRange = true,
            initialPreset = PrintDatePreset.ALL,
            subSections = listOf(
                PrintableSubSection("active_reminders", stringResource(R.string.reminders_print_active)),
                PrintableSubSection("completed_reminders", stringResource(R.string.reminders_print_completed))
            ),
            countProvider = { key, startMillis, endMillis ->
                val inDate = filteredReminders.filter { r ->
                    (startMillis == null || r.dueDateTimeMillis >= startMillis) &&
                        (endMillis == null || r.dueDateTimeMillis <= endMillis)
                }
                when (key) {
                    "active_reminders" -> inDate.count { !it.isCompleted }
                    "completed_reminders" -> inDate.count { it.isCompleted }
                    else -> null
                }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                showPrintDialog = false
                val doc = DodotaPrintBuilders.buildRemindersDocument(
                    context = context,
                    payload = payload,
                    reminders = filteredReminders,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}

@Composable
fun AddReminderDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, desc: String, targetType: ReminderTargetType, triggerDateMillis: Long, offsetDays: Int) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(ReminderTargetType.CUSTOM) }
    var dueDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val defaultCal = remember { Calendar.getInstance().apply { add(Calendar.MINUTE, 2) } }
    var offsetDays by remember { mutableIntStateOf(0) }
    var selectedHour by remember { mutableIntStateOf(defaultCal.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember { mutableIntStateOf(defaultCal.get(Calendar.MINUTE)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showPastTimeConfirm by remember { mutableStateOf(false) }

    if (showPastTimeConfirm) {
        PastReminderTimeDialog(
            onConfirmImmediate = {
                showPastTimeConfirm = false
                onSave(title.trim(), desc, selectedType, System.currentTimeMillis() + 3_000L, offsetDays)
            },
            onChooseAnotherTime = { showPastTimeConfirm = false },
            onDismiss = { showPastTimeConfirm = false }
        )
    }

    GraphicalFormDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.reminders_add_dialog_title),
        icon = Icons.Default.AlarmAdd,
        confirmText = stringResource(R.string.reminders_add_confirm),
        onConfirm = {
            if (title.isNotBlank()) {
                val evaluation = AlarmHelper.evaluateTriggerTime(
                    dueDateMillis = dueDateMillis,
                    offsetDays = offsetDays,
                    hour = selectedHour,
                    minute = selectedMinute
                )
                if (evaluation.isInPast) {
                    showPastTimeConfirm = true
                } else {
                    onSave(title.trim(), desc, selectedType, evaluation.triggerMillis, offsetDays)
                }
            } else {
                Toast.makeText(context, context.getString(R.string.reminders_err_empty_title), Toast.LENGTH_SHORT).show()
            }
        }
    ) {
        DodotaExpandableSelector(
            label = stringResource(R.string.reminders_type_label),
            selectedTitle = stringResource(selectedType.titleRes)
        ) { closeSelector ->
            ReminderTargetType.values().filter { it != ReminderTargetType.RECURRING }.forEach { type ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selectedType == type) MaterialTheme.colorScheme.primaryContainer
                    else if (Glass.active) Glass.colors.fill2
                    else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedType = type
                            closeSelector()
                        }
                ) {
                    Text(stringResource(type.titleRes), modifier = Modifier.padding(10.dp), fontWeight = FontWeight.Bold)
                }
            }
        }

        DodotaTextField(
            value = title,
            onValueChange = { title = it },
            label = stringResource(R.string.reminders_title_label),
            leadingIcon = Icons.Outlined.Notifications,
            modifier = Modifier.fillMaxWidth()
        )

        DodotaTextField(
            value = desc,
            onValueChange = { desc = it },
            label = stringResource(R.string.common_notes),
            leadingIcon = Icons.Default.Notes,
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedButton(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.reminders_due_date_btn, PersianDateHelper.formatToPersianDate(dueDateMillis)))
        }

        ReminderConfigSection(
            isEnabled = true,
            onEnabledChange = {},
            offsetDays = offsetDays,
            onOffsetDaysChange = { offsetDays = it },
            selectedHour = selectedHour,
            onHourChange = { selectedHour = it },
            selectedMinute = selectedMinute,
            onMinuteChange = { selectedMinute = it },
            title = stringResource(R.string.reminders_alarm_config_title),
            dueDateMillis = dueDateMillis,
            onDueDateChange = { dueDateMillis = it }
        )
    }

    if (showDatePicker) {
        PersianDatePickerDialog(
            initialDateMillis = dueDateMillis,
            onDateSelected = {
                dueDateMillis = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}

@Composable
fun EditReminderDialog(
    reminder: ReminderEntity,
    onDismiss: () -> Unit,
    onSave: (title: String, desc: String, targetType: ReminderTargetType, triggerDateMillis: Long, offsetDays: Int) -> Unit
) {
    val context = LocalContext.current
    val initialCal = Calendar.getInstance().apply { timeInMillis = reminder.dueDateTimeMillis }
    var title by remember { mutableStateOf(reminder.title) }
    var desc by remember { mutableStateOf(reminder.description) }
    var selectedType by remember { mutableStateOf(reminder.targetType) }
    var dueDateMillis by remember {
        mutableLongStateOf(
            Calendar.getInstance().apply {
                timeInMillis = reminder.dueDateTimeMillis
                add(Calendar.DAY_OF_YEAR, reminder.reminderOffsetDays)
            }.timeInMillis
        )
    }
    var offsetDays by remember { mutableIntStateOf(reminder.reminderOffsetDays) }
    var selectedHour by remember { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showPastTimeConfirm by remember { mutableStateOf(false) }

    if (showPastTimeConfirm) {
        PastReminderTimeDialog(
            onConfirmImmediate = {
                showPastTimeConfirm = false
                onSave(title.trim(), desc, selectedType, System.currentTimeMillis() + 3_000L, offsetDays)
            },
            onChooseAnotherTime = { showPastTimeConfirm = false },
            onDismiss = { showPastTimeConfirm = false }
        )
    }

    GraphicalFormDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.reminders_edit_dialog_title),
        icon = Icons.Default.EditNotifications,
        confirmText = stringResource(R.string.common_save_changes),
        onConfirm = {
            if (title.isNotBlank()) {
                val evaluation = AlarmHelper.evaluateTriggerTime(
                    dueDateMillis = dueDateMillis,
                    offsetDays = offsetDays,
                    hour = selectedHour,
                    minute = selectedMinute
                )
                if (evaluation.isInPast) {
                    showPastTimeConfirm = true
                } else {
                    onSave(title.trim(), desc, selectedType, evaluation.triggerMillis, offsetDays)
                }
            } else {
                Toast.makeText(context, context.getString(R.string.reminders_err_empty_title), Toast.LENGTH_SHORT).show()
            }
        }
    ) {
        DodotaExpandableSelector(
            label = stringResource(R.string.reminders_type_label),
            selectedTitle = stringResource(selectedType.titleRes)
        ) { closeSelector ->
            ReminderTargetType.values().filter { it != ReminderTargetType.RECURRING }.forEach { type ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selectedType == type) MaterialTheme.colorScheme.primaryContainer
                    else if (Glass.active) Glass.colors.fill2
                    else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedType = type
                            closeSelector()
                        }
                ) {
                    Text(stringResource(type.titleRes), modifier = Modifier.padding(10.dp), fontWeight = FontWeight.Bold)
                }
            }
        }

        DodotaTextField(
            value = title,
            onValueChange = { title = it },
            label = stringResource(R.string.reminders_title_label),
            leadingIcon = Icons.Outlined.Notifications,
            modifier = Modifier.fillMaxWidth()
        )

        DodotaTextField(
            value = desc,
            onValueChange = { desc = it },
            label = stringResource(R.string.common_notes),
            leadingIcon = Icons.Default.Notes,
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedButton(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.reminders_due_date_btn, PersianDateHelper.formatToPersianDate(dueDateMillis)))
        }

        ReminderConfigSection(
            isEnabled = true,
            onEnabledChange = {},
            offsetDays = offsetDays,
            onOffsetDaysChange = { offsetDays = it },
            selectedHour = selectedHour,
            onHourChange = { selectedHour = it },
            selectedMinute = selectedMinute,
            onMinuteChange = { selectedMinute = it },
            title = stringResource(R.string.reminders_alarm_config_title),
            dueDateMillis = dueDateMillis,
            onDueDateChange = { dueDateMillis = it }
        )
    }

    if (showDatePicker) {
        PersianDatePickerDialog(
            initialDateMillis = dueDateMillis,
            onDateSelected = {
                dueDateMillis = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}
