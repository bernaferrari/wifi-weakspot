package com.bernaferrari.wifiweakspot.core.wifi

import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.bernaferrari.wifiweakspot.core.root.RootAccess
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class AndroidWifiScannerTest {
    @After fun cleanup() = unmockkAll()

    @Suppress("DEPRECATION")
    @Test fun countsAcceptedRequestsFromBothEntryPointsButNotRejections() = runTest {
        mockkStatic(ContextCompat::class)
        mockkStatic(SystemClock::class)
        every { ContextCompat.checkSelfPermission(any(), any()) } returns PackageManager.PERMISSION_GRANTED
        every { SystemClock.elapsedRealtimeNanos() } returns 1_000_000L
        val wifi = mockk<WifiManager>(relaxed = true)
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        every { context.getSystemService(Context.WIFI_SERVICE) } returns wifi
        val root = mockk<RootAccess>()
        every { root.isEnabled } returns false
        coEvery { root.requestScan() } returns false
        every { wifi.startScan() } returnsMany listOf(true, false, true)
        var accepted = 0
        val scanner = AndroidWifiScanner(context, root) { accepted++ }

        assertTrue(scanner.startScan())
        assertEquals(1, accepted)
        assertFalse(scanner.startScan()) // Already in flight.
        assertEquals(1, accepted)
        scanner.stopScan()
        assertNull(scanner.awaitNextScan(1)) // Platform rejects this request.
        assertEquals(1, accepted)
        assertNull(scanner.awaitNextScan(1)) // Accepted, but no fresh broadcast arrives.
        assertEquals(2, accepted)
    }
    @Suppress("DEPRECATION")
    @Test fun rootScanFailureFallsBackToPlatformScan() = runTest {
        mockkStatic(ContextCompat::class)
        mockkStatic(SystemClock::class)
        every { ContextCompat.checkSelfPermission(any(), any()) } returns PackageManager.PERMISSION_GRANTED
        every { SystemClock.elapsedRealtimeNanos() } returns 1_000_000L
        val wifi = mockk<WifiManager>(relaxed = true)
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        every { context.getSystemService(Context.WIFI_SERVICE) } returns wifi
        val root = mockk<RootAccess>()
        every { root.isEnabled } returns true
        coEvery { root.requestScan() } returns false
        every { wifi.startScan() } returns true
        val scanner = AndroidWifiScanner(context, root) {}

        assertTrue(scanner.startScan())
        io.mockk.verify(timeout = 1_000, exactly = 1) { wifi.startScan() }
    }
    @Suppress("DEPRECATION")
    @Test fun successfulRootScanDoesNotConsumePlatformQuota() = runTest {
        mockkStatic(ContextCompat::class)
        mockkStatic(SystemClock::class)
        every { ContextCompat.checkSelfPermission(any(), any()) } returns PackageManager.PERMISSION_GRANTED
        every { SystemClock.elapsedRealtimeNanos() } returns 1_000_000L
        val wifi = mockk<WifiManager>(relaxed = true)
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        every { context.getSystemService(Context.WIFI_SERVICE) } returns wifi
        val root = mockk<RootAccess>()
        every { root.isEnabled } returns true
        coEvery { root.requestScan() } returns true
        var accepted = 0
        val scanner = AndroidWifiScanner(context, root) { accepted++ }

        assertTrue(scanner.startScan())
        io.mockk.coVerify(timeout = 1_000) { root.requestScan() }
        Thread.sleep(20)
        assertEquals(0, accepted)
        io.mockk.verify(exactly = 0) { wifi.startScan() }
    }
}
