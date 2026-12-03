package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.PrecificaDoceDatabase
import com.example.data.preferences.BusinessSettings
import com.example.data.preferences.BusinessSettingsRepository
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudQuote
import com.example.data.remote.CloudQuoteItem
import com.example.data.remote.CloudRecipe
import com.example.data.remote.CloudRecipeItem
import com.example.data.remote.CloudRecipeWithItems
import com.example.data.remote.CloudQuoteWithItems
import com.example.data.remote.FirestorePrecificaRepository
import com.example.domain.GasCylinderType
import com.example.domain.MeasurementUnit
import com.example.domain.PricedIngredientLine
import com.example.domain.PricingCalculator
import com.example.domain.RecipePricingBreakdown
import com.example.util.MediaAndPrintHelper
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PricedRecipe(
    val recipe: CloudRecipe,
    val lines: List<PricedIngredientLine>,
    val breakdown: RecipePricingBreakdown
)

data class PricedQuote(
    val quote: CloudQuote,
    val items: List<CloudQuoteItem>,
    val subtotalPrice: Double,
    val subtotalCost: Double,
    val totalPrice: Double,
    val totalCost: Double,
    val netProfit: Double
)

data class PrecificaUiState(
    val isLoading: Boolean = true,
    val recipes: List<PricedRecipe> = emptyList(),
    val ingredients: List<CloudIngredient> = emptyList(),
    val quotes: List<PricedQuote> = emptyList(),
    val settings: BusinessSettings = BusinessSettings(),
    val averageMarginPercent: Double = 0.0,
    val userEmail: String? = null,
    val userName: String? = null,
    val syncError: String? = null
)

