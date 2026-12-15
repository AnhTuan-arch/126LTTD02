@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.OvershootInterpolator

/**
 * Custom View tái hiện nguyên bản hiệu ứng Thùng rác Mở nắp & Nuốt tài liệu
 * theo thiết kế Lucian UX/UI Prompt #436 (Animated Delete Confirmation).
 */
class AnimatedTrashIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var animProgress = 0f

    private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1FD93A55")
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D93A55")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val docFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private val path = Path()

    fun playDeleteAnimation(onComplete: (() -> Unit)? = null) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            interpolator = OvershootInterpolator(1.1f)
            addUpdateListener { va ->
                animProgress = va.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    onComplete?.invoke()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val density = resources.displayMetrics.density
        strokePaint.strokeWidth = 2.1f * density

        // Nền vuông bo góc mềm màu đỏ san hô nhạt
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, 18f * density, 18f * density, tilePaint)

        val cx = w / 2f
        val cy = h / 2f
        val scale = (w.coerceAtMost(h)) / 36f

        // 1. Tờ tài liệu rơi từ trên xuống miệng thùng rác (từ 0.10 -> 0.72)
        if (animProgress in 0.08f..0.78f) {
            val docT = ((animProgress - 0.08f) / 0.65f).coerceIn(0f, 1f)
            val docY = cy - 12f * scale + docT * 18f * scale
            val docAlpha = if (docT < 0.8f) 255 else ((1f - docT) * 5f * 255).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.clipRect(0f, 0f, w, cy - 1.5f * scale)
            canvas.translate(cx, docY)
            canvas.rotate(-10f * (1f - docT))
            docFillPaint.alpha = docAlpha
            strokePaint.alpha = docAlpha
            val dw = 8f * scale
            val dh = 10f * scale
            rect.set(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f)
            canvas.drawRoundRect(rect, 1.5f * scale, 1.5f * scale, docFillPaint)
            canvas.drawRoundRect(rect, 1.5f * scale, 1.5f * scale, strokePaint)
            strokePaint.alpha = 255
            canvas.restore()
        }

        // 2. Thân thùng rác nhún nhẹ khi nuốt xong (0.72 -> 1.0)
        val squashX = if (animProgress in 0.72f..0.92f) 1.07f else 1f
        val squashY = if (animProgress in 0.72f..0.92f) 0.92f else 1f
        canvas.save()
        canvas.scale(squashX, squashY, cx, cy + 10f * scale)

        path.reset()
        path.moveTo(cx - 7.5f * scale, cy - 3.5f * scale)
        path.lineTo(cx - 6.0f * scale, cy + 10.5f * scale)
        path.lineTo(cx + 6.0f * scale, cy + 10.5f * scale)
        path.lineTo(cx + 7.5f * scale, cy - 3.5f * scale)
        canvas.drawPath(path, strokePaint)

        // 2 sọc dọc thân thùng rác
        canvas.drawLine(cx - 2.4f * scale, cy + 0.5f * scale, cx - 2.0f * scale, cy + 7.5f * scale, strokePaint)
        canvas.drawLine(cx + 2.4f * scale, cy + 0.5f * scale, cx + 2.0f * scale, cy + 7.5f * scale, strokePaint)
        canvas.restore()

        // 3. Nắp thùng rác bật mở góc -38 độ rồi đóng lại
        val lidAngle = when {
            animProgress <= 0f -> 0f
            animProgress < 0.25f -> -38f * (animProgress / 0.25f)
            animProgress < 0.62f -> -38f
            animProgress < 0.80f -> -38f + 44f * ((animProgress - 0.62f) / 0.18f)
            else -> 6f * (1f - ((animProgress - 0.80f) / 0.20f).coerceIn(0f, 1f))
        }
        canvas.save()
        canvas.rotate(lidAngle, cx - 9f * scale, cy - 5.2f * scale)
        canvas.drawLine(cx - 9.5f * scale, cy - 5.2f * scale, cx + 9.5f * scale, cy - 5.2f * scale, strokePaint)
        rect.set(cx - 3.2f * scale, cy - 8.2f * scale, cx + 3.2f * scale, cy - 5.2f * scale)
        canvas.drawRoundRect(rect, 1.5f * scale, 1.5f * scale, strokePaint)
        canvas.restore()
    }
}
