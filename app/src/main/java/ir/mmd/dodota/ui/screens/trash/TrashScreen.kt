package ir.mmd.dodota.ui.screens.trash

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.mmd.dodota.R
import ir.mmd.dodota.data.model.CategoryEntity
import ir.mmd.dodota.data.model.TransactionEntity
import ir.mmd.dodota.data.preferences.UserPreferences
import ir.mmd.dodota.data.repository.DodotaRepository
import ir.mmd.dodota.ui.components.CategoryIconView
import ir.mmd.dodota.ui.components.DodotaAlertDialog
import ir.mmd.dodota.ui.components.DodotaTopBar
import ir.mmd.dodota.ui.components.DodotaTopBarActionButton
import ir.mmd.dodota.ui.components.EmptyStateCard
import ir.mmd.dodota.ui.components.GlassCard
import ir.mmd.dodota.ui.components.dodotaMutedTextColor
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import ir.mmd.dodota.util.PersianDateHelper
import ir.mmd.dodota.util.PersianNumberFormatter
import kotlinx.coroutines.launch

@Composable
fun TrashScreen(
    repository: DodotaRepository,
    userPreferences: UserPreferences,
    categories: List<CategoryEntity>,
    onBack: () -> Unit
) {
    val trashFlow = remember { repository.trashTransactions }
    val trashList by trashFlow.collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    var showEmptyTrashConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            DodotaTopBar(
                title = stringResource(R.string.settings_trash_title),
                onBackClick = onBack,
                actions = {
                    if (trashList.isNotEmpty()) {
                        DodotaTopBarActionButton(
                            icon = Icons.Default.DeleteForever,
                            contentDescription = stringResource(R.string.trash_empty_cd),
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { showEmptyTrashConfirm = true }
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(glassPageContainerColor())
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (trashList.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = stringResource(R.string.trash_empty_state_title),
                        description = stringResource(R.string.trash_banner_desc),
                        icon = Icons.Outlined.Delete
                    )
                }
            } else {
                items(trashList, key = { it.id }) { tx ->
                    val cat = tx.categoryId?.let { categoryMap[it] }
                    GlassCard(
                        shape = RoundedCornerShape(16.dp),
                        elevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIconView(
                                iconName = cat?.iconName ?: "category",
                                colorHex = cat?.colorHex ?: "#94A3B8",
                                size = 40.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.title.ifBlank { cat?.name ?: stringResource(R.string.tx_default_title) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${PersianNumberFormatter.formatCurrency(tx.amount, userPreferences.currency)} • ${PersianDateHelper.formatToPersianDate(tx.dateMillis, userPreferences.currency.isEnglishDigits)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = dodotaMutedTextColor()
                                )
                            }
                            IconButton(
                                onClick = {
                                    coroutineScope.launch {
                                        repository.restoreFromTrash(tx)
                                        Toast.makeText(context, context.getString(R.string.trash_restored_toast), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Default.Restore,
                                    contentDescription = stringResource(R.string.common_restore),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEmptyTrashConfirm) {
        DodotaAlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text(stringResource(R.string.trash_confirm_empty_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.trash_confirm_empty_desc,
                        PersianNumberFormatter.formatDigits(trashList.size, userPreferences.currency)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        coroutineScope.launch {
                            repository.emptyTrash()
                            Toast.makeText(context, context.getString(R.string.trash_empty_toast), Toast.LENGTH_SHORT).show()
                            showEmptyTrashConfirm = false
                        }
                    }
                ) {
                    Text(stringResource(R.string.trash_confirm_empty_btn), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}
