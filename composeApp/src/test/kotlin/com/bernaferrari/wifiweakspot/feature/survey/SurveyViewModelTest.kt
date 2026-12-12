package com.bernaferrari.wifiweakspot.feature.survey

import androidx.lifecycle.ViewModelStore
import com.bernaferrari.wifiweakspot.core.database.dao.WifiWeakspotDao
import com.bernaferrari.wifiweakspot.core.database.entities.SurveyPointEntity
import com.bernaferrari.wifiweakspot.core.database.entities.SurveyProjectEntity
import com.bernaferrari.wifiweakspot.core.export.ExportManager
import com.bernaferrari.wifiweakspot.core.wifi.WifiNetwork
import com.bernaferrari.wifiweakspot.core.wifi.WifiScanner
import io.mockk.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SurveyViewModelTest {
    private val store = ViewModelStore()
    private val dao = mockk<WifiWeakspotDao>()
    private val scanner = mockk<WifiScanner>()
    private val exports = mockk<ExportManager>(relaxed = true)
    private val link = mockk<com.bernaferrari.wifiweakspot.core.domain.NetworkStatusRepository>().also {
        every { it.getCurrentNetworkStatus(any()) } returns kotlinx.coroutines.flow.flowOf(com.bernaferrari.wifiweakspot.core.model.NetworkStatus.Disconnected)
    }
    private val projects = MutableStateFlow(listOf(project(1), project(2)))
    private val points = MutableStateFlow<List<SurveyPointEntity>>(emptyList())
    private lateinit var model: SurveyViewModel

    private fun project(id: Long) = SurveyProjectEntity(id, "Project $id", null, null, 1, 1,
        targetSsid = "Home", targetBssid = "selected")
    private fun network(bssid: String = "selected", rssi: Int = -75, timestamp: Long = System.currentTimeMillis()) =
        WifiNetwork("Home", bssid, rssi, 2412, 20, "WPA2", "", timestamp)

    @Before fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { dao.getAllProjects() } returns projects
        every { dao.getPointsForProject(any()) } answers {
            val projectId = firstArg<Long>()
            points.map { all -> all.filter { it.projectId == projectId } }
        }
        every { scanner.scanResults } returns MutableStateFlow(listOf(network()))
        every { scanner.isScanning } returns MutableStateFlow(false)
        coEvery { scanner.awaitNextScan(any()) } returns listOf(network())
        coEvery { dao.insertSurveyPoint(any()) } coAnswers {
            points.value = points.value + firstArg<SurveyPointEntity>().copy(id = (points.value.maxOfOrNull { it.id } ?: 0L) + 1)
            points.value.last().id
        }
        coEvery { dao.updateSurveyPoint(any()) } coAnswers {
            val updated = firstArg<SurveyPointEntity>()
            points.value = points.value.map { if (it.id == updated.id) updated else it }
        }
        coEvery { dao.deleteSurveyPoint(any()) } coAnswers {
            val id = firstArg<Long>()
            points.value = points.value.filterNot { it.id == id }
        }
        coEvery { dao.deleteFloorPoints(any(), any()) } coAnswers {
            val projectId = firstArg<Long>(); val floor = secondArg<Int>()
            points.value = points.value.filterNot { it.projectId == projectId && it.floorId == floor }
        }
        coEvery { dao.markSurveyProjectUsed(any(), any()) } coAnswers {
            val id = firstArg<Long>()
            val timestamp = secondArg<Long>()
            projects.value = projects.value.map { if (it.id == id) it.copy(updatedAt = timestamp) else it }.sortedByDescending { it.updatedAt }
        }
        coEvery { dao.updateSurveyProject(any()) } coAnswers {
            val updated = firstArg<SurveyProjectEntity>()
            projects.value = projects.value.map { if (it.id == updated.id) updated else it }.sortedByDescending { it.updatedAt }
        }
        coEvery { dao.replaceSurveyTarget(any()) } coAnswers {
            val updated = firstArg<SurveyProjectEntity>()
            points.value = points.value.filterNot { it.projectId == updated.id }
            projects.value = projects.value.map { if (it.id == updated.id) updated else it }
        }
        model = SurveyViewModel(scanner, dao, exports, link)
        store.put("survey", model)
    }

    @After fun teardown() { store.clear(); Dispatchers.resetMain() }

    @Test fun existingProjectsAutomaticallyReopenAndCanBeSwitched() = runTest {
        runCurrent()
        assertEquals(1L, model.currentProject.value?.id)
        model.selectProject(2)
        runCurrent()
        assertEquals(2L, model.currentProject.value?.id)
        model.addPoint(0.75f, 0.25f)
        runCurrent()
        assertEquals(2L, points.value.single().projectId)
        assertEquals(0.75f, points.value.single().x, 0f)
        assertEquals(0.25f, points.value.single().y, 0f)
    }

    @Test fun creatingMapDoesNotLockTargetToAndroidRedactedBssid() = runTest {
        every { link.getCurrentNetworkStatus(any()) } returns kotlinx.coroutines.flow.flowOf(
            com.bernaferrari.wifiweakspot.core.model.NetworkStatus("Your Wi-Fi", "02:00:00:00:00:00",
                5180, 36, -50, 400, "192.168.1.2", true, ""))
        coEvery { dao.insertSurveyProject(any()) } returns 3L
        runCurrent()
        model.createMap { "Home $it" }
        runCurrent()
        coVerify(exactly = 1) { dao.insertSurveyProject(match { it.targetBssid == null && it.targetSsid == null }) }
    }

    @Test fun noFreshScanDoesNotSaveCachedResultsOrInventPoorSignal() = runTest {
        coEvery { scanner.awaitNextScan(any()) } returns null
        runCurrent()
        model.addPoint(0.5f, 0.5f)
        runCurrent()
        assertTrue(points.value.isEmpty())
        assertEquals(SurveyMessage.NoFreshScan, model.message.value)
        coVerify(exactly = 0) { dao.insertSurveyPoint(any()) }
    }

    @Test fun missingTargetDoesNotSaveStrongNeighbor() = runTest {
        coEvery { scanner.awaitNextScan(any()) } returns listOf(network("neighbor", -20))
        runCurrent()
        model.addPoint(0.5f, 0.5f)
        runCurrent()
        assertTrue(points.value.isEmpty())
        assertEquals(SurveyMessage.NetworkNotSeenHere, model.message.value)
    }

    @Test fun selectedRadioIsSavedWithItsRealObservationTime() = runTest {
        val observed = System.currentTimeMillis() - 1_000
        coEvery { scanner.awaitNextScan(any()) } returns listOf(network("neighbor", -20), network(timestamp = observed))
        runCurrent()
        model.addPoint(0.5f, 0.5f)
        runCurrent()
        assertEquals("selected", points.value.single().bssid)
        assertEquals(-75, points.value.single().rssi)
        assertEquals(observed, points.value.single().timestamp)
    }

    @Test fun aPendingSampleDoesNotLeakIntoAnotherProject() = runTest {
        val reply = CompletableDeferred<List<WifiNetwork>?>()
        coEvery { scanner.awaitNextScan(any()) } coAnswers { reply.await() }
        runCurrent()
        model.addPoint(0.1f, 0.1f)
        runCurrent()
        model.selectProject(2)
        runCurrent()
        reply.complete(listOf(network()))
        runCurrent()
        assertTrue(points.value.isEmpty())
    }

    @Test fun burstOfRequestsRunsOneScanAtATimeAndKeepsOnlyLatestPendingLocation() = runTest {
        val reply = CompletableDeferred<List<WifiNetwork>?>()
        coEvery { scanner.awaitNextScan(any()) } coAnswers { reply.await() }
        runCurrent()
        model.addPoint(0.1f, 0.1f)
        runCurrent()
        model.addPoint(0.2f, 0.2f)
        model.addPoint(0.9f, 0.9f)
        runCurrent()
        coVerify(exactly = 1) { scanner.awaitNextScan(any()) }
        reply.complete(listOf(network()))
        runCurrent()
        coVerify(exactly = 2) { scanner.awaitNextScan(any()) }
        assertEquals(listOf(0.1f, 0.9f), points.value.map { it.x })
    }

    @Test fun leavingVisibleScreenDiscardsInFlightSample() = runTest {
        val reply = CompletableDeferred<List<WifiNetwork>?>()
        coEvery { scanner.awaitNextScan(any()) } coAnswers { reply.await() }
        runCurrent()
        model.addPoint(0.5f, 0.5f)
        runCurrent()
        model.onScreenStopped()
        reply.complete(listOf(network()))
        runCurrent()
        assertTrue(points.value.isEmpty())
    }

    @Test fun targetChangeAtomicallyClearsEveryFloorAndPersistsSelectedRadio() = runTest {
        points.value = listOf(
            SurveyPointEntity(1, 1, 0.1f, 0.1f, -70, "Old", "selected", 1, 1),
            SurveyPointEntity(2, 1, 0.9f, 0.9f, -80, "Old", "selected", 2, 2)
        )
        runCurrent()
        assertEquals(2, model.projectPointCount.value)
        model.selectTarget(network("replacement"))
        runCurrent()
        assertTrue(points.value.isEmpty())
        assertEquals("replacement", model.currentProject.value?.targetBssid)
        coVerify(exactly = 1) { dao.replaceSurveyTarget(match { it.targetBssid == "replacement" }) }
    }

    @Test fun undoRemovesLatestPointOnSelectedFloorOnly() = runTest {
        points.value = listOf(
            SurveyPointEntity(1, 1, 0.1f, 0.1f, -70, "Home", "selected", 1, 1),
            SurveyPointEntity(2, 1, 0.9f, 0.9f, -80, "Home", "selected", 2, 2)
        )
        runCurrent()
        assertFalse(model.canUndo.value)
        model.undoLastPoint()
        runCurrent()
        assertEquals(2, points.value.size)
        model.addPoint(0.3f, 0.4f)
        runCurrent()
        assertTrue(model.canUndo.value)
        model.undoLastPoint()
        runCurrent()
        assertFalse(model.canUndo.value)
        assertEquals(listOf(1L, 2L), points.value.map { it.id })
    }

    @Test fun lastSelectedProjectReopensAfterViewModelRecreation() = runTest {
        runCurrent()
        model.selectProject(2)
        runCurrent()
        store.clear()
        model = SurveyViewModel(scanner, dao, exports, link)
        store.put("reopened", model)
        runCurrent()
        assertEquals(2L, model.currentProject.value?.id)
    }

    @Test fun retargetingDoesNotQueueSamplesForOldRadioDuringPendingTransaction() = runTest {
        val transaction = CompletableDeferred<Unit>()
        coEvery { dao.replaceSurveyTarget(any()) } coAnswers {
            transaction.await()
            val updated = firstArg<SurveyProjectEntity>()
            points.value = emptyList()
            projects.value = projects.value.map { if (it.id == updated.id) updated else it }
        }
        runCurrent()
        model.selectTarget(network("replacement"))
        runCurrent()
        assertEquals("selected", model.currentProject.value?.targetBssid)
        model.addPoint(0.4f, 0.4f)
        runCurrent()
        coVerify(exactly = 0) { scanner.awaitNextScan(any()) }
        transaction.complete(Unit)
        runCurrent()
        assertTrue(points.value.isEmpty())
        assertEquals("replacement", model.currentProject.value?.targetBssid)
    }

    @Test fun persistedTargetIsCheckedAgainBeforeInsertingMeasurement() = runTest {
        runCurrent()
        coEvery { scanner.awaitNextScan(any()) } coAnswers {
            projects.value = projects.value.map { it.copy(targetBssid = "replacement") }
            listOf(network("selected"))
        }
        model.addPoint(0.4f, 0.4f)
        runCurrent()
        assertTrue(points.value.isEmpty())
        coVerify(exactly = 0) { dao.insertSurveyPoint(any()) }
    }

    @Test fun markingProjectUsedCannotOverwriteNewerTargetMetadata() = runTest {
        val marker = CompletableDeferred<Unit>()
        coEvery { dao.markSurveyProjectUsed(any(), any()) } coAnswers {
            val id = firstArg<Long>()
            val timestamp = secondArg<Long>()
            marker.await()
            projects.value = projects.value.map { if (it.id == id) it.copy(updatedAt = timestamp) else it }
        }
        runCurrent()
        model.selectProject(1)
        runCurrent()
        projects.value = projects.value.map { if (it.id == 1L) it.copy(targetBssid = "replacement", imagePath = "/new.png") else it }
        marker.complete(Unit)
        runCurrent()
        assertEquals("replacement", model.currentProject.value?.targetBssid)
        assertEquals("/new.png", model.currentProject.value?.imagePath)
        coVerify(exactly = 0) { dao.updateSurveyProject(any()) }
    }

    @Test fun deletingAFloorKeepsTheOtherFloorsAndReturnsToFloorOne() = runTest {
        runCurrent()
        points.value = listOf(
            SurveyPointEntity(1, 1, 0.2f, 0.2f, -50, "Home", "selected", floorId = 1, timestamp = 1),
            SurveyPointEntity(2, 1, 0.4f, 0.4f, -60, "Home", "selected", floorId = 2, timestamp = 2)
        )
        model.setFloor(2)
        runCurrent()
        assertEquals(1, model.floorReadingCount(2))
        model.deleteFloor(2)
        runCurrent()
        assertEquals(listOf(1), points.value.map { it.floorId })
        assertEquals(1, model.selectedFloor.value)
    }

    @Test fun recheckReplacesMeasurementButKeepsLocationNameAndIdentity() = runTest {
        val original = SurveyPointEntity(9, 1, 0.25f, 0.75f, -90, "Home", "selected", 1, 1, "Desk")
        points.value = listOf(original)
        runCurrent()
        model.recheckPoint(original)
        runCurrent()
        val updated = points.value.single()
        assertEquals(9L, updated.id)
        assertEquals("Desk", updated.label)
        assertEquals(original.x, updated.x)
        assertEquals(original.y, updated.y)
        assertEquals(-75, updated.rssi)
        coVerify(exactly = 0) { dao.insertSurveyPoint(any()) }
    }

    @Test fun failedRecheckPreservesPreviousReading() = runTest {
        val original = SurveyPointEntity(9, 1, 0.25f, 0.75f, -90, "Home", "selected", 1, 1, "Desk")
        points.value = listOf(original)
        coEvery { scanner.awaitNextScan(any()) } returns null
        runCurrent()
        model.recheckPoint(original)
        runCurrent()
        assertEquals(original, points.value.single())
        coVerify(exactly = 0) { dao.updateSurveyPoint(any()) }
    }

    @Test fun deletedPointCannotBeResurrectedByDelayedRecheck() = runTest {
        val original = SurveyPointEntity(9, 1, 0.25f, 0.75f, -90, "Home", "selected", 1, 1, "Desk")
        points.value = listOf(original)
        val reply = CompletableDeferred<List<WifiNetwork>?>()
        coEvery { scanner.awaitNextScan(any()) } coAnswers { reply.await() }
        runCurrent()
        model.recheckPoint(original)
        runCurrent()
        points.value = emptyList()
        reply.complete(listOf(network()))
        runCurrent()
        assertTrue(points.value.isEmpty())
        coVerify(exactly = 0) { dao.updateSurveyPoint(any()) }
    }

    @Test fun renamePreservesTheLatestMeasurementRatherThanStaleUiCopy() = runTest {
        val stale = SurveyPointEntity(9, 1, 0.25f, 0.75f, -90, "Home", "selected", 1, 1)
        points.value = listOf(stale.copy(rssi = -50, timestamp = 30))
        runCurrent()
        model.renamePoint(stale, "  Desk  ")
        runCurrent()
        assertEquals("Desk", points.value.single().label)
        assertEquals(-50, points.value.single().rssi)
        assertEquals(30L, points.value.single().timestamp)
    }

    @Test fun undoRecheckRestoresPriorMeasurementInsteadOfDeletingNamedSpot() = runTest {
        val original = SurveyPointEntity(9, 1, 0.25f, 0.75f, -90, "Home", "selected", 1, 1, "Desk")
        points.value = listOf(original)
        runCurrent()
        model.recheckPoint(original)
        runCurrent()
        assertNotEquals(original, points.value.single())
        model.setFloor(2)
        runCurrent()
        assertFalse(model.canUndo.value)
        model.setFloor(1)
        runCurrent()
        assertTrue(model.canUndo.value)
        model.undoLastPoint()
        runCurrent()
        assertEquals(original, points.value.single())
        assertFalse(model.canUndo.value)
    }
}
