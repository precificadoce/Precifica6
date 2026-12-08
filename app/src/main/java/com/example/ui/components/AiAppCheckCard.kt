package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.activateManualDebugToken
import com.example.data.ai.getAppCheckStatus
import com.example.data.ai.resetToAutoAppCheck
import com.example.data.ai.verifyAppCheckTokenNow
import com.example.util.MediaAndPrintHelper
import kotlinx.coroutines.launch

@Composable
fun AiAppCheckCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(getAppCheckStatus(context)) }
    var tokenInput by remember(status.deviceDebugToken) { mutableStateOf(status.deviceDebugToken) }
    var isTesting by remember { mutableStateOf(false) }
    var testFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    if (status.isIntentDebugMode) return

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_appcheck_card")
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
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Verificação da IA (App Check)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Modo atual: ${status.modeLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(
                text = "Se o Consultor IA acusar erro 403 (App attestation failed) usando o APK de teste fora da Play Store, copie o token abaixo, cadastre no Firebase Console (App Check > Gerenciar tokens de depuração) e toque em Ativar Token.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text("Token de depuração deste aparelho") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_debug_token_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        MediaAndPrintHelper.copyToClipboard(
                            context = context,
                            label = "Token App Check",
                            text = tokenInput.trim().ifBlank { status.deviceDebugToken }
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_copy_debug_token_btn")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copiar Token")
                }

                Button(
                    onClick = {
                        status = activateManualDebugToken(context, tokenInput)
                        tokenInput = status.deviceDebugToken
                        testFeedback = null
                        isTesting = true
                        scope.launch {
                            val result = verifyAppCheckTokenNow(forceRefresh = true)
                            isTesting = false
                            testFeedback = result.fold(
                                onSuccess = { true to "Verificado com sucesso! A IA já está liberada neste aparelho." },
                                onFailure = { err ->
                                    false to "Token salvo, mas ainda recusado (${err.localizedMessage ?: "verifique se foi salvo no Firebase Console"})."
                                }
                            )
                        }
                    },
                    enabled = !isTesting && tokenInput.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_activate_debug_token_btn")
                ) {
                    Text("Ativar Token")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        testFeedback = null
                        isTesting = true
                        scope.launch {
                            val result = verifyAppCheckTokenNow(forceRefresh = true)
                            isTesting = false
                            testFeedback = result.fold(
                                onSuccess = { true to "Conexão aprovada! A IA está funcionando normalmente." },
                                onFailure = { err ->
                                    false to "Recusado: ${err.localizedMessage ?: "falha na verificação"}"
                                }
                            )
                        }
                    },
                    enabled = !isTesting,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_test_appcheck_btn")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Testando...")
                    } else {
                        Text("Testar Verificação IA")
                    }
                }

                if (status.isManualDebugMode) {
                    TextButton(
                        onClick = {
                            status = resetToAutoAppCheck(context)
                            testFeedback = null
                        },
                        enabled = !isTesting,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Automático")
                    }
                }
            }

            testFeedback?.let { (ok, message) ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (ok) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}
