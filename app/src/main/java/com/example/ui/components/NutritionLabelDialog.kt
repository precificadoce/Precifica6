package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.AnvisaNutritionRules
import com.example.domain.NutritionLabelData
import com.example.domain.NutritionLabelSize
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.NutritionLabelUiState
import com.example.viewmodel.PricedRecipe
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NutritionLabelDialog(
    pricedRecipe: PricedRecipe,
    businessName: String,
    state: NutritionLabelUiState,
    onGenerate: (PricedRecipe) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember(pricedRecipe.recipe.id) { mutableStateOf<NutritionLabelData?>(null) }
    var selectedSize by remember { mutableStateOf(NutritionLabelSize.SIZE_6X6) }
    var copiesCount by remember { mutableIntStateOf(4) }
    var showExpDatePicker by remember { mutableStateOf(false) }
    var showNutrientsEditor by remember { mutableStateOf(false) }
    var showDetailsEditor by remember { mutableStateOf(false) }

    LaunchedEffect(pricedRecipe.recipe.id) {
        onGenerate(pricedRecipe)
    }

    LaunchedEffect(state) {
        if (state is NutritionLabelUiState.Ready) {
            val prev = draft
            draft = if (prev != null) {
                state.data.copy(
                    manufactureDate = prev.manufactureDate,
                    expirationDate = prev.expirationDate,
                    batchCode = prev.batchCode
                )
            } else {
                state.data
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .heightIn(max = 780.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tabela Nutricional (${selectedSize.displayLabel})",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ANVISA RDC 429/2020 • Helvetica • ${pricedRecipe.recipe.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("nutrition_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                when (state) {
                    NutritionLabelUiState.Idle,
                    NutritionLabelUiState.Loading -> {
                        if (draft == null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Calculando tabela nutricional (TACO/TBCA)...",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Analisando os ingredientes de \"${pricedRecipe.recipe.name}\", porção, lupa e alergênicos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    is NutritionLabelUiState.Error -> {
                        if (draft == null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = state.message,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                                Button(
                                    onClick = { onGenerate(pricedRecipe) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tentar novamente")
                                }
                            }
                        }
                    }

                    is NutritionLabelUiState.Ready -> Unit
                }

                val current = draft
                if (current != null) {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Authentic black-on-white ANVISA square preview
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            AnvisaLabelPreviewCard(
                                data = current,
                                businessName = businessName,
                                labelSize = selectedSize,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Validade, Fabricação & Lote
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Validade e impressão",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = current.manufactureDate,
                                        onValueChange = { draft = current.copy(manufactureDate = it) },
                                        label = { Text("Fabricação", maxLines = 1) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("nutrition_fab_input")
                                    )
                                    OutlinedTextField(
                                        value = current.batchCode,
                                        onValueChange = { draft = current.copy(batchCode = it) },
                                        label = { Text("Lote (opc.)", maxLines = 1) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("nutrition_batch_input")
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = current.expirationDate,
                                        onValueChange = { draft = current.copy(expirationDate = it) },
                                        label = { Text("Validade", maxLines = 1) },
                                        singleLine = true,
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { showExpDatePicker = true },
                                                modifier = Modifier.testTag("nutrition_pick_exp_date_btn")
                                            ) {
                                                Icon(
                                                    Icons.Default.CalendarMonth,
                                                    contentDescription = "Escolher data de validade"
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("nutrition_exp_input")
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(3, 5, 7, 15, 30).forEach { days ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                draft = current.copy(
                                                    expirationDate = AnvisaNutritionRules.plusDaysBr(
                                                        days = days,
                                                        fromDateBr = current.manufactureDate
                                                    )
                                                )
                                            },
                                            label = { Text("+${days}d") }
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Tamanho da etiqueta (fonte Helvetica):",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        NutritionLabelSize.entries.forEach { size ->
                                            FilterChip(
                                                selected = selectedSize == size,
                                                onClick = { selectedSize = size },
                                                label = { Text(size.displayLabel, maxLines = 1) },
                                                modifier = Modifier.testTag("nutrition_size_${size.fileTag}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Cabem até ${selectedSize.perA4PageHint} etiquetas por folha A4 (escala 100%).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Etiquetas ${selectedSize.displayLabel} na folha:",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { if (copiesCount > 1) copiesCount -= 1 },
                                            enabled = copiesCount > 1
                                        ) {
                                            Icon(Icons.Default.Remove, contentDescription = "Diminuir cópias")
                                        }
                                        Text(
                                            text = "$copiesCount un.",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = { if (copiesCount < 24) copiesCount += 1 }
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "Aumentar cópias")
                                        }
                                    }
                                }
                            }
                        }

                        // Porção & Tipo
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    SegmentedButton(
                                        selected = !current.isLiquid,
                                        onClick = { draft = current.copy(isLiquid = false) },
                                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                                    ) {
                                        Text("Sólido (g)", maxLines = 1)
                                    }
                                    SegmentedButton(
                                        selected = current.isLiquid,
                                        onClick = { draft = current.copy(isLiquid = true) },
                                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                                    ) {
                                        Text("Líquido (ml)", maxLines = 1)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    NumericDraftField(
                                        label = "Porção (${current.unitSymbol})",
                                        value = current.servingSize,
                                        onValueChange = { draft = current.copy(servingSize = it.coerceAtLeast(1.0)) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    NumericDraftField(
                                        label = "Porções",
                                        value = current.servingsPerPackage,
                                        onValueChange = { draft = current.copy(servingsPerPackage = it.coerceAtLeast(0.1)) },
                                        modifier = Modifier.weight(0.85f)
                                    )
                                    OutlinedTextField(
                                        value = current.householdMeasure,
                                        onValueChange = { draft = current.copy(householdMeasure = it) },
                                        label = { Text("Medida", maxLines = 1) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.15f)
                                    )
                                }
                            }
                        }

                        // Expandable: Nutrientes por 100 g/ml
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showNutrientsEditor = !showNutrientsEditor }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Ajustar nutrientes (por 100 ${current.unitSymbol})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        imageVector = if (showNutrientsEditor) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null
                                    )
                                }
                                AnimatedVisibility(visible = showNutrientsEditor) {
                                    Column(
                                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            NumericDraftField("Energia kcal", current.energyKcal100, { draft = current.copy(energyKcal100 = it) }, Modifier.weight(1f))
                                            NumericDraftField("Carbo. (g)", current.carbsG100, { draft = current.copy(carbsG100 = it) }, Modifier.weight(1f))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            NumericDraftField("Açúc. tot. (g)", current.totalSugarsG100, { draft = current.copy(totalSugarsG100 = it) }, Modifier.weight(1f))
                                            NumericDraftField("Açúc. adic. (g)", current.addedSugarsG100, { draft = current.copy(addedSugarsG100 = it) }, Modifier.weight(1f))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            NumericDraftField("Proteínas (g)", current.proteinsG100, { draft = current.copy(proteinsG100 = it) }, Modifier.weight(1f))
                                            NumericDraftField("Gord. tot. (g)", current.totalFatsG100, { draft = current.copy(totalFatsG100 = it) }, Modifier.weight(1f))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            NumericDraftField("Gord. sat. (g)", current.saturatedFatsG100, { draft = current.copy(saturatedFatsG100 = it) }, Modifier.weight(1f))
                                            NumericDraftField("Gord. trans (g)", current.transFatsG100, { draft = current.copy(transFatsG100 = it) }, Modifier.weight(1f))
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            NumericDraftField("Fibras (g)", current.fiberG100, { draft = current.copy(fiberG100 = it) }, Modifier.weight(1f))
                                            NumericDraftField("Sódio (mg)", current.sodiumMg100, { draft = current.copy(sodiumMg100 = it) }, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        // Expandable: Ingredientes, alergênicos, glúten, conservação
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showDetailsEditor = !showDetailsEditor }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Ingredientes, alergênicos e conservação",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        imageVector = if (showDetailsEditor) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null
                                    )
                                }
                                AnimatedVisibility(visible = showDetailsEditor) {
                                    Column(
                                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = current.ingredientsList,
                                            onValueChange = { draft = current.copy(ingredientsList = it) },
                                            label = { Text("Ingredientes (ordem decrescente)") },
                                            maxLines = 3,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = current.allergensText,
                                            onValueChange = { draft = current.copy(allergensText = it) },
                                            label = { Text("Alergênicos") },
                                            maxLines = 2,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { draft = current.copy(containsGluten = !current.containsGluten) }
                                            ) {
                                                Checkbox(
                                                    checked = current.containsGluten,
                                                    onCheckedChange = { draft = current.copy(containsGluten = it) }
                                                )
                                                Text("Contém glúten", style = MaterialTheme.typography.bodySmall)
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { draft = current.copy(containsLactose = !current.containsLactose) }
                                            ) {
                                                Checkbox(
                                                    checked = current.containsLactose,
                                                    onCheckedChange = { draft = current.copy(containsLactose = it) }
                                                )
                                                Text("Contém lactose", style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                        OutlinedTextField(
                                            value = current.storageNote,
                                            onValueChange = { draft = current.copy(storageNote = it) },
                                            label = { Text("Conservação") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Estimativa calculada por IA (referência TACO/TBCA). Confira os rótulos das marcas usadas antes de comercializar em escala.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Bottom actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onGenerate(pricedRecipe) },
                            enabled = state !is NutritionLabelUiState.Loading,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("nutrition_recalc_btn")
                        ) {
                            if (state is NutritionLabelUiState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("IA", maxLines = 1)
                        }
                        Button(
                            onClick = {
                                MediaAndPrintHelper.printNutritionLabel(
                                    context = context,
                                    data = current,
                                    businessName = businessName,
                                    labelSize = selectedSize,
                                    copiesCount = copiesCount
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("nutrition_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Imprimir ${selectedSize.shortLabel} ($copiesCount un.)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    val activeDraftForPicker = draft
    if (showExpDatePicker && activeDraftForPicker != null) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showExpDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = datePickerState.selectedDateMillis
                        if (millis != null) {
                            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            draft = activeDraftForPicker.copy(expirationDate = sdf.format(Date(millis)))
                        }
                        showExpDatePicker = false
                    }
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExpDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun NumericDraftField(
    label: String,
    value: Double,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember {
        mutableStateOf(
            if (value == 0.0) "0"
            else if (value % 1.0 == 0.0) value.toInt().toString()
            else String.format(Locale.US, "%.1f", value)
        )
    }
    LaunchedEffect(value) {
        val parsed = text.replace(',', '.').toDoubleOrNull()
        if (parsed == null || kotlin.math.abs(parsed - value) > 0.0001) {
            text = if (value == 0.0) "0"
            else if (value % 1.0 == 0.0) value.toInt().toString()
            else String.format(Locale.US, "%.1f", value)
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.replace(',', '.').toDoubleOrNull()?.let { parsed ->
                onValueChange(parsed.coerceAtLeast(0.0))
            }
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier
    )
}

@Composable
private fun AnvisaLabelPreviewCard(
    data: NutritionLabelData,
    businessName: String,
    labelSize: NutritionLabelSize,
    modifier: Modifier = Modifier
) {
    val unit = data.unitSymbol
    val portionsText = AnvisaNutritionRules.formatServings(data.servingsPerPackage)
    val portionSizeText = AnvisaNutritionRules.formatGrams(data.servingSize)
    val warnings = data.frontOfPackWarnings
    val verticalGap = when (labelSize) {
        NutritionLabelSize.SIZE_6X6 -> 3.dp
        NutritionLabelSize.SIZE_6X8 -> 5.dp
        NutritionLabelSize.SIZE_6X10 -> 7.dp
        NutritionLabelSize.SIZE_8X8 -> 5.dp
    }
    val ingMaxLines = when (labelSize) {
        NutritionLabelSize.SIZE_6X6 -> 2
        NutritionLabelSize.SIZE_6X8 -> 4
        NutritionLabelSize.SIZE_6X10 -> 6
        NutritionLabelSize.SIZE_8X8 -> 3
    }
    val cardPad = when (labelSize) {
        NutritionLabelSize.SIZE_6X6 -> 8.dp
        NutritionLabelSize.SIZE_6X8 -> 10.dp
        NutritionLabelSize.SIZE_6X10 -> 12.dp
        NutritionLabelSize.SIZE_8X8 -> 11.dp
    }

    Column(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(6.dp))
            .border(1.dp, Color.Black, RoundedCornerShape(6.dp))
            .padding(cardPad),
        verticalArrangement = Arrangement.spacedBy(verticalGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = data.productName.uppercase(),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (businessName.isNotBlank()) {
                Text(
                    text = businessName,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.Black,
                    maxLines = 1
                )
            }
        }

        if (warnings.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.Black, RoundedCornerShape(3.dp))
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Vector magnifying glass ("lupa")
                Canvas(modifier = Modifier.size(13.dp)) {
                    val stroke = Stroke(width = 2.2f, cap = StrokeCap.Round)
                    drawCircle(
                        color = Color.Black,
                        radius = size.minDimension * 0.31f,
                        center = Offset(size.width * 0.42f, size.height * 0.42f),
                        style = stroke
                    )
                    drawLine(
                        color = Color.Black,
                        start = Offset(size.width * 0.64f, size.height * 0.64f),
                        end = Offset(size.width * 0.90f, size.height * 0.90f),
                        strokeWidth = 2.6f,
                        cap = StrokeCap.Round
                    )
                }
                Text(
                    text = "ALTO EM",
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.Black
                )
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    warnings.forEach { w ->
                        Box(
                            modifier = Modifier
                                .background(Color.Black, RoundedCornerShape(2.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = w,
                                fontSize = 6.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Official ANVISA table
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color.Black)
        ) {
            Text(
                text = "INFORMAÇÃO NUTRICIONAL",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                color = Color.Black,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            HorizontalDivider(thickness = 1.dp, color = Color.Black)
            Text(
                text = "Porções por embalagem: $portionsText • Porção: $portionSizeText $unit (${data.householdMeasure})",
                fontSize = 7.5.sp,
                color = Color.Black,
                lineHeight = 9.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            HorizontalDivider(thickness = 1.dp, color = Color.Black)
            PreviewNutRow("", "100 $unit", "$portionSizeText $unit", "%VD*", isHeader = true)
            HorizontalDivider(thickness = 1.dp, color = Color.Black)
            PreviewNutRow("Valor energético (kcal)", AnvisaNutritionRules.formatEnergy(data.energyKcal100), AnvisaNutritionRules.formatEnergy(data.energyKcalPortion), "${data.vdEnergyPercent()}")
            PreviewNutRow("Carboidratos (g)", AnvisaNutritionRules.formatGrams(data.carbsG100), AnvisaNutritionRules.formatGrams(data.carbsGPortion), "${data.vdCarbsPercent()}")
            PreviewNutRow("  Açúcares totais (g)", AnvisaNutritionRules.formatGrams(data.totalSugarsG100), AnvisaNutritionRules.formatGrams(data.totalSugarsGPortion), "")
            PreviewNutRow("    Açúcares adicionados (g)", AnvisaNutritionRules.formatGrams(data.addedSugarsG100), AnvisaNutritionRules.formatGrams(data.addedSugarsGPortion), "${data.vdAddedSugarsPercent()}")
            PreviewNutRow("Proteínas (g)", AnvisaNutritionRules.formatGrams(data.proteinsG100), AnvisaNutritionRules.formatGrams(data.proteinsGPortion), "${data.vdProteinsPercent()}")
            PreviewNutRow("Gorduras totais (g)", AnvisaNutritionRules.formatGrams(data.totalFatsG100), AnvisaNutritionRules.formatGrams(data.totalFatsGPortion), "${data.vdTotalFatsPercent()}")
            PreviewNutRow("  Gorduras saturadas (g)", AnvisaNutritionRules.formatGrams(data.saturatedFatsG100), AnvisaNutritionRules.formatGrams(data.saturatedFatsGPortion), "${data.vdSaturatedFatsPercent()}")
            PreviewNutRow("  Gorduras trans (g)", AnvisaNutritionRules.formatGrams(data.transFatsG100), AnvisaNutritionRules.formatGrams(data.transFatsGPortion), "${data.vdTransFatsPercent()}")
            PreviewNutRow("Fibras alimentares (g)", AnvisaNutritionRules.formatGrams(data.fiberG100), AnvisaNutritionRules.formatGrams(data.fiberGPortion), "${data.vdFiberPercent()}")
            PreviewNutRow("Sódio (mg)", AnvisaNutritionRules.formatMg(data.sodiumMg100), AnvisaNutritionRules.formatMg(data.sodiumMgPortion), "${data.vdSodiumPercent()}", drawBottomDivider = false)
        }

        Text(
            text = "*Percentual de valores diários fornecidos pela porção.",
            fontSize = 6.8.sp,
            color = Color.Black
        )

        val glutenLabel = if (data.containsGluten) "CONTÉM GLÚTEN." else "NÃO CONTÉM GLÚTEN."
        val lactoseLabel = if (data.containsLactose) " CONTÉM LACTOSE." else ""
        if (data.ingredientsList.isNotBlank()) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Ingr.: ") }
                    append(data.ingredientsList)
                },
                fontSize = 7.sp,
                color = Color.Black,
                lineHeight = 9.sp,
                maxLines = ingMaxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = buildString {
                if (data.allergensText.isNotBlank()) append("${data.allergensText.trim()} ")
                append(glutenLabel)
                append(lactoseLabel)
            },
            fontSize = 7.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            lineHeight = 9.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        HorizontalDivider(thickness = 0.75.dp, color = Color.Black)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Fab.: ${data.manufactureDate}",
                fontSize = 8.sp,
                color = Color.Black
            )
            Text(
                text = "VAL.: ${data.expirationDate}",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.Black
            )
            if (data.batchCode.isNotBlank()) {
                Text(
                    text = "Lote: ${data.batchCode}",
                    fontSize = 7.5.sp,
                    color = Color.Black
                )
            }
        }
        if (data.storageNote.isNotBlank()) {
            Text(
                text = data.storageNote,
                fontSize = 6.8.sp,
                color = Color.Black,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PreviewNutRow(
    name: String,
    col100: String,
    colPortion: String,
    colVd: String,
    isHeader: Boolean = false,
    drawBottomDivider: Boolean = true
) {
    val weight = if (isHeader) FontWeight.Bold else FontWeight.Normal
    val size = if (isHeader) 7.sp else 7.5.sp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 1.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, fontSize = size, fontWeight = weight, color = Color.Black, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2.3f))
        Text(col100, fontSize = size, fontWeight = weight, color = Color.Black, textAlign = TextAlign.Center, modifier = Modifier.weight(0.75f))
        Text(colPortion, fontSize = size, fontWeight = weight, color = Color.Black, textAlign = TextAlign.Center, modifier = Modifier.weight(0.75f))
        Text(colVd, fontSize = size, fontWeight = weight, color = Color.Black, textAlign = TextAlign.Center, modifier = Modifier.weight(0.6f))
    }
    if (drawBottomDivider) {
        HorizontalDivider(thickness = 0.5.dp, color = Color.Black)
    }
}
