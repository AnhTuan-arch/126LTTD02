@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import com.bumptech.glide.Glide
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.ui.widget.AnimatedTrashIconView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * Hệ thống Giao diện Bảng Trượt Material 3 theo phong cách Lucian UX/UI 2026:
 * - Header Obsidian (#13141C) với nhãn Badge Lavender (#B7A4FF), Tiêu đề & Phụ đề.
 * - Các Thẻ thông tin ấm (#F5F3EF / #FFFFFF), viền mảnh tinh tế, nút bấm Indigo (#6A57F2) có độ nảy lò xo.
 * - Hỗ trợ [showAnimatedDeleteSheet] (Lucian Prompt #436): Hiệu ứng thùng rác bật nắp & nuốt tài liệu trước khi xóa.
 */
object StyledSheetHelper {

    data class OptionCardItem(
        val title: String,
        val subtitle: String = "",
        val badgeText: String = "",
        val accentColorHex: String = "#0097A7"
    )

    /**
     * Hiển thị hộp thoại xác nhận Xóa / Hủy nguy hiểm theo Lucian Prompt #436 (Animated Trash Lid & Falling Doc).
     */
    fun showAnimatedDeleteSheet(
        context: Context,
        title: String,
        description: String,
        confirmText: String = "Xóa ngay",
        cancelText: String = "Giữ lại",
        onConfirmDelete: () -> Unit
    ): BottomSheetDialog {
        val dialog = BottomSheetDialog(context)
        val density = context.resources.displayMetrics.density
        val pad = (22 * density).toInt()

        val rootCard = MaterialCardView(context).apply {
            radius = 24 * density
            cardElevation = 16 * density
            strokeWidth = (1 * density).toInt()
            strokeColor = ContextCompat.getColor(context, R.color.outline_soft)
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface_card))
        }

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (20 * density).toInt(), pad, pad)
        }

        val dragHandle = View(context).apply {
            layoutParams = LinearLayout.LayoutParams((40 * density).toInt(), (4 * density).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (16 * density).toInt()
            }
            setBackgroundColor(Color.parseColor("#D6D2C9"))
        }
        box.addView(dragHandle)

        val trashView = AnimatedTrashIconView(context).apply {
            layoutParams = LinearLayout.LayoutParams((62 * density).toInt(), (62 * density).toInt()).apply {
                bottomMargin = (16 * density).toInt()
            }
        }
        box.addView(trashView)

        val tvTitle = TextView(context).apply {
            text = title
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        }
        box.addView(tvTitle)

        val tvDesc = TextView(context).apply {
            text = description
            textSize = 13.5f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setLineSpacing(3 * density, 1.05f)
            setPadding(0, (8 * density).toInt(), 0, (20 * density).toInt())
        }
        box.addView(tvDesc)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val btnNo = MaterialButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, (46 * density).toInt(), 1f)
            text = cancelText
            textSize = 13.5f
            maxLines = 1
            setTypeface(typeface, Typeface.BOLD)
            cornerRadius = (13 * density).toInt()
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_elevated))
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            strokeWidth = (1 * density).toInt()
            strokeColor = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.outline_soft))
            setOnClickListener { dialog.dismiss() }
        }
        LucianUiEffects.attachSpringPress(btnNo)

        val btnYes = MaterialButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, (46 * density).toInt(), 1.15f).apply {
                marginStart = (10 * density).toInt()
            }
            text = confirmText
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            cornerRadius = (13 * density).toInt()
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#D9304A"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                isEnabled = false
                btnNo.isEnabled = false
                text = "Đang xử lý..."
                trashView.playDeleteAnimation {
                    onConfirmDelete()
                    dialog.dismiss()
                }
            }
        }
        LucianUiEffects.attachSpringPress(btnYes)

        row.addView(btnNo)
        row.addView(btnYes)
        box.addView(row)
        rootCard.addView(box)

        dialog.setContentView(rootCard)
        dialog.setOnShowListener {
            val bs = dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            if (bs != null) {
                bs.setBackgroundColor(Color.TRANSPARENT)
                BottomSheetBehavior.from(bs).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                }
            }
        }
        dialog.show()
        return dialog
    }

    /**
     * Hiển thị trang BottomSheet có giao diện tùy chỉnh hoàn chỉnh theo Lucian Design System.
     */
    fun showCustomSheet(
        context: Context,
        badgeText: String,
        title: String,
        subtitle: String = "",
        positiveText: String? = null,
        negativeText: String? = "Đóng",
        neutralText: String? = null,
        autoDismissOnPositive: Boolean = true,
        onPositive: ((BottomSheetDialog) -> Unit)? = null,
        onNegative: ((BottomSheetDialog) -> Unit)? = null,
        onNeutral: ((BottomSheetDialog) -> Unit)? = null,
        contentBuilder: (LinearLayout, BottomSheetDialog) -> Unit
    ): BottomSheetDialog {
        val dialog = BottomSheetDialog(context)
        val density = context.resources.displayMetrics.density
        val pad = (16 * density).toInt()

        val rootCard = MaterialCardView(context).apply {
            radius = 24 * density
            cardElevation = 14 * density
            strokeWidth = (1 * density).toInt()
            strokeColor = ContextCompat.getColor(context, R.color.outline_soft)
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface_card))
        }

        val rootLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        // ================= 1. HEADER ĐỒNG BỘ LIGHT / DARK MODE =================
        val headerLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(context, R.color.surface_elevated))
            setPadding(pad, (12 * density).toInt(), pad, (16 * density).toInt())
        }

        val dragHandle = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                (42 * density).toInt(),
                (4 * density).toInt()
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (12 * density).toInt()
            }
            setBackgroundColor(ContextCompat.getColor(context, R.color.outline_strong))
        }
        headerLayout.addView(dragHandle)

        val tvBadge = TextView(context).apply {
            text = badgeText
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.brand_primary))
        }
        headerLayout.addView(tvBadge)

        val tvTitle = TextView(context).apply {
            text = title
            textSize = 17.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(0, (4 * density).toInt(), 0, 0)
        }
        headerLayout.addView(tvTitle)

        if (subtitle.isNotBlank()) {
            val tvSubtitle = TextView(context).apply {
                text = subtitle
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                setPadding(0, (3 * density).toInt(), 0, 0)
            }
            headerLayout.addView(tvSubtitle)
        }

        rootLayout.addView(headerLayout)

        // ================= 2. SCROLLABLE BODY =================
        val scrollView = NestedScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            isFillViewport = false
        }

        val bodyContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * density).toInt(), pad, (14 * density).toInt())
        }

        contentBuilder(bodyContainer, dialog)
        scrollView.addView(bodyContainer)
        rootLayout.addView(scrollView)

        // ================= 3. BOTTOM ACTION BAR =================
        val divider = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * density).toInt()
            )
            setBackgroundColor(ContextCompat.getColor(context, R.color.outline_soft))
        }
        rootLayout.addView(divider)

        val actionBar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (10 * density).toInt(), pad, (14 * density).toInt())
        }

        if (!neutralText.isNullOrBlank()) {
            val btnNeutral = MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (44 * density).toInt()
                ).apply {
                    bottomMargin = (8 * density).toInt()
                }
                text = neutralText
                textSize = 12.5f
                maxLines = 1
                setTypeface(typeface, Typeface.BOLD)
                cornerRadius = (12 * density).toInt()
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.brand_primary_container))
                setTextColor(ContextCompat.getColor(context, R.color.brand_on_primary_container))
                strokeWidth = (1 * density).toInt()
                strokeColor = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.outline_soft))
                setOnClickListener {
                    onNeutral?.invoke(dialog)
                }
            }
            LucianUiEffects.attachSpringPress(btnNeutral)
            actionBar.addView(btnNeutral)
        }

        val rowButtons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        if (!negativeText.isNullOrBlank()) {
            val btnNegative = MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    (48 * density).toInt(),
                    1f
                )
                text = negativeText
                textSize = 13f
                maxLines = 1
                cornerRadius = (24 * density).toInt()
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_elevated))
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setOnClickListener {
                    onNegative?.invoke(dialog)
                    dialog.dismiss()
                }
            }
            LucianUiEffects.attachSpringPress(btnNegative)
            rowButtons.addView(btnNegative)
        }

        if (!positiveText.isNullOrBlank()) {
            val btnPositive = MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    (48 * density).toInt(),
                    if (negativeText.isNullOrBlank()) 1f else 1.35f
                ).apply {
                    if (!negativeText.isNullOrBlank()) {
                        marginStart = (10 * density).toInt()
                    }
                }
                text = positiveText
                textSize = 13.5f
                maxLines = 1
                setTypeface(typeface, Typeface.BOLD)
                cornerRadius = (24 * density).toInt()
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.cta_bg))
                setTextColor(ContextCompat.getColor(context, R.color.cta_text))
                setOnClickListener {
                    onPositive?.invoke(dialog)
                    if (autoDismissOnPositive) {
                        dialog.dismiss()
                    }
                }
            }
            LucianUiEffects.attachSpringPress(btnPositive)
            rowButtons.addView(btnPositive)
        }

        actionBar.addView(rowButtons)
        rootLayout.addView(actionBar)
        rootCard.addView(rootLayout)

        dialog.setContentView(rootCard)
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT)
                val behavior = BottomSheetBehavior.from(bottomSheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        dialog.show()
        return dialog
    }

    /**
     * Tạo Thẻ Thông Tin (Info Card) đẹp mắt trong body.
     */
    fun addHighlightCard(
        context: Context,
        container: LinearLayout,
        badge: String,
        title: String,
        body: String,
        bgColorHex: String = "#F2FAF8",
        strokeColorHex: String = "#CBEAE4",
        badgeColorHex: String = "#0F766E",
        darkThemeCard: Boolean = false
    ): MaterialCardView {
        val density = context.resources.displayMetrics.density
        val pad = (14 * density).toInt()

        val card = MaterialCardView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            radius = 16 * density
            cardElevation = 0f
            strokeWidth = (1 * density).toInt()
            strokeColor = if (darkThemeCard) Color.parseColor(strokeColorHex) else ContextCompat.getColor(context, R.color.outline_soft)
            setCardBackgroundColor(if (darkThemeCard) Color.parseColor(bgColorHex) else ContextCompat.getColor(context, R.color.surface_elevated))
        }

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * density).toInt(), pad, (12 * density).toInt())
        }

        if (badge.isNotBlank()) {
            val tvBadge = TextView(context).apply {
                text = badge
                textSize = 11f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.brand_primary))
            }
            box.addView(tvBadge)
        }

        if (title.isNotBlank()) {
            val tvTitle = TextView(context).apply {
                text = title
                textSize = 14.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (darkThemeCard) Color.parseColor("#F4F0E8") else ContextCompat.getColor(context, R.color.text_primary))
                setPadding(0, (2 * density).toInt(), 0, (4 * density).toInt())
            }
            box.addView(tvTitle)
        }

        if (body.isNotBlank()) {
            val tvBody = TextView(context).apply {
                text = body
                textSize = 13f
                setTextColor(if (darkThemeCard) Color.parseColor("#D6D2C9") else ContextCompat.getColor(context, R.color.text_secondary))
                setLineSpacing(3 * density, 1.04f)
            }
            box.addView(tvBody)
        }

        card.addView(box)
        container.addView(card)
        return card
    }

    /**
     * Tạo ô nhập liệu Material 3 OutlinedBox đẹp mắt trong body.
     */
    fun addStyledInput(
        context: Context,
        container: LinearLayout,
        label: String,
        initialValue: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        singleLine: Boolean = true
    ): TextInputEditText {
        val density = context.resources.displayMetrics.density
        val til = TextInputLayout(
            context,
            null,
            com.google.android.material.R.attr.textInputOutlinedStyle
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            hint = label
            val r = 14 * density
            setBoxCornerRadii(r, r, r, r)
        }

        val et = TextInputEditText(til.context).apply {
            setText(initialValue)
            this.inputType = inputType
            this.isSingleLine = singleLine
            textSize = 14f
        }
        til.addView(et)
        container.addView(til)
        return et
    }

    /**
     * Hiển thị danh sách các thẻ lựa chọn trực quan (Selectable Option Cards).
     */
    fun showOptionCardsSheet(
        context: Context,
        badgeText: String,
        title: String,
        subtitle: String,
        options: List<OptionCardItem>,
        neutralText: String? = null,
        onNeutral: (() -> Unit)? = null,
        onSelect: (Int) -> Unit
    ) {
        showCustomSheet(
            context = context,
            badgeText = badgeText,
            title = title,
            subtitle = subtitle,
            positiveText = null,
            negativeText = "Đóng",
            neutralText = neutralText,
            onNeutral = { dialog ->
                dialog.dismiss()
                onNeutral?.invoke()
            }
        ) { container, dialog ->
            val density = context.resources.displayMetrics.density
            val pad = (14 * density).toInt()

            options.forEachIndexed { idx, item ->
                val card = MaterialCardView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = (10 * density).toInt()
                    }
                    radius = 16 * density
                    cardElevation = 1 * density
                    strokeWidth = (1 * density).toInt()
                    strokeColor = ContextCompat.getColor(context, R.color.outline_soft)
                    setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface_elevated))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        dialog.dismiss()
                        onSelect(idx)
                    }
                }
                LucianUiEffects.attachSpringPress(card)

                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(pad, (12 * density).toInt(), pad, (12 * density).toInt())
                }

                val textCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                if (item.badgeText.isNotBlank()) {
                    val tvBadge = TextView(context).apply {
                        text = item.badgeText
                        textSize = 10.5f
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(Color.parseColor(item.accentColorHex))
                    }
                    textCol.addView(tvBadge)
                }

                val tvTitle = TextView(context).apply {
                    text = item.title
                    textSize = 14f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                }
                textCol.addView(tvTitle)

                if (item.subtitle.isNotBlank()) {
                    val tvSub = TextView(context).apply {
                        text = item.subtitle
                        textSize = 12f
                        setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                        setPadding(0, (3 * density).toInt(), 0, 0)
                    }
                    textCol.addView(tvSub)
                }

                val tvArrow = TextView(context).apply {
                    text = "Chọn →"
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(context, R.color.brand_primary))
                    setPadding((10 * density).toInt(), 0, 0, 0)
                }

                row.addView(textCol)
                row.addView(tvArrow)
                card.addView(row)
                container.addView(card)
            }
        }
    }

    /**
     * Hiển thị Bảng So sánh Trực quan 2 Linh kiện (Side-by-Side Hardware Comparison UI).
     */
    fun showProductComparisonSheet(
        context: Context,
        first: Product,
        second: Product,
        onClearComparison: () -> Unit
    ) {
        showCustomSheet(
            context = context,
            badgeText = "⚖ HARDWARE BENCHMARK & SPEC COMPARATOR",
            title = "So sánh Chi tiết 2 Linh kiện",
            subtitle = "${first.name}  ⚡  ${second.name}",
            positiveText = "Đổi linh kiện so sánh khác",
            negativeText = "Đóng",
            onPositive = { onClearComparison() }
        ) { container, _ ->
            val density = context.resources.displayMetrics.density

            val sideBySideRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (12 * density).toInt()
                }
            }

            listOf(first, second).forEachIndexed { idx, prod ->
                val prodCard = MaterialCardView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    ).apply {
                        if (idx == 1) marginStart = (8 * density).toInt()
                    }
                    radius = 16 * density
                    strokeWidth = (1 * density).toInt()
                    strokeColor = Color.parseColor(if (idx == 0) "#B7A4FF" else "#7EE8C0")
                    setCardBackgroundColor(Color.parseColor("#13141C"))
                }

                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    val p = (10 * density).toInt()
                    setPadding(p, p, p, p)
                }

                val iv = ImageView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        (88 * density).toInt(),
                        (68 * density).toInt()
                    )
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                Glide.with(context).load(prod.image).into(iv)

                val tvName = TextView(context).apply {
                    text = prod.name
                    textSize = 12.5f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setPadding(0, (6 * density).toInt(), 0, (4 * density).toInt())
                }

                val tvPrice = TextView(context).apply {
                    text = Formatters.vnd(context, prod.price)
                    textSize = 13f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#7EE8C0"))
                }

                col.addView(iv)
                col.addView(tvName)
                col.addView(tvPrice)
                prodCard.addView(col)
                sideBySideRow.addView(prodCard)
            }
            container.addView(sideBySideRow)

            val specs = listOf(
                Triple("Danh mục", first.categoryId, second.categoryId),
                Triple("Socket", first.socket ?: "—", second.socket ?: "—"),
                Triple("Chuẩn RAM", first.ramType ?: "—", second.ramType ?: "—"),
                Triple("TDP tiêu thụ", "${first.tdp}W", "${second.tdp}W"),
                Triple("Công suất PSU", if (first.wattage > 0) "${first.wattage}W" else "—", if (second.wattage > 0) "${second.wattage}W" else "—"),
                Triple("Kích thước", first.formFactor ?: "Tiêu chuẩn", second.formFactor ?: "Tiêu chuẩn"),
                Triple("Bảo hành", "${first.warrantyMonths} tháng", "${second.warrantyMonths} tháng"),
                Triple("Tồn kho", "${first.stock} sp", "${second.stock} sp")
            )

            specs.forEach { (label, v1, v2) ->
                addHighlightCard(
                    context = context,
                    container = container,
                    badge = "🔹 THÔNG SỐ: ${label.uppercase()}",
                    title = "SP 1: $v1    |    SP 2: $v2",
                    body = ""
                )
            }

            val diff = kotlin.math.abs(first.price - second.price)
            val cheaper = if (first.price <= second.price) first.name else second.name
            addHighlightCard(
                context = context,
                container = container,
                badge = "🤖 KẾT LUẬN TƯ VẤN AI",
                title = "Chênh lệch giá: ${Formatters.vnd(context, diff)}",
                body = "• $cheaper có mức giá tiết kiệm hơn ${Formatters.vnd(context, diff)}.\n• Nếu ưu tiên tối ưu ngân sách, hãy chọn $cheaper; nếu cần hiệu năng tải cao hơn hoặc nâng cấp dài hạn, hãy cân nhắc thông số TDP và chuẩn Socket/RAM tương ứng.",
                bgColorHex = "#EEEBFF",
                strokeColorHex = "#B7A4FF"
            )
        }
    }
}
