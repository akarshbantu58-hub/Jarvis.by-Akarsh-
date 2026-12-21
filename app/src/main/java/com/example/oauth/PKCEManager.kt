package com.example.oauth

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * RFC 7636 PKCE (Proof Key for Code Exchange) generator and verifier.
 * Uses SecureRandom (64 bytes -> 86-char URL-safe Base64 verifier) and SHA-256 (S256).
 * Also generates cryptographically random OAuth `state` and OpenID Connect `nonce`.
 */
object PKCEManager {
    private const val VERIFIER_BYTE_LENGTH = 64
    private const val STATE_BYTE_LENGTH = 32
    private const val NONCE_BYTE_LENGTH = 24
    private const val MIN_VERIFIER_LENGTH = 43
    private const val MAX_VERIFIER_LENGTH = 128

    private val secureRandom = SecureRandom()
    private val allowedVerifierRegex = Regex("^[A-Za-z0-9\\-._~]+$")

    data class PkcePair(
        val codeVerifier: String,
        val codeChallenge: String,
        val method: String = "S256"
    ) {
        override fun toString(): String =
            "PkcePair(method=$method, codeVerifier=[REDACTED], codeChallenge=[REDACTED])"
    }

    fun generatePkcePair(): PkcePair {
        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        return PkcePair(codeVerifier = verifier, codeChallenge = challenge, method = "S256")
    }

    fun generateCodeVerifier(numBytes: Int = VERIFIER_BYTE_LENGTH): String {
        val clamped = numBytes.coerceIn(32, 96)
        val bytes = ByteArray(clamped)
        secureRandom.nextBytes(bytes)
        return encodeUrlSafeNoPadding(bytes)
    }

    fun generateCodeChallenge(codeVerifier: String): String {
        require(isValidVerifier(codeVerifier)) {
            "Invalid PKCE code_verifier length or characters (RFC 7636 requires 43-128 unreserved chars)."
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(StandardCharsets.US_ASCII))
        return encodeUrlSafeNoPadding(digest)
    }

    fun isValidVerifier(codeVerifier: String): Boolean {
        return codeVerifier.length in MIN_VERIFIER_LENGTH..MAX_VERIFIER_LENGTH &&
            allowedVerifierRegex.matches(codeVerifier)
    }

    /** Constant-time verification of a verifier against an expected S256 challenge. */
    fun verifyCodeChallenge(codeVerifier: String, expectedChallenge: String): Boolean {
        if (!isValidVerifier(codeVerifier) || expectedChallenge.isBlank()) return false
        val computed = generateCodeChallenge(codeVerifier)
        return MessageDigest.isEqual(
            computed.toByteArray(StandardCharsets.US_ASCII),
            expectedChallenge.toByteArray(StandardCharsets.US_ASCII)
        )
    }

    fun generateState(): String {
        val bytes = ByteArray(STATE_BYTE_LENGTH)
        secureRandom.nextBytes(bytes)
        return encodeUrlSafeNoPadding(bytes)
    }

    fun generateNonce(): String {
        val bytes = ByteArray(NONCE_BYTE_LENGTH)
        secureRandom.nextBytes(bytes)
        return encodeUrlSafeNoPadding(bytes)
    }

    private fun encodeUrlSafeNoPadding(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
