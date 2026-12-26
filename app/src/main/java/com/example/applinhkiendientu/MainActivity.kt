@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.applinhkiendientu.data.model.AssemblyOption
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.Order
import com.example.applinhkiendientu.data.model.OrderStatus
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ActivityMainBinding
import com.example.applinhkiendientu.ui.auth.AuthActivity
import com.example.applinhkiendientu.ui.buildpc.BuildPcActivity
import com.example.applinhkiendientu.ui.detail.ProductDetailActivity
import com.example.applinhkiendientu.ui.home.CartAdapter
import com.example.applinhkiendientu.ui.home.HomeCategoryAdapter
import com.example.applinhkiendientu.ui.home.HomeProductAdapter
import com.example.applinhkiendientu.ui.home.OrderAdapter
import com.example.applinhkiendientu.ui.home.WarrantyAdapter
import com.example.applinhkiendientu.ui.widget.DraggableAiBubble
import com.example.applinhkiendientu.ui.widget.RevenueChartView
import com.example.applinhkiendientu.util.AdminDashboardHelper
import com.example.applinhkiendientu.util.AiAssistantHelper
import com.example.applinhkiendientu.util.CheckoutFlowHelper
import com.example.applinhkiendientu.util.Formatters
import com.example.applinhkiendientu.util.LucianUiEffects
import com.example.applinhkiendientu.util.StoreOperationsSheetHelper
import com.example.applinhkiendientu.util.StyledSheetHelper
import com.example.applinhkiendientu.util.ZaloContactHelper
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/**
 * Màn hình chính PC Parts nâng cấp toàn diện theo bộ giao diện Lucian UX/UI & Báo cáo Đợt 2:
 * - Phân quyền 4 vai trò: Main (`main` / `Abc123`), Nhân viên (`nhanvien` / `Nv1234`), Khách hàng, Khách vãng lai.
 * - Tích hợp SQLite bền vững, Quét mã QR/Barcode Laser, POS đa sản phẩm, Phiếu nhập kho Nhà cung cấp,
 *   Quản lý khóa/cấp tài khoản Nhân viên, Hồ sơ cá nhân, Giỏ hàng chọn lẻ từng món, Trả góp 0%,
 *   Flash Sale Combo, Băng chuyền thương hiệu (#421), Thống kê số cuộn (#426), FAQ Accordion (#424),
 *   Stacked Toast có nút Hoàn tác (#435) & Xác nhận xóa hiệu ứng thùng rác (#436).
 */
class MainActivity : AppCompatActivity() {

    private enum class SortMode { DEFAULT, PRICE_ASC, PRICE_DESC, IN_STOCK_ONLY }

    private lateinit var binding: ActivityMainBinding

    private var selectedCategoryId: String? = null
    private var filterFavoritesOnly: Boolean = false
    private var searchQuery: String = ""
    private var orderSearchQuery: String = ""
    private var sortMode: SortMode = SortMode.DEFAULT
    private var selectedOrderStatus: OrderStatus? = null
    private var lastCartTotalPrice: Long = 0L
    private var currentBannerSlide: Int = 0

    private val categoryAdapter = HomeCategoryAdapter { catId, isFavOnly ->
        selectedCategoryId = catId
        filterFavoritesOnly = isFavOnly
        applyProductFilters()
    }

    private val productAdapter = HomeProductAdapter(
        onProductClick = { product ->
            ProductDetailActivity.start(this, product.id)
        },
        onAddCartClick = { product -> handleAddProductToCart(product) },
        onWishlistToggle = { product, isFav ->
            showMessage(
                if (isFav) "♥ Đã lưu ${product.name} vào Yêu thích"
                else "Đã bỏ ${product.name} khỏi Yêu thích"
            )
        }
    )

    private val cartAdapter = CartAdapter(
        onToggleSelectClick = { item ->
            CartRepository.toggleCartItemSelection(item.product.id)
        },
        onPlusClick = { item -> CartRepository.changeQuantity(item.product.id, +1) },
        onMinusClick = { item -> CartRepository.changeQuantity(item.product.id, -1) },
        onRemoveClick = { item ->
            val removedProd = item.product
            val removedQty = item.quantity
            CartRepository.remove(removedProd.id)
            showMessage(
                message = "Đã xóa ${removedProd.name} khỏi giỏ",
                actionText = "Hoàn tác",
                action = { CartRepository.add(removedProd, removedQty) }
            )
        }
    )

    private val orderAdapter = OrderAdapter(
        isMainAdminProvider = { CartRepository.isStaffOrMain },
        onCancelClick = { order -> handleCancelOrder(order) },
        onReturnClick = { order -> handleRequestReturnOrder(order) },
        onAdvanceClick = { order ->
            val newStatus = CartRepository.advanceOrderStatus(order.id)
            if (newStatus != null) {
                val msg = if (newStatus == OrderStatus.RETURNED) {
                    "Đã duyệt trả hàng đơn ${order.id} & hoàn lại số lượng vào kho!"
                } else {
                    "Đơn ${order.id} đã chuyển sang: ${newStatus.label}"
                }
                showMessage(msg)
            }
        }
    )

    private val warrantyAdapter = WarrantyAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        CartRepository.initPreferences(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupHeaderAndSearch()
        setupHomeFiltersAndLists()
        setupCartSection()
        setupOrdersSection()
        setupWarrantyAndSettingsSection()
        setupBottomNavigation()
        observeRepository()

        applyProductFilters()
        refreshWarrantyList("")

        // Animate 3-column rolling stats (#426)
        LucianUiEffects.animateNumberRoll(
            binding.tvStatProducts,
            fromValue = 10L,
            toValue = CartRepository.products.value.size.toLong(),
            durationMs = 900L
        ) { "$it+" }

        binding.btnAiAssistantQuick.visibility = View.GONE
        DraggableAiBubble.attach(binding.main, bottomMarginDp = 96) {
            AiAssistantHelper.showAssistantDialog(
                context = this,
                onOpenBuildPc = { openBuildPcScreen() }
            )
        }
    }

    private fun setupWindowInsets() {
        val d = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.appBarMain.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.bottomNav.updatePadding(bottom = bars.bottom)
            val lp = binding.cardFloatingBottomNav.layoutParams as? androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams
            if (lp != null) {
                lp.bottomMargin = (14 * d).toInt() + bars.bottom
                binding.cardFloatingBottomNav.layoutParams = lp
            }
            insets
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Header, Tìm kiếm, Quét mã QR & Quản trị Main / Nhân viên
    // ---------------------------------------------------------------------------------------------

    private fun setupHeaderAndSearch() {
        LucianUiEffects.attachSpringPress(binding.cardBuildPcBanner)
        LucianUiEffects.attachSpringPress(binding.cardFeatFlashCombo)
        LucianUiEffects.attachSpringPress(binding.cardFeatInstallment)
        LucianUiEffects.attachSpringPress(binding.btnQrScanner)
        LucianUiEffects.attachSpringPress(binding.btnAiCameraLens)
        LucianUiEffects.attachSpringPress(binding.btnHeaderNotifyCircle)
        LucianUiEffects.attachSpringPress(binding.btnFilterCircle)

        binding.btnHeaderNotifyCircle.setOnClickListener {
            when {
                CartRepository.isStaffOrMain -> showAdminNotificationsDialog()
                CartRepository.isLoggedIn -> switchSection(R.id.nav_cart)
                else -> promptGuestToLogin("Giỏ hàng & Thông báo đơn hàng")
            }
        }

        binding.tabModeShop.setOnClickListener {
            showSectionView(R.id.nav_home)
        }
        binding.tabModeBuildPc.setOnClickListener {
            openBuildPcScreen()
        }

        binding.btnRoleSwitch.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                navigateToAuth()
            } else {
                showQuickSettingsDialog()
            }
        }

        binding.btnSettingsQuick.setOnClickListener {
            showQuickSettingsDialog()
        }

        binding.btnQrScanner.setOnClickListener {
            openQrScanner()
        }

        binding.btnAiCameraLens.setOnClickListener {
            com.example.applinhkiendientu.ui.lens.HardwareLensActivity.start(this)
        }

        binding.btnAdminNotifications.setOnClickListener {
            showAdminNotificationsDialog()
        }

        binding.btnGuestGoLogin.setOnClickListener {
            navigateToAuth()
        }

        val triggerBannerCta: () -> Unit = {
            when (currentBannerSlide) {
                0 -> openBuildPcScreen()
                1 -> com.example.applinhkiendientu.ui.lens.HardwareLensActivity.start(this)
                else -> StoreOperationsSheetHelper.showFlashComboSheet(
                    context = this,
                    onRequireLogin = { promptGuestToLogin("Mua Combo Khuyến mãi Flash Sale") },
                    onAddedCombo = { msg ->
                        showMessage(msg, actionText = "Mở giỏ") { switchSection(R.id.nav_cart) }
                    }
                )
            }
        }
        binding.cardBuildPcBanner.setOnClickListener { triggerBannerCta() }
        binding.btnStartBuildPc.setOnClickListener { triggerBannerCta() }
        binding.dotSlide1.setOnClickListener { applyBannerSlide(0) }
        binding.dotSlide2.setOnClickListener { applyBannerSlide(1) }
        binding.dotSlide3.setOnClickListener { applyBannerSlide(2) }
        applyBannerSlide(0, animate = false)

