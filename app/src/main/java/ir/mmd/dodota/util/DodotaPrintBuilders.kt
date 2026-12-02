package ir.mmd.dodota.util

import android.content.Context
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.*
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.ui.components.PrintConfirmationPayload
import ir.mmd.dodota.ui.screens.checklist.checklistCategoryLabelRes

object DodotaPrintBuilders {

    private fun fmtMoney(amount: Long, currency: AppCurrency, showSign: Boolean = false): String =
        PersianNumberFormatter.formatCurrency(amount, currency, showSign)

    private fun fmtDate(millis: Long?, currency: AppCurrency): String =
        if (millis == null || millis <= 0L) "—"
        else PersianDateHelper.formatToPersianDateNumeric(millis, currency.isEnglishDigits)

    private fun fmtNum(num: Number, currency: AppCurrency, commas: Boolean = false): String =
        PersianNumberFormatter.formatNumber(num, useCommas = commas, isEnglishDigits = currency.isEnglishDigits)

    private fun fmtTextDigits(text: String, currency: AppCurrency): String =
        PersianNumberFormatter.formatDigits(text, currency)

    private fun inRange(millis: Long, start: Long?, end: Long?): Boolean {
        if (start != null && millis < start) return false
        if (end != null && millis > end) return false
        return true
    }

