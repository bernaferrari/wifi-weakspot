package com.bernaferrari.wifiweakspot.core.permissions

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.bernaferrari.wifiweakspot.core.platform.FloorplanPick
import com.bernaferrari.wifiweakspot.core.platform.PermissionLaunchers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File

/**
 * Activity-result launchers the shared UI calls through [PermissionLaunchers].
 * After two denials Android answers instantly without a dialog; then the app's settings
 * page opens instead, so "Allow" always leads somewhere.
 */
@Composable
fun rememberAndroidPermissionLaunchers(): PermissionLaunchers {
    val gate: PermissionGate = koinInject()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pending = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    val startedAt = remember { longArrayOf(0L) }
    // Saved with the screen: Android may rebuild it while the picker is open, and the photo must
    // still reach the map it was picked for.
    var floorplanTarget by rememberSaveable { mutableLongStateOf(0L) }
    val floorplanPick = remember { MutableStateFlow<FloorplanPick?>(null) }

    val scan = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        gate.checkPermissions()
        val granted = gate.state.value.canScanWifi
        val approximateOnly = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!granted && (approximateOnly || android.os.SystemClock.elapsedRealtime() - startedAt[0] < NO_DIALOG_MS)) {
            gate.openAppSettings()
        }
        pending[0]?.invoke(granted)
        pending[0] = null
    }
    val activity = androidx.activity.compose.LocalActivity.current
    var requestedLocalNetwork by rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val localNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        gate.checkPermissions()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val target = floorplanTarget
        scope.launch {
            // Copy into private storage; the temporary picker grant need not survive a restart.
            val path = withContext(Dispatchers.IO) {
                try {
                    val folder = File(context.filesDir, "survey_floorplans").apply { mkdirs() }
                    val file = File(folder, "floorplan_${target}_${System.currentTimeMillis()}")
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            file.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                var total = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    total += read
                                    require(total <= 20L * 1024 * 1024) { "Image too large" }
                                    output.write(buffer, 0, read)
                                }
                            }
                        } ?: error("Image unavailable")
                        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
                        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Image unreadable" }
                        require(bounds.outWidth.toLong() * bounds.outHeight <= 100_000_000L) { "Image too large" }
                        storeUpright(file, bounds.outMimeType)
                        file.absolutePath
                    } catch (error: Throwable) { file.delete(); throw error }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
            if (path != null) floorplanPick.value = FloorplanPick(target, path)
        }
    }

    return remember(scan, localNetwork, picker, activity) {
        PermissionLaunchers(
            requestLocalNetwork = {
                if (android.os.Build.VERSION.SDK_INT >= 37) {
                    val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
                    if (requestedLocalNetwork && activity != null && !activity.shouldShowRequestPermissionRationale(permission)) {
                        gate.openAppSettings()
                    } else {
                        requestedLocalNetwork = true
                        localNetwork.launch(permission)
                    }
                }
            },
            scan = { onResult ->
                pending[0] = onResult
                startedAt[0] = android.os.SystemClock.elapsedRealtime()
                runCatching { scan.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
                    .onFailure { pending[0]?.invoke(false); pending[0] = null }
            },
            pickFloorplan = { target ->
                floorplanTarget = target
                runCatching { picker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            },
            floorplanPick = floorplanPick,
            consumeFloorplanPick = { floorplanPick.value = null }
        )
    }
}

private const val NO_DIALOG_MS = 1_000L
