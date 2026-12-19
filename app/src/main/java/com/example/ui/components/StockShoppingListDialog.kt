package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.CloudIngredient
import com.example.domain.PricingCalculator
import com.example.util.MediaAndPrintHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

@Composable
fun StockShoppingListDialog(
    ingredients: List<CloudIngredient>,
    businessName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var includeAttention by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    val urgentItems = remember(ingredients) {
        ingredients
            .filter { computeStockStatus(it) == StockStatus.URGENT }
            .sortedBy { it.name.lowercase() }
    }
    val attentionItems = remember(ingredients) {
        ingredients
            .filter { computeStockStatus(it) == StockStatus.ATTENTION }
            .sortedBy { it.name.lowercase() }
    }
    val visibleItems = remember(urgentItems, attentionItems, includeAttention) {
        if (includeAttention) urgentItems + attentionItems else urgentItems
    }

    // Track which items the user checked ("marcou") to buy & package counts
    var selectedIds by remember(urgentItems) {
        mutableStateOf(urgentItems.map { it.id }.toSet())
    }
    val packCounts = remember(ingredients) {
        mutableStateMapOf<String, Int>().apply {
            ingredients.forEach { put(it.id, suggestedPackCount(it)) }
        }
    }

    val groupedVisibleItems = remember(visibleItems) {
        visibleItems
            .groupBy { it.category.trim().ifBlank { "Outros" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    val selectedItems = remember(visibleItems, selectedIds) {
        visibleItems.filter { it.id in selectedIds }
    }

    val formattedSelectedItems = remember(selectedItems, packCounts.toMap()) {
        selectedItems.map { ing ->
            val status = computeStockStatus(ing)
            val packs = (packCounts[ing.id] ?: suggestedPackCount(ing)).coerceAtLeast(1)
            val cleanBrand = sanitizeBrand(ing.brand)
            val estimated = if (ing.packagePrice > 0.0) ing.packagePrice * packs else 0.0
            MediaAndPrintHelper.StockShoppingPrintItem(
                name = ing.name.trim(),
                brand = cleanBrand,
                category = ing.category.trim().ifBlank { "Outros" },
                currentStockText = "${PricingCalculator.formatQuantity(ing.stockQuantity)} ${ing.packageUnit}",
                minStockText = if (ing.minStockAlert > 0.0) {
                    "${PricingCalculator.formatQuantity(ing.minStockAlert)} ${ing.packageUnit}"
                } else "—",
                suggestedBuyText = "$packs emb.",
                isUrgent = status == StockStatus.URGENT,
                estimatedTotal = estimated
            )
        }
    }

    val totalEstimated = remember(formattedSelectedItems) {
        formattedSelectedItems.sumOf { it.estimatedTotal }
    }

    val whatsAppText = remember(businessName, formattedSelectedItems, includeAttention) {
        buildFormattedWhatsAppList(
            businessName = businessName,
            items = formattedSelectedItems,
            showStatusTags = formattedSelectedItems.any { !it.isUrgent }
        )
    }

    val allVisibleSelected = visibleItems.isNotEmpty() && visibleItems.all { it.id in selectedIds }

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
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .heightIn(max = 760.dp)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = StockRed)
                        Column {
                            Text(
                                text = "Lista de Compras",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Marque os itens que deseja comprar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("shopping_list_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                // Filter & preview chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (attentionItems.isNotEmpty()) {
                        FilterChip(
                            selected = includeAttention,
                            onClick = {
                                val next = !includeAttention
                                includeAttention = next
                                if (next) {
                                    selectedIds = selectedIds + attentionItems.map { it.id }
                                } else {
                                    selectedIds = selectedIds - attentionItems.map { it.id }.toSet()
                                }
                            },
                            label = { Text("+ Atenção (${attentionItems.size})") },
                            modifier = Modifier.testTag("shopping_list_include_attention_chip")
                        )
                    }
                    FilterChip(
                        selected = showPreview,
                        onClick = { showPreview = !showPreview },
                        leadingIcon = {
                            Icon(
                                imageVector = if (showPreview) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (showPreview) "Ocultar texto" else "Ver texto") },
                        modifier = Modifier.testTag("shopping_list_preview_toggle")
                    )
                }

                if (visibleItems.isEmpty()) {
                    Text(
                        text = "Nenhum item precisando de compra urgente no momento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    // Selection summary bar
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${selectedItems.size} de ${visibleItems.size} marcados",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                if (totalEstimated > 0.0) {
                                    Text(
                                        text = "Estimado: ${PricingCalculator.formatBrl(totalEstimated)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    selectedIds = if (allVisibleSelected) {
                                        emptySet()
                                    } else {
                                        visibleItems.map { it.id }.toSet()
                                    }
                                },
                                modifier = Modifier.testTag("shopping_list_toggle_all_btn")
                            ) {
                                Text(if (allVisibleSelected) "Limpar" else "Marcar todos")
                            }
                        }
                    }

                    // Collapsible WhatsApp text preview
                    AnimatedVisibility(visible = showPreview) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                        ) {
                            Text(
                                text = if (selectedItems.isEmpty()) {
                                    "Marque ao menos um item para gerar a lista."
                                } else {
                                    whatsAppText
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.SansSerif),
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                    }

                    // Checklist grouped by Category
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        groupedVisibleItems.forEach { (categoryName, catItems) ->
                            item(key = "cat_header_$categoryName") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = categoryName.uppercase(Locale("pt", "BR")),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    val selectedInCat = catItems.count { it.id in selectedIds }
                                    Text(
                                        text = "$selectedInCat/${catItems.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                )
                            }

                            items(catItems, key = { it.id }) { ing ->
                                val isChecked = ing.id in selectedIds
                                val status = computeStockStatus(ing)
                                val isUrgent = status == StockStatus.URGENT
                                val packs = (packCounts[ing.id] ?: suggestedPackCount(ing)).coerceAtLeast(1)
                                val cleanBrand = sanitizeBrand(ing.brand)
                                val badgeColor = if (isUrgent) StockRed else StockAmber
                                val badgeBg = if (isUrgent) StockRedContainer else StockAmberContainer

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (isChecked) {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.16f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedIds = if (isChecked) {
                                                selectedIds - ing.id
                                            } else {
                                                selectedIds + ing.id
                                            }
                                        }
                                        .testTag("shopping_item_${ing.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 2.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedIds = if (checked) {
                                                    selectedIds + ing.id
                                                } else {
                                                    selectedIds - ing.id
                                                }
                                            },
                                            modifier = Modifier.testTag("shopping_check_${ing.id}")
                                        )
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
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (!isUrgent) {
                                                    Surface(
                                                        color = badgeBg,
                                                        shape = MaterialTheme.shapes.extraSmall
                                                    ) {
                                                        Text(
                                                            text = "Atenção",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = badgeColor,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            val metaParts = listOfNotNull(
                                                cleanBrand.takeIf { it.isNotBlank() },
                                                if (ing.stockQuantity <= 0.0) "Sem estoque"
                                                else "Saldo: ${PricingCalculator.formatQuantity(ing.stockQuantity)} ${ing.packageUnit}",
                                                if (ing.packagePrice > 0.0) {
                                                    PricingCalculator.formatBrl(ing.packagePrice * packs)
                                                } else null
                                            )
                                            Text(
                                                text = metaParts.joinToString(" • "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        // Compact package count stepper (only active when checked)
                                        if (isChecked) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        if (packs > 1) packCounts[ing.id] = packs - 1
                                                    },
                                                    enabled = packs > 1
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Remove,
                                                        contentDescription = "Diminuir quantidade",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "${packs}x",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                IconButton(
                                                    onClick = {
                                                        packCounts[ing.id] = (packs + 1).coerceAtMost(99)
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Add,
                                                        contentDescription = "Aumentar quantidade",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                MediaAndPrintHelper.shareToWhatsApp(
                                    context = context,
                                    subject = "Lista de Compras - $businessName",
                                    text = whatsAppText
                                )
                            },
                            enabled = selectedItems.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("shopping_list_whatsapp_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WhatsApp", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                MediaAndPrintHelper.printStockShoppingList(
                                    context = context,
                                    businessName = businessName,
                                    items = formattedSelectedItems
                                )
                            },
                            enabled = selectedItems.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("shopping_list_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Imprimir", maxLines = 1)
                        }
                        IconButton(
                            onClick = {
                                MediaAndPrintHelper.copyPlainText(
                                    context = context,
                                    label = "Lista de Compras",
                                    text = whatsAppText,
                                    toastMessage = "Lista copiada!"
                                )
                            },
                            enabled = selectedItems.isNotEmpty(),
                            modifier = Modifier.testTag("shopping_list_copy_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copiar lista")
                        }
                    }
                }
            }
        }
    }
}

