package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.domain.AnvisaNutritionRules
import com.example.domain.GasUsageMode
import com.example.domain.NutritionLabelData
import com.example.domain.NutritionLabelSize
import com.example.domain.PricingCalculator
import com.example.domain.RecipeSection
import com.example.viewmodel.PricedQuote
import com.example.viewmodel.PricedRecipe
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

object MediaAndPrintHelper {

    fun createTempCameraUri(context: Context): Pair<Uri, File> {
        val cacheDir = File(context.cacheDir, "camera_cache").apply { mkdirs() }
        val file = File(cacheDir, "cam_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    private const val CLOUD_PHOTO_TARGET_MAX_CHARS = 180_000
    private const val CLOUD_PHOTO_HARD_MAX_CHARS = 250_000

    fun isCloudPhoto(photoPath: String?): Boolean {
        val trimmed = photoPath?.trim().orEmpty()
        return trimmed.startsWith("data:image/", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
    }

    fun isLocalPhotoFile(photoPath: String?): Boolean {
        val trimmed = photoPath?.trim().orEmpty()
        if (trimmed.isEmpty() || isCloudPhoto(trimmed)) return false
        return File(trimmed).exists()
    }

    fun hasDisplayablePhoto(photoPath: String?): Boolean {
        return isCloudPhoto(photoPath) || isLocalPhotoFile(photoPath)
    }

    fun resolveCoilImageModel(photoPath: String?): Any? {
        val trimmed = photoPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            val commaIdx = trimmed.indexOf(',')
            if (commaIdx <= 0 || commaIdx >= trimmed.lastIndex) return null
            val b64 = trimmed.substring(commaIdx + 1)
            return runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
        }
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        return File(trimmed).takeIf { it.exists() }
    }

    fun persistResizedPhotoFromUri(context: Context, sourceUri: Uri): String? {
        return runCatching {
            val orientation = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            val decoded = input.use { BitmapFactory.decodeStream(it) } ?: return null
            val oriented = applyExifOrientation(decoded, orientation)
            encodeCloudDataUri(oriented)
        }.getOrNull()
    }

    fun persistResizedPhotoFromFile(context: Context, sourceFile: File): String? {
        return runCatching {
            val orientation = runCatching {
                ExifInterface(sourceFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath) ?: return null
            val oriented = applyExifOrientation(decoded, orientation)
            val dataUri = encodeCloudDataUri(oriented)
            sourceFile.delete()
            dataUri
        }.getOrNull()
    }

    fun convertLocalPhotoToCloudDataUri(sourcePath: String?): String? {
        val trimmed = sourcePath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (isCloudPhoto(trimmed)) return trimmed
        return runCatching {
            val file = File(trimmed)
            if (!file.exists()) return null
            val orientation = runCatching {
                ExifInterface(file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            val oriented = applyExifOrientation(decoded, orientation)
            encodeCloudDataUri(oriented)
        }.getOrNull()
    }

    fun decodeBitmapFromUriForAi(context: Context, sourceUri: Uri, maxDim: Int = 1280): Bitmap? {
        return runCatching {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            val original = input.use { BitmapFactory.decodeStream(it) } ?: return null
            scaleBitmapForAi(original, maxDim)
        }.getOrNull()
    }

    fun decodeBitmapFromFileForAi(sourceFile: File, maxDim: Int = 1280): Bitmap? {
        return runCatching {
            val original = BitmapFactory.decodeFile(sourceFile.absolutePath) ?: return null
            sourceFile.delete()
            scaleBitmapForAi(original, maxDim)
        }.getOrNull()
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull() ?: return bitmap
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    private fun scaleBitmapForAi(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (max(width, height) <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / max(width, height).toFloat()
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (width * ratio).toInt().coerceAtLeast(1),
            (height * ratio).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== bitmap) {
            bitmap.recycle()
        }
        return scaled
    }

    private fun encodeCloudDataUri(bitmap: Bitmap): String? {
        var current = scaleBitmapForAi(bitmap, 520)
        var bestResult: String? = null
        val qualities = intArrayOf(78, 66, 54, 42)
        for (q in qualities) {
            val baos = ByteArrayOutputStream()
            current.compress(Bitmap.CompressFormat.JPEG, q, baos)
            val dataUri = "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            bestResult = dataUri
            if (dataUri.length <= CLOUD_PHOTO_TARGET_MAX_CHARS) {
                current.recycle()
                return dataUri
            }
        }
        val smaller = scaleBitmapForAi(current, 360)
        for (q in intArrayOf(68, 52, 38)) {
            val baos = ByteArrayOutputStream()
            smaller.compress(Bitmap.CompressFormat.JPEG, q, baos)
            val dataUri = "data:image/jpeg;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            bestResult = dataUri
            if (dataUri.length <= CLOUD_PHOTO_TARGET_MAX_CHARS) {
                smaller.recycle()
                return dataUri
            }
        }
        smaller.recycle()
        return bestResult?.takeIf { it.length <= CLOUD_PHOTO_HARD_MAX_CHARS }
    }

    fun deletePhotoFile(path: String?) {
        if (path.isNullOrBlank() || isCloudPhoto(path)) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    fun duplicatePhotoFile(context: Context, sourcePath: String?): String? {
        if (sourcePath.isNullOrBlank()) return null
        if (isCloudPhoto(sourcePath)) return sourcePath
        return convertLocalPhotoToCloudDataUri(sourcePath) ?: runCatching {
            val src = File(sourcePath)
            if (!src.exists()) return null
            val photosDir = File(context.filesDir, "product_photos").apply { mkdirs() }
            val outFile = File(photosDir, "prod_${UUID.randomUUID()}.jpg")
            src.copyTo(outFile, overwrite = true)
            outFile.absolutePath
        }.getOrNull()
    }

    fun printProductSheet(
        context: Context,
        priced: PricedRecipe,
        businessName: String
    ) {
        val recipe = priced.recipe
        val b = priced.breakdown
        val photoSrc = recipe.photoPath?.let { path ->
            val trimmed = path.trim()
            when {
                isCloudPhoto(trimmed) -> trimmed
                else -> runCatching {
                    val file = File(trimmed)
                    if (file.exists()) {
                        "data:image/jpeg;base64," + Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                    } else null
                }.getOrNull()
            }
        }

        val sectionsToPrint = RecipeSection.entries.mapNotNull { sec ->
            val secLines = priced.lines.filter { it.section == sec }
            if (secLines.isEmpty()) null else sec to secLines
        }

        val itemRows = if (sectionsToPrint.isEmpty()) {
            """<tr><td colspan="4" class="mut">Nenhum item cadastrado nesta ficha.</td></tr>"""
        } else {
            val showSectionHeaders = sectionsToPrint.size > 1 || sectionsToPrint.first().first != RecipeSection.GERAL
            sectionsToPrint.joinToString("") { (sec, secLines) ->
                val mult = when (sec) {
                    RecipeSection.MASSA -> b.massaMultiplier
                    RecipeSection.RECHEIO -> b.recheioMultiplier
                    RecipeSection.COBERTURA -> b.coberturaMultiplier
                    RecipeSection.GERAL -> 1.0
                }
                val multLabel = if (mult != 1.0) " · ${PricingCalculator.formatQuantity(mult)}x" else ""
                val headerRow = if (showSectionHeaders) {
                    """<tr class="sec-row"><td colspan="4">${escapeHtml(sec.label)}$multLabel</td></tr>"""
                } else ""
                val linesHtml = secLines.joinToString("") { line ->
                    val tipo = if (line.isProduct) "Produto" else "Insumo"
                    val qtdText = if (line.isProduct) {
                        "${PricingCalculator.formatQuantity(line.quantityUsed)} un"
                    } else {
                        "${PricingCalculator.formatQuantity(line.quantityUsed)} ${line.unitUsed.symbol}"
                    }
                    val costDisplay = if (line.sectionMultiplier != 1.0) {
                        "${PricingCalculator.formatBrl(line.effectiveLineCost)} (${PricingCalculator.formatQuantity(line.sectionMultiplier)}x)"
                    } else {
                        PricingCalculator.formatBrl(line.lineCost)
                    }
                    """
                    <tr>
                      <td>${escapeHtml(line.name)}</td>
                      <td class="mut">$tipo</td>
                      <td class="r">$qtdText</td>
                      <td class="r">${escapeHtml(costDisplay)}</td>
                    </tr>
                    """.trimIndent()
                }
                headerRow + linesHtml
            }
        }

        val photoColHtml = if (photoSrc != null) {
            """
            <div class="hd-photo-col">
              <img class="photo" src="${escapeHtml(photoSrc)}" alt="Foto do produto" />
            </div>
            """.trimIndent()
        } else ""

        val notesHtml = if (recipe.notes.isNotBlank()) {
            """
            <div class="sec">
              <div class="st">Observações</div>
              <p class="notes">${escapeHtml(recipe.notes)}</p>
            </div>
            """.trimIndent()
        } else ""

        val singularUnit = PricingCalculator.singularizeYieldUnit(b.yieldUnit)
        val yieldDisplay = PricingCalculator.formatYieldDisplay(b.yieldQuantity, b.yieldUnit)
        val wasteRowHtml = if (b.wasteCost > 0.0) {
            """<tr><td>Perda / Desperdício (${PricingCalculator.formatPercent(b.wastePercent)})</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.wasteCost))}</td></tr>"""
        } else ""

        val gasHeaderMeta = when (b.gasUsageMode) {
            GasUsageMode.OVEN_ONLY -> "<strong>Gás (Forno):</strong> ${b.ovenGasMinutes} min (${b.ovenTempCelsius}°C, ~${PricingCalculator.formatQuantity(b.ovenGasGrams)}g)"
            GasUsageMode.STOVE_ONLY -> "<strong>Gás (Fogão):</strong> ${b.stoveGasMinutes} min (~${PricingCalculator.formatQuantity(b.stoveGasGrams)}g)"
            GasUsageMode.BOTH -> "<strong>Gás:</strong> Forno ${b.ovenGasMinutes}m (${b.ovenTempCelsius}°C) + Fogão ${b.stoveGasMinutes}m (~${PricingCalculator.formatQuantity(b.gasGramsConsumed)}g)"
        }

        val gasSummaryRows = when (b.gasUsageMode) {
            GasUsageMode.BOTH -> """
                <tr><td>Gás Forno (${b.ovenGasMinutes} min · ${b.ovenTempCelsius}°C · ~${PricingCalculator.formatQuantity(b.ovenGasGrams)}g)</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.ovenGasCost))}</td></tr>
                <tr><td>Gás Fogão (${b.stoveGasMinutes} min · ~${PricingCalculator.formatQuantity(b.stoveGasGrams)}g)</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.stoveGasCost))}</td></tr>
            """.trimIndent()
            GasUsageMode.STOVE_ONLY -> """
                <tr><td>Gás Fogão (${b.stoveGasMinutes} min · ~${PricingCalculator.formatQuantity(b.stoveGasGrams)}g)</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.gasCost))}</td></tr>
            """.trimIndent()
            GasUsageMode.OVEN_ONLY -> """
                <tr><td>Gás Forno (${b.totalGasMinutes} min · ${b.ovenTempCelsius}°C · ~${PricingCalculator.formatQuantity(b.gasGramsConsumed)}g)</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.gasCost))}</td></tr>
            """.trimIndent()
        }

        val html = """
            <!DOCTYPE html>
            <html lang="pt-BR">
            <head>
              <meta charset="utf-8" />
              <style>
                body { font-family: sans-serif; color: #231917; margin: 18px; font-size: 13px; }
                .hd { background: #fbeee3; border-radius: 12px; padding: 14px 16px; margin-bottom: 14px; display: flex; gap: 14px; align-items: center; }
                .hd-info { flex: 1; min-width: 0; }
                .hd-photo-col { width: 42%; max-width: 220px; flex-shrink: 0; }
                .biz { font-size: 11px; text-transform: uppercase; letter-spacing: 0.08em; color: #8c6a58; font-weight: 700; }
                .cat { font-size: 11px; text-transform: uppercase; letter-spacing: 0.1em; color: #b83b5e; font-weight: 700; margin-top: 4px; }
                h1 { font-size: 20px; margin: 4px 0 6px; color: #231917; }
                .meta { font-size: 12px; color: #5a4743; line-height: 1.45; }
                .photo { width: 100%; height: 130px; object-fit: cover; border-radius: 10px; display: block; }
                .sec { margin-top: 14px; }
                .st { font-size: 11px; text-transform: uppercase; letter-spacing: 0.08em; color: #8c6a58; font-weight: 700; margin-bottom: 6px; }
                table { width: 100%; border-collapse: collapse; }
                th { text-align: left; font-size: 11px; color: #8c6a58; border-bottom: 1px solid #efd9c8; padding: 6px 4px; }
                td { padding: 7px 4px; border-bottom: 1px solid #f5ebe3; }
                .sec-row td { background: #fff3ea; color: #b83b5e; font-weight: 700; font-size: 11px; text-transform: uppercase; letter-spacing: 0.06em; padding: 6px 8px; }
                .r { text-align: right; white-space: nowrap; }
                .mut { color: #8c6a58; }
                .tot td { font-weight: 700; background: #fbeee3; border-bottom: none; }
                .price-box { margin-top: 16px; background: #fff3ea; border: 1px solid #efd9c8; border-radius: 12px; padding: 14px 16px; display: flex; justify-content: space-between; align-items: center; }
                .pv { font-size: 24px; font-weight: 700; color: #b83b5e; }
                .profit { font-size: 16px; font-weight: 700; color: #2d6a4f; text-align: right; }
                .notes { background: #fafafa; border: 1px solid #eee; border-radius: 8px; padding: 10px; }
              </style>
            </head>
            <body>
              <div class="hd">
                <div class="hd-info">
                  <div class="biz">${escapeHtml(businessName)} · Ficha Técnica</div>
                  <div class="cat">${escapeHtml(recipe.category)}</div>
                  <h1>${escapeHtml(recipe.name)}</h1>
                  <div class="meta">
                    <strong>Rendimento:</strong> ${escapeHtml(yieldDisplay)}<br/>
                    <strong>Mão de obra:</strong> ${recipe.prepTimeMinutes} min · $gasHeaderMeta
                  </div>
                </div>
                $photoColHtml
              </div>
              <div class="sec">
                <div class="st">Ingredientes e Produtos Utilizados</div>
                <table>
                  <thead>
                    <tr>
                      <th>Item</th>
                      <th>Tipo</th>
                      <th class="r">Qtd.</th>
                      <th class="r">Custo Lote</th>
                    </tr>
                  </thead>
                  <tbody>$itemRows</tbody>
                </table>
              </div>
              <div class="sec">
                <div class="st">Resumo Financeiro do Lote</div>
                <table>
                  <tbody>
                    <tr><td>Ingredientes / Produtos</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.ingredientsCost))}</td></tr>
                    $wasteRowHtml
                    $gasSummaryRows
                    <tr><td>Custos indiretos (${PricingCalculator.formatPercent(recipe.overheadPercent)})</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.overheadCost))}</td></tr>
                    <tr><td>Mão de obra (${recipe.prepTimeMinutes} min)</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.laborCost))}</td></tr>
                    <tr><td>Embalagem do lote</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.packagingCost))}</td></tr>
                    <tr class="tot"><td>Custo Total do Lote</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.totalBatchCost))}</td></tr>
                    <tr><td>Custo por ${escapeHtml(singularUnit)}</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.unitCost))}</td></tr>
                    <tr><td>Taxa Maquininha/App (${PricingCalculator.formatPercent(recipe.cardFeePercent)})</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.cardFeeCost))}</td></tr>
                  </tbody>
                </table>
              </div>
              <div class="price-box">
                <div>
                  <div class="st">Preço Sugerido por ${escapeHtml(singularUnit)}</div>
                  <div class="pv">${escapeHtml(PricingCalculator.formatBrl(b.suggestedUnitPrice))}</div>
                </div>
                <div>
                  <div class="st" style="text-align:right">Lucro por ${escapeHtml(singularUnit)} (${PricingCalculator.formatPercent(b.realMarginOnSalePercent)})</div>
                  <div class="profit">${escapeHtml(PricingCalculator.formatBrl(b.profitPerUnit))}</div>
                  <div style="font-size:11px;color:#5a4743;text-align:right">Lote: ${escapeHtml(PricingCalculator.formatBrl(b.finalSellingTotal))} (Lucro: ${escapeHtml(PricingCalculator.formatBrl(b.desiredProfit))})</div>
                </div>
              </div>
              $notesHtml
            </body>
            </html>
        """.trimIndent()

        launchWebPrint(context, "Ficha_Tecnica_${recipe.name.replace(" ", "_")}", html)
    }

    fun printQuoteSheet(
        context: Context,
        pricedQuote: PricedQuote,
        businessName: String
    ) {
        val q = pricedQuote.quote
        val itemRows = pricedQuote.items.joinToString("") { item ->
            val subCost = item.unitCost * item.quantity
            val subSale = item.unitPrice * item.quantity
            """
            <tr>
              <td>${escapeHtml(item.itemName)}</td>
              <td class="r">${item.quantity}</td>
              <td class="r">${escapeHtml(PricingCalculator.formatBrl(item.unitCost))}</td>
              <td class="r">${escapeHtml(PricingCalculator.formatBrl(subCost))}</td>
              <td class="r">${escapeHtml(PricingCalculator.formatBrl(item.unitPrice))}</td>
              <td class="r"><strong>${escapeHtml(PricingCalculator.formatBrl(subSale))}</strong></td>
            </tr>
            """.trimIndent()
        }.ifBlank {
            """<tr><td colspan="6" class="mut">Nenhum produto neste orçamento.</td></tr>"""
        }

        val deliveryHtml = if (q.deliveryFee > 0.0) {
            """
            <tr>
              <td>Taxa de Entrega</td>
              <td class="r">${escapeHtml(PricingCalculator.formatBrl(q.deliveryFee))}</td>
              <td class="r">${escapeHtml(PricingCalculator.formatBrl(q.deliveryFee))}</td>
            </tr>
            """.trimIndent()
        } else ""

        val discountHtml = if (q.discountAmount > 0.0) {
            """
            <tr>
              <td>Desconto aplicado</td>
              <td class="r">—</td>
              <td class="r">- ${escapeHtml(PricingCalculator.formatBrl(q.discountAmount))}</td>
            </tr>
            """.trimIndent()
        } else ""

        val dateHtml = if (q.eventDateText.isNotBlank()) {
            """<strong>Entrega:</strong> ${escapeHtml(q.eventDateText)}"""
        } else {
            """<strong>Orçamento de Encomenda</strong>"""
        }

        val notesHtml = if (q.notes.isNotBlank()) {
            """
            <div class="sec">
              <div class="st">Observações</div>
              <p class="notes">${escapeHtml(q.notes)}</p>
            </div>
            """.trimIndent()
        } else ""

        val profitMargin = if (pricedQuote.totalPrice > 0.0) {
            (pricedQuote.netProfit / pricedQuote.totalPrice) * 100.0
        } else 0.0

        val html = """
            <!DOCTYPE html>
            <html lang="pt-BR">
            <head>
              <meta charset="utf-8" />
              <style>
                body { font-family: sans-serif; color: #231917; margin: 18px; font-size: 13px; }
                .hd { background: #fbeee3; border-radius: 12px; padding: 14px 16px; margin-bottom: 14px; }
                .biz { font-size: 11px; text-transform: uppercase; letter-spacing: 0.08em; color: #8c6a58; font-weight: 700; }
                h1 { font-size: 20px; margin: 4px 0 6px; color: #231917; }
                .meta { font-size: 12px; color: #5a4743; }
                .sec { margin-top: 16px; }
                .st { font-size: 11px; text-transform: uppercase; letter-spacing: 0.08em; color: #8c6a58; font-weight: 700; margin-bottom: 6px; }
                table { width: 100%; border-collapse: collapse; }
                th { text-align: left; font-size: 11px; color: #8c6a58; border-bottom: 1px solid #efd9c8; padding: 6px 4px; }
                td { padding: 7px 4px; border-bottom: 1px solid #f5ebe3; }
                .r { text-align: right; white-space: nowrap; }
                .mut { color: #8c6a58; }
                .tot td { font-weight: 700; background: #fbeee3; border-bottom: none; }
                .summary-grid { margin-top: 16px; display: flex; gap: 10px; }
                .box { flex: 1; background: #fff3ea; border: 1px solid #efd9c8; border-radius: 12px; padding: 12px 14px; }
                .v-cost { font-size: 18px; font-weight: 700; color: #5a4743; }
                .v-sale { font-size: 20px; font-weight: 700; color: #b83b5e; }
                .v-profit { font-size: 18px; font-weight: 700; color: #2d6a4f; }
                .notes { background: #fafafa; border: 1px solid #eee; border-radius: 8px; padding: 10px; }
              </style>
            </head>
            <body>
              <div class="hd">
                <div class="biz">${escapeHtml(businessName)} · Resumo do Orçamento</div>
                <h1>${escapeHtml(q.customerName)}</h1>
                <div class="meta">$dateHtml</div>
              </div>
              <div class="sec">
                <div class="st">Produtos da Encomenda (Custos e Venda)</div>
                <table>
                  <thead>
                    <tr>
                      <th>Produto</th>
                      <th class="r">Qtd.</th>
                      <th class="r">Custo un.</th>
                      <th class="r">Custo total</th>
                      <th class="r">Venda un.</th>
                      <th class="r">Venda total</th>
                    </tr>
                  </thead>
                  <tbody>$itemRows</tbody>
                </table>
              </div>
              <div class="sec">
                <div class="st">Totais Financeiros</div>
                <table>
                  <thead>
                    <tr>
                      <th>Descrição</th>
                      <th class="r">Custo</th>
                      <th class="r">Venda</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr>
                      <td>Subtotal dos produtos</td>
                      <td class="r">${escapeHtml(PricingCalculator.formatBrl(pricedQuote.subtotalCost))}</td>
                      <td class="r">${escapeHtml(PricingCalculator.formatBrl(pricedQuote.subtotalPrice))}</td>
                    </tr>
                    $deliveryHtml
                    $discountHtml
                    <tr class="tot">
                      <td>Total Geral</td>
                      <td class="r">${escapeHtml(PricingCalculator.formatBrl(pricedQuote.totalCost))}</td>
                      <td class="r">${escapeHtml(PricingCalculator.formatBrl(pricedQuote.totalPrice))}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div class="summary-grid">
                <div class="box">
                  <div class="st">Custo Total</div>
                  <div class="v-cost">${escapeHtml(PricingCalculator.formatBrl(pricedQuote.totalCost))}</div>
                </div>
                <div class="box">
                  <div class="st">Valor de Venda</div>
                  <div class="v-sale">${escapeHtml(PricingCalculator.formatBrl(pricedQuote.totalPrice))}</div>
                </div>
                <div class="box">
                  <div class="st">Lucro Líquido (${PricingCalculator.formatPercent(profitMargin)})</div>
                  <div class="v-profit">${escapeHtml(PricingCalculator.formatBrl(pricedQuote.netProfit))}</div>
                </div>
              </div>
              $notesHtml
            </body>
            </html>
        """.trimIndent()

        launchWebPrint(context, "Orcamento_${q.customerName.replace(" ", "_")}", html)
    }

    private fun launchWebPrint(context: Context, jobName: String, html: String) {
        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                    ?: return
                val adapter = webView.createPrintDocumentAdapter(jobName)
                printManager.print(
                    jobName,
                    adapter,
                    PrintAttributes.Builder().build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    fun openWebUrl(context: Context, url: String) {
        val opened = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (!opened) {
            Toast.makeText(context, "Não foi possível abrir o navegador.", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Link copiado: $text", Toast.LENGTH_SHORT).show()
    }

    fun copyPlainText(
        context: Context,
        label: String,
        text: String,
        toastMessage: String = "Texto copiado!"
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }

    fun sharePlainText(context: Context, subject: String, text: String, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, chooserTitle)
        runCatching { context.startActivity(chooser) }
    }

    fun shareWebLink(context: Context, url: String) {
        val text = "Acesse o PrecificaDoce no navegador (Chrome / PC): $url"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "PrecificaDoce Web")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "Compartilhar link do PrecificaDoce Web")
        runCatching { context.startActivity(chooser) }
    }

    data class StockShoppingPrintItem(
        val name: String,
        val brand: String,
        val category: String = "Outros",
        val currentStockText: String,
        val minStockText: String,
        val suggestedBuyText: String,
        val isUrgent: Boolean,
        val estimatedTotal: Double = 0.0
    )

    private fun cleanOptionalBrand(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.equals("null", ignoreCase = true) || trimmed == "—") "" else trimmed
    }

    fun shareToWhatsApp(context: Context, subject: String, text: String) {
        val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in whatsappPackages) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                setPackage(pkg)
            }
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (started) return
        }
        sharePlainText(context, subject, text, "Enviar lista de compras")
    }

    fun printStockShoppingList(
        context: Context,
        businessName: String,
        items: List<StockShoppingPrintItem>
    ) {
        val dateStr = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale("pt", "BR"))
            .format(java.util.Date())
        val grouped = items
            .groupBy { it.category.trim().ifBlank { "Outros" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)

        val rowsHtml = buildString {
            grouped.forEach { (categoryName, catItems) ->
                appendLine(
                    """
                    <tr class="cat-row">
                      <td colspan="6">${escapeHtml(categoryName)} (${catItems.size})</td>
                    </tr>
                    """.trimIndent()
                )
                catItems.sortedBy { it.name.lowercase() }.forEach { item ->
                    val badgeBg = if (item.isUrgent) "#FDECEA" else "#FFF8E1"
                    val badgeColor = if (item.isUrgent) "#B3261E" else "#8D6E00"
                    val badgeLabel = if (item.isUrgent) "URGENTE" else "ATENÇÃO"
                    val brandClean = cleanOptionalBrand(item.brand)
                    val brandHtml = if (brandClean.isNotBlank()) {
                        "<div class='brand'>${escapeHtml(brandClean)}</div>"
                    } else ""
                    appendLine(
                        """
                        <tr>
                          <td class="chk">☐</td>
                          <td>
                            <div class="name">${escapeHtml(item.name)}</div>
                            $brandHtml
                          </td>
                          <td><span class="badge" style="background:$badgeBg;color:$badgeColor;">$badgeLabel</span></td>
                          <td class="num">${escapeHtml(item.currentStockText)}</td>
                          <td class="num">${escapeHtml(item.minStockText)}</td>
                          <td class="num sug">${escapeHtml(item.suggestedBuyText)}</td>
                        </tr>
                        """.trimIndent()
                    )
                }
            }
        }

        val urgentCount = items.count { it.isUrgent }
        val attentionCount = items.size - urgentCount
        val totalEstimated = items.sumOf { it.estimatedTotal.coerceAtLeast(0.0) }
        val estimatedPill = if (totalEstimated > 0.0) {
            "<div class='pill' style='background:#F3E8EC;color:#6E122E;'>Estimado: ${escapeHtml(PricingCalculator.formatBrl(totalEstimated))}</div>"
        } else ""
        val html = """
            <!DOCTYPE html>
            <html lang="pt-BR">
            <head>
              <meta charset="UTF-8" />
              <style>
                body { font-family: sans-serif; color: #2b1e21; margin: 24px; }
                .header { border-bottom: 3px solid #A41D45; padding-bottom: 12px; margin-bottom: 18px; }
                .title { font-size: 22px; font-weight: bold; color: #A41D45; margin: 0; }
                .sub { font-size: 13px; color: #665257; margin-top: 4px; }
                .summary { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 16px; font-size: 13px; }
                .pill { padding: 6px 12px; border-radius: 8px; font-weight: bold; }
                table { width: 100%; border-collapse: collapse; font-size: 13px; }
                th { text-align: left; background: #faf1f3; color: #6e122e; padding: 10px 8px; border-bottom: 2px solid #e4cdd3; }
                td { padding: 9px 8px; border-bottom: 1px solid #eee2e5; vertical-align: middle; }
                .cat-row td { background: #f6eff1; color: #6e122e; font-weight: bold; font-size: 12px; text-transform: uppercase; letter-spacing: 0.5px; padding: 7px 8px; }
                .chk { font-size: 18px; text-align: center; width: 32px; color: #A41D45; }
                .name { font-weight: 600; }
                .brand { font-size: 11px; color: #7a646a; margin-top: 2px; }
                .badge { display: inline-block; padding: 3px 8px; border-radius: 999px; font-size: 10px; font-weight: bold; }
                .num { text-align: right; white-space: nowrap; }
                .sug { font-weight: bold; color: #A41D45; }
              </style>
            </head>
            <body>
              <div class="header">
                <h1 class="title">Lista de Compras — ${escapeHtml(businessName.ifBlank { "PrecificaDoce" })}</h1>
                <div class="sub">Gerada em $dateStr • ${items.size} item(ns) para reposição</div>
              </div>
              <div class="summary">
                <div class="pill" style="background:#FDECEA;color:#B3261E;">Urgente: $urgentCount</div>
                ${if (attentionCount > 0) "<div class='pill' style='background:#FFF8E1;color:#8D6E00;'>Atenção: $attentionCount</div>" else ""}
                $estimatedPill
              </div>
              <table>
                <thead>
                  <tr>
                    <th></th>
                    <th>Produto</th>
                    <th>Status</th>
                    <th class="num">Saldo atual</th>
                    <th class="num">Mínimo</th>
                    <th class="num">Comprar</th>
                  </tr>
                </thead>
                <tbody>
                  $rowsHtml
                </tbody>
              </table>
            </body>
            </html>
        """.trimIndent()

        launchWebPrint(context, "Lista_Compras_Estoque", html)
    }

    private data class LabelPrintMetrics(
        val paddingMm: String,
        val prodNamePt: String,
        val bizPt: String,
        val topGapMm: String,
        val lupaIconPx: Int,
        val lupaAltoPt: String,
        val lupaPillPt: String,
        val lupaPad: String,
        val lupaMarginBottomMm: String,
        val tablePt: String,
        val tableLineHeight: String,
        val tableTitlePt: String,
        val tableSubPt: String,
        val colHeadPt: String,
        val cellPad: String,
        val titlePad: String,
        val subPad: String,
        val footnotePt: String,
        val detailsPt: String,
        val detailsLineHeight: String,
        val ingClamp: Int,
        val algClamp: Int,
        val datesPt: String,
        val valPt: String,
        val datesPadTopMm: String,
        val storagePt: String
    )

    private fun metricsForLabelSize(size: NutritionLabelSize): LabelPrintMetrics = when (size) {
        NutritionLabelSize.SIZE_6X6 -> LabelPrintMetrics(
            paddingMm = "1.6mm",
            prodNamePt = "6.2pt",
            bizPt = "4.5pt",
            topGapMm = "0.7mm",
            lupaIconPx = 11,
            lupaAltoPt = "4.4pt",
            lupaPillPt = "3.7pt",
            lupaPad = "0.5mm 1mm",
            lupaMarginBottomMm = "0.7mm",
            tablePt = "4.5pt",
            tableLineHeight = "1.08",
            tableTitlePt = "5.8pt",
            tableSubPt = "4.1pt",
            colHeadPt = "4.1pt",
            cellPad = "0.38mm 0.7mm",
            titlePad = "0.45mm 0.8mm",
            subPad = "0.35mm 0.8mm",
            footnotePt = "3.55pt",
            detailsPt = "3.7pt",
            detailsLineHeight = "1.12",
            ingClamp = 3,
            algClamp = 2,
            datesPt = "4.6pt",
            valPt = "5pt",
            datesPadTopMm = "0.5mm",
            storagePt = "3.5pt"
        )
        NutritionLabelSize.SIZE_6X8 -> LabelPrintMetrics(
            paddingMm = "2.2mm",
            prodNamePt = "7pt",
            bizPt = "5pt",
            topGapMm = "1mm",
            lupaIconPx = 13,
            lupaAltoPt = "4.9pt",
            lupaPillPt = "4pt",
            lupaPad = "0.7mm 1.2mm",
            lupaMarginBottomMm = "1mm",
            tablePt = "5pt",
            tableLineHeight = "1.16",
            tableTitlePt = "6.4pt",
            tableSubPt = "4.5pt",
            colHeadPt = "4.5pt",
            cellPad = "0.72mm 0.8mm",
            titlePad = "0.7mm 0.9mm",
            subPad = "0.55mm 0.9mm",
            footnotePt = "4pt",
            detailsPt = "4.35pt",
            detailsLineHeight = "1.2",
            ingClamp = 5,
            algClamp = 3,
            datesPt = "5.1pt",
            valPt = "5.7pt",
            datesPadTopMm = "0.8mm",
            storagePt = "4pt"
        )
        NutritionLabelSize.SIZE_6X10 -> LabelPrintMetrics(
            paddingMm = "2.5mm",
            prodNamePt = "7.5pt",
            bizPt = "5.4pt",
            topGapMm = "1.3mm",
            lupaIconPx = 15,
            lupaAltoPt = "5.2pt",
            lupaPillPt = "4.2pt",
            lupaPad = "0.9mm 1.3mm",
            lupaMarginBottomMm = "1.2mm",
            tablePt = "5.2pt",
            tableLineHeight = "1.22",
            tableTitlePt = "6.8pt",
            tableSubPt = "4.8pt",
            colHeadPt = "4.7pt",
            cellPad = "1.15mm 0.85mm",
            titlePad = "0.95mm 1mm",
            subPad = "0.75mm 1mm",
            footnotePt = "4.3pt",
            detailsPt = "4.9pt",
            detailsLineHeight = "1.26",
            ingClamp = 7,
            algClamp = 4,
            datesPt = "5.4pt",
            valPt = "6.2pt",
            datesPadTopMm = "1.1mm",
            storagePt = "4.5pt"
        )
        NutritionLabelSize.SIZE_8X8 -> LabelPrintMetrics(
            paddingMm = "2.6mm",
            prodNamePt = "8.4pt",
            bizPt = "5.9pt",
            topGapMm = "1.1mm",
            lupaIconPx = 15,
            lupaAltoPt = "5.6pt",
            lupaPillPt = "4.8pt",
            lupaPad = "0.8mm 1.4mm",
            lupaMarginBottomMm = "1.1mm",
            tablePt = "6pt",
            tableLineHeight = "1.15",
            tableTitlePt = "7.8pt",
            tableSubPt = "5.4pt",
            colHeadPt = "5.3pt",
            cellPad = "0.62mm 1.1mm",
            titlePad = "0.7mm 1.1mm",
            subPad = "0.55mm 1.1mm",
            footnotePt = "4.7pt",
            detailsPt = "5.1pt",
            detailsLineHeight = "1.2",
            ingClamp = 4,
            algClamp = 3,
            datesPt = "6pt",
            valPt = "6.6pt",
            datesPadTopMm = "0.8mm",
            storagePt = "4.7pt"
        )
    }

    /**
     * Gera e imprime etiqueta(s) no tamanho escolhido (6x6, 6x8, 6x10 ou 8x8 cm)
     * em fonte Helvetica, seguindo o padrão brasileiro ANVISA RDC nº 429/2020 e IN nº 75/2020,
     * com lupa frontal "ALTO EM", ingredientes, alergênicos, glúten/lactose, fabricação e validade.
     */
    fun printNutritionLabel(
        context: Context,
        data: NutritionLabelData,
        businessName: String,
        labelSize: NutritionLabelSize = NutritionLabelSize.SIZE_6X6,
        copiesCount: Int = 1
    ) {
        val m = metricsForLabelSize(labelSize)
        val safeCopies = copiesCount.coerceIn(1, 24)
        val unit = data.unitSymbol
        val portionsText = AnvisaNutritionRules.formatServings(data.servingsPerPackage)
        val portionSizeText = AnvisaNutritionRules.formatGrams(data.servingSize)

        val warnings = data.frontOfPackWarnings
        val lupaHtml = if (warnings.isNotEmpty()) {
            val pills = warnings.joinToString("") { label ->
                "<span class='lupa-pill'>${escapeHtml(label)}</span>"
            }
            """
            <div class="lupa-box">
              <div class="lupa-left">
                <svg viewBox="0 0 24 24" width="${m.lupaIconPx}" height="${m.lupaIconPx}" style="display:block;">
                  <circle cx="10.5" cy="10.5" r="6.5" fill="none" stroke="#000" stroke-width="2.4"/>
                  <line x1="15.3" y1="15.3" x2="21.5" y2="21.5" stroke="#000" stroke-width="2.8" stroke-linecap="round"/>
                </svg>
                <div class="lupa-alto">ALTO EM</div>
              </div>
              <div class="lupa-pills">$pills</div>
            </div>
            """.trimIndent()
        } else ""

        val glutenText = if (data.containsGluten) "CONTÉM GLÚTEN." else "NÃO CONTÉM GLÚTEN."
        val lactoseText = if (data.containsLactose) " CONTÉM LACTOSE." else ""
        val allergensLine = data.allergensText.trim().takeIf { it.isNotBlank() }?.let {
            "<b>${escapeHtml(it)}</b> "
        }.orEmpty()
        val ingredientsLine = data.ingredientsList.trim().takeIf { it.isNotBlank() }?.let {
            "<b>Ingr.:</b> ${escapeHtml(it)}."
        }.orEmpty()
        val batchPart = data.batchCode.trim().takeIf { it.isNotBlank() }?.let {
            " &nbsp;|&nbsp; Lote: <b>${escapeHtml(it)}</b>"
        }.orEmpty()
        val bizPart = businessName.trim().takeIf { it.isNotBlank() }?.let {
            "<span class='biz'>${escapeHtml(it)}</span>"
        }.orEmpty()
        val storageLine = data.storageNote.trim().takeIf { it.isNotBlank() }?.let {
            "<div class='storage'>${escapeHtml(it)}</div>"
        }.orEmpty()

        val labelCardHtml = """
            <div class="label-card">
              <div class="top-row">
                <div class="prod-name">${escapeHtml(data.productName)}</div>
                $bizPart
              </div>
              $lupaHtml
              <table class="nut-table">
                <thead>
                  <tr>
                    <th colspan="4" class="nut-title">INFORMAÇÃO NUTRICIONAL</th>
                  </tr>
                  <tr>
                    <th colspan="4" class="nut-sub">
                      Porções por emb.: <b>$portionsText</b> &nbsp;•&nbsp; Porção: <b>$portionSizeText $unit</b> (${escapeHtml(data.householdMeasure)})
                    </th>
                  </tr>
                  <tr class="col-head">
                    <th class="left"></th>
                    <th>100 $unit</th>
                    <th>$portionSizeText $unit</th>
                    <th>%VD*</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td class="left">Valor energético (kcal)</td>
                    <td>${AnvisaNutritionRules.formatEnergy(data.energyKcal100)}</td>
                    <td>${AnvisaNutritionRules.formatEnergy(data.energyKcalPortion)}</td>
                    <td>${data.vdEnergyPercent()}</td>
                  </tr>
                  <tr>
                    <td class="left">Carboidratos (g)</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.carbsG100)}</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.carbsGPortion)}</td>
                    <td>${data.vdCarbsPercent()}</td>
                  </tr>
                  <tr>
                    <td class="left indent">Açúcares totais (g)</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.totalSugarsG100)}</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.totalSugarsGPortion)}</td>
                    <td></td>
                  </tr>
                  <tr>
                    <td class="left indent2">Açúcares adicionados (g)</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.addedSugarsG100)}</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.addedSugarsGPortion)}</td>
                    <td>${data.vdAddedSugarsPercent()}</td>
                  </tr>
                  <tr>
                    <td class="left">Proteínas (g)</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.proteinsG100)}</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.proteinsGPortion)}</td>
                    <td>${data.vdProteinsPercent()}</td>
                  </tr>
                  <tr>
                    <td class="left">Gorduras totais (g)</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.totalFatsG100)}</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.totalFatsGPortion)}</td>
                    <td>${data.vdTotalFatsPercent()}</td>
                  </tr>
                  <tr>
                    <td class="left indent">Gorduras saturadas (g)</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.saturatedFatsG100)}</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.saturatedFatsGPortion)}</td>
                    <td>${data.vdSaturatedFatsPercent()}</td>
                  </tr>
                  <tr>
                    <td class="left indent">Gorduras trans (g)</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.transFatsG100)}</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.transFatsGPortion)}</td>
                    <td>${data.vdTransFatsPercent()}</td>
                  </tr>
                  <tr>
                    <td class="left">Fibras alimentares (g)</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.fiberG100)}</td>
                    <td>${AnvisaNutritionRules.formatGrams(data.fiberGPortion)}</td>
                    <td>${data.vdFiberPercent()}</td>
                  </tr>
                  <tr>
                    <td class="left">Sódio (mg)</td>
                    <td>${AnvisaNutritionRules.formatMg(data.sodiumMg100)}</td>
                    <td>${AnvisaNutritionRules.formatMg(data.sodiumMgPortion)}</td>
                    <td>${data.vdSodiumPercent()}</td>
                  </tr>
                </tbody>
              </table>
              <div class="footnote">*Percentual de valores diários fornecidos pela porção.</div>
              <div class="details">
                <div class="ing-line">$ingredientsLine</div>
                <div class="alg-line">$allergensLine<b>$glutenText$lactoseText</b></div>
              </div>
              <div class="dates-bar">
                <span>Fab.: <b>${escapeHtml(data.manufactureDate)}</b></span>
                <span class="val">VAL.: <b>${escapeHtml(data.expirationDate)}</b></span>
                $batchPart
              </div>
              $storageLine
            </div>
        """.trimIndent()

        val cardsRepeated = (1..safeCopies).joinToString("\n") { labelCardHtml }
        val html = """
            <!DOCTYPE html>
            <html lang="pt-BR">
            <head>
              <meta charset="UTF-8" />
              <style>
                @page { size: A4; margin: 8mm; }
                * {
                  box-sizing: border-box;
                  font-family: "Helvetica Neue", Helvetica, Arial, sans-serif;
                }
                body {
                  margin: 0;
                  padding: 0;
                  font-family: "Helvetica Neue", Helvetica, Arial, sans-serif;
                  background: #fff;
                  color: #000;
                }
                .sheet-hint {
                  font-size: 8.5pt;
                  color: #555;
                  margin-bottom: 4mm;
                  font-family: "Helvetica Neue", Helvetica, Arial, sans-serif;
                }
                @media print {
                  .sheet-hint { display: none; }
                }
                .grid {
                  display: flex;
                  flex-wrap: wrap;
                  gap: 3mm;
                  align-content: flex-start;
                }
                .label-card {
                  width: ${labelSize.widthMm}mm;
                  height: ${labelSize.heightMm}mm;
                  padding: ${m.paddingMm};
                  border: 0.35mm dashed #888;
                  background: #fff;
                  color: #000;
                  display: flex;
                  flex-direction: column;
                  justify-content: space-between;
                  overflow: hidden;
                  page-break-inside: avoid;
                  break-inside: avoid;
                }
                .top-row {
                  display: flex;
                  justify-content: space-between;
                  align-items: baseline;
                  gap: 1.5mm;
                  margin-bottom: ${m.topGapMm};
                }
                .prod-name {
                  font-size: ${m.prodNamePt};
                  font-weight: 800;
                  text-transform: uppercase;
                  line-height: 1.05;
                  white-space: nowrap;
                  overflow: hidden;
                  text-overflow: ellipsis;
                  flex: 1;
                }
                .biz {
                  font-size: ${m.bizPt};
                  font-weight: 600;
                  white-space: nowrap;
                  color: #000;
                }
                .lupa-box {
                  display: flex;
                  align-items: center;
                  gap: 1.2mm;
                  border: 0.3mm solid #000;
                  border-radius: 0.8mm;
                  padding: ${m.lupaPad};
                  margin-bottom: ${m.lupaMarginBottomMm};
                  background: #fff;
                }
                .lupa-left {
                  display: flex;
                  align-items: center;
                  gap: 0.6mm;
                  flex-shrink: 0;
                }
                .lupa-alto {
                  font-size: ${m.lupaAltoPt};
                  font-weight: 900;
                  line-height: 1;
                  white-space: nowrap;
                }
                .lupa-pills {
                  display: flex;
                  flex-wrap: wrap;
                  gap: 0.6mm;
                  flex: 1;
                }
                .lupa-pill {
                  background: #000;
                  color: #fff;
                  font-size: ${m.lupaPillPt};
                  font-weight: 800;
                  padding: 0.28mm 0.85mm;
                  border-radius: 0.4mm;
                  line-height: 1.1;
                  white-space: nowrap;
                }
                .nut-table {
                  width: 100%;
                  border-collapse: collapse;
                  border: 0.35mm solid #000;
                  font-size: ${m.tablePt};
                  line-height: ${m.tableLineHeight};
                }
                .nut-table th, .nut-table td {
                  border: 0.18mm solid #000;
                  padding: ${m.cellPad};
                  text-align: center;
                  color: #000;
                }
                .nut-table th.nut-title {
                  font-size: ${m.tableTitlePt};
                  font-weight: 900;
                  letter-spacing: 0.08mm;
                  text-align: left;
                  padding: ${m.titlePad};
                  border-bottom: 0.35mm solid #000;
                }
                .nut-table th.nut-sub {
                  font-size: ${m.tableSubPt};
                  font-weight: 400;
                  text-align: left;
                  padding: ${m.subPad};
                  border-bottom: 0.3mm solid #000;
                  line-height: 1.15;
                }
                .nut-table tr.col-head th {
                  font-weight: 700;
                  font-size: ${m.colHeadPt};
                  border-bottom: 0.3mm solid #000;
                }
                .nut-table .left {
                  text-align: left;
                  white-space: nowrap;
                }
                .nut-table .indent { padding-left: 1.6mm; }
                .nut-table .indent2 { padding-left: 2.6mm; }
                .footnote {
                  font-size: ${m.footnotePt};
                  line-height: 1.08;
                  margin-top: 0.5mm;
                  color: #000;
                }
                .details {
                  font-size: ${m.detailsPt};
                  line-height: ${m.detailsLineHeight};
                  margin-top: 0.65mm;
                  color: #000;
                }
                .ing-line {
                  display: -webkit-box;
                  -webkit-line-clamp: ${m.ingClamp};
                  -webkit-box-orient: vertical;
                  overflow: hidden;
                }
                .alg-line {
                  margin-top: 0.4mm;
                  display: -webkit-box;
                  -webkit-line-clamp: ${m.algClamp};
                  -webkit-box-orient: vertical;
                  overflow: hidden;
                }
                .dates-bar {
                  margin-top: 0.55mm;
                  border-top: 0.3mm solid #000;
                  padding-top: ${m.datesPadTopMm};
                  font-size: ${m.datesPt};
                  display: flex;
                  justify-content: space-between;
                  align-items: center;
                  white-space: nowrap;
                }
                .dates-bar .val {
                  font-size: ${m.valPt};
                }
                .storage {
                  font-size: ${m.storagePt};
                  line-height: 1.08;
                  text-align: center;
                  margin-top: 0.25mm;
                  white-space: nowrap;
                  overflow: hidden;
                  text-overflow: ellipsis;
                }
              </style>
            </head>
            <body>
              <div class="sheet-hint">
                Etiquetas ANVISA ${labelSize.displayLabel} (Helvetica) — até ${labelSize.perA4PageHint} por folha A4. Imprima em escala <b>100% (tamanho real)</b> e recorte nas linhas pontilhadas.
              </div>
              <div class="grid">
                $cardsRepeated
              </div>
            </body>
            </html>
        """.trimIndent()

        val safeName = data.productName.replace(Regex("[^A-Za-z0-9_-]+"), "_").take(30)
        launchWebPrint(context, "Etiqueta_Nutricional_${labelSize.fileTag}_$safeName", html)
    }

    private fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}
