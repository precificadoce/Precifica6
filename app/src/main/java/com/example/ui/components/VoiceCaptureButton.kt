package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Botão reutilizável de entrada por voz contínua (pt-BR).
 * Mantém a gravação ativa mesmo durante pausas na fala e só finaliza quando o usuário
 * toca explicitamente no botão "Parar" (com fallback para RecognizerIntent).
 */
@Composable
fun VoiceCaptureButton(
    idleLabel: String,
    listeningLabel: String = "Parar gravação",
    enabled: Boolean = true,
    testTag: String = "voice_capture_btn",
    onResultText: (String) -> Unit,
    onError: (String?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResultText)
    val currentOnError by rememberUpdatedState(onError)

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var userWantsRecording by remember { mutableStateOf(false) }
    var isAwaitingStopFlush by remember { mutableStateOf(false) }
    var partialText by remember { mutableStateOf("") }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var consecutiveSoftErrors by remember { mutableIntStateOf(0) }
    var restartRunnable by remember { mutableStateOf<Runnable?>(null) }
    var stopFlushRunnable by remember { mutableStateOf<Runnable?>(null) }

    val latestUserWantsRecording by rememberUpdatedState(userWantsRecording)
    val latestAwaitingStopFlush by rememberUpdatedState(isAwaitingStopFlush)
    val latestPartialText by rememberUpdatedState(partialText)

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        }
    }

    fun buildSpeechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        // Extended silence thresholds so natural pauses don't cut off dictation
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 10_000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 8_000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 20_000L)
    }

    fun cancelScheduledTasks() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
        stopFlushRunnable?.let { mainHandler.removeCallbacks(it) }
        stopFlushRunnable = null
    }

    val intentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()?.trim().orEmpty()
        if (spoken.isNotEmpty()) {
            currentOnError(null)
            currentOnResult(spoken)
        }
    }

    fun startIntentFallback() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale os itens em português")
        }
        val launched = runCatching { intentFallbackLauncher.launch(intent) }.isSuccess
        if (!launched) {
            currentOnError("Reconhecimento de voz não disponível neste aparelho. Você pode digitar no campo de texto.")
        }
    }

    fun scheduleRestart(delayMs: Long = 300L) {
        if (!latestUserWantsRecording) return
        val sr = recognizer ?: return
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (!latestUserWantsRecording) return@Runnable
            val started = runCatching {
                sr.startListening(buildSpeechIntent())
            }.isSuccess
            if (!started) {
                userWantsRecording = false
                partialText = ""
            }
        }
        restartRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    fun startContinuousListening() {
        val sr = recognizer
        if (sr == null) {
            startIntentFallback()
            return
        }
        cancelScheduledTasks()
        partialText = ""
        elapsedSeconds = 0
        consecutiveSoftErrors = 0
        isAwaitingStopFlush = false
        currentOnError(null)

        val started = runCatching {
            sr.startListening(buildSpeechIntent())
            userWantsRecording = true
        }.isSuccess
        if (!started) {
            userWantsRecording = false
            startIntentFallback()
        }
    }

    fun stopContinuousListening() {
        userWantsRecording = false
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null

        val pendingPartial = latestPartialText.trim()
        isAwaitingStopFlush = true
        runCatching { recognizer?.stopListening() }

        // Fallback flush if device does not invoke onResults after stopListening
        stopFlushRunnable?.let { mainHandler.removeCallbacks(it) }
        val flushTask = Runnable {
            if (latestAwaitingStopFlush) {
                isAwaitingStopFlush = false
                if (pendingPartial.isNotEmpty()) {
                    currentOnError(null)
                    currentOnResult(pendingPartial)
                }
                partialText = ""
            }
        }
        stopFlushRunnable = flushTask
        mainHandler.postDelayed(flushTask, 750L)
    }

    // Elapsed timer & 3-minute safety auto-stop
    LaunchedEffect(userWantsRecording) {
        if (!userWantsRecording) return@LaunchedEffect
        while (userWantsRecording) {
            delay(1_000L)
            elapsedSeconds += 1
            if (elapsedSeconds >= 180) {
                stopContinuousListening()
                break
            }
        }
    }

    // Also stop cleanly if the button gets disabled externally (e.g., AI request started)
    LaunchedEffect(enabled) {
        if (!enabled && userWantsRecording) {
            stopContinuousListening()
        }
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() {
                consecutiveSoftErrors = 0
            }

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                val awaitingFlush = latestAwaitingStopFlush
                if (awaitingFlush) {
                    val savedPartial = latestPartialText.trim()
                    stopFlushRunnable?.let { mainHandler.removeCallbacks(it) }
                    stopFlushRunnable = null
                    isAwaitingStopFlush = false
                    partialText = ""
                    if (savedPartial.isNotEmpty()) {
                        currentOnError(null)
                        currentOnResult(savedPartial)
                    }
                    return
                }

                // Keep listening seamlessly across natural pauses while user hasn't tapped Stop
                if (latestUserWantsRecording) {
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            partialText = ""
                            scheduleRestart(250L)
                            return
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> {
                            consecutiveSoftErrors += 1
                            if (consecutiveSoftErrors <= 3) {
                                scheduleRestart(550L)
                                return
                            }
                        }
                    }
                }

                userWantsRecording = false
                partialText = ""
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Erro ao capturar o áudio."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissão de microfone necessária."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Sem conexão para transcrever a voz."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Não entendi bem. Tente falar mais perto do microfone."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nenhuma fala detectada. Tente novamente."
                    else -> null
                }
                if (msg != null) currentOnError(msg)
            }

            override fun onResults(results: Bundle?) {
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                val fallbackPartial = latestPartialText.trim()
                val textToEmit = spoken.ifEmpty { if (latestAwaitingStopFlush) fallbackPartial else "" }

                stopFlushRunnable?.let { mainHandler.removeCallbacks(it) }
                stopFlushRunnable = null
                isAwaitingStopFlush = false
                partialText = ""
                consecutiveSoftErrors = 0

                if (textToEmit.isNotEmpty()) {
                    currentOnError(null)
                    currentOnResult(textToEmit)
                }

                // Auto-restart for continuous dictation until the user taps Stop
                if (latestUserWantsRecording) {
                    scheduleRestart(300L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    partialText = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        onDispose {
            cancelScheduledTasks()
            runCatching {
                recognizer?.stopListening()
                recognizer?.destroy()
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startContinuousListening()
        } else {
            currentOnError("Permissão de microfone negada. Você pode digitar no campo de texto.")
        }
    }

    val formattedTimer = remember(elapsedSeconds) {
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (userWantsRecording) {
            val pulse = rememberInfiniteTransition(label = "voice_pulse")
            val dotAlpha by pulse.animateFloat(
                initialValue = 1f,
                targetValue = 0.25f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 650),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_alpha"
            )

            Button(
                onClick = { stopContinuousListening() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("${testTag}_stop")
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .alpha(dotAlpha)
                        .background(MaterialTheme.colorScheme.onError, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = "Parar gravação",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$listeningLabel ($formattedTimer)",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "Pode falar com calma e pausar — a gravação só para quando você tocar em Parar.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            FilledTonalButton(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        startContinuousListening()
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Falar pelo microfone",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = idleLabel,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (userWantsRecording && partialText.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = partialText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}
