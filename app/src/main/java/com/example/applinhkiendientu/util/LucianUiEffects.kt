@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bộ hiệu ứng Chuyển động & Vi tương tác chuẩn Lucian UX/UI Prompts (#403, #423, #426, #435, #441):
 * 1. [showStackedToast] (#435): Thông báo nổi xếp chồng ở góc dưới, có dấu tick xanh ngọc,
 *    nút "Hoàn tác" (Undo) chuyển trạng thái mượt, nút đóng ✕, thanh đếm ngược 2dp & vuốt ngang để đóng.
 * 2. [shakeError] (#403 / #427): Rung lắc đàn hồi ngang khi nhập liệu sai.
 * 3. [burstHeart] (#441): Bắn 6 hạt pháo hoa tròn + vòng sóng lan tỏa khi thả tim Yêu thích ♥.
 * 4. [morphAddCartButton] (#441): Chuyển nút "+ Thêm" thành "✓ Đã thêm" màu xanh Mint rồi hồi lại.
 * 5. [animateNumberRoll] (#423 / #426): Hiệu ứng số nhảy mượt mà khi đổi giá / trả góp / thống kê.
 * 6. [attachSpringPress]: Độ nảy lò xo tự nhiên khi chạm vào nút hoặc thẻ.
 */
object LucianUiEffects {

    private data class ActiveToast(
        val card: MaterialCardView,
        var progressAnim: ValueAnimator? = null,
        var dismissed: Boolean = false
    )

    private val hostToasts = java.util.WeakHashMap<ViewGroup, MutableList<ActiveToast>>()

    private fun findDecorContainer(context: Context, fallbackView: View? = null): ViewGroup? {
        val act = unwrapActivity(context) ?: fallbackView?.context?.let { unwrapActivity(it) }
        val content = act?.findViewById<ViewGroup>(android.R.id.content)
        if (content != null) return content
        var p = fallbackView
        while (p != null) {
            if (p is FrameLayout || p is androidx.coordinatorlayout.widget.CoordinatorLayout) {
                return p as ViewGroup
            }
            p = p.parent as? View
        }
        return null
    }

    private fun unwrapActivity(ctx: Context?): Activity? {
        var c = ctx
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    /**
     * Hiển thị Stacked Toast chuẩn Lucian UX/UI Prompt #435 với thanh đếm ngược Mint & nút Hoàn tác.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun showStackedToast(
        context: Context,
        message: String,
        anchorOrRoot: View? = null,
        isWarning: Boolean = false,
        actionText: String? = null,
        onAction: (() -> Unit)? = null,
        durationMs: Long = 4200L
    ) {
        val container = findDecorContainer(context, anchorOrRoot) ?: return
        val density = context.resources.displayMetrics.density
        val list = hostToasts.getOrPut(container) { mutableListOf() }

        val accentHex = if (isWarning) "#D97706" else "#00ACC1"

        val card = MaterialCardView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                val side = (18 * density).toInt()
                leftMargin = side
                rightMargin = side
                bottomMargin = (98 * density).toInt()
            }
            radius = 20 * density
            cardElevation = 10 * density
            strokeWidth = (1 * density).toInt()
            strokeColor = androidx.core.content.ContextCompat.getColor(context, com.example.applinhkiendientu.R.color.outline_soft)
            setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(context, com.example.applinhkiendientu.R.color.surface_card))
            alpha = 0f
            translationY = 56 * density
            scaleX = 0.92f
            scaleY = 0.92f
        }

        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                (14 * density).toInt(),
                (11 * density).toInt(),
                (8 * density).toInt(),
                (10 * density).toInt()
            )
        }

        // Vòng tròn icon ✓ hoặc !
        val badgeView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams((24 * density).toInt(), (24 * density).toInt())
            gravity = Gravity.CENTER
            text = if (isWarning) "!" else "✓"
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(accentHex))
            }
            scaleX = 0.3f
            scaleY = 0.3f
        }

        val tvMsg = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (11 * density).toInt()
                marginEnd = (8 * density).toInt()
            }
            text = message
            textSize = 13.2f
            maxLines = 2
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(context, com.example.applinhkiendientu.R.color.text_primary))
        }

        row.addView(badgeView)
        row.addView(tvMsg)

        val toastEntry = ActiveToast(card)

        if (!actionText.isNullOrBlank() && onAction != null) {
            val btnUndo = MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (32 * density).toInt()
                ).apply {
                    marginEnd = (4 * density).toInt()
                }
                insetTop = 0
                insetBottom = 0
                minWidth = 0
                setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
                text = actionText
                textSize = 11.5f
                setTypeface(typeface, Typeface.BOLD)
                cornerRadius = (9 * density).toInt()
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#27293A"))
                setTextColor(Color.parseColor("#B7A4FF"))
                setOnClickListener {
                    isEnabled = false
                    visibility = View.GONE
                    badgeView.text = "↺"
                    badgeView.background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#6A57F2"))
                    }
                    tvMsg.text = "Đã thực hiện: $actionText"
                    onAction.invoke()
                    toastEntry.progressAnim?.cancel()
                    card.postDelayed({ dismissToast(container, toastEntry, 0) }, 1100L)
                }
            }
            row.addView(btnUndo)
        }

        val btnClose = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams((28 * density).toInt(), (28 * density).toInt())
            gravity = Gravity.CENTER
            text = "✕"
            textSize = 12f
            setTextColor(Color.parseColor("#9E9AA8"))
            isClickable = true
            isFocusable = true
            setOnClickListener { dismissToast(container, toastEntry, 0) }
        }
        row.addView(btnClose)

        // Thanh tiến trình 2.5dp co dần từ trái sang phải (Lucian #435 .u435-pb)
        val progressTrack = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (2.5f * density).toInt()
            ).apply {
                leftMargin = (16 * density).toInt()
                rightMargin = (16 * density).toInt()
                bottomMargin = (2 * density).toInt()
            }
        }
        val progressBar = View(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            pivotX = 0f
            background = GradientDrawable().apply {
                cornerRadius = 2 * density
                setColor(Color.parseColor(accentHex))
            }
        }
        progressTrack.addView(progressBar)

        outer.addView(row)
        outer.addView(progressTrack)
        card.addView(outer)

        // Hỗ trợ vuốt ngang để gạt tắt Toast (#435 swipe-to-dismiss)
        var startRawX = 0f
        card.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = ev.rawX
                    toastEntry.progressAnim?.pause()
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - startRawX
                    if (abs(dx) > 8 * density) {
                        v.translationX = dx
                        v.alpha = (1f - abs(dx) / (260 * density)).coerceIn(0.25f, 1f)
                        true
                    } else false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = ev.rawX - startRawX
                    if (abs(dx) > 75 * density) {
                        dismissToast(container, toastEntry, if (dx > 0) 1 else -1)
                    } else {
                        v.animate().translationX(0f).alpha(1f).setDuration(220L).start()
                        toastEntry.progressAnim?.resume()
                    }
                    false
                }
                else -> false
            }
        }

        // Giới hạn tối đa 3 Toast xếp chồng
        val active = list.filter { !it.dismissed }
        if (active.size >= 3) {
            dismissToast(container, active.first(), 0)
        }

        list.add(toastEntry)
        container.addView(card)
        relayoutToasts(list, density)

        badgeView.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(90L)
            .setDuration(380L)
            .setInterpolator(OvershootInterpolator(2.1f))
            .start()

        val pbAnim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = durationMs
            addUpdateListener { va ->
                progressBar.scaleX = va.animatedValue as Float
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!toastEntry.dismissed) {
                        dismissToast(container, toastEntry, 0)
                    }
                }
            })
            start()
        }
        toastEntry.progressAnim = pbAnim
    }

    private fun relayoutToasts(list: MutableList<ActiveToast>, density: Float) {
        val live = list.filter { !it.dismissed }
        val n = live.size
        live.forEachIndexed { idx, item ->
            val depthFromFront = n - 1 - idx
            val targetY = -depthFromFront * 12f * density
            val targetScale = (1f - depthFromFront * 0.05f).coerceAtLeast(0.85f)
            val targetAlpha = if (depthFromFront == 0) 1f else (0.85f - depthFromFront * 0.2f).coerceAtLeast(0.4f)
            item.card.animate()
                .translationY(targetY)
                .scaleX(targetScale)
                .scaleY(targetScale)
                .alpha(targetAlpha)
                .setDuration(420L)
                .setInterpolator(OvershootInterpolator(1.15f))
                .start()
        }
    }

    private fun dismissToast(container: ViewGroup, entry: ActiveToast, swipeDir: Int) {
        if (entry.dismissed) return
        entry.dismissed = true
        entry.progressAnim?.cancel()

        val density = container.resources.displayMetrics.density
        val list = hostToasts[container]
        if (list != null) {
            relayoutToasts(list, density)
        }

        val anim = entry.card.animate().setDuration(250L).alpha(0f)
        if (swipeDir != 0) {
            anim.translationX(swipeDir * 340f * density).rotation(swipeDir * 6f)
        } else {
            anim.translationY(entry.card.translationY + 18f * density).scaleX(0.92f).scaleY(0.92f)
        }
        anim.withEndAction {
            container.removeView(entry.card)
            list?.remove(entry)
        }.start()
    }

    /**
     * Hiệu ứng Rung lắc ngang đàn hồi khi nhập sai thông tin (Lucian Prompt #403 / #427).
     */
    fun shakeError(target: View) {
        val d = target.resources.displayMetrics.density
        ObjectAnimator.ofFloat(
            target,
            View.TRANSLATION_X,
            0f, -9f * d, 8f * d, -6f * d, 4f * d, -2f * d, 0f
        ).apply {
            duration = 430L
            interpolator = DecelerateInterpolator()
            start()
        }
    }

    /**
     * Hiệu ứng bắn 6 hạt pháo hoa tròn + nảy tim khi bấm Yêu thích ♥ (Lucian Prompt #441).
     */
    fun burstHeart(target: View) {
        target.animate().cancel()
        target.scaleX = 0.45f
        target.scaleY = 0.45f
        target.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(440L)
            .setInterpolator(OvershootInterpolator(2.6f))
            .start()

        val container = findDecorContainer(target.context, target) ?: return
        val loc = IntArray(2)
        val rootLoc = IntArray(2)
        target.getLocationInWindow(loc)
        container.getLocationInWindow(rootLoc)

        val cx = loc[0] - rootLoc[0] + target.width / 2f
        val cy = loc[1] - rootLoc[1] + target.height / 2f
        val d = target.resources.displayMetrics.density

        val colors = intArrayOf(
            Color.parseColor("#D93A55"),
            Color.parseColor("#D6731E"),
            Color.parseColor("#6A57F2")
        )

        for (i in 0 until 6) {
            val angleRad = Math.toRadians((i * 60).toDouble())
            val dotSize = (6 * d).toInt()
            val dot = View(target.context).apply {
                layoutParams = FrameLayout.LayoutParams(dotSize, dotSize)
                x = cx - dotSize / 2f
                y = cy - dotSize / 2f
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colors[i % colors.size])
                }
            }
            container.addView(dot)
            val dist = 26f * d
            val tx = (cx - dotSize / 2f + cos(angleRad) * dist).toFloat()
            val ty = (cy - dotSize / 2f + sin(angleRad) * dist).toFloat()
            dot.animate()
                .x(tx)
                .y(ty)
                .scaleX(0.25f)
                .scaleY(0.25f)
                .alpha(0f)
                .setDuration(520L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction { container.removeView(dot) }
                .start()
        }
    }

    /**
     * Hiệu ứng biến đổi nút "+ Thêm" -> "✓ Đã thêm" màu xanh Mint (Lucian Prompt #441).
     */
    fun morphAddCartButton(button: MaterialButton) {
        val isIconOnly = button.text.isNullOrEmpty()
        val origText = button.text
        val origIcon = button.icon
        val origBg = button.backgroundTintList
        val origTextColor = button.currentTextColor

        button.animate()
            .scaleX(0.86f)
            .scaleY(0.86f)
            .setDuration(90L)
            .withEndAction {
                if (isIconOnly) {
                    button.setIconResource(com.example.applinhkiendientu.R.drawable.ic_check_small)
                } else {
                    button.text = "✓ Đã thêm"
                }
                button.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#00ACC1"))
                button.setTextColor(Color.WHITE)
                button.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(320L)
                    .setInterpolator(OvershootInterpolator(2.0f))
                    .start()
            }
            .start()

        button.postDelayed({
            if (button.isAttachedToWindow) {
                if (isIconOnly) {
                    button.icon = origIcon
                } else {
                    button.text = origText
                }
                button.backgroundTintList = origBg
                button.setTextColor(origTextColor)
            }
        }, 1250L)
    }

    /**
     * Hiệu ứng cuộn số mượt mà (Lucian Prompt #423 / #426) cho giá tiền, trả góp & thống kê.
     */
    fun animateNumberRoll(
        textView: TextView,
        fromValue: Long,
        toValue: Long,
        durationMs: Long = 520L,
        formatter: (Long) -> String
    ) {
        if (fromValue == toValue) {
            textView.text = formatter(toValue)
            return
        }
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { va ->
                val f = va.animatedValue as Float
                val cur = fromValue + ((toValue - fromValue) * f).toLong()
                textView.text = formatter(cur)
            }
            start()
        }
    }

    /**
     * Tạo độ nảy lò xo mềm mại khi chạm vào thẻ hoặc nút bấm.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun attachSpringPress(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100L).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val sx = ObjectAnimator.ofFloat(v, View.SCALE_X, 1f)
                    val sy = ObjectAnimator.ofFloat(v, View.SCALE_Y, 1f)
                    AnimatorSet().apply {
                        playTogether(sx, sy)
                        duration = 320L
                        interpolator = OvershootInterpolator(1.8f)
                        start()
                    }
                }
            }
            false
        }
    }
}
