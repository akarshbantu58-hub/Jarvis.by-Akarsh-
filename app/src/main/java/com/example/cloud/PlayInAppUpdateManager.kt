package com.example.cloud

import android.app.Activity
import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

enum class NativeUpdateStatus {
    UNKNOWN,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    NOT_PLAY_MANAGED,
    ERROR
}

data class NativeUpdateCheckResult(
    val status: NativeUpdateStatus = NativeUpdateStatus.UNKNOWN,
    val availableVersionCode: Int? = null,
    val message: String = "Check Google Play for signed native app updates.",
    val flexibleAllowed: Boolean = false,
    val immediateAllowed: Boolean = false
)

/**
 * Wraps the official Google Play In-App Updates API for signed native Android releases.
 * Never downloads or executes external APKs or arbitrary code.
 */
class PlayInAppUpdateManager(private val context: Context) {
    private val manager by lazy { AppUpdateManagerFactory.create(context) }

    private val _state = MutableStateFlow(NativeUpdateCheckResult())
    val state: StateFlow<NativeUpdateCheckResult> = _state.asStateFlow()

    @Volatile
    private var lastUpdateInfo: AppUpdateInfo? = null

    suspend fun checkForNativeUpdate(): NativeUpdateCheckResult {
        _state.value = NativeUpdateCheckResult(
            status = NativeUpdateStatus.CHECKING,
            message = "Checking Google Play for signed releases..."
        )
        return try {
            val info = manager.appUpdateInfo.await()
            lastUpdateInfo = info
            val result = when (info.updateAvailability()) {
                UpdateAvailability.UPDATE_AVAILABLE -> {
                    val flexible = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                    val immediate = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                    NativeUpdateCheckResult(
                        status = NativeUpdateStatus.UPDATE_AVAILABLE,
                        availableVersionCode = info.availableVersionCode(),
                        message = "Signed Play update available (versionCode ${info.availableVersionCode()}).",
                        flexibleAllowed = flexible,
                        immediateAllowed = immediate
                    )
                }
                UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                    NativeUpdateCheckResult(
                        status = NativeUpdateStatus.UPDATE_AVAILABLE,
                        availableVersionCode = info.availableVersionCode(),
                        message = "A Play in-app update is already in progress.",
                        flexibleAllowed = false,
                        immediateAllowed = true
                    )
                }
                else -> NativeUpdateCheckResult(
                    status = NativeUpdateStatus.UP_TO_DATE,
                    message = "Installed APK matches the latest available Google Play release."
                )
            }
            _state.value = result
            result
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val isPlayMissing = msg.contains("ERROR_APP_NOT_OWNED", ignoreCase = true) ||
                msg.contains("InstallException", ignoreCase = true) ||
                msg.contains("-10", ignoreCase = true) ||
                msg.contains("API_NOT_AVAILABLE", ignoreCase = true)
            val result = if (isPlayMissing) {
                NativeUpdateCheckResult(
                    status = NativeUpdateStatus.NOT_PLAY_MANAGED,
                    message = "This build was sideloaded or is not yet linked to Google Play Store. Native updates activate automatically once published on Play."
                )
            } else {
                NativeUpdateCheckResult(
                    status = NativeUpdateStatus.ERROR,
                    message = "Could not query Google Play In-App Updates: ${msg.take(120)}"
                )
            }
            _state.value = result
            result
        }
    }

    fun startUpdateFlow(activity: Activity, requestCode: Int = 4107, preferImmediate: Boolean = false): Boolean {
        val info = lastUpdateInfo ?: return false
        val type = if (preferImmediate && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
            AppUpdateType.IMMEDIATE
        } else if (info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
            AppUpdateType.FLEXIBLE
        } else {
            return false
        }
        return runCatching {
            manager.startUpdateFlowForResult(
                info,
                activity,
                AppUpdateOptions.newBuilder(type).build(),
                requestCode
            )
            true
        }.getOrDefault(false)
    }
}