private fun sanitizeBrand(raw: String): String {
    val trimmed = raw.trim()
    return if (trimmed.equals("null", ignoreCase = true) || trimmed == "—") "" else trimmed
}

private fun suggestedPackCount(ing: CloudIngredient): Int {
    val missing = if (ing.minStockAlert > 0.0) {
        (ing.minStockAlert - ing.stockQuantity).coerceAtLeast(ing.packageQuantity.coerceAtLeast(1.0))
    } else {
        ing.packageQuantity.coerceAtLeast(1.0)
    }
    return if (ing.packageQuantity > 0.0) {
        ceil(missing / ing.packageQuantity).toInt().coerceAtLeast(1)
    } else 1
}

private fun buildFormattedWhatsAppList(
    businessName: String,
    items: List<MediaAndPrintHelper.StockShoppingPrintItem>,
    showStatusTags: Boolean
): String {
    val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date())
    val safeBiz = businessName.trim().ifBlank { "PrecificaDoce" }
    val grouped = items
        .groupBy { it.category.trim().ifBlank { "Outros" } }
        .toSortedMap(String.CASE_INSENSITIVE_ORDER)
    val totalEstimated = items.sumOf { it.estimatedTotal.coerceAtLeast(0.0) }

    return buildString {
        appendLine("🛒 *LISTA DE COMPRAS — $safeBiz*")
        appendLine("_${dateStr} • ${items.size} ${if (items.size == 1) "item" else "itens"}_")
        appendLine("━━━━━━━━━━━━")

        grouped.forEach { (categoryName, catItems) ->
            appendLine()
            appendLine("*${categoryName}*")
            catItems.sortedBy { it.name.lowercase() }.forEach { item ->
                val brandClean = sanitizeBrand(item.brand)
                val brandPart = if (brandClean.isNotBlank()) " ($brandClean)" else ""
                val statusTag = if (showStatusTags && !item.isUrgent) " _(atenção)_" else ""
                appendLine("☐ *${item.name}*$brandPart — *${item.suggestedBuyText}*$statusTag")
            }
        }

        appendLine()
        appendLine("━━━━━━━━━━━━")
        if (totalEstimated > 0.0) {
            append("*Total:* ${items.size} ${if (items.size == 1) "item" else "itens"} • Estimado: *${PricingCalculator.formatBrl(totalEstimated)}*")
        } else {
            append("*Total:* ${items.size} ${if (items.size == 1) "item" else "itens"}")
        }
    }.trim()
}
