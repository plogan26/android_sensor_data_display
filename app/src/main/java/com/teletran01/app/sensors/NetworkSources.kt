package com.teletran01.app.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager

private const val MIN_VALID_WIFI_DBM = -126

class WifiSource(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val wifi = context.getSystemService(WifiManager::class.java)
    private val timer = ConnectionTimer()
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var network: Network? = null
    private var info: WifiInfo? = null

    fun start() {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (callback !== this) return
                this@WifiSource.network = network
                info = caps.transportInfo as? WifiInfo
            }

            override fun onLost(network: Network) {
                if (callback === this && network == this@WifiSource.network) clear()
            }
        }
        callback = cb
        connectivity.registerNetworkCallback(request, cb, Handler(Looper.getMainLooper()))
    }

    fun stop() {
        callback?.let(connectivity::unregisterNetworkCallback)
        callback = null
        clear()
        timer.reset()
    }

    private fun clear() {
        network = null
        info = null
    }

    fun poll(): NetworkReading? {
        val (since, sawConnect) =
            timer.update(network?.toString(), SystemClock.elapsedRealtime()) ?: return null
        // The callback reports signal only when it shifts noticeably, so ask for a fresh value.
        @Suppress("DEPRECATION")
        val dbm = wifi.connectionInfo?.rssi?.takeIf { it in MIN_VALID_WIFI_DBM..0 }
            ?: info?.rssi?.takeIf { it in MIN_VALID_WIFI_DBM..0 }
        val name = info?.ssid?.takeIf { it != WifiManager.UNKNOWN_SSID }?.removeSurrounding("\"")
        return NetworkReading(name, dbm, since, sawConnect)
    }
}

class CellularSource(context: Context) {
    private val telephony = context.getSystemService(TelephonyManager::class.java)
    private val timer = ConnectionTimer()

    fun stop() = timer.reset()

    @SuppressLint("MissingPermission") // needs only install-time permissions
    fun poll(): NetworkReading? {
        val carrier = telephony.networkOperatorName?.ifBlank { null }
        val (since, sawConnect) =
            timer.update(carrier, SystemClock.elapsedRealtime()) ?: return null
        val signal = telephony.signalStrength?.cellSignalStrengths
            ?.firstOrNull { it.dbm < 0 && it.dbm > -200 }
        val generation = when (signal) {
            is CellSignalStrengthNr -> " (5G)"
            is CellSignalStrengthLte -> " (LTE)"
            else -> ""
        }
        return NetworkReading(carrier + generation, signal?.dbm, since, sawConnect)
    }
}
