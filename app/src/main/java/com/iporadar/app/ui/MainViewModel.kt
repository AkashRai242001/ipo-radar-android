package com.iporadar.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iporadar.app.data.local.ScanMetaEntity
import com.iporadar.app.data.repository.IpoRepository
import com.iporadar.app.domain.ScanSettings
import com.iporadar.app.domain.ScheduleCalculator
import com.iporadar.app.domain.ScoredIpo
import com.iporadar.app.worker.NotificationHelper
import com.iporadar.app.worker.ScanScheduler
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class HomeUiState(
    val ipos: List<ScoredIpo> = emptyList(),
    val settings: ScanSettings = ScanSettings(),
    val scanMeta: ScanMetaEntity? = null,
    val isScanning: Boolean = false,
    val statusBanner: String? = null,
    val nextAutoScanText: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = IpoRepository(appContext)

    private val _isScanning = MutableStateFlow(false)
    private val _statusBanner = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        repository.rankedIposFlow,
        repository.settingsStore.settingsFlow,
        repository.scanMetaFlow,
        _isScanning,
        _statusBanner
    ) { ipos, settings, meta, scanning, banner ->
        val nextText = if (settings.autoScanEnabled) {
            ScheduleCalculator.formatIst(
                ScheduleCalculator.nextRun(frequency = settings.scanFrequency)
            )
        } else {
            "Paused"
        }
        HomeUiState(
            ipos = ipos,
            settings = settings,
            scanMeta = meta,
            isScanning = scanning,
            statusBanner = banner,
            nextAutoScanText = nextText
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun observeIpo(id: String): Flow<ScoredIpo?> {
        return if (id == NotificationHelper.SAMPLE_TEST_ID) {
            flowOf(IpoRepository.sampleAvoidIpo())
        } else {
            repository.observeIpo(id)
        }
    }

    fun scanNow() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val current = uiState.value.settings
            _statusBanner.value = if (current.usePaidSearchGrounding) {
                "Searching live Mainboard IPOs via ${current.activeModel} + Google Search…"
            } else if (current.hasApiKey) {
                "Fetching live IPO trackers (Free) & analyzing with ${current.activeModel}…"
            } else {
                "Fetching live Mainboard IPO trackers (100% Free Mode)…"
            }
            val outcome = repository.runScan(notify = true)
            if (outcome.success) {
                outcome.alertsToSend.forEach { ipo ->
                    NotificationHelper.notifyIpo(appContext, ipo)
                }
            }
            _statusBanner.value = outcome.message
            _isScanning.value = false
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun saveSettings(updated: ScanSettings, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.settingsStore.updateSettings { updated }
            if (updated.autoScanEnabled) {
                ScanScheduler.scheduleNext(appContext, updated.scanFrequency, replace = true)
            } else {
                ScanScheduler.cancelScheduled(appContext)
            }
            _statusBanner.value = "Settings saved · Next check: " + if (updated.autoScanEnabled) {
                ScheduleCalculator.formatIst(ScheduleCalculator.nextRun(frequency = updated.scanFrequency))
            } else {
                "Auto-scan paused"
            }
            onSaved()
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearSavedIpos()
            _statusBanner.value = "Cleared saved IPO snapshots."
        }
    }

    fun sendTestNotification(): Boolean {
        if (!NotificationHelper.hasPermission(appContext)) return false
        NotificationHelper.notifyIpo(appContext, IpoRepository.sampleAvoidIpo(), isSample = true)
        return true
    }
}
