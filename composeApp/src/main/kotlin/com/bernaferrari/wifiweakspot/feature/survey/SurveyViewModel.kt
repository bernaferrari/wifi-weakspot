package com.bernaferrari.wifiweakspot.feature.survey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.wifiweakspot.core.database.dao.WifiWeakspotDao
import com.bernaferrari.wifiweakspot.core.database.entities.SurveyPointEntity
import com.bernaferrari.wifiweakspot.core.database.entities.SurveyProjectEntity
import com.bernaferrari.wifiweakspot.core.export.ExportManager
import com.bernaferrari.wifiweakspot.core.i18n.appStrings
import com.bernaferrari.wifiweakspot.core.export.csvField
import com.bernaferrari.wifiweakspot.core.wifi.WifiNetwork
import com.bernaferrari.wifiweakspot.core.wifi.WifiScanner
import com.bernaferrari.wifiweakspot.core.wifi.collectFreshLinkSamples
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SurveyMessage {
    data object NoFreshScan : SurveyMessage
    data object NetworkNotSeenHere : SurveyMessage
    data object ProjectChangedWhileScanning : SurveyMessage
    data object CouldNotSaveReading : SurveyMessage
    data object StillSavingMap : SurveyMessage
    data object CouldNotSaveChanges : SurveyMessage
    data object CouldNotDeleteItem : SurveyMessage
    data object CouldNotScan : SurveyMessage
    data object ChooseAccessPointFirst : SurveyMessage
    data object SaveMeasurementBeforeExport : SurveyMessage
    data object CouldNotExportProject : SurveyMessage
    data class Text(val text: String) : SurveyMessage
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SurveyViewModel(
    private val wifiScanner: WifiScanner,
    private val dao: WifiWeakspotDao,
    private val exportManager: ExportManager,
    private val networkStatus: com.bernaferrari.wifiweakspot.core.domain.NetworkStatusRepository
) : ViewModel() {



    val projects = dao.getAllProjects().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _currentProjectId = MutableStateFlow<Long?>(null)
    private val _selectedFloor = MutableStateFlow(1)
    val selectedFloor = _selectedFloor.asStateFlow()
    val currentProject = combine(projects, _currentProjectId) { all, id -> all.find { it.id == id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val projectPoints = _currentProjectId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else dao.getPointsForProject(id)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Floors that already hold readings, plus the one being viewed: what the floor buttons show. */
    val floorsInUse = combine(projectPoints, _selectedFloor, currentProject) { points, floor, project ->
        (points.map { it.floorId } + project?.floorImages().orEmpty().keys + floor + 1).distinct().sorted()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, listOf(1))
    val projectPointCount = projectPoints.map { it.size }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val currentPoints = combine(projectPoints, _selectedFloor) { points, floor ->
        points.filter { it.floorId == floor }.sortedWith(compareBy({ it.timestamp }, { it.id }))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val availableNetworks = wifiScanner.scanResults
    val isScanning = wifiScanner.isScanning
    private val _currentPosition = MutableStateFlow<SurveyPosition?>(null)
    val currentPosition = _currentPosition.asStateFlow()
    private val _isSampling = MutableStateFlow(false)
    val isSampling = _isSampling.asStateFlow()
    /** How long the last successful reading took; the measuring pie fills over this. */
    private val _expectedReadingMillis = MutableStateFlow(LinkReadingMillis)
    val expectedReadingMillis = _expectedReadingMillis.asStateFlow()
    /** True while a reading comes from the live link (known length); false while waiting on a scan. */
    private val _readingIsTimed = MutableStateFlow(true)
    val readingIsTimed = _readingIsTimed.asStateFlow()
    private val _message = MutableStateFlow<SurveyMessage?>(null)
    val message = _message.asStateFlow()

    private val _isUpdatingProject = MutableStateFlow(false)
    val isUpdatingProject = _isUpdatingProject.asStateFlow()
    private val projectWrites = Mutex()
    private var contextGeneration = 0L
    // Only explicitly recorded changes are undoable. A loaded point is never an implicit delete.
    private data class Change(val saved: SurveyPointEntity, val previous: SurveyPointEntity?)
    private val changes = MutableStateFlow<Map<Pair<Long, Int>, Change>>(emptyMap())
    val canUndo = combine(changes, _currentProjectId, _selectedFloor, currentPoints) { history, id, floor, points ->
        val change = id?.let { history[it to floor] }
        change != null && points.any { it.id == change.saved.id && change.saved.copy(label = it.label) == it }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private fun forgetProject(id: Long) {
        changes.update { history -> history.filterKeys { it.first != id } }
    }
    private val sampleRequests = Channel<SampleRequest>(Channel.CONFLATED)
    private data class SampleRequest(
        val projectId: Long, val floorId: Int, val targetBssid: String,
        val position: SurveyPosition, val generation: Long, val pointId: Long? = null
    )

    init {
        viewModelScope.launch {
            projects.collect { all ->
                if (all.none { it.id == _currentProjectId.value }) {
                    activateProject(all.firstOrNull()?.id)
                }
            }
        }
        viewModelScope.launch {
            for (request in sampleRequests) {
                if (request.generation != contextGeneration) continue
                _isSampling.value = true
                val startedAt = com.bernaferrari.wifiweakspot.core.util.nowMillis()
                try {
                    // Fast path: connected to the mapped access point, read the live link (about 1.5 s).
                    val linkRequestedAt = com.bernaferrari.wifiweakspot.core.util.nowMillis()
                    // Only the live link has a known length; a scan for another Wi-Fi does not.
                    // Skip updates where Android hides the access point's address; only a real sample counts.
                    _readingIsTimed.value = kotlinx.coroutines.withTimeoutOrNull(700) {
                        networkStatus.getCurrentNetworkStatus().first { !it.isConnected || it.sampledAtMillis > 0 }
                    }?.let { it.hasSignalMeasurement && it.bssid.equals(request.targetBssid, ignoreCase = true) } ?: true
                    val link = try {
                        kotlinx.coroutines.withTimeoutOrNull(3_000) {
                            collectFreshLinkSamples(networkStatus.getCurrentNetworkStatus(refreshIntervalMs = 500),
                                request.targetBssid, linkRequestedAt, count = 3, minimumIntervalMs = 500)
                        }?.let { linkSurveyMeasurement(it, request.targetBssid, com.bernaferrari.wifiweakspot.core.util.nowMillis()) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: IllegalStateException) {
                        null // Disconnected or roamed: only a scan of the selected AP can be used.
                    }
                    if (request.generation != contextGeneration) continue
                    if (link != null) _expectedReadingMillis.value = (com.bernaferrari.wifiweakspot.core.util.nowMillis() - startedAt).toInt().coerceIn(800, 4_000)
                    else _readingIsTimed.value = false
                    val measurement = link ?: run {
                        // Another access point: only a fresh scan can tell how strong it is here.
                        val requestedAt = com.bernaferrari.wifiweakspot.core.util.nowMillis()
                        val scanned = wifiScanner.awaitNextScan()
                        scanned?.let { freshSurveyMeasurement(it, request.targetBssid, requestedAt, com.bernaferrari.wifiweakspot.core.util.nowMillis()) }
                            .also { found ->
                                if (found == null) _message.value = if (scanned == null) {
                                    SurveyMessage.NoFreshScan
                                } else {
                                    SurveyMessage.NetworkNotSeenHere
                                }
                            }
                    }
                    if (request.generation != contextGeneration || measurement == null) continue
                    projectWrites.withLock {
                        if (request.generation != contextGeneration) return@withLock
                        // The UI flow may still show the previous target immediately after a write.
                        val persisted = dao.getAllProjects().first().find { it.id == request.projectId }
                        if (persisted?.targetBssid?.equals(request.targetBssid, ignoreCase = true) != true) {
                            _message.value = SurveyMessage.ProjectChangedWhileScanning
                            return@withLock
                        }
                        val position = request.position
                        val previous = request.pointId?.let { id ->
                            dao.getPointsForProject(request.projectId).first().find { it.id == id && it.floorId == request.floorId }
                        }
                        // A deleted/changed point must never be resurrected by a delayed recheck.
                        if (request.pointId != null && previous == null) return@withLock
                        val reading = SurveyPointEntity(
                            id = previous?.id ?: 0, projectId = request.projectId, floorId = request.floorId,
                            x = position.x, y = position.y, rssi = measurement.rssi,
                            ssid = measurement.ssid, bssid = measurement.bssid, timestamp = measurement.timestamp,
                            label = previous?.label
                        )
                        val saved = if (previous == null) {
                            reading.copy(id = dao.insertSurveyPoint(reading))
                        } else {
                            dao.updateSurveyPoint(reading)
                            reading
                        }
                        changes.update { it + ((saved.projectId to saved.floorId) to Change(saved, previous)) }
                        // The new spot on the map is the confirmation; no snackbar over the toolbar.
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    _message.value = SurveyMessage.CouldNotSaveReading
                } finally {
                    _isSampling.value = false
                }
            }
        }
    }

    fun dismissMessage() { _message.value = null }
    fun reportMessage(message: String) { _message.value = SurveyMessage.Text(message) }

    /**
     * One tap from "Create a map": named "Home" (then "Home 2"…) and already measuring the
     * Wi-Fi this phone is on, so the first thing people do is tap where they stand.
     */
    fun createMap(defaultName: (Int) -> String) {
        if (_isUpdatingProject.value) return
        viewModelScope.launch {
            val taken = projects.value.map { it.name }.toSet()
            val name = generateSequence(1) { it + 1 }.map { defaultName(it) }.first { it !in taken }
            val status = try {
                networkStatus.getCurrentNetworkStatus().first()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            createProject(name, target = status?.takeIf { it.isConnected && it.bssid.isNotBlank() && it.bssid != "02:00:00:00:00:00" && it.bssid != "00:00:00:00:00:00" }?.let { it.ssid to it.bssid })
        }
    }

    fun createProject(name: String, target: Pair<String, String>? = null) {
        if (name.isBlank()) return
        if (_isUpdatingProject.value) {
            _message.value = SurveyMessage.StillSavingMap
            return
        }
        _isUpdatingProject.value = true
        contextGeneration++
        viewModelScope.launch {
            try {
                projectWrites.withLock {
                    val now = com.bernaferrari.wifiweakspot.core.util.nowMillis()
                    val id = dao.insertSurveyProject(SurveyProjectEntity(
                        name = name.trim(), description = null, imagePath = null, createdAt = now, updatedAt = now,
                        targetSsid = target?.first, targetBssid = target?.second
                    ))
                    activateProject(id)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _message.value = SurveyMessage.CouldNotSaveChanges
            } finally {
                _isUpdatingProject.value = false
            }
        }
    }

    fun renameProject(name: String) {
        val project = currentProject.value ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == project.name) return
        mutateProject(project.id, SurveyMessage.CouldNotSaveChanges) { persisted ->
            dao.updateSurveyProject(persisted.copy(name = trimmed, updatedAt = com.bernaferrari.wifiweakspot.core.util.nowMillis()))
        }
    }

    fun selectProject(id: Long?) {
        activateProject(id)
        val project = projects.value.find { it.id == id } ?: return
        // Persist last-used order without a second settings store; startup reopens this project.
        viewModelScope.launch {
            try {
                projectWrites.withLock {
                    dao.markSurveyProjectUsed(project.id, com.bernaferrari.wifiweakspot.core.util.nowMillis())
                }
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { _message.value = SurveyMessage.CouldNotSaveChanges }
        }
    }

    private fun activateProject(id: Long?) {
        contextGeneration++
        _currentProjectId.value = id
        _selectedFloor.value = 1
        resetPosition()
    }

    internal fun comparisonPoints(projectId: Long) = dao.getPointsForProject(projectId)

    fun floorReadingCount(floor: Int): Int = projectPoints.value.count { it.floorId == floor }

    /** Removes every reading on one floor. An emptied floor other than 1 disappears from the buttons. */
    fun deleteFloor(floor: Int) {
        val project = currentProject.value ?: return
        mutateProject(project.id, SurveyMessage.CouldNotDeleteItem) { persisted ->
            dao.deleteFloorPoints(persisted.id, floor)
            changes.update { it - (persisted.id to floor) }
            if (_currentProjectId.value == project.id && _selectedFloor.value == floor) setFloor(1)
        }
    }

    fun setFloor(floor: Int) {
        contextGeneration++
        _selectedFloor.value = floor
        resetPosition()
    }

    fun refreshNetworks() {
        viewModelScope.launch {
            try {
                if (wifiScanner.awaitNextScan() == null) {
                    _message.value = SurveyMessage.NoFreshScan
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _message.value = SurveyMessage.CouldNotScan
            }
        }
    }

    /** A project mutation invalidates samples before its asynchronous database write begins. */
    private fun mutateProject(projectId: Long, errorMessage: SurveyMessage, action: suspend (SurveyProjectEntity) -> Unit) {
        if (_isUpdatingProject.value) {
            _message.value = SurveyMessage.StillSavingMap
            return
        }
        _isUpdatingProject.value = true
        contextGeneration++
        viewModelScope.launch {
            try {
                projectWrites.withLock {
                    val persisted = dao.getAllProjects().first().find { it.id == projectId } ?: return@withLock
                    action(persisted)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _message.value = errorMessage
            } finally {
                _isUpdatingProject.value = false
            }
        }
    }

    /** Confirm in the UI before replacing a target; mixed-target maps would be misleading. */
    fun selectTarget(network: WifiNetwork) {
        val project = currentProject.value ?: return
        if (project.targetBssid.equals(network.bssid, ignoreCase = true)) return
        mutateProject(project.id, SurveyMessage.CouldNotSaveChanges) { persisted ->
            dao.replaceSurveyTarget(persisted.copy(
                targetSsid = network.ssid, targetBssid = network.bssid, updatedAt = com.bernaferrari.wifiweakspot.core.util.nowMillis()
            ))
            forgetProject(project.id)
            if (_currentProjectId.value == project.id) resetPosition()
        }
    }

    fun setFloorplan(path: String?, floor: Int = _selectedFloor.value, onReplaced: (String?) -> Unit = {}) {
        val project = currentProject.value ?: return
        mutateProject(project.id, SurveyMessage.CouldNotSaveChanges) { persisted ->
            val images = persisted.floorImages()
            val updated = if (path == null) images - floor else images + (floor to path)
            dao.updateSurveyProject(persisted.withFloorImages(updated).copy(updatedAt = com.bernaferrari.wifiweakspot.core.util.nowMillis()))
            onReplaced(images[floor])
        }
    }

    fun recheckPoint(point: SurveyPointEntity) {
        if (point.projectId != _currentProjectId.value || point.floorId != _selectedFloor.value) return
        requestPoint(point.x, point.y, point.id)
    }

    fun renamePoint(point: SurveyPointEntity, name: String) {
        mutateProject(point.projectId, SurveyMessage.CouldNotSaveChanges) {
            val current = dao.getPointsForProject(point.projectId).first().find { it.id == point.id } ?: return@mutateProject
            dao.updateSurveyPoint(current.copy(label = name.trim().take(60).ifBlank { null }))
        }
    }

    fun addPoint(x: Float, y: Float) = requestPoint(x, y)

    private fun requestPoint(x: Float, y: Float, pointId: Long? = null) {
        if (_isUpdatingProject.value) {
            _message.value = SurveyMessage.StillSavingMap
            return
        }
        val project = currentProject.value ?: return
        val target = project.targetBssid
        if (target == null) {
            _message.value = SurveyMessage.ChooseAccessPointFirst
            return
        }
        if (!x.isFinite() || !y.isFinite()) return
        val position = SurveyPosition(x, y).clamped()
        _currentPosition.value = position
        sampleRequests.trySend(SampleRequest(project.id, _selectedFloor.value, target, position, contextGeneration, pointId))
    }

    fun deletePoint(point: com.bernaferrari.wifiweakspot.core.database.entities.SurveyPointEntity) {
        mutateProject(point.projectId, SurveyMessage.CouldNotDeleteItem) {
            dao.deleteSurveyPoint(point.id)
            val key = point.projectId to point.floorId
            if (changes.value[key]?.saved?.id == point.id) changes.update { it - key }
        }
    }

    fun undoLastPoint() {
        val key = (_currentProjectId.value ?: return) to _selectedFloor.value
        val change = changes.value[key] ?: return
        mutateProject(key.first, SurveyMessage.CouldNotSaveChanges) {
            val current = dao.getPointsForProject(key.first).first().find { it.id == change.saved.id }
            if (current != null && current == change.saved.copy(label = current.label)) {
                if (change.previous == null) dao.deleteSurveyPoint(current.id)
                else dao.updateSurveyPoint(change.previous.copy(label = current.label))
            }
            changes.update { it - key }
        }
    }

    fun deleteProject(project: SurveyProjectEntity, onDeleted: (String?) -> Unit = {}) {
        mutateProject(project.id, SurveyMessage.CouldNotDeleteItem) { persisted ->
            dao.deleteProject(persisted)
            forgetProject(persisted.id)
            persisted.floorImages().values.forEach(onDeleted)
        }
    }

    /** Leaving the screen cancels a reading in flight, so it can't land on the wrong spot later. */
    fun onScreenStopped() {
        contextGeneration++
    }

    private fun resetPosition() {
        _currentPosition.value = null
    }

    fun exportProject(chooserTitle: String = appStrings.domain.exportFileChooserTitle) {
        val projectId = _currentProjectId.value ?: return
        viewModelScope.launch {
            try {
                val snapshot = projectWrites.withLock {
                    val project = dao.getAllProjects().first().find { it.id == projectId } ?: return@withLock null
                    project to dao.getPointsForProject(projectId).first().sortedWith(compareBy({ it.timestamp }, { it.id }))
                } ?: return@launch
                val (project, points) = snapshot
                if (points.isEmpty()) { _message.value = SurveyMessage.SaveMeasurementBeforeExport; return@launch }
                val csv = mutableListOf("Timestamp,X_Ratio,Y_Ratio,RSSI_dBm,SSID,BSSID,Floor_ID,Label")
                points.forEach { p -> csv += listOf(p.timestamp, p.x, p.y, p.rssi, csvField(p.ssid ?: ""),
                    csvField(p.bssid ?: ""), p.floorId, csvField(p.label ?: "")).joinToString(",") }
                val safeName = project.name.replace(Regex("[^A-Za-z0-9._-]+"), "_")
                exportManager.exportCsv(csv, "Survey_${safeName}_${com.bernaferrari.wifiweakspot.core.util.nowMillis()}", chooserTitle)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { _message.value = SurveyMessage.CouldNotExportProject }
        }
    }

    override fun onCleared() {
        sampleRequests.close()
    }

}
