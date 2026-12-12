package ir.mmd.dodota.ui.screens.tools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.ui.components.DodotaExpandableSection
import ir.mmd.dodota.ui.components.DodotaSegmentedTabs
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.GraphicalFormDialog
import ir.mmd.dodota.ui.components.PersianAmountInput
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.ui.theme.LocalDodotaGlassStyle
import ir.mmd.dodota.util.PersianNumberFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

enum class BahesabMainTab(@StringRes val titleRes: Int) {
    LOAN(R.string.bahesab_tab_loan),
    DEPOSIT(R.string.bahesab_tab_deposit)
}

enum class LoanCalculationType(@StringRes val titleRes: Int) {
    INSTALLMENT_AMOUNT(R.string.bahesab_loan_type_installment),
    INTEREST_RATE(R.string.bahesab_loan_type_rate),
    EARLY_PAYOFF(R.string.bahesab_loan_type_early),
    STEPPED_LOAN(R.string.bahesab_loan_type_stepped),
    QARZ_AL_HASANEH(R.string.bahesab_loan_type_qarz)
}

enum class InstallmentIntervalOption(@StringRes val titleRes: Int, val months: Int) {
    ONE_MONTH(R.string.bahesab_interval_1, 1),
    TWO_MONTHS(R.string.bahesab_interval_2, 2),
    THREE_MONTHS(R.string.bahesab_interval_3, 3),
    FOUR_MONTHS(R.string.bahesab_interval_4, 4),
    FIVE_MONTHS(R.string.bahesab_interval_5, 5),
    SIX_MONTHS(R.string.bahesab_interval_6, 6),
    SEVEN_MONTHS(R.string.bahesab_interval_7, 7),
    EIGHT_MONTHS(R.string.bahesab_interval_8, 8),
    NINE_MONTHS(R.string.bahesab_interval_9, 9),
    TEN_MONTHS(R.string.bahesab_interval_10, 10),
    ELEVEN_MONTHS(R.string.bahesab_interval_11, 11),
    TWELVE_MONTHS(R.string.bahesab_interval_12, 12)
}

enum class DepositCalculationType(@StringRes val titleRes: Int) {
    PROFIT_AMOUNT(R.string.bahesab_deposit_type_amount),
    PROFIT_RATE(R.string.bahesab_deposit_type_rate)
}

private data class ResultItem(
    val label: String,
    val value: String,
    val isHighlighted: Boolean = false
)

