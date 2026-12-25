package com.skylinebuilder.game.ui

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import com.skylinebuilder.game.model.BuildingType

class BuildingIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var buildingType: BuildingType = BuildingType.COTTAGE
        set(value) {
            field = value
            invalidate()
        }

    var isLocked: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        IsometricRenderer.drawPreviewIcon(canvas, width, height, buildingType, isLocked)
    }
}
