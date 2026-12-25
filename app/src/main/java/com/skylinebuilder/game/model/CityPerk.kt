package com.skylinebuilder.game.model

import kotlin.math.ceil
import kotlin.math.pow

enum class CityPerk(
    val id: String,
    val displayName: String,
    val description: String,
    val baseCost: Double,
    val costGrowth: Double,
    val maxLevel: Int
) {
    FASTER_BUILDERS(
        id = "faster_builders",
        displayName = "Faster Builders",
        description = "-15% construction time per level.",
        baseCost = 250.0,
        costGrowth = 3.2,
        maxLevel = 5
    ),
    EXPRESS_LANES(
        id = "express_lanes",
        displayName = "Express Lanes",
        description = "-7s Rush ×5 recharge time per level.",
        baseCost = 500.0,
        costGrowth = 3.4,
        maxLevel = 5
    ),
    GOLDEN_MAGNET(
        id = "golden_magnet",
        displayName = "Golden Magnet",
        description = "+25% Golden Delivery cash & faster spawns.",
        baseCost = 1_200.0,
        costGrowth = 3.5,
        maxLevel = 5
    ),
    BIGGER_SYNERGY(
        id = "bigger_synergy",
        displayName = "Bigger Synergy",
        description = "+5% extra District Bonus per unique neighbor.",
        baseCost = 2_500.0,
        costGrowth = 4.0,
        maxLevel = 4
    ),
    TAP_MASTERY(
        id = "tap_mastery",
        displayName = "Tap Mastery",
        description = "+35% instant cash bonus when tapping buildings.",
        baseCost = 600.0,
        costGrowth = 3.2,
        maxLevel = 5
    ),
    FESTIVAL_HOST(
        id = "festival_host",
        displayName = "Festival Host",
        description = "+0.5× Festival multiplier & +5s duration.",
        baseCost = 5_000.0,
        costGrowth = 4.2,
        maxLevel = 4
    );

    fun costForNextLevel(currentLevel: Int): Double {
        return ceil(baseCost * costGrowth.pow(currentLevel.coerceAtLeast(0).toDouble()))
    }

    companion object {
        fun fromId(id: String): CityPerk? = entries.firstOrNull { it.id == id }
    }
}
