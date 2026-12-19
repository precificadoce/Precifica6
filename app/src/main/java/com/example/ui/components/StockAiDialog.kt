package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import com.example.data.ai.ScannedStockItem
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudStockMovement
import com.example.data.remote.FirestorePrecificaRepository
import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import com.example.util.MediaAndPrintHelper
import com.example.viewmodel.StockScanUiState
import java.io.File
import java.util.UUID

private data class EditableStockDraft(
    val id: String = UUID.randomUUID().toString(),
    val matchedIngredientId: String? = null,
    val productName: String = "",
    val brand: String = "",
    val category: String = "Outros",
    val unitsCountText: String = "1",
    val unitQtyText: String = "1",
    val unitSymbol: String = "un",
    val minStockText: String = "",
    val notes: String = "",
    val fromAi: Boolean = false,
    val selected: Boolean = true
)

private enum class StockCaptureMode(val label: String) {
    PHOTO("Foto"),
    VOICE("Voz"),
    MANUAL("Manual")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockAiDialog(
    state: StockScanUiState,
    ingredients: List<CloudIngredient>,
    categories: List<String>,
    initialMovementType: String,
    initialIngredient: CloudIngredient? = null,
    onScanPhoto: (Bitmap?, String, String) -> Unit,
    onConfirmBatch: (
        entries: List<FirestorePrecificaRepository.StockBatchEntry>,
        movementType: String,
        logExpenseToCash: Boolean,
        expenseAmount: Double,
        expenseCategory: String,
        expenseLocation: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val editableCats = remember(categories) { categories.ifEmpty { listOf("Outros") } }

    var movementType by remember { mutableStateOf(initialMovementType) }
    var captureMode by remember { mutableStateOf(StockCaptureMode.PHOTO) }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var extraHint by remember { mutableStateOf("") }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var logExpenseToCash by remember { mutableStateOf(false) }
    var expenseAmountText by remember { mutableStateOf("") }
    var expenseLocationText by remember { mutableStateOf("") }

    val drafts = remember {
        mutableStateListOf<EditableStockDraft>().apply {
            if (initialIngredient != null) {
                add(
                    EditableStockDraft(
                        matchedIngredientId = initialIngredient.id,
                        productName = initialIngredient.name,
                        brand = initialIngredient.brand,
                        category = initialIngredient.category,
                        unitsCountText = "1",
                        unitQtyText = formatEditableStockNumber(initialIngredient.packageQuantity),
                        unitSymbol = initialIngredient.packageUnit,
                        minStockText = initialIngredient.minStockAlert
                            .takeIf { it > 0.0 }
                            ?.let { formatEditableStockNumber(it) }
                            .orEmpty(),
                        fromAi = false,
                        selected = true
                    )
                )
            }
        }
    }

    var showPhotoStep by remember { mutableStateOf(initialIngredient == null) }
    var expandedItemId by remember { mutableStateOf<String?>(initialIngredient?.id?.let { drafts.firstOrNull()?.id }) }
    var pickingForItemId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state) {
        if (state is StockScanUiState.Ready) {
            val newDrafts = state.items.map { item -> item.toDraft() }
            if (newDrafts.isNotEmpty()) {
                drafts.addAll(newDrafts)
                showPhotoStep = false
                selectedBitmap = null
                extraHint = ""
                if (newDrafts.size == 1) {
                    expandedItemId = newDrafts.first().id
                }
                formError = null
            }
        }
    }

    val isOut = movementType == CloudStockMovement.TYPE_OUT
    val isLoading = state is StockScanUiState.Loading
    val isSaving = state is StockScanUiState.Saving
    val selectedCount = drafts.count { it.selected }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedBitmap = MediaAndPrintHelper.decodeBitmapFromUriForAi(context, uri)
            permissionMessage = null
            showPhotoStep = true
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
            showPhotoStep = true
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
            permissionMessage = "Permissão de câmera negada. Você pode escolher da galeria."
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
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .heightIn(max = 760.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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

                // Mode switch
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

                if (showPhotoStep) {
                    // Unified compact capture bar (Foto | Voz | Manual)
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            StockCaptureMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = captureMode == mode,
                                    onClick = {
                                        permissionMessage = null
                                        if (mode == StockCaptureMode.MANUAL) {
                                            if (drafts.isEmpty()) {
                                                val blank = EditableStockDraft(
                                                    category = editableCats.first(),
                                                    unitQtyText = "395",
                                                    unitSymbol = "g"
                                                )
                                                drafts.add(blank)
                                                expandedItemId = blank.id
                                            }
                                            showPhotoStep = false
                                        } else {
                                            captureMode = mode
                                        }
                                    },
                                    enabled = !isLoading && !isSaving,
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = StockCaptureMode.entries.size
                                    ),
                                    icon = {
                                        val icon = when (mode) {
                                            StockCaptureMode.PHOTO -> Icons.Default.CameraAlt
                                            StockCaptureMode.VOICE -> Icons.Default.Mic
                                            StockCaptureMode.MANUAL -> Icons.Default.Edit
                                        }
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    modifier = Modifier.testTag("stock_capture_${mode.name.lowercase()}")
                                ) {
                                    Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        val preview = selectedBitmap
                        if (captureMode == StockCaptureMode.PHOTO) {
                            if (preview != null) {
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = "Foto dos produtos para estoque",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                        .clickable { launchCamera() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CameraAlt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = "Fotografe um ou vários itens juntos",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium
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
                                    Text("Câmera", maxLines = 1)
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
                                    Text("Galeria", maxLines = 1)
                                }
                            }
                        } else {
                            VoiceCaptureButton(
                                idleLabel = "Falar itens para o estoque",
                                enabled = !isLoading && !isSaving,
                                testTag = "stock_ai_voice_btn",
                                onResultText = { spoken ->
                                    extraHint = if (extraHint.isBlank()) spoken else "${extraHint.trim()}. $spoken"
                                },
                                onError = { permissionMessage = it }
                            )
                        }

                        if (permissionMessage != null) {
                            Text(
                                text = permissionMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        OutlinedTextField(
                            value = extraHint,
                            onValueChange = { extraHint = it },
                            label = {
                                Text(
                                    if (captureMode == StockCaptureMode.PHOTO) "Dica opcional (ex: marca, qtd.)"
                                    else "Itens falados ou digitados"
                                )
                            },
                            placeholder = { Text("Ex: 3 leites condensados Moça, 2 cremes de leite") },
                            minLines = 1,
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stock_ai_hint_input")
                        )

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

                        if (preview != null || extraHint.isNotBlank()) {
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
                                    Text("Identificando itens...")
                                } else {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Identificar itens com IA")
                                }
                            }
                        }

                        if (drafts.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                TextButton(
                                    onClick = { showPhotoStep = false },
                                    modifier = Modifier.testTag("stock_back_to_list_btn")
                                ) {
                                    Text("Voltar para lista (${drafts.size})")
                                }
                            }
                        }
                    }
                } else {
                    // STEP 2: Clean, compact editable list
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${drafts.size} item(ns) na lista",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(
                                onClick = { showPhotoStep = true },
                                enabled = !isSaving,
                                modifier = Modifier.testTag("stock_add_another_photo_btn")
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("+ Foto")
                            }
                            TextButton(
                                onClick = {
                                    val blank = EditableStockDraft(
                                        category = editableCats.first(),
                                        unitQtyText = "1",
                                        unitSymbol = "un"
                                    )
                                    drafts.add(blank)
                                    expandedItemId = blank.id
                                },
                                enabled = !isSaving,
                                modifier = Modifier.testTag("stock_add_manual_item_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("Item")
                            }
                        }
                    }

                    if (formError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = formError!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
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

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(drafts, key = { _, item -> item.id }) { idx, draft ->
                            val linked = remember(draft.matchedIngredientId, ingredients) {
                                draft.matchedIngredientId?.let { id -> ingredients.firstOrNull { it.id == id } }
                            }
                            val isExpanded = expandedItemId == draft.id
                            val unitsVal = parseStockDouble(draft.unitsCountText)
                            val qtyVal = parseStockDouble(draft.unitQtyText)
                            val totalDelta = (unitsVal.coerceAtLeast(0.0) * qtyVal.coerceAtLeast(0.0))
                            val predicted = computePredictedStock(linked, totalDelta, draft.unitSymbol, isOut)

                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (draft.selected) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
                                },
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("stock_batch_item_${draft.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Compact summary row
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = draft.selected,
                                            onCheckedChange = { checked ->
                                                drafts[idx] = draft.copy(selected = checked)
                                            }
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    expandedItemId = if (isExpanded) null else draft.id
                                                }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = draft.productName.ifBlank { "Novo item (toque para editar)" },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Surface(
                                                    color = if (linked != null) {
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.tertiaryContainer
                                                    },
                                                    shape = MaterialTheme.shapes.extraSmall
                                                ) {
                                                    Text(
                                                        text = if (linked != null) "Catálogo" else "Novo",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (linked != null) {
                                                            MaterialTheme.colorScheme.onSecondaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onTertiaryContainer
                                                        },
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            val subParts = listOfNotNull(
                                                draft.brand.takeIf { it.isNotBlank() },
                                                if (totalDelta > 0.0) {
                                                    "${if (isOut) "−" else "+"}${PricingCalculator.formatQuantity(totalDelta)} ${draft.unitSymbol}"
                                                } else null,
                                                linked?.let {
                                                    "→ ${PricingCalculator.formatQuantity(predicted)} ${it.packageUnit}"
                                                }
                                            )
                                            if (subParts.isNotEmpty()) {
                                                Text(
                                                    text = subParts.joinToString(" • "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { expandedItemId = if (isExpanded) null else draft.id }
                                        ) {
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.Edit,
                                                contentDescription = if (isExpanded) "Recolher" else "Editar detalhes",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { drafts.removeAt(idx) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Remover item",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    // Compact inline qty × tam + unit (always quick to adjust)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = draft.unitsCountText,
                                            onValueChange = {
                                                drafts[idx] = draft.copy(unitsCountText = it)
                                                formError = null
                                            },
                                            label = { Text("Qtd.") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(0.85f)
                                        )
                                        Text("×", style = MaterialTheme.typography.titleMedium)
                                        OutlinedTextField(
                                            value = draft.unitQtyText,
                                            onValueChange = {
                                                drafts[idx] = draft.copy(unitQtyText = it)
                                                formError = null
                                            },
                                            label = { Text("Emb.") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1.1f)
                                        )
                                        val currentUnit = MeasurementUnit.fromSymbol(draft.unitSymbol)
                                        FilterChip(
                                            selected = true,
                                            onClick = {
                                                val units = MeasurementUnit.entries
                                                val next = units[(units.indexOf(currentUnit) + 1) % units.size]
                                                drafts[idx] = draft.copy(unitSymbol = next.symbol)
                                            },
                                            label = { Text(draft.unitSymbol) }
                                        )
                                    }

                                    // Expandable details (keeps list super light!)
                                    AnimatedVisibility(visible = isExpanded) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            HorizontalDivider()
                                            OutlinedTextField(
                                                value = draft.productName,
                                                onValueChange = {
                                                    drafts[idx] = draft.copy(productName = it)
                                                    formError = null
                                                },
                                                label = { Text("Produto") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = draft.brand,
                                                    onValueChange = { drafts[idx] = draft.copy(brand = it) },
                                                    label = { Text("Marca") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = draft.minStockText,
                                                    onValueChange = { drafts[idx] = draft.copy(minStockText = it) },
                                                    label = { Text("Est. mínimo (${linked?.packageUnit ?: draft.unitSymbol})") },
                                                    placeholder = { Text("Opcional") },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (ingredients.isNotEmpty()) {
                                                    TextButton(onClick = { pickingForItemId = draft.id }) {
                                                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(if (linked == null) "Vincular ao catálogo" else "Trocar vínculo")
                                                    }
                                                }
                                                if (linked != null) {
                                                    TextButton(
                                                        onClick = { drafts[idx] = draft.copy(matchedIngredientId = null) }
                                                    ) {
                                                        Text("Criar como novo")
                                                    }
                                                }
                                            }
                                            if (linked == null) {
                                                CompactDropdownField(
                                                    label = "Categoria",
                                                    selectedValue = draft.category,
                                                    options = editableCats,
                                                    onOptionSelected = { cat ->
                                                        drafts[idx] = draft.copy(category = cat)
                                                    },
                                                    testTag = "stock_item_category_dropdown_${draft.id}",
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                            OutlinedTextField(
                                                value = draft.notes,
                                                onValueChange = { drafts[idx] = draft.copy(notes = it) },
                                                label = { Text("Observação (opcional)") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Clear origin banner on Entrada: saldo inicial (default) vs opcional lançar no Caixa
                    if (!isOut) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (logExpenseToCash) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { logExpenseToCash = !logExpenseToCash },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = logExpenseToCash,
                                        onCheckedChange = { logExpenseToCash = it },
                                        modifier = Modifier.testTag("stock_log_cash_checkbox")
                                    )
                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                        Text(
                                            text = if (logExpenseToCash) {
                                                "Lançar também como despesa no Caixa"
                                            } else {
                                                "Saldo inicial / já tinha em casa"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (logExpenseToCash) {
                                                "Registra a compra no Caixa e soma no estoque."
                                            } else {
                                                "Não altera o Caixa. Marque se for compra nova."
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (logExpenseToCash) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = expenseAmountText,
                                            onValueChange = {
                                                expenseAmountText = it
                                                formError = null
                                            },
                                            label = { Text("Total R$", maxLines = 1) },
                                            placeholder = { Text("45.00") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("stock_expense_amount_input")
                                        )
                                        OutlinedTextField(
                                            value = expenseLocationText,
                                            onValueChange = { expenseLocationText = it },
                                            label = { Text("Local", maxLines = 1) },
                                            placeholder = { Text("Opcional") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("stock_expense_location_input")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bottom confirm button
                    Button(
                        onClick = {
                            val chosen = drafts.filter { it.selected }
                            if (chosen.isEmpty()) {
                                formError = "Selecione ao menos 1 item para confirmar."
                                return@Button
                            }
                            val parsedExpenseAmount = parseStockDouble(expenseAmountText)
                            if (!isOut && logExpenseToCash && parsedExpenseAmount <= 0.0) {
                                formError = "Informe o valor total (R$) para lançar no Caixa."
                                return@Button
                            }
                            val entries = mutableListOf<FirestorePrecificaRepository.StockBatchEntry>()
                            for (d in chosen) {
                                val linked = d.matchedIngredientId?.let { id -> ingredients.firstOrNull { it.id == id } }
                                val u = parseStockDouble(d.unitsCountText)
                                val q = parseStockDouble(d.unitQtyText)
                                if (d.productName.isBlank() && linked == null) {
                                    formError = "Há um item sem nome. Toque em editar para preencher."
                                    expandedItemId = d.id
                                    return@Button
                                }
                                if (isOut && linked == null) {
                                    formError = "Para dar baixa em \"${d.productName}\", vincule a um insumo do catálogo."
                                    expandedItemId = d.id
                                    return@Button
                                }
                                if (u <= 0.0 || q <= 0.0) {
                                    formError = "Informe quantidades maiores que zero para \"${d.productName}\"."
                                    return@Button
                                }
                                val minAlert = if (d.minStockText.isBlank()) null else parseStockDouble(d.minStockText).coerceAtLeast(0.0)
                                entries.add(
                                    FirestorePrecificaRepository.StockBatchEntry(
                                        existingIngredient = linked,
                                        productName = d.productName.trim().ifBlank { linked?.name.orEmpty() },
                                        category = d.category,
                                        brand = d.brand.trim(),
                                        movementType = movementType,
                                        unitsCount = u,
                                        unitQuantity = q,
                                        unitSymbol = d.unitSymbol,
                                        source = if (d.fromAi) CloudStockMovement.SOURCE_AI_PHOTO else CloudStockMovement.SOURCE_MANUAL,
                                        notes = d.notes.trim(),
                                        newMinStockAlert = minAlert
                                    )
                                )
                            }
                            val inferredExpCat = if (chosen.any { it.category.contains("embal", ignoreCase = true) } &&
                                chosen.all { it.category.contains("embal", ignoreCase = true) }
                            ) "Embalagens" else "Insumos"
                            onConfirmBatch(
                                entries,
                                movementType,
                                !isOut && logExpenseToCash,
                                if (!isOut && logExpenseToCash) parsedExpenseAmount else 0.0,
                                inferredExpCat,
                                expenseLocationText.trim()
                            )
                        },
                        enabled = !isLoading && !isSaving && selectedCount > 0,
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
                            Text(
                                if (isOut) "Dar baixa em $selectedCount item(ns)"
                                else "Confirmar $selectedCount item(ns)"
                            )
                        }
                    }
                }
            }
        }
    }

    pickingForItemId?.let { targetId ->
        val targetIndex = drafts.indexOfFirst { it.id == targetId }
        if (targetIndex >= 0) {
            AlertDialog(
                onDismissRequest = { pickingForItemId = null },
                title = { Text("Vincular ao catálogo") },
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
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(matches, key = { it.id }) { ing ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val cur = drafts[targetIndex]
                                            drafts[targetIndex] = cur.copy(
                                                matchedIngredientId = ing.id,
                                                productName = ing.name,
                                                brand = cur.brand.ifBlank { ing.brand },
                                                category = ing.category,
                                                unitQtyText = formatEditableStockNumber(ing.packageQuantity),
                                                unitSymbol = ing.packageUnit,
                                                minStockText = ing.minStockAlert
                                                    .takeIf { it > 0.0 }
                                                    ?.let { formatEditableStockNumber(it) }
                                                    .orEmpty()
                                            )
                                            pickingForItemId = null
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
                    TextButton(onClick = { pickingForItemId = null }) {
                        Text("Fechar")
                    }
                }
            )
        }
    }
}

private fun ScannedStockItem.toDraft(): EditableStockDraft = EditableStockDraft(
    id = id,
    matchedIngredientId = matchedIngredientId,
    productName = productName,
    brand = brand,
    category = category,
    unitsCountText = formatEditableStockNumber(unitsCount),
    unitQtyText = formatEditableStockNumber(packageQuantity),
    unitSymbol = packageUnit,
    minStockText = minStockAlert?.takeIf { it > 0.0 }?.let { formatEditableStockNumber(it) }.orEmpty(),
    notes = notes,
    fromAi = true,
    selected = selected
)

private fun computePredictedStock(
    linked: CloudIngredient?,
    totalDelta: Double,
    unitSymbol: String,
    isOut: Boolean
): Double {
    if (linked == null) return if (isOut) 0.0 else totalDelta
    val moveUnit = MeasurementUnit.fromSymbol(unitSymbol)
    val targetUnit = MeasurementUnit.fromSymbol(linked.packageUnit)
    val deltaInTarget = if (moveUnit.isCompatibleWith(targetUnit)) {
        (totalDelta * moveUnit.toBaseFactor) / targetUnit.toBaseFactor
    } else {
        totalDelta
    }
    return if (isOut) (linked.stockQuantity - deltaInTarget).coerceAtLeast(0.0)
    else linked.stockQuantity + deltaInTarget
}

private fun parseStockDouble(raw: String): Double =
    raw.trim().replace(',', '.').toDoubleOrNull() ?: 0.0

private fun formatEditableStockNumber(value: Double): String {
    if (value % 1.0 == 0.0) return value.toLong().toString()
    return PricingCalculator.formatQuantity(value)
}
