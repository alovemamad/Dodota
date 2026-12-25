package ir.mmd.dodota.ui.screens.debts

import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.*
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.*
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.glassBottomExtraPadding
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.theme.ExpenseRed
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.util.AlarmHelper
import ir.mmd.dodota.util.AlarmScheduleResult
import ir.mmd.dodota.util.DodotaPrintBuilders
import ir.mmd.dodota.util.DodotaPrintHelper
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.launch
import java.util.Calendar

private val DebtSideRedColor = ExpenseRed
private val ReceivableSideGreenColor = IncomeGreen

enum class DebtStatusFilter(@StringRes val titleRes: Int) {
    ALL(R.string.debt_filter_all),
    ACTIVE_ONLY(R.string.debt_filter_active),
    SETTLED_ONLY(R.string.debt_filter_settled)
}

enum class DebtSortOption(@StringRes val titleRes: Int, val icon: ImageVector) {
    BY_DUE_DATE(R.string.debt_sort_due, Icons.Default.Schedule),
    BY_REMAINING_DESC(R.string.debt_sort_remaining, Icons.Default.TrendingUp),
    BY_TOTAL_DESC(R.string.debt_sort_total, Icons.Default.AccountBalanceWallet)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    debts: List<DebtEntity>,
    userPreferences: UserPreferences,
    repository: DodotaRepository,
    accounts: List<AccountEntity>,
    installmentPlans: List<InstallmentPlanEntity> = emptyList(),
    allInstallments: List<InstallmentEntity> = emptyList(),
    activeReminders: List<ReminderEntity> = emptyList(),
    onBack: (() -> Unit)? = null,
    onNavigateToDetail: (Long) -> Unit,
    onNavigateToInstallmentDetail: ((Long) -> Unit)? = null
) {
    // Item 8: Page strictly has two sides: «بدهی» and «طلب»
    var selectedSide by remember { mutableStateOf(DebtType.DEBT_I_OWE) }
    val isDebtSide = selectedSide == DebtType.DEBT_I_OWE
    val sideTitle = stringResource(if (isDebtSide) R.string.debt_side_owe else R.string.debt_side_receivable)
    val sideAccentColor = if (isDebtSide) DebtSideRedColor else ReceivableSideGreenColor

    // Item 12: Filter state controlled via top-bar icon and ModalBottomSheet
    var showFilterBottomSheet by remember { mutableStateOf(false) }
    var selectedStatusFilter by remember { mutableStateOf(DebtStatusFilter.ALL) }
    var selectedSortOption by remember { mutableStateOf(DebtSortOption.BY_DUE_DATE) }
    val isFilterCustomized = selectedStatusFilter != DebtStatusFilter.ALL || selectedSortOption != DebtSortOption.BY_DUE_DATE

    var showAddDialog by remember { mutableStateOf(false) }
    var itemToEdit by remember { mutableStateOf<DebtEntity?>(null) }
    var itemToDelete by remember { mutableStateOf<DebtEntity?>(null) }
    var itemForQuickReminder by remember { mutableStateOf<DebtEntity?>(null) }
    var itemForQuickPayment by remember { mutableStateOf<DebtEntity?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val debtReminderMap = remember(activeReminders) {
        activeReminders.filter { it.targetType == ReminderTargetType.DEBT && it.targetId != null }
            .associateBy { it.targetId!! }
    }

    // Item 11: Exclude checks from Debts & Receivables screen
    val nonCheckDebts = remember(debts) {
        debts.filter { !it.isCheck }
    }

    val sideAllItems = remember(nonCheckDebts, selectedSide) {
        nonCheckDebts.filter { it.type == selectedSide }
    }

    val sideTotalAmount = sideAllItems.sumOf { it.totalAmount }
    val sidePaidAmount = sideAllItems.sumOf { it.paidAmount.coerceAtMost(it.totalAmount) }
    val sideRemainingAmount = (sideTotalAmount - sidePaidAmount).coerceAtLeast(0L)
    val sideProgress = if (sideTotalAmount > 0L) {
        (sidePaidAmount.toFloat() / sideTotalAmount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val filteredItems = remember(sideAllItems, selectedStatusFilter, selectedSortOption) {
        sideAllItems
            .filter { d ->
                val isSettled = d.status == DebtStatus.SETTLED || (d.totalAmount > 0L && d.paidAmount >= d.totalAmount)
                when (selectedStatusFilter) {
                    DebtStatusFilter.ALL -> true
                    DebtStatusFilter.ACTIVE_ONLY -> !isSettled
                    DebtStatusFilter.SETTLED_ONLY -> isSettled
                }
            }
            .sortedWith(
                compareBy<DebtEntity> { d ->
                    d.status == DebtStatus.SETTLED || (d.totalAmount > 0L && d.paidAmount >= d.totalAmount)
                }.thenComparator { a, b ->
                    when (selectedSortOption) {
                        DebtSortOption.BY_DUE_DATE -> {
                            val da = a.dueDateMillis ?: Long.MAX_VALUE
                            val db = b.dueDateMillis ?: Long.MAX_VALUE
                            da.compareTo(db)
                        }
                        DebtSortOption.BY_REMAINING_DESC -> {
                            val ra = (a.totalAmount - a.paidAmount).coerceAtLeast(0L)
                            val rb = (b.totalAmount - b.paidAmount).coerceAtLeast(0L)
                            rb.compareTo(ra)
                        }
                        DebtSortOption.BY_TOTAL_DESC -> b.totalAmount.compareTo(a.totalAmount)
                    }
                }
            )
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val glassExtraBottom = glassBottomExtraPadding()
    val effectiveBottomInset = if (glassExtraBottom > 0.dp) glassExtraBottom + navBottom else 0.dp

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DodotaTopBar(
                // Item 9: Each section only shows its own title («بدهی» or «طلب»)
                title = sideTitle,
                onBackClick = onBack,
                actions = {
                    DodotaPrintIconButton(
                        onClick = { showPrintDialog = true },
                        testTag = "debts_print_button"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    DodotaTopBarActionButton(
                        icon = Icons.Default.FilterList,
                        contentDescription = stringResource(R.string.debt_filter_cd),
                        onClick = { showFilterBottomSheet = true },
                        hasBadge = isFilterCustomized,
                        tint = if (isFilterCustomized) sideAccentColor else null,
                        badgeColor = sideAccentColor,
                        modifier = Modifier.testTag("debts_filter_icon_button")
                    )
                }
            )
        },
        floatingActionButton = {
            DodotaFloatingAddButton(
                onClick = { showAddDialog = true },
                contentDescription = stringResource(if (isDebtSide) R.string.debt_add_owe_cd else R.string.debt_add_receivable_cd),
                modifier = Modifier
                    .padding(bottom = effectiveBottomInset)
                    .testTag("add_debt_or_receivable_fab")
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 84.dp + effectiveBottomInset),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Two-Sided Switcher: Only «بدهی» and «طلب» (Item 8)
            item {
                if (Glass.active) {
                    DodotaSegmentedTabs(
                        options = listOf(
                            stringResource(R.string.debt_side_owe),
                            stringResource(R.string.debt_side_receivable)
                        ),
                        selectedIndex = if (isDebtSide) 0 else 1,
                        onSelect = { idx ->
                            selectedSide = if (idx == 0) DebtType.DEBT_I_OWE else DebtType.RECEIVABLE_OWED_TO_ME
                        }
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SideTabButton(
                                title = stringResource(R.string.debt_side_owe),
                                selected = isDebtSide,
                                accentColor = DebtSideRedColor,
                                onClick = { selectedSide = DebtType.DEBT_I_OWE },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tab_side_debt")
                            )
                            SideTabButton(
                                title = stringResource(R.string.debt_side_receivable),
                                selected = !isDebtSide,
                                accentColor = ReceivableSideGreenColor,
                                onClick = { selectedSide = DebtType.RECEIVABLE_OWED_TO_ME },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tab_side_receivable")
                            )
                        }
                    }
                }
            }

            // 2. Single-Side Summary Card (Item 9: Only shows title of active side)
            item {
                SideOutlookSummaryCard(
                    isDebtSide = isDebtSide,
                    totalAmount = sideTotalAmount,
                    paidAmount = sidePaidAmount,
                    remainingAmount = sideRemainingAmount,
                    progress = sideProgress,
                    currency = userPreferences.currency,
                    onAddClick = { showAddDialog = true }
                )
            }

            // 3. List of Items for Active Side
            if (filteredItems.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = stringResource(if (isDebtSide) R.string.debt_empty_owe else R.string.debt_empty_receivable),
                        description = "",
                        icon = Icons.Outlined.AccountBalanceWallet
                    )
                }
            } else {
                items(
                    items = filteredItems,
                    key = { "debt_${it.id}" }
                ) { debt ->
                    DebtOrReceivableCard(
                        debt = debt,
                        activeReminder = debtReminderMap[debt.id],
                        currency = userPreferences.currency,
                        onCardClick = { onNavigateToDetail(debt.id) },
                        onRecordPayment = { itemForQuickPayment = debt },
                        onConfigureReminder = { itemForQuickReminder = debt },
                        onEdit = { itemToEdit = debt },
                        onDelete = { itemToDelete = debt }
                    )
                }
            }
        }
    }

    // ---------------------------------------------------------
    // FILTER POPUP / BOTTOM SHEET (Item 11 & Item 12)
    // ---------------------------------------------------------
    if (showFilterBottomSheet) {
        DodotaModalBottomSheet(
            onDismissRequest = { showFilterBottomSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.FilterList,
                            contentDescription = null,
                            tint = sideAccentColor
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(if (isDebtSide) R.string.debt_filter_sheet_owe else R.string.debt_filter_sheet_receivable),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    if (isFilterCustomized) {
                        TextButton(
                            onClick = {
                                selectedStatusFilter = DebtStatusFilter.ALL
                                selectedSortOption = DebtSortOption.BY_DUE_DATE
                            }
                        ) {
                            Text(stringResource(R.string.debt_filter_reset), color = sideAccentColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.debt_filter_status_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = dodotaMutedTextColor()
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DebtStatusFilter.values().forEach { filter ->
                        val selected = selectedStatusFilter == filter
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) sideAccentColor.copy(alpha = 0.16f)
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) sideAccentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedStatusFilter = filter }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(filter.titleRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selected) sideAccentColor else MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = sideAccentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.debt_filter_sort_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = dodotaMutedTextColor()
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DebtSortOption.values().forEach { sortOption ->
                        val selected = selectedSortOption == sortOption
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) sideAccentColor.copy(alpha = 0.16f)
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) sideAccentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedSortOption = sortOption }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = sortOption.icon,
                                        contentDescription = null,
                                        tint = if (selected) sideAccentColor else dodotaMutedTextColor(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(sortOption.titleRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (selected) sideAccentColor else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = sideAccentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { showFilterBottomSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = sideAccentColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.debt_filter_apply),
                        color = if (isDebtSide) Color.White else Color.Black,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }

    // ---------------------------------------------------------
    // DIALOG 0: Quick Record Payment / Receipt
    // ---------------------------------------------------------
    itemForQuickPayment?.let { debt ->
        val remaining = (debt.totalAmount - debt.paidAmount).coerceAtLeast(0L)
        QuickRecordDebtPaymentDialog(
            debt = debt,
            remainingAmount = remaining,
            currency = userPreferences.currency,
            accounts = accounts,
            onDismiss = { itemForQuickPayment = null },
            onConfirm = { payAmount, selectedAccountId, note ->
                coroutineScope.launch {
                    repository.recordDebtPayment(
                        debt = debt,
                        amount = payAmount,
                        accountId = selectedAccountId,
                        notes = note
                    )
                    val msg = context.getString(
                        if (debt.type == DebtType.DEBT_I_OWE) R.string.debt_payment_recorded_toast else R.string.debt_receipt_recorded_toast
                    )
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    itemForQuickPayment = null
                }
            }
        )
    }

    // ---------------------------------------------------------
    // DIALOG 1: Add Debt or Receivable (strictly for active side)
    // ---------------------------------------------------------
    var pendingPastDebtSave by remember { mutableStateOf<((Long) -> Unit)?>(null) }
    var showExactAlarmDialog by remember { mutableStateOf(false) }

    fun handleScheduleOutcome(result: AlarmScheduleResult) {
        when (result) {
            is AlarmScheduleResult.Success -> Unit
            is AlarmScheduleResult.ExactAlarmPermissionMissing -> showExactAlarmDialog = true
            is AlarmScheduleResult.Error -> {
                Log.e("DebtsScreen", "Debt alarm schedule failed: ${result.reason}", result.throwable)
                Toast.makeText(context, context.getString(R.string.debt_alarm_err_toast), Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showAddDialog) {
        AddOrEditDebtDialog(
            existingDebt = null,
            existingReminder = null,
            sideType = selectedSide,
            currency = userPreferences.currency,
            onDismiss = { showAddDialog = false },
            onSave = { titleOrName, totalAmount, initialPaidAmount, dueDateMillis, notes, enableReminder, offsetDays, reminderHour, reminderMinute ->
                val effectiveDueDate = if (enableReminder) {
                    dueDateMillis ?: System.currentTimeMillis()
                } else {
                    dueDateMillis
                }
                val safePaid = initialPaidAmount.coerceIn(0L, totalAmount)
                val initialStatus = if (safePaid >= totalAmount && totalAmount > 0L) DebtStatus.SETTLED else DebtStatus.ACTIVE
                val needsReminder = effectiveDueDate != null && enableReminder && initialStatus != DebtStatus.SETTLED

                val performSave: (Long?) -> Unit = { resolvedTriggerMillis ->
                    coroutineScope.launch {
                        try {
                            val debtId = repository.addDebt(
                                DebtEntity(
                                    type = selectedSide,
                                    personOrCompanyName = titleOrName,
                                    totalAmount = totalAmount,
                                    paidAmount = safePaid,
                                    dueDateMillis = effectiveDueDate,
                                    notes = notes,
                                    isCheck = false,
                                    checkNumber = "",
                                    status = initialStatus
                                )
                            )

                            if (needsReminder && resolvedTriggerMillis != null) {
                                val remTitle = context.getString(
                                    if (selectedSide == DebtType.DEBT_I_OWE) R.string.debt_rem_title_owe else R.string.debt_rem_title_receivable,
                                    titleOrName
                                )
                                val remDesc = context.getString(
                                    R.string.debt_rem_desc_remaining,
                                    PersianNumberFormatter.formatCurrency(totalAmount - safePaid, userPreferences.currency)
                                )
                                val remId = repository.syncTargetReminder(
                                    targetType = ReminderTargetType.DEBT,
                                    targetId = debtId,
                                    title = remTitle,
                                    description = remDesc,
                                    dueDateTimeMillis = resolvedTriggerMillis,
                                    offsetDays = offsetDays,
                                    enabled = true
                                )
                                if (remId != null) {
                                    handleScheduleOutcome(AlarmHelper.scheduleExactAlarm(context, remId, remTitle, remDesc, resolvedTriggerMillis))
                                }
                            }

                            val savedIsSettled = initialStatus == DebtStatus.SETTLED
                            if ((selectedStatusFilter == DebtStatusFilter.ACTIVE_ONLY && savedIsSettled) ||
                                (selectedStatusFilter == DebtStatusFilter.SETTLED_ONLY && !savedIsSettled)
                            ) {
                                selectedStatusFilter = DebtStatusFilter.ALL
                            }

                            Toast.makeText(
                                context,
                                context.getString(if (selectedSide == DebtType.DEBT_I_OWE) R.string.debt_saved_owe_toast else R.string.debt_saved_receivable_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                            showAddDialog = false
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.e("DebtsScreen", "Failed to add debt", e)
                            Toast.makeText(context, context.getString(R.string.common_save_err_toast), Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                if (needsReminder && effectiveDueDate != null) {
                    val eval = AlarmHelper.evaluateTriggerTime(effectiveDueDate, offsetDays, reminderHour, reminderMinute)
                    if (eval.isInPast) {
                        pendingPastDebtSave = { immediateMs -> performSave(immediateMs) }
                    } else {
                        performSave(eval.triggerMillis)
                    }
                } else {
                    performSave(null)
                }
            }
        )
    }

    // ---------------------------------------------------------
    // DIALOG 2: Edit Debt or Receivable
    // ---------------------------------------------------------
    itemToEdit?.let { debt ->
        AddOrEditDebtDialog(
            existingDebt = debt,
            existingReminder = debtReminderMap[debt.id],
            sideType = debt.type,
            currency = userPreferences.currency,
            onDismiss = { itemToEdit = null },
            onSave = { titleOrName, totalAmount, paidAmount, dueDateMillis, notes, enableReminder, offsetDays, reminderHour, reminderMinute ->
                val safePaid = paidAmount.coerceIn(0L, totalAmount)
                val status = if (safePaid >= totalAmount && totalAmount > 0L) DebtStatus.SETTLED else DebtStatus.ACTIVE
                val effectiveDueDate = if (enableReminder) {
                    dueDateMillis ?: debt.dueDateMillis ?: System.currentTimeMillis()
                } else {
                    dueDateMillis
                }
                val needsReminder = effectiveDueDate != null && enableReminder && status != DebtStatus.SETTLED

                val performSave: (Long?) -> Unit = { resolvedTriggerMillis ->
                    coroutineScope.launch {
                        try {
                            repository.updateDebt(
                                debt.copy(
                                    personOrCompanyName = titleOrName,
                                    totalAmount = totalAmount,
                                    paidAmount = safePaid,
                                    dueDateMillis = effectiveDueDate,
                                    notes = notes,
                                    isCheck = false,
                                    status = status
                                )
                            )

                            if (needsReminder && resolvedTriggerMillis != null) {
                                val remTitle = context.getString(
                                    if (debt.type == DebtType.DEBT_I_OWE) R.string.debt_rem_title_owe else R.string.debt_rem_title_receivable,
                                    titleOrName
                                )
                                val remDesc = context.getString(
                                    R.string.debt_rem_desc_remaining,
                                    PersianNumberFormatter.formatCurrency(totalAmount - safePaid, userPreferences.currency)
                                )
                                val remId = repository.syncTargetReminder(
                                    targetType = ReminderTargetType.DEBT,
                                    targetId = debt.id,
                                    title = remTitle,
                                    description = remDesc,
                                    dueDateTimeMillis = resolvedTriggerMillis,
                                    offsetDays = offsetDays,
                                    enabled = true
                                )
                                if (remId != null) {
                                    handleScheduleOutcome(AlarmHelper.scheduleExactAlarm(context, remId, remTitle, remDesc, resolvedTriggerMillis))
                                }
                            } else {
                                repository.removeTargetReminders(ReminderTargetType.DEBT, debt.id)
                            }

                            val savedIsSettled = status == DebtStatus.SETTLED
                            if ((selectedStatusFilter == DebtStatusFilter.ACTIVE_ONLY && savedIsSettled) ||
                                (selectedStatusFilter == DebtStatusFilter.SETTLED_ONLY && !savedIsSettled)
                            ) {
                                selectedStatusFilter = DebtStatusFilter.ALL
                            }

                            Toast.makeText(
                                context,
                                context.getString(if (debt.type == DebtType.DEBT_I_OWE) R.string.debt_updated_owe_toast else R.string.debt_updated_receivable_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                            itemToEdit = null
                        } catch (ce: kotlinx.coroutines.CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.e("DebtsScreen", "Failed to update debt", e)
                            Toast.makeText(context, context.getString(R.string.common_save_err_toast), Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                if (needsReminder && effectiveDueDate != null) {
                    val eval = AlarmHelper.evaluateTriggerTime(effectiveDueDate, offsetDays, reminderHour, reminderMinute)
                    if (eval.isInPast) {
                        pendingPastDebtSave = { immediateMs -> performSave(immediateMs) }
                    } else {
                        performSave(eval.triggerMillis)
                    }
                } else {
                    performSave(null)
                }
            }
        )
    }

    // ---------------------------------------------------------
    // DIALOG 3: Quick Reminder Config
    // ---------------------------------------------------------
    itemForQuickReminder?.let { debt ->
        val isOwe = debt.type == DebtType.DEBT_I_OWE
        QuickObligationReminderDialog(
            title = stringResource(
                if (isOwe) R.string.debt_quick_rem_owe_title else R.string.debt_quick_rem_receivable_title,
                debt.personOrCompanyName
            ),
            initialDueDateMillis = debt.dueDateMillis ?: System.currentTimeMillis(),
            existingReminder = debtReminderMap[debt.id],
            currency = userPreferences.currency,
            onDismiss = { itemForQuickReminder = null },
            onSave = { dueMillis, enabled, offsetDays, hour, minute ->
                val performSave: (Long?) -> Unit = { resolvedTriggerMillis ->
                    coroutineScope.launch {
                        repository.updateDebt(debt.copy(dueDateMillis = dueMillis))
                        if (enabled && resolvedTriggerMillis != null) {
                            val remTitle = context.getString(
                                if (isOwe) R.string.debt_rem_title_owe else R.string.debt_rem_title_receivable,
                                debt.personOrCompanyName
                            )
                            val remDesc = context.getString(
                                R.string.debt_rem_desc_amount,
                                PersianNumberFormatter.formatCurrency(debt.totalAmount - debt.paidAmount, userPreferences.currency)
                            )
                            val remId = repository.syncTargetReminder(
                                targetType = ReminderTargetType.DEBT,
                                targetId = debt.id,
                                title = remTitle,
                                description = remDesc,
                                dueDateTimeMillis = resolvedTriggerMillis,
                                offsetDays = offsetDays,
                                enabled = true
                            )
                            if (remId != null) {
                                handleScheduleOutcome(AlarmHelper.scheduleExactAlarm(context, remId, remTitle, remDesc, resolvedTriggerMillis))
                            }
                            Toast.makeText(context, context.getString(R.string.debt_rem_enabled_toast), Toast.LENGTH_SHORT).show()
                        } else {
                            repository.removeTargetReminders(ReminderTargetType.DEBT, debt.id)
                            Toast.makeText(context, context.getString(R.string.debt_rem_disabled_toast), Toast.LENGTH_SHORT).show()
                        }
                        itemForQuickReminder = null
                    }
                }

                if (enabled) {
                    val eval = AlarmHelper.evaluateTriggerTime(dueMillis, offsetDays, hour, minute)
                    if (eval.isInPast) {
                        pendingPastDebtSave = { immediateMs -> performSave(immediateMs) }
                    } else {
                        performSave(eval.triggerMillis)
                    }
                } else {
                    performSave(null)
                }
            }
        )
    }

    pendingPastDebtSave?.let { onConfirmImmediate ->
        PastReminderTimeDialog(
            onConfirmImmediate = {
                val action = onConfirmImmediate
                pendingPastDebtSave = null
                action(System.currentTimeMillis() + 3_000L)
            },
            onChooseAnotherTime = { pendingPastDebtSave = null },
            onDismiss = { pendingPastDebtSave = null }
        )
    }

    if (showExactAlarmDialog) {
        ExactAlarmPermissionDialog(
            onOpenSettings = { AlarmHelper.openExactAlarmSettings(context) },
            onDismiss = { showExactAlarmDialog = false }
        )
    }

    // ---------------------------------------------------------
    // DELETE CONFIRMATION (Item 9: Only shows title of active side)
    // ---------------------------------------------------------
    itemToDelete?.let { debt ->
        val isOwe = debt.type == DebtType.DEBT_I_OWE
        DodotaAlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text(stringResource(if (isOwe) R.string.debt_delete_owe_title else R.string.debt_delete_receivable_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.debt_delete_confirm,
                        debt.personOrCompanyName,
                        PersianNumberFormatter.formatCurrency(debt.totalAmount, userPreferences.currency)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            repository.deleteDebt(debt)
                            Toast.makeText(
                                context,
                                context.getString(if (isOwe) R.string.debt_deleted_owe_toast else R.string.debt_deleted_receivable_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                            itemToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showPrintDialog) {
        val oweTitle = stringResource(R.string.debt_print_sec_owe)
        val oweSub = stringResource(R.string.debt_print_sec_owe_sub)
        val recTitle = stringResource(R.string.debt_print_sec_receivable)
        val recSub = stringResource(R.string.debt_print_sec_receivable_sub)
        val activeTitle = stringResource(R.string.debt_print_sec_active)
        val activeSub = stringResource(R.string.debt_print_sec_active_sub)
        val settledTitle = stringResource(R.string.debt_print_sec_settled)
        val settledSub = stringResource(R.string.debt_print_sec_settled_sub)
        val debtSubSections = remember(selectedSide, oweTitle, recTitle) {
            listOf(
                PrintableSubSection("debts_owe", oweTitle, oweSub, defaultSelected = selectedSide == DebtType.DEBT_I_OWE),
                PrintableSubSection("receivables", recTitle, recSub, defaultSelected = selectedSide == DebtType.RECEIVABLE_OWED_TO_ME),
                PrintableSubSection("active_only", activeTitle, activeSub),
                PrintableSubSection("settled_only", settledTitle, settledSub, defaultSelected = false)
            )
        }
        DodotaPrintDialog(
            sectionTitle = stringResource(R.string.nav_debts),
            userPreferences = userPreferences,
            supportsDateRange = true,
            initialPreset = PrintDatePreset.ALL,
            subSections = debtSubSections,
            countProvider = { key, s, e ->
                fun inRange(ms: Long) = (s == null || ms >= s) && (e == null || ms <= e)
                when (key) {
                    "debts_owe" -> nonCheckDebts.count { it.type == DebtType.DEBT_I_OWE && inRange(it.dueDateMillis ?: it.startDateMillis) }
                    "receivables" -> nonCheckDebts.count { it.type == DebtType.RECEIVABLE_OWED_TO_ME && inRange(it.dueDateMillis ?: it.startDateMillis) }
                    "active_only" -> nonCheckDebts.count { it.status != DebtStatus.SETTLED && it.paidAmount < it.totalAmount && inRange(it.dueDateMillis ?: it.startDateMillis) }
                    "settled_only" -> nonCheckDebts.count { (it.status == DebtStatus.SETTLED || it.paidAmount >= it.totalAmount) && inRange(it.dueDateMillis ?: it.startDateMillis) }
                    else -> null
                }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                val doc = DodotaPrintBuilders.buildDebtsDocument(
                    context = context,
                    payload = payload,
                    debts = nonCheckDebts,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}

@Composable
private fun SideTabButton(
    title: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accentColor.copy(alpha = 0.22f) else Color.Transparent,
        border = if (selected) BorderStroke(1.5.dp, accentColor) else null,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CircularProgressGauge(
    progress: Float,
    primaryColor: Color,
    secondaryColor: Color = primaryColor.copy(alpha = 0.6f),
    size: Dp = 74.dp,
    strokeWidth: Dp = 8.dp,
    centerLabel: String,
    subLabel: String? = null
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "gauge_anim"
    )

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f + 2f
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)

            drawCircle(
                color = primaryColor.copy(alpha = 0.08f),
                radius = (this.size.minDimension / 2f) - strokePx
            )

            drawArc(
                color = primaryColor.copy(alpha = 0.16f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            if (animatedProgress > 0.01f) {
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(primaryColor, secondaryColor, IncomeGreen)
                    ),
                    startAngle = -90f,
                    sweepAngle = animatedProgress * 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = if (size >= 70.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (progress >= 1f) IncomeGreen else primaryColor
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = dodotaMutedTextColor()
                )
            }
        }
    }
}

@Composable
private fun SideOutlookSummaryCard(
    isDebtSide: Boolean,
    totalAmount: Long,
    paidAmount: Long,
    remainingAmount: Long,
    progress: Float,
    currency: AppCurrency,
    onAddClick: () -> Unit
) {
    val accentColor = if (isDebtSide) DebtSideRedColor else ReceivableSideGreenColor
    val percentPaid = (progress * 100).toInt()

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.5.dp,
            brush = Brush.linearGradient(
                colors = listOf(accentColor.copy(alpha = 0.75f), accentColor.copy(alpha = 0.3f))
            )
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.15f),
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    // Item 9 & 34: Only shows its own title («بدهی» or «طلب») without «چشم‌انداز»
                    text = stringResource(if (isDebtSide) R.string.debt_side_owe else R.string.debt_side_receivable),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onAddClick() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(if (isDebtSide) R.string.debt_add_owe_cd else R.string.debt_add_receivable_cd),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressGauge(
                    progress = progress,
                    primaryColor = accentColor,
                    size = 86.dp,
                    strokeWidth = 8.dp,
                    centerLabel = "${PersianNumberFormatter.formatDigits(percentPaid, currency)}٪",
                    subLabel = stringResource(if (isDebtSide) R.string.debt_paid_label else R.string.debt_received_label)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = IncomeGreen.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(if (isDebtSide) R.string.debt_paid_colon else R.string.debt_received_colon),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = PersianNumberFormatter.formatCurrency(paidAmount, currency),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = IncomeGreen
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(if (isDebtSide) R.string.debt_remaining_owe_colon else R.string.debt_remaining_receivable_colon),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = PersianNumberFormatter.formatCurrency(remainingAmount, currency),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = accentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtOrReceivableCard(
    debt: DebtEntity,
    activeReminder: ReminderEntity?,
    currency: AppCurrency,
    onCardClick: () -> Unit,
    onRecordPayment: () -> Unit,
    onConfigureReminder: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isDebtSide = debt.type == DebtType.DEBT_I_OWE
    val accentColor = if (isDebtSide) DebtSideRedColor else ReceivableSideGreenColor
    // Item 8 & Item 9: Only «بدهی» or «طلب» (no «شخص» and no cross-label)
    val badgeTitle = stringResource(if (isDebtSide) R.string.debt_side_owe else R.string.debt_side_receivable)

    val paidSoFar = debt.paidAmount.coerceIn(0L, debt.totalAmount)
    val remaining = (debt.totalAmount - paidSoFar).coerceAtLeast(0L)
    val progress = if (debt.totalAmount > 0L) (paidSoFar.toFloat() / debt.totalAmount.toFloat()).coerceIn(0f, 1f) else 0f
    val percentPaid = (progress * 100).toInt()

    GlassCard(
        shape = RoundedCornerShape(24.dp),
        borderColor = accentColor.copy(alpha = 0.6f),
        isHighlighted = true,
        modifier = Modifier.fillMaxWidth(),
        onClick = onCardClick
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    CircularProgressGauge(
                        progress = progress,
                        primaryColor = accentColor,
                        size = 56.dp,
                        strokeWidth = 6.dp,
                        centerLabel = "${PersianNumberFormatter.formatDigits(percentPaid, currency)}٪"
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accentColor.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = badgeTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = debt.personOrCompanyName.ifBlank { badgeTitle },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onConfigureReminder,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (activeReminder != null) accentColor.copy(alpha = 0.22f)
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                            )
                    ) {
                        Icon(
                            imageVector = if (activeReminder != null) Icons.Default.NotificationsActive else Icons.Outlined.Notifications,
                            contentDescription = stringResource(R.string.debt_rem_cd),
                            tint = if (activeReminder != null) accentColor else dodotaMutedTextColor(),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.common_edit),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.common_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IncomeGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = IncomeGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(if (isDebtSide) R.string.debt_paid_label else R.string.debt_received_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = IncomeGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = PersianNumberFormatter.formatCurrency(paidSoFar, currency),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = IncomeGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accentColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.debt_remaining_of, PersianNumberFormatter.formatNumberWithCommas(debt.totalAmount, currency)),
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = PersianNumberFormatter.formatCurrency(remaining, currency),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (percentPaid >= 100) IncomeGreen else accentColor,
                trackColor = MaterialTheme.colorScheme.surface
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    if (debt.dueDateMillis != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.debt_due_date_value, PersianDateHelper.formatToPersianDate(debt.dueDateMillis, currency.isEnglishDigits)),
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (activeReminder != null) {
                        val cal = Calendar.getInstance().apply { timeInMillis = activeReminder.dueDateTimeMillis }
                        val h = PersianNumberFormatter.formatDigits(String.format("%02d", cal.get(Calendar.HOUR_OF_DAY)), currency)
                        val m = PersianNumberFormatter.formatDigits(String.format("%02d", cal.get(Calendar.MINUTE)), currency)
                        Text(
                            text = stringResource(R.string.debt_alarm_time_short, h, m),
                            style = MaterialTheme.typography.labelSmall,
                            color = IncomeGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Item 13: No "لمس برای پرداخت" text; payment button & card tap work directly
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (remaining > 0L) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = IncomeGreen.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.5f)),
                            modifier = Modifier.clickable { onRecordPayment() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Payments,
                                    contentDescription = null,
                                    tint = IncomeGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(if (isDebtSide) R.string.debt_record_pay_btn else R.string.debt_record_receive_btn),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = IncomeGreen
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
                        modifier = Modifier.clickable { onConfigureReminder() }
                    ) {
                        Text(
                            text = stringResource(if (activeReminder != null) R.string.debt_edit_rem_chip else R.string.debt_add_rem_chip),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickRecordDebtPaymentDialog(
    debt: DebtEntity,
    remainingAmount: Long,
    currency: AppCurrency,
    accounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, accountId: Long?, note: String) -> Unit
) {
    val context = LocalContext.current
    val isDebtSide = debt.type == DebtType.DEBT_I_OWE
    val activeAccounts = remember(accounts) { accounts.filter { it.isActive }.ifEmpty { accounts } }
    var amountText by remember(debt.id) { mutableStateOf(remainingAmount.toString()) }
    var selectedAccountId by remember(debt.id, activeAccounts) {
        mutableStateOf<Long?>(
            debt.accountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                ?: activeAccounts.firstOrNull()?.id
        )
    }
    var note by remember(debt.id) { mutableStateOf("") }

    GraphicalFormDialog(
        onDismissRequest = onDismiss,
        title = stringResource(if (isDebtSide) R.string.debt_quick_pay_title else R.string.debt_quick_receive_title),
        icon = Icons.Default.Payments,
        accentColor = IncomeGreen,
        confirmText = stringResource(if (isDebtSide) R.string.debt_quick_pay_confirm else R.string.debt_quick_receive_confirm),
        onConfirm = {
            val amt = PersianNumberFormatter.parseAmount(amountText)
            if (amt > 0L) {
                onConfirm(amt, selectedAccountId, note.trim())
            } else {
                Toast.makeText(context, context.getString(R.string.debt_err_valid_amount), Toast.LENGTH_SHORT).show()
            }
        }
    ) {
        Text(
            text = stringResource(R.string.debt_current_remaining, PersianNumberFormatter.formatCurrency(remainingAmount, currency)),
            style = MaterialTheme.typography.bodySmall,
            color = IncomeGreen,
            fontWeight = FontWeight.Bold
        )

        PersianAmountInput(
            value = amountText,
            onValueChange = { amountText = it },
            currency = currency,
            label = stringResource(if (isDebtSide) R.string.debt_paid_label else R.string.debt_received_label)
        )

        if (activeAccounts.isNotEmpty()) {
            val selectedAccObj = activeAccounts.firstOrNull { it.id == selectedAccountId } ?: activeAccounts.first()
            val accSubTemplate = stringResource(R.string.debt_account_balance_sub)
            DodotaDropdownField(
                label = stringResource(if (isDebtSide) R.string.debt_pay_account_label else R.string.debt_receive_account_label),
                selectedText = "${selectedAccObj.name} (${PersianNumberFormatter.formatCurrency(selectedAccObj.balance, currency)})",
                items = activeAccounts,
                itemText = { it.name },
                itemSubtitle = { accSubTemplate.format(PersianNumberFormatter.formatCurrency(it.balance, currency)) },
                onItemSelected = { selectedAccountId = it.id },
                leadingIcon = Icons.Default.CreditCard
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistChip(
                onClick = { amountText = (remainingAmount / 2).coerceAtLeast(1L).toString() },
                label = { Text(stringResource(R.string.debt_half_remaining_chip, PersianNumberFormatter.formatDigits("50%", currency))) }
            )
            AssistChip(
                onClick = { amountText = remainingAmount.toString() },
                label = { Text(stringResource(R.string.debt_full_remaining_chip)) }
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

/**
 * Dialog for Adding or Editing a Debt («بدهی») or Receivable («طلب»)
 * - Item 8: In «طلب», the «شخص» section is removed; only «بدهی» and «طلب» exist.
 * - Item 9: «بدهی» dialog only shows «بدهی» texts; «طلب» dialog only shows «طلب» texts.
 * - Item 10: In «مبلغ پرداخت‌شده», the «اختیاری» label is removed while the field remains optional.
 * - Item 11: No «چک» option in the Debt/Receivable form.
 */
@Composable
private fun AddOrEditDebtDialog(
    existingDebt: DebtEntity?,
    existingReminder: ReminderEntity?,
    sideType: DebtType,
    currency: AppCurrency,
    onDismiss: () -> Unit,
    onSave: (
        titleOrName: String,
        totalAmount: Long,
        paidAmount: Long,
        dueDateMillis: Long?,
        notes: String,
        enableReminder: Boolean,
        offsetDays: Int,
        reminderHour: Int,
        reminderMinute: Int
    ) -> Unit
) {
    val context = LocalContext.current
    val isDebtSide = sideType == DebtType.DEBT_I_OWE
    val sideAccent = if (isDebtSide) DebtSideRedColor else ReceivableSideGreenColor
    var titleText by remember(existingDebt?.id, sideType) { mutableStateOf(existingDebt?.personOrCompanyName ?: "") }
    var amountText by remember(existingDebt?.id, sideType) { mutableStateOf(existingDebt?.totalAmount?.toString() ?: "") }
    var paidAmountText by remember(existingDebt?.id, sideType) { mutableStateOf(existingDebt?.paidAmount?.takeIf { it > 0 }?.toString() ?: "") }
    var notes by remember(existingDebt?.id, sideType) { mutableStateOf(existingDebt?.notes ?: "") }
    var dueDateMillis by remember(existingDebt?.id, sideType) {
        mutableStateOf<Long?>(existingDebt?.dueDateMillis ?: System.currentTimeMillis())
    }
    var showDatePicker by remember(existingDebt?.id, sideType) { mutableStateOf(false) }

    val initialCal = remember(existingDebt?.id, existingReminder?.id) {
        Calendar.getInstance().apply {
            if (existingReminder != null) {
                timeInMillis = existingReminder.dueDateTimeMillis
            } else {
                add(Calendar.MINUTE, 2)
            }
        }
    }
    var enableReminder by remember(existingDebt?.id, existingReminder?.id) { mutableStateOf(existingReminder != null || existingDebt == null) }
    var offsetDays by remember(existingDebt?.id, existingReminder?.id) { mutableIntStateOf(existingReminder?.reminderOffsetDays ?: 0) }
    var reminderHour by remember(existingDebt?.id, existingReminder?.id) { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var reminderMinute by remember(existingDebt?.id, existingReminder?.id) { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }

    GraphicalFormDialog(
        onDismissRequest = onDismiss,
        title = stringResource(
            when {
                existingDebt != null && isDebtSide -> R.string.debt_dialog_edit_owe
                existingDebt != null -> R.string.debt_dialog_edit_receivable
                isDebtSide -> R.string.debt_dialog_add_owe
                else -> R.string.debt_dialog_add_receivable
            }
        ),
        icon = Icons.Default.AccountBalanceWallet,
        accentColor = sideAccent,
        confirmText = stringResource(if (existingDebt == null) R.string.debt_dialog_save_btn else R.string.debt_dialog_update_btn),
        onConfirm = {
            val amount = PersianNumberFormatter.parseAmount(amountText)
            val paidAmt = PersianNumberFormatter.parseAmount(paidAmountText)
            if (amount > 0L) {
                val fallbackOwe = context.getString(R.string.debt_side_owe)
                val fallbackRec = context.getString(R.string.debt_side_receivable)
                val effectiveTitle = if (isDebtSide) {
                    titleText.trim().ifBlank { notes.trim().ifBlank { fallbackOwe } }
                } else {
                    notes.trim().ifBlank { titleText.trim().ifBlank { fallbackRec } }
                }
                onSave(
                    effectiveTitle,
                    amount,
                    paidAmt,
                    dueDateMillis,
                    notes.trim(),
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
        if (isDebtSide) {
            DodotaTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = stringResource(R.string.debt_dialog_title_label),
                leadingIcon = Icons.Default.Description,
                modifier = Modifier.fillMaxWidth()
            )
        }

        PersianAmountInput(
            value = amountText,
            onValueChange = { amountText = it },
            currency = currency,
            label = stringResource(if (isDebtSide) R.string.debt_dialog_total_owe else R.string.debt_dialog_total_receivable)
        )

        PersianAmountInput(
            value = paidAmountText,
            onValueChange = { paidAmountText = it },
            currency = currency,
            label = stringResource(if (isDebtSide) R.string.debt_paid_label else R.string.debt_received_label)
        )

        OutlinedButton(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, sideAccent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                Icons.Outlined.CalendarMonth,
                contentDescription = null,
                tint = sideAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (dueDateMillis != null) {
                    stringResource(R.string.debt_dialog_due_selected, PersianDateHelper.formatToPersianDate(dueDateMillis!!, currency.isEnglishDigits))
                } else {
                    stringResource(R.string.debt_dialog_pick_due)
                },
                fontWeight = FontWeight.Bold,
                color = sideAccent
            )
        }

        ReminderConfigSection(
            isEnabled = enableReminder,
            onEnabledChange = { checked ->
                enableReminder = checked
                if (checked && dueDateMillis == null) {
                    dueDateMillis = System.currentTimeMillis()
                }
            },
            offsetDays = offsetDays,
            onOffsetDaysChange = { offsetDays = it },
            selectedHour = reminderHour,
            onHourChange = { reminderHour = it },
            selectedMinute = reminderMinute,
            onMinuteChange = { reminderMinute = it },
            title = stringResource(if (isDebtSide) R.string.debt_dialog_rem_owe_section else R.string.debt_dialog_rem_receivable_section),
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

@Composable
private fun QuickObligationReminderDialog(
    title: String,
    initialDueDateMillis: Long,
    existingReminder: ReminderEntity?,
    currency: AppCurrency,
    onDismiss: () -> Unit,
    onSave: (dueMillis: Long, enabled: Boolean, offsetDays: Int, hour: Int, minute: Int) -> Unit
) {
    var dueDateMillis by remember { mutableLongStateOf(initialDueDateMillis) }
    var showDatePicker by remember { mutableStateOf(false) }

    val initialCal = remember(existingReminder) {
        Calendar.getInstance().apply {
            if (existingReminder != null) {
                timeInMillis = existingReminder.dueDateTimeMillis
            } else {
                add(Calendar.MINUTE, 2)
            }
        }
    }
    var enabled by remember { mutableStateOf(true) }
    var offsetDays by remember { mutableIntStateOf(existingReminder?.reminderOffsetDays ?: 0) }
    var hour by remember { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }

    GraphicalFormDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = Icons.Default.NotificationsActive,
        confirmText = stringResource(R.string.common_save),
        onConfirm = { onSave(dueDateMillis, enabled, offsetDays, hour, minute) }
    ) {
        OutlinedButton(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.debt_dialog_due_selected, PersianDateHelper.formatToPersianDate(dueDateMillis, currency.isEnglishDigits)))
        }

        ReminderConfigSection(
            isEnabled = enabled,
            onEnabledChange = { enabled = it },
            offsetDays = offsetDays,
            onOffsetDaysChange = { offsetDays = it },
            selectedHour = hour,
            onHourChange = { hour = it },
            selectedMinute = reminderMinute(minute),
            onMinuteChange = { minute = it },
            title = stringResource(R.string.debt_quick_rem_section),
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

private fun reminderMinute(m: Int): Int = m

private fun computeObligationTriggerMillis(
    dueDateMillis: Long,
    offsetDays: Int,
    hour: Int,
    minute: Int
): Long {
    return AlarmHelper.computeSmartTriggerMillis(
        dueDateMillis = dueDateMillis,
        offsetDays = offsetDays,
        hour = hour,
        minute = minute
    )
}
