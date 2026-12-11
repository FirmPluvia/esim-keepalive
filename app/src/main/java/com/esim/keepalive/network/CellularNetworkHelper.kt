package com.esim.keepalive.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.esim.keepalive.data.NetworkType
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class CellularNetworkHelper(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun getCurrentNetworkType(): NetworkType {
        val activeNetwork = connectivityManager.activeNetwork ?: return NetworkType.NONE
        val caps = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return NetworkType.NONE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            else -> NetworkType.OTHER
        }
    }

    suspend fun <T> withCellularNetwork(
        timeoutMs: Long = 10_000L,
        block: suspend (Network) -> T
    ): T {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        var callbackRef: ConnectivityManager.NetworkCallback? = null
        return try {
            val network = withTimeout(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    val callback = object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            if (cont.isActive) {
                                cont.resume(network)
                            }
                        }

                        override fun onUnavailable() {
                            if (cont.isActive) {
                                cont.resumeWithException(
                                    IllegalStateException("蜂窝移动网络不可用，请确认已开启移动数据并启用 eSIM")
                                )
                            }
                        }
                    }
                    callbackRef = callback
                    try {
                        connectivityManager.requestNetwork(request, callback, timeoutMs.toInt())
                    } catch (e: Exception) {
                        if (cont.isActive) {
                            cont.resumeWithException(e)
                        }
                    }
                }
            }
            block(network)
        } finally {
            callbackRef?.let {
                try {
                    connectivityManager.unregisterNetworkCallback(it)
                } catch (_: Exception) {
                }
            }
        }
    }
}
