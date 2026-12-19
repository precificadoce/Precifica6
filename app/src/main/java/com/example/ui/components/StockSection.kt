package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudStockMovement
import com.example.domain.PricingCalculator
import java.text.SimpleDateFormat
import java.util.Locale

internal val StockGreen = Color(0xFF1B7F46)
internal val StockGreenContainer = Color(0xFFE3F6EA)
internal val StockAmber = Color(0xFF9A6700)
internal val StockAmberContainer = Color(0xFFFFF4D6)
internal val StockRed = Color(0xFFB3261E)
internal val StockRedContainer = Color(0xFFFDECEA)

enum class StockStatus(val label: String) {
    GOOD("Bom"),
    ATTENTION("Atenção"),
    URGENT("Urgente")
}

fun computeStockStatus(ing: CloudIngredient): StockStatus {
    return when {
        ing.stockQuantity <= 0.0 -> StockStatus.URGENT
        ing.minStockAlert > 0.0 && ing.stockQuantity < ing.minStockAlert -> StockStatus.URGENT
        ing.minStockAlert > 0.0 && ing.stockQuantity <= ing.minStockAlert * 1.3 -> StockStatus.ATTENTION
        else -> StockStatus.GOOD
    }
}

enum class StockFilter(val label: String) {
    ALL("Todos"),
    URGENT("Urgente"),
    ATTENTION("Atenção"),
    GOOD("Bom")
}

enum class StockSubTab(val label: String) {
    ITEMS("Saldos"),
    HISTORY("Histórico")
}

