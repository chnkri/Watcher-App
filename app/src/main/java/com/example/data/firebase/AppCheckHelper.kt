package com.example.data.firebase

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "AppCheckInit"

// App Check contract keys. These strings are defined by the Firebase SDK and
// the runtime harness, so do not rename them.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val DEBUG_TOKEN_INJECTED_KEY = "watcher_debug_token_injected"
private const val CI_DEBUG_TOKEN_RES = "ci_appcheck_debug_token"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private val appCheckInstalled = AtomicBoolean(false)
@Volatile
private var installedRecaptchaSiteKey: String? = null

private fun isRunningOnEmulatorOrTest(): Boolean {
    val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
    val model = Build.MODEL.orEmpty().lowercase()
    val product = Build.PRODUCT.orEmpty().lowercase()
    val hardware = Build.HARDWARE.orEmpty().lowercase()
    return "robolectric" in fingerprint ||
        "generic" in fingerprint ||
        "emulator" in fingerprint ||
        "emulator" in model ||
        "android sdk built for" in model ||
        "sdk_gphone" in product ||
        "ranchu" in hardware ||
        "goldfish" in hardware
}

@SuppressLint("DiscouragedApi")
private fun installRecaptchaAppCheck(context: Context): Boolean {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) {
        Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        return false
    }
    val siteKey = context.getString(resId)
    if (siteKey.isBlank()) {
        Log.e(TAG, "recaptcha_site_key resource string is blank.")
        return false
    }
    installedRecaptchaSiteKey = siteKey
    val appCheck = FirebaseAppCheck.getInstance()
    appCheck.installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
    )
    appCheck.setTokenAutoRefreshEnabled(true)
    appCheckInstalled.set(true)
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
    return true
}

@SuppressLint("DiscouragedApi")
private fun resolveCiDebugToken(context: Context): String? =
    runCatching {
        val resId = context.resources.getIdentifier(
            CI_DEBUG_TOKEN_RES,
            "string",
            context.packageName
        )
        if (resId != 0) context.getString(resId) else null
    }
        .getOrNull()
        ?.trim()
        ?.takeIf { it.isNotBlank() }

@SuppressLint("ApplySharedPref", "DiscouragedApi")
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Ensure FirebaseApp is initialized
        if (FirebaseApp.getApps(context).isEmpty()) {
            val initialized = FirebaseApp.initializeApp(context)
            if (initialized == null) {
                Log.w(TAG, "FirebaseApp is not configured in this build; skipping App Check setup.")
                return
            }
        }

        val intentDebugToken = if (BuildConfig.DEBUG) {
            intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        // Avoid reinstalling the App Check provider on Activity recreation (rotation/resume)
        // unless a fresh harness debug token was passed via Intent extra.
        if (appCheckInstalled.get() && intentDebugToken == null) {
            return
        }

        if (BuildConfig.DEBUG) {
            // 2. Debug: Read debug token from Intent extra (AI Studio harness) or optional CI build resource
            val effectiveDebugToken = intentDebugToken ?: resolveCiDebugToken(context)
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )

            if (!effectiveDebugToken.isNullOrEmpty()) {
                // CRITICAL: MUST use commit = true instead of apply() so the secret is written
                // synchronously before DebugAppCheckProviderFactory reads it.
                prefs.edit(commit = true) {
                    putString(DEBUG_SECRET_KEY, effectiveDebugToken)
                    putBoolean(DEBUG_TOKEN_INJECTED_KEY, true)
                }
                Log.d(TAG, "App Check debug secret configured successfully.")
                installedRecaptchaSiteKey = null
                val appCheck = FirebaseAppCheck.getInstance()
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                appCheck.setTokenAutoRefreshEnabled(true)
                appCheckInstalled.set(true)
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            } else {
                val hasInjectedDebugToken =
                    prefs.getBoolean(DEBUG_TOKEN_INJECTED_KEY, false) &&
                        !prefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
                if (hasInjectedDebugToken || isRunningOnEmulatorOrTest()) {
                    Log.w(TAG, "No debug token found in Intent extra; using DebugAppCheckProviderFactory.")
                    installedRecaptchaSiteKey = null
                    val appCheck = FirebaseAppCheck.getInstance()
                    appCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    appCheck.setTokenAutoRefreshEnabled(true)
                    appCheckInstalled.set(true)
                    Log.d(TAG, "DebugAppCheckProviderFactory installed.")
                } else {
                    // Physical device launched from home screen without an injected debug token:
                    // attest via reCAPTCHA Enterprise when configured.
                    if (!installRecaptchaAppCheck(context)) {
                        installedRecaptchaSiteKey = null
                        val appCheck = FirebaseAppCheck.getInstance()
                        appCheck.installAppCheckProviderFactory(
                            DebugAppCheckProviderFactory.getInstance()
                        )
                        appCheck.setTokenAutoRefreshEnabled(true)
                        appCheckInstalled.set(true)
                        Log.d(TAG, "DebugAppCheckProviderFactory installed as fallback.")
                    }
                }
            }
        } else {
            // 3. Release: Look up recaptcha_site_key safely without throwing Resources.NotFoundException
            installRecaptchaAppCheck(context)
        }
    } catch (e: Exception) {
        // Log explicitly to keep App Check attestation failures visible
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * Forces a fresh App Check token fetch (and re-initializes the reCAPTCHA Enterprise provider
 * once if its underlying client task had previously failed) so stale cached tokens or transient
 * attestation errors recover automatically before retrying a failed Firebase AI request.
 */
suspend fun refreshAppCheckTokenBestEffort(): Boolean {
    suspend fun awaitForcedToken(): Boolean = withTimeoutOrNull(8_000L) {
        suspendCancellableCoroutine { cont ->
            try {
                FirebaseAppCheck.getInstance()
                    .getAppCheckToken(/* forceRefresh = */ true)
                    .addOnSuccessListener {
                        if (cont.isActive) cont.resume(true)
                    }
                    .addOnFailureListener { err ->
                        Log.w(TAG, "Forced App Check token refresh failed", err)
                        if (cont.isActive) cont.resume(false)
                    }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to request App Check token refresh", e)
                if (cont.isActive) cont.resume(false)
            }
        }
    } ?: false

    if (awaitForcedToken()) {
        return true
    }

    val siteKey = installedRecaptchaSiteKey
    if (!siteKey.isNullOrBlank()) {
        runCatching {
            Log.w(TAG, "Reinitializing RecaptchaAppCheckProviderFactory after failed token refresh.")
            val appCheck = FirebaseAppCheck.getInstance()
            appCheck.installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            appCheck.setTokenAutoRefreshEnabled(true)
        }.onFailure { err ->
            Log.w(TAG, "Failed to reinitialize RecaptchaAppCheckProviderFactory", err)
        }
        return awaitForcedToken()
    }
    return false
}
