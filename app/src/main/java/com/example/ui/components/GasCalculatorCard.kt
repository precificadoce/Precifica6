package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.domain.PricingCalculator

val OVEN_TEMP_PRESETS = listOf(150, 180, 200, 220, 250)
val GAS_CONSUMPTION_PRESETS_180 = listOf(150.0, 200.0, 250.0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GasCalculationEditorCard(
    selectedCylinder: GasCylinderType,
    onCylinderChange: (GasCylinderType) -> Unit,
    cylinderPriceText: String,
    onCylinderPriceChange: (String) -> Unit,
    gasMinutesText: String,
    onGasMinutesChange: (String) -> Unit,
    ovenTempText: String,
    onOvenTempChange: (String) -> Unit,
    baseGramsAt180: Double,
    modifier: Modifier = Modifier
) {
    var showCylinderDialog by remember { mutableStateOf(false) }
    var showTempDialog by remember { mutableStateOf(false) }

    val parsedPrice = cylinderPriceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedTemp = ovenTempText.toIntOrNull()?.coerceIn(100, 320) ?: 180
    val parsedMinutes = gasMinutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0

    val preview = PricingCalculator.calculateGasConsumption(
        cylinderPrice = parsedPrice,
        cylinderType = selectedCylinder,
        ovenTempCelsius = parsedTemp,
        minutes = parsedMinutes,
        baseGramsPer30MinAt180 = baseGramsAt180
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.LocalFireDepartment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Consumo de Gás de Cozinha",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Cálculo automático pela temperatura do forno",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tipo de botijão no mercado", style = MaterialTheme.typography.labelLarge)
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
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = cylinderPriceText,
                    onValueChange = onCylinderPriceChange,
                    label = { Text("Valor do botijão (R$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("editor_cylinder_price_input")
                )
                OutlinedTextField(
                    value = gasMinutesText,
                    onValueChange = { onGasMinutesChange(it.filter { ch -> ch.isDigit() }) },
                    label = { Text("Uso do gás (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_gas_minutes_input")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Temperatura do forno (°C)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "${PricingCalculator.formatQuantity(preview.gramsPer30Min)}g / 30 min",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Outra") },
                        modifier = Modifier.testTag("pick_other_temp_btn")
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Consumo estimado: ${PricingCalculator.formatQuantity(preview.gramsConsumed)} g",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val kgPrice = if (selectedCylinder.weightKg > 0) parsedPrice / selectedCylinder.weightKg else 0.0
                        Text(
                            text = "${selectedCylinder.code}: ${PricingCalculator.formatBrl(kgPrice)}/kg  •  ${parsedTemp}°C por $parsedMinutes min",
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
}
