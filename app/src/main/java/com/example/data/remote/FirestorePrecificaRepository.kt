package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.PrecificaDoceDatabase
import com.example.data.preferences.BusinessSettings
import com.example.data.preferences.BusinessSettingsRepository
import com.example.data.preferences.DEFAULT_INGREDIENT_CATEGORIES
import com.example.data.preferences.DEFAULT_PRODUCT_CATEGORIES
import com.example.domain.GasUsageMode
import com.example.domain.MeasurementUnit
import com.example.domain.PricingCalculator
import com.example.domain.RecipeSection
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestorePrecificaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun userRoot(userId: String) = db.collection("users").document(userId)

    private fun requireOwnUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Usuário precisa estar conectado com o Google.")
        check(uid == expectedUserId && expectedUserId.isNotBlank()) {
            "Sessão alterada; operação recusada para evitar mistura de contas."
        }
        return uid
    }

    private fun requireSignedInBakeryOwner(bakeryOwnerId: String): String {
        auth.currentUser?.uid
            ?: throw IllegalStateException("Usuário precisa estar conectado com o Google.")
        check(bakeryOwnerId.isNotBlank()) {
            "Identificador da confeitaria inválido."
        }
        return bakeryOwnerId
    }

    private fun <T> Flow<T>.handleSnapshotErrors(
        userId: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser != null && userId.isNotBlank()) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeIngredients(userId: String): Flow<List<CloudIngredient>> {
        val path = "users/$userId/ingredients"
        return userRoot(userId).collection("ingredients")
            .orderBy("name", Query.Direction.ASCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudIngredient::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .handleSnapshotErrors(userId, OperationType.LIST, path)
    }

    fun observeRecipesWithItems(userId: String): Flow<List<CloudRecipeWithItems>> {
        val recipesFlow = userRoot(userId).collection("recipes")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudRecipe::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .handleSnapshotErrors(userId, OperationType.LIST, "users/$userId/recipes")

        val itemsFlow = userRoot(userId).collection("recipe_items")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudRecipeItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .handleSnapshotErrors(userId, OperationType.LIST, "users/$userId/recipe_items")

        return combine(recipesFlow, itemsFlow) { recipes, items ->
            val byRecipe = items.groupBy { it.recipeId }
            recipes.map { rec ->
                CloudRecipeWithItems(
                    recipe = rec,
                    items = byRecipe[rec.id].orEmpty()
                )
            }
        }
    }

    fun observeQuotesWithItems(userId: String): Flow<List<CloudQuoteWithItems>> {
        val quotesFlow = userRoot(userId).collection("quotes")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudQuote::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .handleSnapshotErrors(userId, OperationType.LIST, "users/$userId/quotes")

        val itemsFlow = userRoot(userId).collection("quote_items")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudQuoteItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .handleSnapshotErrors(userId, OperationType.LIST, "users/$userId/quote_items")

        return combine(quotesFlow, itemsFlow) { quotes, items ->
            val byQuote = items.groupBy { it.quoteId }
            quotes.map { quote ->
                CloudQuoteWithItems(
                    quote = quote,
                    items = byQuote[quote.id].orEmpty()
                )
            }
        }
    }

    fun observeSettings(userId: String): Flow<CloudBusinessSettings?> {
        val path = "users/$userId/settings/business"
        return userRoot(userId).collection("settings").document("business")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(
                    CloudBusinessSettings::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .handleSnapshotErrors(userId, OperationType.GET, path)
    }

    fun observeFinancialEntries(userId: String): Flow<List<CloudFinancialEntry>> {
        val path = "users/$userId/financial_entries"
        return userRoot(userId).collection("financial_entries")
            .orderBy("entryDate", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudFinancialEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<CloudFinancialEntry> { it.entryDate }
                        .thenByDescending { it.createdAt?.seconds ?: 0L }
                )
            }
            .handleSnapshotErrors(userId, OperationType.LIST, path)
    }

    suspend fun saveIngredient(userId: String, ingredient: CloudIngredient): Result<String> {
        var docPath = "users/$userId/ingredients"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val safeName = ingredient.name.trim().take(120).ifBlank { "Insumo" }
            val safeCat = ingredient.category.trim().take(60).ifBlank { "Outros" }
            val safeBrand = ingredient.brand.trim().take(80)
            val safeLocation = ingredient.purchaseLocation.trim().take(100)
            val safeQty = ingredient.packageQuantity.coerceAtLeast(0.0001)
            val safeUnit = MeasurementUnit.fromSymbol(ingredient.packageUnit).symbol
            val safePrice = ingredient.packagePrice.coerceAtLeast(0.0)
            val safeStock = ingredient.stockQuantity.coerceAtLeast(0.0)
            val safeMinAlert = ingredient.minStockAlert.coerceAtLeast(0.0)

            val col = userRoot(uid).collection("ingredients")
            if (ingredient.id.isBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "category" to safeCat,
                    "brand" to safeBrand,
                    "purchaseLocation" to safeLocation,
                    "packageQuantity" to safeQty,
                    "packageUnit" to safeUnit,
                    "packagePrice" to safePrice,
                    "stockQuantity" to safeStock,
                    "minStockAlert" to safeMinAlert,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = col.document(ingredient.id)
                docPath = docRef.path
                val updates = mapOf(
                    "name" to safeName,
                    "category" to safeCat,
                    "brand" to safeBrand,
                    "purchaseLocation" to safeLocation,
                    "packageQuantity" to safeQty,
                    "packageUnit" to safeUnit,
                    "packagePrice" to safePrice,
                    "stockQuantity" to safeStock,
                    "minStockAlert" to safeMinAlert,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
                Result.success(docRef.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun countIngredientUsages(userId: String, ingredientId: String): Result<Int> {
        val path = "users/$userId/recipe_items"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            if (ingredientId.isBlank()) return Result.success(0)
            val snap = userRoot(uid).collection("recipe_items")
                .whereEqualTo("ingredientId", ingredientId)
                .get()
                .await()
            Result.success(snap.size())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun deleteIngredient(userId: String, ingredientId: String): Result<Unit> {
        val docPath = "users/$userId/ingredients/$ingredientId"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            require(ingredientId.isNotBlank()) { "ID de insumo inválido." }
            val usages = userRoot(uid).collection("recipe_items")
                .whereEqualTo("ingredientId", ingredientId)
                .get()
                .await()
            val batch = db.batch()
            usages.documents.forEach { batch.delete(it.reference) }
            batch.delete(userRoot(uid).collection("ingredients").document(ingredientId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveRecipe(
        userId: String,
        recipe: CloudRecipe,
        items: List<CloudRecipeItem>
    ): Result<String> {
        var docPath = "users/$userId/recipes"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val col = userRoot(uid).collection("recipes")
            val isNew = recipe.id.isBlank()
            val docRef = if (isNew) col.document() else col.document(recipe.id)
            docPath = docRef.path
            val targetRecipeId = docRef.id

            val safeName = recipe.name.trim().take(120).ifBlank { "Produto" }
            val safeCat = recipe.category.trim().take(60).ifBlank { "Brigadeiros" }
            val safeYieldQty = recipe.yieldQuantity.coerceIn(1.0, 100000.0)
            val safeYieldUnit = recipe.yieldUnit.trim().take(40).ifBlank { "un" }
            val safePrep = recipe.prepTimeMinutes.coerceIn(0, 10000)
            val safeGasMin = recipe.gasMinutes.coerceIn(0, 10000)
            val safeOvenTemp = recipe.ovenTempCelsius.coerceIn(100, 320)
            val safeGasMode = GasUsageMode.fromCode(recipe.gasUsageMode).code
            val safeStoveMin = recipe.stoveGasMinutes.coerceIn(0, 10000)
            val safeStoveGrams = recipe.stoveGramsPer30Min.coerceIn(20.0, 600.0)
            val safeMassaMult = recipe.massaMultiplier.coerceIn(0.1, 100.0)
            val safeRecheioMult = recipe.recheioMultiplier.coerceIn(0.1, 100.0)
            val safeCoberturaMult = recipe.coberturaMultiplier.coerceIn(0.1, 100.0)
            val safePack = recipe.packagingCost.coerceAtLeast(0.0)
            val safeWaste = recipe.wastePercent.coerceIn(0.0, 100.0)
            val safeOverhead = recipe.overheadPercent.coerceIn(0.0, 200.0)
            val safeMarkup = recipe.profitMarkupPercent.coerceIn(0.0, 500.0)
            val safeCardFee = recipe.cardFeePercent.coerceIn(0.0, 50.0)
            val safeNotes = recipe.notes.trim().take(2000)
            val safePhoto = sanitizePhotoPath(recipe.photoPath)

            val existingItemsSnap = if (!isNew) {
                userRoot(uid).collection("recipe_items")
                    .whereEqualTo("recipeId", targetRecipeId)
                    .get()
                    .await()
            } else {
                null
            }

            val batch = db.batch()
            if (isNew) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("name", safeName)
                    put("category", safeCat)
                    put("yieldQuantity", safeYieldQty)
                    put("yieldUnit", safeYieldUnit)
                    put("prepTimeMinutes", safePrep)
                    put("gasMinutes", safeGasMin)
                    put("ovenTempCelsius", safeOvenTemp)
                    put("gasUsageMode", safeGasMode)
                    put("stoveGasMinutes", safeStoveMin)
                    put("stoveGramsPer30Min", safeStoveGrams)
                    put("massaMultiplier", safeMassaMult)
                    put("recheioMultiplier", safeRecheioMult)
                    put("coberturaMultiplier", safeCoberturaMult)
                    put("packagingCost", safePack)
                    put("wastePercent", safeWaste)
                    put("overheadPercent", safeOverhead)
                    put("profitMarkupPercent", safeMarkup)
                    put("cardFeePercent", safeCardFee)
                    put("notes", safeNotes)
                    if (safePhoto != null) put("photoPath", safePhoto)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(docRef, payload)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "name" to safeName,
                    "category" to safeCat,
                    "yieldQuantity" to safeYieldQty,
                    "yieldUnit" to safeYieldUnit,
                    "prepTimeMinutes" to safePrep,
                    "gasMinutes" to safeGasMin,
                    "ovenTempCelsius" to safeOvenTemp,
                    "gasUsageMode" to safeGasMode,
                    "stoveGasMinutes" to safeStoveMin,
                    "stoveGramsPer30Min" to safeStoveGrams,
                    "massaMultiplier" to safeMassaMult,
                    "recheioMultiplier" to safeRecheioMult,
                    "coberturaMultiplier" to safeCoberturaMult,
                    "packagingCost" to safePack,
                    "wastePercent" to safeWaste,
                    "overheadPercent" to safeOverhead,
                    "profitMarkupPercent" to safeMarkup,
                    "cardFeePercent" to safeCardFee,
                    "notes" to safeNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updates["photoPath"] = safePhoto ?: FieldValue.delete()
                batch.update(docRef, updates)
            }

            existingItemsSnap?.documents?.forEach { batch.delete(it.reference) }

            val itemCol = userRoot(uid).collection("recipe_items")
            items.forEach { item ->
                val isProduct = item.itemType == CloudRecipeItem.TYPE_PRODUCT
                val refIng = item.ingredientId?.takeIf { it.isNotBlank() }
                val refSub = item.subRecipeId?.takeIf { it.isNotBlank() }
                if ((isProduct && refSub != null) || (!isProduct && refIng != null)) {
                    val itemRef = itemCol.document()
                    val itemMap = buildMap<String, Any> {
                        put("userId", uid)
                        put("recipeId", targetRecipeId)
                        put("itemType", if (isProduct) CloudRecipeItem.TYPE_PRODUCT else CloudRecipeItem.TYPE_INGREDIENT)
                        if (!isProduct && refIng != null) put("ingredientId", refIng)
                        if (isProduct && refSub != null) put("subRecipeId", refSub)
                        put("quantityUsed", item.quantityUsed.coerceAtLeast(0.0001))
                        put("unitUsed", MeasurementUnit.fromSymbol(item.unitUsed).symbol)
                        put("gasMinutes", item.gasMinutes.coerceIn(0, 1440))
                        put("section", RecipeSection.fromCode(item.section).code)
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    batch.set(itemRef, itemMap)
                }
            }

            batch.commit().await()
            Result.success(targetRecipeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProductPhoto(userId: String, recipeId: String, photoPath: String?): Result<Unit> {
        val docPath = "users/$userId/recipes/$recipeId"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            require(recipeId.isNotBlank()) { "ID de produto inválido." }
            val safePhoto = sanitizePhotoPath(photoPath)
            val updates = mapOf<String, Any>(
                "photoPath" to (safePhoto ?: FieldValue.delete()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userRoot(uid).collection("recipes").document(recipeId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProductGasUsage(
        userId: String,
        recipeId: String,
        gasMinutes: Int,
        ovenTempCelsius: Int
    ): Result<Unit> {
        val docPath = "users/$userId/recipes/$recipeId"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            require(recipeId.isNotBlank()) { "ID de produto inválido." }
            userRoot(uid).collection("recipes").document(recipeId).update(
                mapOf(
                    "gasMinutes" to gasMinutes.coerceIn(0, 10000),
                    "ovenTempCelsius" to ovenTempCelsius.coerceIn(100, 320),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecipe(userId: String, recipeId: String): Result<Unit> {
        val docPath = "users/$userId/recipes/$recipeId"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            require(recipeId.isNotBlank()) { "ID de produto inválido." }
            val ownItems = userRoot(uid).collection("recipe_items")
                .whereEqualTo("recipeId", recipeId)
                .get()
                .await()
            val subUsages = userRoot(uid).collection("recipe_items")
                .whereEqualTo("subRecipeId", recipeId)
                .get()
                .await()

            val batch = db.batch()
            ownItems.documents.forEach { batch.delete(it.reference) }
            subUsages.documents.forEach { batch.delete(it.reference) }
            batch.delete(userRoot(uid).collection("recipes").document(recipeId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameIngredientCategory(userId: String, oldCategory: String, newCategory: String): Result<Unit> {
        val path = "users/$userId/ingredients"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val safeNew = newCategory.trim().take(60)
            require(safeNew.isNotEmpty()) { "Nome de categoria inválido." }
            val snap = userRoot(uid).collection("ingredients")
                .whereEqualTo("category", oldCategory)
                .get()
                .await()
            if (!snap.isEmpty) {
                val batch = db.batch()
                snap.documents.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf("category" to safeNew, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameProductCategory(userId: String, oldCategory: String, newCategory: String): Result<Unit> {
        val path = "users/$userId/recipes"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val safeNew = newCategory.trim().take(60)
            require(safeNew.isNotEmpty()) { "Nome de categoria inválido." }
            val snap = userRoot(uid).collection("recipes")
                .whereEqualTo("category", oldCategory)
                .get()
                .await()
            if (!snap.isEmpty) {
                val batch = db.batch()
                snap.documents.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf("category" to safeNew, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveQuote(
        userId: String,
        quote: CloudQuote,
        items: List<CloudQuoteItem>
    ): Result<String> {
        var docPath = "users/$userId/quotes"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val docRef = userRoot(uid).collection("quotes").document()
            docPath = docRef.path
            val quoteId = docRef.id

            val batch = db.batch()
            batch.set(
                docRef,
                mapOf(
                    "userId" to uid,
                    "customerName" to quote.customerName.trim().take(120).ifBlank { "Cliente" },
                    "eventDateText" to quote.eventDateText.trim().take(80),
                    "deliveryFee" to quote.deliveryFee.coerceAtLeast(0.0),
                    "discountAmount" to quote.discountAmount.coerceAtLeast(0.0),
                    "notes" to quote.notes.trim().take(1000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val itemCol = userRoot(uid).collection("quote_items")
            items.forEach { item ->
                val itemRef = itemCol.document()
                val itemMap = buildMap<String, Any> {
                    put("userId", uid)
                    put("quoteId", quoteId)
                    item.recipeId?.takeIf { it.isNotBlank() }?.let { put("recipeId", it) }
                    put("itemName", item.itemName.trim().take(120).ifBlank { "Produto" })
                    put("quantity", item.quantity.coerceIn(1, 100000))
                    put("unitCost", item.unitCost.coerceAtLeast(0.0))
                    put("unitPrice", item.unitPrice.coerceAtLeast(0.0))
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(itemRef, itemMap)
            }
            batch.commit().await()
            Result.success(quoteId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteQuote(userId: String, quoteId: String): Result<Unit> {
        val docPath = "users/$userId/quotes/$quoteId"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            require(quoteId.isNotBlank()) { "ID de orçamento inválido." }
            val itemsSnap = userRoot(uid).collection("quote_items")
                .whereEqualTo("quoteId", quoteId)
                .get()
                .await()
            val batch = db.batch()
            itemsSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(userRoot(uid).collection("quotes").document(quoteId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveFinancialEntry(userId: String, entry: CloudFinancialEntry): Result<String> {
        var docPath = "users/$userId/financial_entries"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val safeType = if (entry.type == CloudFinancialEntry.TYPE_INCOME) {
                CloudFinancialEntry.TYPE_INCOME
            } else {
                CloudFinancialEntry.TYPE_EXPENSE
            }
            val safeGranularity = if (entry.granularity == CloudFinancialEntry.GRANULARITY_MONTHLY) {
                CloudFinancialEntry.GRANULARITY_MONTHLY
            } else {
                CloudFinancialEntry.GRANULARITY_DAILY
            }
            val monthRegex = Regex("^\\d{4}-(0[1-9]|1[0-2])$")
            val dateRegex = Regex("^\\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])$")
            val safeMonthKey = when {
                monthRegex.matches(entry.monthKey.trim()) -> entry.monthKey.trim()
                dateRegex.matches(entry.entryDate.trim()) -> entry.entryDate.trim().take(7)
                else -> throw IllegalArgumentException("Mês de referência inválido.")
            }
            val safeEntryDate = if (safeGranularity == CloudFinancialEntry.GRANULARITY_MONTHLY) {
                "$safeMonthKey-01"
            } else {
                val candidate = entry.entryDate.trim()
                require(dateRegex.matches(candidate) && candidate.startsWith("$safeMonthKey-")) {
                    "Data do lançamento inválida."
                }
                candidate
            }
            val defaultTitle = if (safeType == CloudFinancialEntry.TYPE_INCOME) {
                "Receita do mês"
            } else {
                "Despesa"
            }
            val safeTitle = entry.title.trim().take(120).ifBlank { defaultTitle }
            val safeCategory = entry.category.trim().take(60).ifBlank { "Outros" }
            val safeAmount = entry.amount
            require(safeAmount > 0.0) { "Informe um valor maior que zero." }
            val safeIngredientId = entry.ingredientId?.trim()?.takeIf { it.isNotBlank() }
            val safePurchasedQty = entry.purchasedQuantity?.takeIf { it > 0.0 }
            val safePackageQty = entry.packageQuantity?.takeIf { it > 0.0 }
            val safePackageUnit = entry.packageUnit?.trim()?.takeIf { it.isNotBlank() }?.let {
                MeasurementUnit.fromSymbol(it).symbol
            }
            val safeBrand = entry.brand.trim().take(80)
            val safeLocation = entry.purchaseLocation.trim().take(100)
            val safeNotes = entry.notes.trim().take(500)

            val col = userRoot(uid).collection("financial_entries")
            if (entry.id.isBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("type", safeType)
                    put("granularity", safeGranularity)
                    put("monthKey", safeMonthKey)
                    put("entryDate", safeEntryDate)
                    put("title", safeTitle)
                    put("category", safeCategory)
                    put("amount", safeAmount)
                    if (safeIngredientId != null) put("ingredientId", safeIngredientId)
                    if (safePurchasedQty != null) put("purchasedQuantity", safePurchasedQty)
                    if (safePackageQty != null) put("packageQuantity", safePackageQty)
                    if (safePackageUnit != null) put("packageUnit", safePackageUnit)
                    put("brand", safeBrand)
                    put("purchaseLocation", safeLocation)
                    put("notes", safeNotes)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = col.document(entry.id)
                docPath = docRef.path
                val updates = mutableMapOf<String, Any>(
                    "type" to safeType,
                    "granularity" to safeGranularity,
                    "monthKey" to safeMonthKey,
                    "entryDate" to safeEntryDate,
                    "title" to safeTitle,
                    "category" to safeCategory,
                    "amount" to safeAmount,
                    "ingredientId" to (safeIngredientId ?: FieldValue.delete()),
                    "purchasedQuantity" to (safePurchasedQty ?: FieldValue.delete()),
                    "packageQuantity" to (safePackageQty ?: FieldValue.delete()),
                    "packageUnit" to (safePackageUnit ?: FieldValue.delete()),
                    "brand" to safeBrand,
                    "purchaseLocation" to safeLocation,
                    "notes" to safeNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
                Result.success(docRef.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteFinancialEntry(userId: String, entryId: String): Result<Unit> {
        val docPath = "users/$userId/financial_entries/$entryId"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            require(entryId.isNotBlank()) { "ID de lançamento inválido." }
            userRoot(uid).collection("financial_entries").document(entryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(userId: String, settings: BusinessSettings): Result<Unit> {
        val docPath = "users/$userId/settings/business"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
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

            val safeProdCats = settings.productCategories
                .map { it.trim().take(60) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(30)
                .ifEmpty { DEFAULT_PRODUCT_CATEGORIES }

            val safeIngCats = settings.ingredientCategories
                .map { it.trim().take(60) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(30)
                .ifEmpty { DEFAULT_INGREDIENT_CATEGORIES }

            val docRef = userRoot(uid).collection("settings").document("business")
            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "businessName" to settings.businessName.trim().take(100).ifBlank { "Minha Confeitaria" },
                    "hourlyRate" to settings.hourlyRate.coerceAtLeast(0.0),
                    "gasCostPerMinute" to computedRate,
                    "gasCylinderType" to settings.gasCylinderType.code,
                    "gasCylinderPrice" to safePrice,
                    "gasGramsPer30MinAt180" to safeGrams,
                    "defaultOvenTempCelsius" to safeTemp,
                    "defaultOverheadPercent" to settings.defaultOverheadPercent.coerceIn(0.0, 200.0),
                    "defaultProfitMarkupPercent" to settings.defaultProfitMarkupPercent.coerceIn(0.0, 500.0),
                    "defaultCardFeePercent" to settings.defaultCardFeePercent.coerceIn(0.0, 50.0),
                    "themeMode" to settings.themeMode.name,
                    "productCategories" to safeProdCats,
                    "ingredientCategories" to safeIngCats,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "businessName" to settings.businessName.trim().take(100).ifBlank { "Minha Confeitaria" },
                    "hourlyRate" to settings.hourlyRate.coerceAtLeast(0.0),
                    "gasCostPerMinute" to computedRate,
                    "gasCylinderType" to settings.gasCylinderType.code,
                    "gasCylinderPrice" to safePrice,
                    "gasGramsPer30MinAt180" to safeGrams,
                    "defaultOvenTempCelsius" to safeTemp,
                    "defaultOverheadPercent" to settings.defaultOverheadPercent.coerceIn(0.0, 200.0),
                    "defaultProfitMarkupPercent" to settings.defaultProfitMarkupPercent.coerceIn(0.0, 500.0),
                    "defaultCardFeePercent" to settings.defaultCardFeePercent.coerceIn(0.0, 50.0),
                    "themeMode" to settings.themeMode.name,
                    "productCategories" to safeProdCats,
                    "ingredientCategories" to safeIngCats,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadStarterConfectioneryCatalog(userId: String): Result<Unit> {
        val path = "users/$userId/ingredients"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val ingCol = userRoot(uid).collection("ingredients")
            if (!ingCol.limit(1).get().await().isEmpty) {
                return Result.success(Unit)
            }

            val batch = db.batch()

            fun addIng(
                name: String,
                category: String,
                qty: Double,
                unit: String,
                price: Double
            ): String {
                val ref = ingCol.document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "name" to name,
                        "category" to category,
                        "packageQuantity" to qty,
                        "packageUnit" to unit,
                        "packagePrice" to price,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                return ref.id
            }

            val leiteCondensadoId = addIng("Leite Condensado Integral", "Laticínios", 395.0, "g", 7.49)
            val cremeLeiteId = addIng("Creme de Leite UHT", "Laticínios", 200.0, "g", 4.29)
            val manteigaId = addIng("Manteiga sem Sal Extra", "Laticínios", 200.0, "g", 11.90)
            val chocolate50Id = addIng("Chocolate em Pó 50% Cacau", "Chocolates", 500.0, "g", 24.90)
            val chocolateNobreId = addIng("Chocolate Meio Amargo Nobre", "Chocolates", 1.0, "kg", 58.00)
            val granuladoId = addIng("Granulado Belga Split", "Chocolates", 500.0, "g", 34.00)
            val ovosId = addIng("Ovos Brancos Grandes", "Secos & Ovos", 30.0, "un", 21.00)
            val farinhaId = addIng("Farinha de Trigo Tipo 1", "Secos & Ovos", 1.0, "kg", 5.90)
            val acucarId = addIng("Açúcar Refinado", "Secos & Ovos", 1.0, "kg", 4.90)

            val recCol = userRoot(uid).collection("recipes")
            val riCol = userRoot(uid).collection("recipe_items")

            fun addRecipeLine(recId: String, ingId: String, qty: Double, unit: String) {
                batch.set(
                    riCol.document(),
                    mapOf(
                        "userId" to uid,
                        "recipeId" to recId,
                        "itemType" to CloudRecipeItem.TYPE_INGREDIENT,
                        "ingredientId" to ingId,
                        "quantityUsed" to qty,
                        "unitUsed" to unit,
                        "gasMinutes" to 0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val rec1Ref = recCol.document()
            batch.set(
                rec1Ref,
                mapOf(
                    "userId" to uid,
                    "name" to "Brigadeiro Gourmet Tradicional",
                    "category" to "Brigadeiros",
                    "yieldQuantity" to 30.0,
                    "yieldUnit" to "unidades",
                    "prepTimeMinutes" to 45,
                    "gasMinutes" to 18,
                    "ovenTempCelsius" to 180,
                    "packagingCost" to 9.50,
                    "wastePercent" to 0.0,
                    "overheadPercent" to 15.0,
                    "profitMarkupPercent" to 110.0,
                    "cardFeePercent" to 4.99,
                    "notes" to "Peso padrão de 18g boleado com forminha 4 pétalas.",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addRecipeLine(rec1Ref.id, leiteCondensadoId, 395.0, "g")
            addRecipeLine(rec1Ref.id, cremeLeiteId, 100.0, "g")
            addRecipeLine(rec1Ref.id, manteigaId, 20.0, "g")
            addRecipeLine(rec1Ref.id, chocolate50Id, 45.0, "g")
            addRecipeLine(rec1Ref.id, granuladoId, 120.0, "g")

            val rec2Ref = recCol.document()
            batch.set(
                rec2Ref,
                mapOf(
                    "userId" to uid,
                    "name" to "Brownie Fudge de Chocolate Nobre",
                    "category" to "Brownies",
                    "yieldQuantity" to 16.0,
                    "yieldUnit" to "pedaços",
                    "prepTimeMinutes" to 55,
                    "gasMinutes" to 25,
                    "ovenTempCelsius" to 180,
                    "packagingCost" to 14.40,
                    "wastePercent" to 0.0,
                    "overheadPercent" to 18.0,
                    "profitMarkupPercent" to 100.0,
                    "cardFeePercent" to 4.99,
                    "notes" to "Forma 20x20cm cortada em 16 quadrados embalados individualmente.",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addRecipeLine(rec2Ref.id, chocolateNobreId, 250.0, "g")
            addRecipeLine(rec2Ref.id, manteigaId, 150.0, "g")
            addRecipeLine(rec2Ref.id, ovosId, 4.0, "un")
            addRecipeLine(rec2Ref.id, acucarId, 220.0, "g")
            addRecipeLine(rec2Ref.id, farinhaId, 110.0, "g")
            addRecipeLine(rec2Ref.id, chocolate50Id, 30.0, "g")

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun migrateLocalDataIfNeeded(
        userId: String,
        localDb: PrecificaDoceDatabase,
        settingsRepo: BusinessSettingsRepository
    ): Result<Boolean> {
        val path = "users/$userId"
        return try {
            val uid = requireOwnUserId(userId)
            if (settingsRepo.hasMigratedToCloud(uid)) {
                return Result.success(false)
            }

            val settingsRef = userRoot(uid).collection("settings").document("business")
            val hasCloudSettings = settingsRef.get().await().exists()
            if (!hasCloudSettings) {
                val localSettings = settingsRepo.getCurrentSettingsOnce()
                saveSettings(uid, localSettings).getOrThrow()
            }

            val localIngredients = localDb.ingredientDao().getAllOnce()
            val localRecipes = localDb.recipeDao().observeAllWithIngredients().first()
            val localQuotes = localDb.quoteDao().observeAllWithItems().first()

            if (localIngredients.isEmpty() && localRecipes.isEmpty() && localQuotes.isEmpty()) {
                settingsRepo.markMigratedToCloud(uid)
                return Result.success(false)
            }

            val existingCloudIngredients = userRoot(uid).collection("ingredients").limit(1).get().await()
            val existingCloudRecipes = userRoot(uid).collection("recipes").limit(1).get().await()
            if (!existingCloudIngredients.isEmpty || !existingCloudRecipes.isEmpty) {
                // Cloud already has data (e.g. created on Chrome or another device); do not duplicate
                settingsRepo.markMigratedToCloud(uid)
                return Result.success(false)
            }

            val ops = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            localIngredients.forEach { ing ->
                val docId = "local_ing_${ing.id}"
                val docRef = userRoot(uid).collection("ingredients").document(docId)
                ops += docRef to mapOf(
                    "userId" to uid,
                    "name" to ing.name.trim().take(120).ifBlank { "Insumo" },
                    "category" to ing.category.trim().take(60).ifBlank { "Outros" },
                    "packageQuantity" to ing.packageQuantity.coerceAtLeast(0.0001),
                    "packageUnit" to MeasurementUnit.fromSymbol(ing.packageUnit).symbol,
                    "packagePrice" to ing.packagePrice.coerceAtLeast(0.0),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }

            localRecipes.forEach { rel ->
                val rec = rel.recipe
                val recDocId = "local_rec_${rec.id}"
                val recRef = userRoot(uid).collection("recipes").document(recDocId)
                val safePhoto = sanitizePhotoPath(rec.photoPath)
                val recPayload = buildMap<String, Any> {
                    put("userId", uid)
                    put("name", rec.name.trim().take(120).ifBlank { "Produto" })
                    put("category", rec.category.trim().take(60).ifBlank { "Brigadeiros" })
                    put("yieldQuantity", rec.yieldQuantity.coerceIn(1.0, 100000.0))
                    put("yieldUnit", rec.yieldUnit.trim().take(40).ifBlank { "un" })
                    put("prepTimeMinutes", rec.prepTimeMinutes.coerceIn(0, 10000))
                    put("gasMinutes", rec.gasMinutes.coerceIn(0, 10000))
                    put("ovenTempCelsius", rec.ovenTempCelsius.coerceIn(100, 320))
                    put("packagingCost", rec.packagingCost.coerceAtLeast(0.0))
                    put("wastePercent", rec.wastePercent.coerceIn(0.0, 100.0))
                    put("overheadPercent", rec.overheadPercent.coerceIn(0.0, 200.0))
                    put("profitMarkupPercent", rec.profitMarkupPercent.coerceIn(0.0, 500.0))
                    put("cardFeePercent", rec.cardFeePercent.coerceIn(0.0, 50.0))
                    put("notes", rec.notes.trim().take(2000))
                    if (safePhoto != null) put("photoPath", safePhoto)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ops += recRef to recPayload

                rel.items.forEachIndexed { idx, line ->
                    val ri = line.recipeIngredient
                    val isProd = ri.itemType == CloudRecipeItem.TYPE_PRODUCT
                    val ingDocId = ri.ingredientId?.let { "local_ing_$it" }
                    val subDocId = ri.subRecipeId?.let { "local_rec_$it" }
                    if ((isProd && subDocId != null) || (!isProd && ingDocId != null)) {
                        val itemRef = userRoot(uid).collection("recipe_items").document("local_ri_${rec.id}_$idx")
                        val itemMap = buildMap<String, Any> {
                            put("userId", uid)
                            put("recipeId", recDocId)
                            put("itemType", if (isProd) CloudRecipeItem.TYPE_PRODUCT else CloudRecipeItem.TYPE_INGREDIENT)
                            if (!isProd && ingDocId != null) put("ingredientId", ingDocId)
                            if (isProd && subDocId != null) put("subRecipeId", subDocId)
                            put("quantityUsed", ri.quantityUsed.coerceAtLeast(0.0001))
                            put("unitUsed", MeasurementUnit.fromSymbol(ri.unitUsed).symbol)
                            put("gasMinutes", ri.gasMinutes.coerceIn(0, 1440))
                            put("createdAt", FieldValue.serverTimestamp())
                            put("updatedAt", FieldValue.serverTimestamp())
                        }
                        ops += itemRef to itemMap
                    }
                }
            }

            localQuotes.forEach { qRel ->
                val q = qRel.quote
                val qDocId = "local_q_${q.id}"
                val qRef = userRoot(uid).collection("quotes").document(qDocId)
                ops += qRef to mapOf(
                    "userId" to uid,
                    "customerName" to q.customerName.trim().take(120).ifBlank { "Cliente" },
                    "eventDateText" to q.eventDateText.trim().take(80),
                    "deliveryFee" to q.deliveryFee.coerceAtLeast(0.0),
                    "discountAmount" to q.discountAmount.coerceAtLeast(0.0),
                    "notes" to q.notes.trim().take(1000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                qRel.items.forEachIndexed { idx, qi ->
                    val qiRef = userRoot(uid).collection("quote_items").document("local_qi_${q.id}_$idx")
                    val qiMap = buildMap<String, Any> {
                        put("userId", uid)
                        put("quoteId", qDocId)
                        qi.recipeId?.let { put("recipeId", "local_rec_$it") }
                        put("itemName", qi.itemName.trim().take(120).ifBlank { "Produto" })
                        put("quantity", qi.quantity.coerceIn(1, 100000))
                        put("unitCost", qi.unitCost.coerceAtLeast(0.0))
                        put("unitPrice", qi.unitPrice.coerceAtLeast(0.0))
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    ops += qiRef to qiMap
                }
            }

            ops.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, map) -> batch.set(ref, map) }
                batch.commit().await()
            }

            settingsRepo.markMigratedToCloud(uid)
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeOutgoingInvites(ownerUid: String): Flow<List<CloudBakeryInvite>> {
        val path = "bakery_invites"
        return db.collection(path)
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudBakeryInvite::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .handleSnapshotErrors(ownerUid, OperationType.LIST, path)
    }

    fun observeIncomingInvites(memberEmail: String): Flow<List<CloudBakeryInvite>> {
        val normalized = memberEmail.trim().lowercase()
        val path = "bakery_invites"
        if (normalized.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection(path)
            .whereEqualTo("memberEmail", normalized)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudBakeryInvite::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .handleSnapshotErrors(normalized, OperationType.LIST, path)
    }

    suspend fun grantSharedAccess(
        ownerUid: String,
        ownerEmail: String?,
        ownerName: String?,
        bakeryName: String,
        targetEmail: String
    ): Result<String> {
        var path = "bakery_invites"
        return try {
            val uid = requireOwnUserId(ownerUid)
            val safeOwnerEmail = (ownerEmail ?: auth.currentUser?.email).orEmpty().trim().lowercase()
            require(safeOwnerEmail.isNotBlank()) { "Sua conta Google não possui email disponível." }
            val safeTargetEmail = targetEmail.trim().lowercase()
            require(
                safeTargetEmail.length in 5..160 &&
                    safeTargetEmail.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
            ) { "Digite um email do Google válido (ex: pessoa@gmail.com)." }
            require(safeTargetEmail != safeOwnerEmail) {
                "Você já é o dono desta confeitaria."
            }

            val existing = db.collection("bakery_invites")
                .whereEqualTo("ownerUid", uid)
                .get()
                .await()
            val alreadyInvited = existing.documents.any { doc ->
                doc.getString("memberEmail")?.trim()?.lowercase() == safeTargetEmail
            }
            require(!alreadyInvited) {
                "Esse email já está na lista de Quem pode acessar."
            }

            val safeOwnerName = ownerName?.trim()?.take(100)?.ifBlank { null }
                ?: safeOwnerEmail.substringBefore("@").take(100).ifBlank { "Confeiteiro(a)" }
            val safeBakeryName = bakeryName.trim().take(100).ifBlank { "Minha Confeitaria" }

            val docRef = db.collection("bakery_invites").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "ownerUid" to uid,
                    "ownerEmail" to safeOwnerEmail,
                    "ownerName" to safeOwnerName,
                    "bakeryName" to safeBakeryName,
                    "memberEmail" to safeTargetEmail,
                    "status" to CloudBakeryInvite.STATUS_PENDING,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeSharedAccess(ownerUid: String, invite: CloudBakeryInvite): Result<Unit> {
        val path = "bakery_invites/${invite.id}"
        return try {
            val uid = requireOwnUserId(ownerUid)
            require(invite.id.isNotBlank() && invite.ownerUid == uid) {
                "Convite inválido."
            }
            val batch = db.batch()
            batch.delete(db.collection("bakery_invites").document(invite.id))
            val memberUid = invite.memberUid?.trim()?.takeIf { it.isNotBlank() }
            if (memberUid != null) {
                batch.delete(userRoot(uid).collection("members").document(memberUid))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptSharedInvite(
        myUid: String,
        myEmail: String?,
        invite: CloudBakeryInvite
    ): Result<Unit> {
        val path = "users/${invite.ownerUid}/members/$myUid"
        return try {
            val uid = requireOwnUserId(myUid)
            val safeMyEmail = (myEmail ?: auth.currentUser?.email).orEmpty().trim().lowercase()
            require(safeMyEmail.isNotBlank() && safeMyEmail == invite.memberEmail.trim().lowercase()) {
                "Este acesso foi liberado para ${invite.memberEmail}."
            }
            require(invite.id.isNotBlank() && invite.ownerUid.isNotBlank() && invite.ownerUid != uid) {
                "Convite inválido."
            }

            val memberRef = userRoot(invite.ownerUid).collection("members").document(uid)
            val memberSnap = runCatching { memberRef.get().await() }.getOrNull()
            if (memberSnap != null && memberSnap.exists() && invite.status == CloudBakeryInvite.STATUS_ACCEPTED) {
                return Result.success(Unit)
            }

            val inviteRef = db.collection("bakery_invites").document(invite.id)
            val batch = db.batch()
            batch.set(
                memberRef,
                mapOf(
                    "ownerUid" to invite.ownerUid,
                    "memberUid" to uid,
                    "memberEmail" to safeMyEmail,
                    "inviteId" to invite.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                inviteRef,
                mapOf(
                    "memberUid" to uid,
                    "status" to CloudBakeryInvite.STATUS_ACCEPTED,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveSharedBakery(myUid: String, invite: CloudBakeryInvite): Result<Unit> {
        val path = "users/${invite.ownerUid}/members/$myUid"
        return try {
            val uid = requireOwnUserId(myUid)
            require(invite.id.isNotBlank() && invite.ownerUid.isNotBlank()) { "Acesso inválido." }
            val batch = db.batch()
            batch.delete(userRoot(invite.ownerUid).collection("members").document(uid))
            batch.delete(db.collection("bakery_invites").document(invite.id))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeStockMovements(userId: String): Flow<List<CloudStockMovement>> {
        val path = "users/$userId/stock_movements"
        return userRoot(userId).collection("stock_movements")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(150)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    CloudStockMovement::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .handleSnapshotErrors(userId, OperationType.LIST, path)
    }

    suspend fun applyStockMovement(
        userId: String,
        existingIngredient: CloudIngredient?,
        productName: String,
        category: String,
        brand: String,
        movementType: String,
        unitsCount: Double,
        unitQuantity: Double,
        unitSymbol: String,
        source: String,
        notes: String,
        newMinStockAlert: Double? = null
    ): Result<String> {
        var docPath = "users/$userId/stock_movements"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val safeType = if (movementType == CloudStockMovement.TYPE_OUT) {
                CloudStockMovement.TYPE_OUT
            } else {
                CloudStockMovement.TYPE_IN
            }
            val safeSource = if (source == CloudStockMovement.SOURCE_MANUAL) {
                CloudStockMovement.SOURCE_MANUAL
            } else {
                CloudStockMovement.SOURCE_AI_PHOTO
            }
            val safeName = productName.trim().take(120).ifBlank {
                existingIngredient?.name?.trim()?.take(120).orEmpty().ifBlank { "Insumo" }
            }
            val safeCategory = category.trim().take(60).ifBlank {
                existingIngredient?.category?.trim()?.take(60).orEmpty().ifBlank { "Outros" }
            }
            val safeBrand = brand.trim().take(80)
            val safeNotes = notes.trim().take(300)
            val safeUnits = unitsCount.coerceAtLeast(0.0001)
            val safeUnitQty = unitQuantity.coerceAtLeast(0.0001)
            val safeTotal = (safeUnits * safeUnitQty).coerceAtLeast(0.0001)
            val moveUnit = MeasurementUnit.fromSymbol(unitSymbol)

            val batch = db.batch()
            val ingCol = userRoot(uid).collection("ingredients")
            val movRef = userRoot(uid).collection("stock_movements").document()
            docPath = movRef.path

            val ingredientId: String
            val finalIngredientName: String
            if (existingIngredient != null && existingIngredient.id.isNotBlank()) {
                ingredientId = existingIngredient.id
                finalIngredientName = existingIngredient.name.trim().take(120).ifBlank { safeName }
                val targetUnit = MeasurementUnit.fromSymbol(existingIngredient.packageUnit)
                val deltaInTargetUnit = if (moveUnit.isCompatibleWith(targetUnit)) {
                    (safeTotal * moveUnit.toBaseFactor) / targetUnit.toBaseFactor
                } else {
                    safeTotal
                }
                val currentStock = existingIngredient.stockQuantity.coerceAtLeast(0.0)
                val updatedStock = if (safeType == CloudStockMovement.TYPE_IN) {
                    currentStock + deltaInTargetUnit
                } else {
                    (currentStock - deltaInTargetUnit).coerceAtLeast(0.0)
                }
                val ingUpdates = mutableMapOf<String, Any>(
                    "stockQuantity" to updatedStock,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeBrand.isNotBlank()) {
                    ingUpdates["brand"] = safeBrand
                }
                if (newMinStockAlert != null) {
                    ingUpdates["minStockAlert"] = newMinStockAlert.coerceAtLeast(0.0)
                }
                batch.update(ingCol.document(ingredientId), ingUpdates)
            } else {
                val newIngRef = ingCol.document()
                ingredientId = newIngRef.id
                finalIngredientName = safeName
                val initialStock = if (safeType == CloudStockMovement.TYPE_IN) safeTotal else 0.0
                val ingPayload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "category" to safeCategory,
                    "brand" to safeBrand,
                    "purchaseLocation" to "",
                    "packageQuantity" to safeUnitQty,
                    "packageUnit" to moveUnit.symbol,
                    "packagePrice" to 0.0,
                    "stockQuantity" to initialStock,
                    "minStockAlert" to (newMinStockAlert ?: 0.0).coerceAtLeast(0.0),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(newIngRef, ingPayload)
            }

            val movPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "ingredientId" to ingredientId,
                "ingredientName" to finalIngredientName,
                "movementType" to safeType,
                "unitsCount" to safeUnits,
                "unitQuantity" to safeUnitQty,
                "totalQuantity" to safeTotal,
                "unit" to moveUnit.symbol,
                "source" to safeSource,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeBrand.isNotBlank()) {
                movPayload["brand"] = safeBrand
            }
            if (safeNotes.isNotBlank()) {
                movPayload["notes"] = safeNotes
            }
            batch.set(movRef, movPayload)
            batch.commit().await()
            Result.success(movRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    data class StockBatchEntry(
        val existingIngredient: CloudIngredient?,
        val productName: String,
        val category: String,
        val brand: String,
        val movementType: String,
        val unitsCount: Double,
        val unitQuantity: Double,
        val unitSymbol: String,
        val source: String,
        val notes: String,
        val newMinStockAlert: Double? = null
    )

    suspend fun applyStockMovementsBatch(
        userId: String,
        entries: List<StockBatchEntry>
    ): Result<Int> {
        if (entries.isEmpty()) return Result.success(0)
        var docPath = "users/$userId/stock_movements"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            val batch = db.batch()
            val ingCol = userRoot(uid).collection("ingredients")
            val movCol = userRoot(uid).collection("stock_movements")
            val runningStockByIngId = mutableMapOf<String, Double>()
            val pendingIngUpdates = mutableMapOf<String, MutableMap<String, Any>>()

            for (entry in entries) {
                val safeType = if (entry.movementType == CloudStockMovement.TYPE_OUT) {
                    CloudStockMovement.TYPE_OUT
                } else {
                    CloudStockMovement.TYPE_IN
                }
                val safeSource = if (entry.source == CloudStockMovement.SOURCE_MANUAL) {
                    CloudStockMovement.SOURCE_MANUAL
                } else {
                    CloudStockMovement.SOURCE_AI_PHOTO
                }
                val existing = entry.existingIngredient
                val safeName = entry.productName.trim().take(120).ifBlank {
                    existing?.name?.trim()?.take(120).orEmpty().ifBlank { "Insumo" }
                }
                val safeCategory = entry.category.trim().take(60).ifBlank {
                    existing?.category?.trim()?.take(60).orEmpty().ifBlank { "Outros" }
                }
                val safeBrand = entry.brand.trim().take(80)
                val safeNotes = entry.notes.trim().take(300)
                val safeUnits = entry.unitsCount.coerceAtLeast(0.0001)
                val safeUnitQty = entry.unitQuantity.coerceAtLeast(0.0001)
                val safeTotal = (safeUnits * safeUnitQty).coerceAtLeast(0.0001)
                val moveUnit = MeasurementUnit.fromSymbol(entry.unitSymbol)

                val movRef = movCol.document()
                docPath = movRef.path

                val ingredientId: String
                val finalIngredientName: String
                if (existing != null && existing.id.isNotBlank()) {
                    ingredientId = existing.id
                    finalIngredientName = existing.name.trim().take(120).ifBlank { safeName }
                    val targetUnit = MeasurementUnit.fromSymbol(existing.packageUnit)
                    val deltaInTargetUnit = if (moveUnit.isCompatibleWith(targetUnit)) {
                        (safeTotal * moveUnit.toBaseFactor) / targetUnit.toBaseFactor
                    } else {
                        safeTotal
                    }
                    val currentStock = runningStockByIngId[ingredientId]
                        ?: existing.stockQuantity.coerceAtLeast(0.0)
                    val updatedStock = if (safeType == CloudStockMovement.TYPE_IN) {
                        currentStock + deltaInTargetUnit
                    } else {
                        (currentStock - deltaInTargetUnit).coerceAtLeast(0.0)
                    }
                    runningStockByIngId[ingredientId] = updatedStock

                    val ingUpdates = pendingIngUpdates.getOrPut(ingredientId) {
                        mutableMapOf("updatedAt" to FieldValue.serverTimestamp())
                    }
                    ingUpdates["stockQuantity"] = updatedStock
                    if (safeBrand.isNotBlank()) {
                        ingUpdates["brand"] = safeBrand
                    }
                    if (entry.newMinStockAlert != null) {
                        ingUpdates["minStockAlert"] = entry.newMinStockAlert.coerceAtLeast(0.0)
                    }
                } else {
                    val newIngRef = ingCol.document()
                    ingredientId = newIngRef.id
                    finalIngredientName = safeName
                    val initialStock = if (safeType == CloudStockMovement.TYPE_IN) safeTotal else 0.0
                    val ingPayload = mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "category" to safeCategory,
                        "brand" to safeBrand,
                        "purchaseLocation" to "",
                        "packageQuantity" to safeUnitQty,
                        "packageUnit" to moveUnit.symbol,
                        "packagePrice" to 0.0,
                        "stockQuantity" to initialStock,
                        "minStockAlert" to (entry.newMinStockAlert ?: 0.0).coerceAtLeast(0.0),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(newIngRef, ingPayload)
                }

                val movPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "ingredientId" to ingredientId,
                    "ingredientName" to finalIngredientName,
                    "movementType" to safeType,
                    "unitsCount" to safeUnits,
                    "unitQuantity" to safeUnitQty,
                    "totalQuantity" to safeTotal,
                    "unit" to moveUnit.symbol,
                    "source" to safeSource,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeBrand.isNotBlank()) {
                    movPayload["brand"] = safeBrand
                }
                if (safeNotes.isNotBlank()) {
                    movPayload["notes"] = safeNotes
                }
                batch.set(movRef, movPayload)
            }

            pendingIngUpdates.forEach { (ingId, updates) ->
                batch.update(ingCol.document(ingId), updates)
            }
            batch.commit().await()
            Result.success(entries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateIngredientMinStock(
        userId: String,
        ingredientId: String,
        minStockAlert: Double
    ): Result<Unit> {
        val docPath = "users/$userId/ingredients/$ingredientId"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            require(ingredientId.isNotBlank()) { "ID de insumo inválido." }
            userRoot(uid).collection("ingredients").document(ingredientId).update(
                mapOf(
                    "minStockAlert" to minStockAlert.coerceAtLeast(0.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStockMovement(userId: String, movementId: String): Result<Unit> {
        val docPath = "users/$userId/stock_movements/$movementId"
        return try {
            val uid = requireSignedInBakeryOwner(userId)
            require(movementId.isNotBlank()) { "ID de movimentação inválido." }
            userRoot(uid).collection("stock_movements").document(movementId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun sanitizePhotoPath(photoPath: String?): String? {
        val trimmed = photoPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return trimmed.takeIf { it.toByteArray(Charsets.UTF_8).size <= 260_000 }
    }
}
