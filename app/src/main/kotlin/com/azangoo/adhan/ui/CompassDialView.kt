package com.azangoo.adhan.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.azangoo.adhan.R
import kotlin.math.min

class CompassDialView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private var paintsReady = false
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cardinalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 14f * density
    }
    private val bounds = RectF()
    private var bearing = 0f

    fun setBearing(value: Float) {
        val normalized = if (value.isNaN() || value.isInfinite()) 0f else ((value % 360f) + 360f) % 360f
        if (bearing != normalized) {
            bearing = normalized
            invalidate()
        }
    }

    private fun ensurePaintColors() {
        if (paintsReady) return
        fun themedColor(attribute: Int, fallback: Int): Int {
            val value = TypedValue()
            return if (context.theme.resolveAttribute(attribute, value, true)) value.data else fallback
        }
        val edge = context.obtainStyledAttributes(intArrayOf(R.attr.azStrokeEdge))
        val ring = edge.getColor(0, 0)
        edge.recycle()
        // colorAccent is an AppCompat attribute, not a module one; nonTransitiveRClass means the
        // framework's own R must be named explicitly.
        val gold = themedColor(androidx.appcompat.R.attr.colorAccent, ring)
        ringPaint.color = ring
        tickPaint.color = ring
        cardinalPaint.color = ring
        needlePaint.color = gold
        centerPaint.color = gold
        paintsReady = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ensurePaintColors()
        val radius = min(width, height) / 2f - 12f * density
        if (radius <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        bounds.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawCircle(cx, cy, radius, ringPaint)

        val labels = arrayOf("N", "E", "S", "W")
        for (index in 0..3) {
            val angle = Math.toRadians(index * 90.0 - 90.0)
            val inner = radius - 10f * density
            val outer = radius - 2f * density
            val x1 = cx + kotlin.math.cos(angle).toFloat() * inner
            val y1 = cy + kotlin.math.sin(angle).toFloat() * inner
            val x2 = cx + kotlin.math.cos(angle).toFloat() * outer
            val y2 = cy + kotlin.math.sin(angle).toFloat() * outer
            canvas.drawLine(x1, y1, x2, y2, tickPaint)
            val labelRadius = radius - 24f * density
            val labelX = cx + kotlin.math.cos(angle).toFloat() * labelRadius
            val labelY = cy + kotlin.math.sin(angle).toFloat() * labelRadius -
                (cardinalPaint.ascent() + cardinalPaint.descent()) / 2f
            canvas.drawText(labels[index], labelX, labelY, cardinalPaint)
        }

        canvas.save()
        canvas.rotate(bearing, cx, cy)
        canvas.drawLine(cx, cy, cx, cy - radius * 0.66f, needlePaint)
        canvas.restore()
        canvas.drawCircle(cx, cy, 6f * density, centerPaint)
    }
}
