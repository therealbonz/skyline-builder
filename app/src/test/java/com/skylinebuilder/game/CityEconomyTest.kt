package com.skylinebuilder.game

import com.skylinebuilder.game.game.CityEconomy
import com.skylinebuilder.game.game.CityGoals
import com.skylinebuilder.game.game.GameEngine
import com.skylinebuilder.game.game.NumberFormatter
import com.skylinebuilder.game.game.TapPlotOutcome
import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
        engine.tick(1.0)
        engine.tick(1.0)
        engine.tick(1.0)
        engine.tick(1.0)
        engine.tick(1.0)
        engine.tick(1.0)
        engine.tick(1.0)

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
        engine.build(BuildingType.COTTAGE, 0, 0) // $1/s
        val (earned, cappedSec) = engine.applyOfflineEarnings(24.0 * 3600.0)
        assertEquals(CityEconomy.MAX_OFFLINE_SECONDS, cappedSec, 0.001)
        val expected = kotlin.math.floor(1.0 * CityEconomy.MAX_OFFLINE_SECONDS * CityEconomy.OFFLINE_EFFICIENCY)
        assertEquals(expected, earned, 0.001)
    }

    @Test
    fun `rush hour doubles income after charging`() {
        val engine = GameEngine(CityState(cash = 100.0))
        engine.build(BuildingType.COTTAGE, 0, 0)
        assertFalse(engine.activateRushHour())
        repeat(30) { engine.tick(2.0) }
        assertTrue(engine.isRushReady())
        assertTrue(engine.activateRushHour())
        assertEquals(2.0, engine.getCurrentIncomePerSec(), 0.001)
    }

    @Test
    fun `prestige grants permanent golden permits and resets island`() {
        val state = CityState(cash = 100.0, runEarnings = 20_000_000.0, lifetimeEarnings = 20_000_000.0)
        val engine = GameEngine(state)
        engine.build(BuildingType.COTTAGE, 0, 0)
        assertTrue(engine.canPrestige())
        val earned = engine.performPrestige()
        assertEquals(2, earned)
        assertEquals(2, engine.state.goldenPermits)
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
}
