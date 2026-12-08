package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProvider
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.AppCheckToken
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.debug.InternalDebugSecretProvider
import com.google.firebase.appcheck.debug.internal.DebugAppCheckProvider
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.internal.RecaptchaAppCheckProvider
import com.google.firebase.inject.Provider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val INIT_TRACKER_PREFS = "com.example.ai.appcheck_tracker"
private const val KEY_HAS_INTENT_DEBUG_TOKEN = "has_intent_debug_token"
private const val KEY_MANUAL_DEBUG_ENABLED = "manual_debug_enabled"
private const val KEY_MANUAL_DEBUG_TOKEN = "manual_debug_token"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

data class AppCheckStatusInfo(
    val modeLabel: String,
    val isManualDebugMode: Boolean,
    val isIntentDebugMode: Boolean,
    val deviceDebugToken: String
)

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val siteKey = resolveRecaptchaSiteKey(context)

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val debugPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val trackerPrefs = context.getSharedPreferences(
                INIT_TRACKER_PREFS,
                Context.MODE_PRIVATE
            )

            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                // CRITICAL: MUST use commit() instead of apply() so the secret is written
                // synchronously before DebugAppCheckProviderFactory reads it.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                trackerPrefs.edit()
                    .putBoolean(KEY_HAS_INTENT_DEBUG_TOKEN, true)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "App Check debug secret configured from Intent; DebugAppCheckProviderFactory installed.")
            } else {
                val hasProvisionedDebugToken =
                    trackerPrefs.getBoolean(KEY_HAS_INTENT_DEBUG_TOKEN, false) &&
                        !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrEmpty()

                val manualDebugEnabled = trackerPrefs.getBoolean(KEY_MANUAL_DEBUG_ENABLED, false)
                val manualDebugToken = trackerPrefs.getString(KEY_MANUAL_DEBUG_TOKEN, null)?.trim()

                if (hasProvisionedDebugToken) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed with persisted Intent debug token.")
                } else if (manualDebugEnabled && !manualDebugToken.isNullOrBlank()) {
                    debugPrefs.edit()
                        .putString(DEBUG_SECRET_KEY, manualDebugToken)
                        .commit()
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        CustomSecretDebugAppCheckProviderFactory(manualDebugToken)
                    )
                    Log.d(TAG, "CustomSecretDebugAppCheckProviderFactory installed with device debug token.")
                } else if (!siteKey.isNullOrBlank()) {
                    // Sideloaded debug APK on a physical device has no Intent debug token:
                    // use resilient reCAPTCHA Enterprise so transient cold-start failures recover.
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        ResilientRecaptchaAppCheckProviderFactory(siteKey)
                    )
                    Log.d(TAG, "No Intent debug token; ResilientRecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.w(TAG, "No debug token and no recaptcha_site_key; falling back to DebugAppCheckProviderFactory.")
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                }
            }
        } else {
            if (!siteKey.isNullOrBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    ResilientRecaptchaAppCheckProviderFactory(siteKey)
                )
                Log.d(TAG, "ResilientRecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found or blank.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun getOrCreateDeviceDebugToken(context: Context): String {
    val trackerPrefs = context.getSharedPreferences(INIT_TRACKER_PREFS, Context.MODE_PRIVATE)
    val existing = trackerPrefs.getString(KEY_MANUAL_DEBUG_TOKEN, null)?.trim()
    if (!existing.isNullOrBlank()) {
        return existing
    }
    val generated = UUID.randomUUID().toString()
    trackerPrefs.edit()
        .putString(KEY_MANUAL_DEBUG_TOKEN, generated)
        .commit()
    return generated
}

fun getAppCheckStatus(context: Context): AppCheckStatusInfo {
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    val debugPrefs = context.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
    val trackerPrefs = context.getSharedPreferences(INIT_TRACKER_PREFS, Context.MODE_PRIVATE)

    val isIntentDebug = BuildConfig.DEBUG &&
        trackerPrefs.getBoolean(KEY_HAS_INTENT_DEBUG_TOKEN, false) &&
        !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrEmpty()
    val isManualDebug = BuildConfig.DEBUG &&
        !isIntentDebug &&
        trackerPrefs.getBoolean(KEY_MANUAL_DEBUG_ENABLED, false) &&
        !trackerPrefs.getString(KEY_MANUAL_DEBUG_TOKEN, null).isNullOrBlank()

    val token = getOrCreateDeviceDebugToken(context)
    val modeLabel = when {
        isIntentDebug -> "Debug (Emulador)"
        isManualDebug -> "Token de Depuração Ativo"
        else -> "reCAPTCHA Enterprise Automático"
    }
    return AppCheckStatusInfo(
        modeLabel = modeLabel,
        isManualDebugMode = isManualDebug,
        isIntentDebugMode = isIntentDebug,
        deviceDebugToken = token
    )
}

fun activateManualDebugToken(context: Context, token: String): AppCheckStatusInfo {
    val cleanToken = token.trim().ifBlank { getOrCreateDeviceDebugToken(context) }
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    val debugPrefs = context.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
    val trackerPrefs = context.getSharedPreferences(INIT_TRACKER_PREFS, Context.MODE_PRIVATE)

    trackerPrefs.edit()
        .putString(KEY_MANUAL_DEBUG_TOKEN, cleanToken)
        .putBoolean(KEY_MANUAL_DEBUG_ENABLED, true)
        .commit()
    debugPrefs.edit()
        .putString(DEBUG_SECRET_KEY, cleanToken)
        .commit()

    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        CustomSecretDebugAppCheckProviderFactory(cleanToken)
    )
    Log.d(TAG, "Activated manual device debug token.")
    return getAppCheckStatus(context)
}

