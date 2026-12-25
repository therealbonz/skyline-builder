package com.skylinebuilder.game.model

data class GoldenDelivery(
    val id: Long,
    val row: Int,
    val col: Int,
    val rewardCash: Double,
    var remainingSec: Double,
    val totalSec: Double = DEFAULT_LIFETIME_SEC
) {
    val timeRatio: Float
        get() = (remainingSec / totalSec).toFloat().coerceIn(0f, 1f)

    companion object {
        const val DEFAULT_LIFETIME_SEC = 16.0
    }
}
