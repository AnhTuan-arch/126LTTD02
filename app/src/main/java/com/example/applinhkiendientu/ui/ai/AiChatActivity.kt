@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.ai

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ActivityAiChatBinding
import com.example.applinhkiendientu.ui.auth.AuthActivity
import com.example.applinhkiendientu.ui.buildpc.BuildPcActivity
import com.example.applinhkiendientu.util.AiAssistantHelper
import com.example.applinhkiendientu.util.CheckoutFlowHelper
import com.example.applinhkiendientu.util.GeminiVisionClient
import com.example.applinhkiendientu.util.LucianUiEffects
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.launch

/**
 * Màn hình Trợ lý AI (AiChatActivity) phong cách Sáng thoáng Mint-Cyan Pastel & Card trắng:
 * - Giao diện chào mừng ngắn gọn, súc tích, không lặp chữ thừa.
 * - Lưu trữ & khôi phục lịch sử hội thoại đa lượt giúp Gemini AI nhớ toàn bộ câu hỏi trước đó.
 */
class AiChatActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAiChatBinding
    private var buildProducts: List<Product> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CartRepository.initPreferences(applicationContext)
        enableEdgeToEdge()

        binding = ActivityAiChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val ids = intent.getStringArrayListExtra(EXTRA_BUILD_PRODUCT_IDS).orEmpty()
        val catalog = CartRepository.products.value
        buildProducts = if (ids.isNotEmpty()) {
            ids.mapNotNull { id -> catalog.firstOrNull { it.id == id } }
        } else {
            CartRepository.activeBuildProducts.value.ifEmpty {
                CartRepository.items.value.map { it.product }
            }
        }

        applyWindowInsets()
        setupActions()
        renderWelcomeAndRestoreHistory()

        intent.getStringExtra(EXTRA_INITIAL_TOPIC)?.let { topic ->
            handleQuickTopic(topic)
        }
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.aiChatRoot) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            binding.appBarAiChat.updatePadding(top = systemBars.top)
            val bottomPad = maxOf(systemBars.bottom, ime.bottom)
            binding.aiBottomInputContent.updatePadding(
                bottom = bottomPad + resources.getDimensionPixelSize(R.dimen.bottom_bar_extra_padding)
            )
            insets
        }
    }

    private fun setupActions() {
        binding.btnAiBack.setOnClickListener { finish() }

        binding.btnAiClearHistory.setOnClickListener {
            GeminiVisionClient.clearChatHistory()
            renderWelcomeAndRestoreHistory()
            LucianUiEffects.showStackedToast(this, "Đã làm mới cuộc trò chuyện AI", binding.aiChatRoot)
        }

        binding.btnTopicAnalyzeBuild.setOnClickListener { handleQuickTopic(TOPIC_ANALYZE_BUILD) }
        binding.btnTopicRecommend.setOnClickListener { handleQuickTopic(TOPIC_RECOMMEND) }
        binding.btnTopicFpsPower.setOnClickListener { handleQuickTopic(TOPIC_FPS_POWER) }
        binding.btnTopicGuide.setOnClickListener { handleQuickTopic(TOPIC_GUIDE) }
        binding.btnTopicWarrantyReturn.setOnClickListener { handleQuickTopic(TOPIC_WARRANTY_RETURN) }
        binding.btnTopicVoucher.setOnClickListener { handleQuickTopic(TOPIC_VOUCHER) }

        binding.btnSendAiQuestion.setOnClickListener { submitUserQuestion() }
        binding.etAiQuestion.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                submitUserQuestion()
                true
            } else {
                false
            }
        }
    }

    private fun renderWelcomeAndRestoreHistory() {
        binding.layoutMessagesContainer.removeAllViews()

        // Lời chào tối giản, đi thẳng vào trọng tâm
        addAiMessageCard(
            badge = "TRỢ LÝ AI",
            title = "Tư vấn Build PC & Phần cứng",
            body = AiAssistantHelper.buildWelcomeOverview(this, buildProducts),
            showActionButtons = buildProducts.isNotEmpty()
        )

        // Khôi phục toàn bộ lịch sử trò chuyện trước đó để liền mạch ngữ cảnh
        val savedTurns = GeminiVisionClient.chatHistory
        for (turn in savedTurns) {
            if (turn.isUser) {
                addUserMessageBubble(turn.text)
            } else {
                addAiMessageCard(
                    badge = turn.badge.ifBlank { "TRỢ LÝ AI" },
                    title = turn.title.ifBlank { "Phản hồi từ AI" },
                    body = turn.text,
                    showActionButtons = false
                )
            }
        }
        if (savedTurns.isNotEmpty()) {
            scrollToBottom()
        }
    }

    private fun handleQuickTopic(topicKey: String) {
        val (userQ, badge, title, body, showVoucher) = when (topicKey) {
            TOPIC_ANALYZE_BUILD -> TopicReply(
                "Phân tích cấu hình PC hiện tại của tôi",
                "PHÂN TÍCH TƯƠNG THÍCH",
                "Đánh giá cấu hình hiện tại",
                AiAssistantHelper.buildCurrentConfigAnalysis(this, buildProducts),
                false
            )
            TOPIC_RECOMMEND -> TopicReply(
                "Gợi ý cấu hình PC theo ngân sách",
                "GỢI Ý CẤU HÌNH",
                "Cấu hình tối ưu theo tầm giá",
                AiAssistantHelper.buildProductRecommendationText(this),
                false
            )
            TOPIC_FPS_POWER -> TopicReply(
                "Ước tính FPS game & điện năng tiêu thụ",
                "MÔ PHỎNG HIỆU NĂNG",
                "Ước tính FPS & Tiền điện hàng tháng",
                AiAssistantHelper.buildFpsAndElectricityAnalysis(this, buildProducts),
                false
            )
            TOPIC_GUIDE -> TopicReply(
                "Hướng dẫn nhanh cách dùng ứng dụng",
                "HƯỚNG DẪN NHANH",
                "Các tính năng chính",
                AiAssistantHelper.buildAppGuideText(),
                false
            )
            TOPIC_WARRANTY_RETURN -> TopicReply(
                "Chính sách bảo hành & đổi trả",
                "BẢO HÀNH & ĐỔI TRẢ",
                "Quy định bảo hành điện tử 36 tháng",
                AiAssistantHelper.buildWarrantyAndReturnGuide(),
                false
            )
            else -> TopicReply(
                "Các mã giảm giá đang có",
                "ƯU ĐÃI VOUCHER",
                "Mã giảm giá khả dụng",
                AiAssistantHelper.buildVoucherAdvice(this),
                true
            )
        }

        addUserMessageBubble(userQ)
        GeminiVisionClient.appendChatTurn(isUser = true, text = userQ)

        addAiMessageCard(
            badge = badge,
            title = title,
            body = body,
            showActionButtons = topicKey == TOPIC_ANALYZE_BUILD || topicKey == TOPIC_RECOMMEND,
            showVoucherButtons = showVoucher
        )
        GeminiVisionClient.appendChatTurn(isUser = false, text = body, title = title, badge = badge)
        scrollToBottom()
    }

    private data class TopicReply(
        val userQ: String,
        val badge: String,
        val title: String,
        val body: String,
        val showVoucher: Boolean
    )

    private fun submitUserQuestion() {
        val q = binding.etAiQuestion.text?.toString()?.trim().orEmpty()
        if (q.isBlank()) return

        binding.etAiQuestion.setText("")
        addUserMessageBubble(q)
        scrollToBottom()

        val buildSummary = if (buildProducts.isEmpty()) {
            "Chưa chọn linh kiện nào"
        } else {
            buildProducts.joinToString(", ") { "[${it.categoryId}] ${it.name}" }
        }

        binding.btnSendAiQuestion.isEnabled = false
        binding.btnSendAiQuestion.text = "..."

        lifecycleScope.launch {
            // Gửi câu hỏi kèm toàn bộ lịch sử hội thoại trước đó lên Gemini AI
            val geminiAnswer = GeminiVisionClient.askGeminiAdvisorText(
                context = this@AiChatActivity,
                userQuestion = q,
                currentBuildSummary = buildSummary
            )
            binding.btnSendAiQuestion.isEnabled = true
            binding.btnSendAiQuestion.text = "Gửi"

            val finalAnswer = geminiAnswer?.takeIf { it.isNotBlank() }
                ?: AiAssistantHelper.generateSmartAnswer(this@AiChatActivity, q, buildProducts)
            val badgeLabel = if (!geminiAnswer.isNullOrBlank()) {
                "GEMINI AI · ĐÃ NHỚ NGỮ CẢNH"
            } else {
                "TRỢ LÝ OFFLINE"
            }

            // Lưu cả câu hỏi và câu trả lời vào bộ nhớ hội thoại đa lượt
            GeminiVisionClient.appendChatTurn(isUser = true, text = q)
            GeminiVisionClient.appendChatTurn(
                isUser = false,
                text = finalAnswer,
                title = "Tư vấn từ AI",
                badge = badgeLabel
            )

            addAiMessageCard(
                badge = badgeLabel,
                title = "Tư vấn từ AI",
                body = finalAnswer,
                showActionButtons = true
            )
            scrollToBottom()
        }
    }

    private fun addUserMessageBubble(message: String) {
        val density = resources.displayMetrics.density
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
                marginStart = (48 * density).toInt()
            }
        }

        val card = MaterialCardView(this).apply {
            radius = 18 * density
            cardElevation = 1 * density
            strokeWidth = 0
            setCardBackgroundColor(Color.parseColor("#00ACC1"))
        }

        val tv = TextView(this).apply {
            text = message
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            val p = (13 * density).toInt()
            setPadding(p, (10 * density).toInt(), p, (10 * density).toInt())
        }

        card.addView(tv)
        wrapper.addView(card)
        binding.layoutMessagesContainer.addView(wrapper)
    }

    private fun addAiMessageCard(
        badge: String,
        title: String,
        body: String,
        showActionButtons: Boolean = false,
        showVoucherButtons: Boolean = false
    ) {
        val density = resources.displayMetrics.density
        val pad = (15 * density).toInt()

        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
                marginEnd = (20 * density).toInt()
            }
            radius = 20 * density
            cardElevation = 2 * density
            strokeWidth = (1 * density).toInt()
            strokeColor = androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.outline_soft)
            setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.surface_card))
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val tvBadge = TextView(this).apply {
            text = badge
            textSize = 10.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.brand_primary))
        }

        val tvTitle = TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.text_primary))
            setPadding(0, (2 * density).toInt(), 0, (6 * density).toInt())
        }

        val tvBody = TextView(this).apply {
            text = body
            textSize = 13.2f
            setTextColor(androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.text_secondary))
            setLineSpacing(3.5f * density, 1.05f)
        }

        container.addView(tvBadge)
        container.addView(tvTitle)
        container.addView(tvBody)

        if (showActionButtons) {
            val actionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (10 * density).toInt()
                }
            }

            val btnBuild = MaterialButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * density).toInt(), 1f)
                insetTop = 0
                insetBottom = 0
                text = "Tự Build PC"
                textSize = 11.5f
                cornerRadius = (19 * density).toInt()
                backgroundTintList = ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.cta_bg)
                )
                setTextColor(
                    androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.cta_text)
                )
                setOnClickListener { openBuildPcScreen() }
            }

            val btnVideo = MaterialButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * density).toInt(), 1f).apply {
                    marginStart = (8 * density).toInt()
                }
                insetTop = 0
                insetBottom = 0
                text = "Video hướng dẫn"
                textSize = 11.5f
                cornerRadius = (19 * density).toInt()
                backgroundTintList = ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.brand_primary_container)
                )
                setTextColor(
                    androidx.core.content.ContextCompat.getColor(this@AiChatActivity, R.color.brand_on_primary_container)
                )
                setOnClickListener { CheckoutFlowHelper.openVideoTutorial(this@AiChatActivity) }
            }

            actionRow.addView(btnBuild)
            actionRow.addView(btnVideo)
            container.addView(actionRow)
        }

        if (showVoucherButtons) {
            val voucherRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (10 * density).toInt()
                }
            }
            listOf("FREESHIP", "PCPARTS500", "BUILDPC1M").forEachIndexed { idx, code ->
                val btn = MaterialButton(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (36 * density).toInt(), 1f).apply {
                        if (idx > 0) marginStart = (6 * density).toInt()
                    }
                    insetTop = 0
                    insetBottom = 0
                    text = code
                    textSize = 10.5f
                    cornerRadius = (18 * density).toInt()
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#D7F5EE"))
                    setTextColor(Color.parseColor("#0F766E"))
                    setOnClickListener {
                        val ok = CartRepository.applyPromoCode(code)
                        val msg = if (ok) "Đã áp dụng mã $code vào Giỏ hàng!" else "Giỏ hàng chưa đủ điều kiện áp mã $code"
                        LucianUiEffects.showStackedToast(this@AiChatActivity, msg, binding.aiChatRoot, isWarning = !ok)
                    }
                }
                voucherRow.addView(btn)
            }
            container.addView(voucherRow)
        }

        card.addView(container)
        binding.layoutMessagesContainer.addView(card)
    }

    private fun openBuildPcScreen() {
        if (CartRepository.userRole.value == UserRole.GUEST) {
            LucianUiEffects.showStackedToast(
                context = this,
                message = "Vui lòng đăng nhập để dùng Tự Build PC",
                anchorOrRoot = binding.aiChatRoot,
                actionText = "Đăng nhập",
                onAction = { startActivity(Intent(this, AuthActivity::class.java)) }
            )
            return
        }
        startActivity(Intent(this, BuildPcActivity::class.java))
    }

    private fun scrollToBottom() {
        binding.scrollAiMessages.post {
            binding.scrollAiMessages.fullScroll(View.FOCUS_DOWN)
        }
    }

    companion object {
        const val EXTRA_BUILD_PRODUCT_IDS = "extra_build_product_ids"
        const val EXTRA_INITIAL_TOPIC = "extra_initial_topic"

        const val TOPIC_ANALYZE_BUILD = "ANALYZE_BUILD"
        const val TOPIC_RECOMMEND = "RECOMMEND"
        const val TOPIC_FPS_POWER = "FPS_POWER"
        const val TOPIC_GUIDE = "GUIDE"
        const val TOPIC_WARRANTY_RETURN = "WARRANTY_RETURN"
        const val TOPIC_VOUCHER = "VOUCHER"

        fun createIntent(
            context: Context,
            buildProducts: List<Product> = emptyList(),
            initialTopic: String? = null
        ): Intent {
            return Intent(context, AiChatActivity::class.java).apply {
                putStringArrayListExtra(
                    EXTRA_BUILD_PRODUCT_IDS,
                    ArrayList(buildProducts.map { it.id })
                )
                if (!initialTopic.isNullOrBlank()) {
                    putExtra(EXTRA_INITIAL_TOPIC, initialTopic)
                }
            }
        }
    }
}
