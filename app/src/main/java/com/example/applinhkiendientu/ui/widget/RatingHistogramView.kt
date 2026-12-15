@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import java.util.Locale
import kotlin.math.max

/**
 * Biểu đồ Phân bố Sao Đánh giá chuẩn Lucian UX/UI Prompt #446:
 * - Cột trái: Điểm trung bình khổ lớn (vd: 4.9), dải 5 ngôi sao vàng & tổng lượt đánh giá.
 * - Cột phải: 5 thanh ngang từ 5★ xuống 1★ có hiệu ứng chạy mượt mà theo tỷ lệ %.
 */
class RatingHistogramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var avgScore: Double = 4.9
    private var totalReviews: Int = 18
    private var distribution: IntArray = intArrayOf(15, 2, 1, 0, 0) // [5*, 4*, 3*, 2*, 1*]
    private var animProgress: Float = 1f

    private val isNight: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barRect = RectF()

    fun setRatingData(average: Double, count: Int, dist5To1: IntArray, animate: Boolean = true) {
        avgScore = average.coerceIn(0.0, 5.0)
        totalReviews = max(0, count)
        distribution = if (dist5To1.size >= 5) dist5To1.copyOf(5) else intArrayOf(15, 2, 1, 0, 0)

        if (animate) {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 680L
                interpolator = DecelerateInterpolator(1.7f)
                addUpdateListener { va ->
                    animProgress = va.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            animProgress = 1f
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        val desiredH = (118 * d).toInt()
        val w = resolveSize((320 * d).toInt(), widthMeasureSpec)
        val h = resolveSize(desiredH, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val inkColor = if (isNight) Color.parseColor("#F4F0E8") else Color.parseColor("#16151B")
        val subColor = if (isNight) Color.parseColor("#A5A1B2") else Color.parseColor("#676370")
        val trackColor = if (isNight) Color.parseColor("#252634") else Color.parseColor("#EAE7E1")
        val accentColor = if (isNight) Color.parseColor("#B7A4FF") else Color.parseColor("#6A57F2")
        val starGold = Color.parseColor("#F59E0B")

        // ----- Cột trái: Điểm số lớn + 5 sao + Tổng đánh giá -----
        val leftColWidth = 96f * d
        scorePaint.color = inkColor
        scorePaint.textSize = 34f * d
        val shownScore = avgScore * animProgress
        val scoreStr = String.format(Locale.US, "%.1f", shownScore)
        val scoreW = scorePaint.measureText(scoreStr)
        canvas.drawText(scoreStr, (leftColWidth - scoreW) / 2f, 44f * d, scorePaint)

        starPaint.color = starGold
        starPaint.textSize = 13.5f * d
        val starsStr = "★★★★★"
        val starsW = starPaint.measureText(starsStr)
        canvas.drawText(starsStr, (leftColWidth - starsW) / 2f, 68f * d, starPaint)

        subPaint.color = subColor
        subPaint.textSize = 11f * d
        val countStr = "$totalReviews đánh giá"
        val countW = subPaint.measureText(countStr)
        canvas.drawText(countStr, (leftColWidth - countW) / 2f, 89f * d, subPaint)

        // Đường kẻ dọc ngăn cách mỏng
        trackPaint.color = trackColor
        canvas.drawRect(leftColWidth + 4f * d, 10f * d, leftColWidth + 5f * d, height - 10f * d, trackPaint)

        // ----- Cột phải: 5 thanh phân bố 5★ -> 1★ -----
        val sum = distribution.sum().coerceAtLeast(1)
        val startX = leftColWidth + 16f * d
        val barStart = startX + 26f * d
        val barEnd = (width - 36f * d).coerceAtLeast(barStart + 40f * d)
        val barMaxW = barEnd - barStart
        val rowGap = 20f * d
        val barHeight = 7.5f * d

        labelPaint.textSize = 11f * d
        subPaint.textSize = 10.5f * d

        for (i in 0 until 5) {
            val starNum = 5 - i
            val cy = 17f * d + i * rowGap
            labelPaint.color = inkColor
            canvas.drawText("$starNum★", startX, cy + 4f * d, labelPaint)

            // Track
            trackPaint.color = trackColor
            barRect.set(barStart, cy - barHeight / 2f, barEnd, cy + barHeight / 2f)
            canvas.drawRoundRect(barRect, barHeight / 2f, barHeight / 2f, trackPaint)

            // Fill
            val ratio = (distribution[i].toFloat() / sum.toFloat()) * animProgress
            if (ratio > 0.005f) {
                fillPaint.color = if (starNum >= 4) accentColor else starGold
                val fillW = (barMaxW * ratio).coerceAtLeast(barHeight)
                barRect.set(barStart, cy - barHeight / 2f, barStart + fillW, cy + barHeight / 2f)
                canvas.drawRoundRect(barRect, barHeight / 2f, barHeight / 2f, fillPaint)
            }

            // Số lượng bên phải
            val pct = (distribution[i] * 100) / sum
            subPaint.color = subColor
            canvas.drawText("$pct%", barEnd + 6f * d, cy + 3.8f * d, subPaint)
        }
    }
}
