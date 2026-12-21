package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import com.example.domain.AnvisaNutritionRules
import com.example.domain.NutritionLabelData
import com.example.domain.NutritionLabelSize
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Renderizador vetorial exato para etiquetas nutricionais ANVISA (RDC 429/2020 e IN 75/2020).
 *
 * - Usa unidades PostScript exatas (1 mm = 72 / 25.4 pt) no PdfDocument para garantir que
 *   6×6 cm, 6×8 cm, 6×10 cm e 8×8 cm saiam com dimensões físicas reais na régua (sem encolhimento).
 * - Faz auto-ajuste por busca binária da maior fonte Helvetica legível que acomoda 100% do
 *   conteúdo (tabela, lupa, ingredientes completos, alergênicos, Fab./VAL./Lote e conservação)
 *   dentro do esquadro, sem cortar nada.
 * - O mesmo método drawLabel() também desenha a prévia ao vivo em Jetpack Compose.
 */
object NutritionLabelPdfRenderer {

    const val MM_TO_PT = 72f / 25.4f

    private val helveticaRegular: Typeface by lazy {
        Typeface.create("Helvetica", Typeface.NORMAL)
    }
    private val helveticaBold: Typeface by lazy {
        Typeface.create("Helvetica", Typeface.BOLD)
    }

    private data class TableRow(
        val label: String,
        val col100: String,
        val colPortion: String,
        val colVd: String,
        val indentLevel: Int = 0
    )

    private data class LabelLayoutPlan(
        val scale: Float,
        val pxPerPt: Float,
        val pxPerMm: Float,
        val pad: Float,
        val innerW: Float,
        val innerH: Float,
        val topRowH: Float,
        val titleLineH: Float,
        val bizWidth: Float,
        val lupaHeight: Float,
        val lupaLines: List<List<Pair<String, Float>>>,
        val lupaLeftW: Float,
        val tableTitleH: Float,
        val tableSubLayout: StaticLayout,
        val tableColHeadH: Float,
        val tableRowH: Float,
        val tableExtraRowPad: Float,
        val footnoteLayout: StaticLayout,
        val ingredientsLayout: StaticLayout?,
        val allergensLayout: StaticLayout,
        val datesSingleLine: Boolean,
        val datesLine1H: Float,
        val datesLine2H: Float,
        val storageLayout: StaticLayout?,
        val sectionGap: Float,
        val extraDistributeGap: Float,
        val totalContentH: Float
    )

    fun printLabelPdf(
        context: Context,
        data: NutritionLabelData,
        businessName: String,
        labelSize: NutritionLabelSize,
        copiesCount: Int
    ) {
        val safeCopies = copiesCount.coerceIn(1, 24)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val safeName = data.productName.replace(Regex("[^A-Za-z0-9_-]+"), "_").take(30)
        val jobName = "Etiqueta_Nutricional_${labelSize.fileTag}_$safeName"

        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setResolution(PrintAttributes.Resolution("pdf_300", "PDF 300 DPI", 300, 300))
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build()

        printManager.print(
            jobName,
            NutritionLabelPrintAdapter(
                jobName = jobName,
                data = data,
                businessName = businessName,
                labelSize = labelSize,
                copiesCount = safeCopies
            ),
            attrs
        )
    }

    private class NutritionLabelPrintAdapter(
        private val jobName: String,
        private val data: NutritionLabelData,
        private val businessName: String,
        private val labelSize: NutritionLabelSize,
        private val copiesCount: Int
    ) : PrintDocumentAdapter() {

        private var pageWidthPt: Int = (210f * MM_TO_PT).roundToInt() // 595 pt (A4)
        private var pageHeightPt: Int = (297f * MM_TO_PT).roundToInt() // 842 pt (A4)
        private var totalPages: Int = 1

        private fun computeGrid(): GridSpec {
            val labelW = labelSize.widthMm * MM_TO_PT
            val labelH = labelSize.heightMm * MM_TO_PT
            val gapMm = if (labelSize.widthMm >= 80 || labelSize.heightMm >= 100) 4f else 3f
            val gap = gapMm * MM_TO_PT
            val sideMargin = 5f * MM_TO_PT
            val topHeaderArea = 12f * MM_TO_PT // espaço para legenda discreta no topo
            val bottomMargin = 6f * MM_TO_PT

            val usableW = (pageWidthPt - 2f * sideMargin).coerceAtLeast(labelW)
            val usableH = (pageHeightPt - topHeaderArea - bottomMargin).coerceAtLeast(labelH)

            val cols = max(1, ((usableW + gap) / (labelW + gap)).toInt())
            val rows = max(1, ((usableH + gap) / (labelH + gap)).toInt())
            val perPage = cols * rows

            val gridTotalW = cols * labelW + (cols - 1) * gap
            val startX = ((pageWidthPt - gridTotalW) / 2f).coerceAtLeast(sideMargin)
            val startY = topHeaderArea

            return GridSpec(
                cols = cols,
                rows = rows,
                perPage = perPage,
                labelW = labelW,
                labelH = labelH,
                gap = gap,
                startX = startX,
                startY = startY
            )
        }

        private data class GridSpec(
            val cols: Int,
            val rows: Int,
            val perPage: Int,
            val labelW: Float,
            val labelH: Float,
            val gap: Float,
            val startX: Float,
            val startY: Float
        )

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }

