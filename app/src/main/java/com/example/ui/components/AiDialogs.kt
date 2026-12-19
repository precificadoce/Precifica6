package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.ai.ParsedRecipeDraft
import com.example.data.ai.ParsedRecipeIngredientDraft
import com.example.data.ai.ScannedReceiptIngredient
import com.example.data.remote.CloudIngredient
import com.example.domain.GasUsageMode
import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import com.example.domain.RecipeSection
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.PricedQuote
import com.example.viewmodel.QuoteWhatsAppUiState
import com.example.viewmodel.ReceiptScanUiState
import com.example.viewmodel.RecipeAiUiState
import java.io.File

@Composable
fun ReceiptScannerAiDialog(
    state: ReceiptScanUiState,
    categories: List<String>,
    onScanBitmap: (Bitmap?, String) -> Unit,
    onSaveSelected: (List<ScannedReceiptIngredient>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var extraNote by remember { mutableStateOf("") }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }

    val editableItems = remember { mutableStateListOf<ScannedReceiptIngredient>() }
    LaunchedEffect(state) {
        if (state is ReceiptScanUiState.Ready) {
            editableItems.clear()
            editableItems.addAll(state.items)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedBitmap = MediaAndPrintHelper.decodeBitmapFromUriForAi(context, uri)
            permissionMessage = null
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null) {
            selectedBitmap = MediaAndPrintHelper.decodeBitmapFromFileForAi(file)
            permissionMessage = null
        } else {
            file?.delete()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, file) = MediaAndPrintHelper.createTempCameraUri(context)
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            permissionMessage = "Permissão de câmera negada. Você também pode escolher uma foto da galeria."
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (uri, file) = MediaAndPrintHelper.createTempCameraUri(context)
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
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
                .padding(16.dp)
                .testTag("receipt_ai_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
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
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Insumos por Foto ou Voz (IA)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                Text(
                    text = "Envie foto do cupom ou fale os insumos (nome, marca, quantidade e preço) para cadastrar tudo de uma vez.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = state !is ReceiptScanUiState.Loading && state !is ReceiptScanUiState.Saving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("receipt_pick_gallery_btn")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Galeria")
                    }
                    OutlinedButton(
                        onClick = { launchCamera() },
                        enabled = state !is ReceiptScanUiState.Loading && state !is ReceiptScanUiState.Saving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("receipt_take_camera_btn")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Câmera")
                    }
                }

                permissionMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                selectedBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Prévia da nota fiscal",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(MaterialTheme.shapes.medium)
                    )
                }

                if (state !is ReceiptScanUiState.Ready && state !is ReceiptScanUiState.Saving) {
                    VoiceCaptureButton(
                        idleLabel = "Falar insumos pelo microfone",
                        enabled = state !is ReceiptScanUiState.Loading,
                        testTag = "receipt_voice_btn",
                        onResultText = { spoken ->
                            extraNote = if (extraNote.isBlank()) spoken else "${extraNote.trim()}. $spoken"
                        },
                        onError = { permissionMessage = it }
                    )
                    OutlinedTextField(
                        value = extraNote,
                        onValueChange = { extraNote = it },
                        label = { Text("Insumos falados ou observação") },
                        placeholder = { Text("Ex: Leite condensado Moça 395g por 7,50; açúcar 1kg por 5 reais") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("receipt_text_input")
                    )
                }

                when (state) {
                    ReceiptScanUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Organizando insumos com Gemini...")
                        }
                    }
                    ReceiptScanUiState.Saving -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Salvando insumos no catálogo...")
                        }
                    }
                    is ReceiptScanUiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    is ReceiptScanUiState.Ready -> {
                        Text(
                            text = "Revise os ${editableItems.size} item(ns) encontrado(s):",
                            style = MaterialTheme.typography.labelLarge
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(editableItems, key = { _, item -> item.id }) { idx, item ->
                                ScannedIngredientRow(
                                    item = item,
                                    categories = categories,
                                    onUpdate = { editableItems[idx] = it }
                                )
                            }
                        }
                    }
                    ReceiptScanUiState.Idle -> Unit
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancelar")
                    }
                    Spacer(Modifier.width(8.dp))
                    if (state is ReceiptScanUiState.Ready) {
                        val selectedCount = editableItems.count { it.selected }
                        Button(
                            onClick = { onSaveSelected(editableItems.toList()) },
                            enabled = selectedCount > 0,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("receipt_save_selected_btn")
                        ) {
                            Text("Salvar ($selectedCount)")
                        }
                    } else {
                        Button(
                            onClick = {
                                onScanBitmap(selectedBitmap, extraNote)
                            },
                            enabled = (selectedBitmap != null || extraNote.isNotBlank()) && state !is ReceiptScanUiState.Loading,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("receipt_analyze_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (selectedBitmap != null) "Analisar Cupom" else "Identificar Itens")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannedIngredientRow(
    item: ScannedReceiptIngredient,
    categories: List<String>,
    onUpdate: (ScannedReceiptIngredient) -> Unit
) {
    var editing by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (item.selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = item.selected,
                onCheckedChange = { onUpdate(item.copy(selected = it)) }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val scanDetails = listOfNotNull(
                    item.category,
                    "${PricingCalculator.formatQuantity(item.packageQuantity)} ${item.packageUnit}",
                    PricingCalculator.formatBrl(item.packagePrice),
                    item.brand.takeIf { it.isNotBlank() },
                    item.purchaseLocation.takeIf { it.isNotBlank() }
                )
                Text(
                    text = scanDetails.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { editing = true }) {
                Text("Ajustar")
            }
        }
    }

    if (editing) {
        var name by remember(item) { mutableStateOf(item.name) }
        var brand by remember(item) { mutableStateOf(item.brand) }
        var purchaseLocation by remember(item) { mutableStateOf(item.purchaseLocation) }
        var qtyText by remember(item) { mutableStateOf(PricingCalculator.formatQuantity(item.packageQuantity)) }
        var priceText by remember(item) { mutableStateOf(item.packagePrice.toString()) }
        var unit by remember(item) { mutableStateOf(MeasurementUnit.fromSymbol(item.packageUnit)) }
        var cat by remember(item) { mutableStateOf(item.category) }

        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Ajustar Insumo Lido") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nome") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Marca (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = purchaseLocation,
                        onValueChange = { purchaseLocation = it },
                        label = { Text("Onde foi comprado (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Qtd.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it },
                            label = { Text("Preço (R$)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MeasurementUnit.entries.forEach { u ->
                            FilterChip(
                                selected = unit == u,
                                onClick = { unit = u },
                                label = { Text(u.symbol) }
                            )
                        }
                    }
                    if (categories.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            categories.take(4).forEach { c ->
                                FilterChip(
                                    selected = cat == c,
                                    onClick = { cat = c },
                                    label = { Text(c, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdate(
                            item.copy(
                                name = name.trim().ifBlank { item.name },
                                category = cat,
                                brand = brand.trim(),
                                purchaseLocation = purchaseLocation.trim(),
                                packageQuantity = qtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.01) ?: item.packageQuantity,
                                packageUnit = unit.symbol,
                                packagePrice = priceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: item.packagePrice
                            )
                        )
                        editing = false
                    }
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text("Cancelar") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeAiImportDialog(
    state: RecipeAiUiState,
    catalogIngredients: List<CloudIngredient>,
    onAnalyze: (String, Bitmap?) -> Unit,
    onApplyDraft: (ParsedRecipeDraft, List<ParsedRecipeIngredientDraft>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var recipeText by remember { mutableStateOf("") }
    var recipeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }

    val draftItems = remember { mutableStateListOf<ParsedRecipeIngredientDraft>() }
    LaunchedEffect(state) {
        if (state is RecipeAiUiState.Ready) {
            draftItems.clear()
            draftItems.addAll(state.draft.ingredients)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            recipeBitmap = MediaAndPrintHelper.decodeBitmapFromUriForAi(context, uri)
            permissionMessage = null
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null) {
            recipeBitmap = MediaAndPrintHelper.decodeBitmapFromFileForAi(file)
            permissionMessage = null
        } else {
            file?.delete()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, file) = MediaAndPrintHelper.createTempCameraUri(context)
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            permissionMessage = "Permissão de câmera negada."
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (uri, file) = MediaAndPrintHelper.createTempCameraUri(context)
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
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
                .padding(16.dp)
                .testTag("recipe_ai_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Montar Ficha Técnica com IA",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                when (state) {
                    is RecipeAiUiState.Ready, is RecipeAiUiState.Applying -> {
                        val draft = when (state) {
                            is RecipeAiUiState.Ready -> state.draft
                            is RecipeAiUiState.Applying -> state.draft
                            else -> return@Column
                        }
                        val isApplying = state is RecipeAiUiState.Applying

                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = draft.productName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${draft.category} • Rendimento: ${PricingCalculator.formatYieldDisplay(draft.yieldQuantity, draft.yieldUnit)} • Mão de obra: ${draft.prepTimeMinutes} min",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                val gasLabel = when (draft.gasUsageMode) {
                                    GasUsageMode.OVEN_ONLY -> "Forno ${draft.ovenMinutes} min (${draft.ovenTempCelsius}°C)"
                                    GasUsageMode.STOVE_ONLY -> "Fogão ${draft.stoveMinutes} min"
                                    GasUsageMode.BOTH -> "Forno ${draft.ovenMinutes}m (${draft.ovenTempCelsius}°C) + Fogão ${draft.stoveMinutes}m"
                                }
                                Text(
                                    text = "Gás estimado: $gasLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Text(
                            text = "Ingredientes (${draftItems.count { it.include }} selecionados):",
                            style = MaterialTheme.typography.labelLarge
                        )

                        val byCatalogId = remember(catalogIngredients) {
                            catalogIngredients.associateBy { it.id }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(draftItems, key = { _, it -> it.id }) { idx, item ->
                                val linked = item.matchedIngredientId?.let { byCatalogId[it] }
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = item.include,
                                            enabled = !isApplying,
                                            onCheckedChange = { draftItems[idx] = item.copy(include = it) }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${item.section.label} • ${item.suggestedName}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Usa ${PricingCalculator.formatQuantity(item.quantityUsed)} ${item.unitUsed.symbol} • " +
                                                    if (linked != null) {
                                                        "Vinculado ao catálogo"
                                                    } else {
                                                        "Cadastrar novo (${PricingCalculator.formatQuantity(item.estimatedPackageQuantity)} ${item.estimatedPackageUnit.symbol} · ${PricingCalculator.formatBrl(item.estimatedPackagePrice)})"
                                                    },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (linked != null) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isApplying) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Cadastrando insumos e preenchendo ficha...")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onDismiss, enabled = !isApplying) {
                                Text("Cancelar")
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { onApplyDraft(draft, draftItems.toList()) },
                                enabled = !isApplying && draftItems.any { it.include },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("recipe_ai_apply_btn")
                            ) {
                                Text("Aplicar na Ficha")
                            }
                        }
                    }

                    else -> {
                        Text(
                            text = "Fale, cole o texto ou envie foto da receita. A IA separa Massa, Recheio e Cobertura, calcula o gás e vincula aos seus insumos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        VoiceCaptureButton(
                            idleLabel = "Falar produto e ingredientes",
                            enabled = state !is RecipeAiUiState.Loading,
                            testTag = "recipe_ai_voice_btn",
                            onResultText = { spoken ->
                                recipeText = if (recipeText.isBlank()) spoken else "${recipeText.trim()}. $spoken"
                            },
                            onError = { permissionMessage = it }
                        )

                        OutlinedTextField(
                            value = recipeText,
                            onValueChange = { recipeText = it },
                            label = { Text("Texto ou fala da receita") },
                            placeholder = { Text("Ex: Brigadeiro gourmet, rende 30 unidades, 1 lata leite condensado, 1 caixa creme de leite...") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recipe_ai_text_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = state !is RecipeAiUiState.Loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Foto da receita")
                            }
                            OutlinedButton(
                                onClick = { launchCamera() },
                                enabled = state !is RecipeAiUiState.Loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Câmera")
                            }
                        }

                        permissionMessage?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        recipeBitmap?.let { bmp ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Imagem da receita",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(MaterialTheme.shapes.small)
                                )
                                Text(
                                    text = "Imagem anexada",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { recipeBitmap = null }) {
                                    Text("Remover")
                                }
                            }
                        }

                        if (state is RecipeAiUiState.Loading) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Organizando massa, recheio, cobertura e gás...")
                            }
                        } else if (state is RecipeAiUiState.Error) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onDismiss) { Text("Cancelar") }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { onAnalyze(recipeText, recipeBitmap) },
                                enabled = state !is RecipeAiUiState.Loading && (recipeText.isNotBlank() || recipeBitmap != null),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("recipe_ai_analyze_btn")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Extrair Ficha")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuoteWhatsAppAiDialog(
    quote: PricedQuote,
    state: QuoteWhatsAppUiState,
    onRegenerate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tones = listOf("Simpático", "Direto", "Elegante")
    var selectedTone by remember { mutableStateOf(tones.first()) }
    var editableText by remember { mutableStateOf("") }

    LaunchedEffect(state) {
        when (state) {
            is QuoteWhatsAppUiState.Streaming -> editableText = state.text
            is QuoteWhatsAppUiState.Success -> editableText = state.text
            else -> Unit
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
                .padding(16.dp)
                .testTag("quote_whatsapp_ai_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Mensagem para WhatsApp",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                Text(
                    text = "Cliente: ${quote.quote.customerName} • Total: ${PricingCalculator.formatBrl(quote.totalPrice)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tones.forEach { tone ->
                        FilterChip(
                            selected = selectedTone == tone,
                            onClick = {
                                selectedTone = tone
                                onRegenerate(tone)
                            },
                            label = { Text(tone) }
                        )
                    }
                }

                when (state) {
                    QuoteWhatsAppUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Escrevendo mensagem...")
                        }
                    }
                    is QuoteWhatsAppUiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                OutlinedButton(onClick = { onRegenerate(selectedTone) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tentar novamente")
                                }
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = editableText,
                            onValueChange = { editableText = it },
                            label = { Text("Texto pronto (pode editar antes de enviar)") },
                            minLines = 6,
                            maxLines = 12,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quote_whatsapp_text_input")
                        )
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (editableText.isNotBlank()) {
                                MediaAndPrintHelper.copyPlainText(
                                    context = context,
                                    label = "Orçamento ${quote.quote.customerName}",
                                    text = editableText,
                                    toastMessage = "Mensagem copiada!"
                                )
                            }
                        },
                        enabled = editableText.isNotBlank() && state !is QuoteWhatsAppUiState.Loading,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quote_whatsapp_copy_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copiar")
                    }
                    Button(
                        onClick = {
                            if (editableText.isNotBlank()) {
                                MediaAndPrintHelper.sharePlainText(
                                    context = context,
                                    subject = "Orçamento ${quote.quote.customerName}",
                                    text = editableText,
                                    chooserTitle = "Enviar orçamento pelo WhatsApp"
                                )
                            }
                        },
                        enabled = editableText.isNotBlank() && state !is QuoteWhatsAppUiState.Loading,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quote_whatsapp_share_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Enviar")
                    }
                }
            }
        }
    }
}
