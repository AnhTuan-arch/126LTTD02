@file:Suppress("SpellCheckingInspection", "unused")

package com.example.applinhkiendientu.databinding

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import com.example.applinhkiendientu.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.slider.Slider

/**
 * Các lớp ViewBinding dành riêng cho tính năng mới "AI Tư vấn & Chat Build PC" (file mới độc lập,
 * không chỉnh sửa `ViewBindings.kt` cũ).
 */

class ActivityAiConsultBinding private constructor(val root: FrameLayout) {
    val consultRoot: FrameLayout = root

    // Bước 1: Chat AI tìm nhu cầu
    val containerStep1Chat: LinearLayout = root.findViewById(R.id.containerStep1Chat)
    val headerStep1: LinearLayout = root.findViewById(R.id.headerStep1)
    val btnStep1Back: FrameLayout = root.findViewById(R.id.btnStep1Back)
    val tvStep1OnlineStatus: TextView = root.findViewById(R.id.tvStep1OnlineStatus)
    val btnStep1Menu: FrameLayout = root.findViewById(R.id.btnStep1Menu)
    val pillStep1Progress: LinearLayout = root.findViewById(R.id.pillStep1Progress)
    val tvStep1ProgressLabel: TextView = root.findViewById(R.id.tvStep1ProgressLabel)
    val progressStep1: LinearProgressIndicator = root.findViewById(R.id.progressStep1)
    val rvConsultMessages: RecyclerView = root.findViewById(R.id.rvConsultMessages)
    val layoutStep1Thinking: LinearLayout = root.findViewById(R.id.layoutStep1Thinking)
    val bottomStep1InputBar: LinearLayout = root.findViewById(R.id.bottomStep1InputBar)
    val btnQuickOpenForm: FrameLayout = root.findViewById(R.id.btnQuickOpenForm)
    val etConsultInput: EditText = root.findViewById(R.id.etConsultInput)
    val btnQuickPromptSample: ImageView = root.findViewById(R.id.btnQuickPromptSample)
    val btnConsultSend: FrameLayout = root.findViewById(R.id.btnConsultSend)

    // Bước 2: Phân tích & Chi tiết cấu hình
    val containerStep2Result: LinearLayout = root.findViewById(R.id.containerStep2Result)
    val headerStep2: LinearLayout = root.findViewById(R.id.headerStep2)
    val btnStep2Back: FrameLayout = root.findViewById(R.id.btnStep2Back)
    val btnStep2ToChat: FrameLayout = root.findViewById(R.id.btnStep2ToChat)
    val scrollStep2: NestedScrollView = root.findViewById(R.id.scrollStep2)
    val chipPurposeEsports: TextView = root.findViewById(R.id.chipPurposeEsports)
    val chipPurposeAaa: TextView = root.findViewById(R.id.chipPurposeAaa)
    val chipPurposeRender: TextView = root.findViewById(R.id.chipPurposeRender)
    val chipPurposeCoding: TextView = root.findViewById(R.id.chipPurposeCoding)
    val chipPurposeOffice: TextView = root.findViewById(R.id.chipPurposeOffice)
    val chipRes1080p: TextView = root.findViewById(R.id.chipRes1080p)
    val chipRes2k: TextView = root.findViewById(R.id.chipRes2k)
    val chipRes4k: TextView = root.findViewById(R.id.chipRes4k)
    val tvBudgetValue: TextView = root.findViewById(R.id.tvBudgetValue)
    val sliderConsultBudget: Slider = root.findViewById(R.id.sliderConsultBudget)
    val btnBudgetUnder10: TextView = root.findViewById(R.id.btnBudgetUnder10)
    val btnBudget10To15: TextView = root.findViewById(R.id.btnBudget10To15)
    val btnBudget15To25: TextView = root.findViewById(R.id.btnBudget15To25)
    val btnBudgetOver25: TextView = root.findViewById(R.id.btnBudgetOver25)
    val etConsultNote: EditText = root.findViewById(R.id.etConsultNote)
    val btnAnalyzeRecommend: TextView = root.findViewById(R.id.btnAnalyzeRecommend)
    val btnOptimizeSave: TextView = root.findViewById(R.id.btnOptimizeSave)
    val btnOptimizeBoost: TextView = root.findViewById(R.id.btnOptimizeBoost)
    val tvAiEngineSourceTag: TextView = root.findViewById(R.id.tvAiEngineSourceTag)
    val tvRecBuildHeadline: TextView = root.findViewById(R.id.tvRecBuildHeadline)
    val tvBulletMatch: TextView = root.findViewById(R.id.tvBulletMatch)
    val tvBulletReason: TextView = root.findViewById(R.id.tvBulletReason)
    val tvBulletCompat: TextView = root.findViewById(R.id.tvBulletCompat)
    val tvBulletFps: TextView = root.findViewById(R.id.tvBulletFps)
    val tvStep2PartsHeader: TextView = root.findViewById(R.id.tvStep2PartsHeader)
    val layoutRecommendedPartsList: LinearLayout = root.findViewById(R.id.layoutRecommendedPartsList)
    val bottomStep2ActionBar: LinearLayout = root.findViewById(R.id.bottomStep2ActionBar)
    val tvStep2TotalCost: TextView = root.findViewById(R.id.tvStep2TotalCost)
    val tvStep2BudgetDiff: TextView = root.findViewById(R.id.tvStep2BudgetDiff)
    val btnSendToBuildPc: MaterialButton = root.findViewById(R.id.btnSendToBuildPc)
    val btnAddAllToCart: MaterialButton = root.findViewById(R.id.btnAddAllToCart)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityAiConsultBinding {
            val view = inflater.inflate(R.layout.activity_ai_consult, null, false) as FrameLayout
            return ActivityAiConsultBinding(view)
        }
    }
}

