package com.bernaferrari.wifiweakspot.core.root

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

class AndroidRootAccess(context: Context) : RootAccess {
    private val prefs = context.getSharedPreferences("root_prefs", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(initialState())
    override val state: StateFlow<RootState> = _state.asStateFlow()

    private fun initialState(): RootState = when {
        !isSuInstalled() -> RootState.NotRooted
        prefs.getBoolean(KEY_ENABLED, false) -> RootState.Enabled
        else -> RootState.Available
    }

    override suspend fun enable(): Boolean = withContext(Dispatchers.IO) {
        if (!isSuInstalled()) {
            _state.value = RootState.NotRooted
            return@withContext false
        }
        val granted = run("id", timeoutSeconds = 30)?.contains("uid=0") == true
        if (granted && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            // Android 9 and 10 keep the throttle in a global setting that root can switch off.
            run("settings put global wifi_scan_throttle_enabled 0", timeoutSeconds = 10)
        }
        prefs.edit { putBoolean(KEY_ENABLED, granted) }
        _state.value = if (granted) RootState.Enabled else RootState.Denied
        granted
    }

    override fun disable() {
        prefs.edit { putBoolean(KEY_ENABLED, false) }
        _state.value = if (isSuInstalled()) RootState.Available else RootState.NotRooted
    }

    override suspend fun requestScan(): Boolean = withContext(Dispatchers.IO) {
        if (!isEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext false
        if (run("cmd wifi start-scan", timeoutSeconds = 5) == null) {
            // Root was revoked in the root manager; fall back to the normal path.
            prefs.edit { putBoolean(KEY_ENABLED, false) }
            _state.value = RootState.Denied
            false
        } else {
            true
        }
    }

    private suspend fun run(command: String, timeoutSeconds: Long): String? {
        val process = try {
            ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        } catch (_: Exception) {
            return null
        }
        return coroutineScope {
            val cancellationGuard = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { destroyProcess(process) }
            }
            try {
                if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) return@coroutineScope null
                currentCoroutineContext().ensureActive()
                val output = process.inputStream.bufferedReader().use { it.readText() }
                output.takeIf { process.exitValue() == 0 }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                null
            } finally {
                cancellationGuard.cancel()
                destroyProcess(process)
            }
        }
    }

    private fun destroyProcess(process: Process) {
        process.destroy()
        if (process.isAlive) process.destroyForcibly()
    }

    private fun isSuInstalled(): Boolean =
        SuPaths.any { File(it).exists() } ||
            System.getenv("PATH").orEmpty().split(':').any { it.isNotBlank() && File(it, "su").exists() }

    private companion object {
        const val KEY_ENABLED = "root_scans_enabled"
        val SuPaths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/debug_ramdisk/su")
    }
}