            // Mantém o tamanho físico exato da etiqueta em pontos PostScript independentemente do papel (A4 ou Carta).
            val media = newAttributes.mediaSize
            if (media != null) {
                pageWidthPt = (media.widthMils / 1000f * 72f).roundToInt().coerceAtLeast(240)
                pageHeightPt = (media.heightMils / 1000f * 72f).roundToInt().coerceAtLeast(300)
            }

            val grid = computeGrid()
            totalPages = max(1, ceil(copiesCount.toDouble() / grid.perPage.toDouble()).toInt())

            val info = PrintDocumentInfo.Builder("$jobName.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(totalPages)
                .build()

            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val pdf = PdfDocument()
            try {
                val grid = computeGrid()
                val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(95, 95, 95)
                    textSize = 7.2f
                    typeface = helveticaRegular
                    textAlign = Paint.Align.CENTER
                }

                for (pageIndex in 0 until totalPages) {
                    if (cancellationSignal?.isCanceled == true) {
                        pdf.close()
                        callback.onWriteCancelled()
                        return
                    }

                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageIndex + 1).create()
                    val page = pdf.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    canvas.drawText(
                        "Etiquetas ANVISA ${labelSize.displayLabel} (escala real 1:1 • Helvetica) — recorte nas linhas pontilhadas",
                        pageWidthPt / 2f,
                        7.5f * MM_TO_PT,
                        hintPaint
                    )

                    val startIndex = pageIndex * grid.perPage
                    val endIndex = min(copiesCount, startIndex + grid.perPage)
                    for (idx in startIndex until endIndex) {
                        val local = idx - startIndex
                        val col = local % grid.cols
                        val row = local / grid.cols
                        val left = grid.startX + col * (grid.labelW + grid.gap)
                        val top = grid.startY + row * (grid.labelH + grid.gap)
                        val rect = RectF(left, top, left + grid.labelW, top + grid.labelH)

                        drawLabel(
                            canvas = canvas,
                            rect = rect,
                            data = data,
                            businessName = businessName,
                            labelSize = labelSize,
                            drawCutBorder = true
                        )
                    }

                    pdf.finishPage(page)
                }

                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdf.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                pdf.close()
            }
        }
    }

    /**
     * Desenha uma única etiqueta exatamente dentro de [rect] (qualquer escala: PDF real ou prévia na tela).
     * Todas as fontes e linhas escalam proporcionalmente a `rect.width() / labelSize.widthMm`.
     */
    fun drawLabel(
        canvas: Canvas,
        rect: RectF,
        data: NutritionLabelData,
        businessName: String,
        labelSize: NutritionLabelSize,
        drawCutBorder: Boolean = true
    ) {
        val pxPerMm = rect.width() / labelSize.widthMm.toFloat()
        val pxPerPt = pxPerMm / MM_TO_PT

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRect(rect, bgPaint)

        val rows = buildRows(data)
        val unit = data.unitSymbol
        val warnings = data.frontOfPackWarnings
        val cleanBiz = businessName.trim()
        val cleanIngredients = data.ingredientsList.trim()
        val cleanAllergens = data.allergensText.trim()
        val cleanBatch = data.batchCode.trim()
        val cleanStorage = data.storageNote.trim()
        val glutenText = if (data.containsGluten) "CONTÉM GLÚTEN." else "NÃO CONTÉM GLÚTEN."
        val lactoseText = if (data.containsLactose) " CONTÉM LACTOSE." else ""

        // Busca binária para encontrar a MAIOR escala onde 100% do conteúdo cabe dentro do esquadro.
        var lo = 0.50f
        var hi = 1.48f
        var bestPlan = buildPlan(
            scale = lo,
            rect = rect,
            pxPerMm = pxPerMm,
            pxPerPt = pxPerPt,
            data = data,
            rows = rows,
            unit = unit,
            warnings = warnings,
            cleanBiz = cleanBiz,
            cleanIngredients = cleanIngredients,
            cleanAllergens = cleanAllergens,
            glutenText = glutenText,
            lactoseText = lactoseText,
            cleanBatch = cleanBatch,
            cleanStorage = cleanStorage
        ).plan
        repeat(14) {
            val mid = (lo + hi) * 0.5f
            val candidate = buildPlan(
                scale = mid,
                rect = rect,
                pxPerMm = pxPerMm,
                pxPerPt = pxPerPt,
                data = data,
                rows = rows,
                unit = unit,
                warnings = warnings,
                cleanBiz = cleanBiz,
                cleanIngredients = cleanIngredients,
                cleanAllergens = cleanAllergens,
                glutenText = glutenText,
                lactoseText = lactoseText,
                cleanBatch = cleanBatch,
                cleanStorage = cleanStorage
            )
            if (candidate.fits) {
                bestPlan = candidate.plan
                lo = mid
            } else {
                hi = mid
            }
        }

        val p = bestPlan
        val s = p.scale
        val left = rect.left + p.pad
        val right = rect.right - p.pad
        val width = p.innerW
        var y = rect.top + p.pad

        // Recorte de segurança suave no limite da etiqueta
        val saveCount = canvas.save()
        canvas.clipRect(rect)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = helveticaRegular
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = helveticaBold
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }

        // 1. Cabeçalho (Nome do produto + Confeitaria)
        boldPaint.textSize = 7.4f * s * pxPerPt
        boldPaint.textAlign = Paint.Align.LEFT
        val prodTitle = data.productName.uppercase()
        val maxProdW = if (cleanBiz.isNotBlank()) (width - p.bizWidth - 1.5f * pxPerMm).coerceAtLeast(width * 0.55f) else width
        val prodDisplay = ellipsizeText(prodTitle, boldPaint, maxProdW)
        val prodFm = boldPaint.fontMetrics
        canvas.drawText(prodDisplay, left, y - prodFm.ascent, boldPaint)

        if (cleanBiz.isNotBlank()) {
            textPaint.textSize = 5.2f * s * pxPerPt
            textPaint.typeface = helveticaBold
            textPaint.textAlign = Paint.Align.RIGHT
            val bizDisplay = ellipsizeText(cleanBiz, textPaint, width * 0.36f)
            canvas.drawText(bizDisplay, right, y - prodFm.ascent, textPaint)
            textPaint.typeface = helveticaRegular
            textPaint.textAlign = Paint.Align.LEFT
        }
        y += p.topRowH + p.sectionGap + p.extraDistributeGap * 0.35f

        // 2. Lupa frontal "ALTO EM"
        if (warnings.isNotEmpty()) {
            val lupaRect = RectF(left, y, right, y + p.lupaHeight)
            strokePaint.strokeWidth = 0.28f * pxPerMm
            val corner = 0.7f * pxPerMm
            canvas.drawRoundRect(lupaRect, corner, corner, strokePaint)

            val padH = 1.0f * pxPerMm
            val iconSize = (3.1f * s * pxPerMm).coerceAtMost(p.lupaHeight - 1.2f * pxPerMm).coerceAtLeast(2.2f * pxPerMm)
            val iconLeft = left + padH
            val iconCy = lupaRect.centerY()
            val circleR = iconSize * 0.31f
            val circleCx = iconLeft + iconSize * 0.38f
            val circleCy = iconCy - iconSize * 0.08f
            strokePaint.strokeWidth = (0.36f * s * pxPerMm).coerceAtLeast(0.22f * pxPerMm)
            strokePaint.strokeCap = Paint.Cap.ROUND
            canvas.drawCircle(circleCx, circleCy, circleR, strokePaint)
            canvas.drawLine(
                circleCx + circleR * 0.68f,
                circleCy + circleR * 0.68f,
                iconLeft + iconSize * 0.92f,
                iconCy + iconSize * 0.42f,
                strokePaint
            )

            boldPaint.textSize = 5.1f * s * pxPerPt
            boldPaint.textAlign = Paint.Align.LEFT
            val altoFm = boldPaint.fontMetrics
            val altoBaseline = lupaRect.centerY() - (altoFm.ascent + altoFm.descent) / 2f
            canvas.drawText("ALTO EM", iconLeft + iconSize + 0.55f * pxPerMm, altoBaseline, boldPaint)

            val pillFontSize = 4.4f * s * pxPerPt
            boldPaint.textSize = pillFontSize
            val pillFm = boldPaint.fontMetrics
            val pillTextH = pillFm.descent - pillFm.ascent
            val pillPadV = 0.32f * s * pxPerMm
            val pillPadH = 0.75f * s * pxPerMm
            val pillH = pillTextH + 2f * pillPadV
            val pillGapY = 0.4f * s * pxPerMm
            val totalPillsH = p.lupaLines.size * pillH + (p.lupaLines.size - 1) * pillGapY
            var pillY = lupaRect.centerY() - totalPillsH / 2f
            val pillsStartX = left + p.lupaLeftW

            p.lupaLines.forEach { line ->
                var px = pillsStartX
                line.forEach { (label, pillW) ->
                    val pillRect = RectF(px, pillY, px + pillW, pillY + pillH)
                    canvas.drawRoundRect(pillRect, 0.35f * pxPerMm, 0.35f * pxPerMm, fillPaint)
                    boldPaint.color = Color.WHITE
                    canvas.drawText(
                        label,
                        px + pillPadH,
                        pillRect.centerY() - (pillFm.ascent + pillFm.descent) / 2f,
                        boldPaint
                    )
                    boldPaint.color = Color.BLACK
                    px += pillW + 0.55f * s * pxPerMm
                }
                pillY += pillH + pillGapY
            }

            y += p.lupaHeight + p.sectionGap + p.extraDistributeGap * 0.45f
        }

        // 3. Tabela Nutricional Oficial ANVISA (4 colunas)
        val tableTop = y
        val col0W = width * 0.575f
        val col1W = width * 0.145f
        val col2W = width * 0.145f
        val col3W = width - col0W - col1W - col2W
        val xCol1 = left + col0W
        val xCol2 = xCol1 + col1W
        val xCol3 = xCol2 + col2W

        // Título: INFORMAÇÃO NUTRICIONAL
        boldPaint.textSize = 6.9f * s * pxPerPt
        boldPaint.textAlign = Paint.Align.LEFT
        val titleFm = boldPaint.fontMetrics
        canvas.drawText(
            "INFORMAÇÃO NUTRICIONAL",
            left + 0.85f * pxPerMm,
            y + (p.tableTitleH - (titleFm.descent - titleFm.ascent)) / 2f - titleFm.ascent,
            boldPaint
        )
        y += p.tableTitleH

        strokePaint.strokeWidth = 0.28f * pxPerMm
        canvas.drawLine(left, y, right, y, strokePaint)

        // Subtítulo: Porções por embalagem
        canvas.save()
        canvas.translate(left + 0.85f * pxPerMm, y + 0.35f * s * pxPerMm)
        p.tableSubLayout.draw(canvas)
        canvas.restore()
        y += p.tableSubLayout.height + 0.7f * s * pxPerMm

        canvas.drawLine(left, y, right, y, strokePaint)

        // Cabeçalho das colunas
        val colHeadTop = y
        val portionLabel = "${AnvisaNutritionRules.formatGrams(data.servingSize)} $unit"
        boldPaint.textSize = 5.0f * s * pxPerPt
        boldPaint.textAlign = Paint.Align.CENTER
        val chFm = boldPaint.fontMetrics
        val chBase = y + (p.tableColHeadH - (chFm.descent - chFm.ascent)) / 2f - chFm.ascent
        canvas.drawText("100 $unit", xCol1 + col1W / 2f, chBase, boldPaint)
        canvas.drawText(portionLabel, xCol2 + col2W / 2f, chBase, boldPaint)
        canvas.drawText("%VD*", xCol3 + col3W / 2f, chBase, boldPaint)
        y += p.tableColHeadH

        canvas.drawLine(left, y, right, y, strokePaint)

        // Linhas obrigatórias
        val rowFontSize = 5.45f * s * pxPerPt
        val rowH = p.tableRowH + p.tableExtraRowPad
        val rowLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 0.16f * pxPerMm
        }
        rows.forEachIndexed { index, r ->
            val rTop = y
            textPaint.textSize = rowFontSize
            val rFm = textPaint.fontMetrics
            val rBase = rTop + (rowH - (rFm.descent - rFm.ascent)) / 2f - rFm.ascent

            val indentX = when (r.indentLevel) {
                1 -> 1.5f * pxPerMm
                2 -> 2.7f * pxPerMm
                else -> 0f
            }
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(r.label, left + 0.85f * pxPerMm + indentX, rBase, textPaint)

            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(r.col100, xCol1 + col1W / 2f, rBase, textPaint)
            canvas.drawText(r.colPortion, xCol2 + col2W / 2f, rBase, textPaint)
            canvas.drawText(r.colVd, xCol3 + col3W / 2f, rBase, textPaint)

            y += rowH
            if (index < rows.lastIndex) {
                canvas.drawLine(left, y, right, y, rowLinePaint)
            }
        }
        val tableBottom = y

        // Divisórias verticais e borda externa da tabela
        canvas.drawLine(xCol1, colHeadTop, xCol1, tableBottom, rowLinePaint)
        canvas.drawLine(xCol2, colHeadTop, xCol2, tableBottom, rowLinePaint)
        canvas.drawLine(xCol3, colHeadTop, xCol3, tableBottom, rowLinePaint)
        strokePaint.strokeWidth = 0.32f * pxPerMm
        canvas.drawRect(left, tableTop, right, tableBottom, strokePaint)

        y += p.sectionGap * 0.7f

        // 4. Nota de rodapé obrigatória
        canvas.save()
        canvas.translate(left, y)
        p.footnoteLayout.draw(canvas)
        canvas.restore()
        y += p.footnoteLayout.height + p.sectionGap + p.extraDistributeGap * 0.55f

        // 5. Ingredientes (COMPLETOS, sem corte)
        p.ingredientsLayout?.let { ing ->
            canvas.save()
            canvas.translate(left, y)
            ing.draw(canvas)
            canvas.restore()
            y += ing.height + 0.55f * s * pxPerMm
        }

        // 6. Alergênicos + Glúten/Lactose (COMPLETOS, sem corte)
        canvas.save()
        canvas.translate(left, y)
        p.allergensLayout.draw(canvas)
        canvas.restore()
        y += p.allergensLayout.height + p.sectionGap + p.extraDistributeGap * 0.45f

        // 7. Barra inferior de Fabricação, Validade e Lote (ancorada perto do rodapé)
        val storageBlockH = p.storageLayout?.let { it.height + 0.45f * s * pxPerMm } ?: 0f
        val datesBlockH = p.datesLine1H + p.datesLine2H + 0.65f * s * pxPerMm
        val bottomAnchorY = rect.bottom - p.pad - storageBlockH - datesBlockH
        val datesLineY = max(y, bottomAnchorY)

        strokePaint.strokeWidth = 0.25f * pxPerMm
        canvas.drawLine(left, datesLineY, right, datesLineY, strokePaint)
        val dy = datesLineY + 0.65f * s * pxPerMm

        val fabText = "Fab.: ${data.manufactureDate}"
        val valText = "VAL.: ${data.expirationDate}"
        val loteText = if (cleanBatch.isNotBlank()) "Lote: $cleanBatch" else ""

        textPaint.textSize = 5.45f * s * pxPerPt
        boldPaint.textSize = 5.85f * s * pxPerPt
        val dFm = boldPaint.fontMetrics
        val dBase = dy - dFm.ascent

        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(fabText, left, dBase, textPaint)

        if (p.datesSingleLine) {
            if (loteText.isNotBlank()) {
                boldPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(valText, left + width * 0.50f, dBase, boldPaint)
                textPaint.textAlign = Paint.Align.RIGHT
                textPaint.textSize = 5.15f * s * pxPerPt
                canvas.drawText(loteText, right, dBase, textPaint)
            } else {
                boldPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(valText, right, dBase, boldPaint)
            }
        } else {
            boldPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(valText, right, dBase, boldPaint)
            if (loteText.isNotBlank()) {
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.textSize = 5.05f * s * pxPerPt
                canvas.drawText(loteText, left + width / 2f, dBase + p.datesLine1H, textPaint)
            }
        }

        p.storageLayout?.let { st ->
            canvas.save()
            canvas.translate(left, dy + p.datesLine1H + p.datesLine2H + 0.3f * s * pxPerMm)
            st.draw(canvas)
            canvas.restore()
        }

        canvas.restoreToCount(saveCount)

        // Linha pontilhada de corte EXATAMENTE na medida física do esquadro
        if (drawCutBorder) {
            val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(120, 120, 120)
                style = Paint.Style.STROKE
                strokeWidth = 0.25f * pxPerMm
                pathEffect = DashPathEffect(floatArrayOf(1.6f * pxPerMm, 1.2f * pxPerMm), 0f)
            }
            canvas.drawRect(rect, cutPaint)
        }
    }

    private data class PlanResult(val plan: LabelLayoutPlan, val fits: Boolean)

    private fun buildPlan(
        scale: Float,
        rect: RectF,
        pxPerMm: Float,
        pxPerPt: Float,
        data: NutritionLabelData,
        rows: List<TableRow>,
        unit: String,
        warnings: List<String>,
        cleanBiz: String,
        cleanIngredients: String,
        cleanAllergens: String,
        glutenText: String,
        lactoseText: String,
        cleanBatch: String,
        cleanStorage: String
    ): PlanResult {
        val pad = (1.65f + (scale - 0.5f).coerceAtLeast(0f) * 0.45f) * pxPerMm
        val innerW = (rect.width() - 2f * pad).coerceAtLeast(10f)
        val innerH = (rect.height() - 2f * pad).coerceAtLeast(10f)
        val sectionGap = 0.72f * scale * pxPerMm

        val boldMeasure = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = helveticaBold }
        val regMeasure = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = helveticaRegular }

        // 1. Top row
        boldMeasure.textSize = 7.4f * scale * pxPerPt
        val titleLineH = boldMeasure.fontMetrics.let { it.descent - it.ascent }
        regMeasure.typeface = helveticaBold
        regMeasure.textSize = 5.2f * scale * pxPerPt
        val bizWidth = if (cleanBiz.isNotBlank()) min(regMeasure.measureText(cleanBiz), innerW * 0.36f) else 0f
        regMeasure.typeface = helveticaRegular

        // 2. Lupa ALTO EM (quebra pílulas em 1 ou 2 linhas se necessário)
        var lupaH = 0f
        var lupaLeftW = 0f
        val lupaLines = mutableListOf<List<Pair<String, Float>>>()
        var lupaFits = true
        if (warnings.isNotEmpty()) {
            val iconSize = 3.1f * scale * pxPerMm
            boldMeasure.textSize = 5.1f * scale * pxPerPt
            val altoW = boldMeasure.measureText("ALTO EM")
            lupaLeftW = 1.0f * pxPerMm + iconSize + 0.55f * pxPerMm + altoW + 0.9f * pxPerMm
            val availPillsW = (innerW - lupaLeftW - 0.8f * pxPerMm).coerceAtLeast(1f)

            val pillFontSize = 4.4f * scale * pxPerPt
            boldMeasure.textSize = pillFontSize
            val pillFm = boldMeasure.fontMetrics
            val pillH = (pillFm.descent - pillFm.ascent) + 0.64f * scale * pxPerMm
            val pillPadH = 0.75f * scale * pxPerMm
            val pillGapX = 0.55f * scale * pxPerMm
            val pillGapY = 0.4f * scale * pxPerMm

            var currentLine = mutableListOf<Pair<String, Float>>()
            var currentX = 0f
            warnings.forEach { w ->
                val pw = boldMeasure.measureText(w) + 2f * pillPadH
                if (pw > availPillsW) lupaFits = false
                if (currentLine.isNotEmpty() && currentX + pillGapX + pw > availPillsW) {
                    lupaLines.add(currentLine)
                    currentLine = mutableListOf(w to pw)
                    currentX = pw
                } else {
                    if (currentLine.isNotEmpty()) currentX += pillGapX
                    currentLine.add(w to pw)
                    currentX += pw
                }
            }
            if (currentLine.isNotEmpty()) lupaLines.add(currentLine)
            lupaH = lupaLines.size * pillH + (lupaLines.size - 1) * pillGapY + 0.9f * scale * pxPerMm
        }

        // 3. Tabela Nutricional
        val col0W = innerW * 0.575f
        val col1W = innerW * 0.145f
        val col2W = innerW * 0.145f
        val col3W = innerW - col0W - col1W - col2W

        boldMeasure.textSize = 6.9f * scale * pxPerPt
        val tableTitleTextW = boldMeasure.measureText("INFORMAÇÃO NUTRICIONAL")
        val tableTitleFits = tableTitleTextW <= innerW - 1.7f * pxPerMm
        val tableTitleH = boldMeasure.fontMetrics.let { it.descent - it.ascent } + 0.85f * scale * pxPerMm

        val portionsText = AnvisaNutritionRules.formatServings(data.servingsPerPackage)
        val portionSizeText = AnvisaNutritionRules.formatGrams(data.servingSize)
        val subSpan = SpannableStringBuilder().apply {
            append("Porções por emb.: ")
            appendBold(portionsText)
            append(" • Porção: ")
            appendBold("$portionSizeText $unit")
            append(" (${data.householdMeasure})")
        }
        regMeasure.textSize = 5.05f * scale * pxPerPt
        val tableSubLayout = buildStaticLayout(
            subSpan,
            regMeasure,
            (innerW - 1.7f * pxPerMm).roundToInt().coerceAtLeast(10),
            Layout.Alignment.ALIGN_NORMAL
        )
        val tableSubH = tableSubLayout.height + 0.7f * scale * pxPerMm

        boldMeasure.textSize = 5.0f * scale * pxPerPt
        val chFits = boldMeasure.measureText("100 $unit") <= col1W - 0.3f * pxPerMm &&
            boldMeasure.measureText("$portionSizeText $unit") <= col2W - 0.3f * pxPerMm &&
            boldMeasure.measureText("%VD*") <= col3W - 0.3f * pxPerMm
        val tableColHeadH = boldMeasure.fontMetrics.let { it.descent - it.ascent } + 0.68f * scale * pxPerMm

        regMeasure.textSize = 5.45f * scale * pxPerPt
        var rowsWidthFits = true
        rows.forEach { r ->
            val indentX = when (r.indentLevel) {
                1 -> 1.5f * pxPerMm
                2 -> 2.7f * pxPerMm
                else -> 0f
            }
            if (regMeasure.measureText(r.label) + indentX + 1.2f * pxPerMm > col0W) {
                rowsWidthFits = false
            }
            if (regMeasure.measureText(r.col100) + 0.4f * pxPerMm > col1W ||
                regMeasure.measureText(r.colPortion) + 0.4f * pxPerMm > col2W ||
                regMeasure.measureText(r.colVd) + 0.4f * pxPerMm > col3W
            ) {
                rowsWidthFits = false
            }
        }
        val tableRowH = regMeasure.fontMetrics.let { it.descent - it.ascent } + 0.56f * scale * pxPerMm
        val tableTotalH = tableTitleH + tableSubH + tableColHeadH + rows.size * tableRowH

        // 4. Rodapé obrigatório
        regMeasure.textSize = 4.35f * scale * pxPerPt
        val footnoteLayout = buildStaticLayout(
            "*Percentual de valores diários fornecidos pela porção.",
            regMeasure,
            innerW.roundToInt().coerceAtLeast(10),
            Layout.Alignment.ALIGN_NORMAL
        )

        // 5. Ingredientes (sempre completo)
        val ingredientsLayout = if (cleanIngredients.isNotBlank()) {
            val ingSpan = SpannableStringBuilder().apply {
                appendBold("Ingr.: ")
                append(cleanIngredients)
                if (!cleanIngredients.endsWith(".")) append(".")
            }
            regMeasure.textSize = 4.7f * scale * pxPerPt
            buildStaticLayout(
                ingSpan,
                regMeasure,
                innerW.roundToInt().coerceAtLeast(10),
                Layout.Alignment.ALIGN_NORMAL
            )
        } else null

        // 6. Alergênicos + Glúten/Lactose (sempre completo)
        val algSpan = SpannableStringBuilder().apply {
            if (cleanAllergens.isNotBlank()) {
                appendBold(cleanAllergens)
                append(" ")
            }
            appendBold(glutenText + lactoseText)
        }
        regMeasure.textSize = 4.8f * scale * pxPerPt
        val allergensLayout = buildStaticLayout(
            algSpan,
            regMeasure,
            innerW.roundToInt().coerceAtLeast(10),
            Layout.Alignment.ALIGN_NORMAL
        )

        // 7. Datas (Fab. / VAL. / Lote)
        regMeasure.textSize = 5.45f * scale * pxPerPt
        boldMeasure.textSize = 5.85f * scale * pxPerPt
        val fabW = regMeasure.measureText("Fab.: ${data.manufactureDate}")
        val valW = boldMeasure.measureText("VAL.: ${data.expirationDate}")
        val loteW = if (cleanBatch.isNotBlank()) {
            regMeasure.textSize = 5.15f * scale * pxPerPt
            regMeasure.measureText("Lote: $cleanBatch")
        } else 0f

        val datesSingleLine = if (cleanBatch.isBlank()) {
            fabW + valW + 2f * pxPerMm <= innerW
        } else {
            fabW + valW + loteW + 4f * pxPerMm <= innerW
        }
        val datesLine1H = boldMeasure.fontMetrics.let { it.descent - it.ascent }
        val datesLine2H = if (!datesSingleLine && cleanBatch.isNotBlank()) {
            regMeasure.textSize = 5.05f * scale * pxPerPt
            regMeasure.fontMetrics.let { it.descent - it.ascent } + 0.2f * pxPerMm
        } else 0f
        val datesBlockH = datesLine1H + datesLine2H + 0.65f * scale * pxPerMm

        // 8. Conservação
        val storageLayout = if (cleanStorage.isNotBlank()) {
            regMeasure.textSize = 4.45f * scale * pxPerPt
            buildStaticLayout(
                cleanStorage,
                regMeasure,
                innerW.roundToInt().coerceAtLeast(10),
                Layout.Alignment.ALIGN_CENTER
            )
        } else null
        val storageH = storageLayout?.let { it.height + 0.45f * scale * pxPerMm } ?: 0f

        val ingBlockH = ingredientsLayout?.let { it.height + 0.55f * scale * pxPerMm } ?: 0f
        val lupaTotalH = if (warnings.isNotEmpty()) lupaH + sectionGap else 0f

        val totalContentH = titleLineH + sectionGap +
            lupaTotalH +
            tableTotalH + sectionGap * 0.7f +
            footnoteLayout.height + sectionGap +
            ingBlockH +
            allergensLayout.height + sectionGap +
            datesBlockH +
            storageH

        val fits = totalContentH <= innerH && lupaFits && tableTitleFits && chFits && rowsWidthFits

        // Se sobrar espaço vertical (ex.: 6×8 ou 6×10 com poucos ingredientes), distribui de forma equilibrada
        val leftover = (innerH - totalContentH).coerceAtLeast(0f)
        val tableExtraRowPad = min(leftover * 0.46f / rows.size, 2.2f * pxPerMm)
        val remainingAfterTable = (leftover - tableExtraRowPad * rows.size).coerceAtLeast(0f)
        val extraDistributeGap = min(remainingAfterTable / 2.2f, 2.4f * pxPerMm)

        return PlanResult(
            plan = LabelLayoutPlan(
                scale = scale,
                pxPerPt = pxPerPt,
                pxPerMm = pxPerMm,
                pad = pad,
                innerW = innerW,
                innerH = innerH,
                topRowH = titleLineH,
                titleLineH = titleLineH,
                bizWidth = bizWidth,
                lupaHeight = lupaH,
                lupaLines = lupaLines,
                lupaLeftW = lupaLeftW,
                tableTitleH = tableTitleH,
                tableSubLayout = tableSubLayout,
                tableColHeadH = tableColHeadH,
                tableRowH = tableRowH,
                tableExtraRowPad = tableExtraRowPad,
                footnoteLayout = footnoteLayout,
                ingredientsLayout = ingredientsLayout,
                allergensLayout = allergensLayout,
                datesSingleLine = datesSingleLine,
                datesLine1H = datesLine1H,
                datesLine2H = datesLine2H,
                storageLayout = storageLayout,
                sectionGap = sectionGap,
                extraDistributeGap = extraDistributeGap,
                totalContentH = totalContentH
            ),
            fits = fits
        )
    }

    private fun buildRows(data: NutritionLabelData): List<TableRow> = listOf(
        TableRow(
            "Valor energético (kcal)",
            AnvisaNutritionRules.formatEnergy(data.energyKcal100),
            AnvisaNutritionRules.formatEnergy(data.energyKcalPortion),
            "${data.vdEnergyPercent()}"
        ),
        TableRow(
            "Carboidratos (g)",
            AnvisaNutritionRules.formatGrams(data.carbsG100),
            AnvisaNutritionRules.formatGrams(data.carbsGPortion),
            "${data.vdCarbsPercent()}"
        ),
        TableRow(
            "Açúcares totais (g)",
            AnvisaNutritionRules.formatGrams(data.totalSugarsG100),
            AnvisaNutritionRules.formatGrams(data.totalSugarsGPortion),
            "",
            indentLevel = 1
        ),
        TableRow(
            "Açúcares adicionados (g)",
            AnvisaNutritionRules.formatGrams(data.addedSugarsG100),
            AnvisaNutritionRules.formatGrams(data.addedSugarsGPortion),
            "${data.vdAddedSugarsPercent()}",
            indentLevel = 2
        ),
        TableRow(
            "Proteínas (g)",
            AnvisaNutritionRules.formatGrams(data.proteinsG100),
            AnvisaNutritionRules.formatGrams(data.proteinsGPortion),
            "${data.vdProteinsPercent()}"
        ),
        TableRow(
            "Gorduras totais (g)",
            AnvisaNutritionRules.formatGrams(data.totalFatsG100),
            AnvisaNutritionRules.formatGrams(data.totalFatsGPortion),
            "${data.vdTotalFatsPercent()}"
        ),
        TableRow(
            "Gorduras saturadas (g)",
            AnvisaNutritionRules.formatGrams(data.saturatedFatsG100),
            AnvisaNutritionRules.formatGrams(data.saturatedFatsGPortion),
            "${data.vdSaturatedFatsPercent()}",
            indentLevel = 1
        ),
        TableRow(
            "Gorduras trans (g)",
            AnvisaNutritionRules.formatGrams(data.transFatsG100),
            AnvisaNutritionRules.formatGrams(data.transFatsGPortion),
            "${data.vdTransFatsPercent()}",
            indentLevel = 1
        ),
        TableRow(
            "Fibras alimentares (g)",
            AnvisaNutritionRules.formatGrams(data.fiberG100),
            AnvisaNutritionRules.formatGrams(data.fiberGPortion),
            "${data.vdFiberPercent()}"
        ),
        TableRow(
            "Sódio (mg)",
            AnvisaNutritionRules.formatMg(data.sodiumMg100),
            AnvisaNutritionRules.formatMg(data.sodiumMgPortion),
            "${data.vdSodiumPercent()}"
        )
    )

    private fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        alignment: Layout.Alignment
    ): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx)
            .setAlignment(alignment)
            .setIncludePad(false)
            .setLineSpacing(0f, 1.08f)
            .build()
    }

    private fun SpannableStringBuilder.appendBold(text: String) {
        val start = length
        append(text)
        setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var trimmed = text
        while (trimmed.isNotEmpty() && paint.measureText("$trimmed…") > maxWidth) {
            trimmed = trimmed.dropLast(1)
        }
        return if (trimmed.isEmpty()) "" else "$trimmed…"
    }
}
