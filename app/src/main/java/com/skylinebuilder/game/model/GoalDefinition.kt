package com.skylinebuilder.game.model

data class GoalDefinition(
    val id: String,
    val title: String,
    val description: String,
    val rewardCash: Double,
    val targetValue: Double,
    val progressProvider: (CityState) -> Double
) {
    fun progressRatio(state: CityState): Float {
        if (targetValue <= 0.0) return 1f
        return (progressProvider(state) / targetValue).toFloat().coerceIn(0f, 1f)
    }

    fun isMet(state: CityState): Boolean = progressProvider(state) >= targetValue
}
