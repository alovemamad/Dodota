package ir.mmd.dodota.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.AppCurrency
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter

sealed class DodotaDatePeriod {
    data class Month(val year: Int, val month: Int) : DodotaDatePeriod()
    data class CustomRange(val startMillis: Long, val endMillis: Long) : DodotaDatePeriod()
    data object LastThreeMonths : DodotaDatePeriod()
    data object LastSixMonths : DodotaDatePeriod()
    data object LastYear : DodotaDatePeriod()
    data object LastTwoYears : DodotaDatePeriod()
    data object ThisYear : DodotaDatePeriod()
    data object All : DodotaDatePeriod()

    fun label(
        isEnglishDigits: Boolean,
        last3Label: String,
        last6Label: String,
        lastYearLabel: String,
        last2YearsLabel: String,
        thisYearLabel: String,
        allLabel: String,
        customRangeFormat: String
    ): String = when (this) {
        is Month -> {
            val monthName = PersianDateHelper.getMonthName(month)
            val yearText = PersianNumberFormatter.formatDigits(year.toString(), isEnglishDigits)
            "$monthName $yearText"
        }
        is CustomRange -> {
            val startStr = PersianDateHelper.formatToPersianDateNumeric(startMillis, isEnglishDigits)
            val endStr = PersianDateHelper.formatToPersianDateNumeric(endMillis, isEnglishDigits)
            String.format(customRangeFormat, startStr, endStr)
        }
        LastThreeMonths -> last3Label
        LastSixMonths -> last6Label
        LastYear -> lastYearLabel
        LastTwoYears -> last2YearsLabel
        ThisYear -> thisYearLabel
        All -> allLabel
    }

    fun toRangeMillis(currentYear: Int, currentMonth: Int): LongRange? = when (this) {
        is Month -> {
            val start = PersianDateHelper.getStartOfMonthMillis(year, month)
            val end = PersianDateHelper.getEndOfMonthMillis(year, month)
            start..end
        }
        is CustomRange -> {
            val s = PersianDateHelper.getStartOfDayMillis(minOf(startMillis, endMillis))
            val e = PersianDateHelper.getEndOfDayMillis(maxOf(startMillis, endMillis))
            s..e
        }
        LastThreeMonths -> {
            val (sy, sm) = subtractMonths(currentYear, currentMonth, 2)
            PersianDateHelper.getStartOfMonthMillis(sy, sm)..PersianDateHelper.getEndOfMonthMillis(currentYear, currentMonth)
        }
        LastSixMonths -> {
            val (sy, sm) = subtractMonths(currentYear, currentMonth, 5)
            PersianDateHelper.getStartOfMonthMillis(sy, sm)..PersianDateHelper.getEndOfMonthMillis(currentYear, currentMonth)
        }
        LastYear -> {
            val (sy, sm) = subtractMonths(currentYear, currentMonth, 11)
            PersianDateHelper.getStartOfMonthMillis(sy, sm)..PersianDateHelper.getEndOfMonthMillis(currentYear, currentMonth)
        }
        LastTwoYears -> {
            val (sy, sm) = subtractMonths(currentYear, currentMonth, 23)
            PersianDateHelper.getStartOfMonthMillis(sy, sm)..PersianDateHelper.getEndOfMonthMillis(currentYear, currentMonth)
        }
        ThisYear -> {
            PersianDateHelper.getStartOfMonthMillis(currentYear, 1)..PersianDateHelper.getEndOfMonthMillis(currentYear, 12)
        }
        All -> null
    }

    companion object {
        fun subtractMonths(year: Int, month: Int, count: Int): Pair<Int, Int> {
            var y = year
            var m = month
            repeat(count) {
                val prev = PersianDateHelper.getPreviousPersianMonth(y, m)
                y = prev.first
                m = prev.second
            }
            return y to m
        }

        fun nextMonth(year: Int, month: Int): Pair<Int, Int> =
            if (month >= 12) (year + 1) to 1 else year to (month + 1)
    }
}

