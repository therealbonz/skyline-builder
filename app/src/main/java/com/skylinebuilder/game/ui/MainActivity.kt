package com.skylinebuilder.game.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.skylinebuilder.game.R
import com.skylinebuilder.game.databinding.ActivityMainBinding
import com.skylinebuilder.game.databinding.ItemGoalRowBinding
import com.skylinebuilder.game.databinding.ItemPerkRowBinding
import com.skylinebuilder.game.databinding.ItemQuickBuildRowBinding
import com.skylinebuilder.game.databinding.ItemStatBarBinding
import com.skylinebuilder.game.databinding.SheetBuildingInspectorBinding
import com.skylinebuilder.game.databinding.SheetGoalsBinding
import com.skylinebuilder.game.databinding.SheetPerksBinding
import com.skylinebuilder.game.databinding.SheetQuickBuildBinding
import com.skylinebuilder.game.game.CityEconomy
import com.skylinebuilder.game.game.CityGoals
import com.skylinebuilder.game.game.GameEngine
import com.skylinebuilder.game.game.NumberFormatter
import com.skylinebuilder.game.game.TapPlotOutcome
import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityPerk
import com.skylinebuilder.game.model.CityTier
import com.skylinebuilder.game.model.IslandTheme
import com.skylinebuilder.game.model.PlotState
import com.skylinebuilder.game.model.TimeOfDay
import com.skylinebuilder.game.model.WeatherType
import com.skylinebuilder.game.storage.CityStorage
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), CityCanvasView.Listener {

    private enum class UpgradeMode { X1, X5, MAX }

    private lateinit var binding: ActivityMainBinding
    private lateinit var storage: CityStorage
    private lateinit var engine: GameEngine
    private lateinit var shopAdapter: BuildingShopAdapter

    private val handler = Handler(Looper.getMainLooper())
    private var lastTickMs = 0L
    private var autoSaveAccumSec = 0.0
    private var passivePopupAccumSec = 0.0
    private var lastShopRefreshMs = 0L
    private var lastObservedTier: CityTier = CityTier.HAMLET

    private var upgradeMode: UpgradeMode = UpgradeMode.X1
    private var activeInspectorPlot: PlotState? = null
    private var activeInspectorBinding: SheetBuildingInspectorBinding? = null
    private var activeInspectorDialog: BottomSheetDialog? = null

    private val tickRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val dt = if (lastTickMs == 0L) 0.1 else ((now - lastTickMs) / 1000.0).coerceIn(0.0, 1.0)
            lastTickMs = now

            val result = engine.tick(dt)
            for (plot in result.completedPlots) {
                binding.cityCanvas.triggerBounce(plot.row, plot.col)
                binding.cityCanvas.spawnSparkles(plot.row, plot.col, 0xFFFFD84D.toInt(), 14)
                binding.cityCanvas.spawnFloatingText(
                    plot.row, plot.col, "Built!", 0xFF7CFFB2.toInt()
                )
                buzz()
            }

            if (result.spawnedDelivery != null) {
                val d = result.spawnedDelivery
                binding.cityCanvas.spawnSparkles(d.row, d.col, 0xFFFFD84D.toInt(), 10)
                buzz()
            }
            binding.cityCanvas.activeDelivery = engine.activeDelivery

            if (result.startedFestival != null) {
                val f = result.startedFestival
                val mid = engine.state.gridSize / 2
                binding.cityCanvas.spawnSparkles(mid, mid, 0xFFFFCA45.toInt(), 20)
                binding.cityCanvas.spawnFloatingText(mid, mid, "Festival Boom!", 0xFFFFE57F.toInt())
                Toast.makeText(
                    this@MainActivity,
                    "Festival Boom! ${f.buildingType.displayName} ×${String.format(java.util.Locale.US, "%.1f", f.multiplier)}!",
                    Toast.LENGTH_LONG
                ).show()
                buzz()
            }
            binding.cityCanvas.activeFestival = engine.activeFestival

            if (result.rushFinishedHaul != null && result.rushFinishedHaul > 0.0) {
                Toast.makeText(
                    this@MainActivity,
                    "Rush ×5 earned ${NumberFormatter.formatMoney(result.rushFinishedHaul)}!",
                    Toast.LENGTH_SHORT
                ).show()
            }

            val newTier = engine.getCityTier()
            if (newTier.level > lastObservedTier.level) {
                lastObservedTier = newTier
                binding.cityCanvas.triggerAllPlotsBounce()
                val mid = engine.state.gridSize / 2
                binding.cityCanvas.spawnSparkles(mid, mid, 0xFFFFE57F.toInt(), 22)
                Toast.makeText(this@MainActivity, "City grew to ${newTier.displayName}! (${newTier.subtitle})", Toast.LENGTH_LONG).show()
            }

            updateHud()
            refreshOpenInspector()

            if (now - lastShopRefreshMs > 450L) {
                shopAdapter.refresh(engine.state, binding.cityCanvas.pendingBuildType)
                lastShopRefreshMs = now
            }

            passivePopupAccumSec += dt
            if (passivePopupAccumSec >= 2.4) {
                passivePopupAccumSec = 0.0
                val topPlot = engine.state.plots
                    .filter { it.isBuilt }
                    .maxByOrNull {
                        CityEconomy.getPlotIncomePerSec(
                            engine.state, it, engine.comboMultiplier, activeFestival = engine.activeFestival
                        )
                    }
                if (topPlot != null) {
                    val rate = CityEconomy.getPlotIncomePerSec(
                        engine.state, topPlot, engine.comboMultiplier, activeFestival = engine.activeFestival
                    )
                    if (rate >= 0.5) {
                        binding.cityCanvas.spawnPassiveCoinPopup(
                            topPlot.row, topPlot.col, "+${NumberFormatter.formatMoney(rate * 2.4)}"
                        )
                    }
                }
            }

            autoSaveAccumSec += dt
            if (autoSaveAccumSec >= 5.0) {
                autoSaveAccumSec = 0.0
                storage.save(engine.state)
            }

            handler.postDelayed(this, TICK_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyWindowInsets()

        storage = CityStorage(this)
        val loadedState = storage.load()
        engine = GameEngine(loadedState)
        lastObservedTier = engine.getCityTier()

        binding.cityCanvas.cityState = engine.state
        binding.cityCanvas.listener = this

        shopAdapter = BuildingShopAdapter { type -> onShopCardClicked(type) }
        binding.rvBuildings.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.rvBuildings.adapter = shopAdapter
        shopAdapter.refresh(engine.state, null)

        setupListeners()
        updateTimeOfDayIcon()
        updateHud()

        checkOfflineEarnings()
    }

    private fun todayEpochDay(): Long = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.topHud.setPadding(0, sys.top, 0, 0)
            binding.bottomDock.updatePadding(bottom = sys.bottom + dp(12))
            insets
        }
    }

    private fun setupListeners() {
        binding.btnCancelBuild.setOnClickListener {
            clearActiveModes()
        }

        binding.btnMoveTool.setOnClickListener {
            buzz()
            if (binding.cityCanvas.moveModeActive) {
                clearActiveModes()
            } else {
                enterMoveMode(null)
            }
        }

        binding.btnExpandLand.setOnClickListener {
            val nextSize = engine.state.gridSize + 1
            val cost = CityEconomy.getGridExpansionCost(engine.state.gridSize) ?: return@setOnClickListener
            if (engine.state.cash < cost) {
                Toast.makeText(
                    this,
                    "Need ${NumberFormatter.formatMoney(cost)} to expand to $nextSize×$nextSize.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            val prevSize = engine.state.gridSize
            val expandedTo = engine.expandGrid()
            if (expandedTo != null) {
                buzz()
                binding.cityCanvas.triggerLandExpansion(prevSize, expandedTo)
                val mid = expandedTo / 2
                binding.cityCanvas.spawnFloatingText(mid, mid, "$expandedTo×$expandedTo Island!", 0xFF7CFFB2.toInt())
                Toast.makeText(this, "Island expanded to $expandedTo×$expandedTo!", Toast.LENGTH_SHORT).show()
                storage.save(engine.state)
                updateHud()
            }
        }

        binding.btnUpgradeCheapest.setOnClickListener {
            val upgraded = engine.upgradeCheapest()
            if (upgraded != null) {
                val (plot, res) = upgraded
                val name = plot.buildingType?.displayName ?: "Building"
                buzz()
                binding.cityCanvas.triggerBounce(plot.row, plot.col)
                binding.cityCanvas.spawnSparkles(
                    plot.row, plot.col, 0xFFFFD84D.toInt(),
                    if (res.hitMilestone) 20 else 8
                )
                binding.cityCanvas.spawnFloatingText(
                    plot.row, plot.col,
                    if (res.hitMilestone) "Lv ${res.newLevel}! ×2!" else "$name Lv ${res.newLevel}!",
                    0xFFFFE57F.toInt()
                )
                storage.save(engine.state)
                updateHud()
            } else {
                Toast.makeText(this, "Save up to upgrade a building!", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnPerks.setOnClickListener {
            buzz()
            showPerksSheet()
        }

        binding.btnGoals.setOnClickListener {
            buzz()
            showCityHubSheet(startTab = if (engine.canClaimDailyReward(todayEpochDay())) 1 else 0)
        }

        binding.goalPill.setOnClickListener {
            val claimable = CityGoals.getClaimableGoals(engine.state)
            if (claimable.isNotEmpty()) {
                val goal = engine.claimGoal(claimable.first().id)
                if (goal != null) {
                    buzz()
                    val mid = engine.state.gridSize / 2
                    binding.cityCanvas.spawnFloatingText(mid, mid, "+${NumberFormatter.formatMoney(goal.rewardCash)}", 0xFFFFE57F.toInt())
                    binding.cityCanvas.spawnSparkles(mid, mid, 0xFFFFD84D.toInt(), 16)
                    Toast.makeText(this, "Goal claimed: +${NumberFormatter.formatMoney(goal.rewardCash)}!", Toast.LENGTH_SHORT).show()
                    storage.save(engine.state)
                    updateHud()
                }
            } else {
                showCityHubSheet(startTab = 0)
            }
        }

        binding.btnTimeOfDay.setOnClickListener {
            buzz()
            engine.state.timeOfDay = engine.state.timeOfDay.next()
            updateTimeOfDayIcon()
            binding.cityCanvas.invalidate()
            storage.save(engine.state)
        }

        binding.btnSettings.setOnClickListener {
            buzz()
            showSettingsDialog()
        }

        binding.btnRushHour.setOnClickListener {
            if (engine.activateRushHour()) {
                buzz()
                val mid = engine.state.gridSize / 2
                binding.cityCanvas.spawnSparkles(mid, mid, 0xFFFFCA45.toInt(), 18)
                binding.cityCanvas.spawnFloatingText(mid, mid, "RUSH ×5!", 0xFFFFE57F.toInt())
                updateHud()
            } else {
                Toast.makeText(this, "Rush Hour recharges as your city runs.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun clearActiveModes() {
        binding.cityCanvas.pendingBuildType = null
        binding.cityCanvas.moveModeActive = false
        binding.cityCanvas.moveSourceCoord = null
        binding.buildModeBanner.visibility = View.GONE
        updateMoveButtonVisual()
        shopAdapter.refresh(engine.state, null)
    }

    private fun enterMoveMode(initialSource: Pair<Int, Int>?) {
        binding.cityCanvas.pendingBuildType = null
        binding.cityCanvas.moveModeActive = true
        binding.cityCanvas.moveSourceCoord = initialSource
        binding.buildModeBanner.visibility = View.VISIBLE
        if (initialSource == null) {
            binding.tvBuildModePrompt.text = "Move Mode: Tap a building to pick up"
        } else {
            val name = engine.state.getPlot(initialSource.first, initialSource.second)?.buildingType?.displayName ?: "building"
            binding.tvBuildModePrompt.text = "Moving $name: Tap any plot to place or swap"
        }
        updateMoveButtonVisual()
        shopAdapter.refresh(engine.state, null)
    }

    private fun updateMoveButtonVisual() {
        val active = binding.cityCanvas.moveModeActive
        binding.btnMoveTool.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, if (active) R.color.brand_amber else R.color.card_bg_locked)
        )
        binding.btnMoveTool.text = if (active) "Moving" else "Move"
    }

    private fun onShopCardClicked(type: BuildingType) {
        buzz()
        if (!CityEconomy.isUnlocked(type, engine.state)) {
            Toast.makeText(
                this,
                "Earn ${NumberFormatter.formatMoney(type.unlockLifetimeEarnings)} lifetime to unlock ${type.displayName}.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val cost = CityEconomy.getBuildCost(type, engine.state)
        if (engine.state.cash < cost) {
            Toast.makeText(
                this,
                "Need ${NumberFormatter.formatMoney(cost)} to build ${type.displayName}.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (binding.cityCanvas.pendingBuildType == type) {
            clearActiveModes()
        } else {
            setBuildMode(type)
        }
    }

    private fun setBuildMode(type: BuildingType?) {
        if (type == null) {
            clearActiveModes()
            return
        }
        binding.cityCanvas.moveModeActive = false
        binding.cityCanvas.moveSourceCoord = null
        binding.cityCanvas.pendingBuildType = type
        binding.buildModeBanner.visibility = View.VISIBLE
        binding.tvBuildModePrompt.text =
            "Tap an empty plot to build ${type.displayName} (${NumberFormatter.formatMoney(CityEconomy.getBuildCost(type, engine.state))})"
        updateMoveButtonVisual()
        shopAdapter.refresh(engine.state, type)
    }

    override fun onGoldenDeliveryTapped() {
        val delivery = engine.claimGoldenDelivery() ?: return
        binding.cityCanvas.activeDelivery = null
        buzz()
        binding.cityCanvas.triggerBounce(delivery.row, delivery.col)
        binding.cityCanvas.spawnSparkles(delivery.row, delivery.col, 0xFFFFD84D.toInt(), 22)
        binding.cityCanvas.spawnFloatingText(
            delivery.row, delivery.col,
            "GOLDEN +${NumberFormatter.formatMoney(delivery.rewardCash)}!",
            0xFFFFE57F.toInt()
        )
        storage.save(engine.state)
        updateHud()
    }

    override fun onPlotTapped(row: Int, col: Int) {
        val plot = engine.state.getPlot(row, col) ?: return

        if (binding.cityCanvas.moveModeActive) {
            val source = binding.cityCanvas.moveSourceCoord
            if (source == null) {
                if (plot.isEmpty) {
                    Toast.makeText(this, "Pick an occupied building to move.", Toast.LENGTH_SHORT).show()
                } else {
                    buzz()
                    enterMoveMode(row to col)
                }
            } else if (source == row to col) {
                enterMoveMode(null)
            } else {
                val res = engine.moveOrSwap(source.first, source.second, row, col)
                if (res.success) {
                    buzz()
                    binding.cityCanvas.triggerBounce(row, col)
                    if (res.swapped) binding.cityCanvas.triggerBounce(source.first, source.second)
                    val synergyPct = (CityEconomy.getAdjacencyUniqueTypes(engine.state, plot) *
                            CityEconomy.getAdjacencyStepPerUniqueType(engine.state) * 100).roundToInt()
                    val msg = when {
                        synergyPct > 0 -> "Synergy +$synergyPct%!"
                        res.swapped -> "Swapped!"
                        else -> "Moved!"
                    }
                    binding.cityCanvas.spawnFloatingText(row, col, msg, 0xFF7CFFB2.toInt())
                    binding.cityCanvas.spawnSparkles(row, col, 0xFF7ED6DF.toInt(), 10)
                    storage.save(engine.state)
                    clearActiveModes()
                    updateHud()
                }
            }
            return
        }

        val pending = binding.cityCanvas.pendingBuildType
        if (pending != null) {
            if (plot.isEmpty) {
                placeBuilding(pending, row, col)
            } else {
                Toast.makeText(this, "That plot already has a building.", Toast.LENGTH_SHORT).show()
            }
            return
        }

        if (plot.isEmpty) {
            buzz()
            showQuickBuildSheet(row, col)
            return
        }

        val outcome = engine.tapPlot(row, col)
        when (outcome) {
            is TapPlotOutcome.BonusCollected -> {
                buzz()
                binding.cityCanvas.triggerBounce(row, col)
                binding.cityCanvas.spawnFloatingText(
                    row, col, "+${NumberFormatter.formatMoney(outcome.amount)}", 0xFFFFE57F.toInt()
                )
                binding.cityCanvas.spawnSparkles(row, col, 0xFFFFE082.toInt(), 5)
                binding.cityCanvas.selectedPlotCoord = row to col
                showBuildingInspector(plot)
            }
            is TapPlotOutcome.ConstructionSpedUp -> {
                buzz()
                binding.cityCanvas.triggerBounce(row, col)
                if (outcome.finishedNow) {
                    binding.cityCanvas.spawnSparkles(row, col, 0xFFFFD84D.toInt(), 14)
                    binding.cityCanvas.spawnFloatingText(row, col, "Built!", 0xFF7CFFB2.toInt())
                } else {
                    binding.cityCanvas.spawnFloatingText(row, col, "-1s!", 0xFF9DF4FF.toInt())
                }
            }
            TapPlotOutcome.EmptyPlot -> Unit
        }
        updateHud()
    }

    private fun placeBuilding(type: BuildingType, row: Int, col: Int) {
        val placed = engine.build(type, row, col)
        if (placed == null) {
            Toast.makeText(
                this,
                "Need ${NumberFormatter.formatMoney(CityEconomy.getBuildCost(type, engine.state))}!",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        buzz()
        binding.cityCanvas.triggerBounce(row, col)
        binding.cityCanvas.spawnSparkles(
            row, col,
            if (placed.isBuilt) 0xFFFFD84D.toInt() else 0xFFFFB74D.toInt(),
            12
        )
        val synergyPct = (CityEconomy.getAdjacencyUniqueTypes(engine.state, placed) *
                CityEconomy.getAdjacencyStepPerUniqueType(engine.state) * 100).roundToInt()
        val label = when {
            placed.isUnderConstruction -> "Building..."
            synergyPct > 0 -> "Synergy +$synergyPct%!"
            else -> "${type.displayName}!"
        }
        binding.cityCanvas.spawnFloatingText(
            row, col, label, if (synergyPct > 0) 0xFF7CFFB2.toInt() else 0xFFFFFFFF.toInt()
        )
        clearActiveModes()
        storage.save(engine.state)
        updateHud()
    }

    private fun showQuickBuildSheet(row: Int, col: Int) {
        val dialog = BottomSheetDialog(this, R.style.ThemeOverlay_SkylineBuilder_BottomSheet)
        val sheet = SheetQuickBuildBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)

        val unlockedTypes = BuildingType.entries.filter { CityEconomy.isUnlocked(it, engine.state) }
        for (type in unlockedTypes) {
            val rowBinding = ItemQuickBuildRowBinding.inflate(layoutInflater, sheet.quickBuildList, false)
            val cost = CityEconomy.getBuildCost(type, engine.state)
            val affordable = engine.state.cash >= cost
            rowBinding.ivQuickIcon.buildingType = type
            rowBinding.ivQuickIcon.isLocked = false
            rowBinding.tvQuickName.text = type.displayName
            val effTime = CityEconomy.getBuildTimeSeconds(type, engine.state)
            val timeLabel = if (effTime <= 0.0) "Instant" else "${effTime.roundToInt()}s"
            rowBinding.tvQuickDetails.text = "+${NumberFormatter.formatRate(type.baseIncomePerSec)} • $timeLabel"
            rowBinding.tvQuickCost.text = NumberFormatter.formatMoney(cost)
            rowBinding.tvQuickCost.setTextColor(
                ContextCompat.getColor(this, if (affordable) R.color.text_primary else R.color.text_secondary)
            )
            rowBinding.root.alpha = if (affordable) 1f else 0.6f
            rowBinding.root.setOnClickListener {
                if (affordable) {
                    dialog.dismiss()
                    placeBuilding(type, row, col)
                } else {
                    Toast.makeText(this, "Need ${NumberFormatter.formatMoney(cost)}.", Toast.LENGTH_SHORT).show()
                }
            }
            sheet.quickBuildList.addView(rowBinding.root)
        }
        dialog.show()
    }

    private fun showPerksSheet() {
        val dialog = BottomSheetDialog(this, R.style.ThemeOverlay_SkylineBuilder_BottomSheet)
        val sheet = SheetPerksBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)

        fun populate() {
            sheet.perksContainer.removeAllViews()
            for (perk in CityPerk.entries) {
                val row = ItemPerkRowBinding.inflate(layoutInflater, sheet.perksContainer, false)
                val lvl = engine.state.getPerkLevel(perk)
                val maxed = lvl >= perk.maxLevel
                row.tvPerkName.text = perk.displayName
                row.tvPerkLevel.text = "$lvl / ${perk.maxLevel}"
                row.tvPerkDesc.text = perk.description
                row.tvPerkEffect.text = "Now: ${CityEconomy.getPerkEffectSummary(perk, lvl)}"

                if (maxed) {
                    row.btnBuyPerk.isEnabled = false
                    row.btnBuyPerk.text = "MAX"
                    row.btnBuyPerk.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(this, R.color.brand_amber)
                    )
                } else {
                    val cost = perk.costForNextLevel(lvl)
                    val affordable = engine.state.cash >= cost
                    row.btnBuyPerk.isEnabled = affordable
                    row.btnBuyPerk.alpha = if (affordable) 1f else 0.55f
                    row.btnBuyPerk.text = NumberFormatter.formatMoney(cost)
                    row.btnBuyPerk.setOnClickListener {
                        if (engine.buyPerk(perk)) {
                            buzz()
                            val mid = engine.state.gridSize / 2
                            binding.cityCanvas.spawnSparkles(mid, mid, 0xFF7CFFB2.toInt(), 14)
                            storage.save(engine.state)
                            updateHud()
                            populate()
                        }
                    }
                }
                sheet.perksContainer.addView(row.root)
            }
        }

        populate()
        dialog.show()
    }

    private fun showBuildingInspector(plot: PlotState) {
        activeInspectorDialog?.dismiss()
        val type = plot.buildingType ?: return
        val dialog = BottomSheetDialog(this, R.style.ThemeOverlay_SkylineBuilder_BottomSheet)
        val sheet = SheetBuildingInspectorBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)

        activeInspectorPlot = plot
        activeInspectorBinding = sheet
        activeInspectorDialog = dialog

        sheet.ivPreview.buildingType = type
        sheet.tvInspectorName.text = type.displayName
        sheet.tvInspectorDesc.text = type.description

        sheet.btnBuyX1.setOnClickListener {
            upgradeMode = UpgradeMode.X1
            refreshOpenInspector()
        }
        sheet.btnBuyX5.setOnClickListener {
            upgradeMode = UpgradeMode.X5
            refreshOpenInspector()
        }
        sheet.btnBuyMax.setOnClickListener {
            upgradeMode = UpgradeMode.MAX
            refreshOpenInspector()
        }

        sheet.btnUpgrade.setOnClickListener {
            val result = when (upgradeMode) {
                UpgradeMode.X1 -> engine.upgradeLevels(plot.row, plot.col, 1)
                UpgradeMode.X5 -> engine.upgradeLevels(plot.row, plot.col, 5)
                UpgradeMode.MAX -> engine.upgradeMax(plot.row, plot.col)
            }
            if (result.levelsBought > 0) {
                buzz()
                binding.cityCanvas.triggerBounce(plot.row, plot.col)
                binding.cityCanvas.spawnSparkles(
                    plot.row, plot.col, 0xFFFFD84D.toInt(),
                    if (result.hitMilestone) 22 else 10
                )
                val msg = when {
                    result.hitMilestone -> "Lv ${result.newLevel}! ×2!"
                    result.levelsBought > 1 -> "+${result.levelsBought} Lv (${result.newLevel})!"
                    else -> "Lv ${result.newLevel}!"
                }
                binding.cityCanvas.spawnFloatingText(plot.row, plot.col, msg, 0xFFFFE57F.toInt())
                storage.save(engine.state)
                updateHud()
                refreshOpenInspector()
            } else {
                Toast.makeText(this, "Not enough cash for that upgrade.", Toast.LENGTH_SHORT).show()
            }
        }

        sheet.btnCollectBonus.setOnClickListener {
            val outcome = engine.tapPlot(plot.row, plot.col)
            if (outcome is TapPlotOutcome.BonusCollected) {
                buzz()
                binding.cityCanvas.triggerBounce(plot.row, plot.col)
                binding.cityCanvas.spawnFloatingText(
                    plot.row, plot.col, "+${NumberFormatter.formatMoney(outcome.amount)}", 0xFFFFE57F.toInt()
                )
                updateHud()
                refreshOpenInspector()
            }
        }

        sheet.btnMoveBuilding.setOnClickListener {
            val src = plot.row to plot.col
            dialog.dismiss()
            enterMoveMode(src)
        }

        sheet.btnDemolish.setOnClickListener {
            val refund = CityEconomy.getDemolishRefund(plot)
            MaterialAlertDialogBuilder(this)
                .setTitle("Demolish ${type.displayName}?")
                .setMessage("You'll recover ${NumberFormatter.formatMoney(refund)} (70% refund) and free this plot.")
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.demolish) { _, _ ->
                    engine.demolish(plot.row, plot.col)
                    binding.cityCanvas.selectedPlotCoord = null
                    binding.cityCanvas.spawnFloatingText(
                        plot.row, plot.col, "+${NumberFormatter.formatMoney(refund)}", 0xFFFFFFFF.toInt()
                    )
                    dialog.dismiss()
                    storage.save(engine.state)
                    updateHud()
                }
                .show()
        }

        dialog.setOnDismissListener {
            binding.cityCanvas.selectedPlotCoord = null
            activeInspectorPlot = null
            activeInspectorBinding = null
            activeInspectorDialog = null
        }

        refreshOpenInspector()
        dialog.show()
    }

    private fun refreshOpenInspector() {
        val plot = activeInspectorPlot ?: return
        val sheet = activeInspectorBinding ?: return
        val type = plot.buildingType ?: return

        sheet.tvInspectorLevel.text = "Level ${plot.level}"
        val plotRate = CityEconomy.getPlotIncomePerSec(
            engine.state, plot, engine.comboMultiplier, activeFestival = engine.activeFestival
        )
        sheet.tvInspectorIncome.text = NumberFormatter.formatRate(plotRate)

        val uniqueNeighbors = CityEconomy.getAdjacencyUniqueTypes(engine.state, plot)
        val perNeighborPct = (CityEconomy.getAdjacencyStepPerUniqueType(engine.state) * 100).roundToInt()
        sheet.tvInspectorSynergy.text = "+${uniqueNeighbors * perNeighborPct}%"

        val nextMilestone = CityEconomy.getNextMilestoneLevel(plot.level)
        sheet.tvInspectorMilestone.text = if (nextMilestone != null) "Lv $nextMilestone" else "MAX"

        val selectedTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_amber))
        val idleTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.card_bg_locked))
        sheet.btnBuyX1.backgroundTintList = if (upgradeMode == UpgradeMode.X1) selectedTint else idleTint
        sheet.btnBuyX5.backgroundTintList = if (upgradeMode == UpgradeMode.X5) selectedTint else idleTint
        sheet.btnBuyMax.backgroundTintList = if (upgradeMode == UpgradeMode.MAX) selectedTint else idleTint

        val quote = when (upgradeMode) {
            UpgradeMode.X1 -> CityEconomy.quoteFixedUpgrade(type, plot.level, 1)
            UpgradeMode.X5 -> CityEconomy.quoteFixedUpgrade(type, plot.level, 5)
            UpgradeMode.MAX -> CityEconomy.quoteMaxUpgrade(type, plot.level, engine.state.cash)
        }
        val canAfford = quote.levelsToBuy > 0 && engine.state.cash >= quote.totalCost
        sheet.btnUpgrade.text = if (quote.levelsToBuy <= 0) {
            "Need ${NumberFormatter.formatMoney(quote.totalCost)} for Lv ${plot.level + 1}"
        } else {
            "Upgrade +${quote.levelsToBuy} → Lv ${quote.targetLevel} • ${NumberFormatter.formatMoney(quote.totalCost)}"
        }
        sheet.btnUpgrade.isEnabled = canAfford
        sheet.btnUpgrade.alpha = if (canAfford) 1f else 0.55f

        val refund = CityEconomy.getDemolishRefund(plot)
        sheet.btnDemolish.text = "Sell ${NumberFormatter.formatMoney(refund)}"
    }

    private fun showCityHubSheet(startTab: Int = 0) {
        val dialog = BottomSheetDialog(this, R.style.ThemeOverlay_SkylineBuilder_BottomSheet)
        val sheet = SheetGoalsBinding.inflate(layoutInflater)
        dialog.setContentView(sheet.root)

        val selectedTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_amber))
        val idleTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.card_bg_locked))

        fun selectTab(index: Int) {
            sheet.panelGoals.visibility = if (index == 0) View.VISIBLE else View.GONE
            sheet.panelDaily.visibility = if (index == 1) View.VISIBLE else View.GONE
            sheet.panelStats.visibility = if (index == 2) View.VISIBLE else View.GONE
            sheet.tabGoals.backgroundTintList = if (index == 0) selectedTint else idleTint
            sheet.tabDaily.backgroundTintList = if (index == 1) selectedTint else idleTint
            sheet.tabStats.backgroundTintList = if (index == 2) selectedTint else idleTint
        }

        fun populateGoals() {
            val s = engine.state
            val tier = engine.getCityTier()
            sheet.tvStatsLine.text =
                "${tier.displayName} (${s.gridSize}×${s.gridSize}) • Lifetime: ${NumberFormatter.formatMoney(s.lifetimeEarnings)}"

            val pendingPermits = CityEconomy.getPendingGoldenPermits(s.runEarnings)
            if (pendingPermits > 0) {
                sheet.tvPrestigeInfo.text =
                    "Ready! Expand now for +$pendingPermits Golden Permit(s) (+${pendingPermits * 25}% permanent income). Perks & themes stay!"
                sheet.btnPrestige.isEnabled = true
                sheet.btnPrestige.text = "Claim +$pendingPermits Permit(s) & Expand"
            } else {
                val needed = CityEconomy.PRESTIGE_UNLOCK_RUN_EARNINGS
                sheet.tvPrestigeInfo.text =
                    "Run: ${NumberFormatter.formatMoney(s.runEarnings)} / ${NumberFormatter.formatMoney(needed)} (Owned: ${s.goldenPermits} Permits)"
                sheet.btnPrestige.isEnabled = false
                sheet.btnPrestige.text = "Reach ${NumberFormatter.formatMoney(needed)} to Expand"
            }

            sheet.goalsContainer.removeAllViews()
            for (goal in CityGoals.all) {
                val row = ItemGoalRowBinding.inflate(layoutInflater, sheet.goalsContainer, false)
                val claimed = goal.id in s.claimedGoalIds
                val met = goal.isMet(s)
                row.tvGoalTitle.text = if (claimed) "✓ ${goal.title}" else goal.title
                row.tvGoalDesc.text = goal.description
                row.progressGoal.max = 100
                row.progressGoal.progress = if (claimed) 100 else (goal.progressRatio(s) * 100).roundToInt()

                when {
                    claimed -> {
                        row.btnClaimGoal.isEnabled = false
                        row.btnClaimGoal.text = "Done"
                        row.root.alpha = 0.6f
                    }
                    met -> {
                        row.btnClaimGoal.isEnabled = true
                        row.btnClaimGoal.text = "Claim\n+${NumberFormatter.formatMoney(goal.rewardCash)}"
                        row.btnClaimGoal.setOnClickListener {
                            if (engine.claimGoal(goal.id) != null) {
                                buzz()
                                val mid = s.gridSize / 2
                                binding.cityCanvas.spawnSparkles(mid, mid, 0xFFFFD84D.toInt(), 16)
                                storage.save(engine.state)
                                updateHud()
                                populateGoals()
                            }
                        }
                    }
                    else -> {
                        row.btnClaimGoal.isEnabled = false
                        row.btnClaimGoal.text = "+${NumberFormatter.formatMoney(goal.rewardCash)}"
                    }
                }
                sheet.goalsContainer.addView(row.root)
            }
        }

        fun populateDaily() {
            val today = todayEpochDay()
            val canClaim = engine.canClaimDailyReward(today)
            val nextDay = engine.getNextDailyStreakDay(today)
            sheet.tvDailyStatus.text = "Streak Day $nextDay of 7 (Best: ${engine.state.bestDailyStreak})"

            sheet.dailyCalendarContainer.removeAllViews()
            for (day in 1..7) {
                val reward = CityEconomy.getDailyReward(engine.state, day)
                val tv = TextView(this).apply {
                    val status = when {
                        canClaim && day < nextDay -> "✓ Claimed"
                        !canClaim && day <= nextDay -> "✓ Claimed"
                        canClaim && day == nextDay -> "★ TODAY"
                        else -> "Upcoming"
                    }
                    text = "Day $day  •  +${NumberFormatter.formatMoney(reward)}   ($status)"
                    textSize = 13f
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    setBackgroundResource(
                        if (canClaim && day == nextDay) R.drawable.bg_shop_card_selected else R.drawable.bg_shop_card
                    )
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                }
                val lp = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = dp(6)
                sheet.dailyCalendarContainer.addView(tv, lp)
            }

            if (canClaim) {
                val reward = CityEconomy.getDailyReward(engine.state, nextDay)
                sheet.btnClaimDaily.isEnabled = true
                sheet.btnClaimDaily.text = "Claim Day $nextDay • +${NumberFormatter.formatMoney(reward)}"
                sheet.btnClaimDaily.setOnClickListener {
                    val claim = engine.claimDailyReward(today)
                    if (claim != null) {
                        buzz()
                        val mid = engine.state.gridSize / 2
                        binding.cityCanvas.spawnSparkles(mid, mid, 0xFFFFD84D.toInt(), 20)
                        binding.cityCanvas.spawnFloatingText(mid, mid, "Day ${claim.streakDay} +${NumberFormatter.formatMoney(claim.rewardCash)}!", 0xFFFFE57F.toInt())
                        storage.save(engine.state)
                        updateHud()
                        populateDaily()
                    }
                }
            } else {
                sheet.btnClaimDaily.isEnabled = false
                sheet.btnClaimDaily.text = "Come back tomorrow!"
            }
        }

        fun populateStats() {
            val s = engine.state
            val totalPerks = s.perkLevels.values.sum()
            sheet.tvDetailedStats.text = buildString {
                appendLine("City Tier: ${engine.getCityTier().displayName} (${s.gridSize}×${s.gridSize})")
                appendLine("Lifetime Earnings: ${NumberFormatter.formatMoney(s.lifetimeEarnings)}")
                appendLine("Biggest Rush ×5 Haul: ${NumberFormatter.formatMoney(s.biggestRushHaul)}")
                appendLine("Buildings Built: ${s.totalBuildingsBuilt}  •  Upgrades: ${s.totalUpgrades}")
                appendLine("Golden Deliveries: ${s.totalGoldenDeliveries}  •  Festivals: ${s.totalFestivals}")
                appendLine("Research Perk Levels: $totalPerks  •  Best Streak: ${s.bestDailyStreak}d")
                append("Golden Permits: ${s.goldenPermits} (+${s.goldenPermits * 25}% permanent)")
            }

            sheet.statsBarsContainer.removeAllViews()
            val sorted = s.earningsByType.entries
                .mapNotNull { (id, amount) -> BuildingType.fromId(id)?.let { it to amount } }
                .sortedByDescending { it.second }
                .take(8)
            val maxAmount = sorted.maxOfOrNull { it.second } ?: 1.0

            if (sorted.isEmpty()) {
                val emptyTv = TextView(this).apply {
                    text = "Build and earn cash to see your top-performing buildings here!"
                    textSize = 13f
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                }
                sheet.statsBarsContainer.addView(emptyTv)
            } else {
                for ((type, amt) in sorted) {
                    val row = ItemStatBarBinding.inflate(layoutInflater, sheet.statsBarsContainer, false)
                    row.tvStatLabel.text = type.displayName
                    row.tvStatValue.text = NumberFormatter.formatMoney(amt)
                    row.progressStat.max = 100
                    row.progressStat.progress = ((amt / maxAmount) * 100).roundToInt().coerceIn(2, 100)
                    sheet.statsBarsContainer.addView(row.root)
                }
            }
        }

        sheet.tabGoals.setOnClickListener { populateGoals(); selectTab(0) }
        sheet.tabDaily.setOnClickListener { populateDaily(); selectTab(1) }
        sheet.tabStats.setOnClickListener { populateStats(); selectTab(2) }

        sheet.btnPrestige.setOnClickListener {
            val pending = CityEconomy.getPendingGoldenPermits(engine.state.runEarnings)
            if (pending <= 0) return@setOnClickListener
            MaterialAlertDialogBuilder(this)
                .setTitle("Expand City?")
                .setMessage("Reset your current island to earn +$pending Golden Permit(s) (+${pending * 25}% permanent income)? Perks & themes stay!")
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("Expand!") { _, _ ->
                    engine.performPrestige()
                    lastObservedTier = engine.getCityTier()
                    binding.cityCanvas.activeDelivery = null
                    binding.cityCanvas.activeFestival = null
                    binding.cityCanvas.resetCamera()
                    buzz()
                    binding.cityCanvas.spawnSparkles(2, 2, 0xFFFFE57F.toInt(), 24)
                    storage.save(engine.state)
                    dialog.dismiss()
                    clearActiveModes()
                    updateHud()
                    Toast.makeText(this, "New District started with +$pending Golden Permit(s)!", Toast.LENGTH_LONG).show()
                }
                .show()
        }

        populateGoals()
        populateDaily()
        populateStats()
        selectTab(startTab)
        dialog.show()
    }

    private fun showThemePickerDialog() {
        val themes = IslandTheme.entries
        val labels = themes.map { t ->
            val currentTag = if (t == engine.state.islandTheme) " ✓" else ""
            if (t.isUnlocked(engine.state.lifetimeEarnings)) {
                "${t.displayName}$currentTag"
            } else {
                "🔒 ${t.displayName} (${NumberFormatter.formatMoney(t.unlockLifetimeEarnings)})"
            }
        }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("Island Theme")
            .setItems(labels) { _, idx ->
                val chosen = themes[idx]
                if (engine.setIslandTheme(chosen)) {
                    buzz()
                    binding.cityCanvas.invalidate()
                    storage.save(engine.state)
                    Toast.makeText(this, "Switched to ${chosen.displayName}!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(
                        this,
                        "Earn ${NumberFormatter.formatMoney(chosen.unlockLifetimeEarnings)} lifetime to unlock ${chosen.displayName}.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    private fun showSettingsDialog() {
        val hapticsLabel = if (engine.state.hapticsEnabled) "Haptics: ON" else "Haptics: OFF"
        val items = arrayOf(
            "Island Theme: ${engine.state.islandTheme.displayName}",
            "Weather: ${engine.state.weatherType.label}",
            "Lighting: ${engine.state.timeOfDay.label}",
            hapticsLabel,
            "Export Save Code",
            "Import Save Code",
            "Reset Camera",
            "Reset City Save"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Skyline Builder v1.3.0")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showThemePickerDialog()
                    1 -> {
                        engine.state.weatherType = engine.state.weatherType.next()
                        binding.cityCanvas.invalidate()
                        storage.save(engine.state)
                        Toast.makeText(this, "Weather: ${engine.state.weatherType.label}", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        engine.state.timeOfDay = engine.state.timeOfDay.next()
                        updateTimeOfDayIcon()
                        binding.cityCanvas.invalidate()
                        storage.save(engine.state)
                    }
                    3 -> {
                        engine.state.hapticsEnabled = !engine.state.hapticsEnabled
                        storage.save(engine.state)
                    }
                    4 -> showExportSaveDialog()
                    5 -> showImportSaveDialog()
                    6 -> binding.cityCanvas.resetCamera()
                    7 -> confirmResetSave()
                }
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    private fun showExportSaveDialog() {
        val code = CityStorage.exportSaveCode(engine.state)
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Skyline Builder Save", code))
        Toast.makeText(this, "Save code copied to clipboard!", Toast.LENGTH_SHORT).show()

        MaterialAlertDialogBuilder(this)
            .setTitle("Export Save Code")
            .setMessage("Copied to your clipboard. Save this string anywhere to back up or transfer your city (${code.length} chars).")
            .setPositiveButton("Copy Again") { _, _ ->
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Skyline Builder Save", code))
                Toast.makeText(this, "Copied!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }

    private fun showImportSaveDialog() {
        val input = android.widget.EditText(this).apply {
            hint = "Paste SKYL1:... save code"
            setPadding(dp(18), dp(14), dp(18), dp(14))
            minLines = 3
            maxLines = 6
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Import Save Code")
            .setMessage("Paste a backup code exported from Skyline Builder. This replaces your current city.")
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton("Import") { _, _ ->
                val raw = input.text?.toString().orEmpty()
                val restored = CityStorage.importSaveCode(raw)
                if (restored == null) {
                    Toast.makeText(this, "Invalid save code. Nothing was changed.", Toast.LENGTH_LONG).show()
                } else {
                    engine = GameEngine(restored)
                    lastObservedTier = engine.getCityTier()
                    binding.cityCanvas.cityState = engine.state
                    binding.cityCanvas.activeDelivery = null
                    binding.cityCanvas.activeFestival = null
                    binding.cityCanvas.resetCamera()
                    storage.save(engine.state)
                    clearActiveModes()
                    updateTimeOfDayIcon()
                    updateHud()
                    Toast.makeText(this, "City restored successfully!", Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun confirmResetSave() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Reset City Save?")
            .setMessage("This will erase your island, cash, perks, and Golden Permits and start fresh.")
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton("Reset") { _, _ ->
                storage.clear()
                engine = GameEngine()
                lastObservedTier = engine.getCityTier()
                binding.cityCanvas.cityState = engine.state
                binding.cityCanvas.activeDelivery = null
                binding.cityCanvas.activeFestival = null
                binding.cityCanvas.resetCamera()
                clearActiveModes()
                updateTimeOfDayIcon()
                updateHud()
            }
            .show()
    }

    private fun checkOfflineEarnings() {
        val savedAt = engine.state.lastSavedTimestampMs
        if (savedAt <= 0L) return
        val elapsedSec = ((System.currentTimeMillis() - savedAt) / 1000.0).coerceAtLeast(0.0)
        val (earned, cappedSec) = engine.applyOfflineEarnings(elapsedSec)
        if (earned >= 1.0) {
            storage.save(engine.state)
            updateHud()
            MaterialAlertDialogBuilder(this)
                .setTitle("Welcome Back!")
                .setMessage(
                    "Your city kept earning while you were away for ${NumberFormatter.formatDuration(cappedSec)}.\n\nCollected: ${NumberFormatter.formatMoney(earned)}"
                )
                .setPositiveButton("Awesome!") { _, _ ->
                    buzz()
                    val mid = engine.state.gridSize / 2
                    binding.cityCanvas.spawnFloatingText(mid, mid, "+${NumberFormatter.formatMoney(earned)}", 0xFFFFE57F.toInt())
                    binding.cityCanvas.spawnSparkles(mid, mid, 0xFFFFD84D.toInt(), 18)
                }
                .show()
        }
    }

    private fun updateHud() {
        val s = engine.state
        binding.tvCash.text = NumberFormatter.formatMoney(s.cash)
        binding.tvIncomeRate.text = "+${NumberFormatter.formatRate(engine.getCurrentIncomePerSec())}"
        binding.tvCityTier.text = engine.getCityTier().displayName

        val rushMult = if (s.rushActiveRemainingSec > 0.0) CityEconomy.RUSH_MULTIPLIER else 1.0
        val activeMult = rushMult * engine.comboMultiplier
        if (activeMult > 1.05) {
            binding.tvMultiplierBadge.visibility = View.VISIBLE
            binding.tvMultiplierBadge.text = String.format(java.util.Locale.US, "×%.1f", activeMult)
        } else {
            binding.tvMultiplierBadge.visibility = View.GONE
        }

        if (s.goldenPermits > 0) {
            binding.tvPermitsPill.visibility = View.VISIBLE
            binding.tvPermitsPill.text = "★ ${s.goldenPermits}"
        } else {
            binding.tvPermitsPill.visibility = View.GONE
        }

        // Festival Boom floating pill
        val fest = engine.activeFestival
        if (fest != null) {
            binding.tvFestivalPill.visibility = View.VISIBLE
            binding.tvFestivalPill.text =
                "Festival: ${fest.buildingType.displayName} ×${String.format(java.util.Locale.US, "%.1f", fest.multiplier)} • ${fest.remainingSec.roundToInt()}s"
        } else {
            binding.tvFestivalPill.visibility = View.GONE
        }

        val builtCount = s.plots.count { it.buildingType != null }
        binding.tvPlotCount.text = "$builtCount / ${s.plots.size} (${s.gridSize}×${s.gridSize})"

        // Upgrade Cheapest floating QoL chip
        val cheapest = engine.findCheapestUpgrade()
        if (cheapest != null && s.cash >= cheapest.second) {
            val (plot, cost) = cheapest
            val labelName = plot.buildingType?.displayName ?: "Building"
            binding.btnUpgradeCheapest.visibility = View.VISIBLE
            binding.btnUpgradeCheapest.text = "↑ $labelName • ${NumberFormatter.formatMoney(cost)}"
        } else {
            binding.btnUpgradeCheapest.visibility = View.GONE
        }

        // Expand Land button state
        val expandCost = CityEconomy.getGridExpansionCost(s.gridSize)
        if (expandCost == null) {
            binding.btnExpandLand.visibility = View.GONE
        } else {
            binding.btnExpandLand.visibility = View.VISIBLE
            val next = s.gridSize + 1
            val canExpand = s.cash >= expandCost
            binding.btnExpandLand.text = "Expand ${next}×${next} • ${NumberFormatter.formatMoney(expandCost)}"
            binding.btnExpandLand.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this, if (canExpand) R.color.brand_teal else R.color.brand_navy)
            )
            binding.btnExpandLand.alpha = if (canExpand) 1f else 0.72f
        }

        // Goal pill & trophy badge (lights up for claimable goals OR unclaimed daily reward!)
        val claimable = CityGoals.getClaimableGoals(s)
        val dailyReady = engine.canClaimDailyReward(todayEpochDay())
        binding.goalBadgeDot.visibility = if (claimable.isNotEmpty() || dailyReady) View.VISIBLE else View.GONE
        val activeGoal = claimable.firstOrNull() ?: CityGoals.getActiveGoal(s)
        if (activeGoal == null) {
            binding.goalPill.visibility = View.GONE
        } else {
            binding.goalPill.visibility = View.VISIBLE
            if (claimable.isNotEmpty()) {
                binding.tvGoalPillTitle.text = "Claim: ${activeGoal.title}"
                binding.tvGoalPillTitle.setTextColor(ContextCompat.getColor(this, R.color.brand_amber_dark))
                binding.tvGoalPillReward.text = "+${NumberFormatter.formatMoney(activeGoal.rewardCash)}"
            } else {
                val pct = (activeGoal.progressRatio(s) * 100).roundToInt()
                binding.tvGoalPillTitle.text = "${activeGoal.title} ($pct%)"
                binding.tvGoalPillTitle.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                binding.tvGoalPillReward.text = "+${NumberFormatter.formatMoney(activeGoal.rewardCash)}"
            }
        }

        // Rush Hour button state
        when {
            s.rushActiveRemainingSec > 0.0 -> {
                binding.btnRushHour.text = "×5 • ${s.rushActiveRemainingSec.roundToInt()}s"
                binding.btnRushHour.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.brand_teal)
                )
            }
            engine.isRushReady() -> {
                binding.btnRushHour.text = getString(R.string.rush_ready)
                binding.btnRushHour.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.brand_amber)
                )
            }
            else -> {
                val left = (engine.getRushChargeTargetSec() - s.rushChargeSeconds).roundToInt().coerceAtLeast(1)
                binding.btnRushHour.text = "Rush ${left}s"
                binding.btnRushHour.backgroundTintList = ColorStateList.valueOf(
                    Color.parseColor("#CC1B2A3D")
                )
            }
        }
    }

    private fun updateTimeOfDayIcon() {
        val res = when (engine.state.timeOfDay) {
            TimeOfDay.DAY -> R.drawable.ic_sun
            TimeOfDay.SUNSET -> R.drawable.ic_sunset
            TimeOfDay.NIGHT -> R.drawable.ic_moon
        }
        binding.ivTimeIcon.setImageResource(res)
    }

    private fun buzz() {
        if (engine.state.hapticsEnabled) {
            binding.cityCanvas.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    override fun onResume() {
        super.onResume()
        lastTickMs = System.currentTimeMillis()
        handler.post(tickRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tickRunnable)
        storage.save(engine.state)
    }

    companion object {
        private const val TICK_INTERVAL_MS = 100L
    }
}
