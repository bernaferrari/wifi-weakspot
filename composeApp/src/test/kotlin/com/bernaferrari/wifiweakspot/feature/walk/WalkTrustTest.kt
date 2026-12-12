package com.bernaferrari.wifiweakspot.feature.walk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.wifiweakspot.core.domain.NetworkStatusRepository
import com.bernaferrari.wifiweakspot.core.model.NetworkStatus
import com.bernaferrari.wifiweakspot.core.rooms.*
import com.bernaferrari.wifiweakspot.core.router.*
import io.mockk.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalkTrustTest {
    private fun connection(ssid: String = "Home", bssid: String = "home-ap") = NetworkStatus(
        ssid, bssid, 5180, 36, -50, 400, "192.168.1.2", true, "WPA2", gateway = "192.168.1.1")

    @Test fun recheckCollectsFreshReadingsAndRejectsNetworkSwitch() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var ownedModel: ViewModel? = null
        try {
            val link = MutableStateFlow(connection())
            val repository = mockk<NetworkStatusRepository>()
            every { repository.getCurrentNetworkStatus(any()) } returns link
            val rooms = mockk<RoomCheckRepository>(relaxed = true)
            every { rooms.readings } returns MutableStateFlow(emptyList())
            val model = WalkViewModel(repository, rooms) { testScheduler.currentTime }
            ownedModel = model
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.live.collect() }
            runCurrent()
            model.saveSpot("Bedroom")
            runCurrent()
            advanceTimeBy(2000)
            runCurrent()
            coVerify(exactly = 0) { rooms.save(any()) }
            link.value = connection("Other home", "other-ap")
            runCurrent()
            advanceTimeBy(3000)
            runCurrent()
            coVerify(exactly = 0) { rooms.save(any()) }
            assertEquals(WalkMessage.CouldNotSaveStableReading, model.message.value)
            model.saveSpot("Bedroom")
            runCurrent()
            repeat(4) {
                advanceTimeBy(1000)
                link.value = connection("Other home", "other-ap").copy(sampledAtMillis = testScheduler.currentTime)
                runCurrent()
            }
            coVerify(exactly = 1) { rooms.save(match { it.ssid == "Other home" && it.samples == 4 && it.averageRssi == -50 }) }
        } finally { backgroundScope.cancel(); ownedModel?.viewModelScope?.cancel(); runCurrent(); Dispatchers.resetMain() }
    }

    @Test fun unchangedCachedStatusCannotBecomeFourSavedReadings() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var ownedModel: ViewModel? = null
        try {
            val link = MutableStateFlow(connection().copy(sampledAtMillis = 1))
            val repository = mockk<NetworkStatusRepository>()
            every { repository.getCurrentNetworkStatus(any()) } returns link
            val rooms = mockk<RoomCheckRepository>(relaxed = true)
            every { rooms.readings } returns MutableStateFlow(emptyList())
            val model = WalkViewModel(repository, rooms) { testScheduler.currentTime }
            ownedModel = model
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.live.collect() }
            runCurrent()
            model.saveSpot("Bedroom")
            runCurrent()
            advanceTimeBy(6001)
            runCurrent()
            coVerify(exactly = 0) { rooms.save(any()) }
            assertNull(model.saving.value)
            assertEquals(WalkMessage.CouldNotSaveStableReading, model.message.value)
        } finally { backgroundScope.cancel(); ownedModel?.viewModelScope?.cancel(); runCurrent(); Dispatchers.resetMain() }
    }

    @Test fun deletingLastRoomOnAnotherNetworkReturnsToLiveWifi() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repo = RoomCheckRepository(com.bernaferrari.wifiweakspot.core.database.RoomReadingDaoFake().dao)
        val link = mockk<NetworkStatusRepository>()
        every { link.getCurrentNetworkStatus(any()) } returns MutableStateFlow(connection())
        val model = WalkViewModel(link, repo)
        try {
            val room = RoomReading("1", "Desk", -60, -61, 100, 5180, "Office", "ap", 4, 1)
            repo.save(room)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.spots.collect() }
            runCurrent()
            model.selectNetwork(room.networkKey)
            runCurrent()
            assertEquals(room, model.spots.value.best)
            model.deleteSpot(room)
            runCurrent()
            assertEquals(roomNetworkKey("Home", "home-ap"), model.selectedNetwork.value)
            model.saveSpot("Kitchen")
            assertEquals("Kitchen", model.saving.value)
        } finally {
            backgroundScope.cancel()
            model.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
