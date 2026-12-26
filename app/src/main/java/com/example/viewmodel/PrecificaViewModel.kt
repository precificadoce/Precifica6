package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.ai.AdvisorChatMessage
import com.example.data.ai.ParsedRecipeDraft
import com.example.data.ai.ParsedRecipeIngredientDraft
import com.example.data.ai.PrecificaAiService
import com.example.data.ai.ScannedReceiptIngredient
import com.example.data.ai.ScannedStockItem
import com.example.data.local.PrecificaDoceDatabase
import com.example.data.preferences.BusinessSettings
import com.example.data.preferences.BusinessSettingsRepository
import com.example.data.remote.CloudBakeryInvite
import com.example.data.remote.CloudFinancialEntry
import com.example.data.remote.CloudIngredient
import com.example.data.remote.CloudQuote
import com.example.data.remote.CloudQuoteItem
import com.example.data.remote.CloudRecipe
import com.example.data.remote.CloudRecipeItem
import com.example.data.remote.CloudRecipeWithItems
import com.example.data.remote.CloudQuoteWithItems
import com.example.data.remote.CloudStockMovement
import com.example.data.remote.FirestorePrecificaRepository
import com.example.domain.GasCylinderType
import com.example.domain.GasUsageMode
import com.example.domain.MeasurementUnit
import com.example.domain.NutritionLabelData
import com.example.domain.PricedIngredientLine
import com.example.domain.PricingCalculator
import com.example.domain.RecipePricingBreakdown
import com.example.domain.RecipeSection
import com.example.util.MediaAndPrintHelper
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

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
    val financialEntries: List<CloudFinancialEntry> = emptyList(),
    val stockMovements: List<CloudStockMovement> = emptyList(),
    val settings: BusinessSettings = BusinessSettings(),
    val averageMarginPercent: Double = 0.0,
    val userEmail: String? = null,
    val userName: String? = null,
    val currentUserId: String = "",
    val activeBakeryOwnerId: String = "",
    val isViewingSharedBakery: Boolean = false,
    val activeSharedInvite: CloudBakeryInvite? = null,
    val outgoingInvites: List<CloudBakeryInvite> = emptyList(),
    val incomingInvites: List<CloudBakeryInvite> = emptyList(),
    val isSharingBusy: Boolean = false,
    val syncError: String? = null
)

sealed interface ReceiptScanUiState {
    data object Idle : ReceiptScanUiState
    data object Loading : ReceiptScanUiState
    data class Ready(val items: List<ScannedReceiptIngredient>) : ReceiptScanUiState
    data object Saving : ReceiptScanUiState
    data class Error(val message: String) : ReceiptScanUiState
}

sealed interface StockScanUiState {
    data object Idle : StockScanUiState
    data object Loading : StockScanUiState
    data class Ready(val items: List<ScannedStockItem>) : StockScanUiState
    data object Saving : StockScanUiState
    data class Error(val message: String) : StockScanUiState
}

sealed interface RecipeAiUiState {
    data object Idle : RecipeAiUiState
    data object Loading : RecipeAiUiState
    data class Ready(val draft: ParsedRecipeDraft) : RecipeAiUiState
    data class Applying(val draft: ParsedRecipeDraft) : RecipeAiUiState
    data class Error(val message: String) : RecipeAiUiState
}

