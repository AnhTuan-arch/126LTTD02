@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.example.applinhkiendientu.R
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Custom View vẽ Biểu đồ Quản trị Tương tác Đa chế độ (Bar / Line / Donut) & Bộ lọc 7 ngày / 30 ngày:
 * - Tự động thích ứng màu sắc theo Light Mode & Dark Mode qua tài nguyên @color/...
 * - Hỗ trợ chạm trực tiếp vào từng cột / điểm ngày hoặc từng lát cắt danh mục để xem chi tiết doanh thu & đơn hàng.
 */
class RevenueChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class ChartMode { BAR, LINE, DONUT }
    enum class TimeRange { DAYS_7, DAYS_30 }

    data class DayPoint(
        val key: String,
        val label: String,
        val fullDateLabel: String,
        val millionVnd: Float,
        val orderCount: Int,
        val topProduct: String,
        val orderSummaries: List<String>
    )

    data class CategorySlice(
        val categoryId: String,
        val label: String,
        val amountVnd: Long,
        val percent: Float,
        val colorInt: Int
    )

    var chartMode: ChartMode = ChartMode.BAR
        private set

    var timeRange: TimeRange = TimeRange.DAYS_7
        private set

    private var points7: List<DayPoint> = emptyList()
    private var points30: List<DayPoint> = emptyList()
    private var slices: List<CategorySlice> = emptyList()

    var selectedIndex: Int = 0
        private set

    var selectedSliceIndex: Int = 0
        private set

    var onDaySelected: ((DayPoint) -> Unit)? = null
    var onSliceSelected: ((CategorySlice) -> Unit)? = null

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val rect = RectF()
    private val donutRect = RectF()
    private val linePath = Path()
    private val areaPath = Path()

    init {
        // Khởi tạo dữ liệu mặc định an toàn phòng khi chưa bind helper
        points7 = defaultSevenDays(10.6f)
        selectedIndex = points7.lastIndex
    }

    private fun activePoints(): List<DayPoint> =
        if (timeRange == TimeRange.DAYS_7) points7 else points30.ifEmpty { points7 }

    fun getSelectedDayPoint(): DayPoint? = activePoints().getOrNull(selectedIndex)

    fun setChartData(
        sevenDays: List<DayPoint>,
        thirtyDays: List<DayPoint>,
        categorySlices: List<CategorySlice>,
        preserveSelection: Boolean = true
    ) {
        points7 = sevenDays.ifEmpty { defaultSevenDays(10.6f) }
        points30 = thirtyDays.ifEmpty { points7 }
        slices = categorySlices

        val active = activePoints()
        if (!preserveSelection || selectedIndex !in active.indices) {
            selectedIndex = active.lastIndex.coerceAtLeast(0)
        }
        if (selectedSliceIndex !in slices.indices) {
            selectedSliceIndex = 0
        }
        invalidate()
    }

    fun setChartMode(mode: ChartMode) {
        if (chartMode != mode) {
            chartMode = mode
            invalidate()
            if (mode == ChartMode.DONUT) {
                slices.getOrNull(selectedSliceIndex)?.let { onSliceSelected?.invoke(it) }
            } else {
                activePoints().getOrNull(selectedIndex)?.let { onDaySelected?.invoke(it) }
            }
        }
    }

    fun setTimeRange(range: TimeRange) {
        if (timeRange != range) {
            timeRange = range
            selectedIndex = activePoints().lastIndex.coerceAtLeast(0)
            invalidate()
            if (chartMode != ChartMode.DONUT) {
                activePoints().getOrNull(selectedIndex)?.let { onDaySelected?.invoke(it) }
            }
        }
    }

    /** Tương thích ngược với lệnh gọi cũ */
    fun setTodayRevenue(millionVnd: Float) {
        if (points7.isNotEmpty()) {
            val last = points7.last()
            points7 = points7.dropLast(1) + last.copy(millionVnd = millionVnd.coerceAtLeast(1.2f))
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        when (chartMode) {
            ChartMode.BAR -> drawBarChart(canvas)
            ChartMode.LINE -> drawLineChart(canvas)
            ChartMode.DONUT -> drawDonutChart(canvas)
        }
    }

    private fun drawBarChart(canvas: Canvas) {
        val pts = activePoints()
        if (pts.isEmpty()) return

        val d = resources.displayMetrics.density
        val colorPrimary = ContextCompat.getColor(context, R.color.brand_primary)
        val colorTextPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorTextSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorOutline = ContextCompat.getColor(context, R.color.outline_soft)
        val colorMutedBar = Color.argb(
            85,
            Color.red(colorPrimary),
            Color.green(colorPrimary),
            Color.blue(colorPrimary)
        )

        gridPaint.color = colorOutline
        gridPaint.strokeWidth = 1f * d
        gridPaint.pathEffect = DashPathEffect(floatArrayOf(4f * d, 4f * d), 0f)

        val topSpace = 24f * d
        val bottomSpace = 26f * d
        val chartH = (height - topSpace - bottomSpace).coerceAtLeast(30f)

        // 2 đường gióng ngang mảnh
        canvas.drawLine(8f * d, topSpace + chartH * 0.5f, width - 8f * d, topSpace + chartH * 0.5f, gridPaint)
        canvas.drawLine(8f * d, topSpace + chartH, width - 8f * d, topSpace + chartH, gridPaint)

        val maxVal = (pts.maxOfOrNull { it.millionVnd } ?: 1f).coerceAtLeast(1f)
        val count = pts.size
        val slotW = width.toFloat() / count
        val barW = (slotW * 0.54f).coerceAtMost(26f * d)

        pts.forEachIndexed { idx, pt ->
            val isSelected = idx == selectedIndex
            val cx = slotW * idx + slotW / 2f
            val ratio = (pt.millionVnd / maxVal).coerceIn(0.12f, 1f)
            val barH = chartH * ratio
            val top = topSpace + (chartH - barH)
            val bottom = topSpace + chartH

            if (isSelected) {
                // Khung highlight cột đang chọn
                barPaint.color = Color.argb(
                    28,
                    Color.red(colorPrimary),
                    Color.green(colorPrimary),
                    Color.blue(colorPrimary)
                )
                rect.set(cx - slotW * 0.42f, 4f * d, cx + slotW * 0.42f, height - 2f * d)
                canvas.drawRoundRect(rect, 10f * d, 10f * d, barPaint)
            }

            barPaint.color = if (isSelected) colorPrimary else colorMutedBar
            rect.set(cx - barW / 2f, top, cx + barW / 2f, bottom)
            canvas.drawRoundRect(rect, 7f * d, 7f * d, barPaint)

            valuePaint.textSize = (if (count > 7) 9.2f else 10f) * d
            valuePaint.color = if (isSelected) colorPrimary else colorTextSecondary
            val valStr = String.format(Locale.US, "%.1ftr", pt.millionVnd)
            canvas.drawText(valStr, cx, top - 6f * d, valuePaint)

            labelPaint.textSize = (if (count > 7) 9.8f else 10.5f) * d
            labelPaint.typeface = Typeface.create(
                Typeface.DEFAULT,
                if (isSelected) Typeface.BOLD else Typeface.NORMAL
            )
            labelPaint.color = if (isSelected) colorTextPrimary else colorTextSecondary
            canvas.drawText(pt.label, cx, height - 7f * d, labelPaint)
        }
    }

    private fun drawLineChart(canvas: Canvas) {
        val pts = activePoints()
        if (pts.isEmpty()) return

        val d = resources.displayMetrics.density
        val colorPrimary = ContextCompat.getColor(context, R.color.brand_primary)
        val colorSurface = ContextCompat.getColor(context, R.color.surface_card)
        val colorTextPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorTextSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorOutline = ContextCompat.getColor(context, R.color.outline_soft)

        val topSpace = 26f * d
        val bottomSpace = 26f * d
        val chartH = (height - topSpace - bottomSpace).coerceAtLeast(30f)
        val maxVal = (pts.maxOfOrNull { it.millionVnd } ?: 1f).coerceAtLeast(1f)
        val count = pts.size
        val slotW = width.toFloat() / count

        gridPaint.color = colorOutline
        gridPaint.strokeWidth = 1f * d
        gridPaint.pathEffect = DashPathEffect(floatArrayOf(4f * d, 4f * d), 0f)
        canvas.drawLine(8f * d, topSpace + chartH * 0.5f, width - 8f * d, topSpace + chartH * 0.5f, gridPaint)
        canvas.drawLine(8f * d, topSpace + chartH, width - 8f * d, topSpace + chartH, gridPaint)

        linePath.reset()
        areaPath.reset()

        val coords = pts.mapIndexed { idx, pt ->
            val cx = slotW * idx + slotW / 2f
            val ratio = (pt.millionVnd / maxVal).coerceIn(0.10f, 1f)
            val cy = topSpace + chartH * (1f - ratio)
            cx to cy
        }

        coords.forEachIndexed { idx, (cx, cy) ->
            if (idx == 0) {
                linePath.moveTo(cx, cy)
                areaPath.moveTo(cx, topSpace + chartH)
                areaPath.lineTo(cx, cy)
            } else {
                val (px, py) = coords[idx - 1]
                val midX = (px + cx) / 2f
                linePath.cubicTo(midX, py, midX, cy, cx, cy)
                areaPath.cubicTo(midX, py, midX, cy, cx, cy)
            }
            if (idx == coords.lastIndex) {
                areaPath.lineTo(cx, topSpace + chartH)
                areaPath.close()
            }
        }

        fillPaint.shader = LinearGradient(
            0f,
            topSpace,
            0f,
            topSpace + chartH,
            Color.argb(90, Color.red(colorPrimary), Color.green(colorPrimary), Color.blue(colorPrimary)),
            Color.argb(5, Color.red(colorPrimary), Color.green(colorPrimary), Color.blue(colorPrimary)),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(areaPath, fillPaint)
        fillPaint.shader = null

        linePaint.color = colorPrimary
        linePaint.strokeWidth = 2.6f * d
        canvas.drawPath(linePath, linePaint)

        coords.forEachIndexed { idx, (cx, cy) ->
            val pt = pts[idx]
            val isSelected = idx == selectedIndex
            if (isSelected) {
                gridPaint.color = colorPrimary
                canvas.drawLine(cx, cy, cx, topSpace + chartH, gridPaint)

                barPaint.color = Color.argb(
                    55,
                    Color.red(colorPrimary),
                    Color.green(colorPrimary),
                    Color.blue(colorPrimary)
                )
                canvas.drawCircle(cx, cy, 9f * d, barPaint)
            }

            barPaint.color = colorPrimary
            canvas.drawCircle(cx, cy, (if (isSelected) 5.2f else 3.8f) * d, barPaint)
            barPaint.color = colorSurface
            canvas.drawCircle(cx, cy, (if (isSelected) 2.3f else 1.7f) * d, barPaint)

            valuePaint.textSize = (if (count > 7) 9.2f else 10f) * d
            valuePaint.color = if (isSelected) colorPrimary else colorTextSecondary
            val valStr = String.format(Locale.US, "%.1ftr", pt.millionVnd)
            canvas.drawText(valStr, cx, cy - 9f * d, valuePaint)

            labelPaint.textSize = (if (count > 7) 9.8f else 10.5f) * d
            labelPaint.typeface = Typeface.create(
                Typeface.DEFAULT,
                if (isSelected) Typeface.BOLD else Typeface.NORMAL
            )
            labelPaint.color = if (isSelected) colorTextPrimary else colorTextSecondary
            canvas.drawText(pt.label, cx, height - 7f * d, labelPaint)
        }
    }

    private fun drawDonutChart(canvas: Canvas) {
        val list = slices
        if (list.isEmpty()) {
            drawBarChart(canvas)
            return
        }

        val d = resources.displayMetrics.density
        val colorTextPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorTextSecondary = ContextCompat.getColor(context, R.color.text_secondary)

        val ringSize = (height - 22f * d).coerceAtMost(width * 0.42f).coerceAtLeast(76f * d)
        val strokeW = ringSize * 0.23f
        val cx = 14f * d + ringSize / 2f
        val cy = height / 2f
        val r = (ringSize - strokeW) / 2f

        donutRect.set(cx - r, cy - r, cx + r, cy + r)
        strokePaint.strokeWidth = strokeW
        strokePaint.strokeCap = Paint.Cap.BUTT

        var startAngle = -90f
        list.forEachIndexed { idx, slice ->
            val sweep = (slice.percent / 100f * 360f).coerceAtLeast(6f)
            val isSelected = idx == selectedSliceIndex
            strokePaint.color = slice.colorInt
            strokePaint.strokeWidth = if (isSelected) strokeW * 1.18f else strokeW
            canvas.drawArc(donutRect, startAngle + 1.5f, (sweep - 3f).coerceAtLeast(2f), false, strokePaint)
            startAngle += sweep
        }

        // Nhãn tâm vòng Donut
        val activeSlice = list.getOrNull(selectedSliceIndex) ?: list.first()
        valuePaint.textSize = 12.5f * d
        valuePaint.color = colorTextPrimary
        canvas.drawText(activeSlice.label, cx, cy - 1f * d, valuePaint)

        labelPaint.textSize = 10.5f * d
        labelPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        labelPaint.color = activeSlice.colorInt
        canvas.drawText(String.format(Locale.US, "%.0f%%", activeSlice.percent), cx, cy + 13f * d, labelPaint)

        // Bảng chú giải bên phải vòng Donut
        val legendLeft = cx + ringSize / 2f + 16f * d
        val rowH = ((height - 12f * d) / list.size.coerceAtLeast(1)).coerceAtMost(24f * d)
        val startY = (height - rowH * list.size) / 2f + rowH * 0.68f

        list.forEachIndexed { idx, slice ->
            val y = startY + idx * rowH
            val isSelected = idx == selectedSliceIndex

            barPaint.color = slice.colorInt
            canvas.drawCircle(legendLeft + 5f * d, y - 3.5f * d, (if (isSelected) 5.2f else 4f) * d, barPaint)

            legendPaint.textSize = 11f * d
            legendPaint.typeface = Typeface.create(
                Typeface.DEFAULT,
                if (isSelected) Typeface.BOLD else Typeface.NORMAL
            )
            legendPaint.color = if (isSelected) colorTextPrimary else colorTextSecondary
            val mil = slice.amountVnd / 1_000_000f
            val txt = String.format(Locale.US, "%s · %.0f%% (%.1ftr)", slice.label, slice.percent, mil)
            canvas.drawText(txt, legendLeft + 15f * d, y, legendPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_UP) {
            if (event.action == MotionEvent.ACTION_UP) {
                handleTouchSelection(event.x, event.y)
                performClick()
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    private fun handleTouchSelection(x: Float, y: Float) {
        if (width <= 0 || height <= 0) return
        if (chartMode == ChartMode.DONUT && slices.isNotEmpty()) {
            val d = resources.displayMetrics.density
            val ringSize = (height - 22f * d).coerceAtMost(width * 0.42f).coerceAtLeast(76f * d)
            val cx = 14f * d + ringSize / 2f
            val cy = height / 2f

            if (x > cx + ringSize / 2f + 8f * d) {
                // Chạm vào dòng chú giải bên phải
                val rowH = ((height - 12f * d) / slices.size.coerceAtLeast(1)).coerceAtMost(24f * d)
                val topY = (height - rowH * slices.size) / 2f
                val idx = ((y - topY) / rowH).toInt().coerceIn(0, slices.lastIndex)
                selectedSliceIndex = idx
                invalidate()
                onSliceSelected?.invoke(slices[idx])
                return
            }

            val dist = hypot((x - cx).toDouble(), (y - cy).toDouble())
            if (dist <= ringSize * 0.7f) {
                var deg = Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat() + 90f
                if (deg < 0f) deg += 360f
                var acc = 0f
                for (i in slices.indices) {
                    val sweep = slices[i].percent / 100f * 360f
                    if (deg <= acc + sweep || i == slices.lastIndex) {
                        selectedSliceIndex = i
                        invalidate()
                        onSliceSelected?.invoke(slices[i])
                        break
                    }
                    acc += sweep
                }
            }
            return
        }

        val pts = activePoints()
        if (pts.isEmpty()) return
        val slotW = width.toFloat() / pts.size
        val idx = (x / slotW).toInt().coerceIn(0, pts.lastIndex)
        selectedIndex = idx
        invalidate()
        onDaySelected?.invoke(pts[idx])
    }

    private fun defaultSevenDays(todayMil: Float): List<DayPoint> = listOf(
        DayPoint("14/10", "14/10", "14/10/2026", 8.6f, 2, "GIGABYTE RTX 4060 8GB", listOf("#PC14102602 · 8.600.000 đ")),
        DayPoint("15/10", "15/10", "15/10/2026", 12.6f, 3, "Kingston NV2 500GB NVMe", listOf("#PC15102608 · 1.120.000 đ", "#PC15102612 · 11.480.000 đ")),
        DayPoint("16/10", "16/10", "16/10/2026", 9.6f, 2, "Intel Core i5-13400F", listOf("#PC16102604 · 9.600.000 đ")),
        DayPoint("17/10", "17/10", "17/10/2026", 15.0f, 3, "MSI PRO B760M-A WIFI", listOf("#PC17102605 · 15.000.000 đ")),
        DayPoint("18/10", "18/10", "18/10/2026", 10.5f, 2, "Corsair RM750e 750W", listOf("#PC18102603 · 10.500.000 đ")),
        DayPoint("19/10", "19/10", "19/10/2026", 18.3f, 4, "ASUS DUAL RTX 4070 SUPER", listOf("#PC19102609 · 18.300.000 đ")),
        DayPoint("TODAY", "H.nay", "Hôm nay", todayMil, 2, "Intel Core i5-13400F", listOf("#PC20102601 · 5.210.000 đ"))
    )
}
