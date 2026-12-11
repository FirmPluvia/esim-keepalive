package com.esim.keepalive.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class TrafficStatsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var sessionRxBytes: Long = 0L
    private var sessionTxBytes: Long = 0L
    private var sessionPayloadBytes: Long = 0L
    private var sessionRunCount: Int = 0
    private var lastRunPayloadBytes: Long = 0L
    private var lastRunRxBytes: Long = 0L
    private var lastRunTxBytes: Long = 0L

    fun loadRepoConfig(): RepoConfig {
        return RepoConfig(
            ownerRepo = prefs.getString(KEY_OWNER_REPO, RepoConfig.DEFAULT_OWNER_REPO)
                ?: RepoConfig.DEFAULT_OWNER_REPO,
            branch = prefs.getString(KEY_BRANCH, RepoConfig.DEFAULT_BRANCH)
                ?: RepoConfig.DEFAULT_BRANCH,
            baseUrl = prefs.getString(KEY_BASE_URL, RepoConfig.DEFAULT_RAW_BASE_URL)
                ?: RepoConfig.DEFAULT_RAW_BASE_URL
        )
    }

    fun saveRepoConfig(config: RepoConfig) {
        prefs.edit()
            .putString(KEY_OWNER_REPO, config.ownerRepo.trim())
            .putString(KEY_BRANCH, config.branch.trim())
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .apply()
    }

    fun loadAdvancedConfig(): AdvancedConfig {
        return AdvancedConfig(
            minOverheadBytes = prefs.getLong(
                KEY_ADV_MIN_OVERHEAD,
                AdvancedConfig.DEFAULT_MIN_OVERHEAD_BYTES
            ),
            protocolEfficiency = prefs.getFloat(
                KEY_ADV_EFFICIENCY,
                AdvancedConfig.DEFAULT_PROTOCOL_EFFICIENCY.toFloat()
            ).toDouble(),
            cutoffMarginBytes = prefs.getLong(
                KEY_ADV_CUTOFF_MARGIN,
                AdvancedConfig.DEFAULT_CUTOFF_MARGIN_BYTES
            ),
            readBufferBytes = prefs.getInt(
                KEY_ADV_READ_BUFFER,
                AdvancedConfig.DEFAULT_READ_BUFFER_BYTES
            ),
            timeoutSeconds = prefs.getInt(
                KEY_ADV_TIMEOUT_SEC,
                AdvancedConfig.DEFAULT_TIMEOUT_SECONDS
            )
        ).sanitized()
    }

    fun saveAdvancedConfig(config: AdvancedConfig) {
        val safe = config.sanitized()
        prefs.edit()
            .putLong(KEY_ADV_MIN_OVERHEAD, safe.minOverheadBytes)
            .putFloat(KEY_ADV_EFFICIENCY, safe.protocolEfficiency.toFloat())
            .putLong(KEY_ADV_CUTOFF_MARGIN, safe.cutoffMarginBytes)
            .putInt(KEY_ADV_READ_BUFFER, safe.readBufferBytes)
            .putInt(KEY_ADV_TIMEOUT_SEC, safe.timeoutSeconds)
            .apply()
    }

    fun isForceCellular(): Boolean = prefs.getBoolean(KEY_FORCE_CELLULAR, true)

    fun setForceCellular(force: Boolean) {
        prefs.edit().putBoolean(KEY_FORCE_CELLULAR, force).apply()
    }

    fun isPreciseTrafficMode(): Boolean = prefs.getBoolean(KEY_PRECISE_TRAFFIC_MODE, true)

    fun setPreciseTrafficMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRECISE_TRAFFIC_MODE, enabled).apply()
    }

    fun getSelectedTierKb(): Int = prefs.getInt(KEY_SELECTED_TIER_KB, 100)

    fun setSelectedTierKb(kb: Int) {
        prefs.edit().putInt(KEY_SELECTED_TIER_KB, kb).apply()
    }

    fun getSummary(): TrafficSummary {
        return TrafficSummary(
            lastRunPayloadBytes = lastRunPayloadBytes,
            lastRunRxBytes = lastRunRxBytes,
            lastRunTxBytes = lastRunTxBytes,
            sessionRxBytes = sessionRxBytes,
            sessionTxBytes = sessionTxBytes,
            sessionPayloadBytes = sessionPayloadBytes,
            sessionRunCount = sessionRunCount,
            totalRxBytes = prefs.getLong(KEY_TOTAL_RX_BYTES, 0L),
            totalTxBytes = prefs.getLong(KEY_TOTAL_TX_BYTES, 0L),
            totalPayloadBytes = prefs.getLong(KEY_TOTAL_PAYLOAD_BYTES, 0L),
            totalSuccessCount = prefs.getInt(KEY_TOTAL_SUCCESS_COUNT, 0),
            lastSuccessTimestampMs = prefs.getLong(KEY_LAST_SUCCESS_TS, 0L)
        )
    }

    fun recordRun(record: KeepAliveRecord) {
        lastRunPayloadBytes = record.payloadBytes
        lastRunRxBytes = record.actualRxBytes
        lastRunTxBytes = record.actualTxBytes

        sessionRxBytes += record.actualRxBytes
        sessionTxBytes += record.actualTxBytes
        sessionPayloadBytes += record.payloadBytes
        sessionRunCount += 1

        val totalRx = prefs.getLong(KEY_TOTAL_RX_BYTES, 0L) + record.actualRxBytes
        val totalTx = prefs.getLong(KEY_TOTAL_TX_BYTES, 0L) + record.actualTxBytes
        val totalPayload = prefs.getLong(KEY_TOTAL_PAYLOAD_BYTES, 0L) + record.payloadBytes
        val totalSuccess = prefs.getInt(KEY_TOTAL_SUCCESS_COUNT, 0) + if (record.success) 1 else 0
        val lastSuccessTs = if (record.success) {
            record.timestampMs
        } else {
            prefs.getLong(KEY_LAST_SUCCESS_TS, 0L)
        }

        val updatedHistory = (listOf(record) + loadHistory()).take(MAX_HISTORY_ITEMS)

        prefs.edit()
            .putLong(KEY_TOTAL_RX_BYTES, totalRx)
            .putLong(KEY_TOTAL_TX_BYTES, totalTx)
            .putLong(KEY_TOTAL_PAYLOAD_BYTES, totalPayload)
            .putInt(KEY_TOTAL_SUCCESS_COUNT, totalSuccess)
            .putLong(KEY_LAST_SUCCESS_TS, lastSuccessTs)
            .putString(KEY_HISTORY_JSON, serializeHistory(updatedHistory))
            .apply()
    }

    fun loadHistory(): List<KeepAliveRecord> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        KeepAliveRecord(
                            id = obj.getLong("id"),
                            timestampMs = obj.getLong("timestampMs"),
                            targetKb = obj.getInt("targetKb"),
                            payloadBytes = obj.getLong("payloadBytes"),
                            actualRxBytes = obj.getLong("actualRxBytes"),
                            actualTxBytes = obj.getLong("actualTxBytes"),
                            networkType = obj.getString("networkType"),
                            success = obj.getBoolean("success"),
                            message = obj.getString("message")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun resetAllStats() {
        sessionRxBytes = 0L
        sessionTxBytes = 0L
        sessionPayloadBytes = 0L
        sessionRunCount = 0
        lastRunPayloadBytes = 0L
        lastRunRxBytes = 0L
        lastRunTxBytes = 0L

        prefs.edit()
            .remove(KEY_TOTAL_RX_BYTES)
            .remove(KEY_TOTAL_TX_BYTES)
            .remove(KEY_TOTAL_PAYLOAD_BYTES)
            .remove(KEY_TOTAL_SUCCESS_COUNT)
            .remove(KEY_LAST_SUCCESS_TS)
            .remove(KEY_HISTORY_JSON)
            .apply()
    }

    private fun serializeHistory(records: List<KeepAliveRecord>): String {
        val array = JSONArray()
        records.forEach { rec ->
            val obj = JSONObject().apply {
                put("id", rec.id)
                put("timestampMs", rec.timestampMs)
                put("targetKb", rec.targetKb)
                put("payloadBytes", rec.payloadBytes)
                put("actualRxBytes", rec.actualRxBytes)
                put("actualTxBytes", rec.actualTxBytes)
                put("networkType", rec.networkType)
                put("success", rec.success)
                put("message", rec.message)
            }
            array.put(obj)
        }
        return array.toString()
    }

    companion object {
        private const val PREFS_NAME = "esim_keepalive_prefs"
        private const val MAX_HISTORY_ITEMS = 30

        private const val KEY_OWNER_REPO = "repo_owner_name"
        private const val KEY_BRANCH = "repo_branch"
        private const val KEY_BASE_URL = "raw_base_url"
        private const val KEY_FORCE_CELLULAR = "force_cellular"
        private const val KEY_PRECISE_TRAFFIC_MODE = "precise_traffic_mode"
        private const val KEY_SELECTED_TIER_KB = "selected_tier_kb"

        private const val KEY_ADV_MIN_OVERHEAD = "adv_min_overhead"
        private const val KEY_ADV_EFFICIENCY = "adv_efficiency"
        private const val KEY_ADV_CUTOFF_MARGIN = "adv_cutoff_margin"
        private const val KEY_ADV_READ_BUFFER = "adv_read_buffer"
        private const val KEY_ADV_TIMEOUT_SEC = "adv_timeout_sec"

        private const val KEY_TOTAL_RX_BYTES = "total_rx_bytes"
        private const val KEY_TOTAL_TX_BYTES = "total_tx_bytes"
        private const val KEY_TOTAL_PAYLOAD_BYTES = "total_payload_bytes"
        private const val KEY_TOTAL_SUCCESS_COUNT = "total_success_count"
        private const val KEY_LAST_SUCCESS_TS = "last_success_ts"
        private const val KEY_HISTORY_JSON = "history_json"
    }
}
