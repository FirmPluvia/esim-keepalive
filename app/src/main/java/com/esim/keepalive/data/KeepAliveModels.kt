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
        const val DEFAULT_OWNER_REPO = "YOUR_GITHUB_USER/esim-keepalive"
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

object TrafficBudgetCalculator {
    private const val HANDSHAKE_OVERHEAD_BYTES = 8000L
    private const val PROTOCOL_EFFICIENCY = 0.93

    fun estimateBodyBytesForTotalTraffic(targetTotalBytes: Long): Long {
        if (targetTotalBytes <= HANDSHAKE_OVERHEAD_BYTES + 500L) {
            return 1L
        }
        return ((targetTotalBytes - HANDSHAKE_OVERHEAD_BYTES) * PROTOCOL_EFFICIENCY)
            .toLong()
            .coerceAtLeast(1L)
    }
}
