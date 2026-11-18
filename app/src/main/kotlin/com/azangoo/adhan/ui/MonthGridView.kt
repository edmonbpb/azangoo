package com.azangoo.adhan.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import com.azangoo.adhan.R
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.PersianCalendarText
import com.azangoo.adhan.data.SettingsStore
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
 */
class MonthGridView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    /** Day of the month (1-based) that was tapped. */
    var onDayClick: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    // Text sizes track scaledDensity, not density: the drawn grid must follow the app's own
    // text-size step, which rides the configuration's fontScale, while dp geometry stays put.
    private val scaledDensity = resources.displayMetrics.scaledDensity
    private val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val currentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val holidayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cell = RectF()

    private var year = 1405
    private var month = 1
    private var today = 0
    private var selected = 0
    private var holidays: Set<Int> = emptySet()

    /** The digit colour inside today's filled circle, which is a `colorPrimary` fill. */
    private var todayInk: Int = 0xFFFFFFFF.toInt()
    private var digits: (Int) -> String = { it.toString() }
    private var firstCell = 0
    private var monthLength = 31

    init {
        val typed = TypedValue()
        val resolved = context.theme.resolveAttribute(androidx.appcompat.R.attr.colorPrimary, typed, true)
        val accent = if (resolved) typed.data else 0xFF2E7D6F.toInt()
        dayPaint.color = context.resolveColor(android.R.attr.textColorPrimary, 0xFF202020.toInt())
        headerPaint.color = context.resolveColor(android.R.attr.textColorSecondary, 0xFF606060.toInt())
        currentPaint.color = accent
        holidayPaint.color = accent
        holidayPaint.strokeWidth = 1.5f * density
        selectedPaint.color = accent
        selectedPaint.strokeWidth = 2f * density
        // The digit inside today's filled circle sits on colorPrimary, so it needs the style's own
        // "text on primary" token rather than textColorPrimaryInverse: none of the eight style
        // themes sets the inverse attribute, so that always fell back to white, which on a light
        // accent (maximal gold, liquid cyan) measured 2.4:1. The token below is measured >= 4.5:1
        // against colorPrimary in every style and both modes.
        todayInk = context.resolveColor(R.attr.azTextOnPrimary, 0xFFFFFFFF.toInt())
        // The drawn digits carry the chosen typeface the same way themed TextViews do; "default"
        // leaves both paints on the device font.
        Fonts.typeface(context, SettingsStore.get(context).fontFamily)?.let {
            dayPaint.typeface = it
            headerPaint.typeface = it
        }
    }

    fun show(firstDay: JalaliDate, todayOfMonth: Int, selectedDay: Int, holidayDays: Set<Int>, format: (Int) -> String) {
        year = firstDay.year
        month = firstDay.month
        today = todayOfMonth
        selected = selectedDay
        holidays = holidayDays
        digits = format
        monthLength = JalaliDate.lengthOfMonth(year, month)
        // Saturday-first column for day 1.
        firstCell = PersianCalendarText.firstColumn(year, month)
        // The row count changes between months (a 31-day month starting on Friday needs six rows),
        // so the height has to be measured again, not just redrawn.
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Measured width comes from the spec: `width` is still 0 during the first pass, which would
        // collapse the whole grid to zero height.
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
            // Mirrored, to match the header above.
            val column = 6 - (index % 7)
            val left = column * cw + padding
            val top = ch * (row + 1) + padding
            val right = (column + 1) * cw - padding
            val bottom = ch * (row + 2) - padding
            cell.set(left, top, right, bottom)

            if (day == today) {
                canvas.drawCircle(cell.centerX(), cell.centerY(), min(cell.width(), cell.height()) / 2.2f, currentPaint)
                dayPaint.color = todayInk
            } else {
                dayPaint.color = context.resolveColor(android.R.attr.textColorPrimary, 0xFF202020.toInt())
            }
            if (day != today && holidays.contains(day)) {
                canvas.drawCircle(cell.centerX(), cell.centerY(), min(cell.width(), cell.height()) / 2.2f, holidayPaint)
            }
            if (day == selected && day != today) {
                canvas.drawCircle(cell.centerX(), cell.centerY(), min(cell.width(), cell.height()) / 2.2f, selectedPaint)
            }
            val baseline = cell.centerY() - (dayPaint.descent() + dayPaint.ascent()) / 2f
            canvas.drawText(digits(day), cell.centerX(), baseline, dayPaint)
        }
    }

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
