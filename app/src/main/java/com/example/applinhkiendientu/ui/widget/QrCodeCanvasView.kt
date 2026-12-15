@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/**
 * Khung vẽ Mã QR Thanh toán Trực tuyến Động (MoMo / VNPay / VietQR Napas 247):
 * - Dựng ma trận QR 25×25 chuẩn cấu trúc (3 cụm Finder 7×7, cụm Alignment 5×5, dải Timing & dữ liệu băm từ đơn hàng).
 * - Tích hợp tia quét sáng chạy dọc mượt mà và huy hiệu cổng thanh toán ở tâm.
 */
class QrCodeCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var gateway: String = "VNPay"
    private var payloadSeed: String = "PCPARTS_2026"
    private var scanRatio: Float = 0.2f
    private var scanAnimator: ValueAnimator? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun setQrPaymentData(gatewayName: String, payload: String) {
        gateway = gatewayName
        payloadSeed = payload
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scanAnimator?.cancel()
        scanAnimator = ValueAnimator.ofFloat(0.08f, 0.92f).apply {
            duration = 1750L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { va ->
                scanRatio = va.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        scanAnimator?.cancel()
        scanAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        val size = (232 * d).toInt()
        setMeasuredDimension(
            resolveSize(size, widthMeasureSpec),
            resolveSize(size, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val isMomo = gateway.contains("MoMo", ignoreCase = true)
        val brandColor = if (isMomo) Color.parseColor("#A50064") else Color.parseColor("#005BAA")
        val darkModule = Color.parseColor("#13141C")

        val side = minOf(width, height).toFloat()
        val ox = (width - side) / 2f
        val oy = (height - side) / 2f

        // Khung trắng viền màu cổng thanh toán
        rect.set(ox + 2 * d, oy + 2 * d, ox + side - 2 * d, oy + side - 2 * d)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRoundRect(rect, 20 * d, 20 * d, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * d
        paint.color = brandColor
        canvas.drawRoundRect(rect, 20 * d, 20 * d, paint)
        paint.style = Paint.Style.FILL

        val pad = 18f * d
        val gridSide = side - pad * 2f
        val n = 25
        val cell = gridSide / n.toFloat()
        val gx = ox + pad
        val gy = oy + pad

        val seedBase = payloadSeed.hashCode()

        for (r in 0 until n) {
            for (c in 0 until n) {
                // Dành vùng trống ở giữa 5x5 cho logo cổng thanh toán
                if (r in 10..14 && c in 10..14) continue

                val isFinderArea =
                    (r < 8 && c < 8) || (r < 8 && c >= n - 8) || (r >= n - 8 && c < 8)
                val isAlignArea = (r in 16..20 && c in 16..20)

                val filled = when {
                    isFinderArea -> isFinderDark(r, c, n)
                    isAlignArea -> isAlignDark(r - 16, c - 16)
                    r == 6 -> c % 2 == 0
                    c == 6 -> r % 2 == 0
                    else -> {
                        val h = (seedBase xor (r * 73856093) xor (c * 19349663))
                        (h and 3) != 0 && ((h ushr 2) and 1) == 1
                    }
                }

                if (filled) {
                    val isCornerFinder =
                        (r < 7 && c < 7) || (r < 7 && c >= n - 7) || (r >= n - 7 && c < 7)
                    paint.color = if (isCornerFinder) brandColor else darkModule
                    val left = gx + c * cell + 0.6f * d
                    val top = gy + r * cell + 0.6f * d
                    rect.set(left, top, left + cell - 1.2f * d, top + cell - 1.2f * d)
                    canvas.drawRoundRect(rect, 1.8f * d, 1.8f * d, paint)
                }
            }
        }

        // Huy hiệu MoMo / VietQR ở chính giữa
        val cx = ox + side / 2f
        val cy = oy + side / 2f
        val badgeHalf = cell * 2.45f
        rect.set(cx - badgeHalf, cy - badgeHalf, cx + badgeHalf, cy + badgeHalf)
        paint.color = brandColor
        canvas.drawRoundRect(rect, 8 * d, 8 * d, paint)

        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 10.5f * d
        val badgeTxt = if (isMomo) "MoMo" else "VietQR"
        val tw = paint.measureText(badgeTxt)
        canvas.drawText(badgeTxt, cx - tw / 2f, cy + 3.8f * d, paint)

        // Tia quét ngang mảnh
        val scanY = gy + gridSide * scanRatio
        paint.color = Color.parseColor("#66119C72")
        rect.set(gx, scanY - 1.5f * d, gx + gridSide, scanY + 1.5f * d)
        canvas.drawRoundRect(rect, 2 * d, 2 * d, paint)
    }

    private fun isFinderDark(r: Int, c: Int, n: Int): Boolean {
        val lr = when {
            r < 7 -> r
            r >= n - 7 -> r - (n - 7)
            else -> return false
        }
        val lc = when {
            c < 7 -> c
            c >= n - 7 -> c - (n - 7)
            else -> return false
        }
        return lr == 0 || lr == 6 || lc == 0 || lc == 6 || (lr in 2..4 && lc in 2..4)
    }

    private fun isAlignDark(lr: Int, lc: Int): Boolean {
        return lr == 0 || lr == 4 || lc == 0 || lc == 4 || (lr == 2 && lc == 2)
    }
}
