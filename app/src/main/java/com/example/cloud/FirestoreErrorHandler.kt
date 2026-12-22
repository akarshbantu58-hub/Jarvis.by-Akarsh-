package com.example.cloud

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE,
}

object FirestoreErrorHandler {
    private const val TAG = "JarvisFirestoreError"

    fun buildStructuredErrorJson(
        error: Exception,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth?
    ): String {
        val user = runCatching { auth?.currentUser }.getOrNull()
        val providerArray = JSONArray()
        user?.providerData?.forEach { profile ->
            providerArray.put(
                JSONObject()
                    .put("providerId", profile.providerId)
                    .put("email", profile.email)
            )
        }
        val authInfo = JSONObject()
            .put("userId", user?.uid)
            .put("emailVerified", user?.isEmailVerified ?: false)
            .put("providerInfo", providerArray)
        return JSONObject()
            .put("error", error.message ?: error.javaClass.simpleName)
            .put("operationType", operationType.name.lowercase())
            .put("path", path ?: "")
            .put("code", (error as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN")
            .put("authInfo", authInfo)
            .toString()
    }

    fun handleFirestoreError(
        error: Exception,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth? = null
    ): String {
        val json = buildStructuredErrorJson(error, operationType, path, auth)
        Log.e(TAG, json)
        return userFriendlyMessage(error, operationType)
    }

    fun userFriendlyMessage(error: Exception, operationType: OperationType): String {
        val code = (error as? FirebaseFirestoreException)?.code
        return when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Access denied for cloud ${operationType.name.lowercase()}. Verify your signed-in account permissions."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Cloud service temporarily unavailable. Using cached local configuration."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Please sign in with Google to sync cloud updates."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "No published cloud configuration found yet. Using safe defaults."
            else -> error.message?.take(140) ?: "Cloud sync error."
        }
    }
}
