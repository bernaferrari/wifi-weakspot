package com.bernaferrari.wifiweakspot.core.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AndroidPermissionGate(
    private val context: Context
) : PermissionGate {

    private val _state = MutableStateFlow(
        PermissionState(
            wifiScan = PermissionStatus.NOT_REQUESTED,
            location = PermissionStatus.NOT_REQUESTED,
            localNetworkGranted = hasLocalNetworkAccess()
        )
    )
    override val state: StateFlow<PermissionState> = _state.asStateFlow()

    override fun checkPermissions() {
        val wifi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            check(Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            if (check(Manifest.permission.ACCESS_FINE_LOCATION) == PermissionStatus.GRANTED ||
                check(Manifest.permission.ACCESS_COARSE_LOCATION) == PermissionStatus.GRANTED) {
                PermissionStatus.GRANTED
            } else {
                PermissionStatus.DENIED
            }
        }

        _state.value = PermissionState(
            wifiScan = wifi,
            location = wifi,
            localNetworkGranted = hasLocalNetworkAccess()
        )
    }

    private fun hasLocalNetworkAccess(): Boolean =
        Build.VERSION.SDK_INT < 37 || check(Manifest.permission.ACCESS_LOCAL_NETWORK) == PermissionStatus.GRANTED

    override suspend fun needsLocalNetworkGrant(host: String, dnsLookup: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < 37 || hasLocalNetworkAccess()) return false
        val name = host.trimEnd('.').removeSurrounding("[", "]")
        if (name.endsWith(".local", ignoreCase = true)) return true
        // Ordinary DNS, including requests to the system DNS server on the LAN, is exempt.
        if (dnsLookup) return false
        return withContext(Dispatchers.IO) {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val routes = manager?.let { it.activeNetwork?.let(it::getLinkProperties) }?.routes.orEmpty()
            val addresses = try {
                InetAddress.getAllByName(name).toList()
            } catch (_: UnknownHostException) {
                emptyList()
            }
            addresses.any { address ->
                !address.isLoopbackAddress && (address.isSiteLocalAddress || address.isLinkLocalAddress ||
                    address.isMulticastAddress || (address is Inet6Address &&
                    (address.address[0].toInt() and 0xfe) == 0xfc) ||
                    routes.any { !it.isDefaultRoute && it.destination.contains(address) })
            }
        }
    }

    private fun check(permission: String): PermissionStatus {
        return if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            PermissionStatus.GRANTED
        } else {
            PermissionStatus.DENIED
        }
    }

    override suspend fun requestWifiScanPermission(): PermissionStatus {
        // In a real ViewModel/Activity/Composable flow, we'd trigger the launcher here.
        // For this non-UI class, we just re-check. The actual request must be initiated from UI.
        checkPermissions()
        return _state.value.wifiScan
    }

    override fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
