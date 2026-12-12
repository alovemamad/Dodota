package ir.mmd.dodota.ui.screens.assets

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.*
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import ir.mmd.dodota.ui.components.*
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.GlassChip
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.util.DodotaPrintBuilders
import ir.mmd.dodota.util.DodotaPrintHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.launch

@Composable
fun AssetsScreen(
    assets: List<AssetEntity>,
    netWorth: Long,
    userPreferences: UserPreferences,
    repository: DodotaRepository,
    onBack: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var assetToEdit by remember { mutableStateOf<AssetEntity?>(null) }
    var assetToDelete by remember { mutableStateOf<AssetEntity?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val totalAssetsValue = assets.sumOf { it.estimatedValue }

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.assets_title),
                onBackClick = onBack,
                actions = {
                    DodotaPrintIconButton(
                        onClick = { showPrintDialog = true },
                        testTag = "assets_print_button"
                    )
                }
            )
        },
        floatingActionButton = {
            DodotaFloatingAddButton(
                onClick = { showAddDialog = true },
                contentDescription = stringResource(R.string.assets_add_cd)
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Net Worth Hero Card
            item {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    elevation = 4.dp,
                    isHighlighted = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.assets_hero_networth_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = dodotaMutedTextColor()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = PersianNumberFormatter.formatCurrency(netWorth, userPreferences.currency),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(
                                R.string.assets_hero_noncash_sum,
                                PersianNumberFormatter.formatCurrency(totalAssetsValue, userPreferences.currency)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = dodotaMutedTextColor()
                        )
                    }
                }
            }

            if (assets.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.assets_empty_title),
                        description = stringResource(R.string.assets_empty_sub),
                        icon = Icons.Outlined.Savings
                    )
                }
            } else {
                items(assets, key = { it.id }) { asset ->
                    GlassCard(
                        shape = RoundedCornerShape(18.dp),
                        elevation = 3.dp,
                        onClick = { assetToEdit = asset },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${stringResource(asset.type.titleRes)}${if (asset.notes.isNotBlank()) " • " + asset.notes else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = dodotaMutedTextColor()
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = PersianNumberFormatter.formatCurrency(asset.estimatedValue, userPreferences.currency),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Spacer(modifier = Modifier.width(6.dp))

                                IconButton(
                                    onClick = { assetToEdit = asset },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = stringResource(R.string.assets_edit_cd),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { assetToDelete = asset },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(R.string.assets_delete_cd),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddAssetDialog(
            currency = userPreferences.currency,
            onDismiss = { showAddDialog = false },
            onSave = { name, type, value, notes ->
                coroutineScope.launch {
                    repository.insertAsset(
                        AssetEntity(
                            name = name,
                            type = type,
                            estimatedValue = value,
                            notes = notes
                        )
                    )
                    Toast.makeText(context, context.getString(R.string.assets_saved_toast), Toast.LENGTH_SHORT).show()
                    showAddDialog = false
                }
            }
        )
    }

    assetToEdit?.let { asset ->
        EditAssetDialog(
            asset = asset,
            currency = userPreferences.currency,
            onDismiss = { assetToEdit = null },
            onSave = { newName, newType, newValue, newNotes ->
                coroutineScope.launch {
                    repository.updateAsset(
                        asset.copy(
                            name = newName,
                            type = newType,
                            estimatedValue = newValue,
                            notes = newNotes
                        )
                    )
                    Toast.makeText(context, context.getString(R.string.assets_updated_toast), Toast.LENGTH_SHORT).show()
                    assetToEdit = null
                }
            }
        )
    }

    assetToDelete?.let { asset ->
        DodotaAlertDialog(
            onDismissRequest = { assetToDelete = null },
            title = { Text(stringResource(R.string.assets_delete_title)) },
            text = { Text(stringResource(R.string.assets_delete_confirm, asset.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            repository.deleteAsset(asset)
                            Toast.makeText(context, context.getString(R.string.assets_deleted_toast), Toast.LENGTH_SHORT).show()
                            assetToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { assetToDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showPrintDialog) {
        DodotaPrintDialog(
            sectionTitle = stringResource(R.string.assets_title),
            userPreferences = userPreferences,
            supportsDateRange = false,
            subSections = listOf(
                PrintableSubSection("net_worth_summary", stringResource(R.string.assets_print_summary)),
                PrintableSubSection("assets_list", stringResource(R.string.assets_print_list), stringResource(R.string.assets_print_list_sub))
            ),
            countProvider = { key, _, _ ->
                when (key) {
                    "assets_list" -> assets.size
                    else -> null
                }
            },
            onDismiss = { showPrintDialog = false },
            onConfirmPrint = { payload ->
                showPrintDialog = false
                val doc = DodotaPrintBuilders.buildAssetsDocument(
                    context = context,
                    payload = payload,
                    assets = assets,
                    netWorth = netWorth,
                    userPreferences = userPreferences
                )
                DodotaPrintHelper.printDocument(context, doc)
            }
        )
    }
}

@Composable
fun AddAssetDialog(
    currency: AppCurrency,
    onDismiss: () -> Unit,
    onSave: (name: String, type: AssetType, value: Long, notes: String) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(AssetType.GOLD) }
    var valueText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    DodotaAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.assets_dialog_add_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DodotaTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.assets_name_label, PersianNumberFormatter.formatDigits("206", currency)),
                    leadingIcon = Icons.Outlined.Savings,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(stringResource(R.string.assets_type_label), style = MaterialTheme.typography.labelMedium)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(AssetType.values()) { type ->
                        if (Glass.active) {
                            GlassChip(
                                label = stringResource(type.titleRes),
                                selected = selectedType == type,
                                onClick = { selectedType = type }
                            )
                        } else {
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = type },
                                label = { Text(stringResource(type.titleRes)) }
                            )
                        }
                    }
                }

                PersianAmountInput(
                    value = valueText,
                    onValueChange = { valueText = it },
                    currency = currency,
                    label = stringResource(R.string.assets_current_value_label)
                )
                DodotaTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = stringResource(R.string.assets_notes_label),
                    leadingIcon = Icons.Outlined.Edit,
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = PersianNumberFormatter.parseAmount(valueText)
                    when {
                        name.isBlank() -> Toast.makeText(context, context.getString(R.string.assets_err_empty_name), Toast.LENGTH_SHORT).show()
                        value <= 0L -> Toast.makeText(context, context.getString(R.string.debt_err_valid_amount), Toast.LENGTH_SHORT).show()
                        else -> onSave(name.trim(), selectedType, value, notes)
                    }
                }
            ) {
                Text(stringResource(R.string.assets_dialog_add_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

@Composable
fun EditAssetDialog(
    asset: AssetEntity,
    currency: AppCurrency,
    onDismiss: () -> Unit,
    onSave: (newName: String, newType: AssetType, newValue: Long, newNotes: String) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(asset.name) }
    var selectedType by remember { mutableStateOf(asset.type) }
    var valueText by remember { mutableStateOf(asset.estimatedValue.toString()) }
    var notes by remember { mutableStateOf(asset.notes) }

    DodotaAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.assets_dialog_edit_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DodotaTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.assets_name_simple_label),
                    leadingIcon = Icons.Outlined.Savings,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(stringResource(R.string.assets_type_label), style = MaterialTheme.typography.labelMedium)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(AssetType.values()) { type ->
                        if (Glass.active) {
                            GlassChip(
                                label = stringResource(type.titleRes),
                                selected = selectedType == type,
                                onClick = { selectedType = type }
                            )
                        } else {
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = type },
                                label = { Text(stringResource(type.titleRes)) }
                            )
                        }
                    }
                }

                PersianAmountInput(
                    value = valueText,
                    onValueChange = { valueText = it },
                    currency = currency,
                    label = stringResource(R.string.assets_current_value_label)
                )
                DodotaTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = stringResource(R.string.assets_notes_label),
                    leadingIcon = Icons.Outlined.Edit,
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = PersianNumberFormatter.parseAmount(valueText)
                    when {
                        name.isBlank() -> Toast.makeText(context, context.getString(R.string.assets_err_empty_name), Toast.LENGTH_SHORT).show()
                        value <= 0L -> Toast.makeText(context, context.getString(R.string.debt_err_valid_amount), Toast.LENGTH_SHORT).show()
                        else -> onSave(name.trim(), selectedType, value, notes)
                    }
                }
            ) {
                Text(stringResource(R.string.common_save_changes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
