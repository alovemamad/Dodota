package ir.mmd.dodota.ui.screens.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.annotation.StringRes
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
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.DodotaDatePeriod
import ir.mmd.dodota.ui.components.DodotaExpandableSelector
import ir.mmd.dodota.ui.components.DodotaFloatingAddButton
import ir.mmd.dodota.ui.components.DodotaMonthPeriodBar
import ir.mmd.dodota.ui.components.DodotaMonthPickerDialog
import ir.mmd.dodota.ui.components.DodotaPrintDialog
import ir.mmd.dodota.ui.components.DodotaPrintIconButton
import ir.mmd.dodota.ui.components.DodotaTextField
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.DodotaTopBarActionButton
import ir.mmd.dodota.ui.components.EmptyStateCard
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.PrintDatePreset
import ir.mmd.dodota.ui.components.PrintableSubSection
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassChip
import ir.mmd.dodota.ui.glass.LocalGlassSearch
import ir.mmd.dodota.ui.glass.glassBottomExtraPadding
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.theme.ExpenseRed
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.ui.theme.TransferBlue
import ir.mmd.dodota.util.DodotaPrintBuilders
import ir.mmd.dodota.util.DodotaPrintHelper
import ir.mmd.dodota.util.NaturalLanguageQueryParser
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter

