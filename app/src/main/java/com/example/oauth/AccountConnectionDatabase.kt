package com.example.oauth

import com.example.database.AccountConnectionDao
import com.example.database.AccountConnectionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository wrapper around Room's `account_connections` table.
 * Stores strictly non-secret metadata (status, granted scopes, timestamps, error info).
 * Tokens are NEVER persisted in this database.
 */
class AccountConnectionDatabase(
    private val dao: AccountConnectionDao
) {
    fun observeAll(): Flow<List<AccountConnectionRecord>> =
        dao.observeAll().map { list -> list.map { it.toRecord() } }

    suspend fun getAll(): List<AccountConnectionRecord> =
        dao.getAll().map { it.toRecord() }

    suspend fun getByProviderId(providerId: String): AccountConnectionRecord? =
        dao.getByProviderId(providerId)?.toRecord()

    suspend fun upsert(record: AccountConnectionRecord) {
        dao.upsert(record.toEntity())
    }

    suspend fun updateStatus(
        providerId: String,
        status: OAuthConnectionStatus,
        error: OAuthError? = null,
        lastSyncAtMs: Long? = null
    ) {
        val existing = getByProviderId(providerId) ?: AccountConnectionRecord(
            providerId = providerId,
            status = status
        )
        upsert(
            existing.copy(
                status = status,
                lastSyncAtMs = lastSyncAtMs ?: existing.lastSyncAtMs,
                lastErrorCode = error?.code?.name,
                lastErrorMessage = error?.let { OAuthErrorHandler.redactSecrets(it.message) },
                recoveryInstruction = error?.recoveryInstruction
            )
        )
    }

    suspend fun deleteByProviderId(providerId: String) {
        dao.deleteByProviderId(providerId)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    private fun AccountConnectionEntity.toRecord(): AccountConnectionRecord =
        AccountConnectionRecord(
            providerId = providerId,
            status = runCatching { OAuthConnectionStatus.valueOf(status) }
                .getOrDefault(OAuthConnectionStatus.ERROR),
            accountLabel = accountLabel,
            accountEmail = accountEmail,
            grantedScopes = grantedScopesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() },
            requestedScopes = requestedScopesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() },
            connectedAtMs = connectedAtMs,
            lastSyncAtMs = lastSyncAtMs,
            tokenExpiresAtMs = tokenExpiresAtMs,
            lastErrorCode = lastErrorCode,
            lastErrorMessage = lastErrorMessage,
            recoveryInstruction = recoveryInstruction,
            supportsRefresh = supportsRefresh
        )

    private fun AccountConnectionRecord.toEntity(): AccountConnectionEntity =
        AccountConnectionEntity(
            providerId = providerId,
            status = status.name,
            accountLabel = accountLabel,
            accountEmail = accountEmail,
            grantedScopesCsv = grantedScopes.distinct().joinToString(","),
            requestedScopesCsv = requestedScopes.distinct().joinToString(","),
            connectedAtMs = connectedAtMs,
            lastSyncAtMs = lastSyncAtMs,
            tokenExpiresAtMs = tokenExpiresAtMs,
            lastErrorCode = lastErrorCode,
            lastErrorMessage = lastErrorMessage,
            recoveryInstruction = recoveryInstruction,
            supportsRefresh = supportsRefresh
        )
}
