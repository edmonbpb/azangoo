package com.azangoo.adhan.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.azangoo.adhan.core.Prayer
import kotlin.math.PI
import kotlin.math.sin

/** Smooth circular progress ring for Mihrab and Resonance Adhan playback styles. */
class AdhanCircularProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var progress: Int = 320
        set(value) {
            field = value.coerceIn(0, 1000)
            invalidate()
        }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(5f)
        color = 0x22FFFFFF
    }

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(5f)
        strokeCap = Paint.Cap.ROUND
        color = 0xFFD9B45C.toInt()
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x33000000
    }

    private val bounds = RectF()
    private var fillCenter = true

    fun configure(trackColor: Int, arcColor: Int, strokeDp: Float = 5f, fillInside: Boolean = true) {
        trackPaint.color = trackColor
        arcPaint.color = arcColor
        val sw = dp(strokeDp)
        trackPaint.strokeWidth = sw
        arcPaint.strokeWidth = sw
        fillCenter = fillInside
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val sw = arcPaint.strokeWidth
        val half = sw / 2f + dp(2f)
        bounds.set(half, half, width - half, height - half)
        if (fillCenter) {
            canvas.drawOval(bounds, fillPaint)
        }
        canvas.drawOval(bounds, trackPaint)
        val sweep = (progress / 1000f) * 360f
        canvas.drawArc(bounds, -90f, sweep, false, arcPaint)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}

/** Gentle 6-bar animated acoustic equalizer for active Adhan playback. */
class AdhanEqualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFE9C874.toInt()
    }

    private val phaseOffsets = floatArrayOf(0f, 0.9f, 1.8f, 0.5f, 1.4f, 2.2f)
    private var animPhase = 0f
    private var animating = true
    private val rect = RectF()

    private val animator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
        duration = 1200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            animPhase = it.animatedValue as Float
            invalidate()
        }
    }

    fun setBarColor(color: Int) {
        barPaint.color = color
        invalidate()
    }

    fun setAnimating(active: Boolean) {
        animating = active
        if (active && isAttachedToWindow) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animating && !animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val count = phaseOffsets.size
        val gap = dp(3f)
        val barW = ((width - gap * (count - 1)) / count).coerceAtLeast(dp(2.5f))
        val totalW = count * barW + (count - 1) * gap
        val startX = (width - totalW) / 2f
        val radius = barW / 2f

        for (i in 0 until count) {
            val frac = if (animating) {
                0.32f + 0.68f * ((sin((animPhase + phaseOffsets[i]).toDouble()).toFloat() + 1f) * 0.5f)
            } else {
                0.35f + 0.15f * (i % 3)
            }
            val barH = (height * frac).coerceAtLeast(barW)
            val left = startX + i * (barW + gap)
            rect.set(left, height - barH, left + barW, height.toFloat())
            canvas.drawRoundRect(rect, radius, radius, barPaint)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}

/** Concentric breathing ripple rings for the Acoustic Resonance Adhan theme. */
class AdhanResonanceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        color = 0xFF5EEAD4.toInt()
    }

    private var phase = 0f
    private var animating = true

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    fun setAnimating(active: Boolean) {
        animating = active
        if (active && isAttachedToWindow) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animating && !animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val minR = (minOf(width, height) * 0.29f)
        val maxR = (minOf(width, height) * 0.48f)
        for (i in 0 until 3) {
            val t = (phase + i / 3f) % 1f
            val r = minR + (maxR - minR) * t
            paint.alpha = ((1f - t) * 165f).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx, cy, r, paint)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}

