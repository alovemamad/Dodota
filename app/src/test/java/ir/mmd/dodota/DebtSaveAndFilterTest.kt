package ir.mmd.dodota

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.mmd.dodota.data.local.DodotaDatabase
import ir.mmd.dodota.data.model.BudgetEntity
import ir.mmd.dodota.data.model.DebtEntity
import ir.mmd.dodota.data.model.DebtStatus
import ir.mmd.dodota.data.model.DebtType
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.PrintConfirmationPayload
import ir.mmd.dodota.util.DodotaPrintBuilders
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DebtSaveAndFilterTest {

    private lateinit var context: Context
    private lateinit var db: DodotaDatabase
    private lateinit var repository: DodotaRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, DodotaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = DodotaRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun addingMoreThanThreeDebts_includingCheckKeywords_persistsAllAsDebts() = runBlocking {
        val now = 1_760_000_000_000L
        val samples = listOf(
            DebtEntity(type = DebtType.DEBT_I_OWE, personOrCompanyName = "بدهی ۱", totalAmount = 100_000L, dueDateMillis = now, isCheck = false),
            DebtEntity(type = DebtType.DEBT_I_OWE, personOrCompanyName = "بدهی ۲", totalAmount = 200_000L, dueDateMillis = now + 1, isCheck = false),
            DebtEntity(type = DebtType.DEBT_I_OWE, personOrCompanyName = "بدهی ۳", totalAmount = 300_000L, dueDateMillis = now + 2, isCheck = false),
            DebtEntity(type = DebtType.DEBT_I_OWE, personOrCompanyName = "چکاب پزشکی", totalAmount = 400_000L, dueDateMillis = now + 3, isCheck = false),
            DebtEntity(type = DebtType.DEBT_I_OWE, personOrCompanyName = "خرید لوازم", totalAmount = 500_000L, dueDateMillis = now + 4, notes = "با چک تسویه میشه", isCheck = false),
            DebtEntity(type = DebtType.DEBT_I_OWE, personOrCompanyName = "بدهی ۶", totalAmount = 600_000L, dueDateMillis = now + 5, isCheck = false, status = DebtStatus.ACTIVE),
            DebtEntity(type = DebtType.DEBT_I_OWE, personOrCompanyName = "چک اجاره", totalAmount = 700_000L, dueDateMillis = now + 6, isCheck = true, checkNumber = "123456")
        )

        samples.forEach { repository.addDebt(it) }

        val all = repository.allDebts.first()
        assertEquals(7, all.size)

        val nonCheckDebts = all.filter { !it.isCheck }
        val checks = all.filter { it.isCheck }

        assertEquals(6, nonCheckDebts.size)
        assertTrue(nonCheckDebts.any { it.personOrCompanyName == "چکاب پزشکی" })
        assertTrue(nonCheckDebts.any { it.personOrCompanyName == "خرید لوازم" })
        assertEquals(1, checks.size)
        assertEquals("چک اجاره", checks.single().personOrCompanyName)

        // Verify print builders agree strictly on isCheck
        val checksDoc = DodotaPrintBuilders.buildChecksDocument(
            context = context,
            payload = PrintConfirmationPayload(
                selectedSections = setOf("pending_checks", "settled_checks"),
                startMillis = null,
                endMillis = null,
                dateRangeLabel = "",
                includeSummary = true,
                includeFrame = true,
                includeNotes = true
            ),
            debts = all,
            userPreferences = UserPreferences()
        )
        assertEquals(1, checksDoc.sections.sumOf { it.rows.size })

        val debtsDoc = DodotaPrintBuilders.buildDebtsDocument(
            context = context,
            payload = PrintConfirmationPayload(
                selectedSections = setOf("debts_owe", "debts_receivable", "active_only", "settled_only"),
                startMillis = null,
                endMillis = null,
                dateRangeLabel = "",
                includeSummary = true,
                includeFrame = true,
                includeNotes = true
            ),
            debts = all,
            userPreferences = UserPreferences()
        )
        assertEquals(6, debtsDoc.sections.sumOf { it.rows.size })
    }

    @Test
    fun saveBudget_sameCategoryAndMonth_updatesExistingRowInsteadOfDuplicating() = runBlocking {
        val firstId = repository.saveBudget(
            BudgetEntity(categoryId = 3L, monthlyAmount = 500_000L, monthKey = "1405-10", warningThresholdPercent = 80)
        )
        val secondId = repository.saveBudget(
            BudgetEntity(categoryId = 3L, monthlyAmount = 900_000L, monthKey = "1405-10", warningThresholdPercent = 70)
        )

        val budgets = repository.allBudgets.first()
        assertEquals(1, budgets.size)
        assertEquals(firstId, secondId)
        assertEquals(900_000L, budgets.single().monthlyAmount)
        assertEquals(70, budgets.single().warningThresholdPercent)
    }
}
