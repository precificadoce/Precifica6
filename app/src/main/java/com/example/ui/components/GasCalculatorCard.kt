package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GasCylinderType
import com.example.domain.GasUsageMode
import com.example.domain.PricingCalculator

val OVEN_TEMP_PRESETS = listOf(150, 180, 200, 220, 250)
val GAS_CONSUMPTION_PRESETS_180 = listOf(150.0, 200.0, 250.0)
val STOVE_CONSUMPTION_PRESETS = listOf(
    60.0 to "Fogo baixo (60g)",
    100.0 to "Fogo médio (100g)",
    140.0 to "Fogo alto (140g)"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GasCalculationEditorCard(
    useGas: Boolean,
    onUseGasChange: (Boolean) -> Unit,
    selectedCylinder: GasCylinderType,
    onCylinderChange: (GasCylinderType) -> Unit,
    cylinderPriceText: String,
    onCylinderPriceChange: (String) -> Unit,
    gasUsageMode: GasUsageMode,
    onGasUsageModeChange: (GasUsageMode) -> Unit,
    gasMinutesText: String,
    onGasMinutesChange: (String) -> Unit,
    ovenTempText: String,
    onOvenTempChange: (String) -> Unit,
    stoveMinutesText: String,
    onStoveMinutesChange: (String) -> Unit,
    stoveGramsPer30MinText: String,
    onStoveGramsPer30MinChange: (String) -> Unit,
    baseGramsAt180: Double,
    modifier: Modifier = Modifier
) {
    var showCylinderDialog by remember { mutableStateOf(false) }
    var showTempDialog by remember { mutableStateOf(false) }
    var showStoveRateDialog by remember { mutableStateOf(false) }

    val parsedPrice = cylinderPriceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedTemp = ovenTempText.toIntOrNull()?.coerceIn(100, 320) ?: 180
    val parsedOvenMinutes = gasMinutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedStoveMinutes = stoveMinutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedStoveGrams = stoveGramsPer30MinText.replace(',', '.').toDoubleOrNull()?.coerceIn(20.0, 600.0) ?: 100.0

    val preview = PricingCalculator.calculateCombinedGasConsumption(
        cylinderPrice = parsedPrice,
        cylinderType = selectedCylinder,
        mode = gasUsageMode,
        ovenTempCelsius = parsedTemp,
        ovenMinutes = parsedOvenMinutes,
        baseOvenGramsPer30MinAt180 = baseGramsAt180,
        stoveMinutes = parsedStoveMinutes,
        stoveGramsPer30Min = parsedStoveGrams
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("gas_calculation_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onUseGasChange(!useGas) }
            ) {
                Icon(
                    imageVector = Icons.Default.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (useGas) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Usa Gás de Cozinha",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (useGas) {
                            "Divida entre forno (massa) e fogão (recheio/cobertura)"
                        } else {
                            "Desmarcado • sem custo de gás neste produto"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = useGas,
                    onCheckedChange = onUseGasChange,
                    modifier = Modifier.testTag("use_gas_switch")
                )
            }

            AnimatedVisibility(visible = useGas) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Tipo e valor do botijão", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = true,
                        onClick = { showCylinderDialog = true },
                        label = { Text(selectedCylinder.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("cylinder_chip_${selectedCylinder.code}")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { showCylinderDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Outro tipo") },
                        modifier = Modifier.testTag("pick_other_cylinder_btn")
                    )
                }
                OutlinedTextField(
                    value = cylinderPriceText,
                    onValueChange = onCylinderPriceChange,
                    label = { Text("Valor do botijão (R$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_cylinder_price_input")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Equipamento utilizado", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    GasUsageMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = gasUsageMode == mode,
                            onClick = { onGasUsageModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = GasUsageMode.entries.size
                            ),
                            modifier = Modifier.testTag("gas_mode_${mode.code}")
                        ) {
                            Text(mode.label, maxLines = 1)
                        }
                    }
                }
            }

            if (gasUsageMode != GasUsageMode.STOVE_ONLY) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Forno (Massa)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${PricingCalculator.formatQuantity(preview.ovenGramsPer30Min)}g / 30 min",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = gasMinutesText,
                                onValueChange = { onGasMinutesChange(it.filter { ch -> ch.isDigit() }) },
                                label = { Text("Tempo forno (min)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("product_gas_minutes_input")
                            )
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("Temperatura", style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = true,
                                        onClick = { showTempDialog = true },
                                        label = { Text("${parsedTemp}°C") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.testTag("editor_selected_temp_chip")
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = { showTempDialog = true },
                                        label = { Text("Outra") },
                                        modifier = Modifier.testTag("pick_other_temp_btn")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (gasUsageMode != GasUsageMode.OVEN_ONLY) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Fogão (Recheio e Cobertura)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${PricingCalculator.formatQuantity(preview.stoveGramsPer30Min)}g / 30 min",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = stoveMinutesText,
                                onValueChange = { onStoveMinutesChange(it.filter { ch -> ch.isDigit() }) },
                                label = { Text("Tempo fogão (min)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("product_stove_gas_minutes_input")
                            )
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("Média de consumo", style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val stoveLabel = when {
                                        parsedStoveGrams <= 75.0 -> "Baixo (${parsedStoveGrams.toInt()}g)"
                                        parsedStoveGrams <= 115.0 -> "Médio (${parsedStoveGrams.toInt()}g)"
                                        else -> "Alto (${parsedStoveGrams.toInt()}g)"
                                    }
                                    FilterChip(
                                        selected = true,
                                        onClick = { showStoveRateDialog = true },
                                        label = { Text(stoveLabel) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.testTag("editor_selected_stove_chip")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (gasUsageMode == GasUsageMode.BOTH) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Forno (${parsedTemp}°C · ${preview.ovenMinutes} min): ~${PricingCalculator.formatQuantity(preview.ovenGramsConsumed)} g",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = PricingCalculator.formatBrl(preview.ovenCost),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Fogão (${PricingCalculator.formatQuantity(preview.stoveGramsPer30Min)}g/30m · ${preview.stoveMinutes} min): ~${PricingCalculator.formatQuantity(preview.stoveGramsConsumed)} g",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = PricingCalculator.formatBrl(preview.stoveCost),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        HorizontalDivider()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Consumo total estimado: ${PricingCalculator.formatQuantity(preview.totalGramsConsumed)} g",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val kgPrice = if (selectedCylinder.weightKg > 0) parsedPrice / selectedCylinder.weightKg else 0.0
                            val summaryDetail = when (gasUsageMode) {
                                GasUsageMode.OVEN_ONLY -> "${selectedCylinder.code}: ${PricingCalculator.formatBrl(kgPrice)}/kg  •  Forno ${parsedTemp}°C por ${preview.ovenMinutes} min"
                                GasUsageMode.STOVE_ONLY -> "${selectedCylinder.code}: ${PricingCalculator.formatBrl(kgPrice)}/kg  •  Fogão ${preview.stoveMinutes} min"
                                GasUsageMode.BOTH -> "${selectedCylinder.code}: ${PricingCalculator.formatBrl(kgPrice)}/kg  •  Total ${preview.totalMinutes} min"
                            }
                            Text(
                                text = summaryDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Custo do gás", style = MaterialTheme.typography.labelSmall)
                            MoneyText(
                                amount = preview.totalCost,
                                fontSize = 18.sp,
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

    if (showCylinderDialog) {
        AlertDialog(
            onDismissRequest = { showCylinderDialog = false },
            title = { Text("Selecionar Botijão") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GasCylinderType.entries.forEach { type ->
                        val isSelected = type == selectedCylinder
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable {
                                    onCylinderChange(type)
                                    showCylinderDialog = false
                                }
                                .testTag("dialog_cylinder_${type.code}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selecionado",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCylinderDialog = false }) {
                    Text("Fechar")
                }
            }
        )
    }

    if (showTempDialog) {
        var customTempInput by remember(ovenTempText) { mutableStateOf(parsedTemp.toString()) }
        AlertDialog(
            onDismissRequest = { showTempDialog = false },
            title = { Text("Temperatura do Forno (°C)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OVEN_TEMP_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = customTempInput.toIntOrNull() == preset,
                                onClick = {
                                    onOvenTempChange(preset.toString())
                                    showTempDialog = false
                                },
                                label = { Text("${preset}°C") },
                                modifier = Modifier.testTag("editor_temp_chip_$preset")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customTempInput,
                        onValueChange = { customTempInput = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Ou digite outra temperatura (°C)") },
                        suffix = { Text("°C") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_oven_temp_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val valid = customTempInput.toIntOrNull()?.coerceIn(100, 320) ?: 180
                        onOvenTempChange(valid.toString())
                        showTempDialog = false
                    },
                    modifier = Modifier.testTag("confirm_oven_temp_btn")
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTempDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showStoveRateDialog) {
        var customStoveInput by remember(stoveGramsPer30MinText) {
            mutableStateOf(parsedStoveGrams.toInt().toString())
        }
        AlertDialog(
            onDismissRequest = { showStoveRateDialog = false },
            title = { Text("Média de Consumo do Fogão") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Escolha a chama média usada no preparo de recheios e coberturas (gramas a cada 30 min):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        STOVE_CONSUMPTION_PRESETS.forEach { (grams, label) ->
                            FilterChip(
                                selected = kotlin.math.abs((customStoveInput.toDoubleOrNull() ?: 0.0) - grams) < 1.0,
                                onClick = {
                                    onStoveGramsPer30MinChange(grams.toInt().toString())
                                    showStoveRateDialog = false
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("stove_preset_${grams.toInt()}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customStoveInput,
                        onValueChange = { customStoveInput = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text("Ou digite a média (g / 30 min)") },
                        suffix = { Text("g/30m") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_stove_rate_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val valid = customStoveInput.replace(',', '.').toDoubleOrNull()?.coerceIn(20.0, 600.0) ?: 100.0
                        onStoveGramsPer30MinChange(PricingCalculator.formatQuantity(valid))
                        showStoveRateDialog = false
                    },
                    modifier = Modifier.testTag("confirm_stove_rate_btn")
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStoveRateDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
