package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.preferences.BusinessSettings
import com.example.data.remote.CloudIngredient
import com.example.domain.GasUsageMode
import com.example.domain.MeasurementUnit
import com.example.domain.NutritionLabelData
import com.example.domain.PricingCalculator
import com.example.domain.RecipeSection
import com.example.viewmodel.PricedQuote
import com.example.viewmodel.PricedRecipe
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "PrecificaAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class ScannedReceiptIngredient(
    val id: String,
    val name: String,
    val category: String,
    val brand: String = "",
    val purchaseLocation: String = "",
    val packageQuantity: Double,
    val packageUnit: String,
    val packagePrice: Double,
    val selected: Boolean = true
)

data class ScannedStockItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val matchedIngredientId: String? = null,
    val productName: String = "",
    val brand: String = "",
    val category: String = "Outros",
    val packageQuantity: Double = 1.0,
    val packageUnit: String = "un",
    val unitsCount: Double = 1.0,
    val minStockAlert: Double? = null,
    val notes: String = "",
    val selected: Boolean = true
)

data class ParsedRecipeIngredientDraft(
    val id: String,
    val matchedIngredientId: String?,
    val suggestedName: String,
    val suggestedCategory: String,
    val section: RecipeSection,
    val quantityUsed: Double,
    val unitUsed: MeasurementUnit,
    val estimatedPackageQuantity: Double,
    val estimatedPackageUnit: MeasurementUnit,
    val estimatedPackagePrice: Double,
    val include: Boolean = true
)

data class ParsedRecipeDraft(
    val productName: String,
    val category: String,
    val yieldQuantity: Double,
    val yieldUnit: String,
    val prepTimeMinutes: Int,
    val gasUsageMode: GasUsageMode,
    val ovenMinutes: Int,
    val ovenTempCelsius: Int,
    val stoveMinutes: Int,
    val notes: String,
    val ingredients: List<ParsedRecipeIngredientDraft>
)

data class AdvisorChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)

class PrecificaAiService {

