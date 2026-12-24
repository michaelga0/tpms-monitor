package io.github.michaelga0.tpms

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log

internal class BleScanner(
    context: Context,
    private val onReading: (Reading) -> Unit,
    private val onError: (Error) -> Unit,
) {
    enum class Error { UNAVAILABLE, ACCESS_DENIED, FAILED }

    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var session: Pair<BluetoothLeScanner, ScanCallback>? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (session != null) return true
        try {
            val scanner = manager?.adapter?.bluetoothLeScanner
            if (scanner == null) {
                onError(Error.UNAVAILABLE)
                return false
            }
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val scan = this
                    handler.post {
                        if (session?.second !== scan) return@post
                        val record = result.scanRecord ?: return@post
                        val device = result.device ?: return@post
                        try {
                            TpmsPacket.decode(
                                record.bytes,
                                device.name,
                                device.address,
                                result.timestampNanos / 1_000_000,
                            )?.let(onReading)
                        } catch (error: SecurityException) {
                            Log.w("TPMS", "Bluetooth access revoked while reading scan result", error)
                            stop()
                            onError(Error.ACCESS_DENIED)
                        }
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    val scan = this
                    handler.post {
                        if (session?.second !== scan) return@post
                        session = null
                        Log.w("TPMS", "Bluetooth scan failed with error $errorCode")
                        onError(Error.FAILED)
                    }
                }
            }
            session = scanner to callback
            scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
            return true
        } catch (error: SecurityException) {
            session = null
            Log.w("TPMS", "Could not start Bluetooth scan", error)
            onError(Error.ACCESS_DENIED)
            return false
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val (scanner, callback) = session ?: return
        session = null
        try {
            scanner.stopScan(callback)
        } catch (error: SecurityException) {
            Log.w("TPMS", "Bluetooth permission revoked while stopping scan", error)
        }
    }
}
