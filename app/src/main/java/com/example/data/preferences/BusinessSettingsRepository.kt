package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.GasConsumptionEstimate
import com.example.domain.GasCylinderType
import com.example.domain.PricingCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "precificadoce_settings")

val DEFAULT_PRODUCT_CATEGORIES = listOf("Brigadeiros", "Bolos", "Brownies", "Tortas", "Sobremesas")
val DEFAULT_INGREDIENT_CATEGORIES = listOf("Laticínios", "Chocolates", "Secos & Ovos", "Frutas", "Embalagens", "Outros")

enum class ThemeMode(val label: String) {
    SYSTEM("Automático"),
    LIGHT("Claro"),
    DARK("Escuro");

    companion object {
        fun fromName(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

data class BusinessSettings(
    val businessName: String = "Minha Confeitaria",
    val hourlyRate: Double = 25.0,
    val gasCostPerMinute: Double = 0.0564,
    val gasCylinderType: GasCylinderType = GasCylinderType.P13,
    val gasCylinderPrice: Double = 110.0,
    val gasGramsPer30MinAt180: Double = 200.0,
    val defaultOvenTempCelsius: Int = 180,
    val defaultOverheadPercent: Double = 15.0,
    val defaultProfitMarkupPercent: Double = 100.0,
    val defaultCardFeePercent: Double = 4.99,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val heroPhotoPath: String? = null,
    val productCategories: List<String> = DEFAULT_PRODUCT_CATEGORIES,
    val ingredientCategories: List<String> = DEFAULT_INGREDIENT_CATEGORIES
) {
    fun estimateGas(
        minutes: Int,
        ovenTempCelsius: Int = defaultOvenTempCelsius
    ): GasConsumptionEstimate {
        return PricingCalculator.calculateGasConsumption(
            cylinderPrice = gasCylinderPrice,
            cylinderType = gasCylinderType,
            ovenTempCelsius = ovenTempCelsius,
            minutes = minutes,
            baseGramsPer30MinAt180 = gasGramsPer30MinAt180
        )
    }
}

class BusinessSettingsRepository(private val context: Context) {
    private object Keys {
        val BUSINESS_NAME = stringPreferencesKey("business_name")
        val HOURLY_RATE = doublePreferencesKey("hourly_rate")
        val GAS_COST_PER_MINUTE = doublePreferencesKey("gas_cost_per_minute")
        val GAS_CYLINDER_TYPE = stringPreferencesKey("gas_cylinder_type")
        val GAS_CYLINDER_PRICE = doublePreferencesKey("gas_cylinder_price")
        val GAS_GRAMS_30MIN_180 = doublePreferencesKey("gas_grams_30min_180")
        val DEFAULT_OVEN_TEMP = intPreferencesKey("default_oven_temp")
        val DEFAULT_OVERHEAD_PCT = doublePreferencesKey("default_overhead_pct")
        val DEFAULT_PROFIT_MARKUP_PCT = doublePreferencesKey("default_profit_markup_pct")
        val DEFAULT_CARD_FEE_PCT = doublePreferencesKey("default_card_fee_pct")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HERO_PHOTO_PATH = stringPreferencesKey("hero_photo_path")
        val PRODUCT_CATEGORIES = stringPreferencesKey("product_categories")
        val INGREDIENT_CATEGORIES = stringPreferencesKey("ingredient_categories")
    }

    val settingsFlow: Flow<BusinessSettings> = context.dataStore.data.map { prefs ->
        val cylinderType = GasCylinderType.fromCode(prefs[Keys.GAS_CYLINDER_TYPE])
        val cylinderPrice = prefs[Keys.GAS_CYLINDER_PRICE] ?: 110.0
        val gramsAt180 = prefs[Keys.GAS_GRAMS_30MIN_180] ?: 200.0
        val defaultTemp = prefs[Keys.DEFAULT_OVEN_TEMP] ?: 180
        val computedRate = PricingCalculator.calculateGasConsumption(
            cylinderPrice = cylinderPrice,
            cylinderType = cylinderType,
            ovenTempCelsius = defaultTemp,
            minutes = 1,
            baseGramsPer30MinAt180 = gramsAt180
        ).costPerMinute

        BusinessSettings(
            businessName = prefs[Keys.BUSINESS_NAME] ?: "Minha Confeitaria",
            hourlyRate = prefs[Keys.HOURLY_RATE] ?: 25.0,
            gasCostPerMinute = computedRate,
            gasCylinderType = cylinderType,
            gasCylinderPrice = cylinderPrice,
            gasGramsPer30MinAt180 = gramsAt180,
            defaultOvenTempCelsius = defaultTemp,
            defaultOverheadPercent = prefs[Keys.DEFAULT_OVERHEAD_PCT] ?: 15.0,
            defaultProfitMarkupPercent = prefs[Keys.DEFAULT_PROFIT_MARKUP_PCT] ?: 100.0,
            defaultCardFeePercent = prefs[Keys.DEFAULT_CARD_FEE_PCT] ?: 4.99,
            themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE]),
            heroPhotoPath = prefs[Keys.HERO_PHOTO_PATH]?.takeIf { it.isNotBlank() },
            productCategories = decodeCategories(prefs[Keys.PRODUCT_CATEGORIES], DEFAULT_PRODUCT_CATEGORIES),
            ingredientCategories = decodeCategories(prefs[Keys.INGREDIENT_CATEGORIES], DEFAULT_INGREDIENT_CATEGORIES)
        )
    }

    suspend fun updateSettings(settings: BusinessSettings) {
        val safePrice = settings.gasCylinderPrice.coerceAtLeast(0.0)
        val safeGrams = settings.gasGramsPer30MinAt180.coerceIn(50.0, 600.0)
        val safeTemp = settings.defaultOvenTempCelsius.coerceIn(100, 320)
        val computedRate = PricingCalculator.calculateGasConsumption(
            cylinderPrice = safePrice,
            cylinderType = settings.gasCylinderType,
            ovenTempCelsius = safeTemp,
            minutes = 1,
            baseGramsPer30MinAt180 = safeGrams
        ).costPerMinute

        context.dataStore.edit { prefs ->
            prefs[Keys.BUSINESS_NAME] = settings.businessName.ifBlank { "Minha Confeitaria" }
            prefs[Keys.HOURLY_RATE] = settings.hourlyRate.coerceAtLeast(0.0)
            prefs[Keys.GAS_COST_PER_MINUTE] = computedRate
            prefs[Keys.GAS_CYLINDER_TYPE] = settings.gasCylinderType.code
            prefs[Keys.GAS_CYLINDER_PRICE] = safePrice
            prefs[Keys.GAS_GRAMS_30MIN_180] = safeGrams
            prefs[Keys.DEFAULT_OVEN_TEMP] = safeTemp
            prefs[Keys.DEFAULT_OVERHEAD_PCT] = settings.defaultOverheadPercent.coerceIn(0.0, 200.0)
            prefs[Keys.DEFAULT_PROFIT_MARKUP_PCT] = settings.defaultProfitMarkupPercent.coerceIn(0.0, 500.0)
            prefs[Keys.DEFAULT_CARD_FEE_PCT] = settings.defaultCardFeePercent.coerceIn(0.0, 50.0)
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.PRODUCT_CATEGORIES] = encodeCategories(settings.productCategories.ifEmpty { DEFAULT_PRODUCT_CATEGORIES })
            prefs[Keys.INGREDIENT_CATEGORIES] = encodeCategories(settings.ingredientCategories.ifEmpty { DEFAULT_INGREDIENT_CATEGORIES })
        }
    }

