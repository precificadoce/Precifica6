package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudStockMovement
import com.example.domain.PricingCalculator
import java.text.SimpleDateFormat
import java.util.Locale

enum class StockFilter(val label: String) {
    ALL("Todos"),
    LOW("Estoque baixo"),
    EMPTY("Zerados")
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
    onDeleteMovement: (CloudStockMovement) -> Unit
) {
    val inStockCount = ingredients.count { it.stockQuantity > 0.0 }
    val lowStockCount = ingredients.count { it.minStockAlert > 0.0 && it.stockQuantity <= it.minStockAlert }
    val emptyCount = ingredients.count { it.stockQuantity <= 0.0 }

    item {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stock_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StockStatTile(
                        label = "Com saldo",
                        value = inStockCount.toString(),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StockStatTile(
                        label = "Baixo",
                        value = lowStockCount.toString(),
                        color = if (lowStockCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    StockStatTile(
                        label = "Zerados",
                        value = emptyCount.toString(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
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
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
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
            when (activeFilter) {
                StockFilter.ALL -> true
                StockFilter.LOW -> ing.minStockAlert > 0.0 && ing.stockQuantity <= ing.minStockAlert
                StockFilter.EMPTY -> ing.stockQuantity <= 0.0
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = if (ingredients.isEmpty()) "Nenhum item no estoque ainda" else "Nenhum item neste filtro",
                    subtitle = "Tire uma foto de um produto com Entrada IA para registrar produto, marca e quantidade em segundos.",
                    primaryButtonLabel = "Dar Entrada por Foto",
                    onPrimaryClick = { onOpenAiEntry(null) },
                    primaryTestTag = "stock_empty_entry_btn"
                )
            }
        } else {
            items(filtered, key = { "stock_${it.id}" }) { ing ->
                val isLow = ing.minStockAlert > 0.0 && ing.stockQuantity <= ing.minStockAlert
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
                            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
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
                                if (isLow) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = MaterialTheme.shapes.extraSmall
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Warning,
                                                contentDescription = null,
                                                modifier = Modifier.size(11.dp),
                                                tint = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Text(
                                                text = "Baixo",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            }
                            if (ing.brand.isNotBlank()) {
                                Text(
                                    text = "Marca: ${ing.brand}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Saldo: ${PricingCalculator.formatQuantity(ing.stockQuantity)} ${ing.packageUnit}" +
                                    if (!isEmpty && ing.packageQuantity > 0.0) {
                                        "  (≈ ${PricingCalculator.formatQuantity(approxPacks)} emb.)"
                                    } else "",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isEmpty -> MaterialTheme.colorScheme.onSurfaceVariant
                                    isLow -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                            if (ing.minStockAlert > 0.0) {
                                Text(
                                    text = "Alerta mínimo: ${PricingCalculator.formatQuantity(ing.minStockAlert)} ${ing.packageUnit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            IconButton(
                                onClick = { onOpenAiEntry(ing) },
                                modifier = Modifier.testTag("stock_quick_in_${ing.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircle,
                                    contentDescription = "Dar entrada em ${ing.name}",
                                    tint = MaterialTheme.colorScheme.primary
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
                                tint = if (isOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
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
                                    color = if (isOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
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

@androidx.compose.runtime.Composable
private fun StockStatTile(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
