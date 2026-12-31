package com.teletran01.app.sensors

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Connected Bluetooth devices with battery and signal strength.
 *
 * Android has no public API for either value on a device another app connected. Battery comes from
 * a hidden method. Signal needs our own GATT link, which many classic audio devices refuse. Both
 * are therefore optional, and shown as unavailable when a device does not give them.
 */
@SuppressLint("MissingPermission") // SensorHub starts this only once BLUETOOTH_CONNECT is granted
class BluetoothSource(private val context: Context) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val profiles = mutableMapOf<Int, BluetoothProfile>()
    private val links = mutableMapOf<String, SignalLink>()
    private var running = false

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (running) profiles[profile] = proxy
            else manager.adapter?.closeProfileProxy(profile, proxy)
        }

        override fun onServiceDisconnected(profile: Int) {
            profiles.remove(profile)
        }
    }

    fun start() {
        val adapter = manager?.adapter ?: return
        if (running) return
        running = true
        for (profile in listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
            adapter.getProfileProxy(context, profileListener, profile)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        profiles.forEach { (id, proxy) -> manager.adapter?.closeProfileProxy(id, proxy) }
        profiles.clear()
        links.values.forEach(SignalLink::close)
        links.clear()
    }

    fun poll(): List<BluetoothReading> {
        if (!running) return emptyList()
        val devices = try {
            connectedDevices()
        } catch (_: SecurityException) {
            emptyList() // permission revoked while running
        }
        val addresses = devices.map { it.address }.toSet()
        links.keys.filter { it !in addresses }.forEach { links.remove(it)?.close() }
        return devices.map { device ->
            val link = links.getOrPut(device.address) { SignalLink(device).also(SignalLink::open) }
            link.requestSignal()
            BluetoothReading(
                address = device.address,
                name = device.alias ?: device.name ?: device.address,
                batteryPercent = (hidden(device, "getBatteryLevel") as? Int)?.takeIf { it in 0..100 },
                signalDbm = link.signalDbm,
            )
        }
    }

    private fun connectedDevices(): List<BluetoothDevice> {
        val adapter = manager.adapter?.takeIf { it.isEnabled } ?: return emptyList()
        val fromProfiles = profiles.values.flatMap { it.connectedDevices }
        val paired = adapter.bondedDevices.filter { hidden(it, "isConnected") == true }
        return (fromProfiles + paired).distinctBy { it.address }.sortedBy { it.address }
    }

    private fun hidden(device: BluetoothDevice, method: String): Any? = try {
        BluetoothDevice::class.java.getMethod(method).invoke(device)
    } catch (_: ReflectiveOperationException) {
        null
    }

    /** A GATT link used only to read signal strength. Gives up if the device refuses it. */
    private inner class SignalLink(private val device: BluetoothDevice) : BluetoothGattCallback() {
        private var gatt: BluetoothGatt? = null
        private var ready = false
        var signalDbm: Int? = null
            private set

        fun open() {
            val transport = if (device.type == BluetoothDevice.DEVICE_TYPE_CLASSIC) {
                BluetoothDevice.TRANSPORT_BREDR
            } else {
                BluetoothDevice.TRANSPORT_AUTO
            }
            gatt = device.connectGatt(
                context, false, this, transport, BluetoothDevice.PHY_LE_1M_MASK, main,
            )
        }

        fun requestSignal() {
            if (ready) gatt?.readRemoteRssi()
        }

        fun close() {
            ready = false
            signalDbm = null
            gatt?.close()
            gatt = null
        }

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                ready = true
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.i("Teletran", "No signal link to a Bluetooth device, status $status")
                close()
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (ready && status == BluetoothGatt.GATT_SUCCESS) signalDbm = rssi
        }
    }
}
