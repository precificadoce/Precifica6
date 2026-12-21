package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Tamanhos físicos disponíveis para impressão das etiquetas nutricionais ANVISA (em cm / mm).
 */
enum class NutritionLabelSize(
    val widthMm: Int,
    val heightMm: Int,
    val shortLabel: String,
    val displayLabel: String,
    val fileTag: String,
    val perA4PageHint: Int
) {
    SIZE_6X6(60, 60, "6×6", "6×6 cm", "6x6", 12),
    SIZE_6X8(60, 80, "6×8", "6×8 cm", "6x8", 9),
    SIZE_6X10(60, 100, "6×10", "6×10 cm", "6x10", 6),
    SIZE_8X8(80, 80, "8×8", "8×8 cm", "8x8", 6)
}

/**
 * Regras oficiais ANVISA RDC nº 429/2020 e IN nº 75/2020 (rotulagem nutricional brasileira).
 * Todos os nutrientes são armazenados por 100 g (sólidos/semissólidos) ou 100 ml (líquidos),
 * permitindo recalcular automaticamente a coluna da porção e os %VD* ao editar o tamanho da porção.
 */
data class NutritionLabelData(
    val productName: String,
    val isLiquid: Boolean = false,
    val servingsPerPackage: Double = 1.0,
    val servingSize: Double = 60.0,
    val householdMeasure: String = "1 unidade",
    val energyKcal100: Double = 0.0,
    val carbsG100: Double = 0.0,
    val totalSugarsG100: Double = 0.0,
    val addedSugarsG100: Double = 0.0,
    val proteinsG100: Double = 0.0,
    val totalFatsG100: Double = 0.0,
    val saturatedFatsG100: Double = 0.0,
    val transFatsG100: Double = 0.0,
    val fiberG100: Double = 0.0,
    val sodiumMg100: Double = 0.0,
    val ingredientsList: String = "",
    val allergensText: String = "",
    val containsGluten: Boolean = false,
    val containsLactose: Boolean = false,
    val manufactureDate: String = AnvisaNutritionRules.todayBr(),
    val expirationDate: String = AnvisaNutritionRules.plusDaysBr(7),
    val batchCode: String = "",
    val storageNote: String = "Manter em local fresco e seco"
) {
    val unitSymbol: String get() = if (isLiquid) "ml" else "g"
    val factor: Double get() = (servingSize.coerceAtLeast(0.1)) / 100.0

    val energyKcalPortion: Double get() = energyKcal100 * factor
    val carbsGPortion: Double get() = carbsG100 * factor
    val totalSugarsGPortion: Double get() = totalSugarsG100 * factor
    val addedSugarsGPortion: Double get() = addedSugarsG100 * factor
    val proteinsGPortion: Double get() = proteinsG100 * factor
    val totalFatsGPortion: Double get() = totalFatsG100 * factor
    val saturatedFatsGPortion: Double get() = saturatedFatsG100 * factor
    val transFatsGPortion: Double get() = transFatsG100 * factor
    val fiberGPortion: Double get() = fiberG100 * factor
    val sodiumMgPortion: Double get() = sodiumMg100 * factor

    val highAddedSugar: Boolean
        get() = addedSugarsG100 >= if (isLiquid) 7.5 else 15.0

    val highSaturatedFat: Boolean
        get() = saturatedFatsG100 >= if (isLiquid) 3.0 else 6.0

    val highSodium: Boolean
        get() = sodiumMg100 >= if (isLiquid) 300.0 else 600.0

    val frontOfPackWarnings: List<String>
        get() = buildList {
            if (highAddedSugar) add("AÇÚCAR ADICIONADO")
            if (highSaturatedFat) add("GORDURA SATURADA")
            if (highSodium) add("SÓDIO")
        }

    fun vdEnergyPercent(): Int = AnvisaNutritionRules.calcVdPercent(energyKcalPortion, AnvisaNutritionRules.VDR_ENERGY_KCAL)
    fun vdCarbsPercent(): Int = AnvisaNutritionRules.calcVdPercent(carbsGPortion, AnvisaNutritionRules.VDR_CARBS_G)
    fun vdAddedSugarsPercent(): Int = AnvisaNutritionRules.calcVdPercent(addedSugarsGPortion, AnvisaNutritionRules.VDR_ADDED_SUGARS_G)
    fun vdProteinsPercent(): Int = AnvisaNutritionRules.calcVdPercent(proteinsGPortion, AnvisaNutritionRules.VDR_PROTEINS_G)
    fun vdTotalFatsPercent(): Int = AnvisaNutritionRules.calcVdPercent(totalFatsGPortion, AnvisaNutritionRules.VDR_TOTAL_FATS_G)
    fun vdSaturatedFatsPercent(): Int = AnvisaNutritionRules.calcVdPercent(saturatedFatsGPortion, AnvisaNutritionRules.VDR_SATURATED_FATS_G)
    fun vdTransFatsPercent(): Int = AnvisaNutritionRules.calcVdPercent(transFatsGPortion, AnvisaNutritionRules.VDR_TRANS_FATS_G)
    fun vdFiberPercent(): Int = AnvisaNutritionRules.calcVdPercent(fiberGPortion, AnvisaNutritionRules.VDR_FIBER_G)
    fun vdSodiumPercent(): Int = AnvisaNutritionRules.calcVdPercent(sodiumMgPortion, AnvisaNutritionRules.VDR_SODIUM_MG)
}

