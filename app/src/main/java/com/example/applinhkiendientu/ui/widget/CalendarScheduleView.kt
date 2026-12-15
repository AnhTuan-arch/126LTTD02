@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.applinhkiendientu.R
import com.google.android.material.button.MaterialButton
import java.util.Calendar
import java.util.Locale

/**
 * Bộ chọn Lịch Hẹn Ngày Giao Hàng / Kỹ Thuật Lắp Ráp PC chuẩn Lucian UX/UI Prompt #431:
 * - Lưới lịch 7 cột (T2..CN) với nút chuyển tháng `<` / `>`, tự khóa các ngày đã qua.
 * - Vòng tròn Indigo (#6A57F2) nảy lò xo khi chạm chọn ngày + 3 ca khung giờ giao/lắp.
 */
class CalendarScheduleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onScheduleChanged: ((String) -> Unit)? = null

    private val todayCal: Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private val selectedCal: Calendar = (todayCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_MONTH, 1)
    }

    private val displayMonthCal: Calendar = (selectedCal.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
    }

    private val timeSlots = listOf(
        "Ca Sáng (08:30 - 11:30)",
        "Ca Chiều (13:30 - 17:30)",
        "Ca Tối (18:00 - 20:30)"
    )
    private var selectedSlotIndex: Int = 0

    private val tvMonthTitle: TextView
    private val gridContainer: LinearLayout
    private val slotRow: LinearLayout
    private val tvSummaryBadge: TextView

    init {
        orientation = VERTICAL
        val d = resources.displayMetrics.density
        val pad = (12 * d).toInt()
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            cornerRadius = 18 * d
            setColor(ContextCompat.getColor(context, R.color.surface_card))
            setStroke((1 * d).toInt(), ContextCompat.getColor(context, R.color.outline_soft))
        }

        // 1. Header: < Tháng MM, YYYY >
        val headerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (8 * d).toInt()
            }
        }

        val btnPrev = createNavButton("‹") {
            displayMonthCal.add(Calendar.MONTH, -1)
            renderCalendarGrid()
        }
        tvMonthTitle = TextView(context).apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            gravity = Gravity.CENTER
            textSize = 14.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        }
        val btnNext = createNavButton("›") {
            displayMonthCal.add(Calendar.MONTH, 1)
            renderCalendarGrid()
        }
        headerRow.addView(btnPrev)
        headerRow.addView(tvMonthTitle)
        headerRow.addView(btnNext)
        addView(headerRow)

        // 2. Hàng thứ trong tuần (T2..CN)
        val weekRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (4 * d).toInt()
            }
        }
        listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEachIndexed { idx, label ->
            val tv = TextView(context).apply {
                layoutParams = LayoutParams(0, (24 * d).toInt(), 1f)
                gravity = Gravity.CENTER
                text = label
                textSize = 11f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(
                    if (idx == 6) ContextCompat.getColor(context, R.color.danger)
                    else ContextCompat.getColor(context, R.color.text_secondary)
                )
            }
            weekRow.addView(tv)
        }
        addView(weekRow)

        // 3. Lưới các ngày trong tháng
        gridContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        addView(gridContainer)

        // 4. Chọn khung giờ hẹn giao / kỹ thuật lắp
        val tvSlotLabel = TextView(context).apply {
            text = "⏰ Chọn khung giờ nhận hàng / kỹ thuật viên lắp đặt:"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(0, (10 * d).toInt(), 0, (6 * d).toInt())
        }
        addView(tvSlotLabel)

        slotRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        addView(slotRow)

        tvSummaryBadge = TextView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = (8 * d).toInt()
            }
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.brand_on_primary_container))
            background = GradientDrawable().apply {
                cornerRadius = 10 * d
                setColor(ContextCompat.getColor(context, R.color.brand_primary_container))
            }
            val p = (9 * d).toInt()
            setPadding(p, (6 * d).toInt(), p, (6 * d).toInt())
        }
        addView(tvSummaryBadge)

        renderCalendarGrid()
        renderTimeSlots()
        updateSummaryAndNotify(notify = false)
    }

    fun getSelectedScheduleText(): String {
        val day = selectedCal.get(Calendar.DAY_OF_MONTH)
        val month = selectedCal.get(Calendar.MONTH) + 1
        val year = selectedCal.get(Calendar.YEAR)
        return String.format(Locale.US, "%02d/%02d/%04d · %s", day, month, year, timeSlots[selectedSlotIndex])
    }

    private fun createNavButton(symbol: String, onClick: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        return TextView(context).apply {
            layoutParams = LayoutParams((32 * d).toInt(), (32 * d).toInt())
            gravity = Gravity.CENTER
            text = symbol
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            background = GradientDrawable().apply {
                cornerRadius = 10 * d
                setColor(ContextCompat.getColor(context, R.color.surface_elevated))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun renderCalendarGrid() {
        val d = resources.displayMetrics.density
        val month = displayMonthCal.get(Calendar.MONTH) + 1
        val year = displayMonthCal.get(Calendar.YEAR)
        tvMonthTitle.text = "📅 Tháng $month, $year"

        gridContainer.removeAllViews()

        val firstOfMonth = displayMonthCal.clone() as Calendar
        firstOfMonth.set(Calendar.DAY_OF_MONTH, 1)
        // Đổi Chủ Nhật (1)..Thứ Bảy (7) sang Thứ Hai (0)..Chủ Nhật (6)
        val rawDow = firstOfMonth.get(Calendar.DAY_OF_WEEK)
        val leadingBlanks = if (rawDow == Calendar.SUNDAY) 6 else rawDow - Calendar.MONDAY
        val daysInMonth = firstOfMonth.getActualMaximum(Calendar.DAY_OF_MONTH)

        var dayCursor = 1 - leadingBlanks
        val totalRows = if (leadingBlanks + daysInMonth > 35) 6 else 5

        for (r in 0 until totalRows) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (2 * d).toInt()
                }
            }
            for (c in 0 until 7) {
                val cellDay = dayCursor++
                val cellView = TextView(context).apply {
                    layoutParams = LayoutParams(0, (34 * d).toInt(), 1f).apply {
                        leftMargin = (2 * d).toInt()
                        rightMargin = (2 * d).toInt()
                    }
                    gravity = Gravity.CENTER
                    textSize = 12.5f
                }

                if (cellDay in 1..daysInMonth) {
                    cellView.text = cellDay.toString()
                    val cellCal = (firstOfMonth.clone() as Calendar).apply {
                        set(Calendar.DAY_OF_MONTH, cellDay)
                    }
                    val isPast = cellCal.before(todayCal)
                    val isToday = isSameDay(cellCal, todayCal)
                    val isSelected = isSameDay(cellCal, selectedCal)

                    when {
                        isSelected -> {
                            cellView.setTypeface(cellView.typeface, Typeface.BOLD)
                            cellView.setTextColor(ContextCompat.getColor(context, R.color.brand_on_primary))
                            cellView.background = GradientDrawable().apply {
                                cornerRadius = 99 * d
                                setColor(ContextCompat.getColor(context, R.color.brand_primary))
                            }
                        }
                        isPast -> {
                            cellView.setTextColor(ContextCompat.getColor(context, R.color.text_tertiary))
                        }
                        isToday -> {
                            cellView.setTypeface(cellView.typeface, Typeface.BOLD)
                            cellView.setTextColor(ContextCompat.getColor(context, R.color.brand_primary))
                            cellView.background = GradientDrawable().apply {
                                cornerRadius = 99 * d
                                setColor(ContextCompat.getColor(context, R.color.brand_primary_container))
                                setStroke((1 * d).toInt(), ContextCompat.getColor(context, R.color.brand_primary))
                            }
                        }
                        else -> {
                            cellView.setTypeface(cellView.typeface, Typeface.BOLD)
                            cellView.setTextColor(
                                if (c == 6) ContextCompat.getColor(context, R.color.danger)
                                else ContextCompat.getColor(context, R.color.text_primary)
                            )
                        }
                    }

                    if (!isPast) {
                        cellView.isClickable = true
                        cellView.isFocusable = true
                        cellView.setOnClickListener { v ->
                            selectedCal.timeInMillis = cellCal.timeInMillis
                            renderCalendarGrid()
                            v.scaleX = 0.7f
                            v.scaleY = 0.7f
                            v.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(280L)
                                .setInterpolator(OvershootInterpolator(2.0f))
                                .start()
                            updateSummaryAndNotify(notify = true)
                        }
                    }
                }
                row.addView(cellView)
            }
            gridContainer.addView(row)
        }
    }

    private fun renderTimeSlots() {
        val d = resources.displayMetrics.density
        slotRow.removeAllViews()
        val shortLabels = listOf("🌅 Sáng 8h30", "🌤 Chiều 13h30", "🌙 Tối 18h00")
        shortLabels.forEachIndexed { idx, label ->
            val active = idx == selectedSlotIndex
            val btn = MaterialButton(context).apply {
                layoutParams = LayoutParams(0, (36 * d).toInt(), 1f).apply {
                    if (idx > 0) marginStart = (6 * d).toInt()
                }
                insetTop = 0
                insetBottom = 0
                minWidth = 0
                setPadding(4, 0, 4, 0)
                text = label
                textSize = 10.8f
                setTypeface(typeface, Typeface.BOLD)
                cornerRadius = (10 * d).toInt()
                backgroundTintList = ColorStateList.valueOf(
                    if (active) ContextCompat.getColor(context, R.color.cta_bg)
                    else ContextCompat.getColor(context, R.color.surface_elevated)
                )
                setTextColor(
                    if (active) ContextCompat.getColor(context, R.color.cta_text)
                    else ContextCompat.getColor(context, R.color.text_secondary)
                )
                setOnClickListener {
                    selectedSlotIndex = idx
                    renderTimeSlots()
                    updateSummaryAndNotify(notify = true)
                }
            }
            slotRow.addView(btn)
        }
    }

    private fun updateSummaryAndNotify(notify: Boolean) {
        val text = getSelectedScheduleText()
        tvSummaryBadge.text = "✓ Lịch hẹn đã chọn: $text"
        if (notify) {
            onScheduleChanged?.invoke(text)
        }
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
