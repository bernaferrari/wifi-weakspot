package com.bernaferrari.wifiweakspot.core.permissions

import kotlinx.coroutines.flow.StateFlow

enum class PermissionStatus {
    GRANTED,
    DENIED,
    NOT_REQUESTED,
    PERMANENTLY_DENIED
}

data class PermissionState(
    val wifiScan: PermissionStatus,
    val location: PermissionStatus
) {
    /** Scan results are location sensitive. */
    val canScanWifi: Boolean
        get() = wifiScan == PermissionStatus.GRANTED || location == PermissionStatus.GRANTED
}

interface PermissionGate {
    val state: StateFlow<PermissionState>
    
    fun checkPermissions()
    suspend fun requestWifiScanPermission(): PermissionStatus
    fun openAppSettings()
}
