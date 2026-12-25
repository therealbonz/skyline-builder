package com.skylinebuilder.game.model

enum class WeatherType(val label: String) {
    CLEAR("Clear"),
    RAIN("Rain"),
    AUTUMN("Autumn Breeze");

    fun next(): WeatherType {
        val values = entries
        return values[(ordinal + 1) % values.size]
    }

    companion object {
        fun fromName(name: String?): WeatherType =
            entries.firstOrNull { it.name == name } ?: CLEAR
    }
}

data class FestivalEvent(
    val buildingType: BuildingType,
    val multiplier: Double,
    var remainingSec: Double,
    val totalSec: Double
) {
    val timeRatio: Float
        get() = (remainingSec / totalSec).toFloat().coerceIn(0f, 1f)
}
