package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.ai.ScannedReceiptIngredient
import com.example.data.remote.CloudFinancialEntry
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudStockMovement
import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import com.example.ui.components.CompactDropdownField
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MoneyText
import com.example.ui.components.VoiceCaptureButton
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.PrecificaViewModel
import com.example.viewmodel.ReceiptScanUiState
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private enum class FinanceViewMode { LIST, TABLE }
private enum class FinanceTypeFilter { ALL, INCOME, EXPENSE }
private enum class ExpenseCaptureMode(val label: String) {
    MANUAL("Manual"),
    PHOTO("Foto"),
    VOICE("Voz")
}

private data class GroupedScannedItem(
    val item: ScannedReceiptIngredient,
    val count: Int
)

private fun sanitizeScannedText(raw: String): String {
    val trimmed = raw.trim()
    return if (trimmed.equals("null", ignoreCase = true) || trimmed.equals("(null)", ignoreCase = true)) {
        ""
    } else {
        trimmed
    }
}

private fun groupScannedReceiptItems(items: List<ScannedReceiptIngredient>): List<GroupedScannedItem> {
    if (items.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, GroupedScannedItem>()
    items.forEach { raw ->
        val cleaned = raw.copy(
            name = raw.name.trim(),
            brand = sanitizeScannedText(raw.brand),
            purchaseLocation = sanitizeScannedText(raw.purchaseLocation)
        )
        val normName = cleaned.name.lowercase(Locale.getDefault())
        val normBrand = cleaned.brand.lowercase(Locale.getDefault())
        val normUnit = MeasurementUnit.fromSymbol(cleaned.packageUnit).symbol.lowercase(Locale.getDefault())
        val normQty = PricingCalculator.formatQuantity(cleaned.packageQuantity)
        val normPrice = String.format(Locale.US, "%.2f", cleaned.packagePrice.coerceAtLeast(0.0))
        val key = "$normName|$normBrand|$normQty|$normUnit|$normPrice"
        val existing = grouped[key]
        if (existing == null) {
            grouped[key] = GroupedScannedItem(item = cleaned, count = 1)
        } else {
            grouped[key] = existing.copy(
                item = existing.item.copy(
                    purchaseLocation = existing.item.purchaseLocation.ifBlank { cleaned.purchaseLocation },
                    category = existing.item.category.ifBlank { cleaned.category }
                ),
                count = existing.count + 1
            )
        }
    }
    return grouped.values.toList()
}

private data class ReceiptReviewItem(
    val id: String,
    val name: String,
    val count: Int,
    val packageQuantity: Double,
    val packageUnit: String,
    val unitPrice: Double,
    val brand: String,
    val purchaseLocation: String,
    val category: String,
    val include: Boolean = true,
    val needsManualPrice: Boolean = false
)

private fun mapAiCategoryToExpenseCategory(aiCategory: String): String {
    val norm = aiCategory.trim().lowercase(Locale.getDefault())
    return when {
        norm.contains("embal") -> "Embalagens"
        norm.contains("gás") || norm.contains("gas") || norm.contains("energ") -> "Gás / Energia"
        norm.contains("entreg") || norm.contains("frete") -> "Entregas / Frete"
        norm.contains("taxa") || norm.contains("anún") || norm.contains("anun") -> "Taxas / Anúncios"
        norm.contains("equip") -> "Equipamentos"
        norm.contains("outro") -> "Outros"
        else -> "Insumos"
    }
}

private data class CategoryAggregate(
    val category: String,
    val type: String,
    val count: Int,
    val total: Double
)

private data class PendingFinancialSave(
    val id: String,
    val type: String,
    val granularity: String,
    val monthKey: String,
    val entryDate: String,
    val title: String,
    val category: String,
    val amount: Double,
    val ingredientId: String?,
    val purchasedQuantity: Double?,
    val packageQuantity: Double?,
    val packageUnit: String?,
    val brand: String,
    val purchaseLocation: String,
    val notes: String,
    val addToStock: Boolean = false,
    val stockSource: String = CloudStockMovement.SOURCE_MANUAL
)

@Composable
fun FinanceScreen(
    entries: List<CloudFinancialEntry>,
    ingredients: List<CloudIngredient> = emptyList(),
    ingredientCategories: List<String> = emptyList(),
    receiptScanState: ReceiptScanUiState = ReceiptScanUiState.Idle,
    onScanReceipt: (Bitmap?, String) -> Unit = { _, _ -> },
    onResetReceiptScan: () -> Unit = {},
    openCreateTrigger: Int,
    onSaveIngredient: (
        name: String,
        category: String,
        brand: String,
        purchaseLocation: String,
        packageQuantity: Double,
        packageUnit: String,
        packagePrice: Double,
        onSaved: (CloudIngredient) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSaveEntry: (
        id: String,
        type: String,
        granularity: String,
        monthKey: String,
        entryDate: String,
        title: String,
        category: String,
        amount: Double,
        ingredientId: String?,
        purchasedQuantity: Double?,
        packageQuantity: Double?,
        packageUnit: String?,
        brand: String,
        purchaseLocation: String,
        notes: String,
        ingredientToUpdate: CloudIngredient?,
        addToStock: Boolean,
        stockSource: String,
        onSaved: () -> Unit
    ) -> Unit,
    onSaveEntriesBatch: (
        items: List<PrecificaViewModel.ReceiptBatchExpenseItem>,
        granularity: String,
        monthKey: String,
        entryDate: String,
        addToStock: Boolean,
        stockSource: String,
        onCompleted: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, onCompleted -> onCompleted() },
    onDeleteEntry: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentMonthKey = remember { currentMonthKeyNow() }
    var selectedMonthKey by remember { mutableStateOf(currentMonthKey) }
    var viewMode by remember { mutableStateOf(FinanceViewMode.LIST) }
    var typeFilter by remember { mutableStateOf(FinanceTypeFilter.ALL) }

    var showDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<CloudFinancialEntry?>(null) }
    var defaultDialogType by remember { mutableStateOf(CloudFinancialEntry.TYPE_EXPENSE) }
    var entryPendingDelete by remember { mutableStateOf<CloudFinancialEntry?>(null) }

    LaunchedEffect(openCreateTrigger) {
        if (openCreateTrigger > 0) {
            editingEntry = null
            defaultDialogType = CloudFinancialEntry.TYPE_EXPENSE
            showDialog = true
        }
    }

    val monthEntries = remember(entries, selectedMonthKey) {
        entries.filter { it.monthKey == selectedMonthKey }
    }
    val totalIncome = remember(monthEntries) {
        monthEntries.filter { it.type == CloudFinancialEntry.TYPE_INCOME }.sumOf { it.amount }
    }
    val totalExpense = remember(monthEntries) {
        monthEntries.filter { it.type == CloudFinancialEntry.TYPE_EXPENSE }.sumOf { it.amount }
    }
    val balance = totalIncome - totalExpense
    val incomeCount = remember(monthEntries) {
        monthEntries.count { it.type == CloudFinancialEntry.TYPE_INCOME }
    }
    val expenseCount = remember(monthEntries) {
        monthEntries.count { it.type == CloudFinancialEntry.TYPE_EXPENSE }
    }

    val filteredEntries = remember(monthEntries, typeFilter) {
        when (typeFilter) {
            FinanceTypeFilter.ALL -> monthEntries
            FinanceTypeFilter.INCOME -> monthEntries.filter { it.type == CloudFinancialEntry.TYPE_INCOME }
            FinanceTypeFilter.EXPENSE -> monthEntries.filter { it.type == CloudFinancialEntry.TYPE_EXPENSE }
        }
    }

    val categoryBreakdown = remember(filteredEntries) {
        filteredEntries
            .groupBy { it.type to it.category }
            .map { (key, list) ->
                CategoryAggregate(
                    category = key.second,
                    type = key.first,
                    count = list.size,
                    total = list.sumOf { it.amount }
                )
            }
            .sortedWith(compareBy<CategoryAggregate> { it.type }.thenByDescending { it.total })
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("finance_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            MonthSelectorCard(
                monthKey = selectedMonthKey,
                isCurrentMonth = selectedMonthKey == currentMonthKey,
                onPreviousMonth = { selectedMonthKey = shiftMonthKey(selectedMonthKey, -1) },
                onNextMonth = { selectedMonthKey = shiftMonthKey(selectedMonthKey, 1) },
                onResetToCurrent = { selectedMonthKey = currentMonthKey }
            )
        }

        item {
            MonthlyBalanceHeroCard(
                monthLabel = formatMonthLabel(selectedMonthKey),
                totalIncome = totalIncome,
                totalExpense = totalExpense,
                balance = balance,
                incomeCount = incomeCount,
                expenseCount = expenseCount,
                onAddIncome = {
                    editingEntry = null
                    defaultDialogType = CloudFinancialEntry.TYPE_INCOME
                    showDialog = true
                },
                onAddExpense = {
                    editingEntry = null
                    defaultDialogType = CloudFinancialEntry.TYPE_EXPENSE
                    showDialog = true
                }
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SegmentedButton(
                        selected = viewMode == FinanceViewMode.LIST,
                        onClick = { viewMode = FinanceViewMode.LIST },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Default.ViewList, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("finance_mode_list")
                    ) {
                        Text("Lançamentos")
                    }
                    SegmentedButton(
                        selected = viewMode == FinanceViewMode.TABLE,
                        onClick = { viewMode = FinanceViewMode.TABLE },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("finance_mode_table")
                    ) {
                        Text("Tabela do Mês")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = typeFilter == FinanceTypeFilter.ALL,
                        onClick = { typeFilter = FinanceTypeFilter.ALL },
                        label = { Text("Todos (${monthEntries.size})") },
                        modifier = Modifier.testTag("finance_filter_all")
                    )
                    FilterChip(
                        selected = typeFilter == FinanceTypeFilter.INCOME,
                        onClick = { typeFilter = FinanceTypeFilter.INCOME },
                        label = { Text("Receitas ($incomeCount)") },
                        modifier = Modifier.testTag("finance_filter_income")
                    )
                    FilterChip(
                        selected = typeFilter == FinanceTypeFilter.EXPENSE,
                        onClick = { typeFilter = FinanceTypeFilter.EXPENSE },
                        label = { Text("Despesas ($expenseCount)") },
                        modifier = Modifier.testTag("finance_filter_expense")
                    )
                }
            }
        }

        if (filteredEntries.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "Nenhum lançamento em ${formatMonthLabel(selectedMonthKey)}",
                    subtitle = "Registre suas receitas do mês e suas despesas do dia a dia ou mensais para acompanhar o lucro real da confeitaria.",
                    primaryButtonLabel = "Registrar Despesa",
                    onPrimaryClick = {
                        editingEntry = null
                        defaultDialogType = CloudFinancialEntry.TYPE_EXPENSE
                        showDialog = true
                    },
                    primaryTestTag = "finance_empty_add_expense_btn",
                    secondaryButtonLabel = "Registrar Receita do Mês",
                    onSecondaryClick = {
                        editingEntry = null
                        defaultDialogType = CloudFinancialEntry.TYPE_INCOME
                        showDialog = true
                    },
                    secondaryTestTag = "finance_empty_add_income_btn"
                )
            }
        } else if (viewMode == FinanceViewMode.LIST) {
            items(filteredEntries, key = { it.id }) { entry ->
                FinancialEntryCard(
                    entry = entry,
                    onEdit = {
                        editingEntry = entry
                        showDialog = true
                    },
                    onDelete = { entryPendingDelete = entry }
                )
            }
        } else {
            item {
                CategorySummaryTableCard(
                    aggregates = categoryBreakdown,
                    totalIncome = totalIncome,
                    totalExpense = totalExpense,
                    balance = balance
                )
            }
            item {
                MonthlyLedgerTableCard(
                    entries = filteredEntries,
                    onEdit = { entry ->
                        editingEntry = entry
                        showDialog = true
                    }
                )
            }
        }
    }

    if (showDialog) {
        FinancialEntryDialog(
            existing = editingEntry,
            ingredients = ingredients,
            ingredientCategories = ingredientCategories,
            initialType = editingEntry?.type ?: defaultDialogType,
            initialMonthKey = editingEntry?.monthKey?.takeIf { it.isNotBlank() } ?: selectedMonthKey,
            receiptScanState = receiptScanState,
            onScanReceipt = onScanReceipt,
            onResetReceiptScan = onResetReceiptScan,
            onSaveIngredient = onSaveIngredient,
            onDismiss = {
                onResetReceiptScan()
                showDialog = false
            },
            onSave = { pendingSave, ingredientToUpdate ->
                onSaveEntry(
                    pendingSave.id,
                    pendingSave.type,
                    pendingSave.granularity,
                    pendingSave.monthKey,
                    pendingSave.entryDate,
                    pendingSave.title,
                    pendingSave.category,
                    pendingSave.amount,
                    pendingSave.ingredientId,
                    pendingSave.purchasedQuantity,
                    pendingSave.packageQuantity,
                    pendingSave.packageUnit,
                    pendingSave.brand,
                    pendingSave.purchaseLocation,
                    pendingSave.notes,
                    ingredientToUpdate,
                    pendingSave.addToStock,
                    pendingSave.stockSource
                ) {
                    onResetReceiptScan()
                    selectedMonthKey = pendingSave.monthKey
                    showDialog = false
                }
            },
            onSaveBatch = { items, gran, mKey, eDate, syncStock, src, onDone ->
                onSaveEntriesBatch(items, gran, mKey, eDate, syncStock, src) {
                    onResetReceiptScan()
                    selectedMonthKey = mKey
                    onDone()
                    showDialog = false
                }
            }
        )
    }

    entryPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { entryPendingDelete = null },
            title = { Text("Remover lançamento?") },
            text = {
                Text(
                    "Deseja excluir \"${target.title}\" (${PricingCalculator.formatBrl(target.amount)})?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEntry(target.id)
                        entryPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { entryPendingDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun MonthSelectorCard(
    monthKey: String,
    isCurrentMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetToCurrent: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onPreviousMonth,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("finance_month_prev")
            ) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Mês anterior")
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = !isCurrentMonth) { onResetToCurrent() }
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = formatMonthLabel(monthKey),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (!isCurrentMonth) {
                    Text(
                        text = "Toque para voltar ao mês atual",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(
                onClick = onNextMonth,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("finance_month_next")
            ) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Próximo mês")
            }
        }
    }
}

