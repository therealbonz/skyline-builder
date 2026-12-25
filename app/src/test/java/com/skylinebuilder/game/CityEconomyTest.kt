package com.skylinebuilder.game

import com.skylinebuilder.game.game.CityEconomy
import com.skylinebuilder.game.game.CityGoals
import com.skylinebuilder.game.game.GameEngine
import com.skylinebuilder.game.game.NumberFormatter
import com.skylinebuilder.game.game.TapPlotOutcome
import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState
import com.skylinebuilder.game.model.CityTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CityEconomyTest {

    @Test
    fun `formatter handles small, K, M, and B values`() {
        assertEquals("$0", NumberFormatter.formatMoney(0.0))
        assertEquals("$15", NumberFormatter.formatMoney(15.0))
        assertEquals("$999", NumberFormatter.formatMoney(999.0))
        assertEquals("$1.50K", NumberFormatter.formatMoney(1_500.0))
        assertEquals("$12.5K", NumberFormatter.formatMoney(12_500.0))
        assertEquals("$2.35M", NumberFormatter.formatMoney(2_350_000.0))
        assertEquals("$4.00B", NumberFormatter.formatMoney(4_000_000_000.0))
    }

    @Test
    fun `building cottage immediately starts generating income`() {
        val engine = GameEngine(CityState(cash = 30.0))
        val plot = engine.build(BuildingType.COTTAGE, 2, 2)
        assertNotNull(plot)
        assertTrue(plot!!.isBuilt)
        assertEquals(15.0, engine.state.cash, 0.001)
        assertEquals(1.0, engine.getCurrentIncomePerSec(), 0.001)

        val tick = engine.tick(1.0)
        assertEquals(1.0, tick.earnedCash, 0.001)
        assertEquals(16.0, engine.state.cash, 0.001)
        assertEquals(1.0, engine.state.lifetimeEarnings, 0.001)
    }

    @Test
    fun `bakery uses construction timer and tapping speeds it up`() {
        val engine = GameEngine(CityState(cash = 100.0))
        val plot = engine.build(BuildingType.BAKERY, 1, 1)
        assertNotNull(plot)
        assertTrue(plot!!.isUnderConstruction)
        assertEquals(0.0, engine.getCurrentIncomePerSec(), 0.001)

        val speed1 = engine.tapPlot(1, 1)
        assertTrue(speed1 is TapPlotOutcome.ConstructionSpedUp)
        assertFalse((speed1 as TapPlotOutcome.ConstructionSpedUp).finishedNow)

        val tick = engine.tick(2.0)
        assertEquals(1, tick.completedPlots.size)
        assertTrue(plot.isBuilt)
        assertEquals(4.0, engine.getCurrentIncomePerSec(), 0.001)
    }

    @Test
    fun `adjacency synergy grants 10 percent per unique neighbor type`() {
        val engine = GameEngine(CityState(cash = 10_000.0, lifetimeEarnings = 10_000.0))
        engine.build(BuildingType.COTTAGE, 2, 2)
        engine.build(BuildingType.BAKERY, 2, 3)
        engine.build(BuildingType.CAFE, 1, 2)
        engine.build(BuildingType.WINDMILL, 3, 2)
        repeat(7) { engine.tick(1.0) }

        val center = engine.state.getPlot(2, 2)!!
        assertEquals(3, CityEconomy.getAdjacencyUniqueTypes(engine.state, center))
        assertEquals(1.3, CityEconomy.getAdjacencyMultiplier(engine.state, center), 0.001)
        assertEquals(1.3, CityEconomy.getPlotIncomePerSec(engine.state, center), 0.001)
    }

    @Test
    fun `milestone levels double building income`() {
        assertEquals(1.0, CityEconomy.getMilestoneMultiplier(1), 0.001)
        assertEquals(1.0, CityEconomy.getMilestoneMultiplier(4), 0.001)
        assertEquals(2.0, CityEconomy.getMilestoneMultiplier(5), 0.001)
        assertEquals(4.0, CityEconomy.getMilestoneMultiplier(10), 0.001)
        assertEquals(8.0, CityEconomy.getMilestoneMultiplier(25), 0.001)
    }

    @Test
    fun `upgrade deducts cost and increases income`() {
        val engine = GameEngine(CityState(cash = 500.0))
        engine.build(BuildingType.COTTAGE, 0, 0)
        val initialIncome = engine.getCurrentIncomePerSec()
        val upCost = CityEconomy.getUpgradeCost(BuildingType.COTTAGE, 1)
        assertTrue(engine.upgrade(0, 0))
        assertEquals(2, engine.state.getPlot(0, 0)!!.level)
        assertTrue(engine.getCurrentIncomePerSec() > initialIncome)
        assertEquals(500.0 - 15.0 - upCost, engine.state.cash, 0.001)
    }

    @Test
    fun `bulk upgrade x5 and max buy exact levels and detect milestones`() {
        val engine = GameEngine(CityState(cash = 50_000.0))
        engine.build(BuildingType.COTTAGE, 0, 0)
        val q5 = CityEconomy.quoteFixedUpgrade(BuildingType.COTTAGE, 1, 5)
        assertEquals(5, q5.levelsToBuy)
        assertEquals(6, q5.targetLevel)

        val res5 = engine.upgradeLevels(0, 0, 5)
        assertEquals(5, res5.levelsBought)
        assertEquals(6, res5.newLevel)
        assertTrue(res5.hitMilestone) // crossed Lv 5!

        val maxQuote = CityEconomy.quoteMaxUpgrade(BuildingType.COTTAGE, 6, engine.state.cash)
        assertTrue(maxQuote.levelsToBuy > 0)
        val maxRes = engine.upgradeMax(0, 0)
        assertEquals(maxQuote.levelsToBuy, maxRes.levelsBought)
        assertTrue(engine.state.cash >= 0.0)
    }

    @Test
    fun `grid expands from 5x5 to 8x8 while preserving existing buildings`() {
        val engine = GameEngine(CityState(cash = 1_000_000.0))
        engine.build(BuildingType.COTTAGE, 2, 2)
        engine.upgradeLevels(2, 2, 3)

        assertEquals(6, engine.expandGrid())
        assertEquals(36, engine.state.plots.size)
        assertEquals(BuildingType.COTTAGE, engine.state.getPlot(2, 2)!!.buildingType)
        assertEquals(4, engine.state.getPlot(2, 2)!!.level)

        assertEquals(7, engine.expandGrid())
        assertEquals(8, engine.expandGrid())
        assertNull(engine.expandGrid()) // maxed at 8x8
        assertEquals(64, engine.state.plots.size)
        assertNotNull(engine.state.getPlot(7, 7))
        assertEquals(BuildingType.COTTAGE, engine.state.getPlot(2, 2)!!.buildingType)
    }

    @Test
    fun `move and swap preserve building levels and follow golden delivery`() {
        val engine = GameEngine(CityState(cash = 5_000.0, lifetimeEarnings = 5_000.0), Random(1))
        engine.build(BuildingType.COTTAGE, 0, 0)
        engine.upgradeLevels(0, 0, 2)
        val delivery = engine.spawnGoldenDeliveryNow()
        assertNotNull(delivery)
        assertEquals(0, delivery!!.row)

        val moveRes = engine.moveOrSwap(0, 0, 3, 3)
        assertTrue(moveRes.success)
        assertFalse(moveRes.swapped)
        assertTrue(engine.state.getPlot(0, 0)!!.isEmpty)
        assertEquals(BuildingType.COTTAGE, engine.state.getPlot(3, 3)!!.buildingType)
        assertEquals(3, engine.state.getPlot(3, 3)!!.level)
        assertEquals(3, engine.activeDelivery!!.row)
        assertEquals(3, engine.activeDelivery!!.col)

        engine.build(BuildingType.BAKERY, 1, 1)
        val swapRes = engine.moveOrSwap(3, 3, 1, 1)
        assertTrue(swapRes.success)
        assertTrue(swapRes.swapped)
        assertEquals(BuildingType.BAKERY, engine.state.getPlot(3, 3)!!.buildingType)
        assertEquals(BuildingType.COTTAGE, engine.state.getPlot(1, 1)!!.buildingType)
        assertEquals(1, engine.activeDelivery!!.row)
    }

    @Test
    fun `golden delivery spawns, can be claimed for cash, and increments counter`() {
        val engine = GameEngine(CityState(cash = 100.0), Random(2))
        engine.build(BuildingType.COTTAGE, 0, 0)
        val delivery = engine.spawnGoldenDeliveryNow()
        assertNotNull(delivery)
        val cashBefore = engine.state.cash
        val claimed = engine.claimGoldenDelivery()
        assertNotNull(claimed)
        assertNull(engine.activeDelivery)
        assertEquals(1, engine.state.totalGoldenDeliveries)
        assertEquals(cashBefore + claimed!!.rewardCash, engine.state.cash, 0.001)
    }

    @Test
    fun `city tiers progress from hamlet to metropolis`() {
        val state = CityState(lifetimeEarnings = 0.0)
        assertEquals(CityTier.HAMLET, CityEconomy.getCityTier(state))
        state.lifetimeEarnings = 3_000.0
        assertEquals(CityTier.TOWN, CityEconomy.getCityTier(state))
        state.lifetimeEarnings = 70_000.0
        assertEquals(CityTier.CITY, CityEconomy.getCityTier(state))
        state.lifetimeEarnings = 800_000.0
        assertEquals(CityTier.METROPOLIS, CityEconomy.getCityTier(state))
    }

    @Test
    fun `demolish refunds 70 percent of invested cash`() {
        val engine = GameEngine(CityState(cash = 500.0))
        engine.build(BuildingType.COTTAGE, 0, 0)
        val upCost = CityEconomy.getUpgradeCost(BuildingType.COTTAGE, 1)
        engine.upgrade(0, 0)
        val cashBefore = engine.state.cash
        val expectedRefund = kotlin.math.floor((15.0 + upCost) * 0.70)
        val actualRefund = engine.demolish(0, 0)
        assertEquals(expectedRefund, actualRefund, 0.001)
        assertEquals(cashBefore + expectedRefund, engine.state.cash, 0.001)
        assertTrue(engine.state.getPlot(0, 0)!!.isEmpty)
    }

    @Test
    fun `offline earnings are capped at 8 hours`() {
        val engine = GameEngine(CityState(cash = 100.0))
        engine.build(BuildingType.COTTAGE, 0, 0)
        val (earned, cappedSec) = engine.applyOfflineEarnings(24.0 * 3600.0)
        assertEquals(CityEconomy.MAX_OFFLINE_SECONDS, cappedSec, 0.001)
        val expected = kotlin.math.floor(1.0 * CityEconomy.MAX_OFFLINE_SECONDS * CityEconomy.OFFLINE_EFFICIENCY)
        assertEquals(expected, earned, 0.001)
    }

    @Test
    fun `rush hour multiplies income by 5 after charging`() {
        val engine = GameEngine(CityState(cash = 100.0))
        engine.build(BuildingType.COTTAGE, 0, 0)
        assertFalse(engine.activateRushHour())
        repeat(30) { engine.tick(2.0) }
        assertTrue(engine.isRushReady())
        assertTrue(engine.activateRushHour())
        assertEquals(5.0, engine.getCurrentIncomePerSec(), 0.001)
    }

    @Test
    fun `prestige grants permanent golden permits and resets grid to 5x5`() {
        val state = CityState(cash = 100.0, runEarnings = 20_000_000.0, lifetimeEarnings = 20_000_000.0)
        state.expandGridTo(7)
        val engine = GameEngine(state)
        engine.build(BuildingType.COTTAGE, 0, 0)
        assertTrue(engine.canPrestige())
        val earned = engine.performPrestige()
        assertEquals(2, earned)
        assertEquals(2, engine.state.goldenPermits)
        assertEquals(5, engine.state.gridSize)
        assertEquals(25, engine.state.plots.size)
        assertEquals(0.0, engine.state.runEarnings, 0.001)
        assertTrue(engine.state.getPlot(0, 0)!!.isEmpty)
        assertEquals(1.5, CityEconomy.getPermitMultiplier(engine.state.goldenPermits), 0.001)
    }

    @Test
    fun `goals unlock and can be claimed once`() {
        val engine = GameEngine(CityState(cash = 50.0))
        assertNull(engine.claimGoal("first_cottage"))
        engine.build(BuildingType.COTTAGE, 0, 0)
        val claimable = CityGoals.getClaimableGoals(engine.state)
        assertTrue(claimable.any { it.id == "first_cottage" })
        val claimed = engine.claimGoal("first_cottage")
        assertNotNull(claimed)
        assertNull(engine.claimGoal("first_cottage"))
    }

    @Test
    fun `city perks reduce build time, speed rush recharge, and boost synergy`() {
        val engine = GameEngine(CityState(cash = 50_000.0, lifetimeEarnings = 50_000.0))
        assertTrue(engine.buyPerk(com.skylinebuilder.game.model.CityPerk.FASTER_BUILDERS))
        assertTrue(engine.buyPerk(com.skylinebuilder.game.model.CityPerk.FASTER_BUILDERS)) // Lv 2 = -30%
        val effBuildTime = CityEconomy.getBuildTimeSeconds(BuildingType.BAKERY, engine.state)
        assertEquals(3.0 * 0.70, effBuildTime, 0.001)

        assertTrue(engine.buyPerk(com.skylinebuilder.game.model.CityPerk.EXPRESS_LANES))
        assertEquals(53.0, engine.getRushChargeTargetSec(), 0.001)

        assertTrue(engine.buyPerk(com.skylinebuilder.game.model.CityPerk.BIGGER_SYNERGY))
        assertEquals(0.15, CityEconomy.getAdjacencyStepPerUniqueType(engine.state), 0.001)
    }

    @Test
    fun `festival boom multiplies matching building income and expires cleanly`() {
        val engine = GameEngine(CityState(cash = 500.0), Random(0))
        engine.build(BuildingType.COTTAGE, 0, 0)
        assertEquals(1.0, engine.getCurrentIncomePerSec(), 0.001)

        val fest = engine.triggerFestivalNow()
        assertNotNull(fest)
        assertEquals(BuildingType.COTTAGE, fest!!.buildingType)
        assertEquals(3.0, engine.getCurrentIncomePerSec(), 0.001)
        assertEquals(1, engine.state.totalFestivals)

        // Advance past duration
        repeat(15) { engine.tick(2.0) }
        assertNull(engine.activeFestival)
        assertEquals(1.0, engine.getCurrentIncomePerSec(), 0.001)
    }

    @Test
    fun `daily streak progresses on consecutive days and resets after missed day`() {
        val engine = GameEngine(CityState(cash = 25.0))
        val day1 = engine.claimDailyReward(100L)
        assertNotNull(day1)
        assertEquals(1, day1!!.streakDay)
        assertNull(engine.claimDailyReward(100L)) // already claimed today

        val day2 = engine.claimDailyReward(101L)
        assertNotNull(day2)
        assertEquals(2, day2!!.streakDay)
        assertTrue(day2.rewardCash > day1.rewardCash)

        // Skip a day -> resets to day 1 while bestDailyStreak stays 2
        val resetDay = engine.claimDailyReward(105L)
        assertNotNull(resetDay)
        assertEquals(1, resetDay!!.streakDay)
        assertEquals(2, engine.state.bestDailyStreak)
    }

    @Test
    fun `biggest rush haul and per-type earnings are recorded`() {
        val engine = GameEngine(CityState(cash = 100.0))
        engine.build(BuildingType.COTTAGE, 0, 0)
        repeat(30) { engine.tick(2.0) }
        assertTrue(engine.activateRushHour())
        repeat(8) { engine.tick(2.0) }
        assertTrue(engine.state.biggestRushHaul >= 70.0)
        assertTrue((engine.state.earningsByType[BuildingType.COTTAGE.id] ?: 0.0) > 0.0)
    }

    @Test
    fun `island themes respect lifetime earnings unlock thresholds`() {
        val engine = GameEngine(CityState(lifetimeEarnings = 0.0))
        assertTrue(engine.setIslandTheme(com.skylinebuilder.game.model.IslandTheme.MEADOW))
        assertFalse(engine.setIslandTheme(com.skylinebuilder.game.model.IslandTheme.CHERRY))
        engine.state.lifetimeEarnings = 20_000.0
        assertTrue(engine.setIslandTheme(com.skylinebuilder.game.model.IslandTheme.CHERRY))
        assertFalse(engine.setIslandTheme(com.skylinebuilder.game.model.IslandTheme.WINTER))
    }

    @Test
    fun `prestige preserves city perks and unlocks new landmarks`() {
        val state = CityState(cash = 50_000.0, runEarnings = 10_000_000.0, lifetimeEarnings = 10_000_000.0)
        val engine = GameEngine(state)
        assertTrue(engine.buyPerk(com.skylinebuilder.game.model.CityPerk.TAP_MASTERY))
        assertTrue(CityEconomy.isUnlocked(BuildingType.FLOATING_OBSERVATORY, engine.state))
        assertTrue(engine.performPrestige() > 0)
        assertEquals(1, engine.state.getPerkLevel(com.skylinebuilder.game.model.CityPerk.TAP_MASTERY))
    }

    @Test
    fun `upgrade cheapest picks lowest-cost built plot and upgrades it`() {
        val engine = GameEngine(CityState(cash = 500.0))
        val cottage = engine.build(BuildingType.COTTAGE, 0, 0)!!
        engine.build(BuildingType.BAKERY, 1, 1)
        repeat(4) { engine.tick(1.0) } // finish bakery

        val cheapest = engine.findCheapestUpgrade()
        assertNotNull(cheapest)
        assertEquals(0, cheapest!!.first.row)
        assertEquals(0, cheapest.first.col)

        val result = engine.upgradeCheapest()
        assertNotNull(result)
        assertEquals(2, cottage.level)
        assertEquals(1, result!!.second.levelsBought)
    }

    @Test
    fun `save code export and import reject malformed input safely`() {
        assertNull(com.skylinebuilder.game.storage.CityStorage.importSaveCode(""))
        assertNull(com.skylinebuilder.game.storage.CityStorage.importSaveCode("SKYL1:not-valid-base64!!!"))
    }
}
