package com.azangoo.adhan.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.azangoo.adhan.R
import kotlin.math.min

class ArcGaugeView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val arcBounds = RectF()
    private var trackColor = 0
    private var valueColor = 0
    private var progressValue = 0f

    fun setProgress(value: Float) {
        val safeValue = if (value.isNaN()) 0f else value.coerceIn(0f, 1f)
        if (progressValue != safeValue) {
            progressValue = safeValue
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val attrs = context.obtainStyledAttributes(intArrayOf(R.attr.azStrokeEdge))
        trackColor = attrs.getColor(0, 0)
        attrs.recycle()
        val primary = android.util.TypedValue()
        // colorPrimary is declared by AppCompat, not by this module; with nonTransitiveRClass on,
        // the attribute has to be named through the library's own R class.
        context.theme.resolveAttribute(androidx.appcompat.R.attr.colorPrimary, primary, true)
        valueColor = primary.data
        trackPaint.color = trackColor
        valuePaint.color = valueColor
        dotPaint.color = valueColor
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val preferred = (120f * density).toInt()
        val height = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec)
            MeasureSpec.AT_MOST -> min(preferred, MeasureSpec.getSize(heightMeasureSpec))
            else -> preferred
        }
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            height
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val horizontalInset = 12f * density
        val radius = min((width - horizontalInset * 2f) / 2f, 48f * density)
        if (radius <= 0f) return
        val centerX = width / 2f
        val centerY = 8f * density + radius
        arcBounds.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
        canvas.drawArc(arcBounds, 180f, 180f, false, trackPaint)
        canvas.drawArc(arcBounds, 180f, 180f * progressValue, false, valuePaint)
        val angle = Math.toRadians((180f + 180f * progressValue).toDouble())
        val dotX = centerX + radius * kotlin.math.cos(angle).toFloat()
        val dotY = centerY + radius * kotlin.math.sin(angle).toFloat()
        canvas.drawCircle(dotX, dotY, 6f * density, dotPaint)
    }
}