@Composable
fun dodotaDatePeriodLabel(period: DodotaDatePeriod, currency: AppCurrency): String {
    return period.label(
        isEnglishDigits = currency.isEnglishDigits,
        last3Label = stringResource(R.string.report_period_3_months),
        last6Label = stringResource(R.string.report_period_6_months),
        lastYearLabel = stringResource(R.string.report_period_last_year),
        last2YearsLabel = stringResource(R.string.report_period_last_2_years),
        thisYearLabel = stringResource(R.string.report_period_1_year),
        allLabel = stringResource(R.string.report_period_all),
        customRangeFormat = stringResource(R.string.tx_date_range_label, "%1\$s", "%2\$s")
    )
}

@Composable
fun DodotaMonthPeriodBar(
    period: DodotaDatePeriod,
    currency: AppCurrency,
    onPeriodChange: (DodotaDatePeriod) -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "date_period"
) {
    val c = Glass.colors
    val periodLabel = dodotaDatePeriodLabel(period, currency)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (period is DodotaDatePeriod.Month) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.fill2,
                border = BorderStroke(0.75.dp, c.separator),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_prev_month")
                    .clickable {
                        val (py, pm) = PersianDateHelper.getPreviousPersianMonth(period.year, period.month)
                        onPeriodChange(DodotaDatePeriod.Month(py, pm))
                    }
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = stringResource(R.string.tx_date_prev_month_cd),
                        tint = c.label,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("${testTagPrefix}_picker_button")
                .clickable(onClick = onOpenPicker)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (period is DodotaDatePeriod.CustomRange) Icons.Default.DateRange else Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = stringResource(R.string.tx_date_pick_month),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (period is DodotaDatePeriod.Month) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.fill2,
                border = BorderStroke(0.75.dp, c.separator),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_next_month")
                    .clickable {
                        val (ny, nm) = DodotaDatePeriod.nextMonth(period.year, period.month)
                        onPeriodChange(DodotaDatePeriod.Month(ny, nm))
                    }
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = stringResource(R.string.tx_date_next_month_cd),
                        tint = c.label,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DodotaMonthPickerDialog(
    initialPeriod: DodotaDatePeriod,
    currency: AppCurrency,
    onSelect: (DodotaDatePeriod) -> Unit,
    onDismiss: () -> Unit
) {
    val currentPDate = remember { PersianDateHelper.getCurrentPersianDate() }
    val isEnglish = currency.isEnglishDigits
    var pickerYear by remember(initialPeriod) {
        mutableIntStateOf((initialPeriod as? DodotaDatePeriod.Month)?.year ?: currentPDate.year)
    }

    val initialRange = remember(initialPeriod, currentPDate.year, currentPDate.month) {
        initialPeriod.toRangeMillis(currentPDate.year, currentPDate.month)
            ?: (PersianDateHelper.getStartOfMonthMillis(currentPDate.year, currentPDate.month)..PersianDateHelper.getEndOfMonthMillis(currentPDate.year, currentPDate.month))
    }
    var customStartMillis by remember(initialPeriod) { mutableLongStateOf(initialRange.first) }
    var customEndMillis by remember(initialPeriod) { mutableLongStateOf(initialRange.last) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    val c = Glass.colors
    val primary = MaterialTheme.colorScheme.primary

    val quickRanges = remember {
        listOf(
            DodotaDatePeriod.LastThreeMonths to R.string.report_period_3_months,
            DodotaDatePeriod.LastSixMonths to R.string.report_period_6_months,
            DodotaDatePeriod.LastYear to R.string.report_period_last_year,
            DodotaDatePeriod.LastTwoYears to R.string.report_period_last_2_years,
            DodotaDatePeriod.ThisYear to R.string.report_period_1_year,
            DodotaDatePeriod.All to R.string.report_period_all
        )
    }

    DodotaAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.tx_date_filter_label),
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick preset pills
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickRanges.forEach { (rangePeriod, titleRes) ->
                        val isSelected = initialPeriod == rangePeriod
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) primary.copy(alpha = 0.2f) else c.fill2,
                            border = BorderStroke(
                                width = if (isSelected) 1.25.dp else 0.75.dp,
                                color = if (isSelected) primary else c.separator
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable {
                                    onSelect(rangePeriod)
                                    onDismiss()
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = stringResource(titleRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) primary else c.label
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = c.separator)

                // Custom arbitrary date range section (از تاریخ ... تا تاریخ ...)
                Text(
                    text = stringResource(R.string.tx_date_custom_range),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.fill2,
                        border = BorderStroke(0.75.dp, c.separator),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("date_range_start_button")
                            .clickable { showStartDatePicker = true }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.tx_date_from),
                                style = MaterialTheme.typography.labelSmall,
                                color = dodotaMutedTextColor()
                            )
                            Text(
                                text = PersianDateHelper.formatToPersianDateNumeric(customStartMillis, isEnglish),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = c.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.fill2,
                        border = BorderStroke(0.75.dp, c.separator),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("date_range_end_button")
                            .clickable { showEndDatePicker = true }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.tx_date_to),
                                style = MaterialTheme.typography.labelSmall,
                                color = dodotaMutedTextColor()
                            )
                            Text(
                                text = PersianDateHelper.formatToPersianDateNumeric(customEndMillis, isEnglish),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = c.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        val s = PersianDateHelper.getStartOfDayMillis(minOf(customStartMillis, customEndMillis))
                        val e = PersianDateHelper.getEndOfDayMillis(maxOf(customStartMillis, customEndMillis))
                        onSelect(DodotaDatePeriod.CustomRange(s, e))
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("date_range_apply_button")
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.tx_date_apply_range), fontWeight = FontWeight.Bold)
                }

                HorizontalDivider(color = c.separator)

                // Jump to current month shortcut
                val isCurrentSelected = initialPeriod is DodotaDatePeriod.Month &&
                    initialPeriod.year == currentPDate.year &&
                    initialPeriod.month == currentPDate.month
                if (!isCurrentSelected) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                onSelect(DodotaDatePeriod.Month(currentPDate.year, currentPDate.month))
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Today,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.tx_date_back_to_current,
                                    PersianDateHelper.getMonthName(currentPDate.month),
                                    PersianNumberFormatter.formatDigits(currentPDate.year.toString(), isEnglish)
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = primary
                            )
                        }
                    }
                }

                // Single-month picker header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { pickerYear -= 1 }) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = stringResource(R.string.comp_prev_year),
                            tint = primary
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.inst_year_label,
                            PersianNumberFormatter.formatDigits(pickerYear.toString(), isEnglish)
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = c.label
                    )
                    IconButton(onClick = { pickerYear += 1 }) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = stringResource(R.string.comp_next_year),
                            tint = primary
                        )
                    }
                }

                // 12-month grid (3 columns x 4 rows)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0 until 3) {
                                val m = row * 3 + col + 1
                                val isSelected = initialPeriod is DodotaDatePeriod.Month &&
                                    initialPeriod.year == pickerYear &&
                                    initialPeriod.month == m
                                val isNow = pickerYear == currentPDate.year && m == currentPDate.month
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        isSelected -> primary
                                        isNow -> primary.copy(alpha = 0.14f)
                                        else -> c.fill2
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected || isNow) 1.dp else 0.5.dp,
                                        color = when {
                                            isSelected -> primary
                                            isNow -> primary.copy(alpha = 0.5f)
                                            else -> c.separator
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            onSelect(DodotaDatePeriod.Month(pickerYear, m))
                                            onDismiss()
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = PersianDateHelper.getMonthName(m),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected || isNow) FontWeight.ExtraBold else FontWeight.Medium,
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                                isNow -> primary
                                                else -> c.label
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close))
            }
        }
    )

    if (showStartDatePicker) {
        PersianDatePickerDialog(
            initialDateMillis = customStartMillis,
            onDateSelected = { millis ->
                customStartMillis = PersianDateHelper.getStartOfDayMillis(millis)
                if (customEndMillis < customStartMillis) {
                    customEndMillis = PersianDateHelper.getEndOfDayMillis(millis)
                }
                showStartDatePicker = false
            },
            onDismiss = { showStartDatePicker = false }
        )
    }

    if (showEndDatePicker) {
        PersianDatePickerDialog(
            initialDateMillis = customEndMillis,
            onDateSelected = { millis ->
                customEndMillis = PersianDateHelper.getEndOfDayMillis(millis)
                if (customStartMillis > customEndMillis) {
                    customStartMillis = PersianDateHelper.getStartOfDayMillis(millis)
                }
                showEndDatePicker = false
            },
            onDismiss = { showEndDatePicker = false }
        )
    }
}
