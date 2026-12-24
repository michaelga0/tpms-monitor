package io.github.michaelga0.tpms

import android.app.Application

internal class TpmsApplication : Application() {
    val store by lazy { SensorStore(this) }
    val model by lazy { MonitorModel(store.load()) }
    var monitoring = false
    var scanError: BleScanner.Error? = null
}
