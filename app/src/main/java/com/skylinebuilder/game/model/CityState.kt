package com.skylinebuilder.game.model

data class CityState(
    var gridSize: Int = DEFAULT_GRID_SIZE,
    var cash: Double = STARTING_CASH,
    var runEarnings: Double = 0.0,
    var lifetimeEarnings: Double = 0.0,
    var goldenPermits: Int = 0,
    var totalBuildingsBuilt: Int = 0,
    var totalUpgrades: Int = 0,
    var totalTaps: Int = 0,
    var totalGoldenDeliveries: Int = 0,
    var totalFestivals: Int = 0,
    var biggestRushHaul: Double = 0.0,
    var rushChargeSeconds: Double = 0.0,
    var rushActiveRemainingSec: Double = 0.0,
    var currentRushHaul: Double = 0.0,
    var lastDailyClaimEpochDay: Long = -1L,
    var dailyStreakDay: Int = 0,
    var bestDailyStreak: Int = 0,
    var timeOfDay: TimeOfDay = TimeOfDay.DAY,
    var islandTheme: IslandTheme = IslandTheme.MEADOW,
    var weatherType: WeatherType = WeatherType.CLEAR,
    var hapticsEnabled: Boolean = true,
    var lastSavedTimestampMs: Long = 0L,
    val claimedGoalIds: MutableSet<String> = mutableSetOf(),
    val perkLevels: MutableMap<String, Int> = mutableMapOf(),
    val earningsByType: MutableMap<String, Double> = mutableMapOf(),
    val plots: MutableList<PlotState> = createEmptyGrid(DEFAULT_GRID_SIZE)
) {
    fun getPerkLevel(perk: CityPerk): Int = (perkLevels[perk.id] ?: 0).coerceIn(0, perk.maxLevel)

    fun addEarningsForType(type: BuildingType, amount: Double) {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return
        earningsByType[type.id] = (earningsByType[type.id] ?: 0.0) + amount
    }

    fun getPlot(row: Int, col: Int): PlotState? {
        if (row !in 0 until gridSize || col !in 0 until gridSize) return null
        val index = row * gridSize + col
        if (index !in plots.indices) return null
        return plots[index]
    }

    /**
     * Expands the island grid by +1 row and +1 column, preserving all existing
     * buildings at their exact (row, col) coordinates.
     */
    fun expandGridTo(newSize: Int) {
        val clamped = newSize.coerceIn(DEFAULT_GRID_SIZE, MAX_GRID_SIZE)
        if (clamped <= gridSize) return
        val oldPlots = HashMap<Pair<Int, Int>, PlotState>(plots.size)
        for (p in plots) {
            oldPlots[p.row to p.col] = p
        }
        val rebuilt = ArrayList<PlotState>(clamped * clamped)
        for (r in 0 until clamped) {
            for (c in 0 until clamped) {
                rebuilt.add(oldPlots[r to c] ?: PlotState(row = r, col = c))
            }
        }
        plots.clear()
        plots.addAll(rebuilt)
        gridSize = clamped
    }

    fun resetPlotsToDefaultSize() {
        gridSize = DEFAULT_GRID_SIZE
        plots.clear()
        plots.addAll(createEmptyGrid(DEFAULT_GRID_SIZE))
    }

    companion object {
        const val DEFAULT_GRID_SIZE = 5
        const val MAX_GRID_SIZE = 8
        const val STARTING_CASH = 25.0

        fun createEmptyGrid(size: Int = DEFAULT_GRID_SIZE): MutableList<PlotState> {
            val safeSize = size.coerceIn(DEFAULT_GRID_SIZE, MAX_GRID_SIZE)
            val list = ArrayList<PlotState>(safeSize * safeSize)
            for (r in 0 until safeSize) {
                for (c in 0 until safeSize) {
                    list.add(PlotState(row = r, col = c))
                }
            }
            return list
        }
    }
}
