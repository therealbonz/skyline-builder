package com.skylinebuilder.game.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.skylinebuilder.game.game.CityEconomy
import com.skylinebuilder.game.game.NumberFormatter
import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState
import com.skylinebuilder.game.model.CityTier
import com.skylinebuilder.game.model.GoldenDelivery
import com.skylinebuilder.game.model.PlotState
import com.skylinebuilder.game.model.TimeOfDay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class CityCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        fun onPlotTapped(row: Int, col: Int)
        fun onGoldenDeliveryTapped()
    }

    private data class FloatingText(
        var x: Float,
        var y: Float,
        val text: String,
        val color: Int,
        var age: Float = 0f,
        val duration: Float = 1.05f
    )

    private data class SparkleParticle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val radius: Float,
        val color: Int,
        var age: Float = 0f,
        val duration: Float = 0.72f
    )

    private data class Cloud(
        var xRatio: Float,
        val yRatio: Float,
        val scale: Float,
        val speed: Float,
        val side: Float // -1f = drifts left when parting, +1f = drifts right
    )

    private data class RoadAgent(
        var fromRow: Int,
        var fromCol: Int,
        var toRow: Int,
        var toCol: Int,
        var progress: Float,
        val speed: Float,
        val isCar: Boolean,
        val color: Int,
        val laneSign: Float
    )

    var listener: Listener? = null
    var cityState: CityState = CityState()
    var activeDelivery: GoldenDelivery? = null
    var activeFestival: com.skylinebuilder.game.model.FestivalEvent? = null
    var pendingBuildType: BuildingType? = null
        set(value) {
            field = value
            invalidate()
        }
    var selectedPlotCoord: Pair<Int, Int>? = null
        set(value) {
            field = value
            invalidate()
        }
    var moveModeActive: Boolean = false
        set(value) {
            field = value
            invalidate()
        }
    var moveSourceCoord: Pair<Int, Int>? = null
        set(value) {
            field = value
            invalidate()
        }

    private var bounceProgress = FloatArray(CityState.MAX_GRID_SIZE * CityState.MAX_GRID_SIZE)
    private val floatingTexts = mutableListOf<FloatingText>()
    private val particles = mutableListOf<SparkleParticle>()
    private val roadAgents = mutableListOf<RoadAgent>()
    private val agentRandom = Random(42)

    private val carPalette = intArrayOf(
        0xFFE55039.toInt(),
        0xFF3C91E6.toInt(),
        0xFFF6B93B.toInt(),
        0xFF38ADA9.toInt(),
        0xFFF8F9FA.toInt(),
        0xFF8E44AD.toInt()
    )
    private val walkerPalette = intArrayOf(
        0xFFFF7979.toInt(),
        0xFF7ED6DF.toInt(),
        0xFFFFBE76.toInt(),
        0xFFBADC58.toInt(),
        0xFFE056FD.toInt()
    )

    private val clouds = listOf(
        Cloud(0.16f, 0.14f, 1.05f, 0.011f, -1f),
        Cloud(0.58f, 0.11f, 0.88f, 0.008f, 1f),
        Cloud(0.84f, 0.23f, 1.18f, 0.010f, 1f),
        Cloud(0.32f, 0.27f, 0.72f, 0.014f, -1f)
    )
    private val stars = List(42) { i ->
        floatArrayOf(
            ((i * 73 % 100) / 100f),
            ((i * 41 % 55) / 100f),
            1.4f + (i % 3) * 0.9f,
            i * 0.7f
        )
    }

    private var cameraX = 0f
    private var cameraY = 0f
    private var zoom = 1.0f
    private var animatedGridSize = CityState.DEFAULT_GRID_SIZE.toFloat()
    private var expandPreviousSize = 0
    private var expandFlashTimer = 0f
    private var hasInitializedGridSize = false
    private var animTimeSec = 0f
    private var lastFrameMs = 0L
    private var lastDeliveryCenterX = -1000f
    private var lastDeliveryCenterY = -1000f
    private var lastDeliveryHitRadius = 0f

    private val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val path = Path()
    private val tmpRect = RectF()

    private var cachedSkyHeight = -1f
    private var cachedSkyTime: TimeOfDay? = null

    private var tileHalfW = 54f
    private var tileHalfH = 27f
    private var originX = 0f
    private var originY = 0f

    private var isDragging = false
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoom = (zoom * detector.scaleFactor).coerceIn(0.46f, 2.0f)
                invalidate()
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (activeDelivery != null && isPointInsideDeliveryBadge(e.x, e.y)) {
                    listener?.onGoldenDeliveryTapped()
                    return true
                }
                val hit = screenToPlot(e.x, e.y)
                if (hit != null) {
                    listener?.onPlotTapped(hit.first, hit.second)
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                resetCamera()
                return true
            }
        }
    )

    fun getDefaultZoomForGrid(gridSize: Int): Float = when (gridSize) {
        5 -> 1.0f
        6 -> 0.90f
        7 -> 0.80f
        else -> 0.72f
    }

    fun resetCamera() {
        cameraX = 0f
        cameraY = 0f
        zoom = getDefaultZoomForGrid(cityState.gridSize)
        invalidate()
    }

    fun triggerLandExpansion(previousSize: Int, newSize: Int) {
        animatedGridSize = previousSize.toFloat()
        hasInitializedGridSize = true
        expandPreviousSize = previousSize
        expandFlashTimer = 1.8f
        // Keep current zoom so the player physically watches the island expand past its old border;
        // only nudge back slightly if zoomed way in or on very large grids.
        val targetMinZoom = getDefaultZoomForGrid(newSize)
        if (zoom < targetMinZoom) {
            zoom = targetMinZoom
        }
        cameraX = 0f
        cameraY = 0f
        computeMetrics()
        // Bounce & sparkle along every newly unlocked edge plot
        for (i in 0 until newSize) {
            triggerBounce(newSize - 1, i)
            triggerBounce(i, newSize - 1)
            spawnSparkles(newSize - 1, i, 0xFF7CFFB2.toInt(), 5)
            if (i < newSize - 1) {
                spawnSparkles(i, newSize - 1, 0xFF7CFFB2.toInt(), 5)
            }
        }
        invalidate()
    }

    fun triggerBounce(row: Int, col: Int) {
        if (row !in 0 until CityState.MAX_GRID_SIZE || col !in 0 until CityState.MAX_GRID_SIZE) return
        bounceProgress[row * CityState.MAX_GRID_SIZE + col] = 1f
        invalidate()
    }

    fun triggerAllPlotsBounce() {
        val n = cityState.gridSize
        for (r in 0 until n) {
            for (c in 0 until n) {
                bounceProgress[r * CityState.MAX_GRID_SIZE + c] = 0.85f
            }
        }
        invalidate()
    }

    fun spawnFloatingText(row: Int, col: Int, text: String, color: Int = 0xFFFFE57F.toInt()) {
        val (sx, sy) = plotToIslandLocal(row, col)
        floatingTexts.add(FloatingText(sx, sy - tileHalfH * 1.9f, text, color))
        if (floatingTexts.size > 40) floatingTexts.removeAt(0)
        invalidate()
    }

    fun spawnPassiveCoinPopup(row: Int, col: Int, text: String) {
        val (sx, sy) = plotToIslandLocal(row, col)
        val jitterX = ((animTimeSec * 37f) % 1f - 0.5f) * tileHalfW * 0.45f
        floatingTexts.add(
            FloatingText(
                x = sx + jitterX,
                y = sy - tileHalfH * 1.6f,
                text = text,
                color = 0xFFB9FFD6.toInt(),
                duration = 1.25f
            )
        )
        if (floatingTexts.size > 40) floatingTexts.removeAt(0)
        invalidate()
    }

    fun spawnSparkles(row: Int, col: Int, color: Int = 0xFFFFD84D.toInt(), count: Int = 12) {
        val (sx, sy) = plotToIslandLocal(row, col)
        val cy = sy - tileHalfH * 0.9f
        for (i in 0 until count) {
            val angle = (2.0 * PI * i / count).toFloat() + (i % 3) * 0.18f
            val speed = tileHalfW * (1.2f + (i % 4) * 0.35f)
            particles.add(
                SparkleParticle(
                    x = sx,
                    y = cy,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed - tileHalfW * 0.8f,
                    radius = (tileHalfW * 0.08f).coerceAtLeast(3f),
                    color = color
                )
            )
        }
        if (particles.size > 150) particles.subList(0, particles.size - 150).clear()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                isDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    if (isDragging || abs(dx) > 10f || abs(dy) > 10f) {
                        isDragging = true
                        cameraX = (cameraX + dx).coerceIn(-width * 0.45f, width * 0.45f)
                        cameraY = (cameraY + dy).coerceIn(-height * 0.36f, height * 0.36f)
                        lastTouchX = event.x
                        lastTouchY = event.y
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val nowMs = System.currentTimeMillis()
        val dt = if (lastFrameMs == 0L) 0.016f else ((nowMs - lastFrameMs) / 1000f).coerceIn(0f, 0.05f)
        lastFrameMs = nowMs
        animTimeSec += dt

        computeMetrics()
        updateEffects(dt)
        updateRoadAgents(dt)

        val timeOfDay = cityState.timeOfDay
        val cityTier = CityEconomy.getCityTier(cityState)
        drawSkyAndAtmosphere(canvas, timeOfDay, cityTier)

        canvas.save()
        val pivotX = width * 0.5f
        val pivotY = height * 0.50f
        canvas.translate(pivotX + cameraX, pivotY + cameraY)
        canvas.scale(zoom, zoom)
        canvas.translate(-pivotX, -pivotY)

        val islandBob = sin(animTimeSec * 0.85f) * tileHalfH * 0.07f
        canvas.translate(0f, islandBob)

        if (cityTier.level >= CityTier.CITY.level) {
            drawSkyBridges(canvas, timeOfDay, cityTier)
        }
        drawIslandSlab(canvas, timeOfDay, cityTier)
        drawGridPlotsAndRoads(canvas, timeOfDay)
        drawRoadAgents(canvas, timeOfDay)
        if (cityTier.level >= CityTier.TOWN.level) {
            drawPlazaFountains(canvas, timeOfDay, cityTier)
        }
        drawBuildingsPainterOrder(canvas, timeOfDay)
        drawGoldenDelivery(canvas, islandBob)
        drawParticles(canvas)
        drawFloatingTexts(canvas)

        canvas.restore()

        drawWeatherAndFestivalOverlay(canvas)

        postInvalidateOnAnimation()
    }

    private fun computeMetrics() {
        if (!hasInitializedGridSize) {
            animatedGridSize = cityState.gridSize.toFloat()
            hasInitializedGridSize = true
        }
        // Keep tile size anchored to the starter 5x5 grid so expanding physically grows the island!
        val baseSpan = CityState.DEFAULT_GRID_SIZE.toFloat()
        val availableW = width * 0.78f
        val availableH = height * 0.48f
        tileHalfW = min(availableW / (baseSpan * 2.15f), availableH / (baseSpan * 1.15f)).coerceAtLeast(20f)
        tileHalfH = tileHalfW * 0.50f
        originX = width * 0.5f
        originY = height * 0.45f - (animatedGridSize - 1f) * tileHalfH
    }

    private fun plotToIslandLocal(row: Int, col: Int): Pair<Float, Float> {
        val sx = originX + (col - row) * tileHalfW
        val sy = originY + (col + row) * tileHalfH
        return sx to sy
    }

    private fun screenToPlot(screenX: Float, screenY: Float): Pair<Int, Int>? {
        val pivotX = width * 0.5f
        val pivotY = height * 0.50f
        val localX = (screenX - (pivotX + cameraX)) / zoom + pivotX
        val localY = (screenY - (pivotY + cameraY)) / zoom + pivotY
        val dx = localX - originX
        val dy = localY - originY
        val colF = (dx / tileHalfW + dy / tileHalfH) * 0.5f
        val rowF = (dy / tileHalfH - dx / tileHalfW) * 0.5f
        val row = kotlin.math.floor(rowF + 0.5f).toInt()
        val col = kotlin.math.floor(colF + 0.5f).toInt()
        return if (row in 0 until cityState.gridSize && col in 0 until cityState.gridSize) {
            row to col
        } else null
    }

    private fun isPointInsideDeliveryBadge(screenX: Float, screenY: Float): Boolean {
        if (lastDeliveryHitRadius <= 0f) return false
        return hypot(screenX - lastDeliveryCenterX, screenY - lastDeliveryCenterY) <= lastDeliveryHitRadius
    }

    private fun updateEffects(dt: Float) {
        val targetSize = cityState.gridSize.toFloat()
        if (abs(animatedGridSize - targetSize) > 0.005f) {
            animatedGridSize += (targetSize - animatedGridSize) * (dt * 6.5f).coerceAtMost(1f)
        } else {
            animatedGridSize = targetSize
        }
        if (expandFlashTimer > 0f) {
            expandFlashTimer = (expandFlashTimer - dt).coerceAtLeast(0f)
        }
        for (i in bounceProgress.indices) {
            if (bounceProgress[i] > 0f) {
                bounceProgress[i] = (bounceProgress[i] - dt * 3.4f).coerceAtLeast(0f)
            }
        }
        val ftIter = floatingTexts.iterator()
        while (ftIter.hasNext()) {
            val ft = ftIter.next()
            ft.age += dt
            ft.y -= dt * tileHalfW * 1.15f
            if (ft.age >= ft.duration) ftIter.remove()
        }
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.age += dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += tileHalfW * 2.8f * dt
            if (p.age >= p.duration) pIter.remove()
        }
        for (cloud in clouds) {
            cloud.xRatio += cloud.speed * dt
            if (cloud.xRatio > 1.25f) cloud.xRatio = -0.25f
        }
    }

    private fun getConnectedRoadEdges(): List<IntArray> {
        val n = cityState.gridSize
        val edges = mutableListOf<IntArray>()
        for (r in 0 until n) {
            for (c in 0 until n) {
                val p = cityState.getPlot(r, c) ?: continue
                if (p.buildingType == null) continue
                val right = cityState.getPlot(r, c + 1)
                if (right != null && right.buildingType != null) {
                    edges.add(intArrayOf(r, c, r, c + 1))
                }
                val down = cityState.getPlot(r + 1, c)
                if (down != null && down.buildingType != null) {
                    edges.add(intArrayOf(r, c, r + 1, c))
                }
            }
        }
        return edges
    }

    private fun updateRoadAgents(dt: Float) {
        val edges = getConnectedRoadEdges()
        if (edges.isEmpty()) {
            roadAgents.clear()
            return
        }
        val desiredCars = (edges.size / 2 + 1).coerceIn(1, 14)
        val desiredWalkers = (edges.size / 2 + 1).coerceIn(1, 12)
        val currentCars = roadAgents.count { it.isCar }
        val currentWalkers = roadAgents.size - currentCars

        if (currentCars < desiredCars) {
            val e = edges[agentRandom.nextInt(edges.size)]
            val forward = agentRandom.nextBoolean()
            roadAgents.add(
                RoadAgent(
                    fromRow = if (forward) e[0] else e[2],
                    fromCol = if (forward) e[1] else e[3],
                    toRow = if (forward) e[2] else e[0],
                    toCol = if (forward) e[3] else e[1],
                    progress = agentRandom.nextFloat(),
                    speed = 0.34f + agentRandom.nextFloat() * 0.22f,
                    isCar = true,
                    color = carPalette[agentRandom.nextInt(carPalette.size)],
                    laneSign = if (forward) 1f else -1f
                )
            )
        }
        if (currentWalkers < desiredWalkers) {
            val e = edges[agentRandom.nextInt(edges.size)]
            val forward = agentRandom.nextBoolean()
            roadAgents.add(
                RoadAgent(
                    fromRow = if (forward) e[0] else e[2],
                    fromCol = if (forward) e[1] else e[3],
                    toRow = if (forward) e[2] else e[0],
                    toCol = if (forward) e[3] else e[1],
                    progress = agentRandom.nextFloat(),
                    speed = 0.14f + agentRandom.nextFloat() * 0.08f,
                    isCar = false,
                    color = walkerPalette[agentRandom.nextInt(walkerPalette.size)],
                    laneSign = if (forward) 1f else -1f
                )
            )
        }

        val iter = roadAgents.iterator()
        while (iter.hasNext()) {
            val a = iter.next()
            val fromOk = cityState.getPlot(a.fromRow, a.fromCol)?.buildingType != null
            val toOk = cityState.getPlot(a.toRow, a.toCol)?.buildingType != null
            if (!fromOk || !toOk) {
                iter.remove()
                continue
            }
            a.progress += a.speed * dt
            if (a.progress >= 1f) {
                // Pick next connected road segment from (toRow, toCol)
                val nextOpts = edges.filter {
                    (it[0] == a.toRow && it[1] == a.toCol) || (it[2] == a.toRow && it[3] == a.toCol)
                }
                if (nextOpts.isEmpty()) {
                    iter.remove()
                } else {
                    val chosen = nextOpts[agentRandom.nextInt(nextOpts.size)]
                    val goEnd = (chosen[0] == a.toRow && chosen[1] == a.toCol)
                    a.fromRow = a.toRow
                    a.fromCol = a.toCol
                    a.toRow = if (goEnd) chosen[2] else chosen[0]
                    a.toCol = if (goEnd) chosen[3] else chosen[1]
                    a.progress = 0f
                }
            }
        }
    }

    private fun drawSkyAndAtmosphere(canvas: Canvas, timeOfDay: TimeOfDay, cityTier: CityTier) {
        if (cachedSkyHeight != height.toFloat() || cachedSkyTime != timeOfDay) {
            skyPaint.shader = IsometricRenderer.createSkyShader(height.toFloat(), timeOfDay)
            cachedSkyHeight = height.toFloat()
            cachedSkyTime = timeOfDay
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), skyPaint)

        // Subtle golden aura behind skyline when Metropolis tier is unlocked
        if (cityTier == CityTier.METROPOLIS) {
            fillPaint.color = when (timeOfDay) {
                TimeOfDay.DAY -> Color.argb(46, 255, 240, 175)
                TimeOfDay.SUNSET -> Color.argb(55, 255, 195, 120)
                TimeOfDay.NIGHT -> Color.argb(38, 120, 210, 255)
            }
            canvas.drawCircle(width * 0.5f, height * 0.43f, min(width, height) * 0.46f, fillPaint)
        }

        if (timeOfDay == TimeOfDay.NIGHT) {
            for (star in stars) {
                val twinkle = 0.45f + 0.55f * sin(animTimeSec * 2.2f + star[3])
                fillPaint.color = Color.argb((twinkle * 220).toInt(), 255, 250, 225)
                canvas.drawCircle(star[0] * width, star[1] * height, star[2], fillPaint)
            }
        }

        // Sun or moon halo
        val orbX = width * 0.80f
        val orbY = height * 0.16f
        val orbR = min(width, height) * 0.065f
        when (timeOfDay) {
            TimeOfDay.DAY -> {
                fillPaint.color = Color.argb(60, 255, 245, 190)
                canvas.drawCircle(orbX, orbY, orbR * 2.0f, fillPaint)
                fillPaint.color = 0xFFFFF2B3.toInt()
                canvas.drawCircle(orbX, orbY, orbR, fillPaint)
            }
            TimeOfDay.SUNSET -> {
                fillPaint.color = Color.argb(75, 255, 165, 100)
                canvas.drawCircle(orbX, orbY + orbR * 0.5f, orbR * 2.2f, fillPaint)
                fillPaint.color = 0xFFFFBE76.toInt()
                canvas.drawCircle(orbX, orbY + orbR * 0.5f, orbR * 1.05f, fillPaint)
            }
            TimeOfDay.NIGHT -> {
                fillPaint.color = Color.argb(45, 200, 220, 255)
                canvas.drawCircle(orbX, orbY, orbR * 1.8f, fillPaint)
                fillPaint.color = 0xFFE8F0FF.toInt()
                canvas.drawCircle(orbX, orbY, orbR * 0.85f, fillPaint)
            }
        }

        // Clouds gracefully part outward & fade as your city tier rises!
        val partFactor = when (cityTier) {
            CityTier.HAMLET -> 0f
            CityTier.TOWN -> 0.14f
            CityTier.CITY -> 0.30f
            CityTier.METROPOLIS -> 0.44f
        }
        val baseAlpha = when (timeOfDay) {
            TimeOfDay.DAY -> 185
            TimeOfDay.SUNSET -> 135
            TimeOfDay.NIGHT -> 55
        }
        val cloudAlpha = (baseAlpha * (1f - partFactor * 0.85f)).toInt().coerceAtLeast(24)
        fillPaint.color = when (timeOfDay) {
            TimeOfDay.DAY -> Color.argb(cloudAlpha, 255, 255, 255)
            TimeOfDay.SUNSET -> Color.argb(cloudAlpha, 255, 212, 188)
            TimeOfDay.NIGHT -> Color.argb(cloudAlpha, 130, 155, 205)
        }
        for (c in clouds) {
            val partedX = (c.xRatio + c.side * partFactor * 0.38f) * width
            val partedY = (c.yRatio - partFactor * 0.09f) * height
            val r = min(width, height) * 0.042f * c.scale * (1f - partFactor * 0.25f)
            canvas.drawCircle(partedX, partedY, r, fillPaint)
            canvas.drawCircle(partedX - r * 0.85f, partedY + r * 0.22f, r * 0.72f, fillPaint)
            canvas.drawCircle(partedX + r * 0.85f, partedY + r * 0.20f, r * 0.78f, fillPaint)
        }
    }

    private fun drawSkyBridges(canvas: Canvas, timeOfDay: TimeOfDay, cityTier: CityTier) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val n = animatedGridSize
        val pad = 0.62f
        val leftX = originX - (n - 1f + 1f + pad * 0.6f) * tileHalfW
        val rightX = originX + (n - 1f + 1f + pad * 0.6f) * tileHalfW
        val midY = originY + (n - 1f) * tileHalfH
        val bridgeLen = tileHalfW * 1.9f
        val deckColor = IsometricRenderer.tint(if (cityTier == CityTier.METROPOLIS) 0xFFE8D59E else 0xFFCFC8BA, isNight, isSunset)
        val archColor = IsometricRenderer.tint(0xFF8C8579, isNight, isSunset)

        // Left arched sky bridge extending outward
        strokePaint.color = archColor
        strokePaint.strokeWidth = (tileHalfW * 0.14f).coerceAtLeast(3f)
        path.reset()
        path.moveTo(leftX + tileHalfW * 0.2f, midY + tileHalfH * 0.2f)
        path.quadTo(leftX - bridgeLen * 0.45f, midY - tileHalfH * 0.6f, leftX - bridgeLen, midY + tileHalfH * 0.85f)
        canvas.drawPath(path, strokePaint)

        strokePaint.color = deckColor
        strokePaint.strokeWidth = (tileHalfW * 0.18f).coerceAtLeast(3.5f)
        canvas.drawLine(leftX + tileHalfW * 0.15f, midY, leftX - bridgeLen, midY + tileHalfH * 0.55f, strokePaint)

        // Right arched sky bridge extending outward
        strokePaint.color = archColor
        strokePaint.strokeWidth = (tileHalfW * 0.14f).coerceAtLeast(3f)
        path.reset()
        path.moveTo(rightX - tileHalfW * 0.2f, midY + tileHalfH * 0.2f)
        path.quadTo(rightX + bridgeLen * 0.45f, midY - tileHalfH * 0.6f, rightX + bridgeLen, midY + tileHalfH * 0.85f)
        canvas.drawPath(path, strokePaint)

        strokePaint.color = deckColor
        strokePaint.strokeWidth = (tileHalfW * 0.18f).coerceAtLeast(3.5f)
        canvas.drawLine(rightX - tileHalfW * 0.15f, midY, rightX + bridgeLen, midY + tileHalfH * 0.55f, strokePaint)
    }

    private fun drawIslandSlab(canvas: Canvas, timeOfDay: TimeOfDay, cityTier: CityTier) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val n = animatedGridSize
        val pad = 0.66f

        val topX = originX
        val topY = originY - (1f + pad * 0.6f) * tileHalfH
        val rightX = originX + (n - 1f + 1f + pad * 0.6f) * tileHalfW
        val rightY = originY + (n - 1f) * tileHalfH
        val bottomX = originX
        val bottomY = originY + (n - 1f) * 2f * tileHalfH + (1f + pad * 0.6f) * tileHalfH
        val leftX = originX - (n - 1f + 1f + pad * 0.6f) * tileHalfW
        val leftY = rightY

        val cliffDepth = tileHalfW * 1.18f

        fillPaint.color = if (isNight) Color.argb(65, 4, 8, 22) else Color.argb(42, 42, 85, 120)
        canvas.drawOval(
            leftX + tileHalfW * 0.8f,
            bottomY + cliffDepth * 0.82f,
            rightX - tileHalfW * 0.8f,
            bottomY + cliffDepth * 1.62f,
            fillPaint
        )

        val theme = cityState.islandTheme
        path.reset()
        path.moveTo(leftX, leftY)
        path.lineTo(bottomX, bottomY)
        path.lineTo(bottomX, bottomY + cliffDepth)
        path.lineTo(leftX, leftY + cliffDepth * 0.78f)
        path.close()
        fillPaint.color = IsometricRenderer.tint(theme.cliffLeft, isNight, isSunset)
        canvas.drawPath(path, fillPaint)

        path.reset()
        path.moveTo(bottomX, bottomY)
        path.lineTo(rightX, rightY)
        path.lineTo(rightX, rightY + cliffDepth * 0.78f)
        path.lineTo(bottomX, bottomY + cliffDepth)
        path.close()
        fillPaint.color = IsometricRenderer.tint(theme.cliffRight, isNight, isSunset)
        canvas.drawPath(path, fillPaint)

        // Golden stone rim for Metropolis tier
        if (cityTier == CityTier.METROPOLIS) {
            strokePaint.color = 0xFFE6BE5C.toInt()
            strokePaint.strokeWidth = (tileHalfW * 0.08f).coerceAtLeast(2.4f)
            canvas.drawLine(leftX, leftY, bottomX, bottomY, strokePaint)
            canvas.drawLine(bottomX, bottomY, rightX, rightY, strokePaint)
        }

        path.reset()
        path.moveTo(topX, topY)
        path.lineTo(rightX, rightY)
        path.lineTo(bottomX, bottomY)
        path.lineTo(leftX, leftY)
        path.close()
        fillPaint.color = IsometricRenderer.tint(theme.slabTop, isNight, isSunset)
        canvas.drawPath(path, fillPaint)

        // Bright emerald/gold pulse rim right after expanding land
        if (expandFlashTimer > 0f && expandPreviousSize > 0) {
            val alpha = ((expandFlashTimer / 1.8f) * 235).toInt().coerceIn(0, 235)
            strokePaint.color = Color.argb(alpha, 124, 255, 178)
            strokePaint.strokeWidth = (tileHalfW * 0.09f).coerceAtLeast(2.8f)
            canvas.drawPath(path, strokePaint)

            // Faint outline showing where the old smaller island ended
            val p = expandPreviousSize.toFloat()
            val oldRightX = originX + (p - 1f + 1f + pad * 0.35f) * tileHalfW
            val oldRightY = originY + (p - 1f) * tileHalfH
            val oldBottomY = originY + (p - 1f) * 2f * tileHalfH + (1f + pad * 0.35f) * tileHalfH
            val oldLeftX = originX - (p - 1f + 1f + pad * 0.35f) * tileHalfW
            strokePaint.color = Color.argb((alpha * 0.55f).toInt(), 255, 238, 150)
            strokePaint.strokeWidth = (tileHalfW * 0.055f).coerceAtLeast(1.8f)
            path.reset()
            path.moveTo(topX, topY + pad * 0.25f * tileHalfH)
            path.lineTo(oldRightX, oldRightY)
            path.lineTo(bottomX, oldBottomY)
            path.lineTo(oldLeftX, oldRightY)
            path.close()
            canvas.drawPath(path, strokePaint)
        }
    }

    private fun drawSkyTraffic(canvas: Canvas, timeOfDay: TimeOfDay, cityTier: CityTier) {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val isNight = timeOfDay == TimeOfDay.NIGHT

        // Cute folded paper airplane gliding left-to-right on Town+ tiers
        val pFrac = (animTimeSec * 0.065f) % 1.35f - 0.18f
        val px = pFrac * w
        val py = h * 0.24f + sin(animTimeSec * 1.8f) * 14f
        strokePaint.color = Color.argb(if (isNight) 65 else 110, 255, 255, 255)
        strokePaint.strokeWidth = 2f
        for (i in 1..4) {
            canvas.drawCircle(px - i * 16f, py + sin((animTimeSec - i * 0.22f) * 1.8f) * 14f * 0.8f, 2f, fillPaint.apply {
                color = Color.argb(if (isNight) 70 else 120, 255, 255, 255)
            })
        }
        path.reset()
        path.moveTo(px + 14f, py)
        path.lineTo(px - 12f, py - 8f)
        path.lineTo(px - 6f, py + 2f)
        path.close()
        fillPaint.color = if (isNight) 0xFFD9E6FF.toInt() else 0xFFFFFFFF.toInt()
        canvas.drawPath(path, fillPaint)
        path.reset()
        path.moveTo(px + 14f, py)
        path.lineTo(px - 6f, py + 2f)
        path.lineTo(px - 10f, py + 9f)
        path.close()
        fillPaint.color = if (isNight) 0xFFAABCE0.toInt() else 0xFFE2ECF7.toInt()
        canvas.drawPath(path, fillPaint)

        // Friendly cruising sky blimp on City+ tiers!
        if (cityTier.level >= CityTier.CITY.level) {
            val bFrac = 1.2f - ((animTimeSec * 0.028f) % 1.45f)
            val bx = bFrac * w
            val by = h * 0.17f + sin(animTimeSec * 0.9f) * 8f
            // Hull
            fillPaint.color = if (cityTier == CityTier.METROPOLIS) 0xFFF5B841.toInt() else 0xFFE06D53.toInt()
            canvas.drawOval(bx - 28f, by - 12f, bx + 28f, by + 12f, fillPaint)
            // Cream belly stripe
            fillPaint.color = 0xFFFFF6E5.toInt()
            canvas.drawRect(bx - 20f, by + 2f, bx + 20f, by + 6f, fillPaint)
            // Tail fin
            path.reset()
            path.moveTo(bx + 20f, by - 4f)
            path.lineTo(bx + 34f, by - 12f)
            path.lineTo(bx + 32f, by + 2f)
            path.close()
            fillPaint.color = 0xFFC94F38.toInt()
            canvas.drawPath(path, fillPaint)
            // Gondola cabin
            fillPaint.color = 0xFF34495E.toInt()
            canvas.drawRoundRect(bx - 10f, by + 12f, bx + 8f, by + 19f, 3f, 3f, fillPaint)
            if (isNight) {
                val glow = 0.55f + 0.45f * sin(animTimeSec * 4.5f)
                fillPaint.color = Color.argb((glow * 255).toInt(), 255, 224, 120)
                canvas.drawCircle(bx - 24f, by, 4f, fillPaint)
            }
        }
    }

    private fun drawCliffWaterfall(canvas: Canvas, timeOfDay: TimeOfDay) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val n = animatedGridSize
        val pad = 0.66f
        val rightX = originX + (n - 1f + 1f + pad * 0.6f) * tileHalfW
        val rightY = originY + (n - 1f) * tileHalfH
        val bottomX = originX
        val bottomY = originY + (n - 1f) * 2f * tileHalfH + (1f + pad * 0.6f) * tileHalfH
        val cliffDepth = tileHalfW * 1.18f

        // Position waterfall 42% along the right cliff edge
        val t = 0.42f
        val wx = bottomX + (rightX - bottomX) * t
        val wy = bottomY + (rightY - bottomY) * t
        val streamW = (tileHalfW * 0.30f).coerceAtLeast(8f)
        val dropH = cliffDepth * 1.48f

        // Main tumbling water column
        fillPaint.color = if (isNight) 0xFF3A8FB8.toInt() else 0xFF56C9F0.toInt()
        canvas.drawRoundRect(wx - streamW * 0.5f, wy - 2f, wx + streamW * 0.5f, wy + dropH, streamW * 0.3f, streamW * 0.3f, fillPaint)

        // Bright animated falling foam streaks
        strokePaint.color = Color.argb(200, 232, 250, 255)
        strokePaint.strokeWidth = (streamW * 0.16f).coerceAtLeast(1.6f)
        for (i in 0 until 3) {
            val f = ((animTimeSec * 1.55f + i * 0.33f) % 1f)
            val sy = wy + f * (dropH - streamW * 0.7f)
            val sx = wx + (i - 1) * streamW * 0.24f
            canvas.drawLine(sx, sy, sx, sy + streamW * 0.55f, strokePaint)
        }

        // Crest foam lip on island edge
        fillPaint.color = Color.argb(225, 240, 252, 255)
        canvas.drawOval(wx - streamW * 0.6f, wy - streamW * 0.22f, wx + streamW * 0.6f, wy + streamW * 0.24f, fillPaint)

        // Rising soft mist cloud puffs below the waterfall
        for (i in 0 until 3) {
            val m = ((animTimeSec * 0.85f + i * 0.33f) % 1f)
            val mx = wx + (i - 1) * streamW * 0.45f
            val my = wy + dropH - m * streamW * 0.55f
            val alpha = ((1f - m) * (if (isNight) 110 else 175)).toInt()
            fillPaint.color = Color.argb(alpha, 232, 248, 255)
            canvas.drawCircle(mx, my, streamW * (0.34f + m * 0.45f), fillPaint)
        }
    }

    private fun drawPlazaFountains(canvas: Canvas, timeOfDay: TimeOfDay, cityTier: CityTier) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val n = animatedGridSize
        val corners = mutableListOf(originX to (originY - tileHalfH * 1.15f))
        if (cityTier == CityTier.METROPOLIS) {
            corners.add(originX to (originY + (n - 1f) * 2f * tileHalfH + tileHalfH * 1.08f))
        }
        val r = tileHalfW * 0.34f
        for ((fx, fy) in corners) {
            // Marble basin
            fillPaint.color = IsometricRenderer.tint(0xFFE6E0D3, isNight, isSunset)
            canvas.drawOval(fx - r, fy - r * 0.55f, fx + r, fy + r * 0.55f, fillPaint)
            // Sparkling water surface
            fillPaint.color = if (isNight) 0xFF4CA8D6.toInt() else 0xFF63D0F0.toInt()
            canvas.drawOval(fx - r * 0.78f, fy - r * 0.42f, fx + r * 0.78f, fy + r * 0.42f, fillPaint)
            // Animated water jet + splash rings
            val jet = sin(animTimeSec * 6f) * r * 0.14f
            strokePaint.color = 0xFFE6FAFF.toInt()
            strokePaint.strokeWidth = (r * 0.12f).coerceAtLeast(1.4f)
            canvas.drawLine(fx, fy, fx, fy - r * 0.85f + jet, strokePaint)
            val splashR = ((animTimeSec * 0.9f) % 1f) * r * 0.65f
            strokePaint.color = Color.argb(((1f - (animTimeSec * 0.9f) % 1f) * 200).toInt(), 255, 255, 255)
            canvas.drawOval(fx - splashR, fy - splashR * 0.48f, fx + splashR, fy + splashR * 0.48f, strokePaint)
        }
    }

    private fun drawGridPlotsAndRoads(canvas: Canvas, timeOfDay: TimeOfDay) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val isBuildMode = pendingBuildType != null
        val pulse = 0.55f + 0.45f * sin(animTimeSec * 4.5f)
        val n = cityState.gridSize

        val theme = cityState.islandTheme
        val festType = activeFestival?.buildingType

        // 1. Base grass & paved lot tiles
        for (r in 0 until n) {
            for (c in 0 until n) {
                val plot = cityState.getPlot(r, c) ?: continue
                val (cx, cy) = plotToIslandLocal(r, c)
                val checker = (r + c) % 2 == 0
                val grassColor = when {
                    plot.buildingType != null -> if (checker) theme.padLight else theme.padDark
                    checker -> theme.turfLight
                    else -> theme.turfDark
                }
                IsometricRenderer.drawIsoDiamond(
                    canvas, cx, cy, tileHalfW * 0.96f, tileHalfH * 0.96f,
                    IsometricRenderer.tint(grassColor, isNight, isSunset)
                )

                // Golden halo under buildings boosted by an active Festival Boom!
                if (festType != null && plot.isBuilt && plot.buildingType == festType) {
                    strokePaint.color = Color.argb((125 + pulse * 120).toInt(), 255, 210, 75)
                    strokePaint.strokeWidth = (tileHalfW * 0.08f).coerceAtLeast(2.4f)
                    drawDiamondOutline(canvas, cx, cy, tileHalfW * 0.91f, tileHalfH * 0.91f)
                }

                // Highlights for build mode / move mode / selection
                when {
                    isBuildMode && plot.isEmpty -> {
                        strokePaint.color = Color.argb((110 + pulse * 135).toInt(), 255, 224, 102)
                        strokePaint.strokeWidth = (tileHalfW * 0.065f).coerceAtLeast(2.2f)
                        drawDiamondOutline(canvas, cx, cy, tileHalfW * 0.88f, tileHalfH * 0.88f)
                    }
                    moveModeActive && moveSourceCoord == null && plot.buildingType != null -> {
                        strokePaint.color = Color.argb((120 + pulse * 135).toInt(), 70, 220, 210)
                        strokePaint.strokeWidth = (tileHalfW * 0.07f).coerceAtLeast(2.2f)
                        drawDiamondOutline(canvas, cx, cy, tileHalfW * 0.90f, tileHalfH * 0.90f)
                    }
                    moveModeActive && moveSourceCoord == r to c -> {
                        strokePaint.color = 0xFFFFD84D.toInt()
                        strokePaint.strokeWidth = (tileHalfW * 0.09f).coerceAtLeast(2.8f)
                        drawDiamondOutline(canvas, cx, cy, tileHalfW * 0.92f, tileHalfH * 0.92f)
                    }
                    moveModeActive && moveSourceCoord != null && moveSourceCoord != r to c -> {
                        strokePaint.color = Color.argb((90 + pulse * 130).toInt(), 120, 255, 190)
                        strokePaint.strokeWidth = (tileHalfW * 0.06f).coerceAtLeast(2f)
                        drawDiamondOutline(canvas, cx, cy, tileHalfW * 0.88f, tileHalfH * 0.88f)
                    }
                    selectedPlotCoord == r to c -> {
                        strokePaint.color = 0xFFFFD84D.toInt()
                        strokePaint.strokeWidth = (tileHalfW * 0.075f).coerceAtLeast(2.6f)
                        drawDiamondOutline(canvas, cx, cy, tileHalfW * 0.92f, tileHalfH * 0.92f)
                    }
                }
            }
        }

        // 2. Auto-tiled cobblestone roads connecting adjacent built plots
        val edges = getConnectedRoadEdges()
        val roadWidth = (tileHalfW * 0.34f).coerceAtLeast(7f)
        val roadColor = IsometricRenderer.tint(theme.roadBed, isNight, isSunset)
        val paverColor = IsometricRenderer.tint(theme.roadPaver, isNight, isSunset)
        for (e in edges) {
            val (x1, y1) = plotToIslandLocal(e[0], e[1])
            val (x2, y2) = plotToIslandLocal(e[2], e[3])

            // Road surface bed
            strokePaint.color = roadColor
            strokePaint.strokeWidth = roadWidth
            canvas.drawLine(x1, y1, x2, y2, strokePaint)

            // Subtle cobblestone dashed center strip
            strokePaint.color = paverColor
            strokePaint.strokeWidth = (roadWidth * 0.14f).coerceAtLeast(1.2f)
            val steps = 4
            for (s in 1 until steps) {
                val t0 = s / steps.toFloat() - 0.06f
                val t1 = s / steps.toFloat() + 0.06f
                canvas.drawLine(
                    x1 + (x2 - x1) * t0, y1 + (y2 - y1) * t0,
                    x1 + (x2 - x1) * t1, y1 + (y2 - y1) * t1,
                    strokePaint
                )
            }
        }
    }

    private fun drawRoadAgents(canvas: Canvas, timeOfDay: TimeOfDay) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        for (a in roadAgents) {
            val (x1, y1) = plotToIslandLocal(a.fromRow, a.fromCol)
            val (x2, y2) = plotToIslandLocal(a.toRow, a.toCol)
            val dx = x2 - x1
            val dy = y2 - y1
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val offset = (if (a.isCar) tileHalfW * 0.075f else tileHalfW * 0.14f) * a.laneSign
            val x = x1 + dx * a.progress + nx * offset
            val y = y1 + dy * a.progress + ny * offset

            if (a.isCar) {
                val cw = (tileHalfW * 0.14f).coerceAtLeast(4.5f)
                val ch = cw * 0.58f
                fillPaint.color = Color.argb(65, 10, 12, 18)
                canvas.drawOval(x - cw * 0.9f, y - ch * 0.35f, x + cw * 0.9f, y + ch * 0.85f, fillPaint)
                fillPaint.color = a.color
                canvas.drawRoundRect(x - cw, y - ch, x + cw, y + ch * 0.45f, ch * 0.5f, ch * 0.5f, fillPaint)
                // Cabin windshield
                fillPaint.color = 0xFFD9F1FF.toInt()
                canvas.drawRoundRect(x - cw * 0.52f, y - ch * 1.15f, x + cw * 0.52f, y - ch * 0.1f, ch * 0.3f, ch * 0.3f, fillPaint)
                // Warm headlight glow at night
                if (isNight) {
                    val dirX = dx / len
                    val dirY = dy / len
                    fillPaint.color = Color.argb(175, 255, 238, 140)
                    canvas.drawCircle(x + dirX * cw * 1.1f, y + dirY * cw * 0.6f, cw * 0.36f, fillPaint)
                }
            } else {
                val pr = (tileHalfW * 0.048f).coerceAtLeast(1.9f)
                val hop = abs(sin(animTimeSec * 9f + a.progress * 14f)) * pr * 0.8f
                fillPaint.color = a.color
                canvas.drawCircle(x, y - pr * 0.6f - hop, pr, fillPaint)
                fillPaint.color = 0xFFFCE2C4.toInt()
                canvas.drawCircle(x, y - pr * 1.8f - hop, pr * 0.65f, fillPaint)
            }
        }
    }

    private fun drawBuildingsPainterOrder(canvas: Canvas, timeOfDay: TimeOfDay) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val isBuildMode = pendingBuildType != null
        val n = cityState.gridSize

        for (sum in 0..(n - 1) * 2) {
            for (r in 0 until n) {
                val c = sum - r
                if (c !in 0 until n) continue
                val plot = cityState.getPlot(r, c) ?: continue
                val (cx, cy) = plotToIslandLocal(r, c)

                val bounce = bounceProgress[r * CityState.MAX_GRID_SIZE + c]
                val scaleY = if (bounce > 0f) 1f + sin(bounce * PI.toFloat()) * 0.14f else 1f
                val scaleX = if (bounce > 0f) 1f - sin(bounce * PI.toFloat()) * 0.06f else 1f
                val liftY = if (moveModeActive && moveSourceCoord == r to c) -tileHalfH * 0.35f - sin(animTimeSec * 6f) * 4f else 0f

                if (plot.isEmpty) {
                    drawEmptyPlotDecor(canvas, plot, cx, cy, tileHalfW * 0.95f, isNight, isSunset, isBuildMode)
                } else {
                    canvas.save()
                    canvas.translate(cx, cy + liftY)
                    canvas.scale(scaleX, scaleY)
                    canvas.translate(-cx, -cy)

                    val type = plot.buildingType!!
                    if (plot.isUnderConstruction) {
                        IsometricRenderer.drawConstructionSite(
                            canvas, cx, cy, tileHalfW * 0.95f,
                            plot.constructionProgress, timeOfDay, animTimeSec
                        )
                    } else {
                        IsometricRenderer.drawBuilding(
                            canvas, type, cx, cy, tileHalfW * 0.95f,
                            plot.level, timeOfDay, animTimeSec
                        )
                        drawBuildingBadges(canvas, plot, cx, cy, isNight)
                    }
                    canvas.restore()
                }
            }
        }
    }

    private fun drawGoldenDelivery(canvas: Canvas, islandBob: Float) {
        val delivery = activeDelivery ?: run {
            lastDeliveryHitRadius = 0f
            return
        }
        val (cx, baseY) = plotToIslandLocal(delivery.row, delivery.col)
        val floatY = baseY - tileHalfH * 2.5f + sin(animTimeSec * 4.5f) * tileHalfH * 0.25f
        val r = (tileHalfW * 0.56f).coerceAtLeast(24f)

        // Track screen-space tap hitbox accurately across pan/zoom
        val pivotX = width * 0.5f
        val pivotY = height * 0.50f
        lastDeliveryCenterX = pivotX + cameraX + (cx - pivotX) * zoom
        lastDeliveryCenterY = pivotY + cameraY + (floatY + islandBob - pivotY) * zoom
        lastDeliveryHitRadius = r * 1.45f * zoom

        // Radiant golden halo
        val pulse = 0.8f + 0.2f * sin(animTimeSec * 6f)
        fillPaint.color = Color.argb(90, 255, 224, 90)
        canvas.drawCircle(cx, floatY, r * 1.25f * pulse, fillPaint)

        // Dark backing ring + countdown arc
        fillPaint.color = Color.argb(230, 32, 26, 12)
        canvas.drawCircle(cx, floatY, r * 0.88f, fillPaint)
        strokePaint.color = 0xFFFFD84D.toInt()
        strokePaint.strokeWidth = (r * 0.14f).coerceAtLeast(3f)
        tmpRect.set(cx - r * 0.80f, floatY - r * 0.80f, cx + r * 0.80f, floatY + r * 0.80f)
        canvas.drawArc(tmpRect, -90f, 360f * delivery.timeRatio, false, strokePaint)

        // Gift crate icon inside circle
        val bw = r * 0.44f
        val bh = r * 0.36f
        fillPaint.color = 0xFFFFB703.toInt()
        canvas.drawRoundRect(cx - bw, floatY - bh * 0.65f, cx + bw, floatY + bh * 0.85f, 4f, 4f, fillPaint)
        fillPaint.color = 0xFFFFF3B0.toInt()
        canvas.drawRect(cx - bw * 0.2f, floatY - bh * 0.65f, cx + bw * 0.2f, floatY + bh * 0.85f, fillPaint)
        canvas.drawRect(cx - bw, floatY - bh * 0.08f, cx + bw, floatY + bh * 0.22f, fillPaint)

        // Reward pill below crate
        val label = "+${NumberFormatter.formatMoney(delivery.rewardCash)}"
        badgePaint.textSize = (r * 0.42f).coerceAtLeast(11f)
        val pillW = badgePaint.measureText(label) * 0.62f + 10f
        val pillY = floatY + r * 1.15f
        fillPaint.color = 0xFFFFB703.toInt()
        canvas.drawRoundRect(cx - pillW, pillY - r * 0.28f, cx + pillW, pillY + r * 0.28f, r * 0.28f, r * 0.28f, fillPaint)
        badgePaint.color = 0xFF2B1D00.toInt()
        val off = (badgePaint.descent() + badgePaint.ascent()) * 0.5f
        canvas.drawText(label, cx, pillY - off, badgePaint)
    }

    private fun drawEmptyPlotDecor(
        canvas: Canvas,
        plot: PlotState,
        cx: Float,
        cy: Float,
        u: Float,
        isNight: Boolean,
        isSunset: Boolean,
        isBuildMode: Boolean
    ) {
        if (isBuildMode) {
            strokePaint.color = Color.argb(190, 255, 250, 220)
            strokePaint.strokeWidth = (u * 0.06f).coerceAtLeast(2f)
            val s = u * 0.14f
            canvas.drawLine(cx - s, cy, cx + s, cy, strokePaint)
            canvas.drawLine(cx, cy - s * 0.6f, cx, cy + s * 0.6f, strokePaint)
            return
        }
        val theme = cityState.islandTheme
        val seed = abs(plot.treeSeed) % 10
        if (seed < 4) {
            val sway = sin(animTimeSec * 1.4f + plot.treeSeed) * u * 0.015f
            val tx = cx + (if (seed % 2 == 0) -0.22f else 0.18f) * u
            val ty = cy + (if (seed < 2) -0.04f else 0.08f) * u
            fillPaint.color = IsometricRenderer.tint(0xFF6B4C35, isNight, isSunset)
            canvas.drawRect(tx - u * 0.03f, ty - u * 0.14f, tx + u * 0.03f, ty, fillPaint)
            val treeColor = theme.treeColors[seed % theme.treeColors.size]
            fillPaint.color = IsometricRenderer.tint(treeColor, isNight, isSunset)
            canvas.drawCircle(tx + sway, ty - u * 0.22f, u * 0.13f, fillPaint)
        } else if (seed < 7) {
            fillPaint.color = IsometricRenderer.tint(theme.flowerColors[0], isNight, isSunset)
            canvas.drawCircle(cx - u * 0.18f, cy + u * 0.02f, u * 0.032f, fillPaint)
            fillPaint.color = IsometricRenderer.tint(theme.flowerColors[1], isNight, isSunset)
            canvas.drawCircle(cx + u * 0.14f, cy - u * 0.06f, u * 0.028f, fillPaint)
        }
    }

    private fun drawWeatherAndFestivalOverlay(canvas: Canvas) {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)

        // 1. Ambient theme particles (Cherry Blossom petals / Winter Snowflakes)
        val petalColor = cityState.islandTheme.ambientPetalColor
        if (petalColor != null) {
            val isSnow = cityState.islandTheme == com.skylinebuilder.game.model.IslandTheme.WINTER
            val count = if (isSnow) 28 else 20
            fillPaint.color = Color.argb(if (isSnow) 200 else 195, Color.red(petalColor), Color.green(petalColor), Color.blue(petalColor))
            for (i in 0 until count) {
                val speed = if (isSnow) 0.11f + (i % 4) * 0.03f else 0.09f + (i % 3) * 0.025f
                val py = ((i * 0.17f + animTimeSec * speed) % 1.0f) * h
                val px = ((i * 0.29f + sin(animTimeSec * 1.1f + i) * 0.04f + (if (isSnow) 0f else animTimeSec * 0.04f)) % 1.0f + 1.0f) % 1.0f * w
                val r = if (isSnow) 2.5f + (i % 3) * 1.4f else 3.8f + (i % 2) * 1.5f
                canvas.drawCircle(px, py, r, fillPaint)
            }
        }

        // 2. Dynamic weather overlay (Rain or Autumn Breeze leaves)
        when (cityState.weatherType) {
            com.skylinebuilder.game.model.WeatherType.RAIN -> {
                fillPaint.color = Color.argb(24, 30, 52, 82)
                canvas.drawRect(0f, 0f, w, h, fillPaint)
                strokePaint.color = Color.argb(115, 200, 232, 255)
                strokePaint.strokeWidth = 2.0f
                for (i in 0 until 42) {
                    val py = ((i * 0.13f + animTimeSec * (0.95f + (i % 4) * 0.15f)) % 1.0f) * h
                    val px = ((i * 0.21f - animTimeSec * 0.18f) % 1.0f + 1.0f) % 1.0f * w
                    canvas.drawLine(px, py, px - 8f, py + 24f, strokePaint)
                }
            }
            com.skylinebuilder.game.model.WeatherType.AUTUMN -> {
                val leaves = intArrayOf(0xFFE67E22.toInt(), 0xFFD35400.toInt(), 0xFFF1C40F.toInt())
                for (i in 0 until 18) {
                    val py = ((i * 0.19f + animTimeSec * 0.10f) % 1.0f) * h
                    val px = ((i * 0.23f + animTimeSec * 0.09f + sin(animTimeSec * 2f + i) * 0.03f) % 1.0f) * w
                    fillPaint.color = Color.argb(210, Color.red(leaves[i % 3]), Color.green(leaves[i % 3]), Color.blue(leaves[i % 3]))
                    canvas.drawOval(px - 5f, py - 2.5f, px + 5f, py + 2.5f, fillPaint)
                }
            }
            com.skylinebuilder.game.model.WeatherType.CLEAR -> Unit
        }

        // 3. Festival Boom glowing sky lanterns drifting upward!
        if (activeFestival != null) {
            for (i in 0 until 14) {
                val frac = (i * 0.17f + animTimeSec * (0.09f + (i % 3) * 0.025f)) % 1.0f
                val ly = h * (1.05f - frac * 1.15f)
                val lx = ((i * 0.19f + sin(animTimeSec * 1.2f + i) * 0.03f) % 1.0f) * w
                fillPaint.color = Color.argb(85, 255, 195, 70)
                canvas.drawCircle(lx, ly, 15f, fillPaint)
                fillPaint.color = Color.argb(235, 255, 165, 50)
                canvas.drawRoundRect(lx - 6f, ly - 8f, lx + 6f, ly + 8f, 4f, 4f, fillPaint)
                fillPaint.color = 0xFFFFF3B0.toInt()
                canvas.drawCircle(lx, ly + 2f, 3.2f, fillPaint)
            }
        }
    }

    private fun drawBuildingBadges(canvas: Canvas, plot: PlotState, cx: Float, cy: Float, isNight: Boolean) {
        val level = plot.level
        if (level <= 1 && CityEconomy.getAdjacencyUniqueTypes(cityState, plot) == 0) return

        val badgeText = "Lv$level"
        val r = tileHalfW * 0.20f
        val bx = cx + tileHalfW * 0.42f
        val by = cy - tileHalfH * 0.55f

        fillPaint.color = if (level >= 5) 0xFFD99A26.toInt() else if (isNight) 0xFF283A5E.toInt() else 0xCC1E2C3A.toInt()
        canvas.drawRoundRect(bx - r * 1.35f, by - r * 0.72f, bx + r * 1.35f, by + r * 0.72f, r, r, fillPaint)

        badgePaint.color = Color.WHITE
        badgePaint.textSize = (tileHalfW * 0.21f).coerceAtLeast(9.5f)
        val textOffset = (badgePaint.descent() + badgePaint.ascent()) * 0.5f
        canvas.drawText(badgeText, bx, by - textOffset, badgePaint)
    }

    private fun drawDiamondOutline(canvas: Canvas, cx: Float, cy: Float, w: Float, d: Float) {
        path.reset()
        path.moveTo(cx, cy - d)
        path.lineTo(cx + w, cy)
        path.lineTo(cx, cy + d)
        path.lineTo(cx - w, cy)
        path.close()
        canvas.drawPath(path, strokePaint)
    }

    private fun drawParticles(canvas: Canvas) {
        for (p in particles) {
            val alpha = ((1f - p.age / p.duration) * 255).toInt().coerceIn(0, 255)
            fillPaint.color = Color.argb(alpha, Color.red(p.color), Color.green(p.color), Color.blue(p.color))
            canvas.drawCircle(p.x, p.y, p.radius * (1f - p.age / p.duration * 0.4f), fillPaint)
        }
    }

    private fun drawFloatingTexts(canvas: Canvas) {
        textPaint.textSize = (tileHalfW * 0.35f).coerceAtLeast(16f)
        for (ft in floatingTexts) {
            val progress = (ft.age / ft.duration).coerceIn(0f, 1f)
            val alpha = ((1f - progress * progress) * 255).toInt().coerceIn(0, 255)
            textPaint.color = Color.argb(alpha, 15, 22, 32)
            canvas.drawText(ft.text, ft.x + 2f, ft.y + 2f, textPaint)
            textPaint.color = Color.argb(alpha, Color.red(ft.color), Color.green(ft.color), Color.blue(ft.color))
            canvas.drawText(ft.text, ft.x, ft.y, textPaint)
        }
    }
}
