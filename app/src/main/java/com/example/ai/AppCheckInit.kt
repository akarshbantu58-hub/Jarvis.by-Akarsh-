package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private val appCheckInstalled = AtomicBoolean(false)
private val debugTokenApplied = AtomicBoolean(false)

/**
 * Guarantees Default FirebaseApp is initialized in this process using the generated
 * google-services.json string resources (never hardcoded secrets).
 */
@Synchronized
fun ensureFirebaseAppInitialized(context: Context): Boolean {
    val appContext = context.applicationContext ?: context
    return try {
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            return true
        }
        val autoInit = runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
        if (autoInit != null || FirebaseApp.getApps(appContext).isNotEmpty()) {
            Log.d(TAG, "FirebaseApp initialized via default resource provider.")
            return true
        }

        // Fallback: explicitly construct FirebaseOptions from google-services generated string resources.
        fun strRes(name: String): String {
            val id = appContext.resources.getIdentifier(name, "string", appContext.packageName)
            return if (id != 0) appContext.getString(id).trim() else ""
        }

        val appId = strRes("google_app_id")
        val apiKey = strRes("google_api_key")
        val projectId = strRes("project_id")
        val senderId = strRes("gcm_defaultSenderId")
        val storageBucket = strRes("google_storage_bucket")

        if (appId.isBlank() || apiKey.isBlank() || projectId.isBlank()) {
            Log.e(
                TAG,
                "Firebase resource values missing (appId=${appId.isNotBlank()}, apiKey=${apiKey.isNotBlank()}, projectId=${projectId.isNotBlank()})."
            )
            return false
        }

        val optionsBuilder = FirebaseOptions.Builder()
            .setApplicationId(appId)
            .setApiKey(apiKey)
            .setProjectId(projectId)
        if (senderId.isNotBlank()) optionsBuilder.setGcmSenderId(senderId)
        if (storageBucket.isNotBlank()) optionsBuilder.setStorageBucket(storageBucket)

        val initialized = FirebaseApp.initializeApp(appContext, optionsBuilder.build())
        val ok = initialized != null || FirebaseApp.getApps(appContext).isNotEmpty()
        Log.d(TAG, "FirebaseApp fallback initialization result: $ok (project=$projectId)")
        ok
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize FirebaseApp", e)
        false
    }
}

/**
 * Configures Firebase App Check before any UI, ViewModel, or Firebase call.
 * Safe and idempotent to call from Application.onCreate(), MainActivity.onCreate(),
 * and SiriInvocationActivity.onCreate().
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    val appContext = context.applicationContext ?: context
    try {
        if (!ensureFirebaseAppInitialized(appContext)) {
            Log.e(TAG, "Skipping App Check setup because FirebaseApp failed to initialize.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty() && debugTokenApplied.compareAndSet(false, true)) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = appContext.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit ensures secret is stored before provider reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else if (debugToken.isNullOrEmpty()) {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            if (appCheckInstalled.compareAndSet(false, true)) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }
        } else if (appCheckInstalled.compareAndSet(false, true)) {
            val resId = appContext.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", appContext.packageName)
            if (resId != 0) {
                val siteKey = appContext.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                    appCheckInstalled.set(false)
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
                appCheckInstalled.set(false)
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
