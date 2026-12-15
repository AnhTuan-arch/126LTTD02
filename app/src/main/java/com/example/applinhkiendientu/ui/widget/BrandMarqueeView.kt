@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Dải băng chuyền thương hiệu đối tác phần cứng chạy vô tận mượt mà
 * theo thiết kế Lucian UX/UI Prompt #421 (Infinite Brand Logo Marquee).
 * Chạm giữ để tạm dừng chuyển động, thả tay tự động trôi tiếp.
 */
class BrandMarqueeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val brands = listOf(
        "◆ INTEL CORE" to "#2F8FE0",
        "▲ AMD RYZEN" to "#D6731E",
        "◈ NVIDIA RTX" to "#119C72",
        "✦ ASUS ROG" to "#D93A55",
        "⬢ MSI GAMING" to "#6A57F2",
        "❖ GIGABYTE" to "#2F8FE0",
        "⚡ CORSAIR" to "#D6731E",
        "▣ SAMSUNG" to "#6A57F2",
        "◈ KINGSTON FURY" to "#D93A55"
    )

    private var offsetX = 0f
    private var paused = false
    private var lastFrameTime = 0L

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var fadeShaderWidth = 0

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> paused = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> paused = false
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val density = resources.displayMetrics.density
        textPaint.textSize = 12.5f * density
        val gap = 14f * density
        val padH = 12f * density
        val pillH = 28f * density
        val pillTop = (height - pillH) / 2f

        var singleCycleWidth = 0f
        val widths = FloatArray(brands.size)
        for (i in brands.indices) {
            val w = textPaint.measureText(brands[i].first) + padH * 2f
            widths[i] = w
            singleCycleWidth += w + gap
        }

        val now = System.nanoTime()
        if (lastFrameTime != 0L && !paused) {
            val dt = ((now - lastFrameTime) / 1_000_000_000f).coerceIn(0f, 0.05f)
            offsetX -= 32f * density * dt
            if (singleCycleWidth > 0f && offsetX <= -singleCycleWidth) {
                offsetX += singleCycleWidth
            }
        }
        lastFrameTime = now

        var drawX = offsetX
        while (drawX < width) {
            for (i in brands.indices) {
                val itemW = widths[i]
                if (drawX + itemW > 0f && drawX < width) {
                    val accent = Color.parseColor(brands[i].second)
                    pillPaint.color = Color.argb(24, Color.red(accent), Color.green(accent), Color.blue(accent))
                    canvas.drawRoundRect(
                        drawX,
                        pillTop,
                        drawX + itemW,
                        pillTop + pillH,
                        pillH / 2f,
                        pillH / 2f,
                        pillPaint
                    )
                    textPaint.color = accent
                    val textY = height / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
                    canvas.drawText(brands[i].first, drawX + padH, textY, textPaint)
                }
                drawX += itemW + gap
            }
        }

        // Hiệu ứng mờ 2 biên trái/phải như mask-image trong Lucian #421
        if (fadeShaderWidth != width) {
            fadeShaderWidth = width
            fadePaint.shader = LinearGradient(
                0f, 0f, width.toFloat(), 0f,
                intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                floatArrayOf(0f, 0.10f, 0.90f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fadePaint)

        if (isAttachedToWindow) {
            postInvalidateOnAnimation()
        }
    }
}
