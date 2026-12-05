package com.example.domain

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max

enum class GasCylinderType(
    val code: String,
    val label: String,
    val weightKg: Double
) {
    P5("P5", "P5 (5 kg)", 5.0),
    P8("P8", "P8 (8 kg)", 8.0),
    P13("P13", "P13 (13 kg)", 13.0),
    P20("P20", "P20 (20 kg)", 20.0),
    P45("P45", "P45 (45 kg)", 45.0);

    val weightGrams: Double get() = weightKg * 1000.0

    companion object {
        fun fromCode(code: String?): GasCylinderType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: P13
    }
}

enum class RecipeSection(val code: String, val label: String) {
    MASSA("MASSA", "Massa"),
    RECHEIO("RECHEIO", "Recheio"),
    COBERTURA("COBERTURA", "Cobertura"),
    GERAL("GERAL", "Geral");

    companion object {
        fun fromCode(code: String?): RecipeSection =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: GERAL

        val primarySections: List<RecipeSection> = listOf(MASSA, RECHEIO, COBERTURA)
    }
}

enum class GasUsageMode(val code: String, val label: String) {
    OVEN_ONLY("OVEN", "Forno"),
    STOVE_ONLY("STOVE", "Fogão"),
    BOTH("BOTH", "Forno + Fogão");

    companion object {
        fun fromCode(code: String?): GasUsageMode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: OVEN_ONLY
    }
}

data class GasConsumptionEstimate(
    val cylinderType: GasCylinderType,
    val cylinderPrice: Double,
    val ovenTempCelsius: Int,
    val minutes: Int,
    val gramsPer30Min: Double,
    val gramsConsumed: Double,
    val totalCost: Double,
    val costPerMinute: Double
)

data class CombinedGasConsumptionEstimate(
    val cylinderType: GasCylinderType,
    val cylinderPrice: Double,
    val mode: GasUsageMode,
    val ovenTempCelsius: Int,
    val ovenMinutes: Int,
    val ovenGramsPer30Min: Double,
    val ovenGramsConsumed: Double,
    val ovenCost: Double,
    val stoveMinutes: Int,
    val stoveGramsPer30Min: Double,
    val stoveGramsConsumed: Double,
    val stoveCost: Double,
    val totalMinutes: Int,
    val totalGramsConsumed: Double,
    val totalCost: Double
)

data class PricedIngredientLine(
    val ingredientId: String?,
    val subRecipeId: String? = null,
    val isProduct: Boolean = false,
    val name: String,
    val quantityUsed: Double,
    val unitUsed: MeasurementUnit,
    val packageQuantity: Double,
    val packageUnit: MeasurementUnit,
    val packagePrice: Double,
    val gasMinutes: Int = 0,
    val lineCost: Double,
    val section: RecipeSection = RecipeSection.GERAL,
    val sectionMultiplier: Double = 1.0
) {
    val effectiveLineCost: Double get() = lineCost * sectionMultiplier
}

data class RecipePricingBreakdown(
    val ingredientsCost: Double,
    val wasteCost: Double = 0.0,
    val wastePercent: Double = 0.0,
    val gasCost: Double = 0.0,
    val totalGasMinutes: Int = 0,
    val gasGramsConsumed: Double = 0.0,
    val ovenTempCelsius: Int = 180,
    val gasUsageMode: GasUsageMode = GasUsageMode.OVEN_ONLY,
    val ovenGasMinutes: Int = totalGasMinutes,
    val ovenGasGrams: Double = gasGramsConsumed,
    val ovenGasCost: Double = gasCost,
    val stoveGasMinutes: Int = 0,
    val stoveGramsPer30Min: Double = 100.0,
    val stoveGasGrams: Double = 0.0,
    val stoveGasCost: Double = 0.0,
    val massaMultiplier: Double = 1.0,
    val recheioMultiplier: Double = 1.0,
    val coberturaMultiplier: Double = 1.0,
    val massaCost: Double = 0.0,
    val recheioCost: Double = 0.0,
    val coberturaCost: Double = 0.0,
    val geralCost: Double = 0.0,
    val overheadCost: Double,
    val laborCost: Double,
    val packagingCost: Double,
    val totalBatchCost: Double,
    val unitCost: Double,
    val desiredProfit: Double,
    val baseSellingTotal: Double,
    val cardFeeCost: Double,
    val finalSellingTotal: Double,
    val suggestedUnitPrice: Double,
    val profitPerUnit: Double,
    val realMarginOnSalePercent: Double,
    val yieldQuantity: Double,
    val yieldUnit: String
)

object PricingCalculator {
    private val ptBrLocale = Locale.Builder().setLanguage("pt").setRegion("BR").build()

