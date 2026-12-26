package com.example.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.NutritionLabelDialog
import com.example.ui.components.PricingAdvisorDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinanceScreen
import com.example.ui.screens.IngredientsScreen
import com.example.ui.screens.QuickCalculatorScreen
import com.example.ui.screens.QuotesScreen
import com.example.ui.screens.RecipeDetailScreen
import com.example.ui.screens.RecipeEditorScreen
import com.example.ui.screens.RecipesScreen
import com.example.ui.screens.SettingsScreen
import com.example.viewmodel.PrecificaViewModel
import com.example.viewmodel.PricedRecipe

object NavRoutes {
    const val HOME = "home"
    const val PRODUCTS = "products"
    const val QUOTES = "quotes"
    const val INGREDIENTS = "ingredients"
    const val FINANCE = "finance"
    const val CALCULATOR = "calculator"
    const val SETTINGS = "settings"
    const val PRODUCT_DETAIL = "product_detail/{productId}"
    const val PRODUCT_EDITOR = "product_editor?productId={productId}&duplicateFromId={duplicateFromId}"

    fun productDetail(productId: String) = "product_detail/${Uri.encode(productId)}"
    fun productEditor(productId: String = "", duplicateFromId: String = "") =
        "product_editor?productId=${Uri.encode(productId)}&duplicateFromId=${Uri.encode(duplicateFromId)}"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TOP_DESTINATIONS = listOf(
    TopLevelDestination(NavRoutes.HOME, "Início", Icons.Filled.Home, Icons.Outlined.Home),
    TopLevelDestination(NavRoutes.PRODUCTS, "Produtos", Icons.Filled.RestaurantMenu, Icons.Outlined.RestaurantMenu),
    TopLevelDestination(NavRoutes.QUOTES, "Orçamentos", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    TopLevelDestination(NavRoutes.INGREDIENTS, "Insumos", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    TopLevelDestination(NavRoutes.FINANCE, "Caixa", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet)
)

private val RAIL_DESTINATIONS = TOP_DESTINATIONS + TopLevelDestination(
    NavRoutes.CALCULATOR, "Calcular", Icons.Filled.Calculate, Icons.Outlined.Calculate
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrecificaDoceApp(
    viewModel: PrecificaViewModel,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val receiptScanState by viewModel.receiptScanState.collectAsStateWithLifecycle()
    val stockScanState by viewModel.stockScanState.collectAsStateWithLifecycle()
    val recipeAiState by viewModel.recipeAiState.collectAsStateWithLifecycle()
    val advisorState by viewModel.advisorState.collectAsStateWithLifecycle()
    val quoteWhatsAppState by viewModel.quoteWhatsAppState.collectAsStateWithLifecycle()
    val nutritionLabelState by viewModel.nutritionLabelState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var openIngredientDialogTrigger by remember { mutableIntStateOf(0) }
    var openQuoteDialogTrigger by remember { mutableIntStateOf(0) }
    var openFinanceDialogTrigger by remember { mutableIntStateOf(0) }
    var showAdvisorDialog by remember { mutableStateOf(false) }
    var pendingAdvisorPrompt by remember { mutableStateOf<String?>(null) }
    var nutritionTargetRecipe by remember { mutableStateOf<PricedRecipe?>(null) }

    LaunchedEffect(feedback) {
        feedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showTopLevelChrome = currentRoute in listOf(
        NavRoutes.HOME,
        NavRoutes.PRODUCTS,
        NavRoutes.QUOTES,
        NavRoutes.INGREDIENTS,
        NavRoutes.FINANCE
    )

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if ((showTopLevelChrome && currentRoute != NavRoutes.HOME) || currentRoute == NavRoutes.CALCULATOR) {
                    val title = when (currentRoute) {
                        NavRoutes.PRODUCTS -> "Produtos & Precificação"
                        NavRoutes.QUOTES -> "Orçamentos de Clientes"
                        NavRoutes.INGREDIENTS -> "Catálogo de Insumos"
                        NavRoutes.FINANCE -> "Caixa • Receitas e Despesas"
                        NavRoutes.CALCULATOR -> "Calculadora Rápida"
                        else -> "PrecificaDoce"
                    }
                    TopAppBar(
                        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = {
                            if (currentRoute == NavRoutes.CALCULATOR && !useNavigationRail) {
                                IconButton(
                                    onClick = { navController.popBackStack() },
                                    modifier = Modifier.testTag("calculator_back_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Voltar"
                                    )
                                }
                            }
                        },
                        actions = {
                            if (currentRoute != NavRoutes.CALCULATOR) {
                                IconButton(
                                    onClick = { navController.navigate(NavRoutes.CALCULATOR) { launchSingleTop = true } },
                                    modifier = Modifier.testTag("topbar_calculator_btn")
                                ) {
                                    Icon(Icons.Outlined.Calculate, contentDescription = "Calculadora Rápida")
                                }
                            }
                            IconButton(
                                onClick = { navController.navigate(NavRoutes.SETTINGS) },
                                modifier = Modifier.testTag("topbar_settings_btn")
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = "Ajustes")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (showTopLevelChrome && !useNavigationRail) {
                    NavigationBar {
                        TOP_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("bottom_nav_${dest.route}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                when (currentRoute) {
                    NavRoutes.PRODUCTS -> {
                        FloatingActionButton(
                            onClick = { navController.navigate(NavRoutes.productEditor()) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_new_product")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Novo produto")
                        }
                    }
                    NavRoutes.QUOTES -> {
                        FloatingActionButton(
                            onClick = { openQuoteDialogTrigger += 1 },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_new_quote")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Novo orçamento")
                        }
                    }
                    NavRoutes.INGREDIENTS -> {
                        FloatingActionButton(
                            onClick = { openIngredientDialogTrigger += 1 },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_new_ingredient")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Novo insumo")
                        }
                    }
                    NavRoutes.FINANCE -> {
                        FloatingActionButton(
                            onClick = { openFinanceDialogTrigger += 1 },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_new_financial_entry")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Novo lançamento no caixa")
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if ((showTopLevelChrome || currentRoute == NavRoutes.CALCULATOR) && useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        RAIL_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_nav_${dest.route}")
                            )
                        }
                        NavigationRailItem(
                            selected = currentRoute == NavRoutes.SETTINGS,
                            onClick = { navController.navigate(NavRoutes.SETTINGS) },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = "Ajustes") },
                            label = { Text("Ajustes") }
                        )
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = NavRoutes.HOME,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        composable(NavRoutes.HOME) {
                            DashboardScreen(
                                uiState = uiState,
                                onNewProduct = { navController.navigate(NavRoutes.productEditor()) },
                                onNewIngredient = {
                                    navigateTopLevel(NavRoutes.INGREDIENTS)
                                    openIngredientDialogTrigger += 1
                                },
                                onOpenCalculator = {
                                    navController.navigate(NavRoutes.CALCULATOR) { launchSingleTop = true }
                                },
                                onOpenQuotes = { navigateTopLevel(NavRoutes.QUOTES) },
                                onOpenProducts = { navigateTopLevel(NavRoutes.PRODUCTS) },
                                onOpenFinance = { navigateTopLevel(NavRoutes.FINANCE) },
                                onOpenProductDetail = { id -> navController.navigate(NavRoutes.productDetail(id)) },
                                onOpenSettings = { navController.navigate(NavRoutes.SETTINGS) },
                                onOpenAiAdvisor = { prompt ->
                                    pendingAdvisorPrompt = prompt
                                    showAdvisorDialog = true
                                },
                                onHeroPhotoChanged = { viewModel.updateHeroPhoto(it) },
                                onLoadStarterCatalog = { viewModel.loadStarterCatalog() },
                                onAcceptSharedInvite = { viewModel.acceptAndOpenInvite(it) },
                                onSwitchToOwnBakery = { viewModel.switchToOwnBakery() }
                            )
                        }

                        composable(NavRoutes.PRODUCTS) {
                            RecipesScreen(
                                recipes = uiState.recipes,
                                categories = uiState.settings.productCategories,
                                hasIngredients = uiState.ingredients.isNotEmpty(),
                                onCreateProduct = { navController.navigate(NavRoutes.productEditor()) },
                                onOpenDetail = { id -> navController.navigate(NavRoutes.productDetail(id)) },
                                onDuplicateProduct = { id ->
                                    navController.navigate(NavRoutes.productEditor(duplicateFromId = id))
                                },
                                onOpenAiAdvisor = { prompt ->
                                    pendingAdvisorPrompt = prompt
                                    showAdvisorDialog = true
                                },
                                onOpenNutritionLabel = { nutritionTargetRecipe = it },
                                onLoadStarterCatalog = { viewModel.loadStarterCatalog() },
                                onAddCategory = { viewModel.addProductCategory(it) },
                                onRenameCategory = { oldName, newName -> viewModel.renameProductCategory(oldName, newName) },
                                onDeleteCategory = { viewModel.deleteProductCategory(it) }
                            )
                        }

                        composable(NavRoutes.QUOTES) {
                            QuotesScreen(
                                recipes = uiState.recipes,
                                quotes = uiState.quotes,
                                businessName = uiState.settings.businessName,
                                quoteWhatsAppState = quoteWhatsAppState,
                                onGenerateWhatsAppMessage = { pq, tone ->
                                    viewModel.generateQuoteWhatsAppMessage(pq, tone)
                                },
                                onResetWhatsAppMessage = { viewModel.resetQuoteWhatsAppMessage() },
                                openCreateTrigger = openQuoteDialogTrigger,
                                onSaveQuote = { customer, date, delivery, discount, notes, items ->
                                    viewModel.saveQuote(customer, date, delivery, discount, notes, items)
                                },
                                onDeleteQuote = { viewModel.deleteQuote(it) }
                            )
                        }

                        composable(NavRoutes.INGREDIENTS) {
                            IngredientsScreen(
                                ingredients = uiState.ingredients,
                                categories = uiState.settings.ingredientCategories,
                                businessName = uiState.settings.businessName,
                                stockMovements = uiState.stockMovements,
                                receiptScanState = receiptScanState,
                                stockScanState = stockScanState,
                                onScanReceipt = { bitmap, note ->
                                    viewModel.scanReceiptImage(bitmap, note)
                                },
                                onSaveScannedIngredients = { items, onDone ->
                                    viewModel.saveScannedIngredients(items, onDone)
                                },
                                onResetReceiptScan = { viewModel.resetReceiptScan() },
                                onScanStockPhoto = { bitmap, movementType, note ->
                                    viewModel.scanStockPhoto(bitmap, movementType, note)
                                },
                                onConfirmStockBatch = { entries, movType, logCash, expAmt, expCat, expLoc, onDone ->
                                    viewModel.confirmStockMovementsBatch(
                                        entries = entries,
                                        movementType = movType,
                                        logExpenseToCash = logCash,
                                        expenseAmount = expAmt,
                                        expenseCategory = expCat,
                                        expenseLocation = expLoc,
                                        onCompleted = onDone
                                    )
                                },
                                onUpdateMinStock = { ingId, minAlert ->
                                    viewModel.updateIngredientMinStock(ingId, minAlert)
                                },
                                onResetStockScan = { viewModel.resetStockScan() },
                                onDeleteStockMovement = { viewModel.deleteStockMovement(it) },
                                onSaveIngredient = { id, name, cat, brand, location, qty, unit, price ->
                                    viewModel.saveIngredient(id, name, cat, brand, location, qty, unit, price)
                                },
                                onDeleteIngredient = { viewModel.deleteIngredient(it) },
                                countUsages = { viewModel.countIngredientUsages(it) },
                                onLoadStarterCatalog = { viewModel.loadStarterCatalog() },
                                onAddCategory = { viewModel.addIngredientCategory(it) },
                                onRenameCategory = { oldName, newName -> viewModel.renameIngredientCategory(oldName, newName) },
                                onDeleteCategory = { viewModel.deleteIngredientCategory(it) },
                                openCreateTrigger = openIngredientDialogTrigger
                            )
                        }

                        composable(NavRoutes.FINANCE) {
                            FinanceScreen(
                                entries = uiState.financialEntries,
                                ingredients = uiState.ingredients,
                                ingredientCategories = uiState.settings.ingredientCategories,
                                receiptScanState = receiptScanState,
                                onScanReceipt = { bitmap, note ->
                                    viewModel.scanReceiptImage(bitmap, note)
                                },
                                onResetReceiptScan = { viewModel.resetReceiptScan() },
                                openCreateTrigger = openFinanceDialogTrigger,
                                onSaveIngredient = { name, cat, brand, location, qty, unit, price, onSaved ->
                                    viewModel.saveIngredient(
                                        id = "",
                                        name = name,
                                        category = cat,
                                        brand = brand,
                                        purchaseLocation = location,
                                        packageQuantity = qty,
                                        packageUnit = unit,
                                        packagePrice = price,
                                        onSaved = onSaved
                                    )
                                },
                                onSaveEntry = { id, type, granularity, monthKey, entryDate, title, category, amount, ingredientId, purchasedQty, packageQty, packageUnit, brand, purchaseLocation, notes, ingredientToUpdate, addToStock, stockSource, onSaved ->
                                    viewModel.saveFinancialEntry(
                                        id = id,
                                        type = type,
                                        granularity = granularity,
                                        monthKey = monthKey,
                                        entryDate = entryDate,
                                        title = title,
                                        category = category,
                                        amount = amount,
                                        ingredientId = ingredientId,
                                        purchasedQuantity = purchasedQty,
                                        packageQuantity = packageQty,
                                        packageUnit = packageUnit,
                                        brand = brand,
                                        purchaseLocation = purchaseLocation,
                                        notes = notes,
                                        ingredientToUpdate = ingredientToUpdate,
                                        addToStock = addToStock,
                                        stockSource = stockSource,
                                        onSaved = onSaved
                                    )
                                },
                                onSaveEntriesBatch = { items, granularity, monthKey, entryDate, addToStock, stockSource, onCompleted ->
                                    viewModel.saveReceiptExpensesBatch(
                                        items = items,
                                        granularity = granularity,
                                        monthKey = monthKey,
                                        entryDate = entryDate,
                                        addToStock = addToStock,
                                        stockSource = stockSource,
                                        onCompleted = onCompleted
                                    )
                                },
                                onDeleteEntry = { viewModel.deleteFinancialEntry(it) }
                            )
                        }

                        composable(NavRoutes.CALCULATOR) {
                            QuickCalculatorScreen(settings = uiState.settings)
                        }

                        composable(NavRoutes.SETTINGS) {
                            SettingsScreen(
                                settings = uiState.settings,
                                userEmail = uiState.userEmail,
                                userName = uiState.userName,
                                isViewingSharedBakery = uiState.isViewingSharedBakery,
                                activeSharedInvite = uiState.activeSharedInvite,
                                activeBakeryOwnerId = uiState.activeBakeryOwnerId,
                                outgoingInvites = uiState.outgoingInvites,
                                incomingInvites = uiState.incomingInvites,
                                isSharingBusy = uiState.isSharingBusy,
                                onGrantSharedAccess = { email, onDone ->
                                    viewModel.grantSharedAccess(email, onDone)
                                },
                                onRevokeSharedAccess = { viewModel.revokeSharedAccess(it) },
                                onAcceptSharedInvite = { viewModel.acceptAndOpenInvite(it) },
                                onSwitchToOwnBakery = { viewModel.switchToOwnBakery() },
                                onLeaveSharedBakery = { viewModel.leaveSharedBakery(it) },
                                onSignOut = onSignOut,
                                onSaveSettings = { viewModel.updateSettings(it) },
                                onAddProductCategory = { viewModel.addProductCategory(it) },
                                onRenameProductCategory = { oldName, newName -> viewModel.renameProductCategory(oldName, newName) },
                                onDeleteProductCategory = { viewModel.deleteProductCategory(it) },
                                onAddIngredientCategory = { viewModel.addIngredientCategory(it) },
                                onRenameIngredientCategory = { oldName, newName -> viewModel.renameIngredientCategory(oldName, newName) },
                                onDeleteIngredientCategory = { viewModel.deleteIngredientCategory(it) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = NavRoutes.PRODUCT_DETAIL,
                            arguments = listOf(navArgument("productId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val productId = backStackEntry.arguments?.getString("productId").orEmpty()
                            val priced = uiState.recipes.firstOrNull { it.recipe.id == productId }
                            RecipeDetailScreen(
                                pricedRecipe = priced,
                                settings = uiState.settings,
                                onBack = { navController.popBackStack() },
                                onEdit = { id -> navController.navigate(NavRoutes.productEditor(productId = id)) },
                                onDuplicate = { id ->
                                    navController.navigate(NavRoutes.productEditor(duplicateFromId = id))
                                },
                                onPhotoChanged = { newPath ->
                                    priced?.let {
                                        viewModel.updateProductPhoto(it.recipe.id, it.recipe.photoPath, newPath)
                                    }
                                },
                                onDelete = { id ->
                                    viewModel.deleteRecipe(id, priced?.recipe?.photoPath) {
                                        navController.popBackStack()
                                    }
                                },
                                onCreateQuoteFromProduct = { productName, item ->
                                    viewModel.saveQuote(
                                        customerName = "Encomenda • $productName",
                                        eventDateText = "",
                                        deliveryFee = 0.0,
                                        discountAmount = 0.0,
                                        notes = "",
                                        items = listOf(item)
                                    )
                                    navigateTopLevel(NavRoutes.QUOTES)
                                },
                                onOpenAiAdvisor = { prompt ->
                                    pendingAdvisorPrompt = prompt
                                    showAdvisorDialog = true
                                },
                                onOpenNutritionLabel = { nutritionTargetRecipe = it }
                            )
                        }

                        composable(
                            route = NavRoutes.PRODUCT_EDITOR,
                            arguments = listOf(
                                navArgument("productId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                },
                                navArgument("duplicateFromId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                }
                            )
                        ) { backStackEntry ->
                            val productId = backStackEntry.arguments?.getString("productId").orEmpty()
                            val duplicateFromId = backStackEntry.arguments?.getString("duplicateFromId").orEmpty()
                            val existing = if (productId.isNotBlank()) {
                                uiState.recipes.firstOrNull { it.recipe.id == productId }
                            } else {
                                null
                            }
                            val duplicateSource = if (existing == null && duplicateFromId.isNotBlank()) {
                                uiState.recipes.firstOrNull { it.recipe.id == duplicateFromId }
                            } else {
                                null
                            }
                            RecipeEditorScreen(
                                existingRecipe = existing,
                                duplicateSource = duplicateSource,
                                allIngredients = uiState.ingredients,
                                allProducts = uiState.recipes,
                                settings = uiState.settings,
                                recipeAiState = recipeAiState,
                                onAnalyzeRecipeWithAi = { text, bitmap ->
                                    viewModel.parseRecipeWithAi(text, bitmap)
                                },
                                onApplyRecipeAiDraft = { draft, selectedItems, onApplied ->
                                    viewModel.applyAiRecipeDraft(draft, selectedItems, onApplied)
                                },
                                onResetRecipeAi = { viewModel.resetRecipeAiParse() },
                                onSave = { recipe, items, cylType, cylPrice, baseGrams ->
                                    viewModel.saveRecipe(
                                        recipe = recipe,
                                        items = items,
                                        cylinderType = cylType,
                                        cylinderPrice = cylPrice,
                                        gramsPer30MinAt180 = baseGrams
                                    ) {
                                        navController.popBackStack()
                                    }
                                },
                                onSaveIngredient = { id, ingName, cat, brand, location, qty, unit, price ->
                                    viewModel.saveIngredient(id, ingName, cat, brand, location, qty, unit, price)
                                },
                                onAddProductCategory = { viewModel.addProductCategory(it) },
                                onRenameProductCategory = { oldName, newName -> viewModel.renameProductCategory(oldName, newName) },
                                onDeleteProductCategory = { viewModel.deleteProductCategory(it) },
                                onAddIngredientCategory = { viewModel.addIngredientCategory(it) },
                                onRenameIngredientCategory = { oldName, newName -> viewModel.renameIngredientCategory(oldName, newName) },
                                onDeleteIngredientCategory = { viewModel.deleteIngredientCategory(it) },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdvisorDialog) {
        PricingAdvisorDialog(
            state = advisorState,
            initialPrompt = pendingAdvisorPrompt,
            onSendQuestion = { q -> viewModel.sendAdvisorQuestion(q) },
            onClearChat = { viewModel.clearAdvisorChat() },
            onOpenAppCheckSettings = {
                showAdvisorDialog = false
                pendingAdvisorPrompt = null
                navController.navigate(NavRoutes.SETTINGS) {
                    launchSingleTop = true
                }
            },
            onDismiss = {
                showAdvisorDialog = false
                pendingAdvisorPrompt = null
            }
        )
    }

    nutritionTargetRecipe?.let { target ->
        NutritionLabelDialog(
            pricedRecipe = target,
            businessName = uiState.settings.businessName,
            state = nutritionLabelState,
            onGenerate = { viewModel.generateNutritionLabel(it) },
            onDismiss = {
                viewModel.resetNutritionLabel()
                nutritionTargetRecipe = null
            }
        )
    }
}
