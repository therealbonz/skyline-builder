package com.skylinebuilder.game.game

import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState
import com.skylinebuilder.game.model.CityTier
import com.skylinebuilder.game.model.GoalDefinition
import com.skylinebuilder.game.model.GoldenDelivery
import com.skylinebuilder.game.model.PlotState
import kotlin.math.min
import kotlin.random.Random

data class TickResult(
    val earnedCash: Double,
    val completedPlots: List<PlotState>,
    val spawnedDelivery: GoldenDelivery? = null,
    val expiredDelivery: Boolean = false
)

data class BulkUpgradeResult(
    val levelsBought: Int,
    val totalSpent: Double,
    val newLevel: Int,
    val hitMilestone: Boolean
)

data class MoveResult(
    val success: Boolean,
    val swapped: Boolean
)

sealed class TapPlotOutcome {
    data class BonusCollected(val plot: PlotState, val amount: Double, val comboMultiplier: Double) : TapPlotOutcome()
    data class ConstructionSpedUp(val plot: PlotState, val finishedNow: Boolean) : TapPlotOutcome()
    data object EmptyPlot : TapPlotOutcome()
}

class GameEngine(
    val state: CityState = CityState(),
    private val random: Random = Random.Default
) {
    var comboMultiplier: Double = 1.0
        private set
    private var comboDecayTimerSec: Double = 0.0

    var activeDelivery: GoldenDelivery? = null
        private set
    private var nextDeliveryCooldownSec: Double = INITIAL_DELIVERY_DELAY_SEC
    private var nextDeliveryId: Long = 1L

    fun getCurrentIncomePerSec(): Double =
        CityEconomy.getTotalIncomePerSec(state, comboMultiplier)

    fun getCityTier(): CityTier = CityEconomy.getCityTier(state)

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

        var spawnedDelivery: GoldenDelivery? = null
        var expiredDelivery = false
        val currentDelivery = activeDelivery
        if (currentDelivery != null) {
            currentDelivery.remainingSec -= dt
            val hostPlot = state.getPlot(currentDelivery.row, currentDelivery.col)
            if (currentDelivery.remainingSec <= 0.0 || hostPlot == null || !hostPlot.isBuilt) {
                activeDelivery = null
                expiredDelivery = true
                nextDeliveryCooldownSec = randomDeliveryCooldown()
            }
        } else {
            val builtPlots = state.plots.filter { it.isBuilt }
            if (builtPlots.isNotEmpty()) {
                nextDeliveryCooldownSec -= dt
                if (nextDeliveryCooldownSec <= 0.0) {
                    spawnedDelivery = spawnGoldenDeliveryNow()
                }
            }
        }

        val incomePerSec = getCurrentIncomePerSec()
        val earned = incomePerSec * dt
        if (earned > 0.0) {
            addEarnings(earned)
        }

        return TickResult(
            earnedCash = earned,
            completedPlots = completed,
            spawnedDelivery = spawnedDelivery,
            expiredDelivery = expiredDelivery
        )
    }

    /** Spawns a Golden Delivery on a random built plot (also callable by tests). */
    fun spawnGoldenDeliveryNow(): GoldenDelivery? {
        val builtPlots = state.plots.filter { it.isBuilt }
        if (builtPlots.isEmpty()) return null
        val target = builtPlots[random.nextInt(builtPlots.size)]
        val reward = CityEconomy.getGoldenDeliveryReward(state)
        val delivery = GoldenDelivery(
            id = nextDeliveryId++,
            row = target.row,
            col = target.col,
            rewardCash = reward,
            remainingSec = GoldenDelivery.DEFAULT_LIFETIME_SEC
        )
        activeDelivery = delivery
        nextDeliveryCooldownSec = randomDeliveryCooldown()
        return delivery
    }

    fun claimGoldenDelivery(): GoldenDelivery? {
        val delivery = activeDelivery ?: return null
        activeDelivery = null
        addEarnings(delivery.rewardCash)
        state.totalGoldenDeliveries++
        nextDeliveryCooldownSec = randomDeliveryCooldown()
        return delivery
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

    /** Relocates a building to an empty plot or swaps two occupied plots. */
    fun moveOrSwap(fromRow: Int, fromCol: Int, toRow: Int, toCol: Int): MoveResult {
        if (fromRow == toRow && fromCol == toCol) return MoveResult(false, false)
        val from = state.getPlot(fromRow, fromCol) ?: return MoveResult(false, false)
        val to = state.getPlot(toRow, toCol) ?: return MoveResult(false, false)
        if (from.isEmpty) return MoveResult(false, false)

        val wasSwap = !to.isEmpty

        val tmpType = to.buildingType
        val tmpLevel = to.level
        val tmpInvested = to.investedCost
        val tmpRem = to.constructionRemainingSec
        val tmpTotal = to.constructionTotalSec

        to.buildingType = from.buildingType
        to.level = from.level
        to.investedCost = from.investedCost
        to.constructionRemainingSec = from.constructionRemainingSec
        to.constructionTotalSec = from.constructionTotalSec

        from.buildingType = tmpType
        from.level = tmpLevel
        from.investedCost = tmpInvested
        from.constructionRemainingSec = tmpRem
        from.constructionTotalSec = tmpTotal

        // Keep any active Golden Delivery attached to its building
        val d = activeDelivery
        if (d != null) {
            if (d.row == fromRow && d.col == fromCol) {
                activeDelivery = d.copy(row = toRow, col = toCol)
            } else if (wasSwap && d.row == toRow && d.col == toCol) {
                activeDelivery = d.copy(row = fromRow, col = fromCol)
            }
        }

        return MoveResult(success = true, swapped = wasSwap)
    }

    fun expandGrid(): Int? {
        val cost = CityEconomy.getGridExpansionCost(state.gridSize) ?: return null
        if (state.cash < cost) return null
        state.cash -= cost
        state.expandGridTo(state.gridSize + 1)
        return state.gridSize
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

    fun upgrade(row: Int, col: Int): Boolean = upgradeLevels(row, col, 1).levelsBought > 0

    fun upgradeLevels(row: Int, col: Int, requestedLevels: Int): BulkUpgradeResult {
        val plot = state.getPlot(row, col) ?: return BulkUpgradeResult(0, 0.0, 0, false)
        val type = plot.buildingType ?: return BulkUpgradeResult(0, 0.0, 0, false)
        if (!plot.isBuilt) return BulkUpgradeResult(0, 0.0, plot.level, false)

        val quote = CityEconomy.quoteFixedUpgrade(type, plot.level, requestedLevels)
        if (state.cash < quote.totalCost) {
            return BulkUpgradeResult(0, 0.0, plot.level, false)
        }

        val prevLevel = plot.level
        state.cash -= quote.totalCost
        plot.investedCost += quote.totalCost
        plot.level += quote.levelsToBuy
        state.totalUpgrades += quote.levelsToBuy

        val hitMilestone = CityEconomy.MILESTONE_LEVELS.any { it in (prevLevel + 1)..plot.level }
        return BulkUpgradeResult(
            levelsBought = quote.levelsToBuy,
            totalSpent = quote.totalCost,
            newLevel = plot.level,
            hitMilestone = hitMilestone
        )
    }

    fun upgradeMax(row: Int, col: Int): BulkUpgradeResult {
        val plot = state.getPlot(row, col) ?: return BulkUpgradeResult(0, 0.0, 0, false)
        val type = plot.buildingType ?: return BulkUpgradeResult(0, 0.0, 0, false)
        if (!plot.isBuilt) return BulkUpgradeResult(0, 0.0, plot.level, false)

        val quote = CityEconomy.quoteMaxUpgrade(type, plot.level, state.cash)
        if (quote.levelsToBuy <= 0) {
            return BulkUpgradeResult(0, 0.0, plot.level, false)
        }
        return upgradeLevels(row, col, quote.levelsToBuy)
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
        val d = activeDelivery
        if (d != null && d.row == row && d.col == col) {
            activeDelivery = null
        }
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
        activeDelivery = null
        nextDeliveryCooldownSec = INITIAL_DELIVERY_DELAY_SEC
        state.resetPlotsToDefaultSize()
        return earnedPermits
    }

    private fun randomDeliveryCooldown(): Double =
        MIN_DELIVERY_COOLDOWN_SEC + random.nextDouble() * (MAX_DELIVERY_COOLDOWN_SEC - MIN_DELIVERY_COOLDOWN_SEC)

    private fun addEarnings(amount: Double) {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return
        state.cash += amount
        state.runEarnings += amount
        state.lifetimeEarnings += amount
    }

    companion object {
        const val INITIAL_DELIVERY_DELAY_SEC = 18.0
        const val MIN_DELIVERY_COOLDOWN_SEC = 34.0
        const val MAX_DELIVERY_COOLDOWN_SEC = 54.0
    }
}
