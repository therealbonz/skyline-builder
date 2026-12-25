package com.skylinebuilder.game.game

import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityPerk
import com.skylinebuilder.game.model.CityState
import com.skylinebuilder.game.model.CityTier
import com.skylinebuilder.game.model.FestivalEvent
import com.skylinebuilder.game.model.PlotState
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

data class BulkUpgradeQuote(
    val levelsToBuy: Int,
    val totalCost: Double,
    val targetLevel: Int
)

object CityEconomy {
    const val UPGRADE_COST_GROWTH = 1.48
    const val LEVEL_INCOME_STEP = 0.42
    const val ADJACENCY_BONUS_PER_UNIQUE_TYPE = 0.10
    const val MAX_OFFLINE_SECONDS = 8.0 * 3600.0 // 8 hours
    const val OFFLINE_EFFICIENCY = 0.65
    const val DEMOLISH_REFUND_RATIO = 0.70
    const val PRESTIGE_UNLOCK_RUN_EARNINGS = 5_000_000.0
    const val PERMIT_BONUS_PER_PERMIT = 0.25
    const val RUSH_CHARGE_DURATION_SEC = 60.0
    const val RUSH_ACTIVE_DURATION_SEC = 15.0
    const val RUSH_MULTIPLIER = 5.0
    const val BASE_FESTIVAL_MULTIPLIER = 3.0
    const val BASE_FESTIVAL_DURATION_SEC = 22.0
    const val MAX_BULK_UPGRADE_STEP = 100

    val MILESTONE_LEVELS = intArrayOf(5, 10, 25, 50)

    private val neighborOffsets = arrayOf(
        -1 to 0,
        1 to 0,
        0 to -1,
        0 to 1
    )

    fun isUnlocked(type: BuildingType, state: CityState): Boolean {
        return state.lifetimeEarnings >= type.unlockLifetimeEarnings
    }

    /** Effective construction time after applying the Faster Builders perk. */
    fun getBuildTimeSeconds(type: BuildingType, state: CityState): Double {
        if (type.buildTimeSeconds <= 0.0) return 0.0
        val lvl = state.getPerkLevel(CityPerk.FASTER_BUILDERS)
        val factor = (1.0 - lvl * 0.15).coerceAtLeast(0.25)
        return type.buildTimeSeconds * factor
    }

    /** Effective Rush ×5 recharge time after applying the Express Lanes perk. */
    fun getRushChargeDurationSeconds(state: CityState): Double {
        val lvl = state.getPerkLevel(CityPerk.EXPRESS_LANES)
        return (RUSH_CHARGE_DURATION_SEC - lvl * 7.0).coerceAtLeast(20.0)
    }

    /** Effective adjacency diversity bonus per unique neighbor type (+10% base, +5% per Bigger Synergy lvl). */
    fun getAdjacencyStepPerUniqueType(state: CityState): Double {
        val lvl = state.getPerkLevel(CityPerk.BIGGER_SYNERGY)
        return ADJACENCY_BONUS_PER_UNIQUE_TYPE + lvl * 0.05
    }

    fun getFestivalMultiplier(state: CityState): Double {
        val lvl = state.getPerkLevel(CityPerk.FESTIVAL_HOST)
        return BASE_FESTIVAL_MULTIPLIER + lvl * 0.5
    }

    fun getFestivalDurationSeconds(state: CityState): Double {
        val lvl = state.getPerkLevel(CityPerk.FESTIVAL_HOST)
        return BASE_FESTIVAL_DURATION_SEC + lvl * 5.0
    }

    fun getPerkEffectSummary(perk: CityPerk, level: Int): String = when (perk) {
        CityPerk.FASTER_BUILDERS -> "-${level * 15}% build time"
        CityPerk.EXPRESS_LANES -> "-${level * 7}s Rush recharge"
        CityPerk.GOLDEN_MAGNET -> "+${level * 25}% Delivery cash"
        CityPerk.BIGGER_SYNERGY -> "+${10 + level * 5}% / unique neighbor"
        CityPerk.TAP_MASTERY -> "+${level * 35}% tap bonus"
        CityPerk.FESTIVAL_HOST -> "×${String.format(java.util.Locale.US, "%.1f", BASE_FESTIVAL_MULTIPLIER + level * 0.5)} (${(BASE_FESTIVAL_DURATION_SEC + level * 5).toInt()}s)"
    }

    /** Cost to expand the island grid from currentSize to currentSize + 1, or null if maxed. */
    fun getGridExpansionCost(currentGridSize: Int): Double? = when (currentGridSize) {
        5 -> 2_500.0
        6 -> 35_000.0
        7 -> 450_000.0
        else -> null
    }

