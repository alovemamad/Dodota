package ir.mmd.dodota.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.*
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.ui.components.CategoryIconView
import ir.mmd.dodota.ui.components.DodotaExpandableSection
import ir.mmd.dodota.ui.components.DodotaPrintDialog
import ir.mmd.dodota.ui.components.DodotaPrintIconButton
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.PrintDatePreset
import ir.mmd.dodota.ui.components.PrintableSubSection
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.components.parseHexColorCached
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassDodotaHome
import ir.mmd.dodota.ui.theme.*
import ir.mmd.dodota.util.DodotaPrintBuilders
import ir.mmd.dodota.util.DodotaPrintHelper
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter

@Composable
fun HomeScreen(
    userPreferences: UserPreferences,
    accounts: List<AccountEntity>,
    allTransactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    upcomingInstallments: List<InstallmentEntity>,
    activeReminders: List<ReminderEntity>,
    netWorth: Long,
    onNavigateToAddTransaction: (type: String) -> Unit,
    onNavigateToAccounts: () -> Unit,
    onNavigateToCardsManager: () -> Unit = {},
    onNavigateToInstallments: () -> Unit,
    onNavigateToReminders: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    onNavigateToGoals: () -> Unit,
    onNavigateToAssets: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToChecklists: () -> Unit,
    onNavigateToChecks: () -> Unit = {},
    onNavigateToBahesab: () -> Unit = {},
    onNavigateToChandRooz: () -> Unit = {},
    onToggleBalanceVisibility: () -> Unit = {},
    debts: List<DebtEntity> = emptyList(),
    installmentPlans: List<InstallmentPlanEntity> = emptyList(),
    allInstallments: List<InstallmentEntity> = emptyList(),
    allBudgets: List<BudgetEntity> = emptyList(),
    goals: List<FinancialGoalEntity> = emptyList(),
    assets: List<AssetEntity> = emptyList(),
    chandRoozRecords: List<ChandRoozRecordEntity> = emptyList()
) {
    val context = LocalContext.current
    var showPrintDialog by remember { mutableStateOf(false) }
    val isBalanceVisible = !userPreferences.isBalanceHidden
    val activeAccounts = remember(accounts) { accounts.filter { it.isActive } }
    val totalBalance = remember(activeAccounts) { activeAccounts.sumOf { it.balance } }
    val glassStyle = LocalDodotaGlassStyle.current

    // Calculate current Persian month income & expense in a single pass
    val currentPersianDate = remember { PersianDateHelper.getCurrentPersianDate() }
    val startOfMonthMillis = remember(currentPersianDate.year, currentPersianDate.month) {
        PersianDateHelper.getStartOfMonthMillis(currentPersianDate.year, currentPersianDate.month)
    }
    val endOfMonthMillis = remember(currentPersianDate.year, currentPersianDate.month) {
        PersianDateHelper.getEndOfMonthMillis(currentPersianDate.year, currentPersianDate.month)
    }
    val formattedToday = remember(userPreferences.currency.isEnglishDigits) {
        PersianDateHelper.getFormattedTodayPersian(userPreferences.currency.isEnglishDigits)
    }

    val (currentMonthIncome, currentMonthExpense) = remember(allTransactions, startOfMonthMillis, endOfMonthMillis) {
        var inc = 0L
        var exp = 0L
        for (tx in allTransactions) {
            if (tx.dateMillis in startOfMonthMillis..endOfMonthMillis) {
                when (tx.type) {
                    TransactionType.INCOME -> inc += tx.amount
                    TransactionType.EXPENSE -> exp += tx.amount
                    TransactionType.TRANSFER -> Unit
                }
            }
        }
        inc to exp
    }

    if (Glass.active) {
        GlassDodotaHome(
            userPreferences = userPreferences,
            activeAccounts = activeAccounts,
            allTransactions = allTransactions,
            totalBalance = totalBalance,
            netWorth = netWorth,
            currentMonthIncome = currentMonthIncome,
            currentMonthExpense = currentMonthExpense,
            formattedToday = formattedToday,
            upcomingInstallmentCount = upcomingInstallments.size,
            activeReminderCount = activeReminders.size,
            onOpenPrintDialog = { showPrintDialog = true },
            onNavigateToAddTransaction = onNavigateToAddTransaction,
            onNavigateToAccounts = onNavigateToAccounts,
            onNavigateToCardsManager = onNavigateToCardsManager,
            onNavigateToInstallments = onNavigateToInstallments,
            onNavigateToReminders = onNavigateToReminders,
            onNavigateToBudgets = onNavigateToBudgets,
            onNavigateToGoals = onNavigateToGoals,
            onNavigateToAssets = onNavigateToAssets,
            onNavigateToCalendar = onNavigateToCalendar,
            onNavigateToChecklists = onNavigateToChecklists,
            onNavigateToChecks = onNavigateToChecks,
            onNavigateToBahesab = onNavigateToBahesab,
            onNavigateToChandRooz = onNavigateToChandRooz,
            onToggleBalanceVisibility = onToggleBalanceVisibility,
        )
    } else {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Soft ambient radial theme glow (no harsh rectangular lines or halos)
        if (glassStyle.isGlassEnabled) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glassStyle.accentGlowColor.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.width * 0.75f
                    ),
                    center = Offset(size.width * 0.5f, 0f),
                    radius = size.width * 0.75f
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Top Header: Brand + Persian Date + Calendar Shortcut
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = if (userPreferences.themeMode == AppThemeMode.VIP_RED) "VIP RED" else "PRO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formattedToday,
                            style = MaterialTheme.typography.bodySmall,
                            color = dodotaMutedTextColor()
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DodotaPrintIconButton(
                            onClick = { showPrintDialog = true },
                            testTag = "home_print_button"
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = glassStyle.cardContainerColor,
                            border = BorderStroke(1.dp, glassStyle.cardBorderColor),
                            modifier = Modifier
                                .size(46.dp)
                                .clickable { onNavigateToCalendar() }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.CalendarMonth,
                                    contentDescription = stringResource(R.string.home_calendar_cd),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // 2. Main VIP Glassmorphic Balance Hero Card
            item {
                val heroGradient = if (userPreferences.themeMode == AppThemeMode.VIP_RED) {
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF4C0815),
                            Color(0xFF22050B),
                            Color(0xFF121218)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                        )
                    )
                }

                val totalMonthlyFlow = (currentMonthIncome + currentMonthExpense).coerceAtLeast(1L)
                val incomeFlowRatio = if (currentMonthIncome + currentMonthExpense > 0L) {
                    (currentMonthIncome.toFloat() / totalMonthlyFlow.toFloat()).coerceIn(0.08f, 0.92f)
                } else 0.5f

                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Transparent,
                    border = BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                Color.White.copy(alpha = 0.2f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            )
                        )
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(heroGradient)
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.12f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.15f, size.height * 0.2f),
                                    radius = size.minDimension * 0.65f
                                ),
                                radius = size.minDimension * 0.65f,
                                center = Offset(size.width * 0.15f, size.height * 0.2f)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        IncomeGreen.copy(alpha = 0.10f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.85f, size.height * 0.85f),
                                    radius = size.minDimension * 0.55f
                                ),
                                radius = size.minDimension * 0.55f,
                                center = Offset(size.width * 0.85f, size.height * 0.85f)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.ShieldMoon,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.home_total_balance_label),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color.White.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.home_active_accounts_count,
                                                PersianNumberFormatter.formatDigits(activeAccounts.size, userPreferences.currency)
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onToggleBalanceVisibility,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f))
                                    ) {
                                        Icon(
                                            imageVector = if (isBalanceVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = stringResource(R.string.home_toggle_balance_cd),
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = if (isBalanceVisible) {
                                    PersianNumberFormatter.formatCurrency(totalBalance, userPreferences.currency)
                                } else "•••••••• ${userPreferences.currency.unitName}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )

                            if (netWorth != totalBalance) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isBalanceVisible) {
                                        stringResource(
                                            R.string.home_net_worth_value,
                                            PersianNumberFormatter.formatCurrency(netWorth, userPreferences.currency)
                                        )
                                    } else stringResource(R.string.home_net_worth_hidden),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Income & Expense Glassmorphic Sub-Pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Monthly Income
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.White.copy(alpha = 0.09f),
                                    border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.4f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(IncomeGreen.copy(alpha = 0.22f))
                                                .border(1.dp, IncomeGreen.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.SouthWest,
                                                contentDescription = null,
                                                tint = IncomeGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.home_month_income),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.78f)
                                            )
                                            Text(
                                                text = if (isBalanceVisible) PersianNumberFormatter.formatNumberWithCommas(currentMonthIncome, userPreferences.currency) else "•••",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = IncomeGreen,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Monthly Expense
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.White.copy(alpha = 0.09f),
                                    border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.4f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ExpenseRed.copy(alpha = 0.22f))
                                                .border(1.dp, ExpenseRed.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.NorthEast,
                                                contentDescription = null,
                                                tint = ExpenseRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.home_month_expense),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.78f)
                                            )
                                            Text(
                                                text = if (isBalanceVisible) PersianNumberFormatter.formatNumberWithCommas(currentMonthExpense, userPreferences.currency) else "•••",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFF6B81),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            if (currentMonthIncome > 0L || currentMonthExpense > 0L) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.White.copy(alpha = 0.12f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(incomeFlowRatio)
                                            .fillMaxHeight()
                                            .background(IncomeGreen)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .weight((1f - incomeFlowRatio).coerceAtLeast(0.08f))
                                            .fillMaxHeight()
                                            .background(Color(0xFFFF6B81))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Quick Action Glass Buttons
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionButton(
                        title = stringResource(R.string.home_quick_income),
                        icon = Icons.Default.AddCard,
                        color = IncomeGreen,
                        onClick = { onNavigateToAddTransaction("INCOME") },
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionButton(
                        title = stringResource(R.string.home_quick_expense),
                        icon = Icons.Default.LocalMall,
                        color = ExpenseRed,
                        onClick = { onNavigateToAddTransaction("EXPENSE") },
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionButton(
                        title = stringResource(R.string.home_quick_cards),
                        icon = Icons.Default.CreditCard,
                        color = MaterialTheme.colorScheme.primary,
                        onClick = onNavigateToCardsManager,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. Accounts Horizontal Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_my_accounts),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    TextButton(onClick = onNavigateToAccounts) {
                        Text(stringResource(R.string.home_manage_accounts), fontWeight = FontWeight.Bold)
                    }
                }

                if (activeAccounts.isEmpty()) {
                    GlassCard(
                        onClick = onNavigateToAccounts,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(stringResource(R.string.home_add_account))
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(activeAccounts, key = { it.id }) { account ->
                            val resolvedBank = remember(account.bankName, account.cardNumber) {
                                ir.mmd.dodota.ui.screens.accounts.IranianBanksCatalog.resolveBank(
                                    account.bankName,
                                    account.cardNumber
                                )
                            }
                            val fallbackPrimary = MaterialTheme.colorScheme.primary
                            val accColor = resolvedBank?.primaryColor ?: remember(account.colorHex, fallbackPrimary) {
                                parseHexColorCached(account.colorHex, fallbackPrimary)
                            }

                            GlassCard(
                                shape = RoundedCornerShape(22.dp),
                                borderColor = accColor.copy(alpha = 0.5f),
                                onClick = onNavigateToAccounts,
                                modifier = Modifier.width(215.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (resolvedBank != null) {
                                            ir.mmd.dodota.ui.screens.accounts.IranianBankLogoBadge(
                                                bankInfo = resolvedBank,
                                                size = 38.dp
                                            )
                                        } else {
                                            CategoryIconView(
                                                iconName = account.iconName,
                                                colorHex = account.colorHex,
                                                size = 38.dp
                                            )
                                        }
                                        Text(
                                            text = stringResource(account.type.titleRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = dodotaMutedTextColor()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = account.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (account.bankName.isNotBlank()) {
                                        Text(
                                            text = account.bankName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = dodotaMutedTextColor(),
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (isBalanceVisible) {
                                            PersianNumberFormatter.formatCurrency(account.balance, userPreferences.currency)
                                        } else "••••••",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Financial Tools Grid (Item 28: Recent Transactions removed from Home; Item 29: Collapsible Section without subtitle)
            item {
                val primaryTone = MaterialTheme.colorScheme.primary
                val secondaryTone = MaterialTheme.colorScheme.secondary
                DodotaExpandableSection(
                    title = stringResource(R.string.home_tools_section),
                    subtitle = null,
                    icon = Icons.Default.DashboardCustomize,
                    initiallyExpanded = true
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ToolChip(
                                title = stringResource(R.string.tool_installments_short),
                                icon = Icons.Default.EventRepeat,
                                color = primaryTone,
                                onClick = onNavigateToInstallments,
                                modifier = Modifier.weight(1f)
                            )
                            ToolChip(
                                title = stringResource(R.string.tool_checks_short),
                                icon = Icons.Default.FactCheck,
                                color = secondaryTone,
                                onClick = onNavigateToChecks,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ToolChip(
                                title = stringResource(R.string.tool_goals_short),
                                icon = Icons.Default.Savings,
                                color = primaryTone,
                                onClick = onNavigateToGoals,
                                modifier = Modifier.weight(1f)
                            )
                            ToolChip(
                                title = stringResource(R.string.tool_checklists_short),
                                icon = Icons.Default.Checklist,
                                color = secondaryTone,
                                onClick = onNavigateToChecklists,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ToolChip(
                                title = stringResource(R.string.tool_budgets_short),
                                icon = Icons.Default.PieChart,
                                color = primaryTone,
                                onClick = onNavigateToBudgets,
                                modifier = Modifier.weight(1f)
                            )
                            ToolChip(
                                title = stringResource(R.string.tool_assets_short),
                                icon = Icons.Default.Diamond,
                                color = secondaryTone,
                                onClick = onNavigateToAssets,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ToolChip(
                                title = stringResource(R.string.tool_reminders_short),
                                icon = Icons.Default.NotificationsActive,
                                color = primaryTone,
                                onClick = onNavigateToReminders,
                                modifier = Modifier.weight(1f)
                            )
                            ToolChip(
                                title = stringResource(R.string.tool_bahesab_short),
                                icon = Icons.Default.Calculate,
                                color = secondaryTone,
                                onClick = onNavigateToBahesab,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (userPreferences.isChichiPlusEnabled) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ToolChip(
                                    title = stringResource(R.string.tool_chandrooz_short),
                                    icon = Icons.Default.DateRange,
                                    color = primaryTone,
                                    onClick = onNavigateToChandRooz,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showPrintDialog) {
        val homeSubSections = remember(context) {
            listOf(
                PrintableSubSection("accounts", context.getString(R.string.home_print_sec_accounts), context.getString(R.string.home_print_sec_accounts_sub)),
                PrintableSubSection("transactions", context.getString(R.string.home_print_sec_transactions), context.getString(R.string.home_print_sec_transactions_sub)),
                PrintableSubSection("debts", context.getString(R.string.home_print_sec_debts), context.getString(R.string.home_print_sec_debts_sub), defaultSelected = false),
                PrintableSubSection("checks", context.getString(R.string.home_print_sec_checks), context.getString(R.string.home_print_sec_checks_sub), defaultSelected = false),
                PrintableSubSection("installments", context.getString(R.string.home_print_sec_installments), context.getString(R.string.home_print_sec_installments_sub), defaultSelected = false),
                PrintableSubSection("budgets", context.getString(R.string.home_print_sec_budgets), context.getString(R.string.home_print_sec_budgets_sub), defaultSelected = false),
                PrintableSubSection("goals", context.getString(R.string.home_print_sec_goals), context.getString(R.string.home_print_sec_goals_sub), defaultSelected = false),
                PrintableSubSection("assets", context.getString(R.string.home_print_sec_assets), context.getString(R.string.home_print_sec_assets_sub), defaultSelected = false),
                PrintableSubSection("chandrooz", context.getString(R.string.home_print_sec_chandrooz), context.getString(R.string.home_print_sec_chandrooz_sub), defaultSelected = false)
            )
        }
        DodotaPrintDialog(
            sectionTitle = stringResource(R.string.home_print_title),
            userPreferences = userPreferences,
            supportsDateRange = true,
            initialPreset = PrintDatePreset.THIS_MONTH,
            subSections = homeSubSections,
            countProvider = { key, s, e ->
                fun inRange(ms: Long) = (s == null || ms >= s) && (e == null || ms <= e)
                when (key) {
                    "accounts" -> activeAccounts.size
                    "transactions" -> allTransactions.count { inRange(it.dateMillis) }
                    "debts" -> debts.count { !(it.isCheck || it.personOrCompanyName.contains("چک") || it.notes.contains("چک")) && inRange(it.dueDateMillis ?: it.startDateMillis) }
                    "checks" -> debts.count { (it.isCheck || it.personOrCompanyName.contains("چک") || it.notes.contains("چک")) && inRange(it.dueDateMillis ?: it.startDateMillis) }
                    "installments" -> allInstallments.count { inRange(it.dueDateMillis) }
                    "budgets" -> allBudgets.size
                    "goals" -> goals.size
                    "assets" -> assets.size
                    "chandrooz" -> chandRoozRecords.count { inRange(it.startDateMillis) || inRange(it.endDateMillis) }
                    else -> null
                }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                val doc = DodotaPrintBuilders.buildHomeMasterDocument(
                    context = context,
                    payload = payload,
                    accounts = accounts,
                    transactions = allTransactions,
                    categories = categories,
                    debts = debts,
                    installmentPlans = installmentPlans,
                    allInstallments = allInstallments,
                    budgets = allBudgets,
                    goals = goals,
                    assets = assets,
                    netWorth = netWorth,
                    chandRoozRecords = chandRoozRecords,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}

@Composable
private fun QuickActionButton(
    title: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassStyle = LocalDodotaGlassStyle.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = glassStyle.cardContainerColor,
        border = BorderStroke(1.dp, color.copy(alpha = 0.42f)),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            color.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    )
                )
                .padding(vertical = 14.dp, horizontal = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(color.copy(alpha = 0.20f))
                    .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = color,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ToolChip(
    title: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glassStyle = LocalDodotaGlassStyle.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = glassStyle.cardContainerColor,
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(color.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
