package com.skylinebuilder.game.storage

import android.content.Context
import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState
import com.skylinebuilder.game.model.IslandTheme
import com.skylinebuilder.game.model.TimeOfDay
import com.skylinebuilder.game.model.WeatherType
import org.json.JSONArray
import org.json.JSONObject

class CityStorage(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(state: CityState, nowMs: Long = System.currentTimeMillis()) {
        state.lastSavedTimestampMs = nowMs
        prefs.edit().putString(KEY_STATE, serialize(state)).apply()
    }

    fun load(): CityState {
        val raw = prefs.getString(KEY_STATE, null) ?: return CityState()
        return try {
            deserialize(raw)
        } catch (_: Exception) {
            CityState()
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_STATE).apply()
    }

    companion object {
        private const val PREFS_NAME = "skyline_builder_save"
        private const val KEY_STATE = "city_state_v1"
        private const val SAVE_CODE_PREFIX = "SKYL1:"

        fun exportSaveCode(state: CityState): String {
            val json = serialize(state)
            val encoded = java.util.Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
            return "$SAVE_CODE_PREFIX$encoded"
        }

        fun importSaveCode(code: String): CityState? {
            val trimmed = code.trim()
            val payload = if (trimmed.startsWith(SAVE_CODE_PREFIX)) {
                trimmed.removePrefix(SAVE_CODE_PREFIX)
            } else {
                trimmed
            }
            if (payload.isEmpty()) return null
            return try {
                val json = if (payload.startsWith("{")) {
                    payload
                } else {
                    String(java.util.Base64.getDecoder().decode(payload), Charsets.UTF_8)
                }
                val parsed = deserialize(json)
                if (parsed.plots.isEmpty()) null else parsed
            } catch (_: Exception) {
                null
            }
        }

        fun serialize(state: CityState): String {
            val root = JSONObject()
            root.put("gridSize", state.gridSize)
            root.put("cash", state.cash)
            root.put("runEarnings", state.runEarnings)
            root.put("lifetimeEarnings", state.lifetimeEarnings)
            root.put("goldenPermits", state.goldenPermits)
            root.put("totalBuildingsBuilt", state.totalBuildingsBuilt)
            root.put("totalUpgrades", state.totalUpgrades)
            root.put("totalTaps", state.totalTaps)
            root.put("totalGoldenDeliveries", state.totalGoldenDeliveries)
            root.put("totalFestivals", state.totalFestivals)
            root.put("biggestRushHaul", state.biggestRushHaul)
            root.put("rushChargeSeconds", state.rushChargeSeconds)
            root.put("rushActiveRemainingSec", state.rushActiveRemainingSec)
            root.put("currentRushHaul", state.currentRushHaul)
            root.put("lastDailyClaimEpochDay", state.lastDailyClaimEpochDay)
            root.put("dailyStreakDay", state.dailyStreakDay)
            root.put("bestDailyStreak", state.bestDailyStreak)
            root.put("timeOfDay", state.timeOfDay.name)
            root.put("islandTheme", state.islandTheme.name)
            root.put("weatherType", state.weatherType.name)
            root.put("hapticsEnabled", state.hapticsEnabled)
            root.put("lastSavedTimestampMs", state.lastSavedTimestampMs)

            val goalsArr = JSONArray()
            for (id in state.claimedGoalIds) {
                goalsArr.put(id)
            }
            root.put("claimedGoalIds", goalsArr)

            val perksObj = JSONObject()
            for ((k, v) in state.perkLevels) {
                perksObj.put(k, v)
            }
            root.put("perkLevels", perksObj)

            val earningsObj = JSONObject()
            for ((k, v) in state.earningsByType) {
                earningsObj.put(k, v)
            }
            root.put("earningsByType", earningsObj)

            val plotsArr = JSONArray()
            for (plot in state.plots) {
                val p = JSONObject()
                p.put("row", plot.row)
                p.put("col", plot.col)
                p.put("buildingType", plot.buildingType?.id ?: JSONObject.NULL)
                p.put("level", plot.level)
                p.put("investedCost", plot.investedCost)
                p.put("constructionRemainingSec", plot.constructionRemainingSec)
                p.put("constructionTotalSec", plot.constructionTotalSec)
                p.put("treeSeed", plot.treeSeed)
                plotsArr.put(p)
            }
            root.put("plots", plotsArr)
            return root.toString()
        }

        fun deserialize(json: String): CityState {
            val root = JSONObject(json)
            val savedGridSize = root.optInt("gridSize", CityState.DEFAULT_GRID_SIZE)
                .coerceIn(CityState.DEFAULT_GRID_SIZE, CityState.MAX_GRID_SIZE)

            val state = CityState(
                gridSize = savedGridSize,
                cash = root.optDouble("cash", CityState.STARTING_CASH).coerceAtLeast(0.0),
                runEarnings = root.optDouble("runEarnings", 0.0).coerceAtLeast(0.0),
                lifetimeEarnings = root.optDouble("lifetimeEarnings", 0.0).coerceAtLeast(0.0),
                goldenPermits = root.optInt("goldenPermits", 0).coerceAtLeast(0),
                totalBuildingsBuilt = root.optInt("totalBuildingsBuilt", 0).coerceAtLeast(0),
                totalUpgrades = root.optInt("totalUpgrades", 0).coerceAtLeast(0),
                totalTaps = root.optInt("totalTaps", 0).coerceAtLeast(0),
                totalGoldenDeliveries = root.optInt("totalGoldenDeliveries", 0).coerceAtLeast(0),
                totalFestivals = root.optInt("totalFestivals", 0).coerceAtLeast(0),
                biggestRushHaul = root.optDouble("biggestRushHaul", 0.0).coerceAtLeast(0.0),
                rushChargeSeconds = root.optDouble("rushChargeSeconds", 0.0).coerceAtLeast(0.0),
                rushActiveRemainingSec = root.optDouble("rushActiveRemainingSec", 0.0).coerceAtLeast(0.0),
                currentRushHaul = root.optDouble("currentRushHaul", 0.0).coerceAtLeast(0.0),
                lastDailyClaimEpochDay = root.optLong("lastDailyClaimEpochDay", -1L),
                dailyStreakDay = root.optInt("dailyStreakDay", 0).coerceAtLeast(0),
                bestDailyStreak = root.optInt("bestDailyStreak", 0).coerceAtLeast(0),
                timeOfDay = TimeOfDay.fromName(root.optString("timeOfDay", TimeOfDay.DAY.name)),
                islandTheme = IslandTheme.fromName(root.optString("islandTheme", IslandTheme.MEADOW.name)),
                weatherType = WeatherType.fromName(root.optString("weatherType", WeatherType.CLEAR.name)),
                hapticsEnabled = root.optBoolean("hapticsEnabled", true),
                lastSavedTimestampMs = root.optLong("lastSavedTimestampMs", 0L),
                plots = CityState.createEmptyGrid(savedGridSize)
            )

            val goalsArr = root.optJSONArray("claimedGoalIds")
            if (goalsArr != null) {
                for (i in 0 until goalsArr.length()) {
                    val id = goalsArr.optString(i, "")
                    if (id.isNotEmpty()) state.claimedGoalIds.add(id)
                }
            }

            val perksObj = root.optJSONObject("perkLevels")
            if (perksObj != null) {
                val keys = perksObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    state.perkLevels[k] = perksObj.optInt(k, 0).coerceAtLeast(0)
                }
            }

            val earningsObj = root.optJSONObject("earningsByType")
            if (earningsObj != null) {
                val keys = earningsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = earningsObj.optDouble(k, 0.0)
                    if (v > 0.0) state.earningsByType[k] = v
                }
            }

            val plotsArr = root.optJSONArray("plots")
            if (plotsArr != null) {
                for (i in 0 until plotsArr.length()) {
                    val p = plotsArr.optJSONObject(i) ?: continue
                    val r = p.optInt("row", -1)
                    val c = p.optInt("col", -1)
                    val plot = state.getPlot(r, c) ?: continue
                    val typeId = if (p.isNull("buildingType")) null else p.optString("buildingType", "")
                    val type = typeId?.let { BuildingType.fromId(it) }
                    plot.buildingType = type
                    plot.level = if (type != null) p.optInt("level", 1).coerceAtLeast(1) else 0
                    plot.investedCost = if (type != null) p.optDouble("investedCost", 0.0).coerceAtLeast(0.0) else 0.0
                    plot.constructionRemainingSec = if (type != null) p.optDouble("constructionRemainingSec", 0.0).coerceAtLeast(0.0) else 0.0
                    plot.constructionTotalSec = if (type != null) p.optDouble("constructionTotalSec", 0.0).coerceAtLeast(0.0) else 0.0
                    plot.treeSeed = p.optInt("treeSeed", plot.treeSeed)
                }
            }
            return state
        }
    }
}