    fun canExpandGrid(state: CityState): Boolean {
        val cost = getGridExpansionCost(state.gridSize) ?: return false
        return state.cash >= cost
    }

    fun getCityTier(state: CityState): CityTier {
        val builtCount = state.plots.count { it.isBuilt }
        return when {
            state.lifetimeEarnings >= 750_000.0 || state.gridSize >= 8 -> CityTier.METROPOLIS
            state.lifetimeEarnings >= 65_000.0 || state.gridSize >= 7 -> CityTier.CITY
            state.lifetimeEarnings >= 2_500.0 || builtCount >= 6 || state.gridSize >= 6 -> CityTier.TOWN
            else -> CityTier.HAMLET
        }
    }

    /**
     * Slightly scales build cost when owning many copies of the same building type
     * so players are gently nudged to mix and climb toward better tiers.
     */
    fun getBuildCost(type: BuildingType, state: CityState): Double {
        val count = state.plots.count { it.buildingType == type }
        val scaled = type.baseCost * 1.12.pow(count.toDouble())
        return ceil(scaled)
    }

    /** Cost to upgrade from current level to current level + 1. */
    fun getUpgradeCost(type: BuildingType, currentLevel: Int): Double {
        val safeLevel = currentLevel.coerceAtLeast(1)
        val scaled = type.baseCost * 0.85 * UPGRADE_COST_GROWTH.pow((safeLevel - 1).toDouble())
        return ceil(max(10.0, scaled))
    }

    /** Calculates exact cost to buy [count] consecutive levels starting at [currentLevel]. */
    fun quoteFixedUpgrade(type: BuildingType, currentLevel: Int, count: Int): BulkUpgradeQuote {
        val safeCount = count.coerceIn(1, MAX_BULK_UPGRADE_STEP)
        var total = 0.0
        var lvl = currentLevel.coerceAtLeast(1)
        for (i in 0 until safeCount) {
            total += getUpgradeCost(type, lvl)
            lvl++
        }
        return BulkUpgradeQuote(levelsToBuy = safeCount, totalCost = total, targetLevel = lvl)
    }

    /** Calculates maximum affordable levels (up to 100) using [availableCash]. */
    fun quoteMaxUpgrade(type: BuildingType, currentLevel: Int, availableCash: Double): BulkUpgradeQuote {
        var total = 0.0
        var lvl = currentLevel.coerceAtLeast(1)
        var bought = 0
        while (bought < MAX_BULK_UPGRADE_STEP) {
            val next = getUpgradeCost(type, lvl)
            if (total + next > availableCash) break
            total += next
            lvl++
            bought++
        }
        return if (bought == 0) {
            val one = getUpgradeCost(type, currentLevel)
            BulkUpgradeQuote(levelsToBuy = 0, totalCost = one, targetLevel = currentLevel.coerceAtLeast(1))
        } else {
            BulkUpgradeQuote(levelsToBuy = bought, totalCost = total, targetLevel = lvl)
        }
    }

    /** Milestone multiplier unlocked at Lv 5, 10, 25, 50 (each x2). */
    fun getMilestoneMultiplier(level: Int): Double {
        var mult = 1.0
        for (milestone in MILESTONE_LEVELS) {
            if (level >= milestone) mult *= 2.0
        }
        return mult
    }

    fun getNextMilestoneLevel(level: Int): Int? =
        MILESTONE_LEVELS.firstOrNull { it > level }

    /**
     * District Diversity bonus: count unique built neighbor types orthogonally
     * adjacent to this plot (excluding this plot's own type).
     */
    fun getAdjacencyUniqueTypes(state: CityState, plot: PlotState): Int {
        val selfType = plot.buildingType ?: return 0
        val unique = mutableSetOf<BuildingType>()
        for ((dr, dc) in neighborOffsets) {
            val neighbor = state.getPlot(plot.row + dr, plot.col + dc) ?: continue
            val nType = neighbor.buildingType ?: continue
            if (neighbor.isBuilt && nType != selfType) {
                unique.add(nType)
            }
        }
        return unique.size
    }

    fun getAdjacencyMultiplier(state: CityState, plot: PlotState): Double {
        return 1.0 + getAdjacencyUniqueTypes(state, plot) * getAdjacencyStepPerUniqueType(state)
    }

    fun getPermitMultiplier(goldenPermits: Int): Double {
        return 1.0 + goldenPermits.coerceAtLeast(0) * PERMIT_BONUS_PER_PERMIT
    }

    fun getGlobalMultiplier(state: CityState, comboMultiplier: Double = 1.0): Double {
        val permitMult = getPermitMultiplier(state.goldenPermits)
        val rushMult = if (state.rushActiveRemainingSec > 0.0) RUSH_MULTIPLIER else 1.0
        return permitMult * rushMult * comboMultiplier.coerceAtLeast(1.0)
    }

