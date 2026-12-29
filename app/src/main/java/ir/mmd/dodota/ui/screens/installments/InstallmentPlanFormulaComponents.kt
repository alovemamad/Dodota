package ir.mmd.dodota.ui.screens.installments

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.AppCurrency
import ir.mmd.dodota.ui.components.DodotaExpandableSection
import ir.mmd.dodota.ui.components.DodotaTextField
import ir.mmd.dodota.ui.components.PersianAmountInput
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.theme.IncomeGreen
import ir.mmd.dodota.util.EqualLoanResult
import ir.mmd.dodota.util.PersianNumberFormatter
import ir.mmd.dodota.util.QarzAlHasanahResult
import ir.mmd.dodota.util.SteppedLoanResult

enum class InstallmentCalcMode(
    @StringRes val titleRes: Int,
    val icon: ImageVector
) {
    MANUAL(R.string.inst_mode_manual, Icons.Default.Edit),
    QARZ_AL_HASANEH(R.string.inst_mode_qarz, Icons.Default.AccountBalance),
    INTEREST_BASED(R.string.inst_mode_interest, Icons.Default.Percent),
    STEPPED(R.string.inst_mode_stepped, Icons.Default.TrendingUp)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstallmentModeSelector(
    selectedMode: InstallmentCalcMode,
    onSelectMode: (InstallmentCalcMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.inst_mode_label),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = primary
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InstallmentCalcMode.entries.forEach { mode ->
                val isSelected = selectedMode == mode
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) primary.copy(alpha = 0.2f) else Glass.colors.fill2,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) primary.copy(alpha = 0.75f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectMode(mode) }
                        .testTag("inst_mode_${mode.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = mode.icon,
                            contentDescription = null,
                            tint = if (isSelected) primary else dodotaMutedTextColor(),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(mode.titleRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InstallmentIntervalSelector(
    selectedMonths: Int,
    onSelectMonths: (Int) -> Unit,
    currency: AppCurrency,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val options = remember { listOf(1, 2, 3, 4, 6, 12) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.inst_field_interval_months),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = dodotaMutedTextColor()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { months ->
                val isSelected = selectedMonths == months
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) primary.copy(alpha = 0.2f) else Glass.colors.fill2,
                    border = BorderStroke(
                        width = if (isSelected) 1.4.dp else 1.dp,
                        color = if (isSelected) primary.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectMonths(months) }
                        .testTag("inst_interval_$months")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(
                                R.string.bahesab_res_months_suffix,
                                PersianNumberFormatter.formatDigits(months, currency)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QarzAlHasanahPreviewCard(
    result: QarzAlHasanahResult,
    finalSchedule: List<Long>,
    currency: AppCurrency
) {
    val totalPayable = finalSchedule.sum()
    val hasOverrides = finalSchedule != result.schedule
    PreviewContainer(title = stringResource(R.string.inst_preview_qarz_title)) {
        PreviewLine(
            text = stringResource(
                R.string.inst_preview_regular_inst,
                PersianNumberFormatter.formatCurrency(result.regularInstallment, currency)
            ),
            highlighted = true
        )
        result.feeInstallments.forEach { feeItem ->
            val effectiveAmount = finalSchedule.getOrNull(feeItem.installmentNumber - 1) ?: feeItem.amount
            PreviewLine(
                text = stringResource(
                    R.string.inst_preview_fee_inst,
                    PersianNumberFormatter.formatDigits(feeItem.installmentNumber, currency),
                    PersianNumberFormatter.formatCurrency(effectiveAmount, currency)
                )
            )
        }
        HorizontalDivider(color = IncomeGreen.copy(alpha = 0.25f))
        PreviewLine(
            text = stringResource(
                R.string.inst_preview_total_fee,
                PersianNumberFormatter.formatCurrency(result.totalFee, currency)
            )
        )
        PreviewLine(
            text = stringResource(
                R.string.inst_preview_total_payable,
                PersianNumberFormatter.formatCurrency(totalPayable, currency)
            ),
            highlighted = true
        )
        if (!hasOverrides) {
            Text(
                text = stringResource(R.string.inst_preview_variable_note),
                style = MaterialTheme.typography.bodySmall,
                color = dodotaMutedTextColor()
            )
        }
    }
}

@Composable
fun EqualLoanPreviewCard(
    result: EqualLoanResult,
    finalSchedule: List<Long>,
    currency: AppCurrency
) {
    val totalPayable = finalSchedule.sum()
    PreviewContainer(title = stringResource(R.string.inst_preview_interest_title)) {
        PreviewLine(
            text = stringResource(
                R.string.inst_preview_each_inst,
                PersianNumberFormatter.formatCurrency(result.installmentRounded, currency)
            ),
            highlighted = true
        )
        PreviewLine(
            text = stringResource(
                R.string.inst_preview_total_interest,
                PersianNumberFormatter.formatCurrency(result.totalInterestExact, currency)
            )
        )
        PreviewLine(
            text = stringResource(
                R.string.inst_preview_total_payable,
                PersianNumberFormatter.formatCurrency(totalPayable, currency)
            ),
            highlighted = true
        )
    }
}

@Composable
fun SteppedLoanPreviewCard(
    result: SteppedLoanResult,
    finalSchedule: List<Long>,
    currency: AppCurrency
) {
    val totalPayable = finalSchedule.sum()
    PreviewContainer(title = stringResource(R.string.inst_preview_stepped_title)) {
        result.yearlyMonthlyInstallmentsRounded.forEachIndexed { idx, monthly ->
            PreviewLine(
                text = stringResource(
                    R.string.inst_preview_stepped_year,
                    PersianNumberFormatter.formatDigits(idx + 1, currency),
                    PersianNumberFormatter.formatCurrency(monthly, currency)
                ),
                highlighted = idx == 0
            )
        }
        HorizontalDivider(color = IncomeGreen.copy(alpha = 0.25f))
        PreviewLine(
            text = stringResource(
                R.string.inst_preview_total_interest,
                PersianNumberFormatter.formatCurrency(result.totalInterestExact, currency)
            )
        )
        PreviewLine(
            text = stringResource(
                R.string.inst_preview_total_payable,
                PersianNumberFormatter.formatCurrency(totalPayable, currency)
            ),
            highlighted = true
        )
        Text(
            text = stringResource(R.string.inst_preview_variable_note),
            style = MaterialTheme.typography.bodySmall,
            color = dodotaMutedTextColor()
        )
    }
}

@Composable
private fun PreviewContainer(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = IncomeGreen.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Calculate,
                    contentDescription = null,
                    tint = IncomeGreen,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = IncomeGreen
                )
            }
            content()
        }
    }
}

@Composable
private fun PreviewLine(
    text: String,
    highlighted: Boolean = false
) {
    Text(
        text = text,
        style = if (highlighted) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
        fontWeight = if (highlighted) FontWeight.ExtraBold else FontWeight.Medium,
        color = if (highlighted) MaterialTheme.colorScheme.onSurface else dodotaMutedTextColor()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomInstallmentOverridesSection(
    maxCount: Int,
    overrides: Map<Int, Long>,
    currency: AppCurrency,
    onAddOverride: (index: Int, amount: Long) -> Unit,
    onRemoveOverride: (index: Int) -> Unit
) {
    val context = LocalContext.current
    var indexText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }

    DodotaExpandableSection(
        title = stringResource(R.string.inst_custom_override_title),
        icon = Icons.Default.Tune,
        initiallyExpanded = overrides.isNotEmpty()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.inst_custom_override_hint),
                style = MaterialTheme.typography.bodySmall,
                color = dodotaMutedTextColor()
            )
            DodotaTextField(
                value = PersianNumberFormatter.formatDigits(indexText, currency),
                onValueChange = {
                    indexText = PersianNumberFormatter.toEnglishDigits(it).filter { c -> c.isDigit() }
                },
                label = stringResource(R.string.inst_custom_override_index_label),
                leadingIcon = Icons.Default.Numbers,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            PersianAmountInput(
                value = amountText,
                onValueChange = { amountText = it },
                currency = currency,
                label = stringResource(R.string.inst_custom_override_amount_label)
            )
            OutlinedButton(
                onClick = {
                    val idx = indexText.toIntOrNull() ?: 0
                    val amt = PersianNumberFormatter.parseAmount(amountText)
                    when {
                        idx < 1 || idx > maxCount -> {
                            Toast.makeText(
                                context,
                                context.getString(
                                    R.string.inst_custom_override_err_index,
                                    PersianNumberFormatter.formatDigits(maxCount, currency)
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        amt <= 0L -> {
                            Toast.makeText(
                                context,
                                context.getString(R.string.inst_custom_override_err_amount),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        else -> {
                            onAddOverride(idx, amt)
                            indexText = ""
                            amountText = ""
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("inst_custom_override_add_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.inst_custom_override_add_btn), fontWeight = FontWeight.Bold)
            }

            if (overrides.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    overrides.entries.sortedBy { it.key }.forEach { (idx, amt) ->
                        val formattedIdx = PersianNumberFormatter.formatDigits(idx, currency)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.inst_custom_override_chip,
                                        formattedIdx,
                                        PersianNumberFormatter.formatCurrency(amt, currency)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(
                                    onClick = { onRemoveOverride(idx) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.inst_custom_override_remove_cd, formattedIdx),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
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
