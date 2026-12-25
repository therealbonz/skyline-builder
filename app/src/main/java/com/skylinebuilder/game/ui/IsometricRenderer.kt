package com.skylinebuilder.game.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.TimeOfDay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Shared procedural 2.5D isometric renderer used by both the main island canvas
 * and miniature shop card preview icons so visuals stay 100% consistent.
 */
object IsometricRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val tmpRect = RectF()

    fun drawBuilding(
        canvas: Canvas,
        type: BuildingType,
        cx: Float,
        baseY: Float,
        unit: Float,
        level: Int,
        timeOfDay: TimeOfDay,
        animTimeSec: Float
    ) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val extraFloors = ((level - 1) / 4).coerceIn(0, 3)

        // Soft ground contact shadow
        fillPaint.color = if (isNight) Color.argb(95, 6, 10, 24) else Color.argb(55, 25, 42, 30)
        canvas.drawOval(
            cx - unit * 0.72f,
            baseY - unit * 0.24f,
            cx + unit * 0.78f,
            baseY + unit * 0.30f,
            fillPaint
        )

        when (type) {
            BuildingType.COTTAGE -> drawCottage(canvas, cx, baseY, unit, extraFloors, level, isNight, isSunset, animTimeSec)
            BuildingType.BAKERY -> drawBakery(canvas, cx, baseY, unit, extraFloors, level, isNight, isSunset, animTimeSec)
            BuildingType.CAFE -> drawCafe(canvas, cx, baseY, unit, extraFloors, level, isNight, isSunset, animTimeSec)
            BuildingType.WINDMILL -> drawWindmill(canvas, cx, baseY, unit, level, isNight, isSunset, animTimeSec)
            BuildingType.TOWNHOUSE -> drawTownhouse(canvas, cx, baseY, unit, extraFloors, level, isNight, isSunset)
            BuildingType.MARKET_HALL -> drawMarketHall(canvas, cx, baseY, unit, level, isNight, isSunset)
            BuildingType.GRAND_HOTEL -> drawGrandHotel(canvas, cx, baseY, unit, extraFloors, level, isNight, isSunset, animTimeSec)
            BuildingType.TECH_HUB -> drawTechHub(canvas, cx, baseY, unit, extraFloors, level, isNight, isSunset, animTimeSec)
            BuildingType.SKYLINE_SPIRE -> drawSkylineSpire(canvas, cx, baseY, unit, extraFloors, level, isNight, isSunset, animTimeSec)
            BuildingType.SOLAR_ARCOLOGY -> drawSolarArcology(canvas, cx, baseY, unit, level, isNight, isSunset, animTimeSec)
            BuildingType.FLOATING_OBSERVATORY -> drawFloatingObservatory(canvas, cx, baseY, unit, level, isNight, isSunset, animTimeSec)
            BuildingType.ORBITAL_ELEVATOR -> drawOrbitalElevator(canvas, cx, baseY, unit, level, isNight, isSunset, animTimeSec)
            BuildingType.CRYSTAL_CITADEL -> drawCrystalCitadel(canvas, cx, baseY, unit, level, isNight, isSunset, animTimeSec)
        }

        // Golden milestone pennant on upgraded buildings (Lv 5+)
        if (level >= 5) {
            val crownY = baseY - getVisualHeight(type, extraFloors) * unit - unit * 0.12f
            drawCrownSparkle(canvas, cx, crownY, unit * 0.11f, animTimeSec, level >= 10)
        }
    }

    fun getVisualHeight(type: BuildingType, extraFloors: Int = 0): Float = when (type) {
        BuildingType.COTTAGE -> 0.85f + extraFloors * 0.12f
        BuildingType.BAKERY -> 1.0f + extraFloors * 0.14f
        BuildingType.CAFE -> 0.95f + extraFloors * 0.14f
        BuildingType.WINDMILL -> 1.75f
        BuildingType.TOWNHOUSE -> 1.45f + extraFloors * 0.22f
        BuildingType.MARKET_HALL -> 1.15f
        BuildingType.GRAND_HOTEL -> 1.95f + extraFloors * 0.26f
        BuildingType.TECH_HUB -> 2.15f + extraFloors * 0.28f
        BuildingType.SKYLINE_SPIRE -> 2.85f + extraFloors * 0.30f
        BuildingType.SOLAR_ARCOLOGY -> 2.45f
        BuildingType.FLOATING_OBSERVATORY -> 2.65f
        BuildingType.ORBITAL_ELEVATOR -> 3.35f
        BuildingType.CRYSTAL_CITADEL -> 3.15f
    }

    private fun drawCottage(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        extra: Int, level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        val h = u * (0.46f + extra * 0.12f)
        val w = u * 0.56f
        val d = u * 0.28f

        // Little stone garden pad
        drawIsoDiamond(canvas, cx, baseY, w * 1.18f, d * 1.18f, tint(0xFFB7C99E, isNight, isSunset))
        // Walls
        drawIsoBox(
            canvas, cx, baseY, w, d, h,
            top = tint(0xFFF6EFE2, isNight, isSunset),
            left = tint(0xFFF3E6D1, isNight, isSunset),
            right = tint(0xFFDCCAB0, isNight, isSunset)
        )
        // Pitched terracotta roof
        val roofColorL = tint(if (level >= 5) 0xFFC85A38 else 0xFFD96B43, isNight, isSunset)
        val roofColorR = tint(if (level >= 5) 0xFFA4452B else 0xFFB85233, isNight, isSunset)
        drawPitchedRoof(canvas, cx, baseY - h, w * 1.08f, d * 1.08f, u * 0.36f, roofColorL, roofColorR)

        // Chimney + rising smoke puff
        drawIsoBox(
            canvas, cx - w * 0.32f, baseY - h - u * 0.16f, u * 0.11f, u * 0.06f, u * 0.24f,
            top = tint(0xFF7B6356, isNight, isSunset),
            left = tint(0xFFB66A52, isNight, isSunset),
            right = tint(0xFF8C4E3C, isNight, isSunset)
        )
        drawSmokePuff(canvas, cx - w * 0.32f, baseY - h - u * 0.42f, u * 0.07f, t, isNight)

        // Door & warm window
        drawLeftWallRect(canvas, cx, baseY, w, d, 0.38f, 0.62f, 0.0f, h * 0.56f, tint(0xFF7A4B2E, isNight, isSunset))
        val winColor = if (isNight) 0xFFFFDF7A.toInt() else if (isSunset) 0xFFFFC966.toInt() else 0xFF8FC7E2.toInt()
        drawRightWallRect(canvas, cx, baseY, w, d, 0.28f, 0.68f, h * 0.28f, h * 0.68f, winColor)
        drawLeftWallRect(canvas, cx, baseY, w, d, 0.10f, 0.30f, h * 0.30f, h * 0.64f, winColor)
    }

    private fun drawBakery(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        extra: Int, level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        val h = u * (0.62f + extra * 0.14f)
        val w = u * 0.62f
        val d = u * 0.31f

        drawIsoBox(
            canvas, cx, baseY, w, d, h,
            top = tint(0xFFF3DEC0, isNight, isSunset),
            left = tint(0xFFFFF2DC, isNight, isSunset),
            right = tint(0xFFE3CEA8, isNight, isSunset)
        )
        // Warm parapet roof trim
        drawIsoBox(
            canvas, cx, baseY - h, w * 1.04f, d * 1.04f, u * 0.09f,
            top = tint(0xFFCC7A40, isNight, isSunset),
            left = tint(0xFFD9874A, isNight, isSunset),
            right = tint(0xFFB56934, isNight, isSunset)
        )
        // Striped bakery awning on right face
        drawRightAwning(canvas, cx, baseY, w, d, h * 0.42f, tint(0xFFE05246, isNight, isSunset), tint(0xFFFFF8EC, isNight, isSunset))
        // Display window + door
        val winColor = if (isNight) 0xFFFFD86B.toInt() else 0xFFFFE59E.toInt()
        drawRightWallRect(canvas, cx, baseY, w, d, 0.14f, 0.86f, h * 0.05f, h * 0.36f, winColor)
        drawLeftWallRect(canvas, cx, baseY, w, d, 0.35f, 0.65f, 0f, h * 0.46f, tint(0xFF8A4C2C, isNight, isSunset))
        if (extra > 0 || level >= 3) {
            drawWindowRowRight(canvas, cx, baseY, w, d, h * 0.62f, h * 0.84f, 2, if (isNight) 0xFFFFE18A.toInt() else 0xFF8AC2DC.toInt())
        }
        // Chimney + cozy baking smoke
        drawIsoBox(
            canvas, cx + w * 0.25f, baseY - h - u * 0.06f, u * 0.13f, u * 0.065f, u * 0.26f,
            top = tint(0xFF6B5B53, isNight, isSunset),
            left = tint(0xFF9C7B6B, isNight, isSunset),
            right = tint(0xFF7D6153, isNight, isSunset)
        )
        drawSmokePuff(canvas, cx + w * 0.25f, baseY - h - u * 0.34f, u * 0.08f, t + 1.3f, isNight)
    }

    private fun drawCafe(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        extra: Int, level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        val h = u * (0.60f + extra * 0.14f)
        val w = u * 0.56f
        val d = u * 0.28f

        // Patio tile base
        drawIsoDiamond(canvas, cx, baseY, u * 0.72f, u * 0.36f, tint(0xFFD8D0C1, isNight, isSunset))
        // Building shifted slightly back so patio sits up front
        val bx = cx - u * 0.04f
        val by = baseY - u * 0.06f
        drawIsoBox(
            canvas, bx, by, w, d, h,
            top = tint(0xFF538E73, isNight, isSunset),
            left = tint(0xFF63AD8B, isNight, isSunset),
            right = tint(0xFF478367, isNight, isSunset)
        )
        drawIsoBox(
            canvas, bx, by - h, w * 1.05f, d * 1.05f, u * 0.08f,
            top = tint(0xFF3E6F59, isNight, isSunset),
            left = tint(0xFF4D8A6E, isNight, isSunset),
            right = tint(0xFF355E4B, isNight, isSunset)
        )
        val winColor = if (isNight) 0xFFFFDF7A.toInt() else 0xFFD9F1F6.toInt()
        drawRightWallRect(canvas, bx, by, w, d, 0.16f, 0.84f, h * 0.08f, h * 0.48f, winColor)
        drawLeftWallRect(canvas, bx, by, w, d, 0.24f, 0.76f, h * 0.10f, h * 0.48f, winColor)
        drawRightAwning(canvas, bx, by, w, d, h * 0.58f, tint(0xFF2D5944, isNight, isSunset), tint(0xFFF4EEDF, isNight, isSunset))

        // Little patio umbrella bouncing subtly
        val sway = sin(t * 2.2f) * u * 0.01f
        val ux = cx + u * 0.28f
        val uy = baseY + u * 0.09f
        strokePaint.color = tint(0xFF5D4635, isNight, isSunset)
        strokePaint.strokeWidth = (u * 0.035f).coerceAtLeast(1.5f)
        canvas.drawLine(ux, uy, ux + sway, uy - u * 0.22f, strokePaint)
        fillPaint.color = tint(if (level >= 5) 0xFFD99A2E else 0xFFE36B52, isNight, isSunset)
        canvas.drawOval(ux - u * 0.16f + sway, uy - u * 0.30f, ux + u * 0.16f + sway, uy - u * 0.16f, fillPaint)
    }

    private fun drawWindmill(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        // Golden wheat patch
        drawIsoDiamond(canvas, cx, baseY, u * 0.74f, u * 0.37f, tint(0xFFDDC16D, isNight, isSunset))
        // Stone tower base
        drawIsoBox(
            canvas, cx, baseY, u * 0.46f, u * 0.23f, u * 0.42f,
            top = tint(0xFFCBC4B8, isNight, isSunset),
            left = tint(0xFFE5DFD4, isNight, isSunset),
            right = tint(0xFFBDB6A9, isNight, isSunset)
        )
        // Upper tapered tower
        drawIsoBox(
            canvas, cx, baseY - u * 0.42f, u * 0.34f, u * 0.17f, u * 0.68f,
            top = tint(0xFF5D8AA8, isNight, isSunset),
            left = tint(0xFFF3EEE5, isNight, isSunset),
            right = tint(0xFFD3CCC0, isNight, isSunset)
        )
        // Dome cap
        val hubY = baseY - u * 1.12f
        drawPitchedRoof(
            canvas, cx, baseY - u * 1.10f, u * 0.38f, u * 0.19f, u * 0.28f,
            tint(0xFF4C7A99, isNight, isSunset), tint(0xFF3A5F78, isNight, isSunset)
        )
        // Door & tiny window
        drawLeftWallRect(canvas, cx, baseY, u * 0.46f, u * 0.23f, 0.34f, 0.66f, 0f, u * 0.24f, tint(0xFF7B5034, isNight, isSunset))
        if (isNight) {
            drawRightWallRect(canvas, cx, baseY - u * 0.42f, u * 0.34f, u * 0.17f, 0.38f, 0.62f, u * 0.20f, u * 0.42f, 0xFFFFDF7A.toInt())
        }

        // Smoothly rotating wooden sails!
        val hubX = cx + u * 0.19f
        val sailLen = u * 0.64f
        val speed = if (level >= 5) 2.1f else 1.35f
        val angleBase = t * speed
        strokePaint.color = tint(0xFF5F3F26, isNight, isSunset)
        strokePaint.strokeWidth = (u * 0.045f).coerceAtLeast(1.8f)

        for (i in 0 until 4) {
            val a = angleBase + i * (PI.toFloat() / 2f)
            val ex = hubX + cos(a) * sailLen * 0.85f
            val ey = hubY + sin(a) * sailLen
            val px = -sin(a) * u * 0.11f
            val py = cos(a) * u * 0.11f

            // Cloth sail blade
            path.reset()
            path.moveTo(hubX + cos(a) * u * 0.12f, hubY + sin(a) * u * 0.12f)
            path.lineTo(ex, ey)
            path.lineTo(ex + px, ey + py)
            path.lineTo(hubX + cos(a) * u * 0.12f + px * 0.6f, hubY + sin(a) * u * 0.12f + py * 0.6f)
            path.close()
            fillPaint.color = tint(0xFFFAF3E3, isNight, isSunset)
            canvas.drawPath(path, fillPaint)
            canvas.drawLine(hubX, hubY, ex, ey, strokePaint)
        }
        fillPaint.color = tint(0xFF472D1A, isNight, isSunset)
        canvas.drawCircle(hubX, hubY, u * 0.07f, fillPaint)
    }

    private fun drawTownhouse(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        extra: Int, level: Int, isNight: Boolean, isSunset: Boolean
    ) {
        val h = u * (1.05f + extra * 0.22f)
        val w = u * 0.60f
        val d = u * 0.30f

        drawIsoBox(
            canvas, cx, baseY, w, d, h,
            top = tint(0xFFA04843, isNight, isSunset),
            left = tint(0xFFC45B55, isNight, isSunset),
            right = tint(0xFF9C4641, isNight, isSunset)
        )
        // Cornice band
        drawIsoBox(
            canvas, cx, baseY - h, w * 1.04f, d * 1.04f, u * 0.08f,
            top = tint(0xFFF2E6D8, isNight, isSunset),
            left = tint(0xFFF5EBDC, isNight, isSunset),
            right = tint(0xFFD6C7B5, isNight, isSunset)
        )
        // Pitched slate roof
        drawPitchedRoof(
            canvas, cx, baseY - h - u * 0.08f, w * 1.02f, d * 1.02f, u * 0.28f,
            tint(if (level >= 5) 0xFF3E4C5E else 0xFF4D5E70, isNight, isSunset),
            tint(0xFF33404E, isNight, isSunset)
        )
        val winColor = if (isNight) 0xFFFFE285.toInt() else 0xFFB8DCF0.toInt()
        val floors = 3 + extra
        for (f in 0 until floors) {
            val y0 = h * (0.14f + f * (0.76f / floors))
            val y1 = y0 + h * (0.48f / floors)
            drawWindowRowLeft(canvas, cx, baseY, w, d, y0, y1, 2, winColor)
            drawWindowRowRight(canvas, cx, baseY, w, d, y0, y1, 2, winColor)
        }
    }

    private fun drawMarketHall(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        level: Int, isNight: Boolean, isSunset: Boolean
    ) {
        val w = u * 0.72f
        val d = u * 0.36f
        val h = u * 0.56f

        // Plaza pavement
        drawIsoDiamond(canvas, cx, baseY, w * 1.08f, d * 1.08f, tint(0xFFCEC7BC, isNight, isSunset))
        drawIsoBox(
            canvas, cx, baseY, w, d, h,
            top = tint(0xFF3E8E9E, isNight, isSunset),
            left = tint(0xFFEBE4D6, isNight, isSunset),
            right = tint(0xFFD2C8B7, isNight, isSunset)
        )
        // Colorful striped market stalls
        drawRightAwning(canvas, cx, baseY, w, d, h * 0.45f, tint(0xFF2D8A9E, isNight, isSunset), tint(0xFFFFD166, isNight, isSunset))
        drawLeftWallRect(canvas, cx, baseY, w, d, 0.25f, 0.75f, 0f, h * 0.62f, if (isNight) 0xFFFFD86E.toInt() else 0xFF3D5E6B.toInt())

        // Arched glass barrel roof
        val roofY = baseY - h
        path.reset()
        path.moveTo(cx - w, roofY)
        path.quadTo(cx - w * 0.5f, roofY - u * 0.52f, cx, roofY - d)
        path.lineTo(cx + w, roofY)
        path.quadTo(cx + w * 0.5f, roofY - u * 0.42f, cx, roofY + d)
        path.close()
        fillPaint.color = tint(if (level >= 5) 0xFF63D0DE else 0xFF7BC8D6, isNight, isSunset)
        canvas.drawPath(path, fillPaint)

        // Glass ribs
        strokePaint.color = tint(0xFF2B6773, isNight, isSunset)
        strokePaint.strokeWidth = (u * 0.03f).coerceAtLeast(1.2f)
        canvas.drawLine(cx - w * 0.5f, roofY - u * 0.25f, cx + w * 0.5f, roofY + u * 0.05f, strokePaint)
        canvas.drawLine(cx - w * 0.15f, roofY - u * 0.28f, cx + w * 0.15f, roofY + u * 0.22f, strokePaint)
    }

    private fun drawGrandHotel(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        extra: Int, level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        val baseH = u * 0.48f
        val towerH = u * (1.12f + extra * 0.26f)

        // Grand lobby podium
        drawIsoBox(
            canvas, cx, baseY, u * 0.68f, u * 0.34f, baseH,
            top = tint(0xFFE7D6B0, isNight, isSunset),
            left = tint(0xFFF6EBCE, isNight, isSunset),
            right = tint(0xFFD9C79E, isNight, isSunset)
        )
        // Gold entrance canopy
        drawRightWallRect(canvas, cx, baseY, u * 0.68f, u * 0.34f, 0.25f, 0.75f, 0f, baseH * 0.58f, if (isNight) 0xFFFFE28A.toInt() else 0xFF564222.toInt())
        drawRightAwning(canvas, cx, baseY, u * 0.68f, u * 0.34f, baseH * 0.66f, tint(0xFFD4A238, isNight, isSunset), tint(0xFF9C721D, isNight, isSunset))

        // Main art-deco tower
        val tw = u * 0.50f
        val td = u * 0.25f
        val ty = baseY - baseH
        drawIsoBox(
            canvas, cx, ty, tw, td, towerH,
            top = tint(0xFFE6C87E, isNight, isSunset),
            left = tint(0xFFFBF1D9, isNight, isSunset),
            right = tint(0xFFDECBA0, isNight, isSunset)
        )
        // Gold stepped crown
        drawIsoBox(
            canvas, cx, ty - towerH, tw * 0.78f, td * 0.78f, u * 0.22f,
            top = tint(0xFFFFD15C, isNight, isSunset),
            left = tint(0xFFE5B43F, isNight, isSunset),
            right = tint(0xFFBE9128, isNight, isSunset)
        )
        val winColor = if (isNight) 0xFFFFE694.toInt() else 0xFF8EBAD1.toInt()
        val floors = 4 + extra
        for (f in 0 until floors) {
            val y0 = towerH * (0.10f + f * (0.80f / floors))
            val y1 = y0 + towerH * (0.50f / floors)
            drawWindowRowLeft(canvas, cx, ty, tw, td, y0, y1, 3, winColor)
            drawWindowRowRight(canvas, cx, ty, tw, td, y0, y1, 3, winColor)
        }
        // Subtle glowing beacon at peak
        if (isNight || level >= 5) {
            val pulse = 0.65f + 0.35f * sin(t * 3.5f)
            fillPaint.color = Color.argb((pulse * 220).toInt(), 255, 224, 120)
            canvas.drawCircle(cx, ty - towerH - u * 0.28f, u * 0.07f, fillPaint)
        }
    }

    private fun drawTechHub(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        extra: Int, level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        val h1 = u * (1.35f + extra * 0.28f)
        val h2 = u * (0.95f + extra * 0.16f)

        // Left primary glass tower
        drawIsoBox(
            canvas, cx - u * 0.14f, baseY - u * 0.04f, u * 0.38f, u * 0.19f, h1,
            top = tint(0xFF5AD2E8, isNight, isSunset),
            left = tint(0xFF3DA7C4, isNight, isSunset),
            right = tint(0xFF23728A, isNight, isSunset)
        )
        // Right secondary interlocking glass cube
        drawIsoBox(
            canvas, cx + u * 0.22f, baseY + u * 0.10f, u * 0.32f, u * 0.16f, h2,
            top = tint(0xFF7BE3D4, isNight, isSunset),
            left = tint(0xFF2E95B3, isNight, isSunset),
            right = tint(0xFF1D6278, isNight, isSunset)
        )
        val winColor = if (isNight) 0xFF9DF4FF.toInt() else 0xFFC6F4FF.toInt()
        val floors = 5 + extra
        for (f in 0 until floors) {
            val y0 = h1 * (0.08f + f * (0.82f / floors))
            val y1 = y0 + h1 * (0.38f / floors)
            drawWindowRowLeft(canvas, cx - u * 0.14f, baseY - u * 0.04f, u * 0.38f, u * 0.19f, y0, y1, 2, winColor)
            drawWindowRowRight(canvas, cx - u * 0.14f, baseY - u * 0.04f, u * 0.38f, u * 0.19f, y0, y1, 2, winColor)
        }
        // Rooftop solar fin + blinking cyan signal
        val topY = baseY - u * 0.04f - h1
        strokePaint.color = tint(if (level >= 5) 0xFFFFD166 else 0xFFE6FAFF, isNight, isSunset)
        strokePaint.strokeWidth = (u * 0.04f).coerceAtLeast(1.5f)
        canvas.drawLine(cx - u * 0.14f, topY - u * 0.04f, cx - u * 0.14f, topY - u * 0.36f, strokePaint)
        val pulse = 0.55f + 0.45f * sin(t * 4.2f)
        fillPaint.color = Color.argb((pulse * 255).toInt(), 90, 240, 255)
        canvas.drawCircle(cx - u * 0.14f, topY - u * 0.38f, u * 0.06f, fillPaint)
    }

    private fun drawSkylineSpire(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        extra: Int, level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        val h1 = u * 0.78f
        val h2 = u * (0.95f + extra * 0.24f)
        val h3 = u * 0.55f

        drawIsoBox(
            canvas, cx, baseY, u * 0.60f, u * 0.30f, h1,
            top = tint(0xFF8191E0, isNight, isSunset),
            left = tint(0xFF5F70C7, isNight, isSunset),
            right = tint(0xFF4250A1, isNight, isSunset)
        )
        drawIsoBox(
            canvas, cx, baseY - h1, u * 0.44f, u * 0.22f, h2,
            top = tint(0xFF9EA8F0, isNight, isSunset),
            left = tint(0xFF7281D9, isNight, isSunset),
            right = tint(0xFF4F5DB0, isNight, isSunset)
        )
        drawIsoBox(
            canvas, cx, baseY - h1 - h2, u * 0.26f, u * 0.13f, h3,
            top = tint(0xFFC8D0FF, isNight, isSunset),
            left = tint(0xFF92A0F2, isNight, isSunset),
            right = tint(0xFF6875C7, isNight, isSunset)
        )
        val winColor = if (isNight) 0xFFFFEFA8.toInt() else 0xFFDFE8FF.toInt()
        for (f in 0 until 4) {
            val y0 = h2 * (0.10f + f * 0.21f)
            drawWindowRowLeft(canvas, cx, baseY - h1, u * 0.44f, u * 0.22f, y0, y0 + h2 * 0.10f, 3, winColor)
            drawWindowRowRight(canvas, cx, baseY - h1, u * 0.44f, u * 0.22f, y0, y0 + h2 * 0.10f, 3, winColor)
        }
        // Gleaming spire antenna
        val apexStart = baseY - h1 - h2 - h3
        strokePaint.color = tint(if (level >= 5) 0xFFFFDF7A else 0xFFE6ECFF, isNight, isSunset)
        strokePaint.strokeWidth = (u * 0.045f).coerceAtLeast(1.8f)
        canvas.drawLine(cx, apexStart, cx, apexStart - u * 0.62f, strokePaint)
        val blink = 0.5f + 0.5f * sin(t * 5.0f)
        fillPaint.color = Color.argb((blink * 255).toInt(), 255, 110, 110)
        canvas.drawCircle(cx, apexStart - u * 0.64f, u * 0.065f, fillPaint)
    }

    private fun drawSolarArcology(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        // Lush floating sky-garden stepped pyramid
        val tiers = 4
        var curY = baseY
        val tierH = u * 0.44f
        for (i in 0 until tiers) {
            val shrink = 1f - i * 0.20f
            val w = u * 0.72f * shrink
            val d = u * 0.36f * shrink
            // Terraced glass tier
            drawIsoBox(
                canvas, cx, curY, w, d, tierH,
                top = tint(0xFF4CD4B0, isNight, isSunset),
                left = tint(0xFF39BFA1, isNight, isSunset),
                right = tint(0xFF218775, isNight, isSunset)
            )
            // Hanging garden green band
            drawIsoBox(
                canvas, cx, curY - tierH * 0.92f, w * 1.03f, d * 1.03f, u * 0.08f,
                top = tint(0xFF8BE08B, isNight, isSunset),
                left = tint(0xFF6BC76D, isNight, isSunset),
                right = tint(0xFF4A9B4C, isNight, isSunset)
            )
            // Warm energy strips
            val glow = if (isNight) 0xFFAEFFE7.toInt() else 0xFFE3FFF7.toInt()
            drawWindowRowLeft(canvas, cx, curY, w, d, tierH * 0.22f, tierH * 0.56f, 2, glow)
            drawWindowRowRight(canvas, cx, curY, w, d, tierH * 0.22f, tierH * 0.56f, 2, glow)
            curY -= tierH
        }
        // Floating crystalline solar orb apex
        val floatOffset = sin(t * 2.8f) * u * 0.07f
        val orbY = curY - u * 0.34f + floatOffset
        fillPaint.color = Color.argb(if (isNight) 130 else 80, 120, 255, 225)
        canvas.drawCircle(cx, orbY, u * 0.24f, fillPaint)
        fillPaint.color = if (level >= 5) 0xFFFFEA8A.toInt() else 0xFFBAFFF0.toInt()
        canvas.drawCircle(cx, orbY, u * 0.13f, fillPaint)
    }

    private fun drawFloatingObservatory(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        // Pedestal ring base on island
        drawIsoDiamond(canvas, cx, baseY, u * 0.68f, u * 0.34f, tint(0xFF7D6CA8, isNight, isSunset))
        // Glowing levitation energy ring
        val hover = sin(t * 2.2f) * u * 0.08f
        strokePaint.color = 0xFFFFD86E.toInt()
        strokePaint.strokeWidth = (u * 0.055f).coerceAtLeast(2f)
        canvas.drawOval(cx - u * 0.56f, baseY - u * 0.34f, cx + u * 0.56f, baseY + u * 0.10f, strokePaint)

        // Hovering marble observatory body
        val by = baseY - u * 0.72f + hover
        drawIsoBox(
            canvas, cx, by, u * 0.52f, u * 0.26f, u * 0.68f,
            top = tint(0xFFEBE4F7, isNight, isSunset),
            left = tint(0xFFF6F1FF, isNight, isSunset),
            right = tint(0xFFD5CBE8, isNight, isSunset)
        )
        // Rotating brass telescope dome
        val domeY = by - u * 0.76f
        fillPaint.color = tint(0xFF8C6CE6, isNight, isSunset)
        canvas.drawArc(cx - u * 0.44f, domeY - u * 0.44f, cx + u * 0.44f, domeY + u * 0.34f, 180f, 180f, true, fillPaint)
        // Brass dome trim + telescope barrel
        strokePaint.color = if (level >= 5) 0xFFFFEA8A.toInt() else 0xFFFFCA45.toInt()
        strokePaint.strokeWidth = (u * 0.06f).coerceAtLeast(2f)
        val aimX = cx + cos(t * 0.8f) * u * 0.42f
        val aimY = domeY - u * 0.48f + sin(t * 1.1f) * u * 0.08f
        canvas.drawLine(cx, domeY - u * 0.16f, aimX, aimY, strokePaint)
        // Star glow tip
        fillPaint.color = 0xFFFFF5B8.toInt()
        canvas.drawCircle(aimX, aimY, u * 0.065f, fillPaint)

        // Orbiting golden astrolabe ring
        strokePaint.color = Color.argb(180, 255, 224, 120)
        strokePaint.strokeWidth = (u * 0.032f).coerceAtLeast(1.3f)
        canvas.drawOval(cx - u * 0.72f, by - u * 0.55f, cx + u * 0.72f, by - u * 0.18f, strokePaint)
    }

    private fun drawOrbitalElevator(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        // Heavy launchpad anchor
        drawIsoDiamond(canvas, cx, baseY, u * 0.74f, u * 0.37f, tint(0xFF566B8C, isNight, isSunset))
        drawIsoBox(
            canvas, cx, baseY, u * 0.58f, u * 0.29f, u * 0.44f,
            top = tint(0xFF7FA6E6, isNight, isSunset),
            left = tint(0xFFE6EEF9, isNight, isSunset),
            right = tint(0xFFB5C7E0, isNight, isSunset)
        )
        // Dual angled stabilizer pylons
        val topY = baseY - u * 2.95f
        strokePaint.color = tint(0xFF3E78D6, isNight, isSunset)
        strokePaint.strokeWidth = (u * 0.065f).coerceAtLeast(2.2f)
        canvas.drawLine(cx - u * 0.46f, baseY - u * 0.38f, cx - u * 0.08f, baseY - u * 1.45f, strokePaint)
        canvas.drawLine(cx + u * 0.46f, baseY - u * 0.38f, cx + u * 0.08f, baseY - u * 1.45f, strokePaint)

        // Central space tether cable reaching skyward
        strokePaint.color = tint(0xFFDCEBFF, isNight, isSunset)
        strokePaint.strokeWidth = (u * 0.07f).coerceAtLeast(2.4f)
        canvas.drawLine(cx, baseY - u * 0.42f, cx, topY, strokePaint)

        // Ascending glowing cargo pod
        val podFrac = (t * 0.35f) % 1f
        val podY = baseY - u * 0.62f - podFrac * u * 2.15f
        fillPaint.color = if (level >= 5) 0xFFFFD84D.toInt() else 0xFF63D9FF.toInt()
        canvas.drawRoundRect(cx - u * 0.16f, podY - u * 0.10f, cx + u * 0.16f, podY + u * 0.10f, 6f, 6f, fillPaint)
        // Orbital halo crown
        val pulse = 0.6f + 0.4f * sin(t * 4f)
        fillPaint.color = Color.argb((pulse * 180).toInt(), 110, 210, 255)
        canvas.drawCircle(cx, topY, u * 0.18f, fillPaint)
        fillPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(cx, topY, u * 0.08f, fillPaint)
    }

    private fun drawCrystalCitadel(
        canvas: Canvas, cx: Float, baseY: Float, u: Float,
        level: Int, isNight: Boolean, isSunset: Boolean, t: Float
    ) {
        // Radiant octagonal crystal terrace
        drawIsoDiamond(canvas, cx, baseY, u * 0.78f, u * 0.39f, tint(0xFF287F9C, isNight, isSunset))
        drawIsoBox(
            canvas, cx, baseY, u * 0.54f, u * 0.27f, u * 0.54f,
            top = tint(0xFF70F0FF, isNight, isSunset),
            left = tint(0xFF39C6E0, isNight, isSunset),
            right = tint(0xFF1D89A6, isNight, isSunset)
        )
        // Central soaring prismatic crystal spire
        val apexY = baseY - u * 2.75f
        val midY = baseY - u * 0.50f
        path.reset()
        path.moveTo(cx, apexY)
        path.lineTo(cx - u * 0.34f, midY)
        path.lineTo(cx, midY + u * 0.20f)
        path.close()
        fillPaint.color = if (isNight) 0xFF6EF7FF.toInt() else 0xFF56E4FA.toInt()
        canvas.drawPath(path, fillPaint)

        path.reset()
        path.moveTo(cx, apexY)
        path.lineTo(cx + u * 0.34f, midY)
        path.lineTo(cx, midY + u * 0.20f)
        path.close()
        fillPaint.color = if (isNight) 0xFF2AB8D9.toInt() else 0xFF1EA8CC.toInt()
        canvas.drawPath(path, fillPaint)

        // Bright crystal edge shimmer
        strokePaint.color = Color.argb(210, 235, 255, 255)
        strokePaint.strokeWidth = (u * 0.032f).coerceAtLeast(1.3f)
        canvas.drawLine(cx, apexY, cx, midY + u * 0.20f, strokePaint)

        // Orbiting diamond crystal shards
        for (i in 0 until 3) {
            val a = t * 1.9f + i * (2f * PI.toFloat() / 3f)
            val gx = cx + cos(a) * u * 0.62f
            val gy = baseY - u * 1.55f + sin(a) * u * 0.22f
            val gr = u * 0.11f
            fillPaint.color = if (level >= 5 && i == 0) 0xFFFFEA8A.toInt() else 0xFFB8FBFF.toInt()
            path.reset()
            path.moveTo(gx, gy - gr)
            path.lineTo(gx + gr * 0.65f, gy)
            path.lineTo(gx, gy + gr)
            path.lineTo(gx - gr * 0.65f, gy)
            path.close()
            canvas.drawPath(path, fillPaint)
        }
    }

    fun drawConstructionSite(
        canvas: Canvas,
        cx: Float,
        baseY: Float,
        unit: Float,
        progress: Float,
        timeOfDay: TimeOfDay,
        animTimeSec: Float
    ) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val w = unit * 0.58f
        val d = unit * 0.29f
        val h = unit * (0.28f + 0.55f * progress)

        // Concrete foundation slab
        drawIsoDiamond(canvas, cx, baseY, unit * 0.68f, unit * 0.34f, tint(0xFF9F9D95, isNight, isSunset))
        // Rising wood/concrete core
        drawIsoBox(
            canvas, cx, baseY, w * 0.85f, d * 0.85f, h * 0.65f,
            top = tint(0xFFD6B588, isNight, isSunset),
            left = tint(0xFFE0C59B, isNight, isSunset),
            right = tint(0xFFBD9F75, isNight, isSunset)
        )
        // Scaffolding wireframe
        strokePaint.color = tint(0xFFEB9F2D, isNight, isSunset)
        strokePaint.strokeWidth = (unit * 0.04f).coerceAtLeast(1.6f)
        canvas.drawLine(cx - w, baseY, cx - w, baseY - h, strokePaint)
        canvas.drawLine(cx + w, baseY, cx + w, baseY - h, strokePaint)
        canvas.drawLine(cx, baseY + d, cx, baseY + d - h, strokePaint)
        canvas.drawLine(cx - w, baseY - h, cx, baseY + d - h, strokePaint)
        canvas.drawLine(cx + w, baseY - h, cx, baseY + d - h, strokePaint)

        // Mini crane arm swinging gently
        val craneTop = baseY - h - unit * 0.42f
        val swing = sin(animTimeSec * 2.4f) * unit * 0.14f
        strokePaint.color = tint(0xFFF2B632, isNight, isSunset)
        strokePaint.strokeWidth = (unit * 0.05f).coerceAtLeast(2f)
        canvas.drawLine(cx - w * 0.55f, baseY - d * 0.4f, cx - w * 0.55f, craneTop, strokePaint)
        canvas.drawLine(cx - w * 0.72f, craneTop, cx + w * 0.55f + swing, craneTop - unit * 0.04f, strokePaint)

        // Progress ring badge floating above site
        val badgeY = craneTop - unit * 0.28f
        val r = unit * 0.22f
        fillPaint.color = Color.argb(215, 25, 36, 48)
        canvas.drawCircle(cx, badgeY, r, fillPaint)
        strokePaint.color = Color.argb(90, 255, 255, 255)
        strokePaint.strokeWidth = (unit * 0.05f).coerceAtLeast(2f)
        canvas.drawCircle(cx, badgeY, r * 0.78f, strokePaint)
        strokePaint.color = 0xFFFFCA45.toInt()
        tmpRect.set(cx - r * 0.78f, badgeY - r * 0.78f, cx + r * 0.78f, badgeY + r * 0.78f)
        canvas.drawArc(tmpRect, -90f, 360f * progress, false, strokePaint)
    }

    private fun drawIsoBox(
        canvas: Canvas, cx: Float, baseY: Float, w: Float, d: Float, h: Float,
        top: Int, left: Int, right: Int
    ) {
        // Left face
        path.reset()
        path.moveTo(cx - w, baseY)
        path.lineTo(cx, baseY + d)
        path.lineTo(cx, baseY + d - h)
        path.lineTo(cx - w, baseY - h)
        path.close()
        fillPaint.color = left
        canvas.drawPath(path, fillPaint)

        // Right face
        path.reset()
        path.moveTo(cx, baseY + d)
        path.lineTo(cx + w, baseY)
        path.lineTo(cx + w, baseY - h)
        path.lineTo(cx, baseY + d - h)
        path.close()
        fillPaint.color = right
        canvas.drawPath(path, fillPaint)

        // Top face
        drawIsoDiamond(canvas, cx, baseY - h, w, d, top)

        // Crisp subtle edge highlight
        strokePaint.color = Color.argb(38, 0, 0, 0)
        strokePaint.strokeWidth = (w * 0.028f).coerceAtLeast(0.8f)
        canvas.drawLine(cx, baseY + d, cx, baseY + d - h, strokePaint)
    }

    fun drawIsoDiamond(canvas: Canvas, cx: Float, cy: Float, w: Float, d: Float, color: Int) {
        path.reset()
        path.moveTo(cx, cy - d)
        path.lineTo(cx + w, cy)
        path.lineTo(cx, cy + d)
        path.lineTo(cx - w, cy)
        path.close()
        fillPaint.color = color
        canvas.drawPath(path, fillPaint)
    }

    private fun drawPitchedRoof(
        canvas: Canvas, cx: Float, topBaseY: Float, w: Float, d: Float, peakH: Float,
        leftColor: Int, rightColor: Int
    ) {
        // Left slope
        path.reset()
        path.moveTo(cx - w, topBaseY)
        path.lineTo(cx, topBaseY + d)
        path.lineTo(cx, topBaseY - peakH)
        path.close()
        fillPaint.color = leftColor
        canvas.drawPath(path, fillPaint)

        // Right slope
        path.reset()
        path.moveTo(cx, topBaseY + d)
        path.lineTo(cx + w, topBaseY)
        path.lineTo(cx, topBaseY - peakH)
        path.close()
        fillPaint.color = rightColor
        canvas.drawPath(path, fillPaint)

        // Back left cap
        path.reset()
        path.moveTo(cx - w, topBaseY)
        path.lineTo(cx, topBaseY - d)
        path.lineTo(cx, topBaseY - peakH)
        path.close()
        fillPaint.color = darken(leftColor, 0.90f)
        canvas.drawPath(path, fillPaint)

        // Back right cap
        path.reset()
        path.moveTo(cx + w, topBaseY)
        path.lineTo(cx, topBaseY - d)
        path.lineTo(cx, topBaseY - peakH)
        path.close()
        fillPaint.color = darken(rightColor, 0.90f)
        canvas.drawPath(path, fillPaint)
    }

    private fun drawLeftWallRect(
        canvas: Canvas, cx: Float, baseY: Float, w: Float, d: Float,
        u0: Float, u1: Float, y0: Float, y1: Float, color: Int
    ) {
        val x0 = cx - w + w * u0
        val by0 = baseY + d * u0
        val x1 = cx - w + w * u1
        val by1 = baseY + d * u1
        path.reset()
        path.moveTo(x0, by0 - y0)
        path.lineTo(x1, by1 - y0)
        path.lineTo(x1, by1 - y1)
        path.lineTo(x0, by0 - y1)
        path.close()
        fillPaint.color = color
        canvas.drawPath(path, fillPaint)
    }

    private fun drawRightWallRect(
        canvas: Canvas, cx: Float, baseY: Float, w: Float, d: Float,
        u0: Float, u1: Float, y0: Float, y1: Float, color: Int
    ) {
        val x0 = cx + w * u0
        val by0 = baseY + d - d * u0
        val x1 = cx + w * u1
        val by1 = baseY + d - d * u1
        path.reset()
        path.moveTo(x0, by0 - y0)
        path.lineTo(x1, by1 - y0)
        path.lineTo(x1, by1 - y1)
        path.lineTo(x0, by0 - y1)
        path.close()
        fillPaint.color = color
        canvas.drawPath(path, fillPaint)
    }

    private fun drawWindowRowLeft(
        canvas: Canvas, cx: Float, baseY: Float, w: Float, d: Float,
        y0: Float, y1: Float, count: Int, color: Int
    ) {
        val step = 1f / count
        for (i in 0 until count) {
            val u0 = i * step + step * 0.22f
            val u1 = (i + 1) * step - step * 0.22f
            drawLeftWallRect(canvas, cx, baseY, w, d, u0, u1, y0, y1, color)
        }
    }

    private fun drawWindowRowRight(
        canvas: Canvas, cx: Float, baseY: Float, w: Float, d: Float,
        y0: Float, y1: Float, count: Int, color: Int
    ) {
        val step = 1f / count
        for (i in 0 until count) {
            val u0 = i * step + step * 0.22f
            val u1 = (i + 1) * step - step * 0.22f
            drawRightWallRect(canvas, cx, baseY, w, d, u0, u1, y0, y1, color)
        }
    }

    private fun drawRightAwning(
        canvas: Canvas, cx: Float, baseY: Float, w: Float, d: Float,
        yTop: Float, colorA: Int, colorB: Int
    ) {
        val stripes = 4
        val outX = w * 0.16f
        val outY = d * 0.16f
        for (i in 0 until stripes) {
            val u0 = 0.08f + i * (0.84f / stripes)
            val u1 = u0 + (0.84f / stripes)
            val x0 = cx + w * u0
            val by0 = baseY + d - d * u0 - yTop
            val x1 = cx + w * u1
            val by1 = baseY + d - d * u1 - yTop
            path.reset()
            path.moveTo(x0, by0)
            path.lineTo(x1, by1)
            path.lineTo(x1 + outX, by1 + outY + w * 0.10f)
            path.lineTo(x0 + outX, by0 + outY + w * 0.10f)
            path.close()
            fillPaint.color = if (i % 2 == 0) colorA else colorB
            canvas.drawPath(path, fillPaint)
        }
    }

    private fun drawSmokePuff(canvas: Canvas, x: Float, y: Float, r: Float, t: Float, isNight: Boolean) {
        for (i in 0 until 2) {
            val p = ((t * 0.48f + i * 0.5f) % 1f)
            val py = y - p * r * 5.2f
            val px = x + sin((p + i) * 5f) * r * 0.9f
            val alpha = ((1f - p) * (if (isNight) 90 else 155)).toInt()
            fillPaint.color = Color.argb(alpha, 248, 248, 250)
            canvas.drawCircle(px, py, r * (0.65f + p * 0.85f), fillPaint)
        }
    }

    private fun drawCrownSparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, t: Float, grand: Boolean) {
        val pulse = 0.85f + 0.15f * sin(t * 4f)
        val rr = r * pulse
        fillPaint.color = if (grand) 0xFFFFD84D.toInt() else 0xFFFFB733.toInt()
        path.reset()
        path.moveTo(cx, cy - rr)
        path.lineTo(cx + rr * 0.35f, cy - rr * 0.35f)
        path.lineTo(cx + rr, cy)
        path.lineTo(cx + rr * 0.35f, cy + rr * 0.35f)
        path.lineTo(cx, cy + rr)
        path.lineTo(cx - rr * 0.35f, cy + rr * 0.35f)
        path.lineTo(cx - rr, cy)
        path.lineTo(cx - rr * 0.35f, cy - rr * 0.35f)
        path.close()
        canvas.drawPath(path, fillPaint)
    }

    fun tint(color: Long, isNight: Boolean, isSunset: Boolean): Int {
        val c = color.toInt()
        var r = Color.red(c)
        var g = Color.green(c)
        var b = Color.blue(c)
        when {
            isNight -> {
                r = (r * 0.44f).toInt().coerceIn(0, 255)
                g = (g * 0.48f).toInt().coerceIn(0, 255)
                b = (b * 0.68f).toInt().coerceIn(0, 255)
            }
            isSunset -> {
                r = (r * 1.06f).toInt().coerceIn(0, 255)
                g = (g * 0.86f).toInt().coerceIn(0, 255)
                b = (b * 0.78f).toInt().coerceIn(0, 255)
            }
        }
        return Color.rgb(r, g, b)
    }

    private fun darken(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    )

    fun createSkyShader(height: Float, timeOfDay: TimeOfDay): Shader {
        val colors = when (timeOfDay) {
            TimeOfDay.DAY -> intArrayOf(0xFF7EC5F0.toInt(), 0xFFBBE3FA.toInt(), 0xFFEAF7FF.toInt())
            TimeOfDay.SUNSET -> intArrayOf(0xFF473E75.toInt(), 0xFFD9786A.toInt(), 0xFFFCC386.toInt())
            TimeOfDay.NIGHT -> intArrayOf(0xFF0E1730.toInt(), 0xFF1D2D57.toInt(), 0xFF2D436E.toInt())
        }
        return LinearGradient(
            0f, 0f, 0f, height.coerceAtLeast(1f),
            colors, floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
    }

    fun drawPreviewIcon(canvas: Canvas, width: Int, height: Int, type: BuildingType, locked: Boolean) {
        val unit = min(width.toFloat(), height.toFloat()) * 0.34f
        val visualH = getVisualHeight(type)
        val cx = width * 0.5f
        val baseY = height * 0.52f + visualH * unit * 0.42f
        if (locked) {
            canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), 95)
            drawBuilding(canvas, type, cx, baseY, unit, level = 1, timeOfDay = TimeOfDay.DAY, animTimeSec = 0.6f)
            canvas.restore()
        } else {
            drawBuilding(canvas, type, cx, baseY, unit, level = 1, timeOfDay = TimeOfDay.DAY, animTimeSec = 0.6f)
        }
    }
}
