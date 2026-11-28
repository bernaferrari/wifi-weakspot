package com.bernaferrari.wifiweakspot.core.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidPingClientTest {
    private val client = AndroidPingClient()

    @Test fun parsesIpv4LiteralReply() {
        val result = client.parsePingReply("64 bytes from 8.8.8.8: icmp_seq=1 ttl=117 time=12.4 ms", "8.8.8.8", 1)

        assertEquals("8.8.8.8", result.ip)
        assertEquals(117, result.ttl)
        assertEquals(12.4f, result.rttMs)
    }

    @Test fun parsesIpv4HostnameReply() {
        val result = client.parsePingReply("64 bytes from dns.google (8.8.8.8): icmp_seq=1 ttl=117 time=12.4 ms", "dns.google", 1)

        assertEquals("8.8.8.8", result.ip)
        assertEquals(117, result.ttl)
        assertEquals(12.4f, result.rttMs)
    }

    @Test fun parsesIpv6LiteralReply() {
        val result = client.parsePingReply("64 bytes from 2606:4700:4700::1111: icmp_seq=1 hlim=57 time=12.4 ms", "2606:4700:4700::1111", 1)

        assertEquals("2606:4700:4700::1111", result.ip)
        assertEquals(57, result.ttl)
        assertEquals(12.4f, result.rttMs)
    }

    @Test fun parsesIpv6HostnameReply() {
        val result = client.parsePingReply("64 bytes from one.one.one.one (2606:4700:4700::1111): icmp_seq=1 hlim=57 time=12.4 ms", "one.one.one.one", 1)

        assertEquals("2606:4700:4700::1111", result.ip)
        assertEquals(57, result.ttl)
        assertEquals(12.4f, result.rttMs)
    }

    @Test fun parsesParenthesizedIpv6EndingInDoubleColonReply() {
        val result = client.parsePingReply("64 bytes from one.one.one.one (2606:4700::): icmp_seq=1 hlim=57 time=12.4 ms", "one.one.one.one", 1)

        assertEquals("2606:4700::", result.ip)
        assertEquals(57, result.ttl)
        assertEquals(12.4f, result.rttMs)
    }

    @Test fun parsesLiteralIpv6EndingInDoubleColonReply() {
        val result = client.parsePingReply("64 bytes from 2606:4700::: icmp_seq=1 hlim=57 time=12.4 ms", "2606:4700::", 1)

        assertEquals("2606:4700::", result.ip)
        assertEquals(57, result.ttl)
        assertEquals(12.4f, result.rttMs)
    }
}
