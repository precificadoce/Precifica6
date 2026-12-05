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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.BusinessSettings
import com.example.data.remote.CloudQuoteItem
import com.example.domain.PricingCalculator
import com.example.ui.components.CostDonutChart
import com.example.ui.components.EditablePercentSlider
import com.example.ui.components.MoneyText
import com.example.ui.components.QuoteWhatsAppAiDialog
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.PricedQuote
import com.example.viewmodel.PricedRecipe
import com.example.viewmodel.QuoteWhatsAppUiState
import kotlin.math.roundToInt

@Composable
fun QuickCalculatorScreen(
    settings: BusinessSettings,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("calculator_screen")
    ) {
        QuickCalculatorContent(settings = settings)
    }
}

@Composable
fun QuotesScreen(
    recipes: List<PricedRecipe>,
    quotes: List<PricedQuote>,
    businessName: String = "Minha Confeitaria",
    quoteWhatsAppState: QuoteWhatsAppUiState = QuoteWhatsAppUiState.Idle,
    onGenerateWhatsAppMessage: (PricedQuote, String) -> Unit = { _, _ -> },
    onResetWhatsAppMessage: () -> Unit = {},
    openCreateTrigger: Int,
    onSaveQuote: (String, String, Double, Double, String, List<CloudQuoteItem>) -> Unit,
    onDeleteQuote: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewQuoteDialog by remember(openCreateTrigger) { mutableStateOf(openCreateTrigger > 0) }
    var whatsAppTargetQuote by remember { mutableStateOf<PricedQuote?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("quotes_screen")
    ) {
        QuotesListContent(
            quotes = quotes,
            businessName = businessName,
            hasProducts = recipes.isNotEmpty(),
            onCreateNewQuote = { showNewQuoteDialog = true },
            onGenerateWhatsApp = { pq ->
                whatsAppTargetQuote = pq
                onGenerateWhatsAppMessage(pq, "Simpático")
            },
            onDeleteQuote = onDeleteQuote
        )
    }

    if (showNewQuoteDialog) {
        CreateQuoteDialog(
            recipes = recipes,
            onDismiss = { showNewQuoteDialog = false },
            onSave = { customer, date, delivery, discount, notes, items ->
                onSaveQuote(customer, date, delivery, discount, notes, items)
                showNewQuoteDialog = false
            }
        )
    }

    whatsAppTargetQuote?.let { target ->
        QuoteWhatsAppAiDialog(
            quote = target,
            state = quoteWhatsAppState,
            onRegenerate = { tone -> onGenerateWhatsAppMessage(target, tone) },
            onDismiss = {
                onResetWhatsAppMessage()
                whatsAppTargetQuote = null
            }
        )
    }
}

@Composable
fun CalculatorAndQuotesScreen(
    recipes: List<PricedRecipe>,
    quotes: List<PricedQuote>,
    settings: BusinessSettings,
    onSaveQuote: (String, String, Double, Double, String, List<CloudQuoteItem>) -> Unit,
    onDeleteQuote: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showNewQuoteDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("calculator_quotes_screen")
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("tab_quick_calc")
            ) {
                Text("Calculadora Rápida")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("tab_quotes")
            ) {
                Text("Orçamentos (${quotes.size})")
            }
        }

        if (selectedTab == 0) {
            QuickCalculatorContent(settings = settings)
        } else {
            QuotesListContent(
                quotes = quotes,
                businessName = settings.businessName,
                hasProducts = recipes.isNotEmpty(),
                onCreateNewQuote = { showNewQuoteDialog = true },
                onGenerateWhatsApp = {},
                onDeleteQuote = onDeleteQuote
            )
        }
    }

    if (showNewQuoteDialog) {
        CreateQuoteDialog(
            recipes = recipes,
            onDismiss = { showNewQuoteDialog = false },
            onSave = { customer, date, delivery, discount, notes, items ->
                onSaveQuote(customer, date, delivery, discount, notes, items)
                showNewQuoteDialog = false
            }
        )
    }
}

