package ir.mmd.dodota.util

import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToLong

data class IndexedInstallment(
    val installmentNumber: Int,
    val amount: Long
)

data class EqualLoanResult(
    val principal: Double,
    val annualRatePercent: Double,
    val count: Int,
    val intervalMonths: Int,
    val installmentExact: Double,
    val installmentRounded: Long,
    val totalPaymentExact: Long,
    val totalInterestExact: Long,
    val schedule: List<Long>
)

data class QarzAlHasanahResult(
    val principal: Double,
    val feeRatePercent: Double,
    val count: Int,
    val feeYearsCount: Int,
    val regularInstallment: Long,
    val feeInstallments: List<IndexedInstallment>,
    val totalFee: Long,
    val totalPayable: Long,
    val schedule: List<Long>
)

data class SteppedLoanResult(
    val principal: Double,
    val annualRatePercent: Double,
    val stepGrowthPercent: Double,
    val years: Int,
    val totalInstallments: Int,
    val yearlyMonthlyInstallmentsExact: List<Double>,
    val yearlyMonthlyInstallmentsRounded: List<Long>,
    val totalPaymentExact: Long,
    val totalInterestExact: Long,
    val schedule: List<Long>
)

data class EarlyPayoffResult(
    val periodicRate: Double,
    val annualRatePercent: Double,
    val remainingCount: Int,
    val paidTotal: Double,
    val payoffAmount: Double
)

object LoanCalculator {

    fun parseDecimalInput(raw: String): Double? {
        val normalized = PersianNumberFormatter.toEnglishDigits(raw)
            .replace("٫", ".")
            .replace("/", ".")
            .trim()
        return if (normalized.isEmpty()) null else normalized.toDoubleOrNull()
    }

    fun solvePeriodicRate(principal: Double, installment: Double, count: Int): Double {
        if (principal <= 0.0 || installment <= 0.0 || count <= 0) return 0.0
        if (installment * count <= principal) return 0.0
        var low = 0.0
        var high = 10.0
        repeat(100) {
            val mid = (low + high) / 2.0
            if (mid <= 1e-12) {
                low = mid
            } else {
                val factor = (1.0 + mid).pow(count.toDouble())
                val estPmt = principal * (mid * factor) / (factor - 1.0)
                if (estPmt > installment) {
                    high = mid
                } else {
                    low = mid
                }
            }
        }
        return (low + high) / 2.0
    }

    fun calculateEqualLoan(
        principal: Double,
        annualRatePercent: Double,
        count: Int,
        intervalMonths: Int = 1
    ): EqualLoanResult? {
        if (principal <= 0.0 || annualRatePercent < 0.0 || count <= 0 || intervalMonths <= 0) {
            return null
        }
        val r = (annualRatePercent / 100.0) * (intervalMonths / 12.0)
        val pmt = if (r <= 1e-11) {
            principal / count
        } else {
            val factor = (1.0 + r).pow(count.toDouble())
            principal * (r * factor) / (factor - 1.0)
        }
        val roundedPmt = pmt.roundToLong()
        val totalPayment = (pmt * count).roundToLong()
        val totalInterest = totalPayment - principal.roundToLong()
        return EqualLoanResult(
            principal = principal,
            annualRatePercent = annualRatePercent,
            count = count,
            intervalMonths = intervalMonths,
            installmentExact = pmt,
            installmentRounded = roundedPmt,
            totalPaymentExact = totalPayment,
            totalInterestExact = totalInterest,
            schedule = List(count) { roundedPmt }
        )
    }

    fun calculateEarlyPayoff(
        principal: Double,
        installment: Double,
        count: Int,
        paidCount: Int,
        intervalMonths: Int = 1
    ): EarlyPayoffResult? {
        if (principal <= 0.0 || installment <= 0.0 || count <= 0 || paidCount < 0 || paidCount >= count || intervalMonths <= 0) {
            return null
        }
        if (count * installment < principal) return null
        val periodicRate = solvePeriodicRate(principal, installment, count)
        val annualRate = periodicRate * (12.0 / intervalMonths) * 100.0
        val remainingCount = count - paidCount
        val paidTotal = paidCount * installment
        val payoffAmount = if (periodicRate <= 1e-11) {
            remainingCount * installment
        } else {
            installment * (1.0 - (1.0 + periodicRate).pow(-remainingCount.toDouble())) / periodicRate
        }
        return EarlyPayoffResult(
            periodicRate = periodicRate,
            annualRatePercent = annualRate,
            remainingCount = remainingCount,
            paidTotal = paidTotal,
            payoffAmount = payoffAmount
        )
    }

