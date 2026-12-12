package com.bernaferrari.wifiweakspot.feature.walk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.wifiweakspot.core.domain.NetworkStatusRepository
import com.bernaferrari.wifiweakspot.core.model.NetworkStatus
import com.bernaferrari.wifiweakspot.core.rooms.*
import com.bernaferrari.wifiweakspot.core.util.nowMillis
import com.bernaferrari.wifiweakspot.core.util.randomId
import com.bernaferrari.wifiweakspot.core.wifi.collectFreshLinkSamples
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** Rooms: the live signal where you stand, and named readings you can save and recheck. */
sealed interface WalkMessage {
    data object NoSignalToSave : WalkMessage
    data object AllowScansToLink : WalkMessage
    data object ConnectToSpotNetwork : WalkMessage
    data class SavedRoom(val name: String) : WalkMessage
    data object CouldNotSaveStableReading : WalkMessage
    data object CouldNotSaveChanges : WalkMessage
    data object CouldNotDeleteItem : WalkMessage
}

class WalkViewModel(
    networkStatusRepository: NetworkStatusRepository,
    private val repository: RoomCheckRepository,
    private val clock: () -> Long = ::nowMillis
) : ViewModel() {
    private val _message = MutableStateFlow<WalkMessage?>(null)
    val message = _message.asStateFlow()
    /** How [message] should feel: saved readings buzz success, failures buzz error. */
    private val _messageTone = MutableStateFlow(WalkMessageTone.Neutral)
    val messageTone = _messageTone.asStateFlow()
    private fun post(text: WalkMessage, tone: WalkMessageTone = WalkMessageTone.Neutral) {
        _messageTone.value = tone
        _message.value = text
    }
    private val _saving = MutableStateFlow<String?>(null)
    val saving = _saving.asStateFlow()
    val live = networkStatusRepository.getCurrentNetworkStatus(refreshIntervalMs = LIVE_REFRESH_MS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NetworkStatus.Disconnected)
    /** Null follows the connected network; an explicit selection lets old spots be inspected offline. */
    private val _selectedNetwork = MutableStateFlow<String?>(null)
    val readings = repository.readings.onEach { saved ->
        _selectedNetwork.update { selected -> selected?.takeIf { key -> saved.any { it.networkKey == key } } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val networkChoices = readings.map { list -> list.distinctBy { it.networkKey } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val selectedNetwork = combine(_selectedNetwork, live) { selected, status ->
        selected ?: roomNetworkKey(status.ssid, status.bssid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val spots = combine(readings, selectedNetwork) { list, key -> coverageSummary(list.filter { key != null && it.networkKey == key }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), coverageSummary(emptyList()))
    fun selectNetwork(key: String?) { _selectedNetwork.value = key }
    private var saveJob: Job? = null

    /** Collect new readings only after the person has stopped at the named spot. */
    fun saveSpot(name: String) {
        val trimmed = name.trim().ifEmpty { return }
        if (saveJob?.isActive == true) return
        val initial = live.value
        val key = roomNetworkKey(initial.ssid, initial.bssid)
        if (!initial.hasSignalMeasurement) {
            post(WalkMessage.NoSignalToSave)
            return
        }
        if (key == null) {
            post(WalkMessage.AllowScansToLink)
            return
        }
        if (_selectedNetwork.value != null && _selectedNetwork.value != key) {
            post(WalkMessage.ConnectToSpotNetwork)
            return
        }
        val requestedAt = clock()
        _saving.value = trimmed
        saveJob = viewModelScope.launch {
            try {
                val snapshots = checkNotNull(kotlinx.coroutines.withTimeoutOrNull(SPOT_SAMPLES * LIVE_REFRESH_MS + 2_000) {
                    collectFreshLinkSamples(live, initial.bssid, requestedAt, SPOT_SAMPLES,
                        LIVE_REFRESH_MS, initial.ssid, clock)
                }) { "Not enough fresh platform readings" }
                val reading = checkNotNull(summarizeRoom(randomId(), trimmed, snapshots.map { it.rssi }, snapshots.map { it.linkSpeed },
                    snapshots.last().frequency.takeIf { it > 0 } ?: initial.frequency, initial.ssid, initial.bssid, snapshots.last().sampledAtMillis)) { "Not enough valid signal readings" }
                repository.save(reading)
                post(tone = WalkMessageTone.Success, text = WalkMessage.SavedRoom(trimmed))
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { post(WalkMessage.CouldNotSaveStableReading, WalkMessageTone.Error) }
            finally { _saving.value = null }
        }
    }
    fun restoreSpot(history: List<RoomReading>) { viewModelScope.launch {
        try { repository.saveAll(history) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { post(WalkMessage.CouldNotSaveChanges, WalkMessageTone.Error) }
    } }
    fun deleteSpot(spot: RoomReading) { viewModelScope.launch {
        try { repository.deleteSpot(spot.spotKey) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { post(WalkMessage.CouldNotDeleteItem, WalkMessageTone.Error) }
    } }
    fun restore(reading: RoomReading) { viewModelScope.launch {
        try { repository.save(reading) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { post(WalkMessage.CouldNotSaveChanges, WalkMessageTone.Error) }
    } }
    fun delete(reading: RoomReading) {
        viewModelScope.launch {
            try { repository.delete(reading.id) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { post(WalkMessage.CouldNotDeleteItem, WalkMessageTone.Error) }
        }
    }
    fun dismissMessage() { _message.value = null }
    companion object {
        const val LIVE_REFRESH_MS = 1_000L
        private const val SPOT_SAMPLES = 4
    }
}

enum class WalkMessageTone { Neutral, Success, Error }
