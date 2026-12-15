@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.aiconsult

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.AiBuildRecommendation
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.ConsultProfile
import com.example.applinhkiendientu.data.model.ConsultPurpose
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.repository.AiChatSessionRepository
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ActivityAiConsultBinding
import com.example.applinhkiendientu.databinding.ItemAiConsultPartRowBinding
import com.example.applinhkiendientu.ui.auth.AuthActivity
import com.example.applinhkiendientu.ui.buildpc.BuildPcActivity
import com.example.applinhkiendientu.ui.detail.ProductDetailActivity
import com.example.applinhkiendientu.ui.order.OrderPortalActivity
import com.example.applinhkiendientu.util.AiBuildAdvisorEngine
import com.example.applinhkiendientu.util.Formatters
import com.example.applinhkiendientu.util.LucianUiEffects
import com.example.applinhkiendientu.util.StyledSheetHelper
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Màn hình mới "AI Tư vấn & Chat Build PC" gồm 2 bước liền mạch:
 * - Bước 1: Giao diện Chat AI tìm nhu cầu (chip chọn nhanh + thẻ Đề xuất cấu hình AI hoàn thành).
 * - Bước 2: Giao diện Phân tích & Chi tiết cấu hình (chip mục đích đa chọn, slider ngân sách 7Tr-50Tr,
 *   4 nút ngân sách nhanh, phân tích 4 gạch đầu dòng AI, bảng 8/8 linh kiện thật từ SQLite,
 *   nút "Đưa vào Build PC" và "Thêm trọn bộ vào Giỏ").
 * - Đồng bộ 2 chiều thời gian thực với Bong bóng Chat AI qua [AiChatSessionRepository].
 */
class AiConsultActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_STEP = "extra_ai_consult_step"
        const val STEP_CHAT = 1
        const val STEP_RESULT = 2

        fun start(context: Context, initialStep: Int = STEP_CHAT) {
            val intent = Intent(context, AiConsultActivity::class.java).apply {
                putExtra(EXTRA_INITIAL_STEP, initialStep)
            }
            context.startActivity(intent)
        }
    }

    private lateinit var binding: ActivityAiConsultBinding
    private var currentStep: Int = STEP_CHAT
    private var openedDirectlyAtStep2: Boolean = false

    // Trạng thái form Bước 2 đang chỉnh sửa
    private val selectedFormPurposes = linkedSetOf<ConsultPurpose>()
    private var selectedFormResolution: String = "1080p"
    private var selectedFormBudgetMillion: Float = 18.5f

    private val chatAdapter = AiConsultChatAdapter(
        onQuickChipClick = { msgId, chipText ->
            AiChatSessionRepository.sendUserMessage(this, chipText, sourceChipMessageId = msgId)
        },
        onOpenRecommendationClick = { _ ->
            switchToStep2()
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        AiChatSessionRepository.init(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAiConsultBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupBackNavigation()
        setupStep1ChatUi()
        setupStep2ResultUi()
        observeSessionRepository()

        val targetStep = intent.getIntExtra(EXTRA_INITIAL_STEP, STEP_CHAT)
        if (targetStep == STEP_RESULT) {
            openedDirectlyAtStep2 = true
            switchToStep2(animate = false)
        } else {
            showStep1(animate = false)
        }
    }

    private fun setupWindowInsets() {
        val baseTop1 = binding.headerStep1.paddingTop
        val baseBottom1 = binding.bottomStep1InputBar.paddingBottom
        val baseTop2 = binding.headerStep2.paddingTop
        val baseBottom2 = binding.bottomStep2ActionBar.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.consultRoot) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomOffset = maxOf(bars.bottom, ime.bottom)

            binding.headerStep1.updatePadding(top = baseTop1 + bars.top)
            binding.bottomStep1InputBar.updatePadding(bottom = baseBottom1 + bottomOffset)
            binding.headerStep2.updatePadding(top = baseTop2 + bars.top)
            binding.bottomStep2ActionBar.updatePadding(bottom = baseBottom2 + bars.bottom)
            insets
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentStep == STEP_RESULT && !openedDirectlyAtStep2) {
                    showStep1(animate = true)
                } else {
                    finish()
                }
            }
        })
    }

    // ---------------------------------------------------------------------------------------------
    // BƯỚC 1: GIAO DIỆN CHAT AI TÌM NHU CẦU
    // ---------------------------------------------------------------------------------------------

    private fun setupStep1ChatUi() {
        binding.rvConsultMessages.layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = false
        }
        binding.rvConsultMessages.adapter = chatAdapter

        binding.btnStep1Back.setOnClickListener { finish() }

        binding.btnQuickOpenForm.setOnClickListener { switchToStep2() }

        binding.pillStep1Progress.setOnClickListener {
            if (AiChatSessionRepository.latestRecommendation.value != null) {
                switchToStep2()
            }
        }

        binding.btnStep1Menu.setOnClickListener {
            showStep1HeaderMenuSheet()
        }

        binding.btnQuickPromptSample.setOnClickListener {
            showSamplePromptsSheet()
        }

        val sendAction = {
            val text = binding.etConsultInput.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                binding.etConsultInput.setText("")
                hideKeyboard()
                AiChatSessionRepository.sendUserMessage(this, text)
            }
        }

        binding.btnConsultSend.setOnClickListener { sendAction() }
        binding.etConsultInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                sendAction()
                true
            } else {
                false
            }
        }
    }

    private fun showStep1HeaderMenuSheet() {
        val hasRec = AiChatSessionRepository.latestRecommendation.value != null
        val options = listOf(
            StyledSheetHelper.OptionCardItem(
                title = "📊 Mở Phân tích & Chỉnh sửa Cấu hình (Bước 2)",
                subtitle = if (hasRec) "Xem chi tiết 8 linh kiện AI đã chọn, kéo Slider đổi ngân sách & chốt đơn"
                else "Mở bảng chọn nhanh nhu cầu & kéo thanh ngân sách 7Tr - 50Tr",
                badgeText = "BƯỚC 2 · PHÂN TÍCH CẤU HÌNH",
                accentColorHex = "#0097A7"
            ),
            StyledSheetHelper.OptionCardItem(
                title = "🔄 Tạo cuộc trò chuyện tư vấn mới",
                subtitle = "Làm mới lịch sử chat hiện tại để bắt đầu tư vấn bộ PC khác",
                badgeText = "LÀM MỚI PHIÊN CHAT",
                accentColorHex = "#E11D48"
            )
        )

        StyledSheetHelper.showOptionCardsSheet(
            context = this,
            badgeText = "✨ TÙY CHỌN AI TƯ VẤN",
            title = "AI Tư Vấn Build PC",
            subtitle = "Lịch sử chat luôn được đồng bộ trực tiếp với Bong bóng AI",
            options = options
        ) { which ->
            when (which) {
                0 -> switchToStep2()
                1 -> {
                    AiChatSessionRepository.resetSession(this)
                    showToast("Đã bắt đầu phiên tư vấn AI mới!")
                }
            }
        }
    }

    private fun showSamplePromptsSheet() {
        val prompts = listOf(
            "Mình muốn build máy chơi game AAA như Cyberpunk, Elden Ring tầm 18 - 20 triệu, ưu tiên case trắng và có sẵn Wi-Fi.",
            "Tư vấn giúp mình bộ PC lập trình Android Studio, chạy máy ảo Docker mượt tầm 15 triệu.",
            "Cần dựng PC Edit Video 2K Premiere + Render Blender ngân sách khoảng 28 triệu, RAM 32GB.",
            "Build bộ máy văn phòng học tập bền mát tiết kiệm điện dưới 10 triệu."
        )
        StyledSheetHelper.showOptionCardsSheet(
            context = this,
            badgeText = "💡 GỢI Ý CÂU HỎI MẪU 1 CHẠM",
            title = "Chạm để gửi nhanh cho AI",
            subtitle = "AI sẽ trích xuất nhu cầu, ngân sách và lọc kho linh kiện ngay lập tức",
            options = prompts.mapIndexed { idx, p ->
                StyledSheetHelper.OptionCardItem(
                    title = p,
                    subtitle = "Chạm để gửi ngay vào cuộc trò chuyện",
                    badgeText = "MẪU NHU CẦU #${idx + 1}"
                )
            }
        ) { idx ->
            AiChatSessionRepository.sendUserMessage(this, prompts[idx])
        }
    }

    // ---------------------------------------------------------------------------------------------
    // BƯỚC 2: GIAO DIỆN PHÂN TÍCH & CHI TIẾT CẤU HÌNH
    // ---------------------------------------------------------------------------------------------

    private fun setupStep2ResultUi() {
        LucianUiEffects.attachSpringPress(binding.btnAnalyzeRecommend)
        LucianUiEffects.attachSpringPress(binding.btnSendToBuildPc)
        LucianUiEffects.attachSpringPress(binding.btnAddAllToCart)

        binding.btnStep2Back.setOnClickListener {
            if (openedDirectlyAtStep2) finish() else showStep1(animate = true)
        }
        binding.btnStep2ToChat.setOnClickListener {
            openedDirectlyAtStep2 = false
            showStep1(animate = true)
        }

        val purposeMap = listOf(
            ConsultPurpose.ESPORTS to binding.chipPurposeEsports,
            ConsultPurpose.GAMING_AAA to binding.chipPurposeAaa,
            ConsultPurpose.RENDER_VIDEO to binding.chipPurposeRender,
            ConsultPurpose.PROGRAMMING to binding.chipPurposeCoding,
            ConsultPurpose.OFFICE to binding.chipPurposeOffice
        )

        purposeMap.forEach { (purpose, chipView) ->
            chipView.setOnClickListener {
                if (purpose in selectedFormPurposes) {
                    if (selectedFormPurposes.size > 1) {
                        selectedFormPurposes.remove(purpose)
                    }
                } else {
                    selectedFormPurposes.add(purpose)
                }
                renderPurposeChips()
            }
        }

        val resMap = listOf(
            "1080p" to binding.chipRes1080p,
            "2K" to binding.chipRes2k,
            "4K" to binding.chipRes4k
        )
        resMap.forEach { (resCode, view) ->
            view.setOnClickListener {
                selectedFormResolution = resCode
                renderResolutionChips()
            }
        }

        binding.sliderConsultBudget.addOnChangeListener { _, value, _ ->
            selectedFormBudgetMillion = value
            binding.tvBudgetValue.text = AiBuildAdvisorEngine.formatMillionShort(value)
            renderQuickBudgetPills(value)
        }

        binding.btnBudgetUnder10.setOnClickListener { setSliderBudget(9.5f) }
        binding.btnBudget10To15.setOnClickListener { setSliderBudget(13.0f) }
        binding.btnBudget15To25.setOnClickListener { setSliderBudget(18.5f) }
        binding.btnBudgetOver25.setOnClickListener { setSliderBudget(32.0f) }

        binding.btnAnalyzeRecommend.setOnClickListener {
            triggerFormRecalculation()
        }

        binding.btnOptimizeSave.setOnClickListener {
            val lowered = ((selectedFormBudgetMillion * 0.85f) * 2f).roundToInt() / 2f
            setSliderBudget(lowered.coerceIn(7.0f, 50.0f))
            triggerFormRecalculation()
        }

        binding.btnOptimizeBoost.setOnClickListener {
            val boosted = ((selectedFormBudgetMillion * 1.15f) * 2f).roundToInt() / 2f
            setSliderBudget(boosted.coerceIn(7.0f, 50.0f))
            triggerFormRecalculation()
        }

        binding.btnSendToBuildPc.setOnClickListener {
            handleSendRecommendationToBuildPc()
        }

        binding.btnAddAllToCart.setOnClickListener {
            handleAddRecommendationToCart()
        }
    }

    private fun setSliderBudget(million: Float) {
        val snapped = (((million.coerceIn(7.0f, 50.0f)) * 2f).roundToInt() / 2f).coerceIn(7.0f, 50.0f)
        selectedFormBudgetMillion = snapped
        binding.sliderConsultBudget.value = snapped
        binding.tvBudgetValue.text = AiBuildAdvisorEngine.formatMillionShort(snapped)
        renderQuickBudgetPills(snapped)
    }

    private fun triggerFormRecalculation() {
        hideKeyboard()
        val note = binding.etConsultNote.text?.toString()?.trim().orEmpty()
        val updatedProfile = ConsultProfile(
            purposes = selectedFormPurposes.toSet().ifEmpty { setOf(ConsultPurpose.GAMING_AAA) },
            budgetMillion = selectedFormBudgetMillion,
            hasExplicitBudget = true,
            extraNote = note,
            resolution = selectedFormResolution
        )
        binding.btnAnalyzeRecommend.isEnabled = false
        binding.btnAnalyzeRecommend.text = "⚡ ĐANG PHÂN TÍCH KHO LINH KIỆN..."
        lifecycleScope.launch {
            try {
                val rec = AiChatSessionRepository.recalculateFromForm(this@AiConsultActivity, updatedProfile)
                renderRecommendationDetail(rec)
                showToast("✓ Đã tối ưu cấu hình mới (${rec.selectedProducts.size} linh kiện)!")
            } finally {
                binding.btnAnalyzeRecommend.isEnabled = true
                binding.btnAnalyzeRecommend.text = "✨ PHÂN TÍCH & ĐỀ XUẤT CẤU HÌNH"
            }
        }
    }

    private fun syncStep2FormFromProfile(profile: ConsultProfile) {
        selectedFormPurposes.clear()
        if (profile.purposes.isEmpty()) {
            selectedFormPurposes += ConsultPurpose.ESPORTS
            selectedFormPurposes += ConsultPurpose.GAMING_AAA
        } else {
            selectedFormPurposes.addAll(profile.purposes)
        }
        selectedFormResolution = profile.resolution.ifBlank { "1080p" }
        renderPurposeChips()
        renderResolutionChips()
        setSliderBudget(profile.budgetMillion)
        if (binding.etConsultNote.text?.toString().orEmpty() != profile.extraNote) {
            binding.etConsultNote.setText(profile.extraNote)
        }
    }

    private fun renderPurposeChips() {
        val map = listOf(
            Triple(ConsultPurpose.ESPORTS, binding.chipPurposeEsports, "🎮 Gaming Esports"),
            Triple(ConsultPurpose.GAMING_AAA, binding.chipPurposeAaa, "🔥 Gaming AAA / 3D"),
            Triple(ConsultPurpose.RENDER_VIDEO, binding.chipPurposeRender, "🎨 Edit Video / Render"),
            Triple(ConsultPurpose.PROGRAMMING, binding.chipPurposeCoding, "💻 Lập trình / Máy ảo"),
            Triple(ConsultPurpose.OFFICE, binding.chipPurposeOffice, "🏢 Văn phòng / Học tập")
        )
        map.forEach { (purpose, tv, baseLabel) ->
            val active = purpose in selectedFormPurposes
            styleTogglePill(tv, active, if (active) "$baseLabel ✓" else baseLabel)
        }
    }

    private fun renderResolutionChips() {
        val list = listOf(
            "1080p" to binding.chipRes1080p,
            "2K" to binding.chipRes2k,
            "4K" to binding.chipRes4k
        )
        list.forEach { (code, tv) ->
            styleTogglePill(tv, selectedFormResolution.equals(code, ignoreCase = true), code)
        }
    }

    private fun renderQuickBudgetPills(million: Float) {
        val activeIndex = when {
            million < 10.0f -> 0
            million <= 15.0f -> 1
            million <= 25.0f -> 2
            else -> 3
        }
        val pills = listOf(
            binding.btnBudgetUnder10 to "< 10Tr",
            binding.btnBudget10To15 to "10 - 15Tr",
            binding.btnBudget15To25 to "15 - 25Tr",
            binding.btnBudgetOver25 to "> 25Tr"
        )
        pills.forEachIndexed { idx, (tv, label) ->
            styleTogglePill(tv, idx == activeIndex, label)
        }
    }

    private fun styleTogglePill(tv: TextView, selected: Boolean, textLabel: String) {
        tv.text = textLabel
        tv.setBackgroundResource(
            if (selected) R.drawable.bg_auth_role_selected else R.drawable.bg_auth_role_unselected
        )
        tv.setTextColor(
            ContextCompat.getColor(
                this,
                if (selected) R.color.brand_on_primary_container else R.color.text_primary
            )
        )
        tv.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun renderRecommendationDetail(rec: AiBuildRecommendation) {
        binding.tvAiEngineSourceTag.text = rec.engineSourceLabel
        binding.tvRecBuildHeadline.text = "✨ ${rec.buildTitle}"
        binding.tvBulletMatch.text = "✓ ${rec.matchBullet}"
        binding.tvBulletReason.text = "✓ ${rec.reasonBullet}"
        binding.tvBulletCompat.text = "✓ ${rec.compatibilityBullet}"
        binding.tvBulletFps.text = "✓ ${rec.fpsBullet}"

        binding.tvStep2PartsHeader.text =
            "3. CẤU HÌNH ĐỀ XUẤT TỪ AI (${rec.selectedProducts.size}/8 LINH KIỆN)"

        val inflater = LayoutInflater.from(this)
        binding.layoutRecommendedPartsList.removeAllViews()
        rec.selectedProducts.forEachIndexed { idx, product ->
            val rowBinding = ItemAiConsultPartRowBinding.inflate(
                inflater,
                binding.layoutRecommendedPartsList,
                false
            )
            rowBinding.ivPartCategoryIcon.setImageResource(categoryIconRes(product.categoryId))
            rowBinding.tvPartShortCat.text = shortCategoryLabel(product.categoryId)
            rowBinding.tvPartProductName.text = product.name
            rowBinding.tvPartPrice.text = Formatters.vnd(this, product.price)
            rowBinding.tvPartStockStatus.text = if (product.inStock) "Sẵn hàng" else "Tạm hết"
            rowBinding.tvPartStockStatus.setTextColor(
                ContextCompat.getColor(this, if (product.inStock) R.color.success else R.color.danger)
            )
            rowBinding.rowPartItem.setOnClickListener {
                ProductDetailActivity.start(this, product.id)
            }
            binding.layoutRecommendedPartsList.addView(rowBinding.root)

            if (idx < rec.selectedProducts.lastIndex) {
                val divider = View(this).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        (0.8f * resources.displayMetrics.density).toInt().coerceAtLeast(1)
                    )
                    setBackgroundColor(ContextCompat.getColor(this@AiConsultActivity, R.color.outline_soft))
                }
                binding.layoutRecommendedPartsList.addView(divider)
            }
        }

        binding.tvStep2TotalCost.text = "Tổng: ${Formatters.vnd(this, rec.totalPrice)}"
        val diff = rec.budgetSavedVnd
        if (diff >= 0L) {
            binding.tvStep2BudgetDiff.text = "Tiết kiệm: ${Formatters.vnd(this, diff)}"
            binding.tvStep2BudgetDiff.setTextColor(ContextCompat.getColor(this, R.color.success))
        } else {
            binding.tvStep2BudgetDiff.text = "Vượt nhẹ: +${Formatters.vnd(this, abs(diff))}"
            binding.tvStep2BudgetDiff.setTextColor(ContextCompat.getColor(this, R.color.warning))
        }
    }

    // ---------------------------------------------------------------------------------------------
    // CHỐT ĐƠN: ĐƯA VÀO BUILD PC & THÊM TRỌN BỘ VÀO GIỎ
    // ---------------------------------------------------------------------------------------------

    private fun handleSendRecommendationToBuildPc() {
        if (!CartRepository.isLoggedIn) {
            promptGuestLogin("Đưa cấu hình AI vào Tự Build PC")
            return
        }
        val rec = AiChatSessionRepository.ensureRecommendationReady(this)
        val products = rec.selectedProducts.filter { it.inStock }
        if (products.isEmpty()) return

        val totalTdp = products.filter { it.categoryId != CategoryIds.PSU }.sumOf { it.tdp }
        CartRepository.updateActiveBuildProducts(products)
        CartRepository.savePcBuild(
            context = this,
            name = "✨ ${rec.buildTitle}",
            products = products,
            totalPrice = rec.totalPrice,
            totalTdp = totalTdp
        )

        // Truyền danh sách ID sang BuildPcActivity (SavedStateHandle tự nạp đủ 8 linh kiện vào BuildPcViewModel)
        val intent = Intent(this, BuildPcActivity::class.java).apply {
            putStringArrayListExtra("selected_product_ids", ArrayList(products.map { it.id }))
        }
        startActivity(intent)
    }

    private fun handleAddRecommendationToCart() {
        if (!CartRepository.isLoggedIn) {
            promptGuestLogin("Thêm trọn bộ cấu hình vào Giỏ hàng")
            return
        }
        val rec = AiChatSessionRepository.ensureRecommendationReady(this)
        val products = rec.selectedProducts.filter { it.inStock }
        if (products.isEmpty()) return

        CartRepository.addAll(products)
        showToast(
            message = "✓ Đã thêm trọn bộ ${products.size} linh kiện (${Formatters.vnd(this, rec.totalPrice)}) vào Giỏ!",
            actionText = "Đặt hàng"
        ) {
            val addr = CartRepository.savedAddresses.value.firstOrNull().orEmpty()
            startActivity(OrderPortalActivity.createCheckoutIntent(this, addr, "COD"))
        }
    }

    private fun promptGuestLogin(featureName: String) {
        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🔒 YÊU CẦU ĐĂNG NHẬP",
            title = "Đăng nhập để tiếp tục",
            subtitle = "Chức năng: $featureName",
            positiveText = "🔑 Đăng nhập / Đăng ký",
            negativeText = "Đóng",
            onPositive = {
                startActivity(Intent(this, AuthActivity::class.java))
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "✨ ĐÃ LƯU SẴN CẤU HÌNH AI CỦA BẠN",
                title = "Không bị mất lịch sử tư vấn",
                body = "Toàn bộ cuộc trò chuyện và bộ cấu hình AI vừa chọn đã được lưu lại. Sau khi đăng nhập, bạn chỉ cần chạm Bong bóng AI để chốt đơn ngay!"
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // CHUYỂN BƯỚC & QUAN SÁT STATEFLOW ĐỒNG BỘ 2 CHIỀU
    // ---------------------------------------------------------------------------------------------

    private fun showStep1(animate: Boolean) {
        currentStep = STEP_CHAT
        binding.containerStep2Result.visibility = View.GONE
        binding.containerStep1Chat.visibility = View.VISIBLE
        if (animate) {
            binding.containerStep1Chat.alpha = 0f
            binding.containerStep1Chat.animate().alpha(1f).setDuration(180L).start()
        }
    }

    private fun switchToStep2(animate: Boolean = true) {
        hideKeyboard()
        currentStep = STEP_RESULT
        syncStep2FormFromProfile(AiChatSessionRepository.currentProfile.value)
        val rec = AiChatSessionRepository.ensureRecommendationReady(this)
        renderRecommendationDetail(rec)

        binding.containerStep1Chat.visibility = View.GONE
        binding.containerStep2Result.visibility = View.VISIBLE
        if (animate) {
            binding.containerStep2Result.alpha = 0f
            binding.containerStep2Result.animate().alpha(1f).setDuration(200L).start()
        }
        binding.scrollStep2.scrollTo(0, 0)
    }

    private fun observeSessionRepository() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    AiChatSessionRepository.messages.collect { list ->
                        chatAdapter.submitList(list) {
                            if (list.isNotEmpty()) {
                                binding.rvConsultMessages.scrollToPosition(list.lastIndex)
                            }
                        }
                        val hasRec = list.any { it.recommendation != null }
                        if (hasRec) {
                            binding.tvStep1ProgressLabel.text =
                                "Bước 1 hoàn tất · Chạm để mở Bước 2 Phân tích →"
                            binding.progressStep1.setProgressCompat(100, true)
                        } else {
                            val hasPurpose = AiChatSessionRepository.currentProfile.value.purposes.isNotEmpty()
                            binding.tvStep1ProgressLabel.text =
                                "Bước 1: Trò chuyện tìm nhu cầu · Đang tư vấn"
                            binding.progressStep1.setProgressCompat(if (hasPurpose) 70 else 40, true)
                        }
                    }
                }
                launch {
                    AiChatSessionRepository.isThinking.collect { thinking ->
                        binding.layoutStep1Thinking.visibility = if (thinking) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    AiChatSessionRepository.latestRecommendation.collect { rec ->
                        if (rec != null && currentStep == STEP_RESULT) {
                            renderRecommendationDetail(rec)
                        }
                    }
                }
            }
        }
    }

    private fun categoryIconRes(categoryId: String): Int = when (categoryId) {
        CategoryIds.CPU -> R.drawable.ic_cpu
        CategoryIds.MAIN -> R.drawable.ic_mainboard
        CategoryIds.VGA -> R.drawable.ic_vga
        CategoryIds.RAM -> R.drawable.ic_ram
        CategoryIds.SSD -> R.drawable.ic_ssd
        CategoryIds.PSU -> R.drawable.ic_psu
        CategoryIds.CASE -> R.drawable.ic_case
        CategoryIds.COOLER -> R.drawable.ic_cooler
        else -> R.drawable.ic_cpu
    }

    private fun shortCategoryLabel(categoryId: String): String = when (categoryId) {
        CategoryIds.CPU -> "CPU"
        CategoryIds.MAIN -> "Main"
        CategoryIds.VGA -> "VGA"
        CategoryIds.RAM -> "RAM"
        CategoryIds.SSD -> "SSD"
        CategoryIds.PSU -> "PSU"
        CategoryIds.CASE -> "Case"
        CategoryIds.COOLER -> "Cooler"
        else -> categoryId
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        currentFocus?.windowToken?.let { token ->
            imm?.hideSoftInputFromWindow(token, 0)
        }
    }

    private fun showToast(
        message: String,
        actionText: String? = null,
        action: (() -> Unit)? = null
    ) {
        LucianUiEffects.showStackedToast(
            context = this,
            message = message,
            anchorOrRoot = binding.consultRoot,
            actionText = actionText,
            onAction = action
        )
    }
}