    private val receiptSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "storeName" to Schema.string(
                    description = "Nome do estabelecimento/supermercado/atacadão onde a compra foi feita, se visível",
                    nullable = true
                ),
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "name" to Schema.string(description = "Nome claro em português do insumo ou embalagem"),
                            "category" to Schema.string(description = "Categoria mais próxima dentre as fornecidas"),
                            "brand" to Schema.string(
                                description = "Marca do produto se estiver no cupom/lista, ou string vazia",
                                nullable = true
                            ),
                            "packageQuantity" to Schema.double(description = "Quantidade total da embalagem (ex: 395, 1, 200)"),
                            "packageUnit" to Schema.enumeration(
                                values = listOf("g", "kg", "ml", "L", "un"),
                                description = "Unidade da embalagem"
                            ),
                            "packagePrice" to Schema.double(description = "Preço total pago pelo item em reais")
                        ),
                        optionalProperties = listOf("brand")
                    ),
                    description = "Lista de insumos ou embalagens alimentícias identificados no cupom ou lista"
                )
            ),
            optionalProperties = listOf("storeName")
        )
    }

    private val stockItemSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "matchedIngredientId" to Schema.string(
                                description = "ID exato do insumo cadastrado no catálogo se o produto corresponder com segurança, ou string vazia",
                                nullable = true
                            ),
                            "productName" to Schema.string(
                                description = "Nome claro e curto em português do produto/ingrediente visível na foto (ex: Leite Condensado, Creme de Leite, Chocolate em Pó 50%)"
                            ),
                            "brand" to Schema.string(
                                description = "Marca visível na embalagem (ex: Moça, Italac, Nestlé, Sicao), ou string vazia se não visível",
                                nullable = true
                            ),
                            "category" to Schema.string(
                                description = "Categoria mais próxima dentre as fornecidas"
                            ),
                            "packageQuantity" to Schema.double(
                                description = "Peso, volume ou quantidade líquida de CADA embalagem visível (ex: 395 para 395g, 1 para 1kg, 200 para 200ml, 12 para 12un)"
                            ),
                            "packageUnit" to Schema.enumeration(
                                values = listOf("g", "kg", "ml", "L", "un"),
                                description = "Unidade de medida de cada embalagem"
                            ),
                            "unitsCount" to Schema.double(
                                description = "Quantas unidades/embalagens desse MESMO produto aparecem na foto (padrão 1)"
                            ),
                            "notes" to Schema.string(
                                description = "Observação curta e útil (ex: embalagem fechada, peso estimado), ou string vazia",
                                nullable = true
                            )
                        ),
                        optionalProperties = listOf("matchedIngredientId", "brand", "notes")
                    ),
                    description = "Lista de todos os produtos/ingredientes distintos identificados na foto"
                )
            )
        )
    }

    private val recipeSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "productName" to Schema.string(description = "Nome do produto de confeitaria"),
                "category" to Schema.string(description = "Categoria mais próxima dentre as disponíveis"),
                "yieldQuantity" to Schema.double(description = "Quantidade de rendimento do lote"),
                "yieldUnit" to Schema.string(description = "Unidade do rendimento (ex: unidades, fatias, bolo, kg)"),
                "prepTimeMinutes" to Schema.integer(description = "Tempo estimado de mão de obra em minutos"),
                "gasUsageMode" to Schema.enumeration(
                    values = listOf("OVEN", "STOVE", "BOTH"),
                    description = "Equipamento a gás usado: OVEN (forno), STOVE (fogão) ou BOTH (ambos)"
                ),
                "ovenMinutes" to Schema.integer(description = "Minutos estimados de forno (0 se não usar forno)"),
                "ovenTempCelsius" to Schema.integer(description = "Temperatura do forno em graus Celsius (padrão 180)"),
                "stoveMinutes" to Schema.integer(description = "Minutos estimados de fogão (0 se não usar fogão)"),
                "notes" to Schema.string(description = "Resumo curto do modo de preparo"),
                "ingredients" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "matchedIngredientId" to Schema.string(
                                description = "ID exato do insumo cadastrado se corresponder com segurança, ou string vazia",
                                nullable = true
                            ),
                            "suggestedName" to Schema.string(description = "Nome limpo do ingrediente"),
                            "suggestedCategory" to Schema.string(description = "Categoria mais adequada para o ingrediente"),
                            "section" to Schema.enumeration(
                                values = listOf("MASSA", "RECHEIO", "COBERTURA", "GERAL"),
                                description = "Subdivisão da receita: MASSA, RECHEIO, COBERTURA ou GERAL"
                            ),
                            "quantityUsed" to Schema.double(description = "Quantidade usada na receita"),
                            "unitUsed" to Schema.enumeration(
                                values = listOf("g", "kg", "ml", "L", "un"),
                                description = "Unidade da quantidade usada"
                            ),
                            "estimatedPackageQuantity" to Schema.double(description = "Tamanho comum da embalagem comercial para compra"),
                            "estimatedPackageUnit" to Schema.enumeration(
                                values = listOf("g", "kg", "ml", "L", "un"),
                                description = "Unidade padrão da embalagem comercial"
                            ),
                            "estimatedPackagePrice" to Schema.double(description = "Estimativa média de preço da embalagem em reais se não existir no catálogo")
                        ),
                        optionalProperties = listOf("matchedIngredientId")
                    ),
                    description = "Ingredientes da receita separados por massa, recheio, cobertura ou geral"
                )
            )
        )
    }

    private fun buildJsonConfig(schema: Schema, level: ThinkingLevel, maxTokens: Int = 8192) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildTextConfig(level: ThinkingLevel, maxTokens: Int = 4096) = generationConfig {
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val receiptSystemInstruction by lazy {
        content {
            text(
                """
                Você é um especialista em compras e insumos de confeitaria no Brasil.
                Ao analisar a foto de um cupom fiscal, nota de mercado ou lista de compras, extraia apenas ingredientes culinários e embalagens de confeitaria.
                Ignore itens de limpeza/higiene pessoal e subtotais/impostos.
                Expanda abreviações típicas de cupom fiscal brasileiro (ex: "LT COND" -> "Leite Condensado", "CR LEITE" -> "Creme de Leite", "CHOC PO" -> "Chocolate em Pó", "MARG" -> "Margarina", "FAR TRIGO" -> "Farinha de Trigo").
                Se o cupom mostrar peso por kg (ex: 0,450 kg x R$ 30,00 = R$ 13,50), informe packageQuantity=450 e packageUnit="g" (ou 0.45 e "kg") e packagePrice=13.50.
                Se não houver peso claro na descrição, use packageQuantity=1, packageUnit="un" e o preço pago.
                Sempre que aparecer no cabeçalho o nome da loja/mercado/atacadão, preencha storeName; e quando houver a marca do item, preencha brand.
                """.trimIndent()
            )
        }
    }

    private val primaryReceiptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildJsonConfig(receiptSchema, ThinkingLevel.LOW),
            systemInstruction = receiptSystemInstruction
        )
    }

    private val fallbackReceiptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildJsonConfig(receiptSchema, ThinkingLevel.MINIMAL),
            systemInstruction = receiptSystemInstruction
        )
    }

    private val stockSystemInstruction by lazy {
        content {
            text(
                """
                Você é um assistente de controle de estoque de confeitaria artesanal brasileira.
                Analise a foto e identifique TODOS os produtos, ingredientes ou embalagens distintos visíveis (pode haver 1 ou vários itens na mesma foto — compras na bancada, despensa, prateleira ou geladeira):
                - Crie um item na lista `items` para cada produto diferente.
                - Se houver várias embalagens iguais do mesmo produto, agrupe em um único item somando `unitsCount`.
                - Identifique o nome real do produto em português (curto e claro) e a marca visível na embalagem.
                - Leia o peso/volume líquido de UMA embalagem (ex: lata de leite condensado = 395 g; caixinha de creme de leite = 200 g; leite = 1 L; farinha = 1 kg; ovos = quantidade da cartela em un).
                - Se o produto corresponder claramente a um insumo do catálogo enviado no prompt, preencha `matchedIngredientId` com o ID exato. Caso contrário, deixe vazio.
                - Se não conseguir ler o peso exato na foto, estime de forma realista para o padrão brasileiro e avise em `notes`.
                """.trimIndent()
            )
        }
    }

    private val primaryStockModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildJsonConfig(stockItemSchema, ThinkingLevel.LOW),
            systemInstruction = stockSystemInstruction
        )
    }

    private val fallbackStockModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildJsonConfig(stockItemSchema, ThinkingLevel.MINIMAL),
            systemInstruction = stockSystemInstruction
        )
    }

    private val recipeSystemInstruction by lazy {
        content {
            text(
                """
                Você é um chef confeiteiro especialista em fichas técnicas no Brasil.
                Converta textos ou fotos de receitas para uma ficha técnica estruturada de precificação:
                - Classifique cada ingrediente em MASSA, RECHEIO, COBERTURA ou GERAL conforme a receita.
                - Converta medidas caseiras para gramas (g), mililitros (ml) ou unidades (un) de forma realista para confeitaria brasileira (ex: 1 xícara de farinha = 120g, 1 xícara de açúcar = 180g, 1 colher de sopa de manteiga = 15g, 1 lata de leite condensado = 395g, 1 caixa de creme de leite = 200g, ovos sempre em "un").
                - Separe tempo de forno (ovenMinutes, ex: assar massa) e tempo de fogão (stoveMinutes, ex: ponto de brigadeiro/recheio/cobertura) e escolha gasUsageMode adequadamente (OVEN, STOVE ou BOTH).
                - Quando o ingrediente corresponder claramente a um insumo do catálogo fornecido, preencha matchedIngredientId com o ID exato e use uma unitUsed compatível com o insumo (g/kg para massa, ml/L para volume, un para unidade).
                """.trimIndent()
            )
        }
    }

    private val primaryRecipeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildJsonConfig(recipeSchema, ThinkingLevel.LOW),
            systemInstruction = recipeSystemInstruction
        )
    }

    private val fallbackRecipeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildJsonConfig(recipeSchema, ThinkingLevel.MINIMAL),
            systemInstruction = recipeSystemInstruction
        )
    }

    private val advisorSystemInstruction by lazy {
        content {
            text(
                """
                Você é o Consultor Financeiro e de Precificação do app PrecificaDoce, especializado em confeitaria artesanal brasileira.
                Responda sempre em português do Brasil, de forma prática, objetiva e fácil de ler no celular.
                Organize a resposta com títulos curtos usando emojis úteis (como 💡, ⚠️, ✅, 📊), parágrafos curtos e listas simples com marcador "•".
                Evite linhas divisórias ("---") e evite excesso de asteriscos ou formatação aninhada; use no máximo **negrito** pontual em valores importantes.
                Use EXCLUSIVAMENTE os dados reais dos produtos, custos, margens e ajustes fornecidos no contexto para fazer contas precisas.
                Lembre que no PrecificaDoce:
                - Preço final com taxa de maquininha/app usa divisão por (1 - taxa%), preservando o lucro desejado.
                - Margem real sobre venda = Lucro líquido / Preço de venda final.
                - Gás é calculado separando forno (temperatura °C) e fogão.
                Quando sugerir ajustes, dê valores concretos em R$ e % baseados nos produtos do usuário.
                """.trimIndent()
            )
        }
    }

    private val primaryAdvisorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildTextConfig(ThinkingLevel.LOW, maxTokens = 4096),
            systemInstruction = advisorSystemInstruction
        )
    }

    private val fallbackAdvisorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildTextConfig(ThinkingLevel.MINIMAL, maxTokens = 4096),
            systemInstruction = advisorSystemInstruction
        )
    }

    private val quoteSystemInstruction by lazy {
        content {
            text(
                """
                Você escreve mensagens de orçamento para WhatsApp em português do Brasil para confeitarias artesanais.
                NUNCA inclua custos internos, lucro ou margem na mensagem ao cliente — mostre apenas os produtos, quantidades, taxa de entrega/desconto se houver, valor total ao cliente, data de entrega e as instruções de confirmação.
                No final da mensagem, sempre informe que para confirmar o orçamento o cliente precisa realizar o pagamento de entrada de 50% do valor total através do seguinte Pix:
                Pix: 45836117000148
                Alexsandro dos Santos Silva
                NuBank
                Formate de forma limpa, simpática e pronta para copiar e enviar no WhatsApp (pode usar negrito simples do WhatsApp com *um asterisco*, nunca use asteriscos duplos **, e use poucos emojis adequados).
                """.trimIndent()
            )
        }
    }

    private val primaryQuoteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildTextConfig(ThinkingLevel.LOW, maxTokens = 2048),
            systemInstruction = quoteSystemInstruction
        )
    }

    private val fallbackQuoteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildTextConfig(ThinkingLevel.MINIMAL, maxTokens = 2048),
            systemInstruction = quoteSystemInstruction
        )
    }

    private val nutritionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "isLiquid" to Schema.boolean(description = "true para bebidas/líquidos (usa ml), false para sólidos/semissólidos (usa g)"),
                "servingSize" to Schema.double(description = "Porção recomendada pela IN 75/2020 Anexo V em g ou ml (ex: 60 para fatia de bolo, 20 para brigadeiro/doce, 40 para brownie, 100 para pudim/sobremesa)"),
                "servingsPerPackage" to Schema.double(description = "Número aproximado de porções no lote/embalagem"),
                "householdMeasure" to Schema.string(description = "Medida caseira curta em português (ex: '1 fatia', '1 unidade', '2 col. sopa', '1 pote')"),
                "energyKcal100" to Schema.double(description = "Valor energético por 100 g ou 100 ml em kcal"),
                "carbsG100" to Schema.double(description = "Carboidratos totais por 100 g/ml em gramas"),
                "totalSugarsG100" to Schema.double(description = "Açúcares totais por 100 g/ml em gramas (incluindo naturais do leite/frutas e adicionados)"),
                "addedSugarsG100" to Schema.double(description = "Açúcares adicionados por 100 g/ml em gramas (açúcar refinado, cristal, mascavo, mel, glicose, leite condensado, chocolate doce)"),
                "proteinsG100" to Schema.double(description = "Proteínas por 100 g/ml em gramas"),
                "totalFatsG100" to Schema.double(description = "Gorduras totais por 100 g/ml em gramas"),
                "saturatedFatsG100" to Schema.double(description = "Gorduras saturadas por 100 g/ml em gramas"),
                "transFatsG100" to Schema.double(description = "Gorduras trans por 100 g/ml em gramas"),
                "fiberG100" to Schema.double(description = "Fibras alimentares por 100 g/ml em gramas"),
                "sodiumMg100" to Schema.double(description = "Sódio por 100 g/ml em miligramas"),
                "ingredientsList" to Schema.string(description = "Lista de ingredientes em ordem decrescente de quantidade, separada por vírgulas, em português"),
                "allergensText" to Schema.string(description = "Declaração obrigatória ANVISA RDC 26/2015, ex: 'ALÉRGICOS: CONTÉM LEITE, OVOS E DERIVADOS DE TRIGO.'"),
                "containsGluten" to Schema.boolean(description = "true se contém trigo, centeio, cevada, aveia ou derivados"),
                "containsLactose" to Schema.boolean(description = "true se contém leite ou derivados com lactose"),
                "storageNote" to Schema.string(description = "Recomendação curta de conservação (máx. 55 caracteres, ex: 'Manter refrigerado (2°C a 8°C)')")
            )
        )
    }

    private val nutritionSystemInstruction by lazy {
        content {
            text(
                """
                Você é um nutricionista especialista em rotulagem nutricional brasileira conforme ANVISA RDC nº 429/2020, IN nº 75/2020 e RDC nº 26/2015 (alergênicos).
                Calcule a tabela nutricional estimada com base nas tabelas brasileiras TACO/TBCA e valores médios de ingredientes de confeitaria no Brasil.
                Regras importantes:
                1. Considere perda realista de umidade no cozimento/forno quando aplicável (ex: massa de bolo perde ~10-15% de água; brigadeiro de panela concentra um pouco mais).
                2. Informe TODOS os nutrientes por 100 g (ou 100 ml se líquido).
                3. Lembre-se que açúcares adicionados <= açúcares totais <= carboidratos; gordura saturada + trans <= gordura total.
                4. Para ovos sem peso informado, considere ~50g por ovo inteiro.
                5. Ignore itens de embalagem (caixas, fitas, colheres, toppers, forminhas de papel) no cálculo nutricional e na lista de ingredientes.
                6. Liste os ingredientes alimentícios em ordem decrescente de proporção em peso.
                7. Na declaração de alergênicos, comece com "ALÉRGICOS: " em maiúsculas e cite os alergênicos presentes (LEITE, OVOS, TRIGO, SOJA, AMENDOIM, AVELÃ, CASTANHAS, NOZES, AMÊNDOA, etc.). Se não houver nenhum, retorne string vazia.
                8. Retorne valores realistas e consistentes (energia aproximada = 4*carboidratos + 4*proteínas + 9*gorduras totais).
                """.trimIndent()
            )
        }
    }

    private val primaryNutritionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildJsonConfig(nutritionSchema, ThinkingLevel.LOW, maxTokens = 4096),
            systemInstruction = nutritionSystemInstruction
        )
    }

    private val fallbackNutritionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildJsonConfig(nutritionSchema, ThinkingLevel.MINIMAL, maxTokens = 4096),
            systemInstruction = nutritionSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun isAppCheckFailure(e: Exception): Boolean {
        val msg = "${e.message.orEmpty()} ${e.localizedMessage.orEmpty()}".lowercase()
        return "app check" in msg || "appcheck" in msg || "app attestation failed" in msg
    }

    private fun isBackendAttestationRejection(e: Exception): Boolean {
        val msg = "${e.message.orEmpty()} ${e.localizedMessage.orEmpty()}".lowercase()
        return "code: 403" in msg ||
            "code: 400" in msg ||
            "code: 404" in msg ||
            "app attestation failed" in msg
    }

    private fun isAppCheckOrAuthRejection(e: Exception): Boolean {
        if (isAppCheckFailure(e) || isBackendAttestationRejection(e)) {
            return true
        }
        val msg = "${e.message.orEmpty()} ${e.localizedMessage.orEmpty()}".lowercase()
        return NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
            "attestation" in msg ||
            "permission_denied" in msg ||
            "permission denied" in msg ||
            "unauthenticated" in msg
    }

    private fun formatAppCheckErrorMessage(e: Exception): String {
        val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "verifique sua conexão"
        return if (isBackendAttestationRejection(e)) {
            "Verificação de segurança recusada (App Check 403: App attestation failed). Por estar usando o APK de teste fora da Play Store, abra Ajustes > Verificação da IA para cadastrar e ativar o Token de Depuração deste aparelho."
        } else {
            "Falha na verificação do App Check ($raw). Tente novamente."
        }
    }

    private suspend fun awaitAppCheckToken(forceRefresh: Boolean): String = withTimeout(12_000L) {
        suspendCancellableCoroutine { cont ->
            FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh)
                .addOnSuccessListener { token ->
                    if (cont.isActive) cont.resume(token.token)
                }
                .addOnFailureListener { exc ->
                    if (cont.isActive) cont.resumeWithException(exc)
                }
        }
    }

    private suspend fun ensureAppCheckReady(): Exception? {
        try {
            val token = awaitAppCheckToken(forceRefresh = false)
            if (token.isNotBlank()) return null
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Cached/initial App Check token timed out; forcing refresh.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isBackendAttestationRejection(e)) {
                Log.w(TAG, "Backend rejected App Check attestation; allowing Firebase AI request to proceed in case API enforcement is disabled.", e)
                return e
            }
            Log.w(TAG, "Initial App Check token failed; forcing refresh.", e)
        }

        return try {
            val refreshedToken = awaitAppCheckToken(forceRefresh = true)
            if (refreshedToken.isNotBlank()) {
                null
            } else {
                IllegalStateException("App Check retornou um token vazio.")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Forced App Check token refresh timed out.", e)
            IllegalStateException(
                "A verificação de segurança (App Check) demorou muito. Verifique sua conexão e tente novamente.",
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Forced App Check token refresh failed.", e)
            e
        }
    }

    private suspend fun <T> executeWithModelFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        val preflightError = ensureAppCheckReady()
        return try {
            executeWithModelFallback(primary, fallback, block)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (preflightError != null && isAppCheckOrAuthRejection(e)) {
                throw IllegalStateException(formatAppCheckErrorMessage(preflightError), e)
            }
            if (!isAppCheckFailure(e) || isBackendAttestationRejection(e)) {
                throw e
            }
            Log.w(TAG, "AI call rejected cached App Check token; force-refreshing token and retrying once.", e)
            try {
                awaitAppCheckToken(forceRefresh = true)
            } catch (refreshExc: CancellationException) {
                throw refreshExc
            } catch (refreshExc: Exception) {
                throw IllegalStateException(formatAppCheckErrorMessage(refreshExc), refreshExc)
            }
            executeWithModelFallback(primary, fallback, block)
        }
    }

    suspend fun parseReceiptFromImage(
        bitmap: Bitmap?,
        extraNote: String,
        ingredientCategories: List<String>
    ): List<ScannedReceiptIngredient> {
        val allowedCategories = ingredientCategories.ifEmpty { listOf("Outros") }
        val prompt = content {
            if (bitmap != null) {
                image(bitmap)
            }
            text(
                buildString {
                    if (bitmap != null) {
                        appendLine("Analise a imagem do cupom fiscal ou lista de compras e extraia todos os insumos/embalagens de confeitaria.")
                    } else {
                        appendLine("Analise a descrição falada/digitada pelo usuário e extraia todos os insumos/embalagens de confeitaria com nome, marca (se citada), quantidade da embalagem, unidade e preço pago em reais (0 se não citado).")
                    }
                    appendLine("Use preferencialmente estas categorias: ${allowedCategories.joinToString(", ")}.")
                    if (extraNote.isNotBlank()) {
                        appendLine(if (bitmap != null) "Observação do usuário: $extraNote" else "Texto ditado/digitado: $extraNote")
                    }
                }
            )
        }

        val jsonString = runWithFallback(primaryReceiptModel, fallbackReceiptModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            error("A IA retornou uma resposta vazia ao ler a imagem.")
        }

        val root = JSONObject(jsonString)
        val storeName = root.optString("storeName").trim().take(100)
        val array = root.optJSONArray("items") ?: return emptyList()
        val parsed = mutableListOf<ScannedReceiptIngredient>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isBlank()) continue
            val rawCat = obj.optString("category").trim()
            val resolvedCat = allowedCategories.firstOrNull { it.equals(rawCat, ignoreCase = true) }
                ?: rawCat.ifBlank { allowedCategories.last() }
            val brand = obj.optString("brand").trim().take(80)
            val qty = obj.optDouble("packageQuantity", 1.0).let { if (it <= 0.0 || it.isNaN()) 1.0 else it }
            val unit = MeasurementUnit.fromSymbol(obj.optString("packageUnit", "un")).symbol
            val price = obj.optDouble("packagePrice", 0.0).let { if (it < 0.0 || it.isNaN()) 0.0 else it }
            parsed.add(
                ScannedReceiptIngredient(
                    id = "scan_${i}_${name.hashCode()}",
                    name = name,
                    category = resolvedCat,
                    brand = brand,
                    purchaseLocation = storeName,
                    packageQuantity = qty,
                    packageUnit = unit,
                    packagePrice = price,
                    selected = true
                )
            )
        }
        return parsed
    }

    suspend fun identifyStockItemsFromImage(
        bitmap: Bitmap?,
        movementType: String,
        extraNote: String,
        catalogIngredients: List<CloudIngredient>,
        ingredientCategories: List<String>
    ): List<ScannedStockItem> {
        val allowedCategories = ingredientCategories.ifEmpty { listOf("Outros") }
        val catalogLines = if (catalogIngredients.isEmpty()) {
            "Catálogo atual vazio."
        } else {
            catalogIngredients.take(140).joinToString("\n") { ing ->
                val brandInfo = if (ing.brand.isNotBlank()) " | marca=\"${ing.brand}\"" else ""
                "- id=\"${ing.id}\" | nome=\"${ing.name}\"$brandInfo | emb=${PricingCalculator.formatQuantity(ing.packageQuantity)} ${ing.packageUnit} | estoqueAtual=${PricingCalculator.formatQuantity(ing.stockQuantity)} ${ing.packageUnit}"
            }
        }
        val modeLabel = if (movementType == "OUT") "BAIXA (saída)" else "ENTRADA"

        val prompt = content {
            if (bitmap != null) {
                image(bitmap)
            }
            text(
                buildString {
                    appendLine("Operação: $modeLabel de estoque.")
                    if (bitmap != null) {
                        appendLine("Liste TODOS os produtos/ingredientes distintos visíveis na foto, com marca, tamanho de cada embalagem e quantidade de unidades.")
                    } else {
                        appendLine("Extraia TODOS os produtos/ingredientes ditados ou digitados pelo usuário, com marca (se citada), tamanho de cada embalagem (use o padrão brasileiro se não dito), unidade e quantidade de unidades.")
                    }
                    appendLine("Use preferencialmente estas categorias: ${allowedCategories.joinToString(", ")}.")
                    appendLine()
                    appendLine("Catálogo de insumos cadastrados:")
                    appendLine(catalogLines)
                    if (extraNote.isNotBlank()) {
                        appendLine()
                        appendLine(if (bitmap != null) "Observação do usuário: ${extraNote.trim()}" else "Itens ditados/digitados: ${extraNote.trim()}")
                    }
                }
            )
        }

        val jsonString = runWithFallback(primaryStockModel, fallbackStockModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            error("A IA retornou uma resposta vazia ao analisar a foto.")
        }

        val root = JSONObject(jsonString)
        val array = root.optJSONArray("items") ?: return emptyList()
        val parsed = mutableListOf<ScannedStockItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawMatchId = obj.optString("matchedIngredientId").trim()
                .takeIf { id -> id.isNotBlank() && catalogIngredients.any { it.id == id } }
            val matchedIng = rawMatchId?.let { id -> catalogIngredients.firstOrNull { it.id == id } }
            val rawName = obj.optString("productName").trim()
            val resolvedName = rawName.ifBlank { matchedIng?.name.orEmpty() }.take(120)
            if (resolvedName.isBlank()) continue
            val rawBrand = obj.optString("brand").trim().take(80)
            val resolvedBrand = rawBrand.ifBlank { matchedIng?.brand.orEmpty() }.take(80)
            val rawCat = obj.optString("category").trim()
            val resolvedCat = allowedCategories.firstOrNull { it.equals(rawCat, ignoreCase = true) }
                ?: matchedIng?.category
                ?: rawCat.ifBlank { allowedCategories.last() }
            val pkgQty = obj.optDouble("packageQuantity", matchedIng?.packageQuantity ?: 1.0)
                .let { if (it <= 0.0 || it.isNaN() || it.isInfinite()) (matchedIng?.packageQuantity ?: 1.0) else it }
            val pkgUnit = MeasurementUnit.fromSymbol(
                obj.optString("packageUnit", matchedIng?.packageUnit ?: "un")
            ).symbol
            val unitsCount = obj.optDouble("unitsCount", 1.0)
                .let { if (it <= 0.0 || it.isNaN() || it.isInfinite()) 1.0 else it }
            val notes = obj.optString("notes").trim().take(240)

            parsed.add(
                ScannedStockItem(
                    id = "stock_${System.currentTimeMillis()}_${i}_${resolvedName.hashCode()}",
                    matchedIngredientId = rawMatchId,
                    productName = resolvedName,
                    brand = resolvedBrand,
                    category = resolvedCat,
                    packageQuantity = pkgQty,
                    packageUnit = pkgUnit,
                    unitsCount = unitsCount,
                    minStockAlert = matchedIng?.minStockAlert?.takeIf { it > 0.0 },
                    notes = notes,
                    selected = true
                )
            )
        }
        return parsed
    }

    suspend fun parseRecipeDraft(
        recipeText: String,
        recipeImage: Bitmap?,
        catalogIngredients: List<CloudIngredient>,
        productCategories: List<String>,
        ingredientCategories: List<String>
    ): ParsedRecipeDraft {
        val allowedProdCats = productCategories.ifEmpty { listOf("Brigadeiros", "Bolos") }
        val allowedIngCats = ingredientCategories.ifEmpty { listOf("Outros") }
        val catalogLines = if (catalogIngredients.isEmpty()) {
            "Catálogo atual vazio."
        } else {
            catalogIngredients.take(120).joinToString("\n") { ing ->
                "- id=\"${ing.id}\" | nome=\"${ing.name}\" | emb=${PricingCalculator.formatQuantity(ing.packageQuantity)} ${ing.packageUnit} | preco=${PricingCalculator.formatBrl(ing.packagePrice)}"
            }
        }

        val prompt = content {
            if (recipeImage != null) {
                image(recipeImage)
            }
            text(
                buildString {
                    appendLine("Converta a receita abaixo em uma ficha técnica completa para o PrecificaDoce.")
                    appendLine("Categorias de produto disponíveis: ${allowedProdCats.joinToString(", ")}.")
                    appendLine("Categorias de insumo disponíveis: ${allowedIngCats.joinToString(", ")}.")
                    appendLine()
                    appendLine("Catálogo de insumos já cadastrados:")
                    appendLine(catalogLines)
                    if (recipeText.isNotBlank()) {
                        appendLine()
                        appendLine("Texto da receita:")
                        appendLine(recipeText.trim())
                    }
                }
            )
        }

        val jsonString = runWithFallback(primaryRecipeModel, fallbackRecipeModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            error("A IA retornou uma resposta vazia ao montar a ficha técnica.")
        }

        val root = JSONObject(jsonString)
        val rawCat = root.optString("category").trim()
        val resolvedProdCat = allowedProdCats.firstOrNull { it.equals(rawCat, ignoreCase = true) }
            ?: allowedProdCats.first()

        val catalogById = catalogIngredients.associateBy { it.id }
        val array = root.optJSONArray("ingredients")
        val items = mutableListOf<ParsedRecipeIngredientDraft>()
        if (array != null) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val suggestedName = obj.optString("suggestedName").trim()
                if (suggestedName.isBlank()) continue

                val rawMatchedId = obj.optString("matchedIngredientId").trim()
                    .takeIf { it.isNotBlank() && it != "null" }
                val matched = rawMatchedId?.let { catalogById[it] }
                    ?: catalogIngredients.firstOrNull {
                        it.name.equals(suggestedName, ignoreCase = true)
                    }

                val section = RecipeSection.fromCode(obj.optString("section", "GERAL"))
                val qtyUsed = obj.optDouble("quantityUsed", 100.0).let { if (it <= 0.0 || it.isNaN()) 100.0 else it }
                var unitUsed = MeasurementUnit.fromSymbol(obj.optString("unitUsed", "g"))

                if (matched != null) {
                    val packUnit = MeasurementUnit.fromSymbol(matched.packageUnit)
                    if (!unitUsed.isCompatibleWith(packUnit)) {
                        unitUsed = when (packUnit) {
                            MeasurementUnit.KILOGRAMS -> MeasurementUnit.GRAMS
                            MeasurementUnit.LITERS -> MeasurementUnit.MILLILITERS
                            else -> packUnit
                        }
                    }
                }

                val rawIngCat = obj.optString("suggestedCategory").trim()
                val resolvedIngCat = allowedIngCats.firstOrNull { it.equals(rawIngCat, ignoreCase = true) }
                    ?: allowedIngCats.last()

                val estPackUnit = MeasurementUnit.fromSymbol(obj.optString("estimatedPackageUnit", unitUsed.symbol))
                val estPackQty = obj.optDouble("estimatedPackageQuantity", 1000.0)
                    .let { if (it <= 0.0 || it.isNaN()) 100.0 else it }
                val estPackPrice = obj.optDouble("estimatedPackagePrice", 10.0)
                    .let { if (it <= 0.0 || it.isNaN()) 10.0 else it }

                items.add(
                    ParsedRecipeIngredientDraft(
                        id = "draft_ai_${i}_${suggestedName.hashCode()}",
                        matchedIngredientId = matched?.id,
                        suggestedName = matched?.name ?: suggestedName,
                        suggestedCategory = matched?.category ?: resolvedIngCat,
                        section = section,
                        quantityUsed = qtyUsed,
                        unitUsed = unitUsed,
                        estimatedPackageQuantity = matched?.packageQuantity ?: estPackQty,
                        estimatedPackageUnit = matched?.let { MeasurementUnit.fromSymbol(it.packageUnit) } ?: estPackUnit,
                        estimatedPackagePrice = matched?.packagePrice ?: estPackPrice,
                        include = true
                    )
                )
            }
        }

        val ovenMinutes = root.optInt("ovenMinutes", 0).coerceAtLeast(0)
        val stoveMinutes = root.optInt("stoveMinutes", 0).coerceAtLeast(0)
        val mode = GasUsageMode.fromCode(root.optString("gasUsageMode", "OVEN"))

        return ParsedRecipeDraft(
            productName = root.optString("productName").trim().ifBlank { "Novo Produto" },
            category = resolvedProdCat,
            yieldQuantity = root.optDouble("yieldQuantity", 1.0).coerceAtLeast(1.0),
            yieldUnit = root.optString("yieldUnit", "unidades").trim().ifBlank { "unidades" },
            prepTimeMinutes = root.optInt("prepTimeMinutes", 40).coerceAtLeast(0),
            gasUsageMode = mode,
            ovenMinutes = ovenMinutes,
            ovenTempCelsius = root.optInt("ovenTempCelsius", 180).coerceIn(100, 320),
            stoveMinutes = stoveMinutes,
            notes = root.optString("notes").trim(),
            ingredients = items
        )
    }

    suspend fun streamAdvisorReply(
        history: List<AdvisorChatMessage>,
        userQuestion: String,
        settings: BusinessSettings,
        recipes: List<PricedRecipe>,
        quotes: List<PricedQuote>,
        onPartial: (String) -> Unit
    ): String {
        val contextSummary = buildBusinessContextPrompt(settings, recipes, quotes)
        val sdkHistory = mutableListOf<Content>(
            content("user") { text("Contexto atual da minha confeitaria:\n$contextSummary") },
            content("model") { text("Entendido! Já estou com os custos, margens e fichas técnicas da sua confeitaria em mãos. Como posso ajudar?") }
        )
        history.takeLast(8).forEach { msg ->
            if (msg.text.isNotBlank()) {
                sdkHistory.add(
                    content(if (msg.isUser) "user" else "model") {
                        text(msg.text)
                    }
                )
            }
        }

        val fullText = runWithFallback(primaryAdvisorModel, fallbackAdvisorModel) { model ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userQuestion).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (fullText.isBlank()) {
            error("A IA retornou uma resposta vazia.")
        }
        return fullText
    }

    suspend fun streamWhatsAppQuoteMessage(
        pricedQuote: PricedQuote,
        businessName: String,
        tone: String,
        onPartial: (String) -> Unit
    ): String {
        val q = pricedQuote.quote
        val depositAmount = pricedQuote.totalPrice * 0.5
        val depositFormatted = PricingCalculator.formatBrl(depositAmount)
        val prompt = buildString {
            appendLine("Escreva uma mensagem de orçamento pronta para enviar no WhatsApp.")
            appendLine("Tom desejado: $tone.")
            appendLine("Confeitaria: ${businessName.ifBlank { "Nossa Confeitaria" }}")
            appendLine("Cliente: ${q.customerName}")
            if (q.eventDateText.isNotBlank()) {
                appendLine("Data/Hora da entrega: ${q.eventDateText}")
            }
            appendLine("Itens do pedido:")
            pricedQuote.items.forEach { item ->
                val lineTotal = item.unitPrice * item.quantity
                appendLine("- ${item.quantity}x ${item.itemName}: ${PricingCalculator.formatBrl(item.unitPrice)}/un (Total ${PricingCalculator.formatBrl(lineTotal)})")
            }
            appendLine("Subtotal: ${PricingCalculator.formatBrl(pricedQuote.subtotalPrice)}")
            if (q.deliveryFee > 0.0) {
                appendLine("Taxa de entrega: ${PricingCalculator.formatBrl(q.deliveryFee)}")
            }
            if (q.discountAmount > 0.0) {
                appendLine("Desconto especial: -${PricingCalculator.formatBrl(q.discountAmount)}")
            }
            appendLine("Valor total para o cliente: ${PricingCalculator.formatBrl(pricedQuote.totalPrice)}")
            appendLine("Entrada de 50% para confirmação do pedido: $depositFormatted")
            if (q.notes.isNotBlank()) {
                appendLine("Observações: ${q.notes}")
            }
            appendLine("Encerre a mensagem obrigatoriamente informando que, para confirmar o orçamento, é necessário dar uma entrada de 50% ($depositFormatted) pelo número abaixo:")
            appendLine("Pix: 45836117000148")
            appendLine("Alexsandro dos Santos Silva")
            appendLine("NuBank")
        }

        val fullText = runWithFallback(primaryQuoteModel, fallbackQuoteModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (fullText.isBlank()) {
            error("A IA não gerou texto para o orçamento.")
        }
        val normalized = fullText.replace("**", "*").trim()
        return if (normalized.contains("45836117000148")) {
            normalized
        } else {
            buildString {
                append(normalized)
                appendLine()
                appendLine()
                appendLine("Para confirmar o orçamento, é necessária uma entrada de 50% ($depositFormatted) através do Pix:")
                appendLine("Pix: 45836117000148")
                appendLine("Alexsandro dos Santos Silva")
                append("NuBank")
            }
        }
    }

    private fun buildBusinessContextPrompt(
        settings: BusinessSettings,
        recipes: List<PricedRecipe>,
        quotes: List<PricedQuote>
    ): String {
        return buildString {
            appendLine("Negócio: ${settings.businessName}")
            appendLine("Hora de produção: ${PricingCalculator.formatBrl(settings.hourlyRate)}/h")
            appendLine("Botijão: ${settings.gasCylinderType.label} a ${PricingCalculator.formatBrl(settings.gasCylinderPrice)}")
            appendLine("Padrões: Indiretos ${PricingCalculator.formatPercent(settings.defaultOverheadPercent)}, Markup ${PricingCalculator.formatPercent(settings.defaultProfitMarkupPercent)}, Taxa cartão ${PricingCalculator.formatPercent(settings.defaultCardFeePercent)}")
            appendLine("Total de produtos: ${recipes.size} | Orçamentos salvos: ${quotes.size}")
            if (recipes.isNotEmpty()) {
                appendLine("Produtos cadastrados:")
                recipes.take(30).forEach { pr ->
                    val b = pr.breakdown
                    appendLine(
                        "- ${pr.recipe.name} (${pr.recipe.category}): rend=${PricingCalculator.formatYieldDisplay(b.yieldQuantity, b.yieldUnit)}, " +
                            "custoUn=${PricingCalculator.formatBrl(b.unitCost)}, vendaUn=${PricingCalculator.formatBrl(b.suggestedUnitPrice)}, " +
                            "lucroUn=${PricingCalculator.formatBrl(b.profitPerUnit)}, margemReal=${PricingCalculator.formatPercent(b.realMarginOnSalePercent)}, " +
                            "insumos=${PricingCalculator.formatBrl(b.ingredientsCost)}, gas=${PricingCalculator.formatBrl(b.gasCost)}, " +
                            "maoObra=${PricingCalculator.formatBrl(b.laborCost)}, taxa=${PricingCalculator.formatPercent(pr.recipe.cardFeePercent)}, " +
                            "perda=${PricingCalculator.formatPercent(b.wastePercent)}"
                    )
                }
            }
        }
    }

    suspend fun calculateNutritionLabel(
        pricedRecipe: PricedRecipe,
        allRecipes: List<PricedRecipe>
    ): NutritionLabelData {
        val recipeById = allRecipes.associateBy { it.recipe.id }
        val r = pricedRecipe.recipe
        val b = pricedRecipe.breakdown

        val ingredientsSummary = buildString {
            pricedRecipe.lines.forEach { line ->
                val secLabel = line.section.label
                if (line.isProduct && !line.subRecipeId.isNullOrBlank()) {
                    val sub = recipeById[line.subRecipeId]
                    val subNote = sub?.lines?.joinToString(", ") {
                        "${it.name} ${PricingCalculator.formatQuantity(it.quantityUsed)} ${it.unitUsed.symbol}"
                    }
                    appendLine("- [$secLabel] Sub-receita '${line.name}': ${PricingCalculator.formatQuantity(line.quantityUsed)} ${line.unitUsed.symbol}" +
                        if (!subNote.isNullOrBlank()) " (composta por: $subNote)" else "")
                } else {
                    appendLine("- [$secLabel] ${line.name}: ${PricingCalculator.formatQuantity(line.quantityUsed)} ${line.unitUsed.symbol}")
                }
            }
        }

        val prompt = buildString {
            appendLine("Calcule a Tabela Nutricional brasileira (RDC 429/2020 e IN 75/2020) para o produto abaixo:")
            appendLine("Produto: ${r.name}")
            appendLine("Categoria: ${r.category}")
            appendLine("Rendimento cadastrado: ${PricingCalculator.formatYieldDisplay(b.yieldQuantity, b.yieldUnit)}")
            if (r.notes.isNotBlank()) {
                appendLine("Observações/preparo: ${r.notes.take(400)}")
            }
            appendLine("Ingredientes da ficha técnica:")
            append(ingredientsSummary.ifBlank { "- (nenhum ingrediente listado; estime apenas se impossível, caso contrário retorne zeros)" })
            appendLine("Calcule por 100g (ou 100ml se for bebida/líquido) e sugira a porção oficial ANVISA, medida caseira, ingredientes em ordem decrescente, alergênicos, glúten, lactose e conservação.")
        }

        val jsonString = runWithFallback(primaryNutritionModel, fallbackNutritionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            error("A IA retornou uma resposta vazia ao calcular a tabela nutricional.")
        }

        val obj = JSONObject(jsonString)
        val isLiquid = obj.optBoolean("isLiquid", false)
        val servingSize = obj.optDouble("servingSize", 60.0).let { if (it <= 0.0 || it.isNaN()) 60.0 else it }
        val servingsPerPkg = obj.optDouble("servingsPerPackage", b.yieldQuantity.coerceAtLeast(1.0))
            .let { if (it <= 0.0 || it.isNaN()) 1.0 else it }
        val household = obj.optString("householdMeasure", "1 unidade").trim().ifBlank { "1 unidade" }

        val totalFats = obj.optDouble("totalFatsG100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0
        val satFats = (obj.optDouble("saturatedFatsG100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0)
            .coerceAtMost(totalFats.coerceAtLeast(0.0))
        val transFats = (obj.optDouble("transFatsG100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0)
            .coerceAtMost((totalFats - satFats).coerceAtLeast(0.0))
        val carbs = obj.optDouble("carbsG100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0
        val totalSugars = (obj.optDouble("totalSugarsG100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0)
            .coerceAtMost(carbs.coerceAtLeast(0.0))
        val addedSugars = (obj.optDouble("addedSugarsG100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0)
            .coerceAtMost(totalSugars.coerceAtLeast(0.0))

        return NutritionLabelData(
            productName = r.name,
            isLiquid = isLiquid,
            servingsPerPackage = servingsPerPkg,
            servingSize = servingSize,
            householdMeasure = household,
            energyKcal100 = obj.optDouble("energyKcal100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0,
            carbsG100 = carbs,
            totalSugarsG100 = totalSugars,
            addedSugarsG100 = addedSugars,
            proteinsG100 = obj.optDouble("proteinsG100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0,
            totalFatsG100 = totalFats,
            saturatedFatsG100 = satFats,
            transFatsG100 = transFats,
            fiberG100 = obj.optDouble("fiberG100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0,
            sodiumMg100 = obj.optDouble("sodiumMg100", 0.0).coerceAtLeast(0.0).takeIf { !it.isNaN() } ?: 0.0,
            ingredientsList = obj.optString("ingredientsList", "").trim(),
            allergensText = obj.optString("allergensText", "").trim(),
            containsGluten = obj.optBoolean("containsGluten", false),
            containsLactose = obj.optBoolean("containsLactose", false),
            storageNote = obj.optString("storageNote", "Manter em local fresco e seco")
                .trim()
                .ifBlank { "Manter em local fresco e seco" }
                .take(70)
        )
    }
}