@Composable
private fun MonthlyBalanceHeroCard(
    monthLabel: String,
    totalIncome: Double,
    totalExpense: Double,
    balance: Double,
    incomeCount: Int,
    expenseCount: Int,
    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit
) {
    val isPositive = balance >= 0.0
    val balanceColor = if (isPositive) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.error
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Saldo de $monthLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MoneyText(
                        amount = balance,
                        fontSize = 28.sp,
                        color = balanceColor
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (isPositive) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                ) {
                    Text(
                        text = if (isPositive) "No azul" else "No vermelho",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isPositive) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            val totalVolume = (totalIncome + totalExpense).coerceAtLeast(0.0)
            if (totalVolume > 0.0) {
                val incomeRatio = (totalIncome / totalVolume).toFloat().coerceIn(0.05f, 0.95f)
                val expenseRatio = (1f - incomeRatio).coerceIn(0.05f, 0.95f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                ) {
                    if (totalIncome > 0.0) {
                        Box(
                            modifier = Modifier
                                .weight(incomeRatio)
                                .height(10.dp)
                                .background(MaterialTheme.colorScheme.tertiary)
                        )
                    }
                    if (totalExpense > 0.0) {
                        Box(
                            modifier = Modifier
                                .weight(expenseRatio)
                                .height(10.dp)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Receitas ($incomeCount)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        MoneyText(
                            amount = totalIncome,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowDownward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Despesas ($expenseCount)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        MoneyText(
                            amount = totalExpense,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAddIncome,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("finance_add_income_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Receita", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onAddExpense,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("finance_add_expense_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Despesa", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun FinancialEntryCard(
    entry: CloudFinancialEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isIncome = entry.type == CloudFinancialEntry.TYPE_INCOME
    val accentColor = if (isIncome) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val badgeBg = if (isIncome) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val badgeFg = if (isIncome) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val dateBadge = if (entry.granularity == CloudFinancialEntry.GRANULARITY_MONTHLY) {
        "No mês"
    } else {
        formatDailyDateBr(entry.entryDate)
    }

    val metaLine = remember(entry) {
        buildList {
            val bought = entry.purchasedQuantity
            val qty = entry.packageQuantity
            val unit = entry.packageUnit
            when {
                bought != null && bought > 0.0 && qty != null && qty > 0.0 && !unit.isNullOrBlank() -> {
                    val unitCostLabel = if (bought > 1.0) {
                        " (${PricingCalculator.formatBrl(entry.amount / bought)}/un)"
                    } else {
                        ""
                    }
                    add("${PricingCalculator.formatQuantity(bought)}x de ${PricingCalculator.formatQuantity(qty)} $unit$unitCostLabel")
                }
                bought != null && bought > 0.0 -> {
                    if (bought > 1.0) {
                        add("${PricingCalculator.formatQuantity(bought)} un (${PricingCalculator.formatBrl(entry.amount / bought)}/un)")
                    } else {
                        add("1 un")
                    }
                }
                qty != null && qty > 0.0 && !unit.isNullOrBlank() -> {
                    add("${PricingCalculator.formatQuantity(qty)} $unit")
                }
            }
            if (entry.brand.isNotBlank()) add("Marca: ${entry.brand}")
            if (entry.purchaseLocation.isNotBlank()) add("Local: ${entry.purchaseLocation}")
        }.joinToString("  •  ")
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onEdit)
            .testTag("finance_entry_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIncome) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                    contentDescription = if (isIncome) "Receita" else "Despesa",
                    tint = badgeFg,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = entry.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = dateBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (entry.notes.isNotBlank()) {
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (isIncome) "+ " else "- ") + PricingCalculator.formatBrl(entry.amount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("finance_edit_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Editar lançamento",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("finance_delete_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Excluir lançamento",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySummaryTableCard(
    aggregates: List<CategoryAggregate>,
    totalIncome: Double,
    totalExpense: Double,
    balance: Double
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("finance_category_table")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Resumo por Categoria",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Categoria",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1.4f)
                )
                Text(
                    text = "Tipo",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(0.7f)
                )
                Text(
                    text = "Qtd",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(0.45f)
                )
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }

            aggregates.forEach { row ->
                val isIncome = row.type == CloudFinancialEntry.TYPE_INCOME
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.category,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1.4f)
                    )
                    Text(
                        text = if (isIncome) "Receita" else "Despesa",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isIncome) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.weight(0.7f)
                    )
                    Text(
                        text = row.count.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.45f)
                    )
                    Text(
                        text = PricingCalculator.formatBrl(row.total),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        color = if (isIncome) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Receitas: ${PricingCalculator.formatBrl(totalIncome)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = "Despesas: ${PricingCalculator.formatBrl(totalExpense)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Saldo Líquido do Mês",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = PricingCalculator.formatBrl(balance),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (balance >= 0.0) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }
    }
}

@Composable
private fun MonthlyLedgerTableCard(
    entries: List<CloudFinancialEntry>,
    onEdit: (CloudFinancialEntry) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("finance_ledger_table")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Tabela Detalhada",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Data",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(0.75f)
                )
                Text(
                    text = "Descrição",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1.45f)
                )
                Text(
                    text = "Valor",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f)
                )
            }

            entries.forEach { entry ->
                val isIncome = entry.type == CloudFinancialEntry.TYPE_INCOME
                val dateCol = if (entry.granularity == CloudFinancialEntry.GRANULARITY_MONTHLY) {
                    "Mensal"
                } else {
                    formatShortDayMonth(entry.entryDate)
                }
                val subDetails = buildList {
                    add(entry.category)
                    val bought = entry.purchasedQuantity
                    val qty = entry.packageQuantity
                    val unit = entry.packageUnit
                    when {
                        bought != null && bought > 0.0 && qty != null && qty > 0.0 && !unit.isNullOrBlank() -> {
                            add("${PricingCalculator.formatQuantity(bought)}x ${PricingCalculator.formatQuantity(qty)}$unit")
                        }
                        bought != null && bought > 0.0 -> {
                            add("${PricingCalculator.formatQuantity(bought)}x")
                        }
                        qty != null && qty > 0.0 && !unit.isNullOrBlank() -> {
                            add("${PricingCalculator.formatQuantity(qty)}$unit")
                        }
                    }
                    if (entry.purchaseLocation.isNotBlank()) add(entry.purchaseLocation)
                }.joinToString(" • ")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEdit(entry) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dateCol,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.75f)
                    )
                    Column(modifier = Modifier.weight(1.45f)) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subDetails,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = (if (isIncome) "+" else "-") + PricingCalculator.formatBrl(entry.amount),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        color = if (isIncome) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.weight(0.9f)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FinancialEntryDialog(
    existing: CloudFinancialEntry?,
    ingredients: List<CloudIngredient>,
    ingredientCategories: List<String>,
    initialType: String,
    initialMonthKey: String,
    receiptScanState: ReceiptScanUiState,
    onScanReceipt: (Bitmap?, String) -> Unit,
    onResetReceiptScan: () -> Unit,
    onSaveIngredient: (
        name: String,
        category: String,
        brand: String,
        purchaseLocation: String,
        packageQuantity: Double,
        packageUnit: String,
        packagePrice: Double,
        onSaved: (CloudIngredient) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit,
    onSave: (PendingFinancialSave, CloudIngredient?) -> Unit,
    onSaveBatch: (
        items: List<PrecificaViewModel.ReceiptBatchExpenseItem>,
        granularity: String,
        monthKey: String,
        entryDate: String,
        addToStock: Boolean,
        stockSource: String,
        onDone: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val isEditing = existing != null
    var entryType by remember { mutableStateOf(existing?.type ?: initialType) }
    var granularity by remember {
        mutableStateOf(
            existing?.granularity ?: if (initialType == CloudFinancialEntry.TYPE_INCOME) {
                CloudFinancialEntry.GRANULARITY_MONTHLY
            } else {
                CloudFinancialEntry.GRANULARITY_DAILY
            }
        )
    }
    var selectedDate by remember {
        mutableStateOf(
            existing?.entryDate?.takeIf { it.length == 10 } ?: defaultDailyDateForMonth(initialMonthKey)
        )
    }
    var selectedMonthKey by remember {
        mutableStateOf(existing?.monthKey?.takeIf { it.length == 7 } ?: initialMonthKey)
    }

    val initialMatchedIngredient = remember(existing, ingredients) {
        when {
            existing == null -> null
            !existing.ingredientId.isNullOrBlank() -> ingredients.firstOrNull { it.id == existing.ingredientId }
            else -> ingredients.firstOrNull { it.name.trim().equals(existing.title.trim(), ignoreCase = true) }
        }
    }

    var linkedIngredientId by remember {
        mutableStateOf(existing?.ingredientId?.takeIf { it.isNotBlank() } ?: initialMatchedIngredient?.id)
    }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var category by remember {
        mutableStateOf(
            existing?.category ?: if (initialType == CloudFinancialEntry.TYPE_INCOME) {
                CloudFinancialEntry.INCOME_CATEGORIES.first()
            } else {
                CloudFinancialEntry.EXPENSE_CATEGORIES.first()
            }
        )
    }
    var purchasedQtyText by remember {
        mutableStateOf(
            existing?.purchasedQuantity?.let { PricingCalculator.formatQuantity(it) } ?: "1"
        )
    }
    var qtyText by remember {
        mutableStateOf(
            existing?.packageQuantity?.let { PricingCalculator.formatQuantity(it) }
                ?: initialMatchedIngredient?.packageQuantity?.let { PricingCalculator.formatQuantity(it) }
                ?: ""
        )
    }
    var selectedUnit by remember {
        mutableStateOf(
            MeasurementUnit.fromSymbol(
                existing?.packageUnit
                    ?: initialMatchedIngredient?.packageUnit
                    ?: "g"
            )
        )
    }
    var brand by remember {
        mutableStateOf(
            existing?.brand?.takeIf { it.isNotBlank() }
                ?: initialMatchedIngredient?.brand
                ?: ""
        )
    }
    var purchaseLocation by remember {
        mutableStateOf(
            existing?.purchaseLocation?.takeIf { it.isNotBlank() }
                ?: initialMatchedIngredient?.purchaseLocation
                ?: ""
        )
    }
    var unitPriceText by remember {
        mutableStateOf(
            existing?.let {
                val q = it.purchasedQuantity?.takeIf { pq -> pq > 0.0 } ?: 1.0
                formatEditableAmount(it.amount / q)
            }.orEmpty()
        )
    }
    var amountText by remember {
        mutableStateOf(existing?.amount?.let { formatEditableAmount(it) }.orEmpty())
    }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var captureMode by remember { mutableStateOf(ExpenseCaptureMode.MANUAL) }
    var addToStock by remember {
        mutableStateOf(
            !isEditing &&
                (existing?.type ?: initialType) == CloudFinancialEntry.TYPE_EXPENSE &&
                ((existing?.category ?: CloudFinancialEntry.EXPENSE_CATEGORIES.first()) in listOf("Insumos", "Embalagens"))
        )
    }
    var stockSource by remember { mutableStateOf(CloudStockMovement.SOURCE_MANUAL) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var aiNoteText by remember { mutableStateOf("") }
    var capturePermissionMsg by remember { mutableStateOf<String?>(null) }
    var aiScannedChoices by remember { mutableStateOf<List<GroupedScannedItem>>(emptyList()) }
    var receiptReviewItems by remember { mutableStateOf<List<ReceiptReviewItem>>(emptyList()) }
    var receiptSyncStock by remember { mutableStateOf(true) }
    var receiptSource by remember { mutableStateOf(CloudStockMovement.SOURCE_AI_PHOTO) }
    var isSavingReceiptBatch by remember { mutableStateOf(false) }
    var prefilledNeedsPrice by remember { mutableStateOf(false) }
    val isReceiptReviewMode = entryType == CloudFinancialEntry.TYPE_EXPENSE && !isEditing && receiptReviewItems.isNotEmpty()
    val selectedReceiptItems = remember(receiptReviewItems) {
        receiptReviewItems.filter { it.include && it.unitPrice > 0.0 }
    }
    val selectedReceiptTotal = remember(selectedReceiptItems) {
        selectedReceiptItems.sumOf { it.unitPrice * it.count }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showIngredientPicker by remember { mutableStateOf(false) }
    var showCreateIngredientDialog by remember { mutableStateOf(false) }
    var priceChangePrompt by remember { mutableStateOf<Pair<PendingFinancialSave, CloudIngredient>?>(null) }

    val availableCategories = if (entryType == CloudFinancialEntry.TYPE_INCOME) {
        CloudFinancialEntry.INCOME_CATEGORIES
    } else {
        CloudFinancialEntry.EXPENSE_CATEGORIES
    }
    val isStockCategory = category == "Insumos" || category == "Embalagens"
    val isAiLoading = receiptScanState is ReceiptScanUiState.Loading

    val parsedAmount = amountText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val parsedQty = qtyText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
    val parsedPurchasedQty = purchasedQtyText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
    val parsedUnitPrice = unitPriceText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
    val effectiveUnitPrice = parsedUnitPrice ?: if (parsedAmount > 0.0) {
        parsedAmount / (parsedPurchasedQty ?: 1.0)
    } else {
        0.0
    }

    val linkedIngredient = remember(linkedIngredientId, title, ingredients, entryType) {
        if (entryType != CloudFinancialEntry.TYPE_EXPENSE) null
        else {
            linkedIngredientId?.let { id -> ingredients.firstOrNull { it.id == id } }
                ?: ingredients.firstOrNull { it.name.trim().equals(title.trim(), ignoreCase = true) }
        }
    }

    val matchingSuggestions = remember(title, ingredients, linkedIngredient, entryType) {
        if (entryType != CloudFinancialEntry.TYPE_EXPENSE || title.trim().length < 2) {
            emptyList()
        } else {
            ingredients.filter {
                it.id != linkedIngredient?.id &&
                    (it.name.contains(title.trim(), ignoreCase = true) ||
                        it.brand.contains(title.trim(), ignoreCase = true))
            }.take(4)
        }
    }

    fun applyIngredientToForm(ing: CloudIngredient, overwriteAmount: Boolean) {
        linkedIngredientId = ing.id
        title = ing.name
        qtyText = PricingCalculator.formatQuantity(ing.packageQuantity)
        selectedUnit = MeasurementUnit.fromSymbol(ing.packageUnit)
        brand = ing.brand
        purchaseLocation = ing.purchaseLocation
        val currentBoughtQty = purchasedQtyText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
        if (overwriteAmount || unitPriceText.isBlank()) {
            unitPriceText = formatEditableAmount(ing.packagePrice)
        }
        val activeUnitPrice = unitPriceText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: ing.packagePrice
        if (overwriteAmount || amountText.isBlank()) {
            amountText = formatEditableAmount(activeUnitPrice * currentBoughtQty)
        }
        if (category !in CloudFinancialEntry.EXPENSE_CATEGORIES) {
            category = "Insumos"
        }
    }

    fun applyScannedItemToForm(item: ScannedReceiptIngredient, quantityCount: Int = 1) {
        val safeCount = quantityCount.coerceAtLeast(1)
        title = item.name.trim()
        qtyText = PricingCalculator.formatQuantity(item.packageQuantity)
        selectedUnit = MeasurementUnit.fromSymbol(item.packageUnit)
        brand = sanitizeScannedText(item.brand)
        purchaseLocation = sanitizeScannedText(item.purchaseLocation)
        purchasedQtyText = safeCount.toString()
        if (item.packagePrice > 0.0) {
            unitPriceText = formatEditableAmount(item.packagePrice)
            amountText = formatEditableAmount(item.packagePrice * safeCount)
            prefilledNeedsPrice = false
        } else {
            unitPriceText = ""
            amountText = ""
            prefilledNeedsPrice = true
        }
        val matched = ingredients.firstOrNull {
            it.name.trim().equals(item.name.trim(), ignoreCase = true)
        }
        linkedIngredientId = matched?.id
        category = if (item.category.contains("embal", ignoreCase = true)) "Embalagens" else "Insumos"
        stockSource = if (captureMode == ExpenseCaptureMode.PHOTO) {
            CloudStockMovement.SOURCE_AI_PHOTO
        } else {
            CloudStockMovement.SOURCE_MANUAL
        }
        if (!isEditing) addToStock = true
        captureMode = ExpenseCaptureMode.MANUAL
    }

    LaunchedEffect(receiptScanState) {
        if (receiptScanState is ReceiptScanUiState.Ready) {
            val grouped = groupScannedReceiptItems(receiptScanState.items)
            val hasPrices = grouped.any { it.item.packagePrice > 0.0 }
            if (grouped.isNotEmpty() && hasPrices) {
                receiptSource = if (captureMode == ExpenseCaptureMode.PHOTO) {
                    CloudStockMovement.SOURCE_AI_PHOTO
                } else {
                    CloudStockMovement.SOURCE_MANUAL
                }
                receiptReviewItems = grouped.mapIndexed { idx, g ->
                    ReceiptReviewItem(
                        id = "${idx}_${g.item.name.hashCode()}",
                        name = g.item.name,
                        count = g.count,
                        packageQuantity = g.item.packageQuantity,
                        packageUnit = g.item.packageUnit,
                        unitPrice = g.item.packagePrice.coerceAtLeast(0.0),
                        brand = sanitizeScannedText(g.item.brand),
                        purchaseLocation = sanitizeScannedText(g.item.purchaseLocation),
                        category = mapAiCategoryToExpenseCategory(g.item.category),
                        include = true,
                        needsManualPrice = g.item.packagePrice <= 0.0
                    )
                }
                aiScannedChoices = emptyList()
                onResetReceiptScan()
            } else if (grouped.size == 1) {
                val single = grouped.first()
                applyScannedItemToForm(single.item, quantityCount = single.count)
                aiScannedChoices = emptyList()
                onResetReceiptScan()
            } else if (grouped.size > 1) {
                aiScannedChoices = grouped
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            capturedBitmap = MediaAndPrintHelper.decodeBitmapFromUriForAi(context, uri)
            capturePermissionMsg = null
            aiScannedChoices = emptyList()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null) {
            capturedBitmap = MediaAndPrintHelper.decodeBitmapFromFileForAi(file)
            capturePermissionMsg = null
            aiScannedChoices = emptyList()
        } else {
            file?.delete()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, file) = MediaAndPrintHelper.createTempCameraUri(context)
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            capturePermissionMsg = "Permissão de câmera negada. Use a galeria."
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (uri, file) = MediaAndPrintHelper.createTempCameraUri(context)
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isReceiptReviewMode) "Conferir Nota Fiscal"
                    else if (isEditing) "Editar Lançamento"
                    else if (entryType == CloudFinancialEntry.TYPE_INCOME) "Nova Receita"
                    else "Nova Despesa",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isReceiptReviewMode) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${selectedReceiptItems.size} de ${receiptReviewItems.size} produto(s)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = PricingCalculator.formatBrl(selectedReceiptTotal),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Text(
                                text = "Preços lidos da nota. Ajuste apenas a categoria (ou desmarque algum item) e confirme.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        receiptReviewItems = emptyList()
                                        captureMode = ExpenseCaptureMode.PHOTO
                                    }
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nova foto", maxLines = 1)
                                }
                                TextButton(
                                    onClick = {
                                        val first = receiptReviewItems.firstOrNull()
                                        receiptReviewItems = emptyList()
                                        if (first != null) {
                                            applyScannedItemToForm(
                                                ScannedReceiptIngredient(
                                                    id = first.id,
                                                    name = first.name,
                                                    category = first.category,
                                                    brand = first.brand,
                                                    purchaseLocation = first.purchaseLocation,
                                                    packageQuantity = first.packageQuantity,
                                                    packageUnit = first.packageUnit,
                                                    packagePrice = first.unitPrice
                                                ),
                                                quantityCount = first.count
                                            )
                                        }
                                        captureMode = ExpenseCaptureMode.MANUAL
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Manual", maxLines = 1)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("finance_receipt_date_btn")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Data: ${formatDailyDateBr(selectedDate)}")
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (receiptSyncStock) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { receiptSyncStock = !receiptSyncStock }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = receiptSyncStock,
                                onCheckedChange = { receiptSyncStock = it },
                                modifier = Modifier.testTag("finance_receipt_stock_checkbox")
                            )
                            Text(
                                text = "Somar Insumos e Embalagens no Estoque",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }

                    receiptReviewItems.forEachIndexed { index, rItem ->
                        key(rItem.id) {
                        val rowTotal = rItem.unitPrice * rItem.count
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            tonalElevation = if (rItem.include) 2.dp else 0.dp,
                            color = if (rItem.include) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = rItem.include,
                                        onCheckedChange = { checked ->
                                            receiptReviewItems = receiptReviewItems.toMutableList().apply {
                                                this[index] = rItem.copy(include = checked)
                                            }
                                        },
                                        modifier = Modifier.testTag("receipt_review_check_$index")
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        val countPrefix = if (rItem.count > 1) "${rItem.count}× " else ""
                                        Text(
                                            text = "$countPrefix${rItem.name}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = buildList {
                                            add("${PricingCalculator.formatQuantity(rItem.packageQuantity)} ${rItem.packageUnit}")
                                            if (rItem.brand.isNotBlank()) add(rItem.brand)
                                            if (rItem.count > 1 && rItem.unitPrice > 0.0) {
                                                add("${PricingCalculator.formatBrl(rItem.unitPrice)}/un")
                                            }
                                        }.joinToString(" • ")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (rItem.unitPrice > 0.0) PricingCalculator.formatBrl(rowTotal) else "Sem R$",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (rItem.unitPrice > 0.0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, end = 6.dp, bottom = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompactDropdownField(
                                        label = "Categoria",
                                        selectedValue = rItem.category,
                                        options = CloudFinancialEntry.EXPENSE_CATEGORIES,
                                        onOptionSelected = { newCat ->
                                            receiptReviewItems = receiptReviewItems.toMutableList().apply {
                                                this[index] = rItem.copy(category = newCat)
                                            }
                                        },
                                        testTag = "receipt_review_cat_$index",
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (rItem.needsManualPrice) {
                                        var priceDraft by remember(rItem.id) { mutableStateOf("") }
                                        OutlinedTextField(
                                            value = priceDraft,
                                            onValueChange = { raw ->
                                                priceDraft = raw
                                                val parsed = raw.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                                receiptReviewItems = receiptReviewItems.toMutableList().apply {
                                                    this[index] = rItem.copy(unitPrice = parsed)
                                                }
                                            },
                                            label = { Text("R$ un.", maxLines = 1) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(0.7f)
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                } else {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = entryType == CloudFinancialEntry.TYPE_EXPENSE,
                        onClick = {
                            entryType = CloudFinancialEntry.TYPE_EXPENSE
                            if (!isEditing) {
                                granularity = CloudFinancialEntry.GRANULARITY_DAILY
                                if (category !in CloudFinancialEntry.EXPENSE_CATEGORIES) {
                                    category = CloudFinancialEntry.EXPENSE_CATEGORIES.first()
                                }
                                addToStock = category == "Insumos" || category == "Embalagens"
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("finance_type_expense")
                    ) {
                        Text("Despesa", maxLines = 1)
                    }
                    SegmentedButton(
                        selected = entryType == CloudFinancialEntry.TYPE_INCOME,
                        onClick = {
                            entryType = CloudFinancialEntry.TYPE_INCOME
                            captureMode = ExpenseCaptureMode.MANUAL
                            if (!isEditing) {
                                granularity = CloudFinancialEntry.GRANULARITY_MONTHLY
                                if (category !in CloudFinancialEntry.INCOME_CATEGORIES) {
                                    category = CloudFinancialEntry.INCOME_CATEGORIES.first()
                                }
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("finance_type_income")
                    ) {
                        Text("Receita", maxLines = 1)
                    }
                }

                // Unified compact capture bar for Expenses (Manual | Foto | Voz)
                if (entryType == CloudFinancialEntry.TYPE_EXPENSE) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ExpenseCaptureMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = captureMode == mode,
                                onClick = {
                                    captureMode = mode
                                    capturePermissionMsg = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = ExpenseCaptureMode.entries.size),
                                icon = {
                                    val icon = when (mode) {
                                        ExpenseCaptureMode.MANUAL -> Icons.Default.Edit
                                        ExpenseCaptureMode.PHOTO -> Icons.Default.CameraAlt
                                        ExpenseCaptureMode.VOICE -> Icons.Default.Mic
                                    }
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("finance_capture_${mode.name.lowercase()}")
                            ) {
                                Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (captureMode != ExpenseCaptureMode.MANUAL) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (captureMode == ExpenseCaptureMode.PHOTO) {
                                    val bmp = capturedBitmap
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Foto da nota ou produto",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(130.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { launchCamera() },
                                            enabled = !isAiLoading,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("finance_camera_btn")
                                        ) {
                                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Câmera", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                galleryLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            enabled = !isAiLoading,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("finance_gallery_btn")
                                        ) {
                                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Galeria", maxLines = 1)
                                        }
                                    }
                                } else {
                                    VoiceCaptureButton(
                                        idleLabel = "Falar a compra (ex: 3 leites condensados R$ 18)",
                                        enabled = !isAiLoading,
                                        testTag = "finance_voice_btn",
                                        onResultText = { spoken ->
                                            aiNoteText = if (aiNoteText.isBlank()) spoken else "${aiNoteText.trim()}. $spoken"
                                        },
                                        onError = { capturePermissionMsg = it }
                                    )
                                }

                                OutlinedTextField(
                                    value = aiNoteText,
                                    onValueChange = { aiNoteText = it },
                                    label = {
                                        Text(
                                            if (captureMode == ExpenseCaptureMode.PHOTO) "Observação ou loja (opcional)"
                                            else "Texto falado / digitado"
                                        )
                                    },
                                    maxLines = 2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("finance_ai_note_input")
                                )

                                if (capturePermissionMsg != null) {
                                    Text(
                                        text = capturePermissionMsg!!,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (receiptScanState is ReceiptScanUiState.Error) {
                                    Text(
                                        text = receiptScanState.message,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                val canAnalyze = (captureMode == ExpenseCaptureMode.PHOTO && capturedBitmap != null) || aiNoteText.isNotBlank()
                                if (canAnalyze) {
                                    Button(
                                        onClick = {
                                            aiScannedChoices = emptyList()
                                            onScanReceipt(
                                                if (captureMode == ExpenseCaptureMode.PHOTO) capturedBitmap else null,
                                                aiNoteText
                                            )
                                        },
                                        enabled = !isAiLoading,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("finance_ai_analyze_btn")
                                    ) {
                                        if (isAiLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("Lendo com IA...")
                                        } else {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Preencher com IA")
                                        }
                                    }
                                }

                                if (aiScannedChoices.size > 1) {
                                    HorizontalDivider()
                                    Text(
                                        text = "Toque em um produto para preencher o lançamento:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        aiScannedChoices.forEach { grouped ->
                                            val item = grouped.item
                                            val countPrefix = if (grouped.count > 1) "${grouped.count}× " else ""
                                            val displayPrice = if (item.packagePrice > 0.0) {
                                                PricingCalculator.formatBrl(item.packagePrice * grouped.count)
                                            } else {
                                                "Informar R$"
                                            }
                                            Surface(
                                                shape = MaterialTheme.shapes.small,
                                                tonalElevation = 1.dp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        applyScannedItemToForm(item, quantityCount = grouped.count)
                                                        onResetReceiptScan()
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "$countPrefix${item.name}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${PricingCalculator.formatQuantity(item.packageQuantity)} ${item.packageUnit}" +
                                                                if (item.brand.isNotBlank()) " • ${item.brand}" else "",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Text(
                                                        text = displayPrice,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Frequência do lançamento",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = granularity == CloudFinancialEntry.GRANULARITY_DAILY,
                            onClick = { granularity = CloudFinancialEntry.GRANULARITY_DAILY },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("finance_granularity_daily")
                        ) {
                            Text("Dia a dia")
                        }
                        SegmentedButton(
                            selected = granularity == CloudFinancialEntry.GRANULARITY_MONTHLY,
                            onClick = { granularity = CloudFinancialEntry.GRANULARITY_MONTHLY },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("finance_granularity_monthly")
                        ) {
                            Text("No mês")
                        }
                    }
                }

                if (granularity == CloudFinancialEntry.GRANULARITY_DAILY) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("finance_pick_date_btn")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Data: ${formatDailyDateBr(selectedDate)}")
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    selectedMonthKey = shiftMonthKey(selectedMonthKey, -1)
                                    selectedDate = "$selectedMonthKey-01"
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Mês anterior")
                            }
                            Text(
                                text = "Mês: ${formatMonthLabel(selectedMonthKey)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = {
                                    selectedMonthKey = shiftMonthKey(selectedMonthKey, 1)
                                    selectedDate = "$selectedMonthKey-01"
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Próximo mês")
                            }
                        }
                    }
                }

                if (entryType == CloudFinancialEntry.TYPE_EXPENSE) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Insumo ou descrição da compra",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { showIngredientPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("finance_pick_ingredient_btn")
                            ) {
                                Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (ingredients.isEmpty()) "Sem insumos" else "Insumos (${ingredients.size})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { showCreateIngredientDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("finance_new_ingredient_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Inserir insumo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        if (linkedIngredient != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Insumo vinculado: ${linkedIngredient.name}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Preço no catálogo: ${PricingCalculator.formatBrl(linkedIngredient.packagePrice)} (${PricingCalculator.formatQuantity(linkedIngredient.packageQuantity)} ${linkedIngredient.packageUnit})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { linkedIngredientId = null },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Desvincular insumo",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (linkedIngredient != null && !it.trim().equals(linkedIngredient.name.trim(), ignoreCase = true)) {
                            linkedIngredientId = null
                        }
                    },
                    label = { Text("Descrição") },
                    placeholder = {
                        Text(
                            if (entryType == CloudFinancialEntry.TYPE_INCOME) {
                                "Ex: Vendas de dezembro"
                            } else {
                                "Ex: Leite condensado"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("finance_title_input")
                )

                if (matchingSuggestions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Sugestões do seu catálogo:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(matchingSuggestions, key = { it.id }) { suggestion ->
                                FilterChip(
                                    selected = false,
                                    onClick = { applyIngredientToForm(suggestion, overwriteAmount = !isEditing) },
                                    label = {
                                        Text(
                                            "${suggestion.name} • ${PricingCalculator.formatBrl(suggestion.packagePrice)}",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                if (entryType == CloudFinancialEntry.TYPE_EXPENSE) {
                    // Single compact row: Qtd. | Emb. | Un. (dropdown)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = purchasedQtyText,
                            onValueChange = { newVal ->
                                purchasedQtyText = newVal
                                val q = newVal.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                                val u = unitPriceText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                                if (q != null && u != null) {
                                    amountText = formatEditableAmount(u * q)
                                }
                            },
                            label = { Text("Qtd.", maxLines = 1) },
                            placeholder = { Text("5") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.8f)
                                .testTag("finance_purchased_qty_input")
                        )
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Emb.", maxLines = 1) },
                            placeholder = { Text("395") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("finance_qty_input")
                        )
                        CompactDropdownField(
                            label = "Un.",
                            selectedValue = selectedUnit.symbol,
                            options = MeasurementUnit.entries.map { it.symbol },
                            onOptionSelected = { sym -> selectedUnit = MeasurementUnit.fromSymbol(sym) },
                            testTag = "finance_unit_dropdown",
                            modifier = Modifier.weight(0.95f)
                        )
                    }

                    // Single compact row: Preço un. | Total R$ (short labels never wrap)
                    if (prefilledNeedsPrice && unitPriceText.isBlank() && amountText.isBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Dados preenchidos automaticamente (${purchasedQtyText}× ${title.trim()}). Informe apenas o preço unitário ou total.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unitPriceText,
                            onValueChange = { newVal ->
                                unitPriceText = newVal
                                if (newVal.isNotBlank()) prefilledNeedsPrice = false
                                val u = newVal.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                                val q = parsedPurchasedQty ?: 1.0
                                if (u != null) {
                                    amountText = formatEditableAmount(u * q)
                                }
                            },
                            label = { Text("Preço un.", maxLines = 1) },
                            placeholder = { Text("5.99") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("finance_unit_price_input")
                        )
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { newVal ->
                                amountText = newVal
                                if (newVal.isNotBlank()) prefilledNeedsPrice = false
                                val total = newVal.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
                                val q = parsedPurchasedQty ?: 1.0
                                if (total != null) {
                                    unitPriceText = formatEditableAmount(total / q)
                                }
                            },
                            label = { Text("Total R$", maxLines = 1) },
                            placeholder = { Text("29.95") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("finance_amount_input")
                        )
                    }

                    if (parsedPurchasedQty != null && parsedQty != null) {
                        val totalBoughtQty = parsedPurchasedQty * parsedQty
                        Text(
                            text = "Total: ${PricingCalculator.formatQuantity(parsedPurchasedQty)} × ${PricingCalculator.formatQuantity(parsedQty)} ${selectedUnit.symbol} = ${PricingCalculator.formatQuantity(totalBoughtQty)} ${selectedUnit.symbol}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (linkedIngredient != null && effectiveUnitPrice > 0.0 && abs(effectiveUnitPrice - linkedIngredient.packagePrice) >= 0.01) {
                        val diff = effectiveUnitPrice - linkedIngredient.packagePrice
                        val diffText = (if (diff > 0) "+" else "-") + PricingCalculator.formatBrl(abs(diff))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Preço anterior: ${PricingCalculator.formatBrl(linkedIngredient.packagePrice)} ($diffText) • Perguntaremos ao salvar se atualiza nas receitas.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    // Side-by-side Marca & Local
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = brand,
                            onValueChange = { brand = it },
                            label = { Text("Marca", maxLines = 1) },
                            placeholder = { Text("Opcional") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("finance_brand_input")
                        )
                        OutlinedTextField(
                            value = purchaseLocation,
                            onValueChange = { purchaseLocation = it },
                            label = { Text("Local", maxLines = 1) },
                            placeholder = { Text("Opcional") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("finance_location_input")
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Valor (R$)", maxLines = 1) },
                        placeholder = { Text("1500.00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("finance_amount_input")
                    )
                }

                // Compact Category Dropdown (replaces 3-row chip wall)
                CompactDropdownField(
                    label = "Categoria",
                    selectedValue = category,
                    options = availableCategories,
                    onOptionSelected = { newCat ->
                        category = newCat
                        if (!isEditing && entryType == CloudFinancialEntry.TYPE_EXPENSE) {
                            addToStock = newCat == "Insumos" || newCat == "Embalagens"
                        }
                    },
                    testTag = "finance_category_dropdown",
                    modifier = Modifier.fillMaxWidth()
                )

                // Stock integration toggle for Expenses
                if (entryType == CloudFinancialEntry.TYPE_EXPENSE && (isStockCategory || linkedIngredient != null)) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (addToStock) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { addToStock = !addToStock }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = addToStock,
                                onCheckedChange = { addToStock = it },
                                modifier = Modifier.testTag("finance_add_to_stock_checkbox")
                            )
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Somar no Estoque",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (addToStock) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = if (isEditing) {
                                        "Desmarcado ao editar para não duplicar o saldo."
                                    } else if (linkedIngredient != null) {
                                        "Soma direto em \"${linkedIngredient.name}\" e no histórico."
                                    } else {
                                        "Cria no catálogo com este preço e já dá entrada no estoque."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observações (opcional)", maxLines = 1) },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("finance_notes_input")
                )
                }
            }
        },
        confirmButton = {
            if (isReceiptReviewMode) {
                Button(
                    onClick = {
                        isSavingReceiptBatch = true
                        val finalMonthKey = selectedDate.take(7)
                        val batch = selectedReceiptItems.map { item ->
                            PrecificaViewModel.ReceiptBatchExpenseItem(
                                title = item.name,
                                category = item.category,
                                purchasedQuantity = item.count.toDouble(),
                                packageQuantity = item.packageQuantity,
                                packageUnit = item.packageUnit,
                                unitPrice = item.unitPrice,
                                brand = item.brand,
                                purchaseLocation = item.purchaseLocation
                            )
                        }
                        onSaveBatch(
                            batch,
                            CloudFinancialEntry.GRANULARITY_DAILY,
                            finalMonthKey,
                            selectedDate,
                            receiptSyncStock,
                            receiptSource
                        ) {
                            isSavingReceiptBatch = false
                        }
                    },
                    enabled = selectedReceiptItems.isNotEmpty() && !isSavingReceiptBatch,
                    modifier = Modifier.testTag("finance_receipt_confirm_btn")
                ) {
                    if (isSavingReceiptBatch) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("Confirmar (${selectedReceiptItems.size})")
                }
            } else {
                Button(
                    onClick = {
                        val finalMonthKey = if (granularity == CloudFinancialEntry.GRANULARITY_MONTHLY) {
                            selectedMonthKey
                        } else {
                            selectedDate.take(7)
                        }
                        val finalEntryDate = if (granularity == CloudFinancialEntry.GRANULARITY_MONTHLY) {
                            "$finalMonthKey-01"
                        } else {
                            selectedDate
                        }
                        val finalTitle = title.trim().ifBlank {
                            if (entryType == CloudFinancialEntry.TYPE_INCOME) {
                                "$category (${formatMonthLabel(finalMonthKey)})"
                            } else {
                                category
                            }
                        }
                        val pending = PendingFinancialSave(
                            id = existing?.id.orEmpty(),
                            type = entryType,
                            granularity = granularity,
                            monthKey = finalMonthKey,
                            entryDate = finalEntryDate,
                            title = finalTitle,
                            category = category,
                            amount = parsedAmount,
                            ingredientId = if (entryType == CloudFinancialEntry.TYPE_EXPENSE) linkedIngredient?.id else null,
                            purchasedQuantity = if (entryType == CloudFinancialEntry.TYPE_EXPENSE) parsedPurchasedQty else null,
                            packageQuantity = if (entryType == CloudFinancialEntry.TYPE_EXPENSE) parsedQty else null,
                            packageUnit = if (entryType == CloudFinancialEntry.TYPE_EXPENSE && parsedQty != null) selectedUnit.symbol else null,
                            brand = if (entryType == CloudFinancialEntry.TYPE_EXPENSE) brand.trim() else "",
                            purchaseLocation = if (entryType == CloudFinancialEntry.TYPE_EXPENSE) purchaseLocation.trim() else "",
                            notes = notes.trim(),
                            addToStock = entryType == CloudFinancialEntry.TYPE_EXPENSE && addToStock && (isStockCategory || linkedIngredient != null),
                            stockSource = stockSource
                        )

                        if (
                            entryType == CloudFinancialEntry.TYPE_EXPENSE &&
                            linkedIngredient != null &&
                            effectiveUnitPrice > 0.0 &&
                            abs(effectiveUnitPrice - linkedIngredient.packagePrice) >= 0.01
                        ) {
                            priceChangePrompt = pending to linkedIngredient
                        } else {
                            onSave(pending, null)
                        }
                    },
                    enabled = parsedAmount > 0.0,
                    modifier = Modifier.testTag("finance_entry_save_btn")
                ) {
                    Text(if (isEditing) "Salvar Alterações" else "Salvar")
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )

    if (showIngredientPicker) {
        IngredientPickerDialog(
            ingredients = ingredients,
            onSelect = { ing ->
                applyIngredientToForm(ing, overwriteAmount = !isEditing || amountText.isBlank())
                showIngredientPicker = false
            },
            onCreateNew = {
                showIngredientPicker = false
                showCreateIngredientDialog = true
            },
            onDismiss = { showIngredientPicker = false }
        )
    }

    if (showCreateIngredientDialog) {
        val defaultCat = ingredientCategories.firstOrNull() ?: "Outros"
        val prefill = remember(title, brand, purchaseLocation, parsedQty, selectedUnit, effectiveUnitPrice, defaultCat) {
            CloudIngredient(
                id = "",
                name = title.trim(),
                category = defaultCat,
                brand = brand.trim(),
                purchaseLocation = purchaseLocation.trim(),
                packageQuantity = parsedQty ?: 395.0,
                packageUnit = selectedUnit.symbol,
                packagePrice = effectiveUnitPrice
            )
        }
        IngredientFormDialog(
            initial = prefill,
            categories = ingredientCategories.ifEmpty { listOf("Outros") },
            onDismiss = { showCreateIngredientDialog = false },
            onConfirm = { newName, newCat, newBrand, newLoc, newQty, newUnit, newPrice ->
                onSaveIngredient(
                    newName,
                    newCat,
                    newBrand,
                    newLoc,
                    newQty,
                    newUnit,
                    newPrice
                ) { savedIng ->
                    applyIngredientToForm(savedIng, overwriteAmount = true)
                    showCreateIngredientDialog = false
                }
            }
        )
    }

    priceChangePrompt?.let { (pending, ing) ->
        val boughtQty = pending.purchasedQuantity?.takeIf { it > 0.0 } ?: 1.0
        val unitPriceNow = effectiveUnitPrice.takeIf { it > 0.0 } ?: (pending.amount / boughtQty)
        val diff = unitPriceNow - ing.packagePrice
        val diffLabel = (if (diff > 0) "+" else "-") + PricingCalculator.formatBrl(abs(diff))
        AlertDialog(
            onDismissRequest = { priceChangePrompt = null },
            title = { Text("Atualizar preço do insumo?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "O preço por embalagem pago agora em \"${ing.name}\" é diferente do cadastrado no seu catálogo:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Preço anterior (por emb.): ${PricingCalculator.formatBrl(ing.packagePrice)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Novo preço por emb.: ${PricingCalculator.formatBrl(unitPriceNow)} ($diffLabel)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (boughtQty > 1.0) {
                                Text(
                                    text = "Total desta compra (${PricingCalculator.formatQuantity(boughtQty)}x): ${PricingCalculator.formatBrl(pending.amount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Text(
                        text = "Deseja atualizar esse preço no catálogo de Insumos para recalcular automaticamente suas receitas?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updatedIng = ing.copy(
                            packagePrice = unitPriceNow,
                            packageQuantity = pending.packageQuantity ?: ing.packageQuantity,
                            packageUnit = pending.packageUnit ?: ing.packageUnit,
                            brand = pending.brand.ifBlank { ing.brand },
                            purchaseLocation = pending.purchaseLocation.ifBlank { ing.purchaseLocation }
                        )
                        priceChangePrompt = null
                        onSave(pending, updatedIng)
                    },
                    modifier = Modifier.testTag("finance_confirm_update_price_btn")
                ) {
                    Text("Sim, atualizar")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        priceChangePrompt = null
                        onSave(pending, null)
                    },
                    modifier = Modifier.testTag("finance_skip_update_price_btn")
                ) {
                    Text("Só salvar no Caixa")
                }
            }
        )
    }

    if (showDatePicker) {
        val initialMillis = dateStringToUtcMillis(selectedDate)
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = utcMillisToDateString(millis)
                            selectedDate = picked
                            selectedMonthKey = picked.take(7)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun IngredientPickerDialog(
    ingredients: List<CloudIngredient>,
    onSelect: (CloudIngredient) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(ingredients, query) {
        if (query.isBlank()) ingredients
        else ingredients.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.brand.contains(query, ignoreCase = true) ||
                it.purchaseLocation.contains(query, ignoreCase = true) ||
                it.category.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escolher Insumo") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCreateNew,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("finance_picker_create_ingredient_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Inserir novo insumo")
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar por nome, marca ou local...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("finance_picker_search_input")
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = if (ingredients.isEmpty()) {
                            "Você ainda não tem insumos cadastrados. Toque em \"Inserir novo insumo\" acima."
                        } else {
                            "Nenhum insumo encontrado para \"$query\"."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.id }) { ing ->
                            val details = buildList {
                                add("${PricingCalculator.formatQuantity(ing.packageQuantity)} ${ing.packageUnit}")
                                if (ing.brand.isNotBlank()) add(ing.brand)
                                if (ing.purchaseLocation.isNotBlank()) add(ing.purchaseLocation)
                            }.joinToString(" • ")

                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onSelect(ing) }
                                    .testTag("finance_picker_item_${ing.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ing.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = details,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = PricingCalculator.formatBrl(ing.packagePrice),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar")
            }
        }
    )
}

private val PT_BR_MONTH_NAMES = listOf(
    "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
    "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"
)

fun currentMonthKeyNow(): String {
    val cal = Calendar.getInstance()
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) + 1
    return String.format(Locale.US, "%04d-%02d", year, month)
}

fun formatMonthLabel(monthKey: String): String {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
    val monthIdx = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
    val monthName = PT_BR_MONTH_NAMES.getOrElse(monthIdx) { "Mês" }
    return "$monthName $year"
}

private fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
    val cal = Calendar.getInstance().apply {
        clear()
        set(year, month, 1)
        add(Calendar.MONTH, deltaMonths)
    }
    return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
}

private fun defaultDailyDateForMonth(monthKey: String): String {
    val now = Calendar.getInstance()
    val currentKey = String.format(Locale.US, "%04d-%02d", now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1)
    return if (monthKey == currentKey) {
        String.format(
            Locale.US,
            "%04d-%02d-%02d",
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH)
        )
    } else {
        "$monthKey-01"
    }
}

private fun formatDailyDateBr(isoDate: String): String {
    val parts = isoDate.split("-")
    if (parts.size != 3) return isoDate
    return "${parts[2]}/${parts[1]}/${parts[0]}"
}

private fun formatShortDayMonth(isoDate: String): String {
    val parts = isoDate.split("-")
    if (parts.size != 3) return isoDate
    return "${parts[2]}/${parts[1]}"
}

private fun formatEditableAmount(value: Double): String =
    String.format(Locale.US, "%.2f", value)

private fun dateStringToUtcMillis(isoDate: String): Long {
    val parts = isoDate.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
    val day = parts.getOrNull(2)?.toIntOrNull() ?: 1
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(year, month, day, 12, 0, 0)
    }.timeInMillis
}

private fun utcMillisToDateString(millis: Long): String {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = millis
    }
    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )
}
