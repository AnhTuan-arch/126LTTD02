@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.aiconsult

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.repository.AiChatSessionRepository
import com.example.applinhkiendientu.databinding.BottomSheetAiBubbleChatBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Khung Chat nhanh (Popup / BottomSheetDialog gọn) mở ra khi người dùng chạm vào
 * Bong bóng Chat AI ở bất kỳ màn hình nào:
 * - Hiển thị ĐÚNG lịch sử tin nhắn đã chat ở trang [AiConsultActivity].
 * - Cho phép nhắn tiếp ngay trong bong bóng, chạm chip gợi ý, chạm thẳng vào thẻ cấu hình đề xuất
 *   để sang Bước 2, hoặc bấm nút "Mở trang tư vấn đầy đủ ↗" để mở [AiConsultActivity].
 */
object AiBubblePopupSheet {

    private var activeDialog: BottomSheetDialog? = null

    fun show(context: Context) {
        // Nếu người dùng đang đứng sẵn ở trang AiConsultActivity thì không cần mở đè popup
        if (context is AiConsultActivity) return

        activeDialog?.dismiss()
        AiChatSessionRepository.init(context)

        val dialog = BottomSheetDialog(context, R.style.ThemeOverlay_App_BottomSheetDialog)
        val sheetBinding = BottomSheetAiBubbleChatBinding.inflate(LayoutInflater.from(context))
        val popupScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        val adapter = AiConsultChatAdapter(
            onQuickChipClick = { msgId, chipText ->
                AiChatSessionRepository.sendUserMessage(
                    context = context,
                    rawText = chipText,
                    sourceChipMessageId = msgId
                )
            },
            onOpenRecommendationClick = { _ ->
                dialog.dismiss()
                AiConsultActivity.start(context, AiConsultActivity.STEP_RESULT)
            }
        )

        sheetBinding.rvBubbleChatMessages.layoutManager = LinearLayoutManager(context)
        sheetBinding.rvBubbleChatMessages.adapter = adapter

        sheetBinding.btnPopupOpenFullConsult.setOnClickListener {
            dialog.dismiss()
            AiConsultActivity.start(context, AiConsultActivity.STEP_CHAT)
        }

        sheetBinding.btnPopupClose.setOnClickListener {
            dialog.dismiss()
        }

        val sendFromPopup = {
            val txt = sheetBinding.etBubbleChatInput.text?.toString()?.trim().orEmpty()
            if (txt.isNotEmpty()) {
                sheetBinding.etBubbleChatInput.setText("")
                AiChatSessionRepository.sendUserMessage(context, txt)
            }
        }

        sheetBinding.btnBubbleChatSend.setOnClickListener { sendFromPopup() }
        sheetBinding.etBubbleChatInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                sendFromPopup()
                true
            } else {
                false
            }
        }

        // Đăng ký lắng nghe StateFlow đồng bộ 2 chiều thời gian thực
        popupScope.launch {
            AiChatSessionRepository.messages.collect { list ->
                adapter.submitList(list) {
                    if (list.isNotEmpty()) {
                        sheetBinding.rvBubbleChatMessages.scrollToPosition(list.lastIndex)
                    }
                }
            }
        }
        popupScope.launch {
            AiChatSessionRepository.isThinking.collect { thinking ->
                sheetBinding.tvBubbleThinking.visibility = if (thinking) View.VISIBLE else View.GONE
            }
        }

        dialog.setContentView(sheetBinding.root)
        dialog.behavior.apply {
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
        dialog.setOnDismissListener {
            popupScope.cancel()
            if (activeDialog === dialog) activeDialog = null
        }

        dialog.show()
        activeDialog = dialog
    }
}
