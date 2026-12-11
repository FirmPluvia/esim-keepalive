package com.esim.keepalive.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.esim.keepalive.data.AdvancedConfig
import com.esim.keepalive.data.KeepAliveRecord
import com.esim.keepalive.data.NetworkType
import com.esim.keepalive.data.RepoConfig
import com.esim.keepalive.data.TrafficFormatter
import com.esim.keepalive.data.TrafficTier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: KeepAliveViewModel) {
    val state by viewModel.uiState.collectAsState()
    var showRepoDialog by remember { mutableStateOf(false) }
    var showAdvancedDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SimCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("eSIM 保号助手", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshNetwork() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新网络状态")
                    }
                    IconButton(onClick = { showAdvancedDialog = true }) {
                        Icon(Icons.Default.Tune, contentDescription = "高级设置")
                    }
                    IconButton(onClick = { showRepoDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "GitHub 仓库设置")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                NetworkStatusBanner(
                    networkType = state.currentNetwork,
                    repoConfig = state.repoConfig,
                    onEditRepo = { showRepoDialog = true }
                )
            }

            item {
                TrafficStatsCard(
                    state = state,
                    onResetClick = { showResetDialog = true }
                )
            }

            item {
                TierSelectorCard(
                    selectedTierKb = state.selectedTierKb,
                    isCustomMode = state.isCustomMode,
                    customKbInput = state.customKbInput,
                    onSelectPreset = viewModel::selectPresetTier,
                    onEnableCustom = viewModel::enableCustomMode,
                    onCustomInputChange = viewModel::updateCustomKb
                )
            }

            item {
                ForceCellularCard(
                    forceCellular = state.forceCellular,
                    onToggleCellular = viewModel::setForceCellular,
                    preciseMode = state.preciseMode,
                    onTogglePrecise = viewModel::setPreciseMode,
                    advancedConfig = state.advancedConfig,
                    onOpenAdvanced = { showAdvancedDialog = true }
                )
            }

            item {
                ActionButtonCard(
                    state = state,
                    onStart = viewModel::startKeepAlive
                )
            }

            if (state.history.isNotEmpty()) {
                item {
                    Text(
                        text = "最近保号记录 (${state.history.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(state.history, key = { it.id }) { record ->
                    HistoryRecordItem(record)
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showRepoDialog) {
        RepoConfigDialog(
            initialConfig = state.repoConfig,
            onDismiss = { showRepoDialog = false },
            onSave = { ownerRepo, branch, baseUrl ->
                viewModel.updateRepoConfig(ownerRepo, branch, baseUrl)
                showRepoDialog = false
            }
        )
    }

    if (showAdvancedDialog) {
        AdvancedSettingsDialog(
            initialConfig = state.advancedConfig,
            onDismiss = { showAdvancedDialog = false },
            onSave = { newConfig ->
                viewModel.updateAdvancedConfig(newConfig)
                showAdvancedDialog = false
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("清零流量统计") },
            text = { Text("确定要清空本应用的本次流量、总用流量及历史记录吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetStats()
                        showResetDialog = false
                    }
                ) {
                    Text("确定清零", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun NetworkStatusBanner(
    networkType: NetworkType,
    repoConfig: RepoConfig,
    onEditRepo: () -> Unit
) {
    val isCellular = networkType == NetworkType.CELLULAR
    val icon = when (networkType) {
        NetworkType.CELLULAR -> Icons.Default.CellTower
        NetworkType.WIFI -> Icons.Default.Wifi
        else -> Icons.Default.ErrorOutline
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isCellular) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isCellular) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "当前默认网络: ${networkType.displayName}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "仓库: ${repoConfig.ownerRepo} (${repoConfig.branch})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(onClick = onEditRepo) {
                Text("修改")
            }
        }
    }
}

@Composable
private fun TrafficStatsCard(
    state: KeepAliveUiState,
    onResetClick: () -> Unit
) {
    val summary = state.summary
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "应用流量统计 (UID 实测)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onResetClick, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "清零统计",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatBox(
                    title = "本次启动会话",
                    mainValue = TrafficFormatter.formatBytes(summary.sessionTotalBytes),
                    subValue = "文件 ${TrafficFormatter.formatBytes(summary.sessionPayloadBytes)} · ${summary.sessionRunCount} 次",
                    modifier = Modifier.weight(1f)
                )
                StatBox(
                    title = "历史总用流量",
                    mainValue = TrafficFormatter.formatBytes(summary.totalBytes),
                    subValue = "成功 ${summary.totalSuccessCount} 次",
                    modifier = Modifier.weight(1f)
                )
            }

            if (summary.lastRunTotalBytes > 0 || summary.lastSuccessTimestampMs > 0) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "最近一次: ${TrafficFormatter.formatBytes(summary.lastRunTotalBytes)} (下行 ${TrafficFormatter.formatBytes(summary.lastRunRxBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (summary.lastSuccessTimestampMs > 0) {
                        Text(
                            text = formatShortTime(summary.lastSuccessTimestampMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBox(
    title: String,
    mainValue: String,
    subValue: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = mainValue,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subValue,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TierSelectorCard(
    selectedTierKb: Int,
    isCustomMode: Boolean,
    customKbInput: String,
    onSelectPreset: (Int) -> Unit,
    onEnableCustom: () -> Unit,
    onCustomInputChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "选择消耗流量档位",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "通过下载 GitHub 仓库对应大小的二进制文件精确消耗流量",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            val rows = TrafficTier.PRESETS.chunked(3)
            rows.forEach { rowTiers ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowTiers.forEach { tier ->
                        val selected = !isCustomMode && selectedTierKb == tier.kb
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPreset(tier.kb) },
                            label = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(tier.label, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        tier.subtitle,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = isCustomMode,
                    onClick = onEnableCustom,
                    label = { Text("自定义 KB") }
                )
                if (isCustomMode) {
                    OutlinedTextField(
                        value = customKbInput,
                        onValueChange = onCustomInputChange,
                        label = { Text("1 - 10240 KB") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ForceCellularCard(
    forceCellular: Boolean,
    onToggleCellular: (Boolean) -> Unit,
    preciseMode: Boolean,
    onTogglePrecise: (Boolean) -> Unit,
    advancedConfig: AdvancedConfig,
    onOpenAdvanced: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "强制使用蜂窝移动数据",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "即使连着 Wi-Fi，也绑定蜂窝网卡发送请求，确保消耗 eSIM 流量",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(checked = forceCellular, onCheckedChange = onToggleCellular)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "精准控流模式 (按实测总流量)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "自动扣除 TLS/TCP 协议开销并实时监测 UID 流量（当前补偿 ${advancedConfig.minOverheadBytes} B · 系数 ${String.format(Locale.US, "%.3f", advancedConfig.protocolEfficiency)}）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(checked = preciseMode, onCheckedChange = onTogglePrecise)
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onOpenAdvanced,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("高级控流参数设置")
            }
        }
    }
}

@Composable
private fun ActionButtonCard(
    state: KeepAliveUiState,
    onStart: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = onStart,
            enabled = !state.isDownloading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (state.isDownloading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("正在下载 (${TrafficFormatter.formatBytes(state.progressBytes)})")
            } else {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                val kbLabel = if (state.isCustomMode) {
                    "${state.customKbInput.ifBlank { "0" }} KB"
                } else {
                    "${state.selectedTierKb} KB"
                }
                Text("立即执行保号 ($kbLabel)", fontWeight = FontWeight.Bold)
            }
        }

        if (state.isDownloading && state.targetBytes > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (state.progressBytes.toFloat() / state.targetBytes.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        state.statusMessage?.let { msg ->
            Spacer(modifier = Modifier.height(8.dp))
            val isSuccess = state.lastRunSuccess == true
            val isError = state.lastRunSuccess == false
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when {
                    isSuccess -> MaterialTheme.colorScheme.primaryContainer
                    isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRecordItem(record: KeepAliveRecord) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (record.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = if (record.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "${record.targetKb} KB 档位 · ${record.networkType}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${formatShortTime(record.timestampMs)} · ${record.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = TrafficFormatter.formatBytes(record.totalActualBytes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun RepoConfigDialog(
    initialConfig: RepoConfig,
    onDismiss: () -> Unit,
    onSave: (ownerRepo: String, branch: String, baseUrl: String) -> Unit
) {
    var ownerRepo by remember { mutableStateOf(initialConfig.ownerRepo) }
    var branch by remember { mutableStateOf(initialConfig.branch) }
    var baseUrl by remember { mutableStateOf(initialConfig.baseUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("GitHub 仓库配置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "应用将从该仓库的 payloads/ 目录下载对应 KB 文件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = ownerRepo,
                    onValueChange = { ownerRepo = it },
                    label = { Text("仓库 (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text("分支 (如 main)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Raw 基础 URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { baseUrl = RepoConfig.DEFAULT_RAW_BASE_URL },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("恢复默认 raw.githubusercontent.com")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(ownerRepo, branch, baseUrl) }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun AdvancedSettingsDialog(
    initialConfig: AdvancedConfig,
    onDismiss: () -> Unit,
    onSave: (AdvancedConfig) -> Unit
) {
    var minOverheadInput by remember { mutableStateOf(initialConfig.minOverheadBytes.toString()) }
    var efficiencyInput by remember {
        mutableStateOf(String.format(Locale.US, "%.3f", initialConfig.protocolEfficiency))
    }
    var cutoffMarginInput by remember { mutableStateOf(initialConfig.cutoffMarginBytes.toString()) }
    var readBufferInput by remember { mutableStateOf(initialConfig.readBufferBytes.toString()) }
    var timeoutInput by remember { mutableStateOf(initialConfig.timeoutSeconds.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("高级设置 (控流参数)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "可微调精准控流模式的协议补偿与缓冲参数，超出合理范围会自动限制。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = minOverheadInput,
                    onValueChange = { minOverheadInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("固定协议开销补偿 (Bytes, 0~50000)") },
                    supportingText = { Text("默认 4500 B（用于扣除 TLS/HTTP 握手头）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = efficiencyInput,
                    onValueChange = { ch ->
                        efficiencyInput = ch.filter { it.isDigit() || it == '.' }
                    },
                    label = { Text("传输效率系数 (0.500 ~ 1.000)") },
                    supportingText = { Text("默认 0.955（越低则请求 Body 越小）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cutoffMarginInput,
                    onValueChange = { cutoffMarginInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("截断提前余量 (Bytes, 0~16384)") },
                    supportingText = { Text("默认 512 B（UID 流量接近目标时提前断开）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = readBufferInput,
                    onValueChange = { readBufferInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("读取缓冲区大小 (Bytes, 256~16384)") },
                    supportingText = { Text("默认 1024 B（越小检测越频繁）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeoutInput,
                    onValueChange = { timeoutInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("网络超时时间 (秒, 5~60)") },
                    supportingText = { Text("默认 15 秒") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        minOverheadInput = AdvancedConfig.DEFAULT_MIN_OVERHEAD_BYTES.toString()
                        efficiencyInput = String.format(
                            Locale.US,
                            "%.3f",
                            AdvancedConfig.DEFAULT_PROTOCOL_EFFICIENCY
                        )
                        cutoffMarginInput = AdvancedConfig.DEFAULT_CUTOFF_MARGIN_BYTES.toString()
                        readBufferInput = AdvancedConfig.DEFAULT_READ_BUFFER_BYTES.toString()
                        timeoutInput = AdvancedConfig.DEFAULT_TIMEOUT_SECONDS.toString()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("恢复默认参数")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val config = AdvancedConfig(
                        minOverheadBytes = minOverheadInput.toLongOrNull()
                            ?: AdvancedConfig.DEFAULT_MIN_OVERHEAD_BYTES,
                        protocolEfficiency = efficiencyInput.toDoubleOrNull()
                            ?: AdvancedConfig.DEFAULT_PROTOCOL_EFFICIENCY,
                        cutoffMarginBytes = cutoffMarginInput.toLongOrNull()
                            ?: AdvancedConfig.DEFAULT_CUTOFF_MARGIN_BYTES,
                        readBufferBytes = readBufferInput.toIntOrNull()
                            ?: AdvancedConfig.DEFAULT_READ_BUFFER_BYTES,
                        timeoutSeconds = timeoutInput.toIntOrNull()
                            ?: AdvancedConfig.DEFAULT_TIMEOUT_SECONDS
                    ).sanitized()
                    onSave(config)
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private fun formatShortTime(timestampMs: Long): String {
    val sdf = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(timestampMs))
}
