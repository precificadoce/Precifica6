package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import com.example.BuildConfig
import com.example.R
import com.example.data.preferences.BusinessSettings
import com.example.data.preferences.ThemeMode
import com.example.data.remote.CloudBakeryInvite
import com.example.domain.GasCylinderType
import com.example.domain.PricingCalculator
import com.example.ui.components.AiAppCheckCard
import com.example.ui.components.GAS_CONSUMPTION_PRESETS_180
import com.example.ui.components.ManageCategoriesDialog
import com.example.ui.components.OVEN_TEMP_PRESETS
import com.example.util.MediaAndPrintHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: BusinessSettings,
    userEmail: String? = null,
    userName: String? = null,
    isViewingSharedBakery: Boolean = false,
    activeSharedInvite: CloudBakeryInvite? = null,
    activeBakeryOwnerId: String = "",
    outgoingInvites: List<CloudBakeryInvite> = emptyList(),
    incomingInvites: List<CloudBakeryInvite> = emptyList(),
    isSharingBusy: Boolean = false,
    onGrantSharedAccess: (String, () -> Unit) -> Unit = { _, _ -> },
    onRevokeSharedAccess: (CloudBakeryInvite) -> Unit = {},
    onAcceptSharedInvite: (CloudBakeryInvite) -> Unit = {},
    onSwitchToOwnBakery: () -> Unit = {},
    onLeaveSharedBakery: (CloudBakeryInvite) -> Unit = {},
    onSignOut: () -> Unit = {},
    onSaveSettings: (BusinessSettings) -> Unit,
    onAddProductCategory: (String) -> Unit,
    onRenameProductCategory: (String, String) -> Unit,
    onDeleteProductCategory: (String) -> Unit,
    onAddIngredientCategory: (String) -> Unit,
    onRenameIngredientCategory: (String, String) -> Unit,
    onDeleteIngredientCategory: (String) -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var showProductCategoriesDialog by remember { mutableStateOf(false) }
    var showIngredientCategoriesDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var inviteEmailText by remember { mutableStateOf("") }
    var inviteToRevoke by remember { mutableStateOf<CloudBakeryInvite?>(null) }
    var inviteToLeave by remember { mutableStateOf<CloudBakeryInvite?>(null) }
    val context = LocalContext.current
    val webAppUrl = stringResource(R.string.web_app_url)
    val webAppHost = stringResource(R.string.web_app_host)
    var businessName by remember(settings) { mutableStateOf(settings.businessName) }
    var hourlyRateText by remember(settings) { mutableStateOf(settings.hourlyRate.toString()) }
    var gasCylinderType by remember(settings) { mutableStateOf(settings.gasCylinderType) }
    var gasCylinderPriceText by remember(settings) { mutableStateOf(settings.gasCylinderPrice.toString()) }
    var gasGrams180Text by remember(settings) { mutableStateOf(settings.gasGramsPer30MinAt180.toInt().toString()) }
    var defaultOvenTempText by remember(settings) { mutableStateOf(settings.defaultOvenTempCelsius.toString()) }
    var overheadText by remember(settings) { mutableStateOf(settings.defaultOverheadPercent.toString()) }
    var markupText by remember(settings) { mutableStateOf(settings.defaultProfitMarkupPercent.toString()) }
    var feeText by remember(settings) { mutableStateOf(settings.defaultCardFeePercent.toString()) }
    var themeMode by remember(settings) { mutableStateOf(settings.themeMode) }

    var monthlyGoalText by remember { mutableStateOf("4000") }
    var daysPerMonthText by remember { mutableStateOf("22") }
    var hoursPerDayText by remember { mutableStateOf("8") }

    Scaffold(
        modifier = modifier.testTag("settings_screen"),
        topBar = {
            TopAppBar(
                title = { Text("Ajustes do Negócio") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Conta Google & Sincronização",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (!userName.isNullOrBlank() || !userEmail.isNullOrBlank()) {
                            Text(
                                text = listOfNotNull(
                                    userName?.takeIf { it.isNotBlank() },
                                    userEmail?.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = stringResource(R.string.cloud_sync_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        Button(
                            onClick = { MediaAndPrintHelper.openWebUrl(context, webAppUrl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_open_web_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Abrir no Chrome ($webAppHost)")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { MediaAndPrintHelper.copyToClipboard(context, "PrecificaDoce Web", webAppUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_copy_web_btn")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Copiar link")
                            }
                            OutlinedButton(
                                onClick = { MediaAndPrintHelper.shareWebLink(context, webAppUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_share_web_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Enviar")
                            }
                        }
                        OutlinedButton(
                            onClick = { showSignOutConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_sign_out_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Sair da conta Google")
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_quem_pode_acessar_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Group,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Quem pode acessar",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (isViewingSharedBakery) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Acessando: ${activeSharedInvite?.bakeryName ?: settings.businessName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "Confeitaria compartilhada por ${activeSharedInvite?.ownerName ?: activeSharedInvite?.ownerEmail ?: "outro usuário"}. Tudo o que você editar aqui atualiza para os dois.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Button(
                                        onClick = onSwitchToOwnBakery,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("quem_pode_acessar_back_own_btn")
                                    ) {
                                        Icon(Icons.Default.SwapHoriz, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Voltar para minha confeitaria")
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Autorize outros emails do Google (Gmail) para verem e editarem os mesmos insumos, produtos, orçamentos e ajustes da sua confeitaria.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = inviteEmailText,
                                onValueChange = { inviteEmailText = it },
                                label = { Text("Gmail da pessoa") },
                                placeholder = { Text("exemplo@gmail.com") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quem_pode_acessar_email_input")
                            )

                            Button(
                                onClick = {
                                    onGrantSharedAccess(inviteEmailText) {
                                        inviteEmailText = ""
                                    }
                                },
                                enabled = !isSharingBusy && inviteEmailText.trim().contains("@"),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("quem_pode_acessar_add_btn")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (isSharingBusy) "Salvando..." else "Liberar acesso")
                            }

                            if (outgoingInvites.isEmpty()) {
                                Text(
                                    text = "Nenhuma outra conta autorizada no momento.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                HorizontalDivider()
                                Text(
                                    text = "Pessoas com acesso (${outgoingInvites.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                outgoingInvites.forEach { invite ->
                                    val isAccepted = invite.status == CloudBakeryInvite.STATUS_ACCEPTED
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = invite.memberEmail,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (isAccepted) "Ativo • sincronizando" else "Aguardando 1º acesso no app",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isAccepted) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                            IconButton(
                                                onClick = { inviteToRevoke = invite },
                                                enabled = !isSharingBusy,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("quem_pode_acessar_remove_${invite.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Remover acesso de ${invite.memberEmail}",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (incomingInvites.isNotEmpty()) {
                            HorizontalDivider()
                            Text(
                                text = "Confeitarias compartilhadas com você",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            incomingInvites.forEach { invite ->
                                val isCurrent = activeBakeryOwnerId == invite.ownerUid
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = invite.bakeryName.ifBlank { "Confeitaria Compartilhada" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "De ${invite.ownerName} (${invite.ownerEmail})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isCurrent) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Em uso",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            OutlinedButton(
                                                onClick = { onAcceptSharedInvite(invite) },
                                                enabled = !isSharingBusy,
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("quem_pode_acessar_enter_${invite.id}")
                                            ) {
                                                Text("Acessar")
                                            }
                                        }
                                        IconButton(
                                            onClick = { inviteToLeave = invite },
                                            enabled = !isSharingBusy,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("quem_pode_acessar_leave_${invite.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Sair da confeitaria ${invite.bakeryName}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = businessName,
                    onValueChange = { businessName = it },
                    label = { Text("Nome da Confeitaria") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_business_name")
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Calculadora de Valor da Hora", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Descubra quanto cobrar pela sua mão de obra com base no salário mensal desejado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = monthlyGoalText,
                                onValueChange = { monthlyGoalText = it },
                                label = { Text("Meta (R$/mês)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = daysPerMonthText,
                                onValueChange = { daysPerMonthText = it.filter { c -> c.isDigit() } },
                                label = { Text("Dias") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.85f)
                            )
                            OutlinedTextField(
                                value = hoursPerDayText,
                                onValueChange = { hoursPerDayText = it.filter { c -> c.isDigit() } },
                                label = { Text("Hrs/dia") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.85f)
                            )
                        }
                        val goal = monthlyGoalText.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val days = (daysPerMonthText.toIntOrNull() ?: 1).coerceAtLeast(1)
                        val hrs = (hoursPerDayText.toIntOrNull() ?: 1).coerceAtLeast(1)
                        val computedRate = goal / (days * hrs)
                        OutlinedButton(
                            onClick = { hourlyRateText = String.format(java.util.Locale.US, "%.2f", computedRate) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("apply_hourly_rate_btn")
                        ) {
                            Text("Aplicar ${PricingCalculator.formatBrl(computedRate)} / hora")
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Padrões de Precificação", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = hourlyRateText,
                            onValueChange = { hourlyRateText = it },
                            label = { Text("Mão de obra (R$/h)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = overheadText,
                                onValueChange = { overheadText = it },
                                label = { Text("Indiretos (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = markupText,
                                onValueChange = { markupText = it },
                                label = { Text("Markup (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = feeText,
                                onValueChange = { feeText = it },
                                label = { Text("Taxa (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                val previewPrice = gasCylinderPriceText.replace(',', '.').toDoubleOrNull() ?: settings.gasCylinderPrice
                val previewGrams = gasGrams180Text.replace(',', '.').toDoubleOrNull() ?: settings.gasGramsPer30MinAt180
                val previewTemp = defaultOvenTempText.toIntOrNull()?.coerceIn(100, 320) ?: 180
                val preview30 = PricingCalculator.calculateGasConsumption(
                    cylinderPrice = previewPrice,
                    cylinderType = gasCylinderType,
                    ovenTempCelsius = previewTemp,
                    minutes = 30,
                    baseGramsPer30MinAt180 = previewGrams
                )
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Gás de Cozinha & Forno", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Tipo de botijão no mercado",
                            style = MaterialTheme.typography.labelMedium
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(GasCylinderType.entries) { type ->
                                FilterChip(
                                    selected = gasCylinderType == type,
                                    onClick = { gasCylinderType = type },
                                    label = { Text(type.label) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = gasCylinderPriceText,
                                onValueChange = { gasCylinderPriceText = it },
                                label = { Text("Valor do botijão (R$)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_gas_cylinder_price")
                            )
                            OutlinedTextField(
                                value = defaultOvenTempText,
                                onValueChange = { defaultOvenTempText = it.filter { c -> c.isDigit() }.take(3) },
                                label = { Text("Temp. padrão (°C)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(OVEN_TEMP_PRESETS) { preset ->
                                FilterChip(
                                    selected = previewTemp == preset,
                                    onClick = { defaultOvenTempText = preset.toString() },
                                    label = { Text("${preset}°C") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = gasGrams180Text,
                            onValueChange = { gasGrams180Text = it.filter { c -> c.isDigit() } },
                            label = { Text("Consumo a 180°C (g por 30 min)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GAS_CONSUMPTION_PRESETS_180.forEach { grams ->
                                FilterChip(
                                    selected = kotlin.math.abs(previewGrams - grams) < 1.0,
                                    onClick = { gasGrams180Text = grams.toInt().toString() },
                                    label = { Text("${grams.toInt()}g (ref. 180°C)") }
                                )
                            }
                        }
                        Text(
                            text = "Estimativa a ${previewTemp}°C: ${PricingCalculator.formatQuantity(preview30.gramsPer30Min)}g / 30 min = ${PricingCalculator.formatBrl(preview30.totalCost)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Categorias Personalizadas", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Adicione, renomeie ou remova categorias de produtos e insumos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showProductCategoriesDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_manage_product_cats_btn")
                            ) {
                                Text("Produtos (${settings.productCategories.size})")
                            }
                            OutlinedButton(
                                onClick = { showIngredientCategoriesDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_manage_ingredient_cats_btn")
                            ) {
                                Text("Insumos (${settings.ingredientCategories.size})")
                            }
                        }
                    }
                }
            }

            item {
                Text("Aparência do App", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { themeMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        onSaveSettings(
                            settings.copy(
                                businessName = businessName,
                                hourlyRate = hourlyRateText.replace(',', '.').toDoubleOrNull() ?: settings.hourlyRate,
                                gasCylinderType = gasCylinderType,
                                gasCylinderPrice = gasCylinderPriceText.replace(',', '.').toDoubleOrNull() ?: settings.gasCylinderPrice,
                                gasGramsPer30MinAt180 = gasGrams180Text.replace(',', '.').toDoubleOrNull() ?: settings.gasGramsPer30MinAt180,
                                defaultOvenTempCelsius = defaultOvenTempText.toIntOrNull()?.coerceIn(100, 320) ?: settings.defaultOvenTempCelsius,
                                defaultOverheadPercent = overheadText.replace(',', '.').toDoubleOrNull() ?: settings.defaultOverheadPercent,
                                defaultProfitMarkupPercent = markupText.replace(',', '.').toDoubleOrNull() ?: settings.defaultProfitMarkupPercent,
                                defaultCardFeePercent = feeText.replace(',', '.').toDoubleOrNull() ?: settings.defaultCardFeePercent,
                                themeMode = themeMode
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_save_btn")
                ) {
                    Text("Salvar Ajustes")
                }
            }

            if (BuildConfig.DEBUG) {
                item {
                    AiAppCheckCard()
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.cloud_sync_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sair da conta Google?") },
            text = {
                Text("Seus dados continuam salvos na nuvem. Você precisará entrar novamente para sincronizar receitas e orçamentos.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("settings_sign_out_confirm_btn")
                ) {
                    Text("Sair", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showProductCategoriesDialog) {
        ManageCategoriesDialog(
            title = "Categorias de Produtos",
            categories = settings.productCategories,
            onAddCategory = onAddProductCategory,
            onRenameCategory = onRenameProductCategory,
            onDeleteCategory = onDeleteProductCategory,
            onDismiss = { showProductCategoriesDialog = false }
        )
    }

    if (showIngredientCategoriesDialog) {
        ManageCategoriesDialog(
            title = "Categorias de Insumos",
            categories = settings.ingredientCategories,
            onAddCategory = onAddIngredientCategory,
            onRenameCategory = onRenameIngredientCategory,
            onDeleteCategory = onDeleteIngredientCategory,
            onDismiss = { showIngredientCategoriesDialog = false }
        )
    }

    inviteToRevoke?.let { invite ->
        AlertDialog(
            onDismissRequest = { inviteToRevoke = null },
            title = { Text("Remover acesso?") },
            text = {
                Text("${invite.memberEmail} perderá imediatamente o acesso aos dados da sua confeitaria.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRevokeSharedAccess(invite)
                        inviteToRevoke = null
                    },
                    modifier = Modifier.testTag("quem_pode_acessar_revoke_confirm_btn")
                ) {
                    Text("Remover", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { inviteToRevoke = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    inviteToLeave?.let { invite ->
        AlertDialog(
            onDismissRequest = { inviteToLeave = null },
            title = { Text("Sair da confeitaria compartilhada?") },
            text = {
                Text("Você deixará de acessar ${invite.bakeryName}. Seus próprios dados continuam na sua conta.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onLeaveSharedBakery(invite)
                        inviteToLeave = null
                    },
                    modifier = Modifier.testTag("quem_pode_acessar_leave_confirm_btn")
                ) {
                    Text("Sair", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { inviteToLeave = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
