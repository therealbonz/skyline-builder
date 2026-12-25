package com.skylinebuilder.game.model

data class CityState(
    var cash: Double = STARTING_CASH,
    var runEarnings: Double = 0.0,
    var lifetimeEarnings: Double = 0.0,
    var goldenPermits: Int = 0,
    var totalBuildingsBuilt: Int = 0,
    var totalUpgrades: Int = 0,
    var totalTaps: Int = 0,
    var rushChargeSeconds: Double = 0.0,
    var rushActiveRemainingSec: Double = 0.0,
    var timeOfDay: TimeOfDay = TimeOfDay.DAY,
    var hapticsEnabled: Boolean = true,
    var lastSavedTimestampMs: Long = 0L,
    val claimedGoalIds: MutableSet<String> = mutableSetOf(),
    val plots: MutableList<PlotState> = createEmptyGrid()
) {
    fun getPlot(row: Int, col: Int): PlotState? {
        if (row !in 0 until GRID_SIZE || col !in 0 until GRID_SIZE) return null
        return plots[row * GRID_SIZE + col]
    }

    companion object {
        const val GRID_SIZE = 5
        const val STARTING_CASH = 25.0

        fun createEmptyGrid(): MutableList<PlotState> {
            val list = ArrayList<PlotState>(GRID_SIZE * GRID_SIZE)
            for (r in 0 until GRID_SIZE) {
                for (c in 0 until GRID_SIZE) {
                    list.add(PlotState(row = r, col = c))
                }
            }
            return list
        }
    }
}
