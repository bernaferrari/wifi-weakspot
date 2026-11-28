package com.bernaferrari.wifiweakspot.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefreshCadenceTest {
    @Test fun fastestSubscriberWinsAndSlowestCadenceReturnsWhenItLeaves() {
        val registry = RefreshCadenceRegistry(MutableStateFlow(emptyMap()))

        assertNull(registry.currentShortestInterval)
        registry.add(1, 2_000)
        assertEquals(2_000L, registry.currentShortestInterval)
        registry.add(2, 500)
        assertEquals(500L, registry.currentShortestInterval)
        registry.remove(2)
        assertEquals(2_000L, registry.currentShortestInterval)
        registry.remove(1)
        assertNull(registry.currentShortestInterval)
    }
}
