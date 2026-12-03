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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.BusinessSettings
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudRecipe
import com.example.data.remote.CloudRecipeItem
import com.example.domain.GasCylinderType
import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import com.example.ui.components.EditablePercentSlider
import com.example.ui.components.GasCalculationEditorCard
import com.example.ui.components.ManageCategoriesDialog
import com.example.ui.components.MoneyText
import com.example.ui.components.ProductPhotoPickerSection
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.PricedRecipe
import kotlin.math.roundToInt

private sealed class DraftItem {
    abstract val quantityUsed: Double

    data class IngredientItem(
        val ingredient: CloudIngredient,
        override val quantityUsed: Double,
        val unitUsed: MeasurementUnit
    ) : DraftItem()

    data class ProductItem(
        val product: PricedRecipe,
        override val quantityUsed: Double
    ) : DraftItem()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeEditorScreen(
    existingRecipe: PricedRecipe?,
    duplicateSource: PricedRecipe? = null,
    allIngredients: List<CloudIngredient>,
    allProducts: List<PricedRecipe>,
    settings: BusinessSettings,
    onSave: (CloudRecipe, List<CloudRecipeItem>, GasCylinderType, Double, Double) -> Unit,
    onQuickAddIngredient: (String, String, Double, String, Double) -> Unit,
    onAddProductCategory: (String) -> Unit,
    onRenameProductCategory: (String, String) -> Unit,
    onDeleteProductCategory: (String) -> Unit,
    onAddIngredientCategory: (String) -> Unit,
    onRenameIngredientCategory: (String, String) -> Unit,
    onDeleteIngredientCategory: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sourceTemplate = existingRecipe ?: duplicateSource
    val templateKey = "${existingRecipe?.recipe?.id.orEmpty()}_${duplicateSource?.recipe?.id.orEmpty()}"

    val editableCategories = remember(settings.productCategories, sourceTemplate?.recipe?.category) {
        val base = settings.productCategories.ifEmpty { listOf("Brigadeiros") }
        val existingCat = sourceTemplate?.recipe?.category
        if (existingCat != null && existingCat.isNotBlank() && existingCat !in base) base + existingCat else base
    }

    var name by remember(templateKey) {
        mutableStateOf(
            when {
                existingRecipe != null -> existingRecipe.recipe.name
                duplicateSource != null -> "${duplicateSource.recipe.name} (Cópia)"
                else -> ""
            }
        )
    }
    var category by remember(templateKey) {
        mutableStateOf(sourceTemplate?.recipe?.category ?: editableCategories.first())
    }
    var yieldQuantityText by remember(templateKey) {
        mutableStateOf(sourceTemplate?.recipe?.yieldQuantity?.let { PricingCalculator.formatQuantity(it) } ?: "30")
    }
    var yieldUnit by remember(templateKey) {
        mutableStateOf(sourceTemplate?.recipe?.yieldUnit ?: "unidades")
    }
    var prepMinutesText by remember(templateKey) {
        mutableStateOf((sourceTemplate?.recipe?.prepTimeMinutes ?: 45).toString())
    }
    var selectedCylinder by remember(settings.gasCylinderType) {
        mutableStateOf(settings.gasCylinderType)
    }
    var cylinderPriceText by remember(settings.gasCylinderPrice) {
        mutableStateOf(
            if (settings.gasCylinderPrice % 1.0 == 0.0) {
                settings.gasCylinderPrice.toLong().toString()
            } else {
                settings.gasCylinderPrice.toString()
            }
        )
    }
    var baseGramsAt180 by remember(settings.gasGramsPer30MinAt180) {
        mutableDoubleStateOf(settings.gasGramsPer30MinAt180)
    }
    var gasMinutesText by remember(templateKey) {
        mutableStateOf((sourceTemplate?.recipe?.gasMinutes ?: 0).toString())
    }
    var ovenTempText by remember(templateKey, settings.defaultOvenTempCelsius) {
        mutableStateOf((sourceTemplate?.recipe?.ovenTempCelsius ?: settings.defaultOvenTempCelsius).toString())
    }
    var packagingCostText by remember(templateKey) {
        mutableStateOf(sourceTemplate?.recipe?.packagingCost?.toString() ?: "0")
    }
    var wastePercent by remember(templateKey) {
        mutableDoubleStateOf(sourceTemplate?.recipe?.wastePercent ?: 0.0)
    }
    var overheadPercent by remember(templateKey) {
        mutableDoubleStateOf(sourceTemplate?.recipe?.overheadPercent ?: settings.defaultOverheadPercent)
    }
    var profitMarkupPercent by remember(templateKey) {
        mutableDoubleStateOf(sourceTemplate?.recipe?.profitMarkupPercent ?: settings.defaultProfitMarkupPercent)
    }
    var cardFeePercent by remember(templateKey) {
        mutableDoubleStateOf(sourceTemplate?.recipe?.cardFeePercent ?: settings.defaultCardFeePercent)
    }
    var notes by remember(templateKey) {
        mutableStateOf(sourceTemplate?.recipe?.notes ?: "")
    }
    var photoPath by remember(templateKey) {
        mutableStateOf(sourceTemplate?.recipe?.photoPath)
    }

    val draftLines = remember(templateKey) {
        mutableStateListOf<DraftItem>().apply {
            sourceTemplate?.lines?.forEach { line ->
                if (line.isProduct) {
                    val prod = allProducts.firstOrNull { it.recipe.id == line.subRecipeId }
                    if (prod != null) {
                        add(DraftItem.ProductItem(prod, line.quantityUsed))
                    }
                } else {
                    val entity = allIngredients.firstOrNull { it.id == line.ingredientId }
                    if (entity != null) {
                        add(DraftItem.IngredientItem(entity, line.quantityUsed, line.unitUsed))
                    }
                }
            }
        }
    }

    var showItemPicker by remember { mutableStateOf(false) }
    var showQuickIngredientDialog by remember { mutableStateOf(false) }
    var showProductCategoryManager by remember { mutableStateOf(false) }
    var showIngredientCategoryManager by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val availableSubProducts = remember(allProducts, existingRecipe?.recipe?.id) {
        allProducts.filter { it.recipe.id != existingRecipe?.recipe?.id }
    }

    val parsedYield = yieldQuantityText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val parsedMinutes = prepMinutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedPackaging = packagingCostText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedCylinderPrice = cylinderPriceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedGasMinutes = gasMinutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedOvenTemp = ovenTempText.toIntOrNull()?.coerceIn(100, 320) ?: 180

    val ingredientsCost = draftLines.sumOf { line ->
        when (line) {
            is DraftItem.IngredientItem -> PricingCalculator.calculateIngredientLineCost(
                quantityUsed = line.quantityUsed,
                unitUsed = line.unitUsed,
                packageQuantity = line.ingredient.packageQuantity,
                packageUnit = MeasurementUnit.fromSymbol(line.ingredient.packageUnit),
                packagePrice = line.ingredient.packagePrice
            )
            is DraftItem.ProductItem -> line.quantityUsed * line.product.breakdown.unitCost
        }
    }

    val gasEstimate = PricingCalculator.calculateGasConsumption(
        cylinderPrice = parsedCylinderPrice,
        cylinderType = selectedCylinder,
        ovenTempCelsius = parsedOvenTemp,
        minutes = parsedGasMinutes,
        baseGramsPer30MinAt180 = baseGramsAt180
    )

    val liveBreakdown = PricingCalculator.calculateBreakdown(
        ingredientsCost = ingredientsCost,
        packagingCost = parsedPackaging,
        prepTimeMinutes = parsedMinutes,
        hourlyRate = settings.hourlyRate,
        overheadPercent = overheadPercent,
        profitMarkupPercent = profitMarkupPercent,
        cardFeePercent = cardFeePercent,
        yieldQuantity = parsedYield,
        yieldUnit = yieldUnit,
        gasMinutes = parsedGasMinutes,
        gasCostPerMinute = gasEstimate.costPerMinute,
        ovenTempCelsius = gasEstimate.ovenTempCelsius,
        gasGramsConsumed = gasEstimate.gramsConsumed,
        wastePercent = wastePercent
    )

    Scaffold(
        modifier = modifier.testTag("product_editor_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            existingRecipe != null -> "Editar Produto"
                            duplicateSource != null -> "Duplicar Produto"
                            else -> "Novo Produto"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            if (name.isBlank()) {
                                validationError = "Informe o nome do produto."
                                return@TextButton
                            }
                            val currentId = existingRecipe?.recipe?.id.orEmpty()
                            val finalPhotoPath = if (
                                existingRecipe == null &&
                                duplicateSource != null &&
                                photoPath != null &&
                                photoPath == duplicateSource.recipe.photoPath
                            ) {
                                MediaAndPrintHelper.duplicatePhotoFile(context, photoPath)
                            } else {
                                photoPath
                            }
                            onSave(
                                CloudRecipe(
                                    id = currentId,
                                    name = name.trim(),
                                    category = category,
                                    yieldQuantity = parsedYield,
                                    yieldUnit = yieldUnit.trim().ifBlank { "un" },
                                    prepTimeMinutes = parsedMinutes,
                                    gasMinutes = parsedGasMinutes,
                                    ovenTempCelsius = parsedOvenTemp,
                                    packagingCost = parsedPackaging,
                                    wastePercent = wastePercent,
                                    overheadPercent = overheadPercent,
                                    profitMarkupPercent = profitMarkupPercent,
                                    cardFeePercent = cardFeePercent,
                                    notes = notes.trim(),
                                    photoPath = finalPhotoPath
                                ),
                                draftLines.map { line ->
                                    when (line) {
                                        is DraftItem.IngredientItem -> CloudRecipeItem(
                                            recipeId = currentId,
                                            itemType = CloudRecipeItem.TYPE_INGREDIENT,
                                            ingredientId = line.ingredient.id,
                                            subRecipeId = null,
                                            quantityUsed = line.quantityUsed,
                                            unitUsed = line.unitUsed.symbol,
                                            gasMinutes = 0
                                        )
                                        is DraftItem.ProductItem -> CloudRecipeItem(
                                            recipeId = currentId,
                                            itemType = CloudRecipeItem.TYPE_PRODUCT,
                                            ingredientId = null,
                                            subRecipeId = line.product.recipe.id,
                                            quantityUsed = line.quantityUsed,
                                            unitUsed = MeasurementUnit.UNITS.symbol,
                                            gasMinutes = 0
                                        )
                                    }
                                },
                                selectedCylinder,
                                parsedCylinderPrice,
                                baseGramsAt180
                            )
                        },
                        modifier = Modifier.testTag("editor_save_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Salvar")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                val singularUnit = PricingCalculator.singularizeYieldUnit(liveBreakdown.yieldUnit)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Custo: ${PricingCalculator.formatBrl(liveBreakdown.unitCost)} / $singularUnit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Lucro: ${PricingCalculator.formatBrl(liveBreakdown.profitPerUnit)} / $singularUnit (${PricingCalculator.formatPercent(liveBreakdown.realMarginOnSalePercent)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Sugerido / $singularUnit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        MoneyText(
                            amount = liveBreakdown.suggestedUnitPrice,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Lote: ${PricingCalculator.formatBrl(liveBreakdown.finalSellingTotal)} • Lucro: ${PricingCalculator.formatBrl(liveBreakdown.desiredProfit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (validationError != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Product photo first at the top, matching Ficha Técnica
            item {
                ProductPhotoPickerSection(
                    photoPath = photoPath,
                    onPhotoChanged = { photoPath = it }
                )
            }

            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text("Nome do produto") },
                    placeholder = { Text("Ex: Brigadeiro Belga 50%") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Categoria", style = MaterialTheme.typography.labelLarge)
                    TextButton(
                        onClick = { showProductCategoryManager = true },
                        modifier = Modifier.testTag("editor_manage_categories_btn")
                    ) {
                        Text("Editar categorias")
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(editableCategories) { cat ->
                        FilterChip(
                            selected = cat == category,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = yieldQuantityText,
                        onValueChange = { yieldQuantityText = it },
                        label = { Text("Rendimento") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_yield_input")
                    )
                    OutlinedTextField(
                        value = yieldUnit,
                        onValueChange = { yieldUnit = it },
                        label = { Text("Unidade") },
                        placeholder = { Text("unidades, fatias") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_yield_unit_input")
                    )
                }
            }

            // Ingredients & Sub-products Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ingredientes (${draftLines.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = { showQuickIngredientDialog = true },
                            modifier = Modifier.testTag("editor_quick_add_ingredient_btn")
                        ) {
                            Text("+ Criar Insumo")
                        }
                        Button(
                            onClick = { showItemPicker = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("editor_pick_ingredient_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Adicionar")
                        }
                    }
                }
            }

            if (draftLines.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Nenhum ingrediente ou produto adicionado ainda. Toque em \"Adicionar\" para escolher insumos ou produtos já cadastrados.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(draftLines.indices.toList(), key = { idx -> "draft_$idx" }) { index ->
                    val line = draftLines[index]
                    val title = when (line) {
                        is DraftItem.IngredientItem -> line.ingredient.name
                        is DraftItem.ProductItem -> "${line.product.recipe.name} (Produto)"
                    }
                    val cost = when (line) {
                        is DraftItem.IngredientItem -> PricingCalculator.calculateIngredientLineCost(
                            quantityUsed = line.quantityUsed,
                            unitUsed = line.unitUsed,
                            packageQuantity = line.ingredient.packageQuantity,
                            packageUnit = MeasurementUnit.fromSymbol(line.ingredient.packageUnit),
                            packagePrice = line.ingredient.packagePrice
                        )
                        is DraftItem.ProductItem -> line.quantityUsed * line.product.breakdown.unitCost
                    }
                    val qtyUnitText = when (line) {
                        is DraftItem.IngredientItem -> "${PricingCalculator.formatQuantity(line.quantityUsed)} ${line.unitUsed.symbol}"
                        is DraftItem.ProductItem -> "${PricingCalculator.formatQuantity(line.quantityUsed)} un"
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$qtyUnitText  •  ${PricingCalculator.formatBrl(cost)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { draftLines.removeAt(index) }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remover item")
                            }
                        }
                    }
                }
            }

            // Cooking gas & oven temperature calculation above Production & Packaging
            item {
                GasCalculationEditorCard(
                    selectedCylinder = selectedCylinder,
                    onCylinderChange = { selectedCylinder = it },
                    cylinderPriceText = cylinderPriceText,
                    onCylinderPriceChange = { cylinderPriceText = it },
                    gasMinutesText = gasMinutesText,
                    onGasMinutesChange = { gasMinutesText = it },
                    ovenTempText = ovenTempText,
                    onOvenTempChange = { ovenTempText = it },
                    baseGramsAt180 = baseGramsAt180
                )
            }

            // Production & Packaging
            item {
                Text("Produção e Embalagem", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = prepMinutesText,
                        onValueChange = { prepMinutesText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Tempo de mão de obra (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_labor_minutes_input")
                    )
                    OutlinedTextField(
                        value = packagingCostText,
                        onValueChange = { packagingCostText = it },
                        label = { Text("Embalagem (R$)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_packaging_input")
                    )
                }
            }

            // Margins and Fees with tappable percentage values
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column {
                            Text("Margens e Taxas", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Toque no valor em % para digitar a porcentagem exata",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        EditablePercentSlider(
                            label = "Perda / desperdício (sobras na tigela, queima)",
                            value = wastePercent,
                            sliderRange = 0f..30f,
                            maxTypedValue = 100.0,
                            onValueChange = { wastePercent = (it * 10).roundToInt() / 10.0 },
                            sliderTestTag = "waste_slider"
                        )
                        EditablePercentSlider(
                            label = "Custos indiretos (luz, água, extras)",
                            value = overheadPercent,
                            sliderRange = 0f..50f,
                            maxTypedValue = 200.0,
                            onValueChange = { overheadPercent = (it * 10).roundToInt() / 10.0 },
                            sliderTestTag = "overhead_slider"
                        )
                        EditablePercentSlider(
                            label = "Markup / Lucro sobre custo",
                            value = profitMarkupPercent,
                            sliderRange = 10f..250f,
                            maxTypedValue = 500.0,
                            onValueChange = { profitMarkupPercent = (it * 10).roundToInt() / 10.0 },
                            sliderTestTag = "markup_slider"
                        )
                        EditablePercentSlider(
                            label = "Taxa maquininha / delivery",
                            value = cardFeePercent,
                            sliderRange = 0f..30f,
                            maxTypedValue = 50.0,
                            onValueChange = { cardFeePercent = (it * 100).roundToInt() / 100.0 },
                            sliderTestTag = "fee_slider"
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observações da ficha técnica") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showItemPicker) {
        PickIngredientOrProductDialog(
            allIngredients = allIngredients,
            allProducts = availableSubProducts,
            onDismiss = { showItemPicker = false },
            onSelectIngredient = { ing, qty, unit ->
                draftLines.add(DraftItem.IngredientItem(ing, qty, unit))
                showItemPicker = false
            },
            onSelectProduct = { prod, qty ->
                draftLines.add(DraftItem.ProductItem(prod, qty))
                showItemPicker = false
            },
            onOpenCreateNewIngredient = {
                showItemPicker = false
                showQuickIngredientDialog = true
            }
        )
    }

    if (showQuickIngredientDialog) {
        IngredientFormDialog(
            initial = null,
            categories = settings.ingredientCategories,
            onManageCategories = { showIngredientCategoryManager = true },
            onDismiss = { showQuickIngredientDialog = false },
            onConfirm = { ingName, ingCat, packQty, packUnit, packPrice ->
                onQuickAddIngredient(ingName, ingCat, packQty, packUnit, packPrice)
                showQuickIngredientDialog = false
            }
        )
    }

    if (showProductCategoryManager) {
        ManageCategoriesDialog(
            title = "Categorias de Produtos",
            categories = settings.productCategories,
            onAddCategory = { newCat ->
                onAddProductCategory(newCat)
                category = newCat.trim()
            },
            onRenameCategory = { oldName, newName ->
                if (category == oldName) category = newName.trim()
                onRenameProductCategory(oldName, newName)
            },
            onDeleteCategory = { removed ->
                onDeleteProductCategory(removed)
                if (category == removed) {
                    category = settings.productCategories.firstOrNull { it != removed } ?: category
                }
            },
            onDismiss = { showProductCategoryManager = false }
        )
    }

    if (showIngredientCategoryManager) {
        ManageCategoriesDialog(
            title = "Categorias de Insumos",
            categories = settings.ingredientCategories,
            onAddCategory = onAddIngredientCategory,
            onRenameCategory = onRenameIngredientCategory,
            onDeleteCategory = onDeleteIngredientCategory,
            onDismiss = { showIngredientCategoryManager = false }
        )
    }
}

@Composable
private fun PickIngredientOrProductDialog(
    allIngredients: List<CloudIngredient>,
    allProducts: List<PricedRecipe>,
    onDismiss: () -> Unit,
    onSelectIngredient: (CloudIngredient, Double, MeasurementUnit) -> Unit,
    onSelectProduct: (PricedRecipe, Double) -> Unit,
    onOpenCreateNewIngredient: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Insumo, 1 = Produto
    var selectedIngredient by remember { mutableStateOf(allIngredients.firstOrNull()) }
    var selectedProduct by remember { mutableStateOf(allProducts.firstOrNull()) }
    var qtyText by remember { mutableStateOf("100") }
    var selectedUnit by remember(selectedIngredient) {
        mutableStateOf(
            selectedIngredient?.let {
                when (MeasurementUnit.fromSymbol(it.packageUnit)) {
                    MeasurementUnit.KILOGRAMS -> MeasurementUnit.GRAMS
                    MeasurementUnit.LITERS -> MeasurementUnit.MILLILITERS
                    else -> MeasurementUnit.fromSymbol(it.packageUnit)
                }
            } ?: MeasurementUnit.GRAMS
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar à Ficha") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == 0,
                        onClick = {
                            mode = 0
                            qtyText = "100"
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("pick_tab_ingredient")
                    ) {
                        Text("Insumo")
                    }
                    SegmentedButton(
                        selected = mode == 1,
                        onClick = {
                            mode = 1
                            qtyText = "1"
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("pick_tab_product")
                    ) {
                        Text("Produto (${allProducts.size})")
                    }
                }

                if (mode == 0) {
                    if (allIngredients.isEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Você ainda não tem insumos cadastrados no catálogo.")
                            OutlinedButton(
                                onClick = onOpenCreateNewIngredient,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Cadastrar primeiro insumo")
                            }
                        }
                    } else {
                        LazyColumn(modifier = Modifier.height(140.dp)) {
                            items(allIngredients, key = { it.id }) { ing ->
                                val isSelected = selectedIngredient?.id == ing.id
                                Surface(
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clickable {
                                            selectedIngredient = ing
                                            val packUnit = MeasurementUnit.fromSymbol(ing.packageUnit)
                                            selectedUnit = when (packUnit) {
                                                MeasurementUnit.KILOGRAMS -> MeasurementUnit.GRAMS
                                                MeasurementUnit.LITERS -> MeasurementUnit.MILLILITERS
                                                else -> packUnit
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            ing.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            PricingCalculator.formatBrl(ing.packagePrice),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Quantidade usada") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        val compatibleUnits = selectedIngredient?.let {
                            MeasurementUnit.fromSymbol(it.packageUnit).compatibleUnits()
                        } ?: listOf(MeasurementUnit.GRAMS)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            compatibleUnits.forEach { u ->
                                FilterChip(
                                    selected = selectedUnit == u,
                                    onClick = { selectedUnit = u },
                                    label = { Text(u.symbol) }
                                )
                            }
                        }
                    }
                } else {
                    if (allProducts.isEmpty()) {
                        Text(
                            text = "Nenhum outro produto cadastrado ainda para usar como base.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(150.dp)) {
                            items(allProducts, key = { it.recipe.id }) { prod ->
                                val isSelected = selectedProduct?.recipe?.id == prod.recipe.id
                                Surface(
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clickable { selectedProduct = prod }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(prod.recipe.name, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                "Custo: ${PricingCalculator.formatBrl(prod.breakdown.unitCost)} / ${prod.breakdown.yieldUnit}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Quantidade (unid.)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            val canConfirm = (mode == 0 && selectedIngredient != null) || (mode == 1 && selectedProduct != null)
            if (canConfirm) {
                Button(
                    onClick = {
                        val qty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                        if (qty > 0.0) {
                            if (mode == 0) {
                                onSelectIngredient(selectedIngredient!!, qty, selectedUnit)
                            } else {
                                onSelectProduct(selectedProduct!!, qty)
                            }
                        }
                    },
                    modifier = Modifier.testTag("pick_item_confirm_btn")
                ) {
                    Text("Adicionar")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Fechar")
            }
        }
    )
}
