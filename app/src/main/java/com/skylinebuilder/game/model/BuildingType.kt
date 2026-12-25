package com.skylinebuilder.game.model

enum class BuildingType(
    val id: String,
    val displayName: String,
    val description: String,
    val baseCost: Double,
    val baseIncomePerSec: Double,
    val buildTimeSeconds: Double,
    val unlockLifetimeEarnings: Double,
    val accentColorHex: Long
) {
    COTTAGE(
        id = "cottage",
        displayName = "Cottage",
        description = "Cozy starter home that brings in steady rent.",
        baseCost = 15.0,
        baseIncomePerSec = 1.0,
        buildTimeSeconds = 0.0,
        unlockLifetimeEarnings = 0.0,
        accentColorHex = 0xFFD96B43
    ),
    BAKERY(
        id = "bakery",
        displayName = "Bakery",
        description = "Fresh bread and warm pastries all morning.",
        baseCost = 60.0,
        baseIncomePerSec = 4.0,
        buildTimeSeconds = 3.0,
        unlockLifetimeEarnings = 0.0,
        accentColorHex = 0xFFE69F3D
    ),
    CAFE(
        id = "cafe",
        displayName = "Corner Cafe",
        description = "Sunny patio hangout with artisan espresso.",
        baseCost = 220.0,
        baseIncomePerSec = 14.0,
        buildTimeSeconds = 5.0,
        unlockLifetimeEarnings = 100.0,
        accentColorHex = 0xFF4D9E7A
    ),
    WINDMILL(
        id = "windmill",
        displayName = "Windmill",
        description = "Clean wind power fueling growing blocks.",
        baseCost = 750.0,
        baseIncomePerSec = 45.0,
        buildTimeSeconds = 7.0,
        unlockLifetimeEarnings = 500.0,
        accentColorHex = 0xFF5D8AA8
    ),
    TOWNHOUSE(
        id = "townhouse",
        displayName = "Townhouse",
        description = "Tall brick residences on a lively street.",
        baseCost = 2_400.0,
        baseIncomePerSec = 135.0,
        buildTimeSeconds = 9.0,
        unlockLifetimeEarnings = 2_000.0,
        accentColorHex = 0xFFB85450
    ),
    MARKET_HALL(
        id = "market_hall",
        displayName = "Market Hall",
        description = "Glass-roofed bazaar bustling with shops.",
        baseCost = 8_500.0,
        baseIncomePerSec = 420.0,
        buildTimeSeconds = 12.0,
        unlockLifetimeEarnings = 8_000.0,
        accentColorHex = 0xFF3E8E9E
    ),
    GRAND_HOTEL(
        id = "grand_hotel",
        displayName = "Grand Hotel",
        description = "Art-deco tower welcoming wealthy travelers.",
        baseCost = 30_000.0,
        baseIncomePerSec = 1_400.0,
        buildTimeSeconds = 15.0,
        unlockLifetimeEarnings = 30_000.0,
        accentColorHex = 0xFFD4A238
    ),
    TECH_HUB(
        id = "tech_hub",
        displayName = "Tech Hub",
        description = "Gleaming glass offices driving innovation.",
        baseCost = 115_000.0,
        baseIncomePerSec = 4_800.0,
        buildTimeSeconds = 18.0,
        unlockLifetimeEarnings = 120_000.0,
        accentColorHex = 0xFF2E95B3
    ),
    SKYLINE_SPIRE(
        id = "skyline_spire",
        displayName = "Skyline Spire",
        description = "Iconic landmark towering over the island.",
        baseCost = 480_000.0,
        baseIncomePerSec = 18_000.0,
        buildTimeSeconds = 22.0,
        unlockLifetimeEarnings = 500_000.0,
        accentColorHex = 0xFF5B6BC4
    ),
    SOLAR_ARCOLOGY(
        id = "solar_arcology",
        displayName = "Solar Arcology",
        description = "Futuristic sky-garden pyramid of the future.",
        baseCost = 2_200_000.0,
        baseIncomePerSec = 75_000.0,
        buildTimeSeconds = 25.0,
        unlockLifetimeEarnings = 2_000_000.0,
        accentColorHex = 0xFF27A88C
    ),
    FLOATING_OBSERVATORY(
        id = "floating_observatory",
        displayName = "Observatory",
        description = "Prestige marble dome hovering on golden rings.",
        baseCost = 9_500_000.0,
        baseIncomePerSec = 280_000.0,
        buildTimeSeconds = 28.0,
        unlockLifetimeEarnings = 8_000_000.0,
        accentColorHex = 0xFF8C6CE6
    ),
    ORBITAL_ELEVATOR(
        id = "orbital_elevator",
        displayName = "Orbital Lift",
        description = "Gleaming space tether lifting cargo to orbit.",
        baseCost = 42_000_000.0,
        baseIncomePerSec = 1_100_000.0,
        buildTimeSeconds = 32.0,
        unlockLifetimeEarnings = 35_000_000.0,
        accentColorHex = 0xFF3E78D6
    ),
    CRYSTAL_CITADEL(
        id = "crystal_citadel",
        displayName = "Crystal Citadel",
        description = "Mythic prismatic spire crowned with orbiting gems.",
        baseCost = 190_000_000.0,
        baseIncomePerSec = 4_500_000.0,
        buildTimeSeconds = 36.0,
        unlockLifetimeEarnings = 150_000_000.0,
        accentColorHex = 0xFF1CC5DC
    );

    companion object {
        fun fromId(id: String): BuildingType? = entries.firstOrNull { it.id == id }
    }
}
