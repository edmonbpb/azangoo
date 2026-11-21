package com.azangoo.adhan.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.R as AppCompatR
import com.azangoo.adhan.R
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.PersianCalendarText
import kotlin.math.min

/**
 * One Jalali month as a 7x6 grid, drawn on a single canvas.
 *
 * One View rather than 42 TextViews on purpose: this card lives on the first screen of a build
 * aimed at 1 GB Android Go phones, where every extra view is permanent memory for a grid that only
 * changes when the month flips. Touching a cell reports its day number; the owner decides what to
 * show for it.
 *
 * Nothing here reads a locale or a resource for the digits: [digits] is handed in, so the grid
 * cannot drift from the digits the rest of the screen uses.
 *
 * The grid is drawn in the effective locale's script, not translated as a text block: [digits]
 * reshapes the numbers and the weekday header follows the locale the user picked, so a Persian
 * locale renders a fully Persian calendar instead of a Latin one with translated captions.
 */
class MonthGridView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    /** Reports the day of the month (1-based) that was touched. */
    var onDayClick: ((Int) -> Unit)? = null

    private var monthLength = 31
    private var firstCell = 0
    private var today = 0
    private var selected = 0
    private var holidays = emptySet<Int>()
    private var eventDays = emptySet<Int>()
    private var digits: (Int) -> String = { it.toString() }

    private val density = resources.displayMetrics.density
    private val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val currentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val holidayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val eventPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cell = RectF()
    private var todayInk = 0xFFFFFFFF.toInt()

    init {
        val accent = context.resolveColor(AppCompatR.attr.colorPrimary, 0xFF0E6E63.toInt())
        dayPaint.color = context.resolveColor(android.R.attr.textColorPrimary, 0xFF202020.toInt())
        headerPaint.color = context.resolveColor(android.R.attr.textColorSecondary, 0xFF606060.toInt())
        currentPaint.color = accent
        // Holidays must always render red, regardless of the selected theme/skin, so their meaning
        // is unmistakable even when the app accent would otherwise blend in or conflict.
        holidayPaint.color = 0xFFE53935.toInt()
        holidayPaint.strokeWidth = 1.5f * density
        selectedPaint.color = accent
        selectedPaint.strokeWidth = 2f * density
        // The dot marks an occasion, so it uses the same gold accent the occasion rows below the grid use.
        eventPaint.color = context.resolveColor(AppCompatR.attr.colorAccent, 0xFFC8A24A.toInt())
        // The digit inside today's/selected's circle sits on colorPrimary; use azTextOnTeal,
        // the style's measured "text on teal/accent" token, which stays readable across skins.
        todayInk = context.resolveColor(R.attr.azTextOnTeal, 0xFFF2EFE6.toInt())
    }

    /** Populates the grid for [month]; [selectedDay] and [todayOfMonth] are 1-based or 0 for none. */
    fun show(
        month: JalaliDate,
        todayOfMonth: Int,
        selectedDay: Int,
        holidayDays: Set<Int>,
        eventDays: Set<Int> = emptySet(),
        format: (Int) -> String
    ) {
        firstCell = PersianCalendarText.firstColumn(month.year, month.month)
        monthLength = JalaliDate.lengthOfMonth(month.year, month.month)
        today = todayOfMonth
        selected = selectedDay
        holidays = holidayDays
        this.eventDays = eventDays
        digits = format
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val measuredWidth = MeasureSpec.getSize(widthMeasureSpec)
        val rows = PersianCalendarText.rowsNeeded(firstCell, monthLength)
        setMeasuredDimension(measuredWidth, (rows * cellHeight(measuredWidth)).toInt())
    }

    private fun cellHeight(measuredWidth: Int): Float =
        min(44f * density, measuredWidth / 7f * 1.05f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cw = width / 7f
        val ch = cellHeight(width)
        headerPaint.textSize = 11f * scaledDensity
        dayPaint.textSize = 14f * scaledDensity

        // Persian reads right to left, so Saturday is drawn in the rightmost cell and the week
        // runs leftwards. A left-to-right grid would put day 1 of a month under the wrong weekday
        // letter - the calendar would be off by up to six days and look perfectly normal.
        val weekdays = resources.getStringArray(R.array.weekday_short)
        for (column in 0 until 7) {
            val label = if (weekdays.size == 7) weekdays[column] else ""
            val slot = 6 - column
            canvas.drawText(label, slot * cw + cw / 2f, ch * 0.72f, headerPaint)
        }

        val padding = 2f * density
        for (day in 1..monthLength) {
            val index = firstCell + day - 1
            val row = index / 7
            val column = 6 - (index % 7)
            val left = column * cw + padding
            val top = ch * (row + 1) + padding
            val right = (column + 1) * cw - padding
            val bottom = ch * (row + 2) - padding
            cell.set(left, top, right, bottom)

            val isToday = day == today
            val isSelected = day == selected
            val radius = min(cell.width(), cell.height()) / 2.2f

            if (isToday || isSelected) {
                val bg = if (isSelected) selectedPaint else currentPaint
                canvas.drawCircle(cell.centerX(), cell.centerY(), radius, bg)
                val tp = Paint(dayPaint).apply {
                    color = todayInk
                    isFakeBoldText = isSelected
                }
                val baseline = cell.centerY() - (tp.descent() + tp.ascent()) / 2f
                canvas.drawText(digits(day), cell.centerX(), baseline, tp)
            } else if (holidays.contains(day)) {
                // Official day off: an always-red ring and red digits (theme-independent), so the day
                // reads as a holiday without fighting the today/selected fills.
                canvas.drawCircle(cell.centerX(), cell.centerY(), radius, holidayPaint)
                val tp = Paint(dayPaint).apply { color = 0xFFE53935.toInt() }
                val baseline = cell.centerY() - (tp.descent() + tp.ascent()) / 2f
                canvas.drawText(digits(day), cell.centerX(), baseline, tp)
            } else {
                val baseline = cell.centerY() - (dayPaint.descent() + dayPaint.ascent()) / 2f
                canvas.drawText(digits(day), cell.centerX(), baseline, dayPaint)
            }

            if (eventDays.contains(day) && !isToday && !isSelected) {
                val dotY = cell.bottom - 4.5f * density
                canvas.drawCircle(cell.centerX(), dotY, 1.8f * density, eventPaint)
            }
        }
    }

    private val scaledDensity: Float
        get() = resources.configuration.fontScale * density

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        val cw = width / 7f
        val ch = cellHeight(width)
        // The reverse of the mirror used in onDraw: the rightmost cell is column 0.
        val column = 6 - (event.x / cw).toInt()
        val row = (event.y / ch).toInt() - 1
        if (row < 0 || column !in 0..6) return true
        val day = row * 7 + column - firstCell + 1
        if (day in 1..monthLength) {
            selected = day
            // A drawn-only grid is invisible to a screen reader and to a UI dump, so the selected
            // day is published as the view's description. That is also how this was verified on a
            // phone: the text dump named the day that had been tapped.
            contentDescription = digits(day)
            invalidate()
            onDayClick?.invoke(day)
        }
        return true
    }

    private fun Context.resolveColor(attr: Int, fallback: Int): Int {
        val value = TypedValue()
        return if (theme.resolveAttribute(attr, value, true)) value.data else fallback
    }
}
