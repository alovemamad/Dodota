package ir.mmd.dodota.ui.screens.installments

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.AccountEntity
import ir.mmd.dodota.data.model.InstallmentEntity
import ir.mmd.dodota.data.model.ReminderTargetType
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.DodotaPrintDialog
import ir.mmd.dodota.ui.components.DodotaPrintIconButton
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.DodotaTopBarActionButton
import ir.mmd.dodota.ui.components.ExactAlarmPermissionDialog
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.GraphicalFormDialog
import ir.mmd.dodota.ui.components.PastReminderTimeDialog
import ir.mmd.dodota.ui.components.PersianAmountInput
import ir.mmd.dodota.ui.components.PersianDatePickerDialog
import ir.mmd.dodota.ui.components.PrintDatePreset
import ir.mmd.dodota.ui.components.PrintableSubSection
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassSwitch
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

@Composable
fun InstallmentDetailScreen(
    planId: Long,
    repository: DodotaRepository,
    userPreferences: UserPreferences,
    accounts: List<AccountEntity>,
    onBack: () -> Unit
) {
    val planFlow = remember(planId) { repository.getInstallmentPlanFlow(planId) }
    val plan by planFlow.collectAsState(initial = null)

    val installmentsFlow = remember(planId) { repository.getInstallmentsForPlan(planId) }
    val installments by installmentsFlow.collectAsState(initial = emptyList())

    val allRemindersFlow = remember { repository.allReminders }
    val allReminders by allRemindersFlow.collectAsState(initial = emptyList())
    val existingReminder = remember(allReminders, planId) {
        allReminders.firstOrNull { it.targetType == ReminderTargetType.INSTALLMENT && it.targetId == planId }
    }

    var showEditPlanDialog by remember { mutableStateOf(false) }
    var showDeletePlanDialog by remember { mutableStateOf(false) }
    var installmentToEdit by remember { mutableStateOf<InstallmentEntity?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val accentColor = MaterialTheme.colorScheme.primary
    val accentLight = MaterialTheme.colorScheme.secondary

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            DodotaTopBar(
                title = plan?.title ?: stringResource(R.string.inst_detail_default_title),
                onBackClick = onBack,
                actions = {
                    if (plan != null) {
                        DodotaPrintIconButton(
                            onClick = { showPrintDialog = true },
                            testTag = "installment_detail_print_button"
                        )
                        DodotaTopBarActionButton(
                            icon = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.inst_detail_edit_cd),
                            onClick = { showEditPlanDialog = true },
                            tint = MaterialTheme.colorScheme.primary
                        )
                        DodotaTopBarActionButton(
                            icon = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.inst_detail_delete_cd),
                            onClick = { showDeletePlanDialog = true },
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        if (plan == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            val p = plan!!
            val paidCount = if (installments.isNotEmpty()) installments.count { it.isPaid } else p.paidInstallments
            val totalCount = p.numberOfInstallments.coerceAtLeast(1)
            val progress = (paidCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
            val percentPaid = (progress * 100).toInt()

            val paidSoFarAmount = if (installments.isNotEmpty()) {
                installments.filter { it.isPaid }.sumOf { it.amount }
            } else {
                paidCount * p.installmentAmount
            }
            val totalPlanAmount = if (installments.isNotEmpty()) {
                installments.sumOf { it.amount }
            } else {
                totalCount * p.installmentAmount
            }
            val remainingAmount = (totalPlanAmount - paidSoFarAmount).coerceAtLeast(0L)

            val endDateMillis = installments.maxByOrNull { it.installmentIndex }?.dueDateMillis
                ?: PersianDateHelper.addMonthsToPersianDate(
                    startYear = PersianDateHelper.fromMillis(p.startDateMillis).year,
                    startMonth = PersianDateHelper.fromMillis(p.startDateMillis).month,
                    dayOfMonth = p.dueDayOfMonth,
                    monthsToAdd = (p.numberOfInstallments - 1).coerceAtLeast(0)
                )

            val animatedProgress by animateFloatAsState(
                targetValue = progress,
                animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
                label = "detail_gauge"
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(glassPageContainerColor())
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 50.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Iconic Graphical Outlook Header Card
                item {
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
                                                accentColor.copy(alpha = 0.16f),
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
                                // Circular Gauge Ring
                                Box(
                                    modifier = Modifier.size(86.dp),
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
                                        if (animatedProgress > 0.01f) {
                                            drawArc(
                                                brush = Brush.linearGradient(
                                                    colors = listOf(accentColor, accentLight, IncomeGreen)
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
                                            text = "${PersianNumberFormatter.formatDigits(percentPaid)}٪",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (percentPaid >= 100) IncomeGreen else accentColor
                                        )
                                        Text(
                                            text = stringResource(R.string.debt_paid_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = dodotaMutedTextColor()
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.inst_detail_creditor, p.creditorOrCompany.ifBlank { stringResource(R.string.inst_detail_creditor_unknown) }),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = dodotaMutedTextColor()
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = accentColor.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                                        ) {
                                            Text(
                                                text = stringResource(R.string.inst_detail_passed_of, PersianNumberFormatter.formatDigits(paidCount), PersianNumberFormatter.formatDigits(totalCount)),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = accentColor,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }

                                        val overdueCount = installments.count { !it.isPaid && it.dueDateMillis < System.currentTimeMillis() }
                                        if (overdueCount > 0) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = ExpenseRed.copy(alpha = 0.16f),
                                                border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.55f))
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.inst_detail_overdue_badge, PersianNumberFormatter.formatDigits(overdueCount)),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = ExpenseRed,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Total Loan Amount & Per-Installment Amount Row
                            val displayLoanTotal = if (p.totalLoanAmount > 0L) p.totalLoanAmount else totalPlanAmount
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.inst_detail_total_loan_colon),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = dodotaMutedTextColor(),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = PersianNumberFormatter.formatCurrency(displayLoanTotal, userPreferences.currency),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accentColor
                                        )
                                    }
                                    val hasVariableAmounts = installments.map { it.amount }.distinct().size > 1
                                    Text(
                                        text = if (hasVariableAmounts) {
                                            stringResource(R.string.inst_per_installment_varying, PersianNumberFormatter.formatCurrency(p.installmentAmount, userPreferences.currency))
                                        } else {
                                            stringResource(R.string.inst_per_installment, PersianNumberFormatter.formatCurrency(p.installmentAmount, userPreferences.currency))
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = dodotaMutedTextColor(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Paid So Far vs Remaining Outlook Boxes - کاملاً متناسب و هم‌اندازه
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = IncomeGreen.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.Verified,
                                                contentDescription = null,
                                                tint = IncomeGreen,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(R.string.debt_paid_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = IncomeGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = PersianNumberFormatter.formatCurrency(paidSoFarAmount, userPreferences.currency),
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
                                    color = accentColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.HourglassBottom,
                                                contentDescription = null,
                                                tint = accentColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(R.string.inst_detail_remaining_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accentColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = PersianNumberFormatter.formatCurrency(remainingAmount, userPreferences.currency),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Start ➔ End Date Roadmap
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.inst_detail_start_date, PersianDateHelper.formatToPersianDate(p.startDateMillis, userPreferences.currency.isEnglishDigits)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IncomeGreen,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.inst_detail_end_date, PersianDateHelper.formatToPersianDate(endDateMillis, userPreferences.currency.isEnglishDigits)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            if (p.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = p.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = dodotaMutedTextColor(),
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            if (installments.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                val maxSeg = installments.size.coerceAtMost(24)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    installments.take(maxSeg).forEach { inst ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(
                                                    if (inst.isPaid) IncomeGreen
                                                    else accentColor.copy(alpha = 0.25f)
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.inst_detail_table_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                items(installments, key = { it.id }) { inst ->
                    val now = System.currentTimeMillis()
                    val isOverdue = !inst.isPaid && inst.dueDateMillis < now

                    val toggleInstallmentPayment = {
                        coroutineScope.launch {
                            if (inst.isPaid) {
                                repository.unpayInstallment(p, inst)
                                Toast.makeText(context, context.getString(R.string.inst_detail_unpaid_toast), Toast.LENGTH_SHORT).show()
                            } else {
                                repository.payInstallment(
                                    plan = p,
                                    installment = inst,
                                    accountId = p.accountId ?: accounts.firstOrNull { it.isActive }?.id ?: accounts.firstOrNull()?.id
                                )
                                Toast.makeText(context, context.getString(R.string.inst_paid_toast, PersianNumberFormatter.formatDigits(inst.installmentIndex)), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        borderColor = when {
                            inst.isPaid -> IncomeGreen.copy(alpha = 0.65f)
                            isOverdue -> ExpenseRed.copy(alpha = 0.85f)
                            else -> accentColor.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { toggleInstallmentPayment() }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    when {
                                        inst.isPaid -> Brush.horizontalGradient(
                                            colors = listOf(IncomeGreen.copy(alpha = 0.14f), Color.Transparent)
                                        )
                                        isOverdue -> Brush.horizontalGradient(
                                            colors = listOf(ExpenseRed.copy(alpha = 0.12f), Color.Transparent)
                                        )
                                        else -> Brush.horizontalGradient(
                                            colors = listOf(accentColor.copy(alpha = 0.06f), Color.Transparent)
                                        )
                                    }
                                )
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                // Graphical dual-ring check avatar
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            when {
                                                inst.isPaid -> Brush.linearGradient(
                                                    colors = listOf(IncomeGreen, IncomeGreen.copy(alpha = 0.75f))
                                                )
                                                isOverdue -> Brush.linearGradient(
                                                    colors = listOf(ExpenseRed.copy(alpha = 0.25f), ExpenseRed.copy(alpha = 0.12f))
                                                )
                                                else -> Brush.linearGradient(
                                                    colors = listOf(accentColor.copy(alpha = 0.18f), accentColor.copy(alpha = 0.08f))
                                                )
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (inst.isPaid) {
                                        Icon(
                                            Icons.Default.TaskAlt,
                                            contentDescription = stringResource(R.string.debt_paid_label),
                                            tint = Color.Black,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    } else if (isOverdue) {
                                        Icon(
                                            Icons.Default.PriorityHigh,
                                            contentDescription = stringResource(R.string.inst_detail_tick_overdue),
                                            tint = ExpenseRed,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    } else {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = PersianNumberFormatter.formatDigits(inst.installmentIndex),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = accentColor
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    Text(
                                        text = stringResource(R.string.inst_installment_no_of, PersianNumberFormatter.formatDigits(inst.installmentIndex), PersianNumberFormatter.formatDigits(p.numberOfInstallments)),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        textDecoration = if (inst.isPaid) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (inst.isPaid) dodotaMutedTextColor() else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Outlined.CalendarMonth,
                                            contentDescription = null,
                                            tint = if (isOverdue) ExpenseRed.copy(alpha = 0.8f) else dodotaMutedTextColor(),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.inst_due_dated, PersianDateHelper.formatToPersianDate(inst.dueDateMillis, userPreferences.currency.isEnglishDigits)),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isOverdue) ExpenseRed.copy(alpha = 0.85f) else dodotaMutedTextColor()
                                        )
                                    }
                                    if (isOverdue) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = ExpenseRed,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(R.string.inst_detail_tick_overdue),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = ExpenseRed
                                            )
                                        }
                                    }
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = PersianNumberFormatter.formatCurrency(inst.amount, userPreferences.currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = when {
                                        inst.isPaid -> IncomeGreen
                                        isOverdue -> ExpenseRed
                                        else -> accentColor
                                    }
                                )

                                // Graphical Check / Tick Pill Button + Individual Edit Icon
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    IconButton(
                                        onClick = { installmentToEdit = inst },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.inst_detail_edit_single_cd),
                                            tint = dodotaMutedTextColor(),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = when {
                                            inst.isPaid -> IncomeGreen
                                            isOverdue -> ExpenseRed.copy(alpha = 0.16f)
                                            else -> accentColor.copy(alpha = 0.14f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            when {
                                                inst.isPaid -> IncomeGreen
                                                isOverdue -> ExpenseRed.copy(alpha = 0.65f)
                                                else -> accentColor.copy(alpha = 0.55f)
                                            }
                                        ),
                                        modifier = Modifier.clickable { toggleInstallmentPayment() }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    inst.isPaid -> Icons.Default.CheckCircle
                                                    isOverdue -> Icons.Default.WarningAmber
                                                    else -> Icons.Default.RadioButtonUnchecked
                                                },
                                                contentDescription = null,
                                                tint = when {
                                                    inst.isPaid -> Color.Black
                                                    isOverdue -> ExpenseRed
                                                    else -> accentColor
                                                },
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = when {
                                                    inst.isPaid -> stringResource(R.string.inst_detail_tick_done)
                                                    isOverdue -> stringResource(R.string.inst_detail_tick_overdue)
                                                    else -> stringResource(R.string.inst_detail_tick_todo)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = when {
                                                    inst.isPaid -> Color.Black
                                                    isOverdue -> ExpenseRed
                                                    else -> accentColor
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            var pendingPastDetailSave by remember { mutableStateOf<((Long) -> Unit)?>(null) }
            var showExactAlarmDialog by remember { mutableStateOf(false) }

            if (showEditPlanDialog) {
                EditInstallmentPlanDialog(
                    plan = p,
                    currency = userPreferences.currency,
                    accounts = accounts,
                    existingReminder = existingReminder,
                    onDismiss = { showEditPlanDialog = false },
                    onSave = { updatedPlan, enableReminder, offsetDays, reminderHour, reminderMinute ->
                        val needsReminder = enableReminder && !updatedPlan.isCompleted && updatedPlan.paidInstallments < updatedPlan.numberOfInstallments

                        val performSave: (Long?) -> Unit = { resolvedTriggerMillis ->
                            coroutineScope.launch {
                                repository.updateInstallmentPlan(updatedPlan)
                                if (needsReminder && resolvedTriggerMillis != null) {
                                    val remTitle = context.getString(R.string.inst_rem_title, updatedPlan.title)
                                    val remDesc = context.getString(R.string.inst_rem_desc_each, PersianNumberFormatter.formatCurrency(updatedPlan.installmentAmount, userPreferences.currency))
                                    val remId = repository.syncTargetReminder(
                                        targetType = ReminderTargetType.INSTALLMENT,
                                        targetId = updatedPlan.id,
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
                                                Log.e("InstallmentDetail", "Installment alarm schedule failed: ${result.reason}", result.throwable)
                                                Toast.makeText(context, context.getString(R.string.inst_alarm_err_toast), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                } else {
                                    repository.removeTargetReminders(ReminderTargetType.INSTALLMENT, updatedPlan.id)
                                }
                                Toast.makeText(context, context.getString(R.string.inst_plan_updated_toast), Toast.LENGTH_SHORT).show()
                                showEditPlanDialog = false
                            }
                        }

                        if (needsReminder) {
                            val basePersianDate = PersianDateHelper.fromMillis(updatedPlan.startDateMillis)
                            val nextUnpaidDueMillis = PersianDateHelper.addMonthsToPersianDate(
                                startYear = basePersianDate.year,
                                startMonth = basePersianDate.month,
                                dayOfMonth = updatedPlan.dueDayOfMonth,
                                monthsToAdd = updatedPlan.paidInstallments
                            )
                            val eval = AlarmHelper.evaluateTriggerTime(nextUnpaidDueMillis, offsetDays, reminderHour, reminderMinute)
                            if (eval.isInPast) {
                                pendingPastDetailSave = { immediateMs -> performSave(immediateMs) }
                            } else {
                                performSave(eval.triggerMillis)
                            }
                        } else {
                            performSave(null)
                        }
                    }
                )
            }

            pendingPastDetailSave?.let { onConfirmImmediate ->
                PastReminderTimeDialog(
                    onConfirmImmediate = {
                        val action = onConfirmImmediate
                        pendingPastDetailSave = null
                        action(System.currentTimeMillis() + 3_000L)
                    },
                    onChooseAnotherTime = { pendingPastDetailSave = null },
                    onDismiss = { pendingPastDetailSave = null }
                )
            }

            if (showExactAlarmDialog) {
                ExactAlarmPermissionDialog(
                    onOpenSettings = { AlarmHelper.openExactAlarmSettings(context) },
                    onDismiss = { showExactAlarmDialog = false }
                )
            }

            if (showDeletePlanDialog) {
                DodotaAlertDialog(
                    onDismissRequest = { showDeletePlanDialog = false },
                    title = { Text(stringResource(R.string.inst_delete_title)) },
                    text = { Text(stringResource(R.string.inst_delete_confirm, p.title)) },
                    confirmButton = {
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    repository.deleteInstallmentPlan(p)
                                    Toast.makeText(context, context.getString(R.string.inst_deleted_toast), Toast.LENGTH_SHORT).show()
                                    showDeletePlanDialog = false
                                    onBack()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.common_delete))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeletePlanDialog = false }) {
                            Text(stringResource(R.string.common_cancel))
                        }
                    }
                )
            }

            installmentToEdit?.let { item ->
                EditSingleInstallmentDialog(
                    installment = item,
                    totalCount = p.numberOfInstallments,
                    currency = userPreferences.currency,
                    onDismiss = { installmentToEdit = null },
                    onSave = { updatedItem ->
                        coroutineScope.launch {
                            repository.updateSingleInstallmentAndSyncPlan(p, updatedItem)
                            Toast.makeText(context, context.getString(R.string.inst_detail_single_updated_toast), Toast.LENGTH_SHORT).show()
                            installmentToEdit = null
                        }
                    }
                )
            }
        }
    }

    if (showPrintDialog && plan != null) {
        val subSections = remember {
            listOf(
                PrintableSubSection("plan_info", context.getString(R.string.inst_detail_print_info), context.getString(R.string.inst_detail_print_info_sub)),
                PrintableSubSection("unpaid", context.getString(R.string.inst_print_unpaid), context.getString(R.string.inst_detail_print_unpaid_sub)),
                PrintableSubSection("paid", context.getString(R.string.inst_print_paid), context.getString(R.string.inst_print_paid_sub))
            )
        }
        DodotaPrintDialog(
            sectionTitle = plan!!.title,
            userPreferences = userPreferences,
            supportsDateRange = true,
            initialPreset = PrintDatePreset.ALL,
            subSections = subSections,
            showNotesToggle = false,
            countProvider = { key, s, e ->
                fun inRange(ms: Long) = (s == null || ms >= s) && (e == null || ms <= e)
                when (key) {
                    "unpaid" -> installments.count { !it.isPaid && inRange(it.dueDateMillis) }
                    "paid" -> installments.count { it.isPaid && inRange(it.dueDateMillis) }
                    else -> null
                }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                showPrintDialog = false
                val doc = DodotaPrintBuilders.buildInstallmentDetailDocument(
                    context = context,
                    payload = payload,
                    plan = plan!!,
                    installments = installments,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}

@Composable
private fun EditSingleInstallmentDialog(
    installment: InstallmentEntity,
    totalCount: Int,
    currency: ir.mmd.dodota.data.model.AppCurrency,
    onDismiss: () -> Unit,
    onSave: (InstallmentEntity) -> Unit
) {
    var amountText by remember(installment.id) { mutableStateOf(installment.amount.toString()) }
    var dueDateMillis by remember(installment.id) { mutableLongStateOf(installment.dueDateMillis) }
    var isPaid by remember(installment.id) { mutableStateOf(installment.isPaid) }
    var showDatePicker by remember { mutableStateOf(false) }

    GraphicalFormDialog(
        title = stringResource(
            R.string.inst_detail_edit_single_title,
            PersianNumberFormatter.formatDigits(installment.installmentIndex, currency),
            PersianNumberFormatter.formatDigits(totalCount, currency)
        ),
        icon = Icons.Outlined.Edit,
        confirmText = stringResource(R.string.common_save),
        onConfirm = {
            val newAmount = PersianNumberFormatter.parseAmount(amountText).let {
                if (it > 0L) it else installment.amount
            }
            onSave(
                installment.copy(
                    amount = newAmount,
                    dueDateMillis = dueDateMillis,
                    isPaid = isPaid,
                    paidDateMillis = if (isPaid) (installment.paidDateMillis ?: System.currentTimeMillis()) else null
                )
            )
        },
        onDismiss = onDismiss
    ) {
        PersianAmountInput(
            value = amountText,
            onValueChange = { amountText = it },
            currency = currency,
            label = stringResource(R.string.inst_detail_single_amount)
        )
        OutlinedButton(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.inst_detail_single_due, PersianDateHelper.formatToPersianDate(dueDateMillis, currency.isEnglishDigits)))
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.inst_detail_single_paid_toggle),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                if (Glass.active) {
                    GlassSwitch(
                        checked = isPaid,
                        onCheckedChange = { isPaid = it }
                    )
                } else {
                    Switch(
                        checked = isPaid,
                        onCheckedChange = { isPaid = it }
                    )
                }
            }
        }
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
