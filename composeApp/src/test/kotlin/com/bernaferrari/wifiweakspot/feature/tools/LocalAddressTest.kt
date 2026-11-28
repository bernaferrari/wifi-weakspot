package com.bernaferrari.wifiweakspot.feature.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAddressTest {
    @Test fun localAddressesAreDetected() {
        listOf(
            "10.1.2.3", "172.16.0.8", "172.31.255.255", "192.168.1.20", "127.0.0.1", "127.20.0.1",
            "169.254.10.20", "::1", "fe80::1", "fc00::1", "fd12::1", "localhost", "printer.LOCAL", "router.lan",
            "[fd12::1%wlan0]"
        ).forEach { assertTrue("$it should be local", isLocalAddress(it)) }
    }

    @Test fun publicOrInvalidAddressesAreNotLocal() {
        listOf("8.8.8.8", "172.15.0.1", "172.32.0.1", "192.167.1.1", "2606:4700::1", "999.1.1.1", "1.2.3.400", "fc.example.com:80", "fd::1")
            .forEach { assertFalse("$it should not be local", isLocalAddress(it)) }
    }
}
