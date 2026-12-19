package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.example.data.ai.ScannedReceiptIngredient
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudStockMovement
import com.example.data.remote.FirestorePrecificaRepository
import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import com.example.ui.components.CategoryFilterRow
import com.example.ui.components.EditMinStockDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ManageCategoriesDialog
import com.example.ui.components.MoneyText
import com.example.ui.components.ReceiptScannerAiDialog
import com.example.ui.components.StockAiDialog
import com.example.ui.components.StockFilter
import com.example.ui.components.StockShoppingListDialog
import com.example.ui.components.StockStatus
import com.example.ui.components.StockSubTab
import com.example.ui.components.CompactDropdownField
import com.example.ui.components.computeStockStatus
import com.example.ui.components.stockSectionItems
import com.example.viewmodel.ReceiptScanUiState
import com.example.viewmodel.StockScanUiState
import kotlinx.coroutines.launch

private enum class IngredientsTab(val label: String) {
    CATALOG("Catálogo"),
    STOCK("Estoque")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IngredientsScreen(
    ingredients: List<CloudIngredient>,
    categories: List<String>,
    businessName: String = "PrecificaDoce",
    stockMovements: List<CloudStockMovement> = emptyList(),
    receiptScanState: ReceiptScanUiState = ReceiptScanUiState.Idle,
    stockScanState: StockScanUiState = StockScanUiState.Idle,
    onScanReceipt: (Bitmap?, String) -> Unit = { _, _ -> },
    onSaveScannedIngredients: (List<ScannedReceiptIngredient>, () -> Unit) -> Unit = { _, _ -> },
    onResetReceiptScan: () -> Unit = {},
    onScanStockPhoto: (Bitmap?, String, String) -> Unit = { _, _, _ -> },
    onConfirmStockBatch: (
        entries: List<FirestorePrecificaRepository.StockBatchEntry>,
        movementType: String,
        logExpenseToCash: Boolean,
        expenseAmount: Double,
        expenseCategory: String,
        expenseLocation: String,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onUpdateMinStock: (String, Double) -> Unit = { _, _ -> },
    onResetStockScan: () -> Unit = {},
    onDeleteStockMovement: (String) -> Unit = {},
    onSaveIngredient: (String, String, String, String, String, Double, String, Double) -> Unit,
    onDeleteIngredient: (String) -> Unit,
    countUsages: suspend (String) -> Int,
    onLoadStarterCatalog: () -> Unit,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    openCreateTrigger: Int,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(IngredientsTab.CATALOG) }
    var stockSubTab by remember { mutableStateOf(StockSubTab.ITEMS) }
    var stockFilter by remember { mutableStateOf(StockFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todos") }
    var editingIngredient by remember { mutableStateOf<CloudIngredient?>(null) }
    var showFormDialog by remember(openCreateTrigger) { mutableStateOf(openCreateTrigger > 0) }
    var showReceiptScanner by remember { mutableStateOf(false) }
    var stockDialogConfig by remember { mutableStateOf<Pair<String, CloudIngredient?>?>(null) }
    var editingMinStockIngredient by remember { mutableStateOf<CloudIngredient?>(null) }
    var showShoppingListDialog by remember { mutableStateOf(false) }
    var showCategoryManager by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Pair<CloudIngredient, Int>?>(null) }
    var pendingDeleteMovement by remember { mutableStateOf<CloudStockMovement?>(null) }
    val scope = rememberCoroutineScope()

    val filterCategories = remember(categories) { listOf("Todos") + categories }
    val activeCategory = if (selectedCategory in filterCategories) selectedCategory else "Todos"

    val filtered = remember(ingredients, searchQuery, activeCategory) {
        ingredients.filter { item ->
            val matchesCat = activeCategory == "Todos" || item.category.equals(activeCategory, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                item.name.contains(searchQuery, ignoreCase = true) ||
                item.brand.contains(searchQuery, ignoreCase = true) ||
                item.purchaseLocation.contains(searchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("ingredients_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeTab == IngredientsTab.CATALOG,
                    onClick = { activeTab = IngredientsTab.CATALOG },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Default.ListAlt, contentDescription = null) },
                    modifier = Modifier.testTag("ingredients_tab_catalog")
                ) {
                    Text(IngredientsTab.CATALOG.label)
                }
                SegmentedButton(
                    selected = activeTab == IngredientsTab.STOCK,
                    onClick = { activeTab = IngredientsTab.STOCK },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                    modifier = Modifier.testTag("ingredients_tab_stock")
                ) {
                    val urgentCount = ingredients.count { computeStockStatus(it) == StockStatus.URGENT }
                    Text(if (urgentCount > 0) "Estoque ($urgentCount)" else IngredientsTab.STOCK.label)
                }
            }
        }
        if (activeTab == IngredientsTab.STOCK) {
            stockSectionItems(
                ingredients = ingredients,
                movements = stockMovements,
                activeSubTab = stockSubTab,
                activeFilter = stockFilter,
                onSelectSubTab = { stockSubTab = it },
                onSelectFilter = { stockFilter = it },
                onOpenAiEntry = { ing ->
                    onResetStockScan()
                    stockDialogConfig = CloudStockMovement.TYPE_IN to ing
                },
                onOpenAiOut = { ing ->
                    onResetStockScan()
                    stockDialogConfig = CloudStockMovement.TYPE_OUT to ing
                },
                onEditMinStock = { ing -> editingMinStockIngredient = ing },
                onOpenShoppingList = { showShoppingListDialog = true },
                onDeleteMovement = { mov -> pendingDeleteMovement = mov }
            )
        } else {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar insumo, marca ou local...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpar busca")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ingredients_search_input")
                )
            }

