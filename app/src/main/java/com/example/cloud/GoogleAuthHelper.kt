package com.example.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatusPill
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

object GoogleAuthHelper {
    private const val TAG = "JarvisGoogleAuth"

    fun resolveServerClientId(context: Context): String {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        return if (resId != 0) context.getString(resId).trim() else ""
    }

    suspend fun attemptAutoSignIn(
        context: Context,
        auth: FirebaseAuth = FirebaseAuth.getInstance()
    ): Result<FirebaseUser?> {
        auth.currentUser?.let { return Result.success(it) }
        val activity = context.findActivity() ?: return Result.success(null)
        val serverClientId = resolveServerClientId(context)
        if (serverClientId.isEmpty()) {
            return Result.success(null)
        }
        return try {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setServerClientId(serverClientId)
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val user = exchangeCredential(result.credential, auth)
            Result.success(user)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: GetCredentialCancellationException) {
            Result.success(null)
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Auto Google sign-in skipped: ${e.message}")
            Result.success(null)
        } catch (e: Exception) {
            Log.w(TAG, "Auto Google sign-in failed: ${e.message}")
            Result.success(null)
        }
    }

    suspend fun signInWithGoogle(
        context: Context,
        auth: FirebaseAuth = FirebaseAuth.getInstance()
    ): Result<FirebaseUser> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to locate active screen for Google Sign-In."))
        val serverClientId = resolveServerClientId(context)
        if (serverClientId.isEmpty()) {
            return Result.failure(
                IllegalStateException("Missing default_web_client_id. Check Firebase google-services.json configuration.")
            )
        }
        return try {
            val credentialManager = CredentialManager.create(context)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val user = exchangeCredential(result.credential, auth)
                ?: return Result.failure(IllegalStateException("Google Sign-In did not return a Firebase user."))
            Result.success(user)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: GetCredentialCancellationException) {
            Result.failure(IllegalStateException("Google Sign-In was cancelled."))
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Google Sign-In credential error", e)
            Result.failure(
                IllegalStateException(
                    "Google Sign-In failed (${e.type}). Confirm SHA-1/SHA-256 and Play Services are configured."
                )
            )
        } catch (e: GoogleIdTokenParsingException) {
            Result.failure(IllegalStateException("Invalid Google ID token received."))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Google Sign-In failed."))
        }
    }

    private suspend fun exchangeCredential(
        credential: androidx.credentials.Credential,
        auth: FirebaseAuth
    ): FirebaseUser? {
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            throw IllegalStateException("Unexpected credential type received from Credential Manager.")
        }
        val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
        return auth.signInWithCredential(firebaseCredential).await().user
    }

    suspend fun signOut(
        context: Context,
        auth: FirebaseAuth = FirebaseAuth.getInstance()
    ) = withContext(NonCancellable) {
        auth.signOut()
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }
}

@Composable
fun GoogleSignInCard(
    userState: CloudUserState?,
    isBusy: Boolean,
    statusText: String,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (userState != null) Icons.Default.CloudDone else Icons.Default.AccountCircle,
                        contentDescription = "Google account status",
                        tint = if (userState != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = if (userState != null) userState.displayName.ifBlank { "Google Account" } else "Cloud Sign-In Required",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = userState?.email ?: "Sign in with Google for live Firestore cloud updates",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    label = when {
                        userState?.isAdmin == true -> "Admin"
                        userState != null -> "Synced"
                        else -> "Signed Out"
                    },
                    color = if (userState != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            } else if (userState == null) {
                LiquidGlassButton(
                    text = "Sign in with Google",
                    onClick = onSignInClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("cloud_google_signin_button")
                )
            } else {
                LiquidGlassButton(
                    text = "Sign Out",
                    onClick = onSignOutClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("cloud_google_signout_button")
                )
            }
        }
    }
}