    fun formatBrl(value: Double): String {
        val formatter = NumberFormat.getCurrencyInstance(ptBrLocale)
        return formatter.format(if (value.isNaN() || value.isInfinite()) 0.0 else value)
    }

    fun formatPercent(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return String.format(ptBrLocale, "%.1f%%", safe)
    }

    fun formatQuantity(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return if (safe % 1.0 == 0.0) {
            safe.toLong().toString()
        } else {
            String.format(ptBrLocale, "%.2f", safe)
        }
    }

    fun singularizeYieldUnit(unit: String): String {
        val trimmed = unit.trim()
        if (trimmed.isEmpty()) return "un"
        val lower = trimmed.lowercase(ptBrLocale)
        return when {
            lower == "un" || lower == "unid" || lower == "unid." -> trimmed
            lower == "unidades" -> "unidade"
            lower == "pedaços" || lower == "pedacos" -> "pedaço"
            lower == "fatias" -> "fatia"
            lower == "porções" || lower == "porcoes" -> "porção"
            lower == "caixas" -> "caixa"
            lower == "potes" -> "pote"
            lower == "copos" -> "copo"
            lower == "doces" -> "doce"
            lower == "brigadeiros" -> "brigadeiro"
            lower == "bolos" -> "bolo"
            lower == "tortas" -> "torta"
            lower == "brownies" -> "brownie"
            lower == "trufas" -> "trufa"
            lower == "cupcakes" -> "cupcake"
            lower == "bandejas" -> "bandeja"
            lower == "kits" -> "kit"
            lower == "gramas" -> "grama"
            lower == "quilos" -> "quilo"
            lower == "litros" -> "litro"
            lower.endsWith("ões") -> trimmed.dropLast(3) + "ão"
            lower.endsWith("ães") || lower.endsWith("aes") -> trimmed.dropLast(3) + "ão"
            lower.endsWith("is") && lower.length > 3 -> trimmed.dropLast(2) + "l"
            lower.endsWith("s") && lower.length > 2 && !lower.endsWith("ss") && lower != "gás" -> trimmed.dropLast(1)
            else -> trimmed
        }
    }

    fun formatYieldDisplay(quantity: Double, unit: String): String {
        val safeUnit = unit.trim().ifBlank { "un" }
        val displayUnit = if (quantity == 1.0) singularizeYieldUnit(safeUnit) else safeUnit
        return "${formatQuantity(quantity)} $displayUnit"
    }

    fun calculateGasConsumption(
        cylinderPrice: Double,
        cylinderType: GasCylinderType,
        ovenTempCelsius: Int,
        minutes: Int,
        baseGramsPer30MinAt180: Double = 200.0
    ): GasConsumptionEstimate {
        val safePrice = max(0.0, cylinderPrice)
        val safeTemp = ovenTempCelsius.coerceIn(100, 320)
        val safeMinutes = max(0, minutes)
        val safeBase = baseGramsPer30MinAt180.coerceIn(50.0, 600.0)

        val gramsPer30Min = safeBase * (safeTemp / 180.0)
        val gramsPerMinute = gramsPer30Min / 30.0
        val gramsConsumed = gramsPerMinute * safeMinutes
        val costPerGram = if (cylinderType.weightGrams > 0.0) {
            safePrice / cylinderType.weightGrams
        } else {
            0.0
        }
        val costPerMinute = gramsPerMinute * costPerGram
        val totalCost = gramsConsumed * costPerGram

        return GasConsumptionEstimate(
            cylinderType = cylinderType,
            cylinderPrice = safePrice,
            ovenTempCelsius = safeTemp,
            minutes = safeMinutes,
            gramsPer30Min = gramsPer30Min,
            gramsConsumed = gramsConsumed,
            totalCost = totalCost,
            costPerMinute = costPerMinute
        )
    }

    fun calculateStoveGasConsumption(
        cylinderPrice: Double,
        cylinderType: GasCylinderType,
        minutes: Int,
        stoveGramsPer30Min: Double = 100.0
    ): GasConsumptionEstimate {
        val safePrice = max(0.0, cylinderPrice)
        val safeMinutes = max(0, minutes)
        val safeGramsPer30 = stoveGramsPer30Min.coerceIn(20.0, 600.0)
        val gramsPerMinute = safeGramsPer30 / 30.0
        val gramsConsumed = gramsPerMinute * safeMinutes
        val costPerGram = if (cylinderType.weightGrams > 0.0) {
            safePrice / cylinderType.weightGrams
        } else {
            0.0
        }
        val costPerMinute = gramsPerMinute * costPerGram
        val totalCost = gramsConsumed * costPerGram

        return GasConsumptionEstimate(
            cylinderType = cylinderType,
            cylinderPrice = safePrice,
            ovenTempCelsius = 180,
            minutes = safeMinutes,
            gramsPer30Min = safeGramsPer30,
            gramsConsumed = gramsConsumed,
            totalCost = totalCost,
            costPerMinute = costPerMinute
        )
    }