class ItemAiConsultMessageBinding private constructor(val root: LinearLayout) {
    val rowAiMessage: LinearLayout = root.findViewById(R.id.rowAiMessage)
    val tvAiMessageText: TextView = root.findViewById(R.id.tvAiMessageText)
    val chipGroupQuickReplies: ChipGroup = root.findViewById(R.id.chipGroupQuickReplies)
    val cardEmbeddedRec: LinearLayout = root.findViewById(R.id.cardEmbeddedRec)
    val tvRecCardTitle: TextView = root.findViewById(R.id.tvRecCardTitle)
    val tvRecCardSpecs: TextView = root.findViewById(R.id.tvRecCardSpecs)
    val tvRecCardPrice: TextView = root.findViewById(R.id.tvRecCardPrice)
    val btnViewRecDetails: TextView = root.findViewById(R.id.btnViewRecDetails)
    val rowUserMessage: LinearLayout = root.findViewById(R.id.rowUserMessage)
    val tvUserMessageText: TextView = root.findViewById(R.id.tvUserMessageText)

    companion object {
        fun inflate(
            inflater: LayoutInflater,
            parent: ViewGroup,
            attachToParent: Boolean
        ): ItemAiConsultMessageBinding {
            val view = inflater.inflate(R.layout.item_ai_consult_message, parent, attachToParent) as LinearLayout
            return ItemAiConsultMessageBinding(view)
        }
    }
}

class ItemAiConsultPartRowBinding private constructor(val root: LinearLayout) {
    val rowPartItem: LinearLayout = root
    val ivPartCategoryIcon: ImageView = root.findViewById(R.id.ivPartCategoryIcon)
    val tvPartShortCat: TextView = root.findViewById(R.id.tvPartShortCat)
    val tvPartProductName: TextView = root.findViewById(R.id.tvPartProductName)
    val tvPartPrice: TextView = root.findViewById(R.id.tvPartPrice)
    val tvPartStockStatus: TextView = root.findViewById(R.id.tvPartStockStatus)

    companion object {
        fun inflate(
            inflater: LayoutInflater,
            parent: ViewGroup,
            attachToParent: Boolean
        ): ItemAiConsultPartRowBinding {
            val view = inflater.inflate(R.layout.item_ai_consult_part_row, parent, attachToParent) as LinearLayout
            return ItemAiConsultPartRowBinding(view)
        }
    }
}

class BottomSheetAiBubbleChatBinding private constructor(val root: LinearLayout) {
    val popupBubbleRoot: LinearLayout = root
    val btnPopupOpenFullConsult: TextView = root.findViewById(R.id.btnPopupOpenFullConsult)
    val btnPopupClose: FrameLayout = root.findViewById(R.id.btnPopupClose)
    val rvBubbleChatMessages: RecyclerView = root.findViewById(R.id.rvBubbleChatMessages)
    val tvBubbleThinking: TextView = root.findViewById(R.id.tvBubbleThinking)
    val etBubbleChatInput: EditText = root.findViewById(R.id.etBubbleChatInput)
    val btnBubbleChatSend: FrameLayout = root.findViewById(R.id.btnBubbleChatSend)

    companion object {
        fun inflate(inflater: LayoutInflater): BottomSheetAiBubbleChatBinding {
            val view = inflater.inflate(R.layout.bottom_sheet_ai_bubble_chat, null, false) as LinearLayout
            return BottomSheetAiBubbleChatBinding(view)
        }
    }
}