    // ------------------------------------------------------------------
    // 1. TRANSACTIONS REPORT
    // ------------------------------------------------------------------
    fun buildTransactionsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        userPreferences: UserPreferences,
        titleOverride: String? = null,
        subtitleOverride: String? = null
    ): PrintableReportDocument {
        val docTitle = titleOverride ?: context.getString(R.string.print_tx_doc_title)
        val docSubtitle = subtitleOverride ?: context.getString(R.string.print_tx_doc_subtitle)
        val currency = userPreferences.currency
        val accountMap = accounts.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }

        val allowedTypes = buildSet {
            if ("income" in payload.selectedSections) add(TransactionType.INCOME)
            if ("expense" in payload.selectedSections) add(TransactionType.EXPENSE)
            if ("transfer" in payload.selectedSections) add(TransactionType.TRANSFER)
        }

        val filtered = transactions
            .filter { tx ->
                tx.type in allowedTypes && inRange(tx.dateMillis, payload.startMillis, payload.endMillis)
            }
            .sortedByDescending { it.dateMillis }

        val totalIncome = filtered.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = filtered.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val totalTransfer = filtered.filter { it.type == TransactionType.TRANSFER }.sumOf { it.amount }
        val netFlow = totalIncome - totalExpense

        val kpis = buildList {
            if ("income" in payload.selectedSections) {
                add(PrintKpiItem(context.getString(R.string.print_tx_summary_income), fmtMoney(totalIncome, currency), PrintTone.POSITIVE))
            }
            if ("expense" in payload.selectedSections) {
                add(PrintKpiItem(context.getString(R.string.print_tx_summary_expense), fmtMoney(totalExpense, currency), PrintTone.NEGATIVE))
            }
            if ("income" in payload.selectedSections && "expense" in payload.selectedSections) {
                add(
                    PrintKpiItem(
                        context.getString(R.string.print_tx_summary_net),
                        fmtMoney(netFlow, currency, showSign = true),
                        if (netFlow >= 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE
                    )
                )
            }
            if ("transfer" in payload.selectedSections && totalTransfer > 0L) {
                add(PrintKpiItem(context.getString(R.string.tx_print_transfer_title), fmtMoney(totalTransfer, currency), PrintTone.INFO))
            }
            add(
                PrintKpiItem(
                    context.getString(R.string.print_tx_summary_count),
                    context.getString(R.string.print_row_count, fmtNum(filtered.size, currency)),
                    PrintTone.NEUTRAL
                )
            )
        }

        val headers = buildList {
            add(context.getString(R.string.print_col_row))
            add(context.getString(R.string.print_col_date))
            add(context.getString(R.string.print_col_type))
            add(context.getString(R.string.print_col_title_desc))
            add(context.getString(R.string.print_col_category))
            add(context.getString(R.string.print_col_account))
            add(context.getString(R.string.print_col_amount))
            if (payload.includeNotes) add(context.getString(R.string.print_col_notes))
        }

        val rows = filtered.mapIndexed { idx, tx ->
            val accName = accountMap[tx.accountId]?.name ?: "—"
            val targetName = tx.targetAccountId?.let { accountMap[it]?.name }
            val accountDisplay = when {
                tx.type == TransactionType.TRANSFER && targetName != null -> "$accName ⬅ $targetName"
                tx.type == TransactionType.TRANSFER && tx.externalDestinationInfo.isNotBlank() -> "$accName ⬅ ${tx.externalDestinationInfo}"
                else -> accName
            }
            val catName = tx.categoryId?.let { categoryMap[it]?.name } ?: "—"
            val titleText = tx.title.ifBlank { catName }
            val tone = when (tx.type) {
                TransactionType.INCOME -> PrintTone.POSITIVE
                TransactionType.EXPENSE -> PrintTone.NEGATIVE
                TransactionType.TRANSFER -> PrintTone.INFO
            }
            buildList {
                add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                add(PrintCell(fmtDate(tx.dateMillis, currency), isNumericOrDate = true))
                add(PrintCell(context.getString(tx.type.titleRes), tone = tone))
                add(PrintCell(fmtTextDigits(titleText, currency), isBold = true))
                add(PrintCell(catName))
                add(PrintCell(fmtTextDigits(accountDisplay, currency)))
                add(PrintCell(fmtMoney(tx.amount, currency), isNumericOrDate = true, isBold = true, tone = tone))
                if (payload.includeNotes) {
                    add(PrintCell(fmtTextDigits(tx.note.ifBlank { "—" }, currency)))
                }
            }
        }

        val sections = listOf(
            PrintSectionBlock(
                title = context.getString(R.string.print_tx_table_title, fmtNum(rows.size, currency)),
                badge = context.getString(R.string.chart_pie_tx_count, fmtNum(rows.size, currency)),
                headers = headers,
                rows = rows,
                footerSummary = context.getString(
                    R.string.print_tx_footer,
                    fmtMoney(totalIncome, currency),
                    fmtMoney(totalExpense, currency),
                    fmtMoney(netFlow, currency, showSign = true)
                ),
                emptyMessage = context.getString(R.string.print_tx_empty)
            )
        )

        return PrintableReportDocument(
            documentTitle = docTitle,
            subtitle = docSubtitle,
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = kpis,
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 2. REPORTS & ANALYTICS DOCUMENT
    // ------------------------------------------------------------------
    fun buildReportsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        accounts: List<AccountEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val currentPDate = PersianDateHelper.getCurrentPersianDate()
        val categoryMap = categories.associateBy { it.id }

        val filtered = transactions
            .filter { inRange(it.dateMillis, payload.startMillis, payload.endMillis) }
            .sortedByDescending { it.dateMillis }

        val totalIncome = filtered.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = filtered.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val netSavings = totalIncome - totalExpense
        val savingsRate = if (totalIncome > 0L) ((netSavings.coerceAtLeast(0L).toDouble() / totalIncome) * 100).toInt() else 0
        val activeDays = filtered.map {
            val d = PersianDateHelper.fromMillis(it.dateMillis)
            "${d.year}-${d.month}-${d.day}"
        }.distinct().size.coerceAtLeast(1)
        val dailyAvgExpense = if (totalExpense > 0L) totalExpense / activeDays else 0L

        val kpis = listOf(
            PrintKpiItem(context.getString(R.string.print_tx_summary_income), fmtMoney(totalIncome, currency), PrintTone.POSITIVE),
            PrintKpiItem(context.getString(R.string.print_tx_summary_expense), fmtMoney(totalExpense, currency), PrintTone.NEGATIVE),
            PrintKpiItem(
                if (netSavings >= 0L) context.getString(R.string.print_rep_net_positive) else context.getString(R.string.print_rep_net_negative),
                fmtMoney(netSavings, currency, showSign = true),
                if (netSavings >= 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE
            ),
            PrintKpiItem(context.getString(R.string.print_goals_col_pct), PersianNumberFormatter.formatPercent(savingsRate, currency.isEnglishDigits), PrintTone.INFO)
        )

        val sections = mutableListOf<PrintSectionBlock>()

        if ("kpi" in payload.selectedSections) {
            val biggestExp = filtered.filter { it.type == TransactionType.EXPENSE }.maxByOrNull { it.amount }
            val biggestInc = filtered.filter { it.type == TransactionType.INCOME }.maxByOrNull { it.amount }
            val kpiRows = listOf(
                listOf(
                    PrintCell(context.getString(R.string.print_tx_summary_count), isBold = true),
                    PrintCell(context.getString(R.string.chart_pie_tx_count, fmtNum(filtered.size, currency)), isNumericOrDate = true)
                ),
                listOf(
                    PrintCell(context.getString(R.string.print_rep_daily_avg), isBold = true),
                    PrintCell(fmtMoney(dailyAvgExpense, currency), isNumericOrDate = true, tone = PrintTone.NEGATIVE)
                ),
                listOf(
                    PrintCell(context.getString(R.string.print_rep_biggest_exp), isBold = true),
                    PrintCell(
                        if (biggestExp != null) {
                            context.getString(
                                R.string.print_rep_item_with_amount,
                                biggestExp.title.ifBlank { context.getString(R.string.enum_tx_expense) },
                                fmtMoney(biggestExp.amount, currency)
                            )
                        } else "—",
                        tone = PrintTone.NEGATIVE
                    )
                ),
                listOf(
                    PrintCell(context.getString(R.string.print_rep_biggest_inc), isBold = true),
                    PrintCell(
                        if (biggestInc != null) {
                            context.getString(
                                R.string.print_rep_item_with_amount,
                                biggestInc.title.ifBlank { context.getString(R.string.enum_tx_income) },
                                fmtMoney(biggestInc.amount, currency)
                            )
                        } else "—",
                        tone = PrintTone.POSITIVE
                    )
                )
            )
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_rep_kpi_sec_title),
                    badge = context.getString(R.string.print_rep_kpi_sec_badge),
                    headers = listOf(
                        context.getString(R.string.print_rep_kpi_col_metric),
                        context.getString(R.string.print_rep_kpi_col_value)
                    ),
                    rows = kpiRows
                )
            )
        }

        if ("categories" in payload.selectedSections) {
            val expenseGroups = filtered.filter { it.type == TransactionType.EXPENSE }
                .groupBy { it.categoryId }
                .entries
                .sortedByDescending { it.value.sumOf { tx -> tx.amount } }

            val catRows = expenseGroups.mapIndexed { idx, (catId, txs) ->
                val catName = catId?.let { categoryMap[it]?.name } ?: context.getString(R.string.print_rep_other_expenses)
                val sum = txs.sumOf { it.amount }
                val share = if (totalExpense > 0L) ((sum.toDouble() / totalExpense.toDouble()) * 100).toInt() else 0
                listOf(
                    PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true),
                    PrintCell(catName, isBold = true),
                    PrintCell(context.getString(R.string.chart_pie_tx_count, fmtNum(txs.size, currency)), isNumericOrDate = true),
                    PrintCell(PersianNumberFormatter.formatPercent(share, currency.isEnglishDigits), isNumericOrDate = true, tone = PrintTone.INFO),
                    PrintCell(fmtMoney(sum, currency), isNumericOrDate = true, isBold = true, tone = PrintTone.NEGATIVE)
                )
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_rep_expense_cats),
                    badge = context.getString(R.string.comp_chart_category_count, fmtNum(catRows.size, currency)),
                    headers = listOf(
                        context.getString(R.string.print_col_row),
                        context.getString(R.string.print_col_category),
                        context.getString(R.string.print_col_count),
                        context.getString(R.string.print_col_share_pct),
                        context.getString(R.string.print_col_total)
                    ),
                    rows = catRows,
                    footerSummary = context.getString(R.string.print_rep_exp_cats_footer, fmtMoney(totalExpense, currency)),
                    emptyMessage = context.getString(R.string.print_rep_expense_empty)
                )
            )
        }

        if ("monthly" in payload.selectedSections) {
            val monthPairs = buildList {
                var y = currentPDate.year
                var m = currentPDate.month
                repeat(6) {
                    add(y to m)
                    val prev = PersianDateHelper.getPreviousPersianMonth(y, m)
                    y = prev.first
                    m = prev.second
                }
            }.reversed()
            val monthRows = monthPairs.map { (y, m) ->
                val s = PersianDateHelper.getStartOfMonthMillis(y, m)
                val e = PersianDateHelper.getEndOfMonthMillis(y, m)
                val monthTxs = transactions.filter { it.dateMillis in s..e }
                val inc = monthTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                val exp = monthTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                val net = inc - exp
                listOf(
                    PrintCell("${PersianDateHelper.getMonthName(m)} ${fmtNum(y, currency)}", isBold = true),
                    PrintCell(fmtMoney(inc, currency), isNumericOrDate = true, tone = PrintTone.POSITIVE),
                    PrintCell(fmtMoney(exp, currency), isNumericOrDate = true, tone = PrintTone.NEGATIVE),
                    PrintCell(
                        fmtMoney(net, currency, showSign = true),
                        isNumericOrDate = true,
                        isBold = true,
                        tone = if (net >= 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE
                    )
                )
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_rep_monthly_title),
                    badge = context.getString(R.string.print_rep_monthly_badge, fmtNum(monthRows.size, currency)),
                    headers = listOf(
                        context.getString(R.string.print_rep_col_month),
                        context.getString(R.string.enum_tx_income),
                        context.getString(R.string.enum_tx_expense),
                        context.getString(R.string.calendar_summary_net)
                    ),
                    rows = monthRows
                )
            )
        }

        if ("transactions" in payload.selectedSections) {
            val txDoc = buildTransactionsDocument(
                context = context,
                payload = payload.copy(selectedSections = setOf("income", "expense", "transfer")),
                transactions = filtered,
                accounts = accounts,
                categories = categories,
                userPreferences = userPreferences
            )
            sections.addAll(txDoc.sections)
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_rep_doc_title),
            subtitle = context.getString(R.string.print_rep_doc_subtitle),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = kpis,
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 3. ACCOUNTS DOCUMENT
    // ------------------------------------------------------------------
    fun buildAccountsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        accounts: List<AccountEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val activeAccounts = accounts.filter { it.isActive }
        val inactiveAccounts = accounts.filter { !it.isActive }
        val totalBalance = activeAccounts.sumOf { it.balance }

        val targetAccounts = buildList {
            if ("active_accounts" in payload.selectedSections) addAll(activeAccounts)
            if ("inactive_accounts" in payload.selectedSections) addAll(inactiveAccounts)
        }
        val showCardDetails = "card_details" in payload.selectedSections

        val kpis = listOf(
            PrintKpiItem(context.getString(R.string.print_acc_summary_total), fmtMoney(totalBalance, currency), PrintTone.POSITIVE),
            PrintKpiItem(
                context.getString(R.string.print_acc_summary_active),
                context.getString(R.string.print_acc_active_count_val, fmtNum(activeAccounts.size, currency)),
                PrintTone.INFO
            ),
            PrintKpiItem(
                context.getString(R.string.accounts_title),
                context.getString(R.string.common_item_count, fmtNum(accounts.size, currency)),
                PrintTone.NEUTRAL
            )
        )

        val headers = buildList {
            add(context.getString(R.string.print_col_row))
            add(context.getString(R.string.print_col_account_name))
            add(context.getString(R.string.print_col_type))
            add(context.getString(R.string.print_col_bank))
            if (showCardDetails) {
                add(context.getString(R.string.print_col_card_no))
                add(context.getString(R.string.print_acc_col_acc_sheba))
            }
            add(context.getString(R.string.print_col_balance))
        }

        val rows = targetAccounts.mapIndexed { idx, acc ->
            val cardFormatted = if (acc.cardNumber.isNotBlank()) {
                fmtTextDigits(acc.cardNumber.chunked(4).joinToString("-"), currency)
            } else "—"
            val accSheba = buildList {
                if (acc.accountNumber.isNotBlank()) add(context.getString(R.string.print_acc_acc_prefix, fmtTextDigits(acc.accountNumber, currency)))
                if (acc.shebaNumber.isNotBlank()) add(context.getString(R.string.print_acc_sheba_prefix, fmtTextDigits(acc.shebaNumber, currency)))
            }.joinToString(" | ").ifBlank { "—" }

            val inactiveSuffix = if (!acc.isActive) " ${context.getString(R.string.print_acc_status_inactive_paren)}" else ""
            buildList {
                add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                add(PrintCell(fmtTextDigits(acc.name, currency) + inactiveSuffix, isBold = true))
                add(PrintCell(context.getString(acc.type.titleRes)))
                add(PrintCell(acc.bankName.ifBlank { "—" }))
                if (showCardDetails) {
                    add(PrintCell(cardFormatted, isNumericOrDate = true))
                    add(PrintCell(accSheba, isNumericOrDate = true))
                }
                add(
                    PrintCell(
                        fmtMoney(acc.balance, currency),
                        isNumericOrDate = true,
                        isBold = true,
                        tone = if (acc.balance >= 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE
                    )
                )
            }
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_acc_doc_title),
            subtitle = context.getString(R.string.print_acc_doc_subtitle),
            dateRangeLabel = context.getString(R.string.print_acc_current_status),
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = kpis,
            sections = listOf(
                PrintSectionBlock(
                    title = context.getString(R.string.print_acc_table_title, fmtNum(rows.size, currency)),
                    badge = context.getString(R.string.print_acc_active_count_val, fmtNum(rows.size, currency)),
                    headers = headers,
                    rows = rows,
                    footerSummary = context.getString(R.string.print_acc_footer_sum, fmtMoney(targetAccounts.sumOf { it.balance }, currency)),
                    emptyMessage = context.getString(R.string.print_acc_empty)
                )
            )
        )
    }

    // ------------------------------------------------------------------
    // 4. ACCOUNT DETAIL STATEMENT
    // ------------------------------------------------------------------
    fun buildAccountDetailDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        allAccounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val sections = mutableListOf<PrintSectionBlock>()

        if ("account_info" in payload.selectedSections) {
            val typeAndBank = if (account.bankName.isNotBlank()) {
                "${context.getString(account.type.titleRes)} — ${account.bankName}"
            } else {
                context.getString(account.type.titleRes)
            }
            val infoRows = listOf(
                listOf(PrintCell(context.getString(R.string.print_acc_detail_field_title), isBold = true), PrintCell(fmtTextDigits(account.name, currency))),
                listOf(PrintCell(context.getString(R.string.print_acc_detail_field_type), isBold = true), PrintCell(typeAndBank)),
                listOf(PrintCell(context.getString(R.string.print_acc_detail_field_card), isBold = true), PrintCell(if (account.cardNumber.isNotBlank()) fmtTextDigits(account.cardNumber.chunked(4).joinToString("-"), currency) else "—", isNumericOrDate = true)),
                listOf(PrintCell(context.getString(R.string.print_acc_col_acc_sheba), isBold = true), PrintCell(listOfNotNull(account.accountNumber.takeIf { it.isNotBlank() }, account.shebaNumber.takeIf { it.isNotBlank() }).joinToString(" | ").ifBlank { "—" }, isNumericOrDate = true)),
                listOf(PrintCell(context.getString(R.string.print_acc_detail_field_balance), isBold = true), PrintCell(fmtMoney(account.balance, currency), isNumericOrDate = true, isBold = true, tone = PrintTone.POSITIVE))
            )
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_acc_detail_info_sec),
                    badge = context.getString(account.type.titleRes),
                    headers = listOf(
                        context.getString(R.string.print_acc_detail_col_label),
                        context.getString(R.string.print_acc_detail_col_val)
                    ),
                    rows = infoRows
                )
            )
        }

        val txPayload = payload.copy(
            selectedSections = buildSet {
                if ("income" in payload.selectedSections) add("income")
                if ("expense" in payload.selectedSections) add("expense")
                if ("transfer" in payload.selectedSections) add("transfer")
            }
        )
        val bankOrType = account.bankName.ifBlank { context.getString(account.type.titleRes) }
        val docTitle = context.getString(R.string.print_acc_detail_doc_title, account.name)
        val docSubtitle = context.getString(
            R.string.print_acc_detail_subtitle_with_bank,
            context.getString(account.type.titleRes),
            bankOrType
        )
        val txDoc = buildTransactionsDocument(
            context = context,
            payload = txPayload,
            transactions = transactions,
            accounts = allAccounts,
            categories = categories,
            userPreferences = userPreferences,
            titleOverride = docTitle,
            subtitleOverride = docSubtitle
        )
        if (txPayload.selectedSections.isNotEmpty()) {
            sections.addAll(txDoc.sections)
        }

        return PrintableReportDocument(
            documentTitle = docTitle,
            subtitle = context.getString(R.string.print_acc_detail_subtitle_default),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_acc_detail_current_bal), fmtMoney(account.balance, currency), PrintTone.INFO)
            ) + txDoc.kpis.take(3),
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 5. DEBTS & RECEIVABLES DOCUMENT
    // ------------------------------------------------------------------
    fun buildDebtsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        debts: List<DebtEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val nonChecks = debts.filter { !it.isCheck }

        val includeActive = "active_only" in payload.selectedSections
        val includeSettled = "settled_only" in payload.selectedSections

        fun filterByStatusAndDate(list: List<DebtEntity>): List<DebtEntity> {
            return list.filter { d ->
                val isSettled = d.status == DebtStatus.SETTLED || (d.totalAmount > 0L && d.paidAmount >= d.totalAmount)
                val statusOk = (includeActive && !isSettled) || (includeSettled && isSettled)
                val refDate = d.dueDateMillis ?: d.startDateMillis
                statusOk && inRange(refDate, payload.startMillis, payload.endMillis)
            }.sortedBy { it.dueDateMillis ?: Long.MAX_VALUE }
        }

        val myDebts = if ("debts_owe" in payload.selectedSections) {
            filterByStatusAndDate(nonChecks.filter { it.type == DebtType.DEBT_I_OWE })
        } else emptyList()

        val myReceivables = if ("receivables" in payload.selectedSections) {
            filterByStatusAndDate(nonChecks.filter { it.type == DebtType.RECEIVABLE_OWED_TO_ME })
        } else emptyList()

        val totalDebtRem = myDebts.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0L) }
        val totalRecRem = myReceivables.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0L) }

        val kpis = buildList {
            if ("debts_owe" in payload.selectedSections) {
                add(PrintKpiItem(context.getString(R.string.print_debt_sum_owe), fmtMoney(totalDebtRem, currency), PrintTone.NEGATIVE))
            }
            if ("receivables" in payload.selectedSections) {
                add(PrintKpiItem(context.getString(R.string.print_debt_sum_rec), fmtMoney(totalRecRem, currency), PrintTone.POSITIVE))
            }
            add(
                PrintKpiItem(
                    context.getString(R.string.print_debt_sum_net),
                    fmtMoney(totalRecRem - totalDebtRem, currency, showSign = true),
                    if (totalRecRem >= totalDebtRem) PrintTone.POSITIVE else PrintTone.NEGATIVE
                )
            )
        }

        fun buildTableSection(title: String, items: List<DebtEntity>, isDebt: Boolean): PrintSectionBlock {
            val headers = buildList {
                add(context.getString(R.string.print_col_row))
                add(context.getString(R.string.print_col_person))
                add(context.getString(R.string.print_col_date))
                add(context.getString(R.string.print_col_due_date))
                add(context.getString(R.string.print_col_total))
                add(context.getString(R.string.print_debt_col_paid_received))
                add(context.getString(R.string.print_col_remaining))
                add(context.getString(R.string.print_col_status))
                if (payload.includeNotes) add(context.getString(R.string.print_col_notes))
            }
            val rows = items.mapIndexed { idx, d ->
                val rem = (d.totalAmount - d.paidAmount).coerceAtLeast(0L)
                val isSettled = d.status == DebtStatus.SETTLED || rem == 0L
                val tone = if (isSettled) PrintTone.POSITIVE else if (isDebt) PrintTone.NEGATIVE else PrintTone.INFO
                buildList {
                    add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                    add(PrintCell(fmtTextDigits(d.personOrCompanyName, currency), isBold = true))
                    add(PrintCell(fmtDate(d.startDateMillis, currency), isNumericOrDate = true))
                    add(PrintCell(fmtDate(d.dueDateMillis, currency), isNumericOrDate = true))
                    add(PrintCell(fmtMoney(d.totalAmount, currency), isNumericOrDate = true))
                    add(PrintCell(fmtMoney(d.paidAmount, currency), isNumericOrDate = true, tone = PrintTone.POSITIVE))
                    add(PrintCell(fmtMoney(rem, currency), isNumericOrDate = true, isBold = true, tone = tone))
                    add(PrintCell(if (isSettled) context.getString(R.string.enum_debt_status_settled) else context.getString(d.status.titleRes), tone = tone))
                    if (payload.includeNotes) {
                        add(PrintCell(fmtTextDigits(d.notes.ifBlank { "—" }, currency)))
                    }
                }
            }
            val sumTotal = items.sumOf { it.totalAmount }
            val sumRem = items.sumOf { (it.totalAmount - it.paidAmount).coerceAtLeast(0L) }
            return PrintSectionBlock(
                title = title,
                badge = context.getString(R.string.common_item_count, fmtNum(items.size, currency)),
                headers = headers,
                rows = rows,
                footerSummary = context.getString(R.string.print_debt_footer_sum, fmtMoney(sumTotal, currency), fmtMoney(sumRem, currency)),
                emptyMessage = if (isDebt) context.getString(R.string.print_debt_empty_owe) else context.getString(R.string.print_debt_empty_rec)
            )
        }

        val sections = buildList {
            if ("debts_owe" in payload.selectedSections) {
                add(buildTableSection(context.getString(R.string.print_debt_sec_owe), myDebts, isDebt = true))
            }
            if ("receivables" in payload.selectedSections) {
                add(buildTableSection(context.getString(R.string.print_debt_sec_rec), myReceivables, isDebt = false))
            }
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_debt_doc_title),
            subtitle = context.getString(R.string.print_debt_doc_subtitle),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = kpis,
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 6. DEBT DETAIL DOCUMENT
    // ------------------------------------------------------------------
    fun buildDebtDetailDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        debt: DebtEntity,
        payments: List<DebtPaymentEntity>,
        accounts: List<AccountEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val accountMap = accounts.associateBy { it.id }
        val rem = (debt.totalAmount - debt.paidAmount).coerceAtLeast(0L)
        val filteredPayments = payments
            .filter { inRange(it.dateMillis, payload.startMillis, payload.endMillis) }
            .sortedByDescending { it.dateMillis }

        val typeLabel = context.getString(debt.type.titleRes)
        val sections = mutableListOf<PrintSectionBlock>()
        if ("debt_summary" in payload.selectedSections) {
            val summaryRows = listOf(
                listOf(PrintCell(context.getString(R.string.print_debt_detail_field_person), isBold = true), PrintCell(fmtTextDigits(debt.personOrCompanyName, currency), isBold = true)),
                listOf(PrintCell(context.getString(R.string.print_debt_detail_col_type), isBold = true), PrintCell(if (debt.isCheck) context.getString(R.string.print_debt_detail_check_type, typeLabel) else typeLabel)),
                listOf(PrintCell(context.getString(R.string.print_debt_detail_reg_due), isBold = true), PrintCell(context.getString(R.string.print_debt_detail_date_range, fmtDate(debt.startDateMillis, currency), fmtDate(debt.dueDateMillis, currency)), isNumericOrDate = true)),
                listOf(PrintCell(context.getString(R.string.print_col_total), isBold = true), PrintCell(fmtMoney(debt.totalAmount, currency), isNumericOrDate = true)),
                listOf(PrintCell(context.getString(R.string.print_debt_col_paid_received), isBold = true), PrintCell(fmtMoney(debt.paidAmount, currency), isNumericOrDate = true, tone = PrintTone.POSITIVE)),
                listOf(PrintCell(context.getString(R.string.print_col_remaining), isBold = true), PrintCell(fmtMoney(rem, currency), isNumericOrDate = true, isBold = true, tone = if (rem == 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE))
            )
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_debt_detail_info_sec, typeLabel),
                    badge = if (rem == 0L) context.getString(R.string.enum_debt_status_settled) else context.getString(debt.status.titleRes),
                    headers = listOf(
                        context.getString(R.string.print_acc_detail_col_label),
                        context.getString(R.string.print_rep_kpi_col_value)
                    ),
                    rows = summaryRows
                )
            )
        }

        if ("payments" in payload.selectedSections) {
            val headers = buildList {
                add(context.getString(R.string.print_col_row))
                add(context.getString(R.string.print_col_date))
                add(context.getString(R.string.print_col_account))
                add(context.getString(R.string.print_col_amount))
                if (payload.includeNotes) add(context.getString(R.string.print_col_notes))
            }
            val rows = filteredPayments.mapIndexed { idx, p ->
                buildList {
                    add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                    add(PrintCell(fmtDate(p.dateMillis, currency), isNumericOrDate = true))
                    add(PrintCell(p.accountId?.let { accountMap[it]?.name } ?: "—"))
                    add(PrintCell(fmtMoney(p.amount, currency), isNumericOrDate = true, isBold = true, tone = PrintTone.POSITIVE))
                    if (payload.includeNotes) add(PrintCell(fmtTextDigits(p.notes.ifBlank { "—" }, currency)))
                }
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_debt_detail_history_sec),
                    badge = context.getString(R.string.chart_pie_tx_count, fmtNum(rows.size, currency)),
                    headers = headers,
                    rows = rows,
                    footerSummary = context.getString(R.string.print_debt_detail_history_footer, fmtMoney(filteredPayments.sumOf { it.amount }, currency)),
                    emptyMessage = context.getString(R.string.print_debt_detail_history_empty)
                )
            )
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_debt_detail_doc_title, debt.personOrCompanyName),
            subtitle = context.getString(R.string.print_debt_detail_doc_sub),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_col_total), fmtMoney(debt.totalAmount, currency), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_col_paid), fmtMoney(debt.paidAmount, currency), PrintTone.POSITIVE),
                PrintKpiItem(context.getString(R.string.print_col_remaining), fmtMoney(rem, currency), if (rem == 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE)
            ),
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 7. CHECKS DOCUMENT
    // ------------------------------------------------------------------
    fun buildChecksDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        debts: List<DebtEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        // Keep exact Persian keyword matcher for legacy check detection
        val allChecks = debts.filter {
            it.isCheck || it.personOrCompanyName.contains("چک") || it.notes.contains("چک")
        }

        val includePending = "pending_checks" in payload.selectedSections
        val includeSettled = "settled_checks" in payload.selectedSections

        val filtered = allChecks.filter { c ->
            val isSettled = c.status == DebtStatus.SETTLED || (c.totalAmount > 0L && c.paidAmount >= c.totalAmount)
            val statusOk = (includePending && !isSettled) || (includeSettled && isSettled)
            val refDate = c.dueDateMillis ?: c.startDateMillis
            statusOk && inRange(refDate, payload.startMillis, payload.endMillis)
        }.sortedBy { it.dueDateMillis ?: Long.MAX_VALUE }

        val totalAll = filtered.sumOf { it.totalAmount }
        val totalPaid = filtered.sumOf { it.paidAmount.coerceAtMost(it.totalAmount) }
        val totalRem = (totalAll - totalPaid).coerceAtLeast(0L)

        val headers = buildList {
            add(context.getString(R.string.print_col_row))
            add(context.getString(R.string.print_checks_col_subject))
            add(context.getString(R.string.print_col_type))
            add(context.getString(R.string.print_col_due_date))
            add(context.getString(R.string.print_col_total))
            add(context.getString(R.string.print_col_remaining))
            add(context.getString(R.string.print_col_status))
            if (payload.includeNotes) add(context.getString(R.string.print_col_notes))
        }
        val rows = filtered.mapIndexed { idx, c ->
            val rem = (c.totalAmount - c.paidAmount).coerceAtLeast(0L)
            val isSettled = c.status == DebtStatus.SETTLED || rem == 0L
            val isIncoming = c.type == DebtType.RECEIVABLE_OWED_TO_ME
            val title = if (c.checkNumber.isNotBlank()) {
                context.getString(R.string.print_checks_title_with_num, c.personOrCompanyName, c.checkNumber)
            } else {
                c.personOrCompanyName
            }
            buildList {
                add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                add(PrintCell(fmtTextDigits(title, currency), isBold = true))
                add(
                    PrintCell(
                        if (isIncoming) context.getString(R.string.print_checks_type_in) else context.getString(R.string.print_checks_type_out),
                        tone = if (isIncoming) PrintTone.POSITIVE else PrintTone.NEGATIVE
                    )
                )
                add(PrintCell(fmtDate(c.dueDateMillis, currency), isNumericOrDate = true))
                add(PrintCell(fmtMoney(c.totalAmount, currency), isNumericOrDate = true))
                add(PrintCell(fmtMoney(rem, currency), isNumericOrDate = true, isBold = true, tone = if (isSettled) PrintTone.POSITIVE else PrintTone.WARNING))
                add(
                    PrintCell(
                        if (isSettled) context.getString(R.string.print_checks_status_passed) else context.getString(R.string.print_checks_status_pending),
                        tone = if (isSettled) PrintTone.POSITIVE else PrintTone.WARNING
                    )
                )
                if (payload.includeNotes) add(PrintCell(fmtTextDigits(c.notes.ifBlank { "—" }, currency)))
            }
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_checks_doc_title),
            subtitle = context.getString(R.string.print_checks_doc_subtitle),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_col_total), fmtMoney(totalAll, currency), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_checks_status_passed), fmtMoney(totalPaid, currency), PrintTone.POSITIVE),
                PrintKpiItem(context.getString(R.string.print_checks_sum_pending), fmtMoney(totalRem, currency), PrintTone.WARNING)
            ),
            sections = listOf(
                PrintSectionBlock(
                    title = context.getString(R.string.print_checks_doc_title),
                    badge = context.getString(R.string.print_checks_badge_count, fmtNum(rows.size, currency)),
                    headers = headers,
                    rows = rows,
                    footerSummary = context.getString(R.string.print_checks_footer_sum, fmtMoney(totalAll, currency), fmtMoney(totalRem, currency)),
                    emptyMessage = context.getString(R.string.print_checks_empty_pending)
                )
            )
        )
    }

    // ------------------------------------------------------------------
    // 8. INSTALLMENTS HUB & DETAIL DOCUMENTS
    // ------------------------------------------------------------------
    fun buildInstallmentsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        plans: List<InstallmentPlanEntity>,
        allInstallments: List<InstallmentEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val plansMap = plans.associateBy { it.id }

        val includeUnpaid = "unpaid" in payload.selectedSections
        val includePaid = "paid" in payload.selectedSections
        val includePlansSummary = "plans_summary" in payload.selectedSections

        val filteredInsts = allInstallments.filter { inst ->
            inst.planId in plansMap &&
                inRange(inst.dueDateMillis, payload.startMillis, payload.endMillis) &&
                ((includeUnpaid && !inst.isPaid) || (includePaid && inst.isPaid))
        }.sortedWith(compareBy<InstallmentEntity> { it.isPaid }.thenBy { it.dueDateMillis })

        val totalDue = filteredInsts.sumOf { it.amount }
        val totalPaidAmt = filteredInsts.filter { it.isPaid }.sumOf { it.amount }
        val totalUnpaidAmt = (totalDue - totalPaidAmt).coerceAtLeast(0L)

        val sections = mutableListOf<PrintSectionBlock>()

        if (includeUnpaid || includePaid) {
            val instRows = filteredInsts.mapIndexed { idx, inst ->
                val plan = plansMap[inst.planId]
                val title = plan?.title ?: context.getString(R.string.print_inst_unknown_title)
                val creditor = plan?.creditorOrCompany?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                val qNum = if (plan != null) {
                    context.getString(
                        R.string.print_inst_index_of_total,
                        fmtNum(inst.installmentIndex, currency),
                        fmtNum(plan.numberOfInstallments, currency)
                    )
                } else fmtNum(inst.installmentIndex, currency)
                listOf(
                    PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true),
                    PrintCell(fmtTextDigits("$title$creditor", currency), isBold = true),
                    PrintCell(qNum, isNumericOrDate = true),
                    PrintCell(fmtDate(inst.dueDateMillis, currency), isNumericOrDate = true),
                    PrintCell(fmtMoney(inst.amount, currency), isNumericOrDate = true, isBold = true, tone = if (inst.isPaid) PrintTone.POSITIVE else PrintTone.NEGATIVE),
                    PrintCell(
                        if (inst.isPaid) context.getString(R.string.inst_paid_dated, fmtDate(inst.paidDateMillis, currency))
                        else context.getString(R.string.print_inst_status_waiting),
                        tone = if (inst.isPaid) PrintTone.POSITIVE else PrintTone.WARNING
                    )
                )
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_inst_sec_unpaid),
                    badge = context.getString(R.string.print_cal_inst_count_val, fmtNum(instRows.size, currency)),
                    headers = listOf(
                        context.getString(R.string.print_col_row),
                        context.getString(R.string.print_inst_col_plan_title),
                        context.getString(R.string.print_inst_col_index),
                        context.getString(R.string.print_col_due_date),
                        context.getString(R.string.print_col_amount),
                        context.getString(R.string.print_col_status)
                    ),
                    rows = instRows,
                    footerSummary = context.getString(R.string.print_inst_footer_sum, fmtMoney(totalDue, currency), fmtMoney(totalUnpaidAmt, currency)),
                    emptyMessage = context.getString(R.string.print_inst_empty_unpaid)
                )
            )
        }

        if (includePlansSummary) {
            val planRows = plans.mapIndexed { idx, p ->
                val pInsts = allInstallments.filter { it.planId == p.id }
                val totalP = if (pInsts.isNotEmpty()) pInsts.sumOf { it.amount } else p.numberOfInstallments * p.installmentAmount
                val paidP = if (pInsts.isNotEmpty()) pInsts.filter { it.isPaid }.sumOf { it.amount } else p.paidInstallments * p.installmentAmount
                val remP = (totalP - paidP).coerceAtLeast(0L)
                val paidCount = if (pInsts.isNotEmpty()) pInsts.count { it.isPaid } else p.paidInstallments
                listOf(
                    PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true),
                    PrintCell(fmtTextDigits(p.title, currency), isBold = true),
                    PrintCell(p.creditorOrCompany.ifBlank { "—" }),
                    PrintCell("${fmtNum(paidCount, currency)} / ${fmtNum(p.numberOfInstallments, currency)}", isNumericOrDate = true),
                    PrintCell(fmtMoney(totalP, currency), isNumericOrDate = true),
                    PrintCell(fmtMoney(remP, currency), isNumericOrDate = true, isBold = true, tone = if (remP == 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE)
                )
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_inst_sec_plans),
                    badge = context.getString(R.string.print_inst_plans_badge, fmtNum(planRows.size, currency)),
                    headers = listOf(
                        context.getString(R.string.print_col_row),
                        context.getString(R.string.print_inst_col_plan_title),
                        context.getString(R.string.print_inst_col_creditor),
                        context.getString(R.string.print_inst_col_paid_of),
                        context.getString(R.string.print_inst_detail_rem_amt),
                        context.getString(R.string.print_col_remaining)
                    ),
                    rows = planRows,
                    emptyMessage = context.getString(R.string.print_inst_empty_plans)
                )
            )
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_inst_doc_title),
            subtitle = context.getString(R.string.print_inst_doc_subtitle),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_inst_sum_unpaid), fmtMoney(totalDue, currency), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_inst_sum_paid), fmtMoney(totalPaidAmt, currency), PrintTone.POSITIVE),
                PrintKpiItem(context.getString(R.string.print_inst_sum_total_rem), fmtMoney(totalUnpaidAmt, currency), PrintTone.NEGATIVE)
            ),
            sections = sections
        )
    }

    fun buildInstallmentDetailDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        plan: InstallmentPlanEntity,
        installments: List<InstallmentEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val includeUnpaid = "unpaid" in payload.selectedSections
        val includePaid = "paid" in payload.selectedSections
        val sections = mutableListOf<PrintSectionBlock>()

        val totalPlanAmt = if (installments.isNotEmpty()) installments.sumOf { it.amount } else plan.totalAmount
        val paidAmt = installments.filter { it.isPaid }.sumOf { it.amount }
        val remAmt = (totalPlanAmt - paidAmt).coerceAtLeast(0L)

        if ("plan_info" in payload.selectedSections) {
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.inst_detail_print_info),
                    badge = if (remAmt == 0L) context.getString(R.string.enum_debt_status_settled) else context.getString(R.string.print_inst_detail_badge_active),
                    headers = listOf(
                        context.getString(R.string.print_acc_detail_col_label),
                        context.getString(R.string.print_acc_detail_col_val)
                    ),
                    rows = listOf(
                        listOf(PrintCell(context.getString(R.string.print_inst_col_plan_title), isBold = true), PrintCell(fmtTextDigits(plan.title, currency), isBold = true)),
                        listOf(PrintCell(context.getString(R.string.print_inst_detail_field_creditor), isBold = true), PrintCell(plan.creditorOrCompany.ifBlank { "—" })),
                        listOf(PrintCell(context.getString(R.string.print_inst_detail_field_start), isBold = true), PrintCell(fmtDate(plan.startDateMillis, currency), isNumericOrDate = true)),
                        listOf(PrintCell(context.getString(R.string.print_inst_detail_field_count), isBold = true), PrintCell(context.getString(R.string.print_inst_detail_count_val, fmtNum(plan.numberOfInstallments, currency)), isNumericOrDate = true)),
                        listOf(PrintCell(context.getString(R.string.print_inst_detail_rem_amt), isBold = true), PrintCell(fmtMoney(totalPlanAmt, currency), isNumericOrDate = true))
                    )
                )
            )
        }

        if (includeUnpaid || includePaid) {
            val filtered = installments.filter { inst ->
                inRange(inst.dueDateMillis, payload.startMillis, payload.endMillis) &&
                    ((includeUnpaid && !inst.isPaid) || (includePaid && inst.isPaid))
            }.sortedBy { it.installmentIndex }

            val rows = filtered.map { inst ->
                listOf(
                    PrintCell(fmtNum(inst.installmentIndex, currency), isNumericOrDate = true, isBold = true),
                    PrintCell(fmtDate(inst.dueDateMillis, currency), isNumericOrDate = true),
                    PrintCell(fmtMoney(inst.amount, currency), isNumericOrDate = true, isBold = true, tone = if (inst.isPaid) PrintTone.POSITIVE else PrintTone.NEGATIVE),
                    PrintCell(
                        if (inst.isPaid) context.getString(R.string.print_inst_status_paid) else context.getString(R.string.print_inst_status_waiting),
                        tone = if (inst.isPaid) PrintTone.POSITIVE else PrintTone.WARNING
                    ),
                    PrintCell(fmtDate(inst.paidDateMillis, currency), isNumericOrDate = true)
                )
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.inst_detail_table_title),
                    badge = context.getString(R.string.print_cal_inst_count_val, fmtNum(rows.size, currency)),
                    headers = listOf(
                        context.getString(R.string.print_inst_col_index),
                        context.getString(R.string.print_col_due_date),
                        context.getString(R.string.print_col_amount),
                        context.getString(R.string.print_col_status),
                        context.getString(R.string.print_col_date)
                    ),
                    rows = rows,
                    footerSummary = context.getString(R.string.print_inst_detail_footer_sum, fmtMoney(paidAmt, currency), fmtMoney(remAmt, currency)),
                    emptyMessage = context.getString(R.string.print_inst_empty_unpaid)
                )
            )
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_inst_detail_doc_title, plan.title),
            subtitle = if (plan.creditorOrCompany.isNotBlank()) context.getString(R.string.print_inst_detail_doc_sub, plan.creditorOrCompany) else context.getString(R.string.print_inst_doc_subtitle),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_inst_detail_rem_amt), fmtMoney(totalPlanAmt, currency), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_col_paid), fmtMoney(paidAmt, currency), PrintTone.POSITIVE),
                PrintKpiItem(context.getString(R.string.print_col_remaining), fmtMoney(remAmt, currency), if (remAmt == 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE)
            ),
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 9. FINANCIAL CALENDAR DOCUMENT
    // ------------------------------------------------------------------
    fun buildCalendarDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        debts: List<DebtEntity>,
        installmentPlans: List<InstallmentPlanEntity>,
        allInstallments: List<InstallmentEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val sections = mutableListOf<PrintSectionBlock>()

        val filteredTxs = transactions.filter { inRange(it.dateMillis, payload.startMillis, payload.endMillis) }
        val inc = filteredTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val exp = filteredTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }

        if ("transactions" in payload.selectedSections) {
            val txDoc = buildTransactionsDocument(
                context = context,
                payload = payload.copy(selectedSections = setOf("income", "expense", "transfer")),
                transactions = filteredTxs,
                accounts = accounts,
                categories = categories,
                userPreferences = userPreferences
            )
            sections.addAll(txDoc.sections)
        }

        if ("installments" in payload.selectedSections) {
            val instDoc = buildInstallmentsDocument(
                context = context,
                payload = payload.copy(selectedSections = setOf("unpaid", "paid")),
                plans = installmentPlans,
                allInstallments = allInstallments,
                userPreferences = userPreferences
            )
            sections.addAll(instDoc.sections)
        }

        if ("checks_debts" in payload.selectedSections) {
            val dueDebts = debts.filter { d ->
                val refDate = d.dueDateMillis ?: d.startDateMillis
                inRange(refDate, payload.startMillis, payload.endMillis)
            }.sortedBy { it.dueDateMillis ?: Long.MAX_VALUE }

            val rows = dueDebts.mapIndexed { idx, d ->
                val rem = (d.totalAmount - d.paidAmount).coerceAtLeast(0L)
                val isSettled = d.status == DebtStatus.SETTLED || rem == 0L
                val typeStr = context.getString(d.type.titleRes)
                listOf(
                    PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true),
                    PrintCell(if (d.isCheck) context.getString(R.string.print_debt_detail_check_type, typeStr) else typeStr),
                    PrintCell(fmtTextDigits(d.personOrCompanyName, currency), isBold = true),
                    PrintCell(fmtDate(d.dueDateMillis ?: d.startDateMillis, currency), isNumericOrDate = true),
                    PrintCell(fmtMoney(d.totalAmount, currency), isNumericOrDate = true),
                    PrintCell(fmtMoney(rem, currency), isNumericOrDate = true, isBold = true, tone = if (isSettled) PrintTone.POSITIVE else PrintTone.WARNING)
                )
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_cal_sec_debts),
                    badge = context.getString(R.string.common_item_count, fmtNum(rows.size, currency)),
                    headers = listOf(
                        context.getString(R.string.print_col_row),
                        context.getString(R.string.print_col_type),
                        context.getString(R.string.print_col_title_desc),
                        context.getString(R.string.print_col_date),
                        context.getString(R.string.print_col_total),
                        context.getString(R.string.print_col_remaining)
                    ),
                    rows = rows,
                    emptyMessage = context.getString(R.string.print_cal_empty_obligations)
                )
            )
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_cal_doc_title, payload.dateRangeLabel.ifBlank { context.getString(R.string.home_calendar_cd) }),
            subtitle = context.getString(R.string.print_cal_doc_sub),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_tx_summary_income), fmtMoney(inc, currency), PrintTone.POSITIVE),
                PrintKpiItem(context.getString(R.string.print_tx_summary_expense), fmtMoney(exp, currency), PrintTone.NEGATIVE),
                PrintKpiItem(
                    context.getString(R.string.installments_title),
                    context.getString(R.string.print_cal_inst_count_val, fmtNum(allInstallments.count { inRange(it.dueDateMillis, payload.startMillis, payload.endMillis) }, currency)),
                    PrintTone.INFO
                )
            ),
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 10. BUDGETS DOCUMENT
    // ------------------------------------------------------------------
    fun buildBudgetsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        budgets: List<BudgetEntity>,
        categories: List<CategoryEntity>,
        monthlyExpenses: List<TransactionEntity>,
        monthTitle: String,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val categoryMap = categories.associateBy { it.id }
        val totalBudget = budgets.sumOf { it.monthlyAmount }
        val totalSpent = budgets.sumOf { b ->
            monthlyExpenses.filter { it.categoryId == b.categoryId }.sumOf { it.amount }
        }
        val sections = mutableListOf<PrintSectionBlock>()

        if ("budgets_status" in payload.selectedSections) {
            val rows = budgets.mapIndexed { idx, b ->
                val catName = categoryMap[b.categoryId]?.name ?: context.getString(R.string.backup_fallback_category)
                val spent = monthlyExpenses.filter { it.categoryId == b.categoryId }.sumOf { it.amount }
                val rem = b.monthlyAmount - spent
                val percent = if (b.monthlyAmount > 0L) ((spent.toDouble() / b.monthlyAmount.toDouble()) * 100).toInt() else 0
                val tone = when {
                    percent >= 100 -> PrintTone.NEGATIVE
                    percent >= b.warningThresholdPercent -> PrintTone.WARNING
                    else -> PrintTone.POSITIVE
                }
                listOf(
                    PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true),
                    PrintCell(catName, isBold = true),
                    PrintCell(fmtMoney(b.monthlyAmount, currency), isNumericOrDate = true),
                    PrintCell(fmtMoney(spent, currency), isNumericOrDate = true, tone = tone),
                    PrintCell(fmtMoney(rem, currency, showSign = true), isNumericOrDate = true, isBold = true, tone = if (rem >= 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE),
                    PrintCell(PersianNumberFormatter.formatPercent(percent, currency.isEnglishDigits), isNumericOrDate = true, tone = tone)
                )
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_budget_table_title, fmtNum(rows.size, currency)),
                    badge = context.getString(R.string.print_row_count, fmtNum(rows.size, currency)),
                    headers = listOf(
                        context.getString(R.string.print_col_row),
                        context.getString(R.string.print_col_category),
                        context.getString(R.string.print_budget_col_limit),
                        context.getString(R.string.print_budget_col_spent),
                        context.getString(R.string.print_budget_col_rem),
                        context.getString(R.string.print_budget_sum_pct)
                    ),
                    rows = rows,
                    footerSummary = context.getString(R.string.print_budget_footer_sum, fmtMoney(totalBudget, currency), fmtMoney(totalSpent, currency)),
                    emptyMessage = context.getString(R.string.print_budget_empty)
                )
            )
        }

        if ("expenses_detail" in payload.selectedSections) {
            val budgetCatIds = budgets.map { it.categoryId }.toSet()
            val detailRows = monthlyExpenses.filter { it.categoryId in budgetCatIds }
                .sortedByDescending { it.dateMillis }
                .mapIndexed { idx, tx ->
                    listOf(
                        PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true),
                        PrintCell(fmtDate(tx.dateMillis, currency), isNumericOrDate = true),
                        PrintCell(tx.categoryId?.let { categoryMap[it]?.name } ?: "—"),
                        PrintCell(fmtTextDigits(tx.title.ifBlank { context.getString(R.string.enum_tx_expense) }, currency), isBold = true),
                        PrintCell(fmtMoney(tx.amount, currency), isNumericOrDate = true, tone = PrintTone.NEGATIVE)
                    )
                }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_budget_exp_detail_title),
                    badge = context.getString(R.string.chart_pie_tx_count, fmtNum(detailRows.size, currency)),
                    headers = listOf(
                        context.getString(R.string.print_col_row),
                        context.getString(R.string.print_col_date),
                        context.getString(R.string.print_col_category),
                        context.getString(R.string.print_col_title_desc),
                        context.getString(R.string.print_col_amount)
                    ),
                    rows = detailRows
                )
            )
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_budget_doc_title, monthTitle),
            subtitle = context.getString(R.string.print_budget_doc_sub),
            dateRangeLabel = monthTitle,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_budget_sum_total), fmtMoney(totalBudget, currency), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_budget_sum_spent), fmtMoney(totalSpent, currency), PrintTone.WARNING),
                PrintKpiItem(context.getString(R.string.print_budget_sum_rem), fmtMoney(totalBudget - totalSpent, currency, showSign = true), if (totalBudget >= totalSpent) PrintTone.POSITIVE else PrintTone.NEGATIVE)
            ),
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 11. GOALS DOCUMENT
    // ------------------------------------------------------------------
    fun buildGoalsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        goals: List<FinancialGoalEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val includeActive = "active_goals" in payload.selectedSections
        val includeCompleted = "completed_goals" in payload.selectedSections

        val filtered = goals.filter { g ->
            val done = g.isCompleted || (g.targetAmount > 0L && g.currentAmount >= g.targetAmount)
            (includeActive && !done) || (includeCompleted && done)
        }

        val totalTarget = filtered.sumOf { it.targetAmount }
        val totalSaved = filtered.sumOf { it.currentAmount }

        val headers = buildList {
            add(context.getString(R.string.print_col_row))
            add(context.getString(R.string.print_goals_col_title))
            add(context.getString(R.string.print_goals_col_target))
            add(context.getString(R.string.print_goals_col_saved))
            add(context.getString(R.string.print_col_remaining))
            add(context.getString(R.string.print_goals_col_pct))
            add(context.getString(R.string.print_col_due_date))
            if (payload.includeNotes) add(context.getString(R.string.print_col_notes))
        }
        val rows = filtered.mapIndexed { idx, g ->
            val rem = (g.targetAmount - g.currentAmount).coerceAtLeast(0L)
            val pct = if (g.targetAmount > 0L) ((g.currentAmount.toDouble() / g.targetAmount.toDouble()) * 100).toInt().coerceIn(0, 100) else 0
            val done = g.isCompleted || rem == 0L
            buildList {
                add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                add(PrintCell(fmtTextDigits(g.title, currency), isBold = true))
                add(PrintCell(fmtMoney(g.targetAmount, currency), isNumericOrDate = true))
                add(PrintCell(fmtMoney(g.currentAmount, currency), isNumericOrDate = true, tone = PrintTone.POSITIVE))
                add(PrintCell(fmtMoney(rem, currency), isNumericOrDate = true, tone = if (done) PrintTone.POSITIVE else PrintTone.INFO))
                add(PrintCell(PersianNumberFormatter.formatPercent(pct, currency.isEnglishDigits), isNumericOrDate = true, isBold = true, tone = if (done) PrintTone.POSITIVE else PrintTone.INFO))
                add(PrintCell(fmtDate(g.deadlineMillis, currency), isNumericOrDate = true))
                if (payload.includeNotes) add(PrintCell(fmtTextDigits(g.note.ifBlank { "—" }, currency)))
            }
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_goals_doc_title),
            subtitle = context.getString(R.string.print_goals_doc_sub),
            dateRangeLabel = context.getString(R.string.print_acc_current_status),
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_goals_sum_target), fmtMoney(totalTarget, currency), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_goals_sum_saved), fmtMoney(totalSaved, currency), PrintTone.POSITIVE),
                PrintKpiItem(context.getString(R.string.print_goals_remain_to_goal), fmtMoney((totalTarget - totalSaved).coerceAtLeast(0L), currency), PrintTone.WARNING)
            ),
            sections = listOf(
                PrintSectionBlock(
                    title = context.getString(R.string.print_goals_table_title, fmtNum(rows.size, currency)),
                    badge = context.getString(R.string.print_goals_badge_count, fmtNum(rows.size, currency)),
                    headers = headers,
                    rows = rows,
                    emptyMessage = context.getString(R.string.print_goals_empty)
                )
            )
        )
    }

    // ------------------------------------------------------------------
    // 12. ASSETS DOCUMENT
    // ------------------------------------------------------------------
    fun buildAssetsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        assets: List<AssetEntity>,
        netWorth: Long,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val totalAssetsVal = assets.sumOf { it.estimatedValue }
        val sections = mutableListOf<PrintSectionBlock>()

        if ("net_worth_summary" in payload.selectedSections) {
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_assets_wealth_title),
                    badge = context.getString(R.string.print_assets_wealth_badge),
                    headers = listOf(
                        context.getString(R.string.print_col_title_desc),
                        context.getString(R.string.print_col_amount)
                    ),
                    rows = listOf(
                        listOf(PrintCell(context.getString(R.string.print_assets_sum_total), isBold = true), PrintCell(fmtMoney(totalAssetsVal, currency), isNumericOrDate = true, tone = PrintTone.INFO)),
                        listOf(PrintCell(context.getString(R.string.print_assets_networth_full), isBold = true), PrintCell(fmtMoney(netWorth, currency), isNumericOrDate = true, isBold = true, tone = if (netWorth >= 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE))
                    )
                )
            )
        }

        if ("assets_list" in payload.selectedSections) {
            val headers = buildList {
                add(context.getString(R.string.print_col_row))
                add(context.getString(R.string.print_assets_col_name))
                add(context.getString(R.string.print_col_category))
                add(context.getString(R.string.print_assets_col_value))
                add(context.getString(R.string.print_col_date))
                if (payload.includeNotes) add(context.getString(R.string.print_col_notes))
            }
            val rows = assets.mapIndexed { idx, a ->
                buildList {
                    add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                    add(PrintCell(fmtTextDigits(a.name, currency), isBold = true))
                    add(PrintCell(context.getString(a.type.titleRes)))
                    add(PrintCell(fmtMoney(a.estimatedValue, currency), isNumericOrDate = true, isBold = true, tone = PrintTone.POSITIVE))
                    add(PrintCell(fmtDate(a.lastUpdateMillis, currency), isNumericOrDate = true))
                    if (payload.includeNotes) add(PrintCell(fmtTextDigits(a.notes.ifBlank { "—" }, currency)))
                }
            }
            sections.add(
                PrintSectionBlock(
                    title = context.getString(R.string.print_assets_table_title, fmtNum(rows.size, currency)),
                    badge = context.getString(R.string.print_assets_badge_count, fmtNum(rows.size, currency)),
                    headers = headers,
                    rows = rows,
                    footerSummary = "${context.getString(R.string.print_assets_total_row)} ${fmtMoney(totalAssetsVal, currency)}",
                    emptyMessage = context.getString(R.string.print_assets_empty)
                )
            )
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_assets_doc_title),
            subtitle = context.getString(R.string.print_assets_doc_sub),
            dateRangeLabel = context.getString(R.string.print_acc_current_status),
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_assets_sum_total), fmtMoney(totalAssetsVal, currency), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_assets_networth), fmtMoney(netWorth, currency), if (netWorth >= 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE),
                PrintKpiItem(context.getString(R.string.print_assets_sum_count), context.getString(R.string.common_item_count, fmtNum(assets.size, currency)), PrintTone.NEUTRAL)
            ),
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 13. CHAND ROOZ (چندروز؟) DOCUMENT
    // ------------------------------------------------------------------
    fun buildChandRoozDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        records: List<ChandRoozRecordEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val allowedCategories = buildSet {
            if ("mission" in payload.selectedSections) add(ChandRoozCategory.MISSION)
            if ("leave" in payload.selectedSections) add(ChandRoozCategory.LEAVE)
            if ("sick" in payload.selectedSections) add(ChandRoozCategory.SICK_LEAVE)
            if ("bank" in payload.selectedSections) add(ChandRoozCategory.BANK)
            if ("other" in payload.selectedSections) add(ChandRoozCategory.OTHER)
        }

        val filtered = records.filter { rec ->
            rec.category in allowedCategories &&
                (inRange(rec.startDateMillis, payload.startMillis, payload.endMillis) ||
                    inRange(rec.endDateMillis, payload.startMillis, payload.endMillis))
        }.sortedByDescending { it.startDateMillis }

        val totalDays = filtered.sumOf { it.daysCount }
        val missionDays = filtered.filter { it.category == ChandRoozCategory.MISSION }.sumOf { it.daysCount }
        val leaveDays = filtered.filter { it.category == ChandRoozCategory.LEAVE }.sumOf { it.daysCount }
        val sickDays = filtered.filter { it.category == ChandRoozCategory.SICK_LEAVE }.sumOf { it.daysCount }
        val bankCount = filtered.count { it.category == ChandRoozCategory.BANK }

        val kpis = listOf(
            PrintKpiItem(
                context.getString(R.string.print_chandrooz_sum_days),
                context.getString(R.string.print_chandrooz_days_val, fmtNum(totalDays, currency)),
                PrintTone.INFO
            ),
            PrintKpiItem(
                context.getString(R.string.print_chandrooz_mission_leave_kpi),
                context.getString(R.string.print_chandrooz_pair_days, fmtNum(missionDays, currency), fmtNum(leaveDays, currency)),
                PrintTone.POSITIVE
            ),
            PrintKpiItem(
                context.getString(R.string.print_chandrooz_sick_bank_kpi),
                context.getString(R.string.print_chandrooz_sick_bank_val, fmtNum(sickDays, currency), fmtNum(bankCount, currency)),
                PrintTone.WARNING
            )
        )

        val headers = buildList {
            add(context.getString(R.string.print_col_row))
            add(context.getString(R.string.print_col_category))
            add(context.getString(R.string.print_chandrooz_col_subject))
            add(context.getString(R.string.print_col_date))
            add(context.getString(R.string.print_chandrooz_col_days))
            add(context.getString(R.string.print_chandrooz_col_location))
            if (payload.includeNotes) add(context.getString(R.string.print_col_notes))
        }
        val rows = filtered.mapIndexed { idx, rec ->
            val catTitle = if (rec.category == ChandRoozCategory.OTHER && rec.customCategory.isNotBlank()) {
                rec.customCategory
            } else {
                context.getString(rec.category.titleRes)
            }

            val dateText = if (rec.isRange && fmtDate(rec.startDateMillis, currency) != fmtDate(rec.endDateMillis, currency)) {
                context.getString(R.string.print_debt_detail_date_range, fmtDate(rec.startDateMillis, currency), fmtDate(rec.endDateMillis, currency))
            } else {
                fmtDate(rec.startDateMillis, currency)
            }
            buildList {
                add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                add(PrintCell(catTitle, isBold = true, tone = PrintTone.INFO))
                add(PrintCell(fmtTextDigits(rec.title, currency), isBold = true))
                add(PrintCell(dateText, isNumericOrDate = true))
                add(PrintCell(context.getString(R.string.print_chandrooz_days_val, fmtNum(rec.daysCount, currency)), isNumericOrDate = true, isBold = true))
                add(PrintCell(fmtTextDigits(rec.location.ifBlank { "—" }, currency)))
                if (payload.includeNotes) add(PrintCell(fmtTextDigits(rec.note.ifBlank { "—" }, currency)))
            }
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_chandrooz_doc_title),
            subtitle = context.getString(R.string.print_chandrooz_doc_sub),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = kpis,
            sections = listOf(
                PrintSectionBlock(
                    title = context.getString(R.string.print_chandrooz_sec_records),
                    badge = context.getString(R.string.print_chandrooz_badge_events, fmtNum(rows.size, currency)),
                    headers = headers,
                    rows = rows,
                    footerSummary = context.getString(R.string.print_chandrooz_footer_sum, fmtNum(totalDays, currency)),
                    emptyMessage = context.getString(R.string.print_chandrooz_empty)
                )
            )
        )
    }

    // ------------------------------------------------------------------
    // 14. CHECKLISTS DOCUMENT
    // ------------------------------------------------------------------
    fun buildChecklistsDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        checklists: List<ChecklistEntity>,
        allItems: List<ChecklistItemEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val includeUnchecked = "unchecked" in payload.selectedSections
        val includeChecked = "checked" in payload.selectedSections

        val sections = checklists.mapNotNull { list ->
            val items = allItems.filter { item ->
                item.checklistId == list.id &&
                    ((includeUnchecked && !item.isChecked) || (includeChecked && item.isChecked))
            }
            if (items.isEmpty()) return@mapNotNull null
            val estSum = items.sumOf { it.estimatedAmount }
            val rows = items.mapIndexed { idx, item ->
                listOf(
                    PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true),
                    PrintCell(
                        if (item.isChecked) context.getString(R.string.print_checklist_status_done) else context.getString(R.string.print_checklist_status_todo),
                        tone = if (item.isChecked) PrintTone.POSITIVE else PrintTone.WARNING
                    ),
                    PrintCell(fmtTextDigits(item.text, currency), isBold = true),
                    PrintCell(if (item.estimatedAmount > 0L) fmtMoney(item.estimatedAmount, currency) else "—", isNumericOrDate = true)
                )
            }
            val localizedCategory = context.getString(checklistCategoryLabelRes(list.category))
            PrintSectionBlock(
                title = context.getString(R.string.print_checklist_sec_title, list.title, localizedCategory),
                badge = context.getString(R.string.common_item_count, fmtNum(rows.size, currency)),
                headers = listOf(
                    context.getString(R.string.print_col_row),
                    context.getString(R.string.print_col_status),
                    context.getString(R.string.print_checklist_col_item),
                    context.getString(R.string.print_checklist_col_est)
                ),
                rows = rows,
                footerSummary = if (estSum > 0L) context.getString(R.string.print_checklist_footer_sum, fmtMoney(estSum, currency)) else ""
            )
        }

        val totalEst = checklists.flatMap { l ->
            allItems.filter { it.checklistId == l.id && ((includeUnchecked && !it.isChecked) || (includeChecked && it.isChecked)) }
        }.sumOf { it.estimatedAmount }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_checklist_doc_title),
            subtitle = context.getString(R.string.print_checklist_doc_sub),
            dateRangeLabel = context.getString(R.string.print_acc_current_status),
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_checklist_sum_lists), context.getString(R.string.checklist_all_count, fmtNum(sections.size, currency)), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_checklist_sum_est), fmtMoney(totalEst, currency), PrintTone.POSITIVE)
            ),
            sections = sections
        )
    }

    // ------------------------------------------------------------------
    // 15. REMINDERS DOCUMENT
    // ------------------------------------------------------------------
    fun buildRemindersDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        reminders: List<ReminderEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val includeActive = "active_reminders" in payload.selectedSections
        val includeCompleted = "completed_reminders" in payload.selectedSections

        val filtered = reminders.filter { r ->
            ((includeActive && !r.isCompleted) || (includeCompleted && r.isCompleted)) &&
                inRange(r.dueDateTimeMillis, payload.startMillis, payload.endMillis)
        }.sortedBy { it.dueDateTimeMillis }

        val headers = buildList {
            add(context.getString(R.string.print_col_row))
            add(context.getString(R.string.print_rem_col_title))
            add(context.getString(R.string.print_col_category))
            add(context.getString(R.string.print_rem_col_due_time))
            add(context.getString(R.string.print_col_status))
            if (payload.includeNotes) add(context.getString(R.string.print_col_notes))
        }
        val rows = filtered.mapIndexed { idx, r ->
            buildList {
                add(PrintCell(fmtNum(idx + 1, currency), isNumericOrDate = true))
                add(PrintCell(fmtTextDigits(r.title, currency), isBold = true))
                add(PrintCell(context.getString(r.targetType.titleRes)))
                add(PrintCell(fmtDate(r.dueDateTimeMillis, currency), isNumericOrDate = true))
                add(
                    PrintCell(
                        when {
                            r.isCompleted -> context.getString(R.string.print_rem_status_done)
                            r.isEnabled -> context.getString(R.string.print_rem_status_active)
                            else -> context.getString(R.string.print_rem_inactive)
                        },
                        tone = if (r.isCompleted) PrintTone.POSITIVE else if (r.isEnabled) PrintTone.INFO else PrintTone.NEUTRAL
                    )
                )
                if (payload.includeNotes) add(PrintCell(fmtTextDigits(r.description.ifBlank { "—" }, currency)))
            }
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_rem_doc_title),
            subtitle = context.getString(R.string.print_rem_doc_sub),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_col_count), context.getString(R.string.reminders_count, fmtNum(rows.size, currency)), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_rem_sum_active), context.getString(R.string.common_item_count, fmtNum(filtered.count { !it.isCompleted && it.isEnabled }, currency)), PrintTone.WARNING)
            ),
            sections = listOf(
                PrintSectionBlock(
                    title = context.getString(R.string.print_rem_doc_title),
                    badge = context.getString(R.string.common_item_count, fmtNum(rows.size, currency)),
                    headers = headers,
                    rows = rows,
                    emptyMessage = context.getString(R.string.print_rem_empty_active)
                )
            )
        )
    }

    // ------------------------------------------------------------------
    // 16. HOME COMPREHENSIVE MULTI-SECTION REPORT
    // ------------------------------------------------------------------
    fun buildHomeMasterDocument(
        context: Context,
        payload: PrintConfirmationPayload,
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        debts: List<DebtEntity>,
        installmentPlans: List<InstallmentPlanEntity>,
        allInstallments: List<InstallmentEntity>,
        budgets: List<BudgetEntity>,
        goals: List<FinancialGoalEntity>,
        assets: List<AssetEntity>,
        netWorth: Long,
        chandRoozRecords: List<ChandRoozRecordEntity>,
        userPreferences: UserPreferences
    ): PrintableReportDocument {
        val currency = userPreferences.currency
        val sections = mutableListOf<PrintSectionBlock>()

        val filteredTxs = transactions.filter { inRange(it.dateMillis, payload.startMillis, payload.endMillis) }
        val totalBalance = accounts.filter { it.isActive }.sumOf { it.balance }
        val inc = filteredTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val exp = filteredTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }

        if ("accounts" in payload.selectedSections) {
            sections.addAll(
                buildAccountsDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("active_accounts", "card_details")),
                    accounts = accounts,
                    userPreferences = userPreferences
                ).sections
            )
        }
        if ("transactions" in payload.selectedSections) {
            sections.addAll(
                buildTransactionsDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("income", "expense", "transfer")),
                    transactions = transactions,
                    accounts = accounts,
                    categories = categories,
                    userPreferences = userPreferences
                ).sections
            )
        }
        if ("debts" in payload.selectedSections) {
            sections.addAll(
                buildDebtsDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("debts_owe", "receivables", "active_only", "settled_only")),
                    debts = debts,
                    userPreferences = userPreferences
                ).sections
            )
        }
        if ("checks" in payload.selectedSections) {
            sections.addAll(
                buildChecksDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("pending_checks", "settled_checks")),
                    debts = debts,
                    userPreferences = userPreferences
                ).sections
            )
        }
        if ("installments" in payload.selectedSections) {
            sections.addAll(
                buildInstallmentsDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("unpaid", "paid", "plans_summary")),
                    plans = installmentPlans,
                    allInstallments = allInstallments,
                    userPreferences = userPreferences
                ).sections
            )
        }
        if ("budgets" in payload.selectedSections) {
            val currentP = PersianDateHelper.getCurrentPersianDate()
            val startM = PersianDateHelper.getStartOfMonthMillis(currentP.year, currentP.month)
            val endM = PersianDateHelper.getEndOfMonthMillis(currentP.year, currentP.month)
            val monthKey = "${currentP.year}-${currentP.month.toString().padStart(2, '0')}"
            val currentBudgets = budgets.filter { it.monthKey == monthKey }.ifEmpty { budgets }
            val monthExp = transactions.filter { it.type == TransactionType.EXPENSE && it.dateMillis in startM..endM }
            sections.addAll(
                buildBudgetsDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("budgets_status")),
                    budgets = currentBudgets,
                    categories = categories,
                    monthlyExpenses = monthExp,
                    monthTitle = PersianDateHelper.getMonthName(currentP.month),
                    userPreferences = userPreferences
                ).sections
            )
        }
        if ("goals" in payload.selectedSections) {
            sections.addAll(
                buildGoalsDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("active_goals", "completed_goals")),
                    goals = goals,
                    userPreferences = userPreferences
                ).sections
            )
        }
        if ("assets" in payload.selectedSections) {
            sections.addAll(
                buildAssetsDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("assets_list")),
                    assets = assets,
                    netWorth = netWorth,
                    userPreferences = userPreferences
                ).sections
            )
        }
        if ("chandrooz" in payload.selectedSections) {
            sections.addAll(
                buildChandRoozDocument(
                    context = context,
                    payload = payload.copy(selectedSections = setOf("mission", "leave", "sick", "bank", "other")),
                    records = chandRoozRecords,
                    userPreferences = userPreferences
                ).sections
            )
        }

        return PrintableReportDocument(
            documentTitle = context.getString(R.string.print_home_doc_title),
            subtitle = context.getString(R.string.print_home_doc_sub),
            dateRangeLabel = payload.dateRangeLabel,
            currency = currency,
            fontFamily = userPreferences.fontFamily,
            showFrame = payload.includeFrame,
            showSummary = payload.includeSummary,
            kpis = listOf(
                PrintKpiItem(context.getString(R.string.print_home_sum_accounts), fmtMoney(totalBalance, currency), PrintTone.INFO),
                PrintKpiItem(context.getString(R.string.print_home_sum_income), fmtMoney(inc, currency), PrintTone.POSITIVE),
                PrintKpiItem(context.getString(R.string.print_home_sum_expense), fmtMoney(exp, currency), PrintTone.NEGATIVE),
                PrintKpiItem(context.getString(R.string.print_home_sum_networth), fmtMoney(netWorth, currency), if (netWorth >= 0L) PrintTone.POSITIVE else PrintTone.NEGATIVE)
            ),
            sections = sections
        )
    }
}
