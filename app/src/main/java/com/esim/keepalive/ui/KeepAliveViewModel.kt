package com.esim.keepalive.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.esim.keepalive.data.AdvancedConfig
import com.esim.keepalive.data.KeepAliveRecord
import com.esim.keepalive.data.NetworkType
import com.esim.keepalive.data.RepoConfig
import com.esim.keepalive.data.TrafficStatsRepository
import com.esim.keepalive.data.TrafficSummary
import com.esim.keepalive.network.CellularNetworkHelper
import com.esim.keepalive.network.GitHubPayloadDownloader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class KeepAliveUiState(
    val selectedTierKb: Int = 100,
    val customKbInput: String = "",
    val isCustomMode: Boolean = false,
    val forceCellular: Boolean = true,
    val preciseMode: Boolean = true,
    val repoConfig: RepoConfig = RepoConfig(),
    val advancedConfig: AdvancedConfig = AdvancedConfig(),
    val currentNetwork: NetworkType = NetworkType.NONE,
    val summary: TrafficSummary = TrafficSummary(),
    val history: List<KeepAliveRecord> = emptyList(),
    val isDownloading: Boolean = false,
    val progressBytes: Long = 0L,
    val targetBytes: Long = 0L,
    val statusMessage: String? = null,
    val lastRunSuccess: Boolean? = null
)

class KeepAliveViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TrafficStatsRepository(application)
    private val cellularHelper = CellularNetworkHelper(application)
    private val downloader = GitHubPayloadDownloader(cellularHelper)

    private val _uiState = MutableStateFlow(KeepAliveUiState())
    val uiState: StateFlow<KeepAliveUiState> = _uiState.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        val savedKb = repository.getSelectedTierKb()
        val isPreset = com.esim.keepalive.data.TrafficTier.findPreset(savedKb) != null
        _uiState.update {
            it.copy(
                selectedTierKb = savedKb,
                isCustomMode = !isPreset,
                customKbInput = if (!isPreset) savedKb.toString() else it.customKbInput,
                forceCellular = repository.isForceCellular(),
                preciseMode = repository.isPreciseTrafficMode(),
                repoConfig = repository.loadRepoConfig(),
                advancedConfig = repository.loadAdvancedConfig(),
                currentNetwork = cellularHelper.getCurrentNetworkType(),
                summary = repository.getSummary(),
                history = repository.loadHistory()
            )
        }
    }

    fun refreshNetwork() {
        _uiState.update {
            it.copy(currentNetwork = cellularHelper.getCurrentNetworkType())
        }
    }

    fun selectPresetTier(kb: Int) {
        repository.setSelectedTierKb(kb)
        _uiState.update {
            it.copy(
                selectedTierKb = kb,
                isCustomMode = false,
                statusMessage = null
            )
        }
    }

    fun enableCustomMode() {
        _uiState.update { it.copy(isCustomMode = true, statusMessage = null) }
    }

    fun updateCustomKb(input: String) {
        val filtered = input.filter { it.isDigit() }.take(5)
        val parsed = filtered.toIntOrNull()
        if (parsed != null && parsed in 1..10240) {
            repository.setSelectedTierKb(parsed)
        }
        _uiState.update {
            it.copy(
                isCustomMode = true,
                customKbInput = filtered,
                selectedTierKb = parsed ?: it.selectedTierKb
            )
        }
    }

    fun setForceCellular(force: Boolean) {
        repository.setForceCellular(force)
        _uiState.update { it.copy(forceCellular = force) }
    }

    fun setPreciseMode(enabled: Boolean) {
        repository.setPreciseTrafficMode(enabled)
        _uiState.update { it.copy(preciseMode = enabled) }
    }

    fun updateRepoConfig(ownerRepo: String, branch: String, baseUrl: String) {
        val newConfig = RepoConfig(
            ownerRepo = ownerRepo.trim(),
            branch = branch.trim().ifBlank { RepoConfig.DEFAULT_BRANCH },
            baseUrl = baseUrl.trim().ifBlank { RepoConfig.DEFAULT_RAW_BASE_URL }
        )
        repository.saveRepoConfig(newConfig)
        _uiState.update {
            it.copy(
                repoConfig = newConfig,
                statusMessage = "仓库配置已保存",
                lastRunSuccess = true
            )
        }
    }

    fun updateAdvancedConfig(config: AdvancedConfig) {
        val safe = config.sanitized()
        repository.saveAdvancedConfig(safe)
        _uiState.update {
            it.copy(
                advancedConfig = safe,
                statusMessage = "高级控流参数已保存",
                lastRunSuccess = true
            )
        }
    }

    fun startKeepAlive() {
        val state = _uiState.value
        if (state.isDownloading) return

        val targetKb = if (state.isCustomMode) {
            state.customKbInput.toIntOrNull() ?: 0
        } else {
            state.selectedTierKb
        }

        if (targetKb !in 1..10240) {
            _uiState.update {
                it.copy(
                    statusMessage = "请输入 1 到 10240 之间的有效 KB 数值",
                    lastRunSuccess = false
                )
            }
            return
        }

        val targetBytes = targetKb.toLong() * 1024L
        _uiState.update {
            it.copy(
                isDownloading = true,
                progressBytes = 0L,
                targetBytes = targetBytes,
                statusMessage = "正在从 GitHub 下载 ${targetKb} KB...",
                lastRunSuccess = null
            )
        }

        viewModelScope.launch {
            val result = downloader.download(
                config = state.repoConfig,
                targetKb = targetKb,
                forceCellular = state.forceCellular,
                preciseMode = state.preciseMode,
                advancedConfig = state.advancedConfig
            ) { downloaded, _ ->
                _uiState.update { it.copy(progressBytes = downloaded) }
            }

            val record = KeepAliveRecord(
                id = System.currentTimeMillis(),
                timestampMs = System.currentTimeMillis(),
                targetKb = result.targetKb,
                payloadBytes = result.payloadBytes,
                actualRxBytes = result.actualRxBytes,
                actualTxBytes = result.actualTxBytes,
                networkType = result.networkType.displayName,
                success = result.success,
                message = result.message
            )
            repository.recordRun(record)

            _uiState.update {
                it.copy(
                    isDownloading = false,
                    progressBytes = if (result.success) result.payloadBytes else 0L,
                    currentNetwork = cellularHelper.getCurrentNetworkType(),
                    summary = repository.getSummary(),
                    history = repository.loadHistory(),
                    statusMessage = result.message,
                    lastRunSuccess = result.success
                )
            }
        }
    }

    fun resetStats() {
        repository.resetAllStats()
        _uiState.update {
            it.copy(
                summary = repository.getSummary(),
                history = emptyList(),
                statusMessage = "流量统计与历史记录已清零",
                lastRunSuccess = true
            )
        }
    }
}