/** Dynamic prayer-time sky backdrop with ecliptic sun/moon orb, twilight stars, and horizon hills. */
class AdhanSkyHorizonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var prayer: Prayer = Prayer.MAGHRIB
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
        color = 0x3DFFFFFF
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val orbGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hillPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x570A0C18 }
    private val hillPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x94080A12.toInt() }
    private val path = Path()

    private var cachedW = 0
    private var cachedH = 0

    fun setPrayer(target: Prayer) {
        if (prayer == target) return
        prayer = target
        cachedW = 0
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val colors = when (prayer) {
            Prayer.FAJR -> intArrayOf(0xFF0D1636.toInt(), 0xFF282457.toInt(), 0xFF773A5E.toInt(), 0xFF1D152A.toInt())
            Prayer.SUNRISE, Prayer.DHUHR -> intArrayOf(0xFF0F4C75.toInt(), 0xFF1B6CA8.toInt(), 0xFF3CAEA3.toInt(), 0xFF0C2C3C.toInt())
            Prayer.ASR -> intArrayOf(0xFF1B3B5A.toInt(), 0xFF4B5D67.toInt(), 0xFFC57B3B.toInt(), 0xFF241914.toInt())
            Prayer.MAGHRIB -> intArrayOf(0xFF161233.toInt(), 0xFF4E2257.toInt(), 0xFFB94646.toInt(), 0xFF20101E.toInt())
            Prayer.ISHA -> intArrayOf(0xFF050919.toInt(), 0xFF0D1B38.toInt(), 0xFF162E4D.toInt(), 0xFF070C18.toInt())
        }
        if (cachedW != width || cachedH != height) {
            cachedW = width
            cachedH = height
            bgPaint.shader = LinearGradient(
                0f, 0f, 0f, h,
                colors,
                floatArrayOf(0f, 0.45f, 0.8f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val starAlpha = when (prayer) {
            Prayer.ISHA -> 220
            Prayer.FAJR -> 195
            Prayer.MAGHRIB -> 125
            else -> 0
        }
        if (starAlpha > 0) {
            starPaint.alpha = starAlpha
            val stars = floatArrayOf(0.15f, 0.13f, 0.34f, 0.09f, 0.78f, 0.14f, 0.89f, 0.2f, 0.23f, 0.25f)
            for (i in stars.indices step 2) {
                canvas.drawCircle(w * stars[i], h * stars[i + 1], dp(1.4f), starPaint)
            }
        }

        val baseLine = h * 0.48f
        val peakY = h * 0.28f
        path.reset()
        path.moveTo(w * 0.08f, baseLine)
        path.quadTo(w * 0.5f, peakY, w * 0.92f, baseLine)
        canvas.drawPath(path, arcPaint)

        val t = when (prayer) {
            Prayer.FAJR -> 0.14f
            Prayer.SUNRISE -> 0.25f
            Prayer.DHUHR -> 0.5f
            Prayer.ASR -> 0.74f
            Prayer.MAGHRIB -> 0.87f
            Prayer.ISHA -> 0.34f
        }
        val inv = 1f - t
        val orbX = inv * inv * (w * 0.08f) + 2f * inv * t * (w * 0.5f) + t * t * (w * 0.92f)
        val orbY = inv * inv * baseLine + 2f * inv * t * peakY + t * t * baseLine
        val orbColor = when (prayer) {
            Prayer.FAJR -> 0xFFE8EEFC.toInt()
            Prayer.SUNRISE, Prayer.DHUHR -> 0xFFFFF4B8.toInt()
            Prayer.ASR -> 0xFFFFD17A.toInt()
            Prayer.MAGHRIB -> 0xFFFF9B6A.toInt()
            Prayer.ISHA -> 0xFFDBEAFE.toInt()
        }
        orbGlowPaint.color = (orbColor and 0x00FFFFFF) or 0x3D000000
        orbPaint.color = orbColor
        canvas.drawCircle(orbX, orbY, dp(30f), orbGlowPaint)
        canvas.drawCircle(orbX, orbY, dp(13f), orbPaint)

        path.reset()
        path.moveTo(0f, h * 0.62f)
        path.quadTo(w * 0.25f, h * 0.54f, w * 0.5f, h * 0.60f)
        path.quadTo(w * 0.78f, h * 0.66f, w, h * 0.58f)
        path.lineTo(w, h)
        path.lineTo(0f, h)
        path.close()
        canvas.drawPath(path, hillPaint1)

        path.reset()
        path.moveTo(0f, h * 0.69f)
        path.quadTo(w * 0.35f, h * 0.62f, w * 0.68f, h * 0.68f)
        path.quadTo(w * 0.85f, h * 0.71f, w, h * 0.65f)
        path.lineTo(w, h)
        path.lineTo(0f, h)
        path.close()
        canvas.drawPath(path, hillPaint2)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
