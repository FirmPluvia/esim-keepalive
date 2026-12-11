package com.esim.keepalive.data

data class TrafficTier(
    val kb: Int,
    val label: String,
    val subtitle: String,
    val fileName: String
) {
    companion object {
        val PRESETS = listOf(
            TrafficTier(10, "10 KB", "极省保号", "payloads/10kb.bin"),
            TrafficTier(50, "50 KB", "轻量保号", "payloads/50kb.bin"),
            TrafficTier(100, "100 KB", "标准保号", "payloads/100kb.bin"),
            TrafficTier(256, "256 KB", "稳妥保号", "payloads/256kb.bin"),
            TrafficTier(512, "512 KB", "进阶保号", "payloads/512kb.bin"),
            TrafficTier(1024, "1 MB", "1024 KB", "payloads/1024kb.bin")
        )

        fun findPreset(kb: Int): TrafficTier? = PRESETS.firstOrNull { it.kb == kb }
    }
}

enum class NetworkType(val displayName: String) {
    CELLULAR("蜂窝移动数据"),
    WIFI("Wi-Fi"),
    OTHER("其他网络"),
    NONE("无网络连接")
}

data class RepoConfig(
    val ownerRepo: String = DEFAULT_OWNER_REPO,
    val branch: String = DEFAULT_BRANCH,
    val baseUrl: String = DEFAULT_RAW_BASE_URL
) {
    fun buildRawUrl(filePath: String, cacheBuster: Long? = null): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanRepo = ownerRepo.trim().trim('/')
        val cleanBranch = branch.trim().trim('/')
        val cleanPath = filePath.trim().trimStart('/')
        val url = "$cleanBase/$cleanRepo/$cleanBranch/$cleanPath"
        return if (cacheBuster != null) "$url?t=$cacheBuster" else url
    }

    fun isValid(): Boolean {
        val parts = ownerRepo.trim().trim('/').split("/")
        return parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank() &&
            branch.isNotBlank() && (baseUrl.startsWith("https://") || baseUrl.startsWith("http://"))
    }

    companion object {
        const val DEFAULT_OWNER_REPO = "FirmPluvia/esim-keepalive"
        const val DEFAULT_BRANCH = "main"
        const val DEFAULT_RAW_BASE_URL = "https://raw.githubusercontent.com"
    }
}

data class KeepAliveRecord(
    val id: Long,
    val timestampMs: Long,
    val targetKb: Int,
    val payloadBytes: Long,
    val actualRxBytes: Long,
    val actualTxBytes: Long,
    val networkType: String,
    val success: Boolean,
    val message: String
) {
    val totalActualBytes: Long
        get() = actualRxBytes + actualTxBytes
}

data class TrafficSummary(
    val lastRunPayloadBytes: Long = 0L,
    val lastRunRxBytes: Long = 0L,
    val lastRunTxBytes: Long = 0L,
    val sessionRxBytes: Long = 0L,
    val sessionTxBytes: Long = 0L,
    val sessionPayloadBytes: Long = 0L,
    val sessionRunCount: Int = 0,
    val totalRxBytes: Long = 0L,
    val totalTxBytes: Long = 0L,
    val totalPayloadBytes: Long = 0L,
    val totalSuccessCount: Int = 0,
    val lastSuccessTimestampMs: Long = 0L
) {
    val lastRunTotalBytes: Long get() = lastRunRxBytes + lastRunTxBytes
    val sessionTotalBytes: Long get() = sessionRxBytes + sessionTxBytes
    val totalBytes: Long get() = totalRxBytes + totalTxBytes
}

object TrafficFormatter {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format("%.2f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
            else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

data class AdvancedConfig(
    val minOverheadBytes: Long = DEFAULT_MIN_OVERHEAD_BYTES,
    val protocolEfficiency: Double = DEFAULT_PROTOCOL_EFFICIENCY,
    val cutoffMarginBytes: Long = DEFAULT_CUTOFF_MARGIN_BYTES,
    val readBufferBytes: Int = DEFAULT_READ_BUFFER_BYTES,
    val timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS
) {
    fun sanitized(): AdvancedConfig = AdvancedConfig(
        minOverheadBytes = minOverheadBytes.coerceIn(0L, 50_000L),
        protocolEfficiency = protocolEfficiency.coerceIn(0.50, 1.00),
        cutoffMarginBytes = cutoffMarginBytes.coerceIn(0L, 16_384L),
        readBufferBytes = readBufferBytes.coerceIn(256, 16_384),
        timeoutSeconds = timeoutSeconds.coerceIn(5, 60)
    )

    companion object {
        const val DEFAULT_MIN_OVERHEAD_BYTES = 4500L
        const val DEFAULT_PROTOCOL_EFFICIENCY = 0.955
        const val DEFAULT_CUTOFF_MARGIN_BYTES = 512L
        const val DEFAULT_READ_BUFFER_BYTES = 1024
        const val DEFAULT_TIMEOUT_SECONDS = 15
    }
}

object TrafficBudgetCalculator {
    fun estimateBodyBytesForTotalTraffic(
        targetTotalBytes: Long,
        config: AdvancedConfig = AdvancedConfig()
    ): Long {
        val safe = config.sanitized()
        if (targetTotalBytes <= safe.minOverheadBytes + 500L) {
            return 1L
        }
        return ((targetTotalBytes - safe.minOverheadBytes) * safe.protocolEfficiency)
            .toLong()
            .coerceAtLeast(1L)
    }
}
