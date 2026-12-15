@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.buildpc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.SimpleItemAnimator
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.BuildCategory
import com.example.applinhkiendientu.data.model.FilterHint
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.model.SuggestionSource
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ActivityBuildPcBinding
import com.example.applinhkiendientu.databinding.BottomSheetProductPickerBinding
import com.example.applinhkiendientu.ui.auth.AuthActivity
import com.example.applinhkiendientu.ui.buildpc.adapter.BuildCategoryAdapter
import com.example.applinhkiendientu.ui.buildpc.adapter.ProductPickerAdapter
import com.example.applinhkiendientu.ui.buildpc.adapter.SuggestProductAdapter
import com.example.applinhkiendientu.ui.detail.ProductDetailActivity
import com.example.applinhkiendientu.ui.widget.DraggableAiBubble
import com.example.applinhkiendientu.util.AiAssistantHelper
import com.example.applinhkiendientu.util.CheckoutFlowHelper
import com.example.applinhkiendientu.util.Formatters
import com.example.applinhkiendientu.util.LucianUiEffects
import com.example.applinhkiendientu.util.QuoteImageExporter
import com.example.applinhkiendientu.util.StoreOperationsSheetHelper
import com.example.applinhkiendientu.util.StyledSheetHelper
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import com.google.android.material.R as MR

/**
 * Màn hình "Tự Build PC".
 * Hỗ trợ:
 * - Chọn từng linh kiện theo quy tắc tương thích Socket, RAM DDR4/DDR5, Nguồn PSU >= TDP + 100W, Kích thước ATX/mATX.
 * - Gợi ý cấu hình mẫu 1 chạm (Preset Văn phòng, Gaming, Đồ họa 2K).
 * - Lưu nhiều bản cấu hình & Mở lại cấu hình đã lưu.
 * - Xuất bảng báo giá chi tiết & Sao chép vào bộ nhớ tạm (Clipboard).
 */
class BuildPcActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBuildPcBinding
    private val viewModel: BuildPcViewModel by viewModels()

    private val categoryAdapter = BuildCategoryAdapter(
        onChooseClick = { category -> viewModel.onChooseClicked(category.id) },
        onRemoveClick = { category -> viewModel.removeProduct(category.id) },
        onProductDetailClick = { category ->
            category.selectedProduct?.let { prod ->
                ProductDetailActivity.start(this, prod.id)
            }
        }
    )

    private val suggestAdapter = SuggestProductAdapter(
        onProductClick = { product -> viewModel.selectProduct(product) }
    )

    private var pickerDialog: BottomSheetDialog? = null
    private var lastDisplayedTotal: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Bắt buộc phải đăng nhập (Main hoặc Khách hàng) mới được phép Tự Build PC
        if (!CartRepository.isLoggedIn) {
            startActivity(Intent(this, AuthActivity::class.java))
            finish()
            return
        }
        enableEdgeToEdge()
        binding = ActivityBuildPcBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupToolbar()
        setupRecyclerViews()
        setupActions()
        observeViewModel()

        // Ẩn nút AI tĩnh và gắn Bong bóng Chat AI có thể kéo di chuyển tự do ở góc màn hình
        binding.btnBuildAiAdvisor.visibility = View.GONE
        DraggableAiBubble.attach(binding.root, bottomMarginDp = 130) {
            AiAssistantHelper.showAssistantDialog(
                context = this,
                currentBuildProducts = viewModel.selectedProductsList
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // Nếu người dùng vừa bấm "Đưa vào Build PC" từ màn hình Chi tiết sản phẩm
        CartRepository.pendingBuildProduct.value?.let { pending ->
            CartRepository.setPendingBuildProduct(null)
            viewModel.selectProduct(pending)
        }
    }

    override fun onDestroy() {
        pickerDialog?.dismiss()
        pickerDialog = null
        super.onDestroy()
    }

    private fun setupWindowInsets() {
        val baseBottomPadding = binding.bottomBarContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.appBar.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.bottomBarContent.updatePadding(bottom = baseBottomPadding + bars.bottom)
            insets
        }

        binding.bottomBar.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (binding.scrollContent.paddingBottom != v.height) {
                binding.scrollContent.updatePadding(bottom = v.height)
            }
        }
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_reset -> {
                    confirmReset()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupRecyclerViews() {
        binding.rvCategories.apply {
            adapter = categoryAdapter
            (itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        }
        binding.rvSuggestions.adapter = suggestAdapter
    }

    private fun setupActions() {
        binding.btnAddToCart.setOnClickListener { viewModel.addBuildToCart(forceIgnoreMissing = false) }
        binding.btnOrderNow.setOnClickListener { viewModel.orderBuildDirectly(forceIgnoreMissing = false) }

        // Trợ lý AI ngay trong màn hình Tự Build PC
        binding.btnBuildAiAdvisor.setOnClickListener {
            AiAssistantHelper.showAssistantDialog(
                context = this,
                currentBuildProducts = viewModel.selectedProductsList
            )
        }

        // 3 nút chọn nhanh Cấu hình mẫu (Preset PC Builds)
        binding.btnPresetOffice.setOnClickListener {
            viewModel.applyPresetBuild(BuildPcViewModel.PRESET_OFFICE)
        }
        binding.btnPresetGaming.setOnClickListener {
            viewModel.applyPresetBuild(BuildPcViewModel.PRESET_GAMING)
        }
        binding.btnPresetWorkstation.setOnClickListener {
            viewModel.applyPresetBuild(BuildPcViewModel.PRESET_WORKSTATION)
        }

        // Lưu hoặc mở cấu hình đã lưu
        binding.btnSaveBuild.setOnClickListener {
            showSaveOrLoadBuildDialog()
        }

        // Xuất bảng báo giá cấu hình
        binding.btnExportQuote.setOnClickListener {
            showExportQuoteDialog()
        }

        // Bảng tính Trả góp 0% số cuộn mượt (Lucian #423)
        binding.btnBuildInstallment.setOnClickListener {
            val state = viewModel.uiState.value
            StoreOperationsSheetHelper.showInstallmentSimulatorSheet(
                context = this,
                totalAmount = state.totalPrice,
                itemTitle = "Cấu hình Tự Build PC (${state.buildProgress} linh kiện)"
            )
        }

        // Chụp ảnh / Nhận diện linh kiện AI để kiểm tra nhãn & thêm nhanh vào Build PC
        binding.btnBuildCameraLens.setOnClickListener {
            com.example.applinhkiendientu.ui.lens.HardwareLensActivity.start(this)
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect { render(it) } }
                launch { viewModel.events.collect { handleEvent(it) } }
            }
        }
    }

    private fun render(state: BuildPcUiState) = with(binding) {
        categoryAdapter.submitList(state.categories)

        // ----- Header tiến độ (Rule 1: buildProgress) -----
        tvProgress.text = getString(R.string.build_pc_progress, state.buildProgress, state.totalCount)
        tvRequiredProgress.text = getString(
            R.string.build_pc_required_progress, state.requiredSelectedCount, state.requiredCount
        )
        val percent = if (state.totalCount == 0) 0 else state.buildProgress * 100 / state.totalCount
        progressBuild.setProgressCompat(percent, true)

        tvPowerInfo.text = if (state.totalTdp > 0) {
            getString(R.string.build_pc_power_info, state.totalTdp, state.recommendedPsuWattage)
        } else {
            getString(R.string.build_pc_power_empty)
        }

        // ----- Bottom bar: Bật ngay khi chọn >= 1 linh kiện; nếu thiếu thiết yếu sẽ nhắc khi bấm -----
        if (lastDisplayedTotal < 0L) {
            tvTotalPrice.text = Formatters.vnd(this@BuildPcActivity, state.totalPrice)
        } else {
            LucianUiEffects.animateNumberRoll(
                textView = tvTotalPrice,
                fromValue = lastDisplayedTotal,
                toValue = state.totalPrice
            ) { v -> Formatters.vnd(this@BuildPcActivity, v) }
        }
        lastDisplayedTotal = state.totalPrice
        btnAddToCart.isEnabled = state.canAddToCart
        btnOrderNow.isEnabled = state.canAddToCart
        when {
            !state.canAddToCart -> {
                tvCartHint.text = "Hãy chọn ít nhất 1 linh kiện (hỗ trợ mua lẻ nâng cấp hoặc lắp trọn bộ)"
                tvCartHint.setTextColor(MaterialColors.getColor(tvCartHint, MR.attr.colorOnSurfaceVariant))
            }
            state.isFullEssentialBuild -> {
                tvCartHint.setText(R.string.build_pc_cart_ready)
                tvCartHint.setTextColor(ContextCompat.getColor(this@BuildPcActivity, R.color.success))
            }
            else -> {
                val missingCount = state.requiredCount - state.requiredSelectedCount
                tvCartHint.text = "Đang chọn ${state.buildProgress} món (còn thiếu $missingCount bộ phận thiết yếu - bấm mua nếu đã có sẵn)"
                tvCartHint.setTextColor(ContextCompat.getColor(this@BuildPcActivity, R.color.warning))
            }
        }

        // ----- Linh kiện đề xuất (Rule 3) -----
        suggestAdapter.submitList(state.suggestions) {
            rvSuggestions.scrollToPosition(0)
        }
        val hasSuggestions = state.suggestions.isNotEmpty()
        rvSuggestions.visibility = if (hasSuggestions) View.VISIBLE else View.GONE
        tvSuggestEmpty.visibility = if (hasSuggestions) View.GONE else View.VISIBLE
        tvSuggestSubtitle.text = when (val source = state.suggestionSource) {
            SuggestionSource.Default -> getString(R.string.build_pc_suggest_default)
            is SuggestionSource.FromMainboard ->
                getString(R.string.build_pc_suggest_from_main, source.mainboard.name)
            is SuggestionSource.FromCpu ->
                getString(R.string.build_pc_suggest_from_cpu, source.cpu.name)
            is SuggestionSource.NextMissing ->
                getString(R.string.build_pc_suggest_next, getString(source.category.nameRes))
            SuggestionSource.Completed -> null
        }
        tvSuggestSubtitle.visibility = if (tvSuggestSubtitle.text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    private fun handleEvent(event: BuildPcEvent) {
        when (event) {
            is BuildPcEvent.OpenPicker -> showProductPicker(event)

            is BuildPcEvent.ProductSelected -> {
                if (event.removedByConflict.isEmpty()) {
                    showMessage(getString(R.string.msg_selected, event.product.name))
                } else {
                    val removedNames = event.removedByConflict.joinToString(", ") { it.name }
                    showMessage(
                        getString(R.string.msg_conflict_removed, removedNames, event.product.name),
                        duration = Snackbar.LENGTH_LONG
                    )
                }
            }

            is BuildPcEvent.ProductRemoved -> showMessage(
                message = getString(R.string.msg_removed, event.product.name),
                actionText = getString(R.string.msg_undo),
                action = { viewModel.selectProduct(event.product) }
            )

            is BuildPcEvent.OutOfStock ->
                showMessage(getString(R.string.msg_out_of_stock, event.product.name))

            is BuildPcEvent.MissingRequired -> {
                val names = event.categories.joinToString(", ") { getString(it.nameRes) }
                showMessage(getString(R.string.msg_missing_required, names))
            }

            is BuildPcEvent.ConfirmMissingEssentials -> {
                showConfirmMissingEssentialsDialog(event.missingCategories, event.isDirectOrder)
            }

            is BuildPcEvent.OpenDirectCheckout -> {
                showDirectOrderCheckoutDialog(event.products, event.totalPrice)
            }

            is BuildPcEvent.AddedToCart -> showMessage(
                getString(
                    R.string.msg_added_to_cart,
                    event.itemCount,
                    Formatters.vnd(this, event.totalPrice)
                ),
                duration = Snackbar.LENGTH_LONG
            )

            is BuildPcEvent.PresetApplied -> showMessage(
                "Đã áp dụng ${event.presetName} (${event.itemCount} linh kiện tương thích)"
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Xác nhận khi chưa đủ linh kiện thiết yếu & Đặt hàng trực tiếp từ Tự Build PC
    // ---------------------------------------------------------------------------------------------

    private fun showConfirmMissingEssentialsDialog(
        missing: List<BuildCategory>,
        isDirectOrder: Boolean
    ) {
        val missingNames = missing.joinToString(", ") {
            if (it.nameRes != 0) getString(it.nameRes) else it.name
        }
        val actionLabel = if (isDirectOrder) "Đặt hàng ngay" else "Thêm vào giỏ"

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "⚠️ SMART BUILD CHECKER · LINH KIỆN THIẾT YẾU",
            title = "Lưu ý: Chưa chọn đủ 5 bộ phận thiết yếu",
            subtitle = "Hỗ trợ mua lẻ linh kiện nâng cấp hoặc chọn thêm cho đủ bộ PC",
            positiveText = "✅ Vẫn $actionLabel (Tôi đã có sẵn)",
            negativeText = "Chọn thêm linh kiện",
            onPositive = {
                if (isDirectOrder) {
                    viewModel.orderBuildDirectly(forceIgnoreMissing = true)
                } else {
                    viewModel.addBuildToCart(forceIgnoreMissing = true)
                }
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "🔍 CÁC BỘ PHẬN THIẾT YẾU ĐANG THIẾU (${missing.size} MÓN)",
                title = missingNames,
                body = "• Nếu bạn ĐÃ CÓ SẴN các bộ phận này ở nhà và chỉ cần mua các món đang chọn để nâng cấp máy, hãy bấm nút '✅ Vẫn $actionLabel (Tôi đã có sẵn)' bên dưới.\n" +
                    "• Nếu bạn đang lắp máy mới hoàn toàn, hãy bấm 'Chọn thêm linh kiện' để xem danh sách đề xuất tương thích.",
                bgColorHex = "#FEF3C7",
                strokeColorHex = "#F59E0B",
                badgeColorHex = "#B45309"
            )
        }
    }

    private fun showDirectOrderCheckoutDialog(products: List<Product>, @Suppress("UNUSED_PARAMETER") totalPrice: Long) {
        CartRepository.addAll(products)
        CheckoutFlowHelper.startCheckoutFlow(
            context = this,
            onOrderSuccess = { order ->
                showMessage("Đã đặt đơn hàng ${order.id} (${Formatters.vnd(this, order.totalAmount)}) thành công!")
            }
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Lưu / Mở cấu hình đã lưu & Xuất bảng báo giá
    // ---------------------------------------------------------------------------------------------

    private fun showSaveOrLoadBuildDialog() {
        val savedList = CartRepository.savedBuilds.value
        val currentSelected = viewModel.selectedProductsList

        val options = mutableListOf(
            StyledSheetHelper.OptionCardItem(
                title = "💾 Lưu cấu hình PC đang chọn hiện tại",
                subtitle = "Đang chọn ${currentSelected.size} linh kiện · Tổng: ${Formatters.vnd(this, viewModel.uiState.value.totalPrice)}",
                badgeText = "THAO TÁC NHANH",
                accentColorHex = "#059669"
            )
        )
        savedList.forEachIndexed { idx, build ->
            options += StyledSheetHelper.OptionCardItem(
                title = "📂 ${build.name}",
                subtitle = "${Formatters.vnd(this, build.totalPrice)} · TDP ${build.totalTdp}W · Lưu lúc: ${build.createdAt}",
                badgeText = "BẢN LƯU #${idx + 1} (${build.productIds.size} LINH KIỆN)",
                accentColorHex = "#1D4ED8"
            )
        }

        StyledSheetHelper.showOptionCardsSheet(
            context = this,
            badgeText = "💾 PC CONFIGURATION ARCHIVE",
            title = "Quản lý Cấu hình PC Đã lưu (${savedList.size})",
            subtitle = "Lưu cấu hình mới hoặc chạm vào bản lưu để nạp lại 1 chạm",
            options = options
        ) { which ->
            if (which == 0) {
                promptSaveCurrentBuild()
            } else {
                val chosen = savedList[which - 1]
                viewModel.loadBuildByProductIds(chosen.productIds, chosen.name)
            }
        }
    }

    private fun promptSaveCurrentBuild() {
        val currentSelected = viewModel.selectedProductsList
        if (currentSelected.isEmpty()) {
            showMessage("Hãy chọn ít nhất 1 linh kiện trước khi lưu cấu hình!")
            return
        }
        val state = viewModel.uiState.value
        var etName: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "💾 SAVE CUSTOM PC BUILD",
            title = "Lưu Cấu hình PC Hiện tại",
            subtitle = "${currentSelected.size} linh kiện · Tổng giá: ${Formatters.vnd(this, state.totalPrice)}",
            positiveText = "💾 Lưu cấu hình",
            negativeText = "Hủy",
            onPositive = {
                val saved = CartRepository.savePcBuild(
                    context = this,
                    name = etName?.text?.toString().orEmpty(),
                    products = currentSelected,
                    totalPrice = state.totalPrice,
                    totalTdp = state.totalTdp
                )
                showMessage("Đã lưu cấu hình: ${saved.name}")
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "📋 TÓM TẮT LINH KIỆN SẼ LƯU",
                title = "Tổng TDP: ${state.totalTdp}W · Nguồn đề xuất ≥ ${state.recommendedPsuWattage}W",
                body = currentSelected.joinToString("\n") { "• [${it.categoryId}] ${it.name}" }
            )
            etName = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Đặt tên cấu hình (vd: PC Gaming Đồ họa của tôi)"
            )
        }
    }

    private fun showExportQuoteDialog() {
        val state = viewModel.uiState.value
        val selected = state.categories.filter { it.isSelected }
        if (selected.isEmpty()) {
            showMessage("Chưa có linh kiện nào trong cấu hình để xuất báo giá.")
            return
        }

        val quoteText = buildString {
            appendLine("=== BẢNG BÁO GIÁ CẤU HÌNH PC PARTS ===")
            selected.forEachIndexed { idx, cat ->
                val p = cat.selectedProduct!!
                appendLine("${idx + 1}. [${cat.name}] ${p.name}")
                appendLine("   Giá: ${Formatters.vnd(this@BuildPcActivity, p.price)} · BH ${p.warrantyMonths}T")
            }
            appendLine("--------------------------------------")
            appendLine("• Số linh kiện đã chọn: ${state.buildProgress}/${state.totalCount}")
            appendLine("• Công suất tiêu thụ (TDP): ${state.totalTdp}W (Nguồn đề xuất ≥ ${state.recommendedPsuWattage}W)")
            appendLine("• TỔNG THÀNH TIỀN: ${Formatters.vnd(this@BuildPcActivity, state.totalPrice)}")
        }

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "📄 OFFICIAL PC QUOTE GENERATOR",
            title = "Bảng Báo Giá Cấu Hình PC Parts",
            subtitle = "Đã chọn ${state.buildProgress}/${state.totalCount} linh kiện · Tổng: ${Formatters.vnd(this, state.totalPrice)}",
            positiveText = "📤 Chia sẻ báo giá",
            negativeText = "Đóng",
            neutralText = "📋 Sao chép vào Bộ nhớ tạm (Copy)",
            onNeutral = {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("PC Quote", quoteText))
                showMessage("Đã sao chép bảng báo giá vào bộ nhớ tạm!")
            },
            onPositive = {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, quoteText)
                }
                startActivity(Intent.createChooser(sendIntent, "Chia sẻ cấu hình PC"))
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "⚡ TỔNG QUAN CẤU HÌNH & CÔNG SUẤT",
                title = "Tổng tiền: ${Formatters.vnd(this, state.totalPrice)}",
                body = "Công suất TDP: ${state.totalTdp}W · Nguồn PSU khuyến nghị: ≥ ${state.recommendedPsuWattage}W",
                bgColorHex = "#13141C",
                strokeColorHex = "#2E3042",
                badgeColorHex = "#B7A4FF",
                darkThemeCard = true
            )

            // Nút xuất Bảng Báo Giá ra file Ảnh PNG vào Thư viện Ảnh
            val d = resources.displayMetrics.density
            val btnSavePng = MaterialButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (46 * d).toInt()
                ).apply {
                    bottomMargin = (12 * d).toInt()
                }
                insetTop = 0
                insetBottom = 0
                text = "🖼 Lưu Bảng Báo Giá ra Ảnh PNG (Thư viện Ảnh)"
                textSize = 12.5f
                setTypeface(typeface, Typeface.BOLD)
                cornerRadius = (13 * d).toInt()
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#119C72"))
                setTextColor(Color.WHITE)
                setOnClickListener {
                    val customerName = CartRepository.currentUser.value?.fullName ?: "Khách hàng PC Parts"
                    val res = QuoteImageExporter.exportPcBuildQuotePng(
                        context = this@BuildPcActivity,
                        selectedCategories = selected,
                        totalPrice = state.totalPrice,
                        totalTdp = state.totalTdp,
                        recommendedPsu = state.recommendedPsuWattage,
                        customerName = customerName
                    )
                    if (res.success) {
                        showMessage("✓ Đã xuất ảnh Báo giá PNG vào: ${res.displayPath}")
                    } else {
                        showMessage("Không thể lưu ảnh PNG: ${res.displayPath}")
                    }
                }
            }
            LucianUiEffects.attachSpringPress(btnSavePng)
            container.addView(btnSavePng)

            selected.forEachIndexed { idx, cat ->
                val p = cat.selectedProduct!!
                StyledSheetHelper.addHighlightCard(
                    context = this,
                    container = container,
                    badge = "#${idx + 1} · ${cat.name.uppercase()} · BH ${p.warrantyMonths} THÁNG",
                    title = p.name,
                    body = "Đơn giá: ${Formatters.vnd(this, p.price)} · Mã SP: ${p.id.uppercase()}"
                )
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Bottom sheet chọn linh kiện
    // ---------------------------------------------------------------------------------------------

    private fun showProductPicker(event: BuildPcEvent.OpenPicker) {
        pickerDialog?.dismiss()

        val sheet = BottomSheetProductPickerBinding.inflate(layoutInflater)
        val dialog = BottomSheetDialog(this, R.style.ThemeOverlay_App_BottomSheetDialog)
        val categoryName = getString(event.category.nameRes)

        sheet.tvPickerTitle.text = getString(R.string.picker_title, categoryName)
        sheet.tvPickerCount.text = getString(R.string.picker_count, event.products.size)

        if (event.hints.isEmpty()) {
            sheet.layoutFilterHint.visibility = View.GONE
        } else {
            sheet.layoutFilterHint.visibility = View.VISIBLE
            sheet.tvFilterHints.text = event.hints.joinToString("\n") { formatHint(it) }
        }

        val adapter = ProductPickerAdapter(event.category.selectedProduct?.id) { product ->
            viewModel.selectProduct(product)
            if (product.inStock) dialog.dismiss()
        }
        sheet.rvPickerProducts.adapter = adapter
        adapter.submitList(event.products)

        val isEmpty = event.products.isEmpty()
        sheet.rvPickerProducts.visibility = if (isEmpty) View.GONE else View.VISIBLE
        sheet.tvPickerEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE

        dialog.setContentView(sheet.root)
        dialog.behavior.apply {
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
        dialog.setOnDismissListener { if (pickerDialog === dialog) pickerDialog = null }
        dialog.show()
        pickerDialog = dialog
    }

    private fun formatHint(hint: FilterHint): String = when (hint) {
        is FilterHint.Socket ->
            getString(R.string.picker_hint_socket, hint.socket, hint.sourceProduct.name)
        is FilterHint.RamType ->
            getString(R.string.picker_hint_ram, hint.ramType, hint.sourceProduct.name)
        is FilterHint.MinWattage ->
            getString(R.string.picker_hint_min_watt, hint.minWattage)
        is FilterHint.MaxTdp ->
            getString(R.string.picker_hint_max_tdp, hint.maxTdp, hint.psu.name)
        is FilterHint.FormFactor ->
            "• Kích thước chuẩn ${hint.formFactor} (theo ${hint.sourceProduct.name})"
    }

    private fun showMessage(
        message: String,
        duration: Int = Snackbar.LENGTH_SHORT,
        actionText: String? = null,
        action: (() -> Unit)? = null
    ) {
        val sheetHost = pickerDialog?.takeIf { it.isShowing }
            ?.findViewById<View>(MR.id.coordinator)
        if (sheetHost != null) {
            val snackbar = Snackbar.make(sheetHost, message, duration)
            if (actionText != null && action != null) {
                snackbar.setAction(actionText) { action() }
            }
            snackbar.show()
            return
        }
        LucianUiEffects.showStackedToast(
            context = this,
            message = message,
            anchorOrRoot = binding.root,
            actionText = actionText,
            onAction = action,
            durationMs = if (duration == Snackbar.LENGTH_LONG) 5200L else 4200L
        )
    }

    private fun confirmReset() {
        StyledSheetHelper.showAnimatedDeleteSheet(
            context = this,
            title = getString(R.string.msg_reset_confirm_title),
            description = "${getString(R.string.msg_reset_confirm_body)}\nMẹo: Bạn có thể bấm '💾 Lưu / Mở' trước khi làm mới để giữ lại danh sách linh kiện.",
            confirmText = "Làm mới toàn bộ",
            cancelText = getString(R.string.action_cancel)
        ) {
            viewModel.resetBuild()
        }
    }
}
