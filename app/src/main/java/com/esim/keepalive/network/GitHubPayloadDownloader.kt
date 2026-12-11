package com.esim.keepalive.network

import android.net.Network
import android.net.TrafficStats
import android.os.Process
import com.esim.keepalive.data.AdvancedConfig
import com.esim.keepalive.data.NetworkType
import com.esim.keepalive.data.RepoConfig
import com.esim.keepalive.data.TrafficBudgetCalculator
import com.esim.keepalive.data.TrafficTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class DownloadResult(
    val success: Boolean,
    val targetKb: Int,
    val payloadBytes: Long,
    val actualRxBytes: Long,
    val actualTxBytes: Long,
    val networkType: NetworkType,
    val message: String
)

class GitHubPayloadDownloader(
    private val cellularHelper: CellularNetworkHelper
) {

    suspend fun download(
        config: RepoConfig,
        targetKb: Int,
        forceCellular: Boolean,
        preciseMode: Boolean,
        advancedConfig: AdvancedConfig = AdvancedConfig(),
        onProgress: (downloadedBytes: Long, totalTargetBytes: Long) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        if (!config.isValid()) {
            return@withContext DownloadResult(
                success = false,
                targetKb = targetKb,
                payloadBytes = 0L,
                actualRxBytes = 0L,
                actualTxBytes = 0L,
                networkType = cellularHelper.getCurrentNetworkType(),
                message = "GitHub 仓库配置无效，请检查 owner/repo 格式"
            )
        }

        val safeAdv = advancedConfig.sanitized()
        val timeoutMs = safeAdv.timeoutSeconds * 1000L
        val uid = Process.myUid()
        val startRx = safeUidRxBytes(uid)
        val startTx = safeUidTxBytes(uid)
        val targetTotalBytes = targetKb.toLong() * 1024L

        try {
            val (downloadedBytes, usedNetwork) = if (forceCellular) {
                cellularHelper.withCellularNetwork(timeoutMs = timeoutMs) { cellularNetwork ->
                    val bytes = executeDownload(
                        config = config,
                        targetKb = targetKb,
                        targetTotalBytes = targetTotalBytes,
                        preciseMode = preciseMode,
                        adv = safeAdv,
                        uid = uid,
                        startRx = startRx,
                        startTx = startTx,
                        network = cellularNetwork,
                        onProgress = onProgress
                    )
                    bytes to NetworkType.CELLULAR
                }
            } else {
                val activeType = cellularHelper.getCurrentNetworkType()
                if (activeType == NetworkType.NONE) {
                    throw IOException("当前无可用网络连接")
                }
                val bytes = executeDownload(
                    config = config,
                    targetKb = targetKb,
                    targetTotalBytes = targetTotalBytes,
                    preciseMode = preciseMode,
                    adv = safeAdv,
                    uid = uid,
                    startRx = startRx,
                    startTx = startTx,
                    network = null,
                    onProgress = onProgress
                )
                bytes to activeType
            }

            val endRx = safeUidRxBytes(uid)
            val endTx = safeUidTxBytes(uid)
            val deltaRx = if (startRx >= 0 && endRx >= startRx) endRx - startRx else downloadedBytes
            val deltaTx = if (startTx >= 0 && endTx >= startTx) endTx - startTx else 0L

            val modeLabel = if (preciseMode) "精准控流" else "文件大小"
            DownloadResult(
                success = true,
                targetKb = targetKb,
                payloadBytes = downloadedBytes,
                actualRxBytes = deltaRx,
                actualTxBytes = deltaTx,
                networkType = usedNetwork,
                message = "保号流量消耗完成 (${usedNetwork.displayName} · $modeLabel)"
            )
        } catch (e: Exception) {
            val endRx = safeUidRxBytes(uid)
            val endTx = safeUidTxBytes(uid)
            val deltaRx = if (startRx >= 0 && endRx >= startRx) endRx - startRx else 0L
            val deltaTx = if (startTx >= 0 && endTx >= startTx) endTx - startTx else 0L

            DownloadResult(
                success = false,
                targetKb = targetKb,
                payloadBytes = 0L,
                actualRxBytes = deltaRx,
                actualTxBytes = deltaTx,
                networkType = cellularHelper.getCurrentNetworkType(),
                message = e.message ?: "下载失败"
            )
        }
    }

    private fun executeDownload(
        config: RepoConfig,
        targetKb: Int,
        targetTotalBytes: Long,
        preciseMode: Boolean,
        adv: AdvancedConfig,
        uid: Int,
        startRx: Long,
        startTx: Long,
        network: Network?,
        onProgress: (Long, Long) -> Unit
    ): Long {
        if (!preciseMode) {
            val preset = TrafficTier.findPreset(targetKb)
            if (preset != null) {
                val url = config.buildRawUrl(preset.fileName, System.currentTimeMillis())
                return downloadSingleRequest(
                    urlString = url,
                    maxBytesToRead = targetTotalBytes,
                    useRange = false,
                    adv = adv,
                    network = network,
                    trafficBudgetCheck = null
                ) { chunkTotal ->
                    onProgress(chunkTotal, targetTotalBytes)
                }
            }
        }

        val bodyBytesTarget = if (preciseMode) {
            TrafficBudgetCalculator.estimateBodyBytesForTotalTraffic(targetTotalBytes, adv)
        } else {
            targetTotalBytes
        }

        val trafficBudgetCheck: (() -> Boolean)? = if (preciseMode && startRx >= 0 && startTx >= 0) {
            {
                val curRx = safeUidRxBytes(uid)
                val curTx = safeUidTxBytes(uid)
                val used = (if (curRx >= startRx) curRx - startRx else 0L) +
                    (if (curTx >= startTx) curTx - startTx else 0L)
                used >= (targetTotalBytes - adv.cutoffMarginBytes).coerceAtLeast(0L)
            }
        } else {
            null
        }

        var remaining = bodyBytesTarget
        var totalDownloaded = 0L
        val maxChunk = 1024L * 1024L

        while (remaining > 0L) {
            if (trafficBudgetCheck?.invoke() == true) break

            val toFetch = minOf(remaining, maxChunk)
            val url = config.buildRawUrl("payloads/1024kb.bin", System.currentTimeMillis() + totalDownloaded)
            val fetched = downloadSingleRequest(
                urlString = url,
                maxBytesToRead = toFetch,
                useRange = toFetch < maxChunk,
                adv = adv,
                network = network,
                trafficBudgetCheck = trafficBudgetCheck
            ) { currentChunkRead ->
                val reportedProgress = if (preciseMode && startRx >= 0 && startTx >= 0) {
                    val curRx = safeUidRxBytes(uid)
                    val curTx = safeUidTxBytes(uid)
                    (if (curRx >= startRx) curRx - startRx else 0L) +
                        (if (curTx >= startTx) curTx - startTx else 0L)
                } else {
                    totalDownloaded + currentChunkRead
                }
                onProgress(reportedProgress, targetTotalBytes)
            }
            if (fetched <= 0L) break
            totalDownloaded += fetched
            remaining -= fetched
        }
        return totalDownloaded
    }

    private fun downloadSingleRequest(
        urlString: String,
        maxBytesToRead: Long,
        useRange: Boolean,
        adv: AdvancedConfig,
        network: Network?,
        trafficBudgetCheck: (() -> Boolean)?,
        onChunkProgress: (Long) -> Unit
    ): Long {
        val url = URL(urlString)
        val conn = (if (network != null) {
            network.openConnection(url)
        } else {
            url.openConnection()
        }) as HttpURLConnection

        val timeoutMs = adv.timeoutSeconds * 1000
        conn.apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate")
            setRequestProperty("Pragma", "no-cache")
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "eSIM-KeepAlive-Android/1.0")
            if (useRange && maxBytesToRead > 0) {
                setRequestProperty("Range", "bytes=0-${maxBytesToRead - 1}")
            }
        }

        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code: 请检查 GitHub 仓库与 payloads 文件是否存在")
            }

            val buffer = ByteArray(adv.readBufferBytes)
            var readTotal = 0L
            conn.inputStream.use { input ->
                while (readTotal < maxBytesToRead) {
                    if (trafficBudgetCheck?.invoke() == true && readTotal > 0L) {
                        break
                    }
                    val maxRead = minOf(buffer.size.toLong(), maxBytesToRead - readTotal).toInt()
                    val count = input.read(buffer, 0, maxRead)
                    if (count == -1) break
                    readTotal += count
                    onChunkProgress(readTotal)
                }
            }
            return readTotal
        } finally {
            conn.disconnect()
        }
    }

    private fun safeUidRxBytes(uid: Int): Long {
        val value = TrafficStats.getUidRxBytes(uid)
        return if (value == TrafficStats.UNSUPPORTED.toLong()) -1L else value
    }

    private fun safeUidTxBytes(uid: Int): Long {
        val value = TrafficStats.getUidTxBytes(uid)
        return if (value == TrafficStats.UNSUPPORTED.toLong()) -1L else value
    }
}
