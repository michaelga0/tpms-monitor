package io.github.michaelga0.tpms

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

internal class BleScanner(
    private val context: Context,
    private val onReading: (Reading) -> Unit,
    private val onError: (Error) -> Unit,
) {
    enum class Error { UNAVAILABLE, ACCESS_DENIED, FAILED }

    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var session: Pair<BluetoothLeScanner, ScanCallback>? = null
    private var retried = false
    private val restartScan = Runnable { start() }
    private val renewScan = Runnable {
        if (session != null) {
            stop()
            retried = false
            handler.postDelayed(restartScan, RESTART_DELAY_MS)
        }
    }
    private val filters = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        listOf(ScanFilter.Builder().setAdvertisingDataType(ScanRecord.DATA_TYPE_MANUFACTURER_SPECIFIC_DATA).build())
    } else {
        // Android 12 cannot filter for manufacturer data without specifying a company.
        listOf(
            ScanFilter.Builder().setDeviceName("TPMS").build(),
            ScanFilter.Builder().setManufacturerData(0x0008, byteArrayOf()).build(),
        )
    }

    fun start(): Boolean {
        if (session != null) return true
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            Log.w("TPMS", "Bluetooth scan permission is missing")
            onError(Error.ACCESS_DENIED)
            return false
        }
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
                        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            Log.w("TPMS", "Bluetooth connect permission is missing")
                            stop()
                            onError(Error.ACCESS_DENIED)
                            return@post
                        }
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
                        handler.removeCallbacks(renewScan)
                        Log.w("TPMS", "Bluetooth scan failed with error $errorCode")
                        if (!retried && (errorCode == SCAN_FAILED_APPLICATION_REGISTRATION_FAILED ||
                                errorCode == SCAN_FAILED_INTERNAL_ERROR)
                        ) {
                            retried = true
                            handler.postDelayed(restartScan, RETRY_DELAY_MS)
                        } else {
                            onError(Error.FAILED)
                        }
                    }
                }
            }
            session = scanner to callback
            scanner.startScan(filters, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
            handler.postDelayed(renewScan, SCAN_RENEWAL_MS)
            return true
        } catch (error: SecurityException) {
            session = null
            Log.w("TPMS", "Could not start Bluetooth scan", error)
            onError(Error.ACCESS_DENIED)
            return false
        }
    }

    fun stop() {
        handler.removeCallbacks(renewScan)
        handler.removeCallbacks(restartScan)
        val (scanner, callback) = session ?: return
        session = null
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            Log.w("TPMS", "Bluetooth scan permission revoked before stopping scan")
            return
        }
        try {
            scanner.stopScan(callback)
        } catch (error: SecurityException) {
            Log.w("TPMS", "Bluetooth permission revoked while stopping scan", error)
        }
    }

    private companion object {
        const val SCAN_RENEWAL_MS = 30_000L
        const val RESTART_DELAY_MS = 1_000L
        const val RETRY_DELAY_MS = 5_000L
    }
}