@Composable
private fun QuickCalculatorContent(settings: BusinessSettings) {
    var ingredientsCostText by remember { mutableStateOf("35.00") }
    var packagingCostText by remember { mutableStateOf("8.00") }
    var minutesText by remember { mutableStateOf("45") }
    var gasMinutesText by remember { mutableStateOf("15") }
    var ovenTempText by remember { mutableStateOf(settings.defaultOvenTempCelsius.toString()) }
    var yieldText by remember { mutableStateOf("25") }
    var overheadPct by remember { mutableDoubleStateOf(settings.defaultOverheadPercent) }
    var markupPct by remember { mutableDoubleStateOf(settings.defaultProfitMarkupPercent) }
    var feePct by remember { mutableDoubleStateOf(settings.defaultCardFeePercent) }

    val parsedGasMinutes = gasMinutesText.toIntOrNull() ?: 0
    val parsedTemp = ovenTempText.toIntOrNull()?.coerceIn(100, 320) ?: 180
    val gasEstimate = settings.estimateGas(parsedGasMinutes, parsedTemp)

    val breakdown = PricingCalculator.calculateBreakdown(
        ingredientsCost = ingredientsCostText.replace(',', '.').toDoubleOrNull() ?: 0.0,
        packagingCost = packagingCostText.replace(',', '.').toDoubleOrNull() ?: 0.0,
        prepTimeMinutes = minutesText.toIntOrNull() ?: 0,
        hourlyRate = settings.hourlyRate,
        overheadPercent = overheadPct,
        profitMarkupPercent = markupPct,
        cardFeePercent = feePct,
        yieldQuantity = yieldText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0,
        yieldUnit = "un",
        gasMinutes = parsedGasMinutes,
        gasCostPerMinute = gasEstimate.costPerMinute,
        ovenTempCelsius = gasEstimate.ovenTempCelsius,
        gasGramsConsumed = gasEstimate.gramsConsumed
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Simulação Instantânea",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Preço por unidade", style = MaterialTheme.typography.labelSmall)
                            MoneyText(
                                amount = breakdown.suggestedUnitPrice,
                                fontSize = 26.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Lucro por unidade", style = MaterialTheme.typography.labelSmall)
                            MoneyText(
                                amount = breakdown.profitPerUnit,
                                fontSize = 20.sp,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    Text(
                        text = "Custo un.: ${PricingCalculator.formatBrl(breakdown.unitCost)}  •  Venda lote: ${PricingCalculator.formatBrl(breakdown.finalSellingTotal)} (Lucro: ${PricingCalculator.formatBrl(breakdown.desiredProfit)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = ingredientsCostText,
                            onValueChange = { ingredientsCostText = it },
                            label = { Text("Ingredientes (R$)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_calc_ingredients_input")
                        )
                        OutlinedTextField(
                            value = packagingCostText,
                            onValueChange = { packagingCostText = it },
                            label = { Text("Embalagem (R$)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = minutesText,
                            onValueChange = { minutesText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Mão de obra (min)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = gasMinutesText,
                            onValueChange = { gasMinutesText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Gás (min)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = ovenTempText,
                            onValueChange = { ovenTempText = it.filter { ch -> ch.isDigit() }.take(3) },
                            label = { Text("°C") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    OutlinedTextField(
                        value = yieldText,
                        onValueChange = { yieldText = it },
                        label = { Text("Rendimento (un)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    EditablePercentSlider(
                        label = "Custos indiretos",
                        value = overheadPct,
                        sliderRange = 0f..50f,
                        maxTypedValue = 200.0,
                        onValueChange = { overheadPct = (it * 10).roundToInt() / 10.0 }
                    )
                    EditablePercentSlider(
                        label = "Markup sobre custo",
                        value = markupPct,
                        sliderRange = 10f..250f,
                        maxTypedValue = 500.0,
                        onValueChange = { markupPct = (it * 10).roundToInt() / 10.0 }
                    )
                    EditablePercentSlider(
                        label = "Taxa maquininha / app",
                        value = feePct,
                        sliderRange = 0f..30f,
                        maxTypedValue = 50.0,
                        onValueChange = { feePct = (it * 100).roundToInt() / 100.0 }
                    )
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    CostDonutChart(breakdown = breakdown)
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun QuotesListContent(
    quotes: List<PricedQuote>,
    businessName: String,
    hasProducts: Boolean,
    onCreateNewQuote: () -> Unit,
    onGenerateWhatsApp: (PricedQuote) -> Unit,
    onDeleteQuote: (String) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onCreateNewQuote,
                enabled = hasProducts,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("create_quote_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (hasProducts) "Novo Orçamento de Encomenda" else "Cadastre um produto para gerar orçamentos")
            }
        }

        if (quotes.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Nenhum orçamento salvo. Use seus produtos cadastrados para montar pedidos com entrega, desconto e lucro líquido calculado.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(quotes, key = { it.quote.id }) { pq ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pq.quote.customerName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (pq.quote.eventDateText.isNotBlank()) {
                                    Text(
                                        text = "Entrega: ${pq.quote.eventDateText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onGenerateWhatsApp(pq) },
                                    modifier = Modifier.testTag("whatsapp_ai_quote_${pq.quote.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = "Gerar mensagem WhatsApp com IA",
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        MediaAndPrintHelper.printQuoteSheet(
                                            context = context,
                                            pricedQuote = pq,
                                            businessName = businessName
                                        )
                                    },
                                    modifier = Modifier.testTag("print_quote_${pq.quote.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Print,
                                        contentDescription = "Imprimir orçamento com custos e venda",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteQuote(pq.quote.id) },
                                    modifier = Modifier.testTag("delete_quote_${pq.quote.id}")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Excluir orçamento")
                                }
                            }
                        }

                        pq.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.quantity}x ${item.itemName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Custo: ${PricingCalculator.formatBrl(item.unitCost * item.quantity)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MoneyText(item.unitPrice * item.quantity, fontSize = 13.sp)
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Custo Total", style = MaterialTheme.typography.labelSmall)
                                MoneyText(pq.totalCost, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Total Cliente", style = MaterialTheme.typography.labelSmall)
                                MoneyText(pq.totalPrice, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Lucro Líquido", style = MaterialTheme.typography.labelSmall)
                                MoneyText(pq.netProfit, fontSize = 16.sp, color = MaterialTheme.colorScheme.tertiary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateQuoteDialog(
    recipes: List<PricedRecipe>,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Double, String, List<CloudQuoteItem>) -> Unit
) {
    var customerName by remember { mutableStateOf("") }
    var eventDate by remember { mutableStateOf("") }
    var deliveryFeeText by remember { mutableStateOf("0") }
    var discountText by remember { mutableStateOf("0") }

    val selectedQuantities = remember {
        mutableStateListOf<Pair<PricedRecipe, Int>>().apply {
            recipes.firstOrNull()?.let { add(it to it.breakdown.yieldQuantity.toInt().coerceAtLeast(1)) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo Orçamento") },
        text = {
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text("Nome do cliente") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = eventDate,
                        onValueChange = { eventDate = it },
                        label = { Text("Data da entrega (opcional)") },
                        placeholder = { Text("Ex: Sábado 14h") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = deliveryFeeText,
                            onValueChange = { deliveryFeeText = it },
                            label = { Text("Entrega (R$)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = discountText,
                            onValueChange = { discountText = it },
                            label = { Text("Desconto (R$)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Text("Itens da encomenda:", style = MaterialTheme.typography.labelLarge)
                }
                items(recipes, key = { it.recipe.id }) { priced ->
                    val currentPair = selectedQuantities.firstOrNull { it.first.recipe.id == priced.recipe.id }
                    val qty = currentPair?.second ?: 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(priced.recipe.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "${PricingCalculator.formatBrl(priced.breakdown.suggestedUnitPrice)} / ${PricingCalculator.singularizeYieldUnit(priced.breakdown.yieldUnit)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val idx = selectedQuantities.indexOfFirst { it.first.recipe.id == priced.recipe.id }
                                    if (idx >= 0) {
                                        val next = (selectedQuantities[idx].second - 5).coerceAtLeast(0)
                                        if (next == 0) selectedQuantities.removeAt(idx) else selectedQuantities[idx] = priced to next
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Diminuir")
                            }
                            Text(qty.toString(), style = MaterialTheme.typography.titleSmall)
                            IconButton(
                                onClick = {
                                    val idx = selectedQuantities.indexOfFirst { it.first.recipe.id == priced.recipe.id }
                                    if (idx >= 0) {
                                        selectedQuantities[idx] = priced to (selectedQuantities[idx].second + 5)
                                    } else {
                                        selectedQuantities.add(priced to 10)
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Aumentar")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val items = selectedQuantities.filter { it.second > 0 }.map { (priced, qty) ->
                        CloudQuoteItem(
                            quoteId = "",
                            recipeId = priced.recipe.id,
                            itemName = priced.recipe.name,
                            quantity = qty,
                            unitCost = priced.breakdown.unitCost,
                            unitPrice = priced.breakdown.suggestedUnitPrice
                        )
                    }
                    if (items.isNotEmpty()) {
                        onSave(
                            customerName,
                            eventDate,
                            deliveryFeeText.replace(',', '.').toDoubleOrNull() ?: 0.0,
                            discountText.replace(',', '.').toDoubleOrNull() ?: 0.0,
                            "",
                            items
                        )
                    }
                }
            ) {
                Text("Salvar Orçamento")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
