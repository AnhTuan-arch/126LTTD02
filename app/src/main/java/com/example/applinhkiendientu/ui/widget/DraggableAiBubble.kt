@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.coordinatorlayout.widget.CoordinatorLayout
import kotlin.math.abs

/**
 * Bong bóng Chat Trợ lý AI 3D Ánh Ngọc (Iridescent Glass Bubble):
 * - Thiết kế chuẩn hình bong bóng thủy tinh 3D ánh trai (xanh ngọc - tím lavender - hồng ánh trai)
 *   chứa chữ "AI" màu trắng nổi ở giữa, kèm 2 bong bóng nhỏ hai bên góc dưới:
 *   bên trái dấu ✕ hồng san hô và bên phải dấu ✓ xanh ngọc lục bảo.
 * - Hỗ trợ kéo thả mượt mà và tự động hút (snap) về mép màn hình gần nhất.
 */
class DraggableAiBubble(context: Context) : View(context) {

    private val mainFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(215, 255, 255, 255)
    }
    private val miniFillLeft = Paint(Paint.ANTI_ALIAS_FLAG)
    private val miniFillRight = Paint(Paint.ANTI_ALIAS_FLAG)
    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val aiTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val bubbleRect = RectF()
    private val tailPath = Path()

    init {
        val d = resources.displayMetrics.density
        elevation = 16f * d
        isClickable = true
        isFocusable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        // Ánh trai đa sắc Iridescent 3D cho bong bóng lớn
        mainFillPaint.shader = LinearGradient(
            w * 0.1f, h * 0.05f, w * 0.9f, h * 0.92f,
            intArrayOf(
                Color.parseColor("#93E8F8"),
                Color.parseColor("#B9C6FF"),
                Color.parseColor("#F5C6EC"),
                Color.parseColor("#88E2EA")
            ),
            floatArrayOf(0f, 0.36f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )

        innerGlowPaint.shader = RadialGradient(
            w * 0.36f, h * 0.28f, w * 0.52f,
            intArrayOf(
                Color.argb(135, 255, 255, 255),
                Color.argb(35, 165, 243, 252),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(
                Color.argb(240, 255, 255, 255),
                Color.argb(180, 165, 243, 252),
                Color.argb(220, 244, 188, 236)
            ),
            null,
            Shader.TileMode.CLAMP
        )

        miniFillLeft.shader = RadialGradient(
            w * 0.20f, h * 0.70f, w * 0.22f,
            Color.parseColor("#EEF8FF"),
            Color.parseColor("#C7D7FE"),
            Shader.TileMode.CLAMP
        )

        miniFillRight.shader = RadialGradient(
            w * 0.78f, h * 0.70f, w * 0.22f,
            Color.parseColor("#EEFCF9"),
            Color.parseColor("#BAE6FD"),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()

        // 1. Bong bóng thủy tinh lớn ở trung tâm + đuôi chat nhỏ phía dưới
        val mainCx = w * 0.50f
        val mainCy = h * 0.46f
        val mainRx = w * 0.40f
        val mainRy = h * 0.38f

        tailPath.reset()
        tailPath.moveTo(mainCx - mainRx * 0.35f, mainCy + mainRy * 0.84f)
        tailPath.lineTo(mainCx - mainRx * 0.48f, h * 0.94f)
        tailPath.lineTo(mainCx - mainRx * 0.02f, mainCy + mainRy * 0.94f)
        tailPath.close()
        canvas.drawPath(tailPath, mainFillPaint)

        bubbleRect.set(mainCx - mainRx, mainCy - mainRy, mainCx + mainRx, mainCy + mainRy)
        canvas.drawOval(bubbleRect, mainFillPaint)
        canvas.drawOval(bubbleRect, innerGlowPaint)

        rimPaint.strokeWidth = 1.8f * d
        canvas.drawOval(bubbleRect, rimPaint)

        // Vệt sáng phản chiếu thủy tinh cong ở đỉnh trên (Specular Glass Highlight)
        highlightPaint.strokeWidth = 2.4f * d
        val arcRect = RectF(
            mainCx - mainRx * 0.74f,
            mainCy - mainRy * 0.78f,
            mainCx + mainRx * 0.74f,
            mainCy + mainRy * 0.55f
        )
        canvas.drawArc(arcRect, 204f, 64f, false, highlightPaint)
        highlightPaint.strokeWidth = 1.9f * d
        canvas.drawArc(arcRect, 286f, 22f, false, highlightPaint)

        // 2. Chữ "AI" trắng đậm sắc nét chính giữa
        aiTextPaint.textSize = 18.5f * d
        aiTextPaint.setShadowLayer(4f * d, 0f, 1.5f * d, Color.argb(65, 30, 58, 138))
        canvas.drawText("AI", mainCx, mainCy + 6.5f * d, aiTextPaint)

        // 3. Bong bóng nhỏ bên trái góc dưới chứa dấu ✕ màu hồng đỏ (#F43F5E)
        val leftCx = w * 0.21f
        val leftCy = h * 0.73f
        val miniR = w * 0.165f
        drawMiniSpeechBubble(canvas, leftCx, leftCy, miniR, isLeft = true, fillPaint = miniFillLeft, d = d)

        symbolPaint.color = Color.parseColor("#F43F5E")
        symbolPaint.strokeWidth = 2.3f * d
        val xOff = miniR * 0.36f
        canvas.drawLine(leftCx - xOff, leftCy - xOff, leftCx + xOff, leftCy + xOff, symbolPaint)
        canvas.drawLine(leftCx + xOff, leftCy - xOff, leftCx - xOff, leftCy + xOff, symbolPaint)

        // 4. Bong bóng nhỏ bên phải góc dưới chứa dấu ✓ màu xanh ngọc (#10B981)
        val rightCx = w * 0.79f
        val rightCy = h * 0.73f
        drawMiniSpeechBubble(canvas, rightCx, rightCy, miniR, isLeft = false, fillPaint = miniFillRight, d = d)

        symbolPaint.color = Color.parseColor("#10B981")
        symbolPaint.strokeWidth = 2.3f * d
        val checkPath = Path().apply {
            moveTo(rightCx - miniR * 0.40f, rightCy + miniR * 0.02f)
            lineTo(rightCx - miniR * 0.10f, rightCy + miniR * 0.34f)
            lineTo(rightCx + miniR * 0.44f, rightCy - miniR * 0.30f)
        }
        canvas.drawPath(checkPath, symbolPaint)
    }

    private fun drawMiniSpeechBubble(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        isLeft: Boolean,
        fillPaint: Paint,
        d: Float
    ) {
        tailPath.reset()
        if (isLeft) {
            tailPath.moveTo(cx - r * 0.15f, cy + r * 0.85f)
            tailPath.lineTo(cx + r * 0.18f, cy + r * 1.32f)
            tailPath.lineTo(cx + r * 0.42f, cy + r * 0.78f)
        } else {
            tailPath.moveTo(cx - r * 0.42f, cy + r * 0.78f)
            tailPath.lineTo(cx - r * 0.18f, cy + r * 1.32f)
            tailPath.lineTo(cx + r * 0.15f, cy + r * 0.85f)
        }
        tailPath.close()
        canvas.drawPath(tailPath, fillPaint)
        canvas.drawCircle(cx, cy, r, fillPaint)

        rimPaint.strokeWidth = 1.3f * d
        canvas.drawCircle(cx, cy, r, rimPaint)
    }

    companion object {
        @SuppressLint("ClickableViewAccessibility")
        fun attach(
            parent: ViewGroup,
            bottomMarginDp: Int = 92,
            onClick: () -> Unit
        ): DraggableAiBubble {
            val context = parent.context
            val density = context.resources.displayMetrics.density
            val widthPx = (64 * density).toInt()
            val heightPx = (60 * density).toInt()
            val edgeMargin = (12 * density).toInt()
            val bottomMargin = (bottomMarginDp * density).toInt()

            val bubble = DraggableAiBubble(context)
            val lp: ViewGroup.LayoutParams = when (parent) {
                is CoordinatorLayout -> CoordinatorLayout.LayoutParams(widthPx, heightPx).apply {
                    gravity = Gravity.BOTTOM or Gravity.END
                    setMargins(edgeMargin, edgeMargin, edgeMargin, bottomMargin)
                }
                is FrameLayout -> FrameLayout.LayoutParams(widthPx, heightPx).apply {
                    gravity = Gravity.BOTTOM or Gravity.END
                    setMargins(edgeMargin, edgeMargin, edgeMargin, bottomMargin)
                }
                else -> ViewGroup.MarginLayoutParams(widthPx, heightPx).apply {
                    setMargins(edgeMargin, edgeMargin, edgeMargin, bottomMargin)
                }
            }
            parent.addView(bubble, lp)

            val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
            var downRawX = 0f
            var downRawY = 0f
            var dX = 0f
            var dY = 0f
            var isDragging = false

            bubble.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        dX = v.x - event.rawX
                        dY = v.y - event.rawY
                        isDragging = false
                        v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(100).start()
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val moveX = abs(event.rawX - downRawX)
                        val moveY = abs(event.rawX - downRawX) + abs(event.rawY - downRawY)
                        if (moveX > touchSlop || moveY > touchSlop) {
                            isDragging = true
                        }
                        if (isDragging) {
                            val maxW = (parent.width - v.width - edgeMargin).coerceAtLeast(edgeMargin)
                            val maxH = (parent.height - v.height - edgeMargin).coerceAtLeast(edgeMargin)
                            v.x = (event.rawX + dX).coerceIn(edgeMargin.toFloat(), maxW.toFloat())
                            v.y = (event.rawY + dY).coerceIn(edgeMargin.toFloat(), maxH.toFloat())
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                        if (!isDragging) {
                            onClick()
                        } else {
                            val parentW = parent.width
                            val targetX = if (v.x + v.width / 2f < parentW / 2f) {
                                edgeMargin.toFloat()
                            } else {
                                (parentW - v.width - edgeMargin).coerceAtLeast(edgeMargin).toFloat()
                            }
                            v.animate().x(targetX).setDuration(180).start()
                        }
                        true
                    }
                    else -> false
                }
            }
            return bubble
        }
    }
}
