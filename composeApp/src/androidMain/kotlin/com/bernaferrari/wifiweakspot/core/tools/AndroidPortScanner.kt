package com.bernaferrari.wifiweakspot.core.tools

import com.bernaferrari.wifiweakspot.core.model.tools.PortResult
import com.bernaferrari.wifiweakspot.core.model.tools.PortScanResult
import com.bernaferrari.wifiweakspot.core.model.tools.PortStatus
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class AndroidPortScanner : PortScanner {
    private val _progress = MutableStateFlow(0f)
    override val progress: Flow<Float> = _progress.asStateFlow()

    @Volatile private var isCancelled = false
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()

    override suspend fun scanCommonPorts(host: String): PortScanResult {
        val commonPorts = listOf(20, 21, 22, 23, 25, 53, 80, 110, 143, 443, 445, 993, 995, 3306, 3389, 5900, 8080)
        return scanPorts(host, commonPorts)
    }

    override suspend fun scanRange(host: String, startPort: Int, endPort: Int): PortScanResult {
        require(startPort in 1..65535 && endPort in startPort..65535) { "Choose a valid port range between 1 and 65535." }
        return scanPorts(host, (startPort..endPort).toList())
    }

    override suspend fun scanPorts(host: String, ports: List<Int>): PortScanResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        require(cleanHost.isNotBlank()) { "Host must not be blank." }
        val uniquePorts = ports.distinct()
        require(uniquePorts.isNotEmpty() && uniquePorts.all { it in 1..65535 }) { "Ports must be between 1 and 65535." }
        val address = java.net.InetAddress.getByName(cleanHost)
        val start = System.nanoTime()
        val semaphore = Semaphore(16)
        val completed = AtomicInteger(0)
        isCancelled = false
        _progress.value = 0f

        val results = coroutineScope {
            val finished = AtomicBoolean(false)
            val cancellationGuard = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { if (!finished.get()) cancel() }
            }
            try {
                val scanned = uniquePorts.map { port ->
                    async {
                        semaphore.withPermit {
                            if (isCancelled) throw CancellationException("Port scan cancelled")
                            val socket = Socket()
                            activeSockets.add(socket)
                            try {
                                if (isCancelled) throw CancellationException("Port scan cancelled")
                                socket.connect(InetSocketAddress(address, port), 350)
                                PortResult(port, PortStatus.OPEN, getServiceName(port), null)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                if (isCancelled) throw CancellationException("Port scan cancelled")
                                null
                            } finally {
                                activeSockets.remove(socket)
                                try {
                                    socket.close()
                                } catch (_: Exception) {
                                }
                                _progress.value = completed.incrementAndGet() / uniquePorts.size.toFloat()
                            }
                        }
                    }
                }.awaitAll()
                finished.set(true)
                scanned
            } finally {
                cancellationGuard.cancel()
            }
        }

        if (isCancelled) throw CancellationException("Port scan cancelled")
        PortScanResult(
            host = cleanHost,
            ports = results.filterNotNull().sortedBy { it.port },
            scanType = "TCP Connect",
            durationMs = (System.nanoTime() - start) / 1_000_000
        )
    }

    override fun cancel() {
        isCancelled = true
        activeSockets.forEach { socket -> runCatching { socket.close() } }
    }

    internal fun getServiceName(port: Int): String {
        return when (port) {
            20 -> "FTP-Data"
            21 -> "FTP"
            22 -> "SSH"
            23 -> "Telnet"
            25 -> "SMTP"
            53 -> "DNS"
            80 -> "HTTP"
            110 -> "POP3"
            143 -> "IMAP"
            443 -> "HTTPS"
            993 -> "IMAPS"
            995 -> "POP3S"
            445 -> "SMB"
            3306 -> "MySQL"
            3389 -> "RDP"
            5900 -> "VNC"
            8080 -> "HTTP-Proxy"
            else -> "Unknown"
        }
    }
}
