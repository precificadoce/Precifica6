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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.PricingCalculator
import com.example.ui.components.CategoryFilterRow
import com.example.ui.components.CostBarLegend
import com.example.ui.components.CostStackedBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ManageCategoriesDialog
import com.example.ui.components.MoneyText
import com.example.ui.components.ProductPhotoImage
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.PricedRecipe

@Composable
fun RecipesScreen(
    recipes: List<PricedRecipe>,
    categories: List<String>,
    hasIngredients: Boolean,
    onCreateProduct: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onDuplicateProduct: (String) -> Unit,
    onOpenAiAdvisor: (String?) -> Unit = {},
    onOpenNutritionLabel: (PricedRecipe) -> Unit = {},
    onLoadStarterCatalog: () -> Unit,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todos") }
    var showCategoryManager by remember { mutableStateOf(false) }

    val filterCategories = remember(categories) { listOf("Todos") + categories }
    val activeCategory = if (selectedCategory in filterCategories) selectedCategory else "Todos"

    val filtered = remember(recipes, searchQuery, activeCategory) {
        recipes.filter { item ->
            val matchesCategory = activeCategory == "Todos" ||
                item.recipe.category.equals(activeCategory, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                item.recipe.name.contains(searchQuery, ignoreCase = true) ||
                item.recipe.category.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }

    if (showCategoryManager) {
        ManageCategoriesDialog(
            title = "Categorias de Produtos",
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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("products_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar produto ou categoria...") },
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
                    .testTag("products_search_input")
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
                onClick = { onOpenAiAdvisor(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("products_ai_advisor_btn")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Consultor de Preços e Margens IA")
            }
        }

        if (filtered.isNotEmpty()) {
            item {
                CostBarLegend()
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = if (recipes.isEmpty()) "Nenhum produto cadastrado" else "Nenhum produto encontrado",
                    subtitle = if (recipes.isEmpty()) {
                        "Monte sua primeira ficha técnica para calcular automaticamente preço de venda e lucro líquido."
                    } else {
                        "Tente buscar outro nome ou limpar os filtros selecionados."
                    },
                    primaryButtonLabel = "Novo Produto",
                    onPrimaryClick = onCreateProduct,
                    primaryTestTag = "products_empty_new_btn",
                    secondaryButtonLabel = if (recipes.isEmpty() && !hasIngredients) "Carregar produtos de exemplo" else null,
                    onSecondaryClick = if (recipes.isEmpty() && !hasIngredients) onLoadStarterCatalog else null,
                    secondaryTestTag = "products_empty_load_examples_btn"
                )
            }
        } else {
            items(filtered, key = { it.recipe.id }) { priced ->
                ProductListCard(
                    priced = priced,
                    onClick = { onOpenDetail(priced.recipe.id) },
                    onDuplicate = { onDuplicateProduct(priced.recipe.id) },
                    onOpenNutritionLabel = { onOpenNutritionLabel(priced) }
                )
            }
        }
    }
}

@Composable
private fun ProductListCard(
    priced: PricedRecipe,
    onClick: () -> Unit,
    onDuplicate: () -> Unit,
    onOpenNutritionLabel: () -> Unit
) {
    val photoPath = priced.recipe.photoPath
    val singularUnit = PricingCalculator.singularizeYieldUnit(priced.breakdown.yieldUnit)
    val yieldDisplay = PricingCalculator.formatYieldDisplay(priced.breakdown.yieldQuantity, priced.breakdown.yieldUnit)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("product_card_${priced.recipe.id}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (MediaAndPrintHelper.hasDisplayablePhoto(photoPath)) {
                    ProductPhotoImage(
                        photoPath = photoPath,
                        contentDescription = "Foto de ${priced.recipe.name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(MaterialTheme.shapes.medium)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = priced.recipe.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = onDuplicate,
                            modifier = Modifier
                                .testTag("duplicate_product_btn_${priced.recipe.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Duplicar ${priced.recipe.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onOpenNutritionLabel,
                            modifier = Modifier
                                .testTag("nutrition_product_btn_${priced.recipe.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.TableChart,
                                contentDescription = "Tabela nutricional de ${priced.recipe.name}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = priced.recipe.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Rendimento: $yieldDisplay  •  Mão de obra: ${priced.recipe.prepTimeMinutes} min",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Preço Sugerido",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MoneyText(
                        amount = priced.breakdown.suggestedUnitPrice,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 20.sp
                    )
                    Text(
                        text = "por $singularUnit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            CostStackedBar(breakdown = priced.breakdown, height = 8.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = "Custo / $singularUnit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MoneyText(
                        amount = priced.breakdown.unitCost,
                        fontSize = 14.sp
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Lucro / $singularUnit (${PricingCalculator.formatPercent(priced.breakdown.realMarginOnSalePercent)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    MoneyText(
                        amount = priced.breakdown.profitPerUnit,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontSize = 14.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Venda lote",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MoneyText(
                        amount = priced.breakdown.finalSellingTotal,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Lucro lote: ${PricingCalculator.formatBrl(priced.breakdown.desiredProfit)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}