object AnvisaNutritionRules {
    // Valores Diários de Referência (VDR) — Anexo II da IN nº 75/2020
    const val VDR_ENERGY_KCAL = 2000.0
    const val VDR_CARBS_G = 300.0
    const val VDR_ADDED_SUGARS_G = 50.0
    const val VDR_PROTEINS_G = 50.0
    const val VDR_TOTAL_FATS_G = 65.0
    const val VDR_SATURATED_FATS_G = 20.0
    const val VDR_TRANS_FATS_G = 2.0
    const val VDR_FIBER_G = 25.0
    const val VDR_SODIUM_MG = 2000.0

    private val ptBrSymbols = DecimalFormatSymbols(Locale("pt", "BR"))
    private val oneDecFormat = DecimalFormat("0.#", ptBrSymbols)
    private val intFormat = DecimalFormat("0", ptBrSymbols)

    fun calcVdPercent(portionValue: Double, vdr: Double): Int {
        if (vdr <= 0.0 || portionValue <= 0.0) return 0
        return ((portionValue / vdr) * 100.0).roundToInt().coerceAtLeast(0)
    }

    /** Formata energia em kcal (inteiro, sem casas decimais conforme ANVISA). */
    fun formatEnergy(kcal: Double): String {
        val safe = kcal.coerceAtLeast(0.0).roundToInt()
        return intFormat.format(safe)
    }

    /** Formata macronutrientes em g (arredondado para inteiro se >= 10, ou 1 decimal se < 10). */
    fun formatGrams(value: Double): String {
        val safe = value.coerceAtLeast(0.0)
        return when {
            safe < 0.05 -> "0"
            safe >= 10.0 -> intFormat.format(safe.roundToInt())
            else -> oneDecFormat.format((safe * 10.0).roundToInt() / 10.0)
        }
    }

    /** Formata sódio em mg (inteiro conforme IN 75/2020). */
    fun formatMg(value: Double): String {
        val safe = value.coerceAtLeast(0.0)
        return if (safe < 0.5) "0" else intFormat.format(safe.roundToInt())
    }

    fun formatServings(servings: Double): String {
        val safe = servings.coerceAtLeast(0.1)
        val rounded = (safe * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) intFormat.format(rounded.toInt())
        else oneDecFormat.format(rounded)
    }

    fun todayBr(): String {
        return SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date())
    }

    fun plusDaysBr(days: Int, fromDateBr: String? = null): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))
        val cal = Calendar.getInstance()
        val parsedBase = fromDateBr?.let { runCatching { sdf.parse(it) }.getOrNull() }
        if (parsedBase != null) {
            cal.time = parsedBase
        }
        cal.add(Calendar.DAY_OF_YEAR, days)
        return sdf.format(cal.time)
    }
}
