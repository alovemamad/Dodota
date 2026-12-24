package ir.mmd.dodota.ui.screens.debts

import android.util.Log
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.*
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.*
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassChip
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.AlarmScheduleResult
import ir.mmd.dodota.util.DodotaPrintBuilders
import ir.mmd.dodota.util.DodotaPrintHelper
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun ChecksScreen(
    debts: List<DebtEntity>,
    userPreferences: UserPreferences,
    repository: DodotaRepository,
    accounts: List<AccountEntity>,
    activeReminders: List<ReminderEntity> = emptyList(),
    onBack: () -> Unit,
    onNavigateToDetail: (Long) -> Unit
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val accentLight = MaterialTheme.colorScheme.secondary

    val checkItems = remember(debts) {
        debts.filter { it.isCheck }
            .sortedWith(
                compareBy<DebtEntity> { it.status == DebtStatus.SETTLED }
                    .thenBy { it.dueDateMillis ?: Long.MAX_VALUE }
            )
    }

    val reminderMap = remember(activeReminders) {
        activeReminders.filter { it.targetType == ReminderTargetType.DEBT && it.targetId != null }
            .associateBy { it.targetId!! }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var checkToEdit by remember { mutableStateOf<DebtEntity?>(null) }
    var checkToDelete by remember { mutableStateOf<DebtEntity?>(null) }
    var checkForQuickPay by remember { mutableStateOf<DebtEntity?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val totalAmountAll = checkItems.sumOf { it.totalAmount }
    val totalPaidAll = checkItems.sumOf { it.paidAmount.coerceAtMost(it.totalAmount) }
    val totalRemainingAll = (totalAmountAll - totalPaidAll).coerceAtLeast(0L)
    val progress = if (totalAmountAll > 0L) (totalPaidAll.toFloat() / totalAmountAll.toFloat()).coerceIn(0f, 1f) else 0f
    val percentPaid = (progress * 100).toInt()

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.tool_checks_short),
                onBackClick = onBack,
                actions = {
                    DodotaPrintIconButton(
                        onClick = { showPrintDialog = true },
                        testTag = "checks_print_button"
                    )
                }
            )
        },
        floatingActionButton = {
            DodotaFloatingAddButton(
                onClick = { showAddDialog = true },
                contentDescription = stringResource(R.string.checks_add_cd),
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("add_check_fab")
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                val animProgress by animateFloatAsState(
                    targetValue = progress,
                    animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
                    label = "check_gauge"
                )
                val isGlass = Glass.active
                GlassCard(
                    shape = RoundedCornerShape(26.dp),
                    borderColor = accentColor.copy(alpha = 0.55f),
                    isHighlighted = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = if (isGlass) {
                                        listOf(
                                            accentColor.copy(alpha = 0.14f),
                                            Color.Transparent
                                        )
                                    } else {
                                        listOf(
                                            accentColor.copy(alpha = 0.15f),
                                            MaterialTheme.colorScheme.surfaceContainer
                                        )
                                    }
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(80.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val strokePx = 8.dp.toPx()
                                    val inset = strokePx / 2f + 2f
                                    val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                                    drawCircle(
                                        color = accentColor.copy(alpha = 0.1f),
                                        radius = (size.minDimension / 2f) - strokePx
                                    )
                                    drawArc(
                                        color = accentColor.copy(alpha = 0.2f),
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                    )
                                    if (animProgress > 0.01f) {
                                        drawArc(
                                            brush = Brush.linearGradient(colors = listOf(accentColor, IncomeGreen)),
                                            startAngle = -90f,
                                            sweepAngle = animProgress * 360f,
                                            useCenter = false,
                                            topLeft = Offset(inset, inset),
                                            size = arcSize,
                                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                        )
                                    }
                                }
                                Text(
                                    text = "${PersianNumberFormatter.formatDigits(percentPaid, userPreferences.currency)}٪",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accentColor
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = IncomeGreen.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.checks_passed_colon),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IncomeGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = PersianNumberFormatter.formatCurrency(totalPaidAll, userPreferences.currency),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = IncomeGreen
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = accentColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.checks_remaining_colon),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accentColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = PersianNumberFormatter.formatCurrency(totalRemainingAll, userPreferences.currency),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (checkItems.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.checks_empty_title),
                        description = "",
                        icon = Icons.Outlined.FactCheck
                    )
                }
            } else {
                items(checkItems, key = { it.id }) { check ->
                    val paidSoFar = check.paidAmount.coerceIn(0L, check.totalAmount)
                    val remaining = (check.totalAmount - paidSoFar).coerceAtLeast(0L)
                    val itemProgress = if (check.totalAmount > 0L) (paidSoFar.toFloat() / check.totalAmount.toFloat()).coerceIn(0f, 1f) else 0f

                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        borderColor = accentColor.copy(alpha = 0.55f),
                        isHighlighted = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onNavigateToDetail(check.id) }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = accentColor.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                                        ) {
                                            Text(
                                                text = stringResource(if (check.type == DebtType.DEBT_I_OWE) R.string.checks_type_pay else R.string.checks_type_receive),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = accentColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (check.checkNumber.isNotBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "#${PersianNumberFormatter.formatDigits(check.checkNumber, userPreferences.currency)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accentLight,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = check.personOrCompanyName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { checkToEdit = check },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.checks_edit_cd),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { checkToDelete = check },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = stringResource(R.string.checks_delete_cd),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.debt_detail_total_amount, PersianNumberFormatter.formatCurrency(check.totalAmount, userPreferences.currency)),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.debt_rem_desc_remaining, PersianNumberFormatter.formatCurrency(remaining, userPreferences.currency)),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (remaining == 0L) IncomeGreen else accentColor
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            LinearProgressIndicator(
                                progress = { itemProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = if (remaining == 0L) IncomeGreen else accentColor,
                                trackColor = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (check.dueDateMillis != null) {
                                    Text(
                                        text = stringResource(R.string.debt_due_date_value, PersianDateHelper.formatToPersianDate(check.dueDateMillis, userPreferences.currency.isEnglishDigits)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(1.dp))
                                }

                                if (remaining > 0L) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = IncomeGreen.copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.5f)),
                                        modifier = Modifier.clickable { checkForQuickPay = check }
                                    ) {
                                        Text(
                                            text = stringResource(R.string.checks_pass_btn),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = IncomeGreen,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    var pendingPastCheckSave by remember { mutableStateOf<((Long) -> Unit)?>(null) }
    var showExactAlarmDialog by remember { mutableStateOf(false) }

    if (showAddDialog || checkToEdit != null) {
        val editing = checkToEdit
        AddOrEditCheckDialog(
            existingCheck = editing,
            existingReminder = editing?.let { reminderMap[it.id] },
            currency = userPreferences.currency,
            onDismiss = {
                showAddDialog = false
                checkToEdit = null
            },
            onSave = { title, totalAmount, paidAmount, dueDateMillis, notes, type, checkNumber, enableReminder, offsetDays, hour, minute ->
                val safePaid = paidAmount.coerceIn(0L, totalAmount)
                val status = if (safePaid >= totalAmount && totalAmount > 0L) DebtStatus.SETTLED else DebtStatus.ACTIVE
                val effectiveDueDate = dueDateMillis ?: System.currentTimeMillis()
                val needsReminder = enableReminder && status != DebtStatus.SETTLED

                val performSave: (Long?) -> Unit = { resolvedTriggerMillis ->
                    coroutineScope.launch {
                        try {
                            val savedId = if (editing == null) {
                                repository.addDebt(
                                    DebtEntity(
                                        type = type,
                                        personOrCompanyName = title,
                                        totalAmount = totalAmount,
                                        paidAmount = safePaid,
                                        dueDateMillis = effectiveDueDate,
                                        notes = notes,
                                        isCheck = true,
                                        checkNumber = checkNumber,
                                        status = status
                                    )
                                )
                            } else {
                                repository.updateDebt(
                                    editing.copy(
                                        type = type,
                                        personOrCompanyName = title,
                                        totalAmount = totalAmount,
                                        paidAmount = safePaid,
                                        dueDateMillis = effectiveDueDate,
                                        notes = notes,
                                        isCheck = true,
                                        checkNumber = checkNumber,
                                        status = status
                                    )
                                )
                                editing.id
                            }

                            if (needsReminder && resolvedTriggerMillis != null) {
                                val remTitle = context.getString(
                                    if (type == DebtType.DEBT_I_OWE) R.string.checks_rem_pay_title else R.string.checks_rem_receive_title,
                                    title
                                )
                                val remDesc = context.getString(
                                    R.string.debt_rem_desc_remaining,
                                    PersianNumberFormatter.formatCurrency(totalAmount - safePaid, userPreferences.currency)
                                )
                                val remId = repository.syncTargetReminder(
                                    targetType = ReminderTargetType.DEBT,
                                    targetId = savedId,
                                    title = remTitle,
                                    description = remDesc,
                                    dueDateTimeMillis = resolvedTriggerMillis,
                                    offsetDays = offsetDays,
                                    enabled = true
                                )
                                if (remId != null) {
                                    when (val result = AlarmHelper.scheduleExactAlarm(context, remId, remTitle, remDesc, resolvedTriggerMillis)) {
                                        is AlarmScheduleResult.Success -> Unit
                                        is AlarmScheduleResult.ExactAlarmPermissionMissing -> showExactAlarmDialog = true
                                        is AlarmScheduleResult.Error -> {
                                            Log.e("ChecksScreen", "Check alarm schedule failed: ${result.reason}", result.throwable)
                                            Toast.makeText(context, context.getString(R.string.debt_alarm_err_toast), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            } else if (editing != null) {
                                repository.removeTargetReminders(ReminderTargetType.DEBT, editing.id)
                            }

                            Toast.makeText(context, context.getString(R.string.checks_saved_toast), Toast.LENGTH_SHORT).show()
                            showAddDialog = false
                            checkToEdit = null
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.e("ChecksScreen", "Failed to save check", e)
                            Toast.makeText(context, context.getString(R.string.common_save_err_toast), Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                if (needsReminder) {
                    val eval = AlarmHelper.evaluateTriggerTime(effectiveDueDate, offsetDays, hour, minute)
                    if (eval.isInPast) {
                        pendingPastCheckSave = { immediateMs -> performSave(immediateMs) }
                    } else {
                        performSave(eval.triggerMillis)
                    }
                } else {
                    performSave(null)
                }
            }
        )
    }

    pendingPastCheckSave?.let { onConfirmImmediate ->
        PastReminderTimeDialog(
            onConfirmImmediate = {
                val action = onConfirmImmediate
                pendingPastCheckSave = null
                action(System.currentTimeMillis() + 3_000L)
            },
            onChooseAnotherTime = { pendingPastCheckSave = null },
            onDismiss = { pendingPastCheckSave = null }
        )
    }

    if (showExactAlarmDialog) {
        ExactAlarmPermissionDialog(
            onOpenSettings = { AlarmHelper.openExactAlarmSettings(context) },
            onDismiss = { showExactAlarmDialog = false }
        )
    }

    checkForQuickPay?.let { check ->
        val remaining = (check.totalAmount - check.paidAmount).coerceAtLeast(0L)
        val activeAccounts = remember(accounts) { accounts.filter { it.isActive }.ifEmpty { accounts } }
        var amountText by remember(check.id) { mutableStateOf(remaining.toString()) }
        var note by remember(check.id) { mutableStateOf("") }
        var selectedAccId by remember(check.id, activeAccounts) {
            mutableStateOf<Long?>(
                check.accountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                    ?: activeAccounts.firstOrNull()?.id
            )
        }
        GraphicalFormDialog(
            onDismissRequest = { checkForQuickPay = null },
            title = stringResource(R.string.checks_pass_dialog_title, check.personOrCompanyName),
            icon = Icons.Default.FactCheck,
            accentColor = IncomeGreen,
            confirmText = stringResource(R.string.common_confirm),
            onConfirm = {
                val amt = PersianNumberFormatter.parseAmount(amountText)
                if (amt > 0L) {
                    coroutineScope.launch {
                        repository.recordDebtPayment(
                            debt = check,
                            amount = amt,
                            accountId = selectedAccId,
                            notes = note.trim()
                        )
                        Toast.makeText(context, context.getString(R.string.checks_pass_saved_toast), Toast.LENGTH_SHORT).show()
                        checkForQuickPay = null
                    }
                } else {
                    Toast.makeText(context, context.getString(R.string.debt_err_valid_amount), Toast.LENGTH_SHORT).show()
                }
            }
        ) {
            PersianAmountInput(
                value = amountText,
                onValueChange = { amountText = it },
                currency = userPreferences.currency,
                label = stringResource(R.string.checks_pass_amount_label)
            )
            if (activeAccounts.isNotEmpty()) {
                val selectedAccObj = activeAccounts.firstOrNull { it.id == selectedAccId } ?: activeAccounts.first()
                val accSubTemplate = stringResource(R.string.debt_account_balance_sub)
                DodotaDropdownField(
                    label = stringResource(if (check.type == DebtType.DEBT_I_OWE) R.string.debt_pay_account_label else R.string.debt_receive_account_label),
                    selectedText = "${selectedAccObj.name} (${PersianNumberFormatter.formatCurrency(selectedAccObj.balance, userPreferences.currency)})",
                    items = activeAccounts,
                    itemText = { it.name },
                    itemSubtitle = { accSubTemplate.format(PersianNumberFormatter.formatCurrency(it.balance, userPreferences.currency)) },
                    onItemSelected = { selectedAccId = it.id },
                    leadingIcon = Icons.Default.CreditCard
                )
            }
            DodotaTextField(
                value = note,
                onValueChange = { note = it },
                label = stringResource(R.string.common_notes),
                leadingIcon = Icons.Default.Notes,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    checkToDelete?.let { check ->
        DodotaAlertDialog(
            onDismissRequest = { checkToDelete = null },
            title = { Text(stringResource(R.string.checks_delete_title)) },
            text = { Text(stringResource(R.string.checks_delete_confirm, check.personOrCompanyName)) },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            repository.deleteDebt(check)
                            Toast.makeText(context, context.getString(R.string.checks_deleted_toast), Toast.LENGTH_SHORT).show()
                            checkToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { checkToDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showPrintDialog) {
        val pendingTitle = stringResource(R.string.checks_print_pending)
        val pendingSub = stringResource(R.string.checks_print_pending_sub)
        val settledTitle = stringResource(R.string.checks_print_settled)
        val settledSub = stringResource(R.string.checks_print_settled_sub)
        val subSections = remember(pendingTitle, settledTitle) {
            listOf(
                PrintableSubSection("pending_checks", pendingTitle, pendingSub),
                PrintableSubSection("settled_checks", settledTitle, settledSub)
            )
        }
        DodotaPrintDialog(
            sectionTitle = stringResource(R.string.tool_checks_short),
            userPreferences = userPreferences,
            supportsDateRange = true,
            initialPreset = PrintDatePreset.ALL,
            subSections = subSections,
            countProvider = { key, s, e ->
                fun inRange(ms: Long) = (s == null || ms >= s) && (e == null || ms <= e)
                when (key) {
                    "pending_checks" -> checkItems.count { it.status != DebtStatus.SETTLED && it.paidAmount < it.totalAmount && inRange(it.dueDateMillis ?: it.startDateMillis) }
                    "settled_checks" -> checkItems.count { (it.status == DebtStatus.SETTLED || it.paidAmount >= it.totalAmount) && inRange(it.dueDateMillis ?: it.startDateMillis) }
                    else -> null
                }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                val doc = DodotaPrintBuilders.buildChecksDocument(
                    context = context,
                    payload = payload,
                    debts = checkItems,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}

@Composable
private fun AddOrEditCheckDialog(
    existingCheck: DebtEntity?,
    existingReminder: ReminderEntity?,
    currency: AppCurrency,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        totalAmount: Long,
        paidAmount: Long,
        dueDateMillis: Long?,
        notes: String,
        type: DebtType,
        checkNumber: String,
        enableReminder: Boolean,
        offsetDays: Int,
        hour: Int,
        minute: Int
    ) -> Unit
) {
    val context = LocalContext.current
    val accentColor = MaterialTheme.colorScheme.primary
    var selectedType by remember(existingCheck?.id) { mutableStateOf(existingCheck?.type ?: DebtType.DEBT_I_OWE) }
    var checkNumber by remember(existingCheck?.id) { mutableStateOf(existingCheck?.checkNumber ?: "") }
    var title by remember(existingCheck?.id) { mutableStateOf(existingCheck?.personOrCompanyName ?: "") }
    var amountText by remember(existingCheck?.id) { mutableStateOf(existingCheck?.totalAmount?.toString() ?: "") }
    var paidAmountText by remember(existingCheck?.id) { mutableStateOf(existingCheck?.paidAmount?.takeIf { it > 0 }?.toString() ?: "") }
    var notes by remember(existingCheck?.id) { mutableStateOf(existingCheck?.notes ?: "") }
    var dueDateMillis by remember(existingCheck?.id) { mutableStateOf<Long?>(existingCheck?.dueDateMillis ?: System.currentTimeMillis()) }
    var showDatePicker by remember(existingCheck?.id) { mutableStateOf(false) }

    val initialCal = remember(existingCheck?.id, existingReminder?.id) {
        Calendar.getInstance().apply {
            if (existingReminder != null) timeInMillis = existingReminder.dueDateTimeMillis
            else add(Calendar.MINUTE, 2)
        }
    }
    var enableReminder by remember(existingCheck?.id, existingReminder?.id) { mutableStateOf(existingReminder != null || existingCheck == null) }
    var offsetDays by remember(existingCheck?.id, existingReminder?.id) { mutableIntStateOf(existingReminder?.reminderOffsetDays ?: 0) }
    var reminderHour by remember(existingCheck?.id, existingReminder?.id) { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var reminderMinute by remember(existingCheck?.id, existingReminder?.id) { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }

    GraphicalFormDialog(
        onDismissRequest = onDismiss,
        title = stringResource(if (existingCheck == null) R.string.checks_dialog_add_title else R.string.checks_dialog_edit_title),
        icon = Icons.Default.FactCheck,
        accentColor = accentColor,
        confirmText = stringResource(if (existingCheck == null) R.string.checks_dialog_add_confirm else R.string.common_save_changes),
        onConfirm = {
            val amount = PersianNumberFormatter.parseAmount(amountText)
            val paidAmt = PersianNumberFormatter.parseAmount(paidAmountText)
            if (amount > 0L) {
                val effectiveTitle = title.trim().ifBlank { context.getString(R.string.checks_fallback_title) }
                onSave(
                    effectiveTitle,
                    amount,
                    paidAmt,
                    dueDateMillis,
                    notes.trim(),
                    selectedType,
                    checkNumber.trim(),
                    enableReminder,
                    offsetDays,
                    reminderHour,
                    reminderMinute
                )
            } else {
                Toast.makeText(context, context.getString(R.string.debt_err_valid_amount), Toast.LENGTH_SHORT).show()
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (Glass.active) {
                GlassChip(
                    label = stringResource(R.string.checks_type_pay),
                    selected = selectedType == DebtType.DEBT_I_OWE,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedType = DebtType.DEBT_I_OWE }
                )
                GlassChip(
                    label = stringResource(R.string.checks_type_receive),
                    selected = selectedType == DebtType.RECEIVABLE_OWED_TO_ME,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedType = DebtType.RECEIVABLE_OWED_TO_ME }
                )
            } else {
                FilterChip(
                    selected = selectedType == DebtType.DEBT_I_OWE,
                    onClick = { selectedType = DebtType.DEBT_I_OWE },
                    label = { Text(stringResource(R.string.checks_type_pay)) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = selectedType == DebtType.RECEIVABLE_OWED_TO_ME,
                    onClick = { selectedType = DebtType.RECEIVABLE_OWED_TO_ME },
                    label = { Text(stringResource(R.string.checks_type_receive)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        DodotaTextField(
            value = checkNumber,
            onValueChange = { checkNumber = PersianNumberFormatter.formatDigits(it, currency) },
            label = stringResource(R.string.checks_number_label),
            leadingIcon = Icons.Default.FactCheck,
            modifier = Modifier.fillMaxWidth()
        )

        DodotaTextField(
            value = title,
            onValueChange = { title = it },
            label = stringResource(R.string.checks_title_label),
            leadingIcon = Icons.Default.Description,
            modifier = Modifier.fillMaxWidth()
        )

        PersianAmountInput(
            value = amountText,
            onValueChange = { amountText = it },
            currency = currency,
            label = stringResource(R.string.checks_total_label)
        )

        PersianAmountInput(
            value = paidAmountText,
            onValueChange = { paidAmountText = it },
            currency = currency,
            label = stringResource(R.string.checks_pass_amount_label)
        )

        OutlinedButton(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, accentColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.checks_due_btn, PersianDateHelper.formatToPersianDate(dueDateMillis ?: System.currentTimeMillis(), currency.isEnglishDigits)),
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }

        ReminderConfigSection(
            isEnabled = enableReminder,
            onEnabledChange = { enableReminder = it },
            offsetDays = offsetDays,
            onOffsetDaysChange = { offsetDays = it },
            selectedHour = reminderHour,
            onHourChange = { reminderHour = it },
            selectedMinute = reminderMinute,
            onMinuteChange = { reminderMinute = it },
            title = stringResource(R.string.checks_rem_section_title),
            dueDateMillis = dueDateMillis ?: System.currentTimeMillis(),
            onDueDateChange = { dueDateMillis = it }
        )

        DodotaTextField(
            value = notes,
            onValueChange = { notes = it },
            label = stringResource(R.string.common_notes),
            leadingIcon = Icons.Default.Notes,
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (showDatePicker) {
        PersianDatePickerDialog(
            initialDateMillis = dueDateMillis ?: System.currentTimeMillis(),
            onDateSelected = {
                dueDateMillis = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}
