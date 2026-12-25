package com.skylinebuilder.game.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.skylinebuilder.game.game.CityEconomy
import com.skylinebuilder.game.model.BuildingType
import com.skylinebuilder.game.model.CityState
import com.skylinebuilder.game.model.PlotState
import com.skylinebuilder.game.model.TimeOfDay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class CityCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        fun onPlotTapped(row: Int, col: Int)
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
        val speed: Float
    )

    var listener: Listener? = null
    var cityState: CityState = CityState()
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

    private val bounceProgress = FloatArray(CityState.GRID_SIZE * CityState.GRID_SIZE)
    private val floatingTexts = mutableListOf<FloatingText>()
    private val particles = mutableListOf<SparkleParticle>()
    private val clouds = listOf(
        Cloud(0.15f, 0.14f, 1.05f, 0.012f),
        Cloud(0.62f, 0.10f, 0.85f, 0.008f),
        Cloud(0.86f, 0.24f, 1.2f, 0.010f),
        Cloud(0.32f, 0.28f, 0.70f, 0.015f)
    )
    private val stars = List(36) { i ->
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
    private var animTimeSec = 0f
    private var lastFrameMs = 0L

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
                zoom = (zoom * detector.scaleFactor).coerceIn(0.72f, 1.85f)
                invalidate()
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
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

    fun resetCamera() {
        cameraX = 0f
        cameraY = 0f
        zoom = 1.0f
        invalidate()
    }

    fun triggerBounce(row: Int, col: Int) {
        if (row !in 0 until CityState.GRID_SIZE || col !in 0 until CityState.GRID_SIZE) return
        bounceProgress[row * CityState.GRID_SIZE + col] = 1f
        invalidate()
    }

    fun spawnFloatingText(row: Int, col: Int, text: String, color: Int = 0xFFFFE57F.toInt()) {
        val (sx, sy) = plotToIslandLocal(row, col)
        floatingTexts.add(FloatingText(sx, sy - tileHalfH * 1.9f, text, color))
        if (floatingTexts.size > 36) floatingTexts.removeAt(0)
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
        if (particles.size > 120) particles.subList(0, particles.size - 120).clear()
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
                        cameraX = (cameraX + dx).coerceIn(-width * 0.42f, width * 0.42f)
                        cameraY = (cameraY + dy).coerceIn(-height * 0.34f, height * 0.34f)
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

        updateEffects(dt)
        computeMetrics()

        val timeOfDay = cityState.timeOfDay
        drawSkyAndAtmosphere(canvas, timeOfDay)

        canvas.save()
        val pivotX = width * 0.5f
        val pivotY = height * 0.50f
        canvas.translate(pivotX + cameraX, pivotY + cameraY)
        canvas.scale(zoom, zoom)
        canvas.translate(-pivotX, -pivotY)

        // Subtle floating island bob
        val islandBob = sin(animTimeSec * 0.85f) * tileHalfH * 0.08f
        canvas.translate(0f, islandBob)

        drawIslandSlab(canvas, timeOfDay)
        drawGridPlotsAndBuildings(canvas, timeOfDay)
        drawParticles(canvas)
        drawFloatingTexts(canvas)

        canvas.restore()

        // Drive smooth 60fps animations
        postInvalidateOnAnimation()
    }

    private fun computeMetrics() {
        val gridSpan = CityState.GRID_SIZE.toFloat()
        val availableW = width * 0.90f
        val availableH = height * 0.58f
        tileHalfW = min(availableW / (gridSpan * 2.15f), availableH / (gridSpan * 1.15f)).coerceAtLeast(24f)
        tileHalfH = tileHalfW * 0.50f
        originX = width * 0.5f
        originY = height * 0.34f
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
        return if (row in 0 until CityState.GRID_SIZE && col in 0 until CityState.GRID_SIZE) {
            row to col
        } else null
    }

    private fun updateEffects(dt: Float) {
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

    private fun drawSkyAndAtmosphere(canvas: Canvas, timeOfDay: TimeOfDay) {
        if (cachedSkyHeight != height.toFloat() || cachedSkyTime != timeOfDay) {
            skyPaint.shader = IsometricRenderer.createSkyShader(height.toFloat(), timeOfDay)
            cachedSkyHeight = height.toFloat()
            cachedSkyTime = timeOfDay
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), skyPaint)

        // Stars at night
        if (timeOfDay == TimeOfDay.NIGHT) {
            for (star in stars) {
                val twinkle = 0.45f + 0.55f * sin(animTimeSec * 2.2f + star[3])
                fillPaint.color = Color.argb((twinkle * 220).toInt(), 255, 250, 225)
                canvas.drawCircle(star[0] * width, star[1] * height, star[2], fillPaint)
            }
        }

        // Sun or crescent moon halo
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

        // Soft drifting clouds
        val cloudColor = when (timeOfDay) {
            TimeOfDay.DAY -> Color.argb(185, 255, 255, 255)
            TimeOfDay.SUNSET -> Color.argb(135, 255, 212, 188)
            TimeOfDay.NIGHT -> Color.argb(55, 130, 155, 205)
        }
        fillPaint.color = cloudColor
        for (c in clouds) {
            val cx = c.xRatio * width
            val cy = c.yRatio * height
            val r = min(width, height) * 0.042f * c.scale
            canvas.drawCircle(cx, cy, r, fillPaint)
            canvas.drawCircle(cx - r * 0.85f, cy + r * 0.22f, r * 0.72f, fillPaint)
            canvas.drawCircle(cx + r * 0.85f, cy + r * 0.20f, r * 0.78f, fillPaint)
        }
    }

    private fun drawIslandSlab(canvas: Canvas, timeOfDay: TimeOfDay) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val n = CityState.GRID_SIZE
        val pad = 0.62f

        val topX = originX
        val topY = originY - (1f + pad * 0.6f) * tileHalfH
        val rightX = originX + (n - 1 + 1f + pad * 0.6f) * tileHalfW
        val rightY = originY + (n - 1) * tileHalfH
        val bottomX = originX
        val bottomY = originY + (n - 1) * 2f * tileHalfH + (1f + pad * 0.6f) * tileHalfH
        val leftX = originX - (n - 1 + 1f + pad * 0.6f) * tileHalfW
        val leftY = rightY

        val cliffDepth = tileHalfW * 1.15f

        // Soft floating drop shadow far beneath the island
        fillPaint.color = if (isNight) Color.argb(65, 4, 8, 22) else Color.argb(42, 42, 85, 120)
        canvas.drawOval(
            leftX + tileHalfW * 0.8f,
            bottomY + cliffDepth * 0.85f,
            rightX - tileHalfW * 0.8f,
            bottomY + cliffDepth * 1.65f,
            fillPaint
        )

        // Left dirt/stone cliff face
        path.reset()
        path.moveTo(leftX, leftY)
        path.lineTo(bottomX, bottomY)
        path.lineTo(bottomX, bottomY + cliffDepth)
        path.lineTo(leftX, leftY + cliffDepth * 0.78f)
        path.close()
        fillPaint.color = IsometricRenderer.tint(0xFF9C724D, isNight, isSunset)
        canvas.drawPath(path, fillPaint)

        // Right darker stone cliff face
        path.reset()
        path.moveTo(bottomX, bottomY)
        path.lineTo(rightX, rightY)
        path.lineTo(rightX, rightY + cliffDepth * 0.78f)
        path.lineTo(bottomX, bottomY + cliffDepth)
        path.close()
        fillPaint.color = IsometricRenderer.tint(0xFF7B573A, isNight, isSunset)
        canvas.drawPath(path, fillPaint)

        // Subtle rocky under-bevel strip
        path.reset()
        path.moveTo(leftX, leftY + tileHalfH * 0.28f)
        path.lineTo(bottomX, bottomY + tileHalfH * 0.28f)
        path.lineTo(rightX, rightY + tileHalfH * 0.28f)
        path.lineTo(rightX, rightY + cliffDepth * 0.78f)
        path.lineTo(bottomX, bottomY + cliffDepth)
        path.lineTo(leftX, leftY + cliffDepth * 0.78f)
        path.close()
        fillPaint.color = Color.argb(38, 30, 22, 18)
        canvas.drawPath(path, fillPaint)

        // Lush island turf surface
        path.reset()
        path.moveTo(topX, topY)
        path.lineTo(rightX, rightY)
        path.lineTo(bottomX, bottomY)
        path.lineTo(leftX, leftY)
        path.close()
        fillPaint.color = IsometricRenderer.tint(0xFF76B865, isNight, isSunset)
        canvas.drawPath(path, fillPaint)
    }

    private fun drawGridPlotsAndBuildings(canvas: Canvas, timeOfDay: TimeOfDay) {
        val isNight = timeOfDay == TimeOfDay.NIGHT
        val isSunset = timeOfDay == TimeOfDay.SUNSET
        val isBuildMode = pendingBuildType != null
        val pulse = 0.55f + 0.45f * sin(animTimeSec * 4.5f)

        // 1. Draw all grass plot tiles first
        for (r in 0 until CityState.GRID_SIZE) {
            for (c in 0 until CityState.GRID_SIZE) {
                val plot = cityState.getPlot(r, c) ?: continue
                val (cx, cy) = plotToIslandLocal(r, c)
                val checker = (r + c) % 2 == 0
                val grassColor = when {
                    plot.buildingType != null -> if (checker) 0xFFD9D2C4 else 0xFFD0C9BA
                    checker -> 0xFF8CC973
                    else -> 0xFF7FBE67
                }
                IsometricRenderer.drawIsoDiamond(
                    canvas, cx, cy, tileHalfW * 0.96f, tileHalfH * 0.96f,
                    IsometricRenderer.tint(grassColor, isNight, isSunset)
                )

                // Build-mode pulsing placement indicator on empty plots
                if (isBuildMode && plot.isEmpty) {
                    strokePaint.color = Color.argb((110 + pulse * 135).toInt(), 255, 224, 102)
                    strokePaint.strokeWidth = (tileHalfW * 0.065f).coerceAtLeast(2.2f)
                    drawDiamondOutline(canvas, cx, cy, tileHalfW * 0.88f, tileHalfH * 0.88f)
                }

                // Selected plot ring
                if (selectedPlotCoord == r to c) {
                    strokePaint.color = 0xFFFFD84D.toInt()
                    strokePaint.strokeWidth = (tileHalfW * 0.075f).coerceAtLeast(2.6f)
                    drawDiamondOutline(canvas, cx, cy, tileHalfW * 0.92f, tileHalfH * 0.92f)
                }
            }
        }

        // 2. Painter's order (back-to-front) for trees, buildings, and construction sites
        for (sum in 0..(CityState.GRID_SIZE - 1) * 2) {
            for (r in 0 until CityState.GRID_SIZE) {
                val c = sum - r
                if (c !in 0 until CityState.GRID_SIZE) continue
                val plot = cityState.getPlot(r, c) ?: continue
                val (cx, cy) = plotToIslandLocal(r, c)

                val bounce = bounceProgress[r * CityState.GRID_SIZE + c]
                val scaleY = if (bounce > 0f) 1f + sin(bounce * PI.toFloat()) * 0.14f else 1f
                val scaleX = if (bounce > 0f) 1f - sin(bounce * PI.toFloat()) * 0.06f else 1f

                if (plot.isEmpty) {
                    drawEmptyPlotDecor(canvas, plot, cx, cy, tileHalfW * 0.95f, isNight, isSunset, isBuildMode)
                } else {
                    canvas.save()
                    canvas.translate(cx, cy)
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
            // Subtle plus sign inviting tap-to-build
            strokePaint.color = Color.argb(190, 255, 250, 220)
            strokePaint.strokeWidth = (u * 0.06f).coerceAtLeast(2f)
            val s = u * 0.14f
            canvas.drawLine(cx - s, cy, cx + s, cy, strokePaint)
            canvas.drawLine(cx, cy - s * 0.6f, cx, cy + s * 0.6f, strokePaint)
            return
        }
        val seed = abs(plot.treeSeed) % 10
        if (seed < 4) {
            // Tiny cozy pine or round tree
            val sway = sin(animTimeSec * 1.4f + plot.treeSeed) * u * 0.015f
            val tx = cx + (if (seed % 2 == 0) -0.22f else 0.18f) * u
            val ty = cy + (if (seed < 2) -0.04f else 0.08f) * u
            fillPaint.color = IsometricRenderer.tint(0xFF6B4C35, isNight, isSunset)
            canvas.drawRect(tx - u * 0.03f, ty - u * 0.14f, tx + u * 0.03f, ty, fillPaint)
            fillPaint.color = IsometricRenderer.tint(if (seed % 2 == 0) 0xFF4F9A57 else 0xFF5FB05D, isNight, isSunset)
            canvas.drawCircle(tx + sway, ty - u * 0.22f, u * 0.13f, fillPaint)
        } else if (seed < 7) {
            // Little flower dots
            fillPaint.color = IsometricRenderer.tint(0xFFFFE57F, isNight, isSunset)
            canvas.drawCircle(cx - u * 0.18f, cy + u * 0.02f, u * 0.032f, fillPaint)
            fillPaint.color = IsometricRenderer.tint(0xFFFFB2C1, isNight, isSunset)
            canvas.drawCircle(cx + u * 0.14f, cy - u * 0.06f, u * 0.028f, fillPaint)
        }
    }

    private fun drawBuildingBadges(canvas: Canvas, plot: PlotState, cx: Float, cy: Float, isNight: Boolean) {
        val level = plot.level
        if (level <= 1 && CityEconomy.getAdjacencyUniqueTypes(cityState, plot) == 0) return

        val badgeText = "Lv$level"
        val r = tileHalfW * 0.19f
        val bx = cx + tileHalfW * 0.44f
        val by = cy - tileHalfH * 0.55f

        fillPaint.color = if (level >= 5) 0xFFD99A26.toInt() else if (isNight) 0xFF283A5E.toInt() else 0xCC1E2C3A.toInt()
        canvas.drawRoundRect(bx - r * 1.35f, by - r * 0.72f, bx + r * 1.35f, by + r * 0.72f, r, r, fillPaint)

        badgePaint.color = Color.WHITE
        badgePaint.textSize = (tileHalfW * 0.21f).coerceAtLeast(10f)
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
        textPaint.textSize = (tileHalfW * 0.34f).coerceAtLeast(18f)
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