            item {
                CategoryFilterRow(
                    categories = filterCategories,
                    selectedCategory = activeCategory,
                    onSelectCategory = { selectedCategory = it },
                    onManageCategories = { showCategoryManager = true }
                )
            }

            item {
                FilledTonalButton(
                    onClick = {
                        onResetReceiptScan()
                        showReceiptScanner = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ingredients_scan_receipt_ai_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Cadastrar por Cupom, Foto ou Voz (IA)")
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStatePanel(
                        title = if (ingredients.isEmpty()) "Seu catálogo de insumos está vazio" else "Nenhum insumo encontrado",
                        subtitle = "Cadastre os preços pagos nas embalagens para o PrecificaDoce calcular o custo exato de cada grama ou unidade.",
                        primaryButtonLabel = "Cadastrar Insumo",
                        onPrimaryClick = {
                            editingIngredient = null
                            showFormDialog = true
                        },
                        primaryTestTag = "ingredients_empty_add_btn",
                        secondaryButtonLabel = if (ingredients.isEmpty()) "Carregar catálogo inicial" else null,
                        onSecondaryClick = if (ingredients.isEmpty()) onLoadStarterCatalog else null,
                        secondaryTestTag = "ingredients_empty_load_btn"
                    )
                }
            } else {
                items(filtered, key = { it.id }) { ing ->
                    val unit = MeasurementUnit.fromSymbol(ing.packageUnit)
                    val unitCostText = PricingCalculator.calculatePackageUnitCostDisplay(
                        packageQuantity = ing.packageQuantity,
                        packageUnit = unit,
                        packagePrice = ing.packagePrice
                    )

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                editingIngredient = ing
                                showFormDialog = true
                            }
                            .testTag("ingredient_card_${ing.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ing.category.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = ing.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Embalagem: ${PricingCalculator.formatQuantity(ing.packageQuantity)} ${ing.packageUnit}  •  $unitCostText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val metaParts = listOfNotNull(
                                    ing.brand.takeIf { it.isNotBlank() }?.let { "Marca: $it" },
                                    ing.purchaseLocation.takeIf { it.isNotBlank() }?.let { "Local: $it" },
                                    ing.stockQuantity.takeIf { it > 0.0 }?.let {
                                        "Estoque: ${PricingCalculator.formatQuantity(it)} ${ing.packageUnit}"
                                    }
                                )
                                if (metaParts.isNotEmpty()) {
                                    Text(
                                        text = metaParts.joinToString("  •  "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MoneyText(
                                    amount = ing.packagePrice,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val count = countUsages(ing.id)
                                            pendingDelete = ing to count
                                        }
                                    },
                                    modifier = Modifier.testTag("delete_ingredient_${ing.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Excluir insumo",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        IngredientFormDialog(
            initial = editingIngredient,
            categories = categories,
            onManageCategories = { showCategoryManager = true },
            onDismiss = {
                showFormDialog = false
                editingIngredient = null
            },
            onConfirm = { name, category, brand, purchaseLocation, qty, unit, price ->
                onSaveIngredient(editingIngredient?.id.orEmpty(), name, category, brand, purchaseLocation, qty, unit, price)
                showFormDialog = false
                editingIngredient = null
            }
        )
    }

    if (showReceiptScanner) {
        ReceiptScannerAiDialog(
            state = receiptScanState,
            categories = categories,
            onScanBitmap = onScanReceipt,
            onSaveSelected = { selected ->
                onSaveScannedIngredients(selected) {
                    showReceiptScanner = false
                }
            },
            onDismiss = {
                onResetReceiptScan()
                showReceiptScanner = false
            }
        )
    }

    stockDialogConfig?.let { (initialType, initialIng) ->
        StockAiDialog(
            state = stockScanState,
            ingredients = ingredients,
            categories = categories,
            initialMovementType = initialType,
            initialIngredient = initialIng,
            onScanPhoto = onScanStockPhoto,
            onConfirmBatch = { entries, movType, logCash, expAmt, expCat, expLoc ->
                onConfirmStockBatch(entries, movType, logCash, expAmt, expCat, expLoc) {
                    stockDialogConfig = null
                }
            },
            onDismiss = {
                onResetStockScan()
                stockDialogConfig = null
            }
        )
    }

    editingMinStockIngredient?.let { ing ->
        EditMinStockDialog(
            ingredient = ing,
            onDismiss = { editingMinStockIngredient = null },
            onSave = { minVal ->
                onUpdateMinStock(ing.id, minVal)
                editingMinStockIngredient = null
            }
        )
    }

    if (showShoppingListDialog) {
        StockShoppingListDialog(
            ingredients = ingredients,
            businessName = businessName,
            onDismiss = { showShoppingListDialog = false }
        )
    }

    if (showCategoryManager) {
        ManageCategoriesDialog(
            title = "Categorias de Insumos",
            categories = categories,
            onAddCategory = onAddCategory,
            onRenameCategory = { oldName, newName ->
                if (selectedCategory == oldName) selectedCategory = newName
                onRenameCategory(oldName, newName)
            },
            onDeleteCategory = { name ->
                if (selectedCategory == name) selectedCategory = "Todos"
                onDeleteCategory(name)
            },
            onDismiss = { showCategoryManager = false }
        )
    }

    pendingDelete?.let { (ing, usageCount) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Excluir insumo?") },
            text = {
                Text(
                    if (usageCount > 0) {
                        "\"${ing.name}\" está sendo usado em $usageCount produto(s). Ao excluir, ele será removido desses produtos."
                    } else {
                        "Deseja remover \"${ing.name}\" do seu catálogo?"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteIngredient(ing.id)
                        pendingDelete = null
                    }
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    pendingDeleteMovement?.let { mov ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMovement = null },
            title = { Text("Remover movimentação?") },
            text = {
                Text("Deseja remover o registro de \"${mov.ingredientName}\" do histórico? O saldo atual do insumo não será alterado.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteStockMovement(mov.id)
                        pendingDeleteMovement = null
                    }
                ) {
                    Text("Remover", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMovement = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
fun IngredientFormDialog(
    initial: CloudIngredient?,
    categories: List<String>,
    onManageCategories: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, Double, String, Double) -> Unit
) {
    val editableCats = remember(categories, initial?.category) {
        val base = categories.ifEmpty { listOf("Outros") }
        val existing = initial?.category
        if (existing != null && existing.isNotBlank() && existing !in base) base + existing else base
    }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var brand by remember { mutableStateOf(initial?.brand ?: "") }
    var purchaseLocation by remember { mutableStateOf(initial?.purchaseLocation ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: editableCats.first()) }
    var qtyText by remember {
        mutableStateOf(initial?.packageQuantity?.let { PricingCalculator.formatQuantity(it) } ?: "395")
    }
    var selectedUnit by remember {
        mutableStateOf(MeasurementUnit.fromSymbol(initial?.packageUnit ?: "g"))
    }
    var priceText by remember { mutableStateOf(initial?.packagePrice?.toString() ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedQty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val parsedPrice = priceText.replace(',', '.').toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null || initial.id.isBlank()) "Novo Insumo" else "Editar Insumo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text("Nome do insumo") },
                    placeholder = { Text("Ex: Leite Condensado") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ingredient_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Marca", maxLines = 1) },
                        placeholder = { Text("Opcional") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ingredient_brand_input")
                    )
                    OutlinedTextField(
                        value = purchaseLocation,
                        onValueChange = { purchaseLocation = it },
                        label = { Text("Local", maxLines = 1) },
                        placeholder = { Text("Opcional") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ingredient_purchase_location_input")
                    )
                }

                CompactDropdownField(
                    label = "Categoria",
                    selectedValue = category,
                    options = editableCats,
                    onOptionSelected = { category = it },
                    testTag = "ingredient_category_dropdown",
                    modifier = Modifier.fillMaxWidth()
                )
                if (onManageCategories != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onManageCategories) {
                            Text("Editar categorias")
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Emb.", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("ingredient_qty_input")
                    )
                    CompactDropdownField(
                        label = "Un.",
                        selectedValue = selectedUnit.symbol,
                        options = MeasurementUnit.entries.map { it.symbol },
                        onOptionSelected = { sym -> selectedUnit = MeasurementUnit.fromSymbol(sym) },
                        testTag = "ingredient_unit_dropdown",
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Preço R$", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.05f)
                            .testTag("ingredient_price_input")
                    )
                }

                if (parsedQty > 0 && parsedPrice > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Custo proporcional: ${PricingCalculator.calculatePackageUnitCostDisplay(parsedQty, selectedUnit, parsedPrice)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "Informe o nome do insumo."
                        return@Button
                    }
                    if (parsedQty <= 0.0 || parsedPrice <= 0.0) {
                        errorMsg = "Informe quantidade e preço maiores que zero."
                        return@Button
                    }
                    onConfirm(
                        name.trim(),
                        category,
                        brand.trim(),
                        purchaseLocation.trim(),
                        parsedQty,
                        selectedUnit.symbol,
                        parsedPrice
                    )
                },
                modifier = Modifier.testTag("ingredient_save_btn")
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
