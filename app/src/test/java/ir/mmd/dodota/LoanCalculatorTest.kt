package ir.mmd.dodota

import ir.mmd.dodota.util.LoanCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanCalculatorTest {

    @Test
    fun qarzAlHasanah_36Months_matchesBahesabSchedule() {
        val result = LoanCalculator.calculateQarzAlHasanah(
            principal = 100_000_000.0,
            feeRatePercent = 4.0,
            count = 36
        )
        assertNotNull(result)
        result!!
        assertEquals(3, result.feeYearsCount)
        assertEquals(36, result.schedule.size)
        assertEquals(3_030_303L, result.regularInstallment)

        // Annual fee installments at 1, 13, 25
        assertEquals(listOf(1, 13, 25), result.feeInstallments.map { it.installmentNumber })
        assertEquals(4_000_000L, result.feeInstallments[0].amount)
        assertEquals(2_666_667L, result.feeInstallments[1].amount)
        assertEquals(1_333_333L, result.feeInstallments[2].amount)
        assertEquals(8_000_000L, result.totalFee)
        assertEquals(108_000_000L, result.totalPayable)

        // Schedule slots match fee and regular amounts
        assertEquals(4_000_000L, result.schedule[0])
        assertEquals(3_030_303L, result.schedule[1])
        assertEquals(2_666_667L, result.schedule[12])
        assertEquals(1_333_333L, result.schedule[24])
        assertEquals(3_030_303L, result.schedule[35])
    }

    @Test
    fun qarzAlHasanah_invalidCount_returnsNull() {
        assertNull(LoanCalculator.calculateQarzAlHasanah(10_000_000.0, 4.0, 3))
        assertNull(LoanCalculator.calculateQarzAlHasanah(10_000_000.0, 4.0, 13))
        assertNull(LoanCalculator.calculateQarzAlHasanah(10_000_000.0, 4.0, 25))
    }

    @Test
    fun equalLoan_zeroAndPositiveInterest() {
        val zero = LoanCalculator.calculateEqualLoan(12_000_000.0, 0.0, 12, 1)!!
        assertEquals(1_000_000L, zero.installmentRounded)
        assertEquals(0L, zero.totalInterestExact)
        assertEquals(12, zero.schedule.size)

        val quarterly = LoanCalculator.calculateEqualLoan(100_000_000.0, 18.0, 8, 3)!!
        assertEquals(8, quarterly.schedule.size)
        assertTrue(quarterly.totalInterestExact > 0L)
        assertTrue(quarterly.installmentRounded * 8 > 100_000_000L)
    }

    @Test
    fun steppedLoan_growsYearlyAcrossFullTerm() {
        val stepped = LoanCalculator.calculateSteppedLoan(
            principal = 100_000_000.0,
            annualRatePercent = 18.0,
            stepGrowthPercent = 10.0,
            years = 5
        )!!
        assertEquals(60, stepped.totalInstallments)
        assertEquals(60, stepped.schedule.size)
        assertEquals(5, stepped.yearlyMonthlyInstallmentsRounded.size)
        for (y in 1 until 5) {
            assertTrue(stepped.yearlyMonthlyInstallmentsExact[y] > stepped.yearlyMonthlyInstallmentsExact[y - 1])
        }
        assertEquals(stepped.yearlyMonthlyInstallmentsRounded[0], stepped.schedule[0])
        assertEquals(stepped.yearlyMonthlyInstallmentsRounded[4], stepped.schedule[59])
    }

    @Test
    fun applyCustomOverrides_replacesOneBasedIndices() {
        val base = listOf(1_000L, 1_000L, 1_000L, 1_000L)
        val updated = LoanCalculator.applyCustomOverrides(base, mapOf(1 to 2_500L, 4 to 500L))
        assertEquals(listOf(2_500L, 1_000L, 1_000L, 500L), updated)
        assertEquals(listOf(1_000L, 1_000L, 1_000L, 1_000L), base)
    }
}