    /**
     * Exact Bahesab formula for Qarz-al-Hasanah loans (marriage loan, Mehr Iran, Resalat, etc.):
     * - f = ceil(n / 12) years; the 1st installment of each year (1, 13, 25, ...) pays the annual fee.
     * - Principal is divided across (n - f) regular installments: B = p / (n - f).
     */
    fun calculateQarzAlHasanah(
        principal: Double,
        feeRatePercent: Double,
        count: Int
    ): QarzAlHasanahResult? {
        if (principal <= 0.0) return null
        if (feeRatePercent < 0.0 || feeRatePercent > 200.0) return null
        if (count <= 3 || count % 12 == 1) return null

        val f = ceil(count / 12.0).toInt()
        val bExact = principal / (count - f).toDouble()
        val regularInstallment = bExact.roundToLong()

        val feeInstallments = mutableListOf<IndexedInstallment>()
        val feeByIndex = mutableMapOf<Int, Long>()
        var totalFee = 0L

        for (i in 1..f) {
            val instNumber = 12 * (i - 1) + 1
            val remainingPrincipal = principal - 11.0 * bExact * (i - 1)
            val w = if (i != f) {
                ((feeRatePercent / 100.0) * remainingPrincipal).roundToLong()
            } else {
                ((feeRatePercent * (count - 12 * (i - 1)) / 1200.0) * remainingPrincipal).roundToLong()
            }
            totalFee += w
            feeByIndex[instNumber] = w
            feeInstallments.add(IndexedInstallment(installmentNumber = instNumber, amount = w))
        }

        val schedule = (1..count).map { idx -> feeByIndex[idx] ?: regularInstallment }
        val totalPayable = principal.roundToLong() + totalFee

        return QarzAlHasanahResult(
            principal = principal,
            feeRatePercent = feeRatePercent,
            count = count,
            feeYearsCount = f,
            regularInstallment = regularInstallment,
            feeInstallments = feeInstallments,
            totalFee = totalFee,
            totalPayable = totalPayable,
            schedule = schedule
        )
    }

    /**
     * Exact Bahesab formula for stepped loans where the monthly installment grows every year.
     */
    fun calculateSteppedLoan(
        principal: Double,
        annualRatePercent: Double,
        stepGrowthPercent: Double,
        years: Int
    ): SteppedLoanResult? {
        if (principal <= 0.0 || annualRatePercent < 0.0 || stepGrowthPercent < 0.0) return null
        if (years <= 1 || years > 100) return null

        val r = (annualRatePercent / 100.0) / 12.0
        val g = stepGrowthPercent / 100.0
        val annuity12 = if (r <= 1e-11) 12.0 else (1.0 - (1.0 + r).pow(-12.0)) / r
        var pvFactor = 0.0
        for (y in 0 until years) {
            pvFactor += (1.0 + g).pow(y.toDouble()) * (1.0 + r).pow((-12 * y).toDouble()) * annuity12
        }
        val firstYearInstallment = if (pvFactor > 0.0) principal / pvFactor else principal / (years * 12)

        val yearlyExact = mutableListOf<Double>()
        yearlyExact.add(firstYearInstallment)
        for (h in 1 until years) {
            yearlyExact.add(yearlyExact[h - 1] * (1.0 + g))
        }
        val yearlyRounded = yearlyExact.map { it.roundToLong() }
        val sumYearlyMonthly = yearlyExact.sum()
        val totalPay = (12.0 * sumYearlyMonthly).roundToLong()
        val totalInterest = (12.0 * sumYearlyMonthly - principal).roundToLong()
        val schedule = yearlyRounded.flatMap { monthly -> List(12) { monthly } }

        return SteppedLoanResult(
            principal = principal,
            annualRatePercent = annualRatePercent,
            stepGrowthPercent = stepGrowthPercent,
            years = years,
            totalInstallments = 12 * years,
            yearlyMonthlyInstallmentsExact = yearlyExact,
            yearlyMonthlyInstallmentsRounded = yearlyRounded,
            totalPaymentExact = totalPay,
            totalInterestExact = totalInterest,
            schedule = schedule
        )
    }

    /**
     * Applies 1-based installment amount overrides (for unequal/custom installments)
     * without mutating the base list.
     */
    fun applyCustomOverrides(baseSchedule: List<Long>, overrides: Map<Int, Long>): List<Long> {
        if (overrides.isEmpty()) return baseSchedule
        return baseSchedule.mapIndexed { zeroIndex, amount ->
            val oneBasedIndex = zeroIndex + 1
            val overrideAmount = overrides[oneBasedIndex]
            if (overrideAmount != null && overrideAmount > 0L) overrideAmount else amount
        }
    }
}
