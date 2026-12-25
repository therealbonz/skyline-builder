package com.skylinebuilder.game.model

data class PlotState(
    val row: Int,
    val col: Int,
    var buildingType: BuildingType? = null,
    var level: Int = 0,
    var investedCost: Double = 0.0,
    var constructionRemainingSec: Double = 0.0,
    var constructionTotalSec: Double = 0.0,
    var treeSeed: Int = (row * 31 + col * 17)
) {
    val isEmpty: Boolean
        get() = buildingType == null

    val isUnderConstruction: Boolean
        get() = buildingType != null && constructionRemainingSec > 0.0

    val isBuilt: Boolean
        get() = buildingType != null && constructionRemainingSec <= 0.0

    val constructionProgress: Float
        get() {
            if (buildingType == null) return 0f
            if (constructionTotalSec <= 0.0) return 1f
            return (1.0 - (constructionRemainingSec / constructionTotalSec)).toFloat().coerceIn(0f, 1f)
        }
}