        // Lưới tính năng nhanh Lucian #420: Flash Sale Combo & Trả góp 0% (#423)
        binding.cardFeatFlashCombo.setOnClickListener {
            StoreOperationsSheetHelper.showFlashComboSheet(
                context = this,
                onRequireLogin = { promptGuestToLogin("Mua Combo Khuyến mãi Flash Sale") },
                onAddedCombo = { msg ->
                    showMessage(msg, actionText = "Mở giỏ") { switchSection(R.id.nav_cart) }
                }
            )
        }

        binding.cardFeatInstallment.setOnClickListener {
            val cartOrSampleTotal = CartRepository.subtotal.takeIf { it > 0L } ?: 21_520_000L
            val title = if (CartRepository.subtotal > 0L) "Giỏ hàng hiện tại của bạn" else "Dàn PC Gaming Mẫu (~21.5tr)"
            StoreOperationsSheetHelper.showInstallmentSimulatorSheet(this, cartOrSampleTotal, title)
        }

        // Nghiệp vụ Quản trị Main & Nhân viên
        binding.btnAdminAddProduct.setOnClickListener { showAdminAddProductDialog() }

        binding.btnAdminRestock.setOnClickListener {
            StoreOperationsSheetHelper.showSupplierStockInSheet(this) { msg ->
                showMessage(msg)
            }
        }

        binding.btnAdminPosCounter.setOnClickListener {
            StoreOperationsSheetHelper.showMultiItemPosSheet(this) { order ->
                showMessage(
                    message = "Đã lập hóa đơn POS ${order.id} (${Formatters.vnd(this, order.totalAmount)})",
                    actionText = "Hóa đơn",
                    action = { CheckoutFlowHelper.showOrderFullInvoiceDialog(this, order) }
                )
            }
        }

        binding.btnAdminSoldOrdersStats.setOnClickListener {
            CheckoutFlowHelper.showAdminSoldOrdersStatsDialog(this)
        }

        binding.btnAdminManageUsers.setOnClickListener {
            if (CartRepository.userRole.value != UserRole.MAIN) {
                showMessage("Chỉ Quản trị viên mới có quyền Quản lý & Khóa tài khoản!", isWarning = true)
            } else {
                StoreOperationsSheetHelper.showAccountManagementSheet(this) { msg ->
                    showMessage(msg)
                }
            }
        }

        setupAdminDashboardControls()

