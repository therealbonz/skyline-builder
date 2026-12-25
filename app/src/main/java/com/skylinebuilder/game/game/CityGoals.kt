package com.skylinebuilder.game.game

import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState
import com.skylinebuilder.game.model.GoalDefinition

object CityGoals {
    val all: List<GoalDefinition> = listOf(
        GoalDefinition(
            id = "first_cottage",
            title = "First Roof",
            description = "Build your first Cottage on the island.",
            rewardCash = 25.0,
            targetValue = 1.0,
            progressProvider = { state -> state.plots.count { it.isBuilt }.toDouble() }
        ),
        GoalDefinition(
            id = "three_buildings",
            title = "Growing Block",
            description = "Have 3 completed buildings standing.",
            rewardCash = 80.0,
            targetValue = 3.0,
            progressProvider = { state -> state.plots.count { it.isBuilt }.toDouble() }
        ),
        GoalDefinition(
            id = "bake_bread",
            title = "Fresh Morning",
            description = "Build a Bakery to boost income.",
            rewardCash = 120.0,
            targetValue = 1.0,
            progressProvider = { state -> state.plots.count { it.isBuilt && it.buildingType == BuildingType.BAKERY }.toDouble() }
        ),
        GoalDefinition(
            id = "income_25",
            title = "Steady Stream",
            description = "Reach $25/s total income.",
            rewardCash = 250.0,
            targetValue = 25.0,
            progressProvider = { state -> CityEconomy.getTotalIncomePerSec(state, includeRush = false) }
        ),
        GoalDefinition(
            id = "level_5",
            title = "Milestone Maker",
            description = "Upgrade any building to Level 5 (×2!).",
            rewardCash = 500.0,
            targetValue = 5.0,
            progressProvider = { state -> (state.plots.maxOfOrNull { it.level } ?: 0).toDouble() }
        ),
        GoalDefinition(
            id = "unlock_cafe",
            title = "Cafe Culture",
            description = "Build a Corner Cafe.",
            rewardCash = 750.0,
            targetValue = 1.0,
            progressProvider = { state -> state.plots.count { it.isBuilt && it.buildingType == BuildingType.CAFE }.toDouble() }
        ),
        GoalDefinition(
            id = "diversity_3",
            title = "Vibrant District",
            description = "Place 3 different types next to one building.",
            rewardCash = 1_800.0,
            targetValue = 3.0,
            progressProvider = { state ->
                (state.plots.maxOfOrNull { CityEconomy.getAdjacencyUniqueTypes(state, it) } ?: 0).toDouble()
            }
        ),
        GoalDefinition(
            id = "income_500",
            title = "Bustling Town",
            description = "Reach $500/s total income.",
            rewardCash = 4_500.0,
            targetValue = 500.0,
            progressProvider = { state -> CityEconomy.getTotalIncomePerSec(state, includeRush = false) }
        ),
        GoalDefinition(
            id = "build_market",
            title = "Grand Bazaar",
            description = "Open a Market Hall.",
            rewardCash = 12_000.0,
            targetValue = 1.0,
            progressProvider = { state -> state.plots.count { it.isBuilt && it.buildingType == BuildingType.MARKET_HALL }.toDouble() }
        ),
        GoalDefinition(
            id = "level_10",
            title = "Skyline Architect",
            description = "Upgrade any building to Level 10.",
            rewardCash = 45_000.0,
            targetValue = 10.0,
            progressProvider = { state -> (state.plots.maxOfOrNull { it.level } ?: 0).toDouble() }
        ),
        GoalDefinition(
            id = "build_spire",
            title = "Cloud Piercer",
            description = "Complete a Skyline Spire.",
            rewardCash = 600_000.0,
            targetValue = 1.0,
            progressProvider = { state -> state.plots.count { it.isBuilt && it.buildingType == BuildingType.SKYLINE_SPIRE }.toDouble() }
        ),
        GoalDefinition(
            id = "build_arcology",
            title = "City of Tomorrow",
            description = "Construct the legendary Solar Arcology.",
            rewardCash = 3_000_000.0,
            targetValue = 1.0,
            progressProvider = { state -> state.plots.count { it.isBuilt && it.buildingType == BuildingType.SOLAR_ARCOLOGY }.toDouble() }
        ),
        GoalDefinition(
            id = "build_citadel",
            title = "Crystal Sovereign",
            description = "Build the mythic Crystal Citadel landmark.",
            rewardCash = 250_000_000.0,
            targetValue = 1.0,
            progressProvider = { state -> state.plots.count { it.isBuilt && it.buildingType == BuildingType.CRYSTAL_CITADEL }.toDouble() }
        )
    )

    fun getActiveGoal(state: CityState): GoalDefinition? =
        all.firstOrNull { it.id !in state.claimedGoalIds }

    fun getClaimableGoals(state: CityState): List<GoalDefinition> =
        all.filter { it.id !in state.claimedGoalIds && it.isMet(state) }
}
