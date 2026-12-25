package com.skylinebuilder.game.model

enum class CityTier(
    val level: Int,
    val displayName: String,
    val subtitle: String
) {
    HAMLET(1, "Hamlet", "Cozy island village"),
    TOWN(2, "Town", "Bustling plaza & fountains"),
    CITY(3, "City", "Sky bridges & clear skies"),
    METROPOLIS(4, "Metropolis", "Radiant golden skyline")
}