data class AdvisorUiState(
    val messages: List<AdvisorChatMessage> = emptyList(),
    val streamingText: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

sealed interface QuoteWhatsAppUiState {
    data object Idle : QuoteWhatsAppUiState
    data object Loading : QuoteWhatsAppUiState
    data class Streaming(val text: String) : QuoteWhatsAppUiState
    data class Success(val text: String) : QuoteWhatsAppUiState
    data class Error(val message: String) : QuoteWhatsAppUiState
}

sealed interface NutritionLabelUiState {
    data object Idle : NutritionLabelUiState
    data object Loading : NutritionLabelUiState
    data class Ready(val data: NutritionLabelData) : NutritionLabelUiState
    data class Error(val message: String) : NutritionLabelUiState
}

private const val AI_TAG = "PrecificaAiVM"

@OptIn(ExperimentalCoroutinesApi::class)
class PrecificaViewModel(
    private val currentUserId: String,
    private val userEmail: String?,
    private val userName: String?,
    private val cloudRepository: FirestorePrecificaRepository,
    private val settingsRepository: BusinessSettingsRepository,
    private val localDatabase: PrecificaDoceDatabase,
    private val aiService: PrecificaAiService = PrecificaAiService()
) : ViewModel() {

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _receiptScanState = MutableStateFlow<ReceiptScanUiState>(ReceiptScanUiState.Idle)
    val receiptScanState: StateFlow<ReceiptScanUiState> = _receiptScanState.asStateFlow()

    private val _stockScanState = MutableStateFlow<StockScanUiState>(StockScanUiState.Idle)
    val stockScanState: StateFlow<StockScanUiState> = _stockScanState.asStateFlow()

    private val _recipeAiState = MutableStateFlow<RecipeAiUiState>(RecipeAiUiState.Idle)
    val recipeAiState: StateFlow<RecipeAiUiState> = _recipeAiState.asStateFlow()

    private val _advisorState = MutableStateFlow(AdvisorUiState())
    val advisorState: StateFlow<AdvisorUiState> = _advisorState.asStateFlow()

    private val _quoteWhatsAppState = MutableStateFlow<QuoteWhatsAppUiState>(QuoteWhatsAppUiState.Idle)
    val quoteWhatsAppState: StateFlow<QuoteWhatsAppUiState> = _quoteWhatsAppState.asStateFlow()

    private val _nutritionLabelState = MutableStateFlow<NutritionLabelUiState>(NutritionLabelUiState.Idle)
    val nutritionLabelState: StateFlow<NutritionLabelUiState> = _nutritionLabelState.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    private val _isSharingBusy = MutableStateFlow(false)

    private val activeOwnerIdState: StateFlow<String> = settingsRepository
        .observeActiveBakeryOwnerId(currentUserId)
        .distinctUntilChanged()
        .onEach { _syncError.value = null }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = currentUserId
        )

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

    private fun isPermissionDenied(error: Throwable): Boolean {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
    }

    private suspend fun handleSharedStreamFailure(
        ownerId: String,
        label: String,
        error: Throwable
    ) {
        if (ownerId != currentUserId && isPermissionDenied(error)) {
            settingsRepository.setActiveBakeryOwnerId(currentUserId, null)
            _syncError.value = null
            _feedbackMessage.value = "Seu acesso à confeitaria compartilhada foi encerrado."
        } else {
            _syncError.value = "Erro ao sincronizar $label: ${error.localizedMessage ?: "tente novamente"}"
        }
    }

    private val attemptedCloudPhotoMigrations = mutableSetOf<String>()

    private fun migrateLegacyLocalPhotosIfNeeded(ownerId: String, recipes: List<CloudRecipeWithItems>) {
        val candidates = recipes.map { it.recipe }.filter { rec ->
            rec.id.isNotBlank() &&
                attemptedCloudPhotoMigrations.add("$ownerId:${rec.id}") &&
                MediaAndPrintHelper.isLocalPhotoFile(rec.photoPath)
        }
        if (candidates.isEmpty()) return
        viewModelScope.launch {
            for (rec in candidates) {
                val oldPath = rec.photoPath
                val cloudUri = withContext(Dispatchers.IO) {
                    MediaAndPrintHelper.convertLocalPhotoToCloudDataUri(oldPath)
                }
                if (cloudUri != null && cloudUri != oldPath) {
                    cloudRepository.updateProductPhoto(ownerId, rec.id, cloudUri)
                        .onSuccess {
                            MediaAndPrintHelper.deletePhotoFile(oldPath)
                        }
                }
            }
        }
    }

    private val recipesStream = activeOwnerIdState.flatMapLatest { ownerId ->
        cloudRepository.observeRecipesWithItems(ownerId)
            .onEach { list ->
                migrateLegacyLocalPhotosIfNeeded(ownerId, list)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleSharedStreamFailure(ownerId, "produtos", e)
                emit(emptyList())
            }
    }

    private val ingredientsStream = activeOwnerIdState.flatMapLatest { ownerId ->
        cloudRepository.observeIngredients(ownerId)
            .catch { e ->
                if (e is CancellationException) throw e
                handleSharedStreamFailure(ownerId, "insumos", e)
                emit(emptyList())
            }
    }

    private val quotesStream = activeOwnerIdState.flatMapLatest { ownerId ->
        cloudRepository.observeQuotesWithItems(ownerId)
            .catch { e ->
                if (e is CancellationException) throw e
                handleSharedStreamFailure(ownerId, "orçamentos", e)
                emit(emptyList())
            }
    }

    private val financialEntriesStream = activeOwnerIdState.flatMapLatest { ownerId ->
        cloudRepository.observeFinancialEntries(ownerId)
            .catch { e ->
                if (e is CancellationException) throw e
                handleSharedStreamFailure(ownerId, "caixa", e)
                emit(emptyList())
            }
    }

    private val stockMovementsStream = activeOwnerIdState.flatMapLatest { ownerId ->
        cloudRepository.observeStockMovements(ownerId)
            .catch { e ->
                if (e is CancellationException) throw e
                handleSharedStreamFailure(ownerId, "estoque", e)
                emit(emptyList())
            }
    }

    private val cloudSettingsStream = activeOwnerIdState.flatMapLatest { ownerId ->
        cloudRepository.observeSettings(ownerId)
            .catch { e ->
                if (e is CancellationException) throw e
                handleSharedStreamFailure(ownerId, "ajustes", e)
                emit(null)
            }
    }

    private val outgoingInvitesStream = cloudRepository.observeOutgoingInvites(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyList())
        }

    private val incomingInvitesStream = cloudRepository.observeIncomingInvites(userEmail.orEmpty())
        .onEach { invites ->
            val currentActive = activeOwnerIdState.value
            if (currentActive != currentUserId && invites.none { it.ownerUid == currentActive }) {
                settingsRepository.setActiveBakeryOwnerId(currentUserId, null)
                _feedbackMessage.value = "O acesso compartilhado foi removido. Voltando para sua confeitaria."
            }
        }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyList())
        }

    val uiState: StateFlow<PrecificaUiState> = combine(
        recipesStream,
        ingredientsStream,
        quotesStream,
        financialEntriesStream,
        stockMovementsStream,
        cloudSettingsStream,
        settingsRepository.settingsFlow,
        activeOwnerIdState,
        outgoingInvitesStream,
        incomingInvitesStream,
        _syncError,
        _isSharingBusy
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val recipeList = values[0] as List<CloudRecipeWithItems>
        @Suppress("UNCHECKED_CAST")
        val ingredientList = values[1] as List<CloudIngredient>
        @Suppress("UNCHECKED_CAST")
        val quoteList = values[2] as List<CloudQuoteWithItems>
        @Suppress("UNCHECKED_CAST")
        val financialEntryList = values[3] as List<CloudFinancialEntry>
        @Suppress("UNCHECKED_CAST")
        val stockMovementList = values[4] as List<CloudStockMovement>
        val cloudSettings = values[5] as com.example.data.remote.CloudBusinessSettings?
        val localSettings = values[6] as BusinessSettings
        val activeOwnerId = (values[7] as String).ifBlank { currentUserId }
        @Suppress("UNCHECKED_CAST")
        val outgoingInvites = values[8] as List<CloudBakeryInvite>
        @Suppress("UNCHECKED_CAST")
        val incomingInvites = values[9] as List<CloudBakeryInvite>
        val syncError = values[10] as String?
        val isSharingBusy = values[11] as Boolean

        val isShared = activeOwnerId != currentUserId
        val activeSharedInvite = if (isShared) {
            incomingInvites.firstOrNull { it.ownerUid == activeOwnerId }
        } else {
            null
        }

        val effectiveSettings = cloudSettings?.toBusinessSettings(
            if (isShared) null else localSettings.heroPhotoPath
        ) ?: if (isShared) {
            BusinessSettings(
                businessName = activeSharedInvite?.bakeryName?.ifBlank { "Confeitaria Compartilhada" }
                    ?: "Confeitaria Compartilhada"
            )
        } else {
            localSettings
        }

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
            financialEntries = financialEntryList,
            stockMovements = stockMovementList,
            settings = effectiveSettings,
            averageMarginPercent = avgMargin,
            userEmail = userEmail,
            userName = userName,
            currentUserId = currentUserId,
            activeBakeryOwnerId = activeOwnerId,
            isViewingSharedBakery = isShared,
            activeSharedInvite = activeSharedInvite,
            outgoingInvites = outgoingInvites,
            incomingInvites = incomingInvites,
            isSharingBusy = isSharingBusy,
            syncError = syncError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PrecificaUiState(
            isLoading = true,
            userEmail = userEmail,
            userName = userName,
            currentUserId = currentUserId,
            activeBakeryOwnerId = currentUserId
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
        val massaMult = rel.recipe.massaMultiplier.coerceIn(0.1, 100.0)
        val recheioMult = rel.recipe.recheioMultiplier.coerceIn(0.1, 100.0)
        val coberturaMult = rel.recipe.coberturaMultiplier.coerceIn(0.1, 100.0)

        fun multiplierFor(section: RecipeSection): Double = when (section) {
            RecipeSection.MASSA -> massaMult
            RecipeSection.RECHEIO -> recheioMult
            RecipeSection.COBERTURA -> coberturaMult
            RecipeSection.GERAL -> 1.0
        }

        val lines = rel.items.mapNotNull { used ->
            val section = RecipeSection.fromCode(used.section)
            val mult = multiplierFor(section)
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
                    lineCost = used.quantityUsed * unitCost,
                    section = section,
                    sectionMultiplier = mult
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
                    lineCost = cost,
                    section = section,
                    sectionMultiplier = mult
                )
            }
        }
        visiting.remove(recipeId)

        val massaCost = lines.filter { it.section == RecipeSection.MASSA }.sumOf { it.effectiveLineCost }
        val recheioCost = lines.filter { it.section == RecipeSection.RECHEIO }.sumOf { it.effectiveLineCost }
        val coberturaCost = lines.filter { it.section == RecipeSection.COBERTURA }.sumOf { it.effectiveLineCost }
        val geralCost = lines.filter { it.section == RecipeSection.GERAL }.sumOf { it.effectiveLineCost }
        val ingredientsSum = massaCost + recheioCost + coberturaCost + geralCost

        val legacyOvenMinutes = if (rel.recipe.gasMinutes > 0) {
            rel.recipe.gasMinutes
        } else {
            lines.sumOf { it.gasMinutes }
        }
        val gasMode = GasUsageMode.fromCode(rel.recipe.gasUsageMode)
        val combinedGas = PricingCalculator.calculateCombinedGasConsumption(
            cylinderPrice = settings.gasCylinderPrice,
            cylinderType = settings.gasCylinderType,
            mode = gasMode,
            ovenTempCelsius = rel.recipe.ovenTempCelsius,
            ovenMinutes = legacyOvenMinutes,
            baseOvenGramsPer30MinAt180 = settings.gasGramsPer30MinAt180,
            stoveMinutes = rel.recipe.stoveGasMinutes,
            stoveGramsPer30Min = rel.recipe.stoveGramsPer30Min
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
            wastePercent = rel.recipe.wastePercent,
            combinedGasEstimate = combinedGas,
            massaMultiplier = massaMult,
            recheioMultiplier = recheioMult,
            coberturaMultiplier = coberturaMult,
            massaCost = massaCost,
            recheioCost = recheioCost,
            coberturaCost = coberturaCost,
            geralCost = geralCost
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

    private fun targetBakeryOwnerId(): String = activeOwnerIdState.value.ifBlank { currentUserId }

    fun saveIngredient(
        id: String = "",
        name: String,
        category: String,
        brand: String = "",
        purchaseLocation: String = "",
        packageQuantity: Double,
        packageUnit: String,
        packagePrice: Double,
        stockQuantity: Double? = null,
        minStockAlert: Double? = null,
        onSaved: (CloudIngredient) -> Unit = {}
    ) {
        val ownerId = targetBakeryOwnerId()
        val existing = if (id.isNotBlank()) uiState.value.ingredients.firstOrNull { it.id == id } else null
        val candidate = CloudIngredient(
            id = id,
            userId = ownerId,
            name = name.trim(),
            category = category,
            brand = brand.trim(),
            purchaseLocation = purchaseLocation.trim(),
            packageQuantity = packageQuantity,
            packageUnit = packageUnit,
            packagePrice = packagePrice,
            stockQuantity = (stockQuantity ?: existing?.stockQuantity ?: 0.0).coerceAtLeast(0.0),
            minStockAlert = (minStockAlert ?: existing?.minStockAlert ?: 0.0).coerceAtLeast(0.0)
        )
        viewModelScope.launch {
            cloudRepository.saveIngredient(
                userId = ownerId,
                ingredient = candidate
            ).onSuccess { savedId ->
                _feedbackMessage.value = if (id.isBlank()) "Insumo cadastrado!" else "Insumo atualizado!"
                onSaved(candidate.copy(id = savedId))
            }.onFailure { err ->
                _feedbackMessage.value = "Erro ao salvar insumo: ${err.localizedMessage ?: "tente novamente"}"
            }
        }
    }

    suspend fun countIngredientUsages(ingredientId: String): Int =
        cloudRepository.countIngredientUsages(targetBakeryOwnerId(), ingredientId).getOrDefault(0)

    fun deleteIngredient(ingredientId: String) {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            cloudRepository.deleteIngredient(ownerId, ingredientId)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (cylinderType != null && cylinderPrice != null && gramsPer30MinAt180 != null) {
                val updatedSettings = uiState.value.settings.copy(
                    gasCylinderType = cylinderType,
                    gasCylinderPrice = cylinderPrice,
                    gasGramsPer30MinAt180 = gramsPer30MinAt180
                )
                if (ownerId == currentUserId) {
                    settingsRepository.updateGasCylinderConfig(
                        cylinderType = cylinderType,
                        cylinderPrice = cylinderPrice,
                        gramsPer30MinAt180 = gramsPer30MinAt180
                    )
                }
                cloudRepository.saveSettings(ownerId, updatedSettings)
            }
            cloudRepository.saveRecipe(ownerId, recipe, items)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (oldPhotoPath != null && oldPhotoPath != newPhotoPath) {
                MediaAndPrintHelper.deletePhotoFile(oldPhotoPath)
            }
            cloudRepository.updateProductPhoto(ownerId, recipeId, newPhotoPath)
                .onSuccess {
                    _feedbackMessage.value = if (newPhotoPath == null) "Foto removida." else "Foto atualizada!"
                }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao atualizar foto: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun deleteRecipe(recipeId: String, photoPath: String? = null, onDeleted: () -> Unit = {}) {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            MediaAndPrintHelper.deletePhotoFile(photoPath)
            cloudRepository.deleteRecipe(ownerId, recipeId)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            cloudRepository.saveQuote(
                userId = ownerId,
                quote = CloudQuote(
                    userId = ownerId,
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            cloudRepository.deleteQuote(ownerId, quoteId)
                .onSuccess { _feedbackMessage.value = "Orçamento removido." }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao remover orçamento: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun saveFinancialEntry(
        id: String = "",
        type: String,
        granularity: String,
        monthKey: String,
        entryDate: String,
        title: String,
        category: String,
        amount: Double,
        ingredientId: String? = null,
        purchasedQuantity: Double? = null,
        packageQuantity: Double? = null,
        packageUnit: String? = null,
        brand: String = "",
        purchaseLocation: String = "",
        notes: String = "",
        ingredientToUpdate: CloudIngredient? = null,
        addToStock: Boolean = false,
        stockSource: String = CloudStockMovement.SOURCE_MANUAL,
        onSaved: () -> Unit = {}
    ) {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            val isStockEligibleCategory = category == "Insumos" || category == "Embalagens"
            val shouldSyncStock = addToStock &&
                type == CloudFinancialEntry.TYPE_EXPENSE &&
                (isStockEligibleCategory || ingredientToUpdate != null || !ingredientId.isNullOrBlank())

            var resolvedIngredient: CloudIngredient? = ingredientToUpdate?.takeIf { it.id.isNotBlank() }
                ?: ingredientId?.takeIf { it.isNotBlank() }?.let { linkedId ->
                    uiState.value.ingredients.firstOrNull { it.id == linkedId }
                }
            var createdNewCatalogIng = false
            var syncedCatalog = false

            if (ingredientToUpdate != null && ingredientToUpdate.id.isNotBlank()) {
                val ingRes = cloudRepository.saveIngredient(
                    userId = ownerId,
                    ingredient = ingredientToUpdate.copy(userId = ownerId)
                )
                syncedCatalog = ingRes.isSuccess
                if (ingRes.isSuccess) {
                    resolvedIngredient = ingredientToUpdate.copy(userId = ownerId)
                }
            } else if (shouldSyncStock && resolvedIngredient == null && title.isNotBlank()) {
                val boughtUnits = (purchasedQuantity ?: 1.0).coerceAtLeast(1.0)
                val unitPrice = if (boughtUnits > 0.0) amount / boughtUnits else amount
                val defaultCat = uiState.value.settings.ingredientCategories.firstOrNull {
                    it.equals(category, ignoreCase = true)
                } ?: uiState.value.settings.ingredientCategories.firstOrNull() ?: "Outros"
                val newIng = CloudIngredient(
                    id = "",
                    userId = ownerId,
                    name = title.trim(),
                    category = defaultCat,
                    brand = brand.trim(),
                    purchaseLocation = purchaseLocation.trim(),
                    packageQuantity = (packageQuantity ?: 1.0).coerceAtLeast(0.01),
                    packageUnit = packageUnit?.takeIf { it.isNotBlank() } ?: "un",
                    packagePrice = unitPrice.coerceAtLeast(0.0),
                    stockQuantity = 0.0
                )
                val saveNewRes = cloudRepository.saveIngredient(ownerId, newIng)
                saveNewRes.onSuccess { newId ->
                    resolvedIngredient = newIng.copy(id = newId)
                    createdNewCatalogIng = true
                }
            }

            val entryRes = cloudRepository.saveFinancialEntry(
                userId = ownerId,
                entry = CloudFinancialEntry(
                    id = id,
                    userId = ownerId,
                    type = type,
                    granularity = granularity,
                    monthKey = monthKey,
                    entryDate = entryDate,
                    title = title,
                    category = category,
                    amount = amount,
                    ingredientId = resolvedIngredient?.id ?: ingredientId,
                    purchasedQuantity = purchasedQuantity,
                    packageQuantity = packageQuantity,
                    packageUnit = packageUnit,
                    brand = brand,
                    purchaseLocation = purchaseLocation,
                    notes = notes
                )
            )
            entryRes.onSuccess {
                var addedStock = false
                if (shouldSyncStock) {
                    val units = (purchasedQuantity ?: 1.0).coerceAtLeast(0.01)
                    val pkgQty = (packageQuantity ?: resolvedIngredient?.packageQuantity ?: 1.0).coerceAtLeast(0.01)
                    val pkgUnit = packageUnit?.takeIf { it.isNotBlank() }
                        ?: resolvedIngredient?.packageUnit
                        ?: "un"
                    val stockRes = cloudRepository.applyStockMovementsBatch(
                        userId = ownerId,
                        entries = listOf(
                            FirestorePrecificaRepository.StockBatchEntry(
                                existingIngredient = resolvedIngredient,
                                productName = title.trim().ifBlank { resolvedIngredient?.name.orEmpty() },
                                category = resolvedIngredient?.category ?: category,
                                brand = brand.trim().ifBlank { resolvedIngredient?.brand.orEmpty() },
                                movementType = CloudStockMovement.TYPE_IN,
                                unitsCount = units,
                                unitQuantity = pkgQty,
                                unitSymbol = pkgUnit,
                                source = stockSource,
                                notes = buildString {
                                    append("Compra via Caixa")
                                    if (purchaseLocation.isNotBlank()) append(" • ${purchaseLocation.trim()}")
                                    if (notes.isNotBlank()) append(" • ${notes.trim()}")
                                }
                            )
                        )
                    )
                    addedStock = stockRes.isSuccess
                }

                val label = if (type == CloudFinancialEntry.TYPE_INCOME) "Receita" else "Despesa"
                _feedbackMessage.value = when {
                    addedStock && syncedCatalog -> "$label salva, preço atualizado e estoque somado!"
                    addedStock && createdNewCatalogIng -> "$label salva, insumo criado no catálogo e estoque somado!"
                    addedStock -> "$label salva e adicionada ao estoque!"
                    syncedCatalog -> "$label salva e preço do insumo atualizado nas receitas!"
                    id.isBlank() -> "$label registrada!"
                    else -> "$label atualizada!"
                }
                onSaved()
            }.onFailure { err ->
                _feedbackMessage.value = "Erro ao salvar lançamento: ${err.localizedMessage ?: "tente novamente"}"
            }
        }
    }

    data class ReceiptBatchExpenseItem(
        val title: String,
        val category: String,
        val purchasedQuantity: Double,
        val packageQuantity: Double,
        val packageUnit: String,
        val unitPrice: Double,
        val brand: String,
        val purchaseLocation: String
    )

    fun saveReceiptExpensesBatch(
        items: List<ReceiptBatchExpenseItem>,
        granularity: String,
        monthKey: String,
        entryDate: String,
        addToStock: Boolean,
        stockSource: String = CloudStockMovement.SOURCE_AI_PHOTO,
        onCompleted: () -> Unit = {}
    ) {
        val validItems = items.filter { it.title.isNotBlank() && it.purchasedQuantity > 0.0 && it.unitPrice > 0.0 }
        if (validItems.isEmpty()) {
            onCompleted()
            return
        }
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            val knownIngredients = uiState.value.ingredients.toMutableList()
            val stockEntries = mutableListOf<FirestorePrecificaRepository.StockBatchEntry>()
            var savedCount = 0
            var createdCatalogCount = 0
            var failedCount = 0

            validItems.forEach { item ->
                val totalAmount = item.purchasedQuantity * item.unitPrice
                val isStockEligible = item.category == "Insumos" || item.category == "Embalagens"
                val shouldSync = addToStock && isStockEligible

                var resolvedIng = knownIngredients.firstOrNull {
                    it.name.trim().equals(item.title.trim(), ignoreCase = true)
                }

                if (shouldSync && resolvedIng == null) {
                    val defaultCat = uiState.value.settings.ingredientCategories.firstOrNull {
                        it.equals(item.category, ignoreCase = true)
                    } ?: uiState.value.settings.ingredientCategories.firstOrNull() ?: "Outros"
                    val newIng = CloudIngredient(
                        id = "",
                        userId = ownerId,
                        name = item.title.trim(),
                        category = defaultCat,
                        brand = item.brand.trim(),
                        purchaseLocation = item.purchaseLocation.trim(),
                        packageQuantity = item.packageQuantity.coerceAtLeast(0.01),
                        packageUnit = item.packageUnit.ifBlank { "un" },
                        packagePrice = item.unitPrice.coerceAtLeast(0.0),
                        stockQuantity = 0.0
                    )
                    cloudRepository.saveIngredient(ownerId, newIng).onSuccess { newId ->
                        val created = newIng.copy(id = newId)
                        knownIngredients.add(created)
                        resolvedIng = created
                        createdCatalogCount++
                    }
                }

                val entryRes = cloudRepository.saveFinancialEntry(
                    userId = ownerId,
                    entry = CloudFinancialEntry(
                        id = "",
                        userId = ownerId,
                        type = CloudFinancialEntry.TYPE_EXPENSE,
                        granularity = granularity,
                        monthKey = monthKey,
                        entryDate = entryDate,
                        title = item.title.trim(),
                        category = item.category,
                        amount = totalAmount,
                        ingredientId = resolvedIng?.id,
                        purchasedQuantity = item.purchasedQuantity,
                        packageQuantity = item.packageQuantity.coerceAtLeast(0.01),
                        packageUnit = item.packageUnit.ifBlank { "un" },
                        brand = item.brand.trim(),
                        purchaseLocation = item.purchaseLocation.trim(),
                        notes = "Lançado via nota fiscal (IA)"
                    )
                )

                if (entryRes.isSuccess) {
                    savedCount++
                    if (shouldSync) {
                        stockEntries.add(
                            FirestorePrecificaRepository.StockBatchEntry(
                                existingIngredient = resolvedIng,
                                productName = item.title.trim(),
                                category = resolvedIng?.category ?: item.category,
                                brand = item.brand.trim().ifBlank { resolvedIng?.brand.orEmpty() },
                                movementType = CloudStockMovement.TYPE_IN,
                                unitsCount = item.purchasedQuantity.coerceAtLeast(0.01),
                                unitQuantity = item.packageQuantity.coerceAtLeast(0.01),
                                unitSymbol = item.packageUnit.ifBlank { resolvedIng?.packageUnit ?: "un" },
                                source = stockSource,
                                notes = buildString {
                                    append("Nota fiscal via Caixa")
                                    if (item.purchaseLocation.isNotBlank()) append(" • ${item.purchaseLocation.trim()}")
                                }
                            )
                        )
                    }
                } else {
                    failedCount++
                }
            }

            var stockSyncedCount = 0
            if (stockEntries.isNotEmpty()) {
                val stockRes = cloudRepository.applyStockMovementsBatch(ownerId, stockEntries)
                if (stockRes.isSuccess) {
                    stockSyncedCount = stockEntries.size
                }
            }

            _feedbackMessage.value = when {
                savedCount == 0 -> "Não foi possível salvar os itens da nota."
                stockSyncedCount > 0 && createdCatalogCount > 0 ->
                    "$savedCount item(ns) no Caixa, $stockSyncedCount no Estoque ($createdCatalogCount novo(s) no catálogo)!"
                stockSyncedCount > 0 ->
                    "$savedCount item(ns) no Caixa e $stockSyncedCount somado(s) no Estoque!"
                failedCount > 0 ->
                    "$savedCount item(ns) salvo(s), $failedCount com falha."
                else -> "$savedCount item(ns) da nota salvo(s) no Caixa!"
            }
            onCompleted()
        }
    }

    fun deleteFinancialEntry(entryId: String) {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            cloudRepository.deleteFinancialEntry(ownerId, entryId)
                .onSuccess { _feedbackMessage.value = "Lançamento removido." }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao remover lançamento: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun updateSettings(settings: BusinessSettings) {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (ownerId == currentUserId) {
                settingsRepository.updateSettings(settings)
            }
            cloudRepository.saveSettings(ownerId, settings)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (ownerId == currentUserId) {
                settingsRepository.updateProductCategories(updated.productCategories)
            }
            cloudRepository.saveSettings(ownerId, updated)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (ownerId == currentUserId) {
                settingsRepository.updateProductCategories(updatedCats)
            }
            cloudRepository.saveSettings(ownerId, updated)
            cloudRepository.renameProductCategory(ownerId, oldName, clean)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (ownerId == currentUserId) {
                settingsRepository.updateProductCategories(updatedCats)
            }
            cloudRepository.saveSettings(ownerId, updated)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (ownerId == currentUserId) {
                settingsRepository.updateIngredientCategories(updated.ingredientCategories)
            }
            cloudRepository.saveSettings(ownerId, updated)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (ownerId == currentUserId) {
                settingsRepository.updateIngredientCategories(updatedCats)
            }
            cloudRepository.saveSettings(ownerId, updated)
            cloudRepository.renameIngredientCategory(ownerId, oldName, clean)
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
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            if (ownerId == currentUserId) {
                settingsRepository.updateIngredientCategories(updatedCats)
            }
            cloudRepository.saveSettings(ownerId, updated)
                .onSuccess { _feedbackMessage.value = "Categoria removida." }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao remover categoria: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun loadStarterCatalog() {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            cloudRepository.loadStarterConfectioneryCatalog(ownerId)
                .onSuccess { _feedbackMessage.value = "Produtos de exemplo adicionados!" }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao carregar exemplos: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun grantSharedAccess(targetEmail: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSharingBusy.value = true
            try {
                cloudRepository.grantSharedAccess(
                    ownerUid = currentUserId,
                    ownerEmail = userEmail,
                    ownerName = userName,
                    bakeryName = uiState.value.settings.businessName,
                    targetEmail = targetEmail
                ).onSuccess {
                    _feedbackMessage.value = "Acesso liberado para ${targetEmail.trim().lowercase()}!"
                    onSuccess()
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Não foi possível liberar o acesso."
                }
            } finally {
                _isSharingBusy.value = false
            }
        }
    }

    fun revokeSharedAccess(invite: CloudBakeryInvite) {
        viewModelScope.launch {
            _isSharingBusy.value = true
            try {
                cloudRepository.revokeSharedAccess(currentUserId, invite)
                    .onSuccess {
                        _feedbackMessage.value = "Acesso de ${invite.memberEmail} removido."
                    }.onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Erro ao remover acesso."
                    }
            } finally {
                _isSharingBusy.value = false
            }
        }
    }

    fun acceptAndOpenInvite(invite: CloudBakeryInvite) {
        viewModelScope.launch {
            _isSharingBusy.value = true
            try {
                cloudRepository.acceptSharedInvite(
                    myUid = currentUserId,
                    myEmail = userEmail,
                    invite = invite
                ).onSuccess {
                    settingsRepository.setActiveBakeryOwnerId(currentUserId, invite.ownerUid)
                    _feedbackMessage.value = "Acessando ${invite.bakeryName}!"
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Não foi possível entrar na confeitaria."
                }
            } finally {
                _isSharingBusy.value = false
            }
        }
    }

    fun switchToOwnBakery() {
        viewModelScope.launch {
            settingsRepository.setActiveBakeryOwnerId(currentUserId, null)
            _syncError.value = null
            _feedbackMessage.value = "Voltando para sua confeitaria."
        }
    }

    fun leaveSharedBakery(invite: CloudBakeryInvite) {
        viewModelScope.launch {
            _isSharingBusy.value = true
            try {
                cloudRepository.leaveSharedBakery(currentUserId, invite)
                    .onSuccess {
                        if (activeOwnerIdState.value == invite.ownerUid) {
                            settingsRepository.setActiveBakeryOwnerId(currentUserId, null)
                        }
                        _feedbackMessage.value = "Você saiu de ${invite.bakeryName}."
                    }.onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Erro ao sair do acesso compartilhado."
                    }
            } finally {
                _isSharingBusy.value = false
            }
        }
    }

    // --- AI Features ---

    fun resetReceiptScan() {
        _receiptScanState.value = ReceiptScanUiState.Idle
    }

    fun scanReceiptImage(bitmap: Bitmap?, extraNote: String = "") {
        if (bitmap == null && extraNote.isBlank()) {
            _receiptScanState.value = ReceiptScanUiState.Error(
                "Envie uma foto ou fale/digite os insumos que deseja cadastrar."
            )
            return
        }
        viewModelScope.launch {
            _receiptScanState.value = ReceiptScanUiState.Loading
            try {
                val items = aiService.parseReceiptFromImage(
                    bitmap = bitmap,
                    extraNote = extraNote,
                    ingredientCategories = uiState.value.settings.ingredientCategories
                )
                if (items.isEmpty()) {
                    _receiptScanState.value = ReceiptScanUiState.Error(
                        "Nenhum insumo de confeitaria foi encontrado. Tente ser mais claro ou usar uma foto mais nítida."
                    )
                } else {
                    _receiptScanState.value = ReceiptScanUiState.Ready(items)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Receipt scan timed out", e)
                _receiptScanState.value = ReceiptScanUiState.Error(
                    "A leitura do cupom demorou muito e expirou. Tente novamente."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Receipt scan failed", e)
                _receiptScanState.value = ReceiptScanUiState.Error(
                    e.localizedMessage ?: "Não foi possível ler o cupom com a IA."
                )
            }
        }
    }

    fun saveScannedIngredients(
        items: List<ScannedReceiptIngredient>,
        onCompleted: () -> Unit = {}
    ) {
        val selected = items.filter { it.selected && it.name.isNotBlank() }
        if (selected.isEmpty()) return
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            _receiptScanState.value = ReceiptScanUiState.Saving
            var savedCount = 0
            var lastError: Throwable? = null
            for (item in selected) {
                val result = cloudRepository.saveIngredient(
                    userId = ownerId,
                    ingredient = CloudIngredient(
                        id = "",
                        userId = ownerId,
                        name = item.name.trim(),
                        category = item.category,
                        brand = item.brand.trim(),
                        purchaseLocation = item.purchaseLocation.trim(),
                        packageQuantity = item.packageQuantity.coerceAtLeast(0.01),
                        packageUnit = item.packageUnit,
                        packagePrice = item.packagePrice.coerceAtLeast(0.0)
                    )
                )
                if (result.isSuccess) {
                    savedCount++
                } else {
                    lastError = result.exceptionOrNull()
                }
            }
            if (savedCount > 0) {
                _feedbackMessage.value = "$savedCount insumo(s) importado(s) com sucesso!"
                _receiptScanState.value = ReceiptScanUiState.Idle
                onCompleted()
            } else {
                _receiptScanState.value = ReceiptScanUiState.Error(
                    lastError?.localizedMessage ?: "Não foi possível salvar os insumos."
                )
            }
        }
    }

    fun resetStockScan() {
        _stockScanState.value = StockScanUiState.Idle
    }

    fun scanStockPhoto(bitmap: Bitmap?, movementType: String, extraNote: String = "") {
        if (bitmap == null && extraNote.isBlank()) {
            _stockScanState.value = StockScanUiState.Error(
                "Tire uma foto ou fale/digite os itens para o estoque."
            )
            return
        }
        viewModelScope.launch {
            _stockScanState.value = StockScanUiState.Loading
            try {
                val state = uiState.value
                val items = aiService.identifyStockItemsFromImage(
                    bitmap = bitmap,
                    movementType = movementType,
                    extraNote = extraNote,
                    catalogIngredients = state.ingredients,
                    ingredientCategories = state.settings.ingredientCategories
                )
                if (items.isEmpty()) {
                    _stockScanState.value = StockScanUiState.Error(
                        "Não foi possível identificar nenhum produto. Tente aproximar os rótulos ou falar o nome e quantidade."
                    )
                } else {
                    _stockScanState.value = StockScanUiState.Ready(items)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Stock photo scan timed out", e)
                _stockScanState.value = StockScanUiState.Error(
                    "A análise da foto demorou muito e expirou. Tente novamente."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Stock photo scan failed", e)
                _stockScanState.value = StockScanUiState.Error(
                    e.localizedMessage ?: "Não foi possível analisar a foto com a IA."
                )
            }
        }
    }

    fun confirmStockMovementsBatch(
        entries: List<FirestorePrecificaRepository.StockBatchEntry>,
        movementType: String,
        logExpenseToCash: Boolean = false,
        expenseAmount: Double = 0.0,
        expenseCategory: String = "Insumos",
        expenseLocation: String = "",
        onCompleted: () -> Unit = {}
    ) {
        if (entries.isEmpty()) return
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            _stockScanState.value = StockScanUiState.Saving
            cloudRepository.applyStockMovementsBatch(
                userId = ownerId,
                entries = entries
            ).onSuccess { count ->
                var loggedToCash = false
                if (logExpenseToCash && movementType == CloudStockMovement.TYPE_IN && expenseAmount > 0.0) {
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val monthKey = today.take(7)
                    val summaryTitle = if (entries.size == 1) {
                        entries.first().productName.ifBlank { "Compra de estoque" }
                    } else {
                        "Compra estoque ($count itens)"
                    }
                    val first = entries.firstOrNull()
                    val single = entries.singleOrNull()
                    val notesText = entries.joinToString(", ") {
                        "${PricingCalculator.formatQuantity(it.unitsCount)}x ${it.productName}"
                    }.take(300)
                    val cashRes = cloudRepository.saveFinancialEntry(
                        userId = ownerId,
                        entry = CloudFinancialEntry(
                            id = "",
                            userId = ownerId,
                            type = CloudFinancialEntry.TYPE_EXPENSE,
                            granularity = CloudFinancialEntry.GRANULARITY_DAILY,
                            monthKey = monthKey,
                            entryDate = today,
                            title = summaryTitle,
                            category = expenseCategory.ifBlank { "Insumos" },
                            amount = expenseAmount,
                            ingredientId = single?.existingIngredient?.id,
                            purchasedQuantity = single?.unitsCount,
                            packageQuantity = single?.unitQuantity,
                            packageUnit = single?.unitSymbol,
                            brand = first?.brand.orEmpty(),
                            purchaseLocation = expenseLocation.trim(),
                            notes = "Via Estoque • $notesText"
                        )
                    )
                    loggedToCash = cashRes.isSuccess
                }
                val actionLabel = if (movementType == CloudStockMovement.TYPE_OUT) "baixa(s)" else "entrada(s)"
                _feedbackMessage.value = if (loggedToCash) {
                    "$count $actionLabel registrada(s) no estoque e lançada no Caixa!"
                } else {
                    "$count $actionLabel registrada(s) no estoque!"
                }
                _stockScanState.value = StockScanUiState.Idle
                onCompleted()
            }.onFailure { err ->
                _stockScanState.value = StockScanUiState.Error(
                    err.localizedMessage ?: "Erro ao atualizar o estoque."
                )
            }
        }
    }

    fun updateIngredientMinStock(ingredientId: String, minStockAlert: Double) {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            cloudRepository.updateIngredientMinStock(ownerId, ingredientId, minStockAlert)
                .onSuccess {
                    _feedbackMessage.value = if (minStockAlert > 0.0) {
                        "Estoque mínimo atualizado!"
                    } else {
                        "Alerta de estoque mínimo removido."
                    }
                }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao salvar estoque mínimo: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun deleteStockMovement(movementId: String) {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            cloudRepository.deleteStockMovement(ownerId, movementId)
                .onSuccess { _feedbackMessage.value = "Registro removido do histórico." }
                .onFailure { err ->
                    _feedbackMessage.value = "Erro ao remover registro: ${err.localizedMessage ?: "tente novamente"}"
                }
        }
    }

    fun resetRecipeAiParse() {
        _recipeAiState.value = RecipeAiUiState.Idle
    }

    fun parseRecipeWithAi(recipeText: String, recipeImage: Bitmap?) {
        if (recipeText.isBlank() && recipeImage == null) {
            _recipeAiState.value = RecipeAiUiState.Error("Cole o texto da receita ou escolha uma imagem.")
            return
        }
        viewModelScope.launch {
            _recipeAiState.value = RecipeAiUiState.Loading
            try {
                val state = uiState.value
                val draft = aiService.parseRecipeDraft(
                    recipeText = recipeText,
                    recipeImage = recipeImage,
                    catalogIngredients = state.ingredients,
                    productCategories = state.settings.productCategories,
                    ingredientCategories = state.settings.ingredientCategories
                )
                _recipeAiState.value = RecipeAiUiState.Ready(draft)
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Recipe AI parse timed out", e)
                _recipeAiState.value = RecipeAiUiState.Error(
                    "A montagem da receita demorou muito e expirou. Tente novamente."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Recipe AI parse failed", e)
                _recipeAiState.value = RecipeAiUiState.Error(
                    e.localizedMessage ?: "Não foi possível interpretar a receita com a IA."
                )
            }
        }
    }

    fun applyAiRecipeDraft(
        draft: ParsedRecipeDraft,
        selectedItems: List<ParsedRecipeIngredientDraft>,
        onApplied: (ParsedRecipeDraft, List<Pair<ParsedRecipeIngredientDraft, CloudIngredient>>) -> Unit
    ) {
        val ownerId = targetBakeryOwnerId()
        viewModelScope.launch {
            _recipeAiState.value = RecipeAiUiState.Applying(draft)
            try {
                val existingById = uiState.value.ingredients.associateBy { it.id }
                val resolved = mutableListOf<Pair<ParsedRecipeIngredientDraft, CloudIngredient>>()

                for (item in selectedItems.filter { it.include }) {
                    val existing = item.matchedIngredientId?.let { existingById[it] }
                    if (existing != null) {
                        resolved.add(item to existing)
                    } else {
                        val candidate = CloudIngredient(
                            id = "",
                            userId = ownerId,
                            name = item.suggestedName.trim().ifBlank { "Insumo" },
                            category = item.suggestedCategory,
                            packageQuantity = item.estimatedPackageQuantity.coerceAtLeast(0.01),
                            packageUnit = item.estimatedPackageUnit.symbol,
                            packagePrice = item.estimatedPackagePrice.coerceAtLeast(0.0)
                        )
                        val saveRes = cloudRepository.saveIngredient(ownerId, candidate)
                        val newId = saveRes.getOrElse { throw it }
                        resolved.add(item to candidate.copy(id = newId))
                    }
                }

                _recipeAiState.value = RecipeAiUiState.Idle
                _feedbackMessage.value = "Ficha técnica preenchida com IA!"
                onApplied(draft, resolved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Applying AI recipe draft failed", e)
                _recipeAiState.value = RecipeAiUiState.Error(
                    e.localizedMessage ?: "Erro ao cadastrar os novos insumos da receita."
                )
            }
        }
    }

    fun sendAdvisorQuestion(question: String) {
        val clean = question.trim()
        if (clean.isEmpty() || _advisorState.value.isLoading) return

        val previousHistory = _advisorState.value.messages
        val userMsg = AdvisorChatMessage(
            id = "u_${UUID.randomUUID()}",
            isUser = true,
            text = clean
        )
        _advisorState.value = _advisorState.value.copy(
            messages = previousHistory + userMsg,
            streamingText = null,
            isLoading = true,
            errorMessage = null
        )

        viewModelScope.launch {
            try {
                val state = uiState.value
                val replyText = aiService.streamAdvisorReply(
                    history = previousHistory,
                    userQuestion = clean,
                    settings = state.settings,
                    recipes = state.recipes,
                    quotes = state.quotes
                ) { partial ->
                    _advisorState.value = _advisorState.value.copy(
                        streamingText = partial,
                        isLoading = true
                    )
                }
                val modelMsg = AdvisorChatMessage(
                    id = "m_${UUID.randomUUID()}",
                    isUser = false,
                    text = replyText
                )
                _advisorState.value = _advisorState.value.copy(
                    messages = _advisorState.value.messages + modelMsg,
                    streamingText = null,
                    isLoading = false,
                    errorMessage = null
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Advisor chat timed out", e)
                _advisorState.value = _advisorState.value.copy(
                    streamingText = null,
                    isLoading = false,
                    errorMessage = "O consultor demorou para responder. Tente novamente."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Advisor chat failed", e)
                _advisorState.value = _advisorState.value.copy(
                    streamingText = null,
                    isLoading = false,
                    errorMessage = e.localizedMessage ?: "Erro ao consultar a IA."
                )
            }
        }
    }

    fun clearAdvisorChat() {
        _advisorState.value = AdvisorUiState()
    }

    fun resetQuoteWhatsAppMessage() {
        _quoteWhatsAppState.value = QuoteWhatsAppUiState.Idle
    }

    fun generateQuoteWhatsAppMessage(quote: PricedQuote, tone: String = "Simpático") {
        viewModelScope.launch {
            _quoteWhatsAppState.value = QuoteWhatsAppUiState.Loading
            try {
                val text = aiService.streamWhatsAppQuoteMessage(
                    pricedQuote = quote,
                    businessName = uiState.value.settings.businessName,
                    tone = tone
                ) { partial ->
                    _quoteWhatsAppState.value = QuoteWhatsAppUiState.Streaming(partial)
                }
                _quoteWhatsAppState.value = QuoteWhatsAppUiState.Success(text)
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Quote WhatsApp generation timed out", e)
                _quoteWhatsAppState.value = QuoteWhatsAppUiState.Error(
                    "A geração da mensagem demorou muito e expirou. Tente novamente."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Quote WhatsApp generation failed", e)
                _quoteWhatsAppState.value = QuoteWhatsAppUiState.Error(
                    e.localizedMessage ?: "Não foi possível gerar a mensagem."
                )
            }
        }
    }

    fun resetNutritionLabel() {
        _nutritionLabelState.value = NutritionLabelUiState.Idle
    }

    fun generateNutritionLabel(pricedRecipe: PricedRecipe) {
        if (pricedRecipe.lines.isEmpty()) {
            _nutritionLabelState.value = NutritionLabelUiState.Error(
                "Adicione ingredientes à ficha técnica antes de gerar a tabela nutricional."
            )
            return
        }
        viewModelScope.launch {
            _nutritionLabelState.value = NutritionLabelUiState.Loading
            try {
                val result = aiService.calculateNutritionLabel(
                    pricedRecipe = pricedRecipe,
                    allRecipes = uiState.value.recipes
                )
                _nutritionLabelState.value = NutritionLabelUiState.Ready(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Nutrition label calculation timed out", e)
                _nutritionLabelState.value = NutritionLabelUiState.Error(
                    "O cálculo nutricional demorou muito e expirou. Tente novamente."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Nutrition label calculation failed", e)
                _nutritionLabelState.value = NutritionLabelUiState.Error(
                    e.localizedMessage ?: "Não foi possível calcular a tabela nutricional com a IA."
                )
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
