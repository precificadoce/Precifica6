package com.example

import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class PricingCalculatorTest {
    @Test
    fun `converts kg package to grams used accurately`() {
        val cost = PricingCalculator.calculateIngredientLineCost(
            quantityUsed = 250.0,
            unitUsed = MeasurementUnit.GRAMS,
            packageQuantity = 1.0,
            packageUnit = MeasurementUnit.KILOGRAMS,
            packagePrice = 40.0
        )
        assertEquals(10.0, cost, 0.001)
    }

    @Test
    fun `calculates batch and unit pricing with labor gas overhead and card fee`() {
        val breakdown = PricingCalculator.calculateBreakdown(
            ingredientsCost = 40.0,
            packagingCost = 10.0,
            prepTimeMinutes = 60,
            hourlyRate = 30.0,
            overheadPercent = 15.0, // +6.0
            profitMarkupPercent = 100.0,
            cardFeePercent = 5.0,
            yieldQuantity = 20.0,
            yieldUnit = "un",
            gasMinutes = 20,
            gasCostPerMinute = 0.10 // +2.0
        )
        // totalBatchCost = 40 + 2 + 6 + 30 + 10 = 88.0
        assertEquals(2.0, breakdown.gasCost, 0.001)
        assertEquals(88.0, breakdown.totalBatchCost, 0.001)
        assertEquals(4.40, breakdown.unitCost, 0.001)
        // desiredProfit = 88.0 -> baseSelling = 176.0 -> with 5% fee: 176 / 0.95 = 185.263...
        assertEquals(185.263, breakdown.finalSellingTotal, 0.01)
        assertEquals(9.263, breakdown.suggestedUnitPrice, 0.01)
    }

    @Test
    fun `calculates LPG gas consumption by cylinder type and oven temperature`() {
        val est180 = PricingCalculator.calculateGasConsumption(
            cylinderPrice = 130.0,
            cylinderType = com.example.domain.GasCylinderType.P13,
            ovenTempCelsius = 180,
            minutes = 30,
            baseGramsPer30MinAt180 = 200.0
        )
        // P13 = 13000g -> R$0.01/g; 200g in 30 min = R$2.00
        assertEquals(200.0, est180.gramsConsumed, 0.001)
        assertEquals(2.0, est180.totalCost, 0.001)

        val est225 = PricingCalculator.calculateGasConsumption(
            cylinderPrice = 130.0,
            cylinderType = com.example.domain.GasCylinderType.P13,
            ovenTempCelsius = 225,
            minutes = 30,
            baseGramsPer30MinAt180 = 200.0
        )
        // 225/180 = 1.25 -> 250g -> R$2.50
        assertEquals(250.0, est225.gramsConsumed, 0.001)
        assertEquals(2.5, est225.totalCost, 0.001)
    }

    @Test
    fun `includes waste correction factor on ingredients in batch cost`() {
        val breakdown = PricingCalculator.calculateBreakdown(
            ingredientsCost = 50.0,
            packagingCost = 5.0,
            prepTimeMinutes = 0,
            hourlyRate = 0.0,
            overheadPercent = 0.0,
            profitMarkupPercent = 100.0,
            cardFeePercent = 0.0,
            yieldQuantity = 10.0,
            yieldUnit = "unidades",
            wastePercent = 10.0
        )
        // wasteCost = 10% of 50 = 5.0 -> totalBatchCost = 50 + 5 + 5 = 60.0
        assertEquals(5.0, breakdown.wasteCost, 0.001)
        assertEquals(10.0, breakdown.wastePercent, 0.001)
        assertEquals(60.0, breakdown.totalBatchCost, 0.001)
        assertEquals(6.0, breakdown.unitCost, 0.001)
        assertEquals(12.0, breakdown.suggestedUnitPrice, 0.001)
        assertEquals(6.0, breakdown.profitPerUnit, 0.001)
    }

    @Test
    fun `singularizes Portuguese yield units and formats yield display`() {
        assertEquals("unidade", PricingCalculator.singularizeYieldUnit("unidades"))
        assertEquals("pedaço", PricingCalculator.singularizeYieldUnit("pedaços"))
        assertEquals("fatia", PricingCalculator.singularizeYieldUnit("fatias"))
        assertEquals("porção", PricingCalculator.singularizeYieldUnit("porções"))
        assertEquals("un", PricingCalculator.singularizeYieldUnit("un"))
        assertEquals("1 unidade", PricingCalculator.formatYieldDisplay(1.0, "unidades"))
        assertEquals("3 unidades", PricingCalculator.formatYieldDisplay(3.0, "unidades"))
        assertEquals("12 pedaços", PricingCalculator.formatYieldDisplay(12.0, "pedaços"))
    }

    @Test
    fun `calculates combined oven and stove gas consumption and breakdown`() {
        val combined = PricingCalculator.calculateCombinedGasConsumption(
            cylinderPrice = 130.0,
            cylinderType = com.example.domain.GasCylinderType.P13,
            mode = com.example.domain.GasUsageMode.BOTH,
            ovenTempCelsius = 180,
            ovenMinutes = 30,
            baseOvenGramsPer30MinAt180 = 200.0,
            stoveMinutes = 30,
            stoveGramsPer30Min = 100.0
        )
        // P13 = R$0.01/g -> oven 200g (R$2.00) + stove 100g (R$1.00) = 300g (R$3.00)
        assertEquals(200.0, combined.ovenGramsConsumed, 0.001)
        assertEquals(2.0, combined.ovenCost, 0.001)
        assertEquals(100.0, combined.stoveGramsConsumed, 0.001)
        assertEquals(1.0, combined.stoveCost, 0.001)
        assertEquals(60, combined.totalMinutes)
        assertEquals(300.0, combined.totalGramsConsumed, 0.001)
        assertEquals(3.0, combined.totalCost, 0.001)

        val breakdown = PricingCalculator.calculateBreakdown(
            ingredientsCost = 57.0,
            packagingCost = 0.0,
            prepTimeMinutes = 0,
            hourlyRate = 0.0,
            overheadPercent = 0.0,
            profitMarkupPercent = 100.0,
            cardFeePercent = 0.0,
            yieldQuantity = 1.0,
            yieldUnit = "bolo",
            combinedGasEstimate = combined,
            massaMultiplier = 1.0,
            recheioMultiplier = 2.0,
            coberturaMultiplier = 1.0,
            massaCost = 20.0,
            recheioCost = 30.0,
            coberturaCost = 7.0
        )
        assertEquals(3.0, breakdown.gasCost, 0.001)
        assertEquals(60.0, breakdown.totalBatchCost, 0.001)
        assertEquals(120.0, breakdown.suggestedUnitPrice, 0.001)
        assertEquals(2.0, breakdown.recheioMultiplier, 0.001)
        assertEquals(30.0, breakdown.recheioCost, 0.001)
    }
}