        binding.etSearch.doAfterTextChanged { editable ->
            searchQuery = editable?.toString()?.trim().orEmpty()
            applyProductFilters()
        }
    }

    private fun setupAdminDashboardControls() {
        val openOrdersAction = { switchSection(R.id.nav_orders) }
        val openStockAction = {
            AdminDashboardHelper.showLowStockInventorySheet(
                context = this,
                products = CartRepository.products.value,
                onOpenSupplierReceipt = {
                    StoreOperationsSheetHelper.showSupplierStockInSheet(this) { msg -> showMessage(msg) }
                },
                onQuickRestockAll = {
                    val count = CartRepository.restockLowInventory()
                    showMessage("Đã nhập nhanh +20 tồn kho cho $count mã linh kiện sắp hết!")
                },
                onSelectProduct = { product ->
                    ProductDetailActivity.start(this, product.id)
                }
            )
        }

        binding.btnAdminOrdersQuick.setOnClickListener { openOrdersAction() }
        binding.tileAdminKpiPending.setOnClickListener { openOrdersAction() }
        binding.btnAdminStockQuick.setOnClickListener { openStockAction() }
        binding.tileAdminKpiStock.setOnClickListener { openStockAction() }
        binding.btnAdminWarrantyQuick.setOnClickListener { switchSection(R.id.nav_warranty) }

        fun styleSegmentedButtons(buttons: List<TextView>, activeIndex: Int) {
            val activeText = ContextCompat.getColor(this, R.color.brand_on_primary)
            val inactiveText = ContextCompat.getColor(this, R.color.text_secondary)
            buttons.forEachIndexed { idx, tv ->
                val active = idx == activeIndex
                tv.setBackgroundResource(
                    if (active) R.drawable.bg_auth_tab_selected else R.drawable.bg_auth_tab_unselected
                )
                tv.setTextColor(if (active) activeText else inactiveText)
            }
        }

        val modeButtons = listOf(
            binding.btnChartModeBar,
            binding.btnChartModeLine,
            binding.btnChartModeDonut
        )
        val rangeButtons = listOf(
            binding.btnChartRange7d,
            binding.btnChartRange30d
        )

        binding.btnChartModeBar.setOnClickListener {
            styleSegmentedButtons(modeButtons, 0)
            binding.chartAdminRevenue.setChartMode(RevenueChartView.ChartMode.BAR)
        }
        binding.btnChartModeLine.setOnClickListener {
            styleSegmentedButtons(modeButtons, 1)
            binding.chartAdminRevenue.setChartMode(RevenueChartView.ChartMode.LINE)
        }
        binding.btnChartModeDonut.setOnClickListener {
            styleSegmentedButtons(modeButtons, 2)
            binding.chartAdminRevenue.setChartMode(RevenueChartView.ChartMode.DONUT)
        }

        binding.btnChartRange7d.setOnClickListener {
            styleSegmentedButtons(rangeButtons, 0)
            binding.chartAdminRevenue.setTimeRange(RevenueChartView.TimeRange.DAYS_7)
        }
        binding.btnChartRange30d.setOnClickListener {
            styleSegmentedButtons(rangeButtons, 1)
            binding.chartAdminRevenue.setTimeRange(RevenueChartView.TimeRange.DAYS_30)
        }

        binding.chartAdminRevenue.onDaySelected = { pt ->
            renderSelectedDayBox(pt)
        }
        binding.chartAdminRevenue.onSliceSelected = { slice ->
            renderSelectedCategorySliceBox(slice)
        }

        val openDetailBoxAction: (View) -> Unit = {
            if (binding.chartAdminRevenue.chartMode == RevenueChartView.ChartMode.DONUT) {
                CheckoutFlowHelper.showAdminSoldOrdersStatsDialog(this)
            } else {
                val pt = binding.chartAdminRevenue.getSelectedDayPoint()
                if (pt != null) {
                    AdminDashboardHelper.showDayDetailBottomSheet(
                        context = this,
                        point = pt,
                        allOrders = CartRepository.orders.value,
                        onOpenAllOrdersTab = { switchSection(R.id.nav_orders) }
                    )
                }
            }
        }
        binding.cardAdminDayDetail.setOnClickListener(openDetailBoxAction)
        binding.btnAdminDayMore.setOnClickListener(openDetailBoxAction)
    }

    private fun renderSelectedDayBox(pt: RevenueChartView.DayPoint) {
        val amountVnd = (pt.millionVnd * 1_000_000L).toLong()
        binding.tvAdminDayTitle.text = "${pt.fullDateLabel} · ${Formatters.vnd(this, amountVnd)}"
        binding.btnAdminDayMore.text = "Chi tiết →"
        binding.tvAdminDaySub.text = "${pt.orderCount} đơn bán ra · Bán chạy: ${pt.topProduct}"
        binding.tvAdminDayOrders.text = pt.orderSummaries.take(2).joinToString("\n") { "• $it" }
    }

    private fun renderSelectedCategorySliceBox(slice: RevenueChartView.CategorySlice) {
        val pctInt = kotlin.math.round(slice.percent).toInt()
        binding.tvAdminDayTitle.text = "Danh mục ${slice.label} ($pctInt%) · ${Formatters.vnd(this, slice.amountVnd)}"
        binding.btnAdminDayMore.text = "Báo cáo →"
        val matchingCount = CartRepository.products.value.count { it.categoryId == slice.categoryId }
        binding.tvAdminDaySub.text = "Đóng góp $pctInt% tổng doanh thu · Hiện có $matchingCount mã sản phẩm"
        val sampleItems = CartRepository.products.value
            .filter { it.categoryId == slice.categoryId }
            .take(2)
            .joinToString("\n") { "• ${it.name} (${Formatters.vnd(this, it.price)})" }
        binding.tvAdminDayOrders.text = sampleItems.ifBlank { "• Chạm để xem báo cáo doanh thu chi tiết" }
    }

    private fun openQrScanner() {
        StoreOperationsSheetHelper.showQrScannerSheet(
            context = this,
            onFoundWarrantySerial = { serial ->
                switchSection(R.id.nav_warranty)
                binding.etWarrantySearch.setText(serial)
                refreshWarrantyList(serial)
            },
            onMessage = { msg -> showMessage(msg) }
        )
    }

    private fun applyBannerSlide(index: Int, animate: Boolean = true) {
        currentBannerSlide = index.mod(3)
        val d = resources.displayMetrics.density

        val updateContent = {
            when (currentBannerSlide) {
                0 -> {
                    binding.layoutBannerBg.setBackgroundResource(R.drawable.bg_banner_mint_pastel)
                    binding.tvBannerBadge.text = "AI Builder"
                    binding.tvBannerTitle.text = "Tự Build PC\nChuẩn Tương Thích"
                    binding.tvBannerDesc.text = "Tự lọc Socket, RAM DDR5 & Nguồn PSU"
                    binding.btnStartBuildPc.text = "Build PC ngay"
                    binding.ivBannerIcon.setImageResource(R.drawable.ic_cpu)
                    binding.ivBannerIcon.setColorFilter(Color.parseColor("#008999"))
                }
                1 -> {
                    binding.layoutBannerBg.setBackgroundResource(R.drawable.bg_banner_peach_pastel)
                    binding.tvBannerBadge.text = "AI Vision"
                    binding.tvBannerTitle.text = "Quét Linh Kiện\nBằng Camera AI"
                    binding.tvBannerDesc.text = "Nhận diện model, giá & nhãn Nghị định 43"
                    binding.btnStartBuildPc.text = "Quét AI Lens"
                    binding.ivBannerIcon.setImageResource(R.drawable.ic_qr_scan)
                    binding.ivBannerIcon.setColorFilter(Color.parseColor("#D97706"))
                }
                else -> {
                    binding.layoutBannerBg.setBackgroundResource(R.drawable.bg_banner_lavender_pastel)
                    binding.tvBannerBadge.text = "15% Off"
                    binding.tvBannerTitle.text = "Ưu Đãi Combo\n& Trả Góp 0%"
                    binding.tvBannerDesc.text = "Giảm ngay 15% bộ nâng cấp Gaming"
                    binding.btnStartBuildPc.text = "Xem ưu đãi"
                    binding.ivBannerIcon.setImageResource(R.drawable.ic_vga)
                    binding.ivBannerIcon.setColorFilter(Color.parseColor("#7C3AED"))
                }
            }

            val dots = listOf(binding.dotSlide1, binding.dotSlide2, binding.dotSlide3)
            dots.forEachIndexed { idx, dot ->
                val active = idx == currentBannerSlide
                val lp = dot.layoutParams
                lp.width = ((if (active) 18 else 6) * d).toInt()
                lp.height = (6 * d).toInt()
                dot.layoutParams = lp
                dot.setBackgroundResource(
                    if (active) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive
                )
            }
        }

        if (animate) {
            binding.cardBuildPcBanner.animate()
                .alpha(0.72f)
                .setDuration(110L)
                .withEndAction {
                    updateContent()
                    binding.cardBuildPcBanner.animate().alpha(1f).setDuration(180L).start()
                }
                .start()
        } else {
            updateContent()
        }
    }

    private fun setupHomeFiltersAndLists() {
        binding.rvHomeCategories.layoutManager =
            androidx.recyclerview.widget.LinearLayoutManager(
                this,
                androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL,
                false
            )
        binding.rvHomeCategories.adapter = categoryAdapter

        binding.rvHomeProducts.layoutManager =
            androidx.recyclerview.widget.GridLayoutManager(this, 2)
        binding.rvHomeProducts.adapter = productAdapter

        binding.btnCategoriesViewAll.setOnClickListener {
            selectedCategoryId = null
            filterFavoritesOnly = false
            searchQuery = ""
            binding.etSearch.setText("")
            categoryAdapter.selectCategory(null, false)
            applyProductFilters()
        }

        binding.chipGroupCategory.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: R.id.chipAll
            filterFavoritesOnly = checkedId == R.id.chipFavorites
            selectedCategoryId = when (checkedId) {
                R.id.chipCpu -> CategoryIds.CPU
                R.id.chipMain -> CategoryIds.MAIN
                R.id.chipRam -> CategoryIds.RAM
                R.id.chipVga -> CategoryIds.VGA
                R.id.chipSsd -> CategoryIds.SSD
                R.id.chipPsu -> CategoryIds.PSU
                R.id.chipCase -> CategoryIds.CASE
                R.id.chipCooler -> CategoryIds.COOLER
                else -> null
            }
            categoryAdapter.selectCategory(selectedCategoryId, filterFavoritesOnly)
            applyProductFilters()
        }

        val cycleSortAction: () -> Unit = {
            sortMode = when (sortMode) {
                SortMode.DEFAULT -> SortMode.PRICE_ASC
                SortMode.PRICE_ASC -> SortMode.PRICE_DESC
                SortMode.PRICE_DESC -> SortMode.IN_STOCK_ONLY
                SortMode.IN_STOCK_ONLY -> SortMode.DEFAULT
            }
            val labelRes = when (sortMode) {
                SortMode.DEFAULT -> R.string.sort_default
                SortMode.PRICE_ASC -> R.string.sort_price_asc
                SortMode.PRICE_DESC -> R.string.sort_price_desc
                SortMode.IN_STOCK_ONLY -> R.string.sort_in_stock
            }
            binding.btnSortPrice.setText(labelRes)
            applyProductFilters()
        }

        binding.btnSortPrice.setOnClickListener { cycleSortAction() }
        binding.btnFilterCircle.setOnClickListener {
            cycleSortAction()
            showMessage("Bộ lọc: ${binding.btnSortPrice.text}")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tab 2: Giao diện Giỏ hàng chọn lẻ từng món, Sổ địa chỉ, Kho Voucher & Thanh toán
    // ---------------------------------------------------------------------------------------------

    private fun setupCartSection() {
        binding.rvCartItems.adapter = cartAdapter

        binding.btnCartGoBuild.setOnClickListener {
            openBuildPcScreen()
        }

        binding.btnCartSelectAll.setOnClickListener {
            val allSelected = CartRepository.items.value.all { it.isSelected }
            CartRepository.selectAllCartItems(!allSelected)
        }

        binding.btnSelectAddressBook.setOnClickListener {
            showAddressBookDialog()
        }

        binding.btnSelectVoucher.setOnClickListener {
            showVoucherPickerDialog()
        }

        binding.chipGroupAssembly.setOnCheckedStateChangeListener { _, checkedIds ->
            val isShopAssembled = checkedIds.firstOrNull() == R.id.chipAssemblyShop
            val opt = if (isShopAssembled) {
                AssemblyOption.SHOP_ASSEMBLED
            } else {
                AssemblyOption.UNBOXED_SELF_BUILD
            }
            CartRepository.setAssemblyOption(opt)
            binding.btnWatchAssemblyVideo.visibility =
                if (isShopAssembled) View.GONE else View.VISIBLE
            renderCartSummary()
        }

        binding.btnWatchAssemblyVideo.setOnClickListener {
            CheckoutFlowHelper.openVideoTutorial(this)
        }

        binding.btnApplyPromo.setOnClickListener {
            val code = binding.etPromoCode.text?.toString().orEmpty()
            if (CartRepository.applyPromoCode(code)) {
                showMessage("✓ Đã áp dụng mã giảm giá ${CartRepository.appliedPromoCode.value}!")
            } else {
                LucianUiEffects.shakeError(binding.etPromoCode)
                showMessage("Mã chưa đủ điều kiện áp dụng (Bấm 'Kho Voucher' để chọn mã)", isWarning = true)
            }
            renderCartSummary()
        }

        // Xóa sạch giỏ hàng với hiệu ứng Thùng rác bật nắp Lucian #436 + Hoàn tác #435
        binding.btnClearCart.setOnClickListener {
            val snapshot = CartRepository.items.value
            if (snapshot.isEmpty()) return@setOnClickListener
            StyledSheetHelper.showAnimatedDeleteSheet(
                context = this,
                title = "Làm trống giỏ hàng?",
                description = "Toàn bộ ${snapshot.sumOf { it.quantity }} linh kiện đang chọn trong giỏ hàng sẽ bị gỡ bỏ.",
                confirmText = "Xóa giỏ hàng",
                cancelText = "Giữ lại"
            ) {
                CartRepository.clear()
                showMessage(
                    message = "Đã làm trống giỏ hàng",
                    actionText = "Hoàn tác",
                    action = {
                        snapshot.forEach { CartRepository.add(it.product, it.quantity) }
                    }
                )
            }
        }

        binding.btnPlaceOrder.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Đặt đơn hàng")
                return@setOnClickListener
            }
            if (CartRepository.selectedCartItems.isEmpty()) {
                showMessage("Vui lòng tick chọn ít nhất 1 sản phẩm trong giỏ để thanh toán!", isWarning = true)
                return@setOnClickListener
            }
            val address = binding.etShippingAddress.text?.toString()?.trim().orEmpty()
            val paymentMethod = when {
                binding.chipPayMomo.isChecked -> "MoMo"
                binding.chipPayVnpay.isChecked -> "VNPay"
                else -> "COD"
            }
            CheckoutFlowHelper.startCheckoutFlow(
                context = this,
                initialAddress = address,
                initialPaymentMethod = paymentMethod,
                onOrderSuccess = { order ->
                    showMessage(
                        message = "🎉 Đặt hàng thành công ${order.id} (${Formatters.vnd(this, order.totalAmount)})!",
                        actionText = getString(R.string.nav_orders),
                        action = { switchSection(R.id.nav_orders) }
                    )
                    switchSection(R.id.nav_orders)
                }
            )
        }
    }

    private fun showAddressBookDialog() {
        val addresses = CartRepository.savedAddresses.value
        val options = addresses.mapIndexed { idx, addr ->
            StyledSheetHelper.OptionCardItem(
                title = "📍 $addr",
                subtitle = "Chạm để chọn làm địa chỉ nhận hàng cho đơn này",
                badgeText = "ĐỊA CHỈ ĐÃ LƯU #${idx + 1}",
                accentColorHex = "#6A57F2"
            )
        } + StyledSheetHelper.OptionCardItem(
            title = "➕ Thêm địa chỉ nhận hàng mới...",
            subtitle = "Lưu thêm địa chỉ nhà riêng, văn phòng hoặc ký túc xá",
            badgeText = "THÊM MỚI",
            accentColorHex = "#119C72"
        )

        StyledSheetHelper.showOptionCardsSheet(
            context = this,
            badgeText = "📍 SHIPPING ADDRESS BOOK",
            title = "Sổ Địa chỉ Nhận hàng (${addresses.size})",
            subtitle = "Chọn địa chỉ giao hàng nhanh hoặc thêm địa chỉ mới",
            options = options
        ) { which ->
            if (which < addresses.size) {
                binding.etShippingAddress.setText(addresses[which])
                showMessage("Đã chọn địa chỉ giao hàng!")
            } else {
                promptAddNewAddress()
            }
        }
    }

    private fun promptAddNewAddress() {
        var etAddr: TextInputEditText? = null
        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "➕ ADD SHIPPING ADDRESS",
            title = "Thêm Địa chỉ Nhận hàng Mới",
            subtitle = "Địa chỉ sẽ được lưu vào Sổ địa chỉ cá nhân của bạn",
            positiveText = "💾 Lưu & Chọn địa chỉ này",
            negativeText = getString(R.string.action_cancel),
            onPositive = {
                val text = etAddr?.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    CartRepository.addShippingAddress(this, text)
                    binding.etShippingAddress.setText(text)
                    showMessage("Đã lưu địa chỉ mới vào Sổ địa chỉ")
                }
            }
        ) { container, _ ->
            etAddr = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Nhập địa chỉ đầy đủ (Số nhà, Đường, Phường/Xã, Tỉnh/TP)"
            )
        }
    }

    private fun showVoucherPickerDialog() {
        val options = listOf(
            StyledSheetHelper.OptionCardItem(
                title = "🚚 Mã FREESHIP · Miễn phí vận chuyển 30.000 đ",
                subtitle = "Áp dụng cho mọi đơn hàng linh kiện trên toàn quốc",
                badgeText = "FREESHIP TOÀN QUỐC",
                accentColorHex = "#119C72"
            ),
            StyledSheetHelper.OptionCardItem(
                title = "🎁 Mã PCPARTS500 · Giảm ngay 500.000 đ",
                subtitle = "Áp dụng cho đơn hàng có tổng giá trị từ 1.000.000 đ trở lên",
                badgeText = "HOT DEAL -500K",
                accentColorHex = "#6A57F2"
            ),
            StyledSheetHelper.OptionCardItem(
                title = "🔥 Mã BUILDPC1M · Giảm ngay 1.000.000 đ",
                subtitle = "Áp dụng cho đơn hàng hoặc cấu hình Tự Build PC từ 15.000.000 đ",
                badgeText = "SUPER VOUCHER -1 TRIỆU",
                accentColorHex = "#D6731E"
            )
        )
        val codes = arrayOf(
            CartRepository.PROMO_CODE_FREESHIP,
            CartRepository.PROMO_CODE_500K,
            CartRepository.PROMO_CODE_1M
        )

        StyledSheetHelper.showOptionCardsSheet(
            context = this,
            badgeText = "🎁 PC PARTS VOUCHER CENTER",
            title = "Kho Voucher Khuyến mãi",
            subtitle = "Chạm vào thẻ Voucher để " +
                    "" +
                    "áp dụng giảm giá tự động vào giỏ hàng",
            options = options
        ) { which ->
            val code = codes[which]
            binding.etPromoCode.setText(code)
            if (CartRepository.applyPromoCode(code)) {
                showMessage("✓ Đã áp dụng mã $code thành công!")
            } else {
                showMessage("Giỏ hàng hiện chưa đủ giá trị tối thiểu cho mã $code", isWarning = true)
            }
            renderCartSummary()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tab 3: Giao diện Đơn hàng (Phân tách theo tài khoản Khách hàng + Tìm kiếm & Quét mã)
    // ---------------------------------------------------------------------------------------------

    private fun setupOrdersSection() {
        binding.rvOrders.adapter = orderAdapter

        binding.etOrderSearch.doAfterTextChanged { editable ->
            orderSearchQuery = editable?.toString()?.trim().orEmpty()
            renderOrdersList()
        }

        binding.btnOrderQrScan.setOnClickListener {
            openQrScanner()
        }

        binding.btnOrderReorderLatest.setOnClickListener {
            val latest = CartRepository.getVisibleOrdersForCurrentUser().firstOrNull()
            if (latest == null) {
                showMessage("Chưa có đơn hàng nào để mua lại.", isWarning = true)
                return@setOnClickListener
            }
            var addedCount = 0
            latest.items.forEach { ci ->
                if (ci.product.inStock) {
                    CartRepository.add(ci.product, ci.quantity)
                    addedCount += ci.quantity
                }
            }
            if (addedCount > 0) {
                showMessage(
                    message = "Đã thêm lại $addedCount sản phẩm từ đơn ${latest.id} vào giỏ",
                    actionText = "Mở giỏ",
                    action = { switchSection(R.id.nav_cart) }
                )
            } else {
                showMessage("Các sản phẩm trong đơn ${latest.id} hiện tạm hết hàng.", isWarning = true)
            }
        }

        binding.btnOrderExportReport.setOnClickListener {
            if (CartRepository.isStaffOrMain) {
                CheckoutFlowHelper.showAdminSoldOrdersStatsDialog(this)
            } else {
                val latest = CartRepository.getVisibleOrdersForCurrentUser().firstOrNull()
                if (latest != null) {
                    CheckoutFlowHelper.showOrderFullInvoiceDialog(this, latest)
                } else {
                    showMessage("Chưa có hóa đơn đơn hàng nào.", isWarning = true)
                }
            }
        }

        binding.btnOrderZaloShop.setOnClickListener {
            ZaloContactHelper.openShopZalo(this, binding.main)
        }

        binding.chipGroupOrderStatus.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: R.id.chipOrderAll
            selectedOrderStatus = when (checkedId) {
                R.id.chipOrderPending -> OrderStatus.PENDING
                R.id.chipOrderShipping -> OrderStatus.SHIPPING
                R.id.chipOrderCompleted -> OrderStatus.COMPLETED
                R.id.chipOrderReturn -> OrderStatus.RETURN_REQUESTED
                R.id.chipOrderCancelled -> OrderStatus.CANCELLED
                else -> null
            }
            renderOrdersList()
        }
    }

    private fun handleCancelOrder(order: Order) {
        StyledSheetHelper.showAnimatedDeleteSheet(
            context = this,
            title = "Hủy đơn hàng ${order.id}?",
            description = "Đơn hàng '${order.summaryTitle}' trị giá ${Formatters.vnd(this, order.totalAmount)} đang chờ xử lý. Khi hủy, số lượng linh kiện sẽ được hoàn trả tự động về kho.",
            confirmText = "Xác nhận hủy đơn",
            cancelText = "Giữ lại đơn"
        ) {
            if (CartRepository.cancelOrder(order.id)) {
                showMessage("Đã hủy đơn hàng ${order.id} và hoàn trả tồn kho!")
            }
        }
    }

    private fun handleRequestReturnOrder(order: Order) {
        var etReason: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🔄 RETURN & REFUND REQUEST",
            title = "Yêu cầu Trả hàng Đơn ${order.id}",
            subtitle = "Gửi thông báo trực tiếp tới Quản trị viên (Main) để duyệt hoàn tiền",
            positiveText = "📨 Gửi yêu cầu trả hàng",
            negativeText = getString(R.string.action_cancel),
            onPositive = {
                val reason = etReason?.text?.toString().orEmpty()
                if (CartRepository.requestOrderReturn(order.id, reason)) {
                    showMessage("Đã gửi yêu cầu trả hàng đơn ${order.id}! Main đã nhận được thông báo.")
                }
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "🛡 QUY TRÌNH ĐỔI TRẢ & HOÀN TIỀN",
                title = "Đơn hàng: ${order.summaryTitle}",
                body = "• Tổng giá trị hoàn dự kiến: ${Formatters.vnd(this, order.totalAmount)}\n" +
                    "• Yêu cầu sẽ hiển thị ngay tại mục '🔔 Thông báo' của Quản trị viên / Nhân viên."
            )
            etReason = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Nhập lý do trả hàng (vd: Lỗi kỹ thuật / Muốn đổi nâng cấp dòng cao hơn)",
                initialValue = "Muốn đổi nâng cấp lên dòng linh kiện cao hơn",
                singleLine = false
            )
        }
    }

    private fun showAdminNotificationsDialog() {
        val list = CartRepository.adminNotifications.value
        CartRepository.markAllNotificationsRead()
        binding.btnAdminNotifications.text = "TB (${list.size})"

        if (list.isEmpty()) {
            showMessage("Chưa có thông báo nào từ khách hàng.")
            return
        }

        val options = list.mapIndexed { idx, n ->
            StyledSheetHelper.OptionCardItem(
                title = n.title,
                subtitle = "${n.message}\n🕒 Thời gian: ${n.createdAt}",
                badgeText = "THÔNG BÁO #${idx + 1} · MÃ ĐƠN ${n.orderId ?: "HỆ THỐNG"}",
                accentColorHex = if (n.title.contains("trả hàng", ignoreCase = true) || n.title.contains("Cảnh báo", ignoreCase = true)) "#D93A55" else "#6A57F2"
            )
        }

        StyledSheetHelper.showOptionCardsSheet(
            context = this,
            badgeText = "🔔 STORE NOTIFICATION CENTER",
            title = "Thông báo Đơn hàng & Kho (${list.size})",
            subtitle = "Chạm vào thông báo để chuyển tới đơn hàng cần xử lý",
            options = options,
            neutralText = "📋 Mở Quản lý Toàn bộ Đơn hàng",
            onNeutral = { switchSection(R.id.nav_orders) }
        ) { which ->
            val targetOrder = list[which].orderId
            if (targetOrder != null) {
                switchSection(R.id.nav_orders)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tab 4: Hồ sơ cá nhân (Mục 10.12), Bảo hành điện tử & Cài đặt
    // ---------------------------------------------------------------------------------------------

    private fun setupWarrantyAndSettingsSection() {
        binding.rvWarrantyResults.adapter = warrantyAdapter

        binding.btnEditProfile.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Chỉnh sửa Hồ sơ cá nhân")
            } else {
                showEditProfileSheet()
            }
        }

        binding.btnWarrantySearch.setOnClickListener {
            val query = binding.etWarrantySearch.text?.toString().orEmpty()
            refreshWarrantyList(query)
        }

        binding.etWarrantySearch.doAfterTextChanged { editable ->
            refreshWarrantyList(editable?.toString().orEmpty())
        }

        binding.btnWarrantyScanCamera.setOnClickListener {
            openQrScanner()
        }

        binding.btnWarrantyMyDevices.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Xem nhanh thiết bị bảo hành của tôi")
                return@setOnClickListener
            }
            val myDevices = CartRepository.getWarrantiesForCurrentUser()
            if (myDevices.isEmpty()) {
                showMessage("Chưa có thiết bị bảo hành nào gắn với tài khoản của bạn.", isWarning = true)
            } else {
                warrantyAdapter.submitList(myDevices)
                binding.tvWarrantyInstruction.visibility = View.GONE
                showMessage("✓ Đã tải ${myDevices.size} thiết bị bảo hành của bạn")
            }
        }

        binding.btnCreateWarrantyTicket.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Tạo phiếu tiếp nhận bảo hành")
            } else {
                showCreateWarrantyIntakeDialog()
            }
        }

        binding.btnSettingsZaloShop.setOnClickListener {
            ZaloContactHelper.openShopZalo(this, binding.main)
        }

        binding.btnToggleThemeMode.setOnClickListener {
            val isDark = CartRepository.toggleThemeMode(this)
            showMessage(if (isDark) "🌙 Đã bật Giao diện Tối" else "☀ Đã bật Giao diện Sáng")
        }

        binding.btnChangePassword.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Đổi mật khẩu")
            } else {
                showChangePasswordDialog()
            }
        }

        binding.btnSwitchAccount.setOnClickListener {
            navigateToAuth()
        }

        binding.btnLogout.setOnClickListener {
            CartRepository.logout()
            navigateToAuth()
        }
    }

    private fun showEditProfileSheet() {
        val user = CartRepository.currentUser.value ?: return
        var etFullName: TextInputEditText? = null
        var etPhone: TextInputEditText? = null
        var etEmail: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "👤 HỒ SƠ CÁ NHÂN",
            title = "Chỉnh sửa Hồ sơ Cá nhân",
            subtitle = "Tài khoản: ${user.username} · Vai trò: ${user.role.displayName}",
            positiveText = "💾 Lưu hồ sơ",
            negativeText = "Hủy",
            onPositive = {
                val err = CartRepository.updateCurrentUserProfile(
                    fullName = etFullName?.text?.toString().orEmpty(),
                    phone = etPhone?.text?.toString().orEmpty(),
                    email = etEmail?.text?.toString().orEmpty()
                )
                if (err != null) {
                    showMessage(err, isWarning = true)
                } else {
                    renderUserRoleUI(CartRepository.userRole.value)
                    showMessage("✓ Đã lưu Hồ sơ cá nhân thành công!")
                }
            }
        ) { container, _ ->
            etFullName = StyledSheetHelper.addStyledInput(this, container, "Họ và tên", user.fullName)
            etPhone = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Số điện thoại nhận hàng & bảo hành",
                user.phone,
                InputType.TYPE_CLASS_PHONE
            )
            etEmail = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Email nhận hóa đơn điện tử",
                user.email,
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            )
        }
    }

    private fun showCreateWarrantyIntakeDialog() {
        val user = CartRepository.currentUser.value
        var etCustomer: TextInputEditText? = null
        var etPhone: TextInputEditText? = null
        var etSerial: TextInputEditText? = null
        var etProduct: TextInputEditText? = null
        var etIssue: TextInputEditText? = null
        var etCondition: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🛡 TRUNG TÂM BẢO HÀNH",
            title = "Tạo Phiếu Tiếp nhận Bảo hành",
            subtitle = "Kích hoạt ngay mã tra cứu bảo hành điện tử 36 tháng",
            positiveText = "✅ Tạo phiếu tiếp nhận",
            negativeText = getString(R.string.action_cancel),
            onPositive = {
                val record = CartRepository.createWarrantyIntakeTicket(
                    customerName = etCustomer?.text?.toString().orEmpty(),
                    customerPhone = etPhone?.text?.toString().orEmpty(),
                    serialNumber = etSerial?.text?.toString().orEmpty(),
                    productName = etProduct?.text?.toString()?.ifBlank { "Linh kiện PC" }.orEmpty(),
                    issueDescription = etIssue?.text?.toString().orEmpty(),
                    deviceCondition = etCondition?.text?.toString().orEmpty()
                )
                refreshWarrantyList(binding.etWarrantySearch.text?.toString().orEmpty())
                showMessage("Đã lưu phiếu tiếp nhận bảo hành Serial: ${record.serialNumber}")
            }
        ) { container, _ ->
            etCustomer = StyledSheetHelper.addStyledInput(this, container, "Họ tên khách hàng", user?.fullName.orEmpty())
            etPhone = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Số điện thoại liên hệ",
                user?.phone.orEmpty(),
                InputType.TYPE_CLASS_PHONE
            )
            etSerial = StyledSheetHelper.addStyledInput(this, container, "Số Serial linh kiện (vd: NV2500-26101508)")
            etProduct = StyledSheetHelper.addStyledInput(this, container, "Tên linh kiện (vd: Kingston NV2 500GB)")
            etIssue = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Mô tả lỗi (vd: Không nhận ổ cứng khi khởi động BIOS)",
                singleLine = false
            )
            etCondition = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Tình trạng / Phụ kiện kèm theo",
                "Không trầy xước · Đầy đủ hộp & tem bảo hành"
            )
        }
    }

    private fun refreshWarrantyList(query: String) {
        val clean = query.trim()
        val results = CartRepository.lookupWarranty(clean)
        warrantyAdapter.submitList(results)

        if (clean.length < 3) {
            binding.tvWarrantyInstruction.visibility = View.VISIBLE
            binding.tvWarrantyInstruction.text =
                "Nhập SĐT, Mã đơn hoặc bấm 'Quét Sê-ri' / 'Của tôi' để tra cứu bảo hành 36 tháng."
        } else if (results.isEmpty()) {
            binding.tvWarrantyInstruction.visibility = View.VISIBLE
            binding.tvWarrantyInstruction.text =
                "Không tìm thấy phiếu bảo hành khớp với \"$clean\"."
        } else {
            binding.tvWarrantyInstruction.visibility = View.GONE
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Điều hướng BottomNavigationView
    // ---------------------------------------------------------------------------------------------

    private fun setupBottomNavigation() {
        LucianUiEffects.attachSpringPress(binding.navSlotHome)
        LucianUiEffects.attachSpringPress(binding.navSlotBuild)
        LucianUiEffects.attachSpringPress(binding.navSlotCart)
        LucianUiEffects.attachSpringPress(binding.navSlotOrders)
        LucianUiEffects.attachSpringPress(binding.navSlotWarranty)

        binding.navSlotHome.setOnClickListener { switchSection(R.id.nav_home) }
        binding.navSlotBuild.setOnClickListener { openBuildPcScreen() }
        binding.navSlotCart.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Giỏ hàng & Đặt đơn")
            } else {
                switchSection(R.id.nav_cart)
            }
        }
        binding.navSlotOrders.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Theo dõi Đơn hàng")
            } else {
                switchSection(R.id.nav_orders)
            }
        }
        binding.navSlotWarranty.setOnClickListener { switchSection(R.id.nav_warranty) }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    showSectionView(R.id.nav_home)
                    true
                }
                R.id.nav_build_pc -> {
                    openBuildPcScreen()
                    false
                }
                R.id.nav_cart -> {
                    if (!CartRepository.isLoggedIn) {
                        promptGuestToLogin("Giỏ hàng & Đặt đơn")
                        false
                    } else {
                        showSectionView(R.id.nav_cart)
                        true
                    }
                }
                R.id.nav_orders -> {
                    if (!CartRepository.isLoggedIn) {
                        promptGuestToLogin("Theo dõi Đơn hàng")
                        false
                    } else {
                        showSectionView(R.id.nav_orders)
                        true
                    }
                }
                R.id.nav_warranty -> {
                    showSectionView(R.id.nav_warranty)
                    true
                }
                else -> false
            }
        }
    }

    private fun switchSection(navId: Int) {
        binding.bottomNav.selectedItemId = navId
        showSectionView(navId)
    }

    private fun showSectionView(navId: Int) {
        binding.sectionHome.visibility = if (navId == R.id.nav_home) View.VISIBLE else View.GONE
        binding.sectionCart.visibility = if (navId == R.id.nav_cart) View.VISIBLE else View.GONE
        binding.sectionOrders.visibility = if (navId == R.id.nav_orders) View.VISIBLE else View.GONE
        binding.sectionWarranty.visibility = if (navId == R.id.nav_warranty) View.VISIBLE else View.GONE
        updateFloatingNavGlow(navId)
        binding.scrollMain.scrollTo(0, 0)
    }

    private fun updateFloatingNavGlow(activeNavId: Int) {
        val activeTint = ContextCompat.getColor(this, R.color.text_primary)
        val inactiveTint = ContextCompat.getColor(this, R.color.text_secondary)

        val slots = listOf(
            Triple(R.id.nav_home, binding.glowNavHome, binding.ivNavHome),
            Triple(R.id.nav_build_pc, binding.glowNavBuild, binding.ivNavBuild),
            Triple(R.id.nav_cart, binding.glowNavCart, binding.ivNavCart),
            Triple(R.id.nav_orders, binding.glowNavOrders, binding.ivNavOrders),
            Triple(R.id.nav_warranty, binding.glowNavWarranty, binding.ivNavWarranty)
        )

        slots.forEach { (id, glowView, iconView) ->
            val isActive = id == activeNavId
            if (isActive) {
                if (glowView.visibility != View.VISIBLE) {
                    glowView.visibility = View.VISIBLE
                    glowView.scaleX = 0.65f
                    glowView.scaleY = 0.65f
                    glowView.alpha = 0f
                    glowView.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(240L)
                        .start()
                }
                iconView.setColorFilter(activeTint)
            } else {
                glowView.visibility = View.GONE
                iconView.setColorFilter(inactiveTint)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Quan sát StateFlow từ CartRepository
    // ---------------------------------------------------------------------------------------------

    private fun observeRepository() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    CartRepository.products.collect { list ->
                        applyProductFilters()
                        updateAdminDashboardStats()
                        binding.tvStatProducts.text = "${list.size}+"
                    }
                }
                launch {
                    CartRepository.favoriteIds.collect {
                        applyProductFilters()
                        productAdapter.notifyDataSetChanged()
                    }
                }
                launch {
                    CartRepository.items.collect { items ->
                        val count = items.sumOf { it.quantity }
                        val showBadge = count > 0 && CartRepository.isLoggedIn
                        val badge = binding.bottomNav.getOrCreateBadge(R.id.nav_cart)
                        badge.isVisible = showBadge
                        badge.number = count

                        binding.tvFloatingCartBadge.visibility = if (showBadge) View.VISIBLE else View.GONE
                        binding.tvFloatingCartBadge.text = if (count > 99) "99+" else count.toString()
                        renderCartSummary()
                    }
                }
                launch {
                    while (true) {
                        kotlinx.coroutines.delay(5200L)
                        if (binding.sectionHome.visibility == View.VISIBLE) {
                            applyBannerSlide((currentBannerSlide + 1) % 3, animate = true)
                        }
                    }
                }
                launch {
                    CartRepository.discountAmount.collect {
                        renderCartSummary()
                    }
                }
                launch {
                    CartRepository.orders.collect {
                        renderOrdersList()
                        updateAdminDashboardStats()
                        refreshWarrantyList(binding.etWarrantySearch.text?.toString().orEmpty())
                    }
                }
                launch {
                    CartRepository.userRole.collect { role ->
                        renderUserRoleUI(role)
                        renderOrdersList()
                    }
                }
                launch {
                    CartRepository.currentUser.collect {
                        renderUserRoleUI(CartRepository.userRole.value)
                    }
                }
                launch {
                    CartRepository.adminNotifications.collect { notifs ->
                        val unread = notifs.count { !it.isRead }
                        binding.btnAdminNotifications.text =
                            if (unread > 0) "Mới ($unread)" else "TB (${notifs.size})"
                    }
                }
            }
        }
    }

    private fun computeInitials(name: String): String {
        val parts = name.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }
        return when {
            parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase()
            parts.size == 1 -> parts.first().take(2).uppercase()
            else -> "PC"
        }
    }

    private fun renderUserRoleUI(role: UserRole) {
        val user = CartRepository.currentUser.value
        val initials = computeInitials(user?.fullName ?: "Khách")
        binding.tvProfileAvatarInitials.text = initials

        when (role) {
            UserRole.MAIN -> {
                binding.btnRoleSwitch.setText(R.string.role_main_admin)
                binding.tvGreeting.setText(R.string.home_greeting_main)
                binding.cardGuestNotice.visibility = View.GONE
                binding.cardAdminPanel.visibility = View.VISIBLE
                binding.tvAdminPanelTitle.text = "Bảng Quản Trị Hệ Thống"
                binding.btnAdminAddProduct.visibility = View.VISIBLE
                binding.btnAdminManageUsers.visibility = View.VISIBLE
                binding.btnCreateWarrantyTicket.visibility = View.VISIBLE
                binding.tvOrdersTitle.text = "Quản lý Toàn bộ Đơn hàng"
                binding.tvOrdersSubtitle.text = "Duyệt tiến độ đơn Online, tại quầy & yêu cầu trả hàng"
                binding.tvProfileFullName.text = user?.fullName ?: "Quản trị viên (Admin)"
                binding.tvProfileEmailRole.text = "${user?.email ?: "admin@pcparts.vn"} · ${user?.phone ?: "0900 000 001"}"
                binding.btnEditProfile.text = "Sửa hồ sơ"
                binding.tvSettingsAccountInfo.text =
                    "Tài khoản: ${user?.username ?: "main"} · Quản trị viên hệ thống"
                binding.btnChangePassword.visibility = View.VISIBLE
                binding.btnLogout.setText(R.string.settings_btn_logout)
            }
            UserRole.STAFF -> {
                val staffName = user?.fullName ?: "Nhân viên cửa hàng"
                binding.btnRoleSwitch.text = "NV"
                binding.tvGreeting.text = "Ca trực: $staffName"
                binding.cardGuestNotice.visibility = View.GONE
                binding.cardAdminPanel.visibility = View.VISIBLE
                binding.tvAdminPanelTitle.text = "Bảng Nghiệp Vụ Nhân Viên"
                binding.btnAdminAddProduct.visibility = View.GONE
                binding.btnAdminManageUsers.visibility = View.GONE
                binding.btnCreateWarrantyTicket.visibility = View.VISIBLE
                binding.tvOrdersTitle.text = "Xử lý Đơn hàng Cửa hàng"
                binding.tvOrdersSubtitle.text = "Xác nhận giao hàng, thu hộ COD & tiếp nhận đổi trả"
                binding.tvProfileFullName.text = staffName
                binding.tvProfileEmailRole.text = "${user?.email ?: "staff@pcparts.vn"} · ${user?.phone ?: "0905 888 686"}"
                binding.btnEditProfile.text = "Sửa hồ sơ"
                binding.tvSettingsAccountInfo.text =
                    "Nhân viên: $staffName (${user?.username}) · Xử lý đơn, POS, Nhập kho, Bảo hành"
                binding.btnChangePassword.visibility = View.VISIBLE
                binding.btnLogout.setText(R.string.settings_btn_logout)
            }
            UserRole.CUSTOMER -> {
                val displayName = user?.fullName ?: "Khách hàng"
                val shortBadge = (user?.username ?: getString(R.string.role_customer)).let {
                    if (it.length > 10) it.take(9) + "…" else it
                }
                binding.btnRoleSwitch.text = shortBadge
                binding.tvGreeting.text = getString(R.string.home_greeting_customer, displayName)
                binding.cardGuestNotice.visibility = View.GONE
                binding.cardAdminPanel.visibility = View.GONE
                binding.btnCreateWarrantyTicket.visibility = View.VISIBLE
                binding.tvOrdersTitle.text = "Đơn hàng của $displayName"
                binding.tvOrdersSubtitle.text = "Theo dõi tiến độ giao hàng & hóa đơn của bạn"
                binding.tvProfileFullName.text = displayName
                binding.tvProfileEmailRole.text = "${user?.email ?: "Chưa có email"} · ${user?.phone ?: ""}"
                binding.btnEditProfile.text = "Sửa hồ sơ"
                binding.tvSettingsAccountInfo.text =
                    "Khách hàng: $displayName (${user?.username}) · SĐT: ${user?.phone ?: "Chưa cập nhật"}"
                binding.btnChangePassword.visibility = View.VISIBLE
                binding.btnLogout.setText(R.string.settings_btn_logout)
            }
            UserRole.GUEST -> {
                binding.btnRoleSwitch.setText(R.string.auth_btn_login)
                binding.tvGreeting.setText(R.string.home_greeting_guest)
                binding.cardGuestNotice.visibility = View.VISIBLE
                binding.cardAdminPanel.visibility = View.GONE
                binding.btnCreateWarrantyTicket.visibility = View.GONE
                binding.tvProfileFullName.text = "Khách vãng lai"
                binding.tvProfileEmailRole.text = "Đăng nhập để Tự Build PC & Đặt hàng"
                binding.btnEditProfile.text = "Đăng nhập"
                binding.tvSettingsAccountInfo.text =
                    "Chế độ Khách vãng lai · Xem sản phẩm, đánh giá & tra cứu bảo hành theo SĐT/Mã đơn."
                binding.btnChangePassword.visibility = View.GONE
                binding.btnLogout.setText(R.string.auth_btn_login)
            }
        }
        updateAdminDashboardStats()
        orderAdapter.notifyDataSetChanged()
    }

    private fun updateAdminDashboardStats() {
        val products = CartRepository.products.value
        val orders = CartRepository.orders.value
        val snap = AdminDashboardHelper.buildSnapshot(this, products, orders)

        binding.tvAdminKpiRevenue.text = snap.totalRevenueText
        binding.tvAdminKpiToday.text = snap.todayOrdersText
        binding.tvAdminKpiStock.text = snap.stockSummaryText
        binding.tvAdminKpiPending.text =
            if (snap.pendingCount > 0) "${snap.pendingCount} đơn chờ" else "0 đơn chờ"
        binding.btnAdminOrdersQuick.text =
            if (snap.pendingCount > 0) "Đơn (${snap.pendingCount})" else "Đơn hàng"

        binding.chartAdminRevenue.setChartData(
            sevenDays = snap.sevenDayPoints,
            thirtyDays = snap.thirtyDayPoints,
            categorySlices = snap.categorySlices,
            preserveSelection = true
        )

        if (binding.chartAdminRevenue.chartMode == RevenueChartView.ChartMode.DONUT) {
            snap.categorySlices.firstOrNull()?.let { renderSelectedCategorySliceBox(it) }
        } else {
            binding.chartAdminRevenue.getSelectedDayPoint()?.let { renderSelectedDayBox(it) }
        }

        AdminDashboardHelper.renderTopSellingRows(
            context = this,
            container = binding.layoutAdminTopSellingRows,
            topProducts = snap.topProducts
        )
    }

    private fun renderCartSummary() {
        val items = CartRepository.items.value
        cartAdapter.submitList(items)

        val isEmpty = items.isEmpty()
        binding.cardCartEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE
        binding.rvCartItems.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.cardCartCheckout.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.btnCartSelectAll.visibility = if (isEmpty) View.GONE else View.VISIBLE

        if (!isEmpty) {
            val allSelected = items.all { it.isSelected }
            binding.btnCartSelectAll.text = if (allSelected) "☑ Bỏ chọn hết" else "☑ Chọn tất cả"

            val selectedCount = CartRepository.totalQuantity
            val subtotal = CartRepository.subtotal
            val assemblyOpt = CartRepository.assemblyOption.value
            val assemblyFee = if (selectedCount > 0) assemblyOpt.fee else 0L
            val discount = if (selectedCount > 0) CartRepository.discountAmount.value else 0L
            val promoCode = CartRepository.appliedPromoCode.value
            val shipping = if (selectedCount > 0) CartRepository.SHIPPING_FEE else 0L
            val finalTotal = (subtotal + assemblyFee - discount + shipping).coerceAtLeast(0L)

            binding.tvCartSummaryLines.text = buildString {
                appendLine("• Đang chọn thanh toán: $selectedCount / ${items.sumOf { it.quantity }} món trong giỏ")
                appendLine("• Tạm tính món đã chọn: ${Formatters.vnd(this@MainActivity, subtotal)}")
                appendLine("• Hình thức lắp ráp   : ${assemblyOpt.label} (+${Formatters.vnd(this@MainActivity, assemblyFee)})")
                if (assemblyOpt == AssemblyOption.UNBOXED_SELF_BUILD) {
                    appendLine("  ↳ 🎬 Có kèm Link Video hướng dẫn tự lắp ráp chi tiết tại nhà")
                }
                if (discount > 0) {
                    appendLine("• Giảm giá ($promoCode) : -${Formatters.vnd(this@MainActivity, discount)}")
                }
                append("• Phí giao hàng       : +${Formatters.vnd(this@MainActivity, shipping)}")
            }

            LucianUiEffects.animateNumberRoll(
                textView = binding.tvCartFinalTotal,
                fromValue = lastCartTotalPrice,
                toValue = finalTotal,
                durationMs = 380L
            ) { v -> "Tổng thanh toán: ${Formatters.vnd(this, v)}" }
            lastCartTotalPrice = finalTotal
        } else {
            lastCartTotalPrice = 0L
        }
    }

    private fun renderOrdersList() {
        val roleScoped = CartRepository.getVisibleOrdersForCurrentUser()
        val activeCount = roleScoped.count {
            it.status == OrderStatus.PENDING || it.status == OrderStatus.SHIPPING
        }
        val completedCount = roleScoped.count { it.status == OrderStatus.COMPLETED }
        val totalSpent = roleScoped
            .filter { it.status != OrderStatus.CANCELLED && it.status != OrderStatus.RETURNED }
            .sumOf { it.totalAmount }

        binding.tvOrderKpiPending.text = activeCount.toString()
        binding.tvOrderKpiCompleted.text = completedCount.toString()
        binding.tvOrderKpiTotalSpent.text = Formatters.vnd(this, totalSpent)

        val statusFiltered = when (selectedOrderStatus) {
            null -> roleScoped
            OrderStatus.RETURN_REQUESTED -> roleScoped.filter {
                it.status == OrderStatus.RETURN_REQUESTED || it.status == OrderStatus.RETURNED
            }
            else -> roleScoped.filter { it.status == selectedOrderStatus }
        }
        val finalOrders = if (orderSearchQuery.isBlank()) {
            statusFiltered
        } else {
            statusFiltered.filter { o ->
                o.id.contains(orderSearchQuery, ignoreCase = true) ||
                    o.customerName.contains(orderSearchQuery, ignoreCase = true) ||
                    o.customerPhone.contains(orderSearchQuery, ignoreCase = true) ||
                    o.summaryTitle.contains(orderSearchQuery, ignoreCase = true)
            }
        }
        orderAdapter.submitList(finalOrders)
    }

    private fun applyProductFilters() {
        val source = CartRepository.products.value
        val favIds = CartRepository.favoriteIds.value
        val filtered = source.filter { product ->
            val matchFav = !filterFavoritesOnly || (product.id in favIds)
            val matchCategory = selectedCategoryId == null || product.categoryId == selectedCategoryId
            val matchQuery = searchQuery.isEmpty() ||
                product.name.contains(searchQuery, ignoreCase = true) ||
                product.id.contains(searchQuery, ignoreCase = true) ||
                product.brand.contains(searchQuery, ignoreCase = true) ||
                (product.socket?.contains(searchQuery, ignoreCase = true) == true) ||
                (product.ramType?.contains(searchQuery, ignoreCase = true) == true) ||
                product.description.contains(searchQuery, ignoreCase = true)
            val matchStock = sortMode != SortMode.IN_STOCK_ONLY || product.inStock
            matchFav && matchCategory && matchQuery && matchStock
        }.let { list ->
            when (sortMode) {
                SortMode.PRICE_ASC -> list.sortedBy { it.price }
                SortMode.PRICE_DESC -> list.sortedByDescending { it.price }
                else -> list
            }
        }

        productAdapter.submitList(filtered)
        binding.tvProductCount.text = getString(R.string.home_product_count, filtered.size)
    }

    // ---------------------------------------------------------------------------------------------
    // Kiểm tra quyền Khách vãng lai & Mở Tự Build PC / Thêm giỏ hàng
    // ---------------------------------------------------------------------------------------------

    private fun handleAddProductToCart(product: Product) {
        if (!CartRepository.isLoggedIn) {
            promptGuestToLogin("Thêm sản phẩm vào giỏ hàng")
            return
        }
        if (!product.inStock) {
            showMessage(getString(R.string.msg_out_of_stock, product.name), isWarning = true)
            return
        }
        CartRepository.add(product)
        showMessage(
            message = "Đã thêm ${product.name} vào giỏ",
            actionText = "Hoàn tác",
            action = { CartRepository.changeQuantity(product.id, -1) }
        )
    }

    private fun openBuildPcScreen() {
        if (!CartRepository.isLoggedIn) {
            promptGuestToLogin("Tự Build PC tại nhà")
            return
        }
        startActivity(Intent(this, BuildPcActivity::class.java))
    }

    private fun promptGuestToLogin(featureName: String) {
        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🔒 GUEST ACCESS RESTRICTION",
            title = "Yêu cầu Đăng nhập Tài khoản",
            subtitle = "Chức năng: $featureName",
            positiveText = "🔑 Đăng nhập / Đăng ký ngay",
            negativeText = getString(R.string.action_close),
            onPositive = { navigateToAuth() }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "👤 QUY ĐỊNH PHÂN QUYỀN",
                title = "Chế độ Khách vãng lai (Chưa đăng nhập)",
                body = "• Khách vãng lai được xem sản phẩm, thông số kỹ thuật, đánh giá có sẵn, AI phân tích và tra cứu bảo hành theo SĐT/Mã đơn.\n" +
                    "• Đăng nhập hoặc tạo tài khoản Khách hàng mới để Tự Build PC và đặt hàng ngay!"
            )
        }
    }

    private fun navigateToAuth() {
        startActivity(Intent(this, AuthActivity::class.java))
        finish()
    }

    // ---------------------------------------------------------------------------------------------
    // Cài đặt nhanh, Đổi mật khẩu, Thêm linh kiện mới
    // ---------------------------------------------------------------------------------------------

    private fun showQuickSettingsDialog() {
        val user = CartRepository.currentUser.value
        val role = CartRepository.userRole.value
        val isDark = CartRepository.isDarkMode.value
        val darkTitle = if (isDark) {
            "☀ Chuyển sang Giao diện Sáng"
        } else {
            "🌙 Chuyển sang Giao diện Tối"
        }

        val options = if (CartRepository.isLoggedIn) {
            listOf(
                StyledSheetHelper.OptionCardItem(
                    title = "💬 Nhắn Zalo Shop (${ZaloContactHelper.SHOP_ZALO_PHONE})",
                    subtitle = "Liên hệ trực tiếp chủ shop hỗ trợ tư vấn, đơn hàng & bảo hành nhanh",
                    badgeText = "HỖ TRỢ ZALO TRỰC TUYẾN",
                    accentColorHex = "#0284C7"
                ),
                StyledSheetHelper.OptionCardItem(
                    title = darkTitle,
                    subtitle = "Thay đổi chế độ Sáng / Tối đồng bộ toàn ứng dụng",
                    badgeText = "GIAO DIỆN & HIỂN THỊ",
                    accentColorHex = "#0097A7"
                ),
                StyledSheetHelper.OptionCardItem(
                    title = "👤 Hồ sơ cá nhân & Bảo hành 36T",
                    subtitle = "Cập nhật Email/SĐT hồ sơ, tra cứu Serial bảo hành & phiếu tiếp nhận",
                    badgeText = "HỒ SƠ & BẢO HÀNH",
                    accentColorHex = "#0D9488"
                ),
                StyledSheetHelper.OptionCardItem(
                    title = "🔑 Đổi mật khẩu (${user?.username})",
                    subtitle = "Cập nhật mật khẩu bảo mật mới cho tài khoản",
                    badgeText = "BẢO MẬT TÀI KHOẢN",
                    accentColorHex = "#D97706"
                ),
                StyledSheetHelper.OptionCardItem(
                    title = "🔄 Đổi tài khoản khác",
                    subtitle = "Chuyển nhanh sang tài khoản Quản trị, Nhân viên hoặc Khách hàng",
                    badgeText = "ĐỔI TÀI KHOẢN",
                    accentColorHex = "#0284C7"
                ),
                StyledSheetHelper.OptionCardItem(
                    title = "🚪 Đăng xuất",
                    subtitle = "Kết thúc phiên làm việc hiện tại và quay về màn hình Đăng nhập",
                    badgeText = "ĐĂNG XUẤT",
                    accentColorHex = "#E11D48"
                )
            )
        } else {
            listOf(
                StyledSheetHelper.OptionCardItem(
                    title = "💬 Nhắn Zalo Shop (${ZaloContactHelper.SHOP_ZALO_PHONE})",
                    subtitle = "Liên hệ trực tiếp chủ shop hỗ trợ tư vấn & báo giá linh kiện",
                    badgeText = "HỖ TRỢ ZALO TRỰC TUYẾN",
                    accentColorHex = "#0284C7"
                ),
                StyledSheetHelper.OptionCardItem(
                    title = darkTitle,
                    subtitle = "Thay đổi chế độ Sáng / Tối đồng bộ toàn ứng dụng",
                    badgeText = "GIAO DIỆN & HIỂN THỊ",
                    accentColorHex = "#0097A7"
                ),
                StyledSheetHelper.OptionCardItem(
                    title = "🔑 Đăng nhập / Tạo tài khoản mới",
                    subtitle = "Mở khóa Tự Build PC, Giỏ hàng, Đặt đơn & Đổi trả",
                    badgeText = "XÁC THỰC TÀI KHOẢN",
                    accentColorHex = "#0D9488"
                )
            )
        }

        StyledSheetHelper.showOptionCardsSheet(
            context = this,
            badgeText = "⚙ CÀI ĐẶT & HỖ TRỢ",
            title = "Cài đặt · ${role.displayName}",
            subtitle = if (user != null) "Đang đăng nhập: ${user.fullName} (${user.username})" else "Chế độ Khách vãng lai",
            options = options
        ) { which ->
            if (!CartRepository.isLoggedIn) {
                when (which) {
                    0 -> ZaloContactHelper.openShopZalo(this, binding.main)
                    1 -> CartRepository.toggleThemeMode(this)
                    2 -> navigateToAuth()
                }
            } else {
                when (which) {
                    0 -> ZaloContactHelper.openShopZalo(this, binding.main)
                    1 -> CartRepository.toggleThemeMode(this)
                    2 -> switchSection(R.id.nav_warranty)
                    3 -> showChangePasswordDialog()
                    4 -> navigateToAuth()
                    5 -> {
                        CartRepository.logout()
                        navigateToAuth()
                    }
                }
            }
        }
    }

    private fun showChangePasswordDialog() {
        var etOld: TextInputEditText? = null
        var etNew: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🔑 BẢO MẬT TÀI KHOẢN",
            title = getString(R.string.settings_btn_change_password),
            subtitle = "Tài khoản hiện tại: ${CartRepository.currentUser.value?.username ?: "user"}",
            positiveText = "💾 Lưu mật khẩu mới",
            negativeText = getString(R.string.action_cancel),
            onPositive = {
                val err = CartRepository.changePassword(
                    context = this,
                    oldPass = etOld?.text?.toString().orEmpty(),
                    newPass = etNew?.text?.toString().orEmpty()
                )
                if (err != null) {
                    showMessage(err, isWarning = true)
                } else {
                    showMessage("✓ Đã cập nhật mật khẩu mới thành công!")
                }
            }
        ) { container, _ ->
            etOld = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Mật khẩu hiện tại",
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
            etNew = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Mật khẩu mới (ít nhất 4 ký tự)",
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
        }
    }

    private fun showAdminAddProductDialog() {
        var etName: TextInputEditText? = null
        var etCategory: TextInputEditText? = null
        var etPrice: TextInputEditText? = null
        var etStock: TextInputEditText? = null
        var etSocket: TextInputEditText? = null
        var etRamType: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "➕ THÊM SẢN PHẨM MỚI",
            title = "Thêm Linh kiện Mới vào Kho",
            subtitle = "Tự động đồng bộ với bộ lọc tương thích Tự Build PC & trang chủ",
            positiveText = "➕ Thêm vào kho ngay",
            negativeText = getString(R.string.action_cancel),
            onPositive = {
                val name = etName?.text?.toString()?.trim().orEmpty()
                val cat = etCategory?.text?.toString()?.trim()?.uppercase().orEmpty()
                val stockRaw = etStock?.text?.toString()?.trim().orEmpty()
                val price = etPrice?.text?.toString()?.toLongOrNull() ?: 2_990_000L
                val socket = etSocket?.text?.toString()?.trim()
                val ram = etRamType?.text?.toString()?.trim()?.uppercase()

                val validation = com.example.applinhkiendientu.util.ComponentValidator
                    .validateComponentInput(
                        name = name,
                        code = cat,
                        rawQuantity = stockRaw,
                        requireKnownCategory = true
                    )

                if (!validation.isValid) {
                    showMessage(
                        validation.errorMessage ?: "Thông tin linh kiện không hợp lệ.",
                        isWarning = true
                    )
                } else {
                    val stock = stockRaw.toInt()
                    val created = CartRepository.addNewProduct(
                        name = name,
                        categoryId = cat,
                        price = price,
                        stock = stock,
                        brand = name.substringBefore(" "),
                        socket = socket,
                        ramType = ram,
                        tdp = if (cat == CategoryIds.CPU || cat == CategoryIds.VGA) 125 else 0,
                        wattage = if (cat == CategoryIds.PSU) 750 else 0
                    )
                    showMessage("✓ Đã thêm ${created.name} (SL: ${created.stock}) vào kho!")
                }
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "💡 HƯỚNG DẪN MÃ DANH MỤC CHUẨN",
                title = "CPU · MAIN · RAM · VGA · SSD · PSU · CASE · COOLER",
                body = "Nhập Socket (vd: LGA1700, AM5) và Chuẩn RAM (DDR4, DDR5) để thuật toán Tự Build PC tự động lọc tương thích 100%."
            )
            etName = StyledSheetHelper.addStyledInput(this, container, "Tên linh kiện (vd: Intel Core i9-14900K)")
            etCategory = StyledSheetHelper.addStyledInput(this, container, "Mã danh mục (CPU, MAIN, RAM, VGA, SSD, PSU, CASE, COOLER)", "CPU")
            etPrice = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Giá bán VNĐ (vd: 14990000)",
                "14990000",
                InputType.TYPE_CLASS_NUMBER
            )
            etStock = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Số lượng nhập kho (vd: 15)",
                "15",
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            )
            etSocket = StyledSheetHelper.addStyledInput(this, container, "Chuẩn Socket nếu có (LGA1700 / AM5)", "LGA1700")
            etRamType = StyledSheetHelper.addStyledInput(this, container, "Chuẩn RAM nếu có (DDR4 / DDR5)", "DDR5")
        }
    }

    private fun showMessage(
        message: String,
        isWarning: Boolean = false,
        actionText: String? = null,
        action: (() -> Unit)? = null
    ) {
        LucianUiEffects.showStackedToast(
            context = this,
            message = message,
            anchorOrRoot = binding.main,
            isWarning = isWarning,
            actionText = actionText,
            onAction = action
        )
    }
}
