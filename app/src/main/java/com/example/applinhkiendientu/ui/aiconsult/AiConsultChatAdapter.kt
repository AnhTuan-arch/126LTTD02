@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.aiconsult

import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.AiBuildRecommendation
import com.example.applinhkiendientu.data.model.AiConsultMessage
import com.example.applinhkiendientu.databinding.ItemAiConsultMessageBinding
import com.example.applinhkiendientu.util.AiBuildAdvisorEngine
import com.example.applinhkiendientu.util.Formatters

/**
 * Adapter hiển thị tin nhắn hội thoại AI & Người dùng (dùng chung cho cả `AiConsultActivity` Bước 1
 * và Popup Bong bóng Chat AI để đảm bảo giao diện và trạng thái đồng bộ 100%).
 */
class AiConsultChatAdapter(
    private val onQuickChipClick: (messageId: String, chipText: String) -> Unit,
    private val onOpenRecommendationClick: (AiBuildRecommendation) -> Unit
) : ListAdapter<AiConsultMessage, AiConsultChatAdapter.MessageViewHolder>(DiffCallback) {

    object DiffCallback : DiffUtil.ItemCallback<AiConsultMessage>() {
        override fun areItemsTheSame(oldItem: AiConsultMessage, newItem: AiConsultMessage): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: AiConsultMessage, newItem: AiConsultMessage): Boolean =
            oldItem == newItem
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val binding = ItemAiConsultMessageBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return MessageViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class MessageViewHolder(
        private val binding: ItemAiConsultMessageBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: AiConsultMessage) {
            val ctx = binding.root.context
            if (item.isUser) {
                binding.rowAiMessage.visibility = View.GONE
                binding.rowUserMessage.visibility = View.VISIBLE
                binding.tvUserMessageText.text = item.text
                return
            }

            binding.rowUserMessage.visibility = View.GONE
            binding.rowAiMessage.visibility = View.VISIBLE
            binding.tvAiMessageText.text = item.text

            // 1. Chip chọn nhanh nhu cầu / ngân sách dưới tin nhắn AI
            if (item.quickChips.isEmpty()) {
                binding.chipGroupQuickReplies.visibility = View.GONE
                binding.chipGroupQuickReplies.removeAllViews()
            } else {
                binding.chipGroupQuickReplies.visibility = View.VISIBLE
                binding.chipGroupQuickReplies.removeAllViews()
                val d = ctx.resources.displayMetrics.density
                val selectedText = ContextCompat.getColor(ctx, R.color.brand_on_primary_container)
                val normalText = ContextCompat.getColor(ctx, R.color.text_primary)

                item.quickChips.forEach { label ->
                    val isChosen = item.selectedChip == label
                    val pill = TextView(ctx).apply {
                        height = (32 * d).toInt()
                        gravity = Gravity.CENTER
                        setPadding((11 * d).toInt(), 0, (11 * d).toInt(), 0)
                        text = if (isChosen) "✓ $label" else label
                        textSize = 11.5f
                        maxLines = 1
                        setTypeface(typeface, if (isChosen) Typeface.BOLD else Typeface.NORMAL)
                        setBackgroundResource(
                            if (isChosen) R.drawable.bg_auth_role_selected
                            else R.drawable.bg_auth_role_unselected
                        )
                        setTextColor(if (isChosen) selectedText else normalText)
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            onQuickChipClick(item.id, label)
                        }
                    }
                    binding.chipGroupQuickReplies.addView(pill)
                }
            }

            // 2. Thẻ "ĐỀ XUẤT CẤU HÌNH AI HOÀN THÀNH" nhúng trực tiếp trong khung chat
            val rec = item.recommendation
            if (rec == null) {
                binding.cardEmbeddedRec.visibility = View.GONE
            } else {
                binding.cardEmbeddedRec.visibility = View.VISIBLE
                binding.tvRecCardTitle.text = rec.buildTitle
                binding.tvRecCardSpecs.text = rec.shortSpecSummary
                val budgetMilStr = AiBuildAdvisorEngine.formatMillionShort(rec.targetBudgetVnd / 1_000_000f)
                binding.tvRecCardPrice.text =
                    "Dự kiến: ${Formatters.vnd(ctx, rec.totalPrice)} (Ngân sách ~$budgetMilStr)"

                val openAction = View.OnClickListener {
                    onOpenRecommendationClick(rec)
                }
                binding.cardEmbeddedRec.setOnClickListener(openAction)
                binding.btnViewRecDetails.setOnClickListener(openAction)
            }
        }
    }
}
