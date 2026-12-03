package com.example.myexpenses

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class PieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    data class Slice(val label: String, val value: Double, val color: Int)

    private var slices: List<Slice> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111827")
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6B7280")
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    fun setData(newSlices: List<Slice>) {
        slices = newSlices.filter { it.value > 0.0 }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val size = minOf(width, height).toFloat()
        val padding = size * 0.08f
        val left = (width - size) / 2f + padding
        val top = (height - size) / 2f + padding
        val right = left + size - 2 * padding
        val bottom = top + size - 2 * padding
        rect.set(left, top, right, bottom)

        val total = slices.sumOf { it.value }
        val centerX = width / 2f
        val centerY = height / 2f

        if (total <= 0.0 || slices.isEmpty()) {
            paint.color = Color.parseColor("#E5E7EB")
            canvas.drawArc(rect, 0f, 360f, true, paint)
            canvas.drawCircle(centerX, centerY, (size - 2 * padding) * 0.30f, holePaint)
            textPaint.textSize = size * 0.075f
            canvas.drawText("No Data", centerX, centerY + textPaint.textSize / 3f, textPaint)
            return
        }

        var startAngle = -90f
        for (slice in slices) {
            val sweepAngle = ((slice.value / total) * 360.0).toFloat()
            paint.color = slice.color
            canvas.drawArc(rect, startAngle, sweepAngle, true, paint)
            startAngle += sweepAngle
        }

        // Donut hole in the center
        val holeRadius = (size - 2 * padding) * 0.30f
        canvas.drawCircle(centerX, centerY, holeRadius, holePaint)

        // Center text
        subTextPaint.textSize = size * 0.055f
        textPaint.textSize = size * 0.07f
        canvas.drawText("TOTAL SPENT", centerX, centerY - size * 0.02f, subTextPaint)
        canvas.drawText("Ksh ${String.format(java.util.Locale.US, "%,.0f", total)}", centerX, centerY + size * 0.06f, textPaint)
    }
}