fun LazyListScope.stockSectionItems(
    ingredients: List<CloudIngredient>,
    movements: List<CloudStockMovement>,
    activeSubTab: StockSubTab,
    activeFilter: StockFilter,
    onSelectSubTab: (StockSubTab) -> Unit,
    onSelectFilter: (StockFilter) -> Unit,
    onOpenAiEntry: (CloudIngredient?) -> Unit,
    onOpenAiOut: (CloudIngredient?) -> Unit,
    onEditMinStock: (CloudIngredient) -> Unit,
    onOpenShoppingList: () -> Unit,
    onDeleteMovement: (CloudStockMovement) -> Unit
) {
    val goodCount = ingredients.count { computeStockStatus(it) == StockStatus.GOOD }
    val attentionCount = ingredients.count { computeStockStatus(it) == StockStatus.ATTENTION }
    val urgentCount = ingredients.count { computeStockStatus(it) == StockStatus.URGENT }

    item {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stock_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StockTrafficTile(
                        label = "Bom",
                        value = goodCount.toString(),
                        accent = StockGreen,
                        bg = StockGreenContainer,
                        selected = activeSubTab == StockSubTab.ITEMS && activeFilter == StockFilter.GOOD,
                        onClick = {
                            onSelectSubTab(StockSubTab.ITEMS)
                            onSelectFilter(if (activeFilter == StockFilter.GOOD) StockFilter.ALL else StockFilter.GOOD)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_tile_good")
                    )
                    StockTrafficTile(
                        label = "Atenção",
                        value = attentionCount.toString(),
                        accent = StockAmber,
                        bg = StockAmberContainer,
                        selected = activeSubTab == StockSubTab.ITEMS && activeFilter == StockFilter.ATTENTION,
                        onClick = {
                            onSelectSubTab(StockSubTab.ITEMS)
                            onSelectFilter(if (activeFilter == StockFilter.ATTENTION) StockFilter.ALL else StockFilter.ATTENTION)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_tile_attention")
                    )
                    StockTrafficTile(
                        label = "Urgente",
                        value = urgentCount.toString(),
                        accent = StockRed,
                        bg = StockRedContainer,
                        selected = activeSubTab == StockSubTab.ITEMS && activeFilter == StockFilter.URGENT,
                        onClick = {
                            onSelectSubTab(StockSubTab.ITEMS)
                            onSelectFilter(if (activeFilter == StockFilter.URGENT) StockFilter.ALL else StockFilter.URGENT)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_tile_urgent")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onOpenAiEntry(null) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stock_ai_entry_btn")
                    ) {
                        Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Entrada IA")
                    }
                    Button(
                        onClick = { onOpenAiOut(null) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StockRedContainer,
                            contentColor = StockRed
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stock_ai_out_btn")
                    ) {
                        Icon(Icons.Default.RemoveCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Baixa IA")
                    }
                }
            }
        }
    }

    if (urgentCount > 0 || attentionCount > 0) {
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (urgentCount > 0) StockRedContainer else StockAmberContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stock_shopping_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShoppingCart,
                            contentDescription = null,
                            tint = if (urgentCount > 0) StockRed else StockAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = if (urgentCount > 0) {
                                    "$urgentCount item(ns) para comprar urgente"
                                } else {
                                    "$attentionCount item(ns) em atenção"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (urgentCount > 0) StockRed else StockAmber
                            )
                            Text(
                                text = "Imprimir ou enviar lista via WhatsApp",
                                style = MaterialTheme.typography.labelSmall,
                                color = (if (urgentCount > 0) StockRed else StockAmber).copy(alpha = 0.85f)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenShoppingList,
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("stock_open_shopping_list_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lista")
                    }
                }
            }
        }
    }

    item {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StockSubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeSubTab == tab,
                    onClick = { onSelectSubTab(tab) },
                    label = {
                        Text(
                            if (tab == StockSubTab.HISTORY && movements.isNotEmpty()) {
                                "${tab.label} (${movements.size})"
                            } else tab.label
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (tab == StockSubTab.ITEMS) Icons.Default.Inventory2 else Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("stock_subtab_${tab.name.lowercase()}")
                )
            }
        }
    }

    if (activeSubTab == StockSubTab.ITEMS) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StockFilter.entries) { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("stock_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        val filtered = ingredients.filter { ing ->
            val st = computeStockStatus(ing)
            when (activeFilter) {
                StockFilter.ALL -> true
                StockFilter.URGENT -> st == StockStatus.URGENT
                StockFilter.ATTENTION -> st == StockStatus.ATTENTION
                StockFilter.GOOD -> st == StockStatus.GOOD
            }
        }.sortedBy { ing ->
            when (computeStockStatus(ing)) {
                StockStatus.URGENT -> 0
                StockStatus.ATTENTION -> 1
                StockStatus.GOOD -> 2
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = if (ingredients.isEmpty()) "Nenhum item no estoque ainda" else "Nenhum item neste filtro",
                    subtitle = "Tire uma foto de um ou vários produtos com Entrada IA para cadastrar a lista em segundos.",
                    primaryButtonLabel = "Dar Entrada por Foto",
                    onPrimaryClick = { onOpenAiEntry(null) },
                    primaryTestTag = "stock_empty_entry_btn"
                )
            }
        } else {
            items(filtered, key = { "stock_${it.id}" }) { ing ->
                val status = computeStockStatus(ing)
                val (statusColor, statusBg) = when (status) {
                    StockStatus.GOOD -> StockGreen to StockGreenContainer
                    StockStatus.ATTENTION -> StockAmber to StockAmberContainer
                    StockStatus.URGENT -> StockRed to StockRedContainer
                }
                val isEmpty = ing.stockQuantity <= 0.0
                val approxPacks = if (ing.packageQuantity > 0.0) ing.stockQuantity / ing.packageQuantity else 0.0

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stock_item_card_${ing.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 0.dp, end = 4.dp, top = 0.dp, bottom = 0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height(74.dp)
                                .background(statusColor)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = ing.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    color = statusBg,
                                    shape = MaterialTheme.shapes.extraSmall
                                ) {
                                    Text(
                                        text = status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Saldo: ${PricingCalculator.formatQuantity(ing.stockQuantity)} ${ing.packageUnit}" +
                                        if (!isEmpty && ing.packageQuantity > 0.0) {
                                            " (≈ ${PricingCalculator.formatQuantity(approxPacks)} emb.)"
                                        } else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (ing.brand.isNotBlank()) {
                                    Text(
                                        text = ing.brand,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onEditMinStock(ing) }
                                        .testTag("stock_edit_min_${ing.id}")
                                ) {
                                    Text(
                                        text = if (ing.minStockAlert > 0.0) {
                                            "Mín: ${PricingCalculator.formatQuantity(ing.minStockAlert)} ${ing.packageUnit}"
                                        } else {
                                            "Definir mín."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onOpenAiOut(ing) },
                                modifier = Modifier.testTag("stock_quick_out_${ing.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RemoveCircle,
                                    contentDescription = "Dar baixa em ${ing.name}",
                                    tint = StockRed
                                )
                            }
                            IconButton(
                                onClick = { onOpenAiEntry(ing) },
                                modifier = Modifier.testTag("stock_quick_in_${ing.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircle,
                                    contentDescription = "Dar entrada em ${ing.name}",
                                    tint = StockGreen
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        if (movements.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "Sem movimentações ainda",
                    subtitle = "Todas as entradas e baixas feitas por foto (IA) ou manualmente ficarão registradas aqui.",
                    primaryButtonLabel = "Registrar Entrada",
                    onPrimaryClick = { onOpenAiEntry(null) },
                    primaryTestTag = "stock_history_empty_btn"
                )
            }
        } else {
            val dateFmt = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR"))
            items(movements, key = { "mov_${it.id}" }) { mov ->
                val isOut = mov.movementType == CloudStockMovement.TYPE_OUT
                val dateLabel = mov.createdAt?.toDate()?.let { dateFmt.format(it) }.orEmpty()
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stock_movement_${mov.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isOut) Icons.Default.RemoveCircle else Icons.Default.AddCircle,
                                contentDescription = if (isOut) "Baixa" else "Entrada",
                                tint = if (isOut) StockRed else StockGreen
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = mov.ingredientName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${if (isOut) "−" else "+"}${PricingCalculator.formatQuantity(mov.totalQuantity)} ${mov.unit} (${PricingCalculator.formatQuantity(mov.unitsCount)} × ${PricingCalculator.formatQuantity(mov.unitQuantity)} ${mov.unit})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isOut) StockRed else StockGreen
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (mov.source == CloudStockMovement.SOURCE_AI_PHOTO) {
                                        Icon(
                                            Icons.Default.AutoAwesome,
                                            contentDescription = "Identificado por IA",
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    val details = listOfNotNull(
                                        if (mov.source == CloudStockMovement.SOURCE_AI_PHOTO) "IA" else "Manual",
                                        mov.brand.takeIf { it.isNotBlank() },
                                        dateLabel.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    Text(
                                        text = details,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (mov.notes.isNotBlank()) {
                                    Text(
                                        text = mov.notes,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { onDeleteMovement(mov) },
                            modifier = Modifier.testTag("delete_stock_movement_${mov.id}")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Remover movimentação",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockTrafficTile(
    label: String,
    value: String,
    accent: Color,
    bg: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = bg,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .then(
                if (selected) Modifier.border(2.dp, accent, MaterialTheme.shapes.medium)
                else Modifier
            )
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
    }
}

@Composable
fun EditMinStockDialog(
    ingredient: CloudIngredient,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    var minText by remember {
        mutableStateOf(
            if (ingredient.minStockAlert > 0.0) {
                if (ingredient.minStockAlert % 1.0 == 0.0) ingredient.minStockAlert.toLong().toString()
                else PricingCalculator.formatQuantity(ingredient.minStockAlert)
            } else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Estoque mínimo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${ingredient.name} (saldo atual: ${PricingCalculator.formatQuantity(ingredient.stockQuantity)} ${ingredient.packageUnit})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = minText,
                    onValueChange = { minText = it },
                    label = { Text("Quantidade mínima (${ingredient.packageUnit})") },
                    placeholder = { Text("Ex: ${PricingCalculator.formatQuantity(ingredient.packageQuantity * 2)}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_min_stock_input")
                )
                Text(
                    text = "Abaixo desse valor fica Vermelho (Urgente). Até 30% acima fica Amarelo (Atenção). Acima fica Verde (Bom).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = minText.trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    onSave(value)
                },
                modifier = Modifier.testTag("edit_min_stock_save_btn")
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