    fun calculateCombinedGasConsumption(
        cylinderPrice: Double,
        cylinderType: GasCylinderType,
        mode: GasUsageMode,
        ovenTempCelsius: Int,
        ovenMinutes: Int,
        baseOvenGramsPer30MinAt180: Double = 200.0,
        stoveMinutes: Int = 0,
        stoveGramsPer30Min: Double = 100.0
    ): CombinedGasConsumptionEstimate {
        val activeOvenMinutes = if (mode == GasUsageMode.STOVE_ONLY) 0 else max(0, ovenMinutes)
        val activeStoveMinutes = if (mode == GasUsageMode.OVEN_ONLY) 0 else max(0, stoveMinutes)

        val ovenEst = calculateGasConsumption(
            cylinderPrice = cylinderPrice,
            cylinderType = cylinderType,
            ovenTempCelsius = ovenTempCelsius,
            minutes = activeOvenMinutes,
            baseGramsPer30MinAt180 = baseOvenGramsPer30MinAt180
        )
        val stoveEst = calculateStoveGasConsumption(
            cylinderPrice = cylinderPrice,
            cylinderType = cylinderType,
            minutes = activeStoveMinutes,
            stoveGramsPer30Min = stoveGramsPer30Min
        )
        return CombinedGasConsumptionEstimate(
            cylinderType = cylinderType,
            cylinderPrice = ovenEst.cylinderPrice,
            mode = mode,
            ovenTempCelsius = ovenEst.ovenTempCelsius,
            ovenMinutes = activeOvenMinutes,
            ovenGramsPer30Min = ovenEst.gramsPer30Min,
            ovenGramsConsumed = ovenEst.gramsConsumed,
            ovenCost = ovenEst.totalCost,
            stoveMinutes = activeStoveMinutes,
            stoveGramsPer30Min = stoveEst.gramsPer30Min,
            stoveGramsConsumed = stoveEst.gramsConsumed,
            stoveCost = stoveEst.totalCost,
            totalMinutes = activeOvenMinutes + activeStoveMinutes,
            totalGramsConsumed = ovenEst.gramsConsumed + stoveEst.gramsConsumed,
            totalCost = ovenEst.totalCost + stoveEst.totalCost
        )
    }

    fun calculateIngredientLineCost(
        quantityUsed: Double,
        unitUsed: MeasurementUnit,
        packageQuantity: Double,
        packageUnit: MeasurementUnit,
        packagePrice: Double
    ): Double {
        if (packageQuantity <= 0.0 || packagePrice <= 0.0 || quantityUsed <= 0.0) return 0.0
        val usedInBase = quantityUsed * unitUsed.toBaseFactor
        val packInBase = packageQuantity * packageUnit.toBaseFactor
        if (packInBase <= 0.0) return 0.0
        return (usedInBase / packInBase) * packagePrice
    }

    fun calculatePackageUnitCostDisplay(
        packageQuantity: Double,
        packageUnit: MeasurementUnit,
        packagePrice: Double
    ): String {
        if (packageQuantity <= 0.0 || packagePrice <= 0.0) return "R$ 0,00 / ${packageUnit.symbol}"
        return when (packageUnit) {
            MeasurementUnit.KILOGRAMS -> {
                val perKg = packagePrice / packageQuantity
                "${formatBrl(perKg)} / kg"
            }
            MeasurementUnit.GRAMS -> {
                val per100g = (packagePrice / packageQuantity) * 100.0
                "${formatBrl(per100g)} / 100g"
            }
            MeasurementUnit.LITERS -> {
                val perLiter = packagePrice / packageQuantity
                "${formatBrl(perLiter)} / L"
            }
            MeasurementUnit.MILLILITERS -> {
                val per100ml = (packagePrice / packageQuantity) * 100.0
                "${formatBrl(per100ml)} / 100ml"
            }
            MeasurementUnit.UNITS -> {
                val perUnit = packagePrice / packageQuantity
                "${formatBrl(perUnit)} / un"
            }
        }
    }

