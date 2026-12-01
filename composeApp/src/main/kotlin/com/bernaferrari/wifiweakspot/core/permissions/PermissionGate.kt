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
    val location: PermissionStatus,
    val localNetworkGranted: Boolean = true
) {
    /** Scan results are location sensitive. */
    val canScanWifi: Boolean
        get() = wifiScan == PermissionStatus.GRANTED || location == PermissionStatus.GRANTED
}

interface PermissionGate {
    val state: StateFlow<PermissionState>
    
    /** True if this diagnostic would require a local-network grant on this platform. */
    suspend fun needsLocalNetworkGrant(host: String, dnsLookup: Boolean): Boolean = false
    fun checkPermissions()
    suspend fun requestWifiScanPermission(): PermissionStatus
    fun openAppSettings()
}
