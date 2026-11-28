package com.bernaferrari.wifiweakspot.core.tools

import com.bernaferrari.wifiweakspot.core.model.tools.PortStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidPortScannerServiceNamesTest {
    @Test fun standardServiceNamesCoverEveryCommonPort() {
        val scanner = AndroidPortScanner()
        val expected = mapOf(
            20 to "FTP-Data", 21 to "FTP", 22 to "SSH", 23 to "Telnet", 25 to "SMTP", 53 to "DNS",
            80 to "HTTP", 110 to "POP3", 143 to "IMAP", 443 to "HTTPS", 445 to "SMB", 993 to "IMAPS",
            995 to "POP3S", 3306 to "MySQL", 3389 to "RDP", 5900 to "VNC", 8080 to "HTTP-Proxy"
        )
        expected.forEach { (port, service) -> assertEquals(service, scanner.getServiceName(port)) }
    }

    @Test fun normalScanCompletionDoesNotThrowCancellationAndReportsOpenPort() = runBlocking {
        java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress()).use { server ->
            val result = AndroidPortScanner().scanPorts("127.0.0.1", listOf(server.localPort))
            assertEquals(PortStatus.OPEN, result.ports.single { it.port == server.localPort }.status)
        }
    }

    @Test fun blankHostIsRejected() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { AndroidPortScanner().scanPorts("   ", listOf(80)) }
        }
    }

    @Test fun outOfRangePortsAreRejected() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { AndroidPortScanner().scanPorts("127.0.0.1", listOf(0)) }
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { AndroidPortScanner().scanPorts("127.0.0.1", listOf(65536)) }
        }
    }

}
