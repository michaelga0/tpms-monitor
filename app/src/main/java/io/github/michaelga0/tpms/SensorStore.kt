package io.github.michaelga0.tpms

import android.content.Context

internal class SensorStore(context: Context) {
    private val preferences = context.getSharedPreferences("saved-sensors", Context.MODE_PRIVATE)

    fun load(): Map<String, String> = preferences.all.mapNotNull { (key, value) ->
        if (value is String) key to value else null
    }.toMap()

    fun save(sensorId: String, label: String) =
        preferences.edit().putString(sensorId, label).apply()

    fun remove(sensorId: String) = preferences.edit().remove(sensorId).apply()
}