    /** Income/sec for a single plot including level, milestones, adjacency, festival, and global multipliers. */
    fun getPlotIncomePerSec(
        state: CityState,
        plot: PlotState,
        comboMultiplier: Double = 1.0,
        includeGlobal: Boolean = true,
        activeFestival: FestivalEvent? = null
    ): Double {
        val type = plot.buildingType ?: return 0.0
        if (!plot.isBuilt) return 0.0
        val levelFactor = 1.0 + (plot.level.coerceAtLeast(1) - 1) * LEVEL_INCOME_STEP
        val milestoneFactor = getMilestoneMultiplier(plot.level)
        val adjacencyFactor = getAdjacencyMultiplier(state, plot)
        val festivalFactor = if (activeFestival != null && activeFestival.buildingType == type) {
            activeFestival.multiplier
        } else 1.0
        val base = type.baseIncomePerSec * levelFactor * milestoneFactor * adjacencyFactor * festivalFactor
        return if (includeGlobal) base * getGlobalMultiplier(state, comboMultiplier) else base
    }

    /** Total city passive income/sec. */
    fun getTotalIncomePerSec(
        state: CityState,
        comboMultiplier: Double = 1.0,
        includeRush: Boolean = true,
        activeFestival: FestivalEvent? = null
    ): Double {
        var sum = 0.0
        for (plot in state.plots) {
            sum += getPlotIncomePerSec(
                state, plot, comboMultiplier = 1.0, includeGlobal = false, activeFestival = activeFestival
            )
        }
        val permitMult = getPermitMultiplier(state.goldenPermits)
        val rushMult = if (includeRush && state.rushActiveRemainingSec > 0.0) RUSH_MULTIPLIER else 1.0
        return sum * permitMult * rushMult * comboMultiplier.coerceAtLeast(1.0)
    }

    /** Instant cash payout when tapping a completed building (boosted by Tap Mastery perk). */
    fun getTapBonus(
        state: CityState,
        plot: PlotState,
        comboMultiplier: Double = 1.0,
        activeFestival: FestivalEvent? = null
    ): Double {
        val plotRate = getPlotIncomePerSec(state, plot, comboMultiplier = comboMultiplier, activeFestival = activeFestival)
        if (plotRate <= 0.0) return 0.0
        val tapPerkMult = 1.0 + state.getPerkLevel(CityPerk.TAP_MASTERY) * 0.35
        return max(1.0, plotRate * 1.25 * tapPerkMult)
    }

    /** Reward cash for tapping a random Golden Delivery pop-up (boosted by Golden Magnet perk). */
    fun getGoldenDeliveryReward(state: CityState): Double {
        val passiveRate = getTotalIncomePerSec(state, comboMultiplier = 1.0, includeRush = false)
        val perkMult = 1.0 + state.getPerkLevel(CityPerk.GOLDEN_MAGNET) * 0.25
        return max(25.0, ceil(passiveRate * 22.0 * perkMult))
    }

    /** Daily streak reward for day 1..7 of the login calendar. */
    fun getDailyReward(state: CityState, streakDay: Int): Double {
        val day = streakDay.coerceIn(1, 7)
        val passiveRate = getTotalIncomePerSec(state, comboMultiplier = 1.0, includeRush = false)
        val base = when (day) {
            1 -> 75.0
            2 -> 150.0
            3 -> 300.0
            4 -> 600.0
            5 -> 1_200.0
            6 -> 2_500.0
            else -> 6_000.0
        }
        val scaled = passiveRate * (25.0 + day * 15.0)
        return ceil(max(base, scaled))
    }

    fun getDemolishRefund(plot: PlotState): Double {
        if (plot.buildingType == null) return 0.0
        return floor(plot.investedCost * DEMOLISH_REFUND_RATIO)
    }

    fun getPendingGoldenPermits(runEarnings: Double): Int {
        if (runEarnings < PRESTIGE_UNLOCK_RUN_EARNINGS) return 0
        return max(1, floor(sqrt(runEarnings / PRESTIGE_UNLOCK_RUN_EARNINGS)).toInt())
    }

    fun calculateOfflineEarnings(state: CityState, elapsedSeconds: Double): Pair<Double, Double> {
        if (elapsedSeconds < 20.0) return 0.0 to 0.0
        val cappedSeconds = elapsedSeconds.coerceIn(0.0, MAX_OFFLINE_SECONDS)
        val passiveRate = getTotalIncomePerSec(state, comboMultiplier = 1.0, includeRush = false)
        if (passiveRate <= 0.0) return 0.0 to cappedSeconds
        val earned = floor(passiveRate * cappedSeconds * OFFLINE_EFFICIENCY)
        return earned to cappedSeconds
    }
}
