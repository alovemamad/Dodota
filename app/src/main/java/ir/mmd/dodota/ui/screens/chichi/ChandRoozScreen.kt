package ir.mmd.dodota.ui.screens.chichi

import android.util.Log
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.res.stringResource
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.ChandRoozCategory
import ir.mmd.dodota.data.model.ChandRoozRecordEntity
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalContext
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.DodotaExtendedFloatingAddButton
import ir.mmd.dodota.ui.components.DodotaPrintDialog
import ir.mmd.dodota.ui.components.DodotaPrintIconButton
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.PrintDatePreset
import ir.mmd.dodota.ui.components.PrintableSubSection
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassChip
import ir.mmd.dodota.ui.glass.LocalGlassBackdrop
import ir.mmd.dodota.ui.glass.RegisterModalBlur
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.ui.glass.glassRimBrush
import ir.mmd.dodota.ui.theme.LocalDodotaGlassStyle
import ir.mmd.dodota.util.DodotaPrintBuilders
import ir.mmd.dodota.util.DodotaPrintHelper
import ir.mmd.dodota.util.PersianDate
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun ChandRoozScreen(
    repository: DodotaRepository,
    userPreferences: UserPreferences,
    onBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val allRecords by repository.allChandRoozRecords.collectAsState(initial = emptyList())
    val glassStyle = LocalDodotaGlassStyle.current

    var selectedFilterCategory by remember { mutableStateOf<ChandRoozCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var recordToEdit by remember { mutableStateOf<ChandRoozRecordEntity?>(null) }
    var recordToDelete by remember { mutableStateOf<ChandRoozRecordEntity?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // Filtered records
    val filteredRecords = remember(allRecords, selectedFilterCategory, searchQuery, context) {
        allRecords.filter { record ->
            val matchesCategory = selectedFilterCategory == null || record.category == selectedFilterCategory
            val matchesSearch = searchQuery.isBlank() ||
                    record.title.contains(searchQuery, ignoreCase = true) ||
                    record.location.contains(searchQuery, ignoreCase = true) ||
                    record.note.contains(searchQuery, ignoreCase = true) ||
                    record.customCategory.contains(searchQuery, ignoreCase = true) ||
                    context.getString(record.category.titleRes).contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesSearch
        }
    }

    // Statistics calculations for the requested categories
    val totalMissionDays = remember(allRecords) {
        allRecords.filter { it.category == ChandRoozCategory.MISSION }.sumOf { it.daysCount }
    }
    val totalLeaveDays = remember(allRecords) {
        allRecords.filter { it.category == ChandRoozCategory.LEAVE }.sumOf { it.daysCount }
    }
    val totalSickLeaveDays = remember(allRecords) {
        allRecords.filter { it.category == ChandRoozCategory.SICK_LEAVE }.sumOf { it.daysCount }
    }
    val totalBankCount = remember(allRecords) {
        allRecords.count { it.category == ChandRoozCategory.BANK }
    }

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.chandrooz_title),
                onBackClick = onBack,
                actions = {
                    DodotaPrintIconButton(
                        onClick = { showPrintDialog = true },
                        testTag = "chand_rooz_print_button"
                    )
                }
            )
        },
        floatingActionButton = {
            DodotaExtendedFloatingAddButton(
                onClick = {
                    recordToEdit = null
                    showAddEditDialog = true
                },
                text = stringResource(R.string.chandrooz_add_cd),
                icon = Icons.Default.Add,
                modifier = Modifier
                    .testTag("chand_rooz_add_fab")
                    .padding(bottom = 12.dp)
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header Banner & Intro
            item {
                GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                            )
                                        )
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(R.string.chandrooz_hero_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.chandrooz_hero_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.chandrooz_hero_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = dodotaMutedTextColor()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Category Stats Grid (4 columns)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatPill(
                                title = stringResource(ChandRoozCategory.MISSION.titleRes),
                                value = stringResource(R.string.chandrooz_stats_days_suffix, PersianNumberFormatter.formatDigits(totalMissionDays)),
                                color = Color(0xFF2563EB),
                                modifier = Modifier.weight(1f)
                            )
                            StatPill(
                                title = stringResource(ChandRoozCategory.LEAVE.titleRes),
                                value = stringResource(R.string.chandrooz_stats_days_suffix, PersianNumberFormatter.formatDigits(totalLeaveDays)),
                                color = Color(0xFF10B981),
                                modifier = Modifier.weight(1f)
                            )
                            StatPill(
                                title = stringResource(ChandRoozCategory.SICK_LEAVE.titleRes),
                                value = stringResource(R.string.chandrooz_stats_days_suffix, PersianNumberFormatter.formatDigits(totalSickLeaveDays)),
                                color = Color(0xFFEF4444),
                                modifier = Modifier.weight(1f)
                            )
                            StatPill(
                                title = stringResource(ChandRoozCategory.BANK.titleRes),
                                value = stringResource(R.string.chandrooz_count_suffix, PersianNumberFormatter.formatDigits(totalBankCount)),
                                color = Color(0xFFF59E0B),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. Search & Dropdown Filter Row (فیلتر کشویی در بالا)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Search TextField
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.chandrooz_search_short), fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.tx_clear_cd), modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                            unfocusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                            focusedPlaceholderColor = dodotaMutedTextColor(),
                            unfocusedPlaceholderColor = dodotaMutedTextColor(),
                            focusedContainerColor = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chand_rooz_search_field")
                    )

                    // Dropdown Filter Button (فیلتر کشویی)
                    var isDropdownExpanded by remember { mutableStateOf(false) }
                    if (isDropdownExpanded) {
                        RegisterModalBlur()
                    }

                    Box {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selectedFilterCategory != null) MaterialTheme.colorScheme.primaryContainer
                            else if (Glass.active) Glass.colors.fill2
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (selectedFilterCategory != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .height(56.dp)
                                .clickable { isDropdownExpanded = true }
                                .testTag("chand_rooz_filter_dropdown_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = stringResource(R.string.chandrooz_filter_cat_cd),
                                    tint = if (selectedFilterCategory != null) MaterialTheme.colorScheme.primary
                                    else dodotaMutedTextColor(),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = selectedFilterCategory?.let { stringResource(it.titleRes) }
                                        ?: stringResource(R.string.chandrooz_filter_all_plain),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selectedFilterCategory != null) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selectedFilterCategory != null) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = if (isDropdownExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = dodotaMutedTextColor(),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = isDropdownExpanded,
                            onDismissRequest = { isDropdownExpanded = false },
                            shape = RoundedCornerShape(20.dp),
                            containerColor = if (Glass.active) Glass.colors.menu else MaterialTheme.colorScheme.surface,
                            border = if (Glass.active) BorderStroke(1.dp, glassRimBrush(Glass.colors)) else null,
                            modifier = Modifier.widthIn(min = 210.dp)
                        ) {
                            // Option: All categories
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                            Text(
                                                text = stringResource(R.string.chandrooz_filter_all_plain),
                                                fontWeight = if (selectedFilterCategory == null) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = PersianNumberFormatter.formatDigits(allRecords.size),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                },
                                trailingIcon = {
                                    if (selectedFilterCategory == null) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    selectedFilterCategory = null
                                    isDropdownExpanded = false
                                }
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            // Options: 5 specific categories
                            ChandRoozCategory.entries.forEach { category ->
                                val isCatSelected = selectedFilterCategory == category
                                val count = allRecords.count { it.category == category }
                                val catColor = try {
                                    Color(android.graphics.Color.parseColor(category.defaultColorHex))
                                } catch (e: Exception) {
                                    Log.w("ChandRoozScreen", "Invalid category color '${category.defaultColorHex}'", e)
                                    MaterialTheme.colorScheme.primary
                                }

                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(catColor)
                                                )
                                                Text(
                                                    text = stringResource(category.titleRes),
                                                    fontWeight = if (isCatSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = catColor.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = PersianNumberFormatter.formatDigits(count),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = catColor,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    },
                                    trailingIcon = {
                                        if (isCatSelected) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = catColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedFilterCategory = category
                                        isDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Active Filter Chip if selected
            if (selectedFilterCategory != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.chandrooz_active_filter_prefix),
                                style = MaterialTheme.typography.labelSmall,
                                color = dodotaMutedTextColor()
                            )
                            AssistChip(
                                onClick = {},
                                label = { Text(stringResource(selectedFilterCategory!!.titleRes), fontWeight = FontWeight.Bold) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(R.string.chandrooz_remove_filter_cd),
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { selectedFilterCategory = null }
                                    )
                                },
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        Text(
                            text = stringResource(
                                R.string.chandrooz_found_events_count,
                                PersianNumberFormatter.formatDigits(filteredRecords.size)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 3. Records List or Empty State
            if (filteredRecords.isEmpty()) {
                item {
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EventAvailable,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (searchQuery.isNotEmpty() || selectedFilterCategory != null)
                                    stringResource(R.string.chandrooz_empty_filtered_title)
                                else stringResource(R.string.chandrooz_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.chandrooz_empty_example),
                                style = MaterialTheme.typography.bodySmall,
                                color = dodotaMutedTextColor(),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    recordToEdit = null
                                    showAddEditDialog = true
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.chandrooz_add_first_btn))
                            }
                        }
                    }
                }
            } else {
                items(filteredRecords, key = { it.id }) { record ->
                    ChandRoozRecordCard(
                        record = record,
                        onEdit = {
                            recordToEdit = record
                            showAddEditDialog = true
                        },
                        onDelete = {
                            recordToDelete = record
                        }
                    )
                }
            }
        }
    }

    // Add / Edit Dialog
    if (showAddEditDialog) {
        AddEditChandRoozDialog(
            record = recordToEdit,
            onDismiss = {
                showAddEditDialog = false
                recordToEdit = null
            },
            onSave = { updatedRecord ->
                coroutineScope.launch {
                    if (updatedRecord.id == 0L) {
                        repository.insertChandRoozRecord(updatedRecord)
                        if (selectedFilterCategory != null && updatedRecord.category != selectedFilterCategory) {
                            selectedFilterCategory = null
                        }
                        if (searchQuery.isNotBlank() &&
                            !updatedRecord.title.contains(searchQuery, ignoreCase = true) &&
                            !updatedRecord.location.contains(searchQuery, ignoreCase = true) &&
                            !updatedRecord.note.contains(searchQuery, ignoreCase = true) &&
                            !updatedRecord.customCategory.contains(searchQuery, ignoreCase = true) &&
                            !context.getString(updatedRecord.category.titleRes).contains(searchQuery, ignoreCase = true)
                        ) {
                            searchQuery = ""
                        }
                    } else {
                        repository.updateChandRoozRecord(updatedRecord)
                    }
                    showAddEditDialog = false
                    recordToEdit = null
                }
            }
        )
    }

    // Delete Confirmation Dialog
    if (recordToDelete != null) {
        val target = recordToDelete!!
        DodotaAlertDialog(
            onDismissRequest = { recordToDelete = null },
            title = { Text(stringResource(R.string.chandrooz_delete_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.chandrooz_delete_confirm_irreversible, target.title))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        coroutineScope.launch {
                            repository.deleteChandRoozRecord(target)
                            recordToDelete = null
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { recordToDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showPrintDialog) {
        val subSections = listOf(
            PrintableSubSection("mission", stringResource(R.string.chandrooz_print_missions), stringResource(R.string.chandrooz_print_missions_sub)),
            PrintableSubSection("leave", stringResource(R.string.chandrooz_print_leaves), stringResource(R.string.chandrooz_print_leaves_sub)),
            PrintableSubSection("sick", stringResource(R.string.chandrooz_print_sicks), stringResource(R.string.chandrooz_print_sicks_sub)),
            PrintableSubSection("bank", stringResource(R.string.chandrooz_print_banks), stringResource(R.string.chandrooz_print_banks_sub)),
            PrintableSubSection("other", stringResource(R.string.chandrooz_print_others), stringResource(R.string.chandrooz_print_others_sub))
        )
        DodotaPrintDialog(
            sectionTitle = stringResource(R.string.chandrooz_print_title),
            userPreferences = userPreferences,
            supportsDateRange = true,
            initialPreset = PrintDatePreset.ALL,
            subSections = subSections,
            countProvider = { key, s, e ->
                fun inRange(ms: Long) = (s == null || ms >= s) && (e == null || ms <= e)
                val cat = when (key) {
                    "mission" -> ChandRoozCategory.MISSION
                    "leave" -> ChandRoozCategory.LEAVE
                    "sick" -> ChandRoozCategory.SICK_LEAVE
                    "bank" -> ChandRoozCategory.BANK
                    "other" -> ChandRoozCategory.OTHER
                    else -> null
                }
                if (cat == null) null
                else allRecords.count { it.category == cat && (inRange(it.startDateMillis) || inRange(it.endDateMillis)) }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                val doc = DodotaPrintBuilders.buildChandRoozDocument(
                    context = context,
                    payload = payload,
                    records = allRecords,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}

@Composable
private fun StatPill(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = dodotaMutedTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
        }
    }
}

@Composable
fun ChandRoozRecordCard(
    record: ChandRoozRecordEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val category = record.category
    val categoryColor = try {
        Color(android.graphics.Color.parseColor(record.colorHex))
    } catch (e: Exception) {
        Log.w("ChandRoozScreen", "Invalid record colorHex '${record.colorHex}'", e)
        Color(android.graphics.Color.parseColor(category.defaultColorHex))
    }

    val iconVector = when (category) {
        ChandRoozCategory.MISSION -> Icons.Default.FlightTakeoff
        ChandRoozCategory.LEAVE -> Icons.Default.BeachAccess
        ChandRoozCategory.SICK_LEAVE -> Icons.Default.MedicalServices
        ChandRoozCategory.BANK -> Icons.Default.AccountBalance
        ChandRoozCategory.OTHER -> Icons.Default.EditNote
    }

    // Display title for category: if OTHER and customCategory is set, show custom label!
    val displayCategoryTitle = if (category == ChandRoozCategory.OTHER && record.customCategory.isNotBlank()) {
        record.customCategory
    } else {
        stringResource(category.titleRes)
    }

    GlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chand_rooz_card_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Row 1: Category badge + Days count badge + Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Category Badge
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = categoryColor.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, categoryColor.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = null,
                                tint = categoryColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = displayCategoryTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = categoryColor
                            )
                        }
                    }

                    // Days Tag
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (record.daysCount > 1) {
                                stringResource(R.string.chandrooz_stats_days_suffix, PersianNumberFormatter.formatDigits(record.daysCount))
                            } else {
                                stringResource(R.string.chandrooz_single_day_pill)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Edit & Delete icons
                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.common_edit),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.common_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Title
            Text(
                text = record.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Dates presentation
            val startDateFormatted = PersianDateHelper.formatToPersianDate(record.startDateMillis)
            val endDateFormatted = PersianDateHelper.formatToPersianDate(record.endDateMillis)
            val excludedSet = remember(record.excludedDays) {
                record.excludedDays.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
            }
            val selectedDayItems = remember(record.startDateMillis, record.endDateMillis, record.isRange, excludedSet) {
                if (record.isRange && excludedSet.isNotEmpty()) {
                    val startP = PersianDateHelper.fromMillis(record.startDateMillis)
                    val endP = PersianDateHelper.fromMillis(record.endDateMillis)
                    generateDaysInRange(
                        startP.year, startP.month, startP.day,
                        endP.year, endP.month, endP.day
                    ).filter { it.dateKey !in excludedSet }
                } else {
                    emptyList()
                }
            }

            if (selectedDayItems.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = dodotaMutedTextColor(),
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val previewLimit = 8
                        selectedDayItems.take(previewLimit).forEach { dayItem ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = PersianNumberFormatter.formatDigits(dayItem.displayDate),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = dodotaMutedTextColor(),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (selectedDayItems.size > previewLimit) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.chandrooz_more_days_badge,
                                        PersianNumberFormatter.formatDigits(selectedDayItems.size - previewLimit)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = dodotaMutedTextColor(),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (record.isRange && record.daysCount > 1) {
                            stringResource(R.string.chandrooz_from_to_date, startDateFormatted, endDateFormatted)
                        } else {
                            stringResource(R.string.chandrooz_date_colon, startDateFormatted)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = dodotaMutedTextColor()
                    )
                }
            }

            // Location if provided
            if (record.location.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = dodotaMutedTextColor(),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.chandrooz_location_colon, record.location),
                        style = MaterialTheme.typography.bodySmall,
                        color = dodotaMutedTextColor()
                    )
                }
            }

            // Note if provided
            if (record.note.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = record.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = dodotaMutedTextColor(),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

data class ChandRoozDayItem(
    val year: Int,
    val month: Int,
    val day: Int,
    val dateKey: String,
    val weekdayIndex: Int,
    val weekdayName: String,
    val displayDate: String,
    val isFriday: Boolean,
    val isThursday: Boolean,
    val millis: Long
)

private fun generateDaysInRange(
    startYear: Int, startMonth: Int, startDay: Int,
    endYear: Int, endMonth: Int, endDay: Int
): List<ChandRoozDayItem> {
    val startMillis = PersianDateHelper.toMillis(startYear, startMonth, startDay, 12, 0)
    val endMillis = PersianDateHelper.toMillis(endYear, endMonth, endDay, 12, 0)
    if (endMillis < startMillis) {
        val wIndex = getPersianDayOfWeekIndex(startYear, startMonth, startDay)
        val monthName = PersianDateHelper.PERSIAN_MONTHS.getOrElse(startMonth - 1) { "" }
        return listOf(
            ChandRoozDayItem(
                year = startYear,
                month = startMonth,
                day = startDay,
                dateKey = "$startYear/${startMonth.toString().padStart(2, '0')}/${startDay.toString().padStart(2, '0')}",
                weekdayIndex = wIndex,
                weekdayName = PersianDateHelper.PERSIAN_WEEKDAYS.getOrElse(wIndex) { "" },
                displayDate = "$startDay $monthName",
                isFriday = wIndex == 6,
                isThursday = wIndex == 5,
                millis = startMillis
            )
        )
    }

    val list = mutableListOf<ChandRoozDayItem>()
    val oneDayMillis = 24 * 60 * 60 * 1000L
    var currentMillis = startMillis
    var counter = 0
    while (currentMillis <= endMillis + (oneDayMillis / 2) && counter < 1500) {
        counter++
        val pDate = PersianDateHelper.fromMillis(currentMillis)
        val wIndex = getPersianDayOfWeekIndex(pDate.year, pDate.month, pDate.day)
        val monthName = PersianDateHelper.PERSIAN_MONTHS.getOrElse(pDate.month - 1) { "" }
        val dateKey = formatDateKey(pDate.year, pDate.month, pDate.day)
        list.add(
            ChandRoozDayItem(
                year = pDate.year,
                month = pDate.month,
                day = pDate.day,
                dateKey = dateKey,
                weekdayIndex = wIndex,
                weekdayName = PersianDateHelper.PERSIAN_WEEKDAYS.getOrElse(wIndex) { "" },
                displayDate = "${pDate.day} $monthName",
                isFriday = wIndex == 6,
                isThursday = wIndex == 5,
                millis = currentMillis
            )
        )
        currentMillis += oneDayMillis
    }
    return list
}

private fun formatDateKey(year: Int, month: Int, day: Int): String =
    "$year/${month.toString().padStart(2, '0')}/${day.toString().padStart(2, '0')}"

private fun parseDateKey(key: String): PersianDate? {
    val parts = key.split("/")
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    return PersianDate(y, m, d)
}

private fun formatShortPersianDate(key: String): String {
    val p = parseDateKey(key) ?: return PersianNumberFormatter.formatDigits(key)
    val monthName = PersianDateHelper.getMonthName(p.month)
    return "${PersianNumberFormatter.formatDigits(p.day)} $monthName"
}

@Composable
fun AddEditChandRoozDialog(
    record: ChandRoozRecordEntity?,
    onDismiss: () -> Unit,
    onSave: (ChandRoozRecordEntity) -> Unit
) {
    val isEdit = record != null
    val context = LocalContext.current
    val today = remember { PersianDateHelper.getCurrentPersianDate() }

    var title by remember { mutableStateOf(record?.title ?: "") }
    var selectedCategory by remember { mutableStateOf(record?.category ?: ChandRoozCategory.MISSION) }
    var customCategory by remember { mutableStateOf(record?.customCategory ?: "") }
    var location by remember { mutableStateOf(record?.location ?: "") }
    var note by remember { mutableStateOf(record?.note ?: "") }

    // Initial selected date keys reconstructed from record or defaulted to today
    val initialSelectedKeys = remember(record) {
        if (record == null) {
            setOf(formatDateKey(today.year, today.month, today.day))
        } else {
            val startP = PersianDateHelper.fromMillis(record.startDateMillis)
            val startKey = formatDateKey(startP.year, startP.month, startP.day)
            if (!record.isRange) {
                setOf(startKey)
            } else {
                val endP = PersianDateHelper.fromMillis(record.endDateMillis)
                val excludedSet = record.excludedDays
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .toSet()
                val restored = generateDaysInRange(
                    startP.year, startP.month, startP.day,
                    endP.year, endP.month, endP.day
                )
                    .map { it.dateKey }
                    .filter { it !in excludedSet }
                    .toSet()
                restored.ifEmpty { setOf(startKey) }
            }
        }
    }

    var selectedDateKeys by remember(record) { mutableStateOf(initialSelectedKeys) }
    var showMultiDatePicker by remember { mutableStateOf(false) }

    val sortedSelectedKeys = remember(selectedDateKeys) { selectedDateKeys.sorted() }
    val currentDays = sortedSelectedKeys.size

    RegisterModalBlur()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(
            LocalGlassBackdrop provides null,
            LocalContentColor provides (if (Glass.active) Glass.colors.label else MaterialTheme.colorScheme.onSurface)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (Glass.active) Glass.colors.dim else Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                shape = RoundedCornerShape(26.dp),
                isHighlighted = true,
                isPopup = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(if (isEdit) R.string.chandrooz_dialog_edit_title else R.string.chandrooz_add_cd),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close))
                        }
                    }

                    // Title Input
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.chandrooz_title_input_label)) },
                        placeholder = { Text(stringResource(R.string.chandrooz_title_input_ph)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                            unfocusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                            focusedLabelColor = MaterialTheme.colorScheme.primary,
                            unfocusedLabelColor = dodotaMutedTextColor(),
                            focusedPlaceholderColor = dodotaMutedTextColor(),
                            unfocusedPlaceholderColor = dodotaMutedTextColor(),
                            focusedContainerColor = if (Glass.active) Glass.colors.popup else MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = if (Glass.active) Glass.colors.cell else MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = if (Glass.active) Glass.colors.separator else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chand_rooz_title_input")
                    )

                    // 5 Categories Selector (ماموریت، مرخصی، استعلاجی، بانک، سایر موارد)
                    Text(
                        text = stringResource(R.string.chandrooz_cat_colon),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChandRoozCategory.entries.forEach { cat ->
                            val isSelected = selectedCategory == cat
                            val catColor = try {
                                Color(android.graphics.Color.parseColor(cat.defaultColorHex))
                            } catch (e: Exception) {
                                Log.w("ChandRoozScreen", "Invalid chip color '${cat.defaultColorHex}'", e)
                                MaterialTheme.colorScheme.primary
                            }

                            if (Glass.active) {
                                GlassChip(
                                    label = stringResource(cat.titleRes),
                                    selected = isSelected,
                                    onClick = { selectedCategory = cat }
                                )
                            } else {
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(stringResource(cat.titleRes), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(catColor)
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }
                    }

                    // If "سایر موارد" is chosen -> show custom category textfield
                    AnimatedVisibility(visible = selectedCategory == ChandRoozCategory.OTHER) {
                        OutlinedTextField(
                            value = customCategory,
                            onValueChange = { customCategory = it },
                            label = { Text(stringResource(R.string.chandrooz_custom_cat_label)) },
                            placeholder = { Text(stringResource(R.string.chandrooz_custom_cat_ph)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                                unfocusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                                focusedLabelColor = MaterialTheme.colorScheme.primary,
                                unfocusedLabelColor = dodotaMutedTextColor(),
                                focusedPlaceholderColor = dodotaMutedTextColor(),
                                unfocusedPlaceholderColor = dodotaMutedTextColor(),
                                focusedContainerColor = if (Glass.active) Glass.colors.popup else MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = if (Glass.active) Glass.colors.cell else MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = if (Glass.active) Glass.colors.separator else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            ),
                            leadingIcon = {
                                Icon(Icons.Default.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chand_rooz_custom_category_input")
                        )
                    }

                // Clean Calendar Multi-Day Selector Card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.chandrooz_dates_section_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (currentDays > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = if (currentDays > 0) {
                                stringResource(R.string.chandrooz_stats_days_suffix, PersianNumberFormatter.formatDigits(currentDays))
                            } else {
                                stringResource(R.string.chandrooz_not_selected)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (currentDays > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showMultiDatePicker = true }
                        .testTag("chand_rooz_calendar_selector_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = when (currentDays) {
                                            0 -> stringResource(R.string.chandrooz_pick_from_calendar)
                                            1 -> formatShortPersianDate(sortedSelectedKeys.first())
                                            else -> stringResource(R.string.chandrooz_days_chosen, PersianNumberFormatter.formatDigits(currentDays))
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.chandrooz_tap_calendar_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = dodotaMutedTextColor()
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = { showMultiDatePicker = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.EditCalendar, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.chandrooz_calendar_btn), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (sortedSelectedKeys.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                sortedSelectedKeys.forEach { key ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                                        modifier = Modifier.clickable {
                                            selectedDateKeys = selectedDateKeys - key
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = formatShortPersianDate(key),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = stringResource(R.string.chandrooz_remove_day_cd),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Location Input (Optional)
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(stringResource(R.string.chandrooz_location_label)) },
                    placeholder = { Text(stringResource(R.string.chandrooz_location_ph)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                        unfocusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        unfocusedLabelColor = dodotaMutedTextColor(),
                        focusedPlaceholderColor = dodotaMutedTextColor(),
                        unfocusedPlaceholderColor = dodotaMutedTextColor(),
                        focusedContainerColor = if (Glass.active) Glass.colors.popup else MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = if (Glass.active) Glass.colors.cell else MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = if (Glass.active) Glass.colors.separator else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    ),
                    leadingIcon = {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = dodotaMutedTextColor())
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // Note Input (Optional)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.chandrooz_note_label)) },
                    placeholder = { Text(stringResource(R.string.chandrooz_note_ph)) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                        unfocusedTextColor = glassPageContentColor(MaterialTheme.colorScheme.onSurface),
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        unfocusedLabelColor = dodotaMutedTextColor(),
                        focusedPlaceholderColor = dodotaMutedTextColor(),
                        unfocusedPlaceholderColor = dodotaMutedTextColor(),
                        focusedContainerColor = if (Glass.active) Glass.colors.popup else MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = if (Glass.active) Glass.colors.cell else MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = if (Glass.active) Glass.colors.separator else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Action Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.common_cancel))
                    }

                    Button(
                        enabled = currentDays > 0,
                        onClick = {
                            val parsedDates = sortedSelectedKeys.mapNotNull { parseDateKey(it) }
                            if (parsedDates.isEmpty()) return@Button

                            val firstDate = parsedDates.first()
                            val lastDate = parsedDates.last()
                            val effectiveIsRange = parsedDates.size > 1
                            val effectiveStartMillis = PersianDateHelper.toMillis(firstDate.year, firstDate.month, firstDate.day, 8, 0)
                            val effectiveEndMillis = PersianDateHelper.toMillis(lastDate.year, lastDate.month, lastDate.day, 20, 0)

                            val excludedString = if (!effectiveIsRange) {
                                ""
                            } else {
                                val allInSpan = generateDaysInRange(
                                    firstDate.year, firstDate.month, firstDate.day,
                                    lastDate.year, lastDate.month, lastDate.day
                                ).map { it.dateKey }.toSet()
                                (allInSpan - selectedDateKeys).sorted().joinToString(",")
                            }

                            val resolvedCustomCat = if (selectedCategory == ChandRoozCategory.OTHER) customCategory.trim() else ""
                            val defaultTitle = if (selectedCategory == ChandRoozCategory.OTHER && resolvedCustomCat.isNotBlank()) {
                                resolvedCustomCat
                            } else {
                                context.getString(selectedCategory.titleRes)
                            }

                            val resolvedTitle = if (title.isBlank()) {
                                if (parsedDates.size > 1) {
                                    context.getString(
                                        R.string.chandrooz_days_paren,
                                        defaultTitle,
                                        PersianNumberFormatter.formatDigits(parsedDates.size)
                                    )
                                } else {
                                    defaultTitle
                                }
                            } else title.trim()

                            val newRecord = (record ?: ChandRoozRecordEntity(
                                title = resolvedTitle
                            )).copy(
                                title = resolvedTitle,
                                category = selectedCategory,
                                isRange = effectiveIsRange,
                                startDateMillis = effectiveStartMillis,
                                endDateMillis = effectiveEndMillis,
                                daysCount = parsedDates.size,
                                location = location.trim(),
                                note = note.trim(),
                                colorHex = selectedCategory.defaultColorHex,
                                customCategory = resolvedCustomCat,
                                excludedDays = excludedString
                            )
                            onSave(newRecord)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chand_rooz_save_button")
                    ) {
                        Text(
                            stringResource(if (isEdit) R.string.chandrooz_dialog_edit_confirm else R.string.chandrooz_dialog_add_confirm),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                }
            }
        }
        }
    }

    if (showMultiDatePicker) {
        val anchorDate = sortedSelectedKeys.firstOrNull()?.let { parseDateKey(it) } ?: today
        PersianMultiDateCalendarDialog(
            initialYear = anchorDate.year,
            initialMonth = anchorDate.month,
            initialSelectedKeys = selectedDateKeys,
            onDismiss = { showMultiDatePicker = false },
            onConfirm = { newSelectedKeys ->
                selectedDateKeys = newSelectedKeys
                showMultiDatePicker = false
            }
        )
    }
}

@Composable
fun PersianMultiDateCalendarDialog(
    initialYear: Int,
    initialMonth: Int,
    initialSelectedKeys: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    var pickerYear by remember { mutableIntStateOf(initialYear) }
    var pickerMonth by remember { mutableIntStateOf(initialMonth) }
    var isYearPickerOpen by remember { mutableStateOf(false) }
    var tempSelectedKeys by remember { mutableStateOf(initialSelectedKeys) }

    val today = remember { PersianDateHelper.getCurrentPersianDate() }
    val daysInMonth = remember(pickerYear, pickerMonth) {
        PersianDateHelper.getDaysInPersianMonth(pickerYear, pickerMonth)
    }
    val firstDayOffset = remember(pickerYear, pickerMonth) {
        getPersianDayOfWeekIndex(pickerYear, pickerMonth, 1)
    }
    val sortedTempKeys = remember(tempSelectedKeys) { tempSelectedKeys.sorted() }

    RegisterModalBlur()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(
            LocalGlassBackdrop provides null,
            LocalContentColor provides (if (Glass.active) Glass.colors.label else MaterialTheme.colorScheme.onSurface)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (Glass.active) Glass.colors.dim else Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                shape = RoundedCornerShape(26.dp),
                isHighlighted = true,
                isPopup = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                // Dialog Title & Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.chandrooz_multi_days_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Selected Days Summary Banner
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = if (tempSelectedKeys.isEmpty()) {
                                        stringResource(R.string.chandrooz_multi_none_selected)
                                    } else {
                                        stringResource(R.string.chandrooz_days_chosen, PersianNumberFormatter.formatDigits(tempSelectedKeys.size))
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.chandrooz_tap_calendar_days),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = dodotaMutedTextColor()
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (tempSelectedKeys.isNotEmpty()) {
                                    TextButton(
                                        onClick = { tempSelectedKeys = emptySet() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text(stringResource(R.string.chandrooz_clear_short), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        pickerYear = today.year
                                        pickerMonth = today.month
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Today, contentDescription = stringResource(R.string.common_today), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (sortedTempKeys.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                sortedTempKeys.forEach { key ->
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (Glass.active) Glass.colors.fill2 else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier.clickable { tempSelectedKeys = tempSelectedKeys - key }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = formatShortPersianDate(key),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.chandrooz_remove_short),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Month & Year Header with Navigation Arrows
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            if (pickerMonth > 1) {
                                pickerMonth--
                            } else if (pickerYear > 1400) {
                                pickerYear--
                                pickerMonth = 12
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.comp_prev_month), modifier = Modifier.size(18.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isYearPickerOpen) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        else if (Glass.active) Glass.colors.fill2
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.clickable { isYearPickerOpen = !isYearPickerOpen }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${PersianDateHelper.getMonthName(pickerMonth)} ${PersianNumberFormatter.formatDigits(pickerYear)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Icon(
                                if (isYearPickerOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    FilledTonalIconButton(
                        onClick = {
                            if (pickerMonth < 12) {
                                pickerMonth++
                            } else if (pickerYear < 1415) {
                                pickerYear++
                                pickerMonth = 1
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.comp_next_month), modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (isYearPickerOpen) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.comp_select_year),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        val yearsList = (1400..1415).toList()
                        val rowCount = (yearsList.size + 3) / 4
                        for (r in 0 until rowCount) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (c in 0 until 4) {
                                    val index = r * 4 + c
                                    if (index < yearsList.size) {
                                        val y = yearsList[index]
                                        val isSelected = y == pickerYear
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else if (Glass.active) Glass.colors.fill2
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    pickerYear = y
                                                    isYearPickerOpen = false
                                                }
                                        ) {
                                            Text(
                                                text = PersianNumberFormatter.formatDigits(y),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val weekdayShort = listOf(
                        R.string.comp_weekday_sat,
                        R.string.comp_weekday_sun,
                        R.string.comp_weekday_mon,
                        R.string.comp_weekday_tue,
                        R.string.comp_weekday_wed,
                        R.string.comp_weekday_thu,
                        R.string.comp_weekday_fri
                    ).map { stringResource(it) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        weekdayShort.forEachIndexed { idx, dayName ->
                            val isFriday = idx == 6
                            Text(
                                text = dayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isFriday) Color(0xFFEF4444) else dodotaMutedTextColor(),
                                modifier = Modifier.width(38.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                    val totalCells = firstDayOffset + daysInMonth
                    val rowCount = (totalCells + 6) / 7

                    for (r in 0 until rowCount) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                if (cellIndex in firstDayOffset until (firstDayOffset + daysInMonth)) {
                                    val dayNum = cellIndex - firstDayOffset + 1
                                    val dayKey = formatDateKey(pickerYear, pickerMonth, dayNum)
                                    val isSelected = dayKey in tempSelectedKeys
                                    val isToday = dayNum == today.day && pickerMonth == today.month && pickerYear == today.year
                                    val isFriday = c == 6

                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isSelected && isFriday -> Color(0xFFEF4444)
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    isToday -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .then(
                                                if (isToday && !isSelected) {
                                                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                                } else Modifier
                                            )
                                            .clickable {
                                                tempSelectedKeys = if (isSelected) {
                                                    tempSelectedKeys - dayKey
                                                } else {
                                                    tempSelectedKeys + dayKey
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = PersianNumberFormatter.formatDigits(dayNum),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isSelected -> Color.White
                                                isFriday -> Color(0xFFEF4444)
                                                isToday -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.size(40.dp))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    Button(
                        enabled = tempSelectedKeys.isNotEmpty(),
                        onClick = { onConfirm(tempSelectedKeys) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (tempSelectedKeys.isNotEmpty()) {
                                stringResource(
                                    R.string.chandrooz_pick_days_apply,
                                    PersianNumberFormatter.formatDigits(tempSelectedKeys.size)
                                )
                            } else {
                                stringResource(R.string.common_confirm)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                }
            }
        }
        }
    }
}

private fun getPersianDayOfWeekIndex(year: Int, month: Int, day: Int): Int {
    val cal = Calendar.getInstance()
    cal.timeInMillis = PersianDateHelper.toMillis(year, month, day, 12, 0)
    return when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SATURDAY -> 0
        Calendar.SUNDAY -> 1
        Calendar.MONDAY -> 2
        Calendar.TUESDAY -> 3
        Calendar.WEDNESDAY -> 4
        Calendar.THURSDAY -> 5
        Calendar.FRIDAY -> 6
        else -> 0
    }
}
