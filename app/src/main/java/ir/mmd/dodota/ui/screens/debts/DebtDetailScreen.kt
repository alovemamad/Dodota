package ir.mmd.dodota.ui.screens.debts

import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.AccountEntity
import ir.mmd.dodota.data.model.DebtPaymentEntity
import ir.mmd.dodota.data.model.DebtType
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.DodotaDropdownField
import ir.mmd.dodota.ui.components.DodotaFloatingAddButton
import ir.mmd.dodota.ui.components.DodotaPrintDialog
import ir.mmd.dodota.ui.components.DodotaPrintIconButton
import ir.mmd.dodota.ui.components.DodotaTextField
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.EmptyStateCard
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.GraphicalFormDialog
import ir.mmd.dodota.ui.components.PersianAmountInput
import ir.mmd.dodota.ui.components.PrintDatePreset
import ir.mmd.dodota.ui.components.PrintableSubSection
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.theme.ExpenseRed
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.util.DodotaPrintBuilders
import ir.mmd.dodota.util.DodotaPrintHelper
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.launch

private val DetailCheckGold = Color(0xFFF59E0B)

@Composable
fun DebtDetailScreen(
    debtId: Long,
    repository: DodotaRepository,
    userPreferences: UserPreferences,
    accounts: List<AccountEntity>,
    onBack: () -> Unit
) {
    val debtFlow = remember(debtId) { repository.getDebtFlow(debtId) }
    val debt by debtFlow.collectAsState(initial = null)

    val paymentsFlow = remember(debtId) { repository.getDebtPayments(debtId) }
    val payments by paymentsFlow.collectAsState(initial = emptyList())

    var showPaymentDialog by remember { mutableStateOf(false) }
    var paymentToDelete by remember { mutableStateOf<DebtPaymentEntity?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            DodotaTopBar(
                title = debt?.personOrCompanyName ?: stringResource(R.string.debt_detail_default_title),
                onBackClick = onBack,
                actions = {
                    if (debt != null) {
                        DodotaPrintIconButton(
                            onClick = { showPrintDialog = true },
                            testTag = "debt_detail_print_button"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (debt != null && (debt!!.totalAmount - debt!!.paidAmount) > 0) {
                DodotaFloatingAddButton(
                    onClick = { showPaymentDialog = true },
                    contentDescription = stringResource(R.string.debt_detail_add_cd),
                    modifier = Modifier.navigationBarsPadding()
                )
            }
        }
    ) { paddingValues ->
        if (debt == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            val d = debt!!
            val paidSoFar = d.paidAmount.coerceIn(0L, d.totalAmount)
            val remaining = (d.totalAmount - paidSoFar).coerceAtLeast(0L)
            val isOwe = d.type == DebtType.DEBT_I_OWE
            val isCheck = d.isCheck || d.personOrCompanyName.contains("چک") || d.notes.contains("چک")
            val accentColor = when {
                isCheck -> DetailCheckGold
                isOwe -> ExpenseRed
                else -> IncomeGreen
            }
            val progress = if (d.totalAmount > 0L) (paidSoFar.toFloat() / d.totalAmount.toFloat()).coerceIn(0f, 1f) else 0f
            val percentPaid = (progress * 100).toInt()
            val animatedProgress by animateFloatAsState(
                targetValue = progress,
                animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
                label = "debt_detail_gauge"
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(glassPageContainerColor())
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Iconic Financial Outlook Header Card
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
                                // Circular Gauge
                                Box(
                                    modifier = Modifier.size(84.dp),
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
                                                brush = Brush.linearGradient(colors = listOf(accentColor, IncomeGreen)),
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
                                            text = "${PersianNumberFormatter.formatDigits(percentPaid, userPreferences.currency)}٪",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (percentPaid >= 100) IncomeGreen else accentColor
                                        )
                                        Text(
                                            text = stringResource(R.string.debt_detail_settled_pct),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = dodotaMutedTextColor()
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = accentColor.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                when {
                                                    isCheck -> R.string.debt_detail_badge_check
                                                    isOwe -> R.string.debt_side_owe
                                                    else -> R.string.debt_side_receivable
                                                }
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accentColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = d.personOrCompanyName,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.debt_detail_total_amount, PersianNumberFormatter.formatCurrency(d.totalAmount, userPreferences.currency)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = dodotaMutedTextColor()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Paid So Far vs Remaining Boxes
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = IncomeGreen.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.45f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.Verified,
                                                contentDescription = null,
                                                tint = IncomeGreen,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(if (isOwe) R.string.debt_detail_paid_sofar else R.string.debt_detail_received_sofar),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = IncomeGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = PersianNumberFormatter.formatCurrency(paidSoFar, userPreferences.currency),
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
                                                text = stringResource(R.string.debt_detail_remaining_unsettled),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accentColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = PersianNumberFormatter.formatCurrency(remaining, userPreferences.currency),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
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
                                trackColor = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = stringResource(if (isOwe) R.string.debt_detail_pay_history else R.string.debt_detail_receive_history),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (payments.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = stringResource(if (isOwe) R.string.debt_detail_empty_pay else R.string.debt_detail_empty_receive),
                            description = ""
                        )
                    }
                } else {
                    items(payments, key = { it.id }) { payment ->
                        GlassCard(
                            shape = RoundedCornerShape(16.dp),
                            borderColor = IncomeGreen.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = payment.notes.ifBlank { stringResource(R.string.debt_detail_payment_fallback) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = PersianDateHelper.formatToPersianDate(payment.dateMillis, userPreferences.currency.isEnglishDigits),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = dodotaMutedTextColor()
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = PersianNumberFormatter.formatCurrency(payment.amount, userPreferences.currency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = IncomeGreen
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    IconButton(
                                        onClick = { paymentToDelete = payment },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = stringResource(R.string.debt_detail_delete_payment_cd),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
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

    if (showPaymentDialog && debt != null) {
        val d = debt!!
        val isOwe = d.type == DebtType.DEBT_I_OWE
        val isCheck = d.isCheck || d.personOrCompanyName.contains("چک") || d.notes.contains("چک")
        val activeAccounts = remember(accounts) { accounts.filter { it.isActive }.ifEmpty { accounts } }
        var paymentAmountText by remember(d.id) { mutableStateOf("") }
        var paymentNote by remember(d.id) { mutableStateOf("") }
        var selectedAccId by remember(d.id, activeAccounts) {
            mutableStateOf<Long?>(
                d.accountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                    ?: activeAccounts.firstOrNull()?.id
            )
        }

        GraphicalFormDialog(
            onDismissRequest = { showPaymentDialog = false },
            title = stringResource(
                when {
                    isCheck -> R.string.debt_detail_check_pass_title
                    isOwe -> R.string.debt_quick_pay_title
                    else -> R.string.debt_quick_receive_title
                }
            ),
            icon = Icons.Default.Payments,
            accentColor = IncomeGreen,
            confirmText = stringResource(if (isOwe) R.string.debt_record_pay_btn else R.string.debt_record_receive_btn),
            onConfirm = {
                val amount = PersianNumberFormatter.parseAmount(paymentAmountText)
                if (amount > 0) {
                    coroutineScope.launch {
                        repository.recordDebtPayment(
                            debt = d,
                            amount = amount,
                            accountId = selectedAccId,
                            notes = paymentNote
                        )
                        Toast.makeText(
                            context,
                            context.getString(if (isOwe) R.string.debt_payment_recorded_toast else R.string.debt_receipt_recorded_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                        showPaymentDialog = false
                    }
                } else {
                    Toast.makeText(context, context.getString(R.string.debt_err_valid_amount), Toast.LENGTH_SHORT).show()
                }
            }
        ) {
            PersianAmountInput(
                value = paymentAmountText,
                onValueChange = { paymentAmountText = it },
                currency = userPreferences.currency,
                label = stringResource(if (isOwe) R.string.debt_paid_label else R.string.debt_received_label)
            )
            if (activeAccounts.isNotEmpty()) {
                val selectedAccObj = activeAccounts.firstOrNull { it.id == selectedAccId } ?: activeAccounts.first()
                val accSubTemplate = stringResource(R.string.debt_account_balance_sub)
                DodotaDropdownField(
                    label = stringResource(if (isOwe) R.string.debt_pay_account_label else R.string.debt_receive_account_label),
                    selectedText = "${selectedAccObj.name} (${PersianNumberFormatter.formatCurrency(selectedAccObj.balance, userPreferences.currency)})",
                    items = activeAccounts,
                    itemText = { it.name },
                    itemSubtitle = { accSubTemplate.format(PersianNumberFormatter.formatCurrency(it.balance, userPreferences.currency)) },
                    onItemSelected = { selectedAccId = it.id },
                    leadingIcon = Icons.Default.CreditCard
                )
            }
            DodotaTextField(
                value = paymentNote,
                onValueChange = { paymentNote = it },
                label = stringResource(R.string.common_notes),
                leadingIcon = Icons.Default.Notes,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    paymentToDelete?.let { payment ->
        DodotaAlertDialog(
            onDismissRequest = { paymentToDelete = null },
            title = { Text(stringResource(R.string.debt_detail_delete_payment_title)) },
            text = { Text(stringResource(R.string.debt_detail_delete_payment_confirm, PersianNumberFormatter.formatCurrency(payment.amount, userPreferences.currency))) },
            confirmButton = {
                Button(
                    onClick = {
                        if (debt != null) {
                            coroutineScope.launch {
                                repository.deleteDebtPayment(debt!!, payment)
                                Toast.makeText(context, context.getString(R.string.debt_detail_payment_deleted_toast), Toast.LENGTH_SHORT).show()
                                paymentToDelete = null
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { paymentToDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showPrintDialog && debt != null) {
        val summaryTitle = stringResource(R.string.debt_detail_print_summary)
        val summarySub = stringResource(R.string.debt_detail_print_summary_sub)
        val historyTitle = stringResource(R.string.debt_detail_print_history)
        val historySub = stringResource(R.string.debt_detail_print_history_sub)
        val subSections = remember(summaryTitle, historyTitle) {
            listOf(
                PrintableSubSection("debt_summary", summaryTitle, summarySub),
                PrintableSubSection("payments", historyTitle, historySub)
            )
        }
        DodotaPrintDialog(
            sectionTitle = debt!!.personOrCompanyName,
            userPreferences = userPreferences,
            supportsDateRange = true,
            initialPreset = PrintDatePreset.ALL,
            subSections = subSections,
            countProvider = { key, s, e ->
                fun inRange(ms: Long) = (s == null || ms >= s) && (e == null || ms <= e)
                when (key) {
                    "payments" -> payments.count { inRange(it.dateMillis) }
                    else -> null
                }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                val doc = DodotaPrintBuilders.buildDebtDetailDocument(
                    context = context,
                    payload = payload,
                    debt = debt!!,
                    payments = payments,
                    accounts = accounts,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}
