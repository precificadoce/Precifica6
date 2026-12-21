package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.ParsedRecipeDraft
import com.example.data.ai.ParsedRecipeIngredientDraft
import com.example.data.preferences.BusinessSettings
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudRecipe
import com.example.data.remote.CloudRecipeItem
import com.example.domain.GasCylinderType
import com.example.domain.GasUsageMode
import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import com.example.domain.RecipeSection
import com.example.ui.components.EditablePercentSlider
import com.example.ui.components.GasCalculationEditorCard
import com.example.ui.components.ManageCategoriesDialog
import com.example.ui.components.MoneyText
import com.example.ui.components.ProductPhotoPickerSection
import com.example.ui.components.RecipeAiImportDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.PricedRecipe
import com.example.viewmodel.RecipeAiUiState
import kotlin.math.roundToInt

private sealed class DraftItem {
    abstract val quantityUsed: Double
    abstract val section: RecipeSection

    data class IngredientItem(
        val ingredient: CloudIngredient,
        override val quantityUsed: Double,
        val unitUsed: MeasurementUnit,
        override val section: RecipeSection = RecipeSection.GERAL
    ) : DraftItem()

    data class ProductItem(
        val product: PricedRecipe,
        override val quantityUsed: Double,
        override val section: RecipeSection = RecipeSection.GERAL
    ) : DraftItem()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeEditorScreen(
    existingRecipe: PricedRecipe?,
    duplicateSource: PricedRecipe? = null,
    allIngredients: List<CloudIngredient>,
    allProducts: List<PricedRecipe>,
    settings: BusinessSettings,
    recipeAiState: RecipeAiUiState = RecipeAiUiState.Idle,
    onAnalyzeRecipeWithAi: (String, Bitmap?) -> Unit = { _, _ -> },
    onApplyRecipeAiDraft: (
        ParsedRecipeDraft,
        List<ParsedRecipeIngredientDraft>,
        (ParsedRecipeDraft, List<Pair<ParsedRecipeIngredientDraft, CloudIngredient>>) -> Unit
    ) -> Unit = { _, _, _ -> },
    onResetRecipeAi: () -> Unit = {},
    onSave: (CloudRecipe, List<CloudRecipeItem>, GasCylinderType, Double, Double) -> Unit,
    onSaveIngredient: (String, String, String, String, String, Double, String, Double) -> Unit,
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
    var gasUsageMode by remember(templateKey) {
        mutableStateOf(GasUsageMode.fromCode(sourceTemplate?.recipe?.gasUsageMode))
    }
    var useGas by remember(templateKey) {
        val r = sourceTemplate?.recipe
        val hasGas = if (r == null) {
            false
        } else {
            when (GasUsageMode.fromCode(r.gasUsageMode)) {
                GasUsageMode.OVEN_ONLY -> r.gasMinutes > 0
                GasUsageMode.STOVE_ONLY -> r.stoveGasMinutes > 0
                GasUsageMode.BOTH -> r.gasMinutes > 0 || r.stoveGasMinutes > 0
            }
        }
        mutableStateOf(hasGas)
    }
    var gasMinutesText by remember(templateKey) {
        mutableStateOf((sourceTemplate?.recipe?.gasMinutes ?: 0).toString())
    }
    var ovenTempText by remember(templateKey, settings.defaultOvenTempCelsius) {
        mutableStateOf((sourceTemplate?.recipe?.ovenTempCelsius ?: settings.defaultOvenTempCelsius).toString())
    }
    var stoveMinutesText by remember(templateKey) {
        mutableStateOf((sourceTemplate?.recipe?.stoveGasMinutes ?: 0).toString())
    }
    var stoveGramsPer30MinText by remember(templateKey) {
        mutableStateOf(
            PricingCalculator.formatQuantity(sourceTemplate?.recipe?.stoveGramsPer30Min ?: 100.0)
        )
    }
    var massaMultiplier by remember(templateKey) {
        mutableDoubleStateOf(sourceTemplate?.recipe?.massaMultiplier?.coerceIn(0.1, 100.0) ?: 1.0)
    }
    var recheioMultiplier by remember(templateKey) {
        mutableDoubleStateOf(sourceTemplate?.recipe?.recheioMultiplier?.coerceIn(0.1, 100.0) ?: 1.0)
    }
    var coberturaMultiplier by remember(templateKey) {
        mutableDoubleStateOf(sourceTemplate?.recipe?.coberturaMultiplier?.coerceIn(0.1, 100.0) ?: 1.0)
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
                        add(DraftItem.ProductItem(prod, line.quantityUsed, line.section))
                    }
                } else {
                    val entity = allIngredients.firstOrNull { it.id == line.ingredientId }
                    if (entity != null) {
                        add(DraftItem.IngredientItem(entity, line.quantityUsed, line.unitUsed, line.section))
                    }
                }
            }
        }
    }

    // Keep draftLines synced whenever catalog ingredients are edited or updated via Firestore
    LaunchedEffect(allIngredients) {
        val byId = allIngredients.associateBy { it.id }
        for (i in draftLines.indices) {
            val item = draftLines[i]
            if (item is DraftItem.IngredientItem) {
                val updated = byId[item.ingredient.id]
                if (updated != null && updated != item.ingredient) {
                    draftLines[i] = item.copy(ingredient = updated)
                }
            }
        }
    }

    var showItemPicker by remember { mutableStateOf(false) }
    var showRecipeAiDialog by remember { mutableStateOf(false) }
    var pickerInitialSection by remember { mutableStateOf(RecipeSection.MASSA) }
    var reopenPickerAfterQuickCreate by remember { mutableStateOf(false) }
    var pendingCreatedIngredientName by remember { mutableStateOf<String?>(null) }

    var showQuickIngredientDialog by remember { mutableStateOf(false) }
    var editingCatalogIngredient by remember { mutableStateOf<CloudIngredient?>(null) }
    var editingLineIndex by remember { mutableStateOf<Int?>(null) }
    var editingMultiplierSection by remember { mutableStateOf<RecipeSection?>(null) }

    var showMarginSliders by remember { mutableStateOf(false) }
    var editingMarginType by remember { mutableStateOf<Int?>(null) } // 0=waste,1=overhead,2=markup,3=fee

    var showProductCategoryManager by remember { mutableStateOf(false) }
    var showIngredientCategoryManager by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val availableSubProducts = remember(allProducts, existingRecipe?.recipe?.id) {
        allProducts.filter { it.recipe.id != existingRecipe?.recipe?.id }
    }

    fun multiplierFor(section: RecipeSection): Double = when (section) {
        RecipeSection.MASSA -> massaMultiplier
        RecipeSection.RECHEIO -> recheioMultiplier
        RecipeSection.COBERTURA -> coberturaMultiplier
        RecipeSection.GERAL -> 1.0
    }

    fun lineBaseCost(line: DraftItem): Double = when (line) {
        is DraftItem.IngredientItem -> PricingCalculator.calculateIngredientLineCost(
            quantityUsed = line.quantityUsed,
            unitUsed = line.unitUsed,
            packageQuantity = line.ingredient.packageQuantity,
            packageUnit = MeasurementUnit.fromSymbol(line.ingredient.packageUnit),
            packagePrice = line.ingredient.packagePrice
        )
        is DraftItem.ProductItem -> line.quantityUsed * line.product.breakdown.unitCost
    }

    val parsedYield = yieldQuantityText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val parsedMinutes = prepMinutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedPackaging = packagingCostText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedCylinderPrice = cylinderPriceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedGasMinutes = gasMinutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedOvenTemp = ovenTempText.toIntOrNull()?.coerceIn(100, 320) ?: 180
    val parsedStoveMinutes = stoveMinutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedStoveGrams = stoveGramsPer30MinText.replace(',', '.').toDoubleOrNull()?.coerceIn(20.0, 600.0) ?: 100.0

    val massaBaseCost = draftLines.filter { it.section == RecipeSection.MASSA }.sumOf { lineBaseCost(it) }
    val recheioBaseCost = draftLines.filter { it.section == RecipeSection.RECHEIO }.sumOf { lineBaseCost(it) }
    val coberturaBaseCost = draftLines.filter { it.section == RecipeSection.COBERTURA }.sumOf { lineBaseCost(it) }
    val geralBaseCost = draftLines.filter { it.section == RecipeSection.GERAL }.sumOf { lineBaseCost(it) }

    val massaTotalCost = massaBaseCost * massaMultiplier
    val recheioTotalCost = recheioBaseCost * recheioMultiplier
    val coberturaTotalCost = coberturaBaseCost * coberturaMultiplier
    val ingredientsCost = massaTotalCost + recheioTotalCost + coberturaTotalCost + geralBaseCost

    val combinedGasEstimate = PricingCalculator.calculateCombinedGasConsumption(
        cylinderPrice = parsedCylinderPrice,
        cylinderType = selectedCylinder,
        mode = gasUsageMode,
        ovenTempCelsius = parsedOvenTemp,
        ovenMinutes = if (useGas) parsedGasMinutes else 0,
        baseOvenGramsPer30MinAt180 = baseGramsAt180,
        stoveMinutes = if (useGas) parsedStoveMinutes else 0,
        stoveGramsPer30Min = parsedStoveGrams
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
        wastePercent = wastePercent,
        combinedGasEstimate = combinedGasEstimate,
        massaMultiplier = massaMultiplier,
        recheioMultiplier = recheioMultiplier,
        coberturaMultiplier = coberturaMultiplier,
        massaCost = massaTotalCost,
        recheioCost = recheioTotalCost,
        coberturaCost = coberturaTotalCost,
        geralCost = geralBaseCost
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
                                    gasMinutes = if (useGas) parsedGasMinutes else 0,
                                    ovenTempCelsius = parsedOvenTemp,
                                    gasUsageMode = gasUsageMode.code,
                                    stoveGasMinutes = if (useGas) parsedStoveMinutes else 0,
                                    stoveGramsPer30Min = parsedStoveGrams,
                                    massaMultiplier = massaMultiplier,
                                    recheioMultiplier = recheioMultiplier,
                                    coberturaMultiplier = coberturaMultiplier,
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
                                            gasMinutes = 0,
                                            section = line.section.code
                                        )
                                        is DraftItem.ProductItem -> CloudRecipeItem(
                                            recipeId = currentId,
                                            itemType = CloudRecipeItem.TYPE_PRODUCT,
                                            ingredientId = null,
                                            subRecipeId = line.product.recipe.id,
                                            quantityUsed = line.quantityUsed,
                                            unitUsed = MeasurementUnit.UNITS.symbol,
                                            gasMinutes = 0,
                                            section = line.section.code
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

            item {
                ProductPhotoPickerSection(
                    photoPath = photoPath,
                    onPhotoChanged = { photoPath = it }
                )
            }

            item {
                FilledTonalButton(
                    onClick = {
                        onResetRecipeAi()
                        showRecipeAiDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("editor_ai_import_btn")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Montar Ficha Técnica com IA (Texto ou Foto)")
                }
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

            // Ingredients & Sub-products Section Header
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
                            onClick = {
                                editingCatalogIngredient = null
                                reopenPickerAfterQuickCreate = false
                                showQuickIngredientDialog = true
                            },
                            modifier = Modifier.testTag("editor_quick_add_ingredient_btn")
                        ) {
                            Text("+ Criar Insumo")
                        }
                        Button(
                            onClick = {
                                pickerInitialSection = RecipeSection.MASSA
                                showItemPicker = true
                            },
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

            // Subdivisions Multipliers Card (Massa, Recheio, Cobertura)
            item {
                SubdivisionMultipliersCard(
                    massaMultiplier = massaMultiplier,
                    recheioMultiplier = recheioMultiplier,
                    coberturaMultiplier = coberturaMultiplier,
                    massaBaseCost = massaBaseCost,
                    recheioBaseCost = recheioBaseCost,
                    coberturaBaseCost = coberturaBaseCost,
                    onChangeMultiplier = { sec, newVal ->
                        val clamped = newVal.coerceIn(0.1, 100.0)
                        when (sec) {
                            RecipeSection.MASSA -> massaMultiplier = clamped
                            RecipeSection.RECHEIO -> recheioMultiplier = clamped
                            RecipeSection.COBERTURA -> coberturaMultiplier = clamped
                            RecipeSection.GERAL -> Unit
                        }
                    },
                    onOpenExactMultiplier = { sec -> editingMultiplierSection = sec }
                )
            }

            if (draftLines.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Nenhum ingrediente ou produto adicionado ainda. Toque em \"Adicionar\" para escolher insumos e separar por Massa, Recheio ou Cobertura.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                val orderedSections = listOf(
                    RecipeSection.MASSA,
                    RecipeSection.RECHEIO,
                    RecipeSection.COBERTURA,
                    RecipeSection.GERAL
                )

                orderedSections.forEach { section ->
                    val indexedLines = draftLines.mapIndexedNotNull { idx, item ->
                        if (item.section == section) idx to item else null
                    }
                    if (indexedLines.isNotEmpty() || section != RecipeSection.GERAL) {
                        val mult = multiplierFor(section)
                        val secTotal = indexedLines.sumOf { lineBaseCost(it.second) } * mult
                        item(key = "section_header_${section.code}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${section.label} (${indexedLines.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (section != RecipeSection.GERAL) {
                                        Surface(
                                            color = if (mult != 1.0) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { editingMultiplierSection = section }
                                        ) {
                                            Text(
                                                text = "${PricingCalculator.formatQuantity(mult)}x",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (mult != 1.0) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = PricingCalculator.formatBrl(secTotal),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        pickerInitialSection = section
                                        showItemPicker = true
                                    },
                                    modifier = Modifier.testTag("add_to_section_${section.code}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(section.label)
                                }
                            }
                        }

                        if (indexedLines.isEmpty()) {
                            item(key = "section_empty_${section.code}") {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable {
                                            pickerInitialSection = section
                                            showItemPicker = true
                                        }
                                ) {
                                    Text(
                                        text = "Toque para adicionar itens em ${section.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        } else {
                            items(indexedLines, key = { (idx, _) -> "draft_${section.code}_$idx" }) { (index, line) ->
                                val title = when (line) {
                                    is DraftItem.IngredientItem -> line.ingredient.name
                                    is DraftItem.ProductItem -> "${line.product.recipe.name} (Produto)"
                                }
                                val baseCost = lineBaseCost(line)
                                val effectiveCost = baseCost * mult
                                val qtyUnitText = when (line) {
                                    is DraftItem.IngredientItem -> "${PricingCalculator.formatQuantity(line.quantityUsed)} ${line.unitUsed.symbol}"
                                    is DraftItem.ProductItem -> "${PricingCalculator.formatQuantity(line.quantityUsed)} un"
                                }
                                val costText = if (mult != 1.0) {
                                    "${PricingCalculator.formatBrl(baseCost)} × ${PricingCalculator.formatQuantity(mult)} = ${PricingCalculator.formatBrl(effectiveCost)}"
                                } else {
                                    PricingCalculator.formatBrl(baseCost)
                                }

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { editingLineIndex = index }
                                        .testTag("draft_line_$index")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                                                text = "$qtyUnitText  •  $costText",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (line is DraftItem.IngredientItem) {
                                                Text(
                                                    text = "Emb: ${PricingCalculator.formatQuantity(line.ingredient.packageQuantity)} ${line.ingredient.packageUnit} (${PricingCalculator.formatBrl(line.ingredient.packagePrice)})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { editingLineIndex = index },
                                                modifier = Modifier.testTag("edit_draft_line_$index")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = "Editar insumo ou quantidade",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(
                                                onClick = { draftLines.removeAt(index) },
                                                modifier = Modifier.testTag("delete_draft_line_$index")
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remover item")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Cooking gas: Forno (Massa) vs Fogão (Recheio e Cobertura)
            item {
                GasCalculationEditorCard(
                    useGas = useGas,
                    onUseGasChange = { useGas = it },
                    selectedCylinder = selectedCylinder,
                    onCylinderChange = { selectedCylinder = it },
                    cylinderPriceText = cylinderPriceText,
                    onCylinderPriceChange = { cylinderPriceText = it },
                    gasUsageMode = gasUsageMode,
                    onGasUsageModeChange = { gasUsageMode = it },
                    gasMinutesText = gasMinutesText,
                    onGasMinutesChange = { gasMinutesText = it },
                    ovenTempText = ovenTempText,
                    onOvenTempChange = { ovenTempText = it },
                    stoveMinutesText = stoveMinutesText,
                    onStoveMinutesChange = { stoveMinutesText = it },
                    stoveGramsPer30MinText = stoveGramsPer30MinText,
                    onStoveGramsPer30MinChange = { stoveGramsPer30MinText = it },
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

            // Compact & Comparable Margins and Fees
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Margens e Taxas", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Toque em qualquer card para editar e comparar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { showMarginSliders = !showMarginSliders },
                                modifier = Modifier.testTag("toggle_margin_sliders_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (showMarginSliders) "Recolher" else "Barras")
                            }
                        }

                        // Compact 2x2 Comparison Grid
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CompactMarginTile(
                                    label = "Perda / Desp.",
                                    percentValue = wastePercent,
                                    impactAmount = liveBreakdown.wasteCost,
                                    subtitle = "Sobre insumos",
                                    onClick = { editingMarginType = 0 },
                                    testTag = "compact_waste_tile",
                                    modifier = Modifier.weight(1f)
                                )
                                CompactMarginTile(
                                    label = "Custos Indiretos",
                                    percentValue = overheadPercent,
                                    impactAmount = liveBreakdown.overheadCost,
                                    subtitle = "Luz, água, extras",
                                    onClick = { editingMarginType = 1 },
                                    testTag = "compact_overhead_tile",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CompactMarginTile(
                                    label = "Markup / Lucro",
                                    percentValue = profitMarkupPercent,
                                    impactAmount = liveBreakdown.desiredProfit,
                                    subtitle = "Margem: ${PricingCalculator.formatPercent(liveBreakdown.realMarginOnSalePercent)}",
                                    highlightPrimary = true,
                                    onClick = { editingMarginType = 2 },
                                    testTag = "compact_markup_tile",
                                    modifier = Modifier.weight(1f)
                                )
                                CompactMarginTile(
                                    label = "Taxa Cartão / App",
                                    percentValue = cardFeePercent,
                                    impactAmount = liveBreakdown.cardFeeCost,
                                    subtitle = "Sobre venda final",
                                    onClick = { editingMarginType = 3 },
                                    testTag = "compact_fee_tile",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showMarginSliders) {
                            Column(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                HorizontalDivider(modifier = Modifier.padding(bottom = 4.dp))
                                EditablePercentSlider(
                                    label = "Perda / desperdício",
                                    value = wastePercent,
                                    sliderRange = 0f..30f,
                                    maxTypedValue = 100.0,
                                    onValueChange = { wastePercent = (it * 10).roundToInt() / 10.0 },
                                    sliderTestTag = "waste_slider"
                                )
                                EditablePercentSlider(
                                    label = "Custos indiretos",
                                    value = overheadPercent,
                                    sliderRange = 0f..50f,
                                    maxTypedValue = 200.0,
                                    onValueChange = { overheadPercent = (it * 10).roundToInt() / 10.0 },
                                    sliderTestTag = "overhead_slider"
                                )
                                EditablePercentSlider(
                                    label = "Markup / Lucro",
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
            initialSection = pickerInitialSection,
            initialSearchQuery = pendingCreatedIngredientName.orEmpty(),
            onDismiss = {
                pendingCreatedIngredientName = null
                showItemPicker = false
            },
            onSelectIngredient = { ing, qty, unit, sec ->
                draftLines.add(DraftItem.IngredientItem(ing, qty, unit, sec))
                pendingCreatedIngredientName = null
                showItemPicker = false
            },
            onSelectProduct = { prod, qty, sec ->
                draftLines.add(DraftItem.ProductItem(prod, qty, sec))
                pendingCreatedIngredientName = null
                showItemPicker = false
            },
            onOpenCreateNewIngredient = { currentSection ->
                pickerInitialSection = currentSection
                editingCatalogIngredient = null
                reopenPickerAfterQuickCreate = true
                showItemPicker = false
                showQuickIngredientDialog = true
            }
        )
    }

    if (showQuickIngredientDialog) {
        val editingIng = editingCatalogIngredient
        IngredientFormDialog(
            initial = editingIng,
            categories = settings.ingredientCategories,
            onManageCategories = { showIngredientCategoryManager = true },
            onDismiss = {
                showQuickIngredientDialog = false
                editingCatalogIngredient = null
                if (reopenPickerAfterQuickCreate) {
                    reopenPickerAfterQuickCreate = false
                    showItemPicker = true
                }
            },
            onConfirm = { ingName, ingCat, ingBrand, ingLocation, packQty, packUnit, packPrice ->
                val targetId = editingIng?.id.orEmpty()
                onSaveIngredient(targetId, ingName, ingCat, ingBrand, ingLocation, packQty, packUnit, packPrice)
                if (targetId.isNotBlank()) {
                    // Optimistically update draft lines immediately while Firestore snapshot refreshes
                    for (i in draftLines.indices) {
                        val line = draftLines[i]
                        if (line is DraftItem.IngredientItem && line.ingredient.id == targetId) {
                            draftLines[i] = line.copy(
                                ingredient = line.ingredient.copy(
                                    name = ingName,
                                    category = ingCat,
                                    brand = ingBrand,
                                    purchaseLocation = ingLocation,
                                    packageQuantity = packQty,
                                    packageUnit = packUnit,
                                    packagePrice = packPrice
                                )
                            )
                        }
                    }
                } else if (reopenPickerAfterQuickCreate) {
                    pendingCreatedIngredientName = ingName
                }
                showQuickIngredientDialog = false
                editingCatalogIngredient = null
                if (reopenPickerAfterQuickCreate) {
                    reopenPickerAfterQuickCreate = false
                    showItemPicker = true
                }
            }
        )
    }

    editingLineIndex?.let { idx ->
        val item = draftLines.getOrNull(idx)
        if (item != null) {
            EditRecipeLineDialog(
                item = item,
                onDismiss = { editingLineIndex = null },
                onSaveLine = { newQty, newUnit, newSection ->
                    when (item) {
                        is DraftItem.IngredientItem -> {
                            draftLines[idx] = item.copy(
                                quantityUsed = newQty,
                                unitUsed = newUnit,
                                section = newSection
                            )
                        }
                        is DraftItem.ProductItem -> {
                            draftLines[idx] = item.copy(
                                quantityUsed = newQty,
                                section = newSection
                            )
                        }
                    }
                    editingLineIndex = null
                },
                onEditCatalogIngredient = { ing ->
                    editingLineIndex = null
                    reopenPickerAfterQuickCreate = false
                    editingCatalogIngredient = ing
                    showQuickIngredientDialog = true
                }
            )
        }
    }

    editingMultiplierSection?.let { sec ->
        val currentVal = multiplierFor(sec)
        EditSectionMultiplierDialog(
            section = sec,
            currentMultiplier = currentVal,
            onDismiss = { editingMultiplierSection = null },
            onConfirm = { newVal ->
                val clamped = newVal.coerceIn(0.1, 100.0)
                when (sec) {
                    RecipeSection.MASSA -> massaMultiplier = clamped
                    RecipeSection.RECHEIO -> recheioMultiplier = clamped
                    RecipeSection.COBERTURA -> coberturaMultiplier = clamped
                    RecipeSection.GERAL -> Unit
                }
                editingMultiplierSection = null
            }
        )
    }

    editingMarginType?.let { type ->
        val (title, currentVal, sliderRange, maxVal) = when (type) {
            0 -> Quad("Perda / Desperdício (%)", wastePercent, 0f..30f, 100.0)
            1 -> Quad("Custos Indiretos (%)", overheadPercent, 0f..50f, 200.0)
            2 -> Quad("Markup / Lucro (%)", profitMarkupPercent, 10f..250f, 500.0)
            else -> Quad("Taxa Cartão / App (%)", cardFeePercent, 0f..30f, 50.0)
        }
        val presets = when (type) {
            0 -> listOf(0.0, 3.0, 5.0, 10.0)
            1 -> listOf(10.0, 15.0, 20.0, 25.0)
            2 -> listOf(50.0, 80.0, 100.0, 150.0)
            else -> listOf(0.0, 3.5, 4.99, 12.0)
        }
        EditMarginPercentDialog(
            title = title,
            initialValue = currentVal,
            sliderRange = sliderRange,
            maxValue = maxVal,
            presets = presets,
            onDismiss = { editingMarginType = null },
            onConfirm = { newVal ->
                when (type) {
                    0 -> wastePercent = (newVal * 10).roundToInt() / 10.0
                    1 -> overheadPercent = (newVal * 10).roundToInt() / 10.0
                    2 -> profitMarkupPercent = (newVal * 10).roundToInt() / 10.0
                    else -> cardFeePercent = (newVal * 100).roundToInt() / 100.0
                }
                editingMarginType = null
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

    if (showRecipeAiDialog) {
        RecipeAiImportDialog(
            state = recipeAiState,
            catalogIngredients = allIngredients,
            onAnalyze = onAnalyzeRecipeWithAi,
            onApplyDraft = { draft, selectedItems ->
                onApplyRecipeAiDraft(draft, selectedItems) { parsed, resolvedItems ->
                    if (name.isBlank() || existingRecipe == null) {
                        name = parsed.productName
                    }
                    category = parsed.category
                    yieldQuantityText = PricingCalculator.formatQuantity(parsed.yieldQuantity)
                    yieldUnit = parsed.yieldUnit
                    prepMinutesText = parsed.prepTimeMinutes.toString()
                    gasUsageMode = parsed.gasUsageMode
                    useGas = parsed.ovenMinutes > 0 || parsed.stoveMinutes > 0
                    gasMinutesText = parsed.ovenMinutes.toString()
                    ovenTempText = parsed.ovenTempCelsius.toString()
                    stoveMinutesText = parsed.stoveMinutes.toString()
                    if (parsed.notes.isNotBlank()) {
                        notes = parsed.notes
                    }
                    draftLines.clear()
                    resolvedItems.forEach { (itemDraft, cloudIngredient) ->
                        val packUnit = MeasurementUnit.fromSymbol(cloudIngredient.packageUnit)
                        val safeUnit = if (itemDraft.unitUsed.isCompatibleWith(packUnit)) {
                            itemDraft.unitUsed
                        } else {
                            when (packUnit) {
                                MeasurementUnit.KILOGRAMS -> MeasurementUnit.GRAMS
                                MeasurementUnit.LITERS -> MeasurementUnit.MILLILITERS
                                else -> packUnit
                            }
                        }
                        draftLines.add(
                            DraftItem.IngredientItem(
                                ingredient = cloudIngredient,
                                quantityUsed = itemDraft.quantityUsed,
                                unitUsed = safeUnit,
                                section = itemDraft.section
                            )
                        )
                    }
                    showRecipeAiDialog = false
                }
            },
            onDismiss = {
                onResetRecipeAi()
                showRecipeAiDialog = false
            }
        )
    }
}

private data class Quad(
    val title: String,
    val current: Double,
    val range: ClosedFloatingPointRange<Float>,
    val max: Double
)

@Composable
private fun SubdivisionMultipliersCard(
    massaMultiplier: Double,
    recheioMultiplier: Double,
    coberturaMultiplier: Double,
    massaBaseCost: Double,
    recheioBaseCost: Double,
    coberturaBaseCost: Double,
    onChangeMultiplier: (RecipeSection, Double) -> Unit,
    onOpenExactMultiplier: (RecipeSection) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subdivision_multipliers_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column {
                Text(
                    text = "Subdivisões e Quantidades",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Defina quantas receitas de cada parte você usa (ex: 2x recheio)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubdivisionMultiplierTile(
                    section = RecipeSection.MASSA,
                    multiplier = massaMultiplier,
                    baseCost = massaBaseCost,
                    onDecrement = { onChangeMultiplier(RecipeSection.MASSA, (massaMultiplier - 0.5).coerceAtLeast(0.5)) },
                    onIncrement = { onChangeMultiplier(RecipeSection.MASSA, (massaMultiplier + 0.5).coerceAtMost(50.0)) },
                    onTapValue = { onOpenExactMultiplier(RecipeSection.MASSA) },
                    modifier = Modifier.weight(1f)
                )
                SubdivisionMultiplierTile(
                    section = RecipeSection.RECHEIO,
                    multiplier = recheioMultiplier,
                    baseCost = recheioBaseCost,
                    onDecrement = { onChangeMultiplier(RecipeSection.RECHEIO, (recheioMultiplier - 0.5).coerceAtLeast(0.5)) },
                    onIncrement = { onChangeMultiplier(RecipeSection.RECHEIO, (recheioMultiplier + 0.5).coerceAtMost(50.0)) },
                    onTapValue = { onOpenExactMultiplier(RecipeSection.RECHEIO) },
                    modifier = Modifier.weight(1f)
                )
                SubdivisionMultiplierTile(
                    section = RecipeSection.COBERTURA,
                    multiplier = coberturaMultiplier,
                    baseCost = coberturaBaseCost,
                    onDecrement = { onChangeMultiplier(RecipeSection.COBERTURA, (coberturaMultiplier - 0.5).coerceAtLeast(0.5)) },
                    onIncrement = { onChangeMultiplier(RecipeSection.COBERTURA, (coberturaMultiplier + 0.5).coerceAtMost(50.0)) },
                    onTapValue = { onOpenExactMultiplier(RecipeSection.COBERTURA) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SubdivisionMultiplierTile(
    section: RecipeSection,
    multiplier: Double,
    baseCost: Double,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onTapValue: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.testTag("mult_tile_${section.code}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = section.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("mult_minus_${section.code}")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Diminuir ${section.label}", modifier = Modifier.size(16.dp))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTapValue)
                        .testTag("mult_value_${section.code}")
                ) {
                    Text(
                        text = "${PricingCalculator.formatQuantity(multiplier)}x",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("mult_plus_${section.code}")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Aumentar ${section.label}", modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = PricingCalculator.formatBrl(baseCost * multiplier),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompactMarginTile(
    label: String,
    percentValue: Double,
    impactAmount: Double,
    subtitle: String,
    highlightPrimary: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (highlightPrimary) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Editar $label",
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = PricingCalculator.formatPercent(percentValue),
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = PricingCalculator.formatBrl(impactAmount),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = if (highlightPrimary) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditMarginPercentDialog(
    title: String,
    initialValue: Double,
    sliderRange: ClosedFloatingPointRange<Float>,
    maxValue: Double,
    presets: List<Double>,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var inputText by remember(initialValue) {
        mutableStateOf(
            if (initialValue % 1.0 == 0.0) initialValue.toInt().toString() else initialValue.toString()
        )
    }
    val numericVal = inputText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, maxValue) ?: initialValue

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = kotlin.math.abs(numericVal - preset) < 0.05,
                            onClick = {
                                inputText = if (preset % 1.0 == 0.0) preset.toInt().toString() else preset.toString()
                            },
                            label = { Text(PricingCalculator.formatPercent(preset)) }
                        )
                    }
                }
                Slider(
                    value = numericVal.toFloat().coerceIn(sliderRange.start, sliderRange.endInclusive),
                    onValueChange = {
                        val rounded = (it * 10).roundToInt() / 10.0
                        inputText = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
                    },
                    valueRange = sliderRange
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Porcentagem exata (%)") },
                    suffix = { Text("%") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("margin_dialog_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = inputText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, maxValue)
                    if (parsed != null) onConfirm(parsed) else onDismiss()
                },
                modifier = Modifier.testTag("margin_dialog_confirm")
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditSectionMultiplierDialog(
    section: RecipeSection,
    currentMultiplier: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var inputText by remember(currentMultiplier) {
        mutableStateOf(
            if (currentMultiplier % 1.0 == 0.0) currentMultiplier.toInt().toString() else currentMultiplier.toString()
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quantidade de ${section.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Escolha ou digite quantas vezes esta subdivisão entra no produto (ex: 2 para recheio duplicado, 0.5 para meia receita):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.5, 1.0, 1.5, 2.0, 3.0).forEach { preset ->
                        FilterChip(
                            selected = kotlin.math.abs((inputText.replace(',', '.').toDoubleOrNull() ?: 0.0) - preset) < 0.01,
                            onClick = {
                                inputText = if (preset % 1.0 == 0.0) preset.toInt().toString() else preset.toString()
                            },
                            label = { Text("${PricingCalculator.formatQuantity(preset)}x") }
                        )
                    }
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Multiplicador") },
                    suffix = { Text("x") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("section_multiplier_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = inputText.replace(',', '.').toDoubleOrNull()?.coerceIn(0.1, 100.0)
                    if (parsed != null) onConfirm(parsed) else onDismiss()
                },
                modifier = Modifier.testTag("section_multiplier_confirm")
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditRecipeLineDialog(
    item: DraftItem,
    onDismiss: () -> Unit,
    onSaveLine: (Double, MeasurementUnit, RecipeSection) -> Unit,
    onEditCatalogIngredient: (CloudIngredient) -> Unit
) {
    var qtyText by remember(item) {
        mutableStateOf(PricingCalculator.formatQuantity(item.quantityUsed))
    }
    var selectedUnit by remember(item) {
        mutableStateOf(
            when (item) {
                is DraftItem.IngredientItem -> item.unitUsed
                is DraftItem.ProductItem -> MeasurementUnit.UNITS
            }
        )
    }
    var selectedSection by remember(item) { mutableStateOf(item.section) }

    val itemTitle = when (item) {
        is DraftItem.IngredientItem -> item.ingredient.name
        is DraftItem.ProductItem -> item.product.recipe.name
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Item na Ficha") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = itemTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                Text("Subdivisão", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RecipeSection.entries.forEach { sec ->
                        FilterChip(
                            selected = selectedSection == sec,
                            onClick = { selectedSection = sec },
                            label = { Text(sec.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = {
                        Text(if (item is DraftItem.ProductItem) "Quantidade (unid.)" else "Quantidade usada")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_line_qty_input")
                )

                if (item is DraftItem.IngredientItem) {
                    val compatibleUnits = MeasurementUnit.fromSymbol(item.ingredient.packageUnit).compatibleUnits()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        compatibleUnits.forEach { u ->
                            FilterChip(
                                selected = selectedUnit == u,
                                onClick = { selectedUnit = u },
                                label = { Text(u.symbol) }
                            )
                        }
                    }

                    HorizontalDivider()

                    OutlinedButton(
                        onClick = { onEditCatalogIngredient(item.ingredient) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("edit_catalog_ingredient_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Editar insumo (${PricingCalculator.formatBrl(item.ingredient.packagePrice)})")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    if (qty > 0.0) {
                        onSaveLine(qty, selectedUnit, selectedSection)
                    }
                },
                modifier = Modifier.testTag("edit_line_save_btn")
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickIngredientOrProductDialog(
    allIngredients: List<CloudIngredient>,
    allProducts: List<PricedRecipe>,
    initialSection: RecipeSection,
    initialSearchQuery: String,
    onDismiss: () -> Unit,
    onSelectIngredient: (CloudIngredient, Double, MeasurementUnit, RecipeSection) -> Unit,
    onSelectProduct: (PricedRecipe, Double, RecipeSection) -> Unit,
    onOpenCreateNewIngredient: (RecipeSection) -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Insumo, 1 = Produto
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }

    val filteredIngredients = remember(allIngredients, searchQuery) {
        if (searchQuery.isBlank()) {
            allIngredients
        } else {
            allIngredients.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                    it.category.contains(searchQuery, ignoreCase = true) ||
                    it.brand.contains(searchQuery, ignoreCase = true) ||
                    it.purchaseLocation.contains(searchQuery, ignoreCase = true)
            }
        }
    }
    val filteredProducts = remember(allProducts, searchQuery) {
        if (searchQuery.isBlank()) {
            allProducts
        } else {
            allProducts.filter {
                it.recipe.name.contains(searchQuery, ignoreCase = true) ||
                    it.recipe.category.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    var selectedIngredient by remember(filteredIngredients) {
        mutableStateOf(filteredIngredients.firstOrNull())
    }
    var selectedProduct by remember(filteredProducts) {
        mutableStateOf(filteredProducts.firstOrNull())
    }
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Text("Insumo (${allIngredients.size})")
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

                // Subdivision target selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RecipeSection.primarySections.forEach { sec ->
                        FilterChip(
                            selected = selectedSection == sec,
                            onClick = { selectedSection = sec },
                            label = { Text(sec.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("pick_section_${sec.code}")
                        )
                    }
                }

                // Search Bar inside Adicionar à Ficha
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(if (mode == 0) "Buscar insumo..." else "Buscar produto...")
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpar busca")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_item_search_input")
                )

                if (mode == 0) {
                    // Always-accessible button to add a new ingredient directly from this screen
                    OutlinedButton(
                        onClick = { onOpenCreateNewIngredient(selectedSection) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .testTag("pick_dialog_create_ingredient_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cadastrar novo insumo")
                    }

                    if (filteredIngredients.isEmpty()) {
                        Text(
                            text = if (allIngredients.isEmpty()) {
                                "Você ainda não tem insumos cadastrados no catálogo."
                            } else {
                                "Nenhum insumo encontrado para \"$searchQuery\"."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(135.dp)) {
                            items(filteredIngredients, key = { it.id }) { ing ->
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
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                ing.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val subtitleParts = listOfNotNull(
                                                "${PricingCalculator.formatQuantity(ing.packageQuantity)} ${ing.packageUnit}",
                                                ing.brand.takeIf { it.isNotBlank() },
                                                ing.purchaseLocation.takeIf { it.isNotBlank() }
                                            )
                                            Text(
                                                subtitleParts.joinToString(" • "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_qty_input")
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
                    if (filteredProducts.isEmpty()) {
                        Text(
                            text = if (allProducts.isEmpty()) {
                                "Nenhum outro produto cadastrado ainda para usar como base."
                            } else {
                                "Nenhum produto encontrado para \"$searchQuery\"."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(150.dp)) {
                            items(filteredProducts, key = { it.recipe.id }) { prod ->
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
                                onSelectIngredient(selectedIngredient!!, qty, selectedUnit, selectedSection)
                            } else {
                                onSelectProduct(selectedProduct!!, qty, selectedSection)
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
