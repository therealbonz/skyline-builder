package com.skylinebuilder.game.model

enum class TimeOfDay(val label: String) {
    DAY("Day"),
    SUNSET("Sunset"),
    NIGHT("Night");

    fun next(): TimeOfDay {
        val values = entries
        return values[(ordinal + 1) % values.size]
    }

    companion object {
        fun fromName(name: String?): TimeOfDay =
            entries.firstOrNull { it.name == name } ?: DAY
    }
}
