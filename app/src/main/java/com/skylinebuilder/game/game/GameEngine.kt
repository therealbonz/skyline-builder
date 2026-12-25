package com.skylinebuilder.game.game

import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState
import com.skylinebuilder.game.model.GoalDefinition
import com.skylinebuilder.game.model.PlotState
import kotlin.math.min

data class TickResult(
    val earnedCash: Double,
    val completedPlots: List<PlotState>
)

sealed class TapPlotOutcome {
    data class BonusCollected(val plot: PlotState, val amount: Double, val comboMultiplier: Double) : TapPlotOutcome()
    data class ConstructionSpedUp(val plot: PlotState, val finishedNow: Boolean) : TapPlotOutcome()
    data object EmptyPlot : TapPlotOutcome()
}

class GameEngine(val state: CityState = CityState()) {
    var comboMultiplier: Double = 1.0
        private set
    private var comboDecayTimerSec: Double = 0.0

    fun getCurrentIncomePerSec(): Double =
        CityEconomy.getTotalIncomePerSec(state, comboMultiplier)

    fun isRushReady(): Boolean =
        state.rushActiveRemainingSec <= 0.0 && state.rushChargeSeconds >= CityEconomy.RUSH_CHARGE_DURATION_SEC

    fun getRushChargeProgress(): Float =
        (state.rushChargeSeconds / CityEconomy.RUSH_CHARGE_DURATION_SEC).toFloat().coerceIn(0f, 1f)

    fun tick(deltaSec: Double): TickResult {
        val dt = deltaSec.coerceIn(0.0, 2.0)
        val completed = mutableListOf<PlotState>()

        for (plot in state.plots) {
            if (plot.isUnderConstruction) {
                plot.constructionRemainingSec = (plot.constructionRemainingSec - dt).coerceAtLeast(0.0)
                if (plot.constructionRemainingSec <= 0.0) {
                    completed.add(plot)
                }
            }
        }

        if (state.rushActiveRemainingSec > 0.0) {
            state.rushActiveRemainingSec = (state.rushActiveRemainingSec - dt).coerceAtLeast(0.0)
        } else {
            state.rushChargeSeconds = min(
                CityEconomy.RUSH_CHARGE_DURATION_SEC,
                state.rushChargeSeconds + dt
            )
        }

        if (comboDecayTimerSec > 0.0) {
            comboDecayTimerSec = (comboDecayTimerSec - dt).coerceAtLeast(0.0)
        } else if (comboMultiplier > 1.0) {
            comboMultiplier = (comboMultiplier - dt * 0.35).coerceAtLeast(1.0)
        }

        val incomePerSec = getCurrentIncomePerSec()
        val earned = incomePerSec * dt
        if (earned > 0.0) {
            addEarnings(earned)
        }

        return TickResult(earnedCash = earned, completedPlots = completed)
    }

    fun canBuild(type: BuildingType, row: Int, col: Int): Boolean {
        val plot = state.getPlot(row, col) ?: return false
        if (!plot.isEmpty) return false
        if (!CityEconomy.isUnlocked(type, state)) return false
        return state.cash >= CityEconomy.getBuildCost(type, state)
    }

    fun build(type: BuildingType, row: Int, col: Int): PlotState? {
        if (!canBuild(type, row, col)) return null
        val plot = state.getPlot(row, col) ?: return null
        val cost = CityEconomy.getBuildCost(type, state)
        state.cash -= cost
        plot.buildingType = type
        plot.level = 1
        plot.investedCost = cost
        plot.constructionTotalSec = type.buildTimeSeconds
        plot.constructionRemainingSec = type.buildTimeSeconds
        state.totalBuildingsBuilt++
        return plot
    }

    fun tapPlot(row: Int, col: Int): TapPlotOutcome {
        val plot = state.getPlot(row, col) ?: return TapPlotOutcome.EmptyPlot
        if (plot.isEmpty) return TapPlotOutcome.EmptyPlot

        if (plot.isUnderConstruction) {
            plot.constructionRemainingSec = (plot.constructionRemainingSec - 1.0).coerceAtLeast(0.0)
            state.totalTaps++
            return TapPlotOutcome.ConstructionSpedUp(plot, plot.constructionRemainingSec <= 0.0)
        }

        comboMultiplier = (comboMultiplier + 0.08).coerceAtMost(2.0)
        comboDecayTimerSec = 2.6
        val bonus = CityEconomy.getTapBonus(state, plot, comboMultiplier)
        addEarnings(bonus)
        state.totalTaps++
        return TapPlotOutcome.BonusCollected(plot, bonus, comboMultiplier)
    }

    fun canUpgrade(row: Int, col: Int): Boolean {
        val plot = state.getPlot(row, col) ?: return false
        val type = plot.buildingType ?: return false
        if (!plot.isBuilt) return false
        return state.cash >= CityEconomy.getUpgradeCost(type, plot.level)
    }

    fun upgrade(row: Int, col: Int): Boolean {
        val plot = state.getPlot(row, col) ?: return false
        val type = plot.buildingType ?: return false
        if (!plot.isBuilt) return false
        val cost = CityEconomy.getUpgradeCost(type, plot.level)
        if (state.cash < cost) return false
        state.cash -= cost
        plot.investedCost += cost
        plot.level++
        state.totalUpgrades++
        return true
    }

    fun demolish(row: Int, col: Int): Double {
        val plot = state.getPlot(row, col) ?: return 0.0
        if (plot.buildingType == null) return 0.0
        val refund = CityEconomy.getDemolishRefund(plot)
        state.cash += refund
        plot.buildingType = null
        plot.level = 0
        plot.investedCost = 0.0
        plot.constructionRemainingSec = 0.0
        plot.constructionTotalSec = 0.0
        return refund
    }

    fun activateRushHour(): Boolean {
        if (!isRushReady()) return false
        state.rushChargeSeconds = 0.0
        state.rushActiveRemainingSec = CityEconomy.RUSH_ACTIVE_DURATION_SEC
        return true
    }

    fun claimGoal(goalId: String): GoalDefinition? {
        val goal = CityGoals.all.firstOrNull { it.id == goalId } ?: return null
        if (goal.id in state.claimedGoalIds) return null
        if (!goal.isMet(state)) return null
        state.claimedGoalIds.add(goal.id)
        addEarnings(goal.rewardCash)
        return goal
    }

    fun applyOfflineEarnings(elapsedSeconds: Double): Pair<Double, Double> {
        val (earned, capped) = CityEconomy.calculateOfflineEarnings(state, elapsedSeconds)
        if (earned > 0.0) {
            addEarnings(earned)
        }
        return earned to capped
    }

    fun canPrestige(): Boolean = CityEconomy.getPendingGoldenPermits(state.runEarnings) > 0

    fun performPrestige(): Int {
        val earnedPermits = CityEconomy.getPendingGoldenPermits(state.runEarnings)
        if (earnedPermits <= 0) return 0
        state.goldenPermits += earnedPermits
        state.cash = CityState.STARTING_CASH
        state.runEarnings = 0.0
        state.rushChargeSeconds = 0.0
        state.rushActiveRemainingSec = 0.0
        comboMultiplier = 1.0
        comboDecayTimerSec = 0.0
        for (plot in state.plots) {
            plot.buildingType = null
            plot.level = 0
            plot.investedCost = 0.0
            plot.constructionRemainingSec = 0.0
            plot.constructionTotalSec = 0.0
        }
        return earnedPermits
    }

    private fun addEarnings(amount: Double) {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return
        state.cash += amount
        state.runEarnings += amount
        state.lifetimeEarnings += amount
    }
}