    fun calculateBreakdown(
        ingredientsCost: Double,
        packagingCost: Double,
        prepTimeMinutes: Int,
        hourlyRate: Double,
        overheadPercent: Double,
        profitMarkupPercent: Double,
        cardFeePercent: Double,
        yieldQuantity: Double,
        yieldUnit: String,
        gasMinutes: Int = 0,
        gasCostPerMinute: Double = 0.0,
        ovenTempCelsius: Int = 180,
        gasGramsConsumed: Double = 0.0,
        wastePercent: Double = 0.0,
        combinedGasEstimate: CombinedGasConsumptionEstimate? = null,
        massaMultiplier: Double = 1.0,
        recheioMultiplier: Double = 1.0,
        coberturaMultiplier: Double = 1.0,
        massaCost: Double = 0.0,
        recheioCost: Double = 0.0,
        coberturaCost: Double = 0.0,
        geralCost: Double = 0.0
    ): RecipePricingBreakdown {
        val safeYield = max(1.0, yieldQuantity)
        val safeIngredients = max(0.0, ingredientsCost)
        val safePackaging = max(0.0, packagingCost)
        val safeWastePct = wastePercent.coerceIn(0.0, 100.0)
        val safeOverheadPct = overheadPercent.coerceIn(0.0, 200.0)
        val safeMarkupPct = profitMarkupPercent.coerceIn(0.0, 500.0)
        val safeFeePct = cardFeePercent.coerceIn(0.0, 50.0)
        val safeMinutes = max(0, prepTimeMinutes)
        val safeHourly = max(0.0, hourlyRate)
        val safeGasMinutes = combinedGasEstimate?.totalMinutes ?: max(0, gasMinutes)
        val safeGasRate = max(0.0, gasCostPerMinute)

        val wasteCost = safeIngredients * (safeWastePct / 100.0)
        val gasCost = combinedGasEstimate?.totalCost ?: (safeGasMinutes * safeGasRate)
        val resolvedGasGrams = combinedGasEstimate?.totalGramsConsumed ?: max(0.0, gasGramsConsumed)
        val resolvedOvenTemp = combinedGasEstimate?.ovenTempCelsius ?: ovenTempCelsius
        val overheadCost = safeIngredients * (safeOverheadPct / 100.0)
        val laborCost = (safeMinutes / 60.0) * safeHourly
        val totalBatchCost = safeIngredients + wasteCost + gasCost + overheadCost + laborCost + safePackaging
        val unitCost = totalBatchCost / safeYield

        val desiredProfit = totalBatchCost * (safeMarkupPct / 100.0)
        val baseSellingTotal = totalBatchCost + desiredProfit
        val finalSellingTotal = if (safeFeePct > 0.0) {
            baseSellingTotal / (1.0 - (safeFeePct / 100.0))
        } else {
            baseSellingTotal
        }
        val cardFeeCost = finalSellingTotal - baseSellingTotal
        val suggestedUnitPrice = finalSellingTotal / safeYield
        val profitPerUnit = desiredProfit / safeYield
        val realMarginOnSalePercent = if (finalSellingTotal > 0.0) {
            (desiredProfit / finalSellingTotal) * 100.0
        } else {
            0.0
        }

        return RecipePricingBreakdown(
            ingredientsCost = safeIngredients,
            wasteCost = wasteCost,
            wastePercent = safeWastePct,
            gasCost = gasCost,
            totalGasMinutes = safeGasMinutes,
            gasGramsConsumed = resolvedGasGrams,
            ovenTempCelsius = resolvedOvenTemp,
            gasUsageMode = combinedGasEstimate?.mode ?: GasUsageMode.OVEN_ONLY,
            ovenGasMinutes = combinedGasEstimate?.ovenMinutes ?: safeGasMinutes,
            ovenGasGrams = combinedGasEstimate?.ovenGramsConsumed ?: resolvedGasGrams,
            ovenGasCost = combinedGasEstimate?.ovenCost ?: gasCost,
            stoveGasMinutes = combinedGasEstimate?.stoveMinutes ?: 0,
            stoveGramsPer30Min = combinedGasEstimate?.stoveGramsPer30Min ?: 100.0,
            stoveGasGrams = combinedGasEstimate?.stoveGramsConsumed ?: 0.0,
            stoveGasCost = combinedGasEstimate?.stoveCost ?: 0.0,
            massaMultiplier = massaMultiplier,
            recheioMultiplier = recheioMultiplier,
            coberturaMultiplier = coberturaMultiplier,
            massaCost = massaCost,
            recheioCost = recheioCost,
            coberturaCost = coberturaCost,
            geralCost = geralCost,
            overheadCost = overheadCost,
            laborCost = laborCost,
            packagingCost = safePackaging,
            totalBatchCost = totalBatchCost,
            unitCost = unitCost,
            desiredProfit = desiredProfit,
            baseSellingTotal = baseSellingTotal,
            cardFeeCost = cardFeeCost,
            finalSellingTotal = finalSellingTotal,
            suggestedUnitPrice = suggestedUnitPrice,
            profitPerUnit = profitPerUnit,
            realMarginOnSalePercent = realMarginOnSalePercent,
            yieldQuantity = safeYield,
            yieldUnit = yieldUnit.ifBlank { "un" }
        )
    }
}
