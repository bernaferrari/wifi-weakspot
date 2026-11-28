package com.bernaferrari.wifiweakspot.core.tools

import com.bernaferrari.wifiweakspot.core.model.tools.PingResult
import com.bernaferrari.wifiweakspot.core.model.tools.PingSummary
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch

class AndroidPingClient : PingClient {
    override fun ping(host: String, count: Int, timeoutMs: Long): Flow<PingResult> = flow {
        val cleanHost = host.trim().removeSurrounding("[", "]")
        val timeoutSec = (timeoutMs / 1000).coerceAtLeast(1)
        val binary = if (cleanHost.contains(':')) "ping6" else "ping"
        val command = listOf(binary, "-c", "1", "-W", "$timeoutSec", cleanHost)

        require(count in 1..100 && timeoutMs > 0)
        require(cleanHost.isNotBlank() && !cleanHost.startsWith("-"))
        for (sequence in 1..count) {
            currentCoroutineContext().ensureActive()
            var process: Process? = null
            try {
                val running = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start()
                process = running
                coroutineScope {
                    // Destroy ping immediately on cancellation, even when waitFor is blocked.
                    val cancellationGuard = launch(start = CoroutineStart.UNDISPATCHED) {
                        try { awaitCancellation() } finally { destroyProcess(running) }
                    }
                    try {
                        val finished = running.waitFor(timeoutMs + 1_000L, TimeUnit.MILLISECONDS)
                        currentCoroutineContext().ensureActive()
                        if (!finished) {
                            destroyProcess(running)
                            emit(failure(cleanHost, sequence, "Request timeout"))
                            return@coroutineScope
                        }
                        val output = running.inputStream.bufferedReader().use { it.readText() }
                        val exitCode = running.exitValue()
                        if (exitCode == 0) {
                            emit(parsePingReply(output, cleanHost, sequence))
                        } else {
                            emit(failure(cleanHost, sequence, "Request timeout"))
                        }
                    } finally {
                        cancellationGuard.cancel()
                        destroyProcess(running)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(failure(cleanHost, sequence, "Ping failed"))
            } finally {
                destroyProcess(process)
            }
        }
    }.flowOn(Dispatchers.IO)

    internal fun parsePingReply(output: String, host: String, sequence: Int): PingResult {
        val rtt = TimeRegex.find(output)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
        val ttl = TtlRegex.find(output)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val ip = IpRegex.find(output)?.let { match -> match.groupValues[1].ifEmpty { match.groupValues[2] } }
        return PingResult(
            host = host,
            ip = ip,
            sequence = sequence,
            ttl = ttl,
            rttMs = rtt,
            isSuccess = true,
            error = null
        )
    }

    override suspend fun pingSummary(host: String, count: Int, timeoutMs: Long): PingSummary {
        val results = ping(host, count, timeoutMs).toList()
        val success = results.filter { it.isSuccess }
        val rtts = success.map { it.rttMs }
        val sent = results.size
        val received = success.size
        val loss = if (sent == 0) 100f else (sent - received) * 100f / sent
        val jitter = if (rtts.size >= 2) {
            rtts.zipWithNext { a, b -> abs(a - b) }.average().toFloat()
        } else {
            0f
        }
        return PingSummary(
            host = host,
            packetsTransmitted = sent,
            packetsReceived = received,
            packetLoss = loss,
            minRtt = rtts.minOrNull() ?: 0f,
            avgRtt = if (rtts.isEmpty()) 0f else rtts.average().toFloat(),
            maxRtt = rtts.maxOrNull() ?: 0f,
            jitter = jitter
        )
    }

    private fun destroyProcess(process: Process?) {
        process?.destroy()
        if (process?.isAlive == true) process.destroyForcibly()
    }

    private fun failure(host: String, sequence: Int, error: String) = PingResult(
        host = host,
        ip = null,
        sequence = sequence,
        ttl = 0,
        rttMs = 0f,
        isSuccess = false,
        error = error
    )

    private companion object {
        val TimeRegex = Regex("time=([\\d.]+)")
        val TtlRegex = Regex("(?:ttl|hlim)=(\\d+)", RegexOption.IGNORE_CASE)
        val IpRegex = Regex("from (?:[^\\s(]+ \\(([0-9a-fA-F:.]+)\\)|([0-9a-fA-F:.]+?)(?::(?:\\s|$)|\\s|$))")
    }
}
