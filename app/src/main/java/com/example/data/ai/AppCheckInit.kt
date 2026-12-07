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
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.internal.RecaptchaAppCheckProvider
import java.util.concurrent.Executors

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val INIT_TRACKER_PREFS = "com.example.ai.appcheck_tracker"
private const val KEY_HAS_INTENT_DEBUG_TOKEN = "has_intent_debug_token"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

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

                if (hasProvisionedDebugToken) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    Log.d(TAG, "DebugAppCheckProviderFactory installed with persisted Intent debug token.")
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

    override fun getToken(): Task<AppCheckToken> {
        return delegate.getToken().continueWithTask(liteExecutor) { task ->
            if (task.isSuccessful) {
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
            if (task.isSuccessful) {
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