fun resetToAutoAppCheck(context: Context): AppCheckStatusInfo {
    val trackerPrefs = context.getSharedPreferences(INIT_TRACKER_PREFS, Context.MODE_PRIVATE)
    trackerPrefs.edit()
        .putBoolean(KEY_MANUAL_DEBUG_ENABLED, false)
        .commit()
    configureAppCheck(context, null)
    return getAppCheckStatus(context)
}

suspend fun verifyAppCheckTokenNow(forceRefresh: Boolean = true): Result<String> {
    return try {
        val token = withTimeout(12_000L) {
            suspendCancellableCoroutine { cont ->
                FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result.token)
                    }
                    .addOnFailureListener { exc ->
                        if (cont.isActive) cont.resumeWithException(exc)
                    }
            }
        }
        if (token.isNotBlank()) {
            Result.success(token)
        } else {
            Result.failure(IllegalStateException("Token vazio retornado pelo App Check."))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private class CustomSecretDebugAppCheckProviderFactory(
    private val secret: String
) : AppCheckProviderFactory {
    private val liteExecutor = Executors.newSingleThreadExecutor()
    private val backgroundExecutor = Executors.newSingleThreadExecutor()
    private val blockingExecutor = Executors.newCachedThreadPool()

    override fun create(firebaseApp: FirebaseApp): AppCheckProvider {
        return DebugAppCheckProvider(
            firebaseApp,
            Provider { InternalDebugSecretProvider { secret } },
            liteExecutor,
            backgroundExecutor,
            blockingExecutor
        )
    }
}

private class ResilientRecaptchaAppCheckProviderFactory(
    private val siteKey: String
) : AppCheckProviderFactory {
    override fun create(firebaseApp: FirebaseApp): AppCheckProvider {
        return ResilientRecaptchaAppCheckProvider(firebaseApp, siteKey)
    }
}

private class ResilientRecaptchaAppCheckProvider(
    private val firebaseApp: FirebaseApp,
    private val siteKey: String
) : AppCheckProvider {
    private val liteExecutor = Executors.newSingleThreadExecutor()
    private val blockingExecutor = Executors.newCachedThreadPool()

    @Volatile
    private var delegate: AppCheckProvider =
        RecaptchaAppCheckProviderFactory.getInstance(siteKey).create(firebaseApp)

    private fun newFreshProvider(): RecaptchaAppCheckProvider {
        return RecaptchaAppCheckProvider(
            firebaseApp,
            siteKey,
            liteExecutor,
            blockingExecutor
        ).apply {
            initializeRecaptchaClient()
        }
    }

    private fun isNonRetryableBackendRejection(exc: Exception?): Boolean {
        val msg = exc?.message.orEmpty().lowercase()
        return "code: 400" in msg ||
            "code: 403" in msg ||
            "code: 404" in msg ||
            "app attestation failed" in msg
    }

    override fun getToken(): Task<AppCheckToken> {
        return delegate.getToken().continueWithTask(liteExecutor) { task ->
            if (task.isSuccessful || isNonRetryableBackendRejection(task.exception)) {
                task
            } else {
                Log.w(
                    TAG,
                    "reCAPTCHA App Check token fetch failed; recreating provider and retrying.",
                    task.exception
                )
                val fresh = newFreshProvider()
                delegate = fresh
                fresh.getToken()
            }
        }
    }

    override fun getLimitedUseToken(): Task<AppCheckToken> {
        return delegate.getLimitedUseToken().continueWithTask(liteExecutor) { task ->
            if (task.isSuccessful || isNonRetryableBackendRejection(task.exception)) {
                task
            } else {
                Log.w(
                    TAG,
                    "reCAPTCHA App Check limited-use token fetch failed; recreating provider and retrying.",
                    task.exception
                )
                val fresh = newFreshProvider()
                delegate = fresh
                fresh.getLimitedUseToken()
            }
        }
    }
}

private fun resolveRecaptchaSiteKey(context: Context): String? {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return context.getString(resId).takeIf { it.isNotBlank() }
}
