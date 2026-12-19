package com.example.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.CloudIngredient
import com.example.domain.PricingCalculator
import com.example.util.MediaAndPrintHelper
import kotlin.math.ceil

@Composable
fun StockShoppingListDialog(
    ingredients: List<CloudIngredient>,
    businessName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var includeAttention by remember { mutableStateOf(false) }

    val urgentItems = remember(ingredients) {
        ingredients.filter { computeStockStatus(it) == StockStatus.URGENT }
    }
    val attentionItems = remember(ingredients) {
        ingredients.filter { computeStockStatus(it) == StockStatus.ATTENTION }
    }
    val listItems = remember(urgentItems, attentionItems, includeAttention) {
        if (includeAttention) urgentItems + attentionItems else urgentItems
    }

    val formattedPrintItems = remember(listItems) {
        listItems.map { ing ->
            val status = computeStockStatus(ing)
            MediaAndPrintHelper.StockShoppingPrintItem(
                name = ing.name,
                brand = ing.brand,
                currentStockText = "${PricingCalculator.formatQuantity(ing.stockQuantity)} ${ing.packageUnit}",
                minStockText = if (ing.minStockAlert > 0.0) {
                    "${PricingCalculator.formatQuantity(ing.minStockAlert)} ${ing.packageUnit}"
                } else "—",
                suggestedBuyText = suggestBuyLabel(ing),
                isUrgent = status == StockStatus.URGENT
            )
        }
    }

    val whatsAppText = remember(businessName, formattedPrintItems) {
        buildString {
            appendLine("*Lista de Compras — ${businessName.ifBlank { "PrecificaDoce" }}*")
            appendLine()
            val urg = formattedPrintItems.filter { it.isUrgent }
            val att = formattedPrintItems.filter { !it.isUrgent }
            if (urg.isNotEmpty()) {
                appendLine("*URGENTE (comprar agora):*")
                urg.forEach { item ->
                    val brandSuffix = if (item.brand.isNotBlank()) " (${item.brand})" else ""
                    appendLine("• [ ] ${item.name}$brandSuffix — saldo: ${item.currentStockText} | comprar: ${item.suggestedBuyText}")
                }
                appendLine()
            }
            if (att.isNotEmpty()) {
                appendLine("*Atenção (acabando):*")
                att.forEach { item ->
                    val brandSuffix = if (item.brand.isNotBlank()) " (${item.brand})" else ""
                    appendLine("• [ ] ${item.name}$brandSuffix — saldo: ${item.currentStockText} | comprar: ${item.suggestedBuyText}")
                }
            }
        }.trim()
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
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                        Text(
                            text = "Lista de Compras",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                if (attentionItems.isNotEmpty()) {
                    FilterChip(
                        selected = includeAttention,
                        onClick = { includeAttention = !includeAttention },
                        label = { Text("Incluir ${attentionItems.size} item(ns) em atenção") },
                        modifier = Modifier.testTag("shopping_list_include_attention_chip")
                    )
                }

                if (listItems.isEmpty()) {
                    Text(
                        text = "Nenhum item precisando de compra urgente no momento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(formattedPrintItems) { item ->
                            val badgeColor = if (item.isUrgent) StockRed else StockAmber
                            val badgeBg = if (item.isUrgent) StockRedContainer else StockAmberContainer
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                                text = item.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Surface(
                                                color = badgeBg,
                                                shape = MaterialTheme.shapes.extraSmall
                                            ) {
                                                Text(
                                                    text = if (item.isUrgent) "Urgente" else "Atenção",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = badgeColor,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        val meta = listOfNotNull(
                                            item.brand.takeIf { it.isNotBlank() },
                                            "Saldo: ${item.currentStockText}",
                                            if (item.minStockText != "—") "Mín: ${item.minStockText}" else null
                                        ).joinToString(" • ")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = item.suggestedBuyText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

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
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("shopping_list_whatsapp_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WhatsApp")
                        }
                        OutlinedButton(
                            onClick = {
                                MediaAndPrintHelper.printStockShoppingList(
                                    context = context,
                                    businessName = businessName,
                                    items = formattedPrintItems
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("shopping_list_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Imprimir")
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

private fun suggestBuyLabel(ing: CloudIngredient): String {
    val missing = if (ing.minStockAlert > 0.0) {
        (ing.minStockAlert - ing.stockQuantity).coerceAtLeast(ing.packageQuantity.coerceAtLeast(1.0))
    } else {
        ing.packageQuantity.coerceAtLeast(1.0)
    }
    return if (ing.packageQuantity > 0.0) {
        val packs = ceil(missing / ing.packageQuantity).toInt().coerceAtLeast(1)
        "$packs emb."
    } else {
        "${PricingCalculator.formatQuantity(missing)} ${ing.packageUnit}"
    }
}
