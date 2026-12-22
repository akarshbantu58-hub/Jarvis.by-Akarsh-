package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.core.JarvisCoreState
import com.example.overlay.JarvisOverlayService
import com.example.overlay.OverlayBoundsMath
import com.example.overlay.OverlayLifecycleOwner
import com.example.overlay.OverlayMode
import com.example.overlay.OverlayPalette
import com.example.overlay.OverlayVisualState
import com.example.settings.AssistantLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GeminiOverlayTests {

    @Test
    fun overlayPalette_matchesRedOrangeLiquidGlassBrand() {
        assertEquals(Color(0xFF0A0A0D), OverlayPalette.Background)
        assertEquals(Color(0xFF15151B), OverlayPalette.Capsule)
        assertEquals(Color(0xFFFF3B30), OverlayPalette.PrimaryRed)
        assertEquals(Color(0xFFA81724), OverlayPalette.DeepRed)
        assertEquals(Color(0xFFFF8A24), OverlayPalette.PrimaryOrange)
        assertEquals(Color(0xFFFFB347), OverlayPalette.Amber)
        assertEquals(Color(0xFFA6A6B0), OverlayPalette.TextSecondary)
        assertEquals(Color(0xFFFFFFFF), OverlayPalette.TextPrimary)
        assertEquals(OverlayPalette.PrimaryRed, OverlayPalette.PrimaryBlue)
        assertEquals(OverlayPalette.PrimaryOrange, OverlayPalette.Cyan)
    }

    @Test
    fun compactCapsuleWidth_staysWithin60To65PercentAndRespects280To520DpBounds() {
        // Samsung Galaxy Tab A9 (SM-X110) portrait (~800x1340 px, ~1.5 density)
        val tabPortrait = OverlayBoundsMath.SafeArea(screenWidthPx = 800, screenHeightPx = 1340)
        val tabDensity = 1.5f
        val compactPortrait = OverlayBoundsMath.computeCompactCapsuleWidthPx(tabPortrait, tabDensity)
        val portraitRatio = compactPortrait.toFloat() / tabPortrait.screenWidthPx
        assertTrue("Expected compact ratio <= 0.65, was $portraitRatio", portraitRatio <= 0.65f)
        assertTrue("Expected compact ratio >= 0.56, was $portraitRatio", portraitRatio >= 0.56f)
        assertTrue(compactPortrait >= (280f * tabDensity).toInt())
        assertTrue(compactPortrait <= (520f * tabDensity).toInt())

        // Samsung Galaxy Tab A9 landscape (~1340x800 px)
        val tabLandscape = OverlayBoundsMath.SafeArea(
            screenWidthPx = 1340,
            screenHeightPx = 800,
            leftInsetPx = 48,
            rightInsetPx = 48,
            bottomInsetPx = 48
        )
        val compactLandscape = OverlayBoundsMath.computeCompactCapsuleWidthPx(tabLandscape, tabDensity)
        val landscapeAvailable = 1340 - 48 - 48 - (24f * tabDensity).toInt()
        val landscapeRatio = compactLandscape.toFloat() / landscapeAvailable
        assertTrue("Expected compact landscape ratio in 0.60..0.65, was $landscapeRatio", landscapeRatio in 0.60f..0.65f)
        assertTrue(compactLandscape <= (520f * tabDensity).toInt())

        // Very wide screen clamps strictly at 520dp maximum
        val wideTablet = OverlayBoundsMath.SafeArea(screenWidthPx = 2200, screenHeightPx = 1200)
        val compactWide = OverlayBoundsMath.computeCompactCapsuleWidthPx(wideTablet, tabDensity)
        assertEquals((520f * tabDensity).toInt(), compactWide)

        // Small phone width still respects 280dp minimum without overflowing
        val smallPhone = OverlayBoundsMath.SafeArea(screenWidthPx = 1080, screenHeightPx = 2400)
        val phoneDensity = 3.0f // 360dp wide
        val compactPhone = OverlayBoundsMath.computeCompactCapsuleWidthPx(smallPhone, phoneDensity)
        assertEquals((280f * phoneDensity).toInt(), compactPhone)
    }

    @Test
    fun expandedCapsuleWidth_targets70PercentAndNeverFullScreen() {
        val tabLandscape = OverlayBoundsMath.SafeArea(
            screenWidthPx = 1340,
            screenHeightPx = 800,
            leftInsetPx = 36,
            rightInsetPx = 36,
            bottomInsetPx = 48
        )
        val density = 1.5f
        val expanded = OverlayBoundsMath.computeCapsuleWidthPx(tabLandscape, density, OverlayMode.EXPANDED_CAPSULE)
        assertEquals((540f * density).toInt(), expanded)
        assertTrue(expanded < (tabLandscape.screenWidthPx * 0.75f).toInt())
    }

    @Test
    fun capsuleOffset_clampsSafelyWithinNavigationBarsAndDisplayCutout() {
        val safe = OverlayBoundsMath.SafeArea(
            screenWidthPx = 1340,
            screenHeightPx = 800,
            leftInsetPx = 32,
            rightInsetPx = 32,
            topInsetPx = 28,
            bottomInsetPx = 56
        )
        val clamped = OverlayBoundsMath.clampCapsuleOffset(
            desiredOffsetX = 9999,
            desiredOffsetYFromBottom = -20,
            capsuleWidthPx = 600,
            capsuleEstimatedHeightPx = 92,
            safeArea = safe,
            edgeMarginPx = 12
        )
        assertEquals(68, clamped.y)
        assertTrue(clamped.x <= (1340 - 64 - 24 - 600) / 2)
    }

    @Test
    fun languageCycle_supportsEnglishTeluguHindi() {
        assertEquals(AssistantLanguage.TE_IN, OverlayBoundsMath.nextLanguage(AssistantLanguage.EN_IN))
        assertEquals(AssistantLanguage.HI_IN, OverlayBoundsMath.nextLanguage(AssistantLanguage.TE_IN))
        assertEquals(AssistantLanguage.EN_IN, OverlayBoundsMath.nextLanguage(AssistantLanguage.HI_IN))
        assertEquals("EN", OverlayBoundsMath.shortLanguageTag(AssistantLanguage.EN_IN))
        assertEquals("తె", OverlayBoundsMath.shortLanguageTag(AssistantLanguage.TE_IN))
        assertEquals("हिं", OverlayBoundsMath.shortLanguageTag(AssistantLanguage.HI_IN))
    }

    @Test
    fun visualStateMapping_andStatusLabelsMatchStates() {
        val listening = OverlayBoundsMath.mapVisualState(
            coreState = JarvisCoreState.IDLE,
            isListening = true,
            isSpeaking = false,
            hasPendingApproval = false,
            hasActiveTask = false,
            hasError = false
        )
        assertEquals(OverlayVisualState.LISTENING, listening)
        assertEquals("Listening...", OverlayBoundsMath.statusLabelFor(listening))

        val speaking = OverlayBoundsMath.mapVisualState(
            coreState = JarvisCoreState.IDLE,
            isListening = false,
            isSpeaking = true,
            hasPendingApproval = false,
            hasActiveTask = false,
            hasError = false
        )
        assertEquals(OverlayVisualState.SPEAKING, speaking)
        assertEquals("Speaking...", OverlayBoundsMath.statusLabelFor(speaking))

        val thinking = OverlayBoundsMath.mapVisualState(
            coreState = JarvisCoreState.THINKING,
            isListening = false,
            isSpeaking = false,
            hasPendingApproval = false,
            hasActiveTask = false,
            hasError = false
        )
        assertEquals(OverlayVisualState.THINKING, thinking)
        assertEquals("Thinking...", OverlayBoundsMath.statusLabelFor(thinking))

        val approval = OverlayBoundsMath.mapVisualState(
            coreState = JarvisCoreState.EXECUTING,
            isListening = true,
            isSpeaking = false,
            hasPendingApproval = true,
            hasActiveTask = true,
            hasError = false
        )
        assertEquals(OverlayVisualState.WAITING_APPROVAL, approval)
        assertEquals("Approval needed", OverlayBoundsMath.statusLabelFor(approval))
    }

    @Test
    fun overlayLifecycleOwner_transitionsCleanly() {
        val owner = OverlayLifecycleOwner()
        assertEquals(Lifecycle.State.INITIALIZED, owner.lifecycle.currentState)
        owner.onCreate()
        assertEquals(Lifecycle.State.CREATED, owner.lifecycle.currentState)
        owner.onResume()
        assertEquals(Lifecycle.State.RESUMED, owner.lifecycle.currentState)
        owner.onPause()
        assertEquals(Lifecycle.State.CREATED, owner.lifecycle.currentState)
        owner.onDestroy()
        assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
    }

    @Test
    fun manifestDeclaresOverlayPermissionAndService() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of((PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES).toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES
            )
        }
        val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertTrue(perms.contains(android.Manifest.permission.SYSTEM_ALERT_WINDOW))
        val services = pkgInfo.services?.map { it.name }.orEmpty()
        assertTrue(services.contains(JarvisOverlayService::class.java.name))
    }
}