enum class TransactionSortOrder(@StringRes val titleRes: Int) {
    NEWEST(R.string.tx_sort_newest),
    OLDEST(R.string.tx_sort_oldest),
    HIGHEST_AMOUNT(R.string.tx_sort_highest),
    LOWEST_AMOUNT(R.string.tx_sort_lowest)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    userPreferences: UserPreferences,
    transactions: List<TransactionEntity>,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    onNavigateToAdd: (TransactionType) -> Unit,
    onNavigateToEdit: (Long) -> Unit,
    onDeleteToTrash: (TransactionEntity) -> Unit
) {
    val currentPDate = remember { PersianDateHelper.getCurrentPersianDate() }
    var selectedDatePeriod by remember {
        mutableStateOf<DodotaDatePeriod>(DodotaDatePeriod.Month(currentPDate.year, currentPDate.month))
    }
    var showMonthPickerDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var sortOrder by remember { mutableStateOf(TransactionSortOrder.NEWEST) }
    var showSortAndFilterDialog by remember { mutableStateOf(false) }
    var showPrintDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val glassSearch = LocalGlassSearch.current
    var wasGlassSearchActive by remember { mutableStateOf(false) }
    LaunchedEffect(glassSearch?.active, glassSearch?.query) {
        if (glassSearch != null) {
            if (glassSearch.active) {
                searchQuery = glassSearch.query
                wasGlassSearchActive = true
            } else if (wasGlassSearchActive) {
                searchQuery = ""
                wasGlassSearchActive = false
            }
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val glassExtraBottom = glassBottomExtraPadding()
    val effectiveBottomInset = if (glassExtraBottom > 0.dp) glassExtraBottom + navBottom else 0.dp

    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    val parsedNlpQuery = remember(searchQuery) {
        NaturalLanguageQueryParser.parse(searchQuery)
    }

    val activeDateRange = remember(selectedDatePeriod, currentPDate.year, currentPDate.month) {
        selectedDatePeriod.toRangeMillis(currentPDate.year, currentPDate.month)
    }

    val filteredTransactions = remember(
        transactions,
        activeDateRange,
        parsedNlpQuery,
        selectedTypeFilter,
        selectedAccountId,
        selectedCategoryId,
        sortOrder,
        categoryMap,
        accountMap
    ) {
        val base = transactions.filter { tx ->
            val cat = tx.categoryId?.let { categoryMap[it] }
            val acc = accountMap[tx.accountId]

            val matchesDate = activeDateRange == null || tx.dateMillis in activeDateRange
            val matchesSearch = NaturalLanguageQueryParser.matches(
                tx = tx,
                category = cat,
                accountName = acc?.name,
                parsed = parsedNlpQuery
            )

            val matchesType = selectedTypeFilter == null || tx.type == selectedTypeFilter
            val matchesAccount = selectedAccountId == null || tx.accountId == selectedAccountId || tx.targetAccountId == selectedAccountId
            val matchesCategory = selectedCategoryId == null || tx.categoryId == selectedCategoryId

            matchesDate && matchesSearch && matchesType && matchesAccount && matchesCategory
        }

        // Pinned items always stay on top, then sort by chosen order
        val comparator = when (sortOrder) {
            TransactionSortOrder.NEWEST -> compareByDescending<TransactionEntity> { it.isPinned }.thenByDescending { it.dateMillis }
            TransactionSortOrder.OLDEST -> compareByDescending<TransactionEntity> { it.isPinned }.thenBy { it.dateMillis }
            TransactionSortOrder.HIGHEST_AMOUNT -> compareByDescending<TransactionEntity> { it.isPinned }.thenByDescending { it.amount }
            TransactionSortOrder.LOWEST_AMOUNT -> compareByDescending<TransactionEntity> { it.isPinned }.thenBy { it.amount }
        }
        base.sortedWith(comparator)
    }

    val hasActiveFilterOrSort = selectedTypeFilter != null ||
            selectedAccountId != null ||
            selectedCategoryId != null ||
            selectedDatePeriod != DodotaDatePeriod.Month(currentPDate.year, currentPDate.month) ||
            sortOrder != TransactionSortOrder.NEWEST

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.nav_transactions),
                actions = {
                    DodotaPrintIconButton(
                        onClick = { showPrintDialog = true },
                        testTag = "transactions_print_button"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    DodotaTopBarActionButton(
                        icon = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = stringResource(R.string.tx_sort_filter_cd),
                        onClick = { showSortAndFilterDialog = true },
                        hasBadge = hasActiveFilterOrSort,
                        tint = if (hasActiveFilterOrSort) MaterialTheme.colorScheme.primary else null,
                        modifier = Modifier.testTag("sort_filter_button")
                    )
                }
            )
        },
        floatingActionButton = {
            DodotaFloatingAddButton(
                onClick = { onNavigateToAdd(selectedTypeFilter ?: TransactionType.EXPENSE) },
                contentDescription = stringResource(R.string.tx_add_cd),
                modifier = Modifier
                    .padding(bottom = effectiveBottomInset)
                    .testTag("add_transaction_fab")
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Smart Search Box (hidden while Glass floating SearchCapsule is active to avoid duplicate inputs)
            if (glassSearch == null || !glassSearch.active) {
                DodotaTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = stringResource(R.string.tx_search_label),
                    leadingIcon = Icons.Outlined.Search,
                    trailingContent = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.tx_clear_cd))
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Month / Period Selector Bar
            DodotaMonthPeriodBar(
                period = selectedDatePeriod,
                currency = userPreferences.currency,
                onPeriodChange = { selectedDatePeriod = it },
                onOpenPicker = { showMonthPickerDialog = true },
                testTagPrefix = "tx_period",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            // Show Smart Query Interpretation Pill if user typed a numeric range query
            if (parsedNlpQuery.minAmount != null || parsedNlpQuery.maxAmount != null || parsedNlpQuery.exactAmount != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val filterDesc = buildString {
                            append(context.getString(R.string.tx_smart_filter_prefix))
                            append(" ")
                            if (parsedNlpQuery.minAmount != null && parsedNlpQuery.maxAmount != null) {
                                append(
                                    context.getString(
                                        R.string.tx_smart_between,
                                        PersianNumberFormatter.formatNumberWithCommas(parsedNlpQuery.minAmount, userPreferences.currency),
                                        PersianNumberFormatter.formatNumberWithCommas(parsedNlpQuery.maxAmount, userPreferences.currency)
                                    )
                                )
                            } else if (parsedNlpQuery.minAmount != null) {
                                append(context.getString(R.string.tx_smart_above, PersianNumberFormatter.formatCurrency(parsedNlpQuery.minAmount, userPreferences.currency)))
                            } else if (parsedNlpQuery.maxAmount != null) {
                                append(context.getString(R.string.tx_smart_below, PersianNumberFormatter.formatCurrency(parsedNlpQuery.maxAmount, userPreferences.currency)))
                            } else if (parsedNlpQuery.exactAmount != null) {
                                append(context.getString(R.string.tx_smart_exact, PersianNumberFormatter.formatCurrency(parsedNlpQuery.exactAmount, userPreferences.currency)))
                            }
                            append(" ")
                            append(context.getString(R.string.tx_smart_count, PersianNumberFormatter.formatDigits(filteredTransactions.size, userPreferences.currency)))
                        }
                        Text(
                            text = filterDesc,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Quick Type Filter Chips (Sort option is in TopBar)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    if (Glass.active) {
                        GlassChip(
                            label = stringResource(R.string.tx_chip_all),
                            selected = selectedTypeFilter == null,
                            onClick = { selectedTypeFilter = null }
                        )
                    } else {
                        FilterChip(
                            selected = selectedTypeFilter == null,
                            onClick = { selectedTypeFilter = null },
                            label = { Text(stringResource(R.string.tx_chip_all)) }
                        )
                    }
                }
                item {
                    if (Glass.active) {
                        GlassChip(
                            label = stringResource(R.string.tx_chip_expenses),
                            selected = selectedTypeFilter == TransactionType.EXPENSE,
                            onClick = { selectedTypeFilter = if (selectedTypeFilter == TransactionType.EXPENSE) null else TransactionType.EXPENSE }
                        )
                    } else {
                        FilterChip(
                            selected = selectedTypeFilter == TransactionType.EXPENSE,
                            onClick = { selectedTypeFilter = if (selectedTypeFilter == TransactionType.EXPENSE) null else TransactionType.EXPENSE },
                            label = { Text(stringResource(R.string.tx_chip_expenses)) },
                            leadingIcon = {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(ExpenseRed))
                            }
                        )
                    }
                }
                item {
                    if (Glass.active) {
                        GlassChip(
                            label = stringResource(R.string.tx_chip_incomes),
                            selected = selectedTypeFilter == TransactionType.INCOME,
                            onClick = { selectedTypeFilter = if (selectedTypeFilter == TransactionType.INCOME) null else TransactionType.INCOME }
                        )
                    } else {
                        FilterChip(
                            selected = selectedTypeFilter == TransactionType.INCOME,
                            onClick = { selectedTypeFilter = if (selectedTypeFilter == TransactionType.INCOME) null else TransactionType.INCOME },
                            label = { Text(stringResource(R.string.tx_chip_incomes)) },
                            leadingIcon = {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(IncomeGreen))
                            }
                        )
                    }
                }
            }

            // Transaction List
            if (filteredTransactions.isEmpty()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmptyStateCard(
                        title = stringResource(R.string.tx_empty_title),
                        description = stringResource(R.string.tx_empty_desc)
                    )
                    if (selectedDatePeriod != DodotaDatePeriod.All && transactions.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { selectedDatePeriod = DodotaDatePeriod.All },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.report_period_all))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 84.dp + effectiveBottomInset),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredTransactions, key = { it.id }) { tx ->
                        val category = tx.categoryId?.let { categoryMap[it] }
                        val account = accountMap[tx.accountId]
                        val targetAccount = tx.targetAccountId?.let { accountMap[it] }

                        GlassCard(
                            shape = RoundedCornerShape(20.dp),
                            borderColor = if (tx.isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                            onClick = { onNavigateToEdit(tx.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryIconView(
                                    iconName = category?.iconName ?: when (tx.type) {
                                        TransactionType.INCOME -> "payments"
                                        TransactionType.EXPENSE -> "shopping_cart"
                                        TransactionType.TRANSFER -> "swap_horiz"
                                    },
                                    colorHex = category?.colorHex ?: when (tx.type) {
                                        TransactionType.INCOME -> "#10B981"
                                        TransactionType.EXPENSE -> "#FF1E42"
                                        TransactionType.TRANSFER -> "#3B82F6"
                                    },
                                    size = 44.dp
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (tx.isPinned) {
                                            Icon(
                                                Icons.Default.PushPin,
                                                contentDescription = stringResource(R.string.tx_pinned_cd),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = tx.title.ifBlank { category?.name ?: stringResource(R.string.tx_default_title) },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!tx.receiptUri.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                Icons.Default.Receipt,
                                                contentDescription = stringResource(R.string.tx_receipt_cd),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(2.dp))

                                    val destFallback = stringResource(R.string.tx_dest_fallback)
                                    val srcFallback = stringResource(R.string.tx_src_fallback)
                                    val accFallback = stringResource(R.string.tx_acc_fallback)
                                    val destDisplay = targetAccount?.name
                                        ?: tx.externalDestinationInfo.ifBlank { destFallback }
                                    val isEnglishDigits = userPreferences.currency.isEnglishDigits
                                    val subtitle = remember(tx.type, tx.dateMillis, account?.name, destDisplay, isEnglishDigits, srcFallback, accFallback) {
                                        val formattedDate = PersianDateHelper.formatToPersianDate(tx.dateMillis, isEnglishDigits)
                                        when (tx.type) {
                                            TransactionType.TRANSFER -> "${account?.name ?: srcFallback} ➔ $destDisplay • $formattedDate"
                                            else -> "${account?.name ?: accFallback} • $formattedDate"
                                        }
                                    }

                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = dodotaMutedTextColor()
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                val amountColor = when (tx.type) {
                                    TransactionType.INCOME -> IncomeGreen
                                    TransactionType.EXPENSE -> ExpenseRed
                                    TransactionType.TRANSFER -> TransferBlue
                                }
                                val prefix = when (tx.type) {
                                    TransactionType.INCOME -> "+ "
                                    TransactionType.EXPENSE -> "- "
                                    TransactionType.TRANSFER -> ""
                                }
                                val formattedAmountText = remember(tx.amount, prefix, userPreferences.currency) {
                                    "$prefix${PersianNumberFormatter.formatCurrency(tx.amount, userPreferences.currency)}"
                                }

                                Text(
                                    text = formattedAmountText,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = amountColor
                                )

                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { onNavigateToEdit(tx.id) }
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = stringResource(R.string.tx_edit_cd),
                                        tint = MaterialTheme.colorScheme.primary,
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

    if (showSortAndFilterDialog) {
        DodotaAlertDialog(
            onDismissRequest = { showSortAndFilterDialog = false },
            title = { Text(stringResource(R.string.tx_filter_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("tx_filter_dialog_scroll"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.tx_filter_sort_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    TransactionSortOrder.entries.forEach { order ->
                        val isSelected = sortOrder == order
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sortOrder = order }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { sortOrder = order }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(order.titleRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    // Collapsible Account Filter
                    val selectedAccObj = accounts.firstOrNull { it.id == selectedAccountId }
                    DodotaExpandableSelector(
                        label = stringResource(R.string.tx_filter_acc_label),
                        selectedTitle = selectedAccObj?.name ?: stringResource(R.string.tx_filter_all_accounts)
                    ) { closeSelector ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selectedAccountId == null) MaterialTheme.colorScheme.primaryContainer
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedAccountId = null
                                    closeSelector()
                                }
                        ) {
                            Text(stringResource(R.string.tx_filter_all_accounts), modifier = Modifier.padding(10.dp), fontWeight = FontWeight.Bold)
                        }
                        accounts.forEach { acc ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selectedAccountId == acc.id) MaterialTheme.colorScheme.primaryContainer
                                else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAccountId = acc.id
                                        closeSelector()
                                    }
                            ) {
                                Text(acc.name, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }

                    // Collapsible Category Filter (only shows categories of the active type if filtered)
                    val availableCategoriesForFilter = remember(categories, selectedTypeFilter) {
                        if (selectedTypeFilter != null) {
                            categories.filter { it.type == selectedTypeFilter }
                        } else {
                            categories
                        }
                    }
                    val selectedCatObj = availableCategoriesForFilter.firstOrNull { it.id == selectedCategoryId }
                    DodotaExpandableSelector(
                        label = stringResource(R.string.tx_filter_cat_label),
                        selectedTitle = selectedCatObj?.name ?: stringResource(R.string.tx_filter_all_categories)
                    ) { closeSelector ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selectedCategoryId == null) MaterialTheme.colorScheme.primaryContainer
                            else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCategoryId = null
                                    closeSelector()
                                }
                        ) {
                            Text(stringResource(R.string.tx_filter_all_categories), modifier = Modifier.padding(10.dp), fontWeight = FontWeight.Bold)
                        }
                        availableCategoriesForFilter.forEach { cat ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selectedCategoryId == cat.id) MaterialTheme.colorScheme.primaryContainer
                                else if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedCategoryId = cat.id
                                        closeSelector()
                                    }
                            ) {
                                Text(cat.name, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showSortAndFilterDialog = false }) {
                    Text(stringResource(R.string.tx_filter_apply))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        sortOrder = TransactionSortOrder.NEWEST
                        selectedAccountId = null
                        selectedCategoryId = null
                        selectedTypeFilter = null
                        selectedDatePeriod = DodotaDatePeriod.Month(currentPDate.year, currentPDate.month)
                        showSortAndFilterDialog = false
                    }
                ) {
                    Text(stringResource(R.string.tx_filter_clear))
                }
            }
        )
    }

    if (showMonthPickerDialog) {
        DodotaMonthPickerDialog(
            initialPeriod = selectedDatePeriod,
            currency = userPreferences.currency,
            onSelect = { selectedDatePeriod = it },
            onDismiss = { showMonthPickerDialog = false }
        )
    }

    if (showPrintDialog) {
        val txSubSections = remember(hasActiveFilterOrSort, searchQuery) {
            listOf(
                PrintableSubSection("income", context.getString(R.string.tx_chip_incomes), context.getString(R.string.tx_print_income_sub)),
                PrintableSubSection("expense", context.getString(R.string.tx_chip_expenses), context.getString(R.string.tx_print_expense_sub)),
                PrintableSubSection("transfer", context.getString(R.string.tx_print_transfer_title), context.getString(R.string.tx_print_transfer_sub)),
                PrintableSubSection(
                    "respect_filters",
                    context.getString(R.string.tx_print_respect_filter),
                    context.getString(R.string.tx_print_respect_filter_sub),
                    defaultSelected = hasActiveFilterOrSort || searchQuery.isNotBlank()
                )
            )
        }
        DodotaPrintDialog(
            sectionTitle = stringResource(R.string.nav_transactions),
            userPreferences = userPreferences,
            supportsDateRange = true,
            initialPreset = PrintDatePreset.THIS_MONTH,
            subSections = txSubSections,
            countProvider = { key, s, e ->
                fun inRange(ms: Long) = (s == null || ms >= s) && (e == null || ms <= e)
                when (key) {
                    "income" -> transactions.count { it.type == TransactionType.INCOME && inRange(it.dateMillis) }
                    "expense" -> transactions.count { it.type == TransactionType.EXPENSE && inRange(it.dateMillis) }
                    "transfer" -> transactions.count { it.type == TransactionType.TRANSFER && inRange(it.dateMillis) }
                    "respect_filters" -> filteredTransactions.count { inRange(it.dateMillis) }
                    else -> null
                }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                val sourceList = if ("respect_filters" in payload.selectedSections) filteredTransactions else transactions
                val doc = DodotaPrintBuilders.buildTransactionsDocument(
                    context = context,
                    payload = payload,
                    transactions = sourceList,
                    accounts = accounts,
                    categories = categories,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}
