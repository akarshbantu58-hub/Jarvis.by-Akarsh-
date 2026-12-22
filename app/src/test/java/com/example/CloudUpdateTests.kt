package com.example

import com.example.cloud.CloudAdminPolicy
import com.example.cloud.CloudConfig
import com.example.cloud.CompatibilityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudUpdateTests {

    @Test
    fun verifiedAdminEmailGrantsAdminAccessAndSpoofedUnverifiedDoesNot() {
        assertTrue(CloudAdminPolicy.isVerifiedAdmin("bantuakarsh46@gmail.com", emailVerified = true))
        assertTrue(CloudAdminPolicy.isVerifiedAdmin(" BANTUAKARSH46@GMAIL.COM ", emailVerified = true))
        assertFalse(CloudAdminPolicy.isVerifiedAdmin("bantuakarsh46@gmail.com", emailVerified = false))
        assertFalse(CloudAdminPolicy.isVerifiedAdmin("alice@example.com", emailVerified = true))
        assertFalse(CloudAdminPolicy.isVerifiedAdmin(null, emailVerified = true))
        // Server-managed /admins/{uid} document also grants admin access
        assertTrue(CloudAdminPolicy.isVerifiedAdmin("other@example.com", emailVerified = true, hasAdminDoc = true))
    }

    @Test
    fun publishedConfigPropagatesOnlyToCompatibleInstalledVersions() {
        val v5 = CloudConfig(
            id = "active",
            versionNumber = 5L,
            minAppVersionCode = 3L,
            aiModel = "gemini-2.5-flash",
            status = "published"
        )
        // Older client (versionCode 1) must be gated to update
        assertEquals(CompatibilityState.UPDATE_REQUIRED, CloudAdminPolicy.evaluateCompatibility(1, v5))
        // Eligible clients (versionCode 3 and 7) receive the update
        assertEquals(CompatibilityState.COMPATIBLE, CloudAdminPolicy.evaluateCompatibility(3, v5))
        assertEquals(CompatibilityState.COMPATIBLE, CloudAdminPolicy.evaluateCompatibility(7, v5))
    }

    @Test
    fun pausedOrDefaultConfigFallsBackToLocalDefaults() {
        val defaultCfg = CloudConfig()
        assertEquals(CompatibilityState.FALLBACK_LOCAL, CloudAdminPolicy.evaluateCompatibility(1, defaultCfg))

        val paused = CloudConfig(id = "active", versionNumber = 4L, minAppVersionCode = 1L, status = "paused")
        assertEquals(CompatibilityState.FALLBACK_LOCAL, CloudAdminPolicy.evaluateCompatibility(1, paused))
    }

    @Test
    fun hexColorValidatorAcceptsValidColorsAndNormalizes() {
        assertTrue(CloudAdminPolicy.isValidHexColor("#FF3B30"))
        assertTrue(CloudAdminPolicy.isValidHexColor("ff8a24"))
        assertTrue(CloudAdminPolicy.isValidHexColor("#FFFF3B30"))
        assertFalse(CloudAdminPolicy.isValidHexColor("not-a-color"))
        assertFalse(CloudAdminPolicy.isValidHexColor("#12"))
        assertEquals("#FF8A24", CloudAdminPolicy.normalizeHex("ff8a24", "#000000"))
        assertEquals("#FF3B30", CloudAdminPolicy.normalizeHex("bad", "#FF3B30"))
    }
}
