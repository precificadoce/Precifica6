package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.preferences.BusinessSettings
import com.example.data.preferences.DEFAULT_INGREDIENT_CATEGORIES
import com.example.data.preferences.DEFAULT_PRODUCT_CATEGORIES
import com.example.data.preferences.ThemeMode
import com.example.domain.GasCylinderType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudIngredient(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "Outros",
    val brand: String = "",
    val purchaseLocation: String = "",
    val packageQuantity: Double = 1.0,
    val packageUnit: String = "g",
    val packagePrice: Double = 0.0,
    val stockQuantity: Double = 0.0,
    val minStockAlert: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudRecipe(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "Brigadeiros",
    val yieldQuantity: Double = 1.0,
    val yieldUnit: String = "un",
    val prepTimeMinutes: Int = 0,
    val gasMinutes: Int = 0,
    val ovenTempCelsius: Int = 180,
    val gasUsageMode: String = "OVEN",
    val stoveGasMinutes: Int = 0,
    val stoveGramsPer30Min: Double = 100.0,
    val massaMultiplier: Double = 1.0,
    val recheioMultiplier: Double = 1.0,
    val coberturaMultiplier: Double = 1.0,
    val packagingCost: Double = 0.0,
    val wastePercent: Double = 0.0,
    val overheadPercent: Double = 15.0,
    val profitMarkupPercent: Double = 100.0,
    val cardFeePercent: Double = 4.99,
    val notes: String = "",
    val photoPath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudRecipeItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val recipeId: String = "",
    val itemType: String = TYPE_INGREDIENT,
    val ingredientId: String? = null,
    val subRecipeId: String? = null,
    val quantityUsed: Double = 0.0,
    val unitUsed: String = "g",
    val gasMinutes: Int = 0,
    val section: String = "GERAL",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val TYPE_INGREDIENT = "INGREDIENT"
        const val TYPE_PRODUCT = "PRODUCT"
    }
}

data class CloudRecipeWithItems(
    val recipe: CloudRecipe,
    val items: List<CloudRecipeItem>
)

@Keep
@IgnoreExtraProperties
data class CloudQuote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerName: String = "",
    val eventDateText: String = "",
    val deliveryFee: Double = 0.0,
    val discountAmount: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudQuoteItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val quoteId: String = "",
    val recipeId: String? = null,
    val itemName: String = "",
    val quantity: Int = 1,
    val unitCost: Double = 0.0,
    val unitPrice: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CloudQuoteWithItems(
    val quote: CloudQuote,
    val items: List<CloudQuoteItem>
)

@Keep
@IgnoreExtraProperties
data class CloudBusinessSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "Minha Confeitaria",
    val hourlyRate: Double = 25.0,
    val gasCostPerMinute: Double = 0.0564,
    val gasCylinderType: String = GasCylinderType.P13.code,
    val gasCylinderPrice: Double = 110.0,
    val gasGramsPer30MinAt180: Double = 200.0,
    val defaultOvenTempCelsius: Int = 180,
    val defaultOverheadPercent: Double = 15.0,
    val defaultProfitMarkupPercent: Double = 100.0,
    val defaultCardFeePercent: Double = 4.99,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val productCategories: List<String> = DEFAULT_PRODUCT_CATEGORIES,
    val ingredientCategories: List<String> = DEFAULT_INGREDIENT_CATEGORIES,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toBusinessSettings(localHeroPhotoPath: String?): BusinessSettings =
        BusinessSettings(
            businessName = businessName.ifBlank { "Minha Confeitaria" },
            hourlyRate = hourlyRate,
            gasCostPerMinute = gasCostPerMinute,
            gasCylinderType = GasCylinderType.fromCode(gasCylinderType),
            gasCylinderPrice = gasCylinderPrice,
            gasGramsPer30MinAt180 = gasGramsPer30MinAt180,
            defaultOvenTempCelsius = defaultOvenTempCelsius.coerceIn(100, 320),
            defaultOverheadPercent = defaultOverheadPercent,
            defaultProfitMarkupPercent = defaultProfitMarkupPercent,
            defaultCardFeePercent = defaultCardFeePercent,
            themeMode = ThemeMode.fromName(themeMode),
            heroPhotoPath = localHeroPhotoPath,
            productCategories = productCategories.ifEmpty { DEFAULT_PRODUCT_CATEGORIES },
            ingredientCategories = ingredientCategories.ifEmpty { DEFAULT_INGREDIENT_CATEGORIES }
        )
}

@Keep
@IgnoreExtraProperties
data class CloudBakeryInvite(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val ownerName: String = "",
    val bakeryName: String = "",
    val memberEmail: String = "",
    val memberUid: String? = null,
    val status: String = STATUS_PENDING,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_ACCEPTED = "ACCEPTED"
    }
}

@Keep
@IgnoreExtraProperties
data class CloudBakeryMember(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val memberUid: String = "",
    val memberEmail: String = "",
    val inviteId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudFinancialEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = TYPE_EXPENSE,
    val granularity: String = GRANULARITY_DAILY,
    val monthKey: String = "",
    val entryDate: String = "",
    val title: String = "",
    val category: String = "Outros",
    val amount: Double = 0.0,
    val ingredientId: String? = null,
    val purchasedQuantity: Double? = null,
    val packageQuantity: Double? = null,
    val packageUnit: String? = null,
    val brand: String = "",
    val purchaseLocation: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val TYPE_INCOME = "INCOME"
        const val TYPE_EXPENSE = "EXPENSE"
        const val GRANULARITY_DAILY = "DAILY"
        const val GRANULARITY_MONTHLY = "MONTHLY"

        val INCOME_CATEGORIES = listOf(
            "Vendas do Mês",
            "Encomendas",
            "Vendas Balcão",
            "Delivery / Apps",
            "Bolos e Festas",
            "Outros"
        )

        val EXPENSE_CATEGORIES = listOf(
            "Insumos",
            "Embalagens",
            "Gás / Energia",
            "Entregas / Frete",
            "Taxas / Anúncios",
            "Equipamentos",
            "Outros"
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudStockMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ingredientId: String = "",
    val ingredientName: String = "",
    val brand: String = "",
    val movementType: String = TYPE_IN,
    val unitsCount: Double = 1.0,
    val unitQuantity: Double = 1.0,
    val totalQuantity: Double = 1.0,
    val unit: String = "un",
    val source: String = SOURCE_AI_PHOTO,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val TYPE_IN = "IN"
        const val TYPE_OUT = "OUT"
        const val SOURCE_AI_PHOTO = "AI_PHOTO"
        const val SOURCE_MANUAL = "MANUAL"
    }
}


