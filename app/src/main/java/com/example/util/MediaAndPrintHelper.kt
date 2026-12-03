package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.domain.PricingCalculator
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

    fun persistResizedPhotoFromUri(context: Context, sourceUri: Uri): String? {
        return runCatching {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            val original = input.use { BitmapFactory.decodeStream(it) } ?: return null
            saveResizedBitmap(context, original)
        }.getOrNull()
    }

    fun persistResizedPhotoFromFile(context: Context, sourceFile: File): String? {
        return runCatching {
            val original = BitmapFactory.decodeFile(sourceFile.absolutePath) ?: return null
            val savedPath = saveResizedBitmap(context, original)
            sourceFile.delete()
            savedPath
        }.getOrNull()
    }

    private fun saveResizedBitmap(context: Context, bitmap: Bitmap): String {
        val maxDim = 1080
        val width = bitmap.width
        val height = bitmap.height
        val scaled = if (max(width, height) > maxDim) {
            val ratio = maxDim.toFloat() / max(width, height).toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (width * ratio).toInt().coerceAtLeast(1),
                (height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        val photosDir = File(context.filesDir, "product_photos").apply { mkdirs() }
        val outFile = File(photosDir, "prod_${UUID.randomUUID()}.jpg")
        FileOutputStream(outFile).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        }
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return outFile.absolutePath
    }

    fun deletePhotoFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    fun duplicatePhotoFile(context: Context, sourcePath: String?): String? {
        if (sourcePath.isNullOrBlank()) return null
        return runCatching {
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
        val photoBase64 = recipe.photoPath?.let { path ->
            runCatching {
                val file = File(path)
                if (file.exists()) {
                    val bytes = file.readBytes()
                    Base64.encodeToString(bytes, Base64.NO_WRAP)
                } else null
            }.getOrNull()
        }

        val itemRows = priced.lines.joinToString("") { line ->
            val tipo = if (line.isProduct) "Produto" else "Insumo"
            val qtdText = if (line.isProduct) {
                "${PricingCalculator.formatQuantity(line.quantityUsed)} un"
            } else {
                "${PricingCalculator.formatQuantity(line.quantityUsed)} ${line.unitUsed.symbol}"
            }
            """
            <tr>
              <td>${escapeHtml(line.name)}</td>
              <td class="mut">$tipo</td>
              <td class="r">$qtdText</td>
              <td class="r">${escapeHtml(PricingCalculator.formatBrl(line.lineCost))}</td>
            </tr>
            """.trimIndent()
        }.ifBlank {
            """<tr><td colspan="4" class="mut">Nenhum item cadastrado nesta ficha.</td></tr>"""
        }

        val photoColHtml = if (photoBase64 != null) {
            """
            <div class="hd-photo-col">
              <img class="photo" src="data:image/jpeg;base64,$photoBase64" alt="Foto do produto" />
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
                    <strong>Mão de obra:</strong> ${recipe.prepTimeMinutes} min · <strong>Gás:</strong> ${b.totalGasMinutes} min (${b.ovenTempCelsius}°C, ~${PricingCalculator.formatQuantity(b.gasGramsConsumed)}g)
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
                    <tr><td>Gás (${b.totalGasMinutes} min · ${b.ovenTempCelsius}°C · ~${PricingCalculator.formatQuantity(b.gasGramsConsumed)}g)</td><td class="r">${escapeHtml(PricingCalculator.formatBrl(b.gasCost))}</td></tr>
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

        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                    ?: return
                val jobName = "Ficha_Tecnica_${recipe.name.replace(" ", "_")}"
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

    private fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}