class PrecificaViewModel(
    private val currentUserId: String,
    private val userEmail: String?,
    private val userName: String?,
    private val cloudRepository: FirestorePrecificaRepository,
    private val settingsRepository: BusinessSettingsRepository,
    private val localDatabase: PrecificaDoceDatabase
) : ViewModel() {

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            cloudRepository.migrateLocalDataIfNeeded(
                userId = currentUserId,
                localDb = localDatabase,
                settingsRepo = settingsRepository
            ).onSuccess { migrated ->
                if (migrated) {
                    _feedbackMessage.value = "Dados locais sincronizados com sua conta Google!"
                }
            }.onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Erro ao sincronizar dados locais."
            }
        }
    }

    private val recipesStream = cloudRepository.observeRecipesWithItems(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            _syncError.value = "Erro ao sincronizar produtos: ${e.localizedMessage ?: "tente novamente"}"
            emit(emptyList())
        }

    private val ingredientsStream = cloudRepository.observeIngredients(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            _syncError.value = "Erro ao sincronizar insumos: ${e.localizedMessage ?: "tente novamente"}"
            emit(emptyList())
        }

    private val quotesStream = cloudRepository.observeQuotesWithItems(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            _syncError.value = "Erro ao sincronizar orçamentos: ${e.localizedMessage ?: "tente novamente"}"
            emit(emptyList())
        }

    private val cloudSettingsStream = cloudRepository.observeSettings(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            _syncError.value = "Erro ao sincronizar ajustes: ${e.localizedMessage ?: "tente novamente"}"
            emit(null)
        }

    val uiState: StateFlow<PrecificaUiState> = combine(
        recipesStream,
        ingredientsStream,
        quotesStream,
        cloudSettingsStream,
        settingsRepository.settingsFlow,
        _syncError
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val recipeList = values[0] as List<CloudRecipeWithItems>
        @Suppress("UNCHECKED_CAST")
        val ingredientList = values[1] as List<CloudIngredient>
        @Suppress("UNCHECKED_CAST")
        val quoteList = values[2] as List<CloudQuoteWithItems>
        val cloudSettings = values[3] as com.example.data.remote.CloudBusinessSettings?
        val localSettings = values[4] as BusinessSettings
        val syncError = values[5] as String?

        val effectiveSettings = cloudSettings?.toBusinessSettings(localSettings.heroPhotoPath) ?: localSettings
        val ingredientMap = ingredientList.associateBy { it.id }
        val recipeMap = recipeList.associateBy { it.recipe.id }
        val cache = mutableMapOf<String, PricedRecipe>()
        val pricedRecipes = recipeList.map { rel ->
            resolvePricedRecipe(
                recipeId = rel.recipe.id,
                recipeMap = recipeMap,
                ingredientMap = ingredientMap,
                settings = effectiveSettings,
                visiting = mutableSetOf(),
                cache = cache
            )
        }
        val pricedQuotes = quoteList.map { mapToPricedQuote(it) }
        val avgMargin = if (pricedRecipes.isNotEmpty()) {
            pricedRecipes.map { it.breakdown.realMarginOnSalePercent }.average()
        } else {
            0.0
        }

        PrecificaUiState(
            isLoading = false,
            recipes = pricedRecipes,
            ingredients = ingredientList,
            quotes = pricedQuotes,
            settings = effectiveSettings,
            averageMarginPercent = avgMargin,
            userEmail = userEmail,
            userName = userName,
            syncError = syncError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PrecificaUiState(
            isLoading = true,
            userEmail = userEmail,
            userName = userName
        )
    )

    private fun resolvePricedRecipe(
        recipeId: String,
        recipeMap: Map<String, CloudRecipeWithItems>,
        ingredientMap: Map<String, CloudIngredient>,
        settings: BusinessSettings,
        visiting: MutableSet<String>,
        cache: MutableMap<String, PricedRecipe>
    ): PricedRecipe {
        cache[recipeId]?.let { return it }

        val rel = recipeMap[recipeId]
            ?: error("Recipe $recipeId missing from map")

        if (recipeId in visiting) {
            val emptyBreakdown = PricingCalculator.calculateBreakdown(
                ingredientsCost = 0.0,
                packagingCost = rel.recipe.packagingCost,
                prepTimeMinutes = rel.recipe.prepTimeMinutes,
                hourlyRate = settings.hourlyRate,
                overheadPercent = rel.recipe.overheadPercent,
                profitMarkupPercent = rel.recipe.profitMarkupPercent,
                cardFeePercent = rel.recipe.cardFeePercent,
                yieldQuantity = rel.recipe.yieldQuantity,
                yieldUnit = rel.recipe.yieldUnit,
                gasMinutes = 0,
                gasCostPerMinute = 0.0,
                ovenTempCelsius = rel.recipe.ovenTempCelsius,
                gasGramsConsumed = 0.0,
                wastePercent = rel.recipe.wastePercent
            )
            return PricedRecipe(rel.recipe, emptyList(), emptyBreakdown)
        }

        visiting.add(recipeId)
        val lines = rel.items.mapNotNull { used ->
            if (used.itemType == CloudRecipeItem.TYPE_PRODUCT) {
                val subId = used.subRecipeId ?: return@mapNotNull null
                val subExists = recipeMap[subId] ?: return@mapNotNull null
                val pricedSub = resolvePricedRecipe(
                    recipeId = subId,
                    recipeMap = recipeMap,
                    ingredientMap = ingredientMap,
                    settings = settings,
                    visiting = visiting,
                    cache = cache
                )
                val unitCost = pricedSub.breakdown.unitCost
                PricedIngredientLine(
                    ingredientId = null,
                    subRecipeId = subId,
                    isProduct = true,
                    name = subExists.recipe.name,
                    quantityUsed = used.quantityUsed,
                    unitUsed = MeasurementUnit.UNITS,
                    packageQuantity = 1.0,
                    packageUnit = MeasurementUnit.UNITS,
                    packagePrice = unitCost,
                    gasMinutes = used.gasMinutes,
                    lineCost = used.quantityUsed * unitCost
                )
            } else {
                val ingId = used.ingredientId ?: return@mapNotNull null
                val ing = ingredientMap[ingId] ?: return@mapNotNull null
                val unitUsed = MeasurementUnit.fromSymbol(used.unitUsed)
                val packUnit = MeasurementUnit.fromSymbol(ing.packageUnit)
                val cost = PricingCalculator.calculateIngredientLineCost(
                    quantityUsed = used.quantityUsed,
                    unitUsed = unitUsed,
                    packageQuantity = ing.packageQuantity,
                    packageUnit = packUnit,
                    packagePrice = ing.packagePrice
                )
                PricedIngredientLine(
                    ingredientId = ing.id,
                    subRecipeId = null,
                    isProduct = false,
                    name = ing.name,
                    quantityUsed = used.quantityUsed,
                    unitUsed = unitUsed,
                    packageQuantity = ing.packageQuantity,
                    packageUnit = packUnit,
                    packagePrice = ing.packagePrice,
                    gasMinutes = used.gasMinutes,
                    lineCost = cost
                )
            }
        }
        visiting.remove(recipeId)

        val ingredientsSum = lines.sumOf { it.lineCost }
        val totalGasMinutes = if (rel.recipe.gasMinutes > 0) {
            rel.recipe.gasMinutes
        } else {
            lines.sumOf { it.gasMinutes }
        }
        val gasEstimate = settings.estimateGas(
            minutes = totalGasMinutes,
            ovenTempCelsius = rel.recipe.ovenTempCelsius
        )
        val breakdown = PricingCalculator.calculateBreakdown(
            ingredientsCost = ingredientsSum,
            packagingCost = rel.recipe.packagingCost,
            prepTimeMinutes = rel.recipe.prepTimeMinutes,
            hourlyRate = settings.hourlyRate,
            overheadPercent = rel.recipe.overheadPercent,
            profitMarkupPercent = rel.recipe.profitMarkupPercent,
            cardFeePercent = rel.recipe.cardFeePercent,
            yieldQuantity = rel.recipe.yieldQuantity,
            yieldUnit = rel.recipe.yieldUnit,
            gasMinutes = totalGasMinutes,
            gasCostPerMinute = gasEstimate.costPerMinute,
            ovenTempCelsius = gasEstimate.ovenTempCelsius,
            gasGramsConsumed = gasEstimate.gramsConsumed,
            wastePercent = rel.recipe.wastePercent
        )

        return PricedRecipe(
            recipe = rel.recipe,
            lines = lines,
            breakdown = breakdown
        ).also { cache[recipeId] = it }
    }

    private fun mapToPricedQuote(rel: CloudQuoteWithItems): PricedQuote {
        val subtotalPrice = rel.items.sumOf { it.unitPrice * it.quantity }
        val subtotalCost = rel.items.sumOf { it.unitCost * it.quantity }
        val totalPrice = (subtotalPrice + rel.quote.deliveryFee - rel.quote.discountAmount).coerceAtLeast(0.0)
        val totalCost = subtotalCost + rel.quote.deliveryFee
        val netProfit = totalPrice - totalCost
        return PricedQuote(
            quote = rel.quote,
            items = rel.items,
            subtotalPrice = subtotalPrice,
            subtotalCost = subtotalCost,
            totalPrice = totalPrice,
            totalCost = totalCost,
            netProfit = netProfit
        )
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun saveIngredient(
        id: String = "",
        name: String,
        category: String,
        packageQuantity: Double,
        packageUnit: String,
        packagePrice: Double
    ) {
        viewModelScope.launch {
            cloudRepository.saveIngredient(
                userId = currentUserId,
                ingredient = CloudIngredient(
                    id = id,
                    userId = currentUserId,
                    name = name.trim(),
                    category = category,
                    packageQuantity = packageQuantity,
                    packageUnit = packageUnit,
                    packagePrice = packagePrice
                )
            ).onSuccess {
                _feedbackMessage.value = if (id.isBlank()) "Insumo cadastrado!" else "Insumo atualizado!"
            }.onFailure { err ->
                _feedbackMessage.value = "Erro ao salvar insumo: ${err.localizedMessage ?: "tente novamente"}"
            }
        }
    }

    suspend fun countIngredientUsages(ingredientId: String): Int =
        cloudRepository.countIngredientUsages(currentUserId, ingredientId).getOrDefault(0)

    fun deleteIngredient(ingredientId: String) {
        viewModelScope.launch {
            cloudRepository.deleteIngredient(currentUserId, ingredientId)
                .onSuccess { _feedbackMessage.value = "Insumo removido." }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao remover insumo: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun saveRecipe(
        recipe: CloudRecipe,
        items: List<CloudRecipeItem>,
        cylinderType: GasCylinderType? = null,
        cylinderPrice: Double? = null,
        gramsPer30MinAt180: Double? = null,
        onSaved: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (cylinderType != null && cylinderPrice != null && gramsPer30MinAt180 != null) {
                val updatedSettings = uiState.value.settings.copy(
                    gasCylinderType = cylinderType,
                    gasCylinderPrice = cylinderPrice,
                    gasGramsPer30MinAt180 = gramsPer30MinAt180
                )
                settingsRepository.updateGasCylinderConfig(
                    cylinderType = cylinderType,
                    cylinderPrice = cylinderPrice,
                    gramsPer30MinAt180 = gramsPer30MinAt180
                )
                cloudRepository.saveSettings(currentUserId, updatedSettings)
            }
            cloudRepository.saveRecipe(currentUserId, recipe, items)
                .onSuccess { savedId ->
                    _feedbackMessage.value = if (recipe.id.isBlank()) "Produto salvo!" else "Produto atualizado!"
                    onSaved(savedId)
                }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao salvar produto: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun updateProductPhoto(recipeId: String, oldPhotoPath: String?, newPhotoPath: String?) {
        viewModelScope.launch {
            if (oldPhotoPath != null && oldPhotoPath != newPhotoPath) {
                MediaAndPrintHelper.deletePhotoFile(oldPhotoPath)
            }
            cloudRepository.updateProductPhoto(currentUserId, recipeId, newPhotoPath)
                .onSuccess {
                    _feedbackMessage.value = if (newPhotoPath == null) "Foto removida." else "Foto atualizada!"
                }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao atualizar foto: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun deleteRecipe(recipeId: String, photoPath: String? = null, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            MediaAndPrintHelper.deletePhotoFile(photoPath)
            cloudRepository.deleteRecipe(currentUserId, recipeId)
                .onSuccess {
                    _feedbackMessage.value = "Produto excluído."
                    onDeleted()
                }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao excluir produto: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun saveQuote(
        customerName: String,
        eventDateText: String,
        deliveryFee: Double,
        discountAmount: Double,
        notes: String,
        items: List<CloudQuoteItem>
    ) {
        viewModelScope.launch {
            cloudRepository.saveQuote(
                userId = currentUserId,
                quote = CloudQuote(
                    userId = currentUserId,
                    customerName = customerName.trim().ifBlank { "Cliente" },
                    eventDateText = eventDateText.trim(),
                    deliveryFee = deliveryFee.coerceAtLeast(0.0),
                    discountAmount = discountAmount.coerceAtLeast(0.0),
                    notes = notes.trim()
                ),
                items = items
            ).onSuccess {
                _feedbackMessage.value = "Orçamento salvo!"
            }.onFailure { err ->
                _feedbackMessage.value = "Erro ao salvar orçamento: ${err.localizedMessage ?: "tente novamente"}"
            }
        }
    }

    fun deleteQuote(quoteId: String) {
        viewModelScope.launch {
            cloudRepository.deleteQuote(currentUserId, quoteId)
                .onSuccess { _feedbackMessage.value = "Orçamento removido." }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao remover orçamento: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun updateSettings(settings: BusinessSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(settings)
            cloudRepository.saveSettings(currentUserId, settings)
                .onSuccess { _feedbackMessage.value = "Configurações salvas e sincronizadas!" }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao sincronizar ajustes: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun updateHeroPhoto(newPhotoPath: String?) {
        val oldPath = uiState.value.settings.heroPhotoPath
        viewModelScope.launch {
            if (oldPath != null && oldPath != newPhotoPath) {
                MediaAndPrintHelper.deletePhotoFile(oldPath)
            }
            settingsRepository.updateHeroPhotoPath(newPhotoPath)
            _feedbackMessage.value = if (newPhotoPath == null) "Foto padrão restaurada." else "Foto da tela inicial atualizada!"
        }
    }

    fun addProductCategory(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || clean.equals("Todos", ignoreCase = true)) return
        val current = uiState.value.settings.productCategories
        if (current.any { it.equals(clean, ignoreCase = true) }) return
        val updated = uiState.value.settings.copy(productCategories = current + clean)
        viewModelScope.launch {
            settingsRepository.updateProductCategories(updated.productCategories)
            cloudRepository.saveSettings(currentUserId, updated)
                .onSuccess { _feedbackMessage.value = "Categoria adicionada!" }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao salvar categoria: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun renameProductCategory(oldName: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty() || clean.equals("Todos", ignoreCase = true)) return
        val current = uiState.value.settings.productCategories
        if (current.any { it.equals(clean, ignoreCase = true) && !it.equals(oldName, ignoreCase = true) }) return
        val updatedCats = current.map { if (it == oldName) clean else it }
        val updated = uiState.value.settings.copy(productCategories = updatedCats)
        viewModelScope.launch {
            settingsRepository.updateProductCategories(updatedCats)
            cloudRepository.saveSettings(currentUserId, updated)
            cloudRepository.renameProductCategory(currentUserId, oldName, clean)
                .onSuccess { _feedbackMessage.value = "Categoria atualizada!" }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao renomear categoria: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun deleteProductCategory(name: String) {
        val current = uiState.value.settings.productCategories
        if (current.size <= 1) return
        val updatedCats = current.filterNot { it == name }
        val updated = uiState.value.settings.copy(productCategories = updatedCats)
        viewModelScope.launch {
            settingsRepository.updateProductCategories(updatedCats)
            cloudRepository.saveSettings(currentUserId, updated)
                .onSuccess { _feedbackMessage.value = "Categoria removida." }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao remover categoria: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun addIngredientCategory(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || clean.equals("Todos", ignoreCase = true)) return
        val current = uiState.value.settings.ingredientCategories
        if (current.any { it.equals(clean, ignoreCase = true) }) return
        val updated = uiState.value.settings.copy(ingredientCategories = current + clean)
        viewModelScope.launch {
            settingsRepository.updateIngredientCategories(updated.ingredientCategories)
            cloudRepository.saveSettings(currentUserId, updated)
                .onSuccess { _feedbackMessage.value = "Categoria adicionada!" }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao salvar categoria: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun renameIngredientCategory(oldName: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty() || clean.equals("Todos", ignoreCase = true)) return
        val current = uiState.value.settings.ingredientCategories
        if (current.any { it.equals(clean, ignoreCase = true) && !it.equals(oldName, ignoreCase = true) }) return
        val updatedCats = current.map { if (it == oldName) clean else it }
        val updated = uiState.value.settings.copy(ingredientCategories = updatedCats)
        viewModelScope.launch {
            settingsRepository.updateIngredientCategories(updatedCats)
            cloudRepository.saveSettings(currentUserId, updated)
            cloudRepository.renameIngredientCategory(currentUserId, oldName, clean)
                .onSuccess { _feedbackMessage.value = "Categoria atualizada!" }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao renomear categoria: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun deleteIngredientCategory(name: String) {
        val current = uiState.value.settings.ingredientCategories
        if (current.size <= 1) return
        val updatedCats = current.filterNot { it == name }
        val updated = uiState.value.settings.copy(ingredientCategories = updatedCats)
        viewModelScope.launch {
            settingsRepository.updateIngredientCategories(updatedCats)
            cloudRepository.saveSettings(currentUserId, updated)
                .onSuccess { _feedbackMessage.value = "Categoria removida." }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao remover categoria: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun loadStarterCatalog() {
        viewModelScope.launch {
            cloudRepository.loadStarterConfectioneryCatalog(currentUserId)
                .onSuccess { _feedbackMessage.value = "Produtos de exemplo adicionados!" }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao carregar exemplos: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    companion object {
        fun provideFactory(
            application: Application,
            userId: String,
            userEmail: String?,
            userName: String?
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val firestore = FirebaseFirestore.getInstance(
                        application.getString(R.string.firestore_database_id)
                    )
                    val cloudRepo = FirestorePrecificaRepository(db = firestore)
                    val settingsRepo = BusinessSettingsRepository(application)
                    val localDb = PrecificaDoceDatabase.getInstance(application)
                    return PrecificaViewModel(
                        currentUserId = userId,
                        userEmail = userEmail,
                        userName = userName,
                        cloudRepository = cloudRepo,
                        settingsRepository = settingsRepo,
                        localDatabase = localDb
                    ) as T
                }
            }
    }
}
