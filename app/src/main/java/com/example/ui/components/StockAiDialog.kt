package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudStockMovement
import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.StockScanUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockAiDialog(
    state: StockScanUiState,
    ingredients: List<CloudIngredient>,
    categories: List<String>,
    initialMovementType: String,
    initialIngredient: CloudIngredient? = null,
    onScanPhoto: (Bitmap, String, String) -> Unit,
    onConfirmMovement: (
        existingIngredient: CloudIngredient?,
        productName: String,
        category: String,
        brand: String,
        movementType: String,
        unitsCount: Double,
        unitQuantity: Double,
        unitSymbol: String,
        source: String,
        notes: String,
        newMinStockAlert: Double?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val editableCats = remember(categories) { categories.ifEmpty { listOf("Outros") } }

    var movementType by remember { mutableStateOf(initialMovementType) }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var extraHint by remember { mutableStateOf("") }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }

    var matchedIngredientId by remember { mutableStateOf(initialIngredient?.id) }
    var productName by remember { mutableStateOf(initialIngredient?.name.orEmpty()) }
    var brand by remember { mutableStateOf(initialIngredient?.brand.orEmpty()) }
    var category by remember { mutableStateOf(initialIngredient?.category ?: editableCats.first()) }
    var unitsCountText by remember { mutableStateOf("1") }
    var unitQtyText by remember {
        mutableStateOf(
            initialIngredient?.packageQuantity?.let { PricingCalculator.formatQuantity(it) } ?: "395"
        )
    }
    var selectedUnit by remember {
        mutableStateOf(MeasurementUnit.fromSymbol(initialIngredient?.packageUnit ?: "g"))
    }
    var minStockText by remember {
        mutableStateOf(
            initialIngredient?.minStockAlert?.takeIf { it > 0.0 }?.let { PricingCalculator.formatQuantity(it) }.orEmpty()
        )
    }
    var notes by remember { mutableStateOf("") }
    var usedAiScan by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var showIngredientPicker by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        if (state is StockScanUiState.Ready) {
            val item = state.item
            matchedIngredientId = item.matchedIngredientId ?: initialIngredient?.id
            val linked = matchedIngredientId?.let { id -> ingredients.firstOrNull { it.id == id } }
            productName = item.productName.ifBlank { linked?.name.orEmpty() }
            brand = item.brand.ifBlank { linked?.brand.orEmpty() }
            category = item.category.ifBlank { linked?.category ?: editableCats.first() }
            unitsCountText = formatEditableStockNumber(item.unitsCount)
            unitQtyText = formatEditableStockNumber(item.packageQuantity)
            selectedUnit = MeasurementUnit.fromSymbol(item.packageUnit)
            if (linked != null && linked.minStockAlert > 0.0) {
                minStockText = formatEditableStockNumber(linked.minStockAlert)
            }
            if (item.notes.isNotBlank()) {
                notes = item.notes
            }
            usedAiScan = true
            formError = null
        }
    }

    val linkedIngredient = remember(matchedIngredientId, ingredients) {
        matchedIngredientId?.let { id -> ingredients.firstOrNull { it.id == id } }
    }

    val isOut = movementType == CloudStockMovement.TYPE_OUT
    val isLoading = state is StockScanUiState.Loading
    val isSaving = state is StockScanUiState.Saving
    val parsedUnits = parseStockDouble(unitsCountText)
    val parsedUnitQty = parseStockDouble(unitQtyText)
    val totalDelta = (parsedUnits.coerceAtLeast(0.0) * parsedUnitQty.coerceAtLeast(0.0))
    val parsedMinAlert = if (minStockText.isBlank()) null else parseStockDouble(minStockText).coerceAtLeast(0.0)

    val predictedStock = remember(linkedIngredient, totalDelta, selectedUnit, isOut) {
        if (linkedIngredient == null) {
            if (isOut) 0.0 else totalDelta
        } else {
            val targetUnit = MeasurementUnit.fromSymbol(linkedIngredient.packageUnit)
            val deltaInTarget = if (selectedUnit.isCompatibleWith(targetUnit)) {
                (totalDelta * selectedUnit.toBaseFactor) / targetUnit.toBaseFactor
            } else {
                totalDelta
            }
            if (isOut) (linkedIngredient.stockQuantity - deltaInTarget).coerceAtLeast(0.0)
            else linkedIngredient.stockQuantity + deltaInTarget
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
            permissionMessage = "Permissão de câmera negada. Você pode escolher da galeria ou preencher abaixo."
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
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .heightIn(max = 760.dp)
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
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = if (isOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isOut) "Baixa no Estoque" else "Entrada no Estoque",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("stock_ai_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isOut,
                        onClick = { movementType = CloudStockMovement.TYPE_IN },
                        enabled = !isLoading && !isSaving,
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.AddCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("stock_dialog_mode_in")
                    ) {
                        Text("Entrada (+)")
                    }
                    SegmentedButton(
                        selected = isOut,
                        onClick = { movementType = CloudStockMovement.TYPE_OUT },
                        enabled = !isLoading && !isSaving,
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.RemoveCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("stock_dialog_mode_out")
                    ) {
                        Text("Baixa (−)")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Photo capture block
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "1. Tire a foto do produto (opcional)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )

                            val preview = selectedBitmap
                            if (preview != null) {
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = "Foto do produto para estoque",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(150.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CameraAlt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Fotografe a embalagem para a IA preencher",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { launchCamera() },
                                    enabled = !isLoading && !isSaving,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("stock_ai_camera_btn")
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Câmera")
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isLoading && !isSaving,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("stock_ai_gallery_btn")
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Galeria")
                                }
                            }

                            if (permissionMessage != null) {
                                Text(
                                    text = permissionMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            if (preview != null) {
                                OutlinedTextField(
                                    value = extraHint,
                                    onValueChange = { extraHint = it },
                                    label = { Text("Dica opcional para a IA") },
                                    placeholder = { Text("Ex: 3 latas de 395g") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("stock_ai_hint_input")
                                )

                                Button(
                                    onClick = { onScanPhoto(preview, movementType, extraHint) },
                                    enabled = !isLoading && !isSaving,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("stock_ai_analyze_btn")
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Analisando produto...")
                                    } else {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Identificar com IA")
                                    }
                                }
                            }

                            if (state is StockScanUiState.Error) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = state.message,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            if (state is StockScanUiState.Ready) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Produto identificado pela IA. Confira e confirme abaixo!",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Confirmation form
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "2. Confirme os dados",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (ingredients.isNotEmpty()) {
                            TextButton(
                                onClick = { showIngredientPicker = true },
                                modifier = Modifier.testTag("stock_link_ingredient_btn")
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (linkedIngredient == null) "Vincular existente" else "Trocar")
                            }
                        }
                    }

                    if (linkedIngredient != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Vinculado ao catálogo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "${linkedIngredient.name} (atual: ${PricingCalculator.formatQuantity(linkedIngredient.stockQuantity)} ${linkedIngredient.packageUnit})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { matchedIngredientId = null },
                                    modifier = Modifier.testTag("stock_unlink_ingredient_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Desvincular do catálogo",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    } else if (!isOut) {
                        Text(
                            text = "Será criado como um novo insumo no catálogo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (formError != null) {
                        Text(
                            text = formError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = productName,
                        onValueChange = {
                            productName = it
                            formError = null
                        },
                        label = { Text("Produto") },
                        placeholder = { Text("Ex: Leite Condensado") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_product_input")
                    )

                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Marca") },
                        placeholder = { Text("Ex: Moça, Italac, Nestlé") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_brand_input")
                    )

                    if (linkedIngredient == null) {
                        Text("Categoria", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(editableCats) { cat ->
                                FilterChip(
                                    selected = category == cat,
                                    onClick = { category = cat },
                                    label = { Text(cat) }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unitsCountText,
                            onValueChange = {
                                unitsCountText = it
                                formError = null
                            },
                            label = { Text("Qtd. emb./un.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stock_units_count_input")
                        )
                        OutlinedTextField(
                            value = unitQtyText,
                            onValueChange = {
                                unitQtyText = it
                                formError = null
                            },
                            label = { Text("Tam. embalagem") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stock_unit_qty_input")
                        )
                    }

                    Text("Unidade", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MeasurementUnit.entries) { unit ->
                            FilterChip(
                                selected = selectedUnit == unit,
                                onClick = { selectedUnit = unit },
                                label = { Text(unit.symbol) }
                            )
                        }
                    }

                    if (totalDelta > 0.0) {
                        val targetSymbol = linkedIngredient?.packageUnit ?: selectedUnit.symbol
                        val highlightColor = if (isOut) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                        val onHighlight = if (isOut) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                        Surface(
                            color = highlightColor,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Total da ${if (isOut) "baixa" else "entrada"}: ${PricingCalculator.formatQuantity(parsedUnits)} × ${PricingCalculator.formatQuantity(parsedUnitQty)} ${selectedUnit.symbol} = ${PricingCalculator.formatQuantity(totalDelta)} ${selectedUnit.symbol}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = onHighlight
                                )
                                if (linkedIngredient != null) {
                                    Text(
                                        text = "Estoque: ${PricingCalculator.formatQuantity(linkedIngredient.stockQuantity)} $targetSymbol → ${PricingCalculator.formatQuantity(predictedStock)} $targetSymbol",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = onHighlight
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minStockText,
                            onValueChange = { minStockText = it },
                            label = { Text("Alerta mínimo (opc.)") },
                            placeholder = { Text("Ex: 790") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stock_min_alert_input")
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Obs. (opc.)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stock_notes_input")
                        )
                    }
                }

                // Bottom action button
                Button(
                    onClick = {
                        if (productName.isBlank() && linkedIngredient == null) {
                            formError = "Informe o nome do produto ou vincule um insumo."
                            return@Button
                        }
                        if (isOut && linkedIngredient == null) {
                            formError = "Para dar baixa, selecione um insumo do catálogo."
                            return@Button
                        }
                        if (parsedUnits <= 0.0 || parsedUnitQty <= 0.0) {
                            formError = "Informe quantidades maiores que zero."
                            return@Button
                        }
                        onConfirmMovement(
                            linkedIngredient,
                            productName.trim().ifBlank { linkedIngredient?.name.orEmpty() },
                            category,
                            brand.trim(),
                            movementType,
                            parsedUnits,
                            parsedUnitQty,
                            selectedUnit.symbol,
                            if (usedAiScan) CloudStockMovement.SOURCE_AI_PHOTO else CloudStockMovement.SOURCE_MANUAL,
                            notes.trim(),
                            parsedMinAlert
                        )
                    },
                    enabled = !isLoading && !isSaving,
                    colors = if (isOut) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("stock_confirm_btn")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = if (isOut) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Salvando...")
                    } else {
                        Icon(
                            imageVector = if (isOut) Icons.Default.RemoveCircle else Icons.Default.AddCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (isOut) "Confirmar Baixa (−)" else "Confirmar Entrada (+)")
                    }
                }
            }
        }
    }

    if (showIngredientPicker) {
        AlertDialog(
            onDismissRequest = { showIngredientPicker = false },
            title = { Text("Selecionar insumo do catálogo") },
            text = {
                var query by remember { mutableStateOf("") }
                val matches = remember(ingredients, query) {
                    ingredients.filter {
                        query.isBlank() ||
                            it.name.contains(query, ignoreCase = true) ||
                            it.brand.contains(query, ignoreCase = true)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Buscar...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(matches, key = { it.id }) { ing ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        matchedIngredientId = ing.id
                                        productName = ing.name
                                        if (ing.brand.isNotBlank()) brand = ing.brand
                                        category = ing.category
                                        unitQtyText = formatEditableStockNumber(ing.packageQuantity)
                                        selectedUnit = MeasurementUnit.fromSymbol(ing.packageUnit)
                                        minStockText = if (ing.minStockAlert > 0.0) {
                                            formatEditableStockNumber(ing.minStockAlert)
                                        } else ""
                                        showIngredientPicker = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(
                                        text = ing.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    val brandPart = if (ing.brand.isNotBlank()) "${ing.brand} • " else ""
                                    Text(
                                        text = "${brandPart}Saldo: ${PricingCalculator.formatQuantity(ing.stockQuantity)} ${ing.packageUnit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showIngredientPicker = false }) {
                    Text("Fechar")
                }
            }
        )
    }
}

private fun parseStockDouble(raw: String): Double =
    raw.trim().replace(',', '.').toDoubleOrNull() ?: 0.0

private fun formatEditableStockNumber(value: Double): String {
    if (value % 1.0 == 0.0) return value.toLong().toString()
    return PricingCalculator.formatQuantity(value)
}
