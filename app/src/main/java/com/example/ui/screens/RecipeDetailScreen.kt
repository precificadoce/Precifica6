package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.BusinessSettings
import com.example.data.remote.CloudQuoteItem
import com.example.domain.GasUsageMode
import com.example.domain.PricingCalculator
import com.example.domain.RecipeSection
import com.example.ui.components.CostDonutChart
import com.example.ui.components.MoneyText
import com.example.ui.components.ProductPhotoPickerSection
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.PricedRecipe

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(
    pricedRecipe: PricedRecipe?,
    settings: BusinessSettings,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onDuplicate: (String) -> Unit,
    onPhotoChanged: (String?) -> Unit,
    onDelete: (String) -> Unit,
    onCreateQuoteFromProduct: (String, CloudQuoteItem) -> Unit,
    onOpenAiAdvisor: (String) -> Unit = {},
    onOpenNutritionLabel: (PricedRecipe) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (pricedRecipe == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Ficha Técnica") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Produto não encontrado.", style = MaterialTheme.typography.titleMedium)
            }
        }
        return
    }

    val recipe = pricedRecipe.recipe
    val b = pricedRecipe.breakdown
    var simulatedQty by remember(recipe.id) {
        mutableIntStateOf(b.yieldQuantity.toInt().coerceAtLeast(1))
    }

    Scaffold(
        modifier = modifier.testTag("product_detail_screen"),
        topBar = {
            TopAppBar(
                title = { Text("Ficha Técnica", maxLines = 1) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            onOpenAiAdvisor(
                                "Analise o custo (${PricingCalculator.formatBrl(b.unitCost)}), a margem sobre a venda (${PricingCalculator.formatPercent(b.realMarginOnSalePercent)}) e o preço sugerido (${PricingCalculator.formatBrl(b.suggestedUnitPrice)}) do produto '${recipe.name}' e dê sugestões práticas de melhoria."
                            )
                        },
                        modifier = Modifier.testTag("detail_ai_advisor_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Analisar produto com IA")
                    }
                    IconButton(
                        onClick = {
                            MediaAndPrintHelper.printProductSheet(
                                context = context,
                                priced = pricedRecipe,
                                businessName = settings.businessName
                            )
                        },
                        modifier = Modifier.testTag("detail_print_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Imprimir ficha técnica")
                    }
                    IconButton(
                        onClick = { onDuplicate(recipe.id) },
                        modifier = Modifier.testTag("detail_duplicate_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicar produto")
                    }
                    IconButton(
                        onClick = { onEdit(recipe.id) },
                        modifier = Modifier.testTag("detail_edit_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar produto")
                    }
                    IconButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.testTag("detail_delete_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Excluir produto")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Photo picker & camera first at the top of Ficha Técnica
            item {
                ProductPhotoPickerSection(
                    photoPath = recipe.photoPath,
                    onPhotoChanged = onPhotoChanged
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = recipe.category.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                        Text(
                            text = recipe.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        val singularUnit = PricingCalculator.singularizeYieldUnit(b.yieldUnit)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "Preço Sugerido por $singularUnit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                                MoneyText(
                                    amount = b.suggestedUnitPrice,
                                    fontSize = 28.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Lucro por $singularUnit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                MoneyText(
                                    amount = b.profitPerUnit,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
            }

            // Print Ficha & Nutrition Label buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            MediaAndPrintHelper.printProductSheet(
                                context = context,
                                priced = pricedRecipe,
                                businessName = settings.businessName
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("print_sheet_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Imprimir Ficha / Salvar PDF")
                    }
                    FilledTonalButton(
                        onClick = { onOpenNutritionLabel(pricedRecipe) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_nutrition_label_button")
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Tabela Nutricional / Etiqueta")
                    }
                }
            }

            // Donut Breakdown
            item {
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
                        Text(
                            text = "Composição do Preço (Lote: ${PricingCalculator.formatYieldDisplay(b.yieldQuantity, b.yieldUnit)})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        CostDonutChart(breakdown = b)
                        HorizontalDivider()
                        BreakdownLine("Ingredientes / Produtos", b.ingredientsCost)
                        if (b.wasteCost > 0.0) {
                            BreakdownLine(
                                label = "Perda / Desperdício (${PricingCalculator.formatPercent(b.wastePercent)})",
                                amount = b.wasteCost
                            )
                        }
                        if (b.totalGasMinutes == 0 && b.gasCost <= 0.0) {
                            BreakdownLine(
                                label = "Gás (não utilizado)",
                                amount = 0.0
                            )
                        } else {
                            when (b.gasUsageMode) {
                                GasUsageMode.BOTH -> {
                                    BreakdownLine(
                                        label = "Gás Forno (${b.ovenGasMinutes} min · ${b.ovenTempCelsius}°C · ~${PricingCalculator.formatQuantity(b.ovenGasGrams)}g)",
                                        amount = b.ovenGasCost
                                    )
                                    BreakdownLine(
                                        label = "Gás Fogão (${b.stoveGasMinutes} min · ~${PricingCalculator.formatQuantity(b.stoveGasGrams)}g)",
                                        amount = b.stoveGasCost
                                    )
                                }
                                GasUsageMode.STOVE_ONLY -> {
                                    BreakdownLine(
                                        label = "Gás Fogão (${b.stoveGasMinutes} min · ~${PricingCalculator.formatQuantity(b.stoveGasGrams)}g)",
                                        amount = b.gasCost
                                    )
                                }
                                GasUsageMode.OVEN_ONLY -> {
                                    BreakdownLine(
                                        label = "Gás Forno (${b.totalGasMinutes} min · ${b.ovenTempCelsius}°C · ~${PricingCalculator.formatQuantity(b.gasGramsConsumed)}g)",
                                        amount = b.gasCost
                                    )
                                }
                            }
                        }
                        BreakdownLine("Custos Indiretos (${PricingCalculator.formatPercent(recipe.overheadPercent)})", b.overheadCost)
                        BreakdownLine("Mão de Obra (${recipe.prepTimeMinutes} min)", b.laborCost)
                        BreakdownLine("Embalagem do Lote", b.packagingCost)
                        BreakdownLine(
                            label = "Custo Total de Produção",
                            amount = b.totalBatchCost,
                            isBold = true
                        )
                        BreakdownLine(
                            label = "Lucro Líquido (Markup ${PricingCalculator.formatPercent(recipe.profitMarkupPercent)})",
                            amount = b.desiredProfit,
                            valueColor = MaterialTheme.colorScheme.tertiary,
                            isBold = true
                        )
                        if (b.cardFeeCost > 0.0) {
                            BreakdownLine(
                                label = "Taxa Maquininha/App (${PricingCalculator.formatPercent(recipe.cardFeePercent)})",
                                amount = b.cardFeeCost
                            )
                        }
                        BreakdownLine(
                            label = "Preço Final de Venda (Lote)",
                            amount = b.finalSellingTotal,
                            valueColor = MaterialTheme.colorScheme.primary,
                            isBold = true
                        )
                    }
                }
            }

            // Order Quantity Simulator
            item {
                val simCost = b.unitCost * simulatedQty
                val simPrice = b.suggestedUnitPrice * simulatedQty
                val simProfit = b.profitPerUnit * simulatedQty

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Simulador de Encomenda",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Quantidade (${b.yieldUnit}):",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (simulatedQty > 1) simulatedQty -= 1 },
                                    modifier = Modifier.testTag("sim_minus_btn")
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Diminuir quantidade")
                                }
                                Text(
                                    text = simulatedQty.toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                IconButton(
                                    onClick = { simulatedQty += 1 },
                                    modifier = Modifier.testTag("sim_plus_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Aumentar quantidade")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Custo", style = MaterialTheme.typography.labelSmall)
                                MoneyText(simCost, fontSize = 15.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Venda Total", style = MaterialTheme.typography.labelSmall)
                                MoneyText(simPrice, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Lucro", style = MaterialTheme.typography.labelSmall)
                                MoneyText(simProfit, fontSize = 15.sp, color = MaterialTheme.colorScheme.tertiary)
                            }
                        }

                        Button(
                            onClick = {
                                onCreateQuoteFromProduct(
                                    recipe.name,
                                    CloudQuoteItem(
                                        quoteId = "",
                                        recipeId = recipe.id,
                                        itemName = recipe.name,
                                        quantity = simulatedQty,
                                        unitCost = b.unitCost,
                                        unitPrice = b.suggestedUnitPrice
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_quote_from_product_btn")
                        ) {
                            Icon(Icons.Outlined.ReceiptLong, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Salvar como Orçamento")
                        }
                    }
                }
            }

            // Ingredients & Sub-products used (grouped by subdivision)
            item {
                Text(
                    text = "Ingredientes e Produtos (${pricedRecipe.lines.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            val groupedSections = RecipeSection.entries.mapNotNull { sec ->
                val secLines = pricedRecipe.lines.filter { it.section == sec }
                if (secLines.isEmpty()) null else sec to secLines
            }
            val showHeaders = groupedSections.size > 1 ||
                groupedSections.any { it.first != RecipeSection.GERAL }

            groupedSections.forEach { (section, secLines) ->
                val mult = when (section) {
                    RecipeSection.MASSA -> b.massaMultiplier
                    RecipeSection.RECHEIO -> b.recheioMultiplier
                    RecipeSection.COBERTURA -> b.coberturaMultiplier
                    RecipeSection.GERAL -> 1.0
                }
                val secTotal = secLines.sumOf { it.effectiveLineCost }
                if (showHeaders) {
                    item(key = "detail_sec_header_${section.code}") {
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
                                    text = section.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (mult != 1.0) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = "${PricingCalculator.formatQuantity(mult)}x",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            MoneyText(
                                amount = secTotal,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                itemsIndexed(
                    secLines,
                    key = { idx, line -> "sec_${section.code}_${line.ingredientId ?: line.subRecipeId}_$idx" }
                ) { _, line ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = line.name,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    if (line.isProduct) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "Produto",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                val detailText = if (line.isProduct) {
                                    "Usa ${PricingCalculator.formatQuantity(line.quantityUsed)} un (${PricingCalculator.formatBrl(line.packagePrice)} / un)"
                                } else {
                                    "Usa ${PricingCalculator.formatQuantity(line.quantityUsed)} ${line.unitUsed.symbol}  •  Emb: ${PricingCalculator.formatQuantity(line.packageQuantity)} ${line.packageUnit.symbol} (${PricingCalculator.formatBrl(line.packagePrice)})"
                                }
                                Text(
                                    text = detailText + if (line.gasMinutes > 0) "  •  Gás: ${line.gasMinutes} min" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                MoneyText(amount = line.effectiveLineCost, fontSize = 15.sp)
                                if (line.sectionMultiplier != 1.0) {
                                    Text(
                                        text = "${PricingCalculator.formatQuantity(line.sectionMultiplier)}x ${PricingCalculator.formatBrl(line.lineCost)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (recipe.notes.isNotBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Observações", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(4.dp))
                            Text(recipe.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Excluir produto?") },
            text = { Text("Tem certeza que deseja excluir \"${recipe.name}\"? Essa ação não pode ser desfeita.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(recipe.id)
                    }
                ) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun BreakdownLine(
    label: String,
    amount: Double,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    isBold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (isBold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        MoneyText(
            amount = amount,
            color = valueColor,
            fontSize = if (isBold) 16.sp else 14.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium
        )
    }
}
