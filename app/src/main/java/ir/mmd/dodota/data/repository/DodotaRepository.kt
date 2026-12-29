package ir.mmd.dodota.data.repository

import android.content.Context
import androidx.room.withTransaction
import ir.mmd.dodota.data.local.DodotaDatabase
import ir.mmd.dodota.data.model.*
import ir.mmd.dodota.ui.widget.WidgetUpdater
import ir.mmd.dodota.util.AlarmScheduler
import ir.mmd.dodota.util.PersianDateHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

class DodotaRepository(
    private val db: DodotaDatabase,
    private val alarmScheduler: AlarmScheduler? = null,
    private val appContext: Context? = null
) {

    private companion object {
        val timeFormatThreadLocal = object : ThreadLocal<java.text.SimpleDateFormat>() {
            override fun initialValue(): java.text.SimpleDateFormat =
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        }
    }

    private val accountDao = db.accountDao()
    private val transactionDao = db.transactionDao()
    private val categoryDao = db.categoryDao()
    private val debtDao = db.debtDao()
    private val installmentDao = db.installmentDao()
    private val recurringDao = db.recurringDao()
    private val reminderDao = db.reminderDao()
    private val budgetDao = db.budgetDao()
    private val goalDao = db.goalDao()
    private val assetDao = db.assetDao()
    private val chandRoozDao = db.chandRoozDao()

    // ----------------------------------------------------
    // ACCOUNTS
    // ----------------------------------------------------
    val allActiveAccounts: Flow<List<AccountEntity>> = accountDao.getAllActiveAccounts().distinctUntilChanged()
    val allAccounts: Flow<List<AccountEntity>> = accountDao.getAllAccounts().distinctUntilChanged()

    fun getAccountFlow(id: Long): Flow<AccountEntity?> = accountDao.getAccountByIdFlow(id)

    suspend fun getAccount(id: Long): AccountEntity? = accountDao.getAccountById(id)

    suspend fun insertAccount(account: AccountEntity): Long = accountDao.insertAccount(account)

    suspend fun updateAccount(account: AccountEntity) = accountDao.updateAccount(account)

    suspend fun deleteAccountSafely(account: AccountEntity) {
        db.withTransaction {
            accountDao.deactivateAccount(account.id)
        }
    }

    suspend fun deleteAccount(account: AccountEntity) {
        accountDao.deleteAccount(account)
    }

    // ----------------------------------------------------
    // TRANSACTIONS & BALANCE CONSISTENCY
    // ----------------------------------------------------
    val allTransactions: Flow<List<TransactionEntity>> = transactionDao.getAllTransactions().distinctUntilChanged()
    val trashTransactions: Flow<List<TransactionEntity>> = transactionDao.getTrashTransactions().distinctUntilChanged()
    val recentTransactions: Flow<List<TransactionEntity>> = transactionDao.getRecentTransactions(10).distinctUntilChanged()

    suspend fun getTransaction(id: Long): TransactionEntity? = transactionDao.getTransactionById(id)

    fun getTransactionsForAccount(accId: Long): Flow<List<TransactionEntity>> =
        transactionDao.getTransactionsForAccount(accId)

    fun getTransactionsInRange(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>> =
        transactionDao.getTransactionsInRange(startMillis, endMillis)

    suspend fun addTransaction(transaction: TransactionEntity): Long {
        return db.withTransaction {
            val id = transactionDao.insertTransaction(transaction)
            // Adjust balance transactionally
            when (transaction.type) {
                TransactionType.INCOME -> {
                    accountDao.adjustBalance(transaction.accountId, transaction.amount)
                }
                TransactionType.EXPENSE -> {
                    accountDao.adjustBalance(transaction.accountId, -transaction.amount)
                }
                TransactionType.TRANSFER -> {
                    accountDao.adjustBalance(transaction.accountId, -transaction.amount)
                    transaction.targetAccountId?.let { targetId ->
                        accountDao.adjustBalance(targetId, transaction.amount)
                    }
                }
            }
            id
        }
    }

    suspend fun updateTransaction(oldTx: TransactionEntity, newTx: TransactionEntity) {
        db.withTransaction {
            // Revert old transaction balance impact
            when (oldTx.type) {
                TransactionType.INCOME -> accountDao.adjustBalance(oldTx.accountId, -oldTx.amount)
                TransactionType.EXPENSE -> accountDao.adjustBalance(oldTx.accountId, oldTx.amount)
                TransactionType.TRANSFER -> {
                    accountDao.adjustBalance(oldTx.accountId, oldTx.amount)
                    oldTx.targetAccountId?.let { targetId ->
                        accountDao.adjustBalance(targetId, -oldTx.amount)
                    }
                }
            }
            // Apply new transaction balance impact
            when (newTx.type) {
                TransactionType.INCOME -> accountDao.adjustBalance(newTx.accountId, newTx.amount)
                TransactionType.EXPENSE -> accountDao.adjustBalance(newTx.accountId, -newTx.amount)
                TransactionType.TRANSFER -> {
                    accountDao.adjustBalance(newTx.accountId, -newTx.amount)
                    newTx.targetAccountId?.let { targetId ->
                        accountDao.adjustBalance(targetId, newTx.amount)
                    }
                }
            }
            transactionDao.updateTransaction(newTx)
        }
    }

    suspend fun moveToTrash(tx: TransactionEntity) {
        db.withTransaction {
            // When moving to trash, revert the balance effect
            when (tx.type) {
                TransactionType.INCOME -> accountDao.adjustBalance(tx.accountId, -tx.amount)
                TransactionType.EXPENSE -> accountDao.adjustBalance(tx.accountId, tx.amount)
                TransactionType.TRANSFER -> {
                    accountDao.adjustBalance(tx.accountId, tx.amount)
                    tx.targetAccountId?.let { targetId ->
                        accountDao.adjustBalance(targetId, -tx.amount)
                    }
                }
            }
            transactionDao.moveToTrash(tx.id)
        }
    }

    suspend fun restoreFromTrash(tx: TransactionEntity) {
        db.withTransaction {
            // Re-apply balance impact
            when (tx.type) {
                TransactionType.INCOME -> accountDao.adjustBalance(tx.accountId, tx.amount)
                TransactionType.EXPENSE -> accountDao.adjustBalance(tx.accountId, -tx.amount)
                TransactionType.TRANSFER -> {
                    accountDao.adjustBalance(tx.accountId, -tx.amount)
                    tx.targetAccountId?.let { targetId ->
                        accountDao.adjustBalance(targetId, tx.amount)
                    }
                }
            }
            transactionDao.restoreFromTrash(tx.id)
        }
    }

    suspend fun deletePermanently(txId: Long) {
        transactionDao.deletePermanently(txId)
    }

    suspend fun emptyTrash() {
        transactionDao.emptyTrash()
    }

    // ----------------------------------------------------
    // CATEGORIES
    // ----------------------------------------------------
    val allCategories: Flow<List<CategoryEntity>> = categoryDao.getAllCategories().distinctUntilChanged()

    fun getCategoriesByType(type: TransactionType): Flow<List<CategoryEntity>> =
        categoryDao.getCategoriesByType(type)

    suspend fun insertCategory(category: CategoryEntity): Long = categoryDao.insertCategory(category)

    suspend fun updateCategory(category: CategoryEntity) = categoryDao.updateCategory(category)

    suspend fun deleteCategory(category: CategoryEntity) = categoryDao.deleteCategory(category)

    // ----------------------------------------------------
    // DEBTS & RECEIVABLES
    // ----------------------------------------------------
    val allDebts: Flow<List<DebtEntity>> = debtDao.getAllDebts().distinctUntilChanged()

    fun getDebtsByType(type: DebtType): Flow<List<DebtEntity>> = debtDao.getDebtsByType(type)

    fun getDebtFlow(id: Long): Flow<DebtEntity?> = debtDao.getDebtByIdFlow(id)

    fun getDebtPayments(debtId: Long): Flow<List<DebtPaymentEntity>> = debtDao.getPaymentsForDebt(debtId)

    suspend fun addDebt(debt: DebtEntity): Long = debtDao.insertDebt(debt)

    suspend fun updateDebt(debt: DebtEntity) = debtDao.updateDebt(debt)

    suspend fun recordDebtPayment(
        debt: DebtEntity,
        amount: Long,
        accountId: Long?,
        notes: String
    ) {
        val cancelledIds = mutableListOf<Long>()
        db.withTransaction {
            val payment = DebtPaymentEntity(
                debtId = debt.id,
                amount = amount,
                dateMillis = System.currentTimeMillis(),
                accountId = accountId,
                notes = notes
            )
            debtDao.insertDebtPayment(payment)
            debtDao.addPaidAmount(debt.id, amount)

            val updatedDebt = debtDao.getDebtById(debt.id)
            if (updatedDebt != null && updatedDebt.paidAmount >= updatedDebt.totalAmount) {
                debtDao.updateDebtStatus(debt.id, DebtStatus.SETTLED)
                val ids = reminderDao.getReminderIdsForTarget(ReminderTargetType.DEBT, debt.id)
                if (ids.isNotEmpty()) {
                    cancelledIds.addAll(ids)
                    reminderDao.deleteRemindersForTarget(ReminderTargetType.DEBT, debt.id)
                }
            }

            // Adjust selected account balance if provided
            if (accountId != null && accountId > 0) {
                if (debt.type == DebtType.DEBT_I_OWE) {
                    // Paying my debt reduces my account balance
                    accountDao.adjustBalance(accountId, -amount)
                } else {
                    // Someone paying their debt to me increases my account balance
                    accountDao.adjustBalance(accountId, amount)
                }
            }
        }
        cancelledIds.forEach { alarmScheduler?.cancelReminder(it) }
    }

    suspend fun deleteDebt(debt: DebtEntity) {
        val cancelledIds = db.withTransaction {
            val ids = reminderDao.getReminderIdsForTarget(ReminderTargetType.DEBT, debt.id)
            reminderDao.deleteRemindersForTarget(ReminderTargetType.DEBT, debt.id)
            debtDao.deleteDebt(debt)
            ids
        }
        cancelledIds.forEach { alarmScheduler?.cancelReminder(it) }
    }

    suspend fun deleteDebtPayment(debt: DebtEntity, payment: DebtPaymentEntity) {
        db.withTransaction {
            debtDao.deleteDebtPayment(payment)
            debtDao.addPaidAmount(debt.id, -payment.amount)
            val updatedDebt = debtDao.getDebtById(debt.id)
            if (updatedDebt != null && updatedDebt.paidAmount < updatedDebt.totalAmount) {
                debtDao.updateDebtStatus(debt.id, DebtStatus.ACTIVE)
            }
            if (payment.accountId != null && payment.accountId > 0) {
                if (debt.type == DebtType.DEBT_I_OWE) {
                    accountDao.adjustBalance(payment.accountId, payment.amount)
                } else {
                    accountDao.adjustBalance(payment.accountId, -payment.amount)
                }
            }
        }
    }

    // ----------------------------------------------------
    // INSTALLMENTS
    // ----------------------------------------------------
    val allInstallmentPlans: Flow<List<InstallmentPlanEntity>> = installmentDao.getAllPlans().distinctUntilChanged()
    val allInstallments: Flow<List<InstallmentEntity>> = installmentDao.getAllInstallments().distinctUntilChanged()
    val upcomingInstallments: Flow<List<InstallmentEntity>> = installmentDao.getUpcomingInstallments().distinctUntilChanged()

    fun getInstallmentPlanFlow(id: Long): Flow<InstallmentPlanEntity?> = installmentDao.getPlanByIdFlow(id)

    fun getInstallmentsForPlan(planId: Long): Flow<List<InstallmentEntity>> =
        installmentDao.getInstallmentsForPlan(planId)

    suspend fun updateInstallmentPlan(plan: InstallmentPlanEntity) {
        db.withTransaction {
            val oldPlan = installmentDao.getPlanById(plan.id)
            val existingInstallments = installmentDao.getInstallmentsForPlanSync(plan.id)
            val existingByIndex = existingInstallments.associateBy { it.installmentIndex }
            val existingPaidIndices = existingInstallments
                .filter { it.isPaid && it.installmentIndex in 1..plan.numberOfInstallments }
                .map { it.installmentIndex }
                .sorted()

            val targetPaidCount = plan.paidInstallments.coerceIn(0, plan.numberOfInstallments)
            val finalPaidIndices: Set<Int> = when {
                targetPaidCount == existingPaidIndices.size -> existingPaidIndices.toSet()
                targetPaidCount < existingPaidIndices.size -> existingPaidIndices.take(targetPaidCount).toSet()
                else -> {
                    val result = existingPaidIndices.toMutableSet()
                    for (idx in 1..plan.numberOfInstallments) {
                        if (result.size >= targetPaidCount) break
                        result.add(idx)
                    }
                    result
                }
            }

            val isAmountChanged = oldPlan == null || oldPlan.installmentAmount != plan.installmentAmount
            val isScheduleAnchorUnchanged = oldPlan != null &&
                oldPlan.startDateMillis == plan.startDateMillis &&
                oldPlan.dueDayOfMonth == plan.dueDayOfMonth

            installmentDao.deleteInstallmentsForPlan(plan.id)

            val basePersianDate = PersianDateHelper.fromMillis(plan.startDateMillis)
            val newInstallments = (1..plan.numberOfInstallments).map { index ->
                var m = basePersianDate.month + (index - 1)
                var y = basePersianDate.year
                while (m > 12) {
                    m -= 12
                    y += 1
                }
                val maxDays = PersianDateHelper.getDaysInPersianMonth(y, m)
                val day = plan.dueDayOfMonth.coerceIn(1, maxDays)
                val computedDueMillis = PersianDateHelper.toMillis(y, m, day, 10, 0)
                val prevItem = existingByIndex[index]
                val dueMillis = if (isScheduleAnchorUnchanged && prevItem != null) {
                    prevItem.dueDateMillis
                } else {
                    computedDueMillis
                }
                val isPaidNow = index in finalPaidIndices
                val itemAmount = if (!isAmountChanged && prevItem != null) prevItem.amount else plan.installmentAmount

                InstallmentEntity(
                    planId = plan.id,
                    installmentIndex = index,
                    amount = itemAmount,
                    dueDateMillis = dueMillis,
                    isPaid = isPaidNow,
                    paidDateMillis = if (isPaidNow) (prevItem?.paidDateMillis ?: dueMillis) else null,
                    transactionId = if (isPaidNow) prevItem?.transactionId else null
                )
            }
            val actualPaidCount = newInstallments.count { it.isPaid }
            val computedTotalAmount = if (newInstallments.isNotEmpty()) {
                newInstallments.sumOf { it.amount }
            } else {
                plan.numberOfInstallments * plan.installmentAmount
            }
            val finalPlan = plan.copy(
                totalAmount = computedTotalAmount,
                paidInstallments = actualPaidCount,
                isCompleted = actualPaidCount >= plan.numberOfInstallments && plan.numberOfInstallments > 0
            )
            installmentDao.updatePlan(finalPlan)
            installmentDao.insertInstallments(newInstallments)
        }
    }

    suspend fun updateInstallmentItem(installment: InstallmentEntity) {
        installmentDao.updateInstallment(installment)
    }

    suspend fun updateSingleInstallmentAndSyncPlan(
        plan: InstallmentPlanEntity,
        updatedInstallment: InstallmentEntity
    ) {
        db.withTransaction {
            installmentDao.updateInstallment(updatedInstallment)
            val allItems = installmentDao.getInstallmentsForPlanSync(plan.id)
            val actualPaidCount = allItems.count { it.isPaid }
            val totalAmount = allItems.sumOf { it.amount }
            val updatedPlan = plan.copy(
                totalAmount = totalAmount,
                paidInstallments = actualPaidCount,
                isCompleted = actualPaidCount >= plan.numberOfInstallments && plan.numberOfInstallments > 0
            )
            installmentDao.updatePlan(updatedPlan)
        }
    }

    suspend fun unpayInstallment(plan: InstallmentPlanEntity, installment: InstallmentEntity) {
        db.withTransaction {
            if (installment.transactionId != null) {
                val tx = transactionDao.getTransactionById(installment.transactionId)
                if (tx != null) {
                    transactionDao.deletePermanently(tx.id)
                    if (tx.accountId > 0) {
                        accountDao.adjustBalance(tx.accountId, tx.amount)
                    }
                }
            }
            val updatedInstallment = installment.copy(
                isPaid = false,
                paidDateMillis = null,
                transactionId = null
            )
            installmentDao.updateInstallment(updatedInstallment)
            val updatedPlan = plan.copy(
                paidInstallments = (plan.paidInstallments - 1).coerceAtLeast(0),
                isCompleted = false
            )
            installmentDao.updatePlan(updatedPlan)
        }
    }

    suspend fun createInstallmentPlan(
        plan: InstallmentPlanEntity,
        startDateMillis: Long,
        initialPaidCount: Int = 0,
        customAmounts: List<Long>? = null,
        intervalMonths: Int = 1
    ): Long {
        return db.withTransaction {
            val safePaid = initialPaidCount.coerceIn(0, plan.numberOfInstallments)
            val safeInterval = intervalMonths.coerceAtLeast(1)
            val basePersianDate = PersianDateHelper.fromMillis(startDateMillis)

            val resolvedSchedule = (1..plan.numberOfInstallments).map { index ->
                var m = basePersianDate.month + (index - 1) * safeInterval
                var y = basePersianDate.year
                while (m > 12) {
                    m -= 12
                    y += 1
                }
                val maxDays = PersianDateHelper.getDaysInPersianMonth(y, m)
                val day = plan.dueDayOfMonth.coerceIn(1, maxDays)
                val dueMillis = PersianDateHelper.toMillis(y, m, day, 10, 0)
                val itemAmount = customAmounts?.getOrNull(index - 1)?.takeIf { it > 0L } ?: plan.installmentAmount
                val isAlreadyPaid = index <= safePaid
                Triple(index, itemAmount, Pair(dueMillis, isAlreadyPaid))
            }

            val computedTotal = if (resolvedSchedule.isNotEmpty()) {
                resolvedSchedule.sumOf { it.second }
            } else {
                plan.totalAmount
            }

            val planToInsert = plan.copy(
                totalAmount = computedTotal,
                paidInstallments = safePaid,
                isCompleted = safePaid >= plan.numberOfInstallments && plan.numberOfInstallments > 0,
                startDateMillis = startDateMillis
            )
            val planId = installmentDao.insertPlan(planToInsert)

            val installments = resolvedSchedule.map { (index, itemAmount, dueAndPaid) ->
                val (dueMillis, isAlreadyPaid) = dueAndPaid
                InstallmentEntity(
                    planId = planId,
                    installmentIndex = index,
                    amount = itemAmount,
                    dueDateMillis = dueMillis,
                    isPaid = isAlreadyPaid,
                    paidDateMillis = if (isAlreadyPaid) dueMillis else null
                )
            }
            installmentDao.insertInstallments(installments)
            planId
        }
    }

    suspend fun payInstallment(
        plan: InstallmentPlanEntity,
        installment: InstallmentEntity,
        accountId: Long?
    ) {
        db.withTransaction {
            var txId: Long? = null
            if (plan.autoCreateExpense && accountId != null && accountId > 0) {
                val tx = TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = installment.amount,
                    accountId = accountId,
                    title = "قسط ${installment.installmentIndex} از ${plan.numberOfInstallments} (${plan.title})",
                    dateMillis = System.currentTimeMillis(),
                    installmentId = installment.id
                )
                txId = transactionDao.insertTransaction(tx)
                accountDao.adjustBalance(accountId, -installment.amount)
            }

            val updatedInstallment = installment.copy(
                isPaid = true,
                paidDateMillis = System.currentTimeMillis(),
                transactionId = txId
            )
            installmentDao.updateInstallment(updatedInstallment)

            val updatedPlan = plan.copy(
                paidInstallments = plan.paidInstallments + 1,
                isCompleted = (plan.paidInstallments + 1) >= plan.numberOfInstallments
            )
            installmentDao.updatePlan(updatedPlan)
        }
    }

    suspend fun deleteInstallmentPlan(plan: InstallmentPlanEntity) {
        val cancelledIds = db.withTransaction {
            val ids = reminderDao.getReminderIdsForTarget(ReminderTargetType.INSTALLMENT, plan.id)
            reminderDao.deleteRemindersForTarget(ReminderTargetType.INSTALLMENT, plan.id)
            installmentDao.deletePlan(plan)
            ids
        }
        cancelledIds.forEach { alarmScheduler?.cancelReminder(it) }
    }

    // ----------------------------------------------------
    // RECURRING TRANSACTIONS
    // ----------------------------------------------------
    val allRecurring: Flow<List<RecurringTransactionEntity>> = recurringDao.getAllRecurring().distinctUntilChanged()
    val allRecurringTransactions: Flow<List<RecurringTransactionEntity>> get() = allRecurring
    val activeRecurring: Flow<List<RecurringTransactionEntity>> = recurringDao.getActiveRecurring().distinctUntilChanged()

    suspend fun insertRecurring(item: RecurringTransactionEntity): Long = recurringDao.insertRecurring(item)
    suspend fun updateRecurring(item: RecurringTransactionEntity) = recurringDao.updateRecurring(item)
    suspend fun deleteRecurring(item: RecurringTransactionEntity) {
        val cancelledIds = db.withTransaction {
            val ids = reminderDao.getReminderIdsForTarget(ReminderTargetType.RECURRING, item.id)
            reminderDao.deleteRemindersForTarget(ReminderTargetType.RECURRING, item.id)
            recurringDao.deleteRecurring(item)
            ids
        }
        cancelledIds.forEach { alarmScheduler?.cancelReminder(it) }
    }

    // ----------------------------------------------------
    // REMINDERS
    // ----------------------------------------------------
    val allReminders: Flow<List<ReminderEntity>> = reminderDao.getAllReminders().distinctUntilChanged()
    val activeReminders: Flow<List<ReminderEntity>> = reminderDao.getActiveReminders().distinctUntilChanged()

    suspend fun insertReminder(reminder: ReminderEntity): Long = reminderDao.insertReminder(reminder)
    suspend fun updateReminder(reminder: ReminderEntity) {
        reminderDao.updateReminder(reminder)
        if (!reminder.isEnabled || reminder.isCompleted) {
            alarmScheduler?.cancelReminder(reminder.id)
        }
    }

    suspend fun deleteReminder(reminder: ReminderEntity) {
        reminderDao.deleteReminder(reminder)
        alarmScheduler?.cancelReminder(reminder.id)
    }

    suspend fun deleteRemindersForTarget(targetType: ReminderTargetType, targetId: Long) {
        val ids = db.withTransaction {
            val existingIds = reminderDao.getReminderIdsForTarget(targetType, targetId)
            reminderDao.deleteRemindersForTarget(targetType, targetId)
            existingIds
        }
        ids.forEach { alarmScheduler?.cancelReminder(it) }
    }

    suspend fun removeTargetReminders(targetType: ReminderTargetType, targetId: Long) {
        deleteRemindersForTarget(targetType, targetId)
    }

    suspend fun syncTargetReminder(
        targetType: ReminderTargetType,
        targetId: Long,
        title: String,
        description: String,
        dueDateTimeMillis: Long,
        offsetDays: Int = 0,
        enabled: Boolean = true
    ): Long? {
        val (oldIds, newId) = db.withTransaction {
            val existingIds = reminderDao.getReminderIdsForTarget(targetType, targetId)
            reminderDao.deleteRemindersForTarget(targetType, targetId)
            val createdId = if (enabled) {
                reminderDao.insertReminder(
                    ReminderEntity(
                        title = title,
                        description = description,
                        targetType = targetType,
                        targetId = targetId,
                        dueDateTimeMillis = dueDateTimeMillis,
                        reminderOffsetDays = offsetDays,
                        isEnabled = true,
                        isCompleted = false,
                        snoozedUntilMillis = null
                    )
                )
            } else {
                null
            }
            existingIds to createdId
        }
        oldIds.filter { it != newId }.forEach { alarmScheduler?.cancelReminder(it) }
        return newId
    }

    // ----------------------------------------------------
    // BUDGETS
    // ----------------------------------------------------
    val allBudgets: Flow<List<BudgetEntity>> = budgetDao.getAllBudgets().distinctUntilChanged()

    fun getBudgetsForMonth(monthKey: String): Flow<List<BudgetEntity>> =
        budgetDao.getBudgetsForMonth(monthKey)

    suspend fun getBudgetForCategorySync(categoryId: Long, monthKey: String): BudgetEntity? =
        budgetDao.getBudget(categoryId, monthKey)

    suspend fun getTransactionsInRangeSync(startMillis: Long, endMillis: Long): List<TransactionEntity> =
        transactionDao.getTransactionsInRangeSync(startMillis, endMillis)

    suspend fun saveBudget(budget: BudgetEntity): Long {
        if (budget.id == 0L) {
            val existing = budgetDao.getBudget(budget.categoryId, budget.monthKey)
            if (existing != null) {
                val updated = budget.copy(id = existing.id)
                budgetDao.updateBudget(updated)
                return existing.id
            }
        }
        return budgetDao.insertBudget(budget)
    }
    suspend fun deleteBudget(budget: BudgetEntity) = budgetDao.deleteBudget(budget)

    // ----------------------------------------------------
    // FINANCIAL GOALS
    // ----------------------------------------------------
    val allGoals: Flow<List<FinancialGoalEntity>> = goalDao.getAllGoals().distinctUntilChanged()

    suspend fun insertGoal(goal: FinancialGoalEntity): Long = goalDao.insertGoal(goal)
    suspend fun updateGoal(goal: FinancialGoalEntity) = goalDao.updateGoal(goal)
    suspend fun deleteGoal(goal: FinancialGoalEntity) = goalDao.deleteGoal(goal)

    suspend fun depositToGoal(goal: FinancialGoalEntity, amount: Long, accountId: Long?) {
        db.withTransaction {
            if (accountId != null && accountId > 0) {
                accountDao.adjustBalance(accountId, -amount)
                val tx = TransactionEntity(
                    type = TransactionType.EXPENSE,
                    amount = amount,
                    accountId = accountId,
                    title = "واریز به هدف پس‌انداز: ${goal.title}",
                    dateMillis = System.currentTimeMillis()
                )
                transactionDao.insertTransaction(tx)
            }
            goalDao.adjustGoalAmount(goal.id, amount)
            val updated = goalDao.getGoalById(goal.id)
            if (updated != null && updated.currentAmount >= updated.targetAmount) {
                goalDao.updateGoal(updated.copy(isCompleted = true))
            }
        }
    }

    suspend fun withdrawFromGoal(goal: FinancialGoalEntity, amount: Long, accountId: Long?) {
        db.withTransaction {
            if (accountId != null && accountId > 0) {
                accountDao.adjustBalance(accountId, amount)
                val tx = TransactionEntity(
                    type = TransactionType.INCOME,
                    amount = amount,
                    accountId = accountId,
                    title = "برداشت از هدف پس‌انداز: ${goal.title}",
                    dateMillis = System.currentTimeMillis()
                )
                transactionDao.insertTransaction(tx)
            }
            goalDao.adjustGoalAmount(goal.id, -amount)
            val updated = goalDao.getGoalById(goal.id)
            if (updated != null) {
                val safeCurrent = updated.currentAmount.coerceAtLeast(0L)
                val isStillCompleted = safeCurrent >= updated.targetAmount && updated.targetAmount > 0L
                goalDao.updateGoal(updated.copy(currentAmount = safeCurrent, isCompleted = isStillCompleted))
            }
        }
    }

    // ----------------------------------------------------
    // ASSETS & NET WORTH
    // ----------------------------------------------------
    val allAssets: Flow<List<AssetEntity>> = assetDao.getAllAssets().distinctUntilChanged()

    suspend fun insertAsset(asset: AssetEntity): Long = assetDao.insertAsset(asset)
    suspend fun updateAsset(asset: AssetEntity) = assetDao.updateAsset(asset)
    suspend fun deleteAsset(asset: AssetEntity) = assetDao.deleteAsset(asset)

    // Net Worth = Assets + Total Account Balances - Debts I Owe
    val netWorthFlow: Flow<Long> = combine(
        allActiveAccounts,
        allAssets,
        allDebts
    ) { accounts, assets, debts ->
        val accountsTotal = accounts.sumOf { it.balance }
        val assetsTotal = assets.sumOf { it.estimatedValue }
        val debtsTotal = debts.filter { it.type == DebtType.DEBT_I_OWE && it.status != DebtStatus.SETTLED }
            .sumOf { it.totalAmount - it.paidAmount }
        (accountsTotal + assetsTotal) - debtsTotal
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
    val netWorth: Flow<Long> get() = netWorthFlow

    // ----------------------------------------------------
    // CHECKLISTS
    // ----------------------------------------------------
    private val checklistDao = db.checklistDao()

    val allActiveChecklists: Flow<List<ChecklistEntity>> = checklistDao.getAllActiveChecklists().distinctUntilChanged()
    val allChecklistItems: Flow<List<ChecklistItemEntity>> = checklistDao.getAllChecklistItems().distinctUntilChanged()

    fun getItemsForChecklist(checklistId: Long): Flow<List<ChecklistItemEntity>> =
        checklistDao.getItemsForChecklist(checklistId)

    suspend fun insertChecklist(checklist: ChecklistEntity): Long {
        val id = checklistDao.insertChecklist(checklist)
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
        return id
    }

    suspend fun updateChecklist(checklist: ChecklistEntity) {
        checklistDao.updateChecklist(checklist)
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
    }

    suspend fun deleteChecklist(checklist: ChecklistEntity) {
        checklistDao.deleteChecklist(checklist)
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
    }

    suspend fun insertChecklistItem(item: ChecklistItemEntity): Long {
        val id = checklistDao.insertChecklistItem(item)
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
        return id
    }

    suspend fun updateChecklistItem(item: ChecklistItemEntity) {
        checklistDao.updateChecklistItem(item)
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
    }

    suspend fun deleteChecklistItem(item: ChecklistItemEntity) {
        checklistDao.deleteChecklistItem(item)
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
    }

    suspend fun clearCheckedItems(checklistId: Long) {
        checklistDao.clearCheckedItems(checklistId)
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
    }

    suspend fun toggleItemChecked(itemId: Long, isChecked: Boolean) {
        checklistDao.toggleItemChecked(itemId, isChecked)
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
    }

    // Convert a checklist item into an actual expense transaction
    suspend fun convertChecklistItemToExpense(
        item: ChecklistItemEntity,
        accountId: Long,
        categoryId: Long?,
        checklistTitle: String
    ): Long {
        val txId = db.withTransaction {
            val now = System.currentTimeMillis()
            val tx = TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = item.estimatedAmount,
                accountId = accountId,
                categoryId = categoryId,
                title = item.text,
                note = "از چک‌لیست: $checklistTitle",
                dateMillis = now,
                timeString = timeFormatThreadLocal.get()!!.format(java.util.Date(now))
            )
            val createdTxId = addTransaction(tx)
            checklistDao.updateChecklistItem(
                item.copy(
                    isChecked = true,
                    isExpenseConverted = true,
                    transactionId = createdTxId
                )
            )
            createdTxId
        }
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
        return txId
    }

    // ----------------------------------------------------
    // CHAND ROOZ (CHICHI PLUS)
    // ----------------------------------------------------
    val allChandRoozRecords: Flow<List<ChandRoozRecordEntity>> = chandRoozDao.getAllRecords().distinctUntilChanged()

    fun getChandRoozRecordsByCategory(category: ChandRoozCategory): Flow<List<ChandRoozRecordEntity>> =
        chandRoozDao.getRecordsByCategory(category)

    suspend fun getChandRoozRecord(id: Long): ChandRoozRecordEntity? = chandRoozDao.getRecordById(id)

    suspend fun insertChandRoozRecord(record: ChandRoozRecordEntity): Long =
        chandRoozDao.insertRecord(record)

    suspend fun updateChandRoozRecord(record: ChandRoozRecordEntity) =
        chandRoozDao.updateRecord(record)

    suspend fun deleteChandRoozRecord(record: ChandRoozRecordEntity) =
        chandRoozDao.deleteRecord(record)

    // Reset database completely
    suspend fun clearDatabase() {
        val cancelledIds = db.withTransaction {
            val allIds = reminderDao.getAllReminderIdsSync()
            accountDao.clearAll()
            transactionDao.clearAll()
            categoryDao.clearAll()
            debtDao.clearAll()
            debtDao.clearAllPayments()
            installmentDao.clearAllPlans()
            installmentDao.clearAllInstallments()
            recurringDao.clearAll()
            reminderDao.clearAll()
            budgetDao.clearAll()
            goalDao.clearAll()
            assetDao.clearAll()
            checklistDao.clearAllChecklists()
            checklistDao.clearAllChecklistItems()
            chandRoozDao.clearAll()
            allIds
        }
        cancelledIds.forEach { alarmScheduler?.cancelReminder(it) }
        appContext?.let { WidgetUpdater.refreshChecklistWidgets(it) }
    }
}

