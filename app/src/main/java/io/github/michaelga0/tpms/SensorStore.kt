package io.github.michaelga0.tpms

import android.content.Context

internal class SensorStore(context: Context) {
    private val preferences = context.getSharedPreferences("saved-sensors", Context.MODE_PRIVATE)

    fun load(): Map<String, SensorSettings> {
        val saved = preferences.all
        return saved.mapNotNull { (key, value) ->
            if (value !is String || key.startsWith(LOWER) || key.startsWith(UPPER)) return@mapNotNull null
            key to SensorSettings(
                value,
                (saved[LOWER + key] as? String)?.toBigDecimalOrNull() ?: SensorSettings.DEFAULT_LOWER,
                (saved[UPPER + key] as? String)?.toBigDecimalOrNull() ?: SensorSettings.DEFAULT_UPPER,
            )
        }.toMap()
    }

    fun save(sensorId: String, settings: SensorSettings) =
        preferences.edit()
            .putString(sensorId, settings.label)
            .putString(LOWER + sensorId, settings.lowerPsi.toPlainString())
            .putString(UPPER + sensorId, settings.upperPsi.toPlainString())
            .apply()

    fun remove(sensorId: String) =
        preferences.edit().remove(sensorId).remove(LOWER + sensorId).remove(UPPER + sensorId).apply()

    private companion object {
        const val LOWER = "lower-psi:"
        const val UPPER = "upper-psi:"
    }
}
