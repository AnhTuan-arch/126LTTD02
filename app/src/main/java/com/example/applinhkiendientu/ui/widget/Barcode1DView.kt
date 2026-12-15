@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/**
 * Khung vẽ Mã Vạch 1D chuẩn EAN-13 (95 mô-đun vạch trắng/đen + dãy 13 chữ số bên dưới)
 * dùng trong thẻ "QUẢN LÝ DỮ LIỆU & TRUY XUẤT NGUỒN GỐC".
 */
class Barcode1DView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var barcodeDigits: String = "4711081000001"
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgRect = RectF()

    // Bảng mã L-code và R-code 7-bit chuẩn EAN-13 cho các chữ số 0..9
    private val lCodes = arrayOf(
        "0001101", "0011001", "0010011", "0111101", "0100011",
        "0110001", "0101111", "0111011", "0110111", "0001011"
    )
    private val rCodes = arrayOf(
        "1110010", "1100110", "1101100", "1000010", "1011100",
        "1001110", "1010000", "1000100", "1001000", "1110100"
    )

    fun setBarcode(code: String) {
        val digitsOnly = code.filter { it.isDigit() }
        barcodeDigits = when {
            digitsOnly.length >= 13 -> digitsOnly.take(13)
            digitsOnly.isNotEmpty() -> digitsOnly.padEnd(13, '0')
            else -> "4711081000001"
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        val w = resolveSize((120 * d).toInt(), widthMeasureSpec)
        val h = resolveSize((56 * d).toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density

        bgRect.set(0f, 0f, width.toFloat(), height.toFloat())
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRoundRect(bgRect, 8 * d, 8 * d, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * d
        paint.color = Color.parseColor("#CBD5E1")
        canvas.drawRoundRect(bgRect, 8 * d, 8 * d, paint)
        paint.style = Paint.Style.FILL

        val bits = buildBitPattern(barcodeDigits)
        val padX = 8f * d
        val topY = 6f * d
        val barBottomNormal = height - 17f * d
        val barBottomGuard = height - 13f * d
        val unitW = ((width - padX * 2f) / bits.length.toFloat()).coerceAtLeast(0.7f)

        paint.color = Color.parseColor("#111827")
        for (i in bits.indices) {
            if (bits[i] == '1') {
                val isGuard = i < 3 || i in 45..49 || i >= bits.length - 3
                val left = padX + i * unitW
                val bottom = if (isGuard) barBottomGuard else barBottomNormal
                canvas.drawRect(left, topY, left + unitW + 0.15f, bottom, paint)
            }
        }

        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.textSize = 9.5f * d
        paint.color = Color.parseColor("#1E293B")
        val tw = paint.measureText(barcodeDigits)
        canvas.drawText(barcodeDigits, (width - tw) / 2f, height - 4.5f * d, paint)
    }

    private fun buildBitPattern(digits13: String): String {
        val safe = digits13.padEnd(13, '0')
        val sb = StringBuilder(95)
        sb.append("101") // Start guard
        for (i in 1..6) {
            val idx = (safe[i] - '0').coerceIn(0, 9)
            sb.append(lCodes[idx])
        }
        sb.append("01010") // Center guard
        for (i in 7..12) {
            val idx = (safe[i] - '0').coerceIn(0, 9)
            sb.append(rCodes[idx])
        }
        sb.append("101") // End guard
        return sb.toString()
    }
}
