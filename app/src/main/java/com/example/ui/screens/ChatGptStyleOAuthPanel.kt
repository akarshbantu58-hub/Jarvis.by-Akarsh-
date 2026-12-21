package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.integrations.AppIntegrationState
import com.example.oauth.AccountConnectionView
import com.example.oauth.OAuthConnectionStatus
import com.example.oauth.OAuthProviderConfig
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ChatGPT-style Connected App OAuth 2.0 modal panel.
 * Opens immediately when pressing "Connect" on any OAuth-capable provider or app.
 *
 * Strictly enforces real security:
 * - Zero fake logins or simulated tokens.
 * - Never collects user passwords or client_secret values.
 * - Opens official HTTPS provider authorization pages via Custom Tabs / browser.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatGptStyleOAuthPanel(
    view: AccountConnectionView,
    isConnecting: Boolean,
    initialClientId: String,
    initialBackendUrl: String,
    hasBackendConfigured: Boolean,
    onDismiss: () -> Unit,
    onStartOAuth: () -> Unit,
    onSaveConfigAndStartOAuth: (publicClientId: String, backendExchangeUrl: String?) -> Result<Unit>,
    onCancelOAuth: () -> Unit,
    onRefreshToken: () -> Unit,
    onValidate: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenDocs: () -> Unit
) {
    val context = LocalContext.current
    val cfg = view.config
    val rec = view.record
    val isConnected = rec.status == OAuthConnectionStatus.CONNECTED
    val needsBackend = cfg.backendRequiredForConfidentialExchange && !hasBackendConfigured
    val needsClientId = cfg.supportsOAuth && !cfg.isClientIdConfigured()

    var showSetupFields by remember(cfg.providerId, needsClientId, needsBackend) {
        mutableStateOf(needsClientId || needsBackend)
    }
    var clientIdInput by remember(cfg.providerId, initialClientId) { mutableStateOf(initialClientId) }
    var backendUrlInput by remember(cfg.providerId, initialBackendUrl) { mutableStateOf(initialBackendUrl) }
    var setupError by remember(cfg.providerId) { mutableStateOf<String?>(null) }
    var copiedRedirect by remember { mutableStateOf(false) }

    val currentStep = when {
        isConnected -> 3
        isConnecting -> 2
        else -> 1
    }

    GlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Bidirectional ChatGPT-style Connector Header: JARVIS <--> Provider
            OAuthBridgeHeader(
                appName = cfg.displayName,
                shortCode = cfg.shortCode,
                brandColor = Color(cfg.brandColorHex),
                isConnecting = isConnecting,
                isConnected = isConnected
            )

            // Centered Title & Security Subtitle
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = when {
                        isConnected -> "${cfg.displayName} is connected"
                        isConnecting -> "Connecting ${cfg.displayName}..."
                        else -> "Connect your ${cfg.displayName} account"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = when {
                        !cfg.supportsOAuth -> cfg.knownLimitations
                        isConnected -> "Encrypted locally with Android Keystore AES-256-GCM"
                        isConnecting -> "Complete sign-in in your browser, then return to JARVIS automatically."
                        else -> "Sign in directly with ${cfg.displayName}. JARVIS never sees your password."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // 3-Step Live Progress Indicator (for OAuth providers)
            if (cfg.supportsOAuth) {
                OAuthThreeStepRail(currentStep = currentStep)
            }

            // Active Connecting Spinner Card
            if (isConnecting) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Waiting for ${cfg.displayName} callback", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Callback URI: ${cfg.redirectUri}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Connected Identity Card
            if (isConnected) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF34D399).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                            Text(rec.accountLabel ?: cfg.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        rec.accountEmail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        rec.lastSyncAtMs?.let {
                            Text(
                                "Last verified: ${formatPanelTime(it)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        rec.tokenExpiresAtMs?.let {
                            Text(
                                if (view.isTokenExpired) "Token expired — tap Refresh or Reconnect"
                                else "Session expires: ${formatPanelTime(it)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (view.isTokenExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Error / Recovery Card
            AnimatedVisibility(visible = !rec.lastErrorMessage.isNullOrBlank() && !isConnecting && !isConnected) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(rec.lastErrorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            rec.recoveryInstruction?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Clean Permissions Card ("JARVIS will be able to:")
            if (cfg.minimumScopes.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.48f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isConnected) "Granted permissions (${rec.grantedScopes.size})" else "JARVIS will request only minimum access:",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        cfg.minimumScopes.forEach { scopeDef ->
                            val granted = rec.grantedScopes.contains(scopeDef.scope)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (granted) Color(0xFF34D399).copy(alpha = 0.22f)
                                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (granted) Icons.Default.Check else Icons.Default.Key,
                                        contentDescription = null,
                                        tint = if (granted) Color(0xFF34D399) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(scopeDef.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(scopeDef.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // Permitted Agents Pills
            if (cfg.agentDomains.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(label = if (cfg.supportsPkce) "PKCE S256" else "OAuth 2.0", active = cfg.supportsPkce)
                    cfg.agentDomains.forEach { domain ->
                        AssistChip(onClick = {}, label = { Text(domain.displayName) })
                    }
                }
            }

            // Inline Quick Public OAuth Configuration (only when Client ID or confidential backend isn't set yet)
            if (cfg.supportsOAuth && !isConnected && !isConnecting && (showSetupFields || needsClientId || needsBackend)) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text(
                                "Connect Your Real ${cfg.displayName} OAuth App",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            "Paste your public OAuth Client ID once to open the official ${cfg.displayName} sign-in window. Never enter a password or client secret here.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // One-tap copy Redirect URI row
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Redirect: ${cfg.redirectUri}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cb?.setPrimaryClip(ClipData.newPlainText("OAuth Redirect URI", cfg.redirectUri))
                                        copiedRedirect = true
                                    },
                                    modifier = Modifier.testTag("oauth_panel_copy_redirect_btn")
                                ) {
                                    Icon(
                                        imageVector = if (copiedRedirect) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = "Copy redirect URI",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        GlassTextField(
                            value = clientIdInput,
                            onValueChange = {
                                clientIdInput = it
                                setupError = null
                            },
                            placeholder = "Public OAuth Client ID (no secret)",
                            singleLine = true,
                            testTag = "oauth_panel_client_id_input"
                        )

                        if (cfg.backendRequiredForConfidentialExchange) {
                            Text(
                                "${cfg.displayName} requires an HTTPS backend exchange endpoint holding your server-side client secret.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFF59E0B)
                            )
                            GlassTextField(
                                value = backendUrlInput,
                                onValueChange = {
                                    backendUrlInput = it
                                    setupError = null
                                },
                                placeholder = "https://your-backend.example.com/oauth/exchange",
                                singleLine = true,
                                testTag = "oauth_panel_backend_url_input"
                            )
                        }

                        setupError?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Primary Action Area
            if (cfg.supportsOAuth) {
                when {
                    isConnecting -> {
                        GlassButton(
                            onClick = onCancelOAuth,
                            testTag = "oauth_panel_cancel_btn",
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel Sign-In")
                        }
                    }
                    isConnected -> {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (rec.supportsRefresh) {
                                GlassButton(
                                    onClick = onRefreshToken,
                                    testTag = "oauth_panel_refresh_btn",
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Refresh")
                                }
                            }
                            GlassButton(
                                onClick = onValidate,
                                testTag = "oauth_panel_validate_btn",
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verify")
                            }
                        }
                        OutlinedButton(
                            onClick = onStartOAuth,
                            modifier = Modifier.fillMaxWidth().testTag("oauth_panel_reconnect_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Re-authorize Account")
                        }
                        OutlinedButton(
                            onClick = {
                                onDisconnect()
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("oauth_panel_disconnect_btn")
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Disconnect & Wipe Tokens", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    needsClientId || needsBackend -> {
                        GlassButton(
                            onClick = {
                                val res = onSaveConfigAndStartOAuth(
                                    clientIdInput,
                                    backendUrlInput.takeIf { cfg.backendRequiredForConfidentialExchange }
                                )
                                if (res.isFailure) {
                                    setupError = res.exceptionOrNull()?.message
                                }
                            },
                            primary = true,
                            testTag = "oauth_panel_save_and_connect_btn",
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Continue to ${cfg.displayName}", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    else -> {
                        GlassButton(
                            onClick = onStartOAuth,
                            primary = true,
                            testTag = "oauth_panel_continue_btn",
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (rec.status == OAuthConnectionStatus.EXPIRED || rec.status == OAuthConnectionStatus.RECONNECT_REQUIRED)
                                    "Reconnect with ${cfg.displayName}"
                                else
                                    "Continue to ${cfg.displayName}",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f))
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (rec.status == OAuthConnectionStatus.NOT_SUPPORTED) Icons.Default.Block else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(cfg.setupRequirement, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Secondary Docs / Setup link
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = onOpenDocs) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Official ${cfg.displayName} OAuth Docs")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/**
 * ChatGPT-style connection panel for apps in the 105-app catalog that do NOT have an official
 * consumer OAuth 2.0 API (e.g., Instagram, YouTube, Maps, VLC). Honestly explains the real
 * Android Intent / Notification / Accessibility integration route.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalAppConnectionPanel(
    state: AppIntegrationState,
    onDismiss: () -> Unit,
    onConnectLocal: () -> Unit,
    onDisconnectLocal: () -> Unit,
    onOpenApp: () -> Unit,
    onOpenNotifSettings: () -> Unit
) {
    val profile = state.profile
    val initials = profile.appName.trim().take(2).uppercase()
    val accentColor = if (profile.isFinanceRestricted) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary

    GlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OAuthBridgeHeader(
                appName = profile.appName,
                shortCode = initials,
                brandColor = accentColor,
                isConnecting = false,
                isConnected = state.isConnected
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (profile.isFinanceRestricted) {
                        "${profile.appName} is protected"
                    } else if (state.isConnected) {
                        "${profile.appName} is linked locally"
                    } else {
                        "Link ${profile.appName} to JARVIS"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (profile.isFinanceRestricted) {
                        "JARVIS blocks OAuth and automation for financial and payment apps."
                    } else {
                        "No official consumer OAuth API — uses secure on-device Android integration."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            if (profile.isFinanceRestricted) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f))
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFFF59E0B))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Finance Protection Active: JARVIS never signs in, reads OTPs, or automates banking/payment screens.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.48f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("On-Device Capabilities", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        profile.availableActions.forEach { action ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                Text(action, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    profile.supportedMethods.forEach { method ->
                        AssistChip(onClick = {}, label = { Text(method.label) })
                    }
                }

                Text(
                    profile.knownLimitations,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (state.missingPermissions.any { it.contains("Notification", ignoreCase = true) }) {
                    OutlinedButton(onClick = onOpenNotifSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Enable Notification Access")
                    }
                }

                GlassButton(
                    onClick = {
                        if (state.isConnected) onDisconnectLocal() else onConnectLocal()
                        onDismiss()
                    },
                    primary = !state.isConnected,
                    testTag = "local_panel_connect_btn",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (state.isConnected) "Unlink ${profile.appName}" else "Enable Local App Link",
                        color = if (!state.isConnected) Color.White else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (state.isInstalled) {
                OutlinedButton(onClick = onOpenApp, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open ${profile.appName}")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun OAuthBridgeHeader(
    appName: String,
    shortCode: String,
    brandColor: Color,
    isConnecting: Boolean,
    isConnected: Boolean
) {
    val transition = rememberInfiniteTransition(label = "oauth_bridge_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // JARVIS Badge
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF00E5FF), Color(0xFF6366F1))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Hub, contentDescription = "JARVIS AI", tint = Color.White, modifier = Modifier.size(28.dp))
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Connector link indicator
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.alpha(if (isConnecting) pulse else 1f)
        ) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isConnected) Color(0xFF34D399) else Color(0xFF38BDF8))
                )
            }
            Icon(
                imageVector = if (isConnected) Icons.Default.CheckCircle else Icons.Default.Link,
                contentDescription = null,
                tint = if (isConnected) Color(0xFF34D399) else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            repeat(2) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isConnected) Color(0xFF34D399) else Color(0xFF38BDF8))
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Provider Badge
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(brandColor, brandColor.copy(alpha = 0.58f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = shortCode,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun OAuthThreeStepRail(currentStep: Int) {
    val steps = listOf("Permissions", "Authorize", "Connected")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { idx, label ->
            val stepNum = idx + 1
            val done = currentStep > stepNum || (stepNum == 3 && currentStep == 3)
            val active = currentStep == stepNum
            val tint = when {
                done -> Color(0xFF34D399)
                active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                    } else {
                        Text("$stepNum", style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = FontWeight.Bold)
                    }
                }
                Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
            }
        }
    }
}

private fun formatPanelTime(epochMs: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(epochMs))
