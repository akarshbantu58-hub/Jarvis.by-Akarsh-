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
import com.example.overlay.OverlayPalette
import com.example.overlay.OverlayVisualState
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
    fun overlayPalette_matchesExactReferenceColors() {
        assertEquals(Color(0xFF08090D), OverlayPalette.Background)
        assertEquals(Color(0xFF111318), OverlayPalette.MainSurface)
        assertEquals(Color(0xFF1769FF), OverlayPalette.ElectricBlue)
        assertEquals(Color(0xFF27D8FF), OverlayPalette.Cyan)
        assertEquals(Color(0xFF65BFFF), OverlayPalette.Glow)
        assertEquals(Color(0xFFFFFFFF), OverlayPalette.TextPrimary)
        assertEquals(Color(0xFFB9C0CC), OverlayPalette.TextSecondary)
    }

    @Test
    fun orbClamp_respectsNavigationBarsAndDisplayCutout() {
        val tabPortrait = OverlayBoundsMath.SafeArea(
            screenWidthPx = 800,
            screenHeightPx = 1340,
            leftInsetPx = 0,
            rightInsetPx = 0,
            topInsetPx = 32,
            bottomInsetPx = 56
        )
        val orbPx = 64
        val edge = 8

        val bottomRightClamped = OverlayBoundsMath.clampOrbPosition(
            desiredXFromEnd = -100,
            desiredYFromBottom = -50,
            orbWindowSizePx = orbPx,
            safeArea = tabPortrait,
            edgeMarginPx = edge
        )
        assertEquals(8, bottomRightClamped.x)
        assertEquals(64, bottomRightClamped.y)

        val topLeftClamped = OverlayBoundsMath.clampOrbPosition(
            desiredXFromEnd = 9999,
            desiredYFromBottom = 9999,
            orbWindowSizePx = orbPx,
            safeArea = tabPortrait,
            edgeMarginPx = edge
        )
        assertEquals(800 - orbPx - edge, topLeftClamped.x)
        assertEquals(1340 - 32 - orbPx - edge, topLeftClamped.y)
    }

    @Test
    fun capsuleWidth_scalesCleanlyOnPhoneAndCapsOnTabletLandscape() {
        val phone = OverlayBoundsMath.SafeArea(screenWidthPx = 1080, screenHeightPx = 2400)
        val phoneDensity = 2.75f
        val phoneWidth = OverlayBoundsMath.computeCapsuleWidthPx(phone, phoneDensity)
        assertTrue(phoneWidth < phone.screenWidthPx)
        assertTrue(phoneWidth >= (240 * phoneDensity).toInt())

        val tabLandscape = OverlayBoundsMath.SafeArea(
            screenWidthPx = 1340,
            screenHeightPx = 800,
            leftInsetPx = 48,
            rightInsetPx = 48,
            bottomInsetPx = 48
        )
        val tabDensity = 1.5f
        val tabWidth = OverlayBoundsMath.computeCapsuleWidthPx(tabLandscape, tabDensity)
        assertEquals((560f * tabDensity).toInt(), tabWidth)
    }

    @Test
    fun visualStateMapping_prioritizesApprovalThenActiveVoiceStates() {
        assertEquals(
            OverlayVisualState.WAITING_APPROVAL,
            OverlayBoundsMath.mapVisualState(
                coreState = JarvisCoreState.EXECUTING,
                isListening = true,
                isSpeaking = false,
                hasPendingApproval = true,
                hasActiveTask = true,
                hasError = false
            )
        )
        assertEquals(
            OverlayVisualState.LISTENING,
            OverlayBoundsMath.mapVisualState(
                coreState = JarvisCoreState.IDLE,
                isListening = true,
                isSpeaking = false,
                hasPendingApproval = false,
                hasActiveTask = false,
                hasError = false
            )
        )
        assertEquals(
            OverlayVisualState.SPEAKING,
            OverlayBoundsMath.mapVisualState(
                coreState = JarvisCoreState.IDLE,
                isListening = false,
                isSpeaking = true,
                hasPendingApproval = false,
                hasActiveTask = false,
                hasError = false
            )
        )
        assertEquals(
            OverlayVisualState.THINKING,
            OverlayBoundsMath.mapVisualState(
                coreState = JarvisCoreState.THINKING,
                isListening = false,
                isSpeaking = false,
                hasPendingApproval = false,
                hasActiveTask = false,
                hasError = false
            )
        )
        assertEquals(
            OverlayVisualState.EXECUTING,
            OverlayBoundsMath.mapVisualState(
                coreState = JarvisCoreState.IDLE,
                isListening = false,
                isSpeaking = false,
                hasPendingApproval = false,
                hasActiveTask = true,
                hasError = false
            )
        )
        assertEquals(
            OverlayVisualState.ERROR,
            OverlayBoundsMath.mapVisualState(
                coreState = JarvisCoreState.ERROR,
                isListening = false,
                isSpeaking = false,
                hasPendingApproval = false,
                hasActiveTask = false,
                hasError = true
            )
        )
        assertEquals(
            OverlayVisualState.IDLE,
            OverlayBoundsMath.mapVisualState(
                coreState = JarvisCoreState.IDLE,
                isListening = false,
                isSpeaking = false,
                hasPendingApproval = false,
                hasActiveTask = false,
                hasError = false
            )
        )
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
