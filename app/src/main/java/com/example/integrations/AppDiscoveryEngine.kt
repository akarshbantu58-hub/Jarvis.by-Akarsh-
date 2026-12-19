package com.example.integrations

import android.content.Context
import android.content.Intent

/**
 * Play-policy-compliant app discovery checking availability via targeted
 * PackageManager.getLaunchIntentForPackage / resolveActivity (no QUERY_ALL_PACKAGES).
 */
class AppDiscoveryEngine(private val context: Context) {
    private val pm get() = context.packageManager

    fun isInstalled(packageName: String): Boolean {
        return runCatching {
            pm.getLaunchIntentForPackage(packageName) != null
        }.getOrDefault(false)
    }

    fun getLaunchIntent(packageName: String): Intent? {
        return runCatching {
            pm.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }.getOrNull()
    }

    fun launchApp(packageName: String): Boolean {
        val intent = getLaunchIntent(packageName) ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun discoverInstalledCatalog(): Map<String, Boolean> {
        return UniversalAppRegistry.catalog.associate { it.id to isInstalled(it.packageName) }
    }
}
