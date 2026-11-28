package com.bernaferrari.wifiweakspot.core.permissions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionStateTest {
    @Test fun wifiScanPermissionAllowsScanning() {
        val state = PermissionState(
            wifiScan = PermissionStatus.GRANTED,
            location = PermissionStatus.DENIED
        )
        assertTrue(state.canScanWifi)
    }

    @Test fun locationPermissionAllowsScanning() {
        val state = PermissionState(
            wifiScan = PermissionStatus.DENIED,
            location = PermissionStatus.GRANTED
        )
        assertTrue(state.canScanWifi)
    }

    @Test fun scanRequiresWifiScanOrLocationPermission() {
        val state = PermissionState(
            wifiScan = PermissionStatus.DENIED,
            location = PermissionStatus.DENIED
        )
        assertFalse(state.canScanWifi)
    }
}