private fun solvePeriodicRate(principal: Double, installment: Double, count: Int): Double {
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

@Composable
fun BahesabScreen(
    userPreferences: UserPreferences,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(BahesabMainTab.LOAN) }
    val glassStyle = LocalDodotaGlassStyle.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    // Loan States
    var loanCalcType by remember { mutableStateOf(LoanCalculationType.INSTALLMENT_AMOUNT) }
    var showLoanTypePicker by remember { mutableStateOf(false) }

    var loanAmount by remember { mutableStateOf("") }
    var loanRate by remember { mutableStateOf("") }
    var loanCount by remember { mutableStateOf("") }
    var loanInterval by remember { mutableStateOf(InstallmentIntervalOption.ONE_MONTH) }
    var showIntervalPicker by remember { mutableStateOf(false) }

    // Additional Loan States
    var monthlyInstallmentInput by remember { mutableStateOf("") }
    var paidInstallmentsCount by remember { mutableStateOf("") }
    var stepYearsInput by remember { mutableStateOf("") }
    var stepIncreasePercent by remember { mutableStateOf("") }

    var loanResults by remember { mutableStateOf<List<ResultItem>>(emptyList()) }
    var loanError by remember { mutableStateOf<String?>(null) }

    // Deposit States
    var depositCalcType by remember { mutableStateOf(DepositCalculationType.PROFIT_AMOUNT) }
    var showDepositTypePicker by remember { mutableStateOf(false) }

    var depositAmount by remember { mutableStateOf("") }
    var depositRate by remember { mutableStateOf("") }
    var depositDays by remember { mutableStateOf("30") }
    var depositProfitAmountInput by remember { mutableStateOf("") }

    var depositResults by remember { mutableStateOf<List<ResultItem>>(emptyList()) }
    var depositError by remember { mutableStateOf<String?>(null) }

    val unitName = context.getString(R.string.onboarding_curr_toman)
    val isEnglish = userPreferences.currency.isEnglishDigits

    fun formatMoney(value: Double): String {
        val rounded = value.roundToLong()
        return "${PersianNumberFormatter.formatNumber(rounded, useCommas = true, isEnglishDigits = isEnglish)} $unitName"
    }

    fun formatBahesabRate(rate: Double): String {
        var s = String.format(Locale.US, "%.3f", rate).trimEnd('0').trimEnd('.')
        if (s == "0" && rate > 0.0) {
            s = String.format(Locale.US, "%.5f", rate).trimEnd('0').trimEnd('.')
        }
        val display = s.replace('.', '/')
        return context.getString(R.string.bahesab_percent_value, PersianNumberFormatter.formatDigits(display, isEnglish))
    }

    fun calculateLoan() {
        loanError = null
        val p = PersianNumberFormatter.parseAmount(loanAmount).toDouble()
        val n = PersianNumberFormatter.toEnglishDigits(loanCount).trim().toIntOrNull() ?: 0
        val intervalMonths = loanInterval.months
        val rateVal = PersianNumberFormatter.toEnglishDigits(loanRate).replace("٫", ".").replace("/", ".").trim().toDoubleOrNull() ?: -1.0
        val instVal = PersianNumberFormatter.parseAmount(monthlyInstallmentInput).toDouble()
        val paidCount = PersianNumberFormatter.toEnglishDigits(paidInstallmentsCount).trim().toIntOrNull() ?: -1

        when (loanCalcType) {
            LoanCalculationType.INSTALLMENT_AMOUNT -> {
                if (p <= 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_amount)
                    loanResults = emptyList()
                    return
                }
                if (rateVal < 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_rate)
                    loanResults = emptyList()
                    return
                }
                if (n <= 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_count)
                    loanResults = emptyList()
                    return
                }
                val r = (rateVal / 100.0) * (intervalMonths / 12.0)
                val pmt = if (r <= 1e-11) {
                    p / n
                } else {
                    val factor = (1.0 + r).pow(n.toDouble())
                    p * (r * factor) / (factor - 1.0)
                }
                val roundedPmt = pmt.roundToLong()
                val totalPayment = (pmt * n).roundToLong()
                val totalInterest = totalPayment - p.roundToLong()

                loanResults = listOf(
                    ResultItem(context.getString(R.string.bahesab_res_principal), formatMoney(p)),
                    ResultItem(context.getString(R.string.bahesab_res_annual_rate), formatBahesabRate(rateVal)),
                    ResultItem(context.getString(R.string.bahesab_res_installments_count), context.getString(R.string.bahesab_res_count_suffix, PersianNumberFormatter.formatDigits(n, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_interval), context.getString(R.string.bahesab_res_months_suffix, PersianNumberFormatter.formatDigits(intervalMonths, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_each_installment), formatMoney(roundedPmt.toDouble()), isHighlighted = true),
                    ResultItem(context.getString(R.string.bahesab_res_total_payment), formatMoney(totalPayment.toDouble()), isHighlighted = true),
                    ResultItem(context.getString(R.string.bahesab_res_total_interest), formatMoney(totalInterest.toDouble()), isHighlighted = true)
                )
            }

            LoanCalculationType.INTEREST_RATE -> {
                if (p <= 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_amount)
                    loanResults = emptyList()
                    return
                }
                if (instVal <= 0) {
                    loanError = context.getString(R.string.bahesab_err_installment_amount)
                    loanResults = emptyList()
                    return
                }
                if (n <= 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_count)
                    loanResults = emptyList()
                    return
                }
                val totalPayment = instVal * n
                if (totalPayment < p) {
                    loanError = context.getString(R.string.bahesab_err_installment_mismatch)
                    loanResults = emptyList()
                    return
                }
                val periodicRate = solvePeriodicRate(p, instVal, n)
                val annualRate = periodicRate * (12.0 / intervalMonths) * 100.0
                val totalInterest = totalPayment - p

                loanResults = listOf(
                    ResultItem(context.getString(R.string.bahesab_res_principal), formatMoney(p)),
                    ResultItem(context.getString(R.string.bahesab_res_each_installment), formatMoney(instVal)),
                    ResultItem(context.getString(R.string.bahesab_res_installments_count), context.getString(R.string.bahesab_res_count_suffix, PersianNumberFormatter.formatDigits(n, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_interval), context.getString(R.string.bahesab_res_months_suffix, PersianNumberFormatter.formatDigits(intervalMonths, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_annual_rate), formatBahesabRate(annualRate), isHighlighted = true),
                    ResultItem(context.getString(R.string.bahesab_res_total_payment), formatMoney(totalPayment), isHighlighted = true),
                    ResultItem(context.getString(R.string.bahesab_res_total_interest), formatMoney(totalInterest), isHighlighted = true)
                )
            }

            LoanCalculationType.EARLY_PAYOFF -> {
                if (p <= 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_amount)
                    loanResults = emptyList()
                    return
                }
                if (instVal <= 0) {
                    loanError = context.getString(R.string.bahesab_err_installment_amount)
                    loanResults = emptyList()
                    return
                }
                if (paidCount < 0) {
                    loanError = context.getString(R.string.bahesab_err_paid_count)
                    loanResults = emptyList()
                    return
                }
                if (n <= 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_count)
                    loanResults = emptyList()
                    return
                }
                if (n * instVal < p) {
                    loanError = context.getString(R.string.bahesab_err_installment_mismatch)
                    loanResults = emptyList()
                    return
                }
                if (n <= paidCount) {
                    loanError = context.getString(R.string.bahesab_err_paid_ge_total)
                    loanResults = emptyList()
                    return
                }

                // Exact Bahesab formula for Early Settlement (op):
                // 1. Solve periodic interest rate from principal, installment, and total installments
                val periodicRate = solvePeriodicRate(p, instVal, n)
                val annualRate = periodicRate * (12.0 / intervalMonths) * 100.0
                val remainingCount = n - paidCount
                val paidTotal = paidCount * instVal

                // 2. Present value of remaining installments at periodicRate
                val payoffAmount = if (periodicRate <= 1e-11) {
                    remainingCount * instVal
                } else {
                    instVal * (1.0 - (1.0 + periodicRate).pow(-remainingCount.toDouble())) / periodicRate
                }

                loanResults = listOf(
                    ResultItem(context.getString(R.string.bahesab_res_principal), formatMoney(p)),
                    ResultItem(context.getString(R.string.bahesab_res_each_installment), formatMoney(instVal)),
                    ResultItem(context.getString(R.string.bahesab_res_annual_rate), formatBahesabRate(annualRate)),
                    ResultItem(context.getString(R.string.bahesab_res_installments_count), context.getString(R.string.bahesab_res_count_suffix, PersianNumberFormatter.formatDigits(n, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_interval), context.getString(R.string.bahesab_res_months_suffix, PersianNumberFormatter.formatDigits(intervalMonths, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_paid_count), context.getString(R.string.bahesab_res_count_suffix, PersianNumberFormatter.formatDigits(paidCount, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_paid_total), formatMoney(paidTotal), isHighlighted = true),
                    ResultItem(context.getString(R.string.bahesab_res_early_payoff), formatMoney(payoffAmount), isHighlighted = true)
                )
            }

            LoanCalculationType.QARZ_AL_HASANEH -> {
                if (p <= 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_amount)
                    loanResults = emptyList()
                    return
                }
                val effectiveFeeRate = if (loanRate.isBlank()) 4.0 else rateVal
                if (effectiveFeeRate < 0 || effectiveFeeRate > 200) {
                    loanError = context.getString(R.string.bahesab_err_qarz_fee_rate)
                    loanResults = emptyList()
                    return
                }
                if (n <= 3 || n % 12 == 1) {
                    loanError = context.getString(R.string.bahesab_err_qarz_count)
                    loanResults = emptyList()
                    return
                }

                // Exact Bahesab formula for Qarz-al-Hasanah (og):
                // f = ceil(n / 12) years; 1 installment per year (1st, 13th, 25th, ...) is for fee
                // Principal is divided across (n - f) regular installments: B = p / (n - f)
                val f = kotlin.math.ceil(n / 12.0).toInt()
                val bExact = p / (n - f).toDouble()
                val regularInstallment = bExact.roundToLong()

                val items = mutableListOf(
                    ResultItem(context.getString(R.string.bahesab_res_principal), formatMoney(p)),
                    ResultItem(context.getString(R.string.bahesab_res_fee_rate), formatBahesabRate(effectiveFeeRate)),
                    ResultItem(context.getString(R.string.bahesab_res_installments_count), context.getString(R.string.bahesab_res_count_suffix, PersianNumberFormatter.formatDigits(n, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_interval), context.getString(R.string.bahesab_res_months_suffix, PersianNumberFormatter.formatDigits(1, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_regular_qarz_inst), formatMoney(regularInstallment.toDouble()), isHighlighted = true)
                )

                var totalFee = 0L
                for (i in 1..f) {
                    val instNumber = 12 * (i - 1) + 1
                    val remainingPrincipal = p - 11.0 * bExact * (i - 1)
                    val w = if (i != f) {
                        ((effectiveFeeRate / 100.0) * remainingPrincipal).roundToLong()
                    } else {
                        ((effectiveFeeRate * (n - 12 * (i - 1)) / 1200.0) * remainingPrincipal).roundToLong()
                    }
                    totalFee += w
                    items.add(
                        ResultItem(
                            context.getString(R.string.bahesab_res_installment_number, PersianNumberFormatter.formatDigits(instNumber, isEnglish)),
                            formatMoney(w.toDouble())
                        )
                    )
                }

                val totalPayable = p.roundToLong() + totalFee
                items.add(ResultItem(context.getString(R.string.bahesab_res_qarz_total), formatMoney(totalPayable.toDouble()), isHighlighted = true))
                items.add(ResultItem(context.getString(R.string.bahesab_res_total_interest), formatMoney(totalFee.toDouble()), isHighlighted = true))

                loanResults = items
            }

            LoanCalculationType.STEPPED_LOAN -> {
                val years = PersianNumberFormatter.toEnglishDigits(stepYearsInput).trim().toIntOrNull() ?: 0
                val stepPercent = PersianNumberFormatter.toEnglishDigits(stepIncreasePercent).replace("٫", ".").replace("/", ".").trim().toDoubleOrNull() ?: -1.0
                if (p <= 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_amount)
                    loanResults = emptyList()
                    return
                }
                if (rateVal < 0) {
                    loanError = context.getString(R.string.bahesab_err_loan_rate)
                    loanResults = emptyList()
                    return
                }
                if (stepPercent < 0) {
                    loanError = context.getString(R.string.bahesab_err_step_percent)
                    loanResults = emptyList()
                    return
                }
                if (years <= 1 || years > 100) {
                    loanError = context.getString(R.string.bahesab_err_step_years)
                    loanResults = emptyList()
                    return
                }

                val r = (rateVal / 100.0) / 12.0
                val g = stepPercent / 100.0
                val annuity12 = if (r <= 1e-11) 12.0 else (1.0 - (1.0 + r).pow(-12.0)) / r
                var pvFactor = 0.0
                for (y in 0 until years) {
                    pvFactor += (1.0 + g).pow(y.toDouble()) * (1.0 + r).pow((-12 * y).toDouble()) * annuity12
                }
                val firstYearInstallment = if (pvFactor > 0.0) p / pvFactor else p / (years * 12)

                val yearlyInstallments = DoubleArray(years)
                yearlyInstallments[0] = firstYearInstallment
                for (h in 1 until years) {
                    yearlyInstallments[h] = yearlyInstallments[h - 1] * (1.0 + stepPercent / 100.0)
                }

                val items = mutableListOf(
                    ResultItem(context.getString(R.string.bahesab_res_principal), formatMoney(p)),
                    ResultItem(context.getString(R.string.bahesab_res_annual_rate), formatBahesabRate(rateVal)),
                    ResultItem(context.getString(R.string.bahesab_res_installments_count), context.getString(R.string.bahesab_res_count_suffix, PersianNumberFormatter.formatDigits(12 * years, isEnglish))),
                    ResultItem(context.getString(R.string.bahesab_res_step_growth), formatBahesabRate(stepPercent))
                )

                var sumYearlyMonthly = 0.0
                for (idx in 0 until years) {
                    sumYearlyMonthly += yearlyInstallments[idx]
                    items.add(
                        ResultItem(
                            context.getString(R.string.bahesab_res_step_year_monthly, PersianNumberFormatter.formatDigits(idx + 1, isEnglish)),
                            formatMoney(yearlyInstallments[idx]),
                            isHighlighted = idx == 0
                        )
                    )
                }

                val totalPay = (12.0 * sumYearlyMonthly).roundToLong()
                val totalInterest = (12.0 * sumYearlyMonthly - p).roundToLong()
                items.add(ResultItem(context.getString(R.string.bahesab_res_total_payment), formatMoney(totalPay.toDouble()), isHighlighted = true))
                items.add(ResultItem(context.getString(R.string.bahesab_res_total_interest), formatMoney(totalInterest.toDouble()), isHighlighted = true))

                loanResults = items
            }
        }
    }

    fun calculateDeposit() {
        depositError = null
        val p = PersianNumberFormatter.parseAmount(depositAmount).toDouble()
        val days = (PersianNumberFormatter.toEnglishDigits(depositDays).trim().toIntOrNull() ?: 30).coerceAtLeast(1)
        val rateVal = PersianNumberFormatter.toEnglishDigits(depositRate).replace("٫", ".").replace("/", ".").trim().toDoubleOrNull() ?: 0.0
        val profitInput = PersianNumberFormatter.parseAmount(depositProfitAmountInput).toDouble()

        when (depositCalcType) {
            DepositCalculationType.PROFIT_AMOUNT -> {
                if (p <= 0 || rateVal <= 0) {
                    depositError = context.getString(R.string.bahesab_err_deposit_profit_input)
                    depositResults = emptyList()
                    return
                }
                val annualProfit = (p * rateVal) / 100.0
                val dailyProfit = (p * rateVal) / 36500.0
                val periodProfit = dailyProfit * days

                depositResults = listOf(
                    ResultItem(context.getString(R.string.bahesab_res_dep_period_profit, PersianNumberFormatter.formatDigits(days, isEnglish)), formatMoney(periodProfit), isHighlighted = true),
                    ResultItem(context.getString(R.string.bahesab_res_dep_daily_profit), formatMoney(dailyProfit)),
                    ResultItem(context.getString(R.string.bahesab_res_dep_annual_profit), formatMoney(annualProfit)),
                    ResultItem(context.getString(R.string.bahesab_res_dep_principal_plus_profit), formatMoney(p + periodProfit))
                )
            }

            DepositCalculationType.PROFIT_RATE -> {
                if (p <= 0 || profitInput <= 0 || days <= 0) {
                    depositError = context.getString(R.string.bahesab_err_deposit_rate_input)
                    depositResults = emptyList()
                    return
                }
                val annualRate = (profitInput * 36500.0) / (p * days.toDouble())
                val dailyProfit = profitInput / days.toDouble()
                val annualProfit = dailyProfit * 365.0

                depositResults = listOf(
                    ResultItem(context.getString(R.string.bahesab_res_dep_annual_rate), formatBahesabRate(annualRate), isHighlighted = true),
                    ResultItem(context.getString(R.string.bahesab_res_dep_daily), formatMoney(dailyProfit)),
                    ResultItem(context.getString(R.string.bahesab_res_dep_annual_eq), formatMoney(annualProfit))
                )
            }
        }
    }

    Scaffold(
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.tool_bahesab_short),
                onBackClick = onBack
            )
        },
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Segmented Top Tabs: وام | سپرده (Matching Bahesab header tabs)
            item {
                if (Glass.active) {
                    DodotaSegmentedTabs(
                        options = listOf(
                            stringResource(BahesabMainTab.LOAN.titleRes),
                            stringResource(BahesabMainTab.DEPOSIT.titleRes)
                        ),
                        selectedIndex = selectedTab.ordinal,
                        onSelect = { selectedTab = BahesabMainTab.entries[it] }
                    )
                } else {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        borderColor = primaryColor.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BahesabMainTab.values().forEach { tab ->
                                val isSelected = selectedTab == tab
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isSelected) primaryColor else Color.Transparent,
                                    border = if (isSelected) null else BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { selectedTab = tab }
                                        .testTag("bahesab_tab_${tab.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val tabTitle = stringResource(tab.titleRes)
                                        Icon(
                                            imageVector = if (tab == BahesabMainTab.LOAN) Icons.Default.AccountBalance else Icons.Default.Savings,
                                            contentDescription = tabTitle,
                                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = tabTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (selectedTab == BahesabMainTab.LOAN) {
                // LOAN CALCULATOR SECTION
                item {
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        borderColor = primaryColor.copy(alpha = 0.4f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // انتخاب نوع محاسبه
                            BahesabPillSelectorField(
                                label = stringResource(R.string.bahesab_field_select_calc_type),
                                selectedValue = stringResource(loanCalcType.titleRes),
                                onClick = { showLoanTypePicker = true },
                                testTag = "loan_calc_type_selector"
                            )

                            // مبلغ وام ( تومان )
                            BahesabAmountField(
                                value = loanAmount,
                                onValueChange = { loanAmount = it },
                                label = stringResource(R.string.bahesab_field_loan_amount, unitName),
                                placeholder = stringResource(R.string.bahesab_ph_20m),
                                isEnglishDigits = isEnglish
                            )

                            when (loanCalcType) {
                                LoanCalculationType.INSTALLMENT_AMOUNT -> {
                                    BahesabNumericField(
                                        value = loanRate,
                                        onValueChange = { loanRate = it },
                                        label = stringResource(R.string.bahesab_field_annual_rate_pct),
                                        placeholder = stringResource(R.string.bahesab_ph_18),
                                        isDecimal = true,
                                        isEnglishDigits = isEnglish
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabNumericField(
                                                value = loanCount,
                                                onValueChange = { loanCount = it },
                                                label = stringResource(R.string.bahesab_field_loan_count_long),
                                                placeholder = stringResource(R.string.bahesab_ph_48),
                                                isDecimal = false,
                                                isEnglishDigits = isEnglish
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabPillSelectorField(
                                                label = stringResource(R.string.bahesab_field_interval),
                                                selectedValue = stringResource(loanInterval.titleRes),
                                                onClick = { showIntervalPicker = true },
                                                testTag = "loan_interval_selector"
                                            )
                                        }
                                    }
                                }

                                LoanCalculationType.INTEREST_RATE -> {
                                    BahesabAmountField(
                                        value = monthlyInstallmentInput,
                                        onValueChange = { monthlyInstallmentInput = it },
                                        label = stringResource(R.string.bahesab_field_inst_amount_short, unitName),
                                        placeholder = stringResource(R.string.bahesab_ph_1m),
                                        isEnglishDigits = isEnglish
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabNumericField(
                                                value = loanCount,
                                                onValueChange = { loanCount = it },
                                                label = stringResource(R.string.bahesab_field_loan_count_long),
                                                placeholder = stringResource(R.string.bahesab_ph_48),
                                                isDecimal = false,
                                                isEnglishDigits = isEnglish
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabPillSelectorField(
                                                label = stringResource(R.string.bahesab_field_interval),
                                                selectedValue = stringResource(loanInterval.titleRes),
                                                onClick = { showIntervalPicker = true }
                                            )
                                        }
                                    }
                                }

                                LoanCalculationType.EARLY_PAYOFF -> {
                                    BahesabAmountField(
                                        value = monthlyInstallmentInput,
                                        onValueChange = { monthlyInstallmentInput = it },
                                        label = stringResource(R.string.bahesab_field_inst_amount_short, unitName),
                                        placeholder = stringResource(R.string.bahesab_ph_1m),
                                        isEnglishDigits = isEnglish
                                    )

                                    BahesabNumericField(
                                        value = paidInstallmentsCount,
                                        onValueChange = { paidInstallmentsCount = it },
                                        label = stringResource(R.string.bahesab_field_paid_count_long),
                                        placeholder = stringResource(R.string.bahesab_ph_20),
                                        isDecimal = false,
                                        isEnglishDigits = isEnglish
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabNumericField(
                                                value = loanCount,
                                                onValueChange = { loanCount = it },
                                                label = stringResource(R.string.bahesab_field_loan_count_long),
                                                placeholder = stringResource(R.string.bahesab_ph_48),
                                                isDecimal = false,
                                                isEnglishDigits = isEnglish
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabPillSelectorField(
                                                label = stringResource(R.string.bahesab_field_interval),
                                                selectedValue = stringResource(loanInterval.titleRes),
                                                onClick = { showIntervalPicker = true }
                                            )
                                        }
                                    }
                                }

                                LoanCalculationType.QARZ_AL_HASANEH -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabNumericField(
                                                value = loanRate,
                                                onValueChange = { loanRate = it },
                                                label = stringResource(R.string.bahesab_field_fee_rate),
                                                placeholder = stringResource(R.string.bahesab_ph_4),
                                                isDecimal = true,
                                                isEnglishDigits = isEnglish
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabNumericField(
                                                value = loanCount,
                                                onValueChange = { loanCount = it },
                                                label = stringResource(R.string.bahesab_field_loan_count_long),
                                                placeholder = stringResource(R.string.bahesab_ph_36),
                                                isDecimal = false,
                                                isEnglishDigits = isEnglish
                                            )
                                        }
                                    }
                                }

                                LoanCalculationType.STEPPED_LOAN -> {
                                    BahesabNumericField(
                                        value = loanRate,
                                        onValueChange = { loanRate = it },
                                        label = stringResource(R.string.bahesab_field_annual_rate_pct),
                                        placeholder = stringResource(R.string.bahesab_ph_18),
                                        isDecimal = true,
                                        isEnglishDigits = isEnglish
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabNumericField(
                                                value = stepIncreasePercent,
                                                onValueChange = { stepIncreasePercent = it },
                                                label = stringResource(R.string.bahesab_field_step_growth),
                                                placeholder = stringResource(R.string.bahesab_ph_3),
                                                isDecimal = true,
                                                isEnglishDigits = isEnglish
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            BahesabNumericField(
                                                value = stepYearsInput,
                                                onValueChange = { stepYearsInput = it },
                                                label = stringResource(R.string.bahesab_field_step_years),
                                                placeholder = stringResource(R.string.bahesab_ph_7),
                                                isDecimal = false,
                                                isEnglishDigits = isEnglish
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            // دکمه محاسبه با خطوط طرفین مشابه تصویر باحساب
                            BahesabCalculateButton(
                                onClick = { calculateLoan() },
                                testTag = "calculate_loan_button"
                            )

                            Text(
                                text = stringResource(R.string.bahesab_qarz_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = dodotaMutedTextColor(),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Loan Error or Results
                if (loanError != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = loanError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                if (loanResults.isNotEmpty()) {
                    item {
                        BahesabResultsCard(
                            title = stringResource(R.string.bahesab_result_title, stringResource(loanCalcType.titleRes)),
                            results = loanResults
                        )
                    }
                }

                // راهنمای محاسبه وام (طبق متن درخواستی کاربر)
                item {
                    DodotaExpandableSection(
                        title = stringResource(R.string.bahesab_loan_guide_expand_title),
                        icon = Icons.Default.HelpOutline,
                        initiallyExpanded = false
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.bahesab_loan_guide_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = dodotaMutedTextColor(),
                                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                            )
                            Text(
                                text = stringResource(R.string.bahesab_loan_guide_qarz),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                            )
                        }
                    }
                }
            } else {
                // DEPOSIT CALCULATOR SECTION (سپرده)
                item {
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        borderColor = secondaryColor.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // نوع محاسبه
                            BahesabPillSelectorField(
                                label = stringResource(R.string.bahesab_field_calc_type),
                                selectedValue = stringResource(depositCalcType.titleRes),
                                onClick = { showDepositTypePicker = true },
                                testTag = "deposit_calc_type_selector"
                            )

                            // مبلغ سپرده ( تومان )
                            BahesabAmountField(
                                value = depositAmount,
                                onValueChange = { depositAmount = it },
                                label = stringResource(R.string.bahesab_field_deposit_amount, unitName),
                                placeholder = stringResource(R.string.bahesab_ph_20m),
                                isEnglishDigits = isEnglish
                            )

                            if (depositCalcType == DepositCalculationType.PROFIT_AMOUNT) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(modifier = Modifier.weight(1.35f)) {
                                        BahesabNumericField(
                                            value = depositRate,
                                            onValueChange = { depositRate = it },
                                            label = stringResource(R.string.bahesab_field_deposit_rate),
                                            placeholder = stringResource(R.string.bahesab_ph_18),
                                            isDecimal = true,
                                            isEnglishDigits = isEnglish
                                        )
                                    }
                                    Box(modifier = Modifier.weight(0.85f)) {
                                        BahesabNumericField(
                                            value = depositDays,
                                            onValueChange = { depositDays = it },
                                            label = stringResource(R.string.bahesab_field_deposit_days),
                                            placeholder = stringResource(R.string.bahesab_ph_30),
                                            isDecimal = false,
                                            isEnglishDigits = isEnglish
                                        )
                                    }
                                }
                            } else {
                                BahesabAmountField(
                                    value = depositProfitAmountInput,
                                    onValueChange = { depositProfitAmountInput = it },
                                    label = stringResource(R.string.bahesab_field_deposit_profit, unitName),
                                    placeholder = stringResource(R.string.bahesab_ph_300k),
                                    isEnglishDigits = isEnglish
                                )

                                BahesabNumericField(
                                    value = depositDays,
                                    onValueChange = { depositDays = it },
                                    label = stringResource(R.string.bahesab_field_deposit_days),
                                    placeholder = stringResource(R.string.bahesab_ph_30),
                                    isDecimal = false,
                                    isEnglishDigits = isEnglish
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            BahesabCalculateButton(
                                onClick = { calculateDeposit() },
                                testTag = "calculate_deposit_button"
                            )
                        }
                    }
                }

                if (depositError != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = depositError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                if (depositResults.isNotEmpty()) {
                    item {
                        BahesabResultsCard(
                            title = stringResource(R.string.bahesab_result_title, stringResource(depositCalcType.titleRes)),
                            results = depositResults
                        )
                    }
                }

                // فرمول محاسبه سود بانکی (مطابق تصویر ارسالی کاربر)
                item {
                    DodotaExpandableSection(
                        title = stringResource(R.string.bahesab_dep_guide_title),
                        icon = Icons.Default.Calculate,
                        initiallyExpanded = false
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.bahesab_dep_guide_intro),
                                style = MaterialTheme.typography.bodySmall,
                                color = dodotaMutedTextColor()
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            Text(
                                text = stringResource(R.string.bahesab_dep_guide_f1),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.bahesab_dep_guide_f2),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.bahesab_dep_guide_f3),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }

    // Dialog 1: Loan Calculation Type Radio Picker (matching Screenshot 2)
    if (showLoanTypePicker) {
        BahesabRadioPickerDialog(
            title = stringResource(R.string.bahesab_picker_loan_long_title),
            options = LoanCalculationType.values().toList(),
            selectedOption = loanCalcType,
            optionTitle = { stringResource(it.titleRes) },
            onSelect = {
                loanCalcType = it
                loanResults = emptyList()
                loanError = null
            },
            onDismiss = { showLoanTypePicker = false }
        )
    }

    // Dialog 2: Deposit Calculation Type Radio Picker (matching Screenshot 4)
    if (showDepositTypePicker) {
        BahesabRadioPickerDialog(
            title = stringResource(R.string.bahesab_picker_deposit_title),
            options = DepositCalculationType.values().toList(),
            selectedOption = depositCalcType,
            optionTitle = { stringResource(it.titleRes) },
            onSelect = {
                depositCalcType = it
                depositResults = emptyList()
                depositError = null
            },
            onDismiss = { showDepositTypePicker = false }
        )
    }

    // Dialog 3: Installment Interval Picker
    if (showIntervalPicker) {
        BahesabRadioPickerDialog(
            title = stringResource(R.string.bahesab_field_interval),
            options = InstallmentIntervalOption.values().toList(),
            selectedOption = loanInterval,
            optionTitle = { stringResource(it.titleRes) },
            onSelect = {
                loanInterval = it
                loanResults = emptyList()
            },
            onDismiss = { showIntervalPicker = false }
        )
    }
}

@Composable
private fun BahesabPillSelectorField(
    label: String,
    selectedValue: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = primaryColor,
            modifier = Modifier.fillMaxWidth()
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
            border = BorderStroke(1.2.dp, primaryColor.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .clickable { onClick() }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.width(24.dp))
                Text(
                    text = selectedValue,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = primaryColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = label,
                    tint = primaryColor
                )
            }
        }
    }
}

@Composable
private fun BahesabAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    isEnglishDigits: Boolean,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val formattedDisplay = remember(value, isEnglishDigits) {
        PersianNumberFormatter.formatInputWithCommas(value, isEnglishDigits)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = primaryColor,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = formattedDisplay,
            onValueChange = { raw ->
                val clean = PersianNumberFormatter.toEnglishDigits(raw)
                    .filter { it.isDigit() }
                onValueChange(clean)
            },
            placeholder = {
                Text(
                    text = PersianNumberFormatter.formatDigits(placeholder, isEnglishDigits),
                    style = MaterialTheme.typography.bodyMedium,
                    color = dodotaMutedTextColor().copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                unfocusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                cursorColor = primaryColor,
                focusedBorderColor = primaryColor,
                unfocusedBorderColor = primaryColor.copy(alpha = 0.38f),
                focusedContainerColor = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                unfocusedContainerColor = if (Glass.active) Glass.colors.fill else MaterialTheme.colorScheme.surface.copy(alpha = 0.4f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BahesabNumericField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    isDecimal: Boolean,
    isEnglishDigits: Boolean,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = primaryColor,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = PersianNumberFormatter.formatDigits(value, isEnglishDigits),
            onValueChange = { raw ->
                val clean = PersianNumberFormatter.toEnglishDigits(raw)
                    .filter { ch -> ch.isDigit() || (isDecimal && (ch == '.' || ch == '٫' || ch == '/')) }
                    .replace('٫', '.')
                    .replace('/', '.')
                onValueChange(clean)
            },
            placeholder = {
                Text(
                    text = PersianNumberFormatter.formatDigits(placeholder, isEnglishDigits),
                    style = MaterialTheme.typography.bodyMedium,
                    color = dodotaMutedTextColor().copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (isDecimal) KeyboardType.Decimal else KeyboardType.Number
            ),
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                unfocusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                cursorColor = primaryColor,
                focusedBorderColor = primaryColor,
                unfocusedBorderColor = primaryColor.copy(alpha = 0.38f),
                focusedContainerColor = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                unfocusedContainerColor = if (Glass.active) Glass.colors.fill else MaterialTheme.colorScheme.surface.copy(alpha = 0.4f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BahesabCalculateButton(
    onClick: () -> Unit,
    testTag: String
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.5.dp,
            color = primaryColor.copy(alpha = 0.45f)
        )
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryColor,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(horizontal = 42.dp, vertical = 13.dp),
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                Icons.Default.Calculate,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.bahesab_calc_btn),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.5.dp,
            color = primaryColor.copy(alpha = 0.45f)
        )
    }
}

@Composable
private fun BahesabResultsCard(
    title: String,
    results: List<ResultItem>
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    GlassCard(
        shape = RoundedCornerShape(24.dp),
        borderColor = IncomeGreen.copy(alpha = 0.65f),
        isHighlighted = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(IncomeGreen.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = IncomeGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            results.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (item.isHighlighted) {
                        primaryColor.copy(alpha = 0.14f)
                    } else if (Glass.active) {
                        Glass.colors.fill2
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (item.isHighlighted) primaryColor.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (item.isHighlighted) FontWeight.ExtraBold else FontWeight.Medium,
                            color = dodotaMutedTextColor()
                        )
                        Text(
                            text = item.value,
                            style = if (item.isHighlighted) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (item.isHighlighted) primaryColor else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> BahesabRadioPickerDialog(
    title: String,
    options: List<T>,
    selectedOption: T,
    optionTitle: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    var tempSelected by remember(selectedOption) { mutableStateOf(selectedOption) }
    val currentIndex = options.indexOf(tempSelected).coerceAtLeast(0)

    GraphicalFormDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = Icons.Default.Tune,
        accentColor = MaterialTheme.colorScheme.primary,
        confirmText = stringResource(R.string.bahesab_picker_done_btn),
        dismissText = stringResource(R.string.common_cancel),
        onConfirm = {
            onSelect(tempSelected)
            onDismiss()
        }
    ) {
        // قبلی / بعدی quick navigation buttons like in the screenshot
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = {
                    if (currentIndex > 0) tempSelected = options[currentIndex - 1]
                },
                enabled = currentIndex > 0,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(stringResource(R.string.common_previous), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = {
                    if (currentIndex < options.lastIndex) tempSelected = options[currentIndex + 1]
                },
                enabled = currentIndex < options.lastIndex,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(stringResource(R.string.common_next), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                val isSelected = option == tempSelected
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else if (Glass.active) {
                        Glass.colors.fill2
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            tempSelected = option
                            onSelect(option)
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = optionTitle(option),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        RadioButton(
                            selected = isSelected,
                            onClick = {
                                tempSelected = option
                                onSelect(option)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}