    suspend fun updateGasCylinderConfig(
        cylinderType: GasCylinderType,
        cylinderPrice: Double,
        gramsPer30MinAt180: Double
    ) {
        val safePrice = cylinderPrice.coerceAtLeast(0.0)
        val safeGrams = gramsPer30MinAt180.coerceIn(50.0, 600.0)
        context.dataStore.edit { prefs ->
            val temp = prefs[Keys.DEFAULT_OVEN_TEMP] ?: 180
            prefs[Keys.GAS_CYLINDER_TYPE] = cylinderType.code
            prefs[Keys.GAS_CYLINDER_PRICE] = safePrice
            prefs[Keys.GAS_GRAMS_30MIN_180] = safeGrams
            prefs[Keys.GAS_COST_PER_MINUTE] = PricingCalculator.calculateGasConsumption(
                cylinderPrice = safePrice,
                cylinderType = cylinderType,
                ovenTempCelsius = temp,
                minutes = 1,
                baseGramsPer30MinAt180 = safeGrams
            ).costPerMinute
        }
    }

    suspend fun updateHeroPhotoPath(path: String?) {
        context.dataStore.edit { prefs ->
            if (path.isNullOrBlank()) {
                prefs.remove(Keys.HERO_PHOTO_PATH)
            } else {
                prefs[Keys.HERO_PHOTO_PATH] = path
            }
        }
    }

    suspend fun updateProductCategories(categories: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PRODUCT_CATEGORIES] = encodeCategories(categories.ifEmpty { DEFAULT_PRODUCT_CATEGORIES })
        }
    }

    suspend fun updateIngredientCategories(categories: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.INGREDIENT_CATEGORIES] = encodeCategories(categories.ifEmpty { DEFAULT_INGREDIENT_CATEGORIES })
        }
    }

    suspend fun getCurrentSettingsOnce(): BusinessSettings =
        settingsFlow.first()

    suspend fun hasMigratedToCloud(uid: String): Boolean {
        val key = stringPreferencesKey("cloud_migrated_$uid")
        val prefs = context.dataStore.data.first()
        return prefs[key] == "true"
    }

    suspend fun markMigratedToCloud(uid: String) {
        val key = stringPreferencesKey("cloud_migrated_$uid")
        context.dataStore.edit { prefs ->
            prefs[key] = "true"
        }
    }

    fun observeActiveBakeryOwnerId(uid: String): Flow<String> {
        val key = stringPreferencesKey("active_bakery_owner_$uid")
        return context.dataStore.data.map { prefs ->
            prefs[key]?.takeIf { it.isNotBlank() } ?: uid
        }
    }

    suspend fun setActiveBakeryOwnerId(uid: String, ownerUid: String?) {
        val key = stringPreferencesKey("active_bakery_owner_$uid")
        context.dataStore.edit { prefs ->
            if (ownerUid.isNullOrBlank() || ownerUid == uid) {
                prefs.remove(key)
            } else {
                prefs[key] = ownerUid
            }
        }
    }

    private fun encodeCategories(list: List<String>): String {
        val arr = JSONArray()
        list.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { arr.put(it) }
        return arr.toString()
    }

    private fun decodeCategories(raw: String?, fallback: List<String>): List<String> {
        if (raw.isNullOrBlank()) return fallback
        return runCatching {
            val arr = JSONArray(raw)
            val result = buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotEmpty() && !contains(value)) add(value)
                }
            }
            result.ifEmpty { fallback }
        }.getOrDefault(fallback)
    }
}
