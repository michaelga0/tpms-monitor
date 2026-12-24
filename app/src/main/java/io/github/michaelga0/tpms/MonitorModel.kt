package io.github.michaelga0.tpms

internal class MonitorModel(initialLabels: Map<String, String>) {
    data class SavedSensor(
        val sensorId: String,
        val label: String,
        val lastReading: Reading?,
        val freshAgeSeconds: Long?,
    )

    data class Screen(val saved: List<SavedSensor>, val nearby: List<String>)

    private val labels = initialLabels.toMutableMap()
    private val readings = mutableMapOf<String, Reading>()

    fun receive(reading: Reading) {
        val previous = readings[reading.sensorId]
        if (previous == null || previous.receivedAtMs <= reading.receivedAtMs) readings[reading.sensorId] = reading
    }

    fun label(sensorId: String): String? = labels[sensorId]

    fun save(sensorId: String, label: String) { labels[sensorId] = label }

    fun remove(sensorId: String) { labels.remove(sensorId) }

    fun screen(nowMs: Long): Screen {
        val saved = labels.entries
            .sortedWith(compareBy({ it.value }, { it.key }))
            .map { (key, label) ->
                val reading = readings[key]
                SavedSensor(key, label, reading, reading?.let { freshAge(nowMs, it) })
            }
        val nearby = readings.values
            .filter { it.sensorId !in labels && freshAge(nowMs, it) != null }
            .map { it.sensorId }
            .sorted()
        return Screen(saved, nearby)
    }

    private fun freshAge(nowMs: Long, reading: Reading): Long? {
        val ageMs = (nowMs - reading.receivedAtMs).coerceAtLeast(0)
        return if (ageMs < 20_000L) ageMs / 1000 else null
    }
}
