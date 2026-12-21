package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.oauth.AccountConnectionView
import com.example.oauth.OAuthConnectionStatus
import com.example.oauth.OAuthDashboardMetrics
import com.example.oauth.OAuthError
import com.example.oauth.OAuthProviderCategory
import com.example.oauth.OAuthProviderConfig
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassTextField
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisConnectOAuthScreen(
    viewModel: JarvisViewModel
) {
    val context = LocalContext.current
    val connections by viewModel.oauthConnections.collectAsStateWithLifecycle()
    val metrics by viewModel.oauthMetrics.collectAsStateWithLifecycle()
    val activeProviderId by viewModel.oauthActiveProviderId.collectAsStateWithLifecycle()
    val lastError by viewModel.oauthLastError.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<OAuthProviderCategory?>(null) }
    var showOnlyConnected by remember { mutableStateOf(false) }
    var inspectingView by remember { mutableStateOf<AccountConnectionView?>(null) }
    var confirmDisconnectAll by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshOAuthAccounts()
    }

    val filtered = remember(connections, searchQuery, selectedCategory, showOnlyConnected) {
        val q = searchQuery.trim().lowercase()
        connections.filter { view ->
            val matchCat = selectedCategory == null || view.config.category == selectedCategory
            val matchConn = !showOnlyConnected || view.record.status == OAuthConnectionStatus.CONNECTED
            val matchQuery = q.isEmpty() ||
                view.config.displayName.lowercase().contains(q) ||
                view.config.category.displayName.lowercase().contains(q) ||
                view.config.authMethod.label.lowercase().contains(q) ||
                view.config.agentDomains.any { it.displayName.lowercase().contains(q) }
            matchCat && matchConn && matchQuery
        }
    }

    if (confirmDisconnectAll) {
        AlertDialog(
            onDismissRequest = { confirmDisconnectAll = false },
            title = { Text("Disconnect All OAuth Accounts?") },
            text = {
                Text(
                    "JARVIS will attempt remote token revocation where supported and immediately wipe all " +
                        "Android Keystore-encrypted credentials from this device."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.disconnectAllOAuthAccounts()
                        confirmDisconnectAll = false
                    },
                    modifier = Modifier.testTag("oauth_confirm_disconnect_all_btn")
                ) {
                    Text("Disconnect All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisconnectAll = false }) { Text("Cancel") }
            }
        )
    }

    inspectingView?.let { target ->
        val fresh = connections.firstOrNull { it.config.providerId == target.config.providerId } ?: target
        ChatGptStyleOAuthPanel(
            view = fresh,
            isConnecting = activeProviderId == fresh.config.providerId,
            initialClientId = viewModel.getStoredPublicClientId(fresh.config.providerId),
            initialBackendUrl = viewModel.getStoredBackendExchangeUrl(),
            hasBackendConfigured = viewModel.hasBackendExchangeConfigured(),
            onDismiss = { inspectingView = null },
            onStartOAuth = {
                viewModel.startOAuthConnection(fresh.config.providerId)
            },
            onSaveConfigAndStartOAuth = { clientId, backendUrl ->
                viewModel.savePublicOAuthConfigAndConnect(fresh.config.providerId, clientId, backendUrl)
            },
            onCancelOAuth = {
                viewModel.cancelOAuthConnection(fresh.config.providerId)
            },
            onRefreshToken = {
                viewModel.refreshOAuthToken(fresh.config.providerId)
            },
            onValidate = {
                viewModel.validateOAuthConnection(fresh.config.providerId)
            },
            onDisconnect = {
                viewModel.disconnectOAuthAccount(fresh.config.providerId)
            },
            onOpenDocs = {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(fresh.config.documentationUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Dashboard Card
            item {
                OAuthDashboardCard(
                    metrics = metrics,
                    onRefresh = { viewModel.refreshOAuthAccounts() },
                    onDisconnectAll = { confirmDisconnectAll = true }
                )
            }

            // In-flight browser OAuth banner
            activeProviderId?.let { pid ->
                val activeName = connections.firstOrNull { it.config.providerId == pid }?.config?.displayName ?: pid
                item {
                    GlassCard(highlightBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Waiting for $activeName authorization", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Complete sign-in directly inside the provider's browser page.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { viewModel.cancelOAuthConnection(pid) },
                                modifier = Modifier.testTag("oauth_cancel_pending_btn")
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }

            // Global Error Banner with Recovery Instructions
            lastError?.let { err ->
                item {
                    OAuthErrorBanner(error = err, onDismiss = { viewModel.clearOAuthError() })
                }
            }

            // Security Guarantee Strip
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(
                            "Zero passwords stored • Android Keystore AES-256-GCM encryption • PKCE (S256) • Minimum scopes enforced • Verified redirect jarvisai://oauth/callback",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Recently Connected Strip
            if (metrics.recentlyConnected.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Recently Connected", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            metrics.recentlyConnected.forEach { item ->
                                AssistChip(
                                    onClick = { inspectingView = item },
                                    leadingIcon = {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text(item.config.displayName) }
                                )
                            }
                        }
                    }
                }
            }

            // Search Input
            item {
                GlassTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Search Google, Microsoft, Notion, GitHub, Figma, Reddit...",
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    testTag = "oauth_search_input"
                )
            }

            // Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null && !showOnlyConnected,
                        onClick = {
                            selectedCategory = null
                            showOnlyConnected = false
                        },
                        label = { Text("All (${connections.size})") },
                        modifier = Modifier.testTag("oauth_filter_all")
                    )
                    FilterChip(
                        selected = showOnlyConnected,
                        onClick = { showOnlyConnected = !showOnlyConnected },
                        label = { Text("Connected (${metrics.totalConnectedAccounts})") }
                    )
                    OAuthProviderCategory.entries.forEach { cat ->
                        val count = connections.count { it.config.category == cat }
                        if (count > 0) {
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = {
                                    selectedCategory = if (selectedCategory == cat) null else cat
                                },
                                label = { Text("${cat.displayName} ($count)") }
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            "No OAuth providers match your current search or filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(filtered, key = { it.config.providerId }) { view ->
                    OAuthProviderCard(
                        view = view,
                        onClick = { inspectingView = view }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun OAuthDashboardCard(
    metrics: OAuthDashboardMetrics,
    onRefresh: () -> Unit,
    onDisconnectAll: () -> Unit
) {
    GlassCard(highlightBorder = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("JARVIS CONNECT • OAUTH 2.0", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Health: ${metrics.healthLabel} (${metrics.healthScorePercent}%) • ${metrics.totalConfiguredProviders} configured of ${metrics.totalAvailableOAuthProviders} OAuth providers",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("oauth_refresh_dashboard_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh OAuth dashboard")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { metrics.healthScorePercent / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = if (metrics.accountsRequiringReconnection > 0) Color(0xFFF59E0B) else Color(0xFF34D399)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OAuthMetricTile("Connected", metrics.totalConnectedAccounts.toString(), Color(0xFF34D399), Modifier.weight(1f))
            OAuthMetricTile("OAuth Apps", metrics.totalAvailableOAuthProviders.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            OAuthMetricTile(
                "Reconnect",
                metrics.accountsRequiringReconnection.toString(),
                if (metrics.accountsRequiringReconnection > 0) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                Modifier.weight(1f)
            )
            OAuthMetricTile("Scopes", metrics.totalGrantedPermissions.toString(), Color(0xFF38BDF8), Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${metrics.unsupportedCount} blocked/unsupported (never counted as connected) • ${metrics.limitedOrApprovalCount} need setup/approval",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (metrics.totalConnectedAccounts > 0 || metrics.accountsRequiringReconnection > 0) {
                TextButton(
                    onClick = onDisconnectAll,
                    modifier = Modifier.testTag("oauth_master_disconnect_btn")
                ) {
                    Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Wipe All", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun OAuthMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun OAuthErrorBanner(
    error: OAuthError,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(error.code.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                Text(error.message, style = MaterialTheme.typography.bodySmall)
                Text("Recovery: ${error.recoveryInstruction}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss error")
            }
        }
    }
}

@Composable
private fun OAuthProviderCard(
    view: AccountConnectionView,
    onClick: () -> Unit
) {
    val cfg = view.config
    val rec = view.record
    val statusColor = statusColorFor(rec.status)

    GlassCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(14.dp),
        highlightBorder = rec.status == OAuthConnectionStatus.CONNECTED || rec.status == OAuthConnectionStatus.CONNECTING,
        onClick = onClick,
        modifier = Modifier.testTag("oauth_provider_card_${cfg.providerId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProviderMonogramIcon(cfg)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        cfg.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (cfg.requiresPaidApiPlan) {
                        Text(
                            "PAID API",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFF59E0B)
                        )
                    }
                }
                Text(
                    "${cfg.category.displayName} • ${cfg.authMethod.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = when (rec.status) {
                    OAuthConnectionStatus.CONNECTED -> {
                        val who = rec.accountEmail ?: rec.accountLabel ?: "Authorized"
                        "$who • ${rec.grantedScopes.size} scope(s)"
                    }
                    OAuthConnectionStatus.EXPIRED, OAuthConnectionStatus.RECONNECT_REQUIRED ->
                        rec.lastErrorMessage ?: "Session expired — reconnect required"
                    OAuthConnectionStatus.ERROR ->
                        rec.lastErrorMessage ?: "Authentication error — tap for recovery"
                    OAuthConnectionStatus.CONNECTING -> "Waiting for browser callback..."
                    OAuthConnectionStatus.NOT_SUPPORTED -> "Blocked for security & policy compliance"
                    OAuthConnectionStatus.LIMITED ->
                        if (!cfg.supportsOAuth) "No official OAuth API for personal accounts"
                        else if (!cfg.isClientIdConfigured()) "Configure Client ID to enable sign-in"
                        else if (cfg.backendRequiredForConfidentialExchange) "Requires confidential backend exchange"
                        else "Developer approval / plan limits apply"
                    OAuthConnectionStatus.AVAILABLE ->
                        "Ready • ${cfg.minimumScopes.size} min scope(s)"
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (rec.status.needsAttention) statusColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (rec.lastSyncAtMs != null || rec.tokenExpiresAtMs != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rec.lastSyncAtMs?.let {
                            Text("Synced ${formatShortTime(it)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f))
                        }
                        rec.tokenExpiresAtMs?.let {
                            Text(
                                if (view.isTokenExpired) "Token expired" else "Expires ${formatShortTime(it)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (view.isTokenExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OAuthStatusBadge(rec.status)
                if (cfg.supportsOAuth && rec.status != OAuthConnectionStatus.CONNECTED) {
                    Text(
                        text = if (rec.status == OAuthConnectionStatus.CONNECTING) "Open" else "Connect →",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderMonogramIcon(config: OAuthProviderConfig) {
    val brandColor = Color(config.brandColorHex)
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(brandColor.copy(alpha = 0.90f), brandColor.copy(alpha = 0.55f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = config.shortCode,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

@Composable
private fun OAuthStatusBadge(status: OAuthConnectionStatus) {
    val color = statusColorFor(status)
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OAuthProviderConsentSheet(
    view: AccountConnectionView,
    isConnecting: Boolean,
    onDismiss: () -> Unit,
    onConnect: () -> Unit,
    onCancel: () -> Unit,
    onRefreshToken: () -> Unit,
    onValidate: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenDocs: () -> Unit
) {
    val cfg = view.config
    val rec = view.record
    val isConnected = rec.status == OAuthConnectionStatus.CONNECTED

    GlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProviderMonogramIcon(cfg)
                Column(modifier = Modifier.weight(1f)) {
                    Text(cfg.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(cfg.authMethod.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OAuthStatusBadge(rec.status)
            }

            // Connected Account Info
            if (isConnected) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF34D399).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                            Text(rec.accountLabel ?: cfg.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        rec.accountEmail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        rec.lastSyncAtMs?.let { Text("Last synced: ${formatFullTime(it)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        rec.tokenExpiresAtMs?.let {
                            Text(
                                if (view.isTokenExpired) "Token status: Expired (${formatFullTime(it)})"
                                else "Token expires: ${formatFullTime(it)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (view.isTokenExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Error / Recovery Block
            AnimatedVisibility(visible = !rec.lastErrorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(rec.lastErrorCode ?: "Authentication Issue", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                        Text(rec.lastErrorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall)
                        rec.recoveryInstruction?.let {
                            Text("Recovery: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Security / Requirement Flags
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(label = if (cfg.supportsPkce) "PKCE S256" else "No PKCE", active = cfg.supportsPkce)
                StatusPill(label = if (cfg.supportsOidc) "OpenID Connect" else "OAuth 2.0", active = cfg.supportsOidc)
                if (cfg.supportsRefreshToken) StatusPill(label = "Refresh Token", active = true)
                if (cfg.backendRequiredForConfidentialExchange) StatusPill(label = "Backend Required", active = false)
                if (cfg.requiresDeveloperApproval) StatusPill(label = "Approval Needed", active = false)
                if (cfg.requiresPaidApiPlan) StatusPill(label = "Paid API Tier", active = false)
            }

            // Exact Pre-Authorization Minimum Permissions
            if (cfg.minimumScopes.isNotEmpty()) {
                Text(
                    if (isConnected) "Granted Permissions (${rec.grantedScopes.size})" else "Minimum Permissions Requested Before Sign-In",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                cfg.minimumScopes.forEach { scopeDef ->
                    val isGranted = rec.grantedScopes.contains(scopeDef.scope)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Key,
                                contentDescription = null,
                                tint = if (isGranted) Color(0xFF34D399) else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${scopeDef.label} (${scopeDef.scope})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(scopeDef.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (cfg.elevatedOptionalScopes.isNotEmpty()) {
                Text(
                    "Optional Elevated Scopes (NOT requested by default)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                cfg.elevatedOptionalScopes.forEach { s ->
                    Text("• ${s.label} — ${s.description}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // AI Agent Access Mapping
            if (cfg.agentDomains.isNotEmpty()) {
                Text("Permitted JARVIS AI Agents", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cfg.agentDomains.forEach { domain ->
                        AssistChip(onClick = {}, label = { Text(domain.displayName) })
                    }
                }
                Text(
                    "Every agent call checks connection status, non-expired token, granted scope, and requires explicit approval before external writes.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Setup & Limitations (honest reporting)
            Text("Setup Requirement", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(cfg.setupRequirement, style = MaterialTheme.typography.bodySmall)

            Text("Known Limitations", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(cfg.knownLimitations, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (cfg.supportsOAuth) {
                Text(
                    "Verified Redirect URI: ${cfg.redirectUri}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Primary Action Controls
            if (cfg.supportsOAuth) {
                if (isConnecting) {
                    GlassButton(
                        onClick = onCancel,
                        testTag = "oauth_sheet_cancel_btn",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancel Pending Authorization")
                    }
                } else if (!isConnected) {
                    GlassButton(
                        onClick = onConnect,
                        primary = true,
                        testTag = "oauth_sheet_connect_btn",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (rec.status == OAuthConnectionStatus.EXPIRED || rec.status == OAuthConnectionStatus.RECONNECT_REQUIRED)
                                "Reconnect ${cfg.displayName}"
                            else
                                "Authorize with ${cfg.displayName}",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (rec.supportsRefresh) {
                            GlassButton(
                                onClick = onRefreshToken,
                                testTag = "oauth_sheet_refresh_btn",
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Refresh")
                            }
                        }
                        GlassButton(
                            onClick = onValidate,
                            testTag = "oauth_sheet_validate_btn",
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verify")
                        }
                    }
                    OutlinedButton(
                        onClick = onConnect,
                        modifier = Modifier.fillMaxWidth().testTag("oauth_sheet_reconnect_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reconnect Account")
                    }
                }

                if (view.hasStoredToken || isConnected || rec.status.needsAttention) {
                    OutlinedButton(
                        onClick = {
                            onDisconnect()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("oauth_sheet_disconnect_btn")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Disconnect & Wipe Credentials", color = MaterialTheme.colorScheme.error)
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
                        Text(
                            "OAuth sign-in is unavailable for this service. No simulated login is provided.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenDocs,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Official Documentation")
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

private fun statusColorFor(status: OAuthConnectionStatus): Color = when (status) {
    OAuthConnectionStatus.CONNECTED -> Color(0xFF34D399)
    OAuthConnectionStatus.AVAILABLE -> Color(0xFF38BDF8)
    OAuthConnectionStatus.CONNECTING -> Color(0xFF818CF8)
    OAuthConnectionStatus.EXPIRED -> Color(0xFFF59E0B)
    OAuthConnectionStatus.RECONNECT_REQUIRED -> Color(0xFFFB923C)
    OAuthConnectionStatus.LIMITED -> Color(0xFFA78BFA)
    OAuthConnectionStatus.NOT_SUPPORTED -> Color(0xFF94A3B8)
    OAuthConnectionStatus.ERROR -> Color(0xFFF87171)
}

private fun formatShortTime(epochMs: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(epochMs))

private fun formatFullTime(epochMs: Long): String =
    SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(epochMs))
