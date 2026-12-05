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

/**
 * A compass rose with a needle, plus an optional "you are facing it" highlight.
 *
 * The needle angle is set from outside: this view holds no opinion about sensors, so the same rose
 * serves the live compass, the fixed-bearing fallback and any future preview. The cardinal letters
 * are read from string resources rather than written as N/E/S/W in code, because a Persian reader
 * should not have to translate a compass to use it.
 *
 * The dial is themed per skin through the azQibla* attributes, with the legacy ring/gold colours
 * as fallbacks.
 */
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
    private val tailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val alignedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cardinalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        // scaledDensity, not density: the letters must follow the app's text-size step, which rides
        // the configuration's fontScale, while the rose's dp geometry stays put.
        textSize = 14f * resources.displayMetrics.scaledDensity
    }
    private val markerLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11f * resources.displayMetrics.scaledDensity
        isFakeBoldText = true
    }
    private val markerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val markerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    /** Short label drawn next to the Qibla marker on the dial. */
    private val qiblaLabel: String by lazy { context.getString(R.string.qibla_marker) }
    private val bounds = RectF()
    private var bearing = 0f
    private var roseRotation = 0f
    private var hasHeading = false
    private var aligned = false

    /** Cardinal letters, north first, read once from resources. */
    private val cardinals: Array<String> by lazy {
        arrayOf(
            context.getString(R.string.compass_north),
            context.getString(R.string.compass_east),
            context.getString(R.string.compass_south),
            context.getString(R.string.compass_west)
        )
    }

    /**
     * Draws the rose for a phone that is facing [deviceHeading] and a Qibla at [qiblaBearing],
     * both in degrees clockwise from true north.
     *
     * The whole rose is turned by -[deviceHeading], not just the needle: with only the needle
     * moving, the letter N would sit at the top of the screen no matter which way the user turned,
     * and the dial would be readable only by someone who already knew where north was. Turning the
     * rose keeps the letters honest, and the needle - drawn at the Qibla bearing inside that turned
     * frame - still ends up at `qiblaBearing - deviceHeading` on the glass.
     *
     * A device with no compass passes 0 for the heading, which leaves the rose upright as a fixed
     * reference and puts the needle at the bearing. That is the fallback picture, deliberately the
     * same code path.
     */
    fun setOrientation(qiblaBearing: Float, deviceHeading: Float = Float.NaN) {
        val needle = wrap(qiblaBearing)
        val live = !deviceHeading.isNaN() && !deviceHeading.isInfinite()
        val rose = if (live) wrap(-deviceHeading) else 0f
        if (bearing != needle || roseRotation != rose || hasHeading != live) {
            bearing = needle
            roseRotation = rose
            hasHeading = live
            invalidate()
        }
    }

    private fun wrap(value: Float): Float =
        if (value.isNaN() || value.isInfinite()) 0f else ((value % 360f) + 360f) % 360f

    /** Colours the needle as "facing the Qibla" when true; the caller decides from the heading. */
    fun setAligned(value: Boolean) {
        if (aligned != value) {
            aligned = value
            invalidate()
        }
    }

    private fun ensurePaintColors() {
        if (paintsReady) return
        fun themedColor(attribute: Int, fallback: Int): Int {
            val value = TypedValue()
            return if (context.theme.resolveAttribute(attribute, value, true)) value.data else fallback
        }
        // resolveAttribute through the helper, not obtainStyledAttributes(intArrayOf(...)): that
        // overload takes a styleable, and lint's ResourceType flags a bare R.attr array here.
        val ring = themedColor(R.attr.azStrokeEdge, 0)
        // colorAccent is an AppCompat attribute, not a module one; nonTransitiveRClass means the
        // framework's own R must be named explicitly.
        val gold = themedColor(androidx.appcompat.R.attr.colorAccent, ring)
        val plate = themedColor(R.attr.azQiblaPlate, 0)
        val dial = themedColor(R.attr.azQiblaDial, ring)
        val needle = themedColor(R.attr.azQiblaNeedle, gold)
        val alignedColor = themedColor(R.attr.azQiblaAligned, needle)
        ringPaint.color = dial
        tickPaint.color = dial
        cardinalPaint.color = dial
        needlePaint.color = needle
        tailPaint.color = dial
        centerPaint.color = needle
        alignedPaint.color = alignedColor
        platePaint.color = plate
        markerDotPaint.color = needle
        markerRingPaint.color = dial
        markerLabelPaint.color = needle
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
        // The inner plate sits behind the rose; a transparent (alpha 0) resolution leaves it out.
        if (platePaint.alpha > 0) {
            canvas.drawCircle(cx, cy, radius - 6f * density, platePaint)
        }
        canvas.drawCircle(cx, cy, radius, ringPaint)

        canvas.save()
        canvas.rotate(roseRotation, cx, cy)
        for (index in 0..7) {
            val angle = Math.toRadians(index * 45.0 - 90.0)
            val major = (index % 2 == 0)
            val inner = if (major) radius - 12f * density else radius - 7f * density
            val outer = radius - 2f * density
            val x1 = cx + kotlin.math.cos(angle).toFloat() * inner
            val y1 = cy + kotlin.math.sin(angle).toFloat() * inner
            val x2 = cx + kotlin.math.cos(angle).toFloat() * outer
            val y2 = cy + kotlin.math.sin(angle).toFloat() * outer
            canvas.drawLine(x1, y1, x2, y2, tickPaint)
            if (major) {
                val labelRadius = radius - 24f * density
                val labelX = cx + kotlin.math.cos(angle).toFloat() * labelRadius
                val labelY = cy + kotlin.math.sin(angle).toFloat() * labelRadius -
                    (cardinalPaint.ascent() + cardinalPaint.descent()) / 2f
                canvas.drawText(cardinals[index / 2], labelX, labelY, cardinalPaint)
            }
        }
        canvas.restore()

        // Live compass: needle points to the top of the device (12 o'clock) while the rose rotates.
        // Static bearing fallback (no live heading): rose stays upright and needle points to Qibla.
        val activeNeedlePaint = if (aligned) alignedPaint else needlePaint
        if (hasHeading) {
            canvas.drawLine(cx, cy, cx, cy - radius * 0.66f, activeNeedlePaint)
            canvas.drawLine(cx, cy, cx, cy + radius * 0.22f, tailPaint)
        } else {
            canvas.save()
            canvas.rotate(bearing, cx, cy)
            canvas.drawLine(cx, cy, cx, cy - radius * 0.66f, activeNeedlePaint)
            canvas.drawLine(cx, cy, cx, cy + radius * 0.22f, tailPaint)
            canvas.restore()
        }

        // A distinct "Qibla point" on the dial: a filled marker on the ring at the Qibla bearing,
        // with an upright label placed inside the cardinal letters so it never overlaps N/E/S/W
        // or renders upside down.
        markerDotPaint.color = if (aligned) alignedPaint.color else needlePaint.color
        val markerAngle = Math.toRadians((roseRotation + bearing).toDouble() - 90.0)
        val markerCos = kotlin.math.cos(markerAngle).toFloat()
        val markerSin = kotlin.math.sin(markerAngle).toFloat()
        val markerRadius = radius - 4f * density
        val mx = cx + markerCos * markerRadius
        val my = cy + markerSin * markerRadius
        canvas.drawCircle(mx, my, 8f * density, markerDotPaint)
        canvas.drawCircle(mx, my, 8f * density, markerRingPaint)
        val qiblaLabelRadius = radius - 42f * density
        val lx = cx + markerCos * qiblaLabelRadius
        val ly = cy + markerSin * qiblaLabelRadius -
            (markerLabelPaint.ascent() + markerLabelPaint.descent()) / 2f
        canvas.drawText(qiblaLabel, lx, ly, markerLabelPaint)

        canvas.drawCircle(cx, cy, 6f * density, centerPaint)
        if (aligned) {
            canvas.drawCircle(cx, cy, radius * 0.9f, alignedPaint)
        }
    }
}